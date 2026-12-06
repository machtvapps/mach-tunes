package io.github.machtvapps.machtunes.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutsTest {
    private val key: (String) -> String = { it }

    @Test
    fun newestFirstAcrossKinds() {
        val timed = listOf(Timed("a", 3), Timed("b", 9), Timed("c", 5))
        assertEquals(listOf("b", "c", "a", "d"), latest(timed, listOf("d"), key, 8))
    }

    @Test
    fun untimedNeverOutranksTimed() {
        val timed = listOf(Timed("a", 1))
        assertEquals(listOf("a", "x", "y"), latest(timed, listOf("x", "y"), key, 8))
    }

    @Test
    fun duplicatesKeepTheirNewest() {
        val timed = listOf(Timed("a", 3), Timed("b", 5), Timed("a", 7))
        assertEquals(listOf("a", "b"), latest(timed, emptyList(), key, 8))
    }

    @Test
    fun capsAtTheLimit() {
        val timed = (1..12).map { Timed("i$it", it.toLong()) }
        assertEquals(8, latest(timed, emptyList(), key, 8).size)
    }

    @Test
    fun fillDeDupesAcrossLists() {
        assertEquals(listOf("a", "b", "c"), fill(listOf("a", "b"), listOf("b", "c"), key, 8))
    }

    @Test
    fun libraryMixesEverySavedKindNewestFirst() {
        val timed = listOf(Timed("station", 5), Timed("book", 9), Timed("album", 7), Timed("playlist", 2))
        assertEquals(listOf("book", "album", "station", "playlist"), latest(timed, emptyList(), key, Int.MAX_VALUE))
    }

    @Test
    fun emptyInputsGiveNoShortcuts() {
        assertTrue(latest(emptyList<Timed<String>>(), emptyList(), key, 8).isEmpty())
        assertTrue(fill(emptyList<String>(), emptyList(), key, 8).isEmpty())
    }

    @Test
    fun unshownDropsWhatTheGridHoldsAndKeepsOrder() {
        assertEquals(listOf("a", "c"), unshown(listOf("a", "b", "c", "d"), setOf("b", "d"), key))
        assertEquals(listOf("a"), unshown(listOf("a"), emptySet(), key))
    }
}
