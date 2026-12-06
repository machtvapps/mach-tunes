package io.github.machtvapps.machtunes.podcast

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import org.kxml2.io.KXmlParser

class OpmlAndIndexTest {
    private fun opml(text: String): List<Show> = Opml.parse(KXmlParser(), text.byteInputStream())

    @Test
    fun readsNestedOutlines() {
        val shows = opml(
            "<?xml version=\"1.0\"?><opml version=\"2.0\"><head><title>Subscriptions</title></head><body>" +
                "<outline text=\"History\">" +
                "<outline type=\"rss\" text=\"Show A\" xmlUrl=\"https://example.org/a.xml\"/>" +
                "<outline type=\"rss\" title=\"Show B title\" text=\"Show B text\" xmlUrl=\"http://example.org/b.xml\"/>" +
                "</outline>" +
                "<outline type=\"rss\" xmlUrl=\"https://example.org/c.xml\"/>" +
                "<outline type=\"rss\" text=\"Show A again\" xmlUrl=\"https://example.org/a.xml\"/>" +
                "<outline type=\"rss\" text=\"Not web\" xmlUrl=\"ftp://example.org/d.xml\"/>" +
                "</body></opml>"
        )
        assertEquals(listOf("https://example.org/a.xml", "http://example.org/b.xml", "https://example.org/c.xml"), shows.map { it.feed })
        assertEquals(listOf("Show A", "Show B title", "https://example.org/c.xml"), shows.map { it.title })
    }

    @Test
    fun anOpmlFileWithNoFeedsIsEmpty() {
        assertEquals(emptyList<Show>(), opml("<opml version=\"2.0\"><body><outline text=\"Folder\"/></body></opml>"))
    }

    @Test
    fun aFileThatIsNotOpmlFails() {
        try {
            opml("<html><body>Hello</body></html>")
            fail("expected a failure")
        } catch (e: IOException) {
            assertEquals("This file is not a subscriptions list", e.message)
        }
    }

    @Test
    fun signsARequestAsPodcastIndexDocuments() {
        val key = "UXKCGDSYGUUEVQJSYDZH"
        val secret = "yzJe2eE7XV-3eY576dyRZ6wXyAbndh6LUrCZ8KN|"
        assertEquals("73a1fffed61c1d30d858beb1fc48f355386449d2", PodcastIndex.authorization(key, secret, 1613713388))
        val headers = PodcastIndex.headers(key, secret, "MachTunes/0.1.0", 1613713388)
        assertEquals(setOf("User-Agent", "X-Auth-Key", "X-Auth-Date", "Authorization"), headers.keys)
        assertEquals("1613713388", headers["X-Auth-Date"])
        assertEquals(key, headers["X-Auth-Key"])
    }

    @Test
    fun readsPodcastIndexFeeds() {
        val shows = PodcastIndex.feeds(
            "{\"status\": \"true\", \"feeds\": [" +
                "{\"url\": \"https://example.org/a.xml\", \"title\": \"Show A\", \"author\": \"Author A\", \"image\": \"https://example.org/a-small.jpg\", \"artwork\": \"https://example.org/a.jpg\"}," +
                "{\"url\": \"https://example.org/b.xml\", \"title\": \"Show B\", \"author\": \"\", \"image\": \"https://example.org/b.jpg\", \"artwork\": \"\"}," +
                "{\"url\": \"\", \"title\": \"No feed\"}], \"count\": 3}"
        )
        assertEquals(listOf("Show A", "Show B"), shows.map { it.title })
        assertEquals("https://example.org/a.jpg", shows[0].art)
        assertEquals("https://example.org/b.jpg", shows[1].art)
        assertNull(shows[1].author)
        assertEquals(emptyList<Show>(), PodcastIndex.feeds("{\"status\": \"true\", \"count\": 0}"))
    }

    @Test
    fun podcastIndexFeedsCarryTheirDescriptionAndCategories() {
        val show = PodcastIndex.feeds(
            """{"feeds":[{"url":"https://example.org/f.xml","title":"T","description":"<p>About it</p>","categories":{"9":"History","77":"Society"}}]}"""
        ).single()
        assertEquals("About it", show.description)
        assertEquals(listOf("History", "Society"), show.categories)
    }

