package io.github.machtvapps.machtunes.ui

import android.app.Activity
import android.content.Intent
import io.github.machtvapps.machtunes.home.MainActivity

object Shell {
    const val EXTRA_GO = "go"
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"

    fun parse(extra: String?): String? = extra?.takeIf { it == HOME || it == LIBRARY || it == SETTINGS }

    fun go(activity: Activity, where: String) {
        activity.startActivity(Intent(activity, MainActivity::class.java).putExtra(EXTRA_GO, where))
    }
}
