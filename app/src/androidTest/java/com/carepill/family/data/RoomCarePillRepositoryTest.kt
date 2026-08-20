package com.carepill.family.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.PlanDraft
import com.carepill.family.data.local.CarePillDatabase
import com.carepill.family.data.local.MemberEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomCarePillRepositoryTest {
    private lateinit var database: CarePillDatabase
    private lateinit var repository: CarePillRepository
    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = Instant.parse("2026-08-20T00:00:00Z")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            CarePillDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomCarePillRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun save_plan_maps_weekdays_sorts_times_and_exposes_next_home_occurrence() = runTest {
        val memberId = database.memberDao().insert(MemberEntity(name = "妈妈"))
        val planId = repository.savePlan(
            planId = null,
            draft = draft(memberId).copy(
                times = listOf(LocalTime.of(20, 0), LocalTime.of(8, 0)),
                frequency = FrequencyType.WEEKLY,
                weekDays = setOf(DayOfWeek.THURSDAY, DayOfWeek.SATURDAY),
            ),
        )

        val plan = repository.plan(planId)!!
        val home = repository.observeHome(now.minusSeconds(60), zone).first().single()

        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(20, 0)), plan.times)
        assertEquals(setOf(DayOfWeek.THURSDAY, DayOfWeek.SATURDAY), plan.weekDays)
        assertEquals(Instant.parse("2026-08-20T00:00:00Z"), home.nextAt)
    }

    @Test
    fun archived_plan_keeps_record_snapshot_and_pending_events_are_limited_to_active_statuses() = runTest {
        val memberId = database.memberDao().insert(MemberEntity(name = "爸爸"))
        val planId = repository.savePlan(null, draft(memberId))
        val scheduled = event(planId, DoseStatus.SCHEDULED)
        val taken = event(planId, DoseStatus.TAKEN)
        repository.saveEvent(scheduled)
        repository.saveEvent(taken)

        repository.archivePlan(planId, now)

        val records = repository.observeRecords(
            range = com.carepill.family.core.model.InstantRange(Instant.EPOCH, now.plusSeconds(60)),
            memberId = null,
        ).first()
        assertNull(repository.plan(planId))
        assertEquals("阿司匹林", records.single { it.status == DoseStatus.SCHEDULED }.medicineNameSnapshot)
        assertEquals(listOf(DoseStatus.SCHEDULED), repository.pendingEvents(planId).map { it.status })
        assertTrue(repository.activePlans().isEmpty())
    }

    @Test
    fun replacing_pending_events_after_plan_edit_retires_only_replaceable_events() = runTest {
        val memberId = database.memberDao().insert(MemberEntity(name = "妈妈"))
        val planId = repository.savePlan(null, draft(memberId).copy(times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))))
        val oldSlots = repository.reminderTimeSlots(planId)
        val oldPending = repository.replacePendingEvents(
            planId,
            oldSlots.map { slot -> event(planId, DoseStatus.SCHEDULED).copy(reminderTimeId = slot.id) },
        )
        val ringingId = repository.saveEvent(
            event(planId, DoseStatus.RINGING).copy(reminderTimeId = oldSlots.first().id),
        )
        val finalId = repository.saveEvent(
            event(planId, DoseStatus.TAKEN).copy(reminderTimeId = oldSlots.first().id),
        )

        repository.savePlan(planId, draft(memberId).copy(times = listOf(LocalTime.of(9, 0))))
        val newSlot = repository.reminderTimeSlots(planId).single()
        val replacement = repository.replacePendingEvents(
            planId,
            listOf(event(planId, DoseStatus.SCHEDULED).copy(reminderTimeId = newSlot.id)),
        )

        assertTrue(oldPending.all { repository.event(it.id) == null })
        assertEquals(DoseStatus.RINGING, repository.event(ringingId)!!.status)
        assertEquals(DoseStatus.TAKEN, repository.event(finalId)!!.status)
        assertEquals(
            listOf(newSlot.id),
            repository.pendingEvents(planId)
                .filter { it.status == DoseStatus.SCHEDULED }
                .map { it.reminderTimeId },
        )
        assertEquals(newSlot.id, replacement.single().reminderTimeId)
    }

    @Test
    fun archiving_member_archives_active_plans_retires_replaceable_events_and_keeps_history() = runTest {
        val memberId = database.memberDao().insert(MemberEntity(name = "爸爸"))
        val planId = repository.savePlan(null, draft(memberId))
        val scheduledId = repository.saveEvent(event(planId, DoseStatus.SCHEDULED))
        val snoozedId = repository.saveEvent(event(planId, DoseStatus.SNOOZED))
        val ringingId = repository.saveEvent(event(planId, DoseStatus.RINGING))
        val takenId = repository.saveEvent(event(planId, DoseStatus.TAKEN))

        repository.archiveMember(memberId, now)

        assertTrue(repository.observeMembers().first().isEmpty())
        assertTrue(repository.activePlans().isEmpty())
        assertTrue(repository.observeHome(now, zone).first().isEmpty())
        assertNull(repository.event(scheduledId))
        assertNull(repository.event(snoozedId))
        assertEquals(DoseStatus.RINGING, repository.event(ringingId)!!.status)
        assertEquals(DoseStatus.TAKEN, repository.event(takenId)!!.status)
        assertEquals(setOf(DoseStatus.RINGING), repository.pendingEvents(planId).map { it.status }.toSet())
    }

    @Test
    fun repeated_pending_replacement_keeps_one_event_per_reminder_time_with_stable_identity() = runTest {
        val memberId = database.memberDao().insert(MemberEntity(name = "爸爸"))
        val planId = repository.savePlan(null, draft(memberId))
        val slot = repository.reminderTimeSlots(planId).single()
        val input = event(planId, DoseStatus.SCHEDULED).copy(reminderTimeId = slot.id)

        val first = repository.replacePendingEvents(planId, listOf(input)).single()
        val second = repository.replacePendingEvents(planId, listOf(input)).single()

        assertNotEquals(first.id, second.id)
        assertNull(repository.event(first.id))
        assertEquals(slot.id, repository.event(second.id)!!.reminderTimeId)
        assertEquals(listOf(second.id), repository.pendingEvents(planId).map { it.id })
    }

    private fun draft(memberId: Long) = PlanDraft(
        memberId = memberId,
        medicineName = "阿司匹林",
        dosage = "1片",
        times = listOf(LocalTime.of(8, 0)),
        frequency = FrequencyType.DAILY,
        weekDays = emptySet(),
        startDate = LocalDate.of(2026, 8, 20),
        endDate = null,
        note = "饭后服用",
    )

    private fun event(planId: Long, status: DoseStatus) = DoseEvent(
        id = 0,
        planId = planId,
        reminderTimeId = null,
        scheduledAt = now,
        lastAlertedAt = null,
        status = status,
        snoozedUntil = null,
        confirmedAt = null,
        manuallyRecordedAt = null,
        unableReason = null,
        memberNameSnapshot = "爸爸",
        medicineNameSnapshot = "阿司匹林",
        dosageSnapshot = "1片",
        noteSnapshot = "饭后服用",
    )
}
