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
import com.carepill.family.core.schedule.DefaultScheduleCalculator
import com.carepill.family.data.CarePillRepository
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemReconciliationTest {
    private val now = Instant.parse("2026-08-20T00:00:00Z")
    private val zone = ZoneId.of("UTC")

    @Test fun boot_within_thirty_minutes_alerts_same_event_immediately() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now.minusSeconds(20 * 60)) }
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).reconcileAll(now, zone, ReconcileCause.BOOT)

        assertEquals(now, scheduler.alerts.single().second)
        assertEquals(DoseStatus.SCHEDULED, repo.events.single { it.id == 1L }.status)
    }

    @Test fun boot_at_thirty_minutes_alerts_same_event_immediately() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now.minusSeconds(30 * 60)) }
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).reconcileAll(now, zone, ReconcileCause.BOOT)

        assertEquals(now, scheduler.alerts.single().second)
    }

    @Test fun boot_after_thirty_minutes_marks_device_off_not_missed() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now.minusSeconds(31 * 60)) }

        coordinator(repo, FakeScheduler()).reconcileAll(now, zone, ReconcileCause.BOOT)

        val old = repo.events.single { it.id == 1L }
        assertEquals(DoseStatus.UNABLE_TO_NOTIFY, old.status)
        assertEquals(UnableReason.DEVICE_OFF, old.unableReason)
        assertTrue(repo.events.any { it.status == DoseStatus.SCHEDULED })
    }

    @Test fun missing_permission_wins_over_device_off() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now.minusSeconds(31 * 60)) }
        val permission = ReminderPermissionProvider { PermissionSnapshot(false, false, false) }

        coordinator(repo, FakeScheduler(), permission).reconcileAll(now, zone, ReconcileCause.BOOT)

        assertEquals(UnableReason.NOTIFICATION_PERMISSION, repo.events.single { it.id == 1L }.unableReason)
    }

    @Test fun apply_alert_with_missing_permission_is_unable_not_ringing() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now) }
        val permission = ReminderPermissionProvider { PermissionSnapshot(true, false, false) }

        coordinator(repo, FakeScheduler(), permission).apply(1, com.carepill.family.core.schedule.DoseAction.Alert, now, zone)

        val event = repo.events.single { it.id == 1L }
        assertEquals(DoseStatus.UNABLE_TO_NOTIFY, event.status)
        assertEquals(UnableReason.EXACT_ALARM_PERMISSION, event.unableReason)
    }

    @Test fun full_screen_missing_keeps_notification_fallback() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now) }
        val permission = ReminderPermissionProvider { PermissionSnapshot(true, true, false) }

        coordinator(repo, FakeScheduler(), permission).apply(1, com.carepill.family.core.schedule.DoseAction.Alert, now, zone)

        assertEquals(DoseStatus.RINGING, repo.events.single { it.id == 1L }.status)
    }

    @Test fun ringing_before_expiry_reschedules_expiry() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.RINGING, now.minusSeconds(60), lastAlertedAt = now.minusSeconds(60)) }
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).reconcileAll(now, zone, ReconcileCause.TIME_CHANGED)

        assertEquals(now.plusSeconds(29 * 60), scheduler.expiries.single().second)
        assertEquals(DoseStatus.RINGING, repo.events.single { it.id == 1L }.status)
    }

    @Test fun ringing_after_expiry_becomes_missed() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.RINGING, now.minusSeconds(31 * 60), lastAlertedAt = now.minusSeconds(31 * 60)) }

        coordinator(repo, FakeScheduler()).reconcileAll(now, zone, ReconcileCause.TIME_CHANGED)

        assertEquals(DoseStatus.MISSED, repo.events.single { it.id == 1L }.status)
    }

    @Test fun time_change_overdue_event_is_scheduling_error_not_missed() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now.minusSeconds(1)) }

        coordinator(repo, FakeScheduler()).reconcileAll(now, zone, ReconcileCause.TIME_CHANGED)

        val old = repo.events.single { it.id == 1L }
        assertEquals(DoseStatus.UNABLE_TO_NOTIFY, old.status)
        assertEquals(UnableReason.SCHEDULING_ERROR, old.unableReason)
    }

    @Test fun future_snooze_keeps_its_absolute_deadline() = runTest {
        val until = now.plusSeconds(10 * 60)
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SNOOZED, now.minusSeconds(60)).copy(snoozedUntil = until) }
        val scheduler = FakeScheduler()

        coordinator(repo, scheduler).reconcileAll(now, ZoneId.of("Asia/Shanghai"), ReconcileCause.TIMEZONE_CHANGED)

        assertEquals(1L, scheduler.alerts.single().first)
        assertEquals(until, scheduler.alerts.single().second)
        assertEquals(DoseStatus.SNOOZED, repo.events.single { it.id == 1L }.status)
        assertEquals(1, repo.events.count { it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED, DoseStatus.RINGING) })
    }

    @Test fun timezone_change_recomputes_future_local_slot_without_changing_history() = runTest {
        val historyAt = Instant.parse("2026-08-19T08:00:00Z")
        val staleFuture = Instant.parse("2026-08-20T08:00:00Z")
        val repo = FakeRepository().also {
            it.events += it.event(1, DoseStatus.MISSED, historyAt)
            it.events += it.event(2, DoseStatus.SCHEDULED, staleFuture)
        }

        coordinator(repo, FakeScheduler()).reconcileAll(now, ZoneId.of("Asia/Shanghai"), ReconcileCause.TIMEZONE_CHANGED)

        assertEquals(historyAt, repo.events.single { it.id == 1L }.scheduledAt)
        assertTrue(repo.events.single { it.status == DoseStatus.SCHEDULED }.scheduledAt != staleFuture)
    }

    @Test fun scheduler_unavailable_is_finalized_with_its_reason() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SCHEDULED, now.minusSeconds(1)) }

        coordinator(repo, FakeScheduler(ScheduleResult.Unavailable(UnableReason.SCHEDULING_ERROR))).reconcileAll(now, zone, ReconcileCause.BOOT)

        assertEquals(UnableReason.SCHEDULING_ERROR, repo.events.single { it.id == 1L }.unableReason)
    }

    @Test fun overdue_one_slot_keeps_other_slot_as_one_future_event() = runTest {
        val repo = FakeRepository(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))).also {
            it.events += it.event(1, DoseStatus.SCHEDULED, now.minusSeconds(31 * 60))
        }

        coordinator(repo, FakeScheduler()).reconcileAll(now, zone, ReconcileCause.BOOT)

        assertEquals(UnableReason.DEVICE_OFF, repo.events.single { it.id == 1L }.unableReason)
        assertEquals(listOf(11L, 12L), repo.events.filter { it.status == DoseStatus.SCHEDULED }.mapNotNull { it.reminderTimeId }.sorted())
    }

    @Test fun repeated_reconciliation_does_not_duplicate_active_slots() = runTest {
        val repo = FakeRepository().also { it.events += it.event(1, DoseStatus.SNOOZED, now.minusSeconds(1)).copy(snoozedUntil = now.plusSeconds(60)) }
        val coordinator = coordinator(repo, FakeScheduler())

        coordinator.reconcileAll(now, zone, ReconcileCause.TIME_CHANGED)
        coordinator.reconcileAll(now, zone, ReconcileCause.TIME_CHANGED)

        assertEquals(1, repo.events.count { it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED, DoseStatus.RINGING) })
    }

    @Test fun restore_keeps_only_newest_ringing_event_per_slot() = runTest {
        val repo = FakeRepository().also {
            it.events += it.event(10, DoseStatus.RINGING, now.minusSeconds(5 * 60), now.minusSeconds(5 * 60))
            it.events += it.event(20, DoseStatus.RINGING, now.minusSeconds(2 * 60), now.minusSeconds(2 * 60))
        }
        val scheduler = FakeScheduler()
        val stopped = mutableListOf<Long>()
        val coordinator = coordinator(repo, scheduler, stopper = ReminderPresentationStopper { stopped += it })

        coordinator.reconcileAll(now, zone, ReconcileCause.RESTORE)
        assertEquals(listOf(20L), scheduler.expiries.map { it.first })
        scheduler.expiries.clear()
        coordinator.reconcileAll(now, zone, ReconcileCause.RESTORE)

        val winner = repo.events.single { it.id == 20L }
        val loser = repo.events.single { it.id == 10L }
        assertEquals(DoseStatus.RINGING, winner.status)
        assertEquals(DoseStatus.UNABLE_TO_NOTIFY, loser.status)
        assertEquals(UnableReason.SCHEDULING_ERROR, loser.unableReason)
        assertEquals(listOf(20L), scheduler.expiries.map { it.first })
        assertEquals(listOf(10L), stopped)
        assertEquals(1, repo.events.count { it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED, DoseStatus.RINGING) })
    }

    @Test fun restore_breaks_ringing_slot_ties_by_highest_id() = runTest {
        val alertedAt = now.minusSeconds(2 * 60)
        val repo = FakeRepository().also {
            it.events += it.event(10, DoseStatus.RINGING, alertedAt, alertedAt)
            it.events += it.event(20, DoseStatus.RINGING, alertedAt, alertedAt)
        }

        coordinator(repo, FakeScheduler()).reconcileAll(now, zone, ReconcileCause.RESTORE)

        assertEquals(DoseStatus.UNABLE_TO_NOTIFY, repo.events.single { it.id == 10L }.status)
        assertEquals(DoseStatus.RINGING, repo.events.single { it.id == 20L }.status)
    }

    private fun coordinator(
        repo: FakeRepository,
        scheduler: AlarmScheduler,
        permission: ReminderPermissionProvider = ReminderPermissionProvider.Healthy,
        stopper: ReminderPresentationStopper = ReminderPresentationStopper { },
    ) = DefaultReminderCoordinator(
        repo,
        DefaultScheduleCalculator(),
        DefaultReminderStateMachine(),
        scheduler,
        presentationStopper = stopper,
        permissionProvider = permission,
    )

    private class FakeRepository(times: List<LocalTime> = listOf(LocalTime.of(8, 0))) : CarePillRepository {
        private val plan = MedicationPlan(3, 1, "妈妈", "药", "1片", times, FrequencyType.DAILY, emptySet(), LocalDate.of(2026, 8, 1), null, "", null)
        val events = mutableListOf<DoseEvent>()
        private var nextId = 10L
        fun event(id: Long, status: DoseStatus, at: Instant, lastAlertedAt: Instant? = null) = DoseEvent(id, 3, 11, at, lastAlertedAt, status, if (status == DoseStatus.SNOOZED) at else null, null, null, null, "妈妈", "药", "1片", "")
        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = emptyFlow()
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> = emptyFlow()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long = error("unused")
        override suspend fun archivePlan(planId: Long, at: Instant) = error("unused")
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = Unit
        override suspend fun activePlans(): List<MedicationPlan> = listOf(plan)
        override suspend fun plan(planId: Long): MedicationPlan? = plan.takeIf { it.id == planId }
        override suspend fun event(eventId: Long): DoseEvent? = events.firstOrNull { it.id == eventId }
        override suspend fun saveEvent(event: DoseEvent): Long { val saved = if (event.id == 0L) event.copy(id = nextId++) else event; events.removeAll { it.id == saved.id }; events += saved; return saved.id }
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = events.filter { it.planId == planId && it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED, DoseStatus.RINGING) }
        override suspend fun reminderTimeSlots(planId: Long) = plan.times.mapIndexed { index, time -> ReminderTimeSlot(11L + index, planId, time) }
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> { this.events.removeAll { it.planId == planId && it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED) }; return events.map { it.copy(id = nextId++).also(this.events::add) } }
        override suspend fun replacePendingEventsPreserving(planId: Long, keepEventIds: Set<Long>, events: List<DoseEvent>): List<DoseEvent> {
            this.events.removeAll { it.planId == planId && it.status in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED) && it.id !in keepEventIds }
            return events.map { it.copy(id = nextId++).also(this.events::add) }
        }
    }

    private class FakeScheduler(private val alertResult: ScheduleResult = ScheduleResult.Scheduled) : AlarmScheduler {
        val alerts = mutableListOf<Pair<Long, Instant>>(); val expiries = mutableListOf<Pair<Long, Instant>>()
        override suspend fun scheduleAlert(eventId: Long, at: Instant) = alertResult.also { alerts += eventId to at }
        override suspend fun scheduleExpiry(eventId: Long, at: Instant) = ScheduleResult.Scheduled.also { expiries += eventId to at }
        override suspend fun cancelAlert(eventId: Long) = Unit
        override suspend fun cancelExpiry(eventId: Long) = Unit
    }
}
