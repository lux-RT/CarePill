package com.carepill.family.feature.settings.backup

import java.time.LocalDate
import com.carepill.family.core.model.DoseStatus
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
class BackupCodec {
    private val json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        explicitNulls = true
        exceptionsWithDebugInfo = false
    }

    fun encode(backup: CarePillBackup): String {
        validate(backup)
        return json.encodeToString(CarePillBackup.serializer(), backup.sorted())
    }

    fun decode(text: String): CarePillBackup = try {
        val root = json.parseToJsonElement(text).jsonObject
        val version = root["formatVersion"]?.jsonPrimitive?.intOrNull ?: invalid()
        if (version != CarePillBackup.FORMAT_VERSION) throw BackupException.UnsupportedVersion(version)
        json.decodeFromString(CarePillBackup.serializer(), text).also(::validate).sorted()
    } catch (error: BackupException) {
        throw error
    } catch (_: SerializationException) {
        throw BackupException.Invalid()
    } catch (_: IllegalArgumentException) {
        throw BackupException.Invalid()
    }

    fun validate(backup: CarePillBackup) {
        if (backup.formatVersion != CarePillBackup.FORMAT_VERSION) throw BackupException.UnsupportedVersion(backup.formatVersion)
        timestamp(backup.exportedAtEpochMillis)
        collections(backup)
        unique(backup.members.map { it.id })
        unique(backup.plans.map { it.id })
        unique(backup.reminderTimes.map { it.id })
        unique(backup.doseEvents.map { it.id })
        backup.members.forEach { member ->
            id(member.id); requiredText(member.name); timestamp(member.createdAtEpochMillis); member.archivedAtEpochMillis?.let(::timestamp)
        }
        val memberIds = backup.members.mapTo(mutableSetOf()) { it.id }
        backup.plans.forEach { plan ->
            id(plan.id); id(plan.memberId); if (plan.memberId !in memberIds) invalid()
            requiredText(plan.medicineName)
            if (backup.members.first { it.id == plan.memberId }.archivedAtEpochMillis != null && plan.archivedAtEpochMillis == null) invalid()
            if (plan.weekDays !in 0..127 || (plan.frequencyType.name == "WEEKLY" && plan.weekDays == 0)) invalid()
            val start = date(plan.startDate); plan.endDate?.let { if (date(it).isBefore(start)) invalid() }
            plan.pausedDate?.let(::date); timestamp(plan.createdAtEpochMillis); timestamp(plan.updatedAtEpochMillis); plan.archivedAtEpochMillis?.let(::timestamp)
        }
        val planIds = backup.plans.mapTo(mutableSetOf()) { it.id }
        val seenSlots = mutableSetOf<Pair<Long, Pair<Int, Int>>>()
        backup.reminderTimes.forEach { time ->
            id(time.id); id(time.planId); if (time.planId !in planIds || time.hour !in 0..23 || time.minute !in 0..59 || !seenSlots.add(time.planId to (time.hour to time.minute))) invalid()
        }
        if (backup.plans.any { plan -> backup.reminderTimes.none { it.planId == plan.id } }) invalid()
        val times = backup.reminderTimes.associateBy { it.id }
        backup.doseEvents.forEach { event ->
            id(event.id); timestamp(event.scheduledAtEpochMillis)
            event.lastAlertedAtEpochMillis?.let(::timestamp); event.snoozedUntilEpochMillis?.let(::timestamp)
            event.confirmedAtEpochMillis?.let(::timestamp); event.manuallyRecordedAtEpochMillis?.let(::timestamp)
            event.planId?.let { id(it); if (it !in planIds) invalid() }
            if (event.planId == null && event.reminderTimeId != null) invalid()
            event.reminderTimeId?.let { timeId ->
                id(timeId); val time = times[timeId] ?: invalid()
                if (time.planId != event.planId) invalid()
            }
            requiredText(event.memberNameSnapshot); requiredText(event.medicineNameSnapshot)
            when (event.status) {
                DoseStatus.SCHEDULED -> requireOnly(event)
                DoseStatus.RINGING -> requireOnly(event, alert = true)
                DoseStatus.SNOOZED -> requireOnly(event, alert = true, snooze = true)
                DoseStatus.TAKEN -> requireOnly(event, alertOptional = true, confirmed = true)
                DoseStatus.MISSED -> requireOnly(event, alert = true)
                DoseStatus.MANUALLY_RECORDED -> requireOnly(event, alert = true, manual = true)
                DoseStatus.PAUSED_TODAY -> requireOnly(event, alertOptional = true)
                DoseStatus.UNABLE_TO_NOTIFY -> requireOnly(event, alertOptional = true, unable = true)
            }
        }
    }

    private fun collections(backup: CarePillBackup) {
        if (backup.members.size > MAX_COLLECTION_ITEMS || backup.plans.size > MAX_COLLECTION_ITEMS ||
            backup.reminderTimes.size > MAX_COLLECTION_ITEMS || backup.doseEvents.size > MAX_COLLECTION_ITEMS) invalid()
    }

    private fun requireOnly(
        event: DoseEventBackup,
        alert: Boolean = false,
        alertOptional: Boolean = false,
        snooze: Boolean = false,
        confirmed: Boolean = false,
        manual: Boolean = false,
        unable: Boolean = false,
    ) {
        if ((alert && event.lastAlertedAtEpochMillis == null) || (!alert && !alertOptional && event.lastAlertedAtEpochMillis != null) ||
            (snooze != (event.snoozedUntilEpochMillis != null)) || (confirmed != (event.confirmedAtEpochMillis != null)) ||
            (manual != (event.manuallyRecordedAtEpochMillis != null)) || (unable != (event.unableReason != null))) invalid()
    }

    private fun CarePillBackup.sorted() = copy(
        members = members.sortedBy { it.id },
        plans = plans.sortedBy { it.id },
        reminderTimes = reminderTimes.sortedBy { it.id },
        doseEvents = doseEvents.sortedBy { it.id },
    )

    private fun unique(ids: List<Long>) { if (ids.size != ids.toSet().size) invalid() }
    private fun id(value: Long) { if (value <= 0) invalid() }
    private fun timestamp(value: Long) { if (value < 0 || value > MAX_EPOCH_MILLIS) invalid() }
    private fun requiredText(value: String) { if (value.isBlank()) invalid() }
    private fun date(value: String): LocalDate = try {
        LocalDate.parse(value).also { if (it !in MIN_DATE..MAX_DATE) invalid() }
    } catch (_: Exception) { invalid() }
    private fun invalid(): Nothing = throw BackupException.Invalid()

    private companion object {
        val MAX_EPOCH_MILLIS: Long = LocalDate.of(2101, 1, 1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        const val MAX_COLLECTION_ITEMS = 100_000
        val MIN_DATE: LocalDate = LocalDate.of(1900, 1, 1)
        val MAX_DATE: LocalDate = LocalDate.of(2100, 12, 31)
    }
}
