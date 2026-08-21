package com.carepill.family.data

import androidx.room.withTransaction
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.HomePlan
import com.carepill.family.core.model.InstantRange
import com.carepill.family.core.model.MedicationPlan
import com.carepill.family.core.model.Member
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.core.model.ReminderTimeSlot
import com.carepill.family.core.schedule.DefaultScheduleCalculator
import com.carepill.family.core.schedule.PlanValidator
import com.carepill.family.core.schedule.ScheduleCalculator
import com.carepill.family.data.local.CarePillDatabase
import com.carepill.family.data.local.DoseEventEntity
import com.carepill.family.data.local.MedicationPlanEntity
import com.carepill.family.data.local.MemberEntity
import com.carepill.family.data.local.PlanWithTimes
import com.carepill.family.data.local.ReminderTimeEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomCarePillRepository(
    private val database: CarePillDatabase,
    private val scheduleCalculator: ScheduleCalculator = DefaultScheduleCalculator(),
) : CarePillRepository {
    override fun observeHome(now: Instant, zoneId: ZoneId): Flow<List<HomePlan>> =
        database.planDao().observeActiveWithTimes().map { plans ->
            plans.map { it.toModel() }
                .map { plan -> HomePlan(plan, scheduleCalculator.nextOccurrence(plan, now, zoneId, plan.pausedDate)) }
                .sortedWith(compareBy<HomePlan> { it.nextAt == null }.thenBy { it.nextAt })
        }

    override fun observeRecords(range: InstantRange, memberId: Long?): Flow<List<DoseEvent>> =
        database.doseEventDao().observeByMonth(range.startInclusive, range.endExclusive, memberId).map { events ->
            events.map(DoseEventEntity::toModel)
        }

    override suspend fun savePlan(planId: Long?, draft: PlanDraft): Long {
        val validation = PlanValidator.validate(draft)
        require(validation.isValid) { validation.errors.values.joinToString() }
        val normalized = validation.normalized
        val memberId = requireNotNull(normalized.memberId)
        val now = Instant.now()
        val entity = MedicationPlanEntity(
            id = planId ?: 0,
            memberId = memberId,
            medicineName = normalized.medicineName,
            dosage = normalized.dosage,
            frequencyType = normalized.frequency,
            weekDays = normalized.weekDays.toWeekDayMask(),
            startDate = normalized.startDate,
            endDate = normalized.endDate,
            note = normalized.note,
            createdAt = now,
            updatedAt = now,
        )
        return if (planId == null) {
            database.planDao().insertPlanWithTimes(entity, normalized.times.sorted())
        } else {
            val existing = requireNotNull(database.planDao().getWithTimes(planId))
            database.planDao().replacePlanWithTimes(
                entity.copy(createdAt = existing.plan.createdAt, archivedAt = existing.plan.archivedAt),
                normalized.times.sorted(),
            )
            planId
        }
    }

    override suspend fun archivePlan(planId: Long, at: Instant) {
        database.planDao().archive(planId, at)
    }

    override suspend fun setPausedDate(planId: Long, date: LocalDate?) {
        database.planDao().setPausedDate(planId, date, Instant.now())
    }

    override suspend fun activePlans(): List<MedicationPlan> =
        database.planDao().activeWithTimes().map(PlanWithTimes::toModel)

    override suspend fun plan(planId: Long): MedicationPlan? =
        database.planDao().getWithTimes(planId)
            ?.takeIf { it.plan.archivedAt == null && it.member.archivedAt == null }
            ?.toModel()

    override suspend fun event(eventId: Long): DoseEvent? = database.doseEventDao().get(eventId)?.toModel()

    override suspend fun saveEvent(event: DoseEvent): Long {
        val entity = event.toEntity()
        return if (event.id == 0L) {
            database.doseEventDao().insert(entity)
        } else {
            database.doseEventDao().update(entity)
            event.id
        }
    }

    override suspend fun pendingEvents(planId: Long): List<DoseEvent> =
        database.doseEventDao().pendingForPlan(planId).map(DoseEventEntity::toModel)

    override suspend fun reminderTimeSlots(planId: Long): List<ReminderTimeSlot> =
        database.reminderTimeDao().forPlan(planId).map(ReminderTimeEntity::toSlot)

    override suspend fun replacePendingEvents(planId: Long, events: List<DoseEvent>): List<DoseEvent> =
        database.withTransaction {
            val slotIds = database.reminderTimeDao().forPlan(planId).mapTo(mutableSetOf()) { it.id }
            require(events.all { it.id == 0L && it.planId == planId && it.status == com.carepill.family.core.model.DoseStatus.SCHEDULED })
            require(events.all { it.reminderTimeId in slotIds })
            require(events.map { it.reminderTimeId }.distinct().size == events.size)

            val ids = database.doseEventDao().replacePendingForPlan(planId, events.map(DoseEvent::toEntity))
            events.zip(ids) { event, id -> event.copy(id = id) }
        }

    override suspend fun replacePendingEventsPreserving(
        planId: Long,
        keepEventIds: Set<Long>,
        events: List<DoseEvent>,
    ): List<DoseEvent> = database.withTransaction {
        val slots = database.reminderTimeDao().forPlan(planId).mapTo(mutableSetOf()) { it.id }
        val kept = database.doseEventDao().pendingForPlan(planId).filter { it.id in keepEventIds }
        require(kept.mapTo(mutableSetOf()) { it.id } == keepEventIds)
        require(kept.all { it.status in setOf(com.carepill.family.core.model.DoseStatus.SCHEDULED, com.carepill.family.core.model.DoseStatus.SNOOZED, com.carepill.family.core.model.DoseStatus.RINGING) })
        require(events.all { it.id == 0L && it.planId == planId && it.status == com.carepill.family.core.model.DoseStatus.SCHEDULED && it.reminderTimeId in slots })
        val occupiedSlots = kept.mapNotNull { it.reminderTimeId }.toSet()
        require(events.none { it.reminderTimeId in occupiedSlots })
        require(events.map { it.reminderTimeId }.distinct().size == events.size)
        val ids = database.doseEventDao().replacePendingForPlanPreserving(planId, keepEventIds, events.map(DoseEvent::toEntity))
        events.zip(ids) { event, id -> event.copy(id = id) }
    }

    override fun observeMembers(): Flow<List<Member>> =
        database.memberDao().observeActive().map { members -> members.map { Member(it.id, it.name) } }

    override fun observeAllMembers(): Flow<List<Member>> =
        database.memberDao().observeAll().map { members -> members.map { Member(it.id, it.name) } }

    override suspend fun activePlanIdsForMember(memberId: Long): List<Long> =
        database.planDao().activeIdsForMember(memberId)

    override suspend fun recentMedicineNames(limit: Int): List<String> =
        database.planDao().recentMedicineNames(limit.coerceAtLeast(0))

    override suspend fun createMember(name: String): Long {
        val normalized = name.trim()
        require(normalized.isNotEmpty()) { "成员姓名不能为空" }
        return database.memberDao().insert(MemberEntity(name = normalized))
    }

    override suspend fun archiveMember(id: Long, at: Instant) {
        database.withTransaction {
            val planIds = database.planDao().activeIdsForMember(id)
            database.memberDao().archive(id, at)
            database.planDao().archiveActiveForMember(id, at)
            if (planIds.isNotEmpty()) {
                database.doseEventDao().deleteReplaceablePendingForPlans(planIds)
            }
        }
    }
}

