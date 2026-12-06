package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.books.Chapter
import io.github.machtvapps.machtunes.net.Http
import org.json.JSONObject

object PodcastChapters {
    fun parse(text: String): List<Chapter> = Http.json {
        val list = JSONObject(text).optJSONArray("chapters")
        val chapters = ArrayList<Chapter>()
        if (list != null) {
            for (index in 0 until list.length()) {
                val chapter = list.optJSONObject(index) ?: continue
                if (!chapter.has("startTime") || !chapter.optBoolean("toc", true)) continue
                chapters.add(Chapter(chapter.optString("title").trim(), (chapter.getDouble("startTime") * 1000).toLong()))
            }
        }
        chapters.sortedBy { it.startMs }
    }

    fun at(chapters: List<Chapter>, positionMs: Long): Int = chapters.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
}
