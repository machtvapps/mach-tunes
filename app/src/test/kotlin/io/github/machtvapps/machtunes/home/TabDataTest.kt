package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.books.Author
import io.github.machtvapps.machtunes.books.Shelf
import io.github.machtvapps.machtunes.books.ShelfServer
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.podcast.Categories
import io.github.machtvapps.machtunes.podcast.FeedParser
import io.github.machtvapps.machtunes.podcast.PodcastIndex
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.RadioApi
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser

class TabDataTest {
    @Test
    fun authorsAreSectionedByTheFirstLetterOfTheLastName() {
        val sections = BrowseActivity.lettered(
            listOf(Author("de Balzac", "Honoré de Balzac", "1799–1850"), Author("Dumas", "Alexandre Dumas", null), Author("Æsop", "Æsop", null), Author("1st Earl", "1st Earl", null))
        )
        assertEquals(listOf("#", "D", "Æ"), sections.map { it.title })
        assertEquals(listOf("de Balzac, Honoré", "Dumas, Alexandre"), sections[1].entries.map { it.title })
        assertEquals("Æsop", sections[2].entries[0].title)
        assertEquals("1799–1850", sections[1].entries[0].subtitle)
        assertTrue(sections[1].entries[0].id.startsWith(GridActivity.LIBRIVOX_AUTHOR))
    }

    @Test
    fun mixedCardsArePackedIntoRowsByTheirWidthsInOrder() {
        fun entry(id: String, shape: Shape) = Entry(id, id, null, shape = shape)
        val entries = listOf(
            entry("g1", Shape.LABEL), entry("a1", Shape.SQUARE), entry("g2", Shape.LABEL), entry("r1", Shape.ROUND),
            entry("g3", Shape.LABEL), entry("a2", Shape.SQUARE)
        )
        val rows = Packing.rows(entries, Packing.BUDGET)
        assertEquals(listOf(listOf("g1", "a1", "g2", "r1", "g3"), listOf("a2")), rows.map { row -> row.map { it.id } })
        assertEquals(7, Packing.rows((1..8).map { entry("a$it", Shape.SQUARE) }, Packing.BUDGET).first().size)
        assertEquals(4, Packing.rows((1..8).map { entry("g$it", Shape.LABEL) }, Packing.BUDGET).first().size)
        assertTrue(Packing.rows(emptyList(), Packing.BUDGET).isEmpty())
    }

    @Test
    fun radioTagsAndCountriesAreReadWithTheirCounts() {
        val tags = RadioApi.options("""[{"name":"pop","stationcount":5209},{"name":"","stationcount":3},{"name":"news","stationcount":2713}]""", "name")
        assertEquals(listOf("pop" to 5209, "news" to 2713), tags.map { it.key to it.count })
        val countries = RadioApi.options(
            """[{"name":"Germany","iso_3166_1":"DE","stationcount":5619},{"name":"Nowhere","iso_3166_1":"","stationcount":1}]""",
            "iso_3166_1"
        )
        assertEquals("DE", countries.single().key)
        assertEquals("Germany", countries.single().name)
    }

    @Test
    fun radioCountriesAreNamedFromTheirCodes() {
        val listed = RadioApi.options(
            """[{"name":"The United Kingdom Of Great Britain And Northern Ireland","iso_3166_1":"GB","stationcount":1955}]""",
            "iso_3166_1"
        )
        val named = RadioApi.localised(listed, Locale.ENGLISH).single()
        assertEquals("United Kingdom", named.name)
        assertEquals("GB" to 1955, named.key to named.count)
    }

    @Test
    fun aCountryListedUnderTwoSpellingsOfItsCodeIsOneCountry() {
        val listed = RadioApi.options(
            """[{"name":"Germany","iso_3166_1":"DE","stationcount":5623},{"name":"France","iso_3166_1":"FR","stationcount":2805},
                {"name":"Germany","iso_3166_1":"de","stationcount":1}]""",
            "iso_3166_1"
        )
        val named = RadioApi.localised(listed, Locale.ENGLISH)
        assertEquals(listOf("FR" to 2805, "DE" to 5624), named.map { it.key to it.count })
    }

    @Test
    fun radioOptionsAreOrderedByNameWithAccentedLettersBesideTheirPlainOnes() {
        val listed = listOf("Croatia", "Romania", "Côte d’Ivoire", "Réunion", "Costa Rica", "Qatar").map { Option(it, it, 1) }
        assertEquals(
            listOf("Costa Rica", "Côte d’Ivoire", "Croatia", "Qatar", "Réunion", "Romania"),
            RadioApi.byName(listed, Locale.ENGLISH).map { it.name }
        )
    }

    private fun show(feed: String, vararg categories: String) = Show(feed, feed, null, null, categories.toList())

