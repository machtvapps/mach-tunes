package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.music.Album
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Station
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FactsTest {
    private val words = Words(
        translated = { "tr. $it" },
        hours = { h, m -> if (m == 0L) "$h h" else "$h h $m min" },
        minutes = { "$it min" },
        left = { "$it left" },
        tracks = { if (it == 1) "1 track" else "$it tracks" },
        kbps = { "$it kbps" }
    )

    private val odyssey = Book(
        "librivox:65", "Odyssey", "Homer", null, null, "English", 40_705_000,
        genres = listOf("Action & Adventure Fiction", "Classics (Greek & Latin Antiquity)"), translator = "Samuel Butler"
    )

    private fun at(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance().apply { clear(); set(year, month, day, 12, 0) }.timeInMillis

    @Test
    fun paragraphsBecomeOneLineOfText() {
        assertEquals("Sing, O Muse of the man", plainText("<p>Sing, O Muse&nbsp;of</p><p>the man</p>"))
    }

    @Test
    fun entitiesAreDecoded() {
        assertEquals("Tom & Jerry's \"tale\" <1> é", plainText("Tom &amp; Jerry&#39;s &quot;tale&quot; &lt;1&gt; &#233;"))
    }

    @Test
    fun onlyWhitespaceIsNoText() {
        assertNull(plainText("  <br/> "))
        assertNull(plainText(null))
    }

    @Test
    fun aBookShowsAuthorTranslatorLengthChapterAndGenre() {
        assertEquals("Homer · tr. Samuel Butler · 11 h 18 min · Book 24 · Action & Adventure Fiction", bookFacts(odyssey, "Book 24", words))
    }

    @Test
    fun emptyPartsAreDropped() {
        assertEquals("Homer · 11 h 18 min", bookFacts(odyssey.copy(translator = null, genres = emptyList()), null, words))
    }

    @Test
    fun aStationShowsItsTagsCountryAndStream() {
        val bbc = Station("s", "BBC World Service", "https://example.org/s", null, false, "Current affairs · News", "United Kingdom", "AAC+", 101)
        assertEquals("Current affairs · News · United Kingdom · AAC+ 101 kbps", stationFacts(bbc, words))
        assertEquals("Current affairs · News · United Kingdom · AAC+", stationFacts(bbc.copy(bitrate = 0), words))
    }

    @Test
    fun anAlbumShowsArtistYearGenreTracksAndLength() {
        val album = Album("a", "Ágætis byrjun", "Sigur Rós", null, 10, 1999, false, genre = "Post-rock", durationS = 4300)
        assertEquals("Sigur Rós · 1999 · Post-rock · 10 tracks · 1 h 11 min", albumFacts(album, words))
    }

    @Test
    fun anEpisodeShowsItsShowDateAndLength() {
        val episode = Episode("f", "g", "Ep", "https://example.org/a.mp3", at(2026, Calendar.MARCH, 4), 3_600_000, null, showTitle = "Show")
        assertEquals("Show · 4 Mar · 1 h", episodeFacts(episode, at(2026, Calendar.DECEMBER, 3), words))
        assertEquals("Show · 4 Mar 2026 · 1 h", episodeFacts(episode, at(2027, Calendar.JANUARY, 2), words))
    }

    @Test
    fun aStartedEpisodeShowsWhatIsLeft() {
        val episode = Episode("f", "g", "Ep", "https://example.org/a.mp3", at(2026, Calendar.MARCH, 4), 3_600_000, null, 3_000_000, showTitle = "Show")
        assertEquals("Show · 4 Mar · 10 min left", episodeFacts(episode, at(2026, Calendar.DECEMBER, 3), words))
    }

    @Test
    fun aLongRemainderIsInHours() {
        val episode = Episode("f", "g", "Ep", "https://example.org/a.mp3", at(2026, Calendar.MARCH, 4), 25_000_000, null, 2_000_000, showTitle = "Show")
        assertEquals("Show · 4 Mar · 6 h 23 min left", episodeFacts(episode, at(2026, Calendar.DECEMBER, 3), words))
    }

    @Test
    fun aShowShowsItsAuthorAndTwoCategories() {

        assertEquals("Dan Carlin · History · Society", showFacts(Show("f", "T", "Dan Carlin", null, listOf("History", "Society", "Culture"))))
    }

    @Test
    fun lengthsAreWholeMinutes() {
        assertEquals("1 min", length(59_000, words))
        assertNull(length(0, words))
    }

    @Test
    fun factsAreJoinedWithoutEmptyParts() {
        assertEquals("1999 · 10 tracks", factLine("1999", null, " ", "10 tracks"))
    }

    @Test
    fun typographicEntitiesAreDecoded() {
        assertEquals("It’s ‘a’ “b” — c – d …", plainText("It&rsquo;s &lsquo;a&rsquo; &ldquo;b&rdquo; &mdash; c &ndash; d &hellip;"))
    }

    @Test
    fun anImpossibleCodePointStaysAsWritten() {
        assertEquals("x &#1114112; y", plainText("x &#1114112; y"))
    }

    @Test
    fun notesKeepParagraphs() {
        assertEquals("One & two\n\nThree\n\nFour", notesText("<p>One &amp; two</p><p>Three<br>Four</p>"))
    }
}
