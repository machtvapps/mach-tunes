package io.github.machtvapps.machtunes.radio

import android.content.Context
import java.util.Locale

class Taste(val language: String, val minimum: Int)

object RadioSettings {
    const val WORLDWIDE = ""
    const val ANY_LANGUAGE = ""
    val MINIMUMS = listOf(0, 64, 128)
    private const val PREFS = "machtunes_radio"
    private const val COUNTRY = "country"
    private const val LANGUAGE = "language"
    private const val MINIMUM = "minimum_kbps"
    private const val SHARE = "share_plays"

    fun country(context: Context): String = prefs(context).getString(COUNTRY, null) ?: Locale.getDefault().country

    fun setCountry(context: Context, code: String) {
        prefs(context).edit().putString(COUNTRY, code).apply()
    }

    fun countryName(code: String): String = Locale.Builder().setRegion(code).build().displayCountry

    fun language(context: Context): String = prefs(context).getString(LANGUAGE, ANY_LANGUAGE) ?: ANY_LANGUAGE

    fun setLanguage(context: Context, language: String) {
        prefs(context).edit().putString(LANGUAGE, language).apply()
    }

    fun languageName(language: String): String = language.replaceFirstChar { it.uppercase() }

    fun minimum(context: Context): Int = prefs(context).getInt(MINIMUM, 0)

    fun setMinimum(context: Context, kbps: Int) {
        prefs(context).edit().putInt(MINIMUM, kbps).apply()
    }

    fun sharePlays(context: Context): Boolean = prefs(context).getBoolean(SHARE, true)

    fun setSharePlays(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(SHARE, on).apply()
    }

    fun taste(context: Context): Taste = Taste(language(context), minimum(context))

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
