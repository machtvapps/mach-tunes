package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.ui.TimeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastRulesTest {
    private fun episode(guid: String, published: Long, positionMs: Long = 0, durationMs: Long = 600_000, finished: Boolean = false) =
        Episode("https://example.org/feed", guid, "Episode $guid", "https://example.org/$guid.mp3", published, durationMs, null, positionMs, finished)

    @Test
    fun anEpisodeIsFinishedWithinTheLastThirtySeconds() {
        assertFalse(Progress.finished(569_999, 600_000))
        assertTrue(Progress.finished(570_000, 600_000))
        assertTrue(Progress.finished(600_000, 600_000))
    }

    @Test
    fun anEpisodeOfUnknownLengthIsNeverFinishedByPosition() {
        assertFalse(Progress.finished(5_000_000, 0))
    }

    @Test
    fun aFinishedEpisodeStartsAgainFromTheBeginning() {
        assertEquals(0L, Progress.resumeAt(580_000, true))
        assertEquals(123_000L, Progress.resumeAt(123_000, false))
    }

    @Test
    fun theProgressLineIsEmptyForNewAndFinishedEpisodes() {
        assertEquals(0f, episode("a", 1).fraction)
        assertEquals(0f, episode("a", 1, positionMs = 590_000, finished = true).fraction)
        assertEquals(0.5f, episode("a", 1, positionMs = 300_000).fraction)
        assertEquals(0f, episode("a", 1, positionMs = 300_000, durationMs = 0).fraction)
    }

    @Test
    fun aShowPlaysOldestFirst() {
        val queue = Playback.episodeQueue(listOf(episode("new", 300), episode("old", 100), episode("middle", 200)))
        assertEquals(listOf("old", "middle", "new"), queue.map { it.guid })
    }

    @Test
    fun speedsAreTheFourRuledSteps() {
        assertEquals(listOf("1.0×", "1.25×", "1.5×", "2.0×"), Speeds.all.map { Speeds.label(it) })
    }

    @Test
    fun aStoredSpeedThatIsNotAStepFallsBackToNormal() {
        assertEquals(1.0f, Speeds.valid(0.8f))
        assertEquals(1.5f, Speeds.valid(1.5f))
    }

    @Test
    fun clockTimesShowHoursOnlyWhenNeeded() {
        assertEquals("0:00", TimeText.clock(0))
        assertEquals("9:05", TimeText.clock(545_000))
        assertEquals("1:02:03", TimeText.clock(3_723_000))
        assertEquals("0:00", TimeText.clock(-5))
    }

    @Test
    fun minutesRoundUpAndNeverShowZero() {
        assertEquals(1L, TimeText.minutes(1))
        assertEquals(1L, TimeText.minutes(60_000))
        assertEquals(2L, TimeText.minutes(60_001))
        assertEquals(1L, TimeText.minutes(0))
    }

    @Test
    fun readsDirectoryResults() {
        val shows = Podcasts.parseDirectory(
            """[
            {"url": "https://example.org/a.xml", "title": "Show A", "author": "Author A", "logo_url": "https://example.org/a.jpg", "subscribers": 10},
            {"url": "https://example.org/b.xml", "title": "Show B", "author": "", "logo_url": "", "scaled_logo_url": "https://example.org/b-small.jpg"},
            {"url": "https://example.org/c.xml", "title": "Show C"},
            {"url": "https://example.org/a.xml", "title": "Show A again"},
            {"url": "", "title": "No feed"},
            {"url": "https://example.org/d.xml", "title": ""}
            ]"""
        )
        assertEquals(listOf("Show A", "Show B", "Show C"), shows.map { it.title })
        assertEquals("Author A", shows[0].author)
        assertNull(shows[1].author)
        assertEquals("https://example.org/b-small.jpg", shows[1].art)
        assertNull(shows[2].art)
    }

    @Test
    fun refreshWaitsFifteenMinutesBetweenVisits() {
        assertTrue(visitRefreshDue(-1, 0))
        assertFalse(visitRefreshDue(0, 899_999))
        assertTrue(visitRefreshDue(0, 900_000))
    }

    @Test
    fun serialShowsListOldestFirst() {
        fun at(published: Long) = Episode("f", "g$published", "E$published", "https://e/$published.mp3", published, 0, null)
        val episodes = listOf(at(2), at(3), at(1))
        assertEquals(listOf(1L, 2L, 3L), showOrder(episodes, true).map { it.published })
        assertEquals(listOf(3L, 2L, 1L), showOrder(episodes, false).map { it.published })
    }

    @Test
    fun thisAndOlderSkipsFinishedNewerAndPlaying() {
        fun at(published: Long, finished: Boolean = false) = Episode("f", "g$published", "E$published", "https://e/$published.mp3", published, 0, null, finished = finished)
        val episodes = listOf(at(1), at(2, finished = true), at(3), at(4))
        assertEquals(listOf(3L), thisAndOlder(episodes, episodes[2], episodes[0].id).map { it.published })
    }

    @Test
    fun aFinishedMarkWithoutALengthIsNotUploaded() {
        val unknown = Episode("f", "g", "E", "https://e/a.mp3", 1, 0, null)
        assertNull(markPlay(unknown, true, 5))
        val known = unknown.copy(durationMs = 600_000)
        assertEquals(Play("f", "https://e/a.mp3", 600, 600, 5), markPlay(known, true, 5))
        assertEquals(Play("f", "https://e/a.mp3", 0, 600, 5), markPlay(known, false, 5))
    }

    @Test
    fun aShowSpeedWinsOverTheGlobalOne() {
        assertEquals(1.5f, Speeds.forShow(1.5f, 1.0f))
        assertEquals(1.25f, Speeds.forShow(null, 1.25f))
        assertEquals(1.0f, Speeds.forShow(3.0f, 1.0f))
    }
}
