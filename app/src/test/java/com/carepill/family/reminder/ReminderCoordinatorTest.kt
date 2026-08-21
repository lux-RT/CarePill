package com.carepill.family.reminder

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.core.model.UnableReason
import com.carepill.family.core.schedule.DefaultReminderStateMachine
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.core.schedule.DefaultScheduleCalculator
import com.carepill.family.data.CarePillRepository
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderCoordinatorTest {
    private val now = Instant.parse("2026-08-20T00:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun reconcile_creates_one_future_event_for_each_stored_reminder_time() = runTest {
        val repo = FakeRepository(plan(times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))))
        val scheduler = FakeScheduler()
        val coordinator = coordinator(repo, scheduler)

        coordinator.reconcilePlan(3, now, zone)

        assertEquals(listOf(11L, 12L), repo.events.filter { it.status == DoseStatus.SCHEDULED }.map { it.reminderTimeId })
        assertEquals(
            listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)),
            repo.events.filter { it.status == DoseStatus.SCHEDULED }.map { it.scheduledAt.atZone(zone).toLocalTime() },
        )
        assertEquals(listOf("妈妈", "妈妈"), repo.events.map { it.memberNameSnapshot })
        assertEquals(2, scheduler.alerts.size)
    }

    @Test
    fun repeated_reconcile_replaces_pending_events_without_duplicates() = runTest {
        val repo = FakeRepository(plan(times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))))
        val scheduler = FakeScheduler()
        val coordinator = coordinator(repo, scheduler)

        coordinator.reconcilePlan(3, now, zone)
        val firstIds = repo.events.map { it.id }
        coordinator.reconcilePlan(3, now, zone)

        val current = repo.events.filter { it.status == DoseStatus.SCHEDULED }
        assertEquals(2, current.size)
        assertTrue(firstIds.none { id -> current.any { it.id == id } })
        assertEquals(2, scheduler.cancelledAlerts.size)
        assertEquals(4, scheduler.alerts.size)
    }

    @Test
    fun reconcile_cancels_stale_replaceable_events_and_retains_ringing_history() = runTest {
        val repo = FakeRepository(plan(times = listOf(LocalTime.of(9, 0))))
        val scheduled = event(id = 40, status = DoseStatus.SCHEDULED, reminderTimeId = 11)
        val snoozed = event(id = 41, status = DoseStatus.SNOOZED, reminderTimeId = 12)
        val ringing = event(id = 42, status = DoseStatus.RINGING, reminderTimeId = 11)
        repo.events += listOf(scheduled, snoozed, ringing)
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).reconcilePlan(3, now, zone)

        assertEquals(setOf(40L, 41L), scheduler.cancelledAlerts.toSet())
        assertEquals(setOf(40L, 41L), scheduler.cancelledExpiries.toSet())
        assertEquals(DoseStatus.RINGING, repo.events.single { it.id == 42L }.status)
        assertEquals(1, repo.events.count { it.status == DoseStatus.SCHEDULED })
        assertEquals(11L, repo.events.single { it.status == DoseStatus.SCHEDULED }.reminderTimeId)
    }

    @Test
    fun pausing_today_cancels_replaceable_events_marks_them_paused_and_builds_next_day() = runTest {
        val repo = FakeRepository(plan(times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))))
        repo.events += listOf(
            event(id = 40, status = DoseStatus.SCHEDULED, reminderTimeId = 11),
            event(id = 41, status = DoseStatus.SNOOZED, reminderTimeId = 12),
            event(id = 42, status = DoseStatus.RINGING, reminderTimeId = 11),
        )
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).pauseToday(3, LocalDate.of(2026, 8, 20), now, zone)

        assertEquals(LocalDate.of(2026, 8, 20), repo.currentPlan!!.pausedDate)
        assertTrue(repo.events.filter { it.id in setOf(40L, 41L) }.all { it.status == DoseStatus.PAUSED_TODAY })
        assertEquals(DoseStatus.RINGING, repo.events.single { it.id == 42L }.status)
        assertEquals(setOf(40L, 41L), scheduler.cancelledAlerts.toSet())
        assertEquals(setOf(40L, 41L), scheduler.cancelledExpiries.toSet())
        assertEquals(
            setOf(LocalDate.of(2026, 8, 21)),
            repo.events.filter { it.status == DoseStatus.SCHEDULED }.map { it.scheduledAt.atZone(zone).toLocalDate() }.toSet(),
        )
    }

    @Test
    fun resuming_today_clears_pause_and_rebuilds_from_the_current_time() = runTest {
        val repo = FakeRepository(plan(pausedDate = LocalDate.of(2026, 8, 20)))
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).resumeToday(3, now, zone)

        assertNull(repo.currentPlan!!.pausedDate)
        assertEquals(LocalDate.of(2026, 8, 21), repo.events.single().scheduledAt.atZone(zone).toLocalDate())
    }

    @Test
    fun unavailable_schedule_persists_reason_and_keeps_one_later_occurrence_without_recursing() = runTest {
        val repo = FakeRepository(plan())
        val scheduler = FakeScheduler(alertResult = ScheduleResult.Unavailable(UnableReason.EXACT_ALARM_PERMISSION))

        coordinator(repo, scheduler).reconcilePlan(3, now, zone)

        val unable = repo.events.single { it.status == DoseStatus.UNABLE_TO_NOTIFY }
        val future = repo.events.single { it.status == DoseStatus.SCHEDULED }
        assertEquals(UnableReason.EXACT_ALARM_PERMISSION, unable.unableReason)
        assertTrue(future.scheduledAt > unable.scheduledAt)
        assertEquals(1, scheduler.alerts.size)
    }

    @Test
    fun apply_persists_transition_before_scheduling_its_effects() = runTest {
        val repo = FakeRepository(plan())
        val original = event(id = 40, status = DoseStatus.SCHEDULED, reminderTimeId = 11)
        repo.events += original
        val scheduler = FakeScheduler(onScheduleExpiry = { assertEquals(DoseStatus.RINGING, repo.events.single().status) })

        coordinator(repo, scheduler).apply(40, DoseAction.Alert, now, zone)

        assertEquals(now.plusSeconds(30 * 60), scheduler.expiries.single().second)
        assertEquals(DoseStatus.RINGING, repo.events.single().status)
    }

    @Test
    fun snooze_schedules_its_new_alert_time_not_the_original_scheduled_time() = runTest {
        val repo = FakeRepository(plan())
        repo.events += event(id = 40, status = DoseStatus.RINGING, reminderTimeId = 11)
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).apply(40, DoseAction.Snooze(10), now, zone)

        assertEquals(now.plusSeconds(10 * 60), scheduler.alerts.single().second)
        assertEquals(DoseStatus.SNOOZED, repo.events.single().status)
    }

    @Test
    fun take_cancels_the_current_alert_and_rebuilds_the_next_occurrence() = runTest {
        val repo = FakeRepository(plan())
        repo.events += event(id = 40, status = DoseStatus.RINGING, reminderTimeId = 11)
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).apply(40, DoseAction.Take, now, zone)

        assertEquals(DoseStatus.TAKEN, repo.events.single { it.id == 40L }.status)
        assertEquals(listOf(40L), scheduler.cancelledAlerts)
        assertEquals(listOf(40L), scheduler.cancelledExpiries)
        assertEquals(1, repo.events.count { it.status == DoseStatus.SCHEDULED })
    }

    @Test
    fun expiry_cancels_the_current_alert_and_rebuilds_the_next_occurrence() = runTest {
        val repo = FakeRepository(plan())
        repo.events += event(id = 40, status = DoseStatus.RINGING, reminderTimeId = 11)
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).apply(40, DoseAction.Expire, now, zone)

        assertEquals(DoseStatus.MISSED, repo.events.single { it.id == 40L }.status)
        assertEquals(listOf(40L), scheduler.cancelledAlerts)
        assertEquals(listOf(40L), scheduler.cancelledExpiries)
        assertEquals(1, repo.events.count { it.status == DoseStatus.SCHEDULED })
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun concurrent_take_and_expire_allow_only_one_transition_and_effect_set() = runTest {
        val repo = FakeRepository(plan())
        repo.events += event(id = 40, status = DoseStatus.RINGING, reminderTimeId = 11)
        val scheduler = BlockingScheduler()
        val coordinator = coordinator(repo, scheduler)

        val take = async { coordinator.apply(40, DoseAction.Take, now, zone) }
        scheduler.firstCancellation.await()
        val expire = async { coordinator.apply(40, DoseAction.Expire, now, zone) }
        runCurrent()

        assertEquals(1, scheduler.cancelledAlerts.size)
        scheduler.allowFirstTransition.complete(Unit)
        val results = listOf(take.await(), expire.await())

        assertEquals(DoseStatus.TAKEN, repo.events.single { it.id == 40L }.status)
        assertEquals(1, results.count { it is ApplyResult.Applied })
        assertEquals(1, scheduler.cancelledExpiries.size)
    }

    @Test
    fun stale_or_missing_alert_result_never_starts_presentation() = runTest {
        val repo = FakeRepository(plan())
        repo.events += event(id = 40, status = DoseStatus.TAKEN, reminderTimeId = 11)
        val coordinator = coordinator(repo, FakeScheduler())
        val permission = PermissionSnapshot(notifications = true, exactAlarms = true, fullScreen = true)

        val stale = coordinator.apply(40, DoseAction.Alert, now, zone)
        val missing = coordinator.apply(99, DoseAction.Alert, now, zone)

        assertFalse(ReminderPresentationPolicy.shouldStartForAlert(stale, permission))
        assertFalse(ReminderPresentationPolicy.shouldStartForAlert(missing, permission))
    }

    @Test
    fun reconcile_missing_or_archived_plan_removes_only_replaceable_events() = runTest {
        val repo = FakeRepository(null)
        repo.events += listOf(
            event(id = 40, status = DoseStatus.SCHEDULED, reminderTimeId = 11),
            event(id = 41, status = DoseStatus.RINGING, reminderTimeId = 11),
        )
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).reconcilePlan(3, now, zone)

        assertEquals(listOf(40L), scheduler.cancelledAlerts)
        assertEquals(listOf(40L), scheduler.cancelledExpiries)
        assertEquals(listOf(41L), repo.events.map { it.id })
    }

    @Test
    fun stop_plan_cancels_ringing_alarms_marks_event_paused_and_stops_presentation() = runTest {
        val repo = FakeRepository(plan())
        repo.events += event(id = 40, status = DoseStatus.RINGING, reminderTimeId = 11)
        val scheduler = FakeScheduler()
        val stopped = mutableListOf<Long>()
        val coordinator = DefaultReminderCoordinator(
            repo,
            DefaultScheduleCalculator(),
            DefaultReminderStateMachine(),
            scheduler,
            ReminderPresentationStopper { stopped += it },
        )

        coordinator.stopPlan(3, now)

        assertEquals(DoseStatus.PAUSED_TODAY, repo.events.single().status)
        assertEquals(listOf(40L), scheduler.cancelledAlerts)
        assertEquals(listOf(40L), scheduler.cancelledExpiries)
        assertEquals(listOf(40L), stopped)
    }

    @Test
    fun reconcile_all_uses_active_plans_in_id_order() = runTest {
        val first = plan(id = 8, times = listOf(LocalTime.of(9, 0)))
        val second = plan(id = 3, times = listOf(LocalTime.of(8, 0)))
        val repo = FakeRepository(null, active = listOf(first, second))
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).reconcileAll(now, zone, ReconcileCause.BOOT)

        assertEquals(listOf(3L, 8L), repo.replacedPlanIds)
        assertEquals(2, scheduler.alerts.size)
    }

    private fun coordinator(repo: FakeRepository, scheduler: AlarmScheduler): ReminderCoordinator =
        DefaultReminderCoordinator(repo, DefaultScheduleCalculator(), DefaultReminderStateMachine(), scheduler)

    private fun plan(
        id: Long = 3,
        times: List<LocalTime> = listOf(LocalTime.of(8, 0)),
        pausedDate: LocalDate? = null,
    ) = MedicationPlan(
        id = id,
        memberId = 1,
        memberName = "妈妈",
        medicineName = "阿司匹林",
        dosage = "1片",
        times = times,
        frequency = FrequencyType.DAILY,
        weekDays = emptySet(),
        startDate = LocalDate.of(2026, 8, 1),
        endDate = null,
        note = "饭后服用",
        pausedDate = pausedDate,
    )

    private fun event(
        id: Long,
        status: DoseStatus,
        reminderTimeId: Long,
    ) = DoseEvent(
        id = id,
        planId = 3,
        reminderTimeId = reminderTimeId,
        scheduledAt = now.plusSeconds(8 * 60 * 60),
        lastAlertedAt = null,
        status = status,
        snoozedUntil = if (status == DoseStatus.SNOOZED) now.plusSeconds(10 * 60) else null,
        confirmedAt = null,
        manuallyRecordedAt = null,
        unableReason = null,
        memberNameSnapshot = "妈妈",
        medicineNameSnapshot = "阿司匹林",
        dosageSnapshot = "1片",
        noteSnapshot = "饭后服用",
    )

    private class FakeRepository(
        plan: MedicationPlan?,
        private val active: List<MedicationPlan> = plan?.let(::listOf).orEmpty(),
    ) : CarePillRepository {
        var currentPlan: MedicationPlan? = plan
        val events = mutableListOf<DoseEvent>()
        val replacedPlanIds = mutableListOf<Long>()
        private var nextId = 100L

        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = emptyFlow()
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> = emptyFlow()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long = error("unused")
        override suspend fun archivePlan(planId: Long, at: Instant) = error("unused")
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) {
            currentPlan = currentPlan?.copy(pausedDate = date)
        }
        override suspend fun activePlans(): List<MedicationPlan> = active
        override suspend fun plan(planId: Long): MedicationPlan? =
            currentPlan?.takeIf { it.id == planId } ?: active.firstOrNull { it.id == planId }
        override suspend fun event(eventId: Long): DoseEvent? = events.firstOrNull { it.id == eventId }
        override suspend fun saveEvent(event: DoseEvent): Long {
            val saved = if (event.id == 0L) event.copy(id = nextId++) else event
            events.removeAll { it.id == saved.id }
            events += saved
            return saved.id
        }
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> =
            events.filter { it.planId == planId && it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.RINGING, DoseStatus.SNOOZED) }
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> =
            plan(planId)?.times?.sorted()?.mapIndexed { index, time ->
                ReminderTimeSlot(id = 11L + index, planId = planId, time = time)
            }.orEmpty()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> {
            replacedPlanIds += planId
            this.events.removeAll { it.planId == planId && it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED) }
            return events.map { event -> event.copy(id = nextId++).also(this.events::add) }
        }
    }

    private class FakeScheduler(
        private val alertResult: ScheduleResult = ScheduleResult.Scheduled,
        private val expiryResult: ScheduleResult = ScheduleResult.Scheduled,
        private val onScheduleExpiry: (() -> Unit)? = null,
    ) : AlarmScheduler {
        val alerts = mutableListOf<Pair<Long, Instant>>()
        val expiries = mutableListOf<Pair<Long, Instant>>()
        val cancelledAlerts = mutableListOf<Long>()
        val cancelledExpiries = mutableListOf<Long>()

        override suspend fun scheduleAlert(eventId: Long, at: Instant): ScheduleResult {
            alerts += eventId to at
            return alertResult
        }
        override suspend fun scheduleExpiry(eventId: Long, at: Instant): ScheduleResult {
            onScheduleExpiry?.invoke()
            expiries += eventId to at
            return expiryResult
        }
        override suspend fun cancelAlert(eventId: Long) { cancelledAlerts += eventId }
        override suspend fun cancelExpiry(eventId: Long) { cancelledExpiries += eventId }
    }

    private class BlockingScheduler : AlarmScheduler {
        val firstCancellation = CompletableDeferred<Unit>()
        val allowFirstTransition = CompletableDeferred<Unit>()
        val cancelledAlerts = mutableListOf<Long>()
        val cancelledExpiries = mutableListOf<Long>()

        override suspend fun scheduleAlert(eventId: Long, at: Instant) = ScheduleResult.Scheduled
        override suspend fun scheduleExpiry(eventId: Long, at: Instant) = ScheduleResult.Scheduled
        override suspend fun cancelAlert(eventId: Long) {
            cancelledAlerts += eventId
            if (cancelledAlerts.size == 1) {
                firstCancellation.complete(Unit)
                allowFirstTransition.await()
            }
        }
        override suspend fun cancelExpiry(eventId: Long) {
            cancelledExpiries += eventId
        }
    }
}
