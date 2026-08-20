package com.carepill.family.reminder

import com.carepill.family.core.model.UnableReason
import java.time.Instant

interface AlarmScheduler {
    suspend fun scheduleAlert(eventId: Long, at: Instant): ScheduleResult
    suspend fun scheduleExpiry(eventId: Long, at: Instant): ScheduleResult
    suspend fun cancelAlert(eventId: Long)
    suspend fun cancelExpiry(eventId: Long)
}

sealed interface ScheduleResult {
    data object Scheduled : ScheduleResult
    data class Unavailable(val reason: UnableReason) : ScheduleResult
}
