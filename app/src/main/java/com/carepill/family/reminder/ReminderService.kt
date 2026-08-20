package com.carepill.family.reminder

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.carepill.family.app.CarePillApplication

class ReminderService : Service() {
    private lateinit var notifications: NotificationController
    private lateinit var sound: AlarmSoundPlayer

    override fun onCreate() {
        super.onCreate()
        notifications = (application as CarePillApplication).container.notificationController
        sound = AlarmSoundPlayer(this) { stopSoundOnly() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val eventId = intent?.getLongExtra(ReminderPendingIntents.EXTRA_EVENT_ID, NO_EVENT_ID) ?: NO_EVENT_ID
        if (eventId == NO_EVENT_ID) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stopEvent(eventId, startId)
            return START_NOT_STICKY
        }
        startEvent(eventId, startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        sound.stop()
        presentationOwner.clear().forEach { (eventId, notificationId) -> notifications.cancel(eventId, notificationId) }
        ReminderWakeLocks.releaseAll()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startEvent(eventId: Long, startId: Int) {
        val ownership = presentationOwner.start(eventId)
        if (!ownership.accepted) {
            ReminderWakeLocks.releaseFor(eventId)
            return
        }
        try {
            if (ownership.startsForeground) {
                startForeground(eventId, ownership.notificationId)
            } else {
                notifications.show(eventId, ownership.notificationId)
            }
            if (ownership.startsSound) sound.start()
        } catch (_: Exception) {
            val stopped = presentationOwner.stop(eventId)
            stopped.notificationId?.let { notifications.cancel(eventId, it) }
            if (stopped.stopsSound) stopSelf(startId)
        } finally {
            ReminderWakeLocks.releaseFor(eventId)
        }
    }

    private fun stopEvent(eventId: Long, startId: Int) {
        val ownership = presentationOwner.stop(eventId)
        if (ownership.notificationId == null) {
            if (!presentationOwner.hasActiveEvents()) stopSelf(startId)
            ReminderWakeLocks.releaseFor(eventId)
            return
        }
        val nextEvent = ownership.nextForegroundEventId
        val nextNotification = ownership.nextForegroundNotificationId
        if (ownership.wasForeground && nextEvent != null && nextNotification != null) {
            notifications.cancelPosted(nextEvent, nextNotification)
            startForeground(nextEvent, nextNotification)
        }
        notifications.cancel(eventId, ownership.notificationId)
        if (ownership.stopsSound) {
            sound.stop()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
            stopSelf(startId)
        }
        ReminderWakeLocks.releaseFor(eventId)
    }

    private fun startForeground(eventId: Long, notificationId: Int) {
        val notification = notifications.foregroundNotification(eventId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(notificationId, notification)
        }
    }

    private fun stopSoundOnly() = sound.stop()

    companion object {
        private const val NO_EVENT_ID = -1L

        fun start(context: Context, eventId: Long) {
            val intent = Intent(context, ReminderService::class.java)
                .putExtra(ReminderPendingIntents.EXTRA_EVENT_ID, eventId)
            context.startForegroundService(intent)
        }

        fun stop(context: Context, eventId: Long) {
            ReminderPresentationSignals.close(eventId)
            if (!presentationOwner.isActive(eventId)) return
            context.startForegroundService(
                Intent(context, ReminderService::class.java)
                    .setAction(ACTION_STOP)
                    .putExtra(ReminderPendingIntents.EXTRA_EVENT_ID, eventId),
            )
        }

        private const val ACTION_STOP = "com.carepill.family.STOP_REMINDER_PRESENTATION"
        private val presentationOwner = ReminderPresentationOwner()
    }
}
