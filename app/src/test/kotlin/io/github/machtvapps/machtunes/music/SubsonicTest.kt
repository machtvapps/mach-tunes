package io.github.machtvapps.machtunes.music

import androidx.media3.common.Player
import io.github.machtvapps.machtunes.playback.Repeat
import io.github.machtvapps.machtunes.playback.Shuffle
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SubsonicTest {
    private val asked = ArrayList<String>()

    private fun client(answer: String, address: String = "https://music.example.org"): Subsonic =
        Subsonic(MusicServer(address, "ann", "sesame", "", Auth.TOKEN), "c19b2d") {
            asked.add(it)
            """{"subsonic-response":{"status":"ok","version":"1.16.1",$answer}}"""
        }

    @Test
    fun artistSearchPagesWithAnOffset() {
        val found = client("\"searchResult3\":{\"artist\":[{\"id\":\"ar1\",\"name\":\"Ann\",\"albumCount\":2}]}").searchArtists("ann", 200, 400)
        assertEquals(listOf("Ann"), found.map { it.name })
        for (part in listOf("artistCount=200", "artistOffset=400", "albumCount=0", "songCount=0")) assertTrue(part, asked.last().contains(part))
    }

    @Test
    fun songSearchPagesWithAnOffset() {
        val found = client("\"searchResult3\":{\"song\":[{\"id\":\"s1\",\"title\":\"Blue\"}]}").searchSongs("blue", 200, 400)
        assertEquals(listOf("Blue"), found.map { it.title })
        for (part in listOf("songCount=200", "songOffset=400", "albumCount=0", "artistCount=0")) assertTrue(part, asked.last().contains(part))
    }

    @Test
    fun songsByGenreAreRead() {
        val found = client("\"songsByGenre\":{\"song\":[{\"id\":\"s1\",\"title\":\"Blue\"}]}").songsByGenre("Jazz", 500, 1000)
        assertEquals(listOf("Blue"), found.map { it.title })
        for (part in listOf("getSongsByGenre", "genre=Jazz", "count=500", "offset=1000")) assertTrue(part, asked.last().contains(part))
    }

    @Test
    fun theTokenMatchesTheDocumentedExample() {
        assertEquals("26719a1196d2a940705a59634eb18eab", Subsonic.token("sesame", "c19b2d"))
    }

    @Test
    fun everyCallCarriesTheSignInAndNeverThePassword() {
        val url = client("\"x\":1").url("getAlbum", "id" to "a b&c")
        assertTrue(url.startsWith("https://music.example.org/rest/getAlbum.view?"))
        for (part in listOf("u=ann", "t=26719a1196d2a940705a59634eb18eab", "s=c19b2d", "v=1.16.1", "c=MachTunes", "f=json", "id=a+b%26c")) {
            assertTrue(part, url.contains(part))
        }
        assertTrue(!url.contains("sesame"))
    }

    @Test
    fun theAddressIsTidied() {
        assertEquals("https://m.example.org", Subsonic.address(" https://m.example.org/ "))
        assertEquals("https://m.example.org/music", Subsonic.address("https://m.example.org/music/rest/"))
    }

    @Test
    fun aRefusedSignInIsReportedInPlainWords() {
        val refused = Subsonic(MusicServer("https://m.example.org", "ann", "wrong", "", Auth.TOKEN), "aa") {
            """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":40,"message":"Wrong username or password"}}}"""
        }
        try {
            refused.ping()
            fail()
        } catch (e: SubsonicException) {
            assertEquals(40, e.code)
            assertEquals("Wrong user name or password", e.message)
        }
    }

    @Test
    fun anAnswerThatIsNotSubsonicIsAnError() {
        val odd = Subsonic(MusicServer("https://m.example.org", "ann", "x", "", Auth.TOKEN), "aa") { "<html>Welcome</html>" }
        try {
            odd.ping()
            fail()
        } catch (e: java.io.IOException) {
            assertEquals("The server sent an answer that could not be read", e.message)
        }
    }

    @Test
    fun albumListsAreRead() {
        val albums = client(
            """"albumList2":{"album":[
                {"id":"al-1","name":"First","artist":"Ann","coverArt":"al-1_0","songCount":9,"year":2019},
                {"id":"al-2","name":"Second"}]}"""
        ).albums(Subsonic.NEWEST, 20)
        assertEquals(listOf("First", "Second"), albums.map { it.name })
        assertEquals("Ann", albums[0].artist)
        assertEquals(2019, albums[0].year)
        assertTrue(albums[0].art!!.contains("/rest/getCoverArt.view?"))
        assertTrue(albums[0].art!!.contains("id=al-1_0"))
        assertNull(albums[1].artist)
        assertNull(albums[1].art)
        assertTrue(asked.single().contains("type=newest"))
        assertTrue(asked.single().contains("size=20"))
    }

    @Test
    fun anEmptyAlbumListIsEmpty() {
        assertTrue(client(""""albumList2":{}""").albums(Subsonic.RECENT, 20).isEmpty())
    }

    @Test
    fun anAlbumKeepsItsTracksInOrder() {
        val album = client(
            """"album":{"id":"al-1","name":"First","artist":"Ann","year":2019,"coverArt":"al-1_0","song":[
                {"id":"t1","title":"One","artist":"Ann","album":"First","duration":185,"coverArt":"t1_0"},
                {"id":"t2","title":"Two","duration":61}]}"""
        ).album("al-1")
        assertEquals("First", album.title)
        assertEquals("Ann", album.artist)
        assertEquals(listOf("One", "Two"), album.tracks.map { it.title })
        assertEquals(185_000L, album.tracks[0].durationMs)
        assertTrue(album.tracks[1].audio.contains("/rest/stream.view?"))
        assertTrue(album.tracks[1].audio.contains("id=t2"))
        assertNull(album.tracks[1].art)
    }

    @Test
    fun aPlaylistIsReadFromItsEntries() {
        val list = client(""""playlist":{"id":"p1","name":"Mix","entry":[{"id":"t9","title":"Nine","duration":10}]}""").playlist("p1")
        assertEquals("Mix", list.title)
        assertEquals(listOf("Nine"), list.tracks.map { it.title })
    }

    @Test
    fun playlistsAndArtistAlbumsAreRead() {
        assertEquals(
            listOf("Mix"),
            client(""""playlists":{"playlist":[{"id":"p1","name":"Mix","songCount":3}]}""").playlists().map { it.name }
        )
        assertEquals(
            listOf("First"),
            client(""""artist":{"id":"ar-1","name":"Ann","album":[{"id":"al-1","name":"First"}]}""").artist("ar-1").albums.map { it.name }
        )
    }

    @Test
    fun searchSortsWhatWasFound() {
        val found = client(
            """"searchResult3":{"artist":[{"id":"ar-1","name":"Ann"},{"id":"ar-2","name":"Guest","albumCount":0}],"album":[{"id":"al-1","name":"First"}],
                "song":[{"id":"t1","title":"One"}]}"""
        ).search("an n", 40)
        assertEquals(listOf("Ann"), found.artists.map { it.name })
        assertEquals(listOf("First"), found.albums.map { it.name })
        assertEquals(listOf("One"), found.tracks.map { it.title })
        assertTrue(asked.single().contains("query=an+n"))
    }

    @Test
    fun aSearchThatFindsNothingIsEmpty() {
        val found = client(""""searchResult3":{}""").search("zz", 40)
        assertTrue(found.artists.isEmpty() && found.albums.isEmpty() && found.tracks.isEmpty())
    }

    @Test
    fun anAlbumSaysWhetherItIsAFavourite() {
        val starred = client(""""album":{"id":"a1","name":"First","starred":"2026-01-01T00:00:00Z","song":[]}""").album("a1")
        assertTrue(starred.starred)
        assertEquals("a1", starred.id)
        assertTrue(!client(""""album":{"id":"a1","name":"First","song":[]}""").album("a1").starred)
    }

    private val oneSong = """{"subsonic-response":{"status":"ok","version":"1.16.1","album":{"id":"a1","name":"A","song":[{"id":"t1","title":"One"}]}}}"""

    @Test
    fun syncedLyricsArePreferred() {
        val api = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") {
            asked.add(it)
            if (it.contains("getOpenSubsonicExtensions")) ok(""","openSubsonicExtensions":[{"name":"songLyrics","versions":[1]}]""")
            else ok(""","lyricsList":{"structuredLyrics":[{"synced":false,"line":[{"value":"plain"}]},{"synced":true,"line":[{"start":0,"value":"one"},{"start":4000,"value":"two"}]}]}""")
        }
        val lyrics = api.lyrics(Track("s1", "Song", "Ann", null, 0, null, "", false))
        assertTrue(lyrics!!.synced)
        assertEquals(listOf("one", "two"), lyrics.lines.map { it.text })
        assertEquals(4000L, lyrics.lines[1].startMs)
        assertTrue(asked.last().contains("getLyricsBySongId.view") && asked.last().contains("id=s1"))
    }

    @Test
    fun classicLyricsAreSplitIntoLines() {
        val api = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") {
            asked.add(it)
            if (it.contains("getOpenSubsonicExtensions")) ok() else ok(""","lyrics":{"artist":"Ann","title":"Song","value":"a\nb"}""")
        }
        val lyrics = api.lyrics(Track("s1", "Song", "Ann", null, 0, null, "", false))
        assertTrue(!lyrics!!.synced)
        assertEquals(listOf("a", "b"), lyrics.lines.map { it.text })
        assertTrue(asked.last().contains("getLyrics.view") && asked.last().contains("artist=Ann") && asked.last().contains("title=Song"))
    }

    @Test
    fun aServerWithoutExtensionsFallsBackToClassicLyricsAndAsksOnce() {
        val api = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") {
            asked.add(it)
            if (it.contains("getOpenSubsonicExtensions")) throw java.io.IOException("The address answered 404")
            ok(""","lyrics":{"value":"a"}""")
        }
        val track = Track("s1", "Song", "Ann", null, 0, null, "", false)
        assertEquals(listOf("a"), api.lyrics(track)!!.lines.map { it.text })
        api.lyrics(track)
        assertEquals(1, asked.count { it.contains("getOpenSubsonicExtensions") })
    }

    @Test
    fun playlistsAndUntaggedDiscsGetNoHeadings() {
        fun song(id: String, disc: Int) = Track(id, id, null, null, 0, null, "", false, disc = disc)
        val twoDiscs = listOf(song("a", 1), song("b", 2))
        assertEquals(listOf(AlbumRow(-1, 1), AlbumRow(0, 1), AlbumRow(-1, 2), AlbumRow(1, 2)), albumRows(twoDiscs, true))
        assertEquals(listOf(AlbumRow(0, 1), AlbumRow(1, 2)), albumRows(twoDiscs, false))
        val mixed = listOf(song("a", 0), song("b", 1), song("c", 2))
        assertEquals(listOf(0, 1, 2), albumRows(mixed, true).map { it.track })
    }

    @Test
    fun anArtistStillLoadsWhenTopSongsAndInfoFail() {
        val api = client(""""artist":{"id":"ar-1","name":"Ann","album":[{"id":"al-1","name":"First"}]}""")
        val failing = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") {
            if (it.contains("getArtist.view")) ok(""","artist":{"id":"ar-1","name":"Ann","album":[{"id":"al-1","name":"First"}]}""")
            else throw java.io.IOException("The server refused the request")
        }
        val loaded = kotlinx.coroutines.runBlocking { loadArtist(failing, "ar-1", "Ann") }
        assertEquals(listOf("First"), loaded.page.albums.map { it.name })
        assertTrue(loaded.top.isEmpty() && loaded.info.similar.isEmpty() && loaded.info.biography == null)
        assertEquals("Ann", api.artist("ar-1").artist.name)
    }

    @Test
    fun theLibraryRowShowsWhileALibraryIsChosen() {
        assertTrue(!MusicSettings.canChooseLibrary(1, null))
        assertTrue(MusicSettings.canChooseLibrary(2, null))
        assertTrue(MusicSettings.canChooseLibrary(0, "2"))
    }

    @Test
    fun aLongQueueIsSavedAsAWindowAroundTheCurrentTrack() {
        val ids = (0 until 500).map { "t$it" }
        val window = queueWindow(ids, 300, 200)
        assertEquals(200, window.ids.size)
        assertEquals("t250", window.ids.first())
        assertEquals("t300", window.ids[window.current])
        assertEquals(ids, queueWindow(ids, 10, 1000).ids)
        assertEquals("t499", queueWindow(ids, 499, 200).let { it.ids[it.current] })
    }

    @Test
    fun theLyricsOffsetMovesEveryLine() {
        val api = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") {
            if (it.contains("getOpenSubsonicExtensions")) ok(""","openSubsonicExtensions":[{"name":"songLyrics","versions":[1]}]""")
            else ok(""","lyricsList":{"structuredLyrics":[{"synced":true,"offset":1000,"line":[{"start":500,"value":"one"},{"start":4000,"value":"two"}]}]}""")
        }
        val lyrics = api.lyrics(Track("s1", "Song", "Ann", null, 0, null, "", false))!!
        assertEquals(listOf(0L, 3000L), lyrics.lines.map { it.startMs })
    }

    @Test
    fun aChosenLibraryKeepsOnlyGenresItHas() {
        val genres = """{"subsonic-response":{"status":"ok","version":"1.16.1","genres":{"genre":[{"value":"Rock","albumCount":3},{"value":"Jazz","albumCount":2}]}}}"""
        fun albums(found: Boolean) = """{"subsonic-response":{"status":"ok","version":"1.16.1","albumList2":{${if (found) "\"album\":[{\"id\":\"a\",\"name\":\"A\"}]" else ""}}}}"""
        val narrowed = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa", folder = "2") {
            when {
                it.contains("getGenres") -> genres
                it.contains("genre=Rock") -> albums(true)
                else -> albums(false)
            }
        }
        assertEquals(listOf("Rock"), narrowed.genres().map { it.key })
        val all = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") { asked.add(it); genres }
        assertEquals(listOf("Rock", "Jazz"), all.genres().map { it.key })
        assertEquals(1, asked.size)
    }

    @Test
    fun onlyPlaylistsTheUserCanEditAreOffered() {
        val lists = client(
            """"playlists":{"playlist":[{"id":"1","name":"Mine","owner":"ann"},{"id":"2","name":"Theirs","owner":"bo"},{"id":"3","name":"Smart","owner":"ann","readonly":true}]}"""
        ).playlists()
        assertEquals(listOf("Mine"), editablePlaylists(lists, "ann").map { it.name })
        assertEquals(listOf("Mine", "Theirs"), editablePlaylists(lists, "").map { it.name })
    }

    @Test
    fun aRatingIsSetAndCleared() {
        val api = client("\"x\":1")
        api.setRating("s1", 4)
        api.setRating("s1", 0)
        assertTrue(asked[0].contains("setRating.view") && asked[0].contains("id=s1") && asked[0].contains("rating=4"))
        assertTrue(asked[1].contains("rating=0"))
    }

    @Test
    fun ratingsAreRead() {
        val album = client(""""album":{"id":"a1","name":"A","song":[{"id":"t1","title":"One","userRating":3},{"id":"t2","title":"Two"}]}""").album("a1")
        assertEquals(3, album.tracks[0].rating)
        assertEquals(0, album.tracks[1].rating)
        val listed = client(""""albumList2":{"album":[{"id":"a1","name":"A","userRating":5},{"id":"a2","name":"B"}]}""").albums("highest", 2)
        assertEquals(listOf(5, 0), listed.map { it.rating })
    }

    @Test
    fun aPlaylistIsCreatedWithItsFirstSong() {
        client("\"x\":1").createPlaylist("Road trip", "s1")
        val url = asked.single()
        for (part in listOf("createPlaylist.view", "name=Road+trip", "songId=s1")) assertTrue(part, url.contains(part))
    }

    @Test
    fun aSongIsAddedAndRemovedByIndex() {
        val api = client("\"x\":1")
        api.addToPlaylist("p1", "s1")
        api.removeFromPlaylist("p1", 3)
        assertTrue(asked[0].contains("updatePlaylist.view") && asked[0].contains("playlistId=p1") && asked[0].contains("songIdToAdd=s1"))
        assertTrue(asked[1].contains("updatePlaylist.view") && asked[1].contains("playlistId=p1") && asked[1].contains("songIndexToRemove=3"))
    }

    @Test
    fun randomSongsAreRead() {
        val songs = client(""""randomSongs":{"song":[{"id":"t1","title":"One"},{"id":"t2","title":"Two"}]}""").randomSongs(100)
        assertEquals(2, songs.size)
        assertTrue(asked.single().contains("getRandomSongs.view"))
        assertTrue(asked.single().contains("size=100"))
    }

    @Test
    fun theQueueIsSavedTrackByTrack() {
        client("\"x\":1").savePlayQueue(listOf("a", "b"), "b", 4000)
        val url = asked.single()
        for (part in listOf("savePlayQueue.view", "id=a&id=b", "current=b", "position=4000")) assertTrue(part, url.contains(part))
    }

    @Test
    fun aSavedQueueIsRead() {
        val queue = client(""""playQueue":{"current":"b","position":4000,"entry":[{"id":"a","title":"A"},{"id":"b","title":"B"}]}""").playQueue()
        assertEquals(1, queue?.current)
        assertEquals(4000L, queue?.positionMs)
        assertEquals(2, queue?.tracks?.size)
    }

    @Test
    fun noSavedQueueIsNothing() {
        assertNull(client(""""playQueue":{}""").playQueue())
        assertNull(client("\"x\":1").playQueue())
    }

    @Test
    fun anArtistPageReadsItsAlbumsAndFavourite() {
        val page = client(""""artist":{"id":"ar-1","name":"Ann","starred":"2026-01-01T00:00:00Z","album":[{"id":"al-1","name":"First"},{"id":"al-2","name":"Second"}]}""").artist("ar-1")
        assertEquals("Ann", page.artist.name)
        assertTrue(page.artist.starred)
        assertEquals(listOf("First", "Second"), page.albums.map { it.name })
    }

    @Test
    fun artistInfoIsRead() {
        val info = client(
            """"artistInfo2":{"biography":"Born <b>somewhere</b>","largeImageUrl":"https://img/x.jpg","similarArtist":[{"id":"ar-2","name":"Bo"},{"id":"ar-3","name":"Cy"}]}"""
        ).artistInfo("ar-1")
        assertEquals("Born <b>somewhere</b>", info.biography)
        assertEquals("https://img/x.jpg", info.image)
        assertEquals(listOf("Bo", "Cy"), info.similar.map { it.name })
    }

    @Test
    fun emptyArtistInfoIsEmpty() {
        val info = client(""""artistInfo2":{}""").artistInfo("ar-1")
        assertNull(info.biography)
        assertNull(info.image)
        assertTrue(info.similar.isEmpty())
    }

    @Test
    fun topSongsAskByName() {
        client(""""topSongs":{"song":[{"id":"t1","title":"One"}]}""").topSongs("Sigur Rós", 10)
        val url = asked.single()
        for (part in listOf("getTopSongs.view", "artist=Sigur+R%C3%B3s", "count=10")) assertTrue(part, url.contains(part))
    }

    @Test
    fun releasesSplitIntoAlbumsAndEpsAndSingles() {
        val albums = client(
            """"artist":{"id":"ar-1","name":"Ann","album":[{"id":"1","name":"A","releaseTypes":["Album"]},{"id":"2","name":"B","releaseTypes":["EP"]},
                {"id":"3","name":"C","releaseTypes":["single"]},{"id":"4","name":"D"}]}"""
        ).artist("ar-1").albums
        val (full, short) = releaseGroups(albums)
        assertEquals(listOf("A", "D"), full.map { it.name })
        assertEquals(listOf("B", "C"), short.map { it.name })
    }

    @Test
    fun tracksKnowTheirDisc() {
        val tracks = client(""""album":{"id":"a1","name":"A","song":[{"id":"t1","title":"One","track":2,"discNumber":1},{"id":"t2","title":"Two","track":1,"discNumber":2}]}""").album("a1").tracks
        assertEquals(2, tracks[0].number)
        assertEquals(1, tracks[0].disc)
        assertEquals(2, tracks[1].disc)
    }

    @Test
    fun oneDiscIsNotSplit() {
        val one = client(""""album":{"id":"a1","name":"A","song":[{"id":"t1","title":"One","discNumber":1},{"id":"t2","title":"Two","discNumber":1}]}""").album("a1").tracks
        assertEquals(1, discs(one).size)
        val none = client(""""album":{"id":"a1","name":"A","song":[{"id":"t1","title":"One"},{"id":"t2","title":"Two"}]}""").album("a1").tracks
        assertEquals(1, discs(none).size)
    }

    @Test
    fun foldersAreListed() {
        val folders = client(""""musicFolders":{"musicFolder":[{"id":1,"name":"Music"},{"id":2,"name":"Classical"}]}""").folders()
        assertEquals(listOf("1", "2"), folders.map { it.id })
        assertEquals(listOf("Music", "Classical"), folders.map { it.name })
    }

    @Test
    fun aChosenFolderNarrowsLists() {
        val list = """{"subsonic-response":{"status":"ok","version":"1.16.1","albumList2":{}}}"""
        Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa", folder = "2") { asked.add(it); list }.albums("newest", 5)
        assertTrue(asked.last().contains("musicFolderId=2"))
        Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") { asked.add(it); list }.albums("newest", 5)
        assertTrue(!asked.last().contains("musicFolderId"))
    }

    @Test
    fun aSongWithoutReplayGainHasNoGain() {
        val track = client(""""album":{"id":"a1","name":"A","song":[{"id":"t1","title":"One"}]}""").album("a1").tracks[0]
        assertNull(track.trackGain)
        assertNull(track.albumGain)
        val gained = client(""""album":{"id":"a1","name":"A","song":[{"id":"t1","title":"One","replayGain":{"trackGain":-5.5,"albumGain":-6}}]}""").album("a1").tracks[0]
        assertEquals(-5.5f, gained.trackGain)
        assertEquals(-6f, gained.albumGain)
    }

    @Test
    fun originalQualityStreamsTheFile() {
        val audio = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa", quality = 0) { oneSong }.album("a1").tracks[0].audio
        assertTrue(!audio.contains("maxBitRate") && !audio.contains("format="))
    }

    @Test
    fun aCappedQualityAsksForMp3() {
        val audio = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa", quality = 192) { oneSong }.album("a1").tracks[0].audio
        for (part in listOf("maxBitRate=192", "format=mp3", "estimateContentLength=true")) assertTrue(part, audio.contains(part))
    }

    @Test
    fun nowPlayingIsNotASubmission() {
        client("\"x\":1").scrobble("s1", false, 5)
        val url = asked.single()
        for (part in listOf("scrobble.view", "id=s1", "submission=false", "time=5")) assertTrue(part, url.contains(part))
    }

    private fun ok(extra: String = "") = """{"subsonic-response":{"status":"ok","version":"1.16.1"$extra}}"""

    private fun failed(code: Int) = """{"subsonic-response":{"status":"failed","version":"1.16.1","error":{"code":$code}}}"""

    private val keys = ""","openSubsonicExtensions":[{"name":"apiKeyAuthentication","versions":[1]}]"""

    @Test
    fun anApiKeySignsInAloneAndAPasswordFallbackSendsThePassword() {
        val byKey = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "k-1", Auth.KEY), "aa") { ok() }.url("ping")
        assertTrue(byKey.contains("apiKey=k-1"))
        assertTrue(!byKey.contains("u=") && !byKey.contains("t=") && !byKey.contains("p="))
        val byPassword = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.PASSWORD), "aa") { ok() }.url("ping")
        assertTrue(byPassword.contains("u=ann"))
        assertTrue(byPassword.contains("p=enc%3A736573616d65"))
        assertTrue(!byPassword.contains("t="))
    }

    @Test
    fun aKeyIsUsedOnlyWhenTheServerOffersKeys() {
        val offered = Subsonic.connect("https://m.example.org", "", "", "k-1", "aa") {
            asked.add(it)
            if (it.contains("getOpenSubsonicExtensions")) ok(keys) else ok()
        }
        assertEquals(Auth.KEY, offered)
        assertTrue(!asked[0].contains("u=") && !asked[0].contains("apiKey="))
        assertTrue(asked[1].contains("apiKey=k-1"))
        val notOffered = Subsonic.connect("https://m.example.org", "ann", "sesame", "k-1", "aa") { ok() }
        assertEquals(Auth.TOKEN, notOffered)
        val unknownCall = Subsonic.connect("https://m.example.org", "ann", "sesame", "k-1", "aa") {
            if (it.contains("getOpenSubsonicExtensions")) throw java.io.IOException("The address answered 404") else ok()
        }
        assertEquals(Auth.TOKEN, unknownCall)
    }

    @Test
    fun withoutAKeyTheExtensionsAreNotAsked() {
        assertEquals(Auth.TOKEN, Subsonic.connect("https://m.example.org", "ann", "sesame", "", "aa") {
            asked.add(it)
            ok()
        })
        assertTrue(asked.single().contains("/rest/ping.view?"))
    }

    @Test
    fun aServerThatCannotCheckATokenGetsThePasswordOnlyOverHttps() {
        val fetch: (String) -> String = { if (it.contains("t=")) failed(41) else ok() }
        assertEquals(Auth.PASSWORD, Subsonic.connect("https://m.example.org", "ann", "sesame", "", "aa", fetch))
        try {
            Subsonic.connect("http://m.example.org", "ann", "sesame", "", "aa") {
                asked.add(it)
                fetch(it)
            }
            fail()
        } catch (e: SubsonicException) {
            assertEquals(41, e.code)
        }
        assertTrue(asked.none { it.contains("p=") })
    }

    @Test
    fun aWrongPasswordIsNotRetriedAnotherWay() {
        try {
            Subsonic.connect("https://m.example.org", "ann", "nope", "", "aa") {
                asked.add(it)
                failed(40)
            }
            fail()
        } catch (e: SubsonicException) {
            assertEquals(40, e.code)
        }
        assertEquals(1, asked.size)
    }

    @Test
    fun albumPagesAreAskedByOffsetGenreAndYears() {
        val client = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") {
            asked.add(it)
            ok(""","albumList2":{"album":[{"id":"z","name":"Last","starred":"2026-11-24T10:00:05.123Z"}]}""")
        }
        assertEquals(1, client.albums(Subsonic.A_TO_Z, 200, 400).size)
        assertTrue(asked[0].contains("type=alphabeticalByName") && asked[0].contains("size=200") && asked[0].contains("offset=400"))
        val album = client.genreAlbums("Trip-Hop & Soul", 200, 0).single()
        assertTrue(asked[1].contains("type=byGenre") && asked[1].contains("genre=Trip-Hop+%26+Soul"))
        assertEquals(1795514405000L, album.starredAt)
        client.yearAlbums(2010, 2019, 200, 200)
        assertTrue(asked[2].contains("type=byYear") && asked[2].contains("fromYear=2010") && asked[2].contains("toYear=2019") && asked[2].contains("offset=200"))
    }

    @Test
    fun genresAreOrderedByAlbumsAndEmptyOnesLeftOut() {
        val genres = client(""""genres":{"genre":[{"value":"Rock","albumCount":6},{"value":"Unused","albumCount":0},{"value":"Electronic","albumCount":10}]}""").genres()
        assertEquals(listOf("Electronic" to 10, "Rock" to 6), genres.map { it.name to it.count })
    }

    @Test
    fun onlyDecadesWithAlbumsAreOffered() {
        val decades = Subsonic(MusicServer("https://m.example.org", "ann", "sesame", "", Auth.TOKEN), "aa") {
            asked.add(it)
            if (it.contains("fromYear=2010") || it.contains("fromYear=1990")) ok(""","albumList2":{"album":[{"id":"a","name":"A"}]}""") else ok(""","albumList2":{}""")
        }.decades(2026, 1990)
        assertEquals(listOf("2010s", "1990s"), decades.map { it.name })
        assertEquals(listOf("2010", "1990"), decades.map { it.key })
        assertEquals(4, asked.size)
    }

    @Test
    fun aStarDateIsReadAndABadOneIsZero() {
        assertEquals(1795514405000L, Subsonic.time("2026-11-24T10:00:05Z"))
        assertEquals(0L, Subsonic.time("yesterday"))
        assertEquals(0L, Subsonic.time(null))
    }

    @Test
    fun theArtistListLeavesOutArtistsWithNoAlbums() {
        val artists = client(
            """"artists":{"index":[{"name":"A","artist":[{"id":"1","name":"Ann","albumCount":2,"starred":"2026-01-01T00:00:00Z"}]},
                {"name":"B","artist":[{"id":"2","name":"Bo","albumCount":0},{"id":"3","name":"Bea","albumCount":1}]}]}"""
        ).artists()
        assertEquals(listOf("Ann", "Bea"), artists.map { it.name })
        assertEquals(listOf(true, false), artists.map { it.starred })
    }

    @Test
    fun favouritesAreReadAndSetByKind() {
        val starred = client(
            """"starred2":{"artist":[{"id":"ar-1","name":"Ann","albumCount":1,"starred":"x"}],
                "album":[{"id":"al-1","name":"First","starred":"x"}],"song":[{"id":"t1","title":"One","starred":"x"}]}"""
        ).starred()
        assertTrue(starred.artists.single().starred && starred.albums.single().starred && starred.tracks.single().starred)
        val sender = client("\"x\":1")
        sender.setStarred(starred.albums.single(), true)
        sender.setStarred(starred.artists.single(), false)
        sender.setStarred(starred.tracks.single(), true)
        assertTrue(asked[1].contains("/rest/star.view?") && asked[1].contains("albumId=al-1"))
        assertTrue(asked[2].contains("/rest/unstar.view?") && asked[2].contains("artistId=ar-1"))
        assertTrue(asked[3].contains("/rest/star.view?") && asked[3].contains("&id=t1"))
    }

    @Test
    fun shuffleKeepsTheCurrentTrackFirstAndPlaysEveryOtherOnce() {
        val order = Shuffle.order(6, 3, Random(7))
        assertEquals(3, order[0])
        assertEquals(listOf(0, 1, 2, 3, 4, 5), order.sorted())
        assertEquals(listOf(0), Shuffle.order(1, 0, Random(7)).toList())
    }

    @Test
    fun repeatStepsThroughOffAllAndOne() {
        assertEquals(Player.REPEAT_MODE_ALL, Repeat.next(Player.REPEAT_MODE_OFF))
        assertEquals(Player.REPEAT_MODE_ONE, Repeat.next(Player.REPEAT_MODE_ALL))
        assertEquals(Player.REPEAT_MODE_OFF, Repeat.next(Player.REPEAT_MODE_ONE))
    }

    @Test
    fun anAlbumKeepsItsGenreAndLength() {
        val album = client(
            """"albumList2":{"album":[{"id":"al-1","name":"Ágætis byrjun","artist":"Sigur Rós","genre":"Post-rock","duration":3621}]}"""
        ).albums(Subsonic.NEWEST, 20).single()
        assertEquals("Post-rock", album.genre)
        assertEquals(3621, album.durationS)
    }

    @Test
    fun anAlbumPageKeepsItsGenre() {
        val album = client(""""album":{"id":"al-1","name":"First","genre":"Post-rock","song":[]}""").album("al-1")
        assertEquals("Post-rock", album.genre)
    }
}
