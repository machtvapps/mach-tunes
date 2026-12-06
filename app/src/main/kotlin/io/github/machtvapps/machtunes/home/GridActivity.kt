package io.github.machtvapps.machtunes.home

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.BookCards
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.books.Fetched
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicCards
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.podcast.Accounts
import io.github.machtvapps.machtunes.podcast.Categories
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.podcast.ShowCards
import io.github.machtvapps.machtunes.radio.Found
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.StationCards
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.ArtPlate
import io.github.machtvapps.machtunes.ui.CardAdapter
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.CategoryCard
import io.github.machtvapps.machtunes.ui.GridList
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.decadeLabel
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GridActivity : MachActivity() {
    private lateinit var grid: GridList
    private lateinit var message: TextView
    private lateinit var spinner: ProgressBar
    private lateinit var adapter: CardAdapter
    private lateinit var kind: String
    private lateinit var arg: String
    private val stations = StationCards(this) { }
    private val music = MusicCards(this) { }
    private val books = BookCards(this) { }
    private val shows = ShowCards(this) { }
    private val options = object : CardListener {
        override fun onCardClicked(entry: Entry) {
            val parts = entry.id.split(SPLIT)
            if (parts.size == 3) start(this@GridActivity, parts[1], parts[2], entry.title)
        }

        override fun onCardMenu(entry: Entry) {
        }
    }
    private var page = 0
    private var raw = -1
    private var more = true
    private var loading: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        kind = intent.getStringExtra(EXTRA_KIND).orEmpty()
        arg = intent.getStringExtra(EXTRA_ARG).orEmpty()
        adapter = CardAdapter(
            when (kind) {
                COUNTRY, POPULAR, TAG, VOTED -> stations
                ALBUMS, GENRE, DECADE, ARTISTS, PLAYLISTS -> music
                LIBRARY, LIBRARY_RECENT, LIBRARIES, BOOK_FILTER, NEW_BOOKS, POPULAR_BOOKS, LIBRIVOX_GENRE, LIBRIVOX_AUTHOR -> books
                CATEGORY -> shows
                else -> options
            }
        )

        grid = GridList(this, dp(12), if (kind in GROUPS) CategoryCard.WIDTH else ArtPlate.SIZE)
        grid.adapter = adapter
        grid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val last = (grid.layoutManager as GridLayoutManager).findLastVisibleItemPosition()
                if (last >= adapter.itemCount - NEAR_END) load()
            }
        })
        root.addView(grid, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(62) })

        val title = TextView(this)
        title.style(Look.semi(this), 20f, Look.ink)
        title.text = intent.getStringExtra(EXTRA_TITLE)
        Look.shadow(title)
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            leftMargin = dp(48)
            topMargin = dp(24)
        })

        message = TextView(this)
        message.style(Look.medium(this), 14f, Look.secondary)
        Look.shadow(message)
        message.visibility = View.GONE
        root.addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        spinner = ProgressBar(this)
        spinner.indeterminateTintList = ColorStateList.valueOf(Look.secondary)
        root.addView(spinner, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
        load()
    }

    private fun load() {
        if (!more || loading?.isActive == true) return
        val wanted = page
        loading = scope.launch {
            try {
                val entries = withContext(Dispatchers.IO) { fetch(wanted) }
                more = (if (raw >= 0) raw else entries.size) >= PAGE && pages(kind, arg)
                page = wanted + 1
                if (wanted == 0) adapter.entries = entries else adapter.append(entries)
                if (wanted == 0) {
                    if (entries.isEmpty()) say(getString(R.string.grid_empty)) else grid.post { grid.getChildAt(0)?.requestFocus() }
                }
            } catch (e: IOException) {
                more = false
                if (wanted == 0) say(getString(R.string.grid_failed, e.message ?: e.javaClass.simpleName))
            }
            spinner.visibility = View.GONE
        }
    }

    private fun fetch(page: Int): List<Entry> {
        val offset = page * PAGE
        val store = Store.get(this)
        return when (kind) {
            COUNTRY -> tuned(Radio.api.country(arg, PAGE, offset))
            TAG -> {
                val parts = arg.split(Books.SPLIT)
                tuned(Radio.api.tag(parts[0], parts.getOrElse(1) { "" }, PAGE, offset))
            }
            VOTED -> tuned(Radio.api.voted(arg, PAGE, offset))
            POPULAR -> tuned(Radio.api.popular(PAGE, offset))
            ALBUMS -> music.albums(Music.client(this).albums(arg, PAGE, offset))
            GENRE -> music.albums(Music.client(this).genreAlbums(arg, PAGE, offset))
            DECADE -> music.albums(Music.client(this).yearAlbums(arg.toInt(), arg.toInt() + 9, PAGE, offset))
            ARTISTS -> music.artists(Music.client(this).artists())
            PLAYLISTS -> music.playlists(Music.client(this).playlists())
            MUSIC_GENRES -> categories(Music.client(this).genres(), GENRE) { genre -> { Music.client(this).genreAlbums(genre, 1, 0).firstOrNull()?.art } }
            MUSIC_DECADES -> Music.client(this).decades(Calendar.getInstance().get(Calendar.YEAR), OLDEST_YEAR).map {
                val start = it.key.toInt()
                Entry("option$SPLIT$DECADE$SPLIT${it.key}", caption(start), null, decade = start)
            }
            LIBRARY -> books.entries(Books.shelf(this).page(arg, page, PAGE).first)
            LIBRARY_RECENT -> books.entries(Books.shelf(this).page(arg, page, PAGE, sort = "addedAt", desc = true).first)
            LIBRARIES -> books.libraries(Books.shelf(this).libraries())
            BOOK_SERIES -> Books.series(this).map { (option, cover) -> Entry("option$SPLIT$BOOK_FILTER$SPLIT${option.key}", option.name, cover) }
            BOOK_FILTER -> {
                val parts = arg.split(Books.SPLIT)
                books.entries(Books.shelf(this).page(parts[0], page, PAGE, parts[1], parts[2]).first)
            }
            NEW_BOOKS -> shown(Books.newer(this, PAGE, offset))
            POPULAR_BOOKS -> books.entries(Books.mostListened(this, PAGE))
            LIBRIVOX_GENRE -> shown(Books.genre(this, arg, PAGE, offset))
            LIBRIVOX_AUTHOR -> {
                val parts = arg.split(Books.SPLIT)
                shown(Books.byAuthor(this, parts[0], parts[1], PAGE, offset))
            }
            CATEGORIES -> categories(Categories.browse(store.subscriptions()), CATEGORY) { category -> { showCover(category) } }
            CATEGORY -> {
                val key = Accounts.index(this)
                val found = try {
                    if (arg.isNotEmpty()) Podcasts.appleGenre(arg) else if (key == null) emptyList() else Podcasts.indexTrending(key, "", "", 40)
                } catch (e: IOException) {
                    if (arg.isNotEmpty()) emptyList() else throw e
                }
                shows.entries(Categories.shows(store.subscriptions(), found, arg))
            }
            else -> emptyList()
        }
    }

    private fun tuned(found: Found): List<Entry> {
        raw = found.raw
        return stations.entries(found.stations)
    }

    private fun shown(fetched: Fetched): List<Entry> {
        raw = fetched.raw
        return books.entries(fetched.books)
    }

    private fun categories(found: List<Option>, opens: String, cover: (String) -> suspend () -> String?): List<Entry> = found.map {
        Entry(
            "option$SPLIT$opens$SPLIT${it.key}", it.name, null,
            shape = Shape.CATEGORY,
            cover = cover(it.key)
        )
    }

    private fun caption(start: Int): String =
        if (start in 1930..1999) resources.getStringArray(R.array.decade_words)[(start - 1930) / 10] else decadeLabel(start)

    private fun showCover(category: String): String? =
        Categories.shows(Store.get(this).subscriptions(), emptyList(), category).firstOrNull()?.art
            ?: try {
                Podcasts.appleGenre(category).firstOrNull()?.art
            } catch (e: IOException) {
                null
            }

    private fun say(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }

    override fun focusFallback() {
        grid.getChildAt(0)?.requestFocus()
    }

    companion object {
        const val COUNTRY = "country"
        const val POPULAR = "popular"
        const val TAG = "tag"
        const val VOTED = "voted"
        const val ALBUMS = "albums"
        const val GENRE = "genre"
        const val DECADE = "decade"
        const val ARTISTS = "artists"
        const val PLAYLISTS = "playlists"
        const val MUSIC_GENRES = "music_genres"
        const val MUSIC_DECADES = "music_decades"
        const val LIBRARY = "library"
        const val LIBRARY_RECENT = "library_recent"
        const val LIBRARIES = "libraries"
        const val BOOK_GENRES = "book_genres"
        const val BOOK_AUTHORS = "book_authors"
        const val BOOK_SERIES = "book_series"
        const val BOOK_FILTER = "book_filter"
        const val NEW_BOOKS = "new_books"
        const val POPULAR_BOOKS = "popular_books"
        const val LIBRIVOX_GENRE = "librivox_genre"
        const val LIBRIVOX_AUTHOR = "librivox_author"
        const val CATEGORIES = "categories"
        const val CATEGORY = "category"
        private val PAGED = setOf(COUNTRY, POPULAR, TAG, VOTED, ALBUMS, GENRE, DECADE, LIBRARY, LIBRARY_RECENT, BOOK_FILTER, NEW_BOOKS, LIBRIVOX_GENRE, LIBRIVOX_AUTHOR)

        fun pages(kind: String, arg: String): Boolean = kind in PAGED && !(kind == ALBUMS && arg == Subsonic.RANDOM)
        private val GROUPS = setOf(MUSIC_GENRES, CATEGORIES)
        private const val SPLIT = "\u0001"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ARG = "arg"
        private const val EXTRA_TITLE = "title"
        private const val PAGE = 200
        private const val NEAR_END = 21
        private const val OLDEST_YEAR = 1900

        fun start(context: Context, kind: String, arg: String, title: String) {
            context.startActivity(
                Intent(context, GridActivity::class.java)
                    .putExtra(EXTRA_KIND, kind)
                    .putExtra(EXTRA_ARG, arg)
                    .putExtra(EXTRA_TITLE, title)
            )
        }
    }
}
