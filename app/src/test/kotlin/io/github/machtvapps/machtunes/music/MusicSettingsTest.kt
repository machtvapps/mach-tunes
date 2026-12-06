package io.github.machtvapps.machtunes.music

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicSettingsTest {
    @Test
    fun qualitiesRunOriginalThenFallingBitrates() {
        assertEquals(listOf(0, 320, 192, 128), MusicSettings.QUALITIES)
    }
}
