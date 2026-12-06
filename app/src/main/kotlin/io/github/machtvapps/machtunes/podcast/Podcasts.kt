package io.github.machtvapps.machtunes.podcast

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import android.util.Xml
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.store.Store
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

fun parseApple(text: String): List<Show> {
    val results = JSONObject(text).optJSONArray("results") ?: return emptyList()
    val shows = ArrayList<Show>()
    for (index in 0 until results.length()) {
        val json = results.optJSONObject(index) ?: continue
        val feed = json.optString("feedUrl").trim()
        val title = json.optString("collectionName").trim()
        if (title.isEmpty() || !(feed.startsWith("http://") || feed.startsWith("https://"))) continue
        shows.add(Show(feed, title, json.optString("artistName").trim().ifEmpty { null }, json.optString("artworkUrl600").trim().ifEmpty { null }))
    }
    return shows
}

fun appleGenreUrl(genre: String): String =
    "https://itunes.apple.com/search?media=podcast&attribute=genreIndex&term=" + Http.encode(genre) + "&limit=200"

fun mergeShows(first: List<Show>, second: List<Show>): List<Show> {
    val seen = HashSet<String>()
    return (first + second).filter { seen.add(feedKey(it.feed)) }
}

private fun feedKey(feed: String): String {
    val rest = feed.substringAfter("://")
    val host = rest.substringBefore('/').lowercase()
    val path = rest.substringAfter('/', "")
    return "$host/$path".trimEnd('/')
}

object Podcasts {
    private const val REFRESH_AFTER_MS = 60 * 60 * 1000L
    private const val REFRESH_THREADS = 4
    private const val SPEED_PREFS = "machtunes_podcasts"
    private const val KEY_SPEED = "speed"
    const val KEY_SKIP_SILENCE = "skip_silence"

    fun search(query: String): List<Show> = Http.json {
        parseDirectory(Http.text("https://gpodder.net/search.json?q=" + Http.encode(query)))
    }

    fun appleSearch(query: String): List<Show> = Http.json {
        parseApple(Http.text("https://itunes.apple.com/search?media=podcast&term=" + Http.encode(query) + "&limit=25"))
    }

    fun appleGenre(genre: String): List<Show> = Http.json { parseApple(Http.text(appleGenreUrl(genre))) }

    fun gpodderTop(): List<Show> = Http.json { parseDirectory(Http.text("https://gpodder.net/toplist/100.json")) }

    fun parseDirectory(text: String): List<Show> {
        val array = JSONArray(text)
        val shows = ArrayList<Show>()
        val seen = HashSet<String>()
        for (index in 0 until array.length()) {
            val json = array.optJSONObject(index) ?: continue
            val feed = json.optString("url").trim()
            val title = json.optString("title").trim()
            if (title.isEmpty() || !(feed.startsWith("http://") || feed.startsWith("https://")) || !seen.add(feed)) continue
            val art = json.optString("logo_url").trim().ifEmpty { json.optString("scaled_logo_url").trim() }
            shows.add(Show(feed, title, json.optString("author").trim().ifEmpty { null }, art.ifEmpty { null }))
        }
        return shows
    }

    fun indexSearch(key: IndexKey, query: String): List<Show> = index(key, "/search/byterm?q=" + Http.encode(query))

    fun indexTrending(key: IndexKey, category: String, language: String, max: Int): List<Show> =
        index(key, PodcastIndex.trendingPath(category, language, max))

    fun indexPeople(key: IndexKey, query: String): List<Episode> = Http.json {
        val headers = PodcastIndex.headers(key.key, key.secret, Http.AGENT, System.currentTimeMillis() / 1000)
        PodcastIndex.episodes(Http.text(PodcastIndex.BASE + "/search/byperson?q=" + Http.encode(query), headers))
    }

    fun indexCategories(key: IndexKey): List<String> = Http.json {
        val headers = PodcastIndex.headers(key.key, key.secret, Http.AGENT, System.currentTimeMillis() / 1000)
        PodcastIndex.categories(Http.text(PodcastIndex.BASE + "/categories/list", headers))
    }

    private fun index(key: IndexKey, path: String): List<Show> = Http.json {
        val headers = PodcastIndex.headers(key.key, key.secret, Http.AGENT, System.currentTimeMillis() / 1000)
        PodcastIndex.feeds(Http.text(PodcastIndex.BASE + path, headers))
    }

