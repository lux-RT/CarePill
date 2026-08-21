package com.carepill.family.data

import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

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
    suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot>

    /**
     * Replaces only SCHEDULED and SNOOZED events after their alarms have been cancelled.
     * RINGING and final events remain as history. New events must be unsaved SCHEDULED events
     * with one non-null reminder-time ID per stored slot.
     */
    suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent>

    /** Atomically retain selected active rows while replacing the other scheduled or snoozed rows. */
    suspend fun replacePendingEventsPreserving(
        planId: Long,
        keepEventIds: Set<Long>,
        events: List<DoseEvent>,
    ): List<DoseEvent> {
        require(keepEventIds.isEmpty()) { "Repository must support preserving active reminder events" }
        return replacePendingEvents(planId, events)
    }

    fun observeMembers(): Flow<List<com.carepill.family.core.model.Member>> = emptyFlow()
    /** Includes archived members so history can still be filtered by the original member. */
    fun observeAllMembers(): Flow<List<com.carepill.family.core.model.Member>> = observeMembers()
    /** Active plan ids are captured before member archival so their OS alarms can be cancelled first. */
    suspend fun activePlanIdsForMember(memberId: Long): List<Long> = emptyList()
    suspend fun recentMedicineNames(limit: Int): List<String> = emptyList()
    suspend fun createMember(name: String): Long = error("Member creation is not supported")
    suspend fun archiveMember(id: Long, at: Instant): Unit = error("Member archiving is not supported")
}
