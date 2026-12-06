package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Narrow
import io.github.machtvapps.machtunes.radio.Narrows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRulesTest {
    @Test
    fun backFromLibraryCardsLandsOnTheFirstChip() {
        assertEquals(0, backChip(-1))
    }

    @Test
    fun backFromAKindLandsOnItsChip() {
        assertEquals(2, backChip(2))
    }

    @Test
    fun backFromARowGoesToTheChips() {
        assertTrue(backToChips(rowPosition = 2, inChips = false))
    }

    @Test
    fun backFromAShortcutGoesToTheChips() {
        assertTrue(backToChips(rowPosition = 0, inChips = false))
    }

    @Test
    fun backFromTheChipsGoesOn() {
        assertFalse(backToChips(rowPosition = 0, inChips = true))
    }

    @Test
    fun historyLeadsAndDiscoveryFillsTheRest() {
        assertEquals(listOf("a", "x", "y"), blend(listOf("a"), listOf("x", "y", "z"), 3) { it })
    }

    @Test
    fun enoughHistoryLeavesDiscoveryOut() {
        assertEquals(listOf("a", "b"), blend(listOf("a", "b", "c"), listOf("x"), 2) { it })
    }

    @Test
    fun discoveryNeverRepeatsHistory() {
        assertEquals(listOf("a", "x"), blend(listOf("a", "a"), listOf("a", "x"), 2) { it })
    }

    @Test
    fun anEmptyRestIsBuiltAgainNextTime() {
        val cache = RestCache<String, String>()
        assertNull(cache.get("home") { null })
        assertEquals("station", cache.get("home") { "station" })
    }

    @Test
    fun aKeptRestIsNotRebuilt() {
        val cache = RestCache<String, String>()
        cache.get("home") { "first" }
        assertEquals("first", cache.get("home") { "second" })
    }

    @Test
    fun aClearedKindIsRebuilt() {
        val cache = RestCache<String, String>()
        cache.get("music") { "old album" }
        cache.get("home") { "old mix" }
        cache.clear("music", "home")
        assertEquals("new album", cache.get("music") { "new album" })
        assertEquals("new mix", cache.get("home") { "new mix" })
    }

    @Test
    fun anEmptyKindWithNothingSetUpOffersSetup() {
        val note = emptyNote(listOf(Source(set = false, down = false, downRes = 1), Source(set = false, down = false, downRes = 2)), emptyRes = 3, unsetRes = 4)
        assertEquals(listOf(4), note.texts)
        assertTrue(note.offer)
    }

    @Test
    fun anEmptyKindSaysWhichSetUpSourcesAreNotAnswering() {
        val note = emptyNote(listOf(Source(set = true, down = true, downRes = 1), Source(set = true, down = true, downRes = 2)), emptyRes = 3, unsetRes = 4)
        assertEquals(listOf(1, 2), note.texts)
        assertFalse(note.offer)
    }

    @Test
    fun aSourceThatIsNotSetUpIsNeverCalledDown() {
        val note = emptyNote(listOf(Source(set = false, down = true, downRes = 1), Source(set = true, down = true, downRes = 2)), emptyRes = 3, unsetRes = 4)
        assertEquals(listOf(2), note.texts)
    }

    @Test
    fun anEmptyKindWhoseSourcesAnsweredSaysItIsEmpty() {
        val note = emptyNote(listOf(Source(set = true, down = false, downRes = 1), Source(set = false, down = false, downRes = 2)), emptyRes = 3, unsetRes = 4)
        assertEquals(listOf(3), note.texts)
        assertFalse(note.offer)
    }

    @Test
    fun radioPicksPutSavedGenresFirst() {
        val saved = listOf(Narrow(Narrows.GENRE, "techno", "Techno"), Narrow(Narrows.COUNTRY, "DE", "Germany"))
        assertEquals(listOf("techno", "news", "pop", "rock", "classical"), radioGenrePicks(saved, 5).map { it.tag })
        assertEquals("Techno", radioGenrePicks(saved, 5).first().name)
    }

    @Test
    fun radioPicksDoNotRepeatADefault() {
        val saved = listOf(Narrow(Narrows.GENRE, "jazz", "Jazz"))
        assertEquals(listOf("jazz", "news", "pop", "rock", "classical"), radioGenrePicks(saved, 5).map { it.tag })
    }

    @Test
    fun radioPicksWithNothingSavedAreTheDefaults() {
        assertEquals(listOf("news", "pop", "rock", "classical", "jazz"), radioGenrePicks(emptyList(), 5).map { it.tag })
    }

    private fun show(feed: String, vararg categories: String) = Show(feed, feed, null, null, categories.toList())

    @Test
    fun podcastPicksPutYourCategoriesFirst() {
        val subscribed = listOf(show("a", "History"), show("b", "History"), show("c", "Comedy"))
        assertEquals(listOf("History", "Comedy", "News", "Society & Culture", "True Crime"), podcastGenrePicks(subscribed, 5))
    }

    @Test
    fun podcastPicksFallBackToTheDefaults() {
        assertEquals(PODCAST_DEFAULTS, podcastGenrePicks(emptyList(), 5))
        assertEquals(listOf("News", "Comedy", "Society & Culture", "True Crime", "Technology"), PODCAST_DEFAULTS)
    }
}
