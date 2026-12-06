package io.github.machtvapps.machtunes.playback

sealed class SleepTimer {
    data class Minutes(val atElapsedMs: Long) : SleepTimer()
    object EndOfItem : SleepTimer()
    data class EndOfChapter(val bookId: String, val endMs: Long) : SleepTimer()
}

enum class SleepCheck { WAIT, PAUSE, CANCEL }

fun check(timer: SleepTimer, nowElapsedMs: Long, bookId: String?, bookPositionMs: Long): SleepCheck = when (timer) {
    is SleepTimer.Minutes -> if (nowElapsedMs >= timer.atElapsedMs) SleepCheck.PAUSE else SleepCheck.WAIT
    is SleepTimer.EndOfChapter -> when {
        bookId != timer.bookId -> SleepCheck.CANCEL
        bookPositionMs >= timer.endMs -> SleepCheck.PAUSE
        else -> SleepCheck.WAIT
    }
    SleepTimer.EndOfItem -> SleepCheck.WAIT
}

object Sleep {
    var timer: SleepTimer? = null
        set(value) {
            field = value
            onChange?.invoke()
        }
    var onChange: (() -> Unit)? = null
}
