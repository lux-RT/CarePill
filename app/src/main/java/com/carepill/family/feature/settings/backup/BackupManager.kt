package com.carepill.family.feature.settings.backup

import android.content.ContentResolver
import android.net.Uri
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
    data object RestoredWithWarning : RestoreResult
}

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
    private val hooks: BackupRestoreHooks = BackupRestoreHooks(),
) {
    suspend fun preview(uri: Uri): BackupPreview = read(uri).let { backup ->
        BackupPreview(Instant.ofEpochMilli(backup.exportedAtEpochMillis), backup.members.size, backup.plans.size, backup.doseEvents.size)
    }

    suspend fun export(uri: Uri) {
        val text = codec.encode(database.withTransaction { snapshot() })
        val bytes = BackupPayloadBounds.encoded(text)
        contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: throw BackupException.Invalid()
    }

    suspend fun restore(uri: Uri): RestoreResult = operationGate.exclusive { restoreInsideGate(uri) }

    private suspend fun restoreInsideGate(uri: Uri): RestoreResult {
        val backup = read(uri) // No mutation or alarm cancellation before fully decoding and validating.
        val oldEventIds = database.doseEventDao().all().map { it.id }
        val rollbackSnapshot = File.createTempFile("carepill-restore-", ".carepill")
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
        } finally {
            rollbackSnapshot.delete()
        }
        var warning = false
        oldEventIds.forEach { id ->
            try { scheduler.cancelAlert(id) } catch (error: Throwable) { if (error is CancellationException) throw error; warning = true }
            try { scheduler.cancelExpiry(id) } catch (error: Throwable) { if (error is CancellationException) throw error; warning = true }
            try { presentationStopper.stop(id) } catch (error: Throwable) { if (error is CancellationException) throw error; warning = true }
        }
        return try {
            val now = Instant.now(clock)
            val insideGate = coordinator as? ReminderCoordinatorInsideGate
            if (insideGate != null) insideGate.reconcileAllInsideGate(now, zoneIdProvider(), ReconcileCause.RESTORE)
            else coordinator.reconcileAll(now, zoneIdProvider(), ReconcileCause.RESTORE)
            if (warning) RestoreResult.RestoredWithWarning else RestoreResult.Restored
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            RestoreResult.RestoredWithWarning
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
