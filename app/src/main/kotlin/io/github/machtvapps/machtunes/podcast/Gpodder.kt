package io.github.machtvapps.machtunes.podcast

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

data class Change(val feed: String, val subscribed: Boolean)

data class Play(val feed: String, val audio: String, val positionS: Long, val totalS: Long, val atMs: Long)

class RemoteChanges(val add: List<String>, val remove: List<String>, val timestamp: Long)

class UploadResult(val timestamp: Long, val renamed: List<Pair<String, String>>)

class RemotePlays(val plays: List<Play>, val timestamp: Long)

interface GpodderCalls {
    fun allSubscriptions(): List<Show>
    fun changes(since: Long): RemoteChanges
    fun upload(add: List<String>, remove: List<String>): UploadResult
    fun plays(since: Long): RemotePlays
    fun uploadPlays(plays: List<Play>)
}

interface SyncStore {
    var merged: Boolean
    var subscriptionsSince: Long
    var playsSince: Long
    fun subscriptions(): List<String>
    fun subscribe(show: Show)
    fun unsubscribe(feed: String)
    fun renameFeed(from: String, to: String)
    fun pendingChanges(): List<Change>
    fun clearChanges(count: Int)
    fun pendingPlays(): List<Play>
    fun clearPlays(plays: List<Play>)
    fun playedAt(feed: String, audio: String): Long?
    fun setPosition(feed: String, audio: String, positionMs: Long, finished: Boolean, atMs: Long)
    fun holdPlay(play: Play)
    fun heldPlays(): List<Play>
    fun dropHeld(plays: List<Play>)
}

fun applyHeld(store: SyncStore): Boolean {
    val subscribed = store.subscriptions().toSet()
    val done = ArrayList<Play>()
    var changed = false
    for (play in store.heldPlays()) {
        if (play.feed !in subscribed) {
            done.add(play)
            continue
        }
        val localAt = store.playedAt(play.feed, play.audio) ?: continue
        done.add(play)
        if (play.atMs <= localAt) continue
        val positionMs = play.positionS * 1000
        store.setPosition(play.feed, play.audio, positionMs, Progress.finished(positionMs, play.totalS * 1000), play.atMs)
        changed = true
    }
    if (done.isNotEmpty()) store.dropHeld(done)
    return changed
}

class GpodderSync(private val store: SyncStore, private val calls: GpodderCalls) {

    fun run(): Boolean {
        val subscribed = if (store.merged) subscriptions() else firstMerge()
        val played = plays()
        val held = applyHeld(store)
        return subscribed || played || held
    }

    private fun firstMerge(): Boolean {
        val remote = calls.allSubscriptions()
        val local = store.subscriptions().toSet()
        val there = remote.map { it.feed }.toSet()
        val result = calls.upload(local.filter { it !in there }, emptyList())
        remote.filter { it.feed !in local }.forEach { store.subscribe(it) }
        result.renamed.forEach { (from, to) -> store.renameFeed(from, to) }
        store.clearChanges(store.pendingChanges().size)
        store.subscriptionsSince = result.timestamp
        store.merged = true
        return remote.any { it.feed !in local } || result.renamed.isNotEmpty()
    }

    private fun subscriptions(): Boolean {
        val pending = store.pendingChanges()
        val (add, remove) = compress(pending)
        val renamed = if (add.isNotEmpty() || remove.isNotEmpty()) calls.upload(add, remove).renamed else emptyList()
        renamed.forEach { (from, to) -> store.renameFeed(from, to) }
        store.clearChanges(pending.size)
        val remote = calls.changes(store.subscriptionsSince)
        val local = store.subscriptions().toSet()
        val added = remote.add.filter { it !in local }
        val removed = remote.remove.filter { it in local }
        added.forEach { store.subscribe(Show(it, it, null, null)) }
        removed.forEach { store.unsubscribe(it) }
        store.subscriptionsSince = remote.timestamp
        return renamed.isNotEmpty() || added.isNotEmpty() || removed.isNotEmpty()
    }

