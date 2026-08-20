package com.carepill.family.feature.home

import com.carepill.family.core.model.*
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.*
import com.carepill.family.core.schedule.DoseAction
import java.time.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val now = Instant.parse("2026-08-20T00:00:00Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Before fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun tearDown() { Dispatchers.resetMain() }

    @Test fun nearest_occurrence_drives_hero_and_sort_order() = runTest {
        val repo = FakeRepository(MutableStateFlow(listOf(plan(1, "爸爸", now.plusSeconds(3600)), plan(2, "妈妈", now.plusSeconds(600)))))
        val vm = vm(repo); runCurrent()
        assertEquals("妈妈", vm.state.value.next?.memberName)
        assertEquals(listOf("妈妈", "爸爸"), vm.state.value.plans.map { it.memberName })
    }

    @Test fun pause_toggle_calls_pause_then_resume_for_today() = runTest {
        val repo = FakeRepository(MutableStateFlow(listOf(plan(3, "爸爸", now.plusSeconds(3600)))))
        val coordinator = FakeCoordinator(); val vm = vm(repo, coordinator); runCurrent()
        vm.onPauseChanged(3, true); runCurrent(); vm.onPauseChanged(3, false); runCurrent()
        assertEquals(listOf("pause:3:2026-08-20", "resume:3"), coordinator.calls)
    }

    @Test fun duplicate_pause_taps_are_ignored_while_operation_is_running() = runTest {
        val repo = FakeRepository(MutableStateFlow(listOf(plan(3, "爸爸", now.plusSeconds(3600)))))
        val coordinator = FakeCoordinator().also { it.pauseGate = CompletableDeferred() }
        val vm = vm(repo, coordinator); runCurrent(); vm.onPauseChanged(3, true); vm.onPauseChanged(3, true); runCurrent()
        assertEquals(listOf("pause:3:2026-08-20"), coordinator.calls); coordinator.pauseGate!!.complete(Unit)
    }

    @Test fun failed_pause_clears_pending_state_and_exposes_error() = runTest {
        val repo = FakeRepository(MutableStateFlow(listOf(plan(3, "爸爸", now.plusSeconds(3600)))))
        val coordinator = FakeCoordinator().also { it.pauseError = IllegalStateException("disk") }
        val vm = vm(repo, coordinator); runCurrent(); vm.onPauseChanged(3, true); runCurrent()
        assertFalse(vm.state.value.pendingPlanIds.contains(3)); assertEquals("disk", vm.state.value.errorMessage)
    }

    @Test fun ticker_resubscribes_with_a_fresh_clock_boundary() = runTest {
        val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
        val repo = FakeRepository(MutableStateFlow(listOf(plan(1, "妈妈", now.plusSeconds(3600)))))
        val clock = TestClock(now, zone)
        HomeViewModel(repo, FakeCoordinator(), clock, zone, ticks) { PermissionSnapshot(true, true, true) }
            .also { runCurrent(); clock.instant = now.plusSeconds(60); ticks.tryEmit(Unit); runCurrent() }
        assertEquals(2, repo.observedNows.size); assertEquals(now.plusSeconds(60), repo.observedNows.last())
    }

    @Test fun permission_warning_uses_priority_and_clears_only_after_fresh_check_passes() = runTest {
        val repo = FakeRepository(MutableStateFlow(emptyList())); var permission = PermissionSnapshot(false, false, false)
        val vm = HomeViewModel(repo, FakeCoordinator(), Clock.fixed(now, zone), zone, emptyFlow(), permissionSnapshotProvider = { permission }); runCurrent()
        assertEquals(HomePermissionReason.NOTIFICATIONS, vm.state.value.permissionBanner?.reason)
        permission = PermissionSnapshot(true, false, false); vm.refreshPermissions()
        assertEquals(HomePermissionReason.EXACT_ALARMS, vm.state.value.permissionBanner?.reason)
        permission = PermissionSnapshot(true, true, false); vm.refreshPermissions()
        assertEquals(HomePermissionReason.FULL_SCREEN, vm.state.value.permissionBanner?.reason)
        permission = PermissionSnapshot(true, true, true); vm.refreshPermissions(); assertNull(vm.state.value.permissionBanner)
    }

    @Test fun empty_repository_produces_empty_state() = runTest {
        val vm = vm(FakeRepository(MutableStateFlow(emptyList()))); runCurrent()
        assertTrue(vm.state.value.plans.isEmpty()); assertNull(vm.state.value.next)
    }

    @Test fun hero_is_hidden_when_all_plans_have_no_next_occurrence() = runTest {
        val repo = FakeRepository(MutableStateFlow(listOf(plan(1, "妈妈", null), plan(2, "爸爸", null))))
        val vm = vm(repo); runCurrent()
        assertNull(vm.state.value.next)
    }

    @Test fun refreshed_zone_is_used_for_repository_and_pause_date() = runTest {
        val ticks = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        var currentZone = ZoneId.of("Asia/Shanghai")
        val repo = FakeRepository(MutableStateFlow(listOf(plan(1, "妈妈", now.plusSeconds(3600), LocalDate.of(2026, 8, 19)))))
        val vm = HomeViewModel(
            repo, FakeCoordinator(), Clock.fixed(now, zone), zone, ticks,
            zoneProvider = { currentZone },
            permissionSnapshotProvider = { PermissionSnapshot(true, true, true) },
        )
        runCurrent()
        currentZone = ZoneId.of("America/Los_Angeles")
        ticks.tryEmit(Unit); runCurrent()
        assertEquals(currentZone, repo.observedZones.last())
        assertTrue(vm.state.value.plans.single().pausedToday)
    }

    private fun vm(repo: FakeRepository, coordinator: FakeCoordinator = FakeCoordinator()) =
        HomeViewModel(repo, coordinator, Clock.fixed(now, zone), zone, emptyFlow(), permissionSnapshotProvider = { PermissionSnapshot(true, true, true) })

    private fun plan(id: Long, member: String, next: Instant?, pausedDate: LocalDate? = null) = HomePlan(
        MedicationPlan(id, id, member, "维生素", "1 片", listOf(LocalTime.of(9, 0)), FrequencyType.DAILY, emptySet(), LocalDate.of(2026, 8, 20), null, "", pausedDate), next)

    private class TestClock(var instant: Instant, private val zone: ZoneId) : Clock() {
        override fun getZone() = zone; override fun withZone(zone: ZoneId) = TestClock(instant, zone); override fun instant() = instant
    }

    private class FakeRepository(private val home: MutableStateFlow<List<HomePlan>>) : CarePillRepository {
        val observedNows = mutableListOf<Instant>()
        val observedZones = mutableListOf<ZoneId>()
        override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> { observedNows += now; observedZones += zoneId; return home }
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
        val calls = mutableListOf<String>(); var pauseGate: CompletableDeferred<Unit>? = null; var pauseError: Throwable? = null
        override suspend fun reconcilePlan(planId: Long, now: Instant, zoneId: ZoneId) = Unit
        override suspend fun apply(eventId: Long, action: DoseAction, now: Instant, zoneId: ZoneId): ApplyResult = ApplyResult.Missing
        override suspend fun pauseToday(planId: Long, date: LocalDate, now: Instant, zoneId: ZoneId) { calls += "pause:$planId:$date"; pauseGate?.await(); pauseError?.let { throw it } }
        override suspend fun resumeToday(planId: Long, now: Instant, zoneId: ZoneId) { calls += "resume:$planId" }
        override suspend fun reconcileAll(now: Instant, zoneId: ZoneId, cause: ReconcileCause) = Unit
    }
}
