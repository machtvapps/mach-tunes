package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillboardTest {
    @Test
    fun leftFromTheFirstWrapsToTheLast() {
        assertEquals(4, stepSlide(0, 5, -1))
    }

    @Test
    fun rightFromTheLastWrapsToTheFirst() {
        assertEquals(0, stepSlide(4, 5, 1))
    }

    @Test
    fun aSingleSlideStaysPut() {
        assertEquals(0, stepSlide(0, 1, 1))
    }

    @Test
    fun aFlatImageStaysFlat() {
        val grey = 0xFF505050.toInt()
        assertEquals(List(12) { grey }, boxBlur(IntArray(12) { grey }, 4, 3, 2).toList())
    }

    @Test
    fun aBrightPixelSpreadsIntoItsNeighbours() {
        val black = 0xFF000000.toInt()
        val pixels = IntArray(25) { black }.also { it[12] = 0xFFFFFFFF.toInt() }
        val blurred = boxBlur(pixels, 5, 5, 1)
        assertTrue(blurred[12] and 0xFF in 1..254)
        assertTrue(blurred[0] and 0xFF > 0)
        assertEquals(blurred[6], blurred[18])
    }
}
