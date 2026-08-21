package com.carepill.family.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.carepill.family.data.CarePillRepository
import com.carepill.family.feature.settings.backup.BackupManager
import com.carepill.family.feature.settings.backup.RestoreResult
import com.carepill.family.reminder.PermissionSnapshot
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderCoordinator
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SettingsEffect {
    data object RequestNotificationPermission : SettingsEffect
    data class OpenPermissionSettings(val step: PermissionStep) : SettingsEffect
    data object ArchiveCompleted : SettingsEffect
}

class SettingsViewModel(
    private val repository: CarePillRepository,
    private val coordinator: ReminderCoordinator,
    private val permissionSnapshotProvider: () -> PermissionSnapshot = { PermissionSnapshot(false, false, false) },
    private val clock: Clock = Clock.systemDefaultZone(),
    private val backupManager: BackupManager? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state
    private val _effects = MutableSharedFlow<SettingsEffect>(extraBufferCapacity = 8)
    val effects: SharedFlow<SettingsEffect> = _effects.asSharedFlow()

    init {
        refreshPermissions()
        viewModelScope.launch {
            repository.observeMembers().collect { members ->
                _state.update { it.copy(members = members) }
            }
        }
    }

    fun stateFor(snapshot: PermissionSnapshot): SettingsUiState =
        SettingsUiState(
            permissionSnapshot = snapshot,
            permissionStatuses = listOf(
                PermissionStatus("通知", snapshot.notifications),
                PermissionStatus("精确闹钟", snapshot.exactAlarms),
                PermissionStatus("全屏提醒", snapshot.fullScreen),
            ),
            nextStep = nextStep(snapshot),
            explanation = explanation(nextStep(snapshot)),
        )

    fun refreshPermissions() {
        val permissions = stateFor(permissionSnapshotProvider())
        _state.update {
            it.copy(
                permissionSnapshot = permissions.permissionSnapshot,
                permissionStatuses = permissions.permissionStatuses,
                nextStep = permissions.nextStep,
                explanation = permissions.explanation,
            )
        }
    }

    fun onPermissionAction() {
        when (val step = _state.value.nextStep) {
            PermissionStep.NOTIFICATIONS -> _effects.tryEmit(SettingsEffect.RequestNotificationPermission)
            PermissionStep.EXACT_ALARMS, PermissionStep.FULL_SCREEN ->
                _effects.tryEmit(SettingsEffect.OpenPermissionSettings(step))
            PermissionStep.COMPLETE -> Unit
        }
    }

    fun showArchiveConfirmation(memberId: Long) {
        if (!_state.value.isArchiving) _state.update { it.copy(archiveMemberId = memberId, errorMessage = null, archiveWarning = null) }
    }

    fun dismissArchiveConfirmation() {
        if (!_state.value.isArchiving) _state.update { it.copy(archiveMemberId = null) }
    }

    fun createMember(name: String) {
        viewModelScope.launch {
            runCatching { repository.createMember(name) }
                .onFailure { error -> _state.update { it.copy(errorMessage = error.message ?: "无法新增成员") } }
        }
    }

    fun exportBackup(uri: Uri) {
        val manager = backupManager ?: return
        if (_state.value.isBackingUp) return
        _state.update { it.copy(isBackingUp = true, errorMessage = null, backupWarning = null) }
        viewModelScope.launch {
            runCatching { manager.export(uri) }
                .onSuccess { _state.update { it.copy(isBackingUp = false) } }
                .onFailure { _state.update { it.copy(isBackingUp = false, errorMessage = "备份失败") } }
        }
    }

    fun previewRestore(uri: Uri) {
        val manager = backupManager ?: return
        if (_state.value.isRestoring || _state.value.restorePreview != null) return
        _state.update { it.copy(isRestoring = true, errorMessage = null, backupWarning = null) }
        viewModelScope.launch {
            runCatching { manager.preview(uri) }
                .onSuccess { preview -> _state.update { it.copy(isRestoring = false, restorePreview = preview, pendingRestoreUri = uri) } }
                .onFailure { _state.update { it.copy(isRestoring = false, pendingRestoreUri = null, errorMessage = "备份文件无效或无法读取") } }
        }
    }

    fun dismissRestoreConfirmation() {
        if (!_state.value.isRestoring) _state.update { it.copy(restorePreview = null, pendingRestoreUri = null) }
    }

    fun confirmRestore() {
        val manager = backupManager ?: return
        val uri = _state.value.pendingRestoreUri ?: return
        if (_state.value.isRestoring || _state.value.restorePreview == null) return
        _state.update { it.copy(isRestoring = true, restorePreview = null, pendingRestoreUri = null, errorMessage = null, backupWarning = null) }
        viewModelScope.launch {
            runCatching { manager.restore(uri) }
                .onSuccess { result ->
                    _state.update {
                        it.copy(
                            isRestoring = false,
                            backupWarning = if (result == RestoreResult.RestoredWithWarning) "数据已恢复，但提醒重建失败。请检查提醒权限后重试。" else null,
                        )
                    }
                }
                .onFailure { _state.update { it.copy(isRestoring = false, errorMessage = "恢复失败") } }
        }
    }

    fun archiveMember(memberId: Long) {
        if (_state.value.isArchiving) return
        _state.update { it.copy(isArchiving = true, archiveMemberId = null, errorMessage = null, archiveWarning = null) }
        viewModelScope.launch {
            var committed = false
            try {
                // Capture ids while members/plans are still active. stopPlan cancels both alert and expiry.
                repository.activePlanIdsForMember(memberId).forEach { coordinator.stopPlan(it) }
                repository.archiveMember(memberId, Instant.now(clock))
                committed = true
                try {
                    coordinator.reconcileAll(Instant.now(clock), ZoneId.systemDefault(), ReconcileCause.PLAN_CHANGED)
                    _state.update { it.copy(isArchiving = false) }
                } catch (error: Throwable) {
                    _state.update {
                        it.copy(
                            isArchiving = false,
                            archiveWarning = "成员已归档，但剩余提醒重建失败。请检查提醒权限后重试。",
                            errorMessage = error.message ?: "剩余提醒重建失败",
                        )
                    }
                }
                _effects.emit(SettingsEffect.ArchiveCompleted)
            } catch (error: Throwable) {
                if (!committed) {
                    // The archive transaction did not commit; restore active registrations best-effort.
                    runCatching {
                        coordinator.reconcileAll(Instant.now(clock), ZoneId.systemDefault(), ReconcileCause.PLAN_CHANGED)
                    }
                }
                _state.update {
                    it.copy(isArchiving = false, errorMessage = error.message ?: "无法归档成员")
                }
            }
        }
    }

    private fun nextStep(snapshot: PermissionSnapshot): PermissionStep = when {
        !snapshot.notifications -> PermissionStep.NOTIFICATIONS
        !snapshot.exactAlarms -> PermissionStep.EXACT_ALARMS
        !snapshot.fullScreen -> PermissionStep.FULL_SCREEN
        else -> PermissionStep.COMPLETE
    }

    private fun explanation(step: PermissionStep): String = when (step) {
        PermissionStep.NOTIFICATIONS -> "允许通知后，CarePill 才能在后台提醒吃药。"
        PermissionStep.EXACT_ALARMS -> "允许精确闹钟后，CarePill 才能在设定的时间提醒。"
        PermissionStep.FULL_SCREEN -> "允许全屏提醒后，重要提醒可以在锁屏时更醒目地显示。"
        PermissionStep.COMPLETE -> "所有提醒权限已准备好。"
    }
}
