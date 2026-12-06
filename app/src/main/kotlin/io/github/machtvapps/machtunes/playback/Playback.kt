package io.github.machtvapps.machtunes.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.music.Track
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.Progress
import io.github.machtvapps.machtunes.radio.Station
import kotlin.random.Random

enum class PlayMode { RADIO, PODCAST, AUDIOBOOK, MUSIC }

class Item private constructor(
    val id: String,
    val mode: PlayMode,
    val title: String,
    val art: String?,
    val station: Station?,
    val episode: Episode?,
    val track: Track?,
    val book: Book?,
    val file: Int
) {
    constructor(station: Station) : this(station.uuid, PlayMode.RADIO, station.name, station.favicon, station, null, null, null, 0)

    constructor(episode: Episode) : this(episode.id, PlayMode.PODCAST, episode.title, episode.art, null, episode, null, null, 0)

    constructor(track: Track) : this("track:" + track.id, PlayMode.MUSIC, track.title, track.art, null, null, track, null, 0)

    constructor(book: Book, file: Int) : this("book:" + book.id + "#" + file, PlayMode.AUDIOBOOK, book.title, book.art, null, null, null, book, file)

    val durationMs: Long get() = episode?.durationMs ?: track?.durationMs ?: book?.files?.get(file)?.durationMs ?: 0
}

object Shuffle {
    fun order(count: Int, current: Int, random: Random): IntArray =
        intArrayOf(current) + (0 until count).filter { it != current }.shuffled(random)
}

object Repeat {
    fun next(mode: Int): Int = when (mode) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }
}

object Playback {
    @Volatile
    var queue: List<Item> = emptyList()
        private set

    fun queueFor(station: Station, favourites: List<Station>): List<Station> =
        if (favourites.any { it.uuid == station.uuid }) favourites else listOf(station) + favourites

    fun episodeQueue(episodes: List<Episode>): List<Episode> = episodes.sortedBy { it.published }

    fun connect(context: Context, ready: (MediaController) -> Unit): ListenableFuture<MediaController> {
        val app = context.applicationContext
        val future = MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java))).buildAsync()
        val main = Handler(Looper.getMainLooper())
        future.addListener({ if (!future.isCancelled) ready(future.get()) }, { main.post(it) })
        return future
    }

    fun play(controller: MediaController, station: Station, favourites: List<Station>) {
        val list = queueFor(station, favourites).map { Item(it) }
        start(controller, list, list.indexOfFirst { it.id == station.uuid }, C.TIME_UNSET, Player.REPEAT_MODE_ALL, false)
    }

    fun play(controller: MediaController, episode: Episode, siblings: List<Episode>) {
        val list = episodeQueue(siblings).map { Item(it) }
        val index = list.indexOfFirst { it.id == episode.id }
        if (index < 0) return
        start(controller, list, index, Progress.resumeAt(episode.positionMs, episode.finished), Player.REPEAT_MODE_OFF, false)
    }

    fun play(controller: MediaController, tracks: List<Track>, index: Int, shuffle: Boolean) {
        start(controller, tracks.map { Item(it) }, index, 0, Player.REPEAT_MODE_OFF, shuffle)
    }

    fun restore(controller: MediaController, tracks: List<Track>, index: Int, positionMs: Long) {
        val list = tracks.map { Item(it) }
        queue = list
        controller.shuffleModeEnabled = false
        controller.setMediaItems(list.map { mediaItem(it) }, index, positionMs)
        controller.repeatMode = Player.REPEAT_MODE_OFF
        controller.prepare()
    }

    fun play(controller: MediaController, book: Book, positionMs: Long) {
        if (book.files.isEmpty()) return
        val (file, offset) = book.locate(positionMs)
        start(controller, book.files.indices.map { Item(book, it) }, file, offset, Player.REPEAT_MODE_OFF, false)
    }

    private fun start(controller: MediaController, list: List<Item>, index: Int, positionMs: Long, repeat: Int, shuffle: Boolean) {
        queue = list
        controller.shuffleModeEnabled = false
        controller.setMediaItems(list.map { mediaItem(it) }, index, positionMs)
        controller.repeatMode = repeat
        controller.shuffleModeEnabled = shuffle
        controller.prepare()
        controller.play()
    }

    fun current(player: Player): Item? = item(player.currentMediaItem)

    fun item(mediaItem: MediaItem?): Item? {
        val id = mediaItem?.mediaId ?: return null
        return queue.firstOrNull { it.id == id }
    }

    fun mediaItem(item: Item): MediaItem {
        val metadata = MediaMetadata.Builder().setArtworkUri(item.art?.let { Uri.parse(it) })
        val builder = MediaItem.Builder().setMediaId(item.id)
        val station = item.station
        val episode = item.episode
        val track = item.track
        val book = item.book
        if (book != null) {
            metadata.setTitle(book.title).setArtist(book.author)
            builder.setUri(book.files[item.file].audio)
        } else if (station != null) {
            metadata.setStation(station.name)
            builder.setUri(station.url).setMimeType(if (station.hls) MimeTypes.APPLICATION_M3U8 else null)
        } else if (episode != null) {
            metadata.setTitle(episode.title).setArtist(episode.showTitle)
            builder.setUri(episode.audio)
        } else if (track != null) {
            metadata.setTitle(track.title).setArtist(track.artist).setAlbumTitle(track.album)
            builder.setUri(track.audio)
        }
        return builder.setMediaMetadata(metadata.build()).build()
    }
}
