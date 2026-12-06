package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.ui.CardListener
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutedCardsTest {
    private class Log(val name: String, val heard: MutableList<String>) : CardListener {
        override fun onCardClicked(entry: Entry) {
            heard.add("$name click ${entry.id}")
        }

        override fun onCardMenu(entry: Entry) {
            heard.add("$name menu ${entry.id}")
        }
    }

    @Test
    fun eachCardReachesItsOwnKind() {
        val heard = ArrayList<String>()
        val station = Entry("lbc", "LBC", null)
        val book = Entry("odyssey", "Odyssey", null)
        val routed = RoutedCards(mapOf(station.id to Log("stations", heard), book.id to Log("books", heard)))
        routed.onCardClicked(book)
        routed.onCardMenu(station)
        assertEquals(listOf("books click odyssey", "stations menu lbc"), heard)
    }

    @Test
    fun anUnknownCardDoesNothing() {
        val heard = ArrayList<String>()
        RoutedCards(mapOf("lbc" to Log("stations", heard))).onCardClicked(Entry("x", "X", null))
        assertEquals(emptyList<String>(), heard)
    }
}
