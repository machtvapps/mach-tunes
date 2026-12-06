package io.github.machtvapps.machtunes.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Test

class SwapTest {
    @Test
    fun oneSwapAtATime() {
        assertEquals(Swap.NOTES, toggle(Swap.NONE, Swap.NOTES))
        assertEquals(Swap.NONE, toggle(Swap.NOTES, Swap.NOTES))
        assertEquals(Swap.NOTES, toggle(Swap.LYRICS, Swap.NOTES))
    }
}
