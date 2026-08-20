package com.carepill.family.reminder

data class ReminderStartOwnership(
    val eventId: Long,
    val notificationId: Int,
    val startsForeground: Boolean,
    val startsSound: Boolean,
    val accepted: Boolean,
)

data class ReminderStopOwnership(
    val eventId: Long,
    val notificationId: Int?,
    val wasForeground: Boolean,
    val nextForegroundEventId: Long?,
    val nextForegroundNotificationId: Int?,
    val stopsSound: Boolean,
)

/** Process-local ownership for simultaneous reminder presentations. */
class ReminderPresentationOwner(firstNotificationId: Int = FIRST_NOTIFICATION_ID) {
    private val active = linkedMapOf<Long, Int>()
    private var nextNotificationId = firstNotificationId

    @Synchronized
    fun start(eventId: Long): ReminderStartOwnership {
        active[eventId]?.let { id ->
            return ReminderStartOwnership(eventId, id, false, false, false)
        }
        val wasEmpty = active.isEmpty()
        val notificationId = nextNotificationId++
        active[eventId] = notificationId
        return ReminderStartOwnership(eventId, notificationId, wasEmpty, wasEmpty, true)
    }

    @Synchronized
    fun stop(eventId: Long): ReminderStopOwnership {
        val foreground = active.entries.firstOrNull()
        val notificationId = active.remove(eventId)
        val next = active.entries.firstOrNull()
        return ReminderStopOwnership(
            eventId = eventId,
            notificationId = notificationId,
            wasForeground = foreground?.key == eventId,
            nextForegroundEventId = if (foreground?.key == eventId) next?.key else null,
            nextForegroundNotificationId = if (foreground?.key == eventId) next?.value else null,
            stopsSound = active.isEmpty() && notificationId != null,
        )
    }

    @Synchronized
    fun clear(): List<Pair<Long, Int>> = active.entries.map { it.key to it.value }.also { active.clear() }

    @Synchronized
    fun isActive(eventId: Long): Boolean = eventId in active

    @Synchronized
    fun hasActiveEvents(): Boolean = active.isNotEmpty()

    private companion object {
        const val FIRST_NOTIFICATION_ID = 10_000
    }
}