    @Test
    fun parsesAppleResults() {
        val shows = parseApple(
            """{"resultCount":3,"results":[
            {"wrapperType":"track","kind":"podcast","collectionName":"History Show","artistName":"Host","feedUrl":"https://example.org/history.xml","artworkUrl600":"https://example.org/600.jpg"},
            {"wrapperType":"track","kind":"podcast","collectionName":"No Feed","artistName":"Nobody"},
            {"wrapperType":"track","kind":"podcast","collectionName":"Bad Feed","feedUrl":"ftp://example.org/x.xml"}
            ]}"""
        )
        assertEquals(listOf(Show("https://example.org/history.xml", "History Show", "Host", "https://example.org/600.jpg")), shows)
    }

    @Test
    fun mergingKeepsTheFirstOfEachFeed() {
        val apple = listOf(Show("http://Example.com/feed/", "From Apple", null, null))
        val gpodder = listOf(Show("https://example.com/feed", "From gpodder", null, null), Show("https://other.org/feed", "Other", null, null))
        assertEquals(listOf("From Apple", "Other"), mergeShows(apple, gpodder).map { it.title })
    }

    @Test
    fun appleGenreSearchAsksForTheGenre() {
        val url = appleGenreUrl("Kids & Family")
        assertEquals("https://itunes.apple.com/search?media=podcast&attribute=genreIndex&term=Kids%20%26%20Family&limit=200", url)
    }

    @Test
    fun appleGenresFollowThePublishedList() {
        val genres = AppleGenres.all
        assertEquals("Arts", genres.first().name)
        assertEquals("Stand-Up", genres.first { it.name == "Comedy: Stand-Up" }.key)
        assertEquals("Football", genres.first { it.name == "Sports: American Football" }.key)
        assertEquals("Soccer", genres.first { it.name == "Sports: Football (Soccer)" }.key)
        assertEquals(19, genres.count { !it.name.contains(": ") })
        assertEquals(genres.size, genres.map { it.key }.toSet().size)
    }

    @Test
    fun trendingPathAddsOnlySetFilters() {
        assertEquals("/podcasts/trending?max=1000", PodcastIndex.trendingPath("", "", 1000))
        assertEquals("/podcasts/trending?max=1000&cat=News", PodcastIndex.trendingPath("News", "", 1000))
    }

    @Test
    fun parsesPeopleEpisodes() {
        val episodes = PodcastIndex.episodes(
            "{\"status\":\"true\",\"items\":[" +
                "{\"guid\":\"g1\",\"title\":\"Talk\",\"enclosureUrl\":\"https://example.org/1.mp3\",\"datePublished\":1700000000," +
                "\"duration\":3600,\"image\":\"https://example.org/i.jpg\",\"feedImage\":\"https://example.org/f.jpg\"," +
                "\"feedUrl\":\"https://example.org/feed.xml\",\"feedTitle\":\"The Show\"}," +
                "{\"guid\":\"g2\",\"title\":\"Plain\",\"enclosureUrl\":\"https://example.org/2.mp3\",\"datePublished\":1700000001," +
                "\"duration\":null,\"image\":\"https://example.org/i2.jpg\",\"feedImage\":\"\"," +
                "\"feedUrl\":\"https://example.org/feed.xml\",\"feedTitle\":\"The Show\"}," +
                "{\"guid\":\"g3\",\"title\":\"Gone\",\"enclosureUrl\":\"ftp://example.org/3.mp3\",\"datePublished\":1700000002," +
                "\"feedUrl\":\"https://example.org/feed.xml\",\"feedTitle\":\"The Show\"}]}"
        )
        assertEquals(listOf("g1", "g2"), episodes.map { it.guid })
        val first = episodes[0]
        assertEquals("https://example.org/feed.xml", first.feed)
        assertEquals("Talk", first.title)
        assertEquals("https://example.org/1.mp3", first.audio)
        assertEquals(1_700_000_000_000L, first.published)
        assertEquals(3_600_000L, first.durationMs)
        assertEquals("https://example.org/f.jpg", first.art)
        assertEquals("The Show", first.showTitle)
        assertEquals("https://example.org/i2.jpg", episodes[1].art)
        assertEquals(0L, episodes[1].durationMs)
    }
}
