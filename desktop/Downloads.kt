package io.github.rahulduhan.torrentsearch

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardOpenOption

fun download(hit: Hit): File {
    val data = verifiedTorrent(hit)
    val dir = File(System.getProperty("user.home"), "Downloads")
    dir.mkdirs()
    val name = hit.title.replace(Regex("""[^\p{L}\p{N} ._()-]"""), "_").trim(' ', '.').take(55).ifBlank { "Download" }
    val file = File(dir, "$name - ${hit.hash.take(8)}.torrent")
    if (file.exists() && file.length() == data.size.toLong() && !Files.isSymbolicLink(file.toPath()) && file.readBytes().contentEquals(data)) return file
    Files.write(file.toPath(), data, StandardOpenOption.CREATE_NEW)
    return file
}
