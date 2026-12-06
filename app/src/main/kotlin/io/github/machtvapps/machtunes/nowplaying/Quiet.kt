package io.github.machtvapps.machtunes.nowplaying

import android.view.KeyEvent

const val QUIET_MS = 5_000L

class Quiet(val afterMs: Long = QUIET_MS) {
    private var lastKeyAt = 0L

    fun touch(now: Long) {
        lastKeyAt = now
    }

    fun fade(now: Long, panelOpen: Boolean): Boolean = !panelOpen && now - lastKeyAt >= afterMs

    fun wakeOnly(keyCode: Int): Boolean = keyCode !in MEDIA_KEYS

    private companion object {
        val MEDIA_KEYS = setOf(
            KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_STOP,
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE
        )
    }
}
