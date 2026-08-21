package com.carepill.family.reminder

import android.app.AlarmManager
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SystemEventReceiverTest {
    @Test fun protected_actions_map_to_their_reconciliation_causes() {
        assertEquals(ReconcileCause.BOOT, reconcileCauseForAction(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(ReconcileCause.TIME_CHANGED, reconcileCauseForAction(Intent.ACTION_TIME_CHANGED))
        assertEquals(ReconcileCause.TIMEZONE_CHANGED, reconcileCauseForAction(Intent.ACTION_TIMEZONE_CHANGED))
        assertEquals(ReconcileCause.EXACT_ALARM_GRANTED, reconcileCauseForAction(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
    }

    @Test fun unknown_action_is_ignored_before_background_work_is_started() {
        assertNull(reconcileCauseForAction("com.carepill.family.UNKNOWN"))
    }

    @Test fun async_finish_seam_finishes_after_work() = runTest {
        val finished = CompletableDeferred<Unit>()
        var ran = false

        launchReceiverWork(CoroutineScope(coroutineContext), { finished.complete(Unit) }) { ran = true }

        finished.await()
        assertEquals(true, ran)
    }
}
