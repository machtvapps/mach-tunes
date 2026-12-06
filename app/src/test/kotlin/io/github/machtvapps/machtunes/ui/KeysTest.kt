package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeysTest {
    @Test
    fun aReleaseWithoutItsPressDoesNothing() {
        assertFalse(PressOrHold().up(false))
    }

    @Test
    fun aShortPressPresses() {
        val keys = PressOrHold()
        assertFalse(keys.down(0, false))
        assertTrue(keys.up(false))
    }

    @Test
    fun aHeldPressHoldsOnceAndDoesNotPress() {
        val keys = PressOrHold()
        keys.down(0, false)
        assertTrue(keys.down(1, true))
        assertFalse(keys.down(2, true))
        assertFalse(keys.up(false))
    }

    @Test
    fun aCancelledReleaseDoesNotPress() {
        val keys = PressOrHold()
        keys.down(0, false)
        assertFalse(keys.up(true))
    }
}
