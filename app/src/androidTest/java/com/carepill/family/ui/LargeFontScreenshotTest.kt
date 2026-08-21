package com.carepill.family.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.core.model.*
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.data.CarePillRepository
import com.carepill.family.feature.home.HomeScreen
import com.carepill.family.feature.home.HomeViewModel
import com.carepill.family.feature.plan.PlanEditorEvent
import com.carepill.family.feature.plan.PlanEditorScreen
import com.carepill.family.feature.plan.PlanEditorViewModel
import com.carepill.family.feature.records.RecordsScreen
import com.carepill.family.feature.records.RecordsViewModel
import com.carepill.family.feature.settings.SettingsScreen
import com.carepill.family.feature.settings.SettingsViewModel
import com.carepill.family.reminder.ApplyResult
import com.carepill.family.reminder.PermissionSnapshot
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderScreen
import com.carepill.family.reminder.ReminderUiState
import com.carepill.family.ui.theme.CarePillTheme
import com.carepill.family.reminder.ReminderCoordinator
import java.time.*
import kotlinx.coroutines.flow.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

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
                            state = ReminderUiState(event = event(), isLoading = false),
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
    fun actual_home_screen_survives_long_chinese_content_at_320dp_and_two_x_font() {
        val now = Instant.parse("2026-08-20T00:00:00Z")
        val zone = ZoneId.of("Asia/Shanghai")
        val repository = UiFakeRepository(
            home = flowOf(listOf(
                HomePlan(
                    MedicationPlan(
                        id = 1,
                        memberId = 1,
                        memberName = "妈妈（长期照护）",
                        medicineName = "复方氨酚烷胺缓释胶囊",
                        dosage = "每次两片，温水送服",
                        times = listOf(LocalTime.of(8, 30)),
                        frequency = FrequencyType.DAILY,
                        weekDays = emptySet(),
                        startDate = LocalDate.of(2026, 8, 20),
                        endDate = null,
                        note = "饭后半小时服用，若胃部不适请先联系家人",
                        pausedDate = null,
                    ),
                    now.plusSeconds(600),
                ),
            )),
        )
        val coordinator = UiFakeCoordinator()
        val viewModel = HomeViewModel(
            repository,
            coordinator,
            Clock.fixed(now, zone),
            zone,
            emptyFlow(),
        )

        composeRule.setContent {
            CarePillTheme {
                CompositionLocalProvider(
                    androidx.compose.ui.platform.LocalDensity provides
                        androidx.compose.ui.unit.Density(1f, 2f),
                ) {
                    Box(modifier = androidx.compose.ui.Modifier.requiredWidth(320.dp)) {
                        HomeScreen(viewModel, {}, {}, {})
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onRoot(useUnmergedTree = true).captureToImage()
        composeRule.onAllNodesWithText("妈妈（长期照护）").assertCountEquals(2)
        composeRule.onNode(hasText("复方氨酚烷胺缓释胶囊", substring = true) and hasClickAction()).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("暂停今日提醒").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("暂停今日提醒").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L), coordinator.pauseCalls)
        assertTrue(viewModel.state.value.plans.single().pausedToday)
    }

    @Test
    fun actual_plan_editor_survives_long_fields_and_time_chips_at_two_x_font() {
        val repository = UiFakeRepository(members = flowOf(listOf(Member(1, "妈妈（长期照护）"))))
        val viewModel = PlanEditorViewModel(repository, UiFakeCoordinator())
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("复方氨酚烷胺缓释胶囊"))
        viewModel.onEvent(PlanEditorEvent.DosageChanged("每次两片，温水送服"))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(8, 30)))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(20, 30)))
        viewModel.onEvent(PlanEditorEvent.FrequencyChanged(FrequencyType.WEEKLY))
        viewModel.onEvent(PlanEditorEvent.WeekDayToggled(DayOfWeek.MONDAY))
        viewModel.onEvent(PlanEditorEvent.NoteChanged("饭后半小时服用，若胃部不适请先联系家人"))

        composeRule.setContent { largeFontBox { PlanEditorScreen(viewModel) {} } }
        composeRule.waitForIdle()
        composeRule.onRoot(useUnmergedTree = true).captureToImage()
        composeRule.onNode(hasText("复方氨酚烷胺缓释胶囊", substring = true) and hasSetTextAction()).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("移除 08:30").assertIsDisplayed()
        composeRule.onNodeWithText("每周日期").assertIsDisplayed()
        composeRule.onNodeWithText("周一").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("移除 08:30").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("移除 08:30").assertCountEquals(0)
        composeRule.onNodeWithText("周一").performClick()
        composeRule.waitForIdle()
        assertFalse(viewModel.state.value.weekDays.contains(DayOfWeek.MONDAY))
    }

    @Test
    fun actual_records_screen_survives_long_snapshot_and_repair_action() {
        val repository = UiFakeRepository(
            records = flowOf(listOf(
                DoseEvent(
                    id = 7,
                    planId = 1,
                    reminderTimeId = 1,
                    scheduledAt = Instant.parse("2026-08-20T00:30:00Z"),
                    lastAlertedAt = null,
                    status = DoseStatus.UNABLE_TO_NOTIFY,
                    snoozedUntil = null,
                    confirmedAt = null,
                    manuallyRecordedAt = null,
                    unableReason = UnableReason.SCHEDULING_ERROR,
                    memberNameSnapshot = "妈妈（长期照护）",
                    medicineNameSnapshot = "复方氨酚烷胺缓释胶囊",
                    dosageSnapshot = "每次两片，温水送服",
                    noteSnapshot = "饭后半小时服用，若胃部不适请先联系家人",
                ),
            )),
            members = flowOf(listOf(Member(1, "妈妈（长期照护）"))),
        )
        val viewModel = RecordsViewModel(
            repository,
            UiFakeCoordinator(),
            Clock.fixed(Instant.parse("2026-08-20T01:00:00Z"), ZoneId.of("Asia/Shanghai")),
            { ZoneId.of("Asia/Shanghai") },
        )
        var repaired: UnableReason? = null
        composeRule.setContent { largeFontBox { RecordsScreen(viewModel, onRepair = { repaired = it }) } }
        composeRule.waitForIdle()
        composeRule.onRoot(useUnmergedTree = true).captureToImage()
        composeRule.onNodeWithText("上个月").assertIsDisplayed()
        composeRule.onNodeWithText("复方氨酚烷胺缓释胶囊", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("未能提醒").assertIsDisplayed()
        composeRule.onNodeWithText("查看提醒故障帮助").assertIsDisplayed()
        composeRule.onNodeWithText("查看提醒故障帮助").performClick()
        composeRule.waitForIdle()
        assertEquals(UnableReason.SCHEDULING_ERROR, repaired)
    }

    @Test
    fun actual_settings_and_onboarding_survive_long_member_and_archive_dialog() {
        val repository = UiFakeRepository(members = flowOf(listOf(Member(1, "妈妈（长期照护）"))))
        val viewModel = SettingsViewModel(
            repository = repository,
            coordinator = UiFakeCoordinator(),
            permissionSnapshotProvider = { PermissionSnapshot(false, true, false) },
        )
        composeRule.setContent {
            largeFontBox {
                SettingsScreen(viewModel = viewModel, onHelpClick = {}, onPermissionSettings = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot(useUnmergedTree = true).captureToImage()
        composeRule.onNodeWithText("提醒权限").assertIsDisplayed()
        composeRule.onNodeWithText("通知").assertIsDisplayed()
        composeRule.onNodeWithText("妈妈（长期照护）").assertIsDisplayed()
        composeRule.onNodeWithText("归档").performClick()
        composeRule.onNodeWithText("归档成员？").assertIsDisplayed()
        composeRule.onAllNodes(isRoot(), useUnmergedTree = true).also { roots ->
            roots.assertCountEquals(2)
            roots[1].captureToImage()
        }
        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("归档成员？").assertCountEquals(0)
        composeRule.onNodeWithText("归档").performClick()
        composeRule.onNodeWithText("确认归档").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("归档成员？").assertCountEquals(0)
    }

    @androidx.compose.runtime.Composable
    private fun largeFontBox(content: @androidx.compose.runtime.Composable () -> Unit) {
        CarePillTheme {
            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, 2f),
            ) {
                Box(modifier = androidx.compose.ui.Modifier.requiredWidth(320.dp)) { content() }
            }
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

    private class UiFakeRepository(
        private val home: Flow<List<HomePlan>> = emptyFlow(),
        private val records: Flow<List<DoseEvent>> = emptyFlow(),
        private val members: Flow<List<Member>> = emptyFlow(),
    ) : CarePillRepository {
        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = home
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> = records
        override fun observeMembers(): Flow<List<Member>> = members
        override fun observeAllMembers(): Flow<List<Member>> = members
        override suspend fun recentMedicineNames(limit: Int): List<String> = listOf("复方氨酚烷胺缓释胶囊")
        override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long = planId ?: 1L
        override suspend fun archivePlan(planId: Long, at: Instant) = Unit
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = Unit
        override suspend fun activePlans(): List<MedicationPlan> = emptyList()
        override suspend fun plan(planId: Long): MedicationPlan? = null
        override suspend fun event(eventId: Long): DoseEvent? = null
        override suspend fun saveEvent(event: DoseEvent): Long = event.id
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = emptyList()
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> = emptyList()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> = emptyList()
    }

    private class UiFakeCoordinator : ReminderCoordinator {
        val pauseCalls = mutableListOf<Long>()
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) { pauseCalls += planId }
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }
}
