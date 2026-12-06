package io.github.machtvapps.machtunes.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTest {
    @Test
    fun aMinutesTimerPausesAtItsTime() {
        assertEquals(SleepCheck.WAIT, check(SleepTimer.Minutes(1_000), 999, null, 0))
        assertEquals(SleepCheck.PAUSE, check(SleepTimer.Minutes(1_000), 1_000, null, 0))
    }

    @Test
    fun aChapterTimerPausesAtTheChapterEnd() {
        val timer = SleepTimer.EndOfChapter("b", 5_000)
        assertEquals(SleepCheck.WAIT, check(timer, 0, "b", 4_999))
        assertEquals(SleepCheck.PAUSE, check(timer, 0, "b", 5_000))
    }

    @Test
    fun aChapterTimerIsCancelledByAnotherBook() {
        val timer = SleepTimer.EndOfChapter("b", 5_000)
        assertEquals(SleepCheck.CANCEL, check(timer, 0, "c", 0))
        assertEquals(SleepCheck.CANCEL, check(timer, 0, null, 0))
    }

    @Test
    fun anEndOfItemTimerLeavesItToThePlayer() {
        assertEquals(SleepCheck.WAIT, check(SleepTimer.EndOfItem, Long.MAX_VALUE, null, 0))
    }
}
