package io.github.machtvapps.machtunes.radio

import java.util.Locale
import org.json.JSONArray

import org.json.JSONObject

data class Station(
    val uuid: String,
    val name: String,
    val url: String,
    val favicon: String?,
    val hls: Boolean,
    val detail: String? = null,
    val country: String? = null,
    val codec: String? = null,
    val bitrate: Int = 0
) {
    companion object {
        fun fromJson(json: JSONObject): Station? {
            if (json.optInt("lastcheckok", 1) == 0) return null
            val uuid = json.optString("stationuuid").trim()
            val name = json.optString("name").trim()
            val url = json.optString("url_resolved").trim().ifEmpty { json.optString("url").trim() }
            if (uuid.isEmpty() || name.isEmpty()) return null
            if (!url.startsWith("http://") && !url.startsWith("https://")) return null
            val favicon = json.optString("favicon").trim()
            val code = json.optString("countrycode").trim()
            return Station(
                uuid, name, url, favicon.ifEmpty { null }, json.optInt("hls", 0) == 1, detail(json, name),
                if (code.isEmpty()) null else runCatching { Locale.Builder().setRegion(code).build().displayCountry }.getOrNull()?.ifEmpty { null },

                json.optString("codec").trim().ifEmpty { null },
                json.optInt("bitrate")
            )
        }

        fun detail(json: JSONObject, name: String): String? {
            val tags = json.optString("tags").split(',').map { it.trim() }
                .filter { it.isNotEmpty() && !name.contains(it.substringBefore(' '), ignoreCase = true) }.take(2)
            if (tags.isNotEmpty()) return tags.joinToString(" · ") { tag -> tag.replaceFirstChar { it.uppercase() } }
            return json.optString("state").trim().ifEmpty { null }
        }

        fun parseList(text: String): List<Station> {
            val array = JSONArray(text)
            return parse((0 until array.length()).mapNotNull { array.optJSONObject(it) })
        }

        fun parse(listed: List<JSONObject>): List<Station> {
            val stations = ArrayList<Station>()
            val seen = HashSet<String>()
            for (json in listed) {
                val station = fromJson(json) ?: continue
                if (seen.add(station.uuid)) stations.add(station)
            }
            return stations
        }
    }
}
