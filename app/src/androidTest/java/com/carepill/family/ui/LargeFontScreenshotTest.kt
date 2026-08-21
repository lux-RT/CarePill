package com.carepill.family.ui

import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.reminder.ReminderScreen
import com.carepill.family.reminder.ReminderUiState
import com.carepill.family.ui.theme.CarePillTheme
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LargeFontScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun reminder_renders_at_two_x_font_scale_without_clipping_required_nodes() {
        composeRule.setContent {
            CarePillTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(1f, 2f),
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.requiredWidth(320.dp),
                    ) {
                        ReminderScreen(
                            state = ReminderUiState(event = event()),
                            onTake = {},
                            onSnooze = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("该提醒妈妈吃药了！").assertIsDisplayed()
        composeRule.onNodeWithText("我已吃药").assertIsDisplayed()
        composeRule.onNodeWithText("稍后 10 分钟").assertIsDisplayed()
    }

    private fun event() = DoseEvent(
        id = 1,
        planId = 1,
        reminderTimeId = 1,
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
