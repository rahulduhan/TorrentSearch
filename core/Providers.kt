package io.github.rahulduhan.torrentsearch

import com.google.gson.*
import org.jsoup.Jsoup
import java.net.*

import java.time.*
import java.util.Locale

val sources = listOf("Internet Archive", "Nyaa", "The Pirate Bay", "Knaben", "Torrents CSV", "YTS", "AnimeTosho", "Academic Torrents", "EZTV")+newSources+"BangumiMoe"+mirrors.keys
val categories = arrayOf("All categories", "Anime", "Apps", "Books", "Games", "Movies", "Music", "Series", "Other", "Adult")

fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

fun http(s: String) = runCatching { URI(s).let { it.scheme in listOf("https", "http") && it.host != null && it.userInfo == null } }.getOrDefault(false)

fun JsonObject.str(k: String): String {
    val v = get(k) ?: return ""
    return when {
        v.isJsonPrimitive -> v.asString
        v.isJsonArray -> v.asJsonArray.firstOrNull()?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        else -> ""
    }
}

fun date(sec: String) = sec.toLongOrNull()?.let { Instant.ofEpochSecond(it).toString().take(10) } ?: ""
val validHash = Regex("(?i)(?:[a-f0-9]{40}|[a-z2-7]{32})")
val explicit = Regex("""(?i)\b(xxx|porn\w*|nsfw|hentai|adult|erotica|18plus)\b|18\+""")

data class Hit(val title: String, val hash: String, val bytes: Long, val seeds: Int, val peers: Int,
               val day: String, val cat: String, val source: String, val page: String, val file: String = "", val note: String = "", val movieId: Long = 0) {
    fun key() = hash.ifEmpty { page }
    fun valid() = title.isNotBlank() && ((validHash.matches(hash) && hash.any { it != '0' }) || (hash.isEmpty() && source in mirrors && page.startsWith(base(source)))) &&
        (if (source == INDEXER) page.isEmpty() && file.isEmpty() else
            source in sources && http(page) && (file.isEmpty() || http(file))) && cat in categories && day.length<=10 && note.length<=20000
    fun allowed(safe: Boolean) = !safe || (cat != "Adult" && !explicit.containsMatchIn(title))
    fun magnet() = "magnet:?xt=urn:btih:$hash&dn="+enc(title)
    fun size(): String {
        if (bytes<0) return "—"
        var n = bytes.toDouble()
        var i = 0
        while (n>=1024 && i<5) { n/=1024; i++ }
        return "%.1f %s".format(Locale.US, n, listOf("B", "KiB", "MiB", "GiB", "TiB", "PiB")[i])
    }
}

fun sizeOf(s: String): Long {
    val units = listOf("b", "kib", "mib", "gib", "tib")
    val i = units.indexOf(s.substringAfter(' ').lowercase())
    if (i<0) return -1
    return s.substringBefore(' ').toDoubleOrNull()?.let { (it*(1L shl (10*i))).toLong() } ?: -1
}

fun archive(body: String) = JsonParser.parseString(body).asJsonObject["response"].asJsonObject["docs"].asJsonArray.map {
    val o = it.asJsonObject
    val id = enc(o.str("identifier"))
    val cat = mapOf("texts" to "Books", "movies" to "Movies", "software" to "Apps", "audio" to "Music")[o.str("mediatype")] ?: "Other"
    Hit(o.str("title"), o.str("btih").lowercase(), o.str("item_size").toLongOrNull() ?: -1, -1, -1,
        o.str("publicdate").take(10), cat, sources[0], "https://archive.org/details/$id",
        "https://archive.org/download/$id/${id}_archive.torrent", Jsoup.parse(o.str("description")).text().take(8000))
}.filter { it.valid() }

fun bay(body: String) = JsonParser.parseString(body).asJsonArray.map {
    val o = it.asJsonObject
    fun num(s: String) = o.str(s).toIntOrNull() ?: -1
    val cat = when (num("category")) {
        205, 208, 212 -> "Series"
        in 200..299 -> "Movies"
        101, 104 -> "Music"
        102, 601, 602 -> "Books"
        in 300..399 -> "Apps"
        in 400..499 -> "Games"
        in 500..599 -> "Adult"
        else -> "Other"
    }
    Hit(o.str("name"), o.str("info_hash").lowercase(), o.str("size").toLongOrNull() ?: -1, num("seeders"), num("leechers"),
        date(o.str("added")), cat, sources[2], "https://thepiratebay.org/description.php?id="+enc(o.str("id")), note = o.str("username").let { if (it.isBlank()) "" else "Uploaded by $it" })
}.filter { it.valid() }

