package com.carepill.family.feature.plan

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.Member
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.ReminderCoordinator
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test

@kotlinx.coroutines.ExperimentalCoroutinesApi
class PlanEditorViewModelTest {
    private val now = Instant.parse("2026-08-20T00:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun daily_frequency_hides_and_clears_weekday_requirement() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.FrequencyChanged(FrequencyType.WEEKLY))
        viewModel.onEvent(PlanEditorEvent.WeekDayToggled(DayOfWeek.MONDAY))
        viewModel.onEvent(PlanEditorEvent.FrequencyChanged(FrequencyType.DAILY))

        assertFalse(viewModel.state.value.showWeekDays)
        assertTrue(viewModel.state.value.weekDays.isEmpty())
        assertNull(viewModel.state.value.validation.errors["weekDays"])
    }

    @Test
    fun weekly_save_without_weekday_reports_validation() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.FrequencyChanged(FrequencyType.WEEKLY))
        viewModel.onEvent(PlanEditorEvent.Save)

        assertEquals("请至少选择一天", viewModel.state.value.validation.errors["weekDays"])
        assertTrue(fakeRepository.saveCalls.isEmpty())
    }

    @Test
    fun multiple_times_can_be_added_and_removed() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(8, 0)))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(20, 0)))
        viewModel.onEvent(PlanEditorEvent.TimeRemoved(LocalTime.of(8, 0)))

        assertEquals(listOf(LocalTime.of(20, 0)), viewModel.state.value.times)
    }

    @Test
    fun notes_and_medicine_are_normalized_on_save() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.MemberSelected(1L))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(8, 0)))
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("  阿司匹林  "))
        viewModel.onEvent(PlanEditorEvent.NoteChanged("  饭后  "))
        viewModel.onEvent(PlanEditorEvent.Save)
        runCurrent()

        assertEquals("阿司匹林", fakeRepository.lastDraft?.medicineName)
        assertEquals("饭后", fakeRepository.lastDraft?.note)
    }

    @Test
    fun edit_mode_loads_existing_plan() = runTest {
        val viewModel = viewModel(planId = 17L)
        runCurrent()

        assertEquals("维生素", viewModel.state.value.medicineName)
        assertEquals(listOf(LocalTime.of(9, 30)), viewModel.state.value.times)
        assertTrue(viewModel.state.value.isEditing)
    }

    @Test
    fun valid_save_persists_reconciles_only_that_plan_and_closes() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.MemberSelected(1L))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(8, 0)))
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("阿司匹林"))
        viewModel.onEvent(PlanEditorEvent.Save)
        runCurrent()

        assertNull(fakeRepository.saveCalls.single().first)
        assertEquals(listOf(17L), fakeCoordinator.reconciledPlans)
        assertEquals(PlanEditorEffect.Close, viewModel.effects.first())
    }

    @Test
    fun save_failure_keeps_editor_open() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.MemberSelected(1L))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(8, 0)))
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("阿司匹林"))
        fakeRepository.saveError = IllegalStateException("disk")
        viewModel.onEvent(PlanEditorEvent.Save)
        runCurrent()

        assertFalse(viewModel.state.value.isSaving)
        assertTrue(viewModel.state.value.errorMessage!!.contains("disk"))
        assertTrue(fakeCoordinator.reconciledPlans.isEmpty())
    }

    @Test
    fun duplicate_save_is_ignored_while_first_save_is_running() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.MemberSelected(1L))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(8, 0)))
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("阿司匹林"))
        fakeRepository.saveGate = kotlinx.coroutines.CompletableDeferred()
        viewModel.onEvent(PlanEditorEvent.Save)
        viewModel.onEvent(PlanEditorEvent.Save)
        runCurrent()

        assertEquals(1, fakeRepository.saveInvocations)
        assertTrue(viewModel.state.value.isSaving)
        fakeRepository.saveGate!!.complete(Unit)
    }

    @Test
    fun archive_requires_confirmation_then_archives_and_closes() = runTest {
        val viewModel = viewModel(planId = 17L)
        runCurrent()
        viewModel.onEvent(PlanEditorEvent.ArchiveClicked)
        assertTrue(viewModel.state.value.showArchiveConfirmation)

        viewModel.onEvent(PlanEditorEvent.ArchiveConfirmed)
        runCurrent()

        assertEquals(listOf(17L), fakeRepository.archivedPlans)
        assertEquals(PlanEditorEffect.Close, viewModel.effects.first())
    }

    @Test
    fun archive_reconciles_the_archived_plan_before_closing() = runTest {
        val viewModel = viewModel(planId = 17L)
        runCurrent()
        viewModel.onEvent(PlanEditorEvent.ArchiveClicked)
        viewModel.onEvent(PlanEditorEvent.ArchiveConfirmed)
        runCurrent()

        assertEquals(listOf(17L), fakeCoordinator.reconciledPlans)
        assertEquals(PlanEditorEffect.Close, viewModel.effects.first())
    }

    @Test
    fun retry_after_reconcile_failure_updates_the_same_new_plan() = runTest {
        val viewModel = viewModel()
        fakeCoordinator.failNextReconcile = true
        viewModel.onEvent(PlanEditorEvent.MemberSelected(1L))
        viewModel.onEvent(PlanEditorEvent.TimeAdded(LocalTime.of(8, 0)))
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("阿司匹林"))
        viewModel.onEvent(PlanEditorEvent.Save)
        runCurrent()
        viewModel.onEvent(PlanEditorEvent.Save)
        runCurrent()

        assertEquals(listOf(null, 17L), fakeRepository.saveCalls.map { it.first })
        assertEquals(2, fakeCoordinator.reconciledPlans.size)
    }

    @Test
    fun edit_load_does_not_overwrite_a_quick_user_edit() = runTest {
        val viewModel = viewModel(planId = 17L)
        fakeRepository.planGate = kotlinx.coroutines.CompletableDeferred()
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("用户输入"))
        fakeRepository.planGate!!.complete(Unit)
        runCurrent()

        assertEquals("用户输入", viewModel.state.value.medicineName)
        assertFalse(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.isDirty)
    }

    @Test
    fun invalid_validation_preserves_raw_text_fields() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PlanEditorEvent.MedicineChanged("  "))
        viewModel.onEvent(PlanEditorEvent.DosageChanged("  1 片  "))
        viewModel.onEvent(PlanEditorEvent.NoteChanged("  饭后  "))
        viewModel.onEvent(PlanEditorEvent.Save)

        assertEquals("  ", viewModel.state.value.medicineName)
        assertEquals("  1 片  ", viewModel.state.value.dosage)
        assertEquals("  饭后  ", viewModel.state.value.note)
    }

    private lateinit var fakeRepository: FakeRepository
    private lateinit var fakeCoordinator: FakeCoordinator

    @Before
    fun setUpMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMainDispatcher() {
        Dispatchers.resetMain()
    }

    private fun viewModel(planId: Long? = null): PlanEditorViewModel {
        fakeRepository = FakeRepository()
        fakeCoordinator = FakeCoordinator()
        return PlanEditorViewModel(
            repository = fakeRepository,
            coordinator = fakeCoordinator,
            planId = planId,
            clock = Clock.fixed(now, zone),
            zoneId = zone,
        )
    }

    private class FakeCoordinator : ReminderCoordinator {
        val reconciledPlans = mutableListOf<Long>()
        var failNextReconcile = false

        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) {
            reconciledPlans += planId
            if (failNextReconcile) {
                failNextReconcile = false
                error("reconcile failed")
            }
        }

        override suspend fun apply(
            eventId: Long,
            action: com.carepill.family.core.schedule.DoseAction,
            now: Instant,
            zoneId: ZoneId,
        ) = com.carepill.family.reminder.ApplyResult.Missing

        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(
            now: Instant,
            zoneId: ZoneId,
            cause: com.carepill.family.reminder.ReconcileCause,
        ) = Unit
    }

    private class FakeRepository : CarePillRepository {
        val members = MutableStateFlow(listOf(Member(1L, "妈妈")))
        val saveCalls = mutableListOf<Pair<Long?, PlanDraft>>()
        var saveInvocations = 0
        val archivedPlans = mutableListOf<Long>()
        var lastDraft: PlanDraft? = null
        var saveError: Throwable? = null
        var saveGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        var planGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = emptyFlow()
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> = emptyFlow()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long {
            saveInvocations++
            saveGate?.await()
            saveError?.let { throw it }
            saveCalls += planId to draft
            lastDraft = draft
            return 17L
        }
        override suspend fun archivePlan(planId: Long, at: Instant) { archivedPlans += planId }
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = Unit
        override suspend fun activePlans(): List<MedicationPlan> = emptyList()
        override suspend fun plan(planId: Long): MedicationPlan? {
            planGate?.await()
            return if (planId == 17L) {
                MedicationPlan(
                    id = 17L,
                    memberId = 1L,
                    memberName = "妈妈",
                    medicineName = "维生素",
                    dosage = "1 片",
                    times = listOf(LocalTime.of(9, 30)),
                    frequency = FrequencyType.DAILY,
                    weekDays = emptySet(),
                    startDate = LocalDate.of(2026, 8, 20),
                    endDate = null,
                    note = "饭后",
                    pausedDate = null,
                )
            } else null
        }
        override suspend fun event(eventId: Long): DoseEvent? = null
        override suspend fun saveEvent(event: DoseEvent): Long = event.id
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = emptyList()
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> = emptyList()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> = emptyList()
        override fun observeMembers(): Flow<List<Member>> = members
        override suspend fun archiveMember(id: Long, at: Instant) = Unit
    }
}
