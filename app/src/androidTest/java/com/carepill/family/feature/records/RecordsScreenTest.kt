package com.carepill.family.feature.records

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.carepill.family.app.TestMainActivity
import org.junit.Rule
import org.junit.Test

class RecordsScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<TestMainActivity>()

    @Test
    fun records_route_shows_month_navigation_and_two_statistics() {
        composeRule.onNodeWithText("记录").performClick()
        composeRule.onNodeWithText("服药记录").assertIsDisplayed()
        composeRule.onNodeWithText("上个月").assertIsDisplayed()
        composeRule.onNodeWithText("下个月").assertIsDisplayed()
        composeRule.onNodeWithText("已服药 0 次").assertIsDisplayed()
        composeRule.onNodeWithText("漏服 0 次").assertIsDisplayed()
    }
}
