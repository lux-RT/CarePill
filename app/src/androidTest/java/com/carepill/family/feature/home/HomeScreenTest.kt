package com.carepill.family.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.carepill.family.core.model.*
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.*
import com.carepill.family.ui.theme.CarePillTheme
import java.time.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val now = Instant.parse("2026-08-20T00:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test fun empty_state_has_one_add_action() {
        val repo = FakeRepository(MutableStateFlow(emptyList()))
        val vm = HomeViewModel(repo, FakeCoordinator(), Clock.fixed(now, zone), zone, emptyFlow())
        var added = 0
        composeRule.setContent { CarePillTheme { HomeScreen(vm, { added++ }, {}, { _ -> }) } }
        composeRule.onNodeWithText("还没有用药计划").assertIsDisplayed()
        composeRule.onNodeWithText("添加用药计划").performClick()
        assertEquals(1, added)
    }

    @Test fun cards_show_labeled_pause_controls_and_open_edit() {
        val repo = FakeRepository(MutableStateFlow(listOf(home(1, "妈妈"), home(2, "爸爸"))))
        val vm = HomeViewModel(repo, FakeCoordinator(), Clock.fixed(now, zone), zone, emptyFlow())
        var edited: Long? = null
        composeRule.setContent { CarePillTheme { HomeScreen(vm, {}, { edited = it }, { _ -> }) } }
        composeRule.onAllNodesWithText("暂停今日提醒").assertCountEquals(2)
        composeRule.onNode(hasText("妈妈") and hasClickAction()).performClick()
        assertEquals(1L, edited)
    }

    @Test fun pending_pause_disables_card_edit_until_operation_finishes() {
        val repo = FakeRepository(MutableStateFlow(listOf(home(1, "妈妈"))))
        val coordinator = FakeCoordinator().also { it.pauseGate = CompletableDeferred() }
        val vm = HomeViewModel(repo, coordinator, Clock.fixed(now, zone), zone, emptyFlow())
        var edited: Long? = null
        composeRule.setContent { CarePillTheme { HomeScreen(vm, {}, { edited = it }, { _ -> }) } }
        composeRule.onNodeWithContentDescription("暂停今日提醒").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("妈妈") and hasClickAction()).assertIsNotEnabled()
        assertEquals(null, edited)
        coordinator.pauseGate!!.complete(Unit)
    }

    private fun home(id: Long, member: String) = HomePlan(
        MedicationPlan(id, id, member, "维生素", "1 片", listOf(LocalTime.of(9, 0)), FrequencyType.DAILY, emptySet(), LocalDate.of(2026, 8, 20), null, "", null),
        now.plusSeconds(id * 600),
    )

    private class FakeRepository(private val home: MutableStateFlow<List<HomePlan>>) : CarePillRepository {
        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = home
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> = emptyFlow()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft) = 1L
        override suspend fun archivePlan(planId: Long, at: Instant) = Unit
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = Unit
        override suspend fun activePlans(): List<MedicationPlan> = emptyList()
        override suspend fun plan(planId: Long): MedicationPlan? = null
        override suspend fun event(eventId: Long): DoseEvent? = null
        override suspend fun saveEvent(event: DoseEvent): Long = event.id
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = emptyList()
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> = emptyList()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>) = emptyList<DoseEvent>()
    }

    private class FakeCoordinator : ReminderCoordinator {
        var pauseGate: CompletableDeferred<Unit>? = null
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) { pauseGate?.await() }
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }
}
