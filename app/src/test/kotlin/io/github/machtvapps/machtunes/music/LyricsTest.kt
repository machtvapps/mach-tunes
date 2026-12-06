package io.github.machtvapps.machtunes.music

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsTest {
    private val timed = Lyrics(true, listOf(LyricLine(0, "a"), LyricLine(5000, "b"), LyricLine(9000, "c")))

    @Test
    fun theCurrentLineIsTheLastStarted() {
        assertEquals(1, currentLine(timed, 6000))
        assertEquals(2, currentLine(timed, 9000))
    }

    @Test
    fun untimedLyricsHaveNoCurrentLine() {
        assertEquals(-1, currentLine(Lyrics(false, listOf(LyricLine(null, "a"), LyricLine(null, "b"))), 6000))
    }
}
