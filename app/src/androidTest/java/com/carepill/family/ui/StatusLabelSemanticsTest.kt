package com.carepill.family.ui

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.ui.components.StatusLabel
import com.carepill.family.ui.components.StatusTone
import com.carepill.family.ui.theme.CarePillTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StatusLabelSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun status_is_announced_once_through_visible_text() {
        composeRule.setContent {
            CarePillTheme { StatusLabel("未能提醒", StatusTone.ERROR) }
        }

        composeRule.onAllNodesWithText("未能提醒", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("未能提醒", useUnmergedTree = true).assertTextContains("未能提醒")
    }
}
