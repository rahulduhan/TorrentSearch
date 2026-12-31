package io.github.rahulduhan.torrentsearch

import com.google.gson.JsonParser
import java.io.File

val browse = setOf("Nyaa", "The Pirate Bay", "Internet Archive", "Knaben", "YTS",
    "LinuxTracker", "BitSearch", "Rutor", "Tokyo Toshokan", "DMHY")
val latestOnly = setOf("SubsPlease", "BangumiMoe")
val blocked = setOf("The Pirate Bay", "Pirate Bay · Ninja")
val modes = listOf("Search", "Latest", "Top", "Bookmarks")
lateinit var cacheDirectory: File

fun State.activeSources(section: String) = sources.filter { name ->
    name in enabled && !(safe && name in blocked) && (section == "Search" || name in browse || (section == "Latest" && name in latestOnly))
}

fun parseSuggestions(json: String) = JsonParser.parseString(json).asJsonArray[1].asJsonArray
    .map { it.asString }.filter { it.length in 1..105 }.take(7)

fun suggestionsFor(text: String) = parseSuggestions(
    fetch("https://suggestqueries.google.com/complete/search?client=firefox&hl=en&q=" + enc(text))
)

// Prefer the row with the best metadata for the active sort. Never mix providers' links.
fun prepareResults(
    hits: List<Hit>, safe: Boolean, category: String, seeded: Boolean,
    order: SortBy?, descending: Boolean, matches: TorrentFilterPredicate = { true }, limit: Int = 0
): List<Hit> {
    val filtered = hits.filter {
        it.allowed(safe) && (category == categories.first() || category == it.cat) &&
            (!seeded || it.seeds > 0) && matches(it)
    }
    val unique = filtered.groupBy(Hit::key).values.map { matches ->
        matches.maxBy { hit ->
            val peers = if (hit.peers >= 0) 1 else 0
            val date = if (hit.day.isNotEmpty()) 1 else 0
            if (order == SortBy.UPLOAD) 2 * date + peers else 2 * peers + date
        }
    }
    return sortedHits(unique, order, descending).let { if (limit > 0) it.take(limit) else it }
}

fun providerFailure(error: Throwable): String = "Failed · " + when (error) {
    is java.net.SocketTimeoutException -> "Timed out"
    is javax.net.ssl.SSLException -> "Secure connection failed"
    is java.net.UnknownHostException, is java.net.SocketException -> "Unreachable"
    else -> (error.message ?: "Unavailable").take(70)
}

val limits = listOf(0, 25, 50, 100, 200)
fun limitLabel(limit: Int) = if (limit == 0) "Unlimited" else "$limit results"
fun State.recentSuggestions() = recent.filter { showRecent && (!safe || !explicit.containsMatchIn(it)) }
fun State.initialFilters(mode: String) = ResultFilters(exact = mode == "Search" && defaultExact)
fun State.initialSort(mode: String) = when (mode) {
    "Search" -> searchSort
    "Bookmarks" -> savedSort
    "Latest" -> SortBy.UPLOAD
    else -> null
}
fun State.initialDirection(mode: String) = when (mode) {
    "Search" -> searchDescending
    "Bookmarks" -> savedDescending
    else -> true
}
