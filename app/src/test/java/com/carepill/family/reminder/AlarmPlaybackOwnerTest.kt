package com.carepill.family.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AlarmPlaybackOwnerTest {
    @Test
    fun setup_failure_releases_the_assigned_player_once() {
        val player = FakePlayer(throwsOnStart = true)
        var errors = 0
        val owner = AlarmPlaybackOwner({ player }) { errors++ }

        assertFalse(owner.start())
        owner.stop()

        assertEquals(1, player.releaseCalls)
        assertEquals(1, errors)
    }

    @Test
    fun playback_error_detaches_before_releasing_once() {
        val player = FakePlayer()
        var errors = 0
        val owner = AlarmPlaybackOwner({ player }) { errors++ }

        owner.start()
        player.failPlayback()
        owner.stop()

        assertEquals(1, player.releaseCalls)
        assertEquals(1, errors)
    }

    private class FakePlayer(private val throwsOnStart: Boolean = false) : AlarmMediaPlayer {
        private var onError: (() -> Unit)? = null
        var releaseCalls = 0

        override fun setOnErrorListener(listener: () -> Unit) {
            onError = listener
        }

        override fun prepareAndStart() {
            if (throwsOnStart) error("bad resource")
        }

        override fun release() {
            releaseCalls++
        }

        fun failPlayback() {
            onError?.invoke()
        }
    }
}
