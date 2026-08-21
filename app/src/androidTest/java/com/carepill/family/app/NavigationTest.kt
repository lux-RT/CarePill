package com.carepill.family.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class NavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<TestMainActivity>()

    @Test
    fun bottom_navigation_opens_records_and_settings() {
        composeRule.onNodeWithText("记录").performClick()
        composeRule.onNodeWithText("服药记录").assertIsDisplayed()
        composeRule.onNodeWithText("设置").performClick()
        composeRule.onNodeWithText("提醒权限").assertIsDisplayed()
    }
}
