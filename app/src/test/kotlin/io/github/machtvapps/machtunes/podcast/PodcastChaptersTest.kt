package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.books.Chapter
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastChaptersTest {
    @Test
    fun readsChaptersInSecondsAndHidesSilentOnes() {
        val chapters = PodcastChapters.parse(
            """{"version":"1.2.0","chapters":[{"startTime":0,"title":"Intro"},{"startTime":61.5,"title":"Ad","toc":false},{"startTime":90,"title":"Main"}]}"""
        )
        assertEquals(listOf(Chapter("Intro", 0), Chapter("Main", 90_000)), chapters)
    }

    @Test
    fun aChapterWithoutATitleStillCounts() {
        assertEquals(listOf(Chapter("", 12_500)), PodcastChapters.parse("""{"version":"1.2.0","chapters":[{"startTime":12.5}]}"""))
    }

    @Test
    fun chaptersAreSortedByStart() {
        val chapters = PodcastChapters.parse("""{"chapters":[{"startTime":30,"title":"B"},{"startTime":0,"title":"A"}]}""")
        assertEquals(listOf("A", "B"), chapters.map { it.title })
    }

    @Test
    fun theCurrentChapterIsTheLastStarted() {
        val chapters = listOf(Chapter("A", 0), Chapter("B", 10_000))
        assertEquals(0, PodcastChapters.at(chapters, 9_999))
        assertEquals(1, PodcastChapters.at(chapters, 10_000))
    }

    @Test(expected = IOException::class)
    fun malformedChaptersThrow() {
        PodcastChapters.parse("{")
    }
}
