package io.github.machtvapps.machtunes.music

class LyricLine(val startMs: Long?, val text: String)

class Lyrics(val synced: Boolean, val lines: List<LyricLine>)

fun currentLine(lyrics: Lyrics, positionMs: Long): Int {
    if (!lyrics.synced) return -1
    return lyrics.lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= positionMs }
}
