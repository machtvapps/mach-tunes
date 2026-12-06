package io.github.machtvapps.machtunes.ui

import com.bumptech.glide.request.target.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class SvgDecoderTest {
    @Test
    fun aPictureIsSizedToFitTheSpaceAskedForInItsOwnShape() {
        assertEquals(128 to 128, SvgDecoder.size(1f, 128, 128))
        assertEquals(128 to 64, SvgDecoder.size(2f, 128, 128))
        assertEquals(64 to 128, SvgDecoder.size(.5f, 128, 128))
        assertEquals(200 to 100, SvgDecoder.size(-1f, 200, 100))
        assertEquals(512 to 256, SvgDecoder.size(2f, Target.SIZE_ORIGINAL, Target.SIZE_ORIGINAL))
    }
}
