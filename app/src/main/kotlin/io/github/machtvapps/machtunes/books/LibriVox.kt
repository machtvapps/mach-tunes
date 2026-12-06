package io.github.machtvapps.machtunes.books

import io.github.machtvapps.machtunes.home.plainText
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.net.HttpStatus

import org.json.JSONArray
import org.json.JSONObject

class ArchiveItem(val identifier: String, val title: String)

class Author(val last: String, val name: String, val years: String?)

class Fetched(val books: List<Book>, val raw: Int)

class LibriVox(private val fetch: (String) -> String) {

    fun recent(limit: Int, since: Long, offset: Int = 0): List<Book> = books("since=$since&sort_order=desc&limit=$limit&offset=$offset", false)

    fun genre(name: String, limit: Int, offset: Int): List<Book> =
        books("genre=" + Http.encode(name) + "&sort_order=desc&limit=$limit&offset=$offset", false)

    fun byAuthor(last: String, limit: Int, offset: Int): List<Book> =
        books("author=" + Http.encode(last) + "&sort_order=desc&limit=$limit&offset=$offset", false)

    fun titled(prefix: String, limit: Int, offset: Int): List<Book> =
        books("title=" + Http.encode("^$prefix") + "&sort_order=desc&limit=$limit&offset=$offset", false)

    fun everything(limit: Int, offset: Int): List<Book> = books("since=0&sort_order=desc&limit=$limit&offset=$offset", false)

    fun authors(): List<Author> = Http.json { authors(fetch(AUTHORS)) }

    fun book(key: String): Book? = books("id=" + Http.encode(key), true).firstOrNull()

    fun search(query: String, limit: Int): List<Book> {
        val byTitle = books("title=" + Http.encode("^$query") + "&limit=$limit", false)
        val byAuthor = books("author=" + Http.encode(query) + "&limit=$limit", false)
        return (byTitle + byAuthor).distinctBy { it.id }
    }

    fun mostListened(top: List<ArchiveItem>, pause: () -> Unit): List<Book> {
        val found = ArrayList<Book>()
        for (item in top) {
            match(item, books("title=" + Http.encode("^" + searchable(item.title)), true))?.let { found.add(it) }
            pause()
        }
        return found
    }

    fun top(rows: Int): List<ArchiveItem> = Http.json { archive(fetch(archiveUrl(rows))) }

    private fun books(query: String, extended: Boolean): List<Book> =
        try {
            Http.json { parse(fetch(url(query, extended))) }
        } catch (e: HttpStatus) {
            if (e.code == 404) emptyList() else throw e
        }

    companion object {
        const val BASE = "https://librivox.org/api/feed/audiobooks"
        const val AUTHORS = "https://librivox.org/api/feed/authors?format=json"

        fun authors(answer: String): List<Author> {
            val array = JSONObject(answer).optJSONArray("authors") ?: return emptyList()
            val found = LinkedHashMap<String, Author>()
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                val last = text(json, "last_name") ?: continue
                val name = listOfNotNull(text(json, "first_name"), last).joinToString(" ")
                val born = text(json, "dob")
                val years = if (born == null) null else born + "–" + text(json, "dod").orEmpty()
                if (name !in found) found[name] = Author(last, name, years)
            }
            return found.values.sortedWith(compareBy({ it.last.lowercase() }, { it.name.lowercase() }))
        }

        fun finished(books: List<Book>): List<Book> = books.filter { it.durationMs > 0 }

        fun by(books: List<Book>, name: String): List<Book> = books.filter { name in it.author.orEmpty().split(", ") }

        fun newest(lists: List<List<Book>>): List<Book> =
            lists.flatten().distinctBy { it.id }.sortedByDescending { it.key.toLongOrNull() ?: 0 }

        fun url(query: String, extended: Boolean): String = "$BASE?format=json&coverart=1" + (if (extended) "&extended=1" else "") + "&" + query

