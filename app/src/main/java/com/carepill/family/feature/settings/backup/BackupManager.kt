package com.carepill.family.feature.settings.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.carepill.family.data.local.CarePillDatabase
import com.carepill.family.data.local.DoseEventEntity
import com.carepill.family.data.local.MedicationPlanEntity
import com.carepill.family.data.local.MemberEntity
import com.carepill.family.data.local.ReminderTimeEntity
import com.carepill.family.reminder.AlarmScheduler
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderCoordinator
import com.carepill.family.reminder.ReminderPresentationStopper
import com.carepill.family.reminder.ReminderOperationGate
import com.carepill.family.reminder.ReminderCoordinatorInsideGate
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException

sealed interface RestoreResult {
    data object Restored : RestoreResult
    data class RestoredWithWarnings(val warnings: Set<RestoreWarning>) : RestoreResult
}

enum class RestoreWarning { ALARM_CLEANUP, PRESENTATION_CLEANUP, RECONCILE, TEMP_FILE_CLEANUP }

class BackupManager internal constructor(
    private val contentResolver: ContentResolver,
    private val database: CarePillDatabase,
    private val coordinator: ReminderCoordinator,
    private val scheduler: AlarmScheduler,
    private val presentationStopper: ReminderPresentationStopper = ReminderPresentationStopper { },
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneIdProvider: () -> ZoneId = ZoneId::systemDefault,
    private val codec: BackupCodec = BackupCodec(),
    private val operationGate: ReminderOperationGate = ReminderOperationGate(),
    private val tempSnapshotStore: TempSnapshotStore,
    private val hooks: BackupRestoreHooks = BackupRestoreHooks(),
) : BackupOperations {
    override suspend fun preview(uri: Uri): BackupPreview = read(uri).let { backup ->
        BackupPreview(Instant.ofEpochMilli(backup.exportedAtEpochMillis), backup.members.size, backup.plans.size, backup.doseEvents.size)
    }

    override suspend fun export(uri: Uri): BackupExport {
        val text = codec.encode(database.withTransaction { snapshot() })
        val bytes = BackupPayloadBounds.encoded(text)
        contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: throw BackupException.Invalid()
        val displayName = try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let(cursor::getString) else null
            }
        } catch (_: Exception) {
            null
        }.orEmpty().ifBlank { uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "备份文件" }
        return BackupExport(displayName, "已保存到所选位置：$displayName")
    }

    override suspend fun restore(uri: Uri): RestoreResult = operationGate.exclusive { restoreInsideGate(uri) }

    private suspend fun restoreInsideGate(uri: Uri): RestoreResult {
        val backup = read(uri) // No mutation or alarm cancellation before fully decoding and validating.
        val oldEventIds = database.doseEventDao().all().map { it.id }
        val rollbackSnapshot = tempSnapshotStore.create()
        var committed = false
        var tempCleanupFailed = false
        try {
            rollbackSnapshot.writeBytes(BackupPayloadBounds.encoded(codec.encode(database.withTransaction { snapshot() })))
            hooks.onRollbackSnapshotCreated(rollbackSnapshot)
            database.withTransaction {
                database.doseEventDao().clear()
                database.reminderTimeDao().clear()
                database.planDao().clear()
                database.memberDao().clear()
                hooks.afterTablesCleared()
                database.memberDao().insertAll(backup.members.map { it.toEntity() })
                database.planDao().insertAll(backup.plans.map { it.toEntity() })
                database.reminderTimeDao().insertAll(backup.reminderTimes.map { it.toEntity() })
                database.doseEventDao().insertAll(backup.doseEvents.map { it.toEntity() })
            }
            committed = true
        } finally {
            try {
                if (!tempSnapshotStore.delete(rollbackSnapshot)) tempCleanupFailed = true
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                tempCleanupFailed = true
            }
        }
        val warnings = linkedSetOf<RestoreWarning>()
        if (committed && tempCleanupFailed) warnings += RestoreWarning.TEMP_FILE_CLEANUP
        oldEventIds.forEach { id ->
            try { scheduler.cancelAlert(id) } catch (error: Throwable) { if (error is CancellationException) throw error; warnings += RestoreWarning.ALARM_CLEANUP }
            try { scheduler.cancelExpiry(id) } catch (error: Throwable) { if (error is CancellationException) throw error; warnings += RestoreWarning.ALARM_CLEANUP }
            try { presentationStopper.stop(id) } catch (error: Throwable) { if (error is CancellationException) throw error; warnings += RestoreWarning.PRESENTATION_CLEANUP }
        }
        return try {
            val now = Instant.now(clock)
            val insideGate = coordinator as? ReminderCoordinatorInsideGate
            if (insideGate != null) insideGate.reconcileAllInsideGate(now, zoneIdProvider(), ReconcileCause.RESTORE)
            else coordinator.reconcileAll(now, zoneIdProvider(), ReconcileCause.RESTORE)
            if (warnings.isEmpty()) RestoreResult.Restored else RestoreResult.RestoredWithWarnings(warnings)
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            RestoreResult.RestoredWithWarnings(warnings + RestoreWarning.RECONCILE)
        }
    }

    private suspend fun read(uri: Uri): CarePillBackup = try {
        val bytes = contentResolver.openInputStream(uri)?.use(BackupPayloadBounds::read) ?: throw BackupException.Invalid()
        codec.decode(bytes.toString(Charsets.UTF_8))
    } catch (error: BackupException) {
        throw error
    } catch (_: Exception) {
        throw BackupException.Invalid()
    }

    private suspend fun snapshot(): CarePillBackup = CarePillBackup(
        exportedAtEpochMillis = Instant.now(clock).toEpochMilli(),
        members = database.memberDao().all().map(MemberEntity::toBackup),
        plans = database.planDao().all().map(MedicationPlanEntity::toBackup),
        reminderTimes = database.reminderTimeDao().all().map(ReminderTimeEntity::toBackup),
        doseEvents = database.doseEventDao().all().map(DoseEventEntity::toBackup),
    )

}

