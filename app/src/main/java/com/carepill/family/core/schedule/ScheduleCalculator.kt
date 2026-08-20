package com.carepill.family.core.schedule

import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.MedicationPlan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

interface ScheduleCalculator {
    fun nextOccurrence(
        plan: MedicationPlan,
        after: Instant,
        zoneId: ZoneId,
        pausedDate: LocalDate?,
    ): Instant?
}

class DefaultScheduleCalculator : ScheduleCalculator {
    override fun nextOccurrence(
        plan: MedicationPlan,
        after: Instant,
        zoneId: ZoneId,
        pausedDate: LocalDate?,
    ): Instant? {
        val start = after.atZone(zoneId)
        return generateSequence(start.toLocalDate()) { it.plusDays(1) }
            .take(370)
            .filter { it >= plan.startDate && (plan.endDate == null || it <= plan.endDate) }
            .filter { it != pausedDate }
            .filter { plan.frequency == FrequencyType.DAILY || it.dayOfWeek in plan.weekDays }
            .flatMap { date -> plan.times.sorted().asSequence().map { date.atTime(it).atZone(zoneId).toInstant() } }
            .firstOrNull { it > after }
    }
}
