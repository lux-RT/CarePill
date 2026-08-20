package com.carepill.family.reminder

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.carepill.family.R

internal interface AlarmMediaPlayer {
    fun setOnErrorListener(listener: () -> Unit)
    fun prepareAndStart()
    fun release()
}

/** Owns one player at a time and always detaches it before release. */
internal class AlarmPlaybackOwner(
    private val createPlayer: () -> AlarmMediaPlayer,
    private val onPlaybackError: () -> Unit,
) {
    private var player: AlarmMediaPlayer? = null

    fun start(): Boolean {
        stop()
        val created = createPlayer()
        player = created
        created.setOnErrorListener {
            if (detach(created)) onPlaybackError()
        }
        return try {
            created.prepareAndStart()
            true
        } catch (_: Exception) {
            if (detach(created)) onPlaybackError()
            false
        }
    }

    fun stop() {
        player?.let(::detach)
    }

    private fun detach(candidate: AlarmMediaPlayer): Boolean {
        if (player !== candidate) return false
        player = null
        runCatching { candidate.release() }
        return true
    }
}

class AlarmSoundPlayer(
    context: Context,
    private val onPlaybackError: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val owner = AlarmPlaybackOwner(
        createPlayer = { AndroidAlarmMediaPlayer(context.applicationContext) },
        onPlaybackError = onPlaybackError,
    )
    private val stopTask = Runnable { stop() }

    fun start() {
        handler.removeCallbacks(stopTask)
        if (owner.start()) handler.postDelayed(stopTask, SOUND_TIMEOUT_MS)
    }

    fun stop() {
        handler.removeCallbacks(stopTask)
        owner.stop()
    }

    private companion object {
        const val SOUND_TIMEOUT_MS = 60_000L
    }
}

private class AndroidAlarmMediaPlayer(context: Context) : AlarmMediaPlayer {
    private val player = MediaPlayer()
    private val resource = Uri.parse("android.resource://${context.packageName}/${R.raw.carepill_alarm}")
    private val appContext = context

    override fun setOnErrorListener(listener: () -> Unit) {
        player.setOnErrorListener { _, _, _ ->
            listener()
            true
        }
    }

    override fun prepareAndStart() {
        player.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        player.setDataSource(appContext, resource)
        player.prepare()
        player.isLooping = true
        player.start()
    }

    override fun release() {
        player.release()
    }
}
