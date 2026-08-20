package com.carepill.family.reminder

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import com.carepill.family.core.model.UnableReason
import java.time.Instant

class AndroidAlarmScheduler(context: Context) : AlarmScheduler {
    private val context = context.applicationContext
    private val alarmManager = this.context.getSystemService(AlarmManager::class.java)
    private val pendingIntents = ReminderPendingIntents(this.context)

    override suspend fun scheduleAlert(eventId: Long, at: Instant): ScheduleResult =
        schedule(at, pendingIntents.alert(eventId))

    override suspend fun scheduleExpiry(eventId: Long, at: Instant): ScheduleResult =
        schedule(at, pendingIntents.expiry(eventId))

    override suspend fun cancelAlert(eventId: Long) {
        alarmManager.cancel(pendingIntents.alert(eventId))
    }

    override suspend fun cancelExpiry(eventId: Long) {
        alarmManager.cancel(pendingIntents.expiry(eventId))
    }

    private fun schedule(at: Instant, operation: android.app.PendingIntent): ScheduleResult {
        val permission = PermissionSnapshot.from(context).blockingReason()
        if (permission != null) return ScheduleResult.Unavailable(permission)
        return try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), operation)
            ScheduleResult.Scheduled
        } catch (_: SecurityException) {
            val reason = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                UnableReason.EXACT_ALARM_PERMISSION
            } else {
                UnableReason.SCHEDULING_ERROR
            }
            ScheduleResult.Unavailable(reason)
        }
    }
}
