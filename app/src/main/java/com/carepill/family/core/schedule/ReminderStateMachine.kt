package com.carepill.family.core.schedule

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.UnableReason
import java.time.Instant

sealed interface DoseAction {
    data object Alert : DoseAction
    data object Take : DoseAction
    data class Snooze(val minutes: Int) : DoseAction
    data object Expire : DoseAction
    data object ManualRecord : DoseAction
    data object PauseToday : DoseAction
    data class Unable(val reason: UnableReason) : DoseAction
}

sealed interface CoordinatorEffect {
    data class ScheduleAlert(val at: Instant) : CoordinatorEffect
    data class ScheduleExpiry(val at: Instant) : CoordinatorEffect
    data object CancelAlert : CoordinatorEffect
    data object CancelExpiry : CoordinatorEffect
    data object StopPresentation : CoordinatorEffect
    data object EnsureNextOccurrence : CoordinatorEffect
}

data class Transition(val event: DoseEvent, val effects: List<CoordinatorEffect>)

interface ReminderStateMachine {
    fun transition(event: DoseEvent, action: DoseAction, now: Instant): Transition
}

class DefaultReminderStateMachine : ReminderStateMachine {
    override fun transition(event: DoseEvent, action: DoseAction, now: Instant): Transition = when (action) {
        DoseAction.Alert -> alert(event, now)
        DoseAction.Take -> take(event, now)
        is DoseAction.Snooze -> snooze(event, action, now)
        DoseAction.Expire -> expire(event)
        DoseAction.ManualRecord -> manualRecord(event, now)
        DoseAction.PauseToday -> pauseToday(event)
        is DoseAction.Unable -> unable(event, action.reason)
    }

    private fun alert(event: DoseEvent, now: Instant): Transition {
        if (event.status !in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED)) return unchanged(event)
        return Transition(
            event.copy(status = DoseStatus.RINGING, lastAlertedAt = now, snoozedUntil = null),
            listOf(CoordinatorEffect.ScheduleExpiry(now.plusSeconds(EXPIRY_SECONDS))),
        )
    }

    private fun take(event: DoseEvent, now: Instant): Transition {
        if (event.status !in ACTIVE_STATUSES) return unchanged(event)
        return finalTransition(
            event.copy(status = DoseStatus.TAKEN, snoozedUntil = null, confirmedAt = now, unableReason = null),
        )
    }

    private fun snooze(event: DoseEvent, action: DoseAction.Snooze, now: Instant): Transition {
        if (event.status != DoseStatus.RINGING || action.minutes !in setOf(5, 10)) return unchanged(event)
        val alertAt = now.plusSeconds(action.minutes * 60L)
        return Transition(
            event.copy(status = DoseStatus.SNOOZED, snoozedUntil = alertAt),
            listOf(CoordinatorEffect.CancelExpiry, CoordinatorEffect.ScheduleAlert(alertAt)),
        )
    }

    private fun expire(event: DoseEvent): Transition {
        if (event.status != DoseStatus.RINGING) return unchanged(event)
        return finalTransition(event.copy(status = DoseStatus.MISSED, snoozedUntil = null))
    }

    private fun manualRecord(event: DoseEvent, now: Instant): Transition {
        if (event.status != DoseStatus.MISSED) return unchanged(event)
        return Transition(event.copy(status = DoseStatus.MANUALLY_RECORDED, manuallyRecordedAt = now), emptyList())
    }

    private fun pauseToday(event: DoseEvent): Transition {
        if (event.status !in setOf(DoseStatus.SCHEDULED, DoseStatus.SNOOZED, DoseStatus.RINGING)) return unchanged(event)
        return finalTransition(event.copy(status = DoseStatus.PAUSED_TODAY, snoozedUntil = null))
    }

    private fun unable(event: DoseEvent, reason: UnableReason): Transition {
        if (event.status !in ACTIVE_STATUSES) return unchanged(event)
        return finalTransition(event.copy(status = DoseStatus.UNABLE_TO_NOTIFY, snoozedUntil = null, unableReason = reason))
    }

    private fun finalTransition(event: DoseEvent) = Transition(
        event,
        listOf(
            CoordinatorEffect.CancelAlert,
            CoordinatorEffect.CancelExpiry,
            CoordinatorEffect.StopPresentation,
            CoordinatorEffect.EnsureNextOccurrence,
        ),
    )

    private fun unchanged(event: DoseEvent) = Transition(event, emptyList())

    private companion object {
        const val EXPIRY_SECONDS = 30 * 60L
        val ACTIVE_STATUSES = setOf(DoseStatus.SCHEDULED, DoseStatus.RINGING, DoseStatus.SNOOZED)
    }
}
