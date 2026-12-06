package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DestinationTest {
    @Test
    fun knownValuesParse() {
        assertEquals(Shell.HOME, Shell.parse("home"))
        assertEquals(Shell.LIBRARY, Shell.parse("library"))
        assertEquals(Shell.SETTINGS, Shell.parse("settings"))
    }

    @Test
    fun unknownOrMissingIsNull() {
        assertNull(Shell.parse(null))
        assertNull(Shell.parse("radio"))
    }
}
