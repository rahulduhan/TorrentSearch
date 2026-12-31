package io.github.rahulduhan.torrentsearch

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

@Composable
private fun Choice(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
        Text(text)
    }
}

@Composable
fun ResultFilterChip(model: SearchModel) {
    var open by remember { mutableStateOf(false) }
    val active = model.refinements != ResultFilters()
    FilterChip(active, onClick = { open = true }, label = { Text(if (active) "Filtered" else "Filters") })
    if (!open) return
    var draft by remember { mutableStateOf(model.refinements) }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Filter results") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (model.section == "Search") {
                    Choice("Match all search words", draft.exact) { draft = draft.copy(exact = it) }
                } else {
                    OutlinedTextField(draft.title, { draft = draft.copy(title = it) },
                        singleLine = true, label = { Text("Title contains") })
                }
                Choice("Hide viewed results", draft.hideViewed) { draft = draft.copy(hideViewed = it) }
                Text("Uploaded", style = MaterialTheme.typography.titleSmall)
                UploadWindow.entries.forEach { date ->
                    Row(Modifier.fillMaxWidth().clickable { draft = draft.copy(uploaded = date) }
                        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(date == draft.uploaded, null, Modifier.padding(end = 12.dp))
                        Text(date.caption)
                    }
                }
                if (model.resultSources.isNotEmpty()) Text("Show results from", style = MaterialTheme.typography.titleSmall)
                model.resultSources.forEach { name ->
                    Choice(name, name !in draft.excluded) {
                        draft = draft.copy(excluded = if (it) draft.excluded - name else draft.excluded + name)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { model.refinements = draft; open = false }) { Text("Apply") } },
        dismissButton = { TextButton(onClick = { draft = ResultFilters() }) { Text("Reset") } }
    )
}

@Composable
fun ResultDetails(model: SearchModel, hit: Hit, onClose: () -> Unit) {
    val context = LocalContext.current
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
    AlertDialog(onDismissRequest = onClose, title = { Text("Torrent details") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(hit.title, style = MaterialTheme.typography.titleMedium)
                        Text(listOf(hit.source, hit.cat, hit.size(), hit.day, hit.swarm())
                            .filter(String::isNotBlank).joinToString("  ·  "))
                        if (hit.hash.isNotEmpty()) Text(hit.hash, style = MaterialTheme.typography.bodySmall)
                        if (hit.note.isNotBlank()) Text(hit.note)
                    }
                }
                listOf(false, true).forEach { share ->
                    val verb = if (share) "Share" else "Copy"
                    TextButton(onClick = { model.resolve(hit) { send(it.magnet(), share) }; onClose() }) {
                        Text("$verb magnet")
                    }
                    TextButton(onClick = { send(hit.page, share); onClose() }) { Text("$verb source link") }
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
