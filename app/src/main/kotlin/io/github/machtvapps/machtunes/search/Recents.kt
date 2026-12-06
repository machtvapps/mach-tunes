package io.github.machtvapps.machtunes.search

import android.content.Context
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.music.Album
import io.github.machtvapps.machtunes.music.Artist
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Station
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class Recent(val kind: String, val key: String, val data: JSONObject) {
    fun station(): Station = Station(
        data.getString("uuid"), data.getString("name"), data.getString("url"), text("favicon"), data.optBoolean("hls"),
        text("detail"), text("country"), text("codec"), data.optInt("bitrate")
    )

    fun show(): Show = Show(data.getString("feed"), data.getString("title"), text("author"), text("art"))

    fun album(): Album = Album(data.getString("id"), data.getString("name"), text("artist"), text("art"), data.optInt("songs"), data.optInt("year"), false)

    fun artist(): Artist = Artist(data.getString("id"), data.getString("name"), text("art"), false)

    fun book(): Book? = Books.unpack(JSONArray().put(data).toString()).firstOrNull()

    private fun text(name: String): String? = if (data.isNull(name)) null else data.optString(name).ifEmpty { null }
}

object Recents {
    const val STATION = "station"
    const val SHOW = "show"
    const val ALBUM = "album"
    const val ARTIST = "artist"
    const val BOOK = "book"
    private const val PREFS = "machtunes_search"
    private const val KEY = "recent"
    private const val MAX = 20

    fun of(station: Station) = Recent(
        STATION, station.uuid,
        JSONObject().put("uuid", station.uuid).put("name", station.name).put("url", station.url).put("favicon", station.favicon)
            .put("hls", station.hls).put("detail", station.detail).put("country", station.country).put("codec", station.codec)
            .put("bitrate", station.bitrate)
    )

    fun of(show: Show) = Recent(SHOW, show.feed, JSONObject().put("feed", show.feed).put("title", show.title).put("author", show.author).put("art", show.art))

    fun of(album: Album) = Recent(
        ALBUM, album.id,
        JSONObject().put("id", album.id).put("name", album.name).put("artist", album.artist).put("art", album.art)
            .put("songs", album.songCount).put("year", album.year)
    )

    fun of(artist: Artist) = Recent(ARTIST, artist.id, JSONObject().put("id", artist.id).put("name", artist.name).put("art", artist.art))

    fun of(book: Book) = Recent(BOOK, book.id, JSONArray(Books.pack(listOf(book))).getJSONObject(0))

    fun all(context: Context): List<Recent> = parse(prefs(context).getString(KEY, null))

    fun add(context: Context, recent: Recent) {
        val kept = listOf(recent) + all(context).filterNot { it.kind == recent.kind && it.key == recent.key }
        prefs(context).edit().putString(KEY, pack(kept.take(MAX))).apply()
    }

    fun pack(recents: List<Recent>): String {
        val array = JSONArray()
        for (recent in recents) array.put(JSONObject().put("kind", recent.kind).put("key", recent.key).put("data", recent.data))
        return array.toString()
    }

    fun parse(text: String?): List<Recent> {
        if (text == null) return emptyList()
        return try {
            val array = JSONArray(text)
            (0 until array.length()).map { place ->
                val json = array.getJSONObject(place)
                Recent(json.getString("kind"), json.getString("key"), json.getJSONObject("data"))
            }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
