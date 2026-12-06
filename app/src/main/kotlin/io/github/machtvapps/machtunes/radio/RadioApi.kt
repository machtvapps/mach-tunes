package io.github.machtvapps.machtunes.radio

import io.github.machtvapps.machtunes.library.Option
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Collator
import java.util.Locale
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class Found(val stations: List<Station>, val raw: Int)

class RadioApi(private val servers: RadioServers, private val agent: String, private val taste: () -> Taste) {

    fun popular(limit: Int, offset: Int = 0): Found = search(limit, CLICKS, taste().language, "offset" to offset.toString())

    fun country(code: String, limit: Int, offset: Int = 0): Found =
        search(limit, CLICKS, taste().language, "countrycode" to code, "offset" to offset.toString())

    fun voted(code: String, limit: Int, offset: Int = 0): Found =
        search(limit, VOTES, taste().language, *filters("countrycode" to code, "offset" to offset.toString()))

    fun tag(tag: String, country: String, limit: Int, offset: Int = 0): Found =
        search(limit, CLICKS, taste().language, *filters("tag" to tag, "tagExact" to "true", "countrycode" to country, "offset" to offset.toString()))

    fun find(name: String, country: String, tag: String, language: String, limit: Int, offset: Int): Found =
        search(limit, CLICKS, language, *narrowed(name, country, tag), "offset" to offset.toString())

    fun named(name: String, limit: Int): Found = search(limit, CLICKS, "", "name" to name)

    fun languages(): List<Option> =
        byName(languages(get("/json/languages?order=stationcount&reverse=true&hidebroken=true")).take(LANGUAGES), Locale.getDefault())

    fun countries(): List<Option> =
        localised(options(get("/json/countries?order=stationcount&reverse=true&hidebroken=true"), "iso_3166_1"), Locale.getDefault())

    fun byUuid(uuids: List<String>): List<Station> {
        val text = get(byUuidPath(uuids))
        try {
            return Station.parseList(text)
        } catch (e: JSONException) {
            throw IOException("The radio directory sent an answer that could not be read", e)
        }
    }

    fun click(uuid: String) {
        get("/json/url/" + encode(uuid))
    }

    private fun search(limit: Int, order: String, language: String, vararg filters: Pair<String, String>): Found {
        val query = (filters.toList() + filters("language" to language) + listOf(
            "hidebroken" to "true",
            "order" to order,
            "reverse" to "true",
            "limit" to limit.toString()
        )).joinToString("&") { (key, value) -> key + "=" + encode(value) }
        val text = get("/json/stations/search?$query")
        try {
            return kept(text, language, taste().minimum)
        } catch (e: JSONException) {
            throw IOException("The radio directory sent an answer that could not be read", e)
        }
    }

    private fun get(path: String): String = servers.request { host ->
        val connection = URL("https://$host$path").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", agent)
            if (connection.responseCode != 200) throw IOException("Radio directory answered " + connection.responseCode)
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 12_000
        private const val CLICKS = "clickcount"
        private const val VOTES = "votes"
        private const val LANGUAGES = 40

        fun byUuidPath(uuids: List<String>): String = "/json/stations/byuuid?uuids=" + uuids.joinToString(",") { encode(it) }

        fun filters(vararg pairs: Pair<String, String>): Array<Pair<String, String>> = pairs.filter { it.second.isNotEmpty() }.toTypedArray()

        fun narrowed(name: String, country: String, tag: String): Array<Pair<String, String>> = filters(
            "name" to name,
            "countrycode" to country,
            "tag" to tag,
            "tagExact" to if (tag.isEmpty()) "" else "true"
        )

        fun kept(text: String, language: String, minimum: Int): Found {
            val array = JSONArray(text)
            val listed = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            return Found(Station.parse(listed.filter { speaks(it.optString("language"), language) && meets(it.optInt("bitrate"), minimum) }), listed.size)
        }

        fun speaks(listed: String, language: String): Boolean {
            if (language.isEmpty()) return true
            val word = " " + language.lowercase(Locale.ROOT) + " "
            return listed.split(',').any { (" " + it.trim().lowercase(Locale.ROOT) + " ").contains(word) }
        }

        fun meets(bitrate: Int, minimum: Int): Boolean = bitrate == 0 || bitrate >= minimum

        fun localised(countries: List<Option>, locale: Locale): List<Option> = byName(
            countries.groupBy { it.key.uppercase(Locale.ROOT) }.map { (code, listed) ->
                Option(code, Locale.Builder().setRegion(code).build().getDisplayCountry(locale), listed.sumOf { it.count })
            },
            locale
        )

        private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        fun byName(options: List<Option>, locale: Locale): List<Option> = options.sortedWith(compareBy(Collator.getInstance(locale)) { it.name })

        fun languages(text: String): List<Option> =
            try {
                val array = JSONArray(text)
                (0 until array.length()).mapNotNull { index ->
                    val json = array.optJSONObject(index) ?: return@mapNotNull null
                    val name = json.optString("name").trim()
                    if (name.isEmpty() || json.isNull("iso_639") || json.optString("iso_639").isBlank()) null
                    else Option(name, name.replaceFirstChar { it.uppercase() }, json.optInt("stationcount"))
                }
            } catch (e: JSONException) {
                throw IOException("The radio directory sent an answer that could not be read", e)
            }

        fun options(text: String, key: String): List<Option> =
            try {
                val array = JSONArray(text)
                (0 until array.length()).mapNotNull { index ->
                    val json = array.optJSONObject(index) ?: return@mapNotNull null
                    val id = json.optString(key).trim()
                    val name = json.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) null else Option(id, name, json.optInt("stationcount"))
                }
            } catch (e: JSONException) {
                throw IOException("The radio directory sent an answer that could not be read", e)
            }
    }
}
