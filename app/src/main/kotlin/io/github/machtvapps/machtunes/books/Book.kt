package io.github.machtvapps.machtunes.books

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class BookFile(val audio: String, val durationMs: Long)

data class Chapter(val title: String, val startMs: Long)

fun packChapters(chapters: List<Chapter>): String =
    JSONArray(chapters.map { JSONObject().put("title", it.title).put("start", it.startMs) }).toString()

fun unpackChapters(text: String?): List<Chapter> {
    if (text.isNullOrEmpty()) return emptyList()
    return try {
        val array = JSONArray(text)
        (0 until array.length()).map { index -> array.getJSONObject(index).let { Chapter(it.getString("title"), it.getLong("start")) } }
    } catch (e: JSONException) {
        emptyList()
    }
}

data class Book(
    val id: String,
    val title: String,
    val author: String?,
    val art: String?,
    val thumb: String?,
    val language: String?,
    val durationMs: Long,
    val files: List<BookFile> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val archive: String? = null,
    val positionMs: Long = 0,
    val finished: Boolean = false,
    val playedAt: Long = 0,
    val saved: Boolean = false,
    val session: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val translator: String? = null
) {
    val onShelf: Boolean get() = id.startsWith(SHELF)

    val key: String get() = id.substringAfter(':')

    val fraction: Float
        get() = if (finished || durationMs <= 0 || positionMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)

    fun offsetOf(file: Int): Long = files.take(file).sumOf { it.durationMs }

    fun locate(positionMs: Long): Pair<Int, Long> {
        var left = positionMs.coerceAtLeast(0)
        files.forEachIndexed { index, file ->
            if (left == 0L || left < file.durationMs || index == files.lastIndex) return index to left
            left -= file.durationMs
        }
        return 0 to 0L
    }

    fun chapterAt(positionMs: Long): Int = chapters.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)

    fun chapterLength(index: Int): Long {
        val end = chapters.getOrNull(index + 1)?.startMs ?: durationMs
        return (end - chapters[index].startMs).coerceAtLeast(0)
    }

    companion object {
        const val LIBRIVOX = "librivox:"
        const val SHELF = "abs:"
    }
}

class Stamp(val positionMs: Long, val finished: Boolean, val at: Long)

object Resume {
    fun newer(device: Stamp?, server: Stamp?): Stamp? = when {
        device == null -> server
        server == null -> device
        server.at > device.at -> server
        else -> device
    }

    fun startAt(stamp: Stamp?): Long = if (stamp == null || stamp.finished) 0 else stamp.positionMs
}
