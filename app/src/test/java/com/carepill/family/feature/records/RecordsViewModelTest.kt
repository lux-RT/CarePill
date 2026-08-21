package com.carepill.family.feature.records

import com.carepill.family.core.model.*
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.*
import java.time.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecordsViewModelTest {
    private val now = Instant.parse("2026-08-20T01:00:00Z")
    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun month_range_is_exact_device_zone_half_open_boundary() = runTest {
        val repository = FakeRepository()
        val viewModel = RecordsViewModel(repository, FakeCoordinator(), Clock.fixed(now, shanghai), { shanghai })
        runCurrent()

        assertEquals(
            InstantRange(
                Instant.parse("2026-08-01T00:00:00+08:00"),
                Instant.parse("2026-09-01T00:00:00+08:00"),
            ),
            repository.ranges.single(),
        )
    }

    @Test fun default_zone_provider_uses_system_zone_not_clock_zone() = runTest {
        val clockZone = ZoneId.of("America/Los_Angeles")
        val repository = FakeRepository()
        val viewModel = RecordsViewModel(repository, FakeCoordinator(), Clock.fixed(now, clockZone))
        runCurrent()

        val systemZone = ZoneId.systemDefault()
        assertEquals(systemZone, viewModel.state.value.zoneId)
        assertEquals(
            YearMonth.now(Clock.fixed(now, systemZone)).atDay(1).atStartOfDay(systemZone).toInstant(),
            repository.ranges.single().startInclusive,
        )
    }

    @Test fun taken_statistics_include_manual_records_but_missed_only_missed() = runTest {
        val repository = FakeRepository(
            events = listOf(
                event(1, DoseStatus.TAKEN),
                event(2, DoseStatus.MANUALLY_RECORDED),
                event(3, DoseStatus.MISSED),
                event(4, DoseStatus.PAUSED_TODAY),
                event(5, DoseStatus.UNABLE_TO_NOTIFY),
            ),
        )
        val viewModel = RecordsViewModel(repository, FakeCoordinator(), Clock.fixed(now, shanghai), { shanghai })
        runCurrent()

        assertEquals(2, viewModel.state.value.takenCount)
        assertEquals(1, viewModel.state.value.missedCount)
    }

    @Test fun member_and_month_changes_requery_with_current_zone() = runTest {
        var zone = shanghai
        val repository = FakeRepository()
        val viewModel = RecordsViewModel(repository, FakeCoordinator(), Clock.fixed(now, shanghai), { zone })
        runCurrent()
        viewModel.selectMember(7)
        viewModel.setMonth(YearMonth.of(2026, 7))
        runCurrent()
        zone = ZoneId.of("America/Los_Angeles")
        viewModel.refresh()
        runCurrent()

        assertEquals(7L, repository.memberIds.last())
        assertEquals(YearMonth.of(2026, 7), viewModel.state.value.month)
        assertEquals(ZoneId.of("America/Los_Angeles"), repository.zones.last())
        assertEquals(
            Instant.parse("2026-07-01T00:00:00-07:00"),
            repository.ranges.last().startInclusive,
        )
    }

    @Test fun correction_is_only_offered_for_missed_and_requires_confirmation() = runTest {
        val missed = event(1, DoseStatus.MISSED)
        val taken = event(2, DoseStatus.TAKEN)
        val repository = FakeRepository(events = listOf(missed, taken))
        val coordinator = FakeCoordinator()
        val viewModel = RecordsViewModel(repository, coordinator, Clock.fixed(now, shanghai), { shanghai })
        runCurrent()

        assertTrue(viewModel.canCorrect(missed))
        assertFalse(viewModel.canCorrect(taken))
        viewModel.requestCorrection(missed.id)
        runCurrent()
        assertEquals(missed.id, viewModel.state.value.correctionEventId)
        assertTrue(coordinator.calls.isEmpty())
    }

    @Test fun correction_applies_manual_record_and_refreshes_once() = runTest {
        val missed = event(1, DoseStatus.MISSED)
        val repository = FakeRepository(events = listOf(missed))
        val coordinator = FakeCoordinator(ApplyResult.Applied(missed.copy(status = DoseStatus.MANUALLY_RECORDED, manuallyRecordedAt = now)))
        val viewModel = RecordsViewModel(repository, coordinator, Clock.fixed(now, shanghai), { shanghai })
        runCurrent()
        viewModel.confirmCorrection(missed.id)
        runCurrent()

        assertEquals(listOf(1L), coordinator.calls)
        assertTrue(viewModel.state.value.correctionEventId == null)
        assertTrue(repository.ranges.size >= 2)
    }

    @Test fun duplicate_correction_taps_are_ignored_and_failure_is_exposed() = runTest {
        val missed = event(1, DoseStatus.MISSED)
        val repository = FakeRepository(events = listOf(missed))
        val gate = CompletableDeferred<Unit>()
        val coordinator = FakeCoordinator(ApplyResult.Ignored(missed), gate)
        val viewModel = RecordsViewModel(repository, coordinator, Clock.fixed(now, shanghai), { shanghai })
        runCurrent()
        viewModel.requestCorrection(missed.id)
        viewModel.confirmCorrection(missed.id)
        viewModel.confirmCorrection(missed.id)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(1L), coordinator.calls)
        assertNotNull(viewModel.state.value.errorMessage)
        assertFalse(viewModel.state.value.pendingCorrectionIds.contains(missed.id))
    }

    @Test fun correction_is_cleared_when_record_is_no_longer_missed() = runTest {
        val missed = event(1, DoseStatus.MISSED)
        val repository = FakeRepository(events = listOf(missed))
        val viewModel = RecordsViewModel(repository, FakeCoordinator(), Clock.fixed(now, shanghai), { shanghai })
        runCurrent()
        viewModel.requestCorrection(missed.id)
        repository.emitEvents(listOf(missed.copy(status = DoseStatus.TAKEN)))
        runCurrent()
        viewModel.confirmCorrection(missed.id)
        runCurrent()

        assertNull(viewModel.state.value.correctionEventId)
        assertTrue(viewModel.state.value.pendingCorrectionIds.isEmpty())
        assertNotNull(viewModel.state.value.errorMessage)
    }

    @Test fun rows_keep_original_snapshot_fields_and_local_scheduled_time() = runTest {
        val original = event(1, DoseStatus.MANUALLY_RECORDED).copy(
            scheduledAt = Instant.parse("2026-08-19T16:30:00Z"),
            memberNameSnapshot = "归档爸爸",
            medicineNameSnapshot = "原药名",
            dosageSnapshot = "2 片",
            noteSnapshot = "饭后服用",
        )
        val repository = FakeRepository(events = listOf(original))
        val viewModel = RecordsViewModel(repository, FakeCoordinator(), Clock.fixed(now, shanghai), { shanghai })
        runCurrent()

        val row = viewModel.state.value.records.single()
        assertEquals(original.memberNameSnapshot, row.memberName)
        assertEquals(original.medicineNameSnapshot, row.medicineName)
        assertEquals(original.dosageSnapshot, row.dosage)
        assertEquals(original.noteSnapshot, row.note)
        assertEquals(LocalDateTime.of(2026, 8, 20, 0, 30), row.scheduledLocalTime)
    }

    private fun event(id: Long, status: DoseStatus) = DoseEvent(
        id = id,
        planId = id,
        reminderTimeId = id,
        scheduledAt = Instant.parse("2026-08-10T01:00:00Z"),
        lastAlertedAt = if (status == DoseStatus.MISSED) now.minusSeconds(1800) else null,
        status = status,
        snoozedUntil = null,
        confirmedAt = if (status == DoseStatus.TAKEN) now else null,
        manuallyRecordedAt = if (status == DoseStatus.MANUALLY_RECORDED) now else null,
        unableReason = if (status == DoseStatus.UNABLE_TO_NOTIFY) UnableReason.DEVICE_OFF else null,
        memberNameSnapshot = "成员$id",
        medicineNameSnapshot = "药$id",
        dosageSnapshot = "1 片",
        noteSnapshot = "备注$id",
    )

    private class FakeRepository(events: List<DoseEvent> = emptyList()) : CarePillRepository {
        private val eventState = MutableStateFlow(events)
        val ranges = mutableListOf<InstantRange>()
        val memberIds = mutableListOf<Long?>()
        val zones = mutableListOf<ZoneId>()
        fun emitEvents(events: List<DoseEvent>) { eventState.value = events }
        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> = emptyFlow()
        override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> {
            ranges += range; memberIds += memberId; zones += zoneFrom(range)
            return eventState
        }
        override fun observeMembers(): Flow<List<Member>> = flowOf(listOf(Member(7, "归档爸爸")))
        override fun observeAllMembers(): Flow<List<Member>> = flowOf(listOf(Member(7, "归档爸爸")))
        override suspend fun savePlan(planId: Long?, draft: PlanDraft) = 1L
        override suspend fun archivePlan(planId: Long, at: Instant) = Unit
        override suspend fun setPausedDate(planId: Long, date: LocalDate?) = Unit
        override suspend fun activePlans(): List<MedicationPlan> = emptyList()
        override suspend fun plan(planId: Long): MedicationPlan? = null
        override suspend fun event(eventId: Long): DoseEvent? = eventState.value.firstOrNull { it.id == eventId }
        override suspend fun saveEvent(event: DoseEvent): Long = event.id
        override suspend fun pendingEvents(planId: Long): List<DoseEvent> = emptyList()
        override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> = emptyList()
        override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>) = emptyList<DoseEvent>()

        private fun zoneFrom(range: InstantRange) = if (range.startInclusive == Instant.parse("2026-07-01T07:00:00Z")) ZoneId.of("America/Los_Angeles") else ZoneId.of("Asia/Shanghai")
    }

    private class FakeCoordinator(
        private val result: ApplyResult = ApplyResult.Missing,
        private val gate: CompletableDeferred<Unit>? = null,
    ) : ReminderCoordinator {
        val calls = mutableListOf<Long>()
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult {
            calls += eventId
            gate?.await()
            return result
        }
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }
}
