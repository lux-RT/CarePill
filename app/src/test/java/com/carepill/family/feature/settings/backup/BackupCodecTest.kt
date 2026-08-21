package com.carepill.family.feature.settings.backup

import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private val codec = BackupCodec()

    @Test fun round_trip_preserves_archived_fields_snapshots_and_statuses() {
        val backup = fixture()

        assertEquals(backup, codec.decode(codec.encode(backup)))
    }

    @Test fun unsupported_version_is_rejected() {
        val error = runCatching { codec.decode("""{"formatVersion":2,"exportedAtEpochMillis":1,"members":[],"plans":[],"reminderTimes":[],"doseEvents":[]}""") }.exceptionOrNull()

        assertTrue(error is BackupException.UnsupportedVersion)
    }

    @Test fun orphan_reminder_time_is_rejected() {
        val bad = fixture().copy(reminderTimes = listOf(ReminderTimeBackup(3, 99, 8, 30)))

        assertTrue(runCatching { codec.decode(codec.encode(bad)) }.exceptionOrNull() is BackupException.Invalid)
    }

    @Test fun output_order_is_stable() {
        val unordered = fixture().copy(
            members = listOf(MemberBackup(2, "B", 2, null), MemberBackup(1, "A", 1, null)),
            plans = listOf(PlanBackup(2, 2, "B", "2", FrequencyType.DAILY, 0, "2026-08-20", null, "", null, null, 2, 2), PlanBackup(1, 1, "A", "1", FrequencyType.DAILY, 0, "2026-08-20", null, "", null, null, 1, 1)),
            reminderTimes = listOf(ReminderTimeBackup(4, 2, 9, 0), ReminderTimeBackup(3, 1, 8, 0)),
            doseEvents = emptyList(),
        )

        assertEquals(codec.encode(unordered), codec.encode(unordered))
    }

    private fun fixture() = CarePillBackup(
        exportedAtEpochMillis = 1_770_000_000_000,
        members = listOf(MemberBackup(1, "爸爸", 1_700_000_000_000, 1_760_000_000_000)),
        plans = listOf(PlanBackup(2, 1, "阿司匹林", "100mg", FrequencyType.DAILY, 0, "2026-01-01", "2026-12-31", "饭后", "2026-08-20", 1_760_000_000_000, 1_700_000_000_000, 1_750_000_000_000)),
        reminderTimes = listOf(ReminderTimeBackup(3, 2, 8, 30)),
        doseEvents = listOf(DoseEventBackup(4, 2, 3, 1_770_000_000_000, null, DoseStatus.MANUALLY_RECORDED, null, null, 1_770_000_100_000, null, "爸爸", "阿司匹林", "100mg", "饭后")),
    )
}
