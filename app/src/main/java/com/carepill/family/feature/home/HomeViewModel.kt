package com.carepill.family.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.PermissionSnapshot
import com.carepill.family.reminder.ReminderCoordinator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: CarePillRepository,
    private val coordinator: ReminderCoordinator,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneId: ZoneId = clock.zone,
    ticker: Flow<Unit> = defaultTicker(),
    private val zoneProvider: () -> ZoneId = { zoneId },
    private val permissionSnapshotProvider: () -> PermissionSnapshot = {
        PermissionSnapshot(notifications = true, exactAlarms = true, fullScreen = true)
    },
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()
    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    init {
        refreshPermissions()
        viewModelScope.launch {
            merge(ticker, refreshRequests)
                .onStart { emit(Unit) }
                .flatMapLatest {
                    val currentZone = zoneProvider()
                    repository.observeHome(Instant.now(clock), currentZone).map { currentZone to it }
                }
                .onEach { (currentZone, plans) ->
                    val cards = plans.map { homePlan ->
                        HomePlanUi(
                            id = homePlan.plan.id,
                            memberName = homePlan.plan.memberName,
                            medicineName = homePlan.plan.medicineName,
                            dosage = homePlan.plan.dosage,
                            frequency = homePlan.plan.frequency,
                            frequencySummary = frequencySummary(homePlan.plan.frequency, homePlan.plan.weekDays),
                            nextAt = homePlan.nextAt,
                            pausedToday = homePlan.plan.pausedDate == today(currentZone),
                        )
                    }.sortedWith(compareBy<HomePlanUi> { it.nextAt == null }.thenBy { it.nextAt }.thenBy { it.id })
                    _state.update {
                        it.copy(isLoading = false, zoneId = currentZone, plans = cards, next = cards.firstOrNull { card -> card.nextAt != null }, errorMessage = null)
                    }
                }
                .catch { error ->
                    _state.update { it.copy(isLoading = false, errorMessage = error.message ?: "加载失败") }
                }
                .collect()
        }
    }

    fun onPauseChanged(planId: Long, paused: Boolean) {
        val current = _state.value.plans.firstOrNull { it.id == planId } ?: return
        if (planId in _state.value.pendingPlanIds || current.pausedToday == paused) return
        _state.update { it.copy(pendingPlanIds = it.pendingPlanIds + planId, errorMessage = null) }
        viewModelScope.launch {
            try {
                val now = Instant.now(clock)
                val currentZone = zoneProvider()
                if (paused) coordinator.pauseToday(planId, today(currentZone), now, currentZone)
                else coordinator.resumeToday(planId, now, currentZone)
                _state.update { state ->
                    val updated = state.plans.map { card ->
                        if (card.id == planId) card.copy(pausedToday = paused, nextAt = if (paused) null else card.nextAt) else card
                    }.sortedWith(compareBy<HomePlanUi> { it.nextAt == null }.thenBy { it.nextAt }.thenBy { it.id })
                    state.copy(plans = updated, next = updated.firstOrNull { card -> card.nextAt != null }, pendingPlanIds = state.pendingPlanIds - planId)
                }
            } catch (error: Throwable) {
                _state.update { it.copy(pendingPlanIds = it.pendingPlanIds - planId, errorMessage = error.message ?: "更新提醒失败") }
            }
        }
    }

    fun refreshPermissions() {
        _state.update { it.copy(permissionBanner = permissionBanner(permissionSnapshotProvider())) }
    }

    fun refreshHome() {
        refreshRequests.tryEmit(Unit)
    }

    private fun today(currentZone: ZoneId): LocalDate = LocalDate.now(clock.withZone(currentZone))

    private fun permissionBanner(snapshot: PermissionSnapshot): HomePermissionBanner? = when {
        !snapshot.notifications -> HomePermissionBanner(HomePermissionReason.NOTIFICATIONS)
        !snapshot.exactAlarms -> HomePermissionBanner(HomePermissionReason.EXACT_ALARMS)
        !snapshot.fullScreen -> HomePermissionBanner(HomePermissionReason.FULL_SCREEN)
        else -> null
    }

    private fun frequencySummary(frequency: FrequencyType, weekDays: Set<java.time.DayOfWeek>): String = when (frequency) {
        FrequencyType.DAILY -> "每天"
        FrequencyType.WEEKLY -> "每周" + weekDays.sorted().joinToString("、") { day ->
            when (day) {
                java.time.DayOfWeek.MONDAY -> "一"
                java.time.DayOfWeek.TUESDAY -> "二"
                java.time.DayOfWeek.WEDNESDAY -> "三"
                java.time.DayOfWeek.THURSDAY -> "四"
                java.time.DayOfWeek.FRIDAY -> "五"
                java.time.DayOfWeek.SATURDAY -> "六"
                java.time.DayOfWeek.SUNDAY -> "日"
            }
        }
    }

    companion object {
        private fun defaultTicker(): Flow<Unit> = kotlinx.coroutines.flow.flow {
            while (currentCoroutineContext().isActive) {
                delay(60_000)
                emit(Unit)
            }
        }
    }
}
