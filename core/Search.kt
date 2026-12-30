package io.github.rahulduhan.torrentsearch

import com.google.gson.JsonParser
import java.io.File

val browse = setOf("Nyaa", "The Pirate Bay", "Internet Archive", "Knaben", "YTS")
val blocked = setOf("The Pirate Bay", "Pirate Bay · Ninja")
val modes = listOf("Search", "Latest", "Top", "Bookmarks")
lateinit var cacheDirectory: File

fun State.activeSources(section: String) = sources.filter { name ->
    name in enabled && !(safe && name in blocked) && (section == "Search" || name in browse)
}

fun parseSuggestions(json: String) = JsonParser.parseString(json).asJsonArray[1].asJsonArray
    .map { it.asString }.filter { it.length in 1..105 }.take(7)

fun suggestionsFor(text: String) = parseSuggestions(
    fetch("https://suggestqueries.google.com/complete/search?client=firefox&hl=en&q=" + enc(text))
)

// Prefer the row with the best metadata for the active sort. Never mix providers' links.
fun prepareResults(
    hits: List<Hit>, safe: Boolean, category: String, seeded: Boolean,
    order: SortBy?, descending: Boolean
): List<Hit> {
    val filtered = hits.filter {
        it.allowed(safe) && (category == categories.first() || category == it.cat) &&
            (!seeded || it.seeds > 0)
    }
    val unique = filtered.groupBy(Hit::key).values.map { matches ->
        matches.maxBy { hit ->
            val peers = if (hit.peers >= 0) 1 else 0
            val date = if (hit.day.isNotEmpty()) 1 else 0
            if (order == SortBy.UPLOAD) 2 * date + peers else 2 * peers + date
        }
    }
    return sortedHits(unique, order, descending)
}
