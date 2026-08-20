package com.carepill.family.reminder

import java.util.LinkedHashSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** Process-local close signal; lifecycle-bound collectors are owned by ReminderActivity. */
object ReminderPresentationSignals {
    private const val MAX_PENDING_EVENTS = 64
    private val pendingEvents = MutableStateFlow<Set<Long>>(emptySet())
    val closed = pendingEvents.asStateFlow()

    fun close(eventId: Long) {
        synchronized(pendingEvents) {
            val updated = LinkedHashSet(pendingEvents.value)
            updated += eventId
            while (updated.size > MAX_PENDING_EVENTS) updated.remove(updated.first())
            pendingEvents.value = updated
        }
    }

    fun acknowledge(eventId: Long) {
        synchronized(pendingEvents) {
            pendingEvents.value = pendingEvents.value - eventId
        }
    }

    fun observeClose(eventId: Long): Flow<Unit> = pendingEvents.filter { eventId in it }.map { Unit }
}
