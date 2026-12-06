package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.home.plainText
import io.github.machtvapps.machtunes.net.Http
import java.security.MessageDigest

import org.json.JSONObject

object PodcastIndex {
    const val BASE = "https://api.podcastindex.org/api/1.0"

    fun authorization(key: String, secret: String, unixTime: Long): String =
        MessageDigest.getInstance("SHA-1").digest((key + secret + unixTime).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun headers(key: String, secret: String, agent: String, unixTime: Long): Map<String, String> = mapOf(
        "User-Agent" to agent,
        "X-Auth-Key" to key,
        "X-Auth-Date" to unixTime.toString(),
        "Authorization" to authorization(key, secret, unixTime)
    )

    fun trendingPath(category: String, language: String, max: Int): String =
        "/podcasts/trending?max=$max" + (if (category.isEmpty()) "" else "&cat=" + Http.encode(category)) +
            (if (language.isEmpty()) "" else "&lang=" + Http.encode(language))

    fun episodes(text: String): List<Episode> {
        val items = JSONObject(text).optJSONArray("items") ?: return emptyList()
        val episodes = ArrayList<Episode>()
        for (index in 0 until items.length()) {
            val json = items.optJSONObject(index) ?: continue
            val audio = json.optString("enclosureUrl").trim()
            val feed = json.optString("feedUrl").trim()
            if (!(audio.startsWith("http://") || audio.startsWith("https://")) || feed.isEmpty()) continue
            val art = json.optString("feedImage").trim().ifEmpty { json.optString("image").trim() }
            episodes.add(
                Episode(
                    feed, json.optString("guid").trim(), json.optString("title").trim(), audio,
                    json.optLong("datePublished") * 1000, json.optLong("duration") * 1000, art.ifEmpty { null },
                    showTitle = json.optString("feedTitle").trim().ifEmpty { null }
                )
            )
        }
        return episodes
    }

    fun categories(text: String): List<String> {
        val feeds = JSONObject(text).optJSONArray("feeds") ?: return emptyList()
        return (0 until feeds.length()).mapNotNull { feeds.optJSONObject(it)?.optString("name")?.trim()?.ifEmpty { null } }
    }

    private fun categories(found: JSONObject?): List<String> {
        if (found == null) return emptyList()
        val keys = found.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }
        return keys.mapNotNull { found.optString(it).trim().ifEmpty { null } }
    }

    fun feeds(text: String): List<Show> {
        val feeds = JSONObject(text).optJSONArray("feeds") ?: return emptyList()
        val shows = ArrayList<Show>()
        val seen = HashSet<String>()
        for (index in 0 until feeds.length()) {
            val json = feeds.optJSONObject(index) ?: continue
            val feed = json.optString("url").trim()
            val title = json.optString("title").trim()
            if (title.isEmpty() || !(feed.startsWith("http://") || feed.startsWith("https://")) || !seen.add(feed)) continue
            val art = json.optString("artwork").trim().ifEmpty { json.optString("image").trim() }
            shows.add(
                Show(
                    feed, title, json.optString("author").trim().ifEmpty { null }, art.ifEmpty { null },
                    categories(json.optJSONObject("categories")), plainText(json.optString("description")),
                    language = json.optString("language").trim().ifEmpty { null }
                )
            )
        }
        return shows
    }
}
