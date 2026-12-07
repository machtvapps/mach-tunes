package io.github.machtvapps.machtunes.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.home.HomeChannels
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicSettings
import io.github.machtvapps.machtunes.music.queueWindow
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.podcast.Progress
import io.github.machtvapps.machtunes.podcast.Speeds
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.RadioSettings
import io.github.machtvapps.machtunes.store.Store
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.random.Random

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val background = Executors.newSingleThreadExecutor()
    private val uploads = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var openBook: Book? = null
    private var bookAt = 0L
    private var listeningSince = 0L
    private val count = PlayCount()
    private var counting = false
    private val tick = object : Runnable {
        override fun run() {
            savePosition()
            handler.postDelayed(this, SAVE_EVERY_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val audio = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val sources = ResolvingDataSource.Factory(DefaultDataSource.Factory(this)) { spec ->
            spec.withAdditionalHeaders(Books.streamHeaders(this, spec.uri.toString()))
        }
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(sources))
            .setAudioAttributes(audio, true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(SKIP_BACK_MS)
            .setSeekForwardIncrementMs(SKIP_FORWARD_MS)
            .build()
        player.addListener(object : Player.Listener {
            private var counted: String? = null

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val item = Playback.current(player) ?: return
                handler.removeCallbacks(tick)
                val station = item.station
                if (station == null) {
                    if (isPlaying) {
                        listeningSince = SystemClock.elapsedRealtime()
                        if (counting) beginPlay()
                        handler.postDelayed(tick, SAVE_EVERY_MS)
                    } else {
                        savePosition()
                        if (!player.playWhenReady) {
                            saveQueue()
                            if (item.episode != null) uploadPositions()
                        }
                    }
                } else if (isPlaying && station.uuid != counted) {
                    counted = station.uuid
                    background.execute {
                        Store.get(this@PlaybackService).markPlayed(station)
                        if (RadioSettings.sharePlays(this@PlaybackService)) {
                            try {
                                Radio.api.click(station.uuid)
                            } catch (e: IOException) {
                            }
                        }
                    }
                }
                if (isPlaying) HomeChannels.playbackChanged(this@PlaybackService, true)
                else background.execute { HomeChannels.playbackChanged(this@PlaybackService, false) }
            }

            override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                val before = Playback.item(old.mediaItem)
                val ended = reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION
                leaveBook(old, Playback.item(new.mediaItem)?.book)
                if (old.mediaItemIndex == new.mediaItemIndex) return
                val episode = before?.episode ?: return
                save(episode, old.positionMs, ended || Progress.finished(old.positionMs, episode.durationMs), 0)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && Sleep.timer !is SleepTimer.Minutes) Sleep.timer = null
                counted = null
                countHeard()
                val entered = Playback.item(mediaItem)
                val track = entered?.track
                level()
                counting = track != null
                if (track != null) {
                    count.enter(track.id, track.durationMs)
                    if (player.isPlaying) {
                        listeningSince = SystemClock.elapsedRealtime()
                        beginPlay()
                    }
                    if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) saveQueue()
                }
                val episode = entered?.episode
                if (entered?.book != null) openBook = entered.book
                val spoken = episode != null || entered?.book != null
                player.setPlaybackSpeed(
                    when {
                        episode != null -> Speeds.forShow(Podcasts.showSpeed(this@PlaybackService, episode.feed), Podcasts.speed(this@PlaybackService))
                        spoken -> Podcasts.speed(this@PlaybackService)
                        else -> 1f
                    }
                )
                player.skipSilenceEnabled = spoken && Podcasts.skipSilence(this@PlaybackService)
                if (episode != null && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    val stored = Store.get(this@PlaybackService).episode(episode.feed, episode.guid)
                    if (stored != null && stored.positionMs > 0 && !stored.finished) player.seekTo(stored.positionMs)
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) Sleep.timer = null
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED) return
                Sleep.timer = null
                val item = Playback.current(player) ?: return
                countHeard()
                item.book?.let {
                    saveBook(it, it.durationMs, true, true)
                    openBook = null
                }
                val episode = item.episode ?: return
                save(episode, player.currentPosition, true, 0)
                uploadPositions()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                val items = player.mediaItemCount
                if (!shuffleModeEnabled || items == 0) return
                val order = Shuffle.order(items, player.currentMediaItemIndex, Random)
                player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(order, Random.nextLong()))
            }
        })
        MusicSettings.prefs(this).registerOnSharedPreferenceChangeListener(levelling)
        Sleep.onChange = { applySleep() }
        Podcasts.prefs(this).registerOnSharedPreferenceChangeListener(silence)
        session = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> =
                    Futures.immediateFuture(mediaItems.map { item -> Playback.item(item)?.let { Playback.mediaItem(it) } ?: item }.toMutableList())
            })
            .build()
    }

    private fun leaveBook(old: Player.PositionInfo, next: Book?) {
        val book = openBook ?: return
        if (next != null && next.id == book.id && next.session == book.session) return
        val file = old.mediaItem?.mediaId?.takeIf { it.startsWith("book:" + book.id + "#") }?.substringAfterLast('#')?.toIntOrNull()
        if (file != null) bookAt = book.offsetOf(file) + old.positionMs
        saveBook(book, bookAt, false, true)
        openBook = null
    }

    private fun saveBook(book: Book, positionMs: Long, finished: Boolean, close: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val listened = if (listeningSince > 0) now - listeningSince else 0
        listeningSince = if (player.isPlaying) now else 0
        bookAt = positionMs
        val at = System.currentTimeMillis()
        background.execute {
            Store.get(this).saveBookProgress(book, positionMs, finished, at)
            val session = book.session ?: return@execute
            try {
                val shelf = Books.shelf(this)
                if (close) shelf.close(session, positionMs, listened, book.durationMs) else shelf.sync(session, positionMs, listened, book.durationMs)
            } catch (e: IOException) {
            }
        }
    }

    private fun savePosition() {
        val item = Playback.current(player) ?: return
        if (item.track != null) {
            countHeard()
            return
        }
        item.book?.let {
            openBook = it
            saveBook(it, it.offsetOf(item.file) + player.currentPosition, false, false)
            return
        }
        val episode = item.episode ?: return
        val position = player.currentPosition
        val known = player.duration
        val duration = if (known != C.TIME_UNSET && known > 0) known else episode.durationMs
        save(episode, position, Progress.finished(position, duration), duration)
    }

    private fun save(episode: Episode, positionMs: Long, finished: Boolean, durationMs: Long) {
        background.execute {
            Store.get(this).saveProgress(episode.feed, episode.guid, positionMs, finished, durationMs)
            Podcasts.recordPlay(this, episode, positionMs, finished, if (durationMs > 0) durationMs else episode.durationMs)
        }
    }

    private val sleeping = object : Runnable {
        override fun run() {
            val timer = Sleep.timer ?: return
            val item = Playback.current(player)
            val book = item?.book
            val position = if (book != null) book.offsetOf(item.file) + player.currentPosition else player.currentPosition
            when (check(timer, SystemClock.elapsedRealtime(), book?.id, position)) {
                SleepCheck.PAUSE -> {
                    player.pause()
                    Sleep.timer = null
                }
                SleepCheck.CANCEL -> Sleep.timer = null
                SleepCheck.WAIT -> handler.postDelayed(this, SLEEP_CHECK_MS)
            }
        }
    }

    private fun applySleep() {
        val timer = Sleep.timer
        handler.removeCallbacks(sleeping)
        player.pauseAtEndOfMediaItems = timer == SleepTimer.EndOfItem
        if (timer != null && timer != SleepTimer.EndOfItem) handler.postDelayed(sleeping, SLEEP_CHECK_MS)
    }

    private fun uploadPositions() {
        background.execute {
            uploads.execute {
                try {
                    Podcasts.sync(this)
                } catch (e: IOException) {
                }
            }
        }
    }

    private fun saveQueue() {
        val ids = (0 until player.mediaItemCount).mapNotNull { Playback.item(player.getMediaItemAt(it))?.track?.id }
        if (ids.isEmpty() || ids.size != player.mediaItemCount) return
        val window = queueWindow(ids, player.currentMediaItemIndex, QUEUE_SAVED)
        val current = window.ids.getOrNull(window.current)
        val position = player.currentPosition
        background.execute {
            try {
                Music.client(this).savePlayQueue(window.ids, current, position)
            } catch (e: IOException) {
            }
        }
    }

    private val silence = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != Podcasts.KEY_SKIP_SILENCE) return@OnSharedPreferenceChangeListener
        val item = Playback.current(player)
        player.skipSilenceEnabled = (item?.episode != null || item?.book != null) && Podcasts.skipSilence(this)
    }

    private val levelling = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == MusicSettings.LEVELLING) level()
    }

    private fun level() {
        val track = Playback.current(player)?.track
        player.volume = if (track == null) 1f else levelVolume(MusicSettings.levelling(this), track.trackGain, track.albumGain)
    }

    private fun beginPlay() {
        val now = System.currentTimeMillis()
        count.begin(now)?.let { scrobble(it, false, now) }
    }

    private fun countHeard() {
        if (!counting) return
        val now = SystemClock.elapsedRealtime()
        if (listeningSince > 0) count.heard(now - listeningSince)
        listeningSince = if (player.isPlaying) now else 0
        count.take()?.let { (id, at) -> scrobble(id, true, at) }
    }

    private fun scrobble(id: String, submission: Boolean, at: Long) {
        background.execute {
            try {
                Music.client(this).scrobble(id, submission, at)
            } catch (e: IOException) {
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        MusicSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(levelling)
        Sleep.onChange = null
        Podcasts.prefs(this).unregisterOnSharedPreferenceChangeListener(silence)
        handler.removeCallbacks(sleeping)
        handler.removeCallbacks(tick)
        countHeard()
        openBook?.let { saveBook(it, bookAt, false, true) }
        session?.run {
            player.release()
            release()
        }
        session = null
        background.shutdown()
        uploads.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val SAVE_EVERY_MS = 10_000L
        const val SLEEP_CHECK_MS = 1_000L
        const val QUEUE_SAVED = 200
        const val SKIP_BACK_MS = 10_000L
        const val SKIP_FORWARD_MS = 30_000L
    }
}
