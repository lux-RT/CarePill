package com.carepill.family.reminder

import android.content.Context
import android.os.PowerManager
import java.util.concurrent.ConcurrentHashMap

internal object ReminderWakeLocks {
    private val handoffs = ConcurrentHashMap<Long, MutableList<PowerManager.WakeLock>>()

    fun acquire(context: Context): PowerManager.WakeLock {
        val lock = context.getSystemService(PowerManager::class.java).newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "CarePill:reminder-handoff",
        )
        lock.acquire(HANDOFF_TIMEOUT_MS)
        return lock
    }

    fun handoff(eventId: Long, lock: PowerManager.WakeLock) {
        handoffs.compute(eventId) { _, existing -> (existing ?: mutableListOf()).also { it += lock } }
    }

    fun release(lock: PowerManager.WakeLock) {
        runCatching { if (lock.isHeld) lock.release() }
    }

    fun releaseFor(eventId: Long) {
        handoffs.remove(eventId)?.forEach(::release)
    }

    fun releaseAll() {
        handoffs.keys.toList().forEach(::releaseFor)
    }

    private const val HANDOFF_TIMEOUT_MS = 15_000L
}
