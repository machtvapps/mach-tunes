package io.github.machtvapps.machtunes.podcast

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser

class FeedParserTest {
    private val feedUrl = "https://example.org/feed.xml"

    private fun parse(xml: String): FeedParser.Feed {
        val parser = KXmlParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        return FeedParser.parse(parser, xml.byteInputStream(), feedUrl)
    }

    private fun rss(channel: String): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?><rss version=\"2.0\" xmlns:itunes=\"http://www.itunes.com/dtds/podcast-1.0.dtd\"" +
            " xmlns:content=\"http://purl.org/rss/1.0/modules/content/\" xmlns:podcast=\"https://podcastindex.org/namespace/1.0\">" +
            "<channel>$channel</channel></rss>"

    private fun item(inner: String): String = "<item>$inner</item>"

    @Test
    fun readsANormalFeed() {
        val feed = parse(
            rss(
                "<title>Example Show</title><itunes:author>Example Author</itunes:author>" +
                    "<itunes:image href=\"https://example.org/show.jpg\"/>" +
                    item(
                        "<title>Second episode</title><guid>guid-2</guid><pubDate>Tue, 03 Nov 2026 08:00:00 +0000</pubDate>" +
                            "<enclosure url=\"https://example.org/2.mp3\" type=\"audio/mpeg\" length=\"1\"/>" +
                            "<itunes:duration>1:02:03</itunes:duration><itunes:image href=\"https://example.org/2.jpg\"/>"
                    ) +
                    item(
                        "<title>First episode</title><guid>guid-1</guid><pubDate>Mon, 02 Nov 2026 08:00:00 +0000</pubDate>" +
                            "<enclosure url=\"https://example.org/1.mp3\" type=\"audio/mpeg\" length=\"1\"/><itunes:duration>754</itunes:duration>"
                    )
            )
        )
        assertEquals(Show(feedUrl, "Example Show", "Example Author", "https://example.org/show.jpg"), feed.show)
        assertEquals(listOf("Second episode", "First episode"), feed.episodes.map { it.title })
        val second = feed.episodes[0]
        assertEquals("guid-2", second.guid)
        assertEquals("https://example.org/2.mp3", second.audio)
        assertEquals(3_723_000L, second.durationMs)
        assertEquals("https://example.org/2.jpg", second.art)
        assertEquals(754_000L, feed.episodes[1].durationMs)
        assertTrue(second.published > feed.episodes[1].published)
    }

    @Test
    fun itunesTagsAreReadWithNamespacesOn() {
        val feed = parse(
            rss(
                "<title>Tagged</title><itunes:category text=\"History\"/>" +
                    item(
                        "<title>E</title><enclosure url=\"https://e/1.mp3\"/>" +
                            "<itunes:duration>1:02:03</itunes:duration><itunes:image href=\"https://e/a.jpg\"/>"
                    )
            )
        )
        val episode = feed.episodes.single()
        assertEquals(3_723_000L, episode.durationMs)
        assertEquals("https://e/a.jpg", episode.art)
        assertEquals(listOf("History"), feed.show.categories)
    }

    @Test
    fun readsAFeedWithNoItunesTags() {
        val feed = parse(
            rss(
                "<title>Plain Show</title><image><url>https://example.org/plain.png</url><title>Image title</title></image>" +
                    item("<title>Only episode</title><enclosure url=\"http://example.org/only.mp3\"/>")
            )
        )
        assertEquals("Plain Show", feed.show.title)
        assertNull(feed.show.author)
        assertEquals("https://example.org/plain.png", feed.show.art)
        val episode = feed.episodes.single()
        assertEquals("http://example.org/only.mp3", episode.guid)
        assertEquals(0L, episode.durationMs)
        assertNull(episode.art)
    }

    @Test
    fun aMalformedDateKeepsTheFeedOrder() {
        val feed = parse(
            rss(
                "<title>Dates</title>" +
                    item("<title>Newest</title><pubDate>sometime last week</pubDate><enclosure url=\"https://example.org/a.mp3\"/>") +
                    item("<title>Older</title><pubDate></pubDate><enclosure url=\"https://example.org/b.mp3\"/>")
            )
        )
        assertEquals(listOf("Newest", "Older"), feed.episodes.sortedByDescending { it.published }.map { it.title })
    }

    @Test
    fun anItemWithNoEnclosureIsSkipped() {
        val feed = parse(
            rss(
                "<title>Mixed</title>" +
                    item("<title>Text post</title><guid>t</guid>") +
                    item("<title>Bad link</title><enclosure url=\"ftp://example.org/x.mp3\"/>") +
                    item("<title>Audio</title><enclosure url=\"https://example.org/a.mp3\"/>")
            )
        )
        assertEquals(listOf("Audio"), feed.episodes.map { it.title })
    }

    @Test
    fun readsAFeedOfThousandsOfItems() {
        val items = StringBuilder()
        for (index in 0 until 2500) {
            items.append(item("<title>Episode $index</title><guid>g$index</guid><enclosure url=\"https://example.org/$index.mp3\"/>"))
        }
        val feed = parse(rss("<title>Long</title>$items"))
        assertEquals(2500, feed.episodes.size)
        assertEquals("Episode 2499", feed.episodes.last().title)
    }

