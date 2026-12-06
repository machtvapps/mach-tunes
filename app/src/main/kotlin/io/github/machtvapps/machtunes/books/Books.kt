package io.github.machtvapps.machtunes.books

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.home.GridActivity
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.store.Secrets
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object Books {
    const val SPLIT = "\u0002"
    private const val PREFS = "machtunes_books"
    private const val SERIES_PAGE = 200
    const val ALL_LANGUAGES = "all"
    private val LANGUAGES = listOf(
        "English", "German", "Spanish", "French", "Dutch", "Portuguese", "Italian",
        "Russian", "Ancient Greek", "Japanese", "Greek", "Polish", "Chinese", "Hebrew"
    )
    private const val MOST_ROWS = 100
    private const val MOST_AFTER_MS = 24 * 60 * 60 * 1000L
    private const val RECENT_AFTER_MS = 60 * 60 * 1000L
    private const val RECENT_FETCH = 100
    private const val RECENT_SECONDS = 90 * 24 * 60 * 60L
    private const val YEAR_SECONDS = 365 * 24 * 60 * 60L
    private const val GENRE_FETCH = 60
    private const val PAUSE_MS = 250L

    val librivox = LibriVox { Http.text(it) }
    private var loaded = false
    private var server: ShelfServer? = null
    private var shelf: Shelf? = null
    private var recent: List<Book> = emptyList()
    private var recentAt = 0L
    private var rows: Map<String, List<Book>> = emptyMap()
    private var rowsAt = 0L
    private var authors: List<Author> = emptyList()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun server(context: Context): ShelfServer? {
        if (!loaded) {
            val prefs = prefs(context)
            server = prefs.getString("address", null)?.let {
                ShelfServer(it, prefs.getString("user", "").orEmpty(), Secrets.open(prefs.getString("password", null)))
            }
            loaded = true
        }
        return server
    }

    fun connect(context: Context, address: String, user: String, password: String): Int {
        val tidy = Shelf.address(address)
        val libraries = Shelf(ShelfServer(tidy, user, password)) { url, headers, body -> Http.text(url, headers, body) }.libraries()
        prefs(context).edit().putString("address", tidy).putString("user", user).putString("password", Secrets.seal(password)).apply()
        forget()
        return libraries.size
    }

    fun removeServer(context: Context) {
        prefs(context).edit().remove("address").remove("user").remove("password").apply()
        Store.get(context).removeShelfBooks()
        forget()
    }

    @Synchronized
    private fun forget() {
        loaded = false
        server = null
        shelf = null
    }

    @Synchronized
    fun shelf(context: Context): Shelf {
        shelf?.let { return it }
        val made = Shelf(server(context) ?: throw IOException("No audiobook server is set")) { url, headers, body -> Http.text(url, headers, body) }
        shelf = made
        return made
    }

    fun streamHeaders(context: Context, url: String): Map<String, String> {
        val address = server(context)?.address ?: return emptyMap()
        return if (url.startsWith("$address/api/")) shelf(context).headers() else emptyMap()
    }

    fun libriVox(context: Context): Boolean = prefs(context).getBoolean("librivox_on", true)

    fun setLibriVox(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("librivox_on", on).apply()
    }

    fun libriVoxLanguage(context: Context): String = prefs(context).getString("librivox_language", null) ?: tvLanguage()

    fun setLibriVoxLanguage(context: Context, language: String) {
        prefs(context).edit().putString("librivox_language", language).apply()
    }

    fun libriVoxLanguages(): List<String> = (LANGUAGES + tvLanguage()).distinct().sorted()

    private fun tvLanguage(): String = Locale.getDefault().getDisplayLanguage(Locale.ENGLISH)

    private fun language(context: Context): String? = libriVoxLanguage(context).takeUnless { it == ALL_LANGUAGES }

    private fun shown(context: Context, raw: List<Book>): Fetched =
        Fetched(LibriVox.inLanguage(LibriVox.finished(raw), language(context)), raw.size)

    fun newer(context: Context, limit: Int, offset: Int): Fetched =
        shown(context, librivox.recent(limit, System.currentTimeMillis() / 1000 - YEAR_SECONDS, offset))

    fun genre(context: Context, name: String, limit: Int, offset: Int): Fetched = shown(context, librivox.genre(name, limit, offset))

    fun titled(context: Context, prefix: String, limit: Int, offset: Int): Fetched = shown(context, librivox.titled(prefix, limit, offset))

    fun named(context: Context, author: String, limit: Int, offset: Int): Fetched = shown(context, librivox.byAuthor(author, limit, offset))

    fun everything(context: Context, limit: Int, offset: Int): Fetched = shown(context, librivox.everything(limit, offset))

    fun byAuthor(context: Context, last: String, name: String, limit: Int, offset: Int): Fetched {
        val raw = librivox.byAuthor(last, limit, offset)
        return Fetched(LibriVox.inLanguage(LibriVox.by(LibriVox.finished(raw), name), language(context)), raw.size)
    }

    fun authors(): List<Author> {
        val held = synchronized(this) { authors }
        if (held.isNotEmpty()) return held
        return librivox.authors().also { synchronized(this) { authors = it } }
    }

    fun genreRows(context: Context, limit: Int): List<Pair<GenreGroup, List<Book>>> {
        val held = synchronized(this) { if (System.currentTimeMillis() - rowsAt < RECENT_AFTER_MS) rows else null }
        val all = held ?: Genres.groups.associate { group ->
            group.key to LibriVox.finished(
                LibriVox.newest(group.row.map { name -> librivox.genre(name, GENRE_FETCH, 0).also { Thread.sleep(PAUSE_MS) } })
            )
        }.also {
            synchronized(this) {
                rows = it
                rowsAt = System.currentTimeMillis()
            }
        }
        return Genres.groups.map { it to LibriVox.inLanguage(all[it.key].orEmpty(), language(context)).take(limit) }
    }

    fun recent(context: Context, limit: Int): List<Book> {
        if (!libriVox(context)) return emptyList()
        val held = synchronized(this) { if (System.currentTimeMillis() - recentAt < RECENT_AFTER_MS) recent else null }
        val all = held ?: librivox.recent(RECENT_FETCH, System.currentTimeMillis() / 1000 - RECENT_SECONDS).also {
            synchronized(this) {
                recent = it
                recentAt = System.currentTimeMillis()
            }
        }
        return LibriVox.inLanguage(all, language(context)).take(limit)
    }

    fun mostListened(context: Context, limit: Int): List<Book> =
        if (!libriVox(context)) emptyList()
        else LibriVox.inLanguage(unpack(prefs(context).getString("popular", null)), language(context)).take(limit)

    fun refreshMostListened(context: Context): Boolean {
        val prefs = prefs(context)
        if (!libriVox(context) || System.currentTimeMillis() - prefs.getLong("popular_at", 0) < MOST_AFTER_MS) return false
        val joined = librivox.mostListened(librivox.top(MOST_ROWS)) { Thread.sleep(PAUSE_MS) }
        prefs.edit().putString("popular", pack(joined)).putLong("popular_at", System.currentTimeMillis()).apply()
        return true
    }

    fun load(context: Context, id: String): Book {
        val fetched = if (id.startsWith(Book.SHELF)) {
            shelf(context).book(id.substringAfter(':'))
        } else {
            librivox.book(id.substringAfter(':')) ?: throw IOException("LibriVox no longer lists this book")
        }
        return withState(context, fetched)
    }

    fun withState(context: Context, book: Book): Book {
        val stored = Store.get(context).book(book.id)
        return book.copy(
            positionMs = stored?.positionMs ?: 0,
            finished = stored?.finished ?: false,
            playedAt = stored?.playedAt ?: 0,
            saved = stored?.saved ?: false,
            description = book.description ?: stored?.description,
            genres = book.genres.ifEmpty { stored?.genres.orEmpty() },
            translator = book.translator ?: stored?.translator,
            chapters = book.chapters.ifEmpty { stored?.chapters.orEmpty() }
        )
    }

    suspend fun start(context: Context, player: MediaController, book: Book, fromMs: Long?) {
        val playing = Playback.current(player)?.book
        if (playing?.id == book.id && player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED) {
            if (fromMs != null) {
                val (file, offset) = playing.locate(fromMs)
                player.seekTo(file, offset)
            }
            player.play()
            return
        }
        val (opened, at) = withContext(Dispatchers.IO) { open(context, if (book.files.isEmpty()) load(context, book.id) else book) }
        Playback.play(player, opened, fromMs ?: at)
    }

    fun open(context: Context, book: Book): Pair<Book, Long> {
        val device = if (book.playedAt > 0) Stamp(book.positionMs, book.finished, book.playedAt) else null
        if (!book.onShelf) return book to Resume.startAt(device)
        val shelf = shelf(context)
        val chosen = Resume.newer(device, shelf.progress(book.key))
        return book.copy(session = shelf.open(book.key)) to Resume.startAt(chosen)
    }

    fun pullProgress(context: Context) {
        val store = Store.get(context)
        for ((book, stamp) in shelf(context).inProgress()) {
            val held = store.book(book.id)
            val device = held?.takeIf { it.playedAt > 0 }?.let { Stamp(it.positionMs, it.finished, it.playedAt) }
            if (Resume.newer(device, stamp) === stamp) store.saveBookProgress(book, stamp.positionMs, stamp.finished, stamp.at)
        }
    }

    fun series(context: Context): List<Pair<Option, String?>> {
        val shelf = shelf(context)
        return shelf.libraries().flatMap { library ->
            shelf.series(library.id, SERIES_PAGE).map { Option(library.id + SPLIT + "series" + SPLIT + it.id, it.name, 0) to it.cover }
        }.sortedBy { it.first.name.lowercase() }
    }

    fun filterOptions(context: Context, kind: String): List<Option> {
        val shelf = shelf(context)
        val found = ArrayList<Option>()
        for (library in shelf.libraries()) {
            val filters = shelf.filters(library.id)
            when (kind) {
                GridActivity.BOOK_GENRES -> filters.genres.forEach { found.add(Option(library.id + SPLIT + "genres" + SPLIT + it, it, 0)) }
                else -> filters.authors.forEach { found.add(Option(library.id + SPLIT + "authors" + SPLIT + it.first, it.second, 0)) }
            }
        }
        return found.sortedBy { it.name.lowercase() }
    }

    fun pack(books: List<Book>): String {
        val array = JSONArray()
        for (book in books) {
            array.put(
                JSONObject().put("id", book.id).put("title", book.title).put("author", book.author).put("art", book.art)
                    .put("thumb", book.thumb).put("language", book.language).put("duration", book.durationMs)
                    .put("description", book.description).put("genres", JSONArray(book.genres)).put("translator", book.translator)
            )
        }
        return array.toString()
    }

    fun unpack(text: String?): List<Book> {
        if (text.isNullOrEmpty()) return emptyList()
        return try {
            val array = JSONArray(text)
            (0 until array.length()).map { index ->
                val json = array.getJSONObject(index)
                Book(
                    id = json.getString("id"),
                    title = json.getString("title"),
                    author = if (json.isNull("author")) null else json.getString("author"),
                    art = if (json.isNull("art")) null else json.getString("art"),
                    thumb = if (json.isNull("thumb")) null else json.getString("thumb"),
                    language = if (json.isNull("language")) null else json.getString("language"),
                    durationMs = json.optLong("duration"),
                    description = if (json.isNull("description")) null else json.optString("description"),
                    genres = json.optJSONArray("genres")?.let { list -> (0 until list.length()).map { list.getString(it) } }.orEmpty(),
                    translator = if (json.isNull("translator")) null else json.optString("translator")
                )

            }
        } catch (e: JSONException) {
            emptyList()
        }
    }
}

