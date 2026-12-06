package io.github.machtvapps.machtunes.music

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.media3.session.MediaController
import androidx.recyclerview.widget.RecyclerView
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.home.factLine
import io.github.machtvapps.machtunes.home.length
import io.github.machtvapps.machtunes.home.words

import io.github.machtvapps.machtunes.nowplaying.NowPlayingActivity
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.ui.CornerButton
import io.github.machtvapps.machtunes.ui.DetailView
import io.github.machtvapps.machtunes.ui.Icons
import io.github.machtvapps.machtunes.ui.LineRow
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.PlayButton
import io.github.machtvapps.machtunes.ui.PlaybackWatch
import io.github.machtvapps.machtunes.ui.TimeText
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AlbumActivity : MachActivity() {
    private lateinit var detail: DetailView
    private var tracks: List<Track> = emptyList()
    private var rows: List<AlbumRow> = emptyList()
    private val kind: String get() = intent.getStringExtra(EXTRA_KIND).orEmpty()
    private val listId: String get() = intent.getStringExtra(EXTRA_ID).orEmpty()
    private var adapter: Adapter? = null
    private var play: PlayButton? = null
    private var playingTrack = -1
    private var trackFraction = 0f
    private var pausing = false
    private val watch = PlaybackWatch { showPlayback() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()

        detail = DetailView(this)
        root.addView(detail, FrameLayout.LayoutParams(-1, -1))
        detail.head(intent.getStringExtra(EXTRA_TITLE).orEmpty(), null, null, intent.getStringExtra(EXTRA_ART))
        detail.busy = true

        scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val client = Music.client(this@AlbumActivity)
                    if (kind == PLAYLIST) client.playlist(id) else client.album(id)
                }
                tracks = loaded.tracks
                rows = albumRows(tracks, kind == ALBUM)
                val words = words(this@AlbumActivity)
                val facts = factLine(
                    loaded.year.takeIf { it > 0 }?.toString(),
                    loaded.genre,
                    words.tracks(tracks.size),
                    length(tracks.sumOf { it.durationMs }, words)
                )
                detail.head(loaded.title, loaded.artist, facts, loaded.art)
                if (tracks.isEmpty()) {
                    detail.say(getString(R.string.album_empty))
                } else {
                    if (kind == ALBUM) addHeart(loaded)
                    detail.addRound(Icons.shuffle) { start(Random.nextInt(tracks.size), true) }.contentDescription = getString(R.string.album_shuffle)
                    val play = PlayButton(this@AlbumActivity)
                    play.setOnClickListener { playOrPause() }
                    detail.setPlay(play)
                    this@AlbumActivity.play = play
                    adapter = Adapter().also { detail.list.adapter = it }
                    showPlayback()
                    play.requestFocus()
                }
            } catch (e: IOException) {
                detail.say(getString(R.string.music_failed, e.message ?: e.javaClass.simpleName))
            }
            detail.busy = false
        }
    }

    private fun addHeart(loaded: TrackList) {
        var album = Album(loaded.id, loaded.title, loaded.artist, loaded.art, tracks.size, loaded.year, loaded.starred)
        lateinit var heart: CornerButton
        heart = detail.addRound(if (album.starred) Icons.heartFill else Icons.heart) {
            val wanted = !album.starred
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { Music.client(this@AlbumActivity).setStarred(album, wanted) }
                    album = album.copy(starred = wanted)
                    heart.icon = if (wanted) Icons.heartFill else Icons.heart
                } catch (e: IOException) {
                }
            }
        }
    }

    private fun offerRemove(index: Int, track: Track) {
        showPanel(PanelPage(track.title, listOf(PanelItem(getString(R.string.menu_remove_playlist)) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { Music.client(this@AlbumActivity).removeFromPlaylist(listId, index) }
                    closePanelThen { recreate() }
                } catch (e: IOException) {
                    detail.say(getString(R.string.music_failed, e.message ?: e.javaClass.simpleName))
                }
            }
        })), under = currentFocus)
    }

    private fun start(index: Int, shuffle: Boolean) = MusicCards.play(this, tracks, index, shuffle)

    private fun playOrPause() {
        val player = player ?: return
        when {
            pausing -> player.pause()
            playingTrack >= 0 -> {
                player.play()
                startActivity(Intent(this, NowPlayingActivity::class.java))
            }
            else -> start(0, false)
        }
    }

    override fun onPlayerReady(player: MediaController) {
        watch.attach(player)
    }

    override fun onPlayerGone() {
        watch.detach()
    }

    private fun showPlayback() {
        val player = player ?: return
        detail.bar.bind(Playback.current(player))
        val id = Playback.current(player)?.track?.id
        val index = if (id == null) -1 else tracks.indexOfFirst { it.id == id }
        val fraction = if (index >= 0 && player.duration > 0) (player.currentPosition.toFloat() / player.duration).coerceIn(0f, 1f) else 0f
        val shown = adapter
        if (index != playingTrack) {
            val old = playingTrack
            playingTrack = index
            trackFraction = fraction
            if (old >= 0) shown?.notifyItemChanged(rows.indexOfFirst { it.track == old })
            if (index >= 0) shown?.notifyItemChanged(rows.indexOfFirst { it.track == index })
        } else if (index >= 0 && fraction != trackFraction) {
            trackFraction = fraction
            shown?.notifyItemChanged(rows.indexOfFirst { it.track == index })
        }
        pausing = index >= 0 && player.isPlaying
        play?.playing = pausing
        play?.contentDescription = getString(if (pausing) R.string.album_pause else R.string.album_play)
    }

    override fun focusFallback() {
        if (play?.requestFocus() != true) detail.bar.home.requestFocus()
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder = Holder(LineRow(parent.context))

        override fun getItemCount(): Int = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = rows[position].track
            holder.row.isFocusable = row >= 0
            if (row < 0) {
                holder.row.bind(getString(R.string.album_disc, rows[position].disc), "", 0f, false)
                holder.row.setOnClickListener(null)
                return
            }
            val track = tracks[row]
            val length = if (track.durationMs > 0) TimeText.clock(track.durationMs) else null
            val playing = row == playingTrack
            val number = if (kind == ALBUM && track.number > 0) track.number else row + 1
            holder.row.bind("$number. ${track.title}", listOfNotNull(track.artist, length).joinToString(" · "), if (playing) trackFraction else 0f, false, playing)
            holder.row.act({ start(row, false) }, if (kind == PLAYLIST) ({ offerRemove(row, track) }) else null)
        }
    }

    private class Holder(val row: LineRow) : RecyclerView.ViewHolder(row)


    companion object {
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ID = "id"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ART = "art"

        fun start(context: Context, kind: String, id: String, title: String, art: String?) {
            context.startActivity(
                Intent(context, AlbumActivity::class.java)
                    .putExtra(EXTRA_KIND, kind)
                    .putExtra(EXTRA_ID, id)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_ART, art)
            )
        }
    }
}
