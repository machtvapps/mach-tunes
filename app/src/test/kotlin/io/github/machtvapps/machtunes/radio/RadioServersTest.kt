package io.github.machtvapps.machtunes.radio

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class RadioServersTest {
    private var lookups = 0

    private fun servers(vararg hosts: String) = RadioServers(
        lookup = {
            lookups++
            hosts.toList()
        },
        shuffle = { it }
    )

    @Test
    fun usesTheFirstServerThatAnswers() {
        val tried = ArrayList<String>()
        val result = servers("a", "b", "c").request { host ->
            tried.add(host)
            if (host == "a") throw IOException("down")
            "from $host"
        }
        assertEquals("from b", result)
        assertEquals(listOf("a", "b"), tried)
    }

    @Test
    fun keepsUsingTheServerThatAnswered() {
        val servers = servers("a", "b")
        servers.request { host -> if (host == "a") throw IOException("down") else host }
        val tried = ArrayList<String>()
        servers.request { host ->
            tried.add(host)
            host
        }
        assertEquals(listOf("b"), tried)
        assertEquals(1, lookups)
    }

    @Test
    fun failsWithTheLastErrorWhenEveryServerFails() {
        try {
            servers("a", "b").request<String> { host -> throw IOException("$host is down") }
            fail("expected a failure")
        } catch (e: IOException) {
            assertEquals("b is down", e.message)
        }
    }

    @Test
    fun looksTheServersUpAgainAfterEveryServerFailed() {
        val servers = servers("a")
        try {
            servers.request<String> { throw IOException("down") }
            fail("expected a failure")
        } catch (e: IOException) {
            assertEquals("down", e.message)
        }
        assertEquals("a", servers.request { it })
        assertEquals(2, lookups)
    }

    @Test
    fun failsCleanlyWhenNoServerIsFound() {
        try {
            servers().request { it }
            fail("expected a failure")
        } catch (e: IOException) {
            assertEquals("No radio directory server was found", e.message)
        }
    }

    @Test
    fun usesTheShuffledOrder() {
        val servers = RadioServers(lookup = { listOf("a", "b", "c") }, shuffle = { it.reversed() })
        val tried = ArrayList<String>()
        servers.request { host ->
            tried.add(host)
            host
        }
        assertEquals(listOf("c"), tried)
    }
}
