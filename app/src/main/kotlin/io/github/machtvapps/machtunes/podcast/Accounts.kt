package io.github.machtvapps.machtunes.podcast

import android.content.Context
import android.content.SharedPreferences
import io.github.machtvapps.machtunes.store.Secrets
import io.github.machtvapps.machtunes.store.Store
import java.security.SecureRandom

class GpodderAccount(val server: String, val user: String, val password: String, val device: String)

class IndexKey(val key: String, val secret: String)

object Accounts {
    const val DEFAULT_SERVER = "https://gpodder.net"
    private const val PREFS = "machtunes_accounts"
    private var loaded = false
    private var account: GpodderAccount? = null
    private var key: IndexKey? = null

    private fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    private fun load(context: Context) {
        if (loaded) return
        val prefs = prefs(context)
        account = prefs.getString("gpodder_user", null)?.let { user ->
            GpodderAccount(
                prefs.getString("gpodder_server", DEFAULT_SERVER) ?: DEFAULT_SERVER,
                user,
                Secrets.open(prefs.getString("gpodder_password", null)),
                prefs.getString("gpodder_device", "").orEmpty()
            )
        }
        key = prefs.getString("index_key", null)?.let { IndexKey(it, Secrets.open(prefs.getString("index_secret", null))) }
        loaded = true
    }

    @Synchronized
    private fun forget() {
        loaded = false
        account = null
        key = null
    }

    fun gpodder(context: Context): GpodderAccount? {
        load(context)
        return account
    }

    fun setGpodder(context: Context, server: String, user: String, password: String) {
        val bytes = ByteArray(4)
        SecureRandom().nextBytes(bytes)
        Store.get(context).clearSync()
        prefs(context).edit()
            .putString("gpodder_server", server.trim().trimEnd('/'))
            .putString("gpodder_user", user.trim())
            .putString("gpodder_password", Secrets.seal(password))
            .putString("gpodder_device", "machtunes-" + bytes.joinToString("") { "%02x".format(it) })
            .remove("sync_merged").remove("sync_subscriptions_since").remove("sync_plays_since").remove("sync_problem")
            .apply()
        forget()
    }

    fun removeGpodder(context: Context) {
        Store.get(context).clearSync()
        prefs(context).edit()
            .remove("gpodder_server").remove("gpodder_user").remove("gpodder_password").remove("gpodder_device")
            .remove("sync_merged").remove("sync_subscriptions_since").remove("sync_plays_since").remove("sync_problem")
            .apply()
        forget()
    }

    fun index(context: Context): IndexKey? {
        load(context)
        return key
    }

    fun setIndex(context: Context, key: String, secret: String) {
        prefs(context).edit().putString("index_key", key.trim()).putString("index_secret", Secrets.seal(secret.trim())).apply()
        forget()
    }

    fun removeIndex(context: Context) {
        prefs(context).edit().remove("index_key").remove("index_secret").apply()
        forget()
    }

    fun syncProblem(context: Context): String? = prefs(context).getString("sync_problem", null)

    fun setSyncProblem(context: Context, problem: String?) {
        prefs(context).edit().putString("sync_problem", problem).apply()
    }

    fun syncStore(context: Context): SyncStore = object : SyncStore {
        private val store = Store.get(context)
        private val prefs = prefs(context)

        override var merged: Boolean
            get() = prefs.getBoolean("sync_merged", false)
            set(value) = prefs.edit().putBoolean("sync_merged", value).apply()
        override var subscriptionsSince: Long
            get() = prefs.getLong("sync_subscriptions_since", 0)
            set(value) = prefs.edit().putLong("sync_subscriptions_since", value).apply()
        override var playsSince: Long
            get() = prefs.getLong("sync_plays_since", 0)
            set(value) = prefs.edit().putLong("sync_plays_since", value).apply()

        override fun subscriptions(): List<String> = store.subscriptions().map { it.feed }

        override fun subscribe(show: Show) = store.setSubscribed(store.show(show.feed) ?: show, true)

        override fun unsubscribe(feed: String) = store.unsubscribe(feed)

        override fun renameFeed(from: String, to: String) = store.renameFeed(from, to)

        override fun pendingChanges(): List<Change> = store.pendingChanges()

        override fun clearChanges(count: Int) = store.clearChanges(count)

        override fun pendingPlays(): List<Play> = store.pendingPlays()

        override fun clearPlays(plays: List<Play>) = store.clearPlays(plays)

        override fun playedAt(feed: String, audio: String): Long? = store.playedAt(feed, audio)

        override fun setPosition(feed: String, audio: String, positionMs: Long, finished: Boolean, atMs: Long) =
            store.setPositionByAudio(feed, audio, positionMs, finished, atMs)

        override fun holdPlay(play: Play) = store.holdPlay(play)

        override fun heldPlays(): List<Play> = store.heldPlays()

        override fun dropHeld(plays: List<Play>) = store.dropHeld(plays)
    }
}
