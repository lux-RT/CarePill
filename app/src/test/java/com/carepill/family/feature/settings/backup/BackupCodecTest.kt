package com.carepill.family.feature.settings.backup

import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.model.FrequencyType
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.UnableReason
import com.carepill.family.core.schedule.DefaultReminderStateMachine
import com.carepill.family.core.schedule.DoseAction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.io.ByteArrayInputStream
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

        assertEquals(codec.encode(unordered), codec.encode(unordered.copy(
            members = unordered.members.reversed(), plans = unordered.plans.reversed(),
            reminderTimes = unordered.reminderTimes.reversed(),
        )))
    }

    @Test fun future_version_wins_over_missing_v1_fields_and_unknown_keys_are_strict() {
        assertTrue(runCatching { codec.decode("""{"formatVersion":9,"future":true}""") }.exceptionOrNull() is BackupException.UnsupportedVersion)
        assertTrue(runCatching { codec.decode(codec.encode(fixture()).dropLast(1) + ",\"future\":true}") }.exceptionOrNull() is BackupException.Invalid)
    }

    @Test fun rejects_state_inconsistent_events_and_invalid_relationships() {
        assertTrue(runCatching { codec.encode(fixture().copy(doseEvents = listOf(fixture().doseEvents.single().copy(status = DoseStatus.TAKEN, confirmedAtEpochMillis = null)))) }.exceptionOrNull() is BackupException.Invalid)
        assertTrue(runCatching { codec.encode(fixture().copy(doseEvents = listOf(fixture().doseEvents.single().copy(planId = 99)))) }.exceptionOrNull() is BackupException.Invalid)
        assertTrue(runCatching { codec.encode(fixture().copy(reminderTimes = emptyList())) }.exceptionOrNull() is BackupException.Invalid)
    }

    @Test fun accepts_optional_dosage_and_validates_every_production_event_status() {
        productionEvents().forEach { event ->
            codec.encode(fixture().copy(plans = fixture().plans.map { it.copy(dosage = "", note = "") }, doseEvents = listOf(event)))
        }
    }

    @Test fun rejects_event_fields_that_do_not_belong_to_its_status_or_orphaned_reminder_reference() {
        val event = fixture().doseEvents.single()

        assertTrue(runCatching { codec.encode(fixture().copy(doseEvents = listOf(event.copy(status = DoseStatus.SCHEDULED, lastAlertedAtEpochMillis = 1)))) }.exceptionOrNull() is BackupException.Invalid)
        assertTrue(runCatching { codec.encode(fixture().copy(doseEvents = listOf(event.copy(status = DoseStatus.RINGING, lastAlertedAtEpochMillis = null)))) }.exceptionOrNull() is BackupException.Invalid)
        assertTrue(runCatching { codec.encode(fixture().copy(doseEvents = listOf(event.copy(planId = null, reminderTimeId = 3)))) }.exceptionOrNull() is BackupException.Invalid)
    }

    @Test fun rejects_archived_member_active_plan_blank_and_out_of_range_dates() {
        assertTrue(runCatching { codec.encode(fixture().copy(plans = listOf(fixture().plans.single().copy(archivedAtEpochMillis = null)))) }.exceptionOrNull() is BackupException.Invalid)
        assertTrue(runCatching { codec.encode(fixture().copy(members = listOf(fixture().members.single().copy(name = "")))) }.exceptionOrNull() is BackupException.Invalid)
        assertTrue(runCatching { codec.encode(fixture().copy(plans = listOf(fixture().plans.single().copy(endDate = "2025-01-01")))) }.exceptionOrNull() is BackupException.Invalid)
        assertTrue(runCatching { codec.encode(fixture().copy(plans = listOf(fixture().plans.single().copy(startDate = "2101-01-01")))) }.exceptionOrNull() is BackupException.Invalid)
    }

    @Test fun accepts_a_legitimate_los_angeles_event_on_the_latest_picker_date() {
        val latest = LocalDate.of(2100, 12, 31).atTime(23, 59).atZone(ZoneId.of("America/Los_Angeles")).toInstant().toEpochMilli()
        val backup = fixture().copy(
            members = listOf(fixture().members.single().copy(archivedAtEpochMillis = null)),
            plans = listOf(fixture().plans.single().copy(startDate = "2100-12-31", endDate = "2100-12-31", pausedDate = null, archivedAtEpochMillis = null)),
            doseEvents = listOf(fixture().doseEvents.single().copy(
                scheduledAtEpochMillis = latest,
                lastAlertedAtEpochMillis = null,
                status = DoseStatus.SCHEDULED,
                manuallyRecordedAtEpochMillis = null,
            )),
        )

        assertEquals(backup, codec.decode(codec.encode(backup)))
    }

    @Test fun exact_payload_limit_is_accepted_and_one_byte_over_is_rejected() {
        val exact = BackupPayloadBounds.encoded("x".repeat(BackupPayloadBounds.MAX_BYTES))

        assertEquals(BackupPayloadBounds.MAX_BYTES, exact.size)
        assertTrue(runCatching { BackupPayloadBounds.encoded("x".repeat(BackupPayloadBounds.MAX_BYTES + 1)) }.exceptionOrNull() is BackupException.TooLarge)
    }

    @Test fun bounded_reader_uses_the_same_limit_as_export_encoding() {
        assertEquals(
            BackupPayloadBounds.MAX_BYTES,
            BackupPayloadBounds.read(ByteArrayInputStream(ByteArray(BackupPayloadBounds.MAX_BYTES))).size,
        )
        assertTrue(
            runCatching {
                BackupPayloadBounds.read(ByteArrayInputStream(ByteArray(BackupPayloadBounds.MAX_BYTES + 1)))
            }.exceptionOrNull() is BackupException.TooLarge,
        )
    }

    private fun fixture() = CarePillBackup(
        exportedAtEpochMillis = 1_770_000_000_000,
        members = listOf(MemberBackup(1, "爸爸", 1_700_000_000_000, 1_760_000_000_000)),
        plans = listOf(PlanBackup(2, 1, "阿司匹林", "100mg", FrequencyType.DAILY, 0, "2026-01-01", "2026-12-31", "饭后", "2026-08-20", 1_760_000_000_000, 1_700_000_000_000, 1_750_000_000_000)),
        reminderTimes = listOf(ReminderTimeBackup(3, 2, 8, 30)),
        doseEvents = listOf(DoseEventBackup(4, 2, 3, 1_770_000_000_000, 1_770_000_050_000, DoseStatus.MANUALLY_RECORDED, null, null, 1_770_000_100_000, null, "爸爸", "阿司匹林", "100mg", "饭后")),
    )

    private fun productionEvents(): List<DoseEventBackup> {
        val machine = DefaultReminderStateMachine()
        val now = Instant.ofEpochMilli(1_770_000_050_000)
        val scheduled = DoseEvent(4, 2, 3, Instant.ofEpochMilli(1_770_000_000_000), null, DoseStatus.SCHEDULED, null, null, null, null, "爸爸", "阿司匹林", "", "")
        val ringing = machine.transition(scheduled, DoseAction.Alert, now).event
        val missed = machine.transition(ringing, DoseAction.Expire, now).event
        return listOf(
            scheduled,
            ringing,
            machine.transition(ringing, DoseAction.Snooze(5), now).event,
            machine.transition(scheduled, DoseAction.Take, now).event,
            missed,
            machine.transition(missed, DoseAction.ManualRecord, now).event,
            machine.transition(scheduled, DoseAction.PauseToday, now).event,
            machine.transition(scheduled, DoseAction.Unable(UnableReason.DEVICE_OFF), now).event,
        ).map { it.toBackup() }
    }

    private fun DoseEvent.toBackup() = DoseEventBackup(
        id, planId, reminderTimeId, scheduledAt.toEpochMilli(), lastAlertedAt?.toEpochMilli(), status,
        snoozedUntil?.toEpochMilli(), confirmedAt?.toEpochMilli(), manuallyRecordedAt?.toEpochMilli(), unableReason,
        memberNameSnapshot, medicineNameSnapshot, dosageSnapshot, noteSnapshot,
    )
}
