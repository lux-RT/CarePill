package com.carepill.family.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.carepill.family.app.CarePillApplication
import com.carepill.family.core.model.UnableReason
import com.carepill.family.core.schedule.DoseAction
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val wakeLock = ReminderWakeLocks.acquire(appContext)
        receiverScope.launch {
            val eventId = intent.getLongExtra(ReminderPendingIntents.EXTRA_EVENT_ID, NO_EVENT_ID)
            var handedOff = false
            try {
                if (eventId == NO_EVENT_ID) return@launch
                val coordinator = (appContext as? CarePillApplication)?.reminderCoordinator ?: return@launch
                val now = Instant.now()
                val zone = ZoneId.systemDefault()
                when (intent.action) {
                    ReminderPendingIntents.ACTION_ALERT -> {
                        val result = coordinator.apply(eventId, DoseAction.Alert, now, zone)
                        if (ReminderPresentationPolicy.shouldStartForAlert(result, PermissionSnapshot.from(appContext))) {
                            ReminderWakeLocks.handoff(eventId, wakeLock)
                            handedOff = true
                            try {
                                ReminderService.start(appContext, eventId)
                            } catch (error: Exception) {
                                ReminderWakeLocks.releaseFor(eventId)
                                handedOff = false
                                throw error
                            }
                        }
                    }
                    ReminderPendingIntents.ACTION_EXPIRE -> {
                        val result = coordinator.apply(eventId, DoseAction.Expire, now, zone)
                        if (ReminderPresentationPolicy.shouldStopFor(DoseAction.Expire, result)) {
                            stopPresentation(appContext, eventId)
                        }
                    }
                    ReminderPendingIntents.ACTION_TAKE -> {
                        val result = coordinator.apply(eventId, DoseAction.Take, now, zone)
                        if (ReminderPresentationPolicy.shouldStopFor(DoseAction.Take, result)) {
                            stopPresentation(appContext, eventId)
                        }
                    }
                    ReminderPendingIntents.ACTION_SNOOZE -> {
                        val minutes = intent.getIntExtra(ReminderPendingIntents.EXTRA_SNOOZE_MINUTES, 0)
                        val action = DoseAction.Snooze(minutes)
                        val result = coordinator.apply(eventId, action, now, zone)
                        if (ReminderPresentationPolicy.shouldStopFor(action, result)) {
                            stopPresentation(appContext, eventId)
                        }
                    }
                }
            } catch (error: Exception) {
                Log.e(TAG, "Unable to process reminder action", error)
                if (eventId != NO_EVENT_ID && intent.action == ReminderPendingIntents.ACTION_ALERT) {
                    runCatching {
                        (appContext as? CarePillApplication)?.reminderCoordinator?.apply(
                            eventId,
                            DoseAction.Unable(UnableReason.SCHEDULING_ERROR),
                            Instant.now(),
                            ZoneId.systemDefault(),
                        )
                    }
                    stopPresentation(appContext, eventId)
                }
            } finally {
                if (!handedOff) ReminderWakeLocks.release(wakeLock)
                pendingResult.finish()
            }
        }
    }

    private fun stopPresentation(context: Context, eventId: Long) {
        ReminderService.stop(context, eventId)
    }

    private companion object {
        const val TAG = "ReminderReceiver"
        const val NO_EVENT_ID = -1L
        val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
