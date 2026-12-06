package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialsTest {
    private fun channels(pixel: Int) = intArrayOf((pixel shr 16) and 0xFF, (pixel shr 8) and 0xFF, pixel and 0xFF)

    private val surfaces = mapOf(
        false to materialPixels(1920, 1080, false).distinct(),
        true to materialPixels(1920, 1080, true).distinct()
    )

    private fun worst(day: Boolean, ink: Int, fill: Int? = null): Float = surfaces.getValue(day).minOf { pixel ->
        val ground = fill?.let { over(it, pixel) } ?: pixel
        contrastRatio(over(ink, ground), ground)
    }

    @Test
    fun blackMirrorPeaksNearLevelTwentyFour() {
        val brightest = materialPixels(1920, 1080, false).maxOf { channels(it).max() }
        assertTrue("brightest $brightest", brightest in 22..26)
    }

    @Test
    fun blackMirrorIsDarkerAtTheCornerThanUnderItsOverheadLight() {
        val pixels = materialPixels(1920, 1080, false)
        val corner = channels(pixels[0]).sum()
        val overhead = channels(pixels[20 * 1920 + 806]).sum()
        assertTrue("corner $corner, overhead $overhead", corner < overhead)
    }

    @Test
    fun whiteFrostStaysLight() {
        val darkest = materialPixels(1920, 1080, true).minOf { channels(it).min() }
        assertTrue("darkest $darkest", darkest >= 120)
    }

    @Test
    fun materialIsTheSameEveryTime() {
        assertArrayEquals(materialPixels(640, 360, true), materialPixels(640, 360, true))
    }

    @Test
    fun menuInkMeetsSmallTextOnTheMaterialAndOnRows() {
        val failures = mutableListOf<String>()
        for (menu in listOf(NIGHT_MENU, DAY_MENU)) {
            for ((name, ink) in listOf("ink" to menu.ink, "secondary" to menu.secondary)) {
                for (fill in listOf(null, menu.rowTop)) {
                    val got = worst(menu.day, ink, fill)
                    if (got < 4.5f) failures += "${if (menu.day) "day" else "night"} $name${if (fill != null) " on a row" else ""}: $got"
                }
            }
        }
        assertTrue(failures.joinToString("; "), failures.isEmpty())
    }

    @Test
    fun menuChevronsMeetLargeText() {
        val failures = mutableListOf<String>()
        for (menu in listOf(NIGHT_MENU, DAY_MENU)) {
            for (fill in listOf(null, menu.rowTop)) {
                val got = worst(menu.day, menu.chevron, fill)
                if (got < 3f) failures += "${if (menu.day) "day" else "night"} chevron${if (fill != null) " on a row" else ""}: $got"
            }
        }
        assertTrue(failures.joinToString("; "), failures.isEmpty())
    }
}
