package com.carepill.family.feature.settings.backup

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.data.local.CarePillDatabase
import com.carepill.family.data.local.DoseEventEntity
import com.carepill.family.data.local.MedicationPlanEntity
import com.carepill.family.data.local.MemberEntity
import com.carepill.family.data.local.ReminderTimeEntity
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.reminder.AlarmScheduler
import com.carepill.family.reminder.ApplyResult
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderCoordinator
import com.carepill.family.reminder.ScheduleResult
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupManagerTest {
    private lateinit var database: CarePillDatabase
    private lateinit var file: File
    private val scheduler = RecordingScheduler()
    private val coordinator = RecordingCoordinator()

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, CarePillDatabase::class.java).allowMainThreadQueries().build()
        file = File(context.cacheDir, "backup-manager-test.carepill")
    }

    @After fun tearDown() { database.close(); file.delete() }

    @Test fun export_then_restore_preserves_ids_snapshots_and_archived_data() = runTest {
        seed(archived = true)
        val manager = manager()
        manager.export(Uri.fromFile(file))
        database.doseEventDao().clear(); database.reminderTimeDao().clear(); database.planDao().clear(); database.memberDao().clear()

        assertEquals(RestoreResult.Restored, manager.restore(Uri.fromFile(file)))
        assertEquals(7L, database.memberDao().all().single().id)
        assertEquals(11L, database.planDao().all().single().id)
        assertEquals(13L, database.reminderTimeDao().all().single().id)
        assertEquals("饭后服用", database.doseEventDao().all().single().noteSnapshot)
        assertTrue(database.memberDao().all().single().archivedAt != null)
        assertTrue(database.planDao().all().single().archivedAt != null)
    }

    @Test fun invalid_restore_leaves_existing_rows_and_does_not_cancel_alarms() = runTest {
        seed(archived = false)
        file.writeText("not-json")

        val error = runCatching { manager().restore(Uri.fromFile(file)) }.exceptionOrNull()

        assertTrue(error is BackupException.Invalid)
        assertEquals(listOf(17L), database.doseEventDao().all().map { it.id })
        assertTrue(scheduler.cancelled.isEmpty())
    }

    private fun manager() = BackupManager(
        ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver,
        database,
        coordinator,
        scheduler,
    )

    private suspend fun seed(archived: Boolean) {
        val created = Instant.ofEpochMilli(1_700_000_000_000)
        val archivedAt = if (archived) Instant.ofEpochMilli(1_760_000_000_000) else null
        database.memberDao().insertAll(listOf(MemberEntity(7, "爸爸", created, archivedAt)))
        database.planDao().insertAll(listOf(MedicationPlanEntity(11, 7, "阿司匹林", "100mg", FrequencyType.DAILY, 0, LocalDate.parse("2026-01-01"), null, "饭后服用", LocalDate.parse("2026-08-20"), archivedAt, created, created)))
        database.reminderTimeDao().insertAll(listOf(ReminderTimeEntity(13, 11, 8, 30)))
        database.doseEventDao().insertAll(listOf(DoseEventEntity(17, 11, 13, Instant.ofEpochMilli(1_770_000_000_000), null, DoseStatus.TAKEN, null, Instant.ofEpochMilli(1_770_000_100_000), null, null, "爸爸", "阿司匹林", "100mg", "饭后服用")))
    }

    private class RecordingScheduler : AlarmScheduler {
        val cancelled = mutableListOf<Long>()
        override suspend fun scheduleAlert(eventId: Long, at: Instant) = ScheduleResult.Scheduled
        override suspend fun scheduleExpiry(eventId: Long, at: Instant) = ScheduleResult.Scheduled
        override suspend fun cancelAlert(eventId: Long) { cancelled += eventId }
        override suspend fun cancelExpiry(eventId: Long) { cancelled += eventId }
    }

    private class RecordingCoordinator : ReminderCoordinator {
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId) = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }
}
