package io.github.rahulduhan.torrentsearch

// Adapted from Prajwal Chapagain's TorrentFilters.kt (MIT, see LICENSE).
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale

typealias TorrentFilterPredicate = (Hit) -> Boolean

enum class UploadWindow(val caption: String) {
    ANY("Any time"), TODAY("Today"), YESTERDAY("Yesterday"), WEEK("Last week"),
    MONTH("Last month"), YEAR("Last year");

    fun dates(today: LocalDate): ClosedRange<LocalDate>? = when (this) {
        ANY -> null
        TODAY -> today..today
        YESTERDAY -> today.minusDays(1)..today.minusDays(1)
        WEEK -> {
            val weekField = WeekFields.of(Locale.getDefault()).dayOfWeek()
            val lastWeekEnd = today.minusDays(today.getLong(weekField))
            lastWeekEnd.minusDays(6)..lastWeekEnd
        }
        MONTH -> YearMonth.from(today).minusMonths(1).let { it.atDay(1)..it.atEndOfMonth() }
        YEAR -> today.minusYears(1).withDayOfYear(1)..today.withDayOfYear(1).minusDays(1)
    }
}

// Apply to raw rows so excluding one source can reveal another copy of the same hash.
data class ResultFilters(
    val exact: Boolean = false,
    val hideViewed: Boolean = false,
    val uploaded: UploadWindow = UploadWindow.ANY,
    val excluded: Set<String> = emptySet(),
    val title: String = "",
    val range: ClosedRange<LocalDate>? = null
) {
    fun predicate(query: String, viewed: Set<String>, today: LocalDate = LocalDate.now()): TorrentFilterPredicate {
        val dates = range ?: uploaded.dates(today)
        val words = if (exact) query else title
        val matches = words.takeIf { it.isNotBlank() }?.let(TorrentFilters::matchesAllWords)
        return { hit ->
            hit.source !in excluded && (!hideViewed || hit.key() !in viewed) &&
                (dates == null || runCatching { LocalDate.parse(hit.day) in dates }.getOrDefault(false)) &&
                (matches == null || matches(hit))
        }
    }
}

object TorrentFilters {
    private val WHITESPACE = Regex("\\s+")
    private val DIACRITICS = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val APOSTROPHES = Regex("['’]")
    private val WORD_SEPARATORS = Regex("[._-]")
    private val SEASON_EPISODE_WORD = Regex("s([0-9]+)e([0-9]+)")
    private val SEASON_X_EPISODE_WORD = Regex("([0-9]+)x([0-9]+)")

    /**
     * Keeps torrents whose name contains every word of the given query.
     *
     * The query is split on whitespace first, then each word and the name
     * are normalized the same way (see [normalizeForMatching]). Because of
     * that order, a word like `F.B.I` must appear as the phrase `f b i`.
     * A query without any usable word keeps every torrent.
     *
     * An episode word such as `S02E01` or `2x01` also matches other
     * notations of the same episode (see [episodeNotationRegex]).
     */
    fun matchesAllWords(query: String): TorrentFilterPredicate {
        val wordMatchers = query
            .split(WHITESPACE)
            .map(::normalizeForMatching)
            .filter { it.isNotEmpty() }
            .map(::wordMatcher)

        return { torrent ->
            val name = normalizeForMatching(torrent.title)
            wordMatchers.all { matcher -> matcher(name) }
        }
    }

    /**
     * Returns a check that a normalized name contains the given normalized
     * word or, for an episode word, an equivalent episode notation.
     */
    private fun wordMatcher(word: String): (String) -> Boolean {
        val episodeNotation = episodeNotationRegex(word)
            ?: return { name -> name.contains(word) }

        return { name -> episodeNotation.containsMatchIn(name) }
    }

    /**
     * If the given normalized word is an episode word (`s02e01`, `2x01`),
     * returns a regex that finds the same season and episode in a normalized
     * name written as `s2e1`, `s02 e01`, `2x01` or `s2 01`, with any zero
     * padding. Otherwise, returns `null`.
     *
     * Numbers are compared as digit strings without leading zeros, so very
     * long numbers cannot overflow. The match must not start right after a
     * letter or digit, nor end right before a digit, so `s02e01` does not
     * find `s12e01` or `s02e10`.
     */
    private fun episodeNotationRegex(word: String): Regex? {
        val match = SEASON_EPISODE_WORD.matchEntire(word)
            ?: SEASON_X_EPISODE_WORD.matchEntire(word)
            ?: return null

        val (season, episode) = match.destructured
        val seasonPattern = zeroPaddedPattern(season)
        val episodePattern = zeroPaddedPattern(episode)

        return Regex(
            "(?<![\\p{L}\\p{N}])" +
                    "(?:s$seasonPattern(?: ?e| )|${seasonPattern}x)" +
                    "$episodePattern(?!\\p{N})"
        )
    }

    /** Matches the given ASCII digits as the same number with any zero padding. */
    private fun zeroPaddedPattern(digits: String): String =
        "0*" + digits.trimStart('0').ifEmpty { "0" }

    /**
     * Lowercases the given text, strips accents and apostrophes, treats
     * `.`, `_` and `-` as spaces, and collapses runs of whitespace.
     */
    private fun normalizeForMatching(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(DIACRITICS, "")
            .replace(APOSTROPHES, "")
            .replace(WORD_SEPARATORS, " ")
            .replace(WHITESPACE, " ")
            .trim()
}
