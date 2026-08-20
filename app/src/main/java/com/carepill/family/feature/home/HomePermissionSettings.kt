package com.carepill.family.feature.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

data class HomePermissionSettingsTarget(val action: String, val usesPackageUri: Boolean)

object HomePermissionSettings {
    fun target(reason: HomePermissionReason, sdkInt: Int): HomePermissionSettingsTarget = when (reason) {
        HomePermissionReason.NOTIFICATIONS -> HomePermissionSettingsTarget(Settings.ACTION_APP_NOTIFICATION_SETTINGS, false)
        HomePermissionReason.EXACT_ALARMS -> HomePermissionSettingsTarget(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, true)
        HomePermissionReason.FULL_SCREEN -> if (sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HomePermissionSettingsTarget(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, true)
        } else {
            appDetailsTarget()
        }
    }

    fun open(context: Context, reason: HomePermissionReason) {
        val packageName = context.packageName
        val target = target(reason, Build.VERSION.SDK_INT)
        val intent = Intent(target.action).apply {
            if (target.usesPackageUri) data = Uri.parse("package:$packageName")
            else putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(appDetailsIntent(packageName))
        } catch (_: SecurityException) {
            context.startActivity(appDetailsIntent(packageName))
        }
    }

    private fun appDetailsTarget() = HomePermissionSettingsTarget(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, true)

    private fun appDetailsIntent(packageName: String) = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:$packageName"),
    )
}