class BookCards(private val activity: MachActivity, private val onChanged: () -> Unit) : CardListener {
    private val known = ConcurrentHashMap<String, Book>()
    private val libraries = ConcurrentHashMap<String, ShelfLibrary>()

    fun entries(books: List<Book>): List<Entry> = books.map {
        known[it.id] = it
        Entry(it.id, it.title, it.thumb, it.fraction, it.finished, it.author)
    }

    fun libraries(found: List<ShelfLibrary>): List<Entry> = found.map {
        libraries[it.id] = it
        Entry(LIBRARY + it.id, it.name, null)
    }

    override fun onCardClicked(entry: Entry) {
        if (entry.id.startsWith(LIBRARY)) {
            libraries[entry.id.removePrefix(LIBRARY)]?.let { GridActivity.start(activity, GridActivity.LIBRARY, it.id, it.name) }
        } else {
            known[entry.id]?.let { BookActivity.start(activity, it) }
        }
    }

    override fun onCardMenu(entry: Entry) {
        val book = known[entry.id] ?: return
        val store = Store.get(activity)
        val saved = store.book(book.id)?.saved == true
        val label = activity.getString(if (saved) R.string.book_unsave else R.string.book_save)
        activity.showPanel(
            PanelPage(book.title, listOf(PanelItem(label) {
                store.setBookSaved(book, !saved)
                activity.closePanelThen(onChanged)
            })),
            under = activity.currentFocus
        )
    }

    private companion object {
        const val LIBRARY = "library:"
    }
}
