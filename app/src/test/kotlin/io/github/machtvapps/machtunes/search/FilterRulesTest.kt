package io.github.machtvapps.machtunes.search

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FilterRulesTest {
    private fun pages(vararg pages: Pair<List<Int>, Boolean>) = Source { page: Int -> pages[page] }

    @Test
    fun stepMovesToTheNextSourceWhenOneEnds() = runBlocking {
        val sources = listOf(pages(listOf(1, 2) to true, listOf(3) to false), pages(listOf(9) to false))
        val (first, afterFirst) = step(sources, Cursor(0, 0))
        assertEquals(listOf(1, 2), first)
        assertEquals(0, afterFirst!!.source)
        assertEquals(1, afterFirst.page)
        val (second, afterSecond) = step(sources, afterFirst)
        assertEquals(listOf(3), second)
        assertEquals(1, afterSecond!!.source)
        assertEquals(0, afterSecond.page)
        val (third, afterThird) = step(sources, afterSecond)
        assertEquals(listOf(9), third)
        assertNull(afterThird)
    }

    @Test
    fun aNewChoiceReplacesTheOld() {
        assertEquals(mapOf("author" to "Dickinson"), choose(mapOf("genre" to "Poetry"), "author", "Dickinson", false))
        assertEquals(emptyMap<String, String>(), choose(mapOf("genre" to "Poetry"), "genre", "", false))
    }

    @Test
    fun radioChoicesCombine() {
        assertEquals(mapOf("country" to "GB", "genre" to "news"), choose(mapOf("country" to "GB"), "genre", "news", true))
    }

    @Test
    fun aFailingSourceEndsQuietly() = runBlocking {
        val failing = lenient(Source<Int> { _ -> throw java.io.IOException("down") })
        val sources = listOf(failing, pages(listOf(7) to false))
        val (items, next) = step(sources, Cursor(0, 0))
        assertEquals(emptyList<Int>(), items)
        assertEquals(1, next!!.source)
        assertEquals(listOf(7), step(sources, next).first)
    }

    @Test
    fun stickyChoicesSurviveAnotherPick() {
        assertEquals(
            mapOf("type" to "shows", "language" to "en"),
            choose(mapOf("type" to "shows", "category" to "News"), "language", "en", false, setOf("type"))
        )
    }
}
