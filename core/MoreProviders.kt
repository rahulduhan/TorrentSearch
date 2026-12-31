package io.github.rahulduhan.torrentsearch

import com.google.gson.JsonParser
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val newSources = listOf("BitSearch", "LinuxTracker", "Rutor", "Tokyo Toshokan", "DMHY", "Mikan", "SubsPlease")

fun searchNew(source: String, query: String, mode: String, category: String): List<Hit> {
    val url = listingUrl(source, query, mode, category)
    val body = fetch(url)
    return if (source == "SubsPlease") subsPlease(body) else {
        val fallback = if (source == "Rutor" && mode != "Top" && categoryId(source, category) != null) category else null
        parseListings(source, body, url, fallback)
    }
}

fun listingUrl(source: String, query: String, mode: String, category: String): String {
    val id = categoryId(source, category)
    val code = id ?: "0"
    if (mode != "Search") return when (source) {
        "BitSearch" -> (if (mode == "Top") "https://bitsearch.to/trending" else "https://bitsearch.to/latest") +
            (id?.let { "?category=$it" } ?: "")
        "LinuxTracker" -> "https://linuxtracker.org/torrents/"
        "Rutor" -> if (mode == "Top") "https://rutor.info/top" else "https://rutor.info/browse/0/$code/0/0"
        "Tokyo Toshokan" -> "https://tokyotosho.info/index.php" + (id?.let { "?cat=$it" } ?: "")
        "DMHY" -> "https://share.dmhy.org/topics/list/sort_id/$code"
        "SubsPlease" -> "https://subsplease.org/api/?f=latest&tz=UTC"
        else -> error("Browse unavailable")
    }
    val q = enc(query)
    return when (source) {
        "BitSearch" -> "https://bitsearch.to/search?q=$q&page=1&sortBy=seeders" + (id?.let { "&category=$it" } ?: "")
        "LinuxTracker" -> "https://linuxtracker.org/index.php?page=torrents&search=$q&category=0&active=0"
        "Rutor" -> "https://rutor.info/search/0/$code/010/2/$q"
        "Tokyo Toshokan" -> "https://www.tokyotosho.info/search.php?terms=$q&type=$code&searchName=true"
        "DMHY" -> "https://share.dmhy.org/topics/list?keyword=$q&sort_id=$code&team_id=0&order=date-desc"
        "Mikan" -> "https://mikanani.me/Home/Search?searchstr=$q"
        "SubsPlease" -> "https://subsplease.org/api/?f=search&tz=UTC&s=$q"
        else -> error("Unknown source")
    }
}

private val isoDay = Regex("""\b\d{4}[-/]\d{2}[-/]\d{2}""")
private val monthNames = listOf("янв", "фев", "мар", "апр", "май", "июн", "июл", "авг", "сен", "окт", "ноя", "дек")

fun uploadDay(s: String): String {
    isoDay.find(s)?.let { return it.value.replace('/', '-') }
    val ru = Regex("""(\d{1,2})[- ]([А-Яа-я]{3})[- ](\d{2})\b""").find(s)
    if (ru != null) {
        val (_, day, month, year) = ru.groupValues
        val index = monthNames.indexOf(month.lowercase())+1
        return runCatching { LocalDate.of(2000+year.toInt(), index, day.toInt()).toString() }.getOrDefault("")
    }
    return runCatching { LocalDate.parse(s.trim(), DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)).toString() }.getOrDefault("")
}

private fun String.sizeBytes(): Long {
    val match = Regex("""(?i)([0-9.,]+)\s*([KMGT])i?B\b""").find(this) ?: return -1
    return sizeOf(match.groupValues[1].replace(',', '.')+" "+match.groupValues[2]+"iB")
}

private fun Element.numberAt(selector: String) = selectFirst(selector)?.text()?.replace(",", "")?.toIntOrNull() ?: -1

// Sites that publish the same data in different table columns.
private data class Layout(val row: String, val title: String, val size: String, val day: String,
                          val seeds: String = "", val peers: String = "", val category: String = "Other")
