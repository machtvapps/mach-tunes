package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TabSettingTest {
    @Test
    fun kindsRunMusicRadioPodcastsAudiobooks() {
        assertEquals(listOf("music", "radio", "podcasts", "books"), TabSetting.shown(emptySet()))
    }

    @Test
    fun hiddenKindsAreLeftOutAndTheRestKeepTheirOrder() {
        assertEquals(listOf("music", "podcasts"), TabSetting.shown(setOf("radio", "books")))
        assertEquals(emptyList<String>(), TabSetting.shown(TabSetting.ORDER.toSet()))
    }
}
