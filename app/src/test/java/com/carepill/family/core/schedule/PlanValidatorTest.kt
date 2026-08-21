package com.carepill.family.core.schedule

import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.PlanDraft
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanValidatorTest {
    @Test
    fun weekly_plan_requires_a_weekday() {
        val draft = validDraft().copy(frequency = FrequencyType.WEEKLY, weekDays = emptySet())

        assertEquals(mapOf("weekDays" to "请至少选择一天"), PlanValidator.validate(draft).errors)
    }

    @Test
    fun duplicate_times_are_rejected() {
        val draft = validDraft().copy(times = listOf(LocalTime.of(8, 0), LocalTime.of(8, 0)))

        assertEquals("提醒时间不能重复", PlanValidator.validate(draft).errors["times"])
    }

    @Test
    fun validation_normalizes_text_fields_before_returning_a_valid_draft() {
        val draft = validDraft().copy(
            medicineName = "  阿司匹林  ",
            dosage = "  1 片  ",
            note = "  饭后  ",
        )

        val result = PlanValidator.validate(draft)

        assertTrue(result.isValid)
        assertEquals("阿司匹林", result.normalized.medicineName)
        assertEquals("1 片", result.normalized.dosage)
        assertEquals("饭后", result.normalized.note)
    }

    @Test
    fun missing_member_medicine_or_time_is_invalid() {
        val draft = validDraft().copy(memberId = null, medicineName = "  ", times = emptyList())

        val result = PlanValidator.validate(draft)

        assertFalse(result.isValid)
        assertTrue(result.errors.containsKey("memberId"))
        assertTrue(result.errors.containsKey("medicineName"))
        assertTrue(result.errors.containsKey("times"))
    }

    @Test
    fun end_date_before_start_date_is_rejected() {
        val draft = validDraft().copy(endDate = LocalDate.of(2026, 8, 19))

        assertTrue(PlanValidator.validate(draft).errors.containsKey("endDate"))
    }

    @Test fun dates_outside_the_picker_supported_range_are_rejected() {
        assertTrue(PlanValidator.validate(validDraft().copy(startDate = LocalDate.of(1899, 12, 31))).errors.containsKey("startDate"))
        assertTrue(PlanValidator.validate(validDraft().copy(endDate = LocalDate.of(2101, 1, 1))).errors.containsKey("endDate"))
    }

    private fun validDraft() = PlanDraft(
        memberId = 1L,
        medicineName = "阿司匹林",
        dosage = "1 片",
        times = listOf(LocalTime.of(8, 0)),
        frequency = FrequencyType.DAILY,
        weekDays = emptySet<DayOfWeek>(),
        startDate = LocalDate.of(2026, 8, 20),
        endDate = null,
        note = "饭后",
    )
}
