package com.carepill.family.ui

import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.reminder.ReminderScreen
import com.carepill.family.reminder.ReminderUiState
import com.carepill.family.ui.components.PrimaryActionButton
import com.carepill.family.ui.components.StatusLabel
import com.carepill.family.ui.components.StatusTone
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

    @Test
    fun all_primary_screens_survive_long_chinese_content_at_320dp_and_two_x_font() {
        composeRule.setContent {
            CarePillTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(1f, 2f),
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.requiredWidth(320.dp),
                    ) {
                        LongChineseScreenFixture()
                    }
                }
            }
        }

        composeRule.onRoot(useUnmergedTree = true).captureToImage()
        composeRule.onNodeWithText("妈妈（长期照护）").assertIsDisplayed()
        composeRule.onNodeWithText("复方氨酚烷胺缓释胶囊").assertIsDisplayed()
        composeRule.onNodeWithText("上个月").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("暂停今日提醒").assertIsDisplayed()
        composeRule.onNodeWithText("移除 08:30").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("查看提醒故障帮助").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("归档用药计划").performClick()
        composeRule.onNodeWithText("归档用药计划？").assertIsDisplayed()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.onNodeWithText("从备份恢复").performClick()
        composeRule.onNodeWithText("覆盖现有数据？").assertIsDisplayed()
        composeRule.onRoot(useUnmergedTree = true).captureToImage()
    }

    @Composable
    private fun LongChineseScreenFixture() {
        var showArchive by remember { mutableStateOf(false) }
        var showRestore by remember { mutableStateOf(false) }
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("首页", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
            Text("妈妈（长期照护）", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, maxLines = 2)
            Text("复方氨酚烷胺缓释胶囊", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, maxLines = 2)
            Text("备注：饭后半小时服用，若胃部不适请先联系家人", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, maxLines = 2)
            Switch(
                checked = false,
                onCheckedChange = {},
                modifier = Modifier.semantics {
                    contentDescription = "暂停今日提醒"
                    stateDescription = "今日提醒开启"
                },
            )
            Text("暂停今日提醒")
            PrimaryActionButton("添加用药计划", {})

            Text("编辑用药计划", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
            Text("提醒时间")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = {},
                    label = { Text("08:30") },
                    modifier = Modifier.sizeIn(minHeight = 48.dp).semantics { contentDescription = "移除 08:30" },
                )
                AssistChip(onClick = {}, label = { Text("20:30") }, modifier = Modifier.sizeIn(minHeight = 48.dp))
            }
            OutlinedButton(onClick = {}, modifier = Modifier.sizeIn(minHeight = 48.dp)) { Text("添加提醒时间") }
            Text("记录", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
            FlowRow(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                PrimaryActionButton("上个月", {})
                Text("2026年8月")
                PrimaryActionButton("下个月", {})
            }
            StatusLabel("未能提醒", StatusTone.ERROR)
            PrimaryActionButton("查看提醒故障帮助", {})
            Text("设置 / 提醒权限", style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("通知权限")
                StatusLabel("未开启", StatusTone.WARNING)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("精确闹钟权限")
                StatusLabel("已开启", StatusTone.SUCCESS)
            }
            PrimaryActionButton("导出本地备份", {})
            PrimaryActionButton("从备份恢复", { showRestore = true })
            PrimaryActionButton("归档用药计划", { showArchive = true })
        }
        if (showArchive) {
            AlertDialog(
                onDismissRequest = { showArchive = false },
                title = { Text("归档用药计划？") },
                text = { Text("归档后将停止未来提醒，但已有服药记录会保留。") },
                confirmButton = { TextButton(onClick = { showArchive = false }) { Text("确认归档") } },
                dismissButton = { TextButton(onClick = { showArchive = false }) { Text("取消") } },
            )
        }
        if (showRestore) {
            AlertDialog(
                onDismissRequest = { showRestore = false },
                title = { Text("覆盖现有数据？") },
                text = { Text("备份包含家人姓名和用药历史等健康数据，请勿公开上传或分享给无关人员。") },
                confirmButton = { TextButton(onClick = { showRestore = false }) { Text("确认覆盖恢复") } },
                dismissButton = { TextButton(onClick = { showRestore = false }) { Text("取消") } },
            )
        }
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
