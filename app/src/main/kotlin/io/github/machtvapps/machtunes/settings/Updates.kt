package io.github.machtvapps.machtunes.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.github.machtvapps.machtunes.net.Http
import java.io.File
import org.json.JSONObject

class Release(val version: String, val apk: String?, val notes: String)

object Updates {
    const val REPOSITORY = "github.com/machtvapps/mach-tunes"
    const val APK_NAME = "mach-tunes-universal-release.apk"
    private const val LATEST = "https://api.github.com/repos/machtvapps/mach-tunes/releases/latest"

    fun parse(text: String): Release {
        val json = JSONObject(text)
        val assets = json.optJSONArray("assets")
        var apk: String? = null
        if (assets != null) {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                if (asset.optString("name") == APK_NAME) apk = asset.optString("browser_download_url").ifEmpty { null }
            }
        }
        return Release(json.getString("tag_name"), apk, json.optString("body").trim())
    }

    fun isNewer(version: String, installed: String): Boolean {
        val a = numbers(version)
        val b = numbers(installed)
        for (index in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(index) { 0 }
            val y = b.getOrElse(index) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun numbers(version: String): List<Int> = version.trim().removePrefix("v").split('.', '-').mapNotNull { it.toIntOrNull() }

    fun latest(): Release = Http.json { parse(Http.text(LATEST, mapOf("Accept" to "application/vnd.github+json"))) }

    fun download(context: Context, address: String): File {
        val file = File(context.cacheDir, "updates/$APK_NAME")
        file.parentFile?.mkdirs()
        Http.open(address) { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    fun mayInstall(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun install(activity: Activity, file: File): Boolean {
        val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", file)
        return open(
            activity,
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    fun askToAllow(activity: Activity): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            open(activity, Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName)))

    private fun open(activity: Activity, intent: Intent): Boolean =
        try {
            activity.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
}
