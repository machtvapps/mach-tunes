package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChipsTest {
    @Test
    fun focusEntersTheStripOnTheLitChip() {
        assertEquals(1, entryChip(listOf(false, true, false)))
        assertEquals(0, entryChip(listOf(false, false)))
    }
}
