package io.github.machtvapps.machtunes.music

import io.github.machtvapps.machtunes.library.Option
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class Auth { TOKEN, PASSWORD, KEY }

class MusicServer(val address: String, val user: String, val password: String, val apiKey: String, val auth: Auth)

data class Album(
    val id: String,
    val name: String,
    val artist: String?,
    val art: String?,
    val songCount: Int,
    val year: Int,
    val starred: Boolean,
    val starredAt: Long = 0,
    val genre: String? = null,
    val durationS: Int = 0,
    val releaseTypes: List<String> = emptyList(),
    val rating: Int = 0
)

data class Artist(val id: String, val name: String, val art: String?, val starred: Boolean, val starredAt: Long = 0)

data class Playlist(
    val id: String,
    val name: String,
    val art: String?,
    val songCount: Int,
    val changedAt: Long = 0,
    val owner: String? = null,
    val readonly: Boolean = false
)

fun editablePlaylists(lists: List<Playlist>, user: String): List<Playlist> =
    lists.filter { !it.readonly && (user.isEmpty() || it.owner == null || it.owner == user) }

class QueueWindow(val ids: List<String>, val current: Int)

fun queueWindow(ids: List<String>, current: Int, max: Int): QueueWindow {
    if (ids.size <= max) return QueueWindow(ids, current)
    val start = (current - max / 4).coerceIn(0, ids.size - max)
    return QueueWindow(ids.subList(start, start + max), current - start)
}

data class Track(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val art: String?,
    val audio: String,
    val starred: Boolean,
    val starredAt: Long = 0,
    val trackGain: Float? = null,
    val albumGain: Float? = null,
    val number: Int = 0,
    val disc: Int = 0,
    val rating: Int = 0
)

data class AlbumRow(val track: Int, val disc: Int)

fun albumRows(tracks: List<Track>, album: Boolean): List<AlbumRow> {
    val grouped = discs(tracks)
    val headed = album && grouped.size > 1 && tracks.all { it.disc > 0 }
    val rows = ArrayList<AlbumRow>()
    var at = 0
    for ((disc, group) in grouped) {
        if (headed) rows.add(AlbumRow(-1, disc))
        for (track in group) rows.add(AlbumRow(at++, disc))
    }
    return rows
}

fun discs(tracks: List<Track>): List<Pair<Int, List<Track>>> {
    val found = ArrayList<Pair<Int, MutableList<Track>>>()
    for (track in tracks) {
        val last = found.lastOrNull()
        if (last != null && last.first == track.disc) last.second.add(track) else found.add(track.disc to mutableListOf(track))
    }
    return found
}

class TrackList(
    val id: String,
    val title: String,
    val artist: String?,
    val art: String?,
    val year: Int,
    val tracks: List<Track>,
    val genre: String? = null,
    val starred: Boolean = false
)

class SavedQueue(val tracks: List<Track>, val current: Int, val positionMs: Long, val changedAt: Long)

class ArtistPage(val artist: Artist, val albums: List<Album>)

class ArtistInfo(val biography: String?, val image: String?, val similar: List<Artist>)

fun releaseGroups(albums: List<Album>): Pair<List<Album>, List<Album>> =
    albums.partition { album -> album.releaseTypes.none { it.equals("ep", true) || it.equals("single", true) } }

data class MusicFolder(val id: String, val name: String)

class Found(val artists: List<Artist>, val albums: List<Album>, val tracks: List<Track>)

class SubsonicException(val code: Int, message: String) : IOException(message)

