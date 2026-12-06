package io.github.machtvapps.machtunes.books

import io.github.machtvapps.machtunes.home.plainText
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.net.HttpStatus
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class ShelfServer(val address: String, val user: String, val password: String)

class ShelfLibrary(val id: String, val name: String)

class ShelfFilters(val genres: List<String>, val authors: List<Pair<String, String>>, val narrators: List<String>, val languages: List<String>)

class ShelfSeries(val id: String, val name: String, val cover: String?)

class Shelf(private val server: ShelfServer, private val call: (url: String, headers: Map<String, String>, body: String?) -> String) {
    private var token: String? = null
    private var expires = 0L

    @Synchronized
    fun token(now: Long = System.currentTimeMillis()): String {
        val held = token
        if (held != null && (expires == 0L || now < expires - EARLY_MS)) return held
        return login()
    }

    @Synchronized
    fun login(): String {
        val body = JSONObject().put("username", server.user).put("password", server.password).toString()
        val fresh = Http.json {
            val user = JSONObject(call(server.address + "/login", mapOf("x-return-tokens" to "true"), body)).optJSONObject("user")
            user?.let { text(it, "accessToken") ?: text(it, "token") }
        } ?: throw IOException("The server sent no sign-in token")
        token = fresh
        expires = expiry(fresh)
        return fresh
    }

    @Synchronized
    private fun forget() {
        token = null
    }

    fun headers(): Map<String, String> = mapOf("Authorization" to "Bearer " + token())

    private fun send(path: String, body: String? = null): String =
        try {
            call(server.address + path, headers(), body)
        } catch (e: HttpStatus) {
            if (e.code != 401) throw e
            forget()
            call(server.address + path, headers(), body)
        }

    fun libraries(): List<ShelfLibrary> = Http.json {
        val array = JSONObject(send("/api/libraries")).optJSONArray("libraries")
        val found = ArrayList<ShelfLibrary>()
        for (json in objects(array)) {
            if (json.optString("mediaType") != "book") continue
            found.add(ShelfLibrary(text(json, "id") ?: continue, text(json, "name").orEmpty()))
        }
        found
    }

    fun recent(library: String, limit: Int): List<Pair<Book, Long>> = Http.json {
        val results = JSONObject(send("/api/libraries/${Http.encode(library)}/items?limit=$limit&page=0&sort=addedAt&desc=1&minified=1"))
            .optJSONArray("results")
        objects(results).mapNotNull { json -> book(server.address, json)?.let { it to json.optLong("addedAt") } }
    }

    fun page(library: String, page: Int, size: Int, group: String? = null, value: String? = null, sort: String = "media.metadata.title", desc: Boolean = false): Pair<List<Book>, Boolean> = Http.json {
        val filter = if (group == null || value == null) "" else "&filter=" + Http.encode(group + "." + base64(value))
        val json = JSONObject(send("/api/libraries/${Http.encode(library)}/items?limit=$size&page=$page&sort=$sort${if (desc) "&desc=1" else ""}&minified=1$filter"))
        objects(json.optJSONArray("results")).mapNotNull { book(server.address, it) } to ((page + 1) * size < json.optInt("total"))
    }

    fun filters(library: String): ShelfFilters = Http.json {
        val json = JSONObject(send("/api/libraries/${Http.encode(library)}/filterdata"))
        fun strings(name: String): List<String> = json.optJSONArray(name)?.let { array ->
            (0 until array.length()).mapNotNull { array.optString(it).trim().ifEmpty { null } }
        }.orEmpty()
        fun named(name: String): List<Pair<String, String>> = objects(json.optJSONArray(name)).mapNotNull { entry ->
            val id = text(entry, "id") ?: return@mapNotNull null
            text(entry, "name")?.let { id to it }
        }
        ShelfFilters(strings("genres"), named("authors"), strings("narrators"), strings("languages"))
    }

    fun series(library: String, size: Int): List<ShelfSeries> = Http.json {
        val found = ArrayList<ShelfSeries>()
        var page = 0
        while (true) {
            val results = objects(JSONObject(send("/api/libraries/${Http.encode(library)}/series?limit=$size&page=$page&sort=name")).optJSONArray("results"))
            for (entry in results) {
                val id = text(entry, "id") ?: continue
                val name = text(entry, "name") ?: continue
                val cover = objects(entry.optJSONArray("books")).firstNotNullOfOrNull { book(server.address, it)?.thumb }
                found.add(ShelfSeries(id, name, cover))
            }
            if (results.size < size) break
            page++
        }
        found
    }

    fun search(library: String, query: String, limit: Int): List<Book> = Http.json {
        val array = JSONObject(send("/api/libraries/${Http.encode(library)}/search?q=${Http.encode(query)}&limit=$limit")).optJSONArray("book")
        objects(array).mapNotNull { hit -> hit.optJSONObject("libraryItem")?.let { book(server.address, it) } }
    }

    fun book(key: String): Book = Http.json {
        book(server.address, JSONObject(send("/api/items/${Http.encode(key)}?expanded=1")))
    } ?: throw IOException("The server sent a book that could not be read")

    fun progress(key: String): Stamp? =
        try {
            Http.json { stamp(JSONObject(send("/api/me/progress/${Http.encode(key)}"))) }
        } catch (e: HttpStatus) {
            if (e.code == 404) null else throw e
        }

