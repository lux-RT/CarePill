package com.carepill.family.feature.settings.backup

import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.UnableReason
import java.time.Instant
import android.net.Uri
import kotlinx.serialization.Serializable

@Serializable
data class CarePillBackup(
    val formatVersion: Int = FORMAT_VERSION,
    val exportedAtEpochMillis: Long,
    val members: List<MemberBackup>,
    val plans: List<PlanBackup>,
    val reminderTimes: List<ReminderTimeBackup>,
    val doseEvents: List<DoseEventBackup>,
) {
    companion object { const val FORMAT_VERSION = 1 }
}

@Serializable
data class MemberBackup(val id: Long, val name: String, val createdAtEpochMillis: Long, val archivedAtEpochMillis: Long?)

@Serializable
data class PlanBackup(
    val id: Long,
    val memberId: Long,
    val medicineName: String,
    val dosage: String,
    val frequencyType: FrequencyType,
    val weekDays: Int,
    val startDate: String,
    val endDate: String?,
    val note: String,
    val pausedDate: String?,
    val archivedAtEpochMillis: Long?,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

@Serializable
data class ReminderTimeBackup(val id: Long, val planId: Long, val hour: Int, val minute: Int)

@Serializable
data class DoseEventBackup(
    val id: Long,
    val planId: Long?,
    val reminderTimeId: Long?,
    val scheduledAtEpochMillis: Long,
    val lastAlertedAtEpochMillis: Long?,
    val status: DoseStatus,
    val snoozedUntilEpochMillis: Long?,
    val confirmedAtEpochMillis: Long?,
    val manuallyRecordedAtEpochMillis: Long?,
    val unableReason: UnableReason?,
    val memberNameSnapshot: String,
    val medicineNameSnapshot: String,
    val dosageSnapshot: String,
    val noteSnapshot: String,
)

data class BackupPreview(
    val exportedAt: Instant,
    val memberCount: Int,
    val planCount: Int,
    val eventCount: Int,
)

data class BackupExport(val displayName: String, val location: String)

interface BackupOperations {
    suspend fun preview(uri: Uri): BackupPreview
    suspend fun export(uri: Uri): BackupExport
    suspend fun restore(uri: Uri): RestoreResult
}

sealed class BackupException(message: String) : Exception(message) {
    class UnsupportedVersion(val version: Int) : BackupException("Unsupported backup version")
    class Invalid : BackupException("Invalid backup file")
    class TooLarge : BackupException("Backup file is too large")
    class RestorePartial : BackupException("Data restored, but reminders need retry")
}
