package com.carepill.family.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CarePillDatabaseTest {
    private lateinit var database: CarePillDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            CarePillDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun archiving_plan_keeps_event_snapshot() = runTest {
        val memberId = database.memberDao().insert(MemberEntity(name = "妈妈"))
        val planId = database.planDao().insertPlanWithTimes(
            MedicationPlanEntity(
                memberId = memberId,
                medicineName = "阿司匹林",
                dosage = "1片",
                frequencyType = FrequencyType.DAILY,
                weekDays = 0,
                startDate = LocalDate.parse("2026-08-20"),
                note = "饭后服用",
            ),
            emptyList(),
        )
        database.doseEventDao().insert(
            DoseEventEntity(
                planId = planId,
                reminderTimeId = null,
                scheduledAt = Instant.parse("2026-08-20T00:00:00Z"),
                lastAlertedAt = null,
                status = DoseStatus.SCHEDULED,
                snoozedUntil = null,
                confirmedAt = null,
                manuallyRecordedAt = null,
                unableReason = null,
                memberNameSnapshot = "妈妈",
                medicineNameSnapshot = "阿司匹林",
                dosageSnapshot = "1片",
                noteSnapshot = "饭后服用",
            ),
        )

        database.planDao().archive(planId, Instant.parse("2026-08-20T01:00:00Z"))

        val event = database.doseEventDao()
            .observeByMonth(Instant.EPOCH, Instant.parse("2026-09-01T00:00:00Z"), null)
            .first()
            .single()
        assertEquals("阿司匹林", event.medicineNameSnapshot)
        assertEquals("妈妈", event.memberNameSnapshot)
    }
}
