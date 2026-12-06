package io.github.machtvapps.machtunes.nowplaying

import android.view.KeyEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietTest {
    private val quiet = Quiet()

    @Test
    fun fadesAfterFiveIdleSeconds() {
        quiet.touch(5_000)
        assertTrue(quiet.fade(10_000, false))
    }

    @Test
    fun staysBeforeThat() {
        quiet.touch(5_000)
        assertFalse(quiet.fade(9_999, false))
    }

    @Test
    fun panelHoldsTheScreen() {
        quiet.touch(0)
        assertFalse(quiet.fade(60_000, true))
    }

    @Test
    fun comingBackRestartsTheIdleTime() {
        quiet.touch(0)
        quiet.touch(60_000)
        assertFalse(quiet.fade(64_999, false))
        assertTrue(quiet.fade(65_000, false))
    }

    @Test
    fun aRemoteKeyOnlyWakesTheScreen() {
        assertTrue(quiet.wakeOnly(KeyEvent.KEYCODE_DPAD_DOWN))
        assertTrue(quiet.wakeOnly(KeyEvent.KEYCODE_DPAD_CENTER))
    }

    @Test
    fun mediaKeysStillAct() {
        assertFalse(quiet.wakeOnly(KeyEvent.KEYCODE_MEDIA_PAUSE))
        assertFalse(quiet.wakeOnly(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertFalse(quiet.wakeOnly(KeyEvent.KEYCODE_MEDIA_NEXT))
    }

    @Test
    fun volumeKeysStillAct() {
        assertFalse(quiet.wakeOnly(KeyEvent.KEYCODE_VOLUME_UP))
        assertFalse(quiet.wakeOnly(KeyEvent.KEYCODE_VOLUME_DOWN))
        assertFalse(quiet.wakeOnly(KeyEvent.KEYCODE_VOLUME_MUTE))
    }
}