    private fun plays(): Boolean {
        val pending = store.pendingPlays()
        if (pending.isNotEmpty()) {
            calls.uploadPlays(pending)
            store.clearPlays(pending)
        }
        val remote = calls.plays(store.playsSince)
        val subscribed = store.subscriptions().toSet()
        var changed = false
        for (play in remote.plays) {
            val localAt = store.playedAt(play.feed, play.audio)
            if (localAt == null) {
                if (play.feed in subscribed) store.holdPlay(play)
                continue
            }
            if (play.atMs <= localAt) continue
            val positionMs = play.positionS * 1000
            store.setPosition(play.feed, play.audio, positionMs, Progress.finished(positionMs, play.totalS * 1000), play.atMs)
            changed = true
        }
        store.playsSince = remote.timestamp
        return changed
    }

    companion object {
        fun compress(changes: List<Change>): Pair<List<String>, List<String>> {
            val last = LinkedHashMap<String, Boolean>()
            for (change in changes) {
                last.remove(change.feed)
                last[change.feed] = change.subscribed
            }
            return last.filterValues { it }.keys.toList() to last.filterValues { !it }.keys.toList()
        }
    }
}

object GpodderJson {
    private fun format(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    fun time(ms: Long): String = format().format(Date(ms)) + "Z"

    fun time(text: String): Long =
        try {
            format().parse(text.trim().removeSuffix("Z"))?.time ?: 0
        } catch (e: ParseException) {
            0
        }

    fun changes(text: String): RemoteChanges {
        val json = JSONObject(text)
        return RemoteChanges(strings(json.optJSONArray("add")), strings(json.optJSONArray("remove")), json.optLong("timestamp"))
    }

    fun uploadBody(add: List<String>, remove: List<String>): String =
        JSONObject().put("add", JSONArray(add)).put("remove", JSONArray(remove)).toString()

    fun uploadResult(text: String): UploadResult {
        val json = JSONObject(text)
        val renamed = ArrayList<Pair<String, String>>()
        val pairs = json.optJSONArray("update_urls")
        if (pairs != null) {
            for (index in 0 until pairs.length()) {
                val pair = pairs.optJSONArray(index) ?: continue
                val from = pair.optString(0)
                val to = pair.optString(1)
                if (from.isNotEmpty() && to.isNotEmpty() && from != to) renamed.add(from to to)
            }
        }
        return UploadResult(json.optLong("timestamp"), renamed)
    }

    fun plays(text: String): RemotePlays {
        val json = JSONObject(text)
        val plays = ArrayList<Play>()
        val actions = json.optJSONArray("actions")
        if (actions != null) {
            for (index in 0 until actions.length()) {
                val action = actions.optJSONObject(index) ?: continue
                if (action.optString("action").lowercase() != "play" || !action.has("position")) continue
                val feed = action.optString("podcast")
                val audio = action.optString("episode")
                if (feed.isEmpty() || audio.isEmpty()) continue
                plays.add(Play(feed, audio, action.optLong("position"), action.optLong("total"), time(action.optString("timestamp"))))
            }
        }
        return RemotePlays(plays, json.optLong("timestamp"))
    }

    fun playsBody(plays: List<Play>, device: String): String {
        val array = JSONArray()
        for (play in plays) {
            val action = JSONObject()
                .put("podcast", play.feed)
                .put("episode", play.audio)
                .put("device", device)
                .put("action", "play")
                .put("timestamp", time(play.atMs))
                .put("position", play.positionS)
            if (play.totalS > 0) action.put("started", play.positionS).put("total", play.totalS)
            array.put(action)
        }
        return array.toString()
    }

    private fun strings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val list = ArrayList<String>()
        for (index in 0 until array.length()) {
            val value = array.optString(index)
            if (value.isNotEmpty()) list.add(value)
        }
        return list
    }
}
