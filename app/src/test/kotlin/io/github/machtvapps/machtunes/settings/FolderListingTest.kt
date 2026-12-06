package io.github.machtvapps.machtunes.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderListingTest {
    @Test
    fun foldersComeFirstAndOnlySubscriptionFilesAreListed() {
        val listing = FolderListing.of(
            listOf(
                "notes.txt" to false,
                "podcasts.OPML" to false,
                "Download" to true,
                "backup.xml" to false,
                "android" to true,
                "song.mp3" to false
            )
        )
        assertEquals(listOf("android", "Download"), listing.folders)
        assertEquals(listOf("backup.xml", "podcasts.OPML"), listing.files)
    }

    @Test
    fun hiddenFoldersAndFilesAreLeftOut() {
        val listing = FolderListing.of(listOf(".thumbnails" to true, ".hidden.opml" to false, "Music" to true))
        assertEquals(listOf("Music"), listing.folders)
        assertEquals(emptyList<String>(), listing.files)
    }

    @Test
    fun anEmptyFolderListsNothing() {
        val listing = FolderListing.of(emptyList())
        assertTrue(listing.folders.isEmpty())
        assertTrue(listing.files.isEmpty())
    }

    @Test
    fun subscriptionFilesAreKnownByTheirEnding() {
        assertTrue(FolderListing.isSubscriptions("feeds.opml"))
        assertTrue(FolderListing.isSubscriptions("Feeds.XML"))
        assertFalse(FolderListing.isSubscriptions("feeds.opml.bak"))
        assertFalse(FolderListing.isSubscriptions("opml"))
    }
}
