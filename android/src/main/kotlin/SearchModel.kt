package io.github.rahulduhan.torrentsearch

import android.app.Application
import android.content.ContentValues
import android.provider.MediaStore
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.io.File

/** Owns a single search across activity recreation. UI state changes on the main thread. */
class SearchModel(app: Application) : AndroidViewModel(app) {
    private val file = File(app.filesDir, "state.json")
    private val pool = Dispatchers.IO.limitedParallelism(5)
    private val storage = Dispatchers.IO.limitedParallelism(1)
    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private val found = mutableStateListOf<Hit>()
    val reports = mutableStateMapOf<String, String>()
    var settings by mutableStateOf(loadState(file))
        private set
    var indexer by mutableStateOf<Indexer?>(null)
    fun changeSort(key: SortBy) {
        descending = sort != key || !descending
        sort = key
        when (section) {
            "Search" -> update(settings.copy(searchSort = key, searchDescending = descending))
            "Bookmarks" -> update(settings.copy(savedSort = key, savedDescending = descending))
        }
    }

    var query by mutableStateOf("")
        private set
    var section by mutableStateOf("Search")
        private set
    var submitted by mutableStateOf("")
        private set
    var suggestions by mutableStateOf(emptyList<String>())
        private set
    var category by mutableStateOf(categories.first())
    var refinements by mutableStateOf(settings.initialFilters("Search"))
    private val viewed = mutableStateMapOf<String, Boolean>()
    fun markViewed(hit: Hit) { viewed[hit.key()] = true }
    val resultSources get() = (if (section == "Bookmarks") settings.saved.map { it.source }
        else searchSources(settings, section, indexer)).distinct().sorted()
    var seeded by mutableStateOf(false)
    var sort by mutableStateOf(settings.searchSort)
    var descending by mutableStateOf(settings.searchDescending)
    var notice by mutableStateOf("")
    val pending get() = reports.values.count { it == "Searching" }
    val rows by derivedStateOf {
        val data = if (section == "Bookmarks") settings.saved else found
        prepareResults(data, settings.safe, category, seeded, sort, descending, refinements.predicate(submitted, viewed.keys),
            if (section == "Search") settings.resultLimit else 0)
    }

    init { cacheDirectory = app.cacheDir }

    fun update(next: State) {
        settings = next
        viewModelScope.launch(storage) {
            runCatching { writeJson(file, next) }.onFailure {
                withContext(Dispatchers.Main) { notice = "Could not save preferences." }
            }
        }
    }

    fun bookmark(hit: Hit) {
        val saved = settings.saved
        val next = if (saved.any { it.key() == hit.key() }) saved.filterNot { it.key() == hit.key() }
                   else listOf(hit) + saved
        update(settings.copy(saved = next))
    }

    fun dismissSuggestions() {
        suggestJob?.cancel()
        suggestions = emptyList()
    }

    fun sharedDraft(text: String) {
        navigate("Search")
        query = text
    }

    fun type(text: String) {
        query = text
        dismissSuggestions()
        val q = text.trim()
        if (q.length < 2) return
        val local = settings.recentSuggestions().filter { it.startsWith(q, true) }
        fun show(items: List<String>) {
            suggestions = items.distinct().filter { !settings.safe || !explicit.containsMatchIn(it) }.take(5)
        }
        show(local)
        if (settings.google) suggestJob = viewModelScope.launch {
            delay(260)
            val remote = runCatching { withContext(pool) { suggestionsFor(q) } }.getOrNull()
            if (isActive && remote != null) show(local + remote)
        }
    }

    fun stop() {
        searchJob?.cancel()
        reports.keys.toList().forEach { if (reports[it] == "Searching") reports[it] = "Stopped" }
    }

    fun navigate(page: String) {
        stop()
        dismissSuggestions()
        section = page
        query = ""
        submitted = ""
        category = categories.first()
        sort = settings.initialSort(page)
        descending = settings.initialDirection(page)
        seeded = false
        viewed.clear()
        refinements = settings.initialFilters(page)
        found.clear()
        reports.clear()
        if (page == "Latest" || page == "Top") runSearch()
    }

    fun submit(text: String = query) {
        if (text.isBlank()) return
        if (section != "Search") navigate("Search")
        query = text.trim()
        if (submitted != query) viewed.clear()
        submitted = query
        if (settings.rememberHistory) update(settings.copy(recent = (listOf(query) + settings.recent).distinct().take(20)))
        runSearch()
    }

    fun runSearch(retryOnly: Boolean = false) {
        stop()
        dismissSuggestions()
        if (!retryOnly) {
            reports.clear()
            found.clear()
        }
        if (section == "Bookmarks" || (section == "Search" && submitted.isEmpty())) return
        val term = submitted
        val mode = section
        val group = category
        val session = indexer
        val active = searchSources(settings, mode, session).filter { !retryOnly || reports[it]?.startsWith("Failed") == true }
        if (active.isEmpty()) notice = "Enable a provider in Settings."
        // Each child reports independently. Cancellation prevents stale results replacing a newer query.
        searchJob = viewModelScope.launch {
            active.forEach { name ->
                reports[name] = "Searching"
                launch {
                    val response = runCatching { runInterruptible(pool) { search(name, term, mode, group, session) } }
                    ensureActive()
                    response.onSuccess {
                        found.addAll(it)
                        reports[name] = "${it.size} results"
                    }.onFailure { reports[name] = providerFailure(it) }
                }
            }
        }
    }

    fun resolve(hit: Hit, action: (Hit) -> Unit) {
        viewModelScope.launch {
            runCatching { action(withContext(pool) { hit.resolve() }); markViewed(hit) }
                .onFailure { notice = it.message ?: "Unable to open this result." }
        }
    }

    fun saveTorrent(hit: Hit) {
        viewModelScope.launch {
            notice = "Checking torrent metadata…"
            val result = runCatching {
                withContext(pool) {
                    val bytes = verifiedTorrent(hit.resolve())
                    val resolver = getApplication<Application>().contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, hit.title.replace('/', '_').take(65) + ".torrent")
                        put(MediaStore.Downloads.MIME_TYPE, "application/x-bittorrent")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
                    try {
                        checkNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    } catch (e: Exception) {
                        resolver.delete(uri, null, null)
                        throw e
                    }
                }
            }
            notice = result.fold({ markViewed(hit); "Saved to Downloads" }, { it.message ?: "Download failed" })
        }
    }
}
