package io.github.rahulduhan.torrentsearch

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable
private fun Choice(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
        Text(text)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultFilterChip(model: SearchModel) {
    var open by remember { mutableStateOf(false) }
    val active = model.refinements != ResultFilters() || model.seeded || model.category != categories.first()
    FilterChip(active, shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp), onClick = { open = true }, label = { Text(if (active) "Filtered" else "Filters") })
    if (!open) return
    var draft by remember { mutableStateOf(model.refinements) }
    var category by remember { mutableStateOf(model.category) }
    var seeded by remember { mutableStateOf(model.seeded) }
    var choosingCategory by remember { mutableStateOf(false) }
    if (choosingCategory) {
        ChoiceSheet("Category", { choosingCategory = false }) {
            categories.filter { !model.settings.safe || it != "Adult" }.forEach { name ->
                DropdownMenuItem(text = { Text(name) }, onClick = {
                    category = name
                    choosingCategory = false
                })
            }
        }
        return
    }
    var choosingDates by remember { mutableStateOf(false) }
    if (choosingDates) {
        // Material date picker values represent midnight UTC, independent of the device zone.
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = draft.range?.start?.toEpochDay()?.times(86400000L),
            initialSelectedEndDateMillis = draft.range?.endInclusive?.toEpochDay()?.times(86400000L))
        DatePickerDialog(onDismissRequest = { choosingDates = false },
            confirmButton = {
                TextButton(enabled = state.selectedEndDateMillis != null, onClick = {
                    val from = LocalDate.ofEpochDay(requireNotNull(state.selectedStartDateMillis) / 86400000L)
                    val to = LocalDate.ofEpochDay(requireNotNull(state.selectedEndDateMillis) / 86400000L)
                    draft = draft.copy(uploaded = UploadWindow.ANY, range = from..to)
                    choosingDates = false
                }) { Text("Use dates") }
            }, dismissButton = { TextButton(onClick = { choosingDates = false }) { Text("Cancel") } }) {
            DateRangePicker(state, modifier = Modifier.weight(1f))
        }
        return
    }
    ActionSheet(
        onDismissRequest = { open = false },
        title = { Text("Filter results") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextButton(onClick = { choosingCategory = true }) { Text("$category ▾") }
                Choice("Seeded only", seeded) { seeded = it }
                if (model.section == "Search") {
                    Choice("Match all search words", draft.exact) { draft = draft.copy(exact = it) }
                } else {
                    OutlinedTextField(draft.title, { draft = draft.copy(title = it) },
                        singleLine = true, label = { Text("Title contains") })
                }
                Choice("Hide viewed results", draft.hideViewed) { draft = draft.copy(hideViewed = it) }
                Text("Uploaded", style = MaterialTheme.typography.titleSmall)
                UploadWindow.entries.forEach { date ->
                    Row(Modifier.fillMaxWidth().clickable { draft = draft.copy(uploaded = date, range = null) }
                        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(draft.range == null && date == draft.uploaded, null, Modifier.padding(end = 12.dp))
                        Text(date.caption)
                    }
                }
                TextButton(onClick = { choosingDates = true }) {
                    Text(draft.range?.let { "${it.start} – ${it.endInclusive}" } ?: "Choose a date range")
                }
                if (model.resultSources.isNotEmpty()) Text("Show results from", style = MaterialTheme.typography.titleSmall)
                model.resultSources.forEach { name ->
                    Choice(name, name !in draft.excluded) {
                        draft = draft.copy(excluded = if (it) draft.excluded - name else draft.excluded + name)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = {
            model.refinements = draft
            model.seeded = seeded
            if (category != model.category) {
                model.category = category
                model.runSearch()
            }
            open = false
        }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = {
            draft = ResultFilters()
            seeded = false
            category = categories.first()
        }) { Text("Reset") } }
    )
}