fun nyaa(body: String): List<Hit> {
    val doc = Jsoup.parse(body, "https://nyaa.si/")
    check(doc.select("table.torrent-list").isNotEmpty() || doc.text().contains("No results", true)) { "Unexpected page" }
    return doc.select("table.torrent-list tbody tr").mapNotNull { row ->
        val c = row.select("td")
        if (c.size<7) return@mapNotNull null
        val a = c[1].select("a[href^=/view/]").last() ?: return@mapNotNull null
        val h = c[2].select("a[href^=magnet]").attr("href").substringAfter("btih:", "").substringBefore('&')
        val code = c[0].select("a").attr("href").substringAfter("c=").take(3)
        val cat = if (code == "6_2") "Games" else mapOf('1' to "Anime", '2' to "Music", '3' to "Books", '4' to "Series", '6' to "Apps")[code.firstOrNull()] ?: "Other"
        Hit(a.text(), h.lowercase(), sizeOf(c[3].text()), c[5].text().toIntOrNull() ?: -1, c[6].text().toIntOrNull() ?: -1,
            c[4].text().take(10), cat, sources[1], a.absUrl("href"), c[2].select("a[href$=.torrent]").attr("abs:href"))
    }.filter { it.valid() }
}

fun search(source: String, q: String, mode: String, category: String, indexer: Indexer? = null): List<Hit> {
    if (source == INDEXER) return requireNotNull(indexer).find(q, category)
    val top = mode == "Top"
    val latest = mode == "Latest"
    return when (source) {
        sources[0] -> {
            val media = mapOf("Books" to "texts", "Movies" to "movies", "Apps" to "software", "Music" to "audio")[category]
            val term = "format:\"Archive BitTorrent\" AND btih:[* TO *]"+(if (q.isEmpty()) "" else " AND title:\""+q.replace('"', ' ')+"\"")+
                (media?.let { " AND mediatype:$it" } ?: "")
            val sort = if (top)"downloads" else if (latest)"publicdate" else "score"
            archive(fetch("https://archive.org/advancedsearch.php?q="+enc(term)+"&fl[]=title,item_size,publicdate,mediatype,identifier,btih,description&sort[]=$sort%20desc&rows=100&output=json"))
        }
        sources[1] -> {
            val code = mapOf("Anime" to "1_0", "Apps" to "6_0", "Games" to "6_2", "Music" to "2_0", "Books" to "3_0", "Series" to "4_0")[category] ?: "0_0"
            nyaa(fetch("https://nyaa.si/?f=0&c=$code&q="+enc(q)+(if (top)"&s=seeders&o=desc" else "")))
        }
        sources[2] -> {
            val cat = mapOf("Movies" to 200, "Series" to 205, "Games" to 400, "Apps" to 300, "Music" to 101, "Adult" to 500, "Books" to 601)[category] ?: 0
            val path = when {
                top -> "precompiled/data_top100_48h"+(if (cat == 0)"" else "_$cat")+".json"
                latest && cat == 0 -> "precompiled/data_top100_recent.json"
                latest -> "q.php?q=category%3A$cat"
                else -> "q.php?q="+enc(q)+"&cat=$cat"
            }
            bay(fetch("https://apibay.org/$path"))
        }
        "BangumiMoe" -> bangumi(if (latest) fetch("https://bangumi.moe/api/torrent/latest")
            else requestBytes("https://bangumi.moe/api/v2/torrent/search", 8_000_000,
                gson.toJson(mapOf("query" to q))).toString(Charsets.UTF_8))
        in newSources -> searchNew(source, q, mode, category)
        else -> if (source in mirrors) mirrorSearch(source, q) else additional(source, q, mode)
    }
}

fun Hit.swarm() = listOfNotNull(
    seeds.takeIf { it >= 0 }?.let { "$it seeds" },
    peers.takeIf { it >= 0 }?.let { "$it peers" }
).joinToString("  ·  ")
