package com.carepill.family.feature.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.schedule.PlanValidator
import com.carepill.family.data.CarePillRepository
import com.carepill.family.reminder.ReminderCoordinator
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PlanEditorEvent {
    data class MemberSelected(val memberId: Long) : PlanEditorEvent
    data class MemberCreateSubmitted(val name: String) : PlanEditorEvent
    data class MedicineChanged(val value: String) : PlanEditorEvent
    data class DosageChanged(val value: String) : PlanEditorEvent
    data class TimeAdded(val value: LocalTime) : PlanEditorEvent
    data class TimeRemoved(val value: LocalTime) : PlanEditorEvent
    data class FrequencyChanged(val value: FrequencyType) : PlanEditorEvent
    data class WeekDayToggled(val value: DayOfWeek) : PlanEditorEvent
    data class StartDateChanged(val value: LocalDate) : PlanEditorEvent
    data class EndDateChanged(val value: LocalDate?) : PlanEditorEvent
    data class NoteChanged(val value: String) : PlanEditorEvent
    data object Save : PlanEditorEvent
    data object ArchiveClicked : PlanEditorEvent
    data object ArchiveCancelled : PlanEditorEvent
    data object ArchiveConfirmed : PlanEditorEvent
}

sealed interface PlanEditorEffect {
    data object Close : PlanEditorEffect
}

class PlanEditorViewModel(
    private val repository: CarePillRepository,
    private val coordinator: ReminderCoordinator,
    private val planId: Long? = null,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneId: ZoneId = clock.zone,
) : ViewModel() {
    private val _state = MutableStateFlow(
        PlanEditorUiState(
            startDate = LocalDate.now(clock.withZone(zoneId)),
            isLoading = planId != null,
            isEditing = planId != null,
        ),
    )
    val state: StateFlow<PlanEditorUiState> = _state.asStateFlow()
    private var persistedPlanId: Long? = planId
    private val effectChannel = Channel<PlanEditorEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            repository.observeMembers().collect { members ->
                _state.update { current ->
                    current.copy(
                        members = members,
                        selectedMemberId = current.selectedMemberId ?: members.firstOrNull()?.id,
                    )
                }
            }
        }
        viewModelScope.launch {
            _state.update { it.copy(recentMedicineNames = repository.recentMedicineNames(8)) }
        }
        if (planId != null) {
            viewModelScope.launch {
                try {
                    repository.plan(planId)?.let { plan ->
                        _state.update { current ->
                            if (current.isDirty) {
                                current.copy(isLoading = false)
                            } else {
                                current.copy(
                                    selectedMemberId = plan.memberId,
                                    medicineName = plan.medicineName,
                                    dosage = plan.dosage,
                                    times = plan.times,
                                    frequency = plan.frequency,
                                    weekDays = plan.weekDays,
                                    startDate = plan.startDate,
                                    endDate = plan.endDate,
                                    note = plan.note,
                                    showWeekDays = plan.frequency == FrequencyType.WEEKLY,
                                    isLoading = false,
                                )
                            }
                        }
                    } ?: _state.update { it.copy(isLoading = false) }
                } catch (error: Throwable) {
                    _state.update {
                        it.copy(isLoading = false, errorMessage = error.message ?: "加载失败")
                    }
                }
            }
        }
    }

    fun onEvent(event: PlanEditorEvent) {
        when (event) {
            is PlanEditorEvent.MemberSelected -> update { it.copy(selectedMemberId = event.memberId) }
            is PlanEditorEvent.MemberCreateSubmitted -> createMember(event.name)
            is PlanEditorEvent.MedicineChanged -> update { it.copy(medicineName = event.value, errorMessage = null) }
            is PlanEditorEvent.DosageChanged -> update { it.copy(dosage = event.value) }
            is PlanEditorEvent.TimeAdded -> update {
                if (event.value in it.times) it else it.copy(times = (it.times + event.value).sorted())
            }
            is PlanEditorEvent.TimeRemoved -> update { it.copy(times = it.times - event.value) }
            is PlanEditorEvent.FrequencyChanged -> update {
                it.copy(
                    frequency = event.value,
                    showWeekDays = event.value == FrequencyType.WEEKLY,
                    weekDays = if (event.value == FrequencyType.DAILY) emptySet() else it.weekDays,
                )
            }
            is PlanEditorEvent.WeekDayToggled -> update {
                it.copy(weekDays = if (event.value in it.weekDays) it.weekDays - event.value else it.weekDays + event.value)
            }
            is PlanEditorEvent.StartDateChanged -> update { it.copy(startDate = event.value) }
            is PlanEditorEvent.EndDateChanged -> update { it.copy(endDate = event.value) }
            is PlanEditorEvent.NoteChanged -> update { it.copy(note = event.value) }
            PlanEditorEvent.Save -> save()
            PlanEditorEvent.ArchiveClicked -> if (planId != null && !_state.value.isLoading) {
                update { it.copy(showArchiveConfirmation = true) }
            }
            PlanEditorEvent.ArchiveCancelled -> update { it.copy(showArchiveConfirmation = false) }
            PlanEditorEvent.ArchiveConfirmed -> archive()
        }
    }

    private fun save() {
        if (_state.value.isSaving || _state.value.isLoading) return
        val current = _state.value
        val validation = PlanValidator.validate(current.toDraft())
        if (!validation.isValid) {
            _state.value = current.copy(
                validation = PlanEditorValidation(validation.errors),
            )
            return
        }
        _state.value = current.copy(
            isSaving = true,
            validation = PlanEditorValidation(),
            medicineName = validation.normalized.medicineName,
            dosage = validation.normalized.dosage,
            note = validation.normalized.note,
            errorMessage = null,
        )
        viewModelScope.launch {
            try {
                val savedId = repository.savePlan(persistedPlanId, validation.normalized)
                persistedPlanId = savedId
                coordinator.reconcilePlan(savedId, Instant.now(clock), zoneId)
                effectChannel.send(PlanEditorEffect.Close)
            } catch (error: Throwable) {
                _state.update { it.copy(isSaving = false, errorMessage = error.message ?: "保存失败") }
            }
        }
    }

    private fun createMember(name: String) {
        update { it.copy(isDirty = true) }
        viewModelScope.launch {
            try {
                val id = repository.createMember(name)
                _state.update { it.copy(selectedMemberId = id) }
            } catch (error: Throwable) {
                _state.update { it.copy(errorMessage = error.message ?: "新增成员失败") }
            }
        }
    }

    private fun archive() {
        if (planId == null || _state.value.isSaving || _state.value.isLoading) return
        update { it.copy(showArchiveConfirmation = false, isSaving = true) }
        viewModelScope.launch {
            try {
                val archivedAt = Instant.now(clock)
                repository.archivePlan(planId, archivedAt)
                coordinator.reconcilePlan(planId, archivedAt, zoneId)
                effectChannel.send(PlanEditorEffect.Close)
            } catch (error: Throwable) {
                _state.update { it.copy(isSaving = false, errorMessage = error.message ?: "归档失败") }
            }
        }
    }

    private fun PlanEditorUiState.toDraft() = PlanDraft(
        memberId = selectedMemberId,
        medicineName = medicineName,
        dosage = dosage,
        times = times,
        frequency = frequency,
        weekDays = weekDays,
        startDate = startDate,
        endDate = endDate,
        note = note,
    )

    private fun update(transform: (PlanEditorUiState) -> PlanEditorUiState) {
        _state.value = transform(_state.value).copy(isDirty = true)
    }
}
