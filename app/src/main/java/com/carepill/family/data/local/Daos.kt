package com.carepill.family.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.carepill.family.core.model.DoseStatus
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow

@Dao
interface MemberDao {
    @Query("SELECT * FROM members WHERE archivedAt IS NULL ORDER BY createdAt ASC, id ASC")
    fun observeActive(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members ORDER BY createdAt ASC, id ASC")
    suspend fun all(): List<MemberEntity>

    @Query("SELECT * FROM members ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<MemberEntity>>

    @Insert
    suspend fun insert(entity: MemberEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<MemberEntity>)

    @Update
    suspend fun update(entity: MemberEntity)

    @Query("UPDATE members SET archivedAt = :at WHERE id = :id")
    suspend fun archive(id: Long, at: Instant)

    @Query("DELETE FROM members")
    suspend fun clear()
}

@Dao
abstract class PlanDao {
    @Transaction
    @Query("SELECT medication_plans.* FROM medication_plans INNER JOIN members ON members.id = medication_plans.memberId WHERE medication_plans.archivedAt IS NULL AND members.archivedAt IS NULL ORDER BY medication_plans.createdAt ASC, medication_plans.id ASC")
    abstract fun observeActiveWithTimes(): Flow<List<PlanWithTimes>>

    @Transaction
    @Query("SELECT * FROM medication_plans WHERE id = :id")
    abstract suspend fun getWithTimes(id: Long): PlanWithTimes?

    @Transaction
    @Query("SELECT medication_plans.* FROM medication_plans INNER JOIN members ON members.id = medication_plans.memberId WHERE medication_plans.archivedAt IS NULL AND members.archivedAt IS NULL ORDER BY medication_plans.createdAt ASC, medication_plans.id ASC")
    abstract suspend fun activeWithTimes(): List<PlanWithTimes>

    @Query("SELECT medication_plans.* FROM medication_plans INNER JOIN members ON members.id = medication_plans.memberId WHERE medication_plans.archivedAt IS NULL AND members.archivedAt IS NULL ORDER BY medication_plans.createdAt ASC, medication_plans.id ASC")
    abstract suspend fun active(): List<MedicationPlanEntity>

    @Query("SELECT * FROM medication_plans ORDER BY createdAt ASC, id ASC")
    abstract suspend fun all(): List<MedicationPlanEntity>

    @Query("SELECT DISTINCT medication_plans.medicineName FROM medication_plans INNER JOIN members ON members.id = medication_plans.memberId WHERE medication_plans.archivedAt IS NULL AND members.archivedAt IS NULL ORDER BY medication_plans.updatedAt DESC LIMIT :limit")
    abstract suspend fun recentMedicineNames(limit: Int): List<String>

    @Query("SELECT id FROM medication_plans WHERE memberId = :memberId AND archivedAt IS NULL")
    abstract suspend fun activeIdsForMember(memberId: Long): List<Long>

    @Query("UPDATE medication_plans SET archivedAt = :at, updatedAt = :at WHERE memberId = :memberId AND archivedAt IS NULL")
    abstract suspend fun archiveActiveForMember(memberId: Long, at: Instant)

    @Insert
    protected abstract suspend fun insertPlan(plan: MedicationPlanEntity): Long

    @Update
    protected abstract suspend fun updatePlan(plan: MedicationPlanEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertTimes(times: List<ReminderTimeEntity>)

    @Query("DELETE FROM reminder_times WHERE planId = :planId")
    protected abstract suspend fun deleteTimes(planId: Long)

    @Transaction
    open suspend fun insertPlanWithTimes(plan: MedicationPlanEntity, times: List<LocalTime>): Long {
        val planId = insertPlan(plan)
        insertTimes(times.map { ReminderTimeEntity(planId = planId, hour = it.hour, minute = it.minute) })
        return planId
    }

    @Transaction
    open suspend fun replacePlanWithTimes(plan: MedicationPlanEntity, times: List<LocalTime>) {
        updatePlan(plan)
        deleteTimes(plan.id)
        insertTimes(times.map { ReminderTimeEntity(planId = plan.id, hour = it.hour, minute = it.minute) })
    }

    @Query("UPDATE medication_plans SET archivedAt = :at, updatedAt = :at WHERE id = :id")
    abstract suspend fun archive(id: Long, at: Instant)

    @Query("UPDATE medication_plans SET pausedDate = :date, updatedAt = :updatedAt WHERE id = :id")
    abstract suspend fun setPausedDate(id: Long, date: LocalDate?, updatedAt: Instant)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertAll(entities: List<MedicationPlanEntity>)

    @Query("DELETE FROM medication_plans")
    abstract suspend fun clear()
}

@Dao
interface ReminderTimeDao {
    @Query("SELECT * FROM reminder_times WHERE planId = :planId ORDER BY hour ASC, minute ASC, id ASC")
    suspend fun forPlan(planId: Long): List<ReminderTimeEntity>

    @Query("SELECT * FROM reminder_times ORDER BY planId ASC, hour ASC, minute ASC, id ASC")
    suspend fun all(): List<ReminderTimeEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<ReminderTimeEntity>)

    @Query("DELETE FROM reminder_times")
    suspend fun clear()
}

@Dao
abstract class DoseEventDao {
    @Query(
        """
        SELECT dose_events.*
        FROM dose_events
        LEFT JOIN medication_plans ON medication_plans.id = dose_events.planId
        WHERE dose_events.scheduledAt >= :start
          AND dose_events.scheduledAt < :end
          AND (:memberId IS NULL OR medication_plans.memberId = :memberId)
        ORDER BY dose_events.scheduledAt DESC, dose_events.id DESC
        """,
    )
    abstract fun observeByMonth(start: Instant, end: Instant, memberId: Long?): Flow<List<DoseEventEntity>>

    @Query("SELECT * FROM dose_events WHERE id = :id")
    abstract suspend fun get(id: Long): DoseEventEntity?

    @Query("SELECT * FROM dose_events ORDER BY scheduledAt ASC, id ASC")
    abstract suspend fun all(): List<DoseEventEntity>

    @Insert
    abstract suspend fun insert(entity: DoseEventEntity): Long

    @Update
    abstract suspend fun update(entity: DoseEventEntity)

    @Query(
        """
        SELECT * FROM dose_events
        WHERE planId = :planId
          AND status IN ('SCHEDULED', 'RINGING', 'SNOOZED')
        ORDER BY scheduledAt ASC, id ASC
        """,
    )
    abstract suspend fun pendingForPlan(planId: Long): List<DoseEventEntity>

    @Query(
        "DELETE FROM dose_events WHERE planId = :planId AND status IN ('SCHEDULED', 'SNOOZED')",
    )
    protected abstract suspend fun deleteReplaceablePendingForPlan(planId: Long)

    @Query("DELETE FROM dose_events WHERE planId = :planId AND status IN ('SCHEDULED', 'SNOOZED') AND id NOT IN (:keptIds)")
    protected abstract suspend fun deleteReplaceablePendingForPlanExcept(planId: Long, keptIds: Set<Long>)

    @Query("DELETE FROM dose_events WHERE planId IN (:planIds) AND status IN ('SCHEDULED', 'SNOOZED')")
    abstract suspend fun deleteReplaceablePendingForPlans(planIds: List<Long>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertAll(entities: List<DoseEventEntity>)

    @Query("DELETE FROM dose_events")
    abstract suspend fun clear()

    @Transaction
    open suspend fun replacePendingForPlan(planId: Long, events: List<DoseEventEntity>): List<Long> {
        deleteReplaceablePendingForPlan(planId)
        return events.map { insert(it) }
    }

    @Transaction
    open suspend fun replacePendingForPlanPreserving(
        planId: Long,
        keptIds: Set<Long>,
        events: List<DoseEventEntity>,
    ): List<Long> {
        if (keptIds.isEmpty()) deleteReplaceablePendingForPlan(planId)
        else deleteReplaceablePendingForPlanExcept(planId, keptIds)
        return events.map { insert(it) }
    }
}
