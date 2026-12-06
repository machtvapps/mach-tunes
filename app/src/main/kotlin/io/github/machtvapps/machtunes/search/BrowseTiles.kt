package io.github.machtvapps.machtunes.search

import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.home.BrowseActivity
import io.github.machtvapps.machtunes.home.GridActivity
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicCards
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.podcast.Accounts
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.radio.Narrow
import io.github.machtvapps.machtunes.radio.Narrows
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.RadioSettings
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.TabSetting
import java.io.IOException
import java.util.Calendar

class BrowseTiles(private val activity: MachActivity) {
    private val music = shown(TabSetting.MUSIC) && Music.server(activity) != null
    private val radio = shown(TabSetting.RADIO)
    private val podcasts = shown(TabSetting.PODCASTS)
    private val libriVox = shown(TabSetting.BOOKS) && Books.libriVox(activity)
    private val shelf = shown(TabSetting.BOOKS) && Books.server(activity) != null
    private val books = libriVox || shelf
    private val genreNames: List<String> by lazy {
        try {
            Music.client(activity).genres().map { it.key }
        } catch (e: IOException) {
            emptyList()
        }
    }

    val opener = object : CardListener {
        override fun onCardClicked(entry: Entry) {
            open(entry.id, entry.title)
        }

        override fun onCardMenu(entry: Entry) {
        }
    }

    fun all(): List<Tile> = KINDS.flatMap { links(it).take(1) } + KINDS.flatMap { links(it).drop(1) } + popular() + topics()

    fun kind(kind: String): List<Tile> = links(kind) + when {
        kind == TabSetting.MUSIC && music -> yours()
        kind == TabSetting.RADIO && radio -> saved()
        else -> emptyList()
    }

    private fun yours(): List<Tile> = listOf(
        tile(join(GRID, GridActivity.PLAYLISTS, ""), R.string.row_playlists) { Music.client(activity).playlists().map { it.art } },
        tile(SHUFFLE, R.string.browse_shuffle) { albums(Subsonic.RANDOM) }
    )

    private fun saved(): List<Tile> = Narrows.all(activity).map { narrow ->
        Tile(join(NARROW, narrow.kind, narrow.key, narrow.name), activity.getString(R.string.browse_stations, narrow.name), { narrowArt(narrow) }) { fallback(narrow.name) }
    }

    private fun links(kind: String): List<Tile> = when (kind) {
        TabSetting.MUSIC -> if (!music) emptyList() else listOf(
            tile(join(FIND, TabSetting.MUSIC), R.string.pill_music, newest),
            tile(join(GRID, GridActivity.ARTISTS, ""), R.string.row_artists) { Music.client(activity).artists().map { it.art } },
            tile(join(GRID, GridActivity.ALBUMS, Subsonic.A_TO_Z), R.string.row_albums) { albums(Subsonic.A_TO_Z) },
            tile(join(GRID, GridActivity.MUSIC_GENRES, ""), R.string.browse_music_genres) {
                Music.client(activity).genres().take(ART).flatMap { Music.client(activity).genreAlbums(it.key, 1, 0) }.map { it.art }
            },
            tile(join(GRID, GridActivity.MUSIC_DECADES, ""), R.string.filter_years) {
                val decade = Calendar.getInstance().get(Calendar.YEAR) / 10 * 10
                Music.client(activity).yearAlbums(decade - 30, decade - 21, ART, 0).map { it.art }
            }
        )
        TabSetting.RADIO -> if (!radio) emptyList() else listOf(tile(join(FIND, TabSetting.RADIO), R.string.pill_radio, stations))
        TabSetting.PODCASTS -> if (!podcasts) emptyList() else listOf(
            tile(join(FIND, TabSetting.PODCASTS), R.string.pill_podcasts) {
                Store.get(activity).subscriptions().map { it.art } + Podcasts.appleGenre(PODCAST_ART).take(ART).map { it.art }
            },
            tile(join(GRID, GridActivity.CATEGORIES, ""), R.string.browse_categories) { Podcasts.appleGenre(CATEGORY_ART).take(ART).map { it.art } }
        )
        else -> if (!books) emptyList() else listOfNotNull(
            tile(join(FIND, TabSetting.BOOKS), R.string.pill_books) { covers(own() + if (libriVox) Books.newer(activity, ART, 0).books else emptyList()) },
            tile(join(BROWSE, BrowseActivity.GENRES, ""), R.string.browse_book_genres) {
                covers(own() + if (libriVox) Books.genre(activity, GENRE_ART, ART, 0).books else emptyList())
            },
            tile(join(BROWSE, BrowseActivity.AUTHORS, ""), R.string.filter_authors) { covers(own() + Books.mostListened(activity, ART)) },
            if (shelf) tile(join(GRID, GridActivity.BOOK_SERIES, ""), R.string.filter_series) { covers(own()) } else null,
            if (shelf) tile(join(GRID, GridActivity.LIBRARIES, ""), R.string.row_libraries) { covers(own()) } else null
        )
    }