    fun refresh(context: Context, show: Show): Show? {
        val store = Store.get(context)
        val (etag, modified) = store.validators(show.feed)
        val fetched = Http.openIfChanged(show.feed, etag, modified) { FeedParser.parse(Xml.newPullParser(), it, show.feed) }
        if (fetched == null) {
            store.stampRefreshed(show.feed)
            return null
        }
        val feed = fetched.value
        val merged = Show(show.feed, feed.show.title, feed.show.author ?: show.author, feed.show.art ?: show.art, feed.show.categories, feed.show.description ?: show.description, feed.show.serial)
        store.saveFeed(merged, feed.episodes, fetched.etag, fetched.modified)
        return merged
    }

    fun refreshDue(context: Context): Boolean {
        val store = Store.get(context)
        val due = store.subscriptions().filter { System.currentTimeMillis() - store.refreshedAt(it.feed) >= REFRESH_AFTER_MS }
        if (due.isEmpty()) return false
        val pool = Executors.newFixedThreadPool(REFRESH_THREADS)
        try {
            val saved = due.map { show ->
                pool.submit(Callable {
                    try {
                        refresh(context, show) != null
                    } catch (e: IOException) {
                        false
                    }
                })
            }
            return saved.map { it.get() }.any { it }
        } finally {
            pool.shutdown()
        }
    }

    fun isDue(context: Context, feed: String): Boolean =
        System.currentTimeMillis() - Store.get(context).refreshedAt(feed) >= REFRESH_AFTER_MS

    fun setSubscribed(context: Context, show: Show, subscribed: Boolean) {
        val store = Store.get(context)
        store.setSubscribed(show, subscribed)
        if (Accounts.gpodder(context) != null) store.addChange(show.feed, subscribed)
    }

    fun markPlayed(context: Context, episodes: List<Episode>, finished: Boolean) {
        val store = Store.get(context)
        val atMs = System.currentTimeMillis()
        store.markPlayed(episodes, finished, atMs)
        if (Accounts.gpodder(context) == null) return
        episodes.mapNotNull { markPlay(it, finished, atMs) }.forEach { store.addPlay(it) }
    }

    fun recordPlay(context: Context, episode: Episode, positionMs: Long, finished: Boolean, durationMs: Long) {
        if (Accounts.gpodder(context) == null) return
        val total = durationMs / 1000
        val position = if (finished && total > 0) total else positionMs / 1000
        Store.get(context).addPlay(Play(episode.feed, episode.audio, position, total, System.currentTimeMillis()))
    }

    @Synchronized
    fun sync(context: Context): Boolean {
        val account = Accounts.gpodder(context) ?: return false
        try {
            val changed = GpodderSync(Accounts.syncStore(context), calls(account)).run()
            Accounts.setSyncProblem(context, null)
            return changed
        } catch (e: IOException) {
            Accounts.setSyncProblem(context, e.message ?: e.javaClass.simpleName)
            throw e
        }
    }

    private fun calls(account: GpodderAccount): GpodderCalls = object : GpodderCalls {
        private val auth = mapOf(
            "Authorization" to "Basic " + Base64.encodeToString((account.user + ":" + account.password).toByteArray(), Base64.NO_WRAP)
        )
        private val user = Http.encode(account.user)
        private val device = Http.encode(account.device)

        override fun allSubscriptions(): List<Show> =
            Http.open(account.server + "/subscriptions/$user.opml", auth) { Opml.parse(Xml.newPullParser(), it) }

        override fun changes(since: Long): RemoteChanges = Http.json {
            GpodderJson.changes(Http.text(account.server + "/api/2/subscriptions/$user/$device.json?since=$since", auth))
        }

        override fun upload(add: List<String>, remove: List<String>): UploadResult = Http.json {
            GpodderJson.uploadResult(
                Http.text(account.server + "/api/2/subscriptions/$user/$device.json", auth, GpodderJson.uploadBody(add, remove))
            )
        }

        override fun plays(since: Long): RemotePlays = Http.json {
            GpodderJson.plays(Http.text(account.server + "/api/2/episodes/$user.json?since=$since", auth))
        }

        override fun uploadPlays(plays: List<Play>) {
            Http.text(account.server + "/api/2/episodes/$user.json", auth, GpodderJson.playsBody(plays, account.device))
        }
    }

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(SPEED_PREFS, Context.MODE_PRIVATE)

    fun speed(context: Context): Float = Speeds.valid(prefs(context).getFloat(KEY_SPEED, 1.0f))

    fun setSpeed(context: Context, speed: Float) {
        prefs(context).edit().putFloat(KEY_SPEED, speed).apply()
    }

    fun showSpeed(context: Context, feed: String): Float? = Store.get(context).showSpeed(feed)

    fun setShowSpeed(context: Context, feed: String, speed: Float) = Store.get(context).setShowSpeed(feed, speed)

    fun skipSilence(context: Context): Boolean = prefs(context).getBoolean(KEY_SKIP_SILENCE, false)

    fun setSkipSilence(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_SKIP_SILENCE, on).apply()
    }
}