    fun inProgress(): List<Pair<Book, Stamp>> = Http.json {
        val stamps = HashMap<String, Stamp>()
        for (json in objects(JSONObject(send("/api/me")).optJSONArray("mediaProgress"))) {
            if (!json.isNull("episodeId")) continue
            stamps[text(json, "libraryItemId") ?: continue] = stamp(json)
        }
        objects(JSONObject(send("/api/me/items-in-progress")).optJSONArray("libraryItems")).mapNotNull { json ->
            val book = book(server.address, json) ?: return@mapNotNull null
            stamps[book.key]?.let { book to it }
        }
    }

    fun open(key: String): String = Http.json {
        val body = JSONObject()
            .put("deviceInfo", JSONObject().put("clientName", "MachTunes"))
            .put("forceDirectPlay", true)
            .put("mediaPlayer", "exoplayer")
            .toString()
        text(JSONObject(send("/api/items/${Http.encode(key)}/play", body)), "id")
    } ?: throw IOException("The server did not start a listening session")

    fun sync(session: String, positionMs: Long, listenedMs: Long, durationMs: Long) {
        send("/api/session/${Http.encode(session)}/sync", times(positionMs, listenedMs, durationMs))
    }

    fun close(session: String, positionMs: Long, listenedMs: Long, durationMs: Long) {
        send("/api/session/${Http.encode(session)}/close", times(positionMs, listenedMs, durationMs))
    }

    companion object {
        private const val EARLY_MS = 60_000L
        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        fun address(typed: String): String = typed.trim().trimEnd('/')

        fun base64(text: String): String {
            val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
            val bytes = text.toByteArray()
            val out = StringBuilder()
            var index = 0
            while (index < bytes.size) {
                val a = bytes[index].toInt() and 0xFF
                val b = if (index + 1 < bytes.size) bytes[index + 1].toInt() and 0xFF else -1
                val c = if (index + 2 < bytes.size) bytes[index + 2].toInt() and 0xFF else -1
                out.append(table[a shr 2])
                out.append(table[((a and 3) shl 4) or (if (b < 0) 0 else b shr 4)])
                out.append(if (b < 0) '=' else table[((b and 15) shl 2) or (if (c < 0) 0 else c shr 6)])
                out.append(if (c < 0) '=' else table[c and 63])
                index += 3
            }
            return out.toString()
        }

        fun times(positionMs: Long, listenedMs: Long, durationMs: Long): String =
            JSONObject().put("currentTime", positionMs / 1000.0).put("timeListened", listenedMs / 1000.0).put("duration", durationMs / 1000.0)
                .toString()

        fun expiry(token: String): Long {
            val part = token.split('.').getOrNull(1) ?: return 0
            val bytes = ByteArrayOutputStream()
            var held = 0
            var bits = 0
            for (char in part) {
                val value = ALPHABET.indexOf(char)
                if (value < 0) break
                held = (held shl 6) or value
                bits += 6
                if (bits >= 8) {
                    bits -= 8
                    bytes.write((held shr bits) and 0xFF)
                }
            }
            return try {
                JSONObject(String(bytes.toByteArray())).optLong("exp") * 1000
            } catch (e: JSONException) {
                0
            }
        }

        fun stamp(json: JSONObject): Stamp =
            Stamp((json.optDouble("currentTime", 0.0) * 1000).toLong(), json.optBoolean("isFinished"), json.optLong("lastUpdate"))

        fun book(address: String, json: JSONObject): Book? {
            val key = text(json, "id") ?: return null
            val media = json.optJSONObject("media") ?: return null
            val metadata = media.optJSONObject("metadata") ?: return null
            val title = text(metadata, "title") ?: return null
            val author = text(metadata, "authorName")
                ?: objects(metadata.optJSONArray("authors")).mapNotNull { text(it, "name") }.joinToString(", ").ifEmpty { null }
            val cover = if (media.isNull("coverPath")) null else "$address/api/items/${Http.encode(key)}/cover"
            val files = objects(media.optJSONArray("tracks")).sortedBy { it.optInt("index") }.mapNotNull { track ->
                text(track, "contentUrl")?.let { BookFile(address + it, (track.optDouble("duration", 0.0) * 1000).toLong()) }
            }
            val chapters = objects(media.optJSONArray("chapters")).map {
                Chapter(text(it, "title").orEmpty(), (it.optDouble("start", 0.0) * 1000).toLong())
            }
            return Book(
                id = Book.SHELF + key,
                title = title,
                author = author,
                art = cover?.let { "$it?width=600" },
                thumb = cover?.let { "$it?width=200" },
                language = text(metadata, "language"),
                durationMs = (media.optDouble("duration", 0.0) * 1000).toLong(),
                files = files,
                chapters = chapters,
                description = plainText(text(metadata, "description")),
                genres = metadata.optJSONArray("genres")?.let { array -> (0 until array.length()).mapNotNull { array.optString(it).trim().ifEmpty { null } } }.orEmpty()
            )
        }

        private fun objects(array: JSONArray?): List<JSONObject> {
            if (array == null) return emptyList()
            return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
        }

        private fun text(json: JSONObject, name: String): String? = if (json.isNull(name)) null else json.optString(name).trim().ifEmpty { null }
    }
}