    fun open(id: String, title: String) {
        val parts = id.split(SPLIT)
        when (parts[0]) {
            GRID -> GridActivity.start(activity, parts[1], parts[2], title)
            BROWSE -> BrowseActivity.start(activity, parts[1], parts[2], title)
            TOPIC -> HubActivity.start(activity, parts[1])
            NARROW -> StationSearchActivity.start(activity, Narrow(parts[1], parts[2], parts[3]))
            SHUFFLE -> MusicCards.playFetched(activity, activity.getString(R.string.top_shuffle)) { it.randomSongs(SHUFFLE_SIZE) }
            FIND -> when (parts[1]) {
                TabSetting.RADIO -> StationSearchActivity.start(activity)
                TabSetting.PODCASTS -> PodcastSearchActivity.start(activity)
                TabSetting.MUSIC -> MusicSearchActivity.start(activity)
                else -> BookSearchActivity.start(activity)
            }
        }
    }

    private fun popular(): List<Tile> {
        val key = Accounts.index(activity)
        return listOfNotNull(
            if (music) tile(join(GRID, GridActivity.ALBUMS, Subsonic.NEWEST), R.string.top_added, newest) else null,
            if (radio) tile(join(GRID, GridActivity.POPULAR, ""), R.string.row_popular, stations) else null,
            if (podcasts && key != null) tile(join(GRID, GridActivity.CATEGORY, ""), R.string.row_trending) { Podcasts.indexTrending(key, "", "", ART).map { it.art } } else null,
            if (libriVox) tile(join(GRID, GridActivity.NEW_BOOKS, ""), R.string.top_catalogued) { covers(Books.newer(activity, ART, 0).books) } else null,
            if (libriVox) tile(join(GRID, GridActivity.POPULAR_BOOKS, ""), R.string.top_most) { covers(Books.mostListened(activity, ART)) } else null
        )
    }

    private fun topics(): List<Tile> = Topics.all.mapNotNull { topic ->
        val station = topic.station.takeIf { radio }
        val genres = topic.music.takeIf { music }.orEmpty()
        val podcast = topic.podcast.takeIf { podcasts }
        val book = topic.book.takeIf { libriVox }
        if (station == null && genres.isEmpty() && podcast == null && book == null) return@mapNotNull null
        Tile(join(TOPIC, topic.name), topic.name, {
            val albums = Topics.musicGenre(topic, if (genres.isEmpty()) emptyList() else genreNames)
                ?.let { found -> Music.client(activity).genreAlbums(found, ART, 0).map { it.art } }.orEmpty()
            val shows = podcast?.let { found -> Podcasts.appleGenre(found).take(ART).map { it.art } }.orEmpty()
            val covers = book?.let { found -> covers(Books.genre(activity, found, ART, 0).books) }.orEmpty()
            val logos = station?.let { found -> Radio.api.tag(found, RadioSettings.country(activity), ART).stations.map { it.favicon } }.orEmpty()
            albums + shows + covers + logos
        }) { fallback(topic.name) }
    }

    private val newest: () -> List<String?> = { albums(Subsonic.NEWEST) }

    private val stations: () -> List<String?> = { Radio.api.popular(ART).stations.map { it.favicon } }

    private fun albums(type: String): List<String?> = Music.client(activity).albums(type, ART).map { it.art }

    private fun own(): List<Book> =
        if (!shelf) emptyList() else Books.shelf(activity).let { found -> found.libraries().firstOrNull()?.let { found.page(it.id, 0, ART).first }.orEmpty() }

    private fun covers(found: List<Book>): List<String?> = found.map { it.art ?: it.thumb }

    private fun narrowArt(narrow: Narrow): List<String?> = when (narrow.kind) {
        Narrows.COUNTRY -> Radio.api.country(narrow.key, ART).stations
        Narrows.GENRE -> Radio.api.tag(narrow.key, RadioSettings.country(activity), ART).stations
        else -> Radio.api.find("", "", "", narrow.key, ART, 0).stations
    }.map { it.favicon }

    private fun fallback(title: String): List<String?> = Podcasts.appleSearch(title).map { it.art }

    private fun tile(id: String, titleRes: Int, art: () -> List<String?>): Tile {
        val title = activity.getString(titleRes)
        return Tile(id, title, art) { fallback(title) }
    }

    private fun shown(tab: String): Boolean = tab !in Look.hidden

    companion object {
        private const val ART = 12
        private val KINDS = listOf(TabSetting.MUSIC, TabSetting.RADIO, TabSetting.PODCASTS, TabSetting.BOOKS)
        private const val SHUFFLE_SIZE = 100
        private const val PODCAST_ART = "Society & Culture"
        private const val CATEGORY_ART = "Arts"
        private const val GENRE_ART = "Literary Fiction"
        private const val SPLIT = "\u0001"
        private const val GRID = "grid"
        private const val BROWSE = "browse"
        private const val TOPIC = "topic"
        private const val NARROW = "narrow"
        private const val FIND = "find"
        private const val SHUFFLE = "shuffle"

        private fun join(vararg parts: String): String = parts.joinToString(SPLIT)

        fun entries(placed: List<Pair<Tile, String?>>): List<Entry> =
            placed.map { (tile, url) -> Entry(tile.id, tile.title, null, shape = Shape.CATEGORY, cover = url?.let { found -> { found } }) }
    }
}
