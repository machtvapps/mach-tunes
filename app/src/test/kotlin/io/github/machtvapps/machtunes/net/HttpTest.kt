package io.github.machtvapps.machtunes.net

import java.net.ServerSocket
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class HttpTest {
    private class Request(val path: String, val headers: Map<String, String>)

    private lateinit var server: ServerSocket
    private var answer: (Request) -> String = { "HTTP/1.1 500 Nope\r\nContent-Length: 0\r\n\r\n" }

    private val port: Int get() = server.localPort

    @Before
    fun start() {
        server = ServerSocket(0)
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (e: Exception) {
                    break
                }
                socket.use {
                    val reader = it.getInputStream().bufferedReader()
                    val path = reader.readLine().orEmpty().split(" ").getOrElse(1) { "" }
                    val headers = HashMap<String, String>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        headers[line.substringBefore(':').trim().lowercase()] = line.substringAfter(':').trim()
                    }
                    it.getOutputStream().write(answer(Request(path, headers)).toByteArray())
                    it.getOutputStream().flush()
                }
            }
        }
    }

    @After
    fun stop() {
        server.close()
    }

    private fun ok(body: String, extra: String = "") = "HTTP/1.1 200 OK\r\n${extra}Content-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"

    private val notModified = "HTTP/1.1 304 Not Modified\r\nConnection: close\r\n\r\n"

    @Test
    fun aMatchingEtagReturnsNothing() {
        answer = { if (it.headers["if-none-match"] == "\"v1\"") notModified else ok("fresh") }
        assertNull(Http.openIfChanged("http://localhost:$port/feed", "\"v1\"", null) { it.bufferedReader().readText() })
    }

    @Test
    fun aFreshAnswerCarriesItsValidators() {
        answer = { ok("fresh", "ETag: \"v2\"\r\nLast-Modified: Fri, 04 Dec 2026 10:00:00 GMT\r\n") }
        val changed = Http.openIfChanged("http://localhost:$port/feed", "\"v1\"", null) { it.bufferedReader().readText() }
        assertEquals("fresh", changed?.value)
        assertEquals("\"v2\"", changed?.etag)
        assertEquals("Fri, 04 Dec 2026 10:00:00 GMT", changed?.modified)
    }

    @Test
    fun aServerWithoutValidatorsStillAnswers() {
        answer = { ok("plain") }
        val changed = Http.openIfChanged("http://localhost:$port/feed", null, null) { it.bufferedReader().readText() }
        assertEquals("plain", changed?.value)
        assertNull(changed?.etag)
        assertNull(changed?.modified)
    }

    @Test
    fun aRedirectToAnotherHostWithAnEtagIsFollowed() {
        answer = {
            if (it.headers["host"].orEmpty().startsWith("localhost")) {
                "HTTP/1.1 301 Moved\r\nLocation: http://127.0.0.1:$port/feed\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            } else if (it.headers["if-none-match"] == "\"v1\"") {
                notModified
            } else {
                ok("fresh")
            }
        }
        assertNull(Http.openIfChanged("http://localhost:$port/feed", "\"v1\"", null) { it.bufferedReader().readText() })
    }
}
