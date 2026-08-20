package com.carepill.family.reminder

import com.carepill.family.core.model.UnableReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PermissionHealthTest {
    @Test
    fun pre_thirteen_disabled_app_notifications_block_presentation() {
        val snapshot = PermissionSnapshot.fromInputs(
            notificationRuntimeGranted = true,
            appNotificationsEnabled = false,
            reminderChannelBlocked = false,
            exactAlarms = true,
            fullScreen = true,
        )

        assertEquals(UnableReason.NOTIFICATION_PERMISSION, snapshot.blockingReason())
    }

    @Test
    fun blocked_reminder_channel_blocks_presentation() {
        val snapshot = PermissionSnapshot.fromInputs(
            notificationRuntimeGranted = true,
            appNotificationsEnabled = true,
            reminderChannelBlocked = true,
            exactAlarms = true,
            fullScreen = true,
        )

        assertEquals(UnableReason.NOTIFICATION_PERMISSION, snapshot.blockingReason())
    }

    @Test
    fun missing_notification_permission_blocks_presentation_not_data_entry() {
        val snapshot = PermissionSnapshot(notifications = false, exactAlarms = true, fullScreen = true)

        assertEquals(UnableReason.NOTIFICATION_PERMISSION, snapshot.blockingReason())
    }

    @Test
    fun missing_full_screen_permission_uses_notification_fallback() {
        val snapshot = PermissionSnapshot(notifications = true, exactAlarms = true, fullScreen = false)

        assertNull(snapshot.blockingReason())
        assertEquals(PresentationMode.NOTIFICATION_ONLY, snapshot.presentationMode())
    }
}