@Composable
fun ResultDetails(model: SearchModel, hit: Hit, onClose: () -> Unit) {
    val context = LocalContext.current
    var note by remember(hit) { mutableStateOf(hit.note) }
    var movie by remember(hit) { mutableStateOf<MovieInfo?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun send(link: String, share: Boolean) {
        if (share) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, link)
            }
            context.startActivity(Intent.createChooser(intent, "Share link"))
        } else {
            context.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("TorrentSearch", link))
            model.notice = "Copied"
        }
    }
    ActionSheet(onDismissRequest = onClose, title = { Text("Torrent details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(hit.title, style = MaterialTheme.typography.titleMedium)
                        Text(listOf(hit.source, hit.cat, hit.size(), hit.day, hit.swarm())
                            .filter(String::isNotBlank).joinToString("  ·  "))
                        if (hit.hash.isNotEmpty()) Text(hit.hash, style = MaterialTheme.typography.bodySmall)
                        if (note.isNotBlank()) Text(note)
                    }
                }
                if (hit.source == "YTS" && hit.movieId > 0 && movie == null) {
                    TextButton(enabled = !loading, onClick = {
                        loading = true
                        scope.launch {
                            movie = runCatching { withContext(Dispatchers.IO) { hit.movieInfo() } }.getOrNull()
                            note = movie?.description ?: "Preview unavailable."
                            loading = false
                        }
                    }) { Text(if (loading) "Loading…" else "Load movie preview") }
                }
                movie?.let { if (it.images.isNotEmpty()) MovieGallery(it.images) }
                if (hit.canLoadDescription()) {
                    TextButton(enabled = !loading, onClick = {
                        loading = true
                        scope.launch {
                            note = runCatching { withContext(Dispatchers.IO) { hit.description() } }
                                .getOrDefault("Description unavailable.")
                            loading = false
                        }
                    }) { Text(if (loading) "Loading…" else "Load description") }
                }
                if (hit.hash.isNotEmpty()) TextButton(onClick = { send(hit.hash, false); onClose() }) { Text("Copy info hash") }
                listOf(false, true).forEach { share ->
                    val verb = if (share) "Share" else "Copy"
                    TextButton(onClick = { model.resolve(hit) { send(it.magnet(), share) }; onClose() }) {
                        Text("$verb magnet")
                    }
                    if (hit.page.isNotEmpty()) TextButton(onClick = { send(hit.page, share); onClose() }) { Text("$verb source link") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}

@Composable
fun LibraryTools(model: SearchModel) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    checkNotNull(resolver.openInputStream(uri)).use { readHits(it) }
                }
                val state = model.settings
                val merged = (state.saved + imported).distinctBy(Hit::key)
                model.update(state.copy(saved = merged))
                model.notice = "Imported ${merged.size - state.saved.size} bookmarks"
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                model.notice = "Could not read this bookmark file."
            }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val saved = model.settings.saved
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter().use { gson.toJson(saved, it) }
                }
                model.notice = "Exported ${saved.size} bookmarks"
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                model.notice = "Could not export bookmarks."
            }
        }
    }
    Column {
        Text("Bookmarks · ${model.settings.saved.size}", style = MaterialTheme.typography.titleMedium)
        Row {
            TextButton(onClick = { importer.launch(arrayOf("application/json", "text/plain")) }) { Text("Import JSON") }
            TextButton(onClick = { export.launch("Bookmarks.json") }) { Text("Export JSON") }
        }
    }
}

@Composable
private fun MovieGallery(images: List<String>) {
    var index by remember(images) { mutableIntStateOf(0) }
    val url = images[index]
    val photo by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, url) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val data = previewBytes(url)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                require(bounds.outWidth in 1..2400 && bounds.outHeight in 1..2400)
                BitmapFactory.decodeByteArray(data, 0, data.size)?.asImageBitmap()
            }.getOrNull()
        }
    }
    photo?.let { Image(it, "Movie preview", Modifier.fillMaxWidth().heightIn(max = 240.dp)) }
    if (images.size > 1) TextButton(onClick = { index = (index + 1) % images.size }) {
        Text("Next image · ${index + 1}/${images.size}")
    }
}
