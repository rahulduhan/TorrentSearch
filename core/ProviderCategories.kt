package io.github.rahulduhan.torrentsearch

import org.jsoup.nodes.Element

// First ID is used in requests. A result can have any of the provider's subcategory IDs.
private val categoryIds = mapOf(
    "BitSearch" to mapOf(
        "Anime" to listOf("4", "Anime"), "Apps" to listOf("5", "Softwares"),
        "Books" to listOf("9", "AudioBook", "Ebook"), "Games" to listOf("6", "Games"),
        "Movies" to listOf("2", "Movies"), "Music" to listOf("7", "Music"),
        "Series" to listOf("3", "TV"), "Adult" to listOf("10", "XXX"), "Other" to listOf("1", "Other")
    ),
    "Tokyo Toshokan" to mapOf(
        "Anime" to listOf("1", "7", "8", "10", "11"), "Books" to listOf("3"),
        "Music" to listOf("2", "9"), "Adult" to listOf("15", "4", "12", "13", "14"),
        "Other" to listOf("5")
    ),
    "DMHY" to mapOf(
        "Anime" to listOf("2", "7", "31"), "Books" to listOf("3"),
        "Games" to listOf("9", "17", "18", "19", "20", "21"),
        "Music" to listOf("4", "15", "43", "44"), "Series" to listOf("6", "41", "42"),
        "Other" to listOf("1")
    ),
    "Rutor" to mapOf(
        "Anime" to listOf("10"), "Apps" to listOf("9"), "Books" to listOf("11"),
        "Games" to listOf("8"), "Movies" to listOf("1"), "Music" to listOf("2"),
        "Series" to listOf("4"), "Other" to listOf("3")
    )
)

fun categoryId(source: String, category: String) = categoryIds[source]?.get(category)?.first()

fun listingCategory(source: String, row: Element, fallback: String): String {
    val id = when (source) {
        "Tokyo Toshokan" -> row.selectFirst("td:first-child > a")?.attr("href")
            ?.substringAfter("cat=")?.substringBefore('&')
        "DMHY" -> row.selectFirst("td:nth-child(2) > a")?.className()?.removePrefix("sort-")
        "BitSearch" -> row.selectFirst("> div:first-child > div:nth-last-child(2) > span:first-child > span")
            ?.ownText()?.replace(" ", "")?.substringBefore('/')
        else -> null
    } ?: return fallback
    return categoryIds[source]?.entries?.firstOrNull { id in it.value }?.key ?: fallback
}
