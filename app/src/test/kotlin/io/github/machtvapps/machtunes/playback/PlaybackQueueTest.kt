package io.github.machtvapps.machtunes.playback

import io.github.machtvapps.machtunes.radio.Station
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackQueueTest {
    private fun station(id: String) = Station(id, "Station $id", "https://example.org/$id", null, false)

    @Test
    fun aFavouritePlaysWithinTheFavourites() {
        val favourites = listOf(station("a"), station("b"), station("c"))
        assertEquals(listOf("a", "b", "c"), Playback.queueFor(station("b"), favourites).map { it.uuid })
    }

    @Test
    fun anotherStationPlaysAheadOfTheFavourites() {
        val favourites = listOf(station("a"), station("b"))
        assertEquals(listOf("x", "a", "b"), Playback.queueFor(station("x"), favourites).map { it.uuid })
    }

    @Test
    fun withNoFavouritesTheStationPlaysAlone() {
        assertEquals(listOf("x"), Playback.queueFor(station("x"), emptyList()).map { it.uuid })
    }
}
