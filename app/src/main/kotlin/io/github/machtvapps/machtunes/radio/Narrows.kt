package io.github.machtvapps.machtunes.radio

import android.content.Context
import io.github.machtvapps.machtunes.library.Option
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class Narrow(val kind: String, val key: String, val name: String)

object Narrows {
    const val COUNTRY = "country"
    const val GENRE = "genre"
    const val LANGUAGE = "language"
    private const val PREFS = "machtunes_radio"
    private const val KEY = "favourite_filters"

    fun all(context: Context): List<Narrow> = parse(prefs(context).getString(KEY, null))

    fun keys(context: Context, kind: String): List<String> = all(context).filter { it.kind == kind }.map { it.key }

    fun has(context: Context, kind: String, key: String): Boolean = all(context).any { it.kind == kind && it.key == key }

    fun set(context: Context, narrow: Narrow, favourite: Boolean) {
        prefs(context).edit().putString(KEY, pack(changed(all(context), narrow, favourite))).apply()
    }

    fun changed(held: List<Narrow>, narrow: Narrow, favourite: Boolean): List<Narrow> {
        val others = held.filterNot { it.kind == narrow.kind && it.key == narrow.key }
        return if (favourite) others + narrow else others
    }

    fun first(options: List<Option>, keys: List<String>): List<Option> =
        options.filter { it.key in keys }.sortedBy { keys.indexOf(it.key) } + options.filterNot { it.key in keys }

    fun pack(narrows: List<Narrow>): String {
        val array = JSONArray()
        for (narrow in narrows) array.put(JSONObject().put("kind", narrow.kind).put("key", narrow.key).put("name", narrow.name))
        return array.toString()
    }

    fun parse(text: String?): List<Narrow> {
        if (text == null) return emptyList()
        return try {
            val array = JSONArray(text)
            (0 until array.length()).map { place ->
                val json = array.getJSONObject(place)
                Narrow(json.getString("kind"), json.getString("key"), json.getString("name"))
            }
        } catch (e: JSONException) {
            emptyList()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
