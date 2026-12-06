package io.github.machtvapps.machtunes.ui

import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.music.Track
import io.github.machtvapps.machtunes.playback.Item
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.radio.Station
import org.junit.Assert.assertEquals
import org.junit.Test

class ShellBarTest {
    private fun lines(item: Item, playingFrom: String? = null) = playCardLines(item, "Station", "Playing from", playingFrom)

    @Test
    fun episodeShowsItsShow() {
        val episode = Episode("feed", "guid", "Ep 1", "https://example.org/a.mp3", 0, 0, null, showTitle = "Show")
        assertEquals("Ep 1" to "Show", lines(Item(episode)))
    }

    @Test
    fun trackShowsItsArtist() {
        val track = Track("t", "Intro", "Sigur Rós", "Ágætis byrjun", 0, null, "https://example.org/t", false)
        assertEquals("Intro" to "Sigur Rós", lines(Item(track)))
    }

    @Test
    fun bookShowsItsAuthor() {
        val book = Book("b", "Odyssey", "Homer", null, null, "English", 0)
        assertEquals("Odyssey" to "Homer", lines(Item(book, 0)))
    }

    @Test
    fun stationShowsTheStationLabel() {
        val station = Station("s", "LBC", "https://example.org/s", null, false)
        assertEquals("LBC" to "Station", lines(Item(station)))
    }

    @Test
    fun playingFromReplacesTheLines() {
        val station = Station("s", "LBC", "https://example.org/s", null, false)
        assertEquals("Playing from" to "Ágætis byrjun", lines(Item(station), "Ágætis byrjun"))
    }
}