    @Test
    fun repeatedGuidsAreKeptOnce() {
        val feed = parse(
            rss(
                "<title>Repeats</title>" +
                    item("<title>One</title><guid>same</guid><enclosure url=\"https://example.org/1.mp3\"/>") +
                    item("<title>Two</title><guid>same</guid><enclosure url=\"https://example.org/2.mp3\"/>")
            )
        )
        assertEquals(listOf("One"), feed.episodes.map { it.title })
    }

    @Test
    fun aFeedCutOffPartWayKeepsWhatWasRead() {
        val xml = rss("<title>Cut</title>" + item("<title>Whole</title><enclosure url=\"https://example.org/1.mp3\"/>") + "<item><title>Half")
            .substringBefore("</channel>")
        assertEquals(listOf("Whole"), parse(xml).episodes.map { it.title })
    }

    @Test
    fun aPageThatIsNotAFeedFails() {
        try {
            parse("<html><body><p>Not a feed</p></body></html>")
            fail("expected a failure")
        } catch (e: IOException) {
            assertEquals("This address is not a podcast feed", e.message)
        }
    }

    @Test
    fun readsDurations() {
        assertEquals(90_000L, FeedParser.duration("1:30"))
        assertEquals(3_600_000L, FeedParser.duration("01:00:00"))
        assertEquals(45_000L, FeedParser.duration("45"))
        assertEquals(0L, FeedParser.duration("about an hour"))
        assertEquals(0L, FeedParser.duration(""))
    }

    @Test
    fun descriptionsAreReadAsPlainText() {
        val feed = parse(
            rss(
                "<title>T</title><description>About &lt;b&gt;the&lt;/b&gt; show</description>" +
                    item("<title>E</title><itunes:summary>Summary only</itunes:summary><enclosure url=\"https://example.org/1.mp3\"/>")
            )
        )
        assertEquals("About the show", feed.show.description)
        assertEquals("Summary only", feed.episodes.single().description)
    }

    @Test
    fun theDescriptionWinsOverTheSummary() {
        val feed = parse(
            rss(
                "<title>T</title><itunes:summary>S</itunes:summary><description>D</description>" +
                    item("<title>E</title><description>D2</description><itunes:summary>S2</itunes:summary><enclosure url=\"https://example.org/1.mp3\"/>")
            )
        )
        assertEquals("D", feed.show.description)
        assertEquals("D2", feed.episodes.single().description)
    }

    @Test
    fun notesPreferContentEncoded() {
        val feed = parse(
            rss(
                "<title>T</title>" +
                    item("<title>E</title><description>short</description><content:encoded><![CDATA[<p>long</p>]]></content:encoded><enclosure url=\"https://e/1.mp3\"/>")
            )
        )
        val episode = feed.episodes.single()
        assertEquals("long", episode.notes)
        assertEquals("short", episode.description)
    }

    @Test
    fun aSerialShowIsMarked() {
        val item = item("<title>E</title><enclosure url=\"https://e/1.mp3\"/>")
        assertTrue(parse(rss("<title>T</title><itunes:type>serial</itunes:type>$item")).show.serial)
        assertFalse(parse(rss("<title>T</title><itunes:type>episodic</itunes:type>$item")).show.serial)
    }

    @Test
    fun chaptersAndTheBestTranscriptAreRead() {
        val feed = parse(
            rss(
                "<title>T</title>" +
                    item(
                        "<title>E</title><enclosure url=\"https://e/1.mp3\"/>" +
                            "<podcast:chapters url=\"https://e/c.json\" type=\"application/json+chapters\"/>" +
                            "<podcast:transcript url=\"https://e/t.html\" type=\"text/html\"/>" +
                            "<podcast:transcript url=\"https://e/t.vtt\" type=\"text/vtt\"/>"
                    ) +
                    item("<title>F</title><enclosure url=\"https://e/2.mp3\"/><podcast:transcript url=\"https://e/t.doc\" type=\"application/msword\"/>")
            )
        )
        val first = feed.episodes[0]
        assertEquals("https://e/c.json", first.chaptersUrl)
        assertEquals("text/vtt", first.transcriptType)
        assertEquals("https://e/t.vtt", first.transcriptUrl)
        assertNull(feed.episodes[1].transcriptUrl)
        assertNull(feed.episodes[1].transcriptType)
    }

    @Test
    fun anSrtTranscriptTypedApplicationSrtIsRead() {
        val feed = parse(
            rss(
                "<title>T</title>" +
                    item("<title>E</title><enclosure url=\"https://e/1.mp3\"/><podcast:transcript url=\"https://e/t.srt\" type=\"application/srt\" rel=\"captions\"/>")
            )
        )
        assertEquals("application/srt", feed.episodes.single().transcriptType)
        assertEquals("https://e/t.srt", feed.episodes.single().transcriptUrl)
    }
}
