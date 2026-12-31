package io.github.rahulduhan.torrentsearch

import com.google.gson.*
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.File

fun hashOf(link: String) = link.substringAfter("btih:", "").substringBefore('&').lowercase()

fun JsonObject.number(key: String) = str(key).toIntOrNull() ?: -1

fun JsonObject.bytes(key: String) = str(key).toLongOrNull() ?: -1L

fun root(body: String) = JsonParser.parseString(body).asJsonObject

fun csv(body: String) = root(body)["torrents"].asJsonArray.map {
    val r = it.asJsonObject
    Hit(r.str("name"), r.str("infohash").lowercase(), r.bytes("size_bytes"),
        r.number("seeders"), r.number("leechers"), date(r.str("created_unix")),
        "Other", "Torrents CSV", "https://torrents-csv.com/")
}.filter(Hit::valid)

fun knaben(body: String): List<Hit> {
    val response = JsonParser.parseString(body)
    val items = if (response.isJsonArray) response.asJsonArray else response.asJsonObject["hits"].asJsonArray
    return items.map {
        val r = it.asJsonObject
        val hash = r.str("hash").ifBlank { hashOf(r.str("magnetUrl")) }
        val category = when ((r.str("categoryId").toIntOrNull() ?: 0)/1_000_000) {
            1 -> "Music"
            2 -> "Series"
            3 -> "Movies"
            4 -> "Apps"
            5 -> "Adult"
            6 -> "Anime"
            7 -> "Games"
            9 -> "Books"
            else -> "Other"
        }
        Hit(r.str("title"), hash.lowercase(), r.bytes("bytes"), r.number("seeders"), r.number("peers"),
            r.str("date").take(10), category, "Knaben", r.str("details").takeIf(::http) ?: "https://knaben.org/",
            r.str("torrentUrl").takeIf(::http).orEmpty())
    }.filter(Hit::valid)
}

fun yts(body: String): List<Hit> {
    val movies = root(body)["data"].asJsonObject.getAsJsonArray("movies") ?: return emptyList()
    return movies.flatMap { movie ->
        val m = movie.asJsonObject
        (m.getAsJsonArray("torrents") ?: JsonArray()).map {
            val r = it.asJsonObject
            val title = listOf(m.str("title_long"), r.str("quality"), r.str("type")).joinToString("  ").trim()
            Hit(title, r.str("hash").lowercase(), r.bytes("size_bytes"), r.number("seeds"), r.number("peers"),
                date(r.str("date_uploaded_unix")), "Movies", "YTS", m.str("url"), r.str("url"), m.str("summary").take(8000), m.bytes("id").coerceAtLeast(0))
        }
    }.filter(Hit::valid)
}

fun releases(body: String, anime: Boolean): List<Hit> {
    val base = if (anime)"https://animetosho.org/" else "https://eztvx.to/"
    val doc = Jsoup.parse(body, base)
    val rows = doc.select(if (anime)"div.home_list_entry" else "tr:has(a.epinfo)")
    return rows.mapNotNull { row ->
        val a = row.selectFirst(if (anime)"div.link > a" else "a.epinfo") ?: return@mapNotNull null
        val hash = hashOf(row.select("a[href^=magnet]").attr("href"))
        val file = row.select(if (anime)"div.links a.dllink" else "td:nth-child(3) a:not(.magnet)").attr("abs:href")
        val stats = Regex("[0-9]+").findAll(row.select(if (anime)"div.links span[title]" else "td:nth-child(6)").text())
            .mapNotNull { it.value.toIntOrNull() }.toList()
        val size = row.select(if (anime)"div.size" else "td:nth-child(4)").text()
        Hit(a.text(), hash, sizeOf(size), stats.getOrNull(0) ?: -1, stats.getOrNull(1) ?: -1, "",
            if (anime)"Anime" else "Series", if (anime)"AnimeTosho" else "EZTV", a.absUrl("href"), file)
    }.filter(Hit::valid)
}

// Academic Torrents publishes a daily catalogue intended for local searches.
fun academic(xml: String, q: String): List<Hit> {
    val words = q.split(' ')
    return Jsoup.parse(xml, "", Parser.xmlParser()).select("item").asSequence().mapNotNull { item ->
        val title = item.select("title").text()
        if (!words.all { title.contains(it, true) }) return@mapNotNull null
        val hash = item.select("infohash").text().lowercase()
        Hit(title, hash, item.select("size").text().toLongOrNull() ?: -1, -1, -1, "", "Other", "Academic Torrents",
            "https://academictorrents.com/details/$hash", "https://academictorrents.com/download/$hash.torrent",
            item.select("description").text().take(2000))
    }.filter(Hit::valid).take(100).toList()
}
@Synchronized fun catalogue(): String {
    val cache = File(cacheDirectory, "database.xml")
    if (cache.exists() && System.currentTimeMillis()-cache.lastModified()<86400000) return cache.readText()
    val body = runCatching { fetch("https://academictorrents.com/database.xml") }.getOrElse {
        if (cache.exists()) return cache.readText()
        throw it
    }
    check(body.contains("<infohash>"))
    cacheDirectory.mkdirs()
    cache.writeText(body)
    return body
}

fun additional(source: String, q: String, mode: String): List<Hit> {
    val term = enc(q)
    val top = mode == "Top"
    return when (source) {
        "Knaben" -> {
            val path = if (q.isEmpty())"browse?s=100" else "search?q=$term&s=100"
            knaben(fetch("https://api.knaben.org/v2/"+path+if (top)"&o=seeders" else ""))
        }
        "YTS" -> yts(fetch("https://movies-api.accel.li/api/v2/list_movies.json?limit=50"+
            if (q.isNotEmpty())"&query_term=$term" else if (top)"&sort_by=seeds" else "&sort_by=date_added"))
        "Torrents CSV" -> csv(fetch("https://torrents-csv.com/service/search?q=$term"))
        "AnimeTosho" -> releases(fetch("https://animetosho.org/"+if (q.isBlank())"" else "search?q=$term"), true)
        "Academic Torrents" -> academic(if (q.isBlank()) fetch("https://academictorrents.com/rss.xml") else catalogue(), q)
        "EZTV" -> releases(fetch("https://eztvx.to/search/$term"), false)
        else -> error("Unknown provider")
    }
}
