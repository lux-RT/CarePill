package com.carepill.family.reminder

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.carepill.family.R

class AlarmSoundPlayer(
    private val context: Context,
    private val onPlaybackError: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private val stopTask = Runnable { stop() }

    fun start() {
        stop()
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
                )
                setDataSource(context, Uri.parse("android.resource://${context.packageName}/${R.raw.carepill_alarm}"))
                prepare()
                isLooping = true
                setOnErrorListener { _, _, _ ->
                    stop()
                    onPlaybackError()
                    true
                }
                start()
            }
            handler.postDelayed(stopTask, SOUND_TIMEOUT_MS)
        } catch (_: Exception) {
            stop()
            onPlaybackError()
        }
    }

    fun stop() {
        handler.removeCallbacks(stopTask)
        player?.run {
            if (isPlaying) stop()
            release()
        }
        player = null
    }

    private companion object {
        const val SOUND_TIMEOUT_MS = 60_000L
    }
}
