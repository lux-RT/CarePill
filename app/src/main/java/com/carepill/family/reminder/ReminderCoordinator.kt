package com.carepill.family.reminder

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.core.schedule.CoordinatorEffect
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.core.schedule.ReminderStateMachine
import com.carepill.family.core.schedule.ScheduleCalculator
import com.carepill.family.data.CarePillRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.Duration
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class ReconcileCause {
    PLAN_CHANGED,
    BOOT,
    TIME_CHANGED,
    TIMEZONE_CHANGED,
    EXACT_ALARM_GRANTED,
    RESTORE,
}

interface ReminderCoordinator {
    /** Cancel every OS registration for a plan before its repository row is retired. */
    suspend fun stopPlan(planId: Long) = stopPlan(planId, Instant.now())
    suspend fun stopPlan(planId: Long, now: Instant) = Unit
    suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId)
    suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult
    suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId)
    suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId)
    suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause)
}

interface ReminderCoordinatorInsideGate {
    suspend fun reconcileAllInsideGate(now: Instant, zoneId: ZoneId, cause: ReconcileCause)
}

sealed interface ApplyResult {
    data object Missing : ApplyResult
    data class Ignored(val event: DoseEvent) : ApplyResult
    data class Applied(val event: DoseEvent) : ApplyResult
}

object ReminderPresentationPolicy {
    fun shouldStartForAlert(result: ApplyResult, permission: PermissionSnapshot): Boolean =
        result is ApplyResult.Applied &&
            result.event.status == DoseStatus.RINGING &&
            permission.blockingReason() == null

    fun shouldStopFor(action: DoseAction, result: ApplyResult): Boolean {
        val event = (result as? ApplyResult.Applied)?.event ?: return false
        return when (action) {
            DoseAction.Take -> event.status == DoseStatus.TAKEN
            DoseAction.Expire -> event.status == DoseStatus.MISSED
            is DoseAction.Snooze -> event.status in setOf(DoseStatus.SNOOZED, DoseStatus.UNABLE_TO_NOTIFY)
            else -> false
        }
    }
}