        fun archiveUrl(rows: Int): String =
            "https://archive.org/advancedsearch.php?q=collection%3Alibrivoxaudio&fl%5B%5D=identifier&fl%5B%5D=title" +
                "&sort%5B%5D=downloads+desc&rows=$rows&output=json"

        fun archive(text: String): List<ArchiveItem> {
            val docs = JSONObject(text).optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
            val items = ArrayList<ArchiveItem>()
            for (index in 0 until docs.length()) {
                val doc = docs.optJSONObject(index) ?: continue
                val identifier = text(doc, "identifier") ?: continue
                val title = text(doc, "title") ?: continue
                items.add(ArchiveItem(identifier, title))
            }
            return items
        }

        private val ARTICLE = Regex("^(the|an|a)\\s+", RegexOption.IGNORE_CASE)

        fun searchable(title: String): String = title.trim().replace(ARTICLE, "").substringBefore(',').substringBefore('(').trim()

        fun identifier(archive: String?): String = archive.orEmpty().trim().trimEnd('/').substringAfterLast('/')

        fun match(item: ArchiveItem, candidates: List<Book>): Book? = candidates.firstOrNull { identifier(it.archive) == item.identifier }

        fun inLanguage(books: List<Book>, language: String?): List<Book> =
            if (language == null) books else books.filter { it.language.equals(language, ignoreCase = true) }

        fun parse(text: String): List<Book> {
            val array = JSONObject(text).optJSONArray("books") ?: return emptyList()
            val books = ArrayList<Book>()
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                val id = text(json, "id") ?: continue
                val title = text(json, "title") ?: continue
                val sections = sections(json.optJSONArray("sections"))
                var start = 0L
                val chapters = sections.map { section ->
                    Chapter(section.first, start).also { start += section.second.durationMs }
                }
                val total = json.optLong("totaltimesecs") * 1000
                books.add(
                    Book(
                        id = Book.LIBRIVOX + id,
                        title = title,
                        author = authors(json.optJSONArray("authors")),
                        art = text(json, "coverart_jpg") ?: text(json, "coverart_thumbnail"),
                        thumb = text(json, "coverart_thumbnail") ?: text(json, "coverart_jpg"),
                        language = text(json, "language"),
                        durationMs = if (total > 0) total else start,
                        files = sections.map { it.second },
                        chapters = chapters,
                        archive = text(json, "url_iarchive"),
                        description = plainText(text(json, "description")),
                        genres = names(json.optJSONArray("genres")),
                        translator = authors(json.optJSONArray("translators"))
                    )
                )
            }
            return books
        }

        private fun sections(array: JSONArray?): List<Pair<String, BookFile>> {
            if (array == null) return emptyList()
            val found = ArrayList<Triple<Int, String, BookFile>>()
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                val audio = text(json, "listen_url") ?: continue
                val number = text(json, "section_number")?.toIntOrNull() ?: (index + 1)
                found.add(Triple(number, text(json, "title") ?: number.toString(), BookFile(audio, seconds(text(json, "playtime")) * 1000)))
            }
            return found.sortedBy { it.first }.map { it.second to it.third }
        }

        fun seconds(playtime: String?): Long {
            val parts = playtime.orEmpty().split(':').map { it.trim().toLongOrNull() ?: return 0 }
            return parts.fold(0L) { total, part -> total * 60 + part }
        }

        private fun authors(array: JSONArray?): String? {
            if (array == null) return null
            val names = ArrayList<String>()
            for (index in 0 until array.length()) {
                val json = array.optJSONObject(index) ?: continue
                val name = listOfNotNull(text(json, "first_name"), text(json, "last_name")).joinToString(" ")
                if (name.isNotEmpty()) names.add(name)
            }
            return names.joinToString(", ").ifEmpty { null }
        }

        private fun names(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            return (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let { json -> text(json, "name") } }
        }

        private fun text(json: JSONObject, name: String): String? = if (json.isNull(name)) null else json.optString(name).trim().ifEmpty { null }
    }
}
