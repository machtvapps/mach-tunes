package io.github.machtvapps.machtunes.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.music.Album
import io.github.machtvapps.machtunes.music.Artist
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicCards
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.music.Track
import io.github.machtvapps.machtunes.ui.CardListener
import java.util.Calendar

internal sealed interface MusicHit

internal class AlbumHit(val album: Album) : MusicHit

internal class ArtistHit(val artist: Artist) : MusicHit

internal class SongHit(val track: Track) : MusicHit

internal class MusicSearchActivity : FilterSearchActivity<MusicHit>() {
    private val music = MusicCards(this) { }
    private var songs: List<Track> = emptyList()
    override val hintRes = R.string.search_hint
    override val listener: CardListener = music
    override val filters = listOf(
        SearchFilter(TYPE, R.string.filter_type, R.string.filter_type, any = false) {
            listOf(Option(ALBUMS, getString(R.string.row_albums), 0), Option(ARTISTS, getString(R.string.row_artists), 0), Option(SONGS, getString(R.string.row_songs), 0))
        },
        SearchFilter(LIST, R.string.filter_list, R.string.filter_list, any = false) {
            LISTS.map { (key, label) -> Option(key, getString(label), 0) }
        },
        SearchFilter(ARTIST, R.string.filter_artist, R.string.row_artists) { Music.client(this).artists().map { Option(it.id, it.name, 0) } },
        SearchFilter(GENRE, R.string.filter_genre, R.string.filter_genres) { Music.client(this).genres() },
        SearchFilter(DECADE, R.string.filter_decade, R.string.filter_decades) {
            Music.client(this).decades(Calendar.getInstance().get(Calendar.YEAR), OLDEST_YEAR)
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preset(TYPE, ALBUMS, getString(R.string.row_albums))
        preset(LIST, Subsonic.A_TO_Z, getString(R.string.list_a_to_z))
    }

    override fun sticky(filter: SearchFilter): Boolean = filter.id == TYPE || filter.id == LIST

    override fun shown(filter: SearchFilter, set: Map<String, String>, text: String): Boolean {
        val type = set[TYPE]
        return when (filter.id) {
            TYPE -> true
            LIST -> type == ALBUMS && text.isEmpty() && set.keys.none { it == ARTIST || it == GENRE || it == DECADE }
            GENRE -> type == ALBUMS || type == SONGS
            else -> type == ALBUMS
        }
    }

    override fun restarted() {
        songs = emptyList()
    }

    override suspend fun sources(text: String, set: Map<String, String>): List<Source<MusicHit>> {
        val client = Music.client(this)
        val genre = set[GENRE]
        return when (set[TYPE]) {
            ARTISTS -> listOf(
                if (text.isNotEmpty()) paged { client.searchArtists(text, PAGE, it).map { found -> ArtistHit(found) } }
                else once { client.artists().map { ArtistHit(it) } }
            )
            SONGS -> listOf(paged { offset ->
                when {
                    text.isNotEmpty() -> client.searchSongs(text, PAGE, offset)
                    genre != null -> client.songsByGenre(genre, PAGE, offset)
                    else -> client.searchSongs("", PAGE, offset)
                }.map { SongHit(it) }
            })
            else -> {
                val artist = set[ARTIST]
                val decade = set[DECADE]?.toInt()
                val list = set[LIST] ?: Subsonic.A_TO_Z
                listOf(
                    when {
                        text.isNotEmpty() -> paged { offset -> client.searchAlbums(text, PAGE, offset).map { AlbumHit(it) } }
                        artist != null -> once { client.artist(artist).albums.map { AlbumHit(it) } }
                        genre != null -> paged { offset -> client.genreAlbums(genre, PAGE, offset).map { AlbumHit(it) } }
                        decade != null -> paged { offset -> client.yearAlbums(decade, decade + 9, PAGE, offset).map { AlbumHit(it) } }
                        list == FAVOURITES -> once { client.starred().albums.map { AlbumHit(it) } }
                        else -> paged { offset -> client.albums(list, PAGE, offset).map { AlbumHit(it) } }
                    }
                )
            }
        }
    }

    override fun entries(items: List<MusicHit>): List<Entry> {
        val tracks = items.filterIsInstance<SongHit>().map { it.track }
        songs = songs + tracks
        return music.albums(items.filterIsInstance<AlbumHit>().map { it.album }) +
            music.artists(items.filterIsInstance<ArtistHit>().map { it.artist }) +
            if (tracks.isEmpty()) emptyList() else music.tracks(songs).takeLast(tracks.size)
    }

    private fun once(fetch: () -> List<MusicHit>) = Source { _ -> fetch() to false }

    private fun paged(fetch: (offset: Int) -> List<MusicHit>) = Source { page ->
        val found = fetch(page * PAGE)
        found to (found.size >= PAGE)
    }

    companion object {
        private const val TYPE = "type"
        private const val LIST = "list"
        private const val ARTIST = "artist"
        private const val GENRE = "genre"
        private const val DECADE = "decade"
        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private const val SONGS = "songs"
        private const val FAVOURITES = "favourites"
        private const val PAGE = 200
        private const val OLDEST_YEAR = 1900
        private val LISTS = listOf(
            Subsonic.A_TO_Z to R.string.list_a_to_z,
            Subsonic.NEWEST to R.string.row_added,
            Subsonic.RECENT to R.string.row_recent,
            Subsonic.FREQUENT to R.string.row_most_played,
            Subsonic.HIGHEST to R.string.row_top_rated,
            FAVOURITES to R.string.list_favourites,
            Subsonic.RANDOM to R.string.row_random
        )

        fun start(context: Context) {
            context.startActivity(Intent(context, MusicSearchActivity::class.java))
        }
    }
}
