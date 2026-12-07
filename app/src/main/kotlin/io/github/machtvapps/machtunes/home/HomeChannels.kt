package io.github.machtvapps.machtunes.home

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.media.tv.TvContract
import android.os.Build
import androidx.annotation.RequiresApi
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.music.Album
import io.github.machtvapps.machtunes.music.Artist
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.Playlist
import io.github.machtvapps.machtunes.music.SavedQueue
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Station
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.TabSetting
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class HomeChannel(val key: String, val tab: String?, val title: Int) {
    CONTINUE("continue_listening", null, R.string.channel_continue),
    STATIONS("favourite_stations", TabSetting.RADIO, R.string.channel_stations),
    PODCASTS("podcasts", TabSetting.PODCASTS, R.string.channel_podcasts),
    AUDIOBOOKS("audiobooks", TabSetting.BOOKS, R.string.channel_audiobooks),
    ALBUMS("starred_albums", TabSetting.MUSIC, R.string.channel_albums),
    PLAYLISTS("playlists", TabSetting.MUSIC, R.string.channel_playlists),
    ARTISTS("favourite_artists", TabSetting.MUSIC, R.string.channel_artists)
}

enum class Card { CLIP, TRACK, STATION, ALBUM, PLAYLIST, ARTIST }

data class ChannelProgram(
    val link: String,
    val card: Card,
    val title: String,
    val poster: String,
    val position: Long = 0,
    val duration: Long = 0
)

class ChannelSources(
    val episodes: List<Pair<Episode, Long>> = emptyList(),
    val books: List<Book> = emptyList(),
    val station: Pair<Station, Long>? = null,
    val queue: SavedQueue? = null,
    val favourites: List<Station> = emptyList(),
    val shows: List<Show> = emptyList(),
    val savedBooks: List<Book> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val artists: List<Artist> = emptyList()
)

class Posters(private val authority: String, private val musicServer: String?) {
    fun of(art: String?, title: String): String {
        val fromServer = art != null && musicServer != null && art.startsWith("$musicServer/")
        val cover = if (fromServer) Subsonic.coverId(art!!) else null
        return when {
            cover != null -> "content://$authority/cover/" + Http.encode(cover)
            art == null || fromServer -> "content://$authority/initials?title=" + Http.encode(title)
            else -> art
        }
    }
}

object CardLink {
    const val SHOW = "show"
    const val BOOK = "book"
    const val STATION = "station"
    const val QUEUE = "queue"
    const val ALBUM = "album"
    const val PLAYLIST = "playlist"
    const val ARTIST = "artist"
    const val EXTRA = "card"
    const val EXTRA_TITLE = "card_title"

    fun of(kind: String, id: String): String = "$kind:$id"

    fun parse(link: String?): Pair<String, String>? {
        val kind = link?.substringBefore(':', "")?.ifEmpty { null } ?: return null
        return kind to link.substringAfter(':')
    }
}

