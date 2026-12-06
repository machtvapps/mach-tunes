package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadeTest {
    private val crust = 0xFF0C0C0D.toInt()

    private fun alphaAt(pixels: IntArray, width: Int, x: Int, y: Int) = pixels[y * width + x] ushr 24

    @Test
    fun shadeIsTheSameEveryTime() {
        assertArrayEquals(shadePixels(320, 90, crust, .92f, .40f, true), shadePixels(320, 90, crust, .92f, .40f, true))
    }

    @Test
    fun shadeRunsFromNearToFar() {
        val width = 960
        val height = 64
        val pixels = shadePixels(width, height, crust, .92f, .40f, true)
        val first = (0 until height).map { alphaAt(pixels, width, 0, it) }.average()
        val last = (0 until height).map { alphaAt(pixels, width, width - 1, it) }.average()
        assertEquals(.92 * 255, first, 2.0)
        assertEquals(.40 * 255, last, 2.0)
    }

    @Test
    fun shadeKeepsItsColour() {
        val pixels = shadePixels(16, 16, crust, .92f, .40f, false)
        assertTrue(pixels.all { it and 0xFFFFFF == crust and 0xFFFFFF })
    }

    @Test
    fun ditherBreaksUpBands() {
        val width = 960
        val pixels = shadePixels(width, 1, crust, .92f, .40f, true)
        var runs = 1
        for (x in 1 until width) if (alphaAt(pixels, width, x, 0) != alphaAt(pixels, width, x - 1, 0)) runs++
        val mean = width.toDouble() / runs
        assertTrue("mean run $mean", mean < 3.0)
    }
}
