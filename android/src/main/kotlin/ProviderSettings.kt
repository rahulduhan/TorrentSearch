package io.github.rahulduhan.torrentsearch

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

@Composable
fun LimitPicker(model: SearchModel) {
    var open by remember { mutableStateOf(false) }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Search limit", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Box {
                TextButton(onClick = { open = true }) { Text(limitLabel(model.settings.resultLimit) + " ▾") }
                DropdownMenu(open, onDismissRequest = { open = false }) {
                    limits.forEach { limit ->
                        DropdownMenuItem(text = { Text(limitLabel(limit)) }, onClick = {
                            model.update(model.settings.copy(resultLimit = limit))
                            open = false
                        })
                    }
                }
            }
        }
    }
}

@Composable
fun ProviderControls(model: SearchModel) {
    val settings = model.settings
    val available = sources.filterNot { settings.safe && it in blocked }
    Text("${settings.activeSources("Search").size} built-in providers enabled", style = MaterialTheme.typography.titleMedium)
    Row {
        TextButton(onClick = { model.update(settings.copy(enabled = available)) }) { Text("All") }
        TextButton(onClick = { model.update(settings.copy(enabled = emptyList())) }) { Text("None") }
        TextButton(onClick = { model.update(settings.copy(enabled = State().enabled)) }) { Text("Restore defaults") }
    }
}

@Composable
fun IndexerSettings(model: SearchModel) {
    var open by remember { mutableStateOf(false) }
    val connected = model.indexer != null
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Torznab", style = MaterialTheme.typography.titleMedium)
            Text(if (connected) model.reports[INDEXER] ?: "Connected for this session" else "Search your Jackett or Prowlarr indexer.",
                style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = {
                if (connected) { model.indexer = null; model.navigate("Search") } else open = true
            }) { Text(if (connected) "Disconnect" else "Connect indexer") }
        }
    }
    if (!open) return
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("Connect Torznab") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("New searches go to this indexer. The API key stays in memory for this session.")
                OutlinedTextField(url, { url = it }, label = { Text("HTTPS endpoint") }, singleLine = true, enabled = !busy)
                OutlinedTextField(token, { token = it }, label = { Text("API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), enabled = !busy)
                if (error) Text("Check the HTTPS address, API key and search support.", color = MaterialTheme.colorScheme.error)
            }
        }, confirmButton = {
            Button(enabled = !busy && url.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) { Indexer(url, token.trim()).also { it.checkConnection() } }
                    }
                    ensureActive()
                    result.onSuccess { model.indexer = it; open = false }
                    error = result.isFailure
                    busy = false
                }
            }) { Text(if (busy) "Testing…" else "Test and connect") }
        }, dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } })
}
