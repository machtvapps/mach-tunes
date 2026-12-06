package io.github.machtvapps.machtunes.nowplaying

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.recyclerview.widget.RecyclerView
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.books.Chapter
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.Lyrics
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.music.MusicCards
import io.github.machtvapps.machtunes.music.Track
import io.github.machtvapps.machtunes.music.currentLine
import io.github.machtvapps.machtunes.playback.Item
import io.github.machtvapps.machtunes.playback.PlayMode
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.playback.Repeat
import io.github.machtvapps.machtunes.playback.SleepTimer
import io.github.machtvapps.machtunes.playback.Sleep
import io.github.machtvapps.machtunes.podcast.EpisodeCards
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.PodcastChapters
import io.github.machtvapps.machtunes.podcast.Speeds
import io.github.machtvapps.machtunes.podcast.Transcripts
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CornerButton
import io.github.machtvapps.machtunes.ui.DetailView
import io.github.machtvapps.machtunes.ui.Icon
import io.github.machtvapps.machtunes.ui.Icons
import io.github.machtvapps.machtunes.ui.LineRow
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.Pill
import io.github.machtvapps.machtunes.ui.ProgressLine
import io.github.machtvapps.machtunes.ui.TimeText
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NowPlayingActivity : MachActivity() {
    private class Line(
        val key: String,
        val name: String,
        val detail: String,
        val progress: Float,
        val faded: Boolean,
        val playing: Boolean,
        val menu: ((View) -> Unit)? = null,
        val click: () -> Unit
    ) {
        val signature: String get() = "$key|$name|$detail|${(progress * 100).toInt()}|$faded|$playing"
    }

    private lateinit var detail: DetailView
    private lateinit var timeline: LinearLayout
    private lateinit var progress: ProgressLine
    private lateinit var elapsed: TextView
    private lateinit var remaining: TextView
    private lateinit var previous: CornerButton
    private lateinit var play: CornerButton
    private lateinit var next: CornerButton
    private lateinit var favourite: CornerButton
    private lateinit var add: CornerButton
    private lateinit var lyricsButton: CornerButton
    private var lyrics: Lyrics? = null
    private var lyricsFor: String? = null
    private var swap = Swap.NONE
    private var lyricsLoading = false
    private lateinit var notesButton: CornerButton
    private var notes: String? = null
    private var notesFor: String? = null
    private lateinit var chaptersButton: CornerButton
    private var episodeChapters: List<Chapter> = emptyList()
    private var chaptersFor: String? = null
    private val starred = HashMap<String, Boolean>()
    private lateinit var shuffle: CornerButton
    private lateinit var repeat: CornerButton
    private lateinit var speed: Pill
    private lateinit var sleep: CornerButton
    private val adapter = Adapter()
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            showTime()
            showSleep()
            if (swap == Swap.LYRICS && lyrics?.synced == true) player?.let { player -> Playback.current(player)?.let { showLines(player, it) } }
            if (!faded && quiet.fade(SystemClock.uptimeMillis(), panel != null)) fade(true)
            handler.postDelayed(this, 500)
        }
    }
    private val quiet = Quiet()
    private var faded = false
    private var swallowUp = -1
    private var focusedFor: PlayMode? = null
    private var shownChapter = -1
    private var shownEpisodeChapter = -1
    private var shownCurrent: String? = null
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        detail = DetailView(this, DetailView.LARGE_COVER)
        detail.steady = true
        detail.list.adapter = adapter
        root.addView(detail, FrameLayout.LayoutParams(-1, -1))

        timeline = LinearLayout(this)
        timeline.orientation = LinearLayout.VERTICAL
        timeline.clipChildren = false
        detail.extras.addView(timeline, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        progress = ProgressLine(this)
        progress.setOnClickListener { player?.let { toggle(it) } }
        timeline.addView(progress, LinearLayout.LayoutParams(-1, dp(18)))
        val times = FrameLayout(this)
        timeline.addView(times, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        elapsed = TextView(this)
        elapsed.style(Look.medium(this), 12f, Look.secondary)
        Look.shadow(elapsed)
        times.addView(elapsed, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.START).apply { leftMargin = dp(7) })
        remaining = TextView(this)
        remaining.style(Look.medium(this), 12f, Look.secondary)
        Look.shadow(remaining)
        times.addView(remaining, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.END).apply { rightMargin = dp(7) })

        previous = button(Icons.previous) { player?.let { step(it, false) } }
        play = button(Icons.play) { player?.let { toggle(it) } }
        next = button(Icons.next) { player?.let { step(it, true) } }
        favourite = button(Icons.heart) {
            val item = current()
            val station = item?.station
            val track = item?.track
            if (station != null) {
                val store = Store.get(this)
                store.setFavourite(station, !store.isFavourite(station.uuid))
                refresh()
            } else if (track != null) {
                val wanted = !(starred[track.id] ?: track.starred)
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { Music.client(this@NowPlayingActivity).setStarred(track, wanted) }
                        starred[track.id] = wanted
                        refresh()
                    } catch (e: IOException) {
                    }
                }
            }
        }
        lyricsButton = button(Icons.lyrics) {
            swap = toggle(swap, Swap.LYRICS)
            refresh()
        }
        lyricsButton.contentDescription = getString(R.string.now_lyrics)
        notesButton = button(Icons.notes) {
            swap = toggle(swap, Swap.NOTES)
            refresh()
        }
        notesButton.contentDescription = getString(R.string.now_notes)
        chaptersButton = button(Icons.chapters) {
            swap = toggle(swap, Swap.CHAPTERS)
            refresh()
        }
        chaptersButton.contentDescription = getString(R.string.now_chapters)
        add = button(Icons.plus) {
            current()?.track?.let { showPanel(MusicCards.playlistPage(this, it), under = currentFocus) }
        }
        shuffle = button(Icons.shuffle) { player?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }
        repeat = button(Icons.repeat) { player?.let { it.repeatMode = Repeat.next(it.repeatMode) } }
        sleep = button(Icons.sleep) { pickSleep() }
        sleep.contentDescription = getString(R.string.sleep_title)
        speed = Pill(this, "")
        speed.lit = false
        speed.setOnClickListener { pickSpeed() }
        detail.buttons.addView(speed)
        play.requestFocus()
    }

    private fun button(icon: Icon, action: () -> Unit): CornerButton {
        val view = CornerButton(this, icon, radiusDp = 17f, iconDp = 20f)
        view.setOnClickListener { action() }
        detail.buttons.addView(view, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(3) })
        return view
    }

    private fun toggle(player: MediaController) {
        if (player.isPlaying) player.pause() else resume(player)
    }

    private fun resume(player: MediaController) {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition()
        player.play()
    }

    private fun step(player: MediaController, forward: Boolean) {
        val item = Playback.current(player) ?: return
        val book = item.book
        val marks = chaptersOf(item)
        if (book == null && marks.isNotEmpty()) {
            val at = player.currentPosition.coerceAtLeast(0)
            val chapter = PodcastChapters.at(marks, at)
            val target = when {
                forward -> chapter + 1
                at - marks[chapter].startMs > RESTART_AFTER_MS -> chapter
                else -> chapter - 1
            }
            when {
                target in marks.indices -> player.seekTo(marks[target].startMs)
                forward -> player.seekToNextMediaItem()
                else -> player.seekToPreviousMediaItem()
            }
        } else if (book == null) {
            if (forward) player.seekToNextMediaItem() else player.seekToPreviousMediaItem()
        } else if (book.chapters.isNotEmpty()) {
            val at = bookPosition(player, item, book)
            val chapter = book.chapterAt(at)
            val target = when {
                forward -> chapter + 1
                at - book.chapters[chapter].startMs > RESTART_AFTER_MS -> chapter
                else -> chapter - 1
            }
            if (target !in book.chapters.indices) return
            seekBook(player, book, book.chapters[target].startMs)
        }
        resume(player)
    }

    private fun chaptersOf(item: Item): List<Chapter> = if (item.episode != null && item.episode.id == chaptersFor) episodeChapters else emptyList()

    private fun bookPosition(player: MediaController, item: Item, book: Book): Long = book.offsetOf(item.file) + player.currentPosition.coerceAtLeast(0)

    private fun seekBook(player: MediaController, book: Book, positionMs: Long) {
        val (file, offset) = book.locate(positionMs)
        player.seekTo(file, offset)
    }

    private fun showSleep() {
        sleep.icon = if (Sleep.timer == null) Icons.sleep else Icons.sleepFill
    }

    private fun pickSleep() {
        val player = player ?: return
        val item = Playback.current(player) ?: return
        val book = item.book
        val end = when {
            item.mode == PlayMode.PODCAST -> getString(R.string.sleep_end_episode) to SleepTimer.EndOfItem
            item.mode == PlayMode.MUSIC -> getString(R.string.sleep_end_track) to SleepTimer.EndOfItem
            book != null && book.chapters.isNotEmpty() -> {
                val chapter = book.chapterAt(bookPosition(player, item, book))
                getString(R.string.sleep_end_chapter) to SleepTimer.EndOfChapter(book.id, book.chapters.getOrNull(chapter + 1)?.startMs ?: book.durationMs)
            }
            else -> null
        }
        val now = Sleep.timer
        val choices = listOf<Pair<String, SleepTimer?>>(getString(R.string.sleep_cancel) to null) +
            SLEEP_MINUTES.map { minutes -> getString(R.string.sleep_minutes, minutes) to SleepTimer.Minutes(SystemClock.elapsedRealtime() + minutes * 60_000L) } +
            listOfNotNull(end)
        showPanel(
            PanelPage(getString(R.string.sleep_title), choices.map { (label, timer) ->
                PanelItem(label, checked = { timer !is SleepTimer.Minutes && timer?.javaClass == now?.javaClass }) {
                    Sleep.timer = timer
                    closePanelThen { showSleep() }
                }
            }),
            under = sleep
        )
    }

    private fun pickSpeed() {
        val player = player ?: return
        val now = player.playbackParameters.speed
        val episode = current()?.episode
        showPanel(
            PanelPage(getString(R.string.now_speed), Speeds.all.map { option ->
                PanelItem(Speeds.label(option), checked = { option == now }) {
                    if (episode != null) Podcasts.setShowSpeed(this, episode.feed, option) else Podcasts.setSpeed(this, option)
                    player.setPlaybackSpeed(option)
                    closePanelThen { refresh() }
                }
            } + PanelItem(getString(R.string.now_skip_silence), toggle = { Podcasts.skipSilence(this) }, divider = true) { panel ->
                Podcasts.setSkipSilence(this, !Podcasts.skipSilence(this))
                panel.refresh()
            }),
            under = speed
        )
    }

    private fun current(): Item? = player?.let { Playback.current(it) }

    override fun onPlayerReady(player: MediaController) {
        quiet.touch(SystemClock.uptimeMillis())
        player.addListener(listener)
        refresh()
        handler.post(tick)
    }

    override fun onPlayerGone() {
        player?.removeListener(listener)
        handler.removeCallbacks(tick)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun focusFallback() {
        play.requestFocus()
    }

    private fun refresh() {
        val player = player ?: return
        val item = Playback.current(player)
        if (item == null) {
            finish()
            return
        }
        val mode = item.mode
        val spoken = mode == PlayMode.PODCAST || mode == PlayMode.AUDIOBOOK
        val music = mode == PlayMode.MUSIC
        val book = item.book
        val track = item.track
        val chapter = if (book != null && book.chapters.isNotEmpty()) book.chapterAt(bookPosition(player, item, book)) else -1
        shownChapter = chapter
        val streamTitle = player.mediaMetadata.title?.toString()?.trim().orEmpty()
        val status = when {
            player.playerError != null -> getString(
                when (mode) {
                    PlayMode.PODCAST -> R.string.now_episode_failed
                    PlayMode.MUSIC -> R.string.now_track_failed
                    PlayMode.AUDIOBOOK -> R.string.now_book_failed
                    PlayMode.RADIO -> R.string.now_failed
                }
            )
            player.playbackState == Player.STATE_BUFFERING -> getString(R.string.now_connecting)
            else -> null
        }
        when {
            book != null -> detail.head(if (chapter >= 0) book.chapters[chapter].title else book.title, status ?: book.title, book.author, item.art)
            track != null -> detail.head(item.title, status ?: track.artist, track.album, item.art)
            item.episode != null -> detail.head(item.title, status ?: item.episode.showTitle, null, item.art)
            else -> detail.head(item.title, status ?: streamTitle.takeIf { it != item.title }, null, item.art)
        }
        detail.bar.bind(item, book?.title ?: track?.album ?: item.episode?.showTitle)
        play.icon = if (player.isPlaying) Icons.pause else Icons.play
        timeline.visibility = if (mode == PlayMode.RADIO) View.GONE else View.VISIBLE
        speed.visibility = if (spoken) View.VISIBLE else View.GONE
        favourite.visibility = if (mode == PlayMode.RADIO || music) View.VISIBLE else View.GONE
        for (button in listOf(add, shuffle, repeat)) button.visibility = if (music) View.VISIBLE else View.GONE
        loadLyrics(item)
        if (!lyricsLoading) show(lyricsButton, (music || item.episode != null) && lyrics != null)
        lyricsButton.contentDescription = getString(if (item.episode != null) R.string.now_transcript else R.string.now_lyrics)
        lyricsButton.active = swap == Swap.LYRICS
        loadNotes(item.episode)
        show(notesButton, item.episode != null && notes != null)
        notesButton.active = swap == Swap.NOTES
        loadChapters(item.episode)
        val marks = chaptersOf(item)
        show(chaptersButton, marks.isNotEmpty())
        chaptersButton.active = swap == Swap.CHAPTERS
        if (spoken) speed.text = Speeds.label(player.playbackParameters.speed)
        if (music) {
            shuffle.active = player.shuffleModeEnabled
            repeat.active = player.repeatMode != Player.REPEAT_MODE_OFF
            repeat.icon = if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.repeatOne else Icons.repeat
        }
        val steps = when {
            book != null -> (chapter >= 0) to (chapter >= 0 && chapter < book.chapters.lastIndex)
            marks.isNotEmpty() -> PodcastChapters.at(marks, player.currentPosition).let { (it > 0 || player.hasPreviousMediaItem()) to (it < marks.lastIndex || player.hasNextMediaItem()) }
            mode == PlayMode.RADIO -> (player.mediaItemCount > 1).let { it to it }
            else -> player.hasPreviousMediaItem() to player.hasNextMediaItem()
        }
        show(previous, steps.first)
        show(next, steps.second)
        val station = item.station
        if (station != null) favourite.icon = if (Store.get(this).isFavourite(station.uuid)) Icons.heartFill else Icons.heart
        if (track != null) favourite.icon = if (starred[track.id] ?: track.starred) Icons.heartFill else Icons.heart
        showTime()
        showLines(player, item)
        if (focusedFor != mode) {
            focusedFor = mode
            if (spoken) progress.requestFocus() else play.requestFocus()
        }
        if (player.isPlaying) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun fade(out: Boolean) {
        faded = out
        for (part in detail.quietParts) part.animate().alpha(if (out) 0f else 1f).setDuration(if (out) FADE_OUT_MS else FADE_IN_MS)
    }

    private fun show(button: View, shown: Boolean) {
        if (!shown && button.isFocused) play.requestFocus()
        button.visibility = if (shown) View.VISIBLE else View.GONE
    }

    private fun loadLyrics(item: Item) {
        val track = item.track
        val episode = item.episode
        val transcript = episode?.transcriptUrl
        val type = episode?.transcriptType
        val id = item.id.takeIf { track != null || transcript != null }
        if (id == lyricsFor) return
        lyricsFor = id
        lyrics = null
        lyricsLoading = id != null
        if (id == null) return
        scope.launch {
            val found = try {
                withContext(Dispatchers.IO) {
                    if (track != null) Music.client(this@NowPlayingActivity).lyrics(track)
                    else Transcripts.parse(type.orEmpty(), Http.text(transcript.orEmpty()))
                }
            } catch (e: IOException) {
                null
            }
            if (lyricsFor != id) return@launch
            lyrics = found
            lyricsLoading = false
            refresh()
        }
    }

    private fun loadChapters(episode: Episode?) {
        val id = episode?.id
        if (id == chaptersFor) return
        chaptersFor = id
        episodeChapters = emptyList()
        val url = episode?.chaptersUrl ?: return
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                try {
                    PodcastChapters.parse(Http.text(url))
                } catch (e: IOException) {
                    emptyList()
                }
            }
            if (chaptersFor != id) return@launch
            episodeChapters = found
            refresh()
        }
    }

    private fun loadNotes(episode: Episode?) {
        val id = episode?.id
        if (id == notesFor) return
        notesFor = id
        notes = null
        if (episode == null) return
        scope.launch {
            val found = withContext(Dispatchers.IO) { Store.get(this@NowPlayingActivity).notes(episode.feed, episode.guid) }
            if (notesFor != id) return@launch
            notes = found
            refresh()
        }
    }

    private fun lyricLines(found: Lyrics, positionMs: Long): List<Line> {
        val now = currentLine(found, positionMs)
        return found.lines.mapIndexed { index, line ->
            Line("lyric:$index", line.text, "", 0f, found.synced && index > now, index == now) {
                val start = line.startMs
                if (start != null) player?.seekTo(start)
            }
        }
    }

    private fun showLines(player: MediaController, item: Item) {
        val text = notes.takeIf { swap == Swap.NOTES && item.episode != null }
            ?: lyrics?.takeIf { swap == Swap.LYRICS && !it.synced }?.lines?.firstOrNull()?.text
        detail.showText(text)
        if (text != null) {
            detail.say(null)
            return
        }
        val shown = lyrics
        val lines = when {
            swap == Swap.LYRICS && shown != null -> lyricLines(shown, player.currentPosition)
            swap == Swap.LYRICS && lyricsLoading -> emptyList()
            else -> lines(player, item)
        }
        detail.say(
            when {
                lines.isNotEmpty() || swap == Swap.LYRICS && lyricsLoading -> null
                item.mode == PlayMode.RADIO -> getString(R.string.now_no_favourites)
                item.mode == PlayMode.AUDIOBOOK -> getString(R.string.now_no_chapters)
                else -> getString(R.string.queue_empty)
            }
        )
        adapter.set(lines)
        val now = lines.indexOfFirst { it.playing }
        val key = lines.getOrNull(now)?.key
        if (key != shownCurrent) {
            shownCurrent = key
            if (now >= 0 && !detail.list.hasFocus()) detail.list.scrollToPosition(now)
        }
    }

    private fun lines(player: MediaController, item: Item): List<Line> {
        val store = Store.get(this)
        val book = item.book
        val episode = item.episode
        return when {
            book != null -> {
                val chapter = shownChapter
                book.chapters.mapIndexed { index, entry ->
                    Line("chapter:$index", entry.title, TimeText.clock(book.chapterLength(index)), 0f, false, index == chapter) {
                        seekBook(player, book, entry.startMs)
                        resume(player)
                    }
                }
            }
            episode != null && swap == Swap.CHAPTERS && chaptersOf(item).isNotEmpty() -> {
                val marks = chaptersOf(item)
                val now = PodcastChapters.at(marks, player.currentPosition)
                marks.mapIndexed { index, entry ->
                    Line("chapter:$index", entry.title, TimeText.clock(entry.startMs), 0f, false, index == now) {
                        player.seekTo(entry.startMs)
                        resume(player)
                    }
                }
            }
            episode != null -> store.episodes(episode.feed).map { other ->
                Line(other.id, other.title, EpisodeCards.describe(this, other), other.fraction, other.finished, other.id == item.id) {
                    if (other.id != item.id) EpisodeCards.play(this, other)
                }
            }
            item.track != null -> {
                val known = Playback.queue.associateBy { it.id }
                val now = player.currentMediaItemIndex
                order(player).mapNotNull { index ->
                    val id = player.getMediaItemAt(index).mediaId
                    val track = known[id]?.track ?: return@mapNotNull null
                    val length = if (track.durationMs > 0) TimeText.clock(track.durationMs) else null
                    val remove: ((View) -> Unit)? = if (index == now) null else { row -> offerRemove(player, index, id, track.title, row) }
                    Line(id, track.title, listOfNotNull(track.artist, length).joinToString(" · "), 0f, false, index == now, remove) {
                        if (holds(player, index, id) && index != player.currentMediaItemIndex) {
                            player.seekTo(index, 0)
                            resume(player)
                        }
                    }
                }
            }
            else -> {
                val favourites = store.favourites()
                favourites.map { station ->
                    Line(station.uuid, station.name, "", 0f, false, station.uuid == item.id) {
                        if (station.uuid != item.id) Playback.play(player, station, favourites)
                    }
                }
            }
        }
    }

    private fun order(player: MediaController): List<Int> {
        val timeline = player.currentTimeline
        val found = ArrayList<Int>()
        if (timeline.isEmpty) return found
        var index = timeline.getFirstWindowIndex(player.shuffleModeEnabled)
        while (index != C.INDEX_UNSET && found.size < timeline.windowCount) {
            found.add(index)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
        }
        return found
    }

    private fun holds(player: MediaController, index: Int, id: String): Boolean =
        index < player.mediaItemCount && player.getMediaItemAt(index).mediaId == id

    private fun offerRemove(player: MediaController, index: Int, id: String, name: String, row: View) {
        showPanel(
            PanelPage(name, listOf(PanelItem(getString(R.string.queue_remove)) {
                if (holds(player, index, id)) player.removeMediaItem(index)
                closePanelThen { refresh() }
            })),
            under = row
        )
    }

    private fun showTime() {
        val player = player ?: return
        val item = Playback.current(player) ?: return
        if (item.mode == PlayMode.RADIO) return
        val book = item.book
        val position: Long
        val duration: Long
        if (book != null) {
            position = bookPosition(player, item, book)
            duration = book.durationMs
            if (book.chapters.isNotEmpty() && book.chapterAt(position) != shownChapter) {
                refresh()
                return
            }
        } else {
            val marks = chaptersOf(item)
            if (swap == Swap.CHAPTERS && marks.isNotEmpty()) {
                val now = PodcastChapters.at(marks, player.currentPosition)
                if (now != shownEpisodeChapter) {
                    shownEpisodeChapter = now
                    showLines(player, item)
                }
            }
            val known = player.duration
            position = player.currentPosition.coerceAtLeast(0)
            duration = if (known != C.TIME_UNSET && known > 0) known else item.durationMs
        }
        progress.fraction = if (duration > 0) position.toFloat() / duration else 0f
        elapsed.text = TimeText.clock(position)
        remaining.text = if (duration > 0) "-" + TimeText.clock(duration - position) else ""
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        quiet.touch(SystemClock.uptimeMillis())
        if (event.keyCode == swallowUp) {
            if (event.action == KeyEvent.ACTION_UP) swallowUp = -1
            return true
        }
        if (faded && event.action == KeyEvent.ACTION_DOWN) {
            fade(false)
            if (quiet.wakeOnly(event.keyCode)) {
                swallowUp = event.keyCode
                return true
            }
        }
        if (panel != null) return super.dispatchKeyEvent(event)
        val down = event.action == KeyEvent.ACTION_DOWN
        val player = player
        val chapters = player != null && Playback.current(player)?.let { it.book != null || chaptersOf(it).isNotEmpty() } == true
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (progress.isFocused) {
                if (down) {
                    if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) player?.seekBack() else player?.seekForward()
                    showTime()
                }
                return true
            }
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> if (chapters && player != null) {
                if (down && event.repeatCount == 0) step(player, event.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        private var lines: List<Line> = emptyList()

        fun set(next: List<Line>) {
            if (next.map { it.signature } == lines.map { it.signature }) {
                lines = next
                return
            }
            val sameKeys = next.map { it.key } == lines.map { it.key }
            lines = next
            if (sameKeys) notifyItemRangeChanged(0, next.size) else notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder = Holder(LineRow(parent.context))

        override fun getItemCount(): Int = lines.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val line = lines[position]
            holder.row.bind(line.name, line.detail, line.progress, line.faded, line.playing)
            holder.row.act({ lines.getOrNull(holder.bindingAdapterPosition)?.click?.invoke() }, line.menu?.let { menu -> { menu(holder.row) } })
        }
    }

    private class Holder(val row: LineRow) : RecyclerView.ViewHolder(row)

    private companion object {
        val SLEEP_MINUTES = listOf(15, 30, 45, 60)
        const val RESTART_AFTER_MS = 3_000L
        const val FADE_OUT_MS = 300L
        const val FADE_IN_MS = 150L
    }
}