private fun PlanWithTimes.toModel() = MedicationPlan(
    id = plan.id,
    memberId = plan.memberId,
    memberName = member.name,
    medicineName = plan.medicineName,
    dosage = plan.dosage,
    times = times.sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
        .map { LocalTime.of(it.hour, it.minute) },
    frequency = plan.frequencyType,
    weekDays = plan.weekDays.toWeekDays(),
    startDate = plan.startDate,
    endDate = plan.endDate,
    note = plan.note,
    pausedDate = plan.pausedDate,
)

private fun DoseEventEntity.toModel() = DoseEvent(
    id = id,
    planId = planId,
    reminderTimeId = reminderTimeId,
    scheduledAt = scheduledAt,
    lastAlertedAt = lastAlertedAt,
    status = status,
    snoozedUntil = snoozedUntil,
    confirmedAt = confirmedAt,
    manuallyRecordedAt = manuallyRecordedAt,
    unableReason = unableReason,
    memberNameSnapshot = memberNameSnapshot,
    medicineNameSnapshot = medicineNameSnapshot,
    dosageSnapshot = dosageSnapshot,
    noteSnapshot = noteSnapshot,
)

private fun DoseEvent.toEntity() = DoseEventEntity(
    id = id,
    planId = planId,
    reminderTimeId = reminderTimeId,
    scheduledAt = scheduledAt,
    lastAlertedAt = lastAlertedAt,
    status = status,
    snoozedUntil = snoozedUntil,
    confirmedAt = confirmedAt,
    manuallyRecordedAt = manuallyRecordedAt,
    unableReason = unableReason,
    memberNameSnapshot = memberNameSnapshot,
    medicineNameSnapshot = medicineNameSnapshot,
    dosageSnapshot = dosageSnapshot,
    noteSnapshot = noteSnapshot,
)

private fun ReminderTimeEntity.toSlot() = ReminderTimeSlot(
    id = id,
    planId = planId,
    time = LocalTime.of(hour, minute),
)

private fun Set<DayOfWeek>.toWeekDayMask(): Int = fold(0) { mask, day ->
    mask or (1 shl (day.value - 1))
}

private fun Int.toWeekDays(): Set<DayOfWeek> = DayOfWeek.entries.filterTo(mutableSetOf()) { day ->
    this and (1 shl (day.value - 1)) != 0
}
