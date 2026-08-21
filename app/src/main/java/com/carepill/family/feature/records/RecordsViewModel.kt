package com.carepill.family.feature.records

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.ApplyResult
import com.carepill.family.reminder.ReminderCoordinator
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class RecordsViewModel(
    private val repository: CarePillRepository,
    private val coordinator: ReminderCoordinator,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
    ticker: Flow<Unit> = kotlinx.coroutines.flow.emptyFlow(),
) : ViewModel() {
    private val initialZone = zoneProvider()
    private val _state = MutableStateFlow(
        RecordsUiState(
            month = YearMonth.now(clock.withZone(initialZone)),
            zoneId = initialZone,
        ),
    )
    val state = _state.asStateFlow()
    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    init {
        viewModelScope.launch {
            merge(ticker, refreshRequests)
                .onStart { emit(Unit) }
                .flatMapLatest {
                    val currentZone = zoneProvider()
                    val month = _state.value.month
                    val memberId = _state.value.selectedMemberId
                    val range = month.toInstantRange(currentZone)
                    combine(
                        repository.observeRecords(range, memberId),
                        repository.observeAllMembers(),
                    ) { events, members ->
                        RecordsData(currentZone, range, events, members)
                    }
                }
                .onEach { data ->
                    val rows = data.events
                        .sortedWith(compareByDescending<com.carepill.family.core.model.DoseEvent> { it.scheduledAt }.thenByDescending { it.id })
                        .map { it.toRecordRow(data.zoneId) }
                    _state.update {
                        it.copy(
                            isLoading = false,
                            zoneId = data.zoneId,
                            range = data.range,
                            members = data.members,
                            takenCount = data.events.count { event -> event.status in TAKEN_STATUSES },
                            missedCount = data.events.count { event -> event.status == DoseStatus.MISSED },
                            records = rows,
                        )
                    }
                }
                .catch { error ->
                    _state.update { it.copy(isLoading = false, errorMessage = error.message ?: "加载记录失败") }
                }
                .collect()
        }
    }

    fun previousMonth() = setMonth(_state.value.month.minusMonths(1))

    fun nextMonth() = setMonth(_state.value.month.plusMonths(1))

    fun setMonth(month: YearMonth) {
        if (_state.value.month == month) return
        _state.update { it.copy(month = month, isLoading = true, errorMessage = null) }
        refreshRequests.tryEmit(Unit)
    }

    fun selectMember(memberId: Long?) {
        if (_state.value.selectedMemberId == memberId) return
        _state.update { it.copy(selectedMemberId = memberId, isLoading = true, errorMessage = null) }
        refreshRequests.tryEmit(Unit)
    }

    fun refresh() = refreshRequests.tryEmit(Unit)

    fun canCorrect(event: com.carepill.family.core.model.DoseEvent): Boolean = event.status == DoseStatus.MISSED

    fun requestCorrection(eventId: Long) {
        val event = _state.value.records.firstOrNull { it.event.id == eventId }?.event ?: return
        if (!canCorrect(event) || eventId in _state.value.pendingCorrectionIds) return
        _state.update { it.copy(correctionEventId = eventId, errorMessage = null) }
    }

    fun dismissCorrection() {
        _state.update { it.copy(correctionEventId = null) }
    }

    fun confirmCorrection(eventId: Long) {
        val current = _state.value
        val event = current.records.firstOrNull { it.event.id == eventId }?.event
        if (event == null) {
            _state.update {
                it.copy(
                    correctionEventId = null,
                    pendingCorrectionIds = it.pendingCorrectionIds - eventId,
                    errorMessage = "记录不存在，未能补记",
                )
            }
            return
        }
        if (!canCorrect(event)) {
            _state.update {
                it.copy(
                    correctionEventId = null,
                    pendingCorrectionIds = it.pendingCorrectionIds - eventId,
                    errorMessage = "该记录已不是漏服状态，未补记",
                )
            }
            return
        }
        if (eventId in current.pendingCorrectionIds) return
        _state.update {
            it.copy(
                correctionEventId = null,
                pendingCorrectionIds = it.pendingCorrectionIds + eventId,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            try {
                when (coordinator.apply(eventId, DoseAction.ManualRecord, Instant.now(clock), zoneProvider())) {
                    is ApplyResult.Applied -> refresh()
                    is ApplyResult.Ignored -> {
                        setCorrectionError("该记录已经处理，未重复补记")
                        refresh()
                    }
                    ApplyResult.Missing -> {
                        setCorrectionError("记录不存在，未能补记")
                        refresh()
                    }
                }
            } catch (error: Throwable) {
                setCorrectionError(error.message ?: "补记失败")
                refresh()
            } finally {
                _state.update { it.copy(pendingCorrectionIds = it.pendingCorrectionIds - eventId) }
            }
        }
    }

    fun confirmCorrection() {
        _state.value.correctionEventId?.let(::confirmCorrection)
    }

    private fun setCorrectionError(message: String) {
        _state.update { it.copy(errorMessage = message) }
    }

    private data class RecordsData(
        val zoneId: ZoneId,
        val range: InstantRange,
        val events: List<com.carepill.family.core.model.DoseEvent>,
        val members: List<com.carepill.family.core.model.Member>,
    )

    private companion object {
        val TAKEN_STATUSES = setOf(DoseStatus.TAKEN, DoseStatus.MANUALLY_RECORDED)

    }
}
