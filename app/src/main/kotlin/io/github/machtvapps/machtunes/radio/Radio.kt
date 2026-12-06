package io.github.machtvapps.machtunes.radio

import android.content.Context
import io.github.machtvapps.machtunes.BuildConfig
import java.util.concurrent.ConcurrentHashMap

object Radio {
    private lateinit var app: Context
    val api = RadioApi(RadioServers(RadioServers::dnsLookup), "MachTunes/" + BuildConfig.VERSION_NAME) { RadioSettings.taste(app) }

    fun prepare(context: Context) {
        app = context.applicationContext
    }

    private val known = ConcurrentHashMap<String, Station>()

    fun remember(stations: List<Station>): List<Station> {
        stations.forEach { known[it.uuid] = it }
        return stations
    }

    fun station(uuid: String): Station? = known[uuid]
}
