package io.github.machtvapps.machtunes.podcast

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.media3.session.MediaController
import androidx.recyclerview.widget.RecyclerView
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.home.factLine

import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CornerButton
import io.github.machtvapps.machtunes.ui.DetailView
import io.github.machtvapps.machtunes.ui.Icons
import io.github.machtvapps.machtunes.ui.LineRow
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.PlaybackWatch
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ShowActivity : MachActivity() {
    private lateinit var show: Show
    private lateinit var detail: DetailView
    private lateinit var subscribe: CornerButton
    private val adapter = Adapter()
    private val watch = PlaybackWatch { player?.let { detail.bar.bind(Playback.current(it)) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        show = Show(
            intent.getStringExtra(EXTRA_FEED).orEmpty(),
            intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            intent.getStringExtra(EXTRA_AUTHOR),
            intent.getStringExtra(EXTRA_ART)
        )

        detail = DetailView(this)
        detail.list.adapter = adapter
        root.addView(detail, FrameLayout.LayoutParams(-1, -1))

        subscribe = detail.addRound(Icons.heart) {
            Podcasts.setSubscribed(this, show, !Store.get(this).isSubscribed(show.feed))
            showHeader()
        }

        showHeader()
        subscribe.requestFocus()
        val stored = Store.get(this).episodes(show.feed)
        adapter.set(ordered(stored))
        if (stored.isEmpty() || Podcasts.isDue(this, show.feed)) {
            if (stored.isEmpty()) detail.busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { Podcasts.refresh(this@ShowActivity, show) }?.let { show = it }
                    showHeader()
                    adapter.set(ordered(Store.get(this@ShowActivity).episodes(show.feed)))
                    if (adapter.itemCount == 0) detail.say(getString(R.string.show_empty))
                } catch (e: IOException) {
                    if (adapter.itemCount == 0) detail.say(getString(R.string.show_unreachable))
                }
                detail.busy = false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (adapter.itemCount > 0) adapter.set(ordered(Store.get(this).episodes(show.feed)))
    }

    private fun hold(episode: Episode, shown: List<Episode>) {
        val playing = player?.let { Playback.current(it) }?.id
        val notes = Store.get(this).notes(episode.feed, episode.guid)
        val items = if (episode.id == playing) {
            emptyList()
        } else {
            val older = thisAndOlder(shown, episode, playing)
            listOfNotNull(
                PanelItem(getString(if (episode.finished) R.string.episode_unplayed else R.string.episode_played)) { mark(listOf(episode), !episode.finished) },
                if (older.size > 1) PanelItem(getString(R.string.episode_older_played)) { mark(older, true) } else null
            )
        }
        showPanel(PanelPage(episode.title, notes, source = { items }), under = currentFocus)
    }

    private fun mark(episodes: List<Episode>, finished: Boolean) {
        scope.launch {
            withContext(Dispatchers.IO) { Podcasts.markPlayed(this@ShowActivity, episodes, finished) }
            closePanelThen { adapter.set(ordered(Store.get(this@ShowActivity).episodes(show.feed))) }
        }
    }

    private fun ordered(episodes: List<Episode>): List<Episode> = showOrder(episodes, Store.get(this).show(show.feed)?.serial == true)

    override fun focusFallback() {
        subscribe.requestFocus()
    }

    override fun onPlayerReady(player: MediaController) {
        watch.attach(player)
    }

    override fun onPlayerGone() {
        watch.detach()
    }

    private fun showHeader() {
        val known = Store.get(this).show(show.feed)
        val categories = show.categories.ifEmpty { known?.categories.orEmpty() }
        detail.head(show.title, show.author, factLine(*categories.take(2).toTypedArray()), show.art)
        detail.about(show.description ?: known?.description)
        val subscribed = Store.get(this).isSubscribed(show.feed)
        subscribe.icon = if (subscribed) Icons.heartFill else Icons.heart
        subscribe.contentDescription = getString(if (subscribed) R.string.show_unsubscribe else R.string.show_subscribe)
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        private var episodes: List<Episode> = emptyList()

        fun set(next: List<Episode>) {
            val sameSize = next.size == episodes.size
            episodes = next
            if (sameSize) notifyItemRangeChanged(0, next.size) else notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder = Holder(LineRow(parent.context))

        override fun getItemCount(): Int = episodes.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val episode = episodes[position]
            holder.row.bind(episode.title, EpisodeCards.describe(this@ShowActivity, episode), episode.fraction, episode.finished)
            holder.row.act({ EpisodeCards.play(this@ShowActivity, episode) }) { hold(episode, episodes) }
        }
    }

    private class Holder(val row: LineRow) : RecyclerView.ViewHolder(row)

    companion object {
        private const val EXTRA_FEED = "feed"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_AUTHOR = "author"
        private const val EXTRA_ART = "art"

        fun start(context: Context, show: Show) {
            context.startActivity(
                Intent(context, ShowActivity::class.java)
                    .putExtra(EXTRA_FEED, show.feed)
                    .putExtra(EXTRA_TITLE, show.title)
                    .putExtra(EXTRA_AUTHOR, show.author)
                    .putExtra(EXTRA_ART, show.art)
            )
        }
    }
}
