package io.github.rahulduhan.torrentsearch

import java.security.MessageDigest

// Hash the original bencoded info dictionary, without re-encoding its fields.
private class TorrentData(val bytes: ByteArray) {
    var pos = 0
    fun peek() = bytes[pos].toInt().toChar()
    fun readString(): String {
        val start = pos
        while (peek().isDigit()) pos++
        val n = String(bytes, start, pos-start, Charsets.US_ASCII).toInt()
        require(peek() == ':' && n in 0..bytes.size)
        pos++
        val value = if (n == 4) String(bytes, pos, n, Charsets.US_ASCII) else ""
        pos += n
        require(pos<=bytes.size)
        return value
    }
    fun skip(depth: Int) {
        require(depth<64)
        when (peek()) {
            'i' -> { pos++; while (peek() != 'e') pos++; pos++ }
            'd', 'l' -> { pos++; while (peek() != 'e') skip(depth+1); pos++ }
            else -> readString()
        }
    }
    fun hash(): String {
        require(peek() == 'd')
        pos++
        var result = ""
        while (peek() != 'e') {
            val key = readString()
            val start = pos
            skip(0)
            if (key == "info") {
                require(result.isEmpty() && bytes[start].toInt() == 100)
                val digest = MessageDigest.getInstance("SHA-1")
                digest.update(bytes, start, pos-start)
                result = digest.digest().joinToString("") { "%02x".format(it) }
            }
        }
        require(pos == bytes.lastIndex && result.isNotEmpty())
        return result
    }
}

fun infoHash(data: ByteArray) = TorrentData(data).hash()

fun hexHash(hash: String): String {
    if (hash.length == 40) return hash.lowercase()
    val bits = hash.uppercase().map { "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".indexOf(it).toString(2).padStart(5, '0') }.joinToString("")
    return bits.chunked(4).joinToString("") { it.toInt(2).toString(16) }
}

fun Hit.downloadUrl() = file.ifEmpty { "https://itorrents.net/torrent/"+hexHash(hash).uppercase()+".torrent" }

fun verifiedTorrent(hit: Hit): ByteArray {
    val data = requestBytes(hit.downloadUrl(), 16 * 1024 * 1024)
    check(runCatching { infoHash(data) }.getOrNull() == hexHash(hit.hash)) {
        "Torrent metadata did not match. Try the magnet link."
    }
    return data
}
