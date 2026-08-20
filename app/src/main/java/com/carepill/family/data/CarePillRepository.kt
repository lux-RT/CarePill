package com.carepill.family.data

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.PlanDraft
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

interface CarePillRepository {
    fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>>
    fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>>
    suspend fun savePlan(planId: Long?, draft: PlanDraft): Long
    suspend fun archivePlan(planId: Long, at: Instant)
    suspend fun setPausedDate(planId: Long, date: LocalDate?)
    suspend fun activePlans(): List<MedicationPlan>
    suspend fun plan(planId: Long): MedicationPlan?
    suspend fun event(eventId: Long): DoseEvent?
    suspend fun saveEvent(event: DoseEvent): Long
    suspend fun pendingEvents(planId: Long): List<DoseEvent>
}
