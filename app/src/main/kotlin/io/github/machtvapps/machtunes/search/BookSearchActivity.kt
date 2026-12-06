package io.github.machtvapps.machtunes.search

import android.content.Context
import android.content.Intent
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Author
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.books.BookCards
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.books.Fetched
import io.github.machtvapps.machtunes.books.Genres
import io.github.machtvapps.machtunes.books.Shelf
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.ui.CardListener
import java.io.IOException
import java.util.Locale

class BookSearchActivity : FilterSearchActivity<Book>() {
    private class Library(
        val id: String,
        val genres: Map<String, String>,
        val authors: Map<String, String>,
        val authorNames: List<String>,
        val narrators: Map<String, String>,
        val languages: Map<String, String>
    )

    private val books = BookCards(this) { }
    private val libriVox by lazy { Books.libriVox(this) }
    private val hasServer by lazy { Books.server(this) != null }
    private var libraries: List<Library>? = null
    private var libriVoxAuthors: Map<String, Author>? = null

    override val hintRes = R.string.search_hint
    override val listener: CardListener = books

    override val filters: List<SearchFilter> by lazy {
        listOfNotNull(
            SearchFilter(GENRE, R.string.filter_genre, R.string.filter_genres) {
                val own = if (libriVox) Genres.groups.flatMap { it.genres }.map { it.name to it.label } else emptyList()
                merged(own + servers().flatMap { it.genres.values }.map { it to it })
            },
            SearchFilter(AUTHOR, R.string.filter_author, R.string.filter_authors) {
                val own = if (libriVox) authorsByName().values.map { it.name to it.name } else emptyList()
                merged(own + servers().flatMap { it.authorNames }.map { it to it })
            },
            SearchFilter(NARRATOR, R.string.filter_narrator, R.string.filter_narrators) { merged(servers().flatMap { it.narrators.values }.map { it to it }) }
                .takeIf { hasServer },
            SearchFilter(LANGUAGE, R.string.filter_language, R.string.filter_languages) { merged(servers().flatMap { it.languages.values }.map { it to it }) }
                .takeIf { hasServer }
        )
    }

    override suspend fun sources(text: String, set: Map<String, String>): List<Source<Book>> {
        val sources = ArrayList<Source<Book>>()
        val chosen = set.entries.firstOrNull()
        for (library in servers()) {
            val shelf = Books.shelf(this)
            when {
                text.isNotEmpty() -> sources.add(lenient(Source { _ -> shelf.search(library.id, text, SEARCH_LIMIT) to false }))
                chosen == null -> sources.add(shelfPaged(shelf, library.id, null, null))
                else -> {
                    val (group, values) = when (chosen.key) {
                        GENRE -> "genres" to library.genres
                        AUTHOR -> "authors" to library.authors
                        NARRATOR -> "narrators" to library.narrators
                        else -> "languages" to library.languages
                    }
                    values[chosen.value]?.let { sources.add(shelfPaged(shelf, library.id, group, it)) }
                }
            }
        }
        if (libriVox) {
            val genre = set[GENRE]
            val author = set[AUTHOR]
            when {
                text.isNotEmpty() -> {
                    sources.add(libriVoxPaged { Books.titled(this, text, PAGE, it) })
                    sources.add(libriVoxPaged { Books.named(this, text, PAGE, it) })
                }
                genre != null -> libriVoxGenres()[genre]?.let { name -> sources.add(libriVoxPaged { Books.genre(this, name, PAGE, it) }) }
                author != null -> authorsByName()[author]?.let { found -> sources.add(libriVoxPaged { Books.byAuthor(this, found.last, found.name, PAGE, it) }) }
                set.isEmpty() -> sources.add(libriVoxPaged { Books.everything(this, PAGE, it) })
            }
        }
        return sources
    }

    override fun entries(items: List<Book>): List<Entry> = books.entries(items)

    private fun servers(): List<Library> {
        if (!hasServer) return emptyList()
        synchronized(this) { libraries }?.let { return it }
        val shelf = Books.shelf(this)
        val loaded = try {
            shelf.libraries().map { library ->
                val filters = shelf.filters(library.id)
                Library(
                    library.id,
                    filters.genres.associateBy { key(it) },
                    filters.authors.associate { (id, name) -> key(name) to id },
                    filters.authors.map { it.second },
                    filters.narrators.associateBy { key(it) },
                    filters.languages.associateBy { key(it) }
                )
            }
        } catch (e: IOException) {
            return emptyList()
        }
        synchronized(this) { libraries = loaded }
        return loaded
    }

    private fun authorsByName(): Map<String, Author> {
        synchronized(this) { libriVoxAuthors }?.let { return it }
        val loaded = Books.authors().associateBy { key(it.name) }
        synchronized(this) { libriVoxAuthors = loaded }
        return loaded
    }

    private fun libriVoxGenres(): Map<String, String> = Genres.groups.flatMap { it.genres }.associate { key(it.name) to it.name }

    private fun merged(names: List<Pair<String, String>>): List<Option> {
        val seen = LinkedHashMap<String, String>()
        for ((name, label) in names) seen.putIfAbsent(key(name), label)
        return seen.entries.sortedBy { it.value.lowercase(Locale.ROOT) }.map { Option(it.key, it.value, 0) }
    }

    private fun key(name: String): String = name.trim().lowercase(Locale.ROOT)

    private fun shelfPaged(shelf: Shelf, library: String, group: String?, value: String?) = lenient(Source { page ->
        shelf.page(library, page, PAGE, group, value)
    })

    private fun libriVoxPaged(fetch: (offset: Int) -> Fetched) = Source { page ->
        val fetched = fetch(page * PAGE)
        fetched.books to (fetched.raw >= PAGE)
    }

    companion object {
        private const val GENRE = "genre"
        private const val AUTHOR = "author"
        private const val NARRATOR = "narrator"
        private const val LANGUAGE = "language"
        private const val PAGE = 200
        private const val SEARCH_LIMIT = 500

        fun start(context: Context) {
            context.startActivity(Intent(context, BookSearchActivity::class.java))
        }
    }
}
