package com.carepill.family.reminder

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.carepill.family.app.MainActivity

class ReminderPendingIntents(private val context: Context) {
    fun alert(eventId: Long): PendingIntent = receiver(eventId, ACTION_ALERT)

    fun expiry(eventId: Long): PendingIntent = receiver(eventId, ACTION_EXPIRE)

    fun take(eventId: Long): PendingIntent = receiver(eventId, ACTION_TAKE)

    fun snooze(eventId: Long, minutes: Int): PendingIntent {
        require(minutes in SNOOZE_MINUTES)
        return receiver(eventId, ACTION_SNOOZE, minutes)
    }

    fun fullScreen(eventId: Long): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode(eventId, ACTION_FULL_SCREEN, null),
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_FULL_SCREEN)
            .setData(identityUri(eventId, ACTION_FULL_SCREEN, null))
            .putExtra(EXTRA_EVENT_ID, eventId),
        FLAGS,
    )

    private fun receiver(eventId: Long, action: String, minutes: Int? = null): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode(eventId, action, minutes),
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .setData(identityUri(eventId, action, minutes))
                .putExtra(EXTRA_EVENT_ID, eventId)
                .apply { minutes?.let { putExtra(EXTRA_SNOOZE_MINUTES, it) } },
            FLAGS,
        )

    private fun identityUri(eventId: Long, action: String, minutes: Int?): Uri =
        Uri.Builder()
            .scheme("carepill")
            .authority("reminder")
            .appendPath(eventId.toString())
            .appendPath(action)
            .apply { minutes?.let { appendPath(it.toString()) } }
            .build()

    private fun requestCode(eventId: Long, action: String, minutes: Int?): Int =
        (eventId xor (eventId ushr 32) xor action.hashCode().toLong() xor (minutes ?: 0).toLong()).toInt()

    companion object {
        const val ACTION_ALERT = "com.carepill.family.ALERT"
        const val ACTION_EXPIRE = "com.carepill.family.EXPIRE"
        const val ACTION_TAKE = "com.carepill.family.TAKE"
        const val ACTION_SNOOZE = "com.carepill.family.SNOOZE"
        const val ACTION_FULL_SCREEN = "com.carepill.family.FULL_SCREEN_REMINDER"
        const val EXTRA_EVENT_ID = "com.carepill.family.extra.EVENT_ID"
        const val EXTRA_SNOOZE_MINUTES = "com.carepill.family.extra.SNOOZE_MINUTES"

        private val SNOOZE_MINUTES = setOf(5, 10)
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}
