package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.home.notesText
import io.github.machtvapps.machtunes.home.plainText
import io.github.machtvapps.machtunes.music.LyricLine
import io.github.machtvapps.machtunes.music.Lyrics
import io.github.machtvapps.machtunes.net.Http
import org.json.JSONObject

object Transcripts {
    private val BLANK = Regex("\\n\\s*\\n")

    fun parse(type: String, text: String): Lyrics = when (type) {
        "text/vtt", "application/x-subrip", "application/srt" -> cues(text)
        "application/json" -> segments(text)
        else -> Lyrics(false, listOf(LyricLine(null, notesText(text).orEmpty())))
    }

    private fun cues(text: String): Lyrics {
        val lines = ArrayList<LyricLine>()
        for (block in text.replace("\r\n", "\n").replace('\r', '\n').split(BLANK)) {
            val rows = block.trim().lines()
            val timing = rows.indexOfFirst { "-->" in it }
            if (timing < 0) continue
            val start = time(rows[timing].substringBefore("-->").trim()) ?: continue
            val words = plainText(rows.drop(timing + 1).joinToString(" ")) ?: continue
            lines.add(LyricLine(start, words))
        }
        return Lyrics(true, lines)
    }

    private fun segments(text: String): Lyrics = Http.json {
        val list = JSONObject(text).optJSONArray("segments")
        val lines = ArrayList<LyricLine>()
        if (list != null) {
            for (index in 0 until list.length()) {
                val segment = list.optJSONObject(index) ?: continue
                if (!segment.has("startTime")) continue
                val body = segment.optString("body").trim()
                if (body.isEmpty()) continue
                lines.add(LyricLine((segment.getDouble("startTime") * 1000).toLong(), body))
            }
        }
        Lyrics(true, lines)
    }

    private fun time(text: String): Long? {
        val parts = text.replace(',', '.').split(":")
        if (parts.size !in 2..3) return null
        var seconds = 0.0
        for (part in parts) seconds = seconds * 60 + (part.toDoubleOrNull() ?: return null)
        return (seconds * 1000).toLong()
    }
}
