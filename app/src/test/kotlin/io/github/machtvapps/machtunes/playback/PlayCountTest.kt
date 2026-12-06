package io.github.machtvapps.machtunes.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayCountTest {
    @Test
    fun aTrackCountsAtHalfOrFourMinutes() {
        assertTrue(scrobbleDue(60_000, 120_000))
        assertFalse(scrobbleDue(59_999, 120_000))
        assertTrue(scrobbleDue(240_000, 600_000))
    }

    @Test
    fun aShortTrackNeverCounts() {
        assertFalse(scrobbleDue(30_000, 30_000))
    }

    @Test
    fun aPlayIsTakenOnceAndHeardTimeAddsUp() {
        val count = PlayCount()
        count.enter("t", 100_000)
        count.begin(7)
        count.heard(30_000)
        assertNull(count.take())
        count.heard(20_000)
        assertEquals("t" to 7L, count.take())
        assertNull(count.take())
    }

    @Test
    fun startingAgainCountsAgain() {
        val count = PlayCount()
        count.enter("t", 100_000)
        count.begin(7)
        count.heard(50_000)
        count.take()
        count.enter("t", 100_000)
        count.begin(9)
        count.heard(50_000)
        assertEquals("t" to 9L, count.take())
    }

    @Test
    fun aTrackLoadedPausedIsNotPlayingUntilItBegins() {
        val count = PlayCount()
        count.enter("t", 100_000)
        count.heard(60_000)
        assertNull(count.take())
        assertEquals("t", count.begin(5))
        assertNull(count.begin(6))
    }
}
