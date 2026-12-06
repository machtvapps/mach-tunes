package io.github.machtvapps.machtunes.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import android.util.Xml
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.home.MainActivity
import io.github.machtvapps.machtunes.podcast.Opml
import io.github.machtvapps.machtunes.ui.Icons
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.PanelView
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread

object FolderListing {
    class Listing(val folders: List<String>, val files: List<String>)

    fun of(names: List<Pair<String, Boolean>>): Listing {
        val shown = names.filter { !it.first.startsWith(".") }
        val folders = shown.filter { it.second }.map { it.first }.sortedBy { it.lowercase() }
        val files = shown.filter { !it.second && isSubscriptions(it.first) }.map { it.first }.sortedBy { it.lowercase() }
        return Listing(folders, files)
    }

    fun isSubscriptions(name: String): Boolean = name.lowercase().let { it.endsWith(".opml") || it.endsWith(".xml") }
}

object ImportPages {
    const val REQUEST_STORAGE = 41

    fun root(activity: MainActivity): PanelPage {
        val usable = granted(activity) || canAsk(activity)
        return PanelPage(
            activity.getString(R.string.settings_import),
            activity.getString(if (usable) R.string.import_how else R.string.import_how_no_browser),
            null
        ) {
            when {
                granted(activity) -> roots(activity).map { (label, folder) -> folderItem(activity, label, folder) }
                canAsk(activity) -> listOf(PanelItem(activity.getString(R.string.import_allow)) { ask(activity) })
                else -> emptyList()
            }
        }
    }

    private fun granted(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private fun accessScreen(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < 30) return null
        val forApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + context.packageName))
        val forAll = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        return listOf(forApp, forAll).firstOrNull { it.resolveActivity(context.packageManager) != null }
    }

    private fun canAsk(context: Context): Boolean = Build.VERSION.SDK_INT < 30 || accessScreen(context) != null

    private fun ask(activity: MainActivity) {
        val screen = accessScreen(activity)
        if (screen != null) {
            activity.startActivity(screen)
        } else {
            activity.requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQUEST_STORAGE)
        }
    }

    private fun roots(context: Context): List<Pair<String, File>> {
        val storage = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        val roots = ArrayList<Pair<String, File>>()
        for (volume in storage.storageVolumes) {
            val state = volume.state
            if (state != Environment.MEDIA_MOUNTED && state != Environment.MEDIA_MOUNTED_READ_ONLY) continue
            val folder = if (volume.isPrimary) Environment.getExternalStorageDirectory() else volume.uuid?.let { File("/storage/$it") }
            if (folder != null) roots.add(volume.getDescription(context) to folder)
        }
        return roots
    }

    private fun folderItem(activity: MainActivity, label: String, folder: File): PanelItem =
        PanelItem(label, value = { Icons.CHEVRON }) { panel -> panel.push(folder(activity, label, folder)) }

    private fun folder(activity: MainActivity, label: String, folder: File): PanelPage {
        val listing = FolderListing.of(folder.listFiles().orEmpty().map { it.name to it.isDirectory })
        val items = listing.folders.map { folderItem(activity, it, File(folder, it)) } +
            listing.files.map { name -> PanelItem(name) { panel -> open(activity, panel, File(folder, name)) } }
        return if (items.isEmpty()) PanelPage(label, text = activity.getString(R.string.import_empty_folder)) else PanelPage(label, items)
    }

    private fun open(activity: MainActivity, panel: PanelView, file: File) {
        thread {
            val found = try {
                file.inputStream().use { Opml.parse(Xml.newPullParser(), it) }
            } catch (e: IOException) {
                emptyList()
            }
            activity.runOnUiThread { if (!activity.isDestroyed) panel.push(activity.importPage(found)) }
        }
    }
}
