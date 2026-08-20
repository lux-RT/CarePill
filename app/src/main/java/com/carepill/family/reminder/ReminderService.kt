package com.carepill.family.reminder

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

class ReminderService : Service() {
    private lateinit var notifications: NotificationController
    private lateinit var sound: AlarmSoundPlayer
    private var eventId: Long = NO_EVENT_ID

    override fun onCreate() {
        super.onCreate()
        notifications = NotificationController(this)
        sound = AlarmSoundPlayer(this) { stopSoundOnly() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        eventId = intent?.getLongExtra(ReminderPendingIntents.EXTRA_EVENT_ID, NO_EVENT_ID) ?: NO_EVENT_ID
        if (eventId == NO_EVENT_ID) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val notification = notifications.foregroundNotification(eventId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NotificationController.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NotificationController.NOTIFICATION_ID, notification)
        }
        sound.start()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        sound.stop()
        if (eventId != NO_EVENT_ID) notifications.cancel(eventId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopSoundOnly() = sound.stop()

    companion object {
        private const val NO_EVENT_ID = -1L

        fun start(context: Context, eventId: Long) {
            val intent = Intent(context, ReminderService::class.java)
                .putExtra(ReminderPendingIntents.EXTRA_EVENT_ID, eventId)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ReminderService::class.java))
        }
    }
}
