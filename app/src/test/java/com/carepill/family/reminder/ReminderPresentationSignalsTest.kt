package com.carepill.family.reminder

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderPresentationSignalsTest {
    @Test
    fun close_signal_is_delivered_only_to_the_matching_event() = runTest {
        ReminderPresentationSignals.close(701L)

        assertEquals(Unit, ReminderPresentationSignals.observeClose(701L).first())
        assertEquals(null, kotlinx.coroutines.withTimeoutOrNull(1) {
            ReminderPresentationSignals.observeClose(702L).first()
        })
    }
}