private val layouts = mapOf(
    "LinuxTracker" to Layout("table.torrent-table tr", "a.torrent-name", "td:nth-child(4)", "td:nth-child(3)", ".seeds", ".leeches", "Apps"),
    "Rutor" to Layout("#index tr", "td:nth-child(2) a:nth-of-type(3)", "td:nth-last-child(2)", "td:first-child",
        "td:last-child span:first-child", "td:last-child span:nth-child(3)"),
    "DMHY" to Layout("#topic_list tr", "td.title > a", "td:nth-child(5)", "td:first-child", "td:nth-child(6)", "td:nth-child(7)", "Anime"),
    "Mikan" to Layout("tr.js-search-results-row", "td:nth-child(2) a:first-child", "td:nth-child(3)", "td:nth-child(4)", category = "Anime"),
    "Tokyo Toshokan" to Layout("table.listing tr:has(td.desc-top)", "td.desc-top a:nth-of-type(2)", "td.desc-bot", "td.desc-bot",
        ".stats span:first-child", ".stats span:nth-child(2)", "Anime"),
    "BitSearch" to Layout("div.space-y-4 > div > div:first-child", "h3 a", "div:first-child > div:nth-last-child(2) > span:nth-child(2)",
        "div:first-child > div:nth-last-child(2) > span:nth-child(3)", "[data-swarm-field=seeders]", "[data-swarm-field=leechers]")
)

fun parseListings(source: String, html: String, url: String, fallback: String? = null): List<Hit> {
    val doc = Jsoup.parse(html, url)
    val l = layouts.getValue(source)
    val rows = doc.select(l.row)
    val hits = rows.mapNotNull { row ->
        val a = row.selectFirst(l.title) ?: return@mapNotNull null
        val stats = if (source == "Tokyo Toshokan") row.nextElementSibling() ?: return@mapNotNull null else row
        val page = if (source == "Tokyo Toshokan") row.select("td.web a").last()?.absUrl("href") ?: url else a.absUrl("href")
        val magnet = row.select("a[href^=magnet]").attr("href").ifBlank { row.select("[data-clipboard-text]").attr("data-clipboard-text") }
        val hash = if (source == "LinuxTracker") page.trimEnd('/').substringAfterLast('/').lowercase() else hashOf(magnet)
        val file = when (source) {
            "Tokyo Toshokan" -> a.absUrl("href")
            "Mikan" -> row.select("td:nth-child(5) a").attr("abs:href")
            "Rutor" -> row.select("td:nth-child(2) a").attr("abs:href")
            else -> row.select("a[href*=.torrent],a[href*=/download/]").attr("abs:href")
        }
        val date = stats.select(l.day)
        Hit(a.text(), hash, stats.select(l.size).text().sizeBytes(),
            if (l.seeds.isEmpty())-1 else stats.numberAt(l.seeds),
            if (l.peers.isEmpty())-1 else stats.numberAt(l.peers),
            uploadDay(date.attr("datetime").ifEmpty { date.text() }), listingCategory(source, row, fallback ?: l.category), source, page, file.takeIf(::http).orEmpty())
    }.filter(Hit::valid)
    check(hits.isNotEmpty() || doc.text().contains(Regex("(?i)no results|0 results|nothing found|ничего не найдено|沒有找到|没有找到"))) {
        "No readable listings. Check the provider page."
    }
    return hits
}

fun subsPlease(body: String): List<Hit> {
    val response = JsonParser.parseString(body)
    if (response.isJsonArray) return emptyList()
    return response.asJsonObject.entrySet().flatMap { (name, item) ->
        val show = item.asJsonObject
        val day = runCatching { ZonedDateTime.parse(show.str("release_date"), DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate().toString() }.getOrDefault("")
        val page = "https://subsplease.org/"+show.str("page").trimStart('/')
        val files = show.getAsJsonArray("downloads") ?: return@flatMap emptyList()
        files.map {
            val r = it.asJsonObject
            val magnet = r.str("magnet")
            val bytes = magnet.substringAfter("&xl=", "").substringBefore('&').toLongOrNull() ?: -1
            Hit("$name [${r.str("res")}p]", hashOf(magnet), bytes, -1, -1, day, "Anime", "SubsPlease", page, r.str("torrent").takeIf(::http).orEmpty())
        }
    }.filter(Hit::valid)
}

// BangumiMoe uses the same JSON structure for search and recent releases.
fun bangumi(body: String): List<Hit> = root(body).getAsJsonArray("torrents").mapNotNull { row ->
    val item = row.asJsonObject
    val id = item.str("_id").takeIf { it.matches(Regex("[a-zA-Z0-9_-]+")) } ?: return@mapNotNull null
    Hit(item.str("title"), hashOf(item.str("magnet")), item.str("size").sizeBytes(),
        item.number("seeders"), item.number("leechers"), uploadDay(item.str("publish_time").take(10)),
        "Anime", "BangumiMoe", "https://bangumi.moe/torrent/$id").takeIf(Hit::valid)
}
