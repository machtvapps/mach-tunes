package io.github.machtvapps.machtunes.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class LevellingTest {
    @Test
    fun albumModePrefersTheAlbumGain() {
        assertEquals(0.501f, levelVolume("album", -3f, -6f), 0.001f)
    }

    @Test
    fun trackModePrefersTheTrackGain() {
        assertEquals(0.501f, levelVolume("track", -6f, -3f), 0.001f)
    }

    @Test
    fun levellingNeverTurnsUp() {
        assertEquals(1f, levelVolume("album", null, 4f), 0f)
    }

    @Test
    fun offOrMissingDataLeavesTheVolume() {
        assertEquals(1f, levelVolume("off", -6f, -6f), 0f)
        assertEquals(1f, levelVolume("album", null, null), 0f)
    }
}
