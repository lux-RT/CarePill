package com.carepill.family.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.UnableReason
import java.time.Instant
import java.time.LocalDate

@Entity(
    tableName = "members",
    indices = [Index("archivedAt")],
)
data class MemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Instant = Instant.now(),
    val archivedAt: Instant? = null,
)

@Entity(
    tableName = "medication_plans",
    foreignKeys = [
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["memberId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("memberId"), Index("archivedAt")],
)
data class MedicationPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberId: Long,
    val medicineName: String,
    val dosage: String,
    val frequencyType: FrequencyType,
    val weekDays: Int,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val note: String,
    val pausedDate: LocalDate? = null,
    val archivedAt: Instant? = null,
    val createdAt: Instant = Instant.now(),
    val updatedAt: Instant = Instant.now(),
)

@Entity(
    tableName = "reminder_times",
    foreignKeys = [
        ForeignKey(
            entity = MedicationPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("planId"), Index(value = ["planId", "hour", "minute"], unique = true)],
)
data class ReminderTimeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val hour: Int,
    val minute: Int,
)

@Entity(
    tableName = "dose_events",
    foreignKeys = [
        ForeignKey(
            entity = MedicationPlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = ReminderTimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["reminderTimeId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("planId"),
        Index("reminderTimeId"),
        Index("scheduledAt"),
        Index(value = ["planId", "status"]),
    ],
)
data class DoseEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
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

data class PlanWithTimes(
    @Embedded val plan: MedicationPlanEntity,
    @Relation(parentColumn = "memberId", entityColumn = "id") val member: MemberEntity,
    @Relation(parentColumn = "id", entityColumn = "planId") val times: List<ReminderTimeEntity>,
)
