package io.github.machtvapps.machtunes.podcast

import android.content.Context
import java.io.IOException

private const val VISIT_GAP_MS = 15 * 60 * 1000L

fun visitRefreshDue(lastMs: Long, nowMs: Long): Boolean = lastMs < 0 || nowMs - lastMs >= VISIT_GAP_MS

object PodcastRefresh {
    fun run(context: Context): Boolean {
        val synced = try {
            Podcasts.sync(context)
        } catch (e: IOException) {
            false
        }
        val refreshed = Podcasts.refreshDue(context)
        val held = synchronized(Podcasts) { applyHeld(Accounts.syncStore(context)) }
        return synced || refreshed || held
    }
}
