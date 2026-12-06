package io.github.machtvapps.machtunes.ui

object TimeText {
    fun clock(ms: Long): String {
        val total = (ms.coerceAtLeast(0) / 1000)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
    }

    fun minutes(ms: Long): Long = ((ms.coerceAtLeast(0) + 59_999) / 60_000).coerceAtLeast(1)
}
