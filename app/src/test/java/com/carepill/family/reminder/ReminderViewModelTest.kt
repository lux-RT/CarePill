package com.carepill.family.reminder

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.data.CarePillRepository
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderViewModelTest {
    private val now = Instant.parse("2026-08-20T00:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun take_stops_presentation_and_finishes_once() = runTest {
        val repository = FakeRepository(event(42, DoseStatus.RINGING))
        val coordinator = FakeCoordinator(ApplyResult.Applied(event(42, DoseStatus.TAKEN)))
        val viewModel = ReminderViewModel(repository, coordinator, 42, clock = java.time.Clock.fixed(now, zone))
        runCurrent()

        viewModel.take()
        viewModel.take()
        runCurrent()

        assertEquals(listOf(DoseAction.Take), coordinator.actions)
        assertEquals(ReminderUiEffect.Finish, viewModel.effects.firstValue())
    }

    @Test
    fun two_minute_timeout_finishes_without_marking_missed() = runTest {
        val coordinator = FakeCoordinator(ApplyResult.Missing)
        val viewModel = ReminderViewModel(
            FakeRepository(event(42, DoseStatus.RINGING)),
            coordinator,
            42,
            clock = java.time.Clock.fixed(now, zone),
            timeoutMillis = 120_000,
        )
        runCurrent()

        testScheduler.advanceTimeBy(120_000)
        runCurrent()

        assertEquals(ReminderUiEffect.Finish, viewModel.effects.firstValue())
        assertTrue(coordinator.actions.isEmpty())
    }

    @Test
    fun accepted_action_stops_presentation_even_when_timeout_finishes_first() = runTest {
        val actionGate = CompletableDeferred<Unit>()
        val stopped = mutableListOf<Long>()
        val viewModel = ReminderViewModel(
            FakeRepository(event(42, DoseStatus.RINGING)),
            FakeCoordinator(ApplyResult.Applied(event(42, DoseStatus.TAKEN)), gate = actionGate),
            42,
            clock = java.time.Clock.fixed(now, zone),
            timeoutMillis = 120_000,
            stopPresentation = ReminderPresentationStopper { stopped += it },
        )
        runCurrent()

        viewModel.take()
        runCurrent()
        testScheduler.advanceTimeBy(120_000)
        runCurrent()
        assertTrue(viewModel.state.value.isFinished)
        assertTrue(stopped.isEmpty())

        actionGate.complete(Unit)
        runCurrent()
        assertEquals(listOf(42L), stopped)
    }

    @Test
    fun failed_action_reenables_controls_and_exposes_error() = runTest {
        val viewModel = ReminderViewModel(
            FakeRepository(event(42, DoseStatus.RINGING)),
            FakeCoordinator(error = IllegalStateException("disk")),
            42,
            clock = java.time.Clock.fixed(now, zone),
        )
        runCurrent()

        viewModel.take()
        runCurrent()

        assertFalse(viewModel.state.value.actionInProgress)
        assertEquals("disk", viewModel.state.value.errorMessage)
        assertFalse(viewModel.state.value.isFinished)
    }

    @Test
    fun missing_or_final_event_finishes_without_showing_stale_content() = runTest {
        val missing = ReminderViewModel(
            FakeRepository(null),
            FakeCoordinator(ApplyResult.Missing),
            42,
            clock = java.time.Clock.fixed(now, zone),
        )
        runCurrent()
        assertTrue(missing.state.value.isMissing)
        assertEquals(ReminderUiEffect.Finish, missing.effects.firstValue())

        val final = ReminderViewModel(
            FakeRepository(event(42, DoseStatus.TAKEN)),
            FakeCoordinator(ApplyResult.Missing),
            42,
            clock = java.time.Clock.fixed(now, zone),
        )
        runCurrent()
        assertTrue(final.state.value.isTerminal)
        assertEquals(ReminderUiEffect.Finish, final.effects.firstValue())
    }

    @Test
    fun loaded_event_is_an_immutable_snapshot() = runTest {
        val original = event(42, DoseStatus.RINGING)
        val repository = FakeRepository(original)
        val viewModel = ReminderViewModel(
            repository,
            FakeCoordinator(ApplyResult.Missing),
            42,
            clock = java.time.Clock.fixed(now, zone),
        )
        runCurrent()

        repository.eventValue = original.copy(medicineNameSnapshot = "新药")
        runCurrent()

        assertEquals("阿司匹林", viewModel.state.value.event?.medicineNameSnapshot)
    }

    private fun event(id: Long, status: DoseStatus) = DoseEvent(
        id = id,
        planId = 3,
        reminderTimeId = 11,
        scheduledAt = now,
        lastAlertedAt = now,
        status = status,
        snoozedUntil = null,
        confirmedAt = null,
        manuallyRecordedAt = null,
        unableReason = null,
        memberNameSnapshot = "妈妈",
        medicineNameSnapshot = "阿司匹林",
        dosageSnapshot = "1片",
        noteSnapshot = "饭后服用",
    )

    private class FakeCoordinator(
        private val result: ApplyResult = ApplyResult.Missing,
        private val error: Throwable? = null,
        private val gate: CompletableDeferred<Unit>? = null,
    ) : ReminderCoordinator {
        val actions = mutableListOf<DoseAction>()

        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult {
            actions += action
            gate?.await()
            error?.let { throw it }
            return result
        }
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }

    private class FakeRepository(var eventValue: DoseEvent?) : CarePillRepository {
        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = emptyFlow()
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> = emptyFlow()
        override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long = error("unused")
        override suspend fun archivePlan(planId: Long, at: Instant) = error("unused")
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = error("unused")
        override suspend fun activePlans(): List<MedicationPlan> = emptyList()
        override suspend fun plan(planId: Long): MedicationPlan? = null
        override suspend fun event(eventId: Long): DoseEvent? = eventValue?.takeIf { it.id == eventId }
        override suspend fun saveEvent(event: DoseEvent): Long = event.id
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = emptyList()
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> = emptyList()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> = emptyList()
    }
}

private suspend fun <T> Flow<T>.firstValue(): T = first()
