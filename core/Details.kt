package io.github.rahulduhan.torrentsearch

import org.jsoup.Jsoup
import java.net.URI

// Only request a provider page after an explicit user action. Never follow URLs from imported notes.
private val descriptions = mapOf(
    "Nyaa" to ("nyaa.si" to "#torrent-description"),
    "LinuxTracker" to ("linuxtracker.org" to "div.torrent-description"),
    "DMHY" to ("share.dmhy.org" to "div.topic-nfo"),
    "1337x" to ("1337x.unblockninja.st" to "div#description")
)

fun Hit.canLoadDescription(): Boolean {
    val host = descriptions[source]?.first ?: return false
    return runCatching {
        val uri = URI(page)
        uri.scheme == "https" && uri.host == host && uri.userInfo == null && uri.port in listOf(-1, 443)
    }.getOrDefault(false)
}

fun Hit.description(): String {
    require(canLoadDescription())
    return extractDescription(requestBytes(page, 4_000_000, follow = false).toString(Charsets.UTF_8))
}

fun Hit.extractDescription(html: String): String {
    val section = Jsoup.parse(html).selectFirst(descriptions.getValue(source).second)
    section?.select("script,style,iframe,form")?.remove()
    return section?.wholeText()?.trim()?.take(12000).orEmpty().ifEmpty { "No description supplied." }
}

// Only metadata from the fixed provider API can supply preview URLs.
data class MovieInfo(val description: String, val images: List<String>)

fun Hit.movieInfo(): MovieInfo {
    require(source == "YTS" && movieId > 0)
    val url = "https://movies-api.accel.li/api/v2/movie_details.json?movie_id=$movieId&with_images=true"
    return parseMovie(requestBytes(url, 2_000_000, follow = false).toString(Charsets.UTF_8))
}

private fun previewUrl(value: String) = runCatching {
    val uri = URI(value)
    uri.scheme == "https" && uri.port in listOf(-1, 443) && uri.userInfo == null &&
        uri.host in setOf("yts.bz", "yts.mx", "yts.lt", "yts.rs", "movies-api.accel.li", "img.yts.bz") &&
        uri.path.startsWith("/assets/images/movies/")
}.getOrDefault(false)

fun Hit.parseMovie(body: String): MovieInfo {
    val movie = root(body).getAsJsonObject("data").getAsJsonObject("movie")
    require(movie.bytes("id") == movieId && movie.getAsJsonArray("torrents").any {
        it.asJsonObject.str("hash").equals(hash, true)
    })
    val names = listOf("medium_cover_image") + (1..3).map { "medium_screenshot_image$it" }
    return MovieInfo(movie.str("description_full").take(12000).ifBlank { note },
        names.map { movie.str(it) }.filter(::previewUrl).distinct())
}

fun previewBytes(url: String): ByteArray {
    require(previewUrl(url))
    return requestBytes(url, 3_000_000, follow = false)
}
