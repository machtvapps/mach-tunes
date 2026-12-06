package io.github.machtvapps.machtunes.radio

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

class StationCards(private val activity: MachActivity, private val onFavouritesChanged: () -> Unit) : CardListener {

    fun entries(stations: List<Station>): List<Entry> = Radio.remember(stations).map { Entry(it.uuid, it.name, it.favicon, subtitle = it.detail) }

    override fun onCardClicked(entry: Entry) {
        Radio.station(entry.id)?.let { play(it) }
    }

    fun play(station: Station) {
        val player = activity.player ?: return
        val loaded = Playback.current(player)?.id == station.uuid && player.playbackState != Player.STATE_IDLE
        if (loaded) player.play() else Playback.play(player, station, Store.get(activity).favourites())
        activity.startActivity(Intent(activity, NowPlayingActivity::class.java))
    }

    override fun onCardMenu(entry: Entry) {
        val station = Radio.station(entry.id) ?: return
        val store = Store.get(activity)
        val favourite = store.isFavourite(station.uuid)
        val label = activity.getString(if (favourite) R.string.menu_unfavourite else R.string.menu_favourite)
        activity.showPanel(
            PanelPage(station.name, listOf(PanelItem(label) {
                store.setFavourite(station, !favourite)
                activity.closePanelThen(onFavouritesChanged)
            })),
            under = activity.currentFocus
        )
    }
}
