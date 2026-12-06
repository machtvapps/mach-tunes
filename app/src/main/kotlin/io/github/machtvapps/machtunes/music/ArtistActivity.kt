package io.github.machtvapps.machtunes.music

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.media3.session.MediaController
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.home.plainText
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.ui.CardAdapter
import io.github.machtvapps.machtunes.ui.CornerButton
import io.github.machtvapps.machtunes.ui.DetailView
import io.github.machtvapps.machtunes.ui.Icons
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PlayButton
import io.github.machtvapps.machtunes.ui.PlaybackWatch
import io.github.machtvapps.machtunes.ui.RowsAdapter
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ArtistData(val page: ArtistPage, val info: ArtistInfo, val top: List<Track>)

suspend fun loadArtist(client: Subsonic, id: String, name: String): ArtistData = coroutineScope {
    val page = async { client.artist(id) }
    val info = async {
        try {
            client.artistInfo(id)
        } catch (e: IOException) {
            ArtistInfo(null, null, emptyList())
        }
    }
    val top = async {
        try {
            client.topSongs(name, TOP_SONGS)
        } catch (e: IOException) {
            emptyList()
        }
    }
    ArtistData(page.await(), info.await(), top.await())
}

private const val TOP_SONGS = 10

class ArtistActivity : MachActivity() {
    private lateinit var detail: DetailView
    private val cards = MusicCards(this) {}
    private val watch = PlaybackWatch { detail.bar.bind(player?.let { Playback.current(it) }) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()

        detail = DetailView(this)
        root.addView(detail, FrameLayout.LayoutParams(-1, -1))
        detail.head(name, null, null, intent.getStringExtra(EXTRA_ART))
        detail.busy = true

        scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { loadArtist(Music.client(this@ArtistActivity), id, name) }
                show(loaded.page, loaded.info, loaded.top)
            } catch (e: IOException) {
                detail.say(getString(R.string.music_failed, e.message ?: e.javaClass.simpleName))
            }
            detail.busy = false
        }
    }

    private fun show(page: ArtistPage, info: ArtistInfo, top: List<Track>) {
        val artist = page.artist
        detail.head(artist.name, null, null, info.image ?: artist.art)
        detail.about(plainText(info.biography))
        addHeart(artist)
        detail.addRound(Icons.shuffle) { MusicCards.playFetched(this, getString(R.string.artist_radio)) { it.similarSongs(artist.id, RADIO) } }.contentDescription = getString(R.string.artist_radio)
        if (top.isNotEmpty()) {
            val play = PlayButton(this)
            play.setOnClickListener { MusicCards.play(this, top, 0, false) }
            play.contentDescription = getString(R.string.album_play)
            detail.setPlay(play)
        }
        val (albums, short) = releaseGroups(page.albums)
        val rows = RowsAdapter()
        rows.rows = listOfNotNull(
            row(R.string.row_top_songs, cards.tracks(top)),
            row(R.string.row_albums, cards.albums(albums)),
            row(R.string.row_eps_singles, cards.albums(short)),
            row(R.string.row_similar_artists, cards.artists(info.similar))
        )
        detail.list.adapter = rows
        detail.buttons.getChildAt(detail.buttons.childCount - 1)?.requestFocus()
    }

    private fun row(title: Int, entries: List<Entry>): RowsAdapter.Row? {
        if (entries.isEmpty()) return null
        val adapter = CardAdapter(cards)
        adapter.entries = entries
        return RowsAdapter.Row(getString(title), adapter)
    }

    private fun addHeart(start: Artist) {
        var artist = start
        lateinit var heart: CornerButton
        heart = detail.addRound(if (artist.starred) Icons.heartFill else Icons.heart) {
            val wanted = !artist.starred
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { Music.client(this@ArtistActivity).setStarred(artist, wanted) }
                    artist = artist.copy(starred = wanted)
                    heart.icon = if (wanted) Icons.heartFill else Icons.heart
                } catch (e: IOException) {
                }
            }
        }
    }

    override fun onPlayerReady(player: MediaController) {
        watch.attach(player)
    }

    override fun onPlayerGone() {
        watch.detach()
    }

    override fun focusFallback() {
        detail.bar.home.requestFocus()
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_ART = "art"
        private const val RADIO = 50

        fun start(context: Context, id: String, name: String, art: String?) {
            context.startActivity(
                Intent(context, ArtistActivity::class.java)
                    .putExtra(EXTRA_ID, id)
                    .putExtra(EXTRA_NAME, name)
                    .putExtra(EXTRA_ART, art)
            )
        }
    }
}
