package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    private fun flat(rgb: Int) = IntArray(16) { black or rgb }

    private fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun blackArtNeedsNoScrim() {
        assertEquals(0, scrimAlpha(flat(0x000000), 4.5f))
    }

    @Test
    fun whiteArtUnderSmallTextDeepensToFourAndAHalf() {
        val a = scrimAlpha(flat(0xFFFFFF), 4.5f)
        assertTrue("alpha $a", contrastRatio(white, over(argb(a, 0, 0, 0), white)) >= 4.5f)
        assertTrue("alpha ${a - 1} also passes", contrastRatio(white, over(argb(a - 1, 0, 0, 0), white)) < 4.5f)
    }

    @Test
    fun contrastOfWhiteOnBlackIsTwentyOne() {
        assertEquals(21f, contrastRatio(white, black), 0.01f)
    }
}