internal interface TempSnapshotStore {
    fun create(): File
    fun delete(file: File): Boolean
}

internal class FileTempSnapshotStore(private val directory: File) : TempSnapshotStore {
    override fun create(): File {
        if (!directory.exists() && !directory.mkdirs()) throw BackupException.Invalid()
        if (!directory.isDirectory) throw BackupException.Invalid()
        return File.createTempFile("carepill-restore-", ".carepill", directory)
    }

    override fun delete(file: File): Boolean = file.delete()
}

internal class BackupRestoreHooks(
    val onRollbackSnapshotCreated: (File) -> Unit = {},
    val afterTablesCleared: suspend () -> Unit = {},
)

internal object BackupPayloadBounds {
    const val MAX_BYTES = 10 * 1024 * 1024

    fun encoded(text: String): ByteArray = text.toByteArray(Charsets.UTF_8).also { bytes ->
        if (bytes.size > MAX_BYTES) throw BackupException.TooLarge()
    }

    fun read(input: InputStream): ByteArray = ByteArrayOutputStream().use { output ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size().toLong() + count > MAX_BYTES) throw BackupException.TooLarge()
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
}

private fun MemberEntity.toBackup() = MemberBackup(id, name, createdAt.toEpochMilli(), archivedAt?.toEpochMilli())
private fun MedicationPlanEntity.toBackup() = PlanBackup(id, memberId, medicineName, dosage, frequencyType, weekDays, startDate.toString(), endDate?.toString(), note, pausedDate?.toString(), archivedAt?.toEpochMilli(), createdAt.toEpochMilli(), updatedAt.toEpochMilli())
private fun ReminderTimeEntity.toBackup() = ReminderTimeBackup(id, planId, hour, minute)
private fun DoseEventEntity.toBackup() = DoseEventBackup(id, planId, reminderTimeId, scheduledAt.toEpochMilli(), lastAlertedAt?.toEpochMilli(), status, snoozedUntil?.toEpochMilli(), confirmedAt?.toEpochMilli(), manuallyRecordedAt?.toEpochMilli(), unableReason, memberNameSnapshot, medicineNameSnapshot, dosageSnapshot, noteSnapshot)
private fun MemberBackup.toEntity() = MemberEntity(id, name, Instant.ofEpochMilli(createdAtEpochMillis), archivedAtEpochMillis?.let(Instant::ofEpochMilli))
private fun PlanBackup.toEntity() = MedicationPlanEntity(id, memberId, medicineName, dosage, frequencyType, weekDays, LocalDate.parse(startDate), endDate?.let(LocalDate::parse), note, pausedDate?.let(LocalDate::parse), archivedAtEpochMillis?.let(Instant::ofEpochMilli), Instant.ofEpochMilli(createdAtEpochMillis), Instant.ofEpochMilli(updatedAtEpochMillis))
private fun ReminderTimeBackup.toEntity() = ReminderTimeEntity(id, planId, hour, minute)
private fun DoseEventBackup.toEntity() = DoseEventEntity(id, planId, reminderTimeId, Instant.ofEpochMilli(scheduledAtEpochMillis), lastAlertedAtEpochMillis?.let(Instant::ofEpochMilli), status, snoozedUntilEpochMillis?.let(Instant::ofEpochMilli), confirmedAtEpochMillis?.let(Instant::ofEpochMilli), manuallyRecordedAtEpochMillis?.let(Instant::ofEpochMilli), unableReason, memberNameSnapshot, medicineNameSnapshot, dosageSnapshot, noteSnapshot)
