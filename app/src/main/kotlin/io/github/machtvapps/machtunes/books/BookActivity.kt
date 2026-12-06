package io.github.machtvapps.machtunes.books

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
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CornerButton
import io.github.machtvapps.machtunes.ui.DetailView
import io.github.machtvapps.machtunes.ui.Icons
import io.github.machtvapps.machtunes.ui.LineRow
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PlayButton
import io.github.machtvapps.machtunes.ui.PlaybackWatch
import io.github.machtvapps.machtunes.ui.TimeText
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BookActivity : MachActivity() {
    private lateinit var detail: DetailView
    private lateinit var play: PlayButton
    private var save: CornerButton? = null
    private var book: Book? = null
    private var starting: Job? = null
    private var adapter: Adapter? = null
    private var playingChapter = -1
    private var chapterFraction = 0f
    private var pausing = false
    private val watch = PlaybackWatch { showPlayback() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()

        detail = DetailView(this)
        root.addView(detail, FrameLayout.LayoutParams(-1, -1))
        detail.head(intent.getStringExtra(EXTRA_TITLE).orEmpty(), intent.getStringExtra(EXTRA_AUTHOR), null, intent.getStringExtra(EXTRA_ART))
        detail.busy = true
        play = PlayButton(this)
        play.setOnClickListener { if (pausing) player?.pause() else start(null) }

        scope.launch {
            try {
                val loaded = withContext(Dispatchers.IO) { Books.load(this@BookActivity, id) }
                book = loaded
                save = detail.addRound(Icons.bookmark) {
                    val held = book ?: return@addRound
                    Store.get(this@BookActivity).setBookSaved(held, !held.saved)
                    showState(null)
                }
                detail.setPlay(play)
                showState(null)
                if (loaded.files.isEmpty()) {
                    detail.say(getString(R.string.album_empty))
                } else {
                    adapter = Adapter(loaded).also { detail.list.adapter = it }
                    showPlayback()
                }
                play.requestFocus()
            } catch (e: IOException) {
                detail.say(getString(R.string.book_failed, e.message ?: e.javaClass.simpleName))
            }
            detail.busy = false
        }
    }

    override fun onResume() {
        super.onResume()
        if (book != null) showState(null)
    }

    override fun focusFallback() {
        play.requestFocus()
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
        val held = book ?: return
        val item = Playback.current(player)
        val playing = item?.book?.takeIf { it.id == held.id }
        var chapter = -1
        var fraction = 0f
        if (playing != null && held.chapters.isNotEmpty()) {
            val at = playing.offsetOf(item.file) + player.currentPosition.coerceAtLeast(0)
            chapter = held.chapterAt(at)
            fraction = ((at - held.chapters[chapter].startMs).toFloat() / held.chapterLength(chapter).coerceAtLeast(1)).coerceIn(0f, 1f)
        }
        val shown = adapter
        if (chapter != playingChapter) {
            val old = playingChapter
            playingChapter = chapter
            chapterFraction = fraction
            if (old >= 0) shown?.notifyItemChanged(old)
            if (chapter >= 0) shown?.notifyItemChanged(chapter)
        } else if (chapter >= 0 && fraction != chapterFraction) {
            chapterFraction = fraction
            shown?.notifyItemChanged(chapter)
        }
        val now = playing != null && player.isPlaying
        if (now != pausing) {
            pausing = now
            showState(null)
        }
    }

    private fun showState(problem: String?) {
        val held = Books.withState(this, book ?: return)
        book = held
        val words = words(this)
        val facts = factLine(
            held.translator?.let(words.translated),
            length(held.durationMs, words),
            if (held.chapters.isEmpty()) null else resources.getQuantityString(R.plurals.book_chapters, held.chapters.size, held.chapters.size),
            held.language,
            held.genres.firstOrNull()
        )
        detail.head(held.title, held.author, problem ?: facts, held.art)
        detail.about(held.description)
        play.playing = pausing
        play.contentDescription = getString(
            when {
                pausing -> R.string.album_pause
                held.positionMs > 0 && !held.finished -> R.string.book_resume
                else -> R.string.album_play
            }
        )
        save?.icon = if (held.saved) Icons.bookmarkFill else Icons.bookmark
        save?.contentDescription = getString(if (held.saved) R.string.book_unsave else R.string.book_save)
    }

    private fun start(fromMs: Long?) {
        val player = player ?: return
        val held = book ?: return
        if (held.files.isEmpty() || starting?.isActive == true) return
        detail.busy = true
        starting = scope.launch {
            try {
                Books.start(this@BookActivity, player, held, fromMs)
                startActivity(Intent(this@BookActivity, NowPlayingActivity::class.java))
            } catch (e: IOException) {
                showState(getString(R.string.book_failed, e.message ?: e.javaClass.simpleName))
            }
            detail.busy = false
        }
    }

    private inner class Adapter(private val shown: Book) : RecyclerView.Adapter<Holder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder = Holder(LineRow(parent.context))

        override fun getItemCount(): Int = shown.chapters.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val chapter = shown.chapters[position]
            val playing = position == playingChapter
            holder.row.bind(chapter.title, TimeText.clock(shown.chapterLength(position)), if (playing) chapterFraction else 0f, false, playing)
            holder.row.setOnClickListener { start(chapter.startMs) }
        }
    }

    private class Holder(val row: LineRow) : RecyclerView.ViewHolder(row)

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_AUTHOR = "author"
        private const val EXTRA_ART = "art"

        fun start(context: Context, book: Book) {
            context.startActivity(
                Intent(context, BookActivity::class.java)
                    .putExtra(EXTRA_ID, book.id)
                    .putExtra(EXTRA_TITLE, book.title)
                    .putExtra(EXTRA_AUTHOR, book.author)
                    .putExtra(EXTRA_ART, book.art)
            )
        }
    }
}
