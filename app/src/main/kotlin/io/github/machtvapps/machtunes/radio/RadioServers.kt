package io.github.machtvapps.machtunes.radio

import java.io.IOException
import java.net.InetAddress

class RadioServers(
    private val lookup: () -> List<String>,
    private val shuffle: (List<String>) -> List<String> = { it.shuffled() }
) {
    private var hosts: List<String> = emptyList()

    fun <T> request(call: (String) -> T): T {
        var failure = IOException("No radio directory server was found")
        for (host in ordered()) {
            try {
                val result = call(host)
                prefer(host)
                return result
            } catch (e: IOException) {
                failure = e
            }
        }
        forget()
        throw failure
    }

    @Synchronized
    private fun ordered(): List<String> {
        if (hosts.isEmpty()) hosts = shuffle(lookup().distinct())
        return hosts
    }

    @Synchronized
    private fun prefer(host: String) {
        if (hosts.firstOrNull() != host && host in hosts) hosts = listOf(host) + hosts.filter { it != host }
    }

    @Synchronized
    private fun forget() {
        hosts = emptyList()
    }

    companion object {
        private const val ALL = "all.api.radio-browser.info"
        private const val SUFFIX = ".api.radio-browser.info"

        fun dnsLookup(): List<String> =
            InetAddress.getAllByName(ALL).map { it.canonicalHostName }.filter { it.endsWith(SUFFIX) && it != ALL }
    }
}
