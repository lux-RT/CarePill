package com.carepill.family.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.carepill.family.app.CarePillApplication
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SystemEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val cause = intent.action.toReconcileCause() ?: run {
            pendingResult.finish()
            return
        }
        val appContext = context.applicationContext
        receiverScope.launch {
            try {
                (appContext as? CarePillApplication)?.reminderCoordinator?.reconcileAll(
                    Instant.now(),
                    ZoneId.systemDefault(),
                    cause,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun String?.toReconcileCause(): ReconcileCause? = when (this) {
        Intent.ACTION_BOOT_COMPLETED -> ReconcileCause.BOOT
        Intent.ACTION_TIME_CHANGED -> ReconcileCause.TIME_CHANGED
        Intent.ACTION_TIMEZONE_CHANGED -> ReconcileCause.TIMEZONE_CHANGED
        AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> ReconcileCause.EXACT_ALARM_GRANTED
        else -> null
    }

    private companion object {
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