fun channelPrograms(channel: HomeChannel, sources: ChannelSources, hidden: Set<String>, posters: Posters): List<ChannelProgram> {
    if (channel.tab in hidden) return emptyList()
    fun shown(tab: String) = tab !in hidden
    return when (channel) {
        HomeChannel.CONTINUE -> {
            val timed = ArrayList<Pair<ChannelProgram, Long>>()
            if (shown(TabSetting.PODCASTS)) sources.episodes.forEach { (episode, at) ->
                timed.add(ChannelProgram(CardLink.of(CardLink.SHOW, episode.feed), Card.CLIP, episode.title, posters.of(episode.art, episode.title), episode.positionMs, episode.durationMs) to at)
            }
            if (shown(TabSetting.BOOKS)) sources.books.forEach { book ->
                timed.add(ChannelProgram(CardLink.of(CardLink.BOOK, book.id), Card.CLIP, book.title, posters.of(book.art ?: book.thumb, book.title), book.positionMs, book.durationMs) to book.playedAt)
            }
            if (shown(TabSetting.RADIO)) sources.station?.let { (station, at) -> timed.add(stationProgram(station, posters) to at) }
            if (shown(TabSetting.MUSIC)) sources.queue?.let { queue ->
                queue.tracks.getOrNull(queue.current)?.let { track ->
                    timed.add(ChannelProgram(CardLink.of(CardLink.QUEUE, track.id), Card.TRACK, track.title, posters.of(track.art, track.title), queue.positionMs, track.durationMs) to queue.changedAt)
                }
            }
            timed.sortedByDescending { it.second }.map { it.first }.distinctBy { it.link }
        }
        HomeChannel.STATIONS -> sources.favourites.map { stationProgram(it, posters) }
        HomeChannel.PODCASTS -> sources.shows.map { ChannelProgram(CardLink.of(CardLink.SHOW, it.feed), Card.CLIP, it.title, posters.of(it.art, it.title)) }
        HomeChannel.AUDIOBOOKS -> sources.savedBooks.map { ChannelProgram(CardLink.of(CardLink.BOOK, it.id), Card.CLIP, it.title, posters.of(it.art ?: it.thumb, it.title)) }
        HomeChannel.ALBUMS -> sources.albums.sortedByDescending { it.starredAt }.map {
            ChannelProgram(CardLink.of(CardLink.ALBUM, it.id), Card.ALBUM, it.name, posters.of(it.art, it.name))
        }
        HomeChannel.PLAYLISTS -> sources.playlists.map { ChannelProgram(CardLink.of(CardLink.PLAYLIST, it.id), Card.PLAYLIST, it.name, posters.of(it.art, it.name)) }
        HomeChannel.ARTISTS -> sources.artists.sortedByDescending { it.starredAt }.map {
            ChannelProgram(CardLink.of(CardLink.ARTIST, it.id), Card.ARTIST, it.name, posters.of(it.art, it.name))
        }
    }
}

fun progressOnly(before: List<ChannelProgram>?, after: List<ChannelProgram>): Boolean =
    before != null && before.map { it.copy(position = 0, duration = 0) } == after.map { it.copy(position = 0, duration = 0) }

private fun stationProgram(station: Station, posters: Posters) =
    ChannelProgram(CardLink.of(CardLink.STATION, station.uuid), Card.STATION, station.name, posters.of(station.favicon, station.name))

object HomeChannels {
    private const val PREFS = "machtunes_home_channels"
    private const val KEY_ON = "on"
    private const val CONTINUE = 20
    private val work = Executors.newSingleThreadExecutor()
    private val queued = AtomicBoolean(false)
    private val musicDue = AtomicBoolean(false)
    private var music = ChannelSources()
    private val written = HashMap<HomeChannel, List<ChannelProgram>>()

    @Volatile
    private var playing = false

    fun authority(context: Context): String = context.packageName + ".homeart"

