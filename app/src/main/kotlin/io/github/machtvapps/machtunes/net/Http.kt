package io.github.machtvapps.machtunes.net

import io.github.machtvapps.machtunes.BuildConfig
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import org.json.JSONException

class HttpStatus(val code: Int, message: String) : IOException(message)

class Changed<T>(val value: T, val etag: String?, val modified: String?)

object Http {
    const val AGENT = "MachTunes/" + BuildConfig.VERSION_NAME
    private const val TIMEOUT_MS = 15_000

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    fun <T> json(read: () -> T): T =
        try {
            read()
        } catch (e: JSONException) {
            throw IOException("The server sent an answer that could not be read", e)
        }

    fun text(address: String, headers: Map<String, String> = emptyMap(), body: String? = null): String =
        open(address, headers, body) { it.bufferedReader().readText() }

    fun <T> open(
        address: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        credentials: Boolean = headers.isNotEmpty(),
        read: (InputStream) -> T
    ): T = request(address, headers, body, credentials) { it.inputStream.use(read) } ?: throw HttpStatus(304, "The address answered 304")

    fun <T> openIfChanged(address: String, etag: String?, modified: String?, read: (InputStream) -> T): Changed<T>? {
        val headers = HashMap<String, String>()
        if (etag != null) headers["If-None-Match"] = etag
        if (modified != null) headers["If-Modified-Since"] = modified
        return request(address, headers, null, false) { connection ->
            Changed(connection.inputStream.use(read), connection.getHeaderField("ETag"), connection.getHeaderField("Last-Modified"))
        }
    }

    private fun <T> request(address: String, headers: Map<String, String>, body: String?, credentials: Boolean, read: (HttpURLConnection) -> T): T? {
        var url = address
        repeat(6) {
            if (!url.startsWith("http://") && !url.startsWith("https://")) throw IOException("The address is not a web address")
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", AGENT)
                headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = connection.responseCode
                if (code == 304) return null
                if (code in 300..399 && body == null) {
                    val next = connection.getHeaderField("Location") ?: throw IOException("The address redirected nowhere")
                    val target = URL(URL(url), next)
                    if (credentials && target.host != URL(url).host) throw IOException("The server redirected to another site")
                    url = target.toString()
                    return@repeat
                }
                if (code == 401 || code == 403) throw HttpStatus(code, "The server refused the sign-in details")
                if (code != 200) throw HttpStatus(code, "The address answered $code")
                return read(connection)
            } catch (e: SocketTimeoutException) {
                throw IOException("The server took too long to answer", e)
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("The address redirected too many times")
    }
}
