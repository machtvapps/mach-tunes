package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortcutGridTest {
    @Test
    fun focusFollowsTheShortcutToItsNewPlace() {
        assertEquals(0, shortcutAfter(listOf("bbc", "chill", "lbc"), "bbc", 1))
    }

    @Test
    fun aShortcutThatLeftKeepsFocusOnTheSamePlace() {
        assertEquals(1, shortcutAfter(listOf("a", "b", "c"), "gone", 1))
        assertEquals(1, shortcutAfter(listOf("a", "b"), "gone", 3))
        assertEquals(-1, shortcutAfter(emptyList(), "gone", 0))
    }
}
