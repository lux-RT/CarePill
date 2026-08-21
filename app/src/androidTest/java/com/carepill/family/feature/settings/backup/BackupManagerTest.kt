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
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.AlarmScheduler
import com.carepill.family.reminder.ApplyResult
import com.carepill.family.reminder.DefaultReminderCoordinator
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderCoordinator
import com.carepill.family.reminder.ReminderOperationGate
import com.carepill.family.reminder.ScheduleResult
import com.carepill.family.core.schedule.DefaultReminderStateMachine
import com.carepill.family.core.schedule.DefaultScheduleCalculator
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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

    @Test fun room_failure_after_clear_rolls_back_and_cleans_private_snapshot() = runTest {
        seed(archived = false)
        manager().export(Uri.fromFile(file))
        val before = database.doseEventDao().all()
        var snapshot: File? = null
        val error = runCatching {
            manager(
                hooks = BackupRestoreHooks(
                    onRollbackSnapshotCreated = { path ->
                        snapshot = path
                        assertTrue(path.exists())
                    },
                    afterTablesCleared = { error("injected transaction failure") },
                ),
            ).restore(Uri.fromFile(file))
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertEquals(before, database.doseEventDao().all())
        assertTrue(snapshot != null)
        assertEquals(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, snapshot!!.parentFile)
        assertFalse(snapshot!!.exists())
    }

    @Test fun successful_restore_cleans_private_snapshot() = runTest {
        seed(archived = false)
        manager().export(Uri.fromFile(file))
        var snapshot: File? = null

        assertEquals(
            RestoreResult.Restored,
            manager(hooks = BackupRestoreHooks(onRollbackSnapshotCreated = { path ->
                snapshot = path
                assertTrue(path.exists())
            })).restore(Uri.fromFile(file)),
        )

        assertTrue(snapshot != null)
        assertFalse(snapshot!!.exists())
    }

    @Test fun post_commit_cleanup_continues_after_alarm_and_presentation_failures() = runTest {
        seed(archived = false)
        manager().export(Uri.fromFile(file))
        val failures = RecordingScheduler(failAlertCancellation = true)
        val stopped = mutableListOf<Long>()
        val result = manager(
            scheduler = failures,
            presentationStopper = com.carepill.family.reminder.ReminderPresentationStopper {
                stopped += it
                error("injected presentation failure")
            },
        ).restore(Uri.fromFile(file))

        assertEquals(RestoreResult.RestoredWithWarnings(setOf(RestoreWarning.ALARM_CLEANUP, RestoreWarning.PRESENTATION_CLEANUP)), result)
        assertEquals(listOf(17L), failures.cancelledExpiry)
        assertEquals(listOf(17L), stopped)
        assertEquals(listOf(ReconcileCause.RESTORE), coordinator.causes)
    }

    @Test fun reconcile_failure_is_reported_with_restore_cause() = runTest {
        seed(archived = false)
        manager().export(Uri.fromFile(file))
        val failingCoordinator = RecordingCoordinator(failReconcile = true)

        assertEquals(RestoreResult.RestoredWithWarnings(setOf(RestoreWarning.RECONCILE)), manager(coordinator = failingCoordinator).restore(Uri.fromFile(file)))
        assertEquals(listOf(ReconcileCause.RESTORE), failingCoordinator.causes)
    }

    @Test fun coordinator_operations_wait_for_restore_gate_without_nested_deadlock() = runTest {
        seed(archived = false)
        manager().export(Uri.fromFile(file))
        val gate = ReminderOperationGate()
        val reachedClear = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val repository = GateRepository()
        val defaultCoordinator = DefaultReminderCoordinator(
            repository,
            DefaultScheduleCalculator(),
            DefaultReminderStateMachine(),
            RecordingScheduler(),
            operationGate = gate,
        )
        val restore = async {
            manager(
                coordinator = defaultCoordinator,
                operationGate = gate,
                hooks = BackupRestoreHooks(afterTablesCleared = {
                    reachedClear.complete(Unit)
                    release.await()
                }),
            ).restore(Uri.fromFile(file))
        }
        reachedClear.await()
        val apply = async { defaultCoordinator.apply(999L, DoseAction.Alert, Instant.now(), ZoneId.of("UTC")) }
        val reconcile = async { defaultCoordinator.reconcilePlan(999L, Instant.now(), ZoneId.of("UTC")) }
        kotlinx.coroutines.yield()

        assertFalse(repository.entered)
        release.complete(Unit)
        withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000) {
                restore.await()
                apply.await()
                reconcile.await()
            }
        }
        assertTrue(repository.entered)
    }

    @Test fun committed_restore_reports_temp_cleanup_failure() = runTest {
        seed(archived = false)
        manager().export(Uri.fromFile(file))
        var snapshot: File? = null
        val store = object : TempSnapshotStore {
            private val delegate = FileTempSnapshotStore(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir)
            override fun create(): File = delegate.create().also { snapshot = it }
            override fun delete(file: File): Boolean = false
        }

        assertEquals(
            RestoreResult.RestoredWithWarnings(setOf(RestoreWarning.TEMP_FILE_CLEANUP)),
            manager(tempSnapshotStore = store).restore(Uri.fromFile(file)),
        )
        snapshot?.delete()
    }

    private fun manager(
        coordinator: ReminderCoordinator = this.coordinator,
        scheduler: AlarmScheduler = this.scheduler,
        presentationStopper: com.carepill.family.reminder.ReminderPresentationStopper = com.carepill.family.reminder.ReminderPresentationStopper { },
        operationGate: ReminderOperationGate = ReminderOperationGate(),
        tempSnapshotStore: TempSnapshotStore = FileTempSnapshotStore(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir),
        hooks: BackupRestoreHooks = BackupRestoreHooks(),
    ) = BackupManager(
        ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver,
        database,
        coordinator,
        scheduler,
        presentationStopper,
        operationGate = operationGate,
        tempSnapshotStore = tempSnapshotStore,
        hooks = hooks,
    )

    private suspend fun seed(archived: Boolean) {
        val created = Instant.ofEpochMilli(1_700_000_000_000)
        val archivedAt = if (archived) Instant.ofEpochMilli(1_760_000_000_000) else null
        database.memberDao().insertAll(listOf(MemberEntity(7, "爸爸", created, archivedAt)))
        database.planDao().insertAll(listOf(MedicationPlanEntity(11, 7, "阿司匹林", "100mg", FrequencyType.DAILY, 0, LocalDate.parse("2026-01-01"), null, "饭后服用", LocalDate.parse("2026-08-20"), archivedAt, created, created)))
        database.reminderTimeDao().insertAll(listOf(ReminderTimeEntity(13, 11, 8, 30)))
        database.doseEventDao().insertAll(listOf(DoseEventEntity(17, 11, 13, Instant.ofEpochMilli(1_770_000_000_000), null, DoseStatus.TAKEN, null, Instant.ofEpochMilli(1_770_000_100_000), null, null, "爸爸", "阿司匹林", "100mg", "饭后服用")))
    }

    private class RecordingScheduler(private val failAlertCancellation: Boolean = false) : AlarmScheduler {
        val cancelled = mutableListOf<Long>()
        val cancelledExpiry = mutableListOf<Long>()
        override suspend fun scheduleAlert(eventId: Long, at: Instant) = ScheduleResult.Scheduled
        override suspend fun scheduleExpiry(eventId: Long, at: Instant) = ScheduleResult.Scheduled
        override suspend fun cancelAlert(eventId: Long) {
            if (failAlertCancellation) error("injected alarm failure")
            cancelled += eventId
        }
        override suspend fun cancelExpiry(eventId: Long) {
            cancelled += eventId
            cancelledExpiry += eventId
        }
    }

    private class RecordingCoordinator(private val failReconcile: Boolean = false) : ReminderCoordinator {
        val causes = mutableListOf<ReconcileCause>()
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId) = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) {
            causes += cause
            if (failReconcile) error("injected reconcile failure")
        }
    }

    private class GateRepository : CarePillRepository {
        var entered = false
        private fun enter() { entered = true }
        override fun observeHome(now: Instant, zoneId: ZoneId) = kotlinx.coroutines.flow.emptyFlow<List<HomePlan>>()
        override fun observeRecords(range: InstantRange, memberId: Long?) = kotlinx.coroutines.flow.emptyFlow<List<DoseEvent>>()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long { enter(); return 0 }
        override suspend fun archivePlan(planId: Long, at: Instant) { enter() }
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) { enter() }
        override suspend fun activePlans(): List<MedicationPlan> { enter(); return emptyList() }
        override suspend fun plan(planId: Long): MedicationPlan? { enter(); return null }
        override suspend fun event(eventId: Long): DoseEvent? { enter(); return null }
        override suspend fun saveEvent(event: DoseEvent): Long { enter(); return 0 }
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> { enter(); return emptyList() }
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> { enter(); return emptyList() }
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> { enter(); return emptyList() }
    }
}
