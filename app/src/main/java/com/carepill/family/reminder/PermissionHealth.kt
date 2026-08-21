package com.carepill.family.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.carepill.family.core.model.UnableReason

enum class PresentationMode { FULL_SCREEN, NOTIFICATION_ONLY }

/** A pure seam so reminder decisions use one permission snapshot per operation. */
fun interface ReminderPermissionProvider {
    fun snapshot(): PermissionSnapshot

    companion object {
        val Healthy = ReminderPermissionProvider { PermissionSnapshot(true, true, true) }
    }
}

data class PermissionSnapshot(
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val fullScreen: Boolean,
) {
    fun blockingReason(): UnableReason? = when {
        !notifications -> UnableReason.NOTIFICATION_PERMISSION
        !exactAlarms -> UnableReason.EXACT_ALARM_PERMISSION
        else -> null
    }

    fun presentationMode(): PresentationMode =
        if (fullScreen) PresentationMode.FULL_SCREEN else PresentationMode.NOTIFICATION_ONLY

    companion object {
        fun fromInputs(
            notificationRuntimeGranted: Boolean,
            appNotificationsEnabled: Boolean,
            reminderChannelBlocked: Boolean,
            exactAlarms: Boolean,
            fullScreen: Boolean,
        ): PermissionSnapshot = PermissionSnapshot(
            notifications = notificationRuntimeGranted && appNotificationsEnabled && !reminderChannelBlocked,
            exactAlarms = exactAlarms,
            fullScreen = fullScreen,
        )

        fun from(context: Context): PermissionSnapshot {
            val notificationRuntimeGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            val notificationManager = context.getSystemService(NotificationManager::class.java)
            val appNotificationsEnabled = Build.VERSION.SDK_INT < Build.VERSION_CODES.N ||
                notificationManager.areNotificationsEnabled()
            val reminderChannelBlocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                notificationManager.getNotificationChannel(REMINDER_CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val exactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                notificationManager.canUseFullScreenIntent()
            return fromInputs(
                notificationRuntimeGranted,
                appNotificationsEnabled,
                reminderChannelBlocked,
                exactAlarms,
                fullScreen,
            )
        }
    }
}

const val REMINDER_CHANNEL_ID = "carepill_reminders"
