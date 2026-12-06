package io.github.machtvapps.machtunes.ui

import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player

class PlaybackWatch(private val changed: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: Player? = null
    private val tick = object : Runnable {
        override fun run() {
            changed()
            if (player?.isPlaying == true) handler.postDelayed(this, TICK_MS)
        }
    }
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
    }

    fun attach(player: Player) {
        this.player = player
        player.addListener(listener)
        handler.post(tick)
    }

    fun detach() {
        player?.removeListener(listener)
        player = null
        handler.removeCallbacks(tick)
    }

    private companion object {
        const val TICK_MS = 500L
    }
}
