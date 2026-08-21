package com.carepill.family.feature.settings

import com.carepill.family.core.model.Member
import com.carepill.family.reminder.PermissionSnapshot
import com.carepill.family.feature.settings.backup.BackupPreview
import android.net.Uri

enum class PermissionStep {
    NOTIFICATIONS,
    EXACT_ALARMS,
    FULL_SCREEN,
    COMPLETE,
}

data class PermissionStatus(
    val label: String,
    val granted: Boolean,
)

data class SettingsUiState(
    val permissionSnapshot: PermissionSnapshot = PermissionSnapshot(false, false, false),
    val permissionStatuses: List<PermissionStatus> = emptyList(),
    val nextStep: PermissionStep = PermissionStep.NOTIFICATIONS,
    val explanation: String = "",
    val members: List<Member> = emptyList(),
    val isArchiving: Boolean = false,
    val archiveMemberId: Long? = null,
    val errorMessage: String? = null,
    val archiveWarning: String? = null,
    val isBackingUp: Boolean = false,
    val backupExportMessage: String? = null,
    val isRestoring: Boolean = false,
    val restorePreview: BackupPreview? = null,
    val pendingRestoreUri: Uri? = null,
    val backupWarning: String? = null,
)
