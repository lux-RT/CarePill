package com.carepill.family.feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.carepill.family.app.TestMainActivity
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<TestMainActivity>()

    @Test fun settings_shows_live_permission_status_and_help_entry() {
        composeRule.onNodeWithText("设置").performClick()
        composeRule.onNodeWithText("提醒权限").assertIsDisplayed()
        composeRule.onNodeWithText("通知").assertIsDisplayed()
        composeRule.onNodeWithText("精确闹钟").assertIsDisplayed()
        composeRule.onNodeWithText("全屏提醒").assertIsDisplayed()
        composeRule.onNodeWithText("设备帮助").assertIsDisplayed()
    }

    @Test fun help_explains_vendor_settings_without_guaranteeing_a_path() {
        composeRule.onNodeWithText("设置").performClick()
        composeRule.onNodeWithText("设备帮助").performClick()
        composeRule.onNodeWithText("提醒不响怎么办").assertIsDisplayed()
        composeRule.onNodeWithText("不同 Android 版本和厂商的设置名称可能不同，请以设备上实际显示的选项为准。")
            .assertIsDisplayed()
    }

    @Test fun backup_section_warns_that_the_file_contains_private_health_data() {
        composeRule.onNodeWithText("设置").performClick()

        composeRule.onNodeWithText(PRIVACY_WARNING).assertIsDisplayed()
    }
}
