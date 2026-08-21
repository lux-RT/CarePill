package com.carepill.family.ui

import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
class AccessibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun reminder_actions_have_labels_and_large_touch_targets() {
        composeRule.setContent {
            CarePillTheme {
                ReminderScreen(
                    state = ReminderUiState(event = event(), isLoading = false),
                    onTake = {},
                    onSnooze = {},
                )
            }
        }

        composeRule.onNodeWithText("我已吃药").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("稍后 5 分钟").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("稍后 10 分钟").assertHasClickAction().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun reminder_snapshot_labels_remain_visible_at_large_font() {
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
                            state = ReminderUiState(event = event(), isLoading = false),
                            onTake = {},
                            onSnooze = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("该提醒妈妈吃药了！").assertIsDisplayed()
        composeRule.onNodeWithText("阿司匹林").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("我已吃药").assertIsDisplayed()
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
