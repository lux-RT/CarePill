package com.carepill.family.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.carepill.family.R

class NotificationController(context: Context) {
    private val context = context.applicationContext
    private val notificationManager = this.context.getSystemService(NotificationManager::class.java)
    private val pendingIntents = ReminderPendingIntents(this.context)

    @Suppress("DEPRECATION")
    fun foregroundNotification(eventId: Long): Notification {
        ensureChannel()
        return Notification.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("该提醒该吃药了")
            .setContentText("请确认是否已服药")
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pendingIntents.fullScreen(eventId))
            .apply {
                if (PermissionSnapshot.from(context).presentationMode() == PresentationMode.FULL_SCREEN) {
                    setFullScreenIntent(pendingIntents.fullScreen(eventId), true)
                }
            }
            .addAction(Notification.Action.Builder(null, "我已吃药", pendingIntents.take(eventId)).build())
            .addAction(Notification.Action.Builder(null, "稍后 5 分钟", pendingIntents.snooze(eventId, 5)).build())
            .addAction(Notification.Action.Builder(null, "稍后 10 分钟", pendingIntents.snooze(eventId, 10)).build())
            .build()
    }

    fun show(eventId: Long, notificationId: Int) {
        notificationManager.notify(notificationTag(eventId), notificationId, foregroundNotification(eventId))
    }

    fun cancelPosted(eventId: Long, notificationId: Int) {
        notificationManager.cancel(notificationTag(eventId), notificationId)
    }

    fun cancel(eventId: Long, notificationId: Int) {
        cancelPosted(eventId, notificationId)
        notificationManager.cancel(notificationId)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notificationManager.createNotificationChannel(
                NotificationChannel(REMINDER_CHANNEL_ID, "服药提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "按时服药提醒"
                    setSound(null, null)
                },
            )
        }
    }

    private fun notificationTag(eventId: Long) = "reminder-$eventId"

    companion object {
        const val CHANNEL_REMINDERS = REMINDER_CHANNEL_ID
    }
}
