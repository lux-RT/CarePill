package com.carepill.family.feature.plan

import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.Member
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

data class PlanEditorValidation(
    val errors: Map<String, String> = emptyMap(),
)

data class PlanEditorUiState(
    val members: List<Member> = emptyList(),
    val recentMedicineNames: List<String> = emptyList(),
    val selectedMemberId: Long? = null,
    val medicineName: String = "",
    val dosage: String = "",
    val times: List<LocalTime> = emptyList(),
    val frequency: FrequencyType = FrequencyType.DAILY,
    val weekDays: Set<DayOfWeek> = emptySet(),
    val startDate: LocalDate,
    val isLoading: Boolean = false,
    val isDirty: Boolean = false,
    val endDate: LocalDate? = null,
    val note: String = "",
    val validation: PlanEditorValidation = PlanEditorValidation(),
    val showWeekDays: Boolean = false,
    val isSaving: Boolean = false,
    val isEditing: Boolean = false,
    val showArchiveConfirmation: Boolean = false,
    val errorMessage: String? = null,
)
