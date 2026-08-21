package com.carepill.family.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.carepill.family.data.CarePillRepository
import com.carepill.family.feature.settings.backup.BackupOperations
import com.carepill.family.feature.settings.backup.RestoreResult
import com.carepill.family.feature.settings.backup.RestoreWarning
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
import kotlinx.coroutines.CancellationException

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
    private val backupManager: BackupOperations? = null,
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
        _state.update { it.copy(isBackingUp = true, errorMessage = null, backupWarning = null, backupExportMessage = null) }
        viewModelScope.launch {
            try {
                val exported = manager.export(uri)
                _state.update { it.copy(isBackingUp = false, backupExportMessage = exported.location) }
            } catch (error: CancellationException) {
                _state.update { it.copy(isBackingUp = false) }
                throw error
            } catch (_: Throwable) {
                _state.update { it.copy(isBackingUp = false, errorMessage = "备份失败") }
            }
        }
    }

    fun previewRestore(uri: Uri) {
        val manager = backupManager ?: return
        if (_state.value.isRestoring || _state.value.restorePreview != null) return
        _state.update { it.copy(isRestoring = true, errorMessage = null, backupWarning = null, backupExportMessage = null) }
        viewModelScope.launch {
            try {
                val preview = manager.preview(uri)
                _state.update { it.copy(isRestoring = false, restorePreview = preview, pendingRestoreUri = uri) }
            } catch (error: CancellationException) {
                _state.update { it.copy(isRestoring = false, pendingRestoreUri = null) }
                throw error
            } catch (_: Throwable) {
                _state.update { it.copy(isRestoring = false, pendingRestoreUri = null, errorMessage = "备份文件无效或无法读取") }
            }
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
            try {
                val result = manager.restore(uri)
                _state.update { it.copy(isRestoring = false, backupWarning = result.warningMessage()) }
            } catch (error: CancellationException) {
                _state.update { it.copy(isRestoring = false) }
                throw error
            } catch (_: Throwable) {
                _state.update { it.copy(isRestoring = false, errorMessage = "恢复失败") }
            }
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

internal fun RestoreResult.warningMessage(): String? = when (this) {
    RestoreResult.Restored -> null
    is RestoreResult.RestoredWithWarnings -> buildList {
        add("数据已恢复。")
        if (RestoreWarning.ALARM_CLEANUP in warnings) add("旧提醒清理未完全完成。")
        if (RestoreWarning.PRESENTATION_CLEANUP in warnings) add("旧提醒展示关闭未完全完成。")
        if (RestoreWarning.RECONCILE in warnings) add("新提醒重建失败，请检查提醒权限后重试。")
        if (RestoreWarning.TEMP_FILE_CLEANUP in warnings) add("恢复临时文件清理失败。")
    }.joinToString("")
}
