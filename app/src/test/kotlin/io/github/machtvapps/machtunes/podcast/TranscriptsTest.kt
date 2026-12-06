package io.github.machtvapps.machtunes.podcast

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptsTest {
    @Test
    fun readsWebVtt() {
        val lyrics = Transcripts.parse(
            "text/vtt",
            "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHi\n\n00:01:00.500 --> 00:01:02.000\nThere\nfriend\n"
        )
        assertTrue(lyrics.synced)
        assertEquals(listOf(1_000L, 60_500L), lyrics.lines.map { it.startMs })
        assertEquals(listOf("Hi", "There friend"), lyrics.lines.map { it.text })
    }

    @Test
    fun readsSubRip() {
        val text = "1\r\n00:00:01,000 --> 00:00:02,000\r\nHi\r\n\r\n2\r\n00:01:00,500 --> 00:01:02,000\r\nThere\r\n"
        for (type in listOf("application/x-subrip", "application/srt")) {
            val lyrics = Transcripts.parse(type, text)
            assertEquals(listOf(1_000L, 60_500L), lyrics.lines.map { it.startMs })
            assertEquals(listOf("Hi", "There"), lyrics.lines.map { it.text })
        }
    }

    @Test
    fun readsJsonSegments() {
        val lyrics = Transcripts.parse("application/json", """{"version":"1.0.0","segments":[{"startTime":0.5,"body":"Hello"}]}""")
        assertTrue(lyrics.synced)
        assertEquals(500L, lyrics.lines.single().startMs)
        assertEquals("Hello", lyrics.lines.single().text)
    }

    @Test
    fun htmlIsOneUnsyncedText() {
        val lyrics = Transcripts.parse("text/html", "<p>One</p><p>Two</p>")
        assertFalse(lyrics.synced)
        assertEquals("One\n\nTwo", lyrics.lines.single().text)
    }

    @Test(expected = IOException::class)
    fun malformedJsonThrows() {
        Transcripts.parse("application/json", "{")
    }
}
