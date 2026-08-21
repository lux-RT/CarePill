package com.carepill.family.reminder

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderOperationGateTest {
    @Test fun second_operation_waits_until_restore_style_operation_releases_gate() = runTest {
        val gate = ReminderOperationGate()
        var release = false
        val first = launch { gate.exclusive { while (!release) awaitCancellation() } }
        runCurrent()
        var entered = false
        val second = async { gate.exclusive { entered = true } }
        runCurrent()
        assertFalse(entered)
        first.cancel()
        second.await()
        assertTrue(entered)
    }
}