    fun enabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, true)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        musicChanged(context)
    }

    fun start(context: Context) {
        val app = context.applicationContext
        Store.get(app).onChange = { localChanged(app) }
        musicChanged(app)
    }

    fun localChanged(context: Context) = publish(context.applicationContext, false)

    fun musicChanged(context: Context) = publish(context.applicationContext, true)

    fun playbackChanged(context: Context, isPlaying: Boolean) {
        playing = isPlaying
        if (!isPlaying) localChanged(context)
    }

    private fun publish(app: Context, fetchMusic: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (fetchMusic) musicDue.set(true)
        if (queued.getAndSet(true)) return
        work.execute {
            queued.set(false)
            val writer = ChannelWriter(app)
            if (!writer.available()) return@execute
            if (!enabled(app)) {
                writer.clear()
                written.clear()
                return@execute
            }
            if (musicDue.getAndSet(false)) music = fetchMusic(app)
            val sources = sources(app)
            val server = Music.server(app)?.let { Subsonic.address(it.address) }
            val posters = Posters(authority(app), server)
            HomeChannel.entries.forEach { channel ->
                val programs = channelPrograms(channel, sources, Look.hidden, posters)
                val before = written[channel]
                if (before == programs || playing && progressOnly(before, programs)) return@forEach
                if (writer.write(channel, programs)) written[channel] = programs
            }
        }
    }

    internal fun sources(app: Context): ChannelSources {
        val store = Store.get(app)
        return ChannelSources(
            episodes = store.episodeTimes(CONTINUE),
            books = store.booksInProgress(CONTINUE),
            station = store.stationTimes("played_at", 1).firstOrNull(),
            queue = music.queue,
            favourites = store.favourites(),
            shows = store.subscriptions(),
            savedBooks = store.savedBooks(),
            albums = music.albums,
            playlists = music.playlists,
            artists = music.artists
        )
    }

    private fun fetchMusic(app: Context): ChannelSources {
        if (Music.server(app) == null || TabSetting.MUSIC in Look.hidden) return ChannelSources()
        return try {
            val client = Music.client(app)
            val starred = client.starred()
            ChannelSources(queue = client.playQueue(), albums = starred.albums, playlists = client.playlists(), artists = starred.artists)
        } catch (e: IOException) {
            music
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private class ChannelWriter(private val context: Context) {
    private val resolver = context.contentResolver

    fun available(): Boolean = resolver.acquireContentProviderClient(TvContract.Channels.CONTENT_URI)?.let { it.close(); true } ?: false

    fun write(channel: HomeChannel, programs: List<ChannelProgram>): Boolean {
        val channelId = channelId(channel) ?: return false
        resolver.delete(TvContract.buildPreviewProgramsUriForChannel(channelId), null, null)
        resolver.bulkInsert(
            TvContract.PreviewPrograms.CONTENT_URI,
            programs.mapIndexed { index, program -> programValues(channelId, program, programs.size - index) }.toTypedArray()
        )
        return true
    }

    fun clear() {
        ours().values.forEach { resolver.delete(TvContract.buildChannelUri(it), null, null) }
    }

    private fun ours(): Map<String, Long> {
        val found = HashMap<String, Long>()
        val columns = arrayOf(TvContract.Channels._ID, TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID)
        resolver.query(TvContract.Channels.CONTENT_URI, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) cursor.getString(1)?.let { found[it] = cursor.getLong(0) }
        }
        return found
    }

    private fun channelId(channel: HomeChannel): Long? {
        ours()[channel.key]?.let { return it }
        val values = ContentValues().apply {
            put(TvContract.Channels.COLUMN_TYPE, TvContract.Channels.TYPE_PREVIEW)
            put(TvContract.Channels.COLUMN_DISPLAY_NAME, context.getString(channel.title))
            put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID, channel.key)
            put(TvContract.Channels.COLUMN_APP_LINK_INTENT_URI, Intent(context, MainActivity::class.java).toUri(Intent.URI_INTENT_SCHEME))
        }
        val id = ContentUris.parseId(resolver.insert(TvContract.Channels.CONTENT_URI, values) ?: return null)
        resolver.openOutputStream(TvContract.buildChannelLogoUri(id))?.use {
            BitmapFactory.decodeResource(context.resources, R.mipmap.icon).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        TvContract.requestChannelBrowsable(context, id)
        return id
    }

    private fun programValues(channelId: Long, program: ChannelProgram, weight: Int) = ContentValues().apply {
        val link = Intent(context, MainActivity::class.java).putExtra(CardLink.EXTRA, program.link).putExtra(CardLink.EXTRA_TITLE, program.title)
        put(TvContract.PreviewPrograms.COLUMN_CHANNEL_ID, channelId)
        put(TvContract.PreviewPrograms.COLUMN_TYPE, type(program.card))
        put(TvContract.PreviewPrograms.COLUMN_TITLE, program.title)
        put(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI, program.poster)
        put(TvContract.PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, TvContract.PreviewPrograms.ASPECT_RATIO_1_1)
        put(TvContract.PreviewPrograms.COLUMN_INTENT_URI, link.toUri(Intent.URI_INTENT_SCHEME))
        put(TvContract.PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID, program.link)
        put(TvContract.PreviewPrograms.COLUMN_WEIGHT, weight)
        if (program.duration > 0) {
            put(TvContract.PreviewPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, program.position)
            put(TvContract.PreviewPrograms.COLUMN_DURATION_MILLIS, program.duration)
        }
    }

    private fun type(card: Card): Int = when (card) {
        Card.CLIP -> TvContract.PreviewPrograms.TYPE_CLIP
        Card.TRACK -> TvContract.PreviewPrograms.TYPE_TRACK
        Card.STATION -> TvContract.PreviewPrograms.TYPE_STATION
        Card.ALBUM -> TvContract.PreviewPrograms.TYPE_ALBUM
        Card.PLAYLIST -> TvContract.PreviewPrograms.TYPE_PLAYLIST
        Card.ARTIST -> TvContract.PreviewPrograms.TYPE_ARTIST
    }
}
