package com.carepill.family.reminder

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.ui.theme.CarePillTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun warm_reminder_shows_snapshot_and_three_actions() {
        var action = ""
        composeRule.setContent {
            CarePillTheme {
                ReminderScreen(
                    state = ReminderUiState(event = event(), isLoading = false),
                    onTake = { action = "take" },
                    onSnooze = { action = "snooze:$it" },
                )
            }
        }

        composeRule.onNodeWithText("该提醒妈妈吃药了！").assertIsDisplayed()
        composeRule.onNodeWithText("阿司匹林").assertIsDisplayed()
        composeRule.onNodeWithText("每次用量：1片").assertIsDisplayed()
        composeRule.onNodeWithText("备注：饭后服用").assertIsDisplayed()
        composeRule.onNodeWithText("我已吃药").performClick()
        assertEquals("take", action)
        composeRule.onNodeWithText("稍后 5 分钟").assertIsDisplayed()
        composeRule.onNodeWithText("稍后 10 分钟").assertIsDisplayed()
    }

    private fun event() = DoseEvent(
        id = 42,
        planId = 3,
        reminderTimeId = 11,
        scheduledAt = Instant.parse("2026-08-20T00:00:00Z"),
        lastAlertedAt = null,
        status = DoseStatus.RINGING,
        snoozedUntil = null,
        confirmedAt = null,
        manuallyRecordedAt = null,
        unableReason = null,
        memberNameSnapshot = "妈妈",
        medicineNameSnapshot = "阿司匹林",
        dosageSnapshot = "1片",
        noteSnapshot = "饭后服用",
    )
}
