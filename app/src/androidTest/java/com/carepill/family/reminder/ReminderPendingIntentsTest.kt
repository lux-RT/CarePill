package com.carepill.family.reminder

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderPendingIntentsTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val factory = ReminderPendingIntents(context)

    @Test
    fun alert_and_expiry_for_same_event_are_distinct() {
        val alert = factory.alert(42L)
        val expiry = factory.expiry(42L)

        assertFalse(alert == expiry)
    }

    @Test
    fun action_and_snooze_minutes_for_same_event_are_distinct() {
        val take = factory.take(42L)
        val snoozeFive = factory.snooze(42L, 5)
        val snoozeTen = factory.snooze(42L, 10)

        assertFalse(take == snoozeFive)
        assertFalse(snoozeFive == snoozeTen)
    }
}
