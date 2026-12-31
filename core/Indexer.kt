package io.github.rahulduhan.torrentsearch

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URI
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// Adapted from upstream TorznabSearchProvider, TorznabCategoryMappings and TorznabResultsXmlParser.
// The session owns the key. No authenticated URLs enter settings, bookmarks or error messages.
const val INDEXER = "Torznab"
private val groups = listOf("Other", "Games", "Movies", "Music", "Apps", "Series", "Adult", "Books", "Other")
fun indexCategory(id: Int) = when (id) {
    3030 -> "Books"
    4050 -> "Games"
    5070 -> "Anime"
    else -> groups.getOrNull(id / 1000) ?: "Other"
}

class Indexer(url: String, private val key: String) {
    val endpoint = url.trim().trimEnd('/').removeSuffix("/api") + "/api"
    init {
        val uri = URI(endpoint)
        require(http(endpoint) && uri.scheme == "https" && uri.rawQuery == null && uri.fragment == null)
    }

    private fun request(params: String): String {
        val url = "$endpoint?extended=1&$params" + if (key.isEmpty()) "" else "&apikey=" + enc(key)
        return try {
            requestBytes(url, 8_000_000, follow = false).toString(Charsets.UTF_8)
        } catch (e: InterruptedException) {
            throw e
        } catch (_: Exception) {
            error("Check the indexer address, certificate and API key.")
        }
    }

    fun checkConnection() {
        val doc = Jsoup.parse(request("t=caps"), "", Parser.xmlParser())
        check(doc.selectFirst("caps") != null && doc.selectFirst("error") == null)
        check(doc.selectFirst("search[available=no]") == null)
    }

    fun find(query: String, category: String): List<Hit> {
        val code = when (category) {
            "Anime" -> "5070"
            "Games" -> "1000,4050"
            "Books" -> "7000,3030"
            else -> groups.indexOf(category).takeIf { it > 0 }?.let { "${it}000" }
        }
        return parse(request("t=search&q=" + enc(query) + (code?.let { "&cat=$it" } ?: "")))
    }

    fun parse(xml: String): List<Hit> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        check(doc.selectFirst("channel") != null && doc.selectFirst("error") == null) { "Indexer rejected search" }
        return doc.select("channel > item").mapNotNull { item ->
            fun field(name: String) = item.selectFirst(name)?.text().orEmpty()
            val attrs = item.select("torznab|attr, newznab|attr")
            fun value(name: String) = attrs.firstOrNull { it.attr("name") == name }?.attr("value").orEmpty()
            val magnet = listOf(value("magneturl"), field("link"), item.select("enclosure").attr("url"))
                .firstOrNull { it.startsWith("magnet:") }.orEmpty()
            val hash = value("infohash").ifEmpty { hashOf(magnet) }.lowercase()
            val ids = attrs.filter { it.attr("name") == "category" }.mapNotNull { it.attr("value").toIntOrNull() } +
                item.select("category").mapNotNull { it.text().toIntOrNull() }
            val cat = ids.map(::indexCategory).let { labels ->
                if ("Adult" in labels) "Adult" else ids.firstOrNull { it % 1000 != 0 }?.let(::indexCategory)
                    ?: labels.firstOrNull() ?: "Other"
            }
            val date = runCatching {
                ZonedDateTime.parse(field("pubDate"), DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate().toString()
            }.getOrDefault("")
            val title = field("title")
            if (key.isNotEmpty() && (title.contains(key) || title.contains(enc(key)))) return@mapNotNull null
            // Indexers often embed credentials in link, guid and enclosure. Keep only the hash.
            Hit(title, hash, field("size").ifEmpty { value("size") }.toLongOrNull() ?: -1,
                value("seeders").toIntOrNull() ?: -1, value("peers").toIntOrNull() ?: -1,
                date, cat, INDEXER, "").takeIf(Hit::valid)
        }
    }
}

fun searchSources(state: State, mode: String, indexer: Indexer?) =
    state.activeSources(mode) + if (mode == "Search" && indexer != null) listOf(INDEXER) else emptyList()
