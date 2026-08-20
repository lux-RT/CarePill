package com.carepill.family.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

enum class FrequencyType { DAILY, WEEKLY }

data class Member(
    val id: Long,
    val name: String,
)

enum class DoseStatus {
    SCHEDULED,
    RINGING,
    SNOOZED,
    TAKEN,
    MISSED,
    MANUALLY_RECORDED,
    PAUSED_TODAY,
    UNABLE_TO_NOTIFY,
}

enum class UnableReason {
    DEVICE_OFF,
    NOTIFICATION_PERMISSION,
    EXACT_ALARM_PERMISSION,
    SCHEDULING_ERROR,
}

data class PlanDraft(
    val memberId: Long?,
    val medicineName: String,
    val dosage: String,
    val times: List<LocalTime>,
    val frequency: FrequencyType,
    val weekDays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val note: String,
)

data class MedicationPlan(
    val id: Long,
    val memberId: Long,
    val memberName: String,
    val medicineName: String,
    val dosage: String,
    val times: List<LocalTime>,
    val frequency: FrequencyType,
    val weekDays: Set<DayOfWeek>,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val note: String,
    val pausedDate: LocalDate?,
)

data class DoseEvent(
    val id: Long,
    val planId: Long?,
    val reminderTimeId: Long?,
    val scheduledAt: Instant,
    val lastAlertedAt: Instant?,
    val status: DoseStatus,
    val snoozedUntil: Instant?,
    val confirmedAt: Instant?,
    val manuallyRecordedAt: Instant?,
    val unableReason: UnableReason?,
    val memberNameSnapshot: String,
    val medicineNameSnapshot: String,
    val dosageSnapshot: String,
    val noteSnapshot: String,
)

data class HomePlan(val plan: MedicationPlan, val nextAt: Instant?)

data class ReminderTimeSlot(val id: Long, val planId: Long, val time: LocalTime)

data class InstantRange(val startInclusive: Instant, val endExclusive: Instant)

data class PlanValidation(val normalized: PlanDraft, val errors: Map<String, String>) {
    val isValid: Boolean get() = errors.isEmpty()
}
