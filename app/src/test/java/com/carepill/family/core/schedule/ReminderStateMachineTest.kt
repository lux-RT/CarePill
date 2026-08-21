package com.carepill.family.core.schedule

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.UnableReason
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderStateMachineTest {
    private val instant = Instant.parse("2026-08-20T00:00:00Z")
    private val machine = DefaultReminderStateMachine()

    @Test
    fun snooze_replaces_expiry_with_new_alert_time() {
        val result = machine.transition(ringingEvent(lastAlertedAt = instant), DoseAction.Snooze(10), instant.plusSeconds(30))

        assertEquals(DoseStatus.SNOOZED, result.event.status)
        assertEquals(instant.plusSeconds(630), result.event.snoozedUntil)
        assertEquals(
            listOf(CoordinatorEffect.CancelExpiry, CoordinatorEffect.ScheduleAlert(instant.plusSeconds(630))),
            result.effects,
        )
    }

    @Test
    fun alert_records_latest_alert_and_schedules_expiry() {
        val result = machine.transition(event(), DoseAction.Alert, instant)

        assertEquals(DoseStatus.RINGING, result.event.status)
        assertEquals(instant, result.event.lastAlertedAt)
        assertEquals(listOf(CoordinatorEffect.ScheduleExpiry(instant.plusSeconds(30 * 60))), result.effects)
    }

    @Test
    fun repeated_taken_action_is_idempotent() {
        val event = event(status = DoseStatus.TAKEN, confirmedAt = instant)

        assertEquals(Transition(event, emptyList()), machine.transition(event, DoseAction.Take, instant.plusSeconds(5)))
    }

    @Test
    fun take_pause_and_unable_are_final_transitions() {
        val taken = machine.transition(ringingEvent(lastAlertedAt = instant), DoseAction.Take, instant)
        val paused = machine.transition(event(), DoseAction.PauseToday, instant)
        val unable = machine.transition(event(), DoseAction.Unable(UnableReason.DEVICE_OFF), instant)

        assertEquals(DoseStatus.TAKEN, taken.event.status)
        assertEquals(DoseStatus.PAUSED_TODAY, paused.event.status)
        assertEquals(DoseStatus.UNABLE_TO_NOTIFY, unable.event.status)
        assertEquals(taken.effects, paused.effects)
        assertEquals(taken.effects, unable.effects)
    }

    @Test
    fun expiry_marks_ringing_event_missed_and_stops_presentation() {
        val result = machine.transition(ringingEvent(lastAlertedAt = instant), DoseAction.Expire, instant.plusSeconds(30 * 60))

        assertEquals(DoseStatus.MISSED, result.event.status)
        assertEquals(
            listOf(
                CoordinatorEffect.CancelAlert,
                CoordinatorEffect.CancelExpiry,
                CoordinatorEffect.StopPresentation,
                CoordinatorEffect.EnsureNextOccurrence,
            ),
            result.effects,
        )
    }

    @Test
    fun pause_today_converts_ringing_event_to_final_paused_history() {
        val result = machine.transition(ringingEvent(lastAlertedAt = instant), DoseAction.PauseToday, instant)

        assertEquals(DoseStatus.PAUSED_TODAY, result.event.status)
        assertEquals(
            listOf(
                CoordinatorEffect.CancelAlert,
                CoordinatorEffect.CancelExpiry,
                CoordinatorEffect.StopPresentation,
                CoordinatorEffect.EnsureNextOccurrence,
            ),
            result.effects,
        )
    }

    @Test
    fun manual_record_only_changes_missed_event() {
        val missed = event(status = DoseStatus.MISSED, lastAlertedAt = instant)

        assertEquals(DoseStatus.MANUALLY_RECORDED, machine.transition(missed, DoseAction.ManualRecord, instant).event.status)
        assertEquals(Transition(event(), emptyList()), machine.transition(event(), DoseAction.ManualRecord, instant))
    }

    @Test
    fun unsupported_snooze_and_final_actions_leave_event_unchanged() {
        val scheduled = event()
        val unable = event(status = DoseStatus.UNABLE_TO_NOTIFY, unableReason = UnableReason.DEVICE_OFF)

        assertEquals(Transition(scheduled, emptyList()), machine.transition(scheduled, DoseAction.Snooze(15), instant))
        assertEquals(Transition(unable, emptyList()), machine.transition(unable, DoseAction.Alert, instant))
    }

    private fun ringingEvent(lastAlertedAt: Instant) = event(
        status = DoseStatus.RINGING,
        lastAlertedAt = lastAlertedAt,
    )

    private fun event(
        status: DoseStatus = DoseStatus.SCHEDULED,
        lastAlertedAt: Instant? = null,
        confirmedAt: Instant? = null,
        unableReason: UnableReason? = null,
    ) = DoseEvent(
        id = 7,
        planId = 3,
        reminderTimeId = 5,
        scheduledAt = instant,
        lastAlertedAt = lastAlertedAt,
        status = status,
        snoozedUntil = null,
        confirmedAt = confirmedAt,
        manuallyRecordedAt = null,
        unableReason = unableReason,
        memberNameSnapshot = "妈妈",
        medicineNameSnapshot = "阿司匹林",
        dosageSnapshot = "1片",
        noteSnapshot = "饭后服用",
    )
}
