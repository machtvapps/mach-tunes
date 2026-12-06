package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.home.notesText
import io.github.machtvapps.machtunes.home.plainText
import java.io.IOException
import java.io.InputStream
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

object FeedParser {
    class Feed(val show: Show, val episodes: List<Episode>)

    private val transcriptTypes = listOf("text/vtt", "application/x-subrip", "application/srt", "application/json", "text/html", "text/plain")

    private val dateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm Z"
    )

    fun parse(parser: XmlPullParser, input: InputStream, feedUrl: String): Feed {
        val episodes = ArrayList<Episode>()
        var title = ""
        var author: String? = null
        var art: String? = null
        val categories = ArrayList<String>()
        var description: String? = null
        var summary: String? = null
        var serial = false
        try {
            parser.setInput(input, null)
            var event = parser.eventType
            while (!(event == XmlPullParser.START_TAG && tag(parser) == "channel")) {
                if (event == XmlPullParser.END_DOCUMENT) throw IOException("This address is not a podcast feed")
                event = parser.next()
            }
            while (parser.next() != XmlPullParser.END_TAG) {
                if (parser.eventType != XmlPullParser.START_TAG) continue
                when (tag(parser)) {
                    "title" -> title = text(parser)
                    "itunes:author" -> author = text(parser).ifEmpty { null }
                    "description" -> description = plainText(text(parser))
                    "itunes:summary" -> summary = plainText(text(parser))
                    "itunes:type" -> serial = text(parser) == "serial"
                    "itunes:image" -> {
                        art = parser.getAttributeValue(null, "href")?.trim()?.ifEmpty { null } ?: art
                        skip(parser)
                    }
                    "image" -> art = imageUrl(parser) ?: art
                    "itunes:category" -> {
                        parser.getAttributeValue(null, "text")?.trim()?.ifEmpty { null }?.let { if (it !in categories) categories.add(it) }
                        skip(parser)
                    }
                    "item" -> item(parser, feedUrl, episodes.size)?.let { episodes.add(it) }
                    else -> skip(parser)
                }
            }
        } catch (e: XmlPullParserException) {
            if (episodes.isEmpty()) throw IOException("This feed could not be read", e)
        }
        if (title.isEmpty() && episodes.isEmpty()) throw IOException("This address is not a podcast feed")
        val seen = HashSet<String>()
        return Feed(Show(feedUrl, title.ifEmpty { feedUrl }, author, art, categories, description ?: summary, serial), episodes.filter { seen.add(it.guid) })
    }

    private fun item(parser: XmlPullParser, feedUrl: String, index: Int): Episode? {
        var guid = ""
        var title = ""
        var audio = ""
        var published = 0L
        var duration = 0L
        var art: String? = null
        var description: String? = null
        var summary: String? = null
        var encoded: String? = null
        var chapters: String? = null
        val transcripts = HashMap<String, String>()
        while (parser.next() != XmlPullParser.END_TAG) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (tag(parser)) {
                "guid" -> guid = text(parser)
                "title" -> title = text(parser)
                "pubDate" -> published = date(text(parser))
                "itunes:duration" -> duration = duration(text(parser))
                "description" -> description = text(parser)
                "itunes:summary" -> summary = text(parser)
                "content:encoded" -> encoded = text(parser)
                "podcast:chapters" -> {
                    chapters = parser.getAttributeValue(null, "url")?.trim()?.ifEmpty { null }
                    skip(parser)
                }
                "podcast:transcript" -> {
                    val type = parser.getAttributeValue(null, "type")?.trim().orEmpty()
                    val url = parser.getAttributeValue(null, "url")?.trim().orEmpty()
                    if (url.isNotEmpty() && type !in transcripts) transcripts[type] = url
                    skip(parser)
                }
                "itunes:image" -> {
                    art = parser.getAttributeValue(null, "href")?.trim()?.ifEmpty { null }
                    skip(parser)
                }
                "enclosure" -> {
                    if (audio.isEmpty()) audio = parser.getAttributeValue(null, "url")?.trim().orEmpty()
                    skip(parser)
                }
                else -> skip(parser)
            }
        }
        if (!audio.startsWith("http://") && !audio.startsWith("https://")) return null
        val transcriptType = transcriptTypes.firstOrNull { it in transcripts }
        return Episode(
            feed = feedUrl,
            guid = guid.ifEmpty { audio },
            title = title.ifEmpty { audio.substringBefore('?').substringAfterLast('/') },
            audio = audio,
            published = if (published > 0) published else -index.toLong(),
            durationMs = duration,
            art = art,
            description = plainText(description) ?: plainText(summary),
            notes = notesText(encoded) ?: notesText(description) ?: notesText(summary),
            chaptersUrl = chapters,
            transcriptUrl = transcriptType?.let { transcripts[it] },
            transcriptType = transcriptType
        )
    }

    private fun imageUrl(parser: XmlPullParser): String? {
        var url: String? = null
        while (parser.next() != XmlPullParser.END_TAG) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            if (tag(parser) == "url") url = text(parser).ifEmpty { null } else skip(parser)
        }
        return url
    }

    private fun tag(parser: XmlPullParser): String = parser.prefix?.let { "$it:${parser.name}" } ?: parser.name

    private fun text(parser: XmlPullParser): String {
        val builder = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.TEXT -> builder.append(parser.text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> throw XmlPullParserException("The feed ended inside an element")
            }
        }
        return builder.toString().trim()
    }

    private fun skip(parser: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> throw XmlPullParserException("The feed ended inside an element")
            }
        }
    }

    fun date(text: String): Long {
        for (pattern in dateFormats) {
            try {
                return SimpleDateFormat(pattern, Locale.US).parse(text)?.time ?: continue
            } catch (e: ParseException) {
                continue
            }
        }
        return 0
    }

    fun duration(text: String): Long {
        val parts = text.trim().split(":").map { it.trim().toDoubleOrNull() ?: return 0 }
        if (parts.isEmpty() || parts.size > 3) return 0
        var seconds = 0.0
        for (part in parts) seconds = seconds * 60 + part
        return (seconds * 1000).toLong()
    }
}
