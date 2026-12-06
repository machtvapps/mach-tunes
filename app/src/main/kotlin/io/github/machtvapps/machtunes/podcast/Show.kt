package io.github.machtvapps.machtunes.podcast

data class Show(
    val feed: String,
    val title: String,
    val author: String?,
    val art: String?,
    val categories: List<String> = emptyList(),
    val description: String? = null,
    val serial: Boolean = false,
    val language: String? = null
)

data class Episode(
    val feed: String,
    val guid: String,
    val title: String,
    val audio: String,
    val published: Long,
    val durationMs: Long,
    val art: String?,
    val positionMs: Long = 0,
    val finished: Boolean = false,
    val showTitle: String? = null,
    val description: String? = null,
    val notes: String? = null,
    val chaptersUrl: String? = null,
    val transcriptUrl: String? = null,
    val transcriptType: String? = null
) {

    val id: String get() = "episode:$feed|$guid"

    val fraction: Float
        get() = if (finished || durationMs <= 0 || positionMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

fun showOrder(episodes: List<Episode>, serial: Boolean): List<Episode> =
    if (serial) episodes.sortedBy { it.published } else episodes.sortedByDescending { it.published }

fun thisAndOlder(episodes: List<Episode>, chosen: Episode, playing: String?): List<Episode> =
    episodes.filter { !it.finished && it.published <= chosen.published && it.id != playing }

fun markPlay(episode: Episode, finished: Boolean, atMs: Long): Play? {
    val total = episode.durationMs / 1000
    if (finished && total <= 0) return null
    return Play(episode.feed, episode.audio, if (finished) total else 0, total, atMs)
}

object Progress {
    const val FINISHED_WITHIN_MS = 30_000L

    fun finished(positionMs: Long, durationMs: Long): Boolean = durationMs > 0 && positionMs >= durationMs - FINISHED_WITHIN_MS

    fun resumeAt(positionMs: Long, finished: Boolean): Long = if (finished) 0 else positionMs
}

object Speeds {
    val all = listOf(1.0f, 1.25f, 1.5f, 2.0f)

    fun label(speed: Float): String = (if (speed == speed.toInt().toFloat()) speed.toInt().toString() + ".0" else speed.toString()) + "×"

    fun valid(stored: Float): Float = if (stored in all) stored else 1.0f

    fun forShow(showSpeed: Float?, global: Float): Float = showSpeed?.takeIf { it in all } ?: global
}
