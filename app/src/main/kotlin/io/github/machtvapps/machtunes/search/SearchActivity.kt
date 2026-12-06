package io.github.machtvapps.machtunes.search

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.BookCards
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.home.GridActivity
import io.github.machtvapps.machtunes.home.Packing
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicCards
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.podcast.Accounts
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.podcast.ShowCards
import io.github.machtvapps.machtunes.podcast.mergeShows
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.RadioSettings
import io.github.machtvapps.machtunes.radio.StationCards
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CardAdapter
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.Destination
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.RowList
import io.github.machtvapps.machtunes.ui.RowsAdapter
import io.github.machtvapps.machtunes.ui.SearchField
import io.github.machtvapps.machtunes.ui.ShellBar
import io.github.machtvapps.machtunes.ui.TabSetting
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

class SearchActivity : MachActivity() {
    private lateinit var field: SearchField
    private lateinit var rows: RowList
    private lateinit var message: TextView
    private lateinit var spinner: ProgressBar
    private val adapter = RowsAdapter()
    private val stations = StationCards(this) { }
    private val shows = ShowCards(this) { }
    private val music = MusicCards(this) { }
    private val books = BookCards(this) { }
    private lateinit var shell: ShellBar
    private var searching: Job? = null
    private var browsing: Job? = null
    private lateinit var tiles: BrowseTiles
    private var shownRecents = ""
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = shell.bind(Playback.current(player))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        rows = RowList(this, dp(12))
        rows.setPadding(0, dp(12), 0, dp(40))
        rows.adapter = adapter
        root.addView(rows, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(ShellBar.HEIGHT + 64) })

        shell = ShellBar(this, Destination.SEARCH)
        root.addView(shell, FrameLayout.LayoutParams(-1, dp(ShellBar.HEIGHT), Gravity.TOP))

        field = SearchField(this, R.string.search_hint)
        field.onSubmit { search(it) }
        root.addView(field, FrameLayout.LayoutParams(-1, dp(36), Gravity.TOP).apply { topMargin = dp(ShellBar.HEIGHT + 16) })
        root.viewTreeObserver.addOnPreDrawListener {
            val (start, end) = shell.lane()
            val params = field.layoutParams as FrameLayout.LayoutParams
            val fitted = params.leftMargin == start && params.rightMargin == root.width - end
            if (!fitted) {
                params.leftMargin = start
                params.rightMargin = root.width - end
                field.layoutParams = params
            }
            fitted
        }

        message = TextView(this)
        message.style(Look.medium(this), 14f, Look.secondary)
        Look.shadow(message)
        message.visibility = View.GONE
        root.addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        spinner = ProgressBar(this)
        spinner.indeterminateTintList = ColorStateList.valueOf(Look.secondary)
        spinner.visibility = View.GONE
        root.addView(spinner, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))

        idle()
        field.input.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        if (field.input.text.isNullOrBlank() && searching?.isActive != true && Recents.pack(Recents.all(this)) != shownRecents) idle()
    }

    override fun onPlayerReady(player: MediaController) {
        player.addListener(playerListener)
        shell.bind(Playback.current(player))
    }

    override fun onPlayerGone() {
        player?.removeListener(playerListener)
    }

    private inner class Recording(private val found: Map<String, Recent>) : CardListener {
        override fun onCardClicked(entry: Entry) {
            val recent = found[entry.id] ?: return
            Recents.add(this@SearchActivity, recent)
            listener(recent.kind).onCardClicked(entry)
        }

        override fun onCardMenu(entry: Entry) {
            found[entry.id]?.let { listener(it.kind).onCardMenu(entry) }
        }
    }

    private fun listener(kind: String): CardListener = when (kind) {
        Recents.STATION -> stations
        Recents.SHOW -> shows
        Recents.ALBUM, Recents.ARTIST -> music
        else -> books
    }

    private fun idle() {
        shownRecents = Recents.pack(Recents.all(this))
        tiles = BrowseTiles(this)
        adapter.header = null
        val recents = recentRows()
        adapter.rows = recents
        browsing?.cancel()
        spinner.visibility = View.VISIBLE
        browsing = scope.launch {
            val all = tiles.all()
            var placed = BrowseArt.resolve(this@SearchActivity, all)
            spinner.visibility = View.GONE
            adapter.rows = recents + browseRows(placed)
            if (BrowseArt.stale(this@SearchActivity, placed)) {
                placed = BrowseArt.resolve(this@SearchActivity, all)
                adapter.rows = recents + browseRows(placed)
            }
        }
    }

    private fun recentRows(): List<RowsAdapter.Row> {
        val found = HashMap<String, Recent>()
        val radio = shown(TabSetting.RADIO)
        val podcasts = shown(TabSetting.PODCASTS)
        val library = shown(TabSetting.MUSIC) && Music.server(this) != null
        val shelf = shown(TabSetting.BOOKS) && Books.server(this) != null
        val libriVox = shown(TabSetting.BOOKS) && Books.libriVox(this)
        val entries = Recents.all(this).mapNotNull { recent ->
            val entry = when (recent.kind) {
                Recents.STATION -> if (radio) stations.entries(listOf(recent.station())) else null
                Recents.SHOW -> if (podcasts) shows.entries(listOf(recent.show())) else null
                Recents.ALBUM -> if (library) music.albums(listOf(recent.album())) else null
                Recents.ARTIST -> if (library) music.artists(listOf(recent.artist())) else null
                else -> recent.book()?.takeIf { if (it.onShelf) shelf else libriVox }?.let { books.entries(listOf(it)) }
            }?.firstOrNull() ?: return@mapNotNull null
            found[entry.id] = recent
            entry
        }
        if (entries.isEmpty()) return emptyList()
        val cards = CardAdapter(Recording(found))
        cards.entries = entries
        return listOf(RowsAdapter.Row(getString(R.string.recent_searches), cards))
    }

    private fun browseRows(placed: List<Pair<Tile, String?>>): List<RowsAdapter.Row> =
        Packing.rows(BrowseTiles.entries(placed), Packing.BUDGET).mapIndexed { place, chunk ->
            val cards = CardAdapter(tiles.opener)
            cards.entries = chunk
            RowsAdapter.Row(if (place == 0) getString(R.string.browse_all) else "", cards)
        }

    private fun shown(tab: String): Boolean = tab !in Look.hidden


    override fun focusFallback() {
        if (rows.getChildAt(0)?.requestFocus() != true) field.input.requestFocus()
    }

    private fun search(query: String) {
        searching?.cancel()
        browsing?.cancel()
        message.visibility = View.GONE
        if (query.isEmpty()) {
            idle()
            return
        }
        adapter.header = null
        adapter.rows = emptyList()
        message.visibility = View.GONE
        spinner.visibility = View.VISIBLE
        val radio = shown(TabSetting.RADIO)
        val podcasts = shown(TabSetting.PODCASTS)
        val library = shown(TabSetting.MUSIC)
        val audiobooks = shown(TabSetting.BOOKS)
        searching = scope.launch {
            val foundStations = async(Dispatchers.IO) {
                try {
                    if (radio) Radio.api.named(query, LIMIT).stations else null
                } catch (e: IOException) {
                    null
                }
            }
            val foundApple = async(Dispatchers.IO) {
                try {
                    if (podcasts) Podcasts.appleSearch(query) else null
                } catch (e: IOException) {
                    null
                }
            }
            val foundShows = async(Dispatchers.IO) {
                try {
                    if (podcasts) Podcasts.search(query) else null
                } catch (e: IOException) {
                    null
                }
            }
            val key = Accounts.index(this@SearchActivity)
            val foundMore = async(Dispatchers.IO) {
                try {
                    if (key == null || !podcasts) null else Podcasts.indexSearch(key, query).take(LIMIT)
                } catch (e: IOException) {
                    null
                }
            }
            val server = Music.server(this@SearchActivity)
            val foundMusic = async(Dispatchers.IO) {
                try {
                    if (server == null || !library) null else Music.client(this@SearchActivity).search(query, LIMIT)
                } catch (e: IOException) {
                    null
                }
            }
            val foundBooks = async(Dispatchers.IO) {
                try {
                    if (audiobooks && Books.libriVox(this@SearchActivity)) Books.librivox.search(query, LIMIT) else null
                } catch (e: IOException) {
                    null
                }
            }
            val foundOwn = async(Dispatchers.IO) {
                try {
                    if (!audiobooks || Books.server(this@SearchActivity) == null) {
                        null
                    } else {
                        val shelf = Books.shelf(this@SearchActivity)
                        shelf.libraries().flatMap { shelf.search(it.id, query, LIMIT) }
                    }
                } catch (e: IOException) {
                    null
                }
            }
            val stationList = foundStations.await()
            val appleList = foundApple.await()
            val gpodderList = foundShows.await()
            val showList = if (appleList == null && gpodderList == null) null else mergeShows(appleList.orEmpty(), gpodderList.orEmpty()).take(LIMIT)
            val moreList = foundMore.await()
            val musicFound = foundMusic.await()
            val ownBooks = foundOwn.await()
            val bookList = foundBooks.await()
            spinner.visibility = View.GONE
            val built = ArrayList<RowsAdapter.Row>()
            if (!stationList.isNullOrEmpty()) built.add(recorded(R.string.row_stations, stationList, stations.entries(stationList)) { Recents.of(it) })
            if (!showList.isNullOrEmpty()) built.add(recorded(R.string.row_podcasts, showList, shows.entries(showList)) { Recents.of(it) })
            if (!moreList.isNullOrEmpty()) built.add(recorded(R.string.row_index, moreList, shows.entries(moreList)) { Recents.of(it) })
            if (musicFound != null) {
                if (musicFound.albums.isNotEmpty()) built.add(recorded(R.string.row_albums, musicFound.albums, music.albums(musicFound.albums)) { Recents.of(it) })
                if (musicFound.artists.isNotEmpty()) built.add(recorded(R.string.row_artists, musicFound.artists, music.artists(musicFound.artists)) { Recents.of(it) })
                if (musicFound.tracks.isNotEmpty()) built.add(row(R.string.row_songs, music.tracks(musicFound.tracks), music))
            }
            if (!ownBooks.isNullOrEmpty()) built.add(recorded(R.string.row_shelf, ownBooks, books.entries(ownBooks)) { Recents.of(it) })
            if (!bookList.isNullOrEmpty()) built.add(recorded(R.string.row_librivox, bookList, books.entries(bookList)) { Recents.of(it) })
            adapter.rows = built
            when {
                built.isNotEmpty() -> rows.post { rows.getChildAt(0)?.requestFocus() }
                listOf(stationList, showList, moreList, musicFound, ownBooks, bookList).all { it == null } && (radio || podcasts || library || audiobooks) ->
                    say(getString(R.string.search_unreachable))
                else -> say(getString(R.string.search_none, query))
            }
        }
    }

    private fun row(titleRes: Int, entries: List<Entry>, listener: CardListener): RowsAdapter.Row {
        val cards = CardAdapter(listener)
        cards.entries = entries
        return RowsAdapter.Row(getString(titleRes), cards)
    }

    private fun <T> recorded(titleRes: Int, items: List<T>, entries: List<Entry>, recent: (T) -> Recent): RowsAdapter.Row =
        row(titleRes, entries, Recording(entries.zip(items).associate { (entry, item) -> entry.id to recent(item) }))

    private fun say(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }

    private companion object {
        const val LIMIT = 40
    }
}
