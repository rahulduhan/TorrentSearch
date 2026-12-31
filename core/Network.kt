package io.github.rahulduhan.torrentsearch

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.GZIPInputStream

// Both platforms use the same bounded reader. Limit the decoded size, even for gzip.
fun requestBytes(url: String, limit: Int, json: String? = null, follow: Boolean = true): ByteArray {
    require(http(url))
    val uri = URI(url)
    val connection = uri.toURL().openConnection() as HttpURLConnection
    try {
        connection.instanceFollowRedirects = follow
        connection.connectTimeout = 9_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", "TorrentSearch/1.0")
        connection.setRequestProperty("Accept-Encoding", "gzip")
        if (uri.host in listOf("eztvx.to", "eztv.unblockninja.st")) {
            connection.setRequestProperty("Cookie", "layout=def_wlinks")
        }
        if (json != null) {
            connection.instanceFollowRedirects = false
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(json.toByteArray()) }
        }
        val code = connection.responseCode
        check(code == 200) { "HTTP $code" }
        return connection.inputStream.buffered().use { input ->
            input.mark(2)
            val gzip = input.read() == 31 && input.read() == 139
            input.reset()
            val stream = if (gzip) GZIPInputStream(input) else input
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while (true) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException()
                val n = stream.read(buffer)
                if (n < 0) break
                check(output.size() + n <= limit) { "Provider response too large" }
                output.write(buffer, 0, n)
            }
            output.toByteArray()
        }
    } finally {
        connection.disconnect()
    }
}

fun fetch(url: String): String = requestBytes(url, 32 * 1024 * 1024).toString(Charsets.UTF_8)
