package com.carepill.family.reminder

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderPresentationSignalsTest {
    @Test
    fun close_signals_survive_interleaving_and_are_acknowledged_per_event() = runTest {
        ReminderPresentationSignals.close(701L)
        ReminderPresentationSignals.close(702L)

        assertEquals(Unit, ReminderPresentationSignals.observeClose(701L).first())
        ReminderPresentationSignals.acknowledge(701L)
        assertEquals(Unit, ReminderPresentationSignals.observeClose(702L).first())
        ReminderPresentationSignals.acknowledge(702L)
        assertEquals(null, kotlinx.coroutines.withTimeoutOrNull(1) {
            ReminderPresentationSignals.observeClose(701L).first()
        })
    }
}
