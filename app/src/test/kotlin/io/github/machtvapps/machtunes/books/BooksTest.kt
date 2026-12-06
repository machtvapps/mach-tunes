package io.github.machtvapps.machtunes.books

import io.github.machtvapps.machtunes.net.HttpStatus
import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BooksTest {
    private val book = Book(
        id = "librivox:1",
        title = "T",
        author = null,
        art = null,
        thumb = null,
        language = "English",
        durationMs = 600_000,
        files = listOf(BookFile("a", 100_000), BookFile("b", 200_000), BookFile("c", 300_000)),
        chapters = listOf(Chapter("One", 0), Chapter("Two", 100_000), Chapter("Three", 300_000))
    )

    @Test
    fun aPositionInTheBookFindsItsFileAndBack() {
        assertEquals(0 to 0L, book.locate(0))
        assertEquals(0 to 99_999L, book.locate(99_999))
        assertEquals(1 to 0L, book.locate(100_000))
        assertEquals(2 to 250_000L, book.locate(550_000))
        assertEquals(2 to 400_000L, book.locate(700_000))
        assertEquals(300_000L, book.offsetOf(2))
        assertEquals(0 to 0L, book.locate(-5))
    }

    @Test
    fun filesOfUnknownLengthStillStartAtTheFirst() {
        val unknown = book.copy(files = listOf(BookFile("a", 0), BookFile("b", 0)))
        assertEquals(0 to 0L, unknown.locate(0))
    }

    @Test
    fun theChapterIsLookedUpByPosition() {
        assertEquals(0, book.chapterAt(0))
        assertEquals(0, book.chapterAt(99_999))
        assertEquals(1, book.chapterAt(100_000))
        assertEquals(2, book.chapterAt(599_000))
        assertEquals(200_000L, book.chapterLength(1))
        assertEquals(300_000L, book.chapterLength(2))
        assertEquals(0, book.copy(chapters = emptyList()).chapterAt(5_000))
    }

    @Test
    fun theNewerOfDeviceAndServerWins() {
        val device = Stamp(40_000, false, 2_000)
        val serverAhead = Stamp(90_000, false, 3_000)
        val serverBehind = Stamp(10_000, false, 1_000)
        assertSame(serverAhead, Resume.newer(device, serverAhead))
        assertSame(device, Resume.newer(device, serverBehind))
        assertSame(device, Resume.newer(device, null))
        assertSame(serverAhead, Resume.newer(null, serverAhead))
        assertNull(Resume.newer(null, null))
        assertEquals(40_000L, Resume.startAt(device))
        assertEquals(0L, Resume.startAt(Stamp(40_000, true, 2_000)))
        assertEquals(0L, Resume.startAt(null))
    }

    private val oneBook = """{"books":[{"id":"52","title":"Short Poem","description":"d","language":"English","num_sections":"1",
        "totaltimesecs":95,"authors":[{"id":"18","first_name":"","last_name":"Various","dob":"","dod":""}],
        "coverart_jpg":null,"coverart_thumbnail":null,"url_iarchive":"https://www.archive.org/details/short_poem_librivox",
        "sections":[{"id":"9","section_number":"1","title":"The Poem","listen_url":"https://example.org/p.mp3","language":"English","playtime":"95"}]}]}"""

    @Test
    fun aLibriVoxBookWithOneSectionAVariousAuthorAndNoCoverIsRead() {
        val found = LibriVox.parse(oneBook).single()
        assertEquals("librivox:52", found.id)
        assertEquals("Various", found.author)
        assertNull(found.art)
        assertNull(found.thumb)
        assertEquals(95_000L, found.durationMs)
        assertEquals(listOf(BookFile("https://example.org/p.mp3", 95_000)), found.files)
        assertEquals(listOf(Chapter("The Poem", 0)), found.chapters)
        assertEquals("short_poem_librivox", LibriVox.identifier(found.archive))
    }

    @Test
    fun sectionsAreOrderedByNumberAndChaptersStartWhereTheLastEnded() {
        val text = """{"books":[{"id":"7","title":"B","language":"German","totaltimesecs":0,
            "authors":[{"first_name":"Jane","last_name":"Austen"},{"first_name":"Mark","last_name":"Twain"}],
            "coverart_jpg":"https://example.org/c.jpg","coverart_thumbnail":"https://example.org/t.jpg",
            "sections":[{"section_number":"2","title":"Two","listen_url":"u2","playtime":"0:01:00"},
                        {"section_number":"1","title":"One","listen_url":"u1","playtime":"30"},
                        {"section_number":"3","title":"Lost","listen_url":"","playtime":"5"}]}]}"""
        val found = LibriVox.parse(text).single()
        assertEquals("Jane Austen, Mark Twain", found.author)
        assertEquals("https://example.org/c.jpg", found.art)
        assertEquals("https://example.org/t.jpg", found.thumb)
        assertEquals(listOf("u1", "u2"), found.files.map { it.audio })
        assertEquals(listOf(Chapter("One", 0), Chapter("Two", 30_000)), found.chapters)
        assertEquals(90_000L, found.durationMs)
    }

    @Test
    fun aListWithoutBooksIsEmpty() {
        assertTrue(LibriVox.parse("""{"error":"Audiobooks could not be found"}""").isEmpty())
    }

    @Test
    fun recentAsksForBooksCataloguedSinceATimeAndNothingFoundIsAnEmptyList() {
        val asked = ArrayList<String>()
        val client = LibriVox {
            asked.add(it)
            throw HttpStatus(404, "The address answered 404")
        }
        assertTrue(client.recent(50, 1_780_000_000L).isEmpty())
        assertEquals("https://librivox.org/api/feed/audiobooks?format=json&coverart=1&since=1780000000&sort_order=desc&limit=50&offset=0", asked.single())
    }

    @Test
    fun aBusyAnswerIsAFailure() {
        val client = LibriVox { throw HttpStatus(429, "The address answered 429") }
        try {
            client.recent(20, 0)
            fail()
        } catch (e: IOException) {
            assertEquals("The address answered 429", e.message)
        }
    }

    @Test
    fun searchLooksByTitleStartAndAuthorAndListsABookOnce() {
        val asked = ArrayList<String>()
        val client = LibriVox {
            asked.add(it)
            oneBook
        }
        assertEquals(1, client.search("short po", 40).size)
        assertTrue(asked[0].endsWith("&title=%5Eshort%20po&limit=40"))
        assertTrue(asked[1].endsWith("&author=short%20po&limit=40"))
        assertTrue(asked.none { it.contains("extended") })
    }

    @Test
    fun theArchiveListIsReadFromItsAnswer() {
        val text = """{"responseHeader":{"status":0},"response":{"numFound":21968,"start":0,"docs":[
            {"downloads":24480653,"identifier":"art_of_war_librivox","title":"The Art of War"},
            {"downloads":24136567,"identifier":"alice_in_wonderland_librivox","title":"Alice's Adventures in Wonderland, by Lewis Carroll"},
            {"downloads":3,"title":"No identifier"}]}}"""
        val items = LibriVox.archive(text)
        assertEquals(listOf("art_of_war_librivox", "alice_in_wonderland_librivox"), items.map { it.identifier })
        assertEquals("The Art of War", items[0].title)
    }

    @Test
    fun archiveItemsAreJoinedByTheirIdentifierAndTheRestDropped() {
        val asked = ArrayList<String>()
        val client = LibriVox { url ->
            asked.add(url)
            if (url.contains("Short")) oneBook else throw HttpStatus(404, "The address answered 404")
        }
        var pauses = 0
        val joined = client.mostListened(
            listOf(ArchiveItem("nothing_librivox", "Nothing"), ArchiveItem("short_poem_librivox", "Short Poem"), ArchiveItem("other_edition", "Short Poem"))
        ) { pauses++ }
        assertEquals(listOf("librivox:52"), joined.map { it.id })
        assertEquals(3, pauses)
        assertTrue(asked[1].contains("extended=1") && asked[1].endsWith("&title=%5EShort%20Poem"))
    }

    @Test
    fun anArchiveTitleIsSearchedWithoutItsArticleAndWhatFollowsTheName() {
        assertEquals("Art of War", LibriVox.searchable("The Art of War"))
        assertEquals("Tale of Two Cities", LibriVox.searchable("A Tale of Two Cities"))
        assertEquals("Alice's Adventures in Wonderland", LibriVox.searchable("Alice's Adventures in Wonderland, by Lewis Carroll"))
        assertEquals("Adventures of Huckleberry Finn", LibriVox.searchable("Adventures of Huckleberry Finn (version 02)"))
        assertEquals("Aesop's Fables", LibriVox.searchable("Aesop's Fables, Volume 1 (Fables 1-25)"))
        assertEquals("Theodore Roosevelt", LibriVox.searchable("Theodore Roosevelt"))
        assertEquals("Dracula", LibriVox.searchable("Dracula"))
    }

    @Test
    fun anArchiveItemWithAnArticleIsJoined() {
        val asked = ArrayList<String>()
        val client = LibriVox { url ->
            asked.add(url)
            oneBook
        }
        val joined = client.mostListened(listOf(ArchiveItem("short_poem_librivox", "The Short Poem (version 2)"))) {}
        assertEquals(listOf("librivox:52"), joined.map { it.id })
        assertTrue(asked.single().endsWith("&title=%5EShort%20Poem"))
    }

    @Test
    fun rowsKeepOnlyTheChosenLanguage() {
        val books = listOf(book, book.copy(id = "librivox:2", language = "german"), book.copy(id = "librivox:3", language = null))
        assertEquals(listOf("librivox:2"), LibriVox.inLanguage(books, "German").map { it.id })
        assertEquals(3, LibriVox.inLanguage(books, null).size)
    }

    @Test
    fun playtimeIsReadAsSecondsOrAsAClock() {
        assertEquals(95L, LibriVox.seconds("95"))
        assertEquals(3_661L, LibriVox.seconds("1:01:01"))
        assertEquals(0L, LibriVox.seconds(null))
        assertEquals(0L, LibriVox.seconds("soon"))
    }

    private val item = """{"id":"1f1457dd","libraryId":"f4ca47b1","addedAt":1792495191681,"mediaType":"book","media":{"id":"47a7008d",
        "metadata":{"title":"Aesop's Fables, Volume 12 (Fables 276-284)","subtitle":null,"authors":[{"id":"0f37","name":"Aesop"}],
        "authorName":"Aesop","language":"English"},"coverPath":"/metadata/items/1f1457dd/cover.jpg","numTracks":2,"duration":119.561723,
        "tracks":[{"index":2,"duration":47.464127,"title":"fables_12_02_aesop_64kb.mp3","startOffset":72.097596,"contentUrl":"/api/items/1f1457dd/file/139361"},
                  {"index":1,"duration":72.097596,"title":"fables_12_01_aesop_64kb.mp3","startOffset":0,"contentUrl":"/api/items/1f1457dd/file/139360"}],
        "chapters":[{"id":0,"start":0,"end":72.097596,"title":"Grief and His Due"},
                    {"id":1,"start":72.097596,"end":119.561723,"title":"The Hawk, The Kite, And The Pigeons"}]}}"""

    @Test
    fun aServerBookIsReadWithItsFilesInOrderAndItsChapters() {
        val found = Shelf.book("https://abs.example.org", JSONObject(item))!!
        assertEquals("abs:1f1457dd", found.id)
        assertEquals("1f1457dd", found.key)
        assertTrue(found.onShelf)
        assertEquals("Aesop", found.author)
        assertEquals("https://abs.example.org/api/items/1f1457dd/cover?width=600", found.art)
        assertEquals(119_561L, found.durationMs)
        assertEquals(
            listOf("https://abs.example.org/api/items/1f1457dd/file/139360", "https://abs.example.org/api/items/1f1457dd/file/139361"),
            found.files.map { it.audio }
        )
        assertEquals(listOf(Chapter("Grief and His Due", 0), Chapter("The Hawk, The Kite, And The Pigeons", 72_097)), found.chapters)
    }

    @Test
    fun aServerBookWithoutACoverOrAuthorNameStillReads() {
        val json = JSONObject("""{"id":"x","media":{"metadata":{"title":"Plain","authors":[{"name":"A"},{"name":"B"}]},"coverPath":null,"duration":10}}""")
        val found = Shelf.book("https://abs.example.org", json)!!
        assertEquals("A, B", found.author)
        assertNull(found.art)
        assertTrue(found.files.isEmpty())
        assertNull(Shelf.book("https://abs.example.org", JSONObject("""{"id":"x","media":{"metadata":{}}}""")))
    }

    private class Server(val expired: Boolean = false) {
        val asked = ArrayList<String>()
        var logins = 0

        val shelf = Shelf(ShelfServer("https://abs.example.org", "ann", "sesame")) { url, headers, body ->
            asked.add(url.removePrefix("https://abs.example.org") + "|" + headers["Authorization"].orEmpty())
            when {
                url.endsWith("/login") -> {
                    logins++
                    assertEquals("true", headers["x-return-tokens"])
                    assertEquals("ann", JSONObject(body!!).getString("username"))
                    """{"user":{"token":"old","accessToken":"token$logins"}}"""
                }
                expired && headers["Authorization"] == "Bearer token1" -> throw HttpStatus(401, "The server refused the sign-in details")
                url.endsWith("/api/libraries") ->
                    """{"libraries":[{"id":"l1","name":"Books","mediaType":"book"},{"id":"l2","name":"Casts","mediaType":"podcast"}]}"""
                url.contains("/api/me/progress/") -> throw HttpStatus(404, "The address answered 404")
                else -> "OK"
            }
        }
    }

    @Test
    fun oneSignInServesLaterCallsAndOnlyBookLibrariesAreListed() {
        val server = Server()
        assertEquals(listOf("l1"), server.shelf.libraries().map { it.id })
        server.shelf.libraries()
        assertEquals(1, server.logins)
        assertEquals("/api/libraries|Bearer token1", server.asked.last())
    }

    @Test
    fun aRefusedTokenIsReplacedOnceAndTheCallRepeated() {
        val server = Server(expired = true)
        assertEquals(1, server.shelf.libraries().size)
        assertEquals(2, server.logins)
        assertEquals("/api/libraries|Bearer token2", server.asked.last())
    }

    @Test
    fun aBookNeverPlayedOnTheServerHasNoPosition() {
        assertNull(Server().shelf.progress("1f1457dd"))
    }

    @Test
    fun aTokenSaysWhenItRunsOut() {
        val token = "eyJhbGciOiJIUzI1NiJ9.eyJ1c2VySWQiOiJ1IiwidHlwZSI6ImFjY2VzcyIsImlhdCI6MTc5NTU0NjU3MywiZXhwIjoxNzk1NTUwMTczfQ.sig"
        assertEquals(1_795_550_173_000L, Shelf.expiry(token))
        assertEquals(0L, Shelf.expiry("plain-old-token"))
        assertEquals(0L, Shelf.expiry("a.!!!.c"))
    }

    @Test
    fun aTokenAboutToRunOutIsReplacedBeforeUse() {
        val calls = ArrayList<String>()
        val soon = "h.eyJleHAiOjEwMDB9.s"
        val shelf = Shelf(ShelfServer("https://abs.example.org", "ann", "sesame")) { url, _, _ ->
            calls.add(url)
            """{"user":{"accessToken":"$soon"}}"""
        }
        assertEquals(soon, shelf.token(0))
        assertEquals(soon, shelf.token(900_000))
        assertEquals(1, calls.size)
        shelf.token(950_000)
        assertEquals(2, calls.size)
    }

    @Test
    fun positionsAreSentInSecondsAndReadInMilliseconds() {
        val sent = JSONObject(Shelf.times(42_500, 10_000, 686_651))
        assertEquals(42.5, sent.getDouble("currentTime"), 0.0001)
        assertEquals(10.0, sent.getDouble("timeListened"), 0.0001)
        assertEquals(686.651, sent.getDouble("duration"), 0.0001)
        val stamp = Shelf.stamp(JSONObject("""{"currentTime":30,"isFinished":false,"lastUpdate":1795546596030}"""))
        assertEquals(30_000L, stamp.positionMs)
        assertEquals(1_795_546_596_030L, stamp.at)
    }

    @Test
    fun booksInProgressCarryTheServersPosition() {
        val shelf = Shelf(ShelfServer("https://abs.example.org", "ann", "sesame")) { url, _, _ ->
            when {
                url.endsWith("/login") -> """{"user":{"token":"t"}}"""
                url.endsWith("/api/me") -> """{"mediaProgress":[
                    {"libraryItemId":"1f1457dd","episodeId":null,"currentTime":42,"isFinished":false,"lastUpdate":5000},
                    {"libraryItemId":"cast","episodeId":"e1","currentTime":9,"isFinished":false,"lastUpdate":6000}]}"""
                else -> """{"libraryItems":[$item,{"id":"cast","media":{"metadata":{"title":"A podcast"}}}]}"""
            }
        }
        val (found, stamp) = shelf.inProgress().single()
        assertEquals("abs:1f1457dd", found.id)
        assertEquals(42_000L, stamp.positionMs)
        assertEquals(5_000L, stamp.at)
    }

    @Test
    fun filterDataReadsNarratorsAndLanguages() {
        val shelf = Shelf(ShelfServer("https://abs.example.org", "ann", "sesame")) { url, _, _ ->
            if (url.endsWith("/login")) """{"user":{"token":"t"}}"""
            else """{"authors":[{"id":"a1","name":"Ann"}],"genres":["Fantasy"],"narrators":["Kate Reading","Michael Kramer"],"languages":["English"]}"""
        }
        val filters = shelf.filters("lib")
        assertEquals(listOf("Kate Reading", "Michael Kramer"), filters.narrators)
        assertEquals(listOf("English"), filters.languages)
    }

    @Test
    fun pageReportsMoreFromTotal() {
        val shelf = Shelf(ShelfServer("https://abs.example.org", "ann", "sesame")) { url, _, _ ->
            if (url.endsWith("/login")) """{"user":{"token":"t"}}"""
            else """{"results":[$item,{"id":"untitled","media":{"metadata":{}}}],"total":3}"""
        }
        val (first, more) = shelf.page("lib", 0, 2)
        assertEquals(1, first.size)
        assertTrue(more)
        assertFalse(shelf.page("lib", 1, 2).second)
    }

    @Test
    fun aKeptListSurvivesBeingStored() {
        val kept = Books.unpack(Books.pack(listOf(book, book.copy(id = "librivox:9", author = "A", art = "art", thumb = "thumb"))))
        assertEquals(listOf("librivox:1", "librivox:9"), kept.map { it.id })
        assertNull(kept[0].author)
        assertEquals("thumb", kept[1].thumb)
        assertEquals("English", kept[1].language)
        assertTrue(Books.unpack("not json").isEmpty())
        assertTrue(Books.unpack(null).isEmpty())
    }

    @Test
    fun aGenreAndAnAuthorAreAskedNewestFirstByPage() {
        val asked = ArrayList<String>()
        val client = LibriVox {
            asked.add(it)
            oneBook
        }
        client.genre("Crime & Mystery Fiction", 200, 400)
        client.byAuthor("de Balzac", 200, 0)
        assertTrue(asked[0].endsWith("&genre=Crime%20%26%20Mystery%20Fiction&sort_order=desc&limit=200&offset=400"))
        assertTrue(asked[1].endsWith("&author=de%20Balzac&sort_order=desc&limit=200&offset=0"))
    }

    @Test
    fun authorsAreListedOnceByLastNameWithTheirYears() {
        val text = """{"authors":[
            {"id":"9","first_name":"Mark","last_name":"Twain","dob":"1835","dod":"1910"},
            {"id":"10545","first_name":"Mark","last_name":"Twain","dob":"1835","dod":"1910"},
            {"id":"566","first_name":"","last_name":"Aanrud","dob":null,"dod":null},
            {"id":"7","first_name":"Jane","last_name":"austen","dob":"1775","dod":""},
            {"id":"8","first_name":"Nobody","last_name":""}]}"""
        val found = LibriVox.authors(text)
        assertEquals(listOf("Aanrud", "Jane austen", "Mark Twain"), found.map { it.name })
        assertEquals(listOf(null, "1775–", "1835–1910"), found.map { it.years })
        assertEquals("Twain", found[2].last)
    }

    @Test
    fun unfinishedBooksAreDroppedAndAnAuthorIsMatchedByWholeName() {
        val books = listOf(
            book.copy(id = "librivox:5", author = "Mark Twain, Charles Dudley Warner"),
            book.copy(id = "librivox:6", author = "Mark Twainson"),
            book.copy(id = "librivox:7", author = "Mark Twain", durationMs = 0),
            book.copy(id = "librivox:8", author = null)
        )
        assertEquals(listOf("librivox:5", "librivox:6", "librivox:8"), LibriVox.finished(books).map { it.id })
        assertEquals(listOf("librivox:5"), LibriVox.by(LibriVox.finished(books), "Mark Twain").map { it.id })
    }

    @Test
    fun genresAreMergedNewestFirstAndABookInTwoIsListedOnce() {
        val merged = LibriVox.newest(
            listOf(
                listOf(book.copy(id = "librivox:900"), book.copy(id = "librivox:20")),
                listOf(book.copy(id = "librivox:1000"), book.copy(id = "librivox:900"))
            )
        )
        assertEquals(listOf("librivox:1000", "librivox:900", "librivox:20"), merged.map { it.id })
    }

    @Test
    fun everyGenreIsListedOnceAndEachRowDrawsFromItsOwnGroup() {
        val names = Genres.groups.flatMap { group -> group.genres.map { it.name } }
        assertEquals(names.size, names.toSet().size)
        for (group in Genres.groups) assertTrue(group.genres.map { it.name }.containsAll(group.row))
        assertEquals(listOf("fiction", "nonfiction", "poetry", "plays", "children"), Genres.groups.map { it.key })
        assertEquals("History: Antiquity", Genres.group("nonfiction")!!.genres.first { it.name == "Antiquity" }.label)
    }

    @Test
    fun anExtendedLibriVoxBookCarriesItsDescriptionGenresAndTranslator() {
        val text = """{"books":[{"id":"65","title":"Odyssey","description":"<p>The Odyssey is one of the two major ancient Greek epic poems.</p>",
            "language":"English","totaltimesecs":40705,"authors":[{"id":"765","first_name":"","last_name":"Homer"}],
            "genres":[{"id":"3","name":"Action & Adventure Fiction"},{"id":"4","name":"Classics (Greek & Latin Antiquity)"}],
            "translators":[{"id":"9859","first_name":"Samuel","last_name":"Butler"}],"sections":[]}]}"""
        val found = LibriVox.parse(text).single()
        assertEquals("The Odyssey is one of the two major ancient Greek epic poems.", found.description)
        assertEquals(listOf("Action & Adventure Fiction", "Classics (Greek & Latin Antiquity)"), found.genres)
        assertEquals("Samuel Butler", found.translator)
    }

    @Test
    fun aServerBookCarriesItsDescriptionAndGenres() {
        val json = JSONObject("""{"id":"x","media":{"metadata":{"title":"Plain","authorName":"A","description":"<p>Told well.</p>","genres":["Fantasy"]},"duration":10}}""")
        val found = Shelf.book("https://abs.example.org", json)!!
        assertEquals("Told well.", found.description)
        assertEquals(listOf("Fantasy"), found.genres)
    }

    @Test
    fun aPackedBookKeepsItsDescriptionGenresAndTranslator() {
        val book = Book("librivox:65", "Odyssey", "Homer", null, null, "English", 1, description = "Sing", genres = listOf("Classics", "Epic"), translator = "Samuel Butler")
        val kept = Books.unpack(Books.pack(listOf(book))).single()
        assertEquals("Sing", kept.description)
        assertEquals(listOf("Classics", "Epic"), kept.genres)
        assertEquals("Samuel Butler", kept.translator)
    }

    @Test
    fun chaptersSurviveBeingStoredAndUnreadableOnesAreNone() {
        val chapters = listOf(Chapter("Chapter 1", 0), Chapter("Chapter 2", 100_000))
        assertEquals(chapters, unpackChapters(packChapters(chapters)))
        assertTrue(unpackChapters(null).isEmpty())
        assertTrue(unpackChapters("not json").isEmpty())
    }
}
