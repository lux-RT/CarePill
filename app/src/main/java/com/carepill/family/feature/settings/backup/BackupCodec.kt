package com.carepill.family.feature.settings.backup

import java.time.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class BackupCodec {
    private val json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
        explicitNulls = true
    }

    fun encode(backup: CarePillBackup): String {
        validate(backup)
        return json.encodeToString(CarePillBackup.serializer(), backup.sorted())
    }

    fun decode(text: String): CarePillBackup = try {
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
            id(member.id); timestamp(member.createdAtEpochMillis); member.archivedAtEpochMillis?.let(::timestamp)
        }
        val memberIds = backup.members.mapTo(mutableSetOf()) { it.id }
        backup.plans.forEach { plan ->
            id(plan.id); id(plan.memberId); if (plan.memberId !in memberIds) invalid()
            if (plan.weekDays !in 0..127 || (plan.frequencyType.name == "WEEKLY" && plan.weekDays == 0)) invalid()
            val start = date(plan.startDate); plan.endDate?.let { if (date(it).isBefore(start)) invalid() }
            plan.pausedDate?.let(::date); timestamp(plan.createdAtEpochMillis); timestamp(plan.updatedAtEpochMillis); plan.archivedAtEpochMillis?.let(::timestamp)
        }
        val planIds = backup.plans.mapTo(mutableSetOf()) { it.id }
        val seenSlots = mutableSetOf<Pair<Long, Pair<Int, Int>>>()
        backup.reminderTimes.forEach { time ->
            id(time.id); id(time.planId); if (time.planId !in planIds || time.hour !in 0..23 || time.minute !in 0..59 || !seenSlots.add(time.planId to (time.hour to time.minute))) invalid()
        }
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
    private fun date(value: String): LocalDate = try { LocalDate.parse(value) } catch (_: Exception) { invalid() }
    private fun invalid(): Nothing = throw BackupException.Invalid()

    private companion object { const val MAX_EPOCH_MILLIS = 4_102_444_800_000L }
}
