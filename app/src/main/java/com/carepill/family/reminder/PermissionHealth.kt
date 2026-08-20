package com.carepill.family.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.carepill.family.core.model.UnableReason

enum class PresentationMode { FULL_SCREEN, NOTIFICATION_ONLY }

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
        fun from(context: Context): PermissionSnapshot {
            val notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val exactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            val notificationManager = context.getSystemService(NotificationManager::class.java)
            val fullScreen = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                notificationManager.canUseFullScreenIntent()
            return PermissionSnapshot(notifications, exactAlarms, fullScreen)
        }
    }
}
