package io.github.machtvapps.machtunes.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test
    fun theReleaseGivesItsVersionAndTheNamedFile() {
        val release = Updates.parse(
            """{"tag_name":"0.2.0","body":"notes","assets":[
                {"name":"other.apk","browser_download_url":"https://example.org/other.apk"},
                {"name":"mach-tunes-universal-release.apk","browser_download_url":"https://example.org/mach-tunes-universal-release.apk"}]}"""
        )
        assertEquals("0.2.0", release.version)
        assertEquals("https://example.org/mach-tunes-universal-release.apk", release.apk)
    }

    @Test
    fun theReleaseGivesItsNotesTrimmed() {
        assertEquals("Faster search", Updates.parse("""{"tag_name":"0.2.0","body":"  Faster search\n"}""").notes)
        assertEquals("", Updates.parse("""{"tag_name":"0.2.0"}""").notes)
    }

    @Test
    fun aReleaseWithoutTheFileHasNothingToInstall() {
        assertNull(Updates.parse("""{"tag_name":"0.2.0","assets":[]}""").apk)
        assertNull(Updates.parse("""{"tag_name":"0.2.0"}""").apk)
    }

    @Test
    fun versionsAreComparedNumberByNumber() {
        assertTrue(Updates.isNewer("0.2.0", "0.1.0"))
        assertTrue(Updates.isNewer("0.10.0", "0.9.9"))
        assertTrue(Updates.isNewer("v1.0", "0.9.9"))
        assertTrue(Updates.isNewer("0.1.0.1", "0.1.0"))
        assertFalse(Updates.isNewer("0.1.0", "0.1.0"))
        assertFalse(Updates.isNewer("0.1", "0.1.0"))
        assertFalse(Updates.isNewer("0.0.9", "0.1.0"))
    }
}
