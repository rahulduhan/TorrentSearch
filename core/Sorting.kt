package io.github.rahulduhan.torrentsearch

import java.time.LocalDate

enum class SortBy(val caption: String) {
    PEERS("Peers"),
    UPLOAD("Upload date")
}

fun sortedHits(hits: List<Hit>, by: SortBy?, descending: Boolean): List<Hit> {
    if (by == null) return hits.sortedByDescending { it.seeds }

    fun key(hit: Hit): Long? = when (by) {
        SortBy.PEERS -> hit.peers.takeIf { it >= 0 }?.toLong()
        SortBy.UPLOAD -> runCatching { LocalDate.parse(hit.day).toEpochDay() }.getOrNull()
    }

    // Parse each date only once. Missing counts and dates stay last in both directions.
    return hits.map { it to key(it) }
        .sortedBy { (_, value) ->
            when {
                value == null -> Long.MAX_VALUE
                descending -> -value
                else -> value
            }
        }
        .map { it.first }
}
