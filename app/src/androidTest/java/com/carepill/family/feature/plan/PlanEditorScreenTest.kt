package com.carepill.family.feature.plan

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.Member
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.ApplyResult
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderCoordinator
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.ui.theme.CarePillTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class PlanEditorScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun weekday_picker_is_only_visible_for_weekly_frequency() {
        val repository = EmptyRepository()
        val viewModel = PlanEditorViewModel(repository, EmptyCoordinator())
        composeRule.setContent { CarePillTheme { PlanEditorScreen(viewModel) {} } }

        composeRule.onNodeWithText("每天").assertIsDisplayed()
        composeRule.onNodeWithText("每周").performClick()
        composeRule.onNodeWithText("每周日期").assertIsDisplayed()
        composeRule.onNodeWithText("备注（选填）").assertIsDisplayed()
    }

    private class EmptyCoordinator : ReminderCoordinator {
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }

    private class EmptyRepository : CarePillRepository {
        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = emptyFlow()
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> = emptyFlow()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long = 1L
        override suspend fun archivePlan(planId: Long, at: Instant) = Unit
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = Unit
        override suspend fun activePlans(): List<MedicationPlan> = emptyList()
        override suspend fun plan(planId: Long): MedicationPlan? = null
        override suspend fun event(eventId: Long): DoseEvent? = null
        override suspend fun saveEvent(event: DoseEvent): Long = event.id
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = emptyList()
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> = emptyList()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> = emptyList()
        override fun observeMembers(): Flow<List<Member>> = emptyFlow()
    }
}
