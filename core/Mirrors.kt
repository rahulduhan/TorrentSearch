package io.github.rahulduhan.torrentsearch

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

val mirrors = linkedMapOf(
    "1337x" to "1337x", "ExtraTorrent" to "extratorrent", "RARBG" to "rarbg",
    "YTS · Ninja" to "yts", "LimeTorrents" to "limetorrents",
    "Pirate Bay · Ninja" to "thepiratebay", "KickassTorrents" to "kickasstorrents",
    "EZTV · Ninja" to "eztv"
)

fun base(name: String) = "https://${mirrors.getValue(name)}.unblockninja.st/"

fun mirrorSearch(name: String, query: String): List<Hit> {
    val q = enc(query)
    val path = when (mirrors.getValue(name)) {
        "1337x" -> "search/$q/1/"
        "extratorrent" -> "search/?search=$q"
        "rarbg" -> "get-posts/keywords:$q"
        "yts" -> "browse-movies/$q/all/all/0/latest/0/all"
        "limetorrents" -> "search/all/$q/date/1/"
        "thepiratebay" -> "search.php?q=$q"
        "kickasstorrents" -> "usearch/$q/"
        else -> "search/$q"
    }
    return mirrorRows(name, fetch(base(name)+path))
}
private val sizePattern = Regex("""(?i)([0-9.]+)\s*([KMGT])i?B""")

private fun Element.count(selector: String) = select(selector).first()?.text()?.replace(",", "")?.toIntOrNull() ?: -1

private fun Element.hash() = hashOf(select("a[href^=magnet]").attr("href")).takeIf(validHash::matches).orEmpty()

private fun Element.torrent() = select("a[href*=.torrent],a[href*=/download/],a[href*=/torrent/download/]")
    .attr("abs:href").takeIf(::http).orEmpty()

fun mirrorRows(name: String, html: String): List<Hit> {
    val doc = Jsoup.parse(html, base(name))
    val rows = doc.select("tr, #torrents li, .browse-movie-wrap, .torrent-list-item")
    val hits = rows.mapNotNull { row ->
        val link = row.selectFirst("a.epinfo, .cellName a, a.cellMainLink, .detName a, .item-name a, a.browse-movie-title, .tt-name a:nth-child(2), td.name a:nth-child(2)")
            ?: row.select("a[href*=/torrent/],a[href*=description.php],a[href*=-t],a[href*=/movies/],a[href*=/torrents/]")
                .firstOrNull { it.text().isNotBlank() && !it.attr("href").contains("download") } ?: return@mapNotNull null
        val page = link.absUrl("href")
        if (!page.startsWith(base(name))) return@mapNotNull null
        val size = sizePattern.find(row.text())?.let { sizeOf(it.groupValues[1]+" "+it.groupValues[2]+"iB") } ?: -1
        val cat = when {
            name == "YTS · Ninja" -> "Movies"
            name == "EZTV · Ninja" -> "Series"
            else -> categories.drop(1).firstOrNull { row.select(".category,.item-type,td.cat,a[href*=category]").text().contains(it, true) } ?: "Other"
        }
        val seeds = when (name) { "RARBG" -> "td:nth-child(7)"; "EZTV · Ninja" -> "td:nth-child(6)"; else -> ".seeds,.seeders,.tdseed,.green,.item-seed,.sl_seed" }
        val peers = if (name == "RARBG")"td:nth-child(8)" else ".leeches,.leechers,.tdleech,.red,.item-leech,.sl_leech"
        val uploaded = row.select("time[datetime],.upload-date,.item-time,.date,.added,td.coll-date,td.coll-date-m")
        val day = uploadDay(uploaded.attr("datetime").ifEmpty { uploaded.text() })
        Hit(link.text(), row.hash(), size, row.count(seeds), row.count(peers), day, cat, name, page, row.torrent())
    }.filter(Hit::valid).distinctBy(Hit::key)
    check(hits.isNotEmpty() || Regex("no (results|torrents|matches)|0 results", RegexOption.IGNORE_CASE).containsMatchIn(doc.text())) {
        "No readable results. The site may require a browser."
    }
    return hits
}

// Only fetch a detail page when the user picks a result.
fun Hit.resolve(): Hit {
    if (hash.isNotEmpty()) return this
    require(source in mirrors && page.startsWith(base(source)))
    val doc = Jsoup.parse(fetch(page), page)
    val h = doc.hash().ifBlank {
        Regex("""(?i)\b[a-f0-9]{40}\b""").find(doc.select(".hash, #hash, .infohash, a[href*=torrent]").outerHtml())?.value.orEmpty()
    }
    check(validHash.matches(h)) { "No magnet found on this page. Use Open source." }
    return copy(hash = h.lowercase(), file = file.ifBlank { doc.torrent() })
}
