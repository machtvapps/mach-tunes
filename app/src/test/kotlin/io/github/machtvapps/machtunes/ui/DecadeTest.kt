package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecadeTest {
    private val decades = (1900..2020 step 10).toList()

    @Test
    fun everyDecadeIsDrawnOpaqueAtTheAskedSize() {
        for (start in decades) {
            val pixels = decadePixels(start, 64)
            assertEquals(64 * 64, pixels.size)
            assertTrue("$start", pixels.all { it ushr 24 == 0xFF })
        }
    }

    @Test
    fun theDecadeTextReadsAtThreeToOneOverEveryPixel() {
        for (start in decades) {
            val ink = decadeInk(start)
            val worst = decadePixels(start, 64).minOf { contrastRatio(ink, it) }
            assertTrue("$start: $worst", worst >= 3f)
        }
    }

    @Test
    fun everyDecadeLooksDifferent() {
        assertEquals(decades.size, decades.map { decadePixels(it, 32).toList() }.toSet().size)
    }

    @Test
    fun aDecadeOutsideTheDesignedRangeUsesTheNearestDesign() {
        assertEquals(decadePixels(1900, 32).toList(), decadePixels(1880, 32).toList())
        assertEquals(decadePixels(2020, 32).toList(), decadePixels(2030, 32).toList())
    }

    @Test
    fun labelsUseTwoDigitsOnlyWhereTheyCannotBeMistaken() {
        assertEquals("60s", decadeLabel(1960))
        assertEquals("30s", decadeLabel(1930))
        assertEquals("1920s", decadeLabel(1920))
        assertEquals("1900s", decadeLabel(1900))
        assertEquals("2000s", decadeLabel(2000))
        assertEquals("2020s", decadeLabel(2020))
    }
}
