package com.carepill.family.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomePermissionSettingsTest {
    @Test fun permission_reasons_map_to_direct_android_settings_targets() {
        assertEquals("android.settings.APP_NOTIFICATION_SETTINGS", HomePermissionSettings.target(HomePermissionReason.NOTIFICATIONS, 36).action)
        assertEquals("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", HomePermissionSettings.target(HomePermissionReason.EXACT_ALARMS, 36).action)
        assertEquals("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", HomePermissionSettings.target(HomePermissionReason.FULL_SCREEN, 36).action)
    }

    @Test fun full_screen_uses_app_details_before_api_34() {
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", HomePermissionSettings.target(HomePermissionReason.FULL_SCREEN, 33).action)
    }
}
