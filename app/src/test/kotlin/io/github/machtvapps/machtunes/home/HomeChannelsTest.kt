package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.music.Album
import io.github.machtvapps.machtunes.music.Artist
import io.github.machtvapps.machtunes.music.Auth
import io.github.machtvapps.machtunes.music.MusicServer
import io.github.machtvapps.machtunes.music.Playlist
import io.github.machtvapps.machtunes.music.SavedQueue
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.music.Track
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Station
import io.github.machtvapps.machtunes.ui.TabSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeChannelsTest {
    private val server = "https://m.example.org"
    private val subsonic = Subsonic(MusicServer(server, "ann", "sesame", "", Auth.TOKEN), "c19b2d") { "" }
    private val posters = Posters("io.example.homeart", server)

    private val episode = Episode("https://feeds.example.org/a", "g1", "Episode one", "https://cdn.example.org/1.mp3", 0, 3_600_000, "https://cdn.example.org/1.jpg", positionMs = 600_000)
    private val book = Book("abs:b1", "A Book", "An Author", null, "https://books.example.org/b1.jpg", null, 7_200_000, positionMs = 60_000, playedAt = 300)
    private val station = Station("s-1", "Jazz FM", "https://radio.example.org/jazz", null, false)
    private val track = Track("t-2", "Second", "Band", "Record", 240_000, subsonic.cover("al-7"), "https://m.example.org/stream", false)
    private val queue = SavedQueue(listOf(Track("t-1", "First", null, null, 1000, null, "x", false), track), 1, 90_000, 400)

    private val sources = ChannelSources(
        episodes = listOf(episode to 100),
        books = listOf(book),
        station = station to 200,
        queue = queue,
        favourites = listOf(station),
        shows = listOf(Show("https://feeds.example.org/a", "Show A", null, "https://cdn.example.org/a.jpg")),
        savedBooks = listOf(book),
        albums = listOf(
            Album("al-1", "Older", "Band", subsonic.cover("al-1"), 10, 2001, true, starredAt = 1),
            Album("al-2", "Newer", "Band", subsonic.cover("al-2"), 10, 2002, true, starredAt = 2)
        ),
        playlists = listOf(Playlist("pl-1", "Mix", null, 20)),
        artists = listOf(Artist("ar-1", "Band", null, true, 5))
    )

    @Test
    fun continueListeningMixesKindsByLastPlayedWithProgress() {
        val programs = channelPrograms(HomeChannel.CONTINUE, sources, emptySet(), posters)
        assertEquals(listOf("queue:t-2", "book:abs:b1", "station:s-1", "show:https://feeds.example.org/a"), programs.map { it.link })
        assertEquals(listOf(Card.TRACK, Card.CLIP, Card.STATION, Card.CLIP), programs.map { it.card })
        assertEquals(90_000L to 240_000L, programs[0].position to programs[0].duration)
        assertEquals(600_000L to 3_600_000L, programs[3].position to programs[3].duration)
        assertEquals(0L, programs[2].duration)
    }

    @Test
    fun hiddenTabsEmptyTheirChannelsAndLeaveContinueListening() {
        val hidden = setOf(TabSetting.MUSIC, TabSetting.RADIO)
        assertEquals(listOf("book:abs:b1", "show:https://feeds.example.org/a"), channelPrograms(HomeChannel.CONTINUE, sources, hidden, posters).map { it.link })
        listOf(HomeChannel.STATIONS, HomeChannel.ALBUMS, HomeChannel.PLAYLISTS, HomeChannel.ARTISTS).forEach {
            assertTrue(channelPrograms(it, sources, hidden, posters).isEmpty())
        }
        assertEquals(1, channelPrograms(HomeChannel.PODCASTS, sources, hidden, posters).size)
        assertEquals(1, channelPrograms(HomeChannel.AUDIOBOOKS, sources, hidden, posters).size)
    }

    @Test
    fun libraryChannelsLinkToTheirScreensNewestStarFirst() {
        assertEquals(listOf("album:al-2", "album:al-1"), channelPrograms(HomeChannel.ALBUMS, sources, emptySet(), posters).map { it.link })
        assertEquals(listOf("playlist:pl-1"), channelPrograms(HomeChannel.PLAYLISTS, sources, emptySet(), posters).map { it.link })
        assertEquals(listOf("artist:ar-1"), channelPrograms(HomeChannel.ARTISTS, sources, emptySet(), posters).map { it.link })
        assertEquals(listOf("station:s-1"), channelPrograms(HomeChannel.STATIONS, sources, emptySet(), posters).map { it.link })
    }

    @Test
    fun serverCoversAreProxiedWithoutSignInDetails() {
        val poster = channelPrograms(HomeChannel.ALBUMS, sources, emptySet(), posters)[0].poster
        assertEquals("content://io.example.homeart/cover/al-2", poster)
        val every = HomeChannel.entries.flatMap { channelPrograms(it, sources, emptySet(), posters) }.map { it.poster }
        assertFalse(every.any { "t=" in it || "sesame" in it || "c19b2d" in it || it.startsWith(server) })
    }

    @Test
    fun missingArtFallsBackToInitialsAndOtherArtPassesThrough() {
        assertEquals("content://io.example.homeart/initials?title=Jazz%20FM", posters.of(null, "Jazz FM"))
        assertEquals("content://io.example.homeart/initials?title=Odd", posters.of("$server/rest/getCoverArt.view?size=600", "Odd"))
        assertEquals("https://books.example.org/b1.jpg", posters.of("https://books.example.org/b1.jpg", "A Book"))
        assertEquals("https://elsewhere.example.org/x.png", Posters("a", null).of("https://elsewhere.example.org/x.png", "X"))
    }

    @Test
    fun coverIdsAreReadBackFromCoverAddresses() {
        assertEquals("al-7 b", Subsonic.coverId(subsonic.cover("al-7 b")))
        assertNull(Subsonic.coverId("$server/rest/stream.view?id=t-1"))
    }

    @Test
    fun onlyProgressChangesAreProgressOnly() {
        val before = channelPrograms(HomeChannel.CONTINUE, sources, emptySet(), posters)
        val ticked = before.map { if (it.link == "book:abs:b1") it.copy(position = 70_000) else it }
        assertTrue(progressOnly(before, ticked))
        assertFalse(progressOnly(null, ticked))
        assertFalse(progressOnly(before, ticked.reversed()))
        assertFalse(progressOnly(before, ticked.drop(1)))
        assertFalse(progressOnly(before, ticked.map { it.copy(title = it.title + "!") }))
    }

    @Test
    fun cardLinksSplitAtTheFirstColon() {
        assertEquals("book" to "abs:b1", CardLink.parse("book:abs:b1"))
        assertEquals("show" to "https://feeds.example.org/a", CardLink.parse(CardLink.of(CardLink.SHOW, "https://feeds.example.org/a")))
        assertNull(CardLink.parse(null))
        assertNull(CardLink.parse("nothing"))
    }
}
