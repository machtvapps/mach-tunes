package io.github.machtvapps.machtunes.music

import android.content.Context
import android.content.SharedPreferences
import io.github.machtvapps.machtunes.home.HomeChannels

object MusicSettings {
    private const val PREFS = "machtunes_music"
    private const val QUALITY = "quality"
    const val LEVELLING = "levelling"
    private const val FOLDER = "folder"
    const val OFF = "off"
    const val TRACK = "track"
    const val ALBUM = "album"
    val QUALITIES = listOf(0, 320, 192, 128)

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun quality(context: Context): Int = prefs(context).getInt(QUALITY, 0)

    fun setQuality(context: Context, kbps: Int) {
        prefs(context).edit().putInt(QUALITY, kbps).apply()
        Music.forget()
    }

    fun canChooseLibrary(folders: Int, chosen: String?): Boolean = folders > 1 || chosen != null

    fun folder(context: Context): String? = prefs(context).getString(FOLDER, null)

    fun setFolder(context: Context, id: String?) {
        prefs(context).edit().putString(FOLDER, id).apply()
        Music.forget()
        HomeChannels.musicChanged(context)
    }

    fun levelling(context: Context): String = prefs(context).getString(LEVELLING, ALBUM) ?: ALBUM

    fun setLevelling(context: Context, mode: String) {
        prefs(context).edit().putString(LEVELLING, mode).apply()
    }
}
