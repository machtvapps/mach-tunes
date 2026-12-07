package io.github.machtvapps.machtunes.home

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Xml
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.books.BookActivity
import io.github.machtvapps.machtunes.books.BookCards
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.books.GenreGroup
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.music.Album
import io.github.machtvapps.machtunes.music.AlbumActivity
import io.github.machtvapps.machtunes.music.ArtistActivity
import io.github.machtvapps.machtunes.music.Artist
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicCards
import io.github.machtvapps.machtunes.music.Playlist
import io.github.machtvapps.machtunes.nowplaying.NowPlayingActivity
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.music.SubsonicException
import io.github.machtvapps.machtunes.music.Track
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.podcast.Accounts
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.EpisodeCards
import io.github.machtvapps.machtunes.podcast.Opml
import io.github.machtvapps.machtunes.podcast.PodcastRefresh
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.podcast.ShowActivity
import io.github.machtvapps.machtunes.podcast.ShowCards
import io.github.machtvapps.machtunes.podcast.visitRefreshDue
import io.github.machtvapps.machtunes.radio.Narrows
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.RadioGenre
import io.github.machtvapps.machtunes.radio.RadioSettings
import io.github.machtvapps.machtunes.radio.Station
import io.github.machtvapps.machtunes.radio.StationCards
import io.github.machtvapps.machtunes.search.BrowseArt
import io.github.machtvapps.machtunes.search.BrowseTiles
import io.github.machtvapps.machtunes.settings.SettingsForms
import io.github.machtvapps.machtunes.settings.SettingsPages
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.Billboard
import io.github.machtvapps.machtunes.ui.CardAdapter
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.Chip
import io.github.machtvapps.machtunes.ui.ChipStrip
import io.github.machtvapps.machtunes.ui.ConfirmDialog
import io.github.machtvapps.machtunes.ui.Destination
import io.github.machtvapps.machtunes.ui.Feature
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.Pill
import io.github.machtvapps.machtunes.ui.Quick
import io.github.machtvapps.machtunes.ui.RowList
import io.github.machtvapps.machtunes.ui.RowView
import io.github.machtvapps.machtunes.ui.RowsAdapter
import io.github.machtvapps.machtunes.ui.Shell
import io.github.machtvapps.machtunes.ui.ShellBar
import io.github.machtvapps.machtunes.ui.ShortcutGrid
import io.github.machtvapps.machtunes.ui.TabSetting
import io.github.machtvapps.machtunes.ui.TabHeader
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : MachActivity() {
    private enum class Kind(val tab: String? = null) {
        HOME, MUSIC(TabSetting.MUSIC), RADIO(TabSetting.RADIO), PODCASTS(TabSetting.PODCASTS), BOOKS(TabSetting.BOOKS), LIBRARY
    }

    private class Page(val kind: Kind, val titleRes: Int)

    private class Shelf(
        val title: String,
        val entries: List<Entry>,
        val listener: CardListener,
        val keep: Boolean = false,
        val browse: Boolean = false,
        val more: (() -> Unit)? = null
    )

    private class Category(val key: String, val nameRes: Int, val titleRes: Int, val listener: CardListener, val entries: () -> List<Timed<Entry>>?)

    private class RadioData(
        val country: String,
        val countryName: String,
        val local: List<Station>,
        val voted: List<Station>,
        val popular: List<Station>,
        val genres: List<Pair<RadioGenre, List<Station>>>
    )

    private class MusicData(
        val added: List<Album>,
        val recent: List<Album>,
        val random: List<Album>,
        val playlists: List<Playlist>,
        val favouriteAlbums: List<Album>,
        val favouriteArtists: List<Artist>,
        val frequent: List<Album>,
        val highest: List<Album>,
        val songs: List<Track>
    )

    private class BookData(val server: List<Book>, val most: List<Book>, val catalogued: List<Book>, val hasServer: Boolean, val libriVox: Boolean, val soleLibrary: String?)

    private class Slide(val key: String, val build: () -> Feature)

    private lateinit var shell: ShellBar
    private lateinit var rows: RowList
    private lateinit var empty: LinearLayout
    private lateinit var message: TextView
    private lateinit var billboard: Billboard
    private var pendingChip = -1
    private val adapter = RowsAdapter()
    private val stations = StationCards(this) { show() }
    private val shows = ShowCards(this) { show() }
    private val episodes = EpisodeCards(this) { show() }
    private val music = MusicCards(this) { musicChanged() }
    private val books = BookCards(this) { show() }
    private val pages = listOf(
        Page(Kind.HOME, R.string.pill_home),
        Page(Kind.RADIO, R.string.pill_radio),
        Page(Kind.PODCASTS, R.string.pill_podcasts),
        Page(Kind.MUSIC, R.string.pill_music),
        Page(Kind.BOOKS, R.string.pill_books),
        Page(Kind.LIBRARY, R.string.pill_library)
    )
    private var current: Page? = null
    private var radioData: RadioData? = null
    private var musicData: MusicData? = null
    private var musicFor: String? = null
    private var bookData: BookData? = null
    private var booksDown = false
    private var bookServerDown = false
    private var trendingDown = false
    private var podcastGenres: List<Pair<String, List<Show>>>? = null
    private var podcastGenresFor: String? = null
    private var genreRows: List<Pair<GenreGroup, List<Book>>>? = null
    private var genreJob: Job? = null
    private var musicGenres: List<Pair<Option, List<Album>>>? = null
    private var musicGenreJob: Job? = null
    private var played: List<Entry>? = null
    private var starred: List<Album>? = null
    private var homeAlbums: List<Album> = emptyList()
    private var homeRecent: List<Album> = emptyList()
    private var homeStations: List<Station>? = null
    private var homeBooks: List<Book>? = null
    private var homeFilling = false
    private var libraryChoice = EVERYTHING
    private var focusLibraryChoice = false
    private val libraryFetched = HashMap<String, List<Timed<Entry>>>()
    private var libraryChips: List<Chip> = emptyList()
    private var libraryKeys: List<String> = emptyList()
    private var trending: List<Show>? = null
    private val rests = RestCache<Kind, List<Slide>>()
    private val words by lazy { io.github.machtvapps.machtunes.home.words(this) }
    private val stale = HashSet<Kind>()
    private var extra: Job? = null
    private var loading: Job? = null
    private var refreshing: Job? = null
    private var podcastRefresh: Job? = null
    private var lastPodcastRefresh = -1L
    private var listened: Job? = null
    private var shown: List<String> = emptyList()
    private var pendingCard: Pair<String, String>? = null
    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = shell.bind(Playback.current(player))
    }

    override fun createRoot(): FrameLayout = object : FrameLayout(this) {
        override fun focusSearch(focused: View?, direction: Int): View? {
            val next = super.focusSearch(focused, direction)
            val pill = current?.let { barPill(it) }
            val fromContent = focused != null && !inBar(focused)
            if (direction == View.FOCUS_UP && pill != null && fromContent && next != null && inBar(next)) return pill
            return next
        }
    }

    private fun barPill(page: Page): Pill = shell.pill(if (page.kind == Kind.LIBRARY) Destination.LIBRARY else Destination.HOME)

    private fun page(kind: Kind): Page = pages.first { it.kind == kind }

    private fun isInside(view: View, parent: View): Boolean {
        var at: View? = view
        while (at != null) {
            if (at === parent) return true
            at = at.parent as? View
        }
        return false
    }

    private fun rowPosition(view: View): Int {
        var child = view
        while (child.parent !== rows) child = child.parent as? View ?: return -1
        return rows.getChildAdapterPosition(child)
    }

    private fun inBar(view: View): Boolean = shell.contains(view)

    private fun inChips(view: View): Boolean = (adapter.headerView as? TabHeader)?.chips?.let { isInside(view, it) } == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        billboard = Billboard(this)

        rows = RowList(this, dp(ROWS_TOP))
        rows.adapter = adapter
        rows.setPadding(0, dp(ROWS_TOP), 0, dp(40))
        root.addView(rows, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(ShellBar.HEIGHT) })

        empty = LinearLayout(this)
        empty.orientation = LinearLayout.VERTICAL
        empty.gravity = Gravity.CENTER_HORIZONTAL
        empty.clipChildren = false
        empty.clipToPadding = false
        empty.visibility = View.GONE
        message = TextView(this)
        message.style(Look.medium(this), 14f, Look.secondary)
        message.gravity = Gravity.CENTER
        Look.shadow(message)
        empty.addView(message, LinearLayout.LayoutParams(-2, -2))
        root.addView(empty, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { topMargin = dp(ShellBar.HEIGHT + CHIPS_ROOM) / 2 })

        shell = ShellBar(this, Destination.HOME)
        root.addView(shell, FrameLayout.LayoutParams(-1, dp(ShellBar.HEIGHT), Gravity.TOP))
        select(pages.first())
        shell.home.requestFocus()
        receive(intent)
        go(intent)
        card(intent)
        fillStations()
    }

    private fun fillStations() {
        scope.launch {
            val filled = withContext(Dispatchers.IO) {
                val store = Store.get(this@MainActivity)
                val missing = store.stationsWithoutDetails()
                if (missing.isEmpty()) return@withContext false
                try {
                    store.fillStationDetails(Radio.api.byUuid(missing))
                    true
                } catch (e: IOException) {
                    false
                }
            }
            if (filled) rests.clear(Kind.RADIO, Kind.HOME)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
        go(intent)
        card(intent)
    }

    private fun card(intent: Intent?) {
        val link = CardLink.parse(intent?.getStringExtra(CardLink.EXTRA)) ?: return
        val title = intent?.getStringExtra(CardLink.EXTRA_TITLE).orEmpty()
        intent?.removeExtra(CardLink.EXTRA)
        val (kind, id) = link
        val store = Store.get(this)
        when (kind) {
            CardLink.SHOW -> store.show(id)?.let { ShowActivity.start(this, it) }
            CardLink.BOOK -> store.book(id)?.let { BookActivity.start(this, it) }
            CardLink.ALBUM -> AlbumActivity.start(this, AlbumActivity.ALBUM, id, title, null)
            CardLink.PLAYLIST -> AlbumActivity.start(this, AlbumActivity.PLAYLIST, id, title, null)
            CardLink.ARTIST -> ArtistActivity.start(this, id, title, null)
            CardLink.STATION, CardLink.QUEUE -> {
                pendingCard = link
                player?.let { playCard(it) }
            }
        }
    }

    private fun playCard(player: MediaController) {
        val (kind, id) = pendingCard ?: return
        pendingCard = null
        if (kind == CardLink.STATION) {
            Store.get(this).station(id)?.let { stations.play(it) }
            return
        }
        scope.launch {
            val saved = try {
                withContext(Dispatchers.IO) { Music.client(this@MainActivity).playQueue() }
            } catch (e: IOException) {
                null
            } ?: return@launch
            if (this@MainActivity.player !== player) return@launch
            Playback.restore(player, saved.tracks, saved.current, saved.positionMs)
            player.play()
            startActivity(Intent(this@MainActivity, NowPlayingActivity::class.java))
        }
    }

    private fun go(intent: Intent?) {
        val where = Shell.parse(intent?.getStringExtra(Shell.EXTRA_GO)) ?: return
        intent?.removeExtra(Shell.EXTRA_GO)
        when (where) {
            Shell.SETTINGS -> if (panel == null) showPanel(SettingsPages.root(this))
            Shell.LIBRARY -> {
                select(page(Kind.LIBRARY))
                shell.library.requestFocus()
            }
            else -> {
                select(pages.first())
                shell.home.requestFocus()
            }
        }
    }

    private fun receive(intent: Intent?) {
        val uri = intent?.data ?: return
        if (intent.action != Intent.ACTION_VIEW) return
        intent.data = null
        scope.launch {
            val found = try {
                withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)?.use { Opml.parse(Xml.newPullParser(), it) } }
            } catch (e: IOException) {
                null
            } catch (e: SecurityException) {
                null
            }
            showPanel(importPage(found.orEmpty()))
        }
    }

    fun importPage(found: List<Show>): PanelPage =
        if (found.isEmpty()) {
            PanelPage(getString(R.string.settings_import), text = getString(R.string.import_none))
        } else {
            PanelPage(resources.getQuantityString(R.plurals.import_title, found.size, found.size), listOf(PanelItem(getString(R.string.import_subscribe)) {
                found.forEach { Podcasts.setSubscribed(this, it, true) }
                refreshPodcasts()
                closePanelThen { chooseKind(Kind.PODCASTS) }
            }))
        }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        panel?.refresh()
    }

    override fun onResume() {
        super.onResume()
        if (visitRefreshDue(lastPodcastRefresh, SystemClock.elapsedRealtime())) refreshPodcasts()
        panel?.refresh()
        if (current?.kind != Kind.RADIO || radioData != null) show()
    }

    override fun onPlayerReady(player: MediaController) {
        player.addListener(playerListener)
        shell.bind(Playback.current(player))
        playCard(player)
        if (player.mediaItemCount == 0 && Music.server(this) != null) {
            scope.launch {
                val saved = try {
                    withContext(Dispatchers.IO) { Music.client(this@MainActivity).playQueue() }
                } catch (e: IOException) {
                    null
                } ?: return@launch
                if (this@MainActivity.player !== player || player.mediaItemCount != 0) return@launch
                Playback.restore(player, saved.tracks, saved.current, saved.positionMs)
                shell.bind(Playback.current(player))
            }
        }
    }

    override fun onPlayerGone() {
        player?.removeListener(playerListener)
    }

    override fun focusFallback() {
        barPill(current ?: pages.first()).requestFocus()
    }


    private fun chooseKind(kind: Kind, focusChip: Int = chipKinds.indexOf(kind)) {
        if (current?.kind == kind) return
        if (!shell.hasFocus()) shell.home.requestFocus()
        pendingChip = focusChip
        select(page(kind))
    }

    private val chipKinds: List<Kind>
        get() = listOf(Kind.HOME) + TabSetting.shown(Look.hidden).map { tab -> Kind.values().first { it.tab == tab } }

    private fun shows(kind: Kind): Boolean = kind.tab !in Look.hidden

    fun musicChanged() {
        musicData = null
        starred = null
        libraryFetched.clear()
        rests.clear(Kind.MUSIC)
        show()
    }

    private fun refreshPodcasts() {
        if (!shows(Kind.PODCASTS) || podcastRefresh?.isActive == true) return
        lastPodcastRefresh = SystemClock.elapsedRealtime()
        podcastRefresh = scope.launch {
            val changed = withContext(Dispatchers.IO) { PodcastRefresh.run(this@MainActivity) }
            if (changed) {
                rests.clear(Kind.HOME, Kind.PODCASTS)
                if (current?.kind == Kind.HOME || current?.kind == Kind.PODCASTS) show()
            }
        }
    }

    fun tabsChanged() {
        rests.clear(Kind.HOME)
        shown = emptyList()
        val kind = current?.kind ?: return
        if (!shows(kind)) select(page(Kind.HOME)) else show()
    }

    private fun chips(): ChipStrip? {
        if (current?.kind == Kind.LIBRARY) return if (libraryChips.isEmpty()) null else ChipStrip(this, libraryChips)
        if (chipKinds.size == 1) return null
        return ChipStrip(this, chipKinds.map { kind ->
            Chip(getString(if (kind == Kind.HOME) R.string.chip_all else page(kind).titleRes), { current?.kind == kind }) { chooseKind(kind) }
        })
    }

    private fun select(page: Page, choice: String = EVERYTHING) {
        if (current === page) return
        current = page
        shell.home.lit = page.kind != Kind.LIBRARY
        shell.library.lit = page.kind == Kind.LIBRARY
        rows.scrollToPosition(0)
        stale.add(page.kind)
        if (page.kind == Kind.LIBRARY) libraryChoice = choice
        shown = emptyList()
        adapter.header = null
        adapter.rows = emptyList()
        show()
    }

    private fun show() {
        val page = current ?: return
        loading?.cancel()
        loading = null
        val fresh = stale.remove(page.kind)
        val musicKey = Music.server(this)?.let { it.address + "|" + it.user + "|" + it.password }
        if (musicKey != musicFor) {
            musicFor = musicKey
            musicData = null
            musicGenres = null
            musicGenreJob?.cancel()
            played = null
            homeAlbums = emptyList()
            homeRecent = emptyList()
            starred = null
            libraryFetched.clear()
            rests.clear(Kind.MUSIC, Kind.HOME)
        }
        when (page.kind) {
            Kind.HOME -> showHome(fresh)
            Kind.RADIO -> {
                val held = radioData
                if (held != null && held.genres.map { it.first.tag } != radioGenrePicks(Narrows.all(this), GENRE_ROWS).map { it.tag }) {
                    radioData = null
                    rests.clear(Kind.RADIO)
                }
                load(radioData, { fetchRadio() }, { radioData = it }, { getString(R.string.radio_unreachable) }) { showRadio(it) }
            }
            Kind.PODCASTS -> showPodcasts()
            Kind.MUSIC -> {
                val server = Music.server(this)
                if (server == null) {
                    render(emptyList(), null, emptyList(), EmptyNote(listOf(R.string.music_none), true))
                } else {
                    load(musicData, { fetchMusic() }, { musicData = it }, { e ->
                        if (e is SubsonicException) getString(R.string.music_failed, e.message) else getString(R.string.music_unreachable)
                    }) { showMusic(it) }
                    if (fresh && musicData != null) loadExtra(Kind.MUSIC) {
                        try {
                            val got = fetchMusic()
                            val random = musicData?.random ?: got.random
                            musicData = MusicData(got.added, got.recent, random, got.playlists, got.favouriteAlbums, got.favouriteArtists, got.frequent, got.highest, got.songs)
                        } catch (e: IOException) {
                        }
                    }
                }
            }
            Kind.BOOKS -> {
                load(bookData, { fetchBooks() }, { bookData = it }, { e -> getString(R.string.grid_failed, e.message ?: e.javaClass.simpleName) }) { showBooks(it) }
                if (fresh && bookData != null) loadExtra(Kind.BOOKS) {
                    try {
                        bookData = fetchBooks()
                    } catch (e: IOException) {
                    }
                }
                if (Books.libriVox(this) && listened?.isActive != true) {
                    listened = scope.launch {
                        val changed = withContext(Dispatchers.IO) {
                            try {
                                Books.refreshMostListened(this@MainActivity)
                            } catch (e: IOException) {
                                false
                            }
                        }
                        if (changed) {
                            bookData = null
                            if (current?.kind == Kind.BOOKS) show()
                        }
                    }
                }
            }
            Kind.LIBRARY -> showLibrary(fresh)
        }
    }

    private fun <T> load(held: T?, fetch: suspend () -> T, keep: (T) -> Unit, failed: (IOException) -> String, draw: (T) -> Unit) {
        if (held != null) {
            draw(held)
            return
        }
        shown = emptyList()
        billboard.hold(null, emptyList(), true)
        val chips = chips()
        adapter.header = { TabHeader(this, chips, null, unparented(billboard)) }
        adapter.rows = emptyList()
        focusPendingChip()
        empty.visibility = View.GONE
        loading = scope.launch {
            try {
                val fetched = fetch()
                keep(fetched)
                draw(fetched)
            } catch (e: IOException) {
                billboard.hold(failed(e), emptyList(), false)
            }
        }
    }

    private fun stationSlide(station: Station, tag: String): Slide = Slide(station.uuid) {
        val saved = Store.get(this).isFavourite(station.uuid)
        Feature(
            station.uuid, tag, station.name, stationFacts(station, words), station.favicon, null,
            listOf(
                getString(R.string.act_play) to { stations.play(station) },
                getString(if (saved) R.string.act_saved else R.string.act_save) to { toggleSaved(station) }
            )
        )
    }

    private fun episodeSlide(episode: Episode, tag: String): Slide = Slide(episode.id) {
        val store = Store.get(this)
        val now = store.episode(episode.feed, episode.guid) ?: episode
        val started = now.positionMs > 0 && !now.finished
        val actions = arrayListOf(getString(if (started) R.string.act_resume else R.string.act_play) to { EpisodeCards.play(this, now) })
        store.show(now.feed)?.let { show -> actions.add(getString(R.string.act_show) to { ShowActivity.start(this, show) }) }
        Feature(now.id, tag, now.title, episodeFacts(now, System.currentTimeMillis(), words), now.art, now.description, actions)
    }

    private fun showSlide(show: Show, tag: String): Slide = Slide(show.feed) {
        Feature(show.feed, tag, show.title, showFacts(show), show.art, show.description, listOf(getString(R.string.act_show) to { ShowActivity.start(this, show) }))
    }

    private fun albumSlide(album: Album, tag: String): Slide = Slide("${AlbumActivity.ALBUM}:${album.id}") {
        Feature(
            "${AlbumActivity.ALBUM}:${album.id}", tag, album.name, albumFacts(album, words), album.art, null,
            listOf(
                getString(R.string.act_play) to { playCollection(AlbumActivity.ALBUM, album.id, album.name) },
                getString(R.string.act_album) to { AlbumActivity.start(this, AlbumActivity.ALBUM, album.id, album.name, album.art) }
            )
        )
    }

    private fun shuffleSlide(): Slide = Slide(SHUFFLE) {
        Feature(SHUFFLE, getString(R.string.pill_music), getString(R.string.top_shuffle), null, null, null, listOf(getString(R.string.act_play) to { MusicCards.playFetched(this, getString(R.string.top_shuffle)) { it.randomSongs(SHUFFLE_SIZE) } }))
    }

    private fun playlistSlide(playlist: Playlist, tag: String): Slide = Slide("${AlbumActivity.PLAYLIST}:${playlist.id}") {
        Feature(
            "${AlbumActivity.PLAYLIST}:${playlist.id}", tag, playlist.name, playlist.songCount.takeIf { it > 0 }?.let(words.tracks), playlist.art, null,
            listOf(
                getString(R.string.act_play) to { playCollection(AlbumActivity.PLAYLIST, playlist.id, playlist.name) },
                getString(R.string.act_playlist) to { AlbumActivity.start(this, AlbumActivity.PLAYLIST, playlist.id, playlist.name, playlist.art) }
            )
        )
    }

    private fun bookSlide(book: Book, tag: String): Slide = Slide(book.id) {
        val now = Books.withState(this, book)
        val started = now.positionMs > 0 && !now.finished
        val chapter = if (started && now.chapters.isNotEmpty()) now.chapters[now.chapterAt(now.positionMs)].title else null
        Feature(
            now.id, tag, now.title, bookFacts(now, chapter, words), now.art ?: now.thumb, now.description,
            listOf(
                getString(if (started) R.string.act_resume else R.string.act_play) to { playBook(now) },
                getString(R.string.act_details) to { BookActivity.start(this, now) }
            )
        )
    }

    private fun toggleSaved(station: Station) {
        val store = Store.get(this)
        store.setFavourite(station, !store.isFavourite(station.uuid))
        show()
    }

    private fun playBook(book: Book) {
        val player = player ?: return
        scope.launch {
            try {
                Books.start(this@MainActivity, player, book, null)
                startActivity(Intent(this@MainActivity, NowPlayingActivity::class.java))
            } catch (e: IOException) {
                showPanel(PanelPage(book.title, text = getString(R.string.book_failed, e.message ?: e.javaClass.simpleName)))
            }
        }
    }

    private fun playCollection(kind: String, id: String, title: String) {
        scope.launch {
            try {
                val tracks = withContext(Dispatchers.IO) {
                    val client = Music.client(this@MainActivity)
                    if (kind == AlbumActivity.PLAYLIST) client.playlist(id) else client.album(id)
                }.tracks
                if (tracks.isNotEmpty()) MusicCards.play(this@MainActivity, tracks, 0, false)
            } catch (e: IOException) {
                showPanel(PanelPage(title, text = getString(R.string.music_failed, e.message ?: e.javaClass.simpleName)))
            }
        }
    }

    private fun slides(build: () -> List<Slide?>): List<Feature> {
        val kind = current?.kind ?: return emptyList()
        val seen = HashSet<String>()
        return rests.get(kind) { build().filterNotNull().filter { seen.add(it.key) }.ifEmpty { null } }.orEmpty().map { it.build() }
    }

    private fun homeMix(stationsHeard: List<Station>, episodesHeard: List<Episode>, booksHeard: List<Book>): List<Slide> {
        fun mix(kind: Kind, history: List<Slide>, discovery: List<Slide>) =
            if (shows(kind)) blend(history.shuffled(), discovery.shuffled(), PER_KIND) { it.key } else emptyList()
        val radio = getString(R.string.pill_radio)
        val podcasts = getString(R.string.pill_podcasts)
        val albums = getString(R.string.pill_music)
        val known = getString(R.string.pill_books)
        return (
            mix(Kind.RADIO, stationsHeard.map { stationSlide(it, radio) }, (radioData?.local ?: homeStations.orEmpty()).map { stationSlide(it, radio) }) +
                mix(Kind.PODCASTS, episodesHeard.map { episodeSlide(it, podcasts) }, trending.orEmpty().map { showSlide(it, podcasts) }) +
                mix(Kind.MUSIC, homeRecent.map { albumSlide(it, albums) }, homeAlbums.map { albumSlide(it, albums) }) +
                mix(Kind.BOOKS, booksHeard.map { bookSlide(it, known) }, (Books.mostListened(this, ROW) + (bookData?.catalogued ?: homeBooks.orEmpty())).map { bookSlide(it, known) })
            ).shuffled()
    }

    private fun showHome(fresh: Boolean) {
        val store = Store.get(this)
        val stationsHeard = if (shows(Kind.RADIO)) (store.favourites() + store.recents(ROW)).distinctBy { it.uuid } else emptyList()
        val episodesHeard = if (shows(Kind.PODCASTS)) (store.continueListening(ROW) + store.newEpisodes(ROW)).distinctBy { it.id } else emptyList()
        val booksHeard = if (shows(Kind.BOOKS)) (store.recentBooks(ROW) + store.savedBooks()).distinctBy { it.id } else emptyList()
        fillHome(fresh)
        val board = slides { homeMix(stationsHeard, episodesHeard, booksHeard) }
        val stationTimes = if (shows(Kind.RADIO)) store.stationTimes("played_at", SHORTCUTS) else emptyList()
        val episodeTimes = if (shows(Kind.PODCASTS)) store.episodeTimes(SHORTCUTS) else emptyList()
        val bookTimes = if (shows(Kind.BOOKS)) store.recentBooks(SHORTCUTS) else emptyList()
        val albums = if (shows(Kind.MUSIC)) played.orEmpty() else emptyList()
        val shortcuts = latest(
            timed(stations.entries(stationTimes.map { it.first }), stationTimes.map { it.second }, stations) +
                timed(episodes.entries(episodeTimes.map { it.first }), episodeTimes.map { it.second }, episodes) +
                timed(books.entries(bookTimes), bookTimes.map { it.playedAt }, books),
            quicks(albums, music),
            { it.key },
            SHORTCUTS
        )
        render(
            board,
            shortcutGrid(shortcuts),
            listOfNotNull(
                Shelf(getString(R.string.row_continue), episodes.entries(store.continueListening(ROW)), episodes).takeIf { shows(Kind.PODCASTS) },
                Shelf(getString(R.string.row_continue_books), books.entries(store.booksInProgress(ROW)), books).takeIf { shows(Kind.BOOKS) },
                Shelf(getString(R.string.row_recent_stations), stations.entries(store.recents(ROW)), stations).takeIf { shows(Kind.RADIO) },
                Shelf(getString(R.string.row_recent_albums), albums, music) { grid(GridActivity.ALBUMS, Subsonic.RECENT, R.string.row_recent_albums) }
            ) + discoveryShelves(),
            plain(R.string.home_empty),
            shortcuts.map { it.key }
        )
    }

    private fun discoveryShelves(): List<Shelf> {
        val country = RadioSettings.country(this)
        val radio = if (country.isEmpty()) {
            Shelf(getString(R.string.row_popular_stations), stations.entries(radioData?.popular ?: homeStations.orEmpty()), stations) {
                grid(GridActivity.POPULAR, "", R.string.row_popular_stations)
            }
        } else {
            val title = getString(R.string.row_country, RadioSettings.countryName(country))
            Shelf(title, stations.entries(radioData?.local ?: homeStations.orEmpty()), stations) { GridActivity.start(this, GridActivity.COUNTRY, country, title) }
        }
        return listOfNotNull(
            Shelf(getString(R.string.row_random_albums), music.albums(homeAlbums), music) {
                grid(GridActivity.ALBUMS, Subsonic.RANDOM, R.string.row_random_albums)
            }.takeIf { shows(Kind.MUSIC) },
            radio.takeIf { shows(Kind.RADIO) },
            Shelf(getString(R.string.row_trending_podcasts), shows.entries(trending.orEmpty()), shows) {
                grid(GridActivity.CATEGORY, "", R.string.row_trending_podcasts)
            }.takeIf { shows(Kind.PODCASTS) },
            Shelf(getString(R.string.top_catalogued), books.entries(bookData?.catalogued ?: homeBooks.orEmpty()), books) {
                grid(GridActivity.NEW_BOOKS, "", R.string.top_catalogued)
            }.takeIf { shows(Kind.BOOKS) }
        )
    }

    private fun fillHome(fresh: Boolean) {
        if (homeFilling) return
        val country = RadioSettings.country(this)
        val key = Accounts.index(this)
        val needMusic = shows(Kind.MUSIC) && Music.server(this) != null && (played == null || fresh)
        val needStations = fresh && shows(Kind.RADIO) && radioData == null && homeStations.isNullOrEmpty()
        val needTrending = fresh && shows(Kind.PODCASTS) && key != null && trending == null
        val needBooks = fresh && shows(Kind.BOOKS) && Books.libriVox(this) && bookData == null && homeBooks.isNullOrEmpty()
        if (!needMusic && !needStations && !needTrending && !needBooks) return
        homeFilling = true
        loadExtra(Kind.HOME) {
            try {
                coroutineScope {
                    val first = played == null
                    val albums = async(Dispatchers.IO) {
                        try {
                            if (!needMusic) null else Music.client(this@MainActivity).let { client ->
                                client.albums(Subsonic.RECENT, ROW) to if (first) client.albums(Subsonic.RANDOM, ROW) else homeAlbums
                            }
                        } catch (e: IOException) {
                            null
                        }
                    }
                    val stationList = async(Dispatchers.IO) {
                        try {
                            if (!needStations) null else (if (country.isEmpty()) Radio.api.popular(ROW) else Radio.api.country(country, ROW)).stations
                        } catch (e: IOException) {
                            null
                        }
                    }
                    val charts = async(Dispatchers.IO) {
                        try {
                            if (key == null || !needTrending) null else Podcasts.indexTrending(key, "", "", 20).also { trendingDown = false }
                        } catch (e: IOException) {
                            trendingDown = true
                            null
                        }
                    }
                    val bookList = async(Dispatchers.IO) {
                        try {
                            if (!needBooks) null else Books.recent(this@MainActivity, ROW)
                        } catch (e: IOException) {
                            null
                        }
                    }
                    var changed = false
                    val found = albums.await()
                    if (found != null) {
                        played = music.albums(found.first)
                        homeRecent = found.first
                        homeAlbums = found.second
                        changed = first
                    } else if (needMusic && first) {
                        played = emptyList()
                    }
                    stationList.await()?.let { homeStations = it; changed = true }
                    charts.await()?.let { trending = it; changed = true }
                    bookList.await()?.let { homeBooks = it; changed = true }
                    if (changed) rests.clear(Kind.HOME)
                }
            } finally {
                homeFilling = false
            }
        }
    }

    private suspend fun fetchRadio(): RadioData = coroutineScope {
        val api = Radio.api
        val country = RadioSettings.country(this@MainActivity)
        val local = async(Dispatchers.IO) { if (country.isEmpty()) emptyList() else api.country(country, ROW).stations }
        val voted = async(Dispatchers.IO) { api.voted(country, ROW).stations }
        val popular = async(Dispatchers.IO) { api.popular(ROW).stations }
        val genres = radioGenrePicks(Narrows.all(this@MainActivity), GENRE_ROWS).map { genre ->
            genre to async(Dispatchers.IO) {
                try {
                    api.tag(genre.tag, country, ROW).stations
                } catch (e: IOException) {
                    emptyList()
                }
            }
        }
        val name = if (country.isEmpty()) "" else RadioSettings.countryName(country)
        RadioData(country, name, local.await(), voted.await(), popular.await(), genres.map { (genre, found) -> genre to found.await() })
    }

    private fun showRadio(data: RadioData) {
        val store = Store.get(this)
        val favourites = store.favourites()
        val last = store.recents(1).firstOrNull()
        val worldwide = data.country.isEmpty()
        val votedTitle = if (worldwide) getString(R.string.row_voted_worldwide) else getString(R.string.row_voted_in, data.countryName)
        if (last != null && rests.peek(Kind.RADIO)?.firstOrNull()?.key != last.uuid) rests.clear(Kind.RADIO)
        val board = slides {
            listOf(
                last?.let { stationSlide(it, getString(R.string.top_last_station)) },
                favourites.randomOrNull()?.let { stationSlide(it, getString(R.string.top_favourite)) },
                if (worldwide) data.popular.randomOrNull()?.let { stationSlide(it, getString(R.string.row_popular)) }
                else data.local.randomOrNull()?.let { stationSlide(it, getString(R.string.top_country, data.countryName)) },
                data.voted.randomOrNull()?.let { stationSlide(it, votedTitle) },
                data.genres.filter { it.second.isNotEmpty() }.randomOrNull()?.let { (genre, found) -> stationSlide(found.random(), genre.name) }
            )
        }
        val countryTitle = getString(R.string.row_country, data.countryName)
        val shelves = arrayListOf(
            Shelf(getString(R.string.row_favourites), stations.entries(favourites.take(ROW)), stations) { openLibrary(STATIONS) },
            Shelf(getString(R.string.row_played_stations), stations.entries(store.recents(ROW)), stations),
            Shelf(countryTitle, stations.entries(data.local), stations) { GridActivity.start(this, GridActivity.COUNTRY, data.country, countryTitle) },
            Shelf(votedTitle, stations.entries(data.voted), stations) { GridActivity.start(this, GridActivity.VOTED, data.country, votedTitle) }
        )
        for ((genre, found) in data.genres) {
            shelves.add(Shelf(genre.name, stations.entries(found), stations) {
                GridActivity.start(this, GridActivity.TAG, genre.tag + Books.SPLIT + data.country, genre.name)
            })
        }
        shelves.add(Shelf(getString(R.string.row_popular), stations.entries(data.popular), stations) { grid(GridActivity.POPULAR, "", R.string.row_popular) })
        shelves.add(browseShelf(TabSetting.RADIO))
        val shortcuts = fill(quicks(stations.entries(store.recents(SHORTCUTS)), stations), quicks(stations.entries(favourites), stations), { it.key }, SHORTCUTS)
        render(board, shortcutGrid(shortcuts), shelves, plain(R.string.radio_empty), shortcuts.map { it.key })
    }

    private fun showPodcasts() {
        val store = Store.get(this)
        val inProgress = store.continueListening(ROW)
        val fresh = store.newEpisodes(ROW)
        val subscribed = store.subscriptions()
        val board = slides {
            val lead = inProgress.firstOrNull()
            val next = fresh.filter { it.id != lead?.id }.randomOrNull()
            val other = subscribed.filter { it.feed != next?.feed }.randomOrNull()
                ?.let { show -> store.episodes(show.feed).filter { !it.finished && it.id != lead?.id && it.id != next?.id }.randomOrNull() }
            listOf(
                lead?.let { episodeSlide(it, getString(R.string.top_continue)) },
                next?.let { episodeSlide(it, getString(R.string.top_new_episode)) },
                other?.let { episodeSlide(it, getString(R.string.top_from_subscription)) },
                trending.orEmpty().randomOrNull()?.let { showSlide(it, getString(R.string.top_trending)) }
            )
        }
        val shortcuts = fill(quicks(episodes.entries(inProgress.take(SHORTCUTS)), episodes), quicks(shows.entries(subscribed), shows), { it.key }, SHORTCUTS)
        render(
            board,
            shortcutGrid(shortcuts),
            listOf(
                Shelf(getString(R.string.row_in_progress), episodes.entries(inProgress), episodes),
                Shelf(getString(R.string.row_new_episodes), episodes.entries(fresh), episodes),
                Shelf(getString(R.string.row_subscriptions), shows.entries(subscribed.take(ROW)), shows) { openLibrary(SHOWS) },
                Shelf(getString(R.string.row_trending), shows.entries(trending.orEmpty()), shows) { grid(GridActivity.CATEGORY, "", R.string.row_trending) }
            ) + podcastGenres.orEmpty().map { (pick, found) ->
                Shelf(pick, shows.entries(found), shows) { GridActivity.start(this, GridActivity.CATEGORY, pick, pick) }
            } + listOf(
                browseShelf(TabSetting.PODCASTS)
            ),
            emptyNote(
                listOf(
                    Source(Accounts.gpodder(this) != null, Accounts.syncProblem(this) != null, R.string.sync_unreachable),
                    Source(Accounts.index(this) != null, trendingDown, R.string.index_unreachable)
                ),
                R.string.podcasts_empty,
                R.string.podcasts_empty
            ),
            shortcuts.map { it.key }
        )
        val picks = podcastGenrePicks(subscribed, GENRE_ROWS)
        val picksFor = picks.joinToString("\u0001")
        if (refreshing?.isActive != true) {
            refreshing = scope.launch {
                val changed = withContext(Dispatchers.IO) {
                    val key = Accounts.index(this@MainActivity)
                    var charted = false
                    if (podcastGenresFor != picksFor) {
                        podcastGenres = coroutineScope {
                            picks.map { pick ->
                                async {
                                    pick to try {
                                        Podcasts.appleGenre(pick).take(ROW)
                                    } catch (e: IOException) {
                                        emptyList()
                                    }
                                }
                            }.map { it.await() }
                        }
                        podcastGenresFor = picksFor
                        charted = true
                    }
                    if (key == null) {
                        if (trending != null) charted = true
                        trending = null
                    } else if (trending == null) {
                        trending = try {
                            Podcasts.indexTrending(key, "", "", 20).also { trendingDown = false }
                        } catch (e: IOException) {
                            trendingDown = true
                            emptyList()
                        }
                        charted = true
                    }
                    charted
                }
                if (changed && current?.kind == Kind.PODCASTS) {
                    rests.clear(Kind.PODCASTS)
                    show()
                }
            }
        }
    }

    private suspend fun fetchMusic(): MusicData = coroutineScope {
        val context = this@MainActivity
        val added = async(Dispatchers.IO) { Music.client(context).albums(Subsonic.NEWEST, ROW) }
        val recent = async(Dispatchers.IO) { Music.client(context).albums(Subsonic.RECENT, ROW) }
        val random = async(Dispatchers.IO) { Music.client(context).albums(Subsonic.RANDOM, ROW) }
        val playlists = async(Dispatchers.IO) { Music.client(context).playlists() }
        val favourites = async(Dispatchers.IO) { Music.client(context).starred() }
        val frequent = async(Dispatchers.IO) { Music.client(context).albums(Subsonic.FREQUENT, ROW) }
        val highest = async(Dispatchers.IO) { Music.client(context).albums(Subsonic.HIGHEST, ROW) }
        val found = favourites.await()
        MusicData(added.await(), recent.await(), random.await(), playlists.await(), found.albums, found.artists, frequent.await(), highest.await(), found.tracks)
    }

    private fun showMusic(data: MusicData) {
        val board = slides {
            listOf(
                shuffleSlide(),
                data.added.randomOrNull()?.let { albumSlide(it, getString(R.string.top_added)) },
                data.recent.randomOrNull()?.let { albumSlide(it, getString(R.string.top_played)) },
                data.random.randomOrNull()?.let { albumSlide(it, getString(R.string.top_random)) },
                data.favouriteAlbums.randomOrNull()?.let { albumSlide(it, getString(R.string.top_favourite)) },
                data.playlists.randomOrNull()?.let { playlistSlide(it, getString(R.string.top_playlist)) }
            )
        }
        val shortcuts = fill(quicks(music.albums(data.recent), music), quicks(music.albums(data.favouriteAlbums), music), { it.key }, SHORTCUTS)
        render(
            board,
            shortcutGrid(shortcuts),
            listOf(
                Shelf(getString(R.string.row_added), music.albums(data.added), music) { grid(GridActivity.ALBUMS, Subsonic.NEWEST, R.string.row_added) },
                Shelf(getString(R.string.row_recent), music.albums(data.recent), music) { grid(GridActivity.ALBUMS, Subsonic.RECENT, R.string.row_recent) },
                Shelf(getString(R.string.row_most_played), music.albums(data.frequent), music) { grid(GridActivity.ALBUMS, Subsonic.FREQUENT, R.string.row_most_played) },
                Shelf(getString(R.string.row_top_rated), music.albums(data.highest), music) { grid(GridActivity.ALBUMS, Subsonic.HIGHEST, R.string.row_top_rated) },
                Shelf(getString(R.string.row_random), music.albums(data.random), music) { grid(GridActivity.ALBUMS, Subsonic.RANDOM, R.string.row_random) },
                Shelf(getString(R.string.row_fav_albums), music.albums(data.favouriteAlbums.take(ROW)), music) { openLibrary(ALBUMS) },
                Shelf(getString(R.string.row_fav_artists), music.artists(data.favouriteArtists.take(ROW)), music) { openLibrary(ARTISTS) },
                Shelf(getString(R.string.row_fav_songs), music.tracks(data.songs.take(ROW)), music) { openLibrary(SONGS) },
                Shelf(getString(R.string.row_playlists), music.playlists(data.playlists.take(ROW)), music) { openLibrary(PLAYLISTS) }
            ) + musicGenres.orEmpty().map { (genre, albums) ->
                Shelf(genre.name, music.albums(albums), music) { GridActivity.start(this, GridActivity.GENRE, genre.key, genre.name) }
            } + listOf(
                browseShelf(TabSetting.MUSIC)
            ),
            plain(R.string.music_empty),
            shortcuts.map { it.key }
        )
        if (musicGenres == null && musicGenreJob?.isActive != true) {
            musicGenreJob = scope.launch {
                musicGenres = withContext(Dispatchers.IO) {
                    try {
                        val client = Music.client(this@MainActivity)
                        coroutineScope {
                            client.genres().take(GENRE_ROWS).map { genre -> async { genre to client.genreAlbums(genre.key, ROW, 0) } }.map { it.await() }
                        }
                    } catch (e: IOException) {
                        emptyList()
                    }
                }
                if (current?.kind == Kind.MUSIC) show()
            }
        }
    }

    private suspend fun fetchBooks(): BookData = coroutineScope {
        val context = this@MainActivity
        val hasServer = Books.server(context) != null
        val own = async(Dispatchers.IO) {
            try {
                if (hasServer) serverBooks() else emptyList<Book>() to null
            } catch (e: IOException) {
                null
            }
        }
        val catalogued = async(Dispatchers.IO) {
            try {
                Books.recent(context, ROW)
            } catch (e: IOException) {
                null
            }
        }
        val recent = catalogued.await()
        val libriVox = Books.libriVox(context)
        booksDown = libriVox && recent == null
        val shelved = own.await()
        bookServerDown = shelved == null
        BookData(shelved?.first.orEmpty(), Books.mostListened(context, ROW), recent.orEmpty(), hasServer, libriVox, shelved?.second)
    }

    fun radioChanged() {
        radioData = null
        homeStations = null
        rests.clear(Kind.RADIO, Kind.HOME)
        show()
    }

    fun podcastsChanged() {
        show()
    }

    fun booksChanged() {
        bookData = null
        genreRows = null
        rests.clear(Kind.BOOKS, Kind.HOME)
        if (current?.kind == Kind.BOOKS) show()
    }

    private fun serverBooks(): Pair<List<Book>, String?> {
        val shelf = Books.shelf(this)
        Books.pullProgress(this)
        val libraries = shelf.libraries()
        return libraries.flatMap { shelf.recent(it.id, ROW) }.sortedByDescending { it.second }.take(ROW).map { it.first } to libraries.singleOrNull()?.id
    }

    private fun showBooks(data: BookData) {
        val store = Store.get(this)
        val reading = store.booksInProgress(ROW)
        val board = slides {
            listOf(
                reading.firstOrNull()?.let { bookSlide(it, getString(R.string.top_continue)) },
                data.server.randomOrNull()?.let { bookSlide(it, getString(R.string.top_server)) },
                data.most.randomOrNull()?.let { bookSlide(it, getString(R.string.top_most)) },
                data.catalogued.randomOrNull()?.let { bookSlide(it, getString(R.string.top_catalogued)) }
            )
        }
        val shelves = arrayListOf(
            Shelf(getString(R.string.row_in_progress), books.entries(reading), books),
            Shelf(getString(R.string.row_added), books.entries(data.server), books, more = data.soleLibrary?.let { sole -> { grid(GridActivity.LIBRARY_RECENT, sole, R.string.row_added) } }),
            Shelf(getString(R.string.top_catalogued), books.entries(data.catalogued), books) { grid(GridActivity.NEW_BOOKS, "", R.string.top_catalogued) },
            Shelf(getString(R.string.top_most), books.entries(data.most), books) { grid(GridActivity.POPULAR_BOOKS, "", R.string.top_most) }
        )
        for ((group, found) in genreRows.orEmpty()) {
            shelves.add(Shelf(getString(group.titleRes), books.entries(found), books) { browse(BrowseActivity.GENRES, group.key, group.titleRes) })
        }
        shelves.add(browseShelf(TabSetting.BOOKS))
        val shortcuts = fill(quicks(books.entries(reading.take(SHORTCUTS)), books), quicks(books.entries(store.savedBooks()), books), { it.key }, SHORTCUTS)
        render(
            board,
            shortcutGrid(shortcuts),
            shelves,
            emptyNote(
                listOf(
                    Source(data.libriVox, booksDown, R.string.books_unreachable),
                    Source(data.hasServer, bookServerDown, R.string.book_server_unreachable)
                ),
                R.string.books_empty,
                R.string.books_off
            ),
            shortcuts.map { it.key }
        )
        if (data.libriVox && genreRows == null && genreJob?.isActive != true) {
            genreJob = scope.launch {
                genreRows = withContext(Dispatchers.IO) {
                    try {
                        Books.genreRows(this@MainActivity, ROW)
                    } catch (e: IOException) {
                        emptyList()
                    }
                }
                if (current?.kind == Kind.BOOKS) show()
            }
        }
    }

    private fun showLibrary(fresh: Boolean) {
        val store = Store.get(this)
        val showsMusic = shows(Kind.MUSIC)
        val hasMusic = showsMusic && Music.server(this) != null
        val categories = ArrayList<Category>()
        if (shows(Kind.RADIO)) {
            categories.add(Category(STATIONS, R.string.filter_stations, R.string.row_favourites, stations) {
                store.stationTimes("favourite_at", EVERY).let { found -> stamped(stations.entries(found.map { it.first }), found.map { it.second }) }
            })
        }
        if (shows(Kind.PODCASTS)) {
            categories.add(Category(SHOWS, R.string.row_podcasts, R.string.row_subscriptions, shows) {
                store.subscriptionTimes(EVERY).let { found -> stamped(shows.entries(found.map { it.first }), found.map { it.second }) }
            })
        }
        if (showsMusic) {
            categories.add(Category(ALBUMS, R.string.row_albums, R.string.row_fav_albums, music) { if (hasMusic) libraryFetched[ALBUMS] else emptyList() })
            categories.add(Category(ARTISTS, R.string.row_artists, R.string.row_fav_artists, music) { if (hasMusic) libraryFetched[ARTISTS] else emptyList() })
            categories.add(Category(SONGS, R.string.row_songs, R.string.row_fav_songs, music) { if (hasMusic) libraryFetched[SONGS] else emptyList() })
            categories.add(Category(PLAYLISTS, R.string.row_playlists, R.string.row_playlists, music) { if (hasMusic) libraryFetched[PLAYLISTS] else emptyList() })
        }
        if (shows(Kind.BOOKS)) {
            categories.add(Category(BOOKS, R.string.filter_audiobooks, R.string.row_saved_books, books) {
                store.savedBookTimes(EVERY).let { found -> stamped(books.entries(found.map { it.first }), found.map { it.second }) }
            })
        }
        val held = categories.map { it to it.entries() }
        libraryKeys = categories.map { it.key }
        if (focusLibraryChoice) {
            focusLibraryChoice = false
            pendingChip = libraryKeys.indexOf(libraryChoice)
        }
        val chosen = held.firstOrNull { it.first.key == libraryChoice }
        if (chosen == null) libraryChoice = EVERYTHING
        libraryChips = categories.map { category ->
            Chip(getString(category.nameRes), { libraryChoice == category.key }) {
                libraryChoice = if (libraryChoice == category.key) EVERYTHING else category.key
                show()
            }
        }
        val shelves = if (chosen == null) {
            val mixed = latest(
                held.flatMap { (category, timed) -> timed.orEmpty().map { Timed(category to it.item, it.at) } },
                emptyList(),
                { it.first.key + ":" + it.second.id },
                Int.MAX_VALUE
            )
            val routed = RoutedCards(mixed.associate { it.second.id to it.first.listener })
            Packing.rows(mixed.map { it.second }, Packing.BUDGET).map { Shelf("", it, routed) }
        } else {
            val title = getString(chosen.first.titleRes)
            val entries = chosen.second?.map { it.item }
            when {
                entries == null -> listOf(Shelf(title, emptyList(), chosen.first.listener, keep = true))
                entries.isEmpty() && chosen.first.listener === music && !hasMusic ->
                    listOf(Shelf(getString(R.string.music_none), emptyList(), chosen.first.listener, keep = true))
                entries.isEmpty() -> listOf(Shelf(getString(R.string.library_none, title), emptyList(), chosen.first.listener, keep = true))
                else -> Packing.rows(entries, Packing.BUDGET).mapIndexed { place, chunk -> Shelf(if (place == 0) title else "", chunk, chosen.first.listener) }
            }
        }
        render(emptyList(), null, shelves, plain(R.string.library_empty), listOf(libraryChoice))
        if ((starred == null || fresh) && hasMusic) {
            loadExtra(Kind.LIBRARY) {
                try {
                    val (found, lists) = withContext(Dispatchers.IO) {
                        val client = Music.client(this@MainActivity)
                        client.starred() to client.playlists()
                    }
                    starred = found.albums
                    val albums = found.albums.sortedByDescending { it.starredAt }
                    val artists = found.artists.sortedByDescending { it.starredAt }
                    val tracks = found.tracks.sortedByDescending { it.starredAt }
                    val playlists = lists.sortedByDescending { it.changedAt }
                    libraryFetched[ALBUMS] = stamped(music.albums(albums), albums.map { it.starredAt })
                    libraryFetched[ARTISTS] = stamped(music.artists(artists), artists.map { it.starredAt })
                    libraryFetched[SONGS] = stamped(music.tracks(tracks), tracks.map { it.starredAt })
                    libraryFetched[PLAYLISTS] = stamped(music.playlists(playlists), playlists.map { it.changedAt })
                } catch (e: IOException) {
                    if (starred == null) {
                        starred = emptyList()
                        for (key in listOf(ALBUMS, ARTISTS, SONGS, PLAYLISTS)) libraryFetched[key] = emptyList()
                    }
                }
            }
        }
    }

    private fun grid(kind: String, arg: String, titleRes: Int) = GridActivity.start(this, kind, arg, getString(titleRes))

    private fun browse(kind: String, arg: String, titleRes: Int) = BrowseActivity.start(this, kind, arg, getString(titleRes))

    private fun openLibrary(choice: String) {
        shell.library.requestFocus()
        focusLibraryChoice = true
        select(page(Kind.LIBRARY), choice)
    }

    private fun loadExtra(kind: Kind, load: suspend () -> Unit) {
        extra?.cancel()
        extra = scope.launch {
            load()
            if (current?.kind == kind) show()
        }
    }


    private fun quicks(entries: List<Entry>, listener: CardListener): List<Quick> =
        entries.map { entry -> Quick(entry.id, entry.title, entry.subtitle.orEmpty(), entry.artUrl) { listener.onCardClicked(entry) } }

    private fun stamped(entries: List<Entry>, times: List<Long>): List<Timed<Entry>> = entries.zip(times) { entry, at -> Timed(entry, at) }

    private fun timed(entries: List<Entry>, times: List<Long>, listener: CardListener): List<Timed<Quick>> =
        quicks(entries, listener).zip(times) { quick, at -> Timed(quick, at) }

    private fun shortcutGrid(items: List<Quick>): (() -> View)? =
        if (items.isEmpty()) null else ({ ShortcutGrid(this).also { it.set(items) } })

    private fun browseShelf(kind: String): Shelf {
        val tiles = BrowseTiles(this)
        val entries = tiles.kind(kind).map { tile ->
            Entry(tile.id, tile.title, null, shape = Shape.CATEGORY, cover = { BrowseArt.single(this, tile) })
        }
        return Shelf(getString(R.string.browse_row), entries, tiles.opener, browse = true)
    }

    private fun render(board: List<Feature>, top: (() -> View)?, shelves: List<Shelf>, note: EmptyNote, topKeys: List<String> = emptyList()) {
        val gridKeys = if (top == null) emptySet() else topKeys.toSet()
        val filled = shelves.map { shelf ->
            val kept = if (shelf.browse) shelf.entries else unshown(shelf.entries, gridKeys) { it.id }
            Shelf(shelf.title, kept, shelf.listener, shelf.keep, shelf.browse, shelf.more.takeIf { shelf.entries.size >= ROW })
        }.filter { it.keep || it.entries.isNotEmpty() }
        val chips = chips()
        val held = current?.kind != Kind.LIBRARY
        val boarded = board.isNotEmpty()
        val bare = filled.none { !it.browse } && top == null
        val text = note.texts.joinToString("\n") { getString(it) }
        val boardPlace = billboard.focusedPlace
        when {
            boarded -> billboard.set(board)
            held -> billboard.hold(text.takeIf { bare }, if (bare && note.offer) offers() else emptyList(), homeFilling && current?.kind == Kind.HOME)
        }
        val header = chips != null || top != null || held
        val headSignature = "top " + current?.kind + (top != null) + boarded + topKeys.joinToString(",")
        val signature = listOf(headSignature) + filled.map { shelf ->
            shelf.title + ":" + shelf.entries.joinToString(",") { it.id + "|" + (it.progress * 100).toInt() + "|" + it.dimmed }
        }
        if (signature != shown) {
            val sameHead = shown.firstOrNull() == headSignature
            val focusInRows = rows.hasFocus() && !(sameHead && rows.getChildAt(0)?.hasFocus() == true)
            val left = rows.focusedChild as? RowView
            val leftTitle = left?.title?.text?.toString()
            val leftIndex = if (left == null) 0 else rows.getChildAdapterPosition(left) - if (adapter.header != null) 1 else 0
            val leftCard = left?.cards?.lastPosition ?: 0
            val leftId = (left?.cards?.adapter as? CardAdapter)?.entries?.getOrNull(leftCard)?.id
            val leftChip = (adapter.headerView as? TabHeader)?.chips?.focusedChip ?: -1
            val leftGrid = (adapter.headerView as? TabHeader)?.top as? ShortcutGrid
            val leftShortcut = leftGrid?.focusedPlace ?: -1
            val leftShortcutKey = leftGrid?.focusedKey
            shown = signature
            val built = filled.map { shelf ->
                val cards = CardAdapter(shelf.listener)
                cards.entries = shelf.entries
                if (shelf.more != null) {
                    cards.moreLabel = getString(R.string.see_all)
                    cards.onMore = shelf.more
                }
                RowsAdapter.Row(shelf.title, cards)
            }
            if (sameHead && header) {
                adapter.replaceRows(built)
            } else {
                adapter.header = if (header) ({ TabHeader(this, chips, top?.invoke(), if (held) unparented(billboard) else null) }) else null
                adapter.rows = built
            }
            if (pendingChip >= 0) {
                focusPendingChip()
            } else if (held && boardPlace >= 0 && !sameHead) {
                rows.post { billboard.focusPlace(boardPlace) }
            } else if (leftShortcut >= 0 && !sameHead) {
                rows.post {
                    val head = adapter.headerView as? TabHeader
                    if ((head?.top as? ShortcutGrid)?.focusShortcut(leftShortcutKey, leftShortcut) != true && head?.chips?.requestFocus() != true) focusFallback()
                }
            } else if (focusInRows) {
                val index = filled.indices.filter { filled[it].title == leftTitle }.minByOrNull { abs(it - leftIndex) }
                if (index == null && leftChip >= 0) {
                    rows.post { (adapter.headerView as? TabHeader)?.chips?.focusChip(leftChip) }
                } else if (index == null) {
                    rows.post { if (rows.getChildAt(0)?.requestFocus() != true) focusFallback() }
                } else {
                    val cards = built[index].adapter
                    val card = cards.entries.indexOfFirst { it.id == leftId }.takeIf { it >= 0 } ?: leftCard.coerceAtMost(cards.itemCount - 1)
                    refocus(index + if (header) 1 else 0, card)
                }
            }
        }
        message.text = text
        empty.visibility = if (!held && bare) View.VISIBLE else View.GONE
    }

    private fun offers(): List<Pair<String, () -> Unit>> = listOf(
        getString(if (current?.kind == Kind.MUSIC) R.string.empty_add_server else R.string.settings_title) to { setUp() },
        getString(R.string.empty_hide) to { offerHide() }
    )

    private fun plain(res: Int): EmptyNote = EmptyNote(listOf(res), false)

    private fun setUp() {
        if (current?.kind == Kind.MUSIC) showPanel(SettingsForms.music(this)) else showPanel(SettingsPages.root(this))
    }

    private fun offerHide() {
        val kind = current?.kind ?: return
        val tab = kind.tab ?: return
        ConfirmDialog(this, getString(R.string.hide_title, getString(page(kind).titleRes)), getString(R.string.hide_note), getString(R.string.hide_confirm)) {
            Look.setHidden(this, tab, true)
            rests.clear(Kind.HOME)
            chooseKind(Kind.HOME, 0)
        }.show()
    }

    private fun <T : View> unparented(view: T): T {
        (view.parent as? ViewGroup)?.removeView(view)
        return view
    }

    private fun focusPendingChip() {
        val place = pendingChip
        if (place < 0) return
        rows.post {
            val strip = (adapter.headerView as? TabHeader)?.chips ?: return@post
            pendingChip = -1
            rows.scrollToPosition(0)
            strip.focusChip(place)
        }
    }

    private fun refocus(position: Int, card: Int) {
        rows.post {
            (rows.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(position, 0)
            rows.post {
                val row = rows.findViewHolderForAdapterPosition(position)?.itemView as? RowView
                if (row == null) {
                    focusFallback()
                } else {
                    row.cards.lastPosition = card
                    row.cards.scrollToPosition(card)
                    row.cards.post {
                        if (row.cards.requestFocus()) rows.scrollBy(0, row.top - rows.paddingTop) else focusFallback()
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val back = event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE
        if (!back || panel != null) return super.dispatchKeyEvent(event)
        if (current?.kind == Kind.LIBRARY && libraryChoice != EVERYTHING) {
            if (event.action == KeyEvent.ACTION_UP) {
                val place = libraryKeys.indexOf(libraryChoice)
                libraryChoice = EVERYTHING
                show()
                rows.post {
                    rows.scrollToPosition(0)
                    rows.post { (adapter.headerView as? TabHeader)?.chips?.focusChip(place) }
                }
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_UP) {
            val focused = currentFocus
            val kind = current?.kind
            when {
                focused != null && isInside(focused, rows) && backToChips(rowPosition(focused), inChips(focused)) -> {
                    rows.scrollToPosition(0)
                    rows.post {
                        val strip = (adapter.headerView as? TabHeader)?.chips
                        if (strip != null) strip.focusChip(backChip(chipKinds.indexOf(kind))) else rows.getChildAt(0)?.requestFocus()
                    }
                }
                kind == Kind.LIBRARY -> {
                    shell.home.requestFocus()
                    select(pages.first())
                }
                kind != Kind.HOME -> chooseKind(Kind.HOME, chipKinds.indexOf(kind))
                else -> ConfirmDialog(this, getString(R.string.exit_title), null, getString(R.string.exit_confirm)) {
                    player?.run {
                        stop()
                        clearMediaItems()
                    }
                    finish()
                }.show()
            }
        }
        return true
    }

    private companion object {
        const val ROW = 20
        const val ROWS_TOP = 8
        const val CHIPS_ROOM = 62

        const val PER_KIND = 2
        const val GENRE_ROWS = 5
        const val SHUFFLE_SIZE = 100
        const val SHUFFLE = "shuffle"
        const val EVERY = 1000
        const val EVERYTHING = "everything"
        const val STATIONS = "stations"
        const val SHOWS = "shows"
        const val ALBUMS = "albums"
        const val ARTISTS = "artists"
        const val SONGS = "songs"
        const val PLAYLISTS = "playlists"
        const val BOOKS = "books"
    }
}
