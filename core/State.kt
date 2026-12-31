package io.github.rahulduhan.torrentsearch

import com.google.gson.Gson
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.*

val gson = Gson()

// The schema version belongs to the settings file, independent of the release tag.
data class State(
    var safe: Boolean = true,
    var enabled: List<String> = sources.filterNot { it in blocked || it == "Academic Torrents" || it == "BangumiMoe" },
    var saved: List<Hit> = emptyList(),
    var recent: List<String> = emptyList(),
    var google: Boolean = true,
    var version: Int = 3,
    var darkMode: Boolean = true,
    var rememberHistory: Boolean = true,
    var showRecent: Boolean = true,
    var quickSearch: Boolean = false,
    var dynamicColors: Boolean = false,
    var pureBlack: Boolean = false,
    var inAppDetails: Boolean = true,
    var defaultExact: Boolean = false,
    var resultLimit: Int = 0,
    var searchSort: SortBy? = null,
    var savedSort: SortBy? = null,
    var searchDescending: Boolean = true,
    var savedDescending: Boolean = true
)

fun readHits(file: File): List<Hit> = file.inputStream().use { readHits(it) }

// Android document providers may not report a file length. Bound the actual bytes read.
fun readHits(input: java.io.InputStream): List<Hit> {
    val data = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16384)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        require(data.size() + count <= 20_000_000)
        data.write(buffer, 0, count)
    }
    val hits = gson.fromJson(data.toString("UTF-8"), Array<Hit>::class.java).toList()
    require(hits.all(Hit::valid))
    return hits
}

// Write beside the destination to keep the old copy intact during serialization.
fun writeJson(file: File, value: Any) {
    val parent = requireNotNull(file.parentFile)
    parent.mkdirs()
    val temporary = Files.createTempFile(parent.toPath(), "save", ".tmp")
    try {
        temporary.toFile().writeText(gson.toJson(value))
        try {
            Files.move(temporary, file.toPath(), REPLACE_EXISTING, ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary, file.toPath(), REPLACE_EXISTING)
        }
    } finally {
        Files.deleteIfExists(temporary)
    }
}

fun loadState(file: File): State {
    if (!file.exists()) return State()
    val data = root(file.readText())
    val state = gson.fromJson(data, State::class.java)
    // Keep the user's previous choices when upgrading from an early Mac preview.
    if (!data.has("google")) {
        val added = State().enabled.filter { it !in sources.take(3) }
        state.enabled = (state.enabled + added).distinct()
    }
    if (!data.has("version")) state.enabled = (state.enabled + newSources).distinct()
    return state
}
