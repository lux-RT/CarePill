package com.carepill.family.feature.settings

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.Member
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.ApplyResult
import com.carepill.family.reminder.PermissionSnapshot
import com.carepill.family.reminder.ReconcileCause
import com.carepill.family.reminder.ReminderCoordinator
import com.carepill.family.feature.settings.backup.RestoreResult
import com.carepill.family.feature.settings.backup.RestoreWarning
import com.carepill.family.core.schedule.DoseAction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val now = Instant.parse("2026-08-20T00:00:00Z")
    private lateinit var repository: FakeRepository
    private lateinit var coordinator: FakeCoordinator

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = FakeRepository()
        coordinator = FakeCoordinator()
        coordinator.onStop = { repository.order += "stop:$it" }
        coordinator.onReconcile = { repository.order += "reconcile" }
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun onboarding_requests_one_missing_capability_at_a_time() {
        val state = viewModel().stateFor(PermissionSnapshot(false, false, false))
        assertEquals(PermissionStep.NOTIFICATIONS, state.nextStep)
        assertEquals("允许通知后，CarePill 才能在后台提醒吃药。", state.explanation)
    }

    @Test fun onboarding_prioritizes_exact_alarm_after_notifications() {
        val state = viewModel().stateFor(PermissionSnapshot(true, false, false))
        assertEquals(PermissionStep.EXACT_ALARMS, state.nextStep)
        assertEquals("允许精确闹钟后，CarePill 才能在设定的时间提醒。", state.explanation)
    }

    @Test fun onboarding_shows_full_screen_last_and_complete_when_all_granted() {
        val viewModel = viewModel()
        assertEquals(PermissionStep.FULL_SCREEN, viewModel.stateFor(PermissionSnapshot(true, true, false)).nextStep)
        assertEquals(PermissionStep.COMPLETE, viewModel.stateFor(PermissionSnapshot(true, true, true)).nextStep)
    }

    @Test fun refresh_on_resume_replaces_stale_permission_status() = runTest {
        var snapshot = PermissionSnapshot(false, true, true)
        val viewModel = viewModel(snapshot = { snapshot })
        runCurrent()
        assertEquals(PermissionStep.NOTIFICATIONS, viewModel.state.value.nextStep)
        snapshot = PermissionSnapshot(true, true, true)
        viewModel.refreshPermissions()
        assertEquals(PermissionStep.COMPLETE, viewModel.state.value.nextStep)
    }

    @Test fun member_archive_cancels_all_plan_alarms_before_repository_transaction() = runTest {
        repository.activePlanIds = listOf(11L, 12L)
        val viewModel = viewModel()
        viewModel.archiveMember(7L)
        runCurrent()
        assertEquals(listOf(11L, 12L), coordinator.stoppedPlans)
        assertEquals(listOf("stop:11", "stop:12", "archive:7", "reconcile"), repository.order)
        assertFalse(viewModel.state.value.isArchiving)
    }

    @Test fun member_archive_failure_keeps_member_and_reports_error() = runTest {
        repository.activePlanIds = listOf(11L)
        coordinator.stopError = IllegalStateException("alarm unavailable")
        val viewModel = viewModel()
        viewModel.archiveMember(7L)
        runCurrent()
        assertTrue(viewModel.state.value.errorMessage!!.contains("alarm unavailable"))
        assertEquals(listOf("reconcile"), repository.order)
        assertEquals(1, coordinator.reconcileCalls)
    }

    @Test fun repository_archive_failure_restores_active_reminders_and_keeps_original_error() = runTest {
        repository.activePlanIds = listOf(11L)
        repository.archiveError = IllegalStateException("archive failed")
        val viewModel = viewModel()
        viewModel.archiveMember(7L)
        runCurrent()

        assertEquals(1, coordinator.reconcileCalls)
        assertEquals("archive failed", viewModel.state.value.errorMessage)
        assertEquals(null, viewModel.state.value.archiveWarning)
    }

    @Test fun post_commit_reconcile_failure_reports_archived_warning_without_rollback() = runTest {
        repository.activePlanIds = listOf(11L)
        coordinator.reconcileError = IllegalStateException("permission missing")
        val viewModel = viewModel()
        viewModel.archiveMember(7L)
        runCurrent()

        assertEquals(listOf("stop:11", "archive:7"), repository.order)
        assertTrue(viewModel.state.value.archiveWarning!!.contains("成员已归档"))
        assertTrue(viewModel.state.value.errorMessage!!.contains("permission missing"))
    }

    @Test fun restore_warnings_name_the_actual_failed_side_effect() {
        assertEquals("数据已恢复。旧提醒清理未完全完成。", RestoreResult.RestoredWithWarnings(setOf(RestoreWarning.ALARM_CLEANUP)).warningMessage())
        assertEquals("数据已恢复。新提醒重建失败，请检查提醒权限后重试。", RestoreResult.RestoredWithWarnings(setOf(RestoreWarning.RECONCILE)).warningMessage())
    }

    private fun viewModel(snapshot: () -> PermissionSnapshot = { PermissionSnapshot(false, false, false) }) =
        SettingsViewModel(repository, coordinator, snapshot, clock = java.time.Clock.fixed(now, ZoneId.of("UTC")))

    private class FakeCoordinator : ReminderCoordinator {
        val stoppedPlans = mutableListOf<Long>()
        var stopError: Throwable? = null
        var reconcileError: Throwable? = null
        var reconcileCalls = 0
        var onStop: (Long) -> Unit = {}
        var onReconcile: () -> Unit = {}
        override suspend fun stopPlan(planId: Long) {
            stopError?.let { throw it }
            stoppedPlans += planId
            onStop(planId)
        }
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) {
            reconcileCalls++
            reconcileError?.let { throw it }
            onReconcile()
        }
    }

    private class FakeRepository : CarePillRepository {
        val members = MutableStateFlow(listOf(Member(7L, "爸爸")))
        val order = mutableListOf<String>()
        var activePlanIds = emptyList<Long>()
        var archiveError: Throwable? = null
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
        override fun observeMembers(): Flow<List<Member>> = members
        override suspend fun activePlanIdsForMember(id: Long): List<Long> = activePlanIds
        override suspend fun archiveMember(id: Long, at: Instant) {
            archiveError?.let { throw it }
            order += "archive:$id"
        }
    }
}
