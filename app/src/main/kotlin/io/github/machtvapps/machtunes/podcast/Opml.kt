package io.github.machtvapps.machtunes.podcast

import java.io.IOException
import java.io.InputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

object Opml {
    fun parse(parser: XmlPullParser, input: InputStream): List<Show> {
        val shows = ArrayList<Show>()
        val seen = HashSet<String>()
        var isOpml = false
        try {
            parser.setInput(input, null)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    if (parser.name == "opml") isOpml = true
                    if (parser.name == "outline") {
                        val feed = parser.getAttributeValue(null, "xmlUrl")?.trim().orEmpty()
                        if ((feed.startsWith("http://") || feed.startsWith("https://")) && seen.add(feed)) {
                            val title = parser.getAttributeValue(null, "title")?.trim().orEmpty()
                                .ifEmpty { parser.getAttributeValue(null, "text")?.trim().orEmpty() }
                            shows.add(Show(feed, title.ifEmpty { feed }, null, null))
                        }
                    }
                }
                event = parser.next()
            }
        } catch (e: XmlPullParserException) {
            if (shows.isEmpty()) throw IOException("This file is not a subscriptions list", e)
        }
        if (!isOpml && shows.isEmpty()) throw IOException("This file is not a subscriptions list")
        return shows
    }
}