class DefaultReminderCoordinator(
    private val repository: CarePillRepository,
    private val calculator: ScheduleCalculator,
    private val stateMachine: ReminderStateMachine,
    private val scheduler: AlarmScheduler,
    private val presentationStopper: ReminderPresentationStopper = ReminderPresentationStopper { },
    private val operationGate: ReminderOperationGate = ReminderOperationGate(),
    private val permissionProvider: ReminderPermissionProvider = ReminderPermissionProvider.Healthy,
) : ReminderCoordinator, ReminderCoordinatorInsideGate {
    private val eventActionLocks = Array(EVENT_LOCK_STRIPES) { Mutex() }

    override suspend fun stopPlan(planId: Long, now: Instant) = operationGate.exclusive { stopPlanUnlocked(planId, now) }
    private suspend fun stopPlanUnlocked(planId: Long, now: Instant) {
        repository.pendingEvents(planId)
            .forEach { event ->
                when (event.status) {
                    DoseStatus.RINGING -> {
                        val transition = stateMachine.transition(event, DoseAction.PauseToday, now)
                        cancelAlarms(event)
                        presentationStopper.stop(event.id)
                        if (transition.event != event) repository.saveEvent(transition.event)
                    }
                    DoseStatus.SCHEDULED, DoseStatus.SNOOZED -> cancelAlarms(event)
                    else -> Unit
                }
            }
    }
    override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = operationGate.exclusive { reconcilePlanUnlocked(planId, now, zoneId) }
    private suspend fun reconcilePlanUnlocked(planId: Long, now: Instant, zoneId: ZoneId) {
        val pending = repository.pendingEvents(planId)
        for (event in pending) {
            if (event.status in REPLACEABLE_STATUSES) cancelAlarms(event)
        }

        val plan = repository.plan(planId)
        if (plan == null) {
            repository.replacePendingEvents(planId, emptyList())
            return
        }

        val events = repository.reminderTimeSlots(planId).mapNotNull { slot ->
            nextEvent(plan, slot, now, zoneId)
        }
        repository.replacePendingEvents(planId, events).forEach { event ->
            scheduleAlert(event, event.scheduledAt, now, zoneId)
        }
    }

    override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult = operationGate.exclusive {
        eventActionLock(eventId).withLock {
            val event = repository.event(eventId) ?: return@withLock ApplyResult.Missing
            val effectiveAction = if (action == DoseAction.Alert) {
                permissionProvider.snapshot().blockingReason()?.let(DoseAction::Unable) ?: action
            } else {
                action
            }
            val transition = stateMachine.transition(event, effectiveAction, now)
            if (transition.event == event) return@withLock ApplyResult.Ignored(event)

            repository.saveEvent(transition.event)
            executeEffects(transition.event, transition.effects, now, zoneId)
            ApplyResult.Applied(repository.event(eventId) ?: transition.event)
        }
    }

    override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = operationGate.exclusive { pauseTodayUnlocked(planId, date, now, zoneId) }
    private suspend fun pauseTodayUnlocked(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) {
        repository.setPausedDate(planId, date)
        repository.pendingEvents(planId)
            .filter { it.status in REPLACEABLE_STATUSES }
            .forEach { event ->
                val transition = stateMachine.transition(event, DoseAction.PauseToday, now)
                if (transition.event != event) {
                    repository.saveEvent(transition.event)
                    executeEffects(transition.event, transition.effects, now, zoneId, ensureNextOccurrence = false)
                }
            }
        reconcilePlanUnlocked(planId, now, zoneId)
    }

    override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = operationGate.exclusive { resumeTodayUnlocked(planId, now, zoneId) }
    private suspend fun resumeTodayUnlocked(planId: Long, now: Instant, zoneId: ZoneId) {
        repository.setPausedDate(planId, null)
        reconcilePlanUnlocked(planId, now, zoneId)
    }

    override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = operationGate.exclusive { reconcileAllUnlocked(now, zoneId, cause) }
    override suspend fun reconcileAllInsideGate(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = reconcileAllUnlocked(now, zoneId, cause)
    private suspend fun reconcileAllUnlocked(now: Instant, zoneId: ZoneId, cause: ReconcileCause) {
        repository.activePlans().sortedBy { it.id }.forEach { plan ->
            reconcileSystemPlan(plan, now, zoneId, cause)
        }
    }

    /** Rebuild only the slots that do not already own a live alert. */
    private suspend fun reconcileSystemPlan(
        plan: MedicationPlan,
        now: Instant,
        zoneId: ZoneId,
        cause: ReconcileCause,
    ) {
        val kept = mutableListOf<DoseEvent>()
        val permissionReason = permissionProvider.snapshot().blockingReason()
        val pending = repository.pendingEvents(plan.id)

        val occupiedSlots = mutableSetOf<Long>()
        val unexpiredRinging = mutableListOf<DoseEvent>()
        pending.filter { it.status == DoseStatus.RINGING }.forEach { event ->
            val alertedAt = event.lastAlertedAt ?: event.scheduledAt
            val deadline = alertedAt.plusSeconds(EXPIRY_SECONDS)
            if (deadline <= now) {
                finalizeForRecovery(event, DoseAction.Expire, now)
            } else {
                unexpiredRinging += event
            }
        }
        val ringingWinners = unexpiredRinging.filter { it.reminderTimeId == null } +
            unexpiredRinging.filter { it.reminderTimeId != null }
                .groupBy { it.reminderTimeId }
                .values
                .map { events ->
                    events.maxWith(compareBy<DoseEvent> { it.lastAlertedAt ?: it.scheduledAt }.thenBy { it.id })
                }
        val ringingWinnerIds = ringingWinners.mapTo(mutableSetOf()) { it.id }
        unexpiredRinging.filterNot { it.id in ringingWinnerIds }.forEach { event ->
            finalizeForRecovery(
                event,
                DoseAction.Unable(com.carepill.family.core.model.UnableReason.SCHEDULING_ERROR),
                now,
            )
        }
        ringingWinners.forEach { event ->
            val deadline = (event.lastAlertedAt ?: event.scheduledAt).plusSeconds(EXPIRY_SECONDS)
            if (scheduleRecoveryExpiry(event, deadline, now, zoneId)) {
                kept += event
                event.reminderTimeId?.let(occupiedSlots::add)
            }
        }

        pending.filter { it.status in REPLACEABLE_STATUSES }
            .sortedWith(compareBy<DoseEvent> { if (it.status == DoseStatus.SNOOZED) 0 else 1 }.thenBy { it.scheduledAt }.thenBy { it.id })
            .forEach { event ->
            if (event.reminderTimeId in occupiedSlots) {
                cancelAlarms(event)
                return@forEach
            }
            val alertAt = if (event.status == DoseStatus.SNOOZED) event.snoozedUntil ?: event.scheduledAt else event.scheduledAt
            when {
                alertAt > now && event.status == DoseStatus.SNOOZED -> {
                    scheduler.cancelAlert(event.id)
                    scheduler.cancelExpiry(event.id)
                    if (scheduleRecoveryAlert(event, alertAt, now, zoneId)) {
                        kept += event
                        event.reminderTimeId?.let(occupiedSlots::add)
                    }
                }
                alertAt > now -> cancelAlarms(event)
                permissionReason != null -> finalizeForRecovery(event, DoseAction.Unable(permissionReason), now)
                cause == ReconcileCause.BOOT && Duration.between(alertAt, now) <= BOOT_GRACE -> {
                    scheduler.cancelAlert(event.id)
                    scheduler.cancelExpiry(event.id)
                    if (scheduleRecoveryAlert(event, now, now, zoneId)) {
                        kept += event
                        event.reminderTimeId?.let(occupiedSlots::add)
                    }
                }
                cause == ReconcileCause.BOOT -> finalizeForRecovery(event, DoseAction.Unable(com.carepill.family.core.model.UnableReason.DEVICE_OFF), now)
                else -> finalizeForRecovery(event, DoseAction.Unable(com.carepill.family.core.model.UnableReason.SCHEDULING_ERROR), now)
            }
        }

        val replacement = repository.reminderTimeSlots(plan.id)
            .filterNot { it.id in occupiedSlots }
            .mapNotNull { slot -> nextEvent(plan, slot, now, zoneId) }
        val saved = repository.replacePendingEventsPreserving(plan.id, kept.mapTo(mutableSetOf()) { it.id }, replacement)
        saved.forEach { event -> scheduleAlert(event, event.scheduledAt, now, zoneId) }
    }

    private suspend fun executeEffects(
        event: DoseEvent,
        effects: List<CoordinatorEffect>,
        now: Instant,
        zoneId: ZoneId,
        ensureNextOccurrence: Boolean = true,
    ) {
        for (effect in effects) {
            when (effect) {
                is CoordinatorEffect.ScheduleAlert -> {
                    if (!scheduleAlert(event, effect.at, now, zoneId)) return
                }
                is CoordinatorEffect.ScheduleExpiry -> {
                    if (!scheduleExpiry(event, effect.at, now, zoneId)) return
                }
                CoordinatorEffect.CancelAlert -> scheduler.cancelAlert(event.id)
                CoordinatorEffect.CancelExpiry -> scheduler.cancelExpiry(event.id)
                CoordinatorEffect.StopPresentation -> Unit
                CoordinatorEffect.EnsureNextOccurrence -> if (ensureNextOccurrence) {
                    event.planId?.let { reconcilePlanUnlocked(it, now, zoneId) }
                }
            }
        }
    }

    private suspend fun scheduleAlert(event: DoseEvent, at: Instant, now: Instant, zoneId: ZoneId): Boolean =
        when (val result = permissionProvider.snapshot().blockingReason()?.let(ScheduleResult::Unavailable) ?: scheduler.scheduleAlert(event.id, at)) {
            ScheduleResult.Scheduled -> true
            is ScheduleResult.Unavailable -> {
                recordUnavailable(event, result.reason, now, zoneId)
                false
            }
        }

    private suspend fun scheduleExpiry(event: DoseEvent, at: Instant, now: Instant, zoneId: ZoneId): Boolean =
        when (val result = scheduler.scheduleExpiry(event.id, at)) {
            ScheduleResult.Scheduled -> true
            is ScheduleResult.Unavailable -> {
                recordUnavailable(event, result.reason, now, zoneId)
                false
            }
        }

    private suspend fun scheduleRecoveryAlert(event: DoseEvent, at: Instant, now: Instant, zoneId: ZoneId): Boolean =
        when (val result = permissionProvider.snapshot().blockingReason()?.let(ScheduleResult::Unavailable) ?: scheduler.scheduleAlert(event.id, at)) {
            ScheduleResult.Scheduled -> true
            is ScheduleResult.Unavailable -> {
                finalizeForRecovery(event, DoseAction.Unable(result.reason), now)
                false
            }
        }

    private suspend fun scheduleRecoveryExpiry(event: DoseEvent, at: Instant, now: Instant, zoneId: ZoneId): Boolean =
        when (val result = scheduler.scheduleExpiry(event.id, at)) {
            ScheduleResult.Scheduled -> true
            is ScheduleResult.Unavailable -> {
                finalizeForRecovery(event, DoseAction.Unable(result.reason), now)
                false
            }
        }

    private suspend fun finalizeForRecovery(event: DoseEvent, action: DoseAction, now: Instant) {
        val transition = stateMachine.transition(event, action, now)
        if (transition.event == event) return
        repository.saveEvent(transition.event)
        cancelAlarms(event)
        presentationStopper.stop(event.id)
    }

    private suspend fun recordUnavailable(
        event: DoseEvent,
        reason: com.carepill.family.core.model.UnableReason,
        now: Instant,
        zoneId: ZoneId,
    ) {
        val transition = stateMachine.transition(event, DoseAction.Unable(reason), now)
        if (transition.event == event) return

        repository.saveEvent(transition.event)
        executeEffects(transition.event, transition.effects, now, zoneId, ensureNextOccurrence = false)
        val planId = transition.event.planId ?: return
        val plan = repository.plan(planId) ?: return
        val slot = transition.event.reminderTimeId?.let { id ->
            repository.reminderTimeSlots(planId).firstOrNull { it.id == id }
        } ?: return
        nextEvent(plan, slot, event.scheduledAt, zoneId)?.let { next -> repository.saveEvent(next) }
    }

    private suspend fun cancelAlarms(event: DoseEvent) {
        scheduler.cancelAlert(event.id)
        scheduler.cancelExpiry(event.id)
    }

    private fun nextEvent(
        plan: MedicationPlan,
        slot: ReminderTimeSlot,
        after: Instant,
        zoneId: ZoneId,
    ): DoseEvent? = calculator.nextOccurrence(
        plan.copy(times = listOf(slot.time)),
        after,
        zoneId,
        plan.pausedDate,
    )?.let { scheduledAt ->
        DoseEvent(
            id = 0,
            planId = plan.id,
            reminderTimeId = slot.id,
            scheduledAt = scheduledAt,
            lastAlertedAt = null,
            status = DoseStatus.SCHEDULED,
            snoozedUntil = null,
            confirmedAt = null,
            manuallyRecordedAt = null,
            unableReason = null,
            memberNameSnapshot = plan.memberName,
            medicineNameSnapshot = plan.medicineName,
            dosageSnapshot = plan.dosage,
            noteSnapshot = plan.note,
        )
    }

    private companion object {
        const val EVENT_LOCK_STRIPES = 64
        const val EXPIRY_SECONDS = 30 * 60L
        val BOOT_GRACE: Duration = Duration.ofMinutes(30)
        val REPLACEABLE_STATUSES = setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED)
    }

    private fun eventActionLock(eventId: Long): Mutex {
        val mixed = eventId xor (eventId ushr 32)
        return eventActionLocks[((mixed and Long.MAX_VALUE) % eventActionLocks.size).toInt()]
    }
}