    @Test
    fun categoriesWithTheMostSubscribedShowsComeFirstThenTheListedOnes() {
        val options = Categories.options(
            listOf(show("a", "History", "Society"), show("b", "History"), show("c", "Comedy")),
            listOf("Arts", "history", "Technology")
        )
        assertEquals(listOf("History", "Comedy", "Society", "Arts", "Technology"), options.map { it.name })
        assertEquals(listOf(2, 1, 1, 0, 0), options.map { it.count })
        assertTrue(Categories.options(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun aCategoryShowsSubscribedShowsFirstAndNoShowTwice() {
        val subscribed = listOf(show("a", "History"), show("b", "Comedy"))
        val found = Categories.shows(subscribed, listOf(show("a"), show("z")), "history")
        assertEquals(listOf("a", "z"), found.map { it.feed })
    }

    @Test
    fun aFeedGivesItsTopLevelCategoriesOnce() {
        val xml = "<?xml version=\"1.0\"?><rss version=\"2.0\" xmlns:itunes=\"http://www.itunes.com/dtds/podcast-1.0.dtd\"><channel>" +
            "<title>Show</title><itunes:category text=\"History\"/>" +
            "<itunes:category text=\"Society &amp; Culture\"><itunes:category text=\"Documentary\"/></itunes:category>" +
            "<itunes:category text=\"History\"/>" +
            "<item><title>One</title><enclosure url=\"https://example.org/1.mp3\"/></item></channel></rss>"
        val feed = FeedParser.parse(KXmlParser(), xml.byteInputStream(), "https://example.org/feed.xml")
        assertEquals(listOf("History", "Society & Culture"), feed.show.categories)
        assertEquals(1, feed.episodes.size)
    }

    @Test
    fun podcastIndexCategoriesAreReadByName() {
        assertEquals(listOf("Arts", "Books"), PodcastIndex.categories("""{"status":"true","feeds":[{"id":1,"name":"Arts"},{"id":2,"name":"Books"},{"id":3}]}"""))
    }

    @Test
    fun audiobookFiltersAreSentAsBase64AndReadFromTheServersList() {
        assertEquals("Q2hpbGRyZW4ncyBGaWN0aW9u", Shelf.base64("Children's Fiction"))
        assertEquals("YQ==", Shelf.base64("a"))
        assertEquals("YWI=", Shelf.base64("ab"))
        val asked = ArrayList<String>()
        val shelf = Shelf(ShelfServer("https://abs.example.org", "ann", "sesame")) { url, _, _ ->
            asked.add(url.removePrefix("https://abs.example.org"))
            when {
                url.endsWith("/login") -> """{"user":{"token":"t"}}"""
                url.endsWith("/filterdata") -> """{"genres":["Satire",""],"authors":[{"id":"a1","name":"Aesop"},{"name":"No id"}]}"""
                else -> """{"results":[]}"""
            }
        }
        val filters = shelf.filters("lib")
        assertEquals(listOf("Satire"), filters.genres)
        assertEquals(listOf("a1" to "Aesop"), filters.authors)
        shelf.page("lib", 2, 200, "genres", "Satire")
        assertEquals("/api/libraries/lib/items?limit=200&page=2&sort=media.metadata.title&minified=1&filter=genres.U2F0aXJl", asked.last())
        shelf.page("lib", 0, 200)
        assertTrue(asked.last().endsWith("minified=1"))
    }

    @Test
    fun aSeriesTakesTheCoverOfItsFirstBookThatHasOne() {
        val asked = ArrayList<String>()
        fun book(id: String, cover: Boolean) =
            """{"id":"$id","media":{"coverPath":${if (cover) "\"/c.jpg\"" else "null"},"metadata":{"title":"T $id"}}}"""
        val shelf = Shelf(ShelfServer("https://abs.example.org", "ann", "sesame")) { url, _, _ ->
            asked.add(url.removePrefix("https://abs.example.org"))
            when {
                url.endsWith("/login") -> """{"user":{"token":"t"}}"""
                url.contains("page=0") -> """{"results":[
                    {"id":"s1","name":"Sword of Truth","books":[${book("b1", false)},${book("b2", true)}]},
                    {"id":"s2","name":"No books","books":[]},
                    {"name":"No id","books":[]}
                ]}"""
                else -> """{"results":[]}"""
            }
        }
        val series = shelf.series("lib", 3)
        assertEquals(listOf("s1", "s2"), series.map { it.id })
        assertEquals("Sword of Truth", series[0].name)
        assertEquals("https://abs.example.org/api/items/b2/cover?width=200", series[0].cover)
        assertEquals(null, series[1].cover)
        assertEquals(listOf("/api/libraries/lib/series?limit=3&page=0&sort=name", "/api/libraries/lib/series?limit=3&page=1&sort=name"), asked.takeLast(2))
    }

    @Test
    fun browseCategoriesPutYoursFirstThenAppleCategories() {
        val listed = Categories.browse(listOf(show("a", "History"), show("b", "Investing")))
        assertEquals(listOf("History", "Investing", "Arts", "Business"), listed.take(4).map { it.name })
        assertEquals(20, listed.size)
        assertTrue(listed.any { it.name == "Society & Culture" })
        assertEquals(19, Categories.browse(emptyList()).size)
    }

    @Test
    fun aRandomAlbumGridLoadsOnePageOnly() {
        assertFalse(GridActivity.pages(GridActivity.ALBUMS, Subsonic.RANDOM))
        assertTrue(GridActivity.pages(GridActivity.ALBUMS, Subsonic.NEWEST))
        assertTrue(GridActivity.pages(GridActivity.COUNTRY, "GB"))
        assertFalse(GridActivity.pages(GridActivity.ARTISTS, ""))
    }
}
