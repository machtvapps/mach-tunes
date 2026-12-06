package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSettingTest {
    @Test
    fun darkWhenNothingIsStored() {
        assertTrue(ThemeSetting.isDark(null))
    }

    @Test
    fun darkWhenTheStoredTextIsNotATheme() {
        assertTrue(ThemeSetting.isDark(""))
        assertTrue(ThemeSetting.isDark("sepia"))
    }

    @Test
    fun storedTextRoundTrips() {
        assertEquals("dark", ThemeSetting.text(true))
        assertEquals("light", ThemeSetting.text(false))
        assertTrue(ThemeSetting.isDark(ThemeSetting.text(true)))
        assertFalse(ThemeSetting.isDark(ThemeSetting.text(false)))
    }
}
