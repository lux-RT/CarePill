package com.carepill.family.feature.records

import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.UnableReason
import com.carepill.family.ui.components.StatusTone
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordsStatusAndRepairTest {
    @Test
    fun status_tone_is_explicit_and_not_color_only() {
        assertEquals(StatusTone.SUCCESS, doseStatusTone(DoseStatus.TAKEN))
        assertEquals(StatusTone.SUCCESS, doseStatusTone(DoseStatus.MANUALLY_RECORDED))
        assertEquals(StatusTone.WARNING, doseStatusTone(DoseStatus.RINGING))
        assertEquals(StatusTone.WARNING, doseStatusTone(DoseStatus.SNOOZED))
        assertEquals(StatusTone.NEUTRAL, doseStatusTone(DoseStatus.SCHEDULED))
        assertEquals(StatusTone.NEUTRAL, doseStatusTone(DoseStatus.PAUSED_TODAY))
        assertEquals(StatusTone.ERROR, doseStatusTone(DoseStatus.MISSED))
        assertEquals(StatusTone.ERROR, doseStatusTone(DoseStatus.UNABLE_TO_NOTIFY))
    }

    @Test
    fun all_unable_reasons_expose_a_repair_target() {
        assertEquals(RepairTarget.NOTIFICATION_SETTINGS, repairTarget(UnableReason.NOTIFICATION_PERMISSION))
        assertEquals(RepairTarget.EXACT_ALARM_SETTINGS, repairTarget(UnableReason.EXACT_ALARM_PERMISSION))
        assertEquals(RepairTarget.DEVICE_HELP, repairTarget(UnableReason.DEVICE_OFF))
        assertEquals(RepairTarget.DEVICE_HELP, repairTarget(UnableReason.SCHEDULING_ERROR))
    }
}