class Subsonic(
    private val server: MusicServer,
    private val salt: String,
    private val quality: Int = 0,
    private val folder: String? = null,
    private val changed: () -> Unit = {},
    private val fetch: (String) -> String
) {
    private val sign: List<Pair<String, String>> = when (server.auth) {
        Auth.KEY -> listOf("apiKey" to server.apiKey)
        Auth.PASSWORD -> listOf("u" to server.user, "p" to "enc:" + server.password.toByteArray().joinToString("") { "%02x".format(it) })
        Auth.TOKEN -> listOf("u" to server.user, "t" to token(server.password, salt), "s" to salt)
    }

    fun url(method: String, vararg params: Pair<String, String>): String {
        val all = sign + listOf("v" to VERSION, "c" to CLIENT, "f" to "json") + params
        return address(server.address) + "/rest/" + method + ".view?" +
            all.joinToString("&") { (name, value) -> name + "=" + URLEncoder.encode(value, "UTF-8") }
    }

    fun ping() {
        call("ping")
    }

    fun albums(type: String, size: Int, offset: Int = 0): List<Album> =
        list(
            call("getAlbumList2", "type" to type, "size" to size.toString(), "offset" to offset.toString()).optJSONObject("albumList2"),
            "album"
        ).map { album(it) }

    fun genreAlbums(genre: String, size: Int, offset: Int): List<Album> = list(
        call("getAlbumList2", "type" to "byGenre", "genre" to genre, "size" to size.toString(), "offset" to offset.toString())
            .optJSONObject("albumList2"),
        "album"
    ).map { album(it) }

    fun yearAlbums(from: Int, to: Int, size: Int, offset: Int): List<Album> = list(
        call(
            "getAlbumList2",
            "type" to "byYear",
            "fromYear" to from.toString(),
            "toYear" to to.toString(),
            "size" to size.toString(),
            "offset" to offset.toString()
        ).optJSONObject("albumList2"),
        "album"
    ).map { album(it) }

    fun folders(): List<MusicFolder> = list(call("getMusicFolders").optJSONObject("musicFolders"), "musicFolder")
        .map { MusicFolder(it.optString("id"), it.optString("name")) }

    fun genres(): List<Option> = list(call("getGenres").optJSONObject("genres"), "genre")
        .mapNotNull { json -> text(json, "value")?.let { Option(it, it, json.optInt("albumCount")) } }
        .filter { it.count > 0 }
        .filter { folder == null || genreAlbums(it.key, 1, 0).isNotEmpty() }
        .sortedByDescending { it.count }

    fun decades(newest: Int, oldest: Int): List<Option> {
        val found = ArrayList<Option>()
        var start = newest - newest % 10
        while (start >= oldest) {
            if (yearAlbums(start, start + 9, 1, 0).isNotEmpty()) found.add(Option(start.toString(), start.toString() + "s", 0))
            start -= 10
        }
        return found
    }

    fun artists(): List<Artist> =
        list(call("getArtists").optJSONObject("artists"), "index").flatMap { list(it, "artist") }.filter { hasAlbums(it) }.map { artist(it) }

    fun artist(id: String): ArtistPage {
        val json = call("getArtist", "id" to id).getJSONObject("artist")
        return ArtistPage(artist(json), list(json, "album").map { album(it) })
    }

    fun artistInfo(id: String): ArtistInfo {
        val json = call("getArtistInfo2", "id" to id).optJSONObject("artistInfo2")
        return ArtistInfo(json?.let { text(it, "biography") }, json?.let { text(it, "largeImageUrl") }, list(json, "similarArtist").map { artist(it) })
    }

    fun topSongs(name: String, count: Int): List<Track> =
        list(call("getTopSongs", "artist" to name, "count" to count.toString()).optJSONObject("topSongs"), "song").map { track(it) }

    fun similarSongs(id: String, count: Int): List<Track> =
        list(call("getSimilarSongs2", "id" to id, "count" to count.toString()).optJSONObject("similarSongs2"), "song").map { track(it) }

    fun playlists(): List<Playlist> = list(call("getPlaylists").optJSONObject("playlists"), "playlist").map {
        Playlist(it.getString("id"), it.optString("name"), cover(it), it.optInt("songCount"), time(text(it, "changed")), text(it, "owner"), it.optBoolean("readonly"))
    }

    fun album(id: String): TrackList {
        val json = call("getAlbum", "id" to id).getJSONObject("album")
        return TrackList(
            id,
            json.optString("name"),
            text(json, "artist"),
            cover(json),
            json.optInt("year"),
            list(json, "song").map { track(it) },
            text(json, "genre"),
            json.has("starred")
        )
    }

    fun playlist(id: String): TrackList {
        val json = call("getPlaylist", "id" to id).getJSONObject("playlist")
        return TrackList(id, json.optString("name"), null, cover(json), 0, list(json, "entry").map { track(it) })
    }

    fun searchAlbums(query: String, size: Int, offset: Int): List<Album> = list(searched(query, "album", size, offset), "album").map { album(it) }

    fun searchArtists(query: String, size: Int, offset: Int): List<Artist> =
        list(searched(query, "artist", size, offset), "artist").filter { hasAlbums(it) }.map { artist(it) }

    fun searchSongs(query: String, size: Int, offset: Int): List<Track> = list(searched(query, "song", size, offset), "song").map { track(it) }

    fun songsByGenre(genre: String, count: Int, offset: Int): List<Track> = list(
        call("getSongsByGenre", "genre" to genre, "count" to count.toString(), "offset" to offset.toString()).optJSONObject("songsByGenre"),
        "song"
    ).map { track(it) }

    private fun searched(query: String, kind: String, size: Int, offset: Int): JSONObject? {
        val counts = listOf("artist", "album", "song").flatMap { name ->
            if (name == kind) listOf(name + "Count" to size.toString(), name + "Offset" to offset.toString()) else listOf(name + "Count" to "0")
        }
        return call("search3", "query" to query, *counts.toTypedArray()).optJSONObject("searchResult3")
    }

    fun search(query: String, count: Int): Found {
        val size = count.toString()
        return found(
            call("search3", "query" to query, "artistCount" to size, "albumCount" to size, "songCount" to size).optJSONObject("searchResult3")
        )
    }

    fun starred(): Found = found(call("getStarred2").optJSONObject("starred2"))

    fun setStarred(album: Album, starred: Boolean) = star("albumId", album.id, starred)

    fun setStarred(artist: Artist, starred: Boolean) = star("artistId", artist.id, starred)

    fun setStarred(track: Track, starred: Boolean) = star("id", track.id, starred)

    private var known: Set<String>? = null

    fun extensions(): Set<String> = known ?: try {
        val array = call("getOpenSubsonicExtensions").optJSONArray("openSubsonicExtensions") ?: JSONArray()
        (0 until array.length()).mapNotNull { array.optJSONObject(it)?.optString("name") }.toSet()
    } catch (e: IOException) {
        emptySet()
    }.also { known = it }

    fun lyrics(track: Track): Lyrics? {
        if (LYRICS in extensions()) {
            val all = list(call("getLyricsBySongId", "id" to track.id).optJSONObject("lyricsList"), "structuredLyrics")
            val chosen = all.firstOrNull { it.optBoolean("synced") } ?: all.firstOrNull() ?: return null
            val synced = chosen.optBoolean("synced")
            val offset = chosen.optLong("offset")
            val lines = list(chosen, "line").map {
                LyricLine(if (synced && it.has("start")) (it.optLong("start") - offset).coerceAtLeast(0) else null, it.optString("value"))
            }
            return if (lines.isEmpty()) null else Lyrics(synced, lines)
        }
        val params = listOfNotNull(track.artist?.let { "artist" to it }, "title" to track.title)
        val value = call("getLyrics", *params.toTypedArray()).optJSONObject("lyrics")?.let { text(it, "value") } ?: return null
        val lines = value.lines().map { LyricLine(null, it) }
        return if (lines.all { it.text.isBlank() }) null else Lyrics(false, lines)
    }

    fun setRating(id: String, rating: Int) {
        call("setRating", "id" to id, "rating" to rating.toString())
    }

    fun createPlaylist(name: String, songId: String) {
        call("createPlaylist", "name" to name, "songId" to songId)
        changed()
    }

    fun addToPlaylist(playlistId: String, songId: String) {
        call("updatePlaylist", "playlistId" to playlistId, "songIdToAdd" to songId)
        changed()
    }

    fun removeFromPlaylist(playlistId: String, index: Int) {
        call("updatePlaylist", "playlistId" to playlistId, "songIndexToRemove" to index.toString())
        changed()
    }

    fun randomSongs(size: Int): List<Track> =
        list(call("getRandomSongs", "size" to size.toString()).optJSONObject("randomSongs"), "song").map { track(it) }

    fun savePlayQueue(ids: List<String>, current: String?, positionMs: Long) {
        val params = ids.map { "id" to it } + listOfNotNull(current?.let { "current" to it }, "position" to positionMs.toString())
        call("savePlayQueue", *params.toTypedArray())
        changed()
    }

    fun playQueue(): SavedQueue? {
        val json = call("getPlayQueue").optJSONObject("playQueue") ?: return null
        val tracks = list(json, "entry").map { track(it) }
        if (tracks.isEmpty()) return null
        val current = tracks.indexOfFirst { it.id == text(json, "current") }.coerceAtLeast(0)
        return SavedQueue(tracks, current, json.optLong("position"), time(text(json, "changed")))
    }

    fun scrobble(id: String, submission: Boolean, at: Long) {
        call("scrobble", "id" to id, "submission" to submission.toString(), "time" to at.toString())
    }

    private fun star(name: String, id: String, starred: Boolean) {
        call(if (starred) "star" else "unstar", name to id)
        changed()
    }

    private fun found(json: JSONObject?): Found = Found(
        list(json, "artist").filter { hasAlbums(it) }.map { artist(it) },
        list(json, "album").map { album(it) },
        list(json, "song").map { track(it) }
    )

    private fun hasAlbums(json: JSONObject): Boolean = json.optInt("albumCount", 1) > 0

    private fun artist(json: JSONObject): Artist = Artist(json.getString("id"), json.optString("name"), cover(json), json.has("starred"), time(text(json, "starred")))

    private fun album(json: JSONObject): Album = Album(
        json.getString("id"),
        json.optString("name"),
        text(json, "artist"),
        cover(json),
        json.optInt("songCount"),
        json.optInt("year"),
        json.has("starred"),
        time(text(json, "starred")),
        text(json, "genre"),
        json.optInt("duration"),
        json.optJSONArray("releaseTypes")?.let { types -> (0 until types.length()).map { types.optString(it) } }.orEmpty(),
        json.optInt("userRating")
    )

    private fun track(json: JSONObject): Track {
        val id = json.getString("id")
        return Track(
            id,
            json.optString("title"),
            text(json, "artist"),
            text(json, "album"),
            json.optLong("duration") * 1000,
            cover(json),
            stream(id),
            json.has("starred"),
            time(text(json, "starred")),
            gain(json, "trackGain"),
            gain(json, "albumGain"),
            json.optInt("track"),
            json.optInt("discNumber"),
            json.optInt("userRating")
        )
    }

    private fun gain(json: JSONObject, name: String): Float? =
        json.optJSONObject("replayGain")?.takeIf { it.has(name) }?.optDouble(name)?.takeIf { !it.isNaN() }?.toFloat()

    private fun stream(id: String): String =
        if (quality == 0) url("stream", "id" to id)
        else url("stream", "id" to id, "maxBitRate" to quality.toString(), "format" to "mp3", "estimateContentLength" to "true")

    private fun cover(json: JSONObject): String? = text(json, "coverArt")?.let { cover(it) }

    fun cover(id: String): String = url("getCoverArt", "id" to id, "size" to COVER_SIZE)

    private fun text(json: JSONObject, name: String): String? = json.optString(name).ifEmpty { null }

    private fun list(json: JSONObject?, name: String): List<JSONObject> {
        val array = json?.optJSONArray(name) ?: JSONArray()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun call(method: String, vararg params: Pair<String, String>): JSONObject =
        try {
            val narrowed = if (folder != null && method in FOLDERED) arrayOf(*params, "musicFolderId" to folder) else params
            val body = JSONObject(fetch(url(method, *narrowed))).getJSONObject("subsonic-response")
            if (body.optString("status") != "ok") {
                val error = body.optJSONObject("error")
                val code = error?.optInt("code") ?: 0
                throw SubsonicException(
                    code,
                    when (code) {
                        40 -> "Wrong user name or password"
                        41 -> "The server does not accept a password sign-in for this user"
                        42 -> "The server does not accept this kind of sign-in"
                        44 -> "The API key is not valid"
                        50 -> "This user is not allowed to do that"
                        else -> error?.optString("message")?.ifEmpty { null } ?: "The server refused the request"
                    }
                )
            }
            body
        } catch (e: JSONException) {
            throw IOException("The server sent an answer that could not be read", e)
        }

    companion object {
        const val NEWEST = "newest"
        const val RECENT = "recent"
        const val RANDOM = "random"
        const val FREQUENT = "frequent"
        const val HIGHEST = "highest"
        const val A_TO_Z = "alphabeticalByName"
        private const val VERSION = "1.16.1"
        private const val CLIENT = "MachTunes"
        private const val COVER_SIZE = "600"
        private const val KEYS = "apiKeyAuthentication"
        private const val LYRICS = "songLyrics"
        private val FOLDERED = setOf("getAlbumList2", "search3", "getArtists", "getStarred2", "getRandomSongs", "getSongsByGenre")

        fun coverId(art: String): String? {
            val query = art.substringBefore('#').substringAfter("/rest/getCoverArt.view?", "")
            val pair = query.split('&').firstOrNull { it.startsWith("id=") } ?: return null
            return URLDecoder.decode(pair.removePrefix("id="), "UTF-8").ifEmpty { null }
        }

        fun token(password: String, salt: String): String =
            MessageDigest.getInstance("MD5").digest((password + salt).toByteArray()).joinToString("") { "%02x".format(it) }

        fun time(text: String?): Long {
            val head = text?.take(19) ?: return 0
            return try {
                val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                format.timeZone = TimeZone.getTimeZone("UTC")
                format.parse(head)?.time ?: 0
            } catch (e: ParseException) {
                0
            }
        }

        fun address(entered: String): String = entered.trim().trimEnd('/').removeSuffix("/rest").trimEnd('/')

        private fun advertisesKeys(address: String, fetch: (String) -> String): Boolean =
            try {
                val body = JSONObject(fetch(address(address) + "/rest/getOpenSubsonicExtensions.view?v=$VERSION&c=$CLIENT&f=json"))
                    .getJSONObject("subsonic-response")
                val array = body.optJSONArray("openSubsonicExtensions") ?: JSONArray()
                (0 until array.length()).any { array.optJSONObject(it)?.optString("name") == KEYS }
            } catch (e: JSONException) {
                false
            } catch (e: IOException) {
                false
            }

        fun connect(address: String, user: String, password: String, apiKey: String, salt: String, fetch: (String) -> String): Auth {
            fun client(auth: Auth) = Subsonic(MusicServer(address, user, password, apiKey, auth), salt, fetch = fetch)
            if (apiKey.isNotEmpty() && advertisesKeys(address, fetch)) {
                client(Auth.KEY).ping()
                return Auth.KEY
            }
            try {
                client(Auth.TOKEN).ping()
                return Auth.TOKEN
            } catch (e: SubsonicException) {
                if (e.code != 41) throw e
                if (!address.trim().startsWith("https://")) {
                    throw SubsonicException(41, "This server needs the password itself, which Mach Tunes sends only to an https:// address")
                }
                client(Auth.PASSWORD).ping()
                return Auth.PASSWORD
            }
        }
    }
}
