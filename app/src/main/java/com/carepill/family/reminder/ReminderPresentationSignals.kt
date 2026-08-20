package com.carepill.family.reminder

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

/** Process-local close signal; lifecycle-bound collectors are owned by ReminderActivity. */
object ReminderPresentationSignals {
    private val closedEvent = MutableStateFlow<Long?>(null)
    val closed = closedEvent.asStateFlow()

    fun close(eventId: Long) {
        closedEvent.value = eventId
    }

    fun observeClose(eventId: Long): Flow<Unit> = closed.filter { it == eventId }.map { Unit }
}
