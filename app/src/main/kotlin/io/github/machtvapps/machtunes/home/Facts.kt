package io.github.machtvapps.machtunes.home

import android.content.Context
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Book

import io.github.machtvapps.machtunes.music.Album
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Station

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val TAG = Regex("<[^>]*>")
private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
private val SPACE = Regex("\\s+")
private val NAMED = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "rsquo" to "\u2019", "lsquo" to "\u2018", "rdquo" to "\u201D", "ldquo" to "\u201C",
    "mdash" to "\u2014", "ndash" to "\u2013", "hellip" to "\u2026"
)

private fun codePoint(value: Int?): String? = value?.takeIf { Character.isValidCodePoint(it) }?.let { String(Character.toChars(it)) }

fun plainText(html: String?): String? {
    if (html == null) return null
    val stripped = html.replace(TAG, " ").replace(ENTITY) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x") -> codePoint(name.drop(2).toIntOrNull(16))
            name.startsWith("#") -> codePoint(name.drop(1).toIntOrNull())

            else -> NAMED[name]
        } ?: match.value
    }
    return stripped.replace(Char(0xA0), ' ').replace(SPACE, " ").trim().ifEmpty { null }
}

private val BREAK = Regex("(?i)<\\s*(br|/?p|/?li)\\b[^>]*>|\n\\s*\n")

fun notesText(html: String?): String? {
    if (html == null) return null
    return html.split(BREAK).mapNotNull { plainText(it) }.joinToString("\n\n").ifEmpty { null }
}

class Words(
    val translated: (String) -> String,
    val hours: (Long, Long) -> String,
    val minutes: (Long) -> String,
    val left: (String) -> String,
    val tracks: (Int) -> String,
    val kbps: (Int) -> String
)

fun factLine(vararg parts: String?): String = parts.mapNotNull { it?.trim()?.ifEmpty { null } }.joinToString(" · ")

fun words(context: Context): Words = Words(
    translated = { context.getString(R.string.facts_translated, it) },
    hours = { h, m -> if (m == 0L) context.getString(R.string.facts_hours, h) else context.getString(R.string.facts_hours_minutes, h, m) },
    minutes = { context.getString(R.string.episode_minutes, it) },
    left = { context.getString(R.string.facts_left, it) },
    tracks = { context.resources.getQuantityString(R.plurals.album_tracks, it, it) },
    kbps = { context.getString(R.string.facts_kbps, it) }
)

fun length(ms: Long, words: Words): String? {
    if (ms <= 0) return null
    val minutes = (ms / 60_000).coerceAtLeast(1)
    return if (minutes < 60) words.minutes(minutes) else words.hours(minutes / 60, minutes % 60)
}

fun bookFacts(book: Book, chapter: String?, words: Words): String =
    factLine(book.author, book.translator?.let(words.translated), length(book.durationMs, words), chapter, book.genres.firstOrNull())

fun episodeFacts(episode: Episode, now: Long, words: Words): String {
    val started = episode.positionMs > 0 && !episode.finished && episode.durationMs > episode.positionMs
    val time = if (started) length(episode.durationMs - episode.positionMs, words)?.let(words.left) else length(episode.durationMs, words)
    return factLine(episode.showTitle, published(episode.published, now), time)
}

private fun published(at: Long, now: Long): String? {
    if (at <= 0) return null
    val year = Calendar.getInstance()
    year.timeInMillis = now
    val then = Calendar.getInstance()
    then.timeInMillis = at
    val pattern = if (then.get(Calendar.YEAR) == year.get(Calendar.YEAR)) "d MMM" else "d MMM yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(at))
}

fun albumFacts(album: Album, words: Words): String = factLine(
    album.artist,
    album.year.takeIf { it > 0 }?.toString(),
    album.genre,
    album.songCount.takeIf { it > 0 }?.let(words.tracks),
    length(album.durationS * 1000L, words)
)

fun stationFacts(station: Station, words: Words): String {
    val stream = listOfNotNull(station.codec, station.bitrate.takeIf { it > 0 }?.let(words.kbps)).joinToString(" ")
    return factLine(station.detail, station.country, stream)
}

fun showFacts(show: Show): String = factLine(show.author, *show.categories.take(2).toTypedArray())
