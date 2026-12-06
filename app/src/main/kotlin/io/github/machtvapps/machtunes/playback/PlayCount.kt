package io.github.machtvapps.machtunes.playback

fun scrobbleDue(heardMs: Long, durationMs: Long): Boolean = durationMs > 30_000 && heardMs >= minOf(durationMs / 2, 240_000)

class PlayCount {
    private var id: String? = null
    private var durationMs = 0L
    private var startedAt = 0L
    private var heardMs = 0L
    private var begun = false

    fun enter(id: String, durationMs: Long) {
        this.id = id
        this.durationMs = durationMs
        heardMs = 0
        begun = false
    }

    fun begin(at: Long): String? {
        val entered = id ?: return null
        if (begun) return null
        begun = true
        startedAt = at
        return entered
    }

    fun heard(ms: Long) {
        if (begun) heardMs += ms
    }

    fun take(): Pair<String, Long>? {
        val counted = id ?: return null
        if (!begun || !scrobbleDue(heardMs, durationMs)) return null
        id = null
        return counted to startedAt
    }
}
