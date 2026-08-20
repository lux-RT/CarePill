package com.carepill.family.reminder

import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.schedule.DoseAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPresentationOwnershipTest {
    @Test
    fun take_then_stale_expire_does_not_request_a_second_stop_after_owner_is_empty() {
        val owner = ReminderPresentationOwner()
        owner.start(41)
        val taken = ApplyResult.Applied(event(41, DoseStatus.TAKEN))
        val staleExpiry = ApplyResult.Ignored(event(41, DoseStatus.TAKEN))

        assertTrue(ReminderPresentationPolicy.shouldStopFor(DoseAction.Take, taken))
        assertTrue(
            ReminderPresentationPolicy.shouldStopFor(
                DoseAction.Snooze(5),
                ApplyResult.Applied(event(41, DoseStatus.SNOOZED)),
            ),
        )
        assertTrue(owner.stop(41).stopsSound)
        assertFalse(ReminderPresentationPolicy.shouldStopFor(DoseAction.Expire, staleExpiry))
        assertFalse(ReminderPresentationPolicy.shouldStopFor(DoseAction.Snooze(5), staleExpiry))
        assertFalse(owner.isActive(41))
    }

    @Test
    fun stopping_one_event_keeps_the_other_event_foreground_and_sounding() {
        val owner = ReminderPresentationOwner(firstNotificationId = 100)
        val first = owner.start(41)
        val second = owner.start(42)

        val afterFirstStops = owner.stop(41)

        assertTrue(first.startsForeground)
        assertTrue(first.startsSound)
        assertFalse(second.startsForeground)
        assertFalse(second.startsSound)
        assertEquals(100, first.notificationId)
        assertEquals(101, second.notificationId)
        assertEquals(42L, afterFirstStops.nextForegroundEventId)
        assertFalse(afterFirstStops.stopsSound)
        assertTrue(owner.isActive(42))
    }

    @Test
    fun stopping_the_last_event_stops_the_service_sound() {
        val owner = ReminderPresentationOwner()
        owner.start(41)

        val stopped = owner.stop(41)

        assertTrue(stopped.stopsSound)
        assertEquals(null, stopped.nextForegroundEventId)
    }

    @Test
    fun stopping_one_of_multiple_events_requires_stop_without_stopping_the_remaining_owner() {
        val owner = ReminderPresentationOwner()
        owner.start(41)
        owner.start(42)

        assertTrue(ReminderPresentationPolicy.shouldStopFor(DoseAction.Take, ApplyResult.Applied(event(41, DoseStatus.TAKEN))))
        val stopped = owner.stop(41)

        assertFalse(stopped.stopsSound)
        assertTrue(owner.isActive(42))
    }

    private fun event(id: Long, status: DoseStatus) = com.carepill.family.core.model.DoseEvent(
        id = id,
        planId = 3,
        reminderTimeId = 11,
        scheduledAt = java.time.Instant.EPOCH,
        lastAlertedAt = null,
        status = status,
        snoozedUntil = null,
        confirmedAt = null,
        manuallyRecordedAt = null,
        unableReason = null,
        memberNameSnapshot = "妈妈",
        medicineNameSnapshot = "阿司匹林",
        dosageSnapshot = "1片",
        noteSnapshot = "",
    )
}
