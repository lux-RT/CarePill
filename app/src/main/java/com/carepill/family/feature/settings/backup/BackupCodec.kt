package com.carepill.family.feature.settings.backup

import java.time.LocalDate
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
        unique(backup.members.map { it.id })
        unique(backup.plans.map { it.id })
        unique(backup.reminderTimes.map { it.id })
        unique(backup.doseEvents.map { it.id })
        backup.members.forEach { member ->
            id(member.id); text(member.name, 1, 100); timestamp(member.createdAtEpochMillis); member.archivedAtEpochMillis?.let(::timestamp)
        }
        val memberIds = backup.members.mapTo(mutableSetOf()) { it.id }
        backup.plans.forEach { plan ->
            id(plan.id); id(plan.memberId); if (plan.memberId !in memberIds) invalid()
            text(plan.medicineName, 1, 200); text(plan.dosage, 1, 100); text(plan.note, 0, 2_000)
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
            event.reminderTimeId?.let { timeId ->
                id(timeId); val time = times[timeId] ?: invalid()
                if (event.planId != null && time.planId != event.planId) invalid()
            }
            text(event.memberNameSnapshot, 1, 100); text(event.medicineNameSnapshot, 1, 200); text(event.dosageSnapshot, 1, 100); text(event.noteSnapshot, 0, 2_000)
            when (event.status.name) {
                "SNOOZED" -> if (event.snoozedUntilEpochMillis == null) invalid()
                "TAKEN" -> if (event.confirmedAtEpochMillis == null) invalid()
                "MANUALLY_RECORDED" -> if (event.manuallyRecordedAtEpochMillis == null) invalid()
                "UNABLE_TO_NOTIFY" -> if (event.unableReason == null) invalid()
            }
            if (event.status.name != "UNABLE_TO_NOTIFY" && event.unableReason != null) invalid()
        }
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
    private fun text(value: String, minimum: Int, maximum: Int) { if (value.length !in minimum..maximum) invalid() }
    private fun date(value: String): LocalDate = try { LocalDate.parse(value) } catch (_: Exception) { invalid() }
    private fun invalid(): Nothing = throw BackupException.Invalid()

    private companion object { const val MAX_EPOCH_MILLIS = 4_102_444_800_000L }
}
