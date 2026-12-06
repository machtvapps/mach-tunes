package io.github.machtvapps.machtunes.podcast

import android.content.Context
import android.content.Intent
import androidx.media3.common.Player
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.nowplaying.NowPlayingActivity
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.TimeText
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

class ShowCards(private val activity: MachActivity, private val onChanged: () -> Unit) : CardListener {
    private val known = ConcurrentHashMap<String, Show>()

    fun entries(shows: List<Show>): List<Entry> = shows.map {
        known[it.feed] = it
        Entry(it.feed, it.title, it.art, subtitle = it.author)
    }

    override fun onCardClicked(entry: Entry) {
        val show = known[entry.id] ?: return
        ShowActivity.start(activity, show)
    }

    override fun onCardMenu(entry: Entry) {
        val show = known[entry.id] ?: return
        val store = Store.get(activity)
        val subscribed = store.isSubscribed(show.feed)
        val label = activity.getString(if (subscribed) R.string.show_unsubscribe else R.string.show_subscribe)
        activity.showPanel(
            PanelPage(show.title, listOf(PanelItem(label) {
                Podcasts.setSubscribed(activity, show, !subscribed)
                activity.closePanelThen(onChanged)
            })),
            under = activity.currentFocus
        )
    }
}

class EpisodeCards(private val activity: MachActivity, private val onChanged: () -> Unit) : CardListener {
    private val known = ConcurrentHashMap<String, Episode>()

    fun entries(episodes: List<Episode>): List<Entry> = episodes.map {
        known[it.id] = it
        Entry(it.id, it.title, it.art, it.fraction, it.finished, it.showTitle)
    }

    override fun onCardClicked(entry: Entry) {
        val episode = known[entry.id] ?: return
        play(activity, episode)
    }

    override fun onCardMenu(entry: Entry) {
        val episode = known[entry.id] ?: return
        if (activity.player?.let { Playback.current(it) }?.id == episode.id) return
        val label = activity.getString(if (episode.finished) R.string.episode_unplayed else R.string.episode_played)
        activity.showPanel(
            PanelPage(episode.title, listOf(PanelItem(label) {
                thread {
                    Podcasts.markPlayed(activity, listOf(episode), !episode.finished)
                    activity.runOnUiThread { activity.closePanelThen(onChanged) }
                }
            })),
            under = activity.currentFocus
        )
    }

    companion object {
        fun describe(context: Context, episode: Episode): String {
            val parts = ArrayList<String>()
            if (episode.published > 0) parts.add(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(episode.published)))
            if (episode.durationMs > 0) parts.add(context.getString(R.string.episode_minutes, TimeText.minutes(episode.durationMs)))
            when {
                episode.finished -> parts.add(context.getString(R.string.episode_is_played))
                episode.fraction > 0f -> parts.add(context.getString(R.string.episode_left, TimeText.minutes(episode.durationMs - episode.positionMs)))
            }
            return parts.joinToString(" · ")
        }

        fun play(activity: MachActivity, episode: Episode) {
            val player = activity.player ?: return
            val store = Store.get(activity)
            val fresh = store.episode(episode.feed, episode.guid) ?: episode
            val loaded = Playback.current(player)?.id == fresh.id && player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED
            if (loaded) player.play() else Playback.play(player, fresh, store.episodes(fresh.feed))
            activity.startActivity(Intent(activity, NowPlayingActivity::class.java))
        }
    }
}
