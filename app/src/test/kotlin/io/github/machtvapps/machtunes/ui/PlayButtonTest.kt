package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertSame
import org.junit.Test

class PlayButtonTest {
    @Test
    fun playingShowsPause() {
        assertSame(Icons.pause, playIcon(true))
    }

    @Test
    fun stoppedShowsPlay() {
        assertSame(Icons.play, playIcon(false))
    }
}
