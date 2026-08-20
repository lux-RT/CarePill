package com.carepill.family.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPresentationOwnershipTest {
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
}
