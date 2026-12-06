package io.github.machtvapps.machtunes.playback

import kotlin.math.pow

fun levelVolume(mode: String, trackGain: Float?, albumGain: Float?): Float {
    val gain = when (mode) {
        "track" -> trackGain ?: albumGain
        "album" -> albumGain ?: trackGain
        else -> null
    } ?: return 1f
    return minOf(1f, 10f.pow(gain / 20f))
}
