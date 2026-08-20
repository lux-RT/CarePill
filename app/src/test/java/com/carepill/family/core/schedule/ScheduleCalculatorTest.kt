package com.carepill.family.core.schedule

import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.MedicationPlan
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleCalculatorTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val calculator: ScheduleCalculator = DefaultScheduleCalculator()

    @Test
    fun daily_plan_uses_next_time_today() {
        val now = ZonedDateTime.of(2026, 8, 20, 7, 30, 0, 0, zone)

        assertEquals(
            Instant.parse("2026-08-20T00:00:00Z"),
            calculator.nextOccurrence(dailyPlan(8, 0), now.toInstant(), zone, null),
        )
    }

    @Test
    fun occurrence_at_after_is_not_returned_again() {
        val now = ZonedDateTime.of(2026, 8, 20, 8, 0, 0, 0, zone)

        assertEquals(
            Instant.parse("2026-08-21T00:00:00Z"),
            calculator.nextOccurrence(dailyPlan(8, 0), now.toInstant(), zone, null),
        )
    }

    @Test
    fun daily_plan_uses_the_earliest_future_time_when_times_are_unsorted() {
        val now = ZonedDateTime.of(2026, 8, 20, 7, 30, 0, 0, zone)
        val plan = dailyPlan(times = listOf(LocalTime.of(20, 0), LocalTime.of(8, 0)))

        assertEquals(
            Instant.parse("2026-08-20T00:00:00Z"),
            calculator.nextOccurrence(plan, now.toInstant(), zone, null),
        )
    }

    @Test
    fun start_date_is_included_when_searching_from_before_it() {
        val now = ZonedDateTime.of(2026, 8, 19, 7, 30, 0, 0, zone)
        val plan = dailyPlan(8, 0, startDate = LocalDate.of(2026, 8, 20))

        assertEquals(
            Instant.parse("2026-08-20T00:00:00Z"),
            calculator.nextOccurrence(plan, now.toInstant(), zone, null),
        )
    }

    @Test
    fun plan_starting_more_than_a_year_ahead_uses_its_start_date() {
        val now = ZonedDateTime.of(2026, 8, 20, 7, 30, 0, 0, zone)
        val plan = dailyPlan(8, 0, startDate = LocalDate.of(2027, 8, 25))

        assertEquals(
            Instant.parse("2027-08-25T00:00:00Z"),
            calculator.nextOccurrence(plan, now.toInstant(), zone, null),
        )
    }

    @Test
    fun end_date_is_included_and_no_occurrence_follows_it() {
        val plan = dailyPlan(
            8,
            0,
            startDate = LocalDate.of(2026, 8, 20),
            endDate = LocalDate.of(2026, 8, 20),
        )
        val beforeDose = ZonedDateTime.of(2026, 8, 20, 7, 30, 0, 0, zone)
        val afterDose = ZonedDateTime.of(2026, 8, 20, 8, 0, 0, 0, zone)

        assertEquals(
            Instant.parse("2026-08-20T00:00:00Z"),
            calculator.nextOccurrence(plan, beforeDose.toInstant(), zone, null),
        )
        assertNull(calculator.nextOccurrence(plan, afterDose.toInstant(), zone, null))
    }

    @Test
    fun paused_date_skips_all_times_that_day() {
        val now = ZonedDateTime.of(2026, 8, 20, 7, 30, 0, 0, zone)

        val result = calculator.nextOccurrence(
            dailyPlan(times = listOf(LocalTime.of(8, 0), LocalTime.of(20, 0))),
            now.toInstant(),
            zone,
            LocalDate.of(2026, 8, 20),
        )

        assertEquals(LocalDate.of(2026, 8, 21), result!!.atZone(zone).toLocalDate())
    }

    @Test
    fun weekly_multi_select_finds_friday_after_wednesday() {
        val plan = weeklyPlan(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(9, 0))
        val now = ZonedDateTime.of(2026, 8, 19, 10, 0, 0, 0, zone)

        assertEquals(
            DayOfWeek.FRIDAY,
            calculator.nextOccurrence(plan, now.toInstant(), zone, null)!!.atZone(zone).dayOfWeek,
        )
    }

    private fun dailyPlan(
        hour: Int = 8,
        minute: Int = 0,
        times: List<LocalTime> = listOf(LocalTime.of(hour, minute)),
        startDate: LocalDate = LocalDate.of(2026, 8, 20),
        endDate: LocalDate? = null,
    ) = plan(times, FrequencyType.DAILY, emptySet(), startDate, endDate)

    private fun weeklyPlan(weekDays: Set<DayOfWeek>, time: LocalTime) =
        plan(listOf(time), FrequencyType.WEEKLY, weekDays, LocalDate.of(2026, 8, 1), null)

    private fun plan(
        times: List<LocalTime>,
        frequency: FrequencyType,
        weekDays: Set<DayOfWeek>,
        startDate: LocalDate,
        endDate: LocalDate?,
    ) = MedicationPlan(
        id = 1L,
        memberId = 1L,
        memberName = "李明",
        medicineName = "阿司匹林",
        dosage = "1 片",
        times = times,
        frequency = frequency,
        weekDays = weekDays,
        startDate = startDate,
        endDate = endDate,
        note = "饭后",
        pausedDate = null,
    )
}
