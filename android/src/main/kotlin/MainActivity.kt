package io.github.rahulduhan.torrentsearch

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = ViewModelProvider(this)[SearchModel::class.java]
        // Shared text is a draft. Wait for Go before sending it anywhere.
        if (savedInstanceState == null && intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()?.take(300)?.let(model::sharedDraft)
        }
        setContent {
            val colors = if (model.settings.darkMode) darkColorScheme(
                primary = Color(0xFFADC7FF), onPrimary = Color(0xFF092F60),
                secondaryContainer = Color(0xFF273D5E), onSecondaryContainer = Color(0xFFD7E5FF),
                surface = Color(0xFF10141C), background = Color(0xFF10141C),
                surfaceContainer = Color(0xFF1D2430), surfaceContainerHigh = Color(0xFF293345)
            ) else lightColorScheme(
                primary = Color(0xFF28589B), secondaryContainer = Color(0xFFD9E6FF),
                onSecondaryContainer = Color(0xFF132F54), surface = Color(0xFFF8F9FF),
                background = Color(0xFFF8F9FF), surfaceContainer = Color(0xFFEFF3FC)
            )
            val settings = model.settings
            val palette = if (settings.dynamicColors && Build.VERSION.SDK_INT >= 31) {
                if (settings.darkMode) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else colors
            val theme = if (settings.darkMode && settings.pureBlack)
                palette.copy(background = Color.Black, surface = Color.Black) else palette
            ExpressiveTheme(theme) { LibraryScreen(model) }
        }
    }
}

@Composable
private fun LibraryScreen(model: SearchModel) {
    var preferences by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val snack = remember { SnackbarHostState() }
    val list = rememberLazyListState()
    LaunchedEffect(model.section, model.submitted, model.sort, model.descending, model.refinements, model.seeded) { list.scrollToItem(0) }
    LaunchedEffect(model.notice) {
        val text = model.notice
        if (text.isNotEmpty()) {
            snack.showSnackbar(text)
            model.notice = ""
        }
    }
    BackHandler(preferences || model.suggestions.isNotEmpty() || model.section != "Search") {
        when {
            preferences -> preferences = false
            model.suggestions.isNotEmpty() -> model.dismissSuggestions()
            else -> model.navigate("Search")
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (!preferences) NavigationBar {
                modes.forEach { page ->
                    NavigationBarItem(
                        selected = model.section == page,
                        onClick = { focus.clearFocus(); model.navigate(page) },
                        label = { Text(if (page == "Bookmarks") "Saved" else page) },
                        icon = { Glyph(page) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().height(66.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (preferences) "Settings" else if (model.section == "Search") "TorrentSearch" else model.section, Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    focus.clearFocus()
                    model.dismissSuggestions()
                    preferences = !preferences
                }) { Text(if (preferences) "Done" else "Settings") }
            }
            if (preferences) {
                Preferences(model)
                return@Column
            }
            if (model.section == "Search") {
                SearchPanel(model)
            }
            Filters(model)
            if (model.pending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (model.reports.isNotEmpty()) {
                val failures = model.reports.values.count { it.startsWith("Failed") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${model.rows.size} results  ·  ${model.pending} searching  ·  $failures failed",
                        Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.labelMedium)
                    if (model.pending == 0 && failures > 0) {
                        TextButton(onClick = { model.runSearch(retryOnly = true) }) { Text("Retry failed") }
                    }
                }
            }
            LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 10.dp)) {
                if (model.rows.isEmpty() && model.pending == 0) {
                    item { EmptyLibrary(model) }
                }
                items(model.rows, key = { it.key() }) { hit -> ResultCard(model, hit) }
            }
        }
    }
}

@Composable
private fun SearchPanel(model: SearchModel) {
    val focus = LocalFocusManager.current
    fun submit(text: String) { focus.clearFocus(); model.submit(text) }
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (model.settings.quickSearch && model.submitted.isBlank()) requester.requestFocus()
    }
    val stop = model.pending > 0 && model.query.trim() == model.submitted
    Surface(shape = selectionShape(model.suggestions.isNotEmpty()), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            TextField(
                value = model.query, onValueChange = model::type,
                modifier = Modifier.fillMaxWidth().focusRequester(requester), singleLine = true,
                placeholder = { Text("Search torrents") },
                leadingIcon = { Glyph("Search") },
                trailingIcon = {
                    FilledTonalButton(onClick = { if (stop) model.stop() else submit(model.query) },
                        modifier = Modifier.padding(end = 8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                        Text(if (stop) "Stop" else "Go")
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit(model.query) }),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent
                )
            )
            if (model.suggestions.isNotEmpty()) {
                Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                    model.suggestions.forEach { text ->
                        Text(text, Modifier.fillMaxWidth().clickable { submit(text) }
                            .padding(start = 48.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                            style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun Filters(model: SearchModel) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ResultFilterChip(model)
        Box {
            FilterChip(selected = model.category != categories.first(), onClick = { menu = true },
                label = { Text(model.category + " ▾") })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                categories.filter { !model.settings.safe || it != "Adult" }.forEach { category ->
                    DropdownMenuItem(text = { Text(category) }, onClick = {
                        menu = false
                        model.category = category
                        model.runSearch()
                    })
                }
            }
        }
        SortBy.entries.forEach { key ->
            val selected = model.sort == key
            FilterChip(selected, shape = selectionShape(selected), onClick = {
                model.changeSort(key)
            }, label = { Text(key.caption + if (!selected) "" else if (model.descending) " ↓" else " ↑") })
        }
        FilterChip(model.seeded, onClick = { model.seeded = !model.seeded }, label = { Text("Seeded only") })
    }
}

@Composable
private fun EmptyLibrary(model: SearchModel) {
    val start = model.section == "Search" && model.submitted.isEmpty()
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = RoundedCornerShape(30.dp, 14.dp, 30.dp, 14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Box(Modifier.padding(24.dp)) { Glyph(model.section, 36) }
        }
        Spacer(Modifier.height(18.dp))
        Text(when {
            start -> "What are you looking for?"
            model.section == "Bookmarks" -> "No saved matches"
            else -> "No matches found"
        }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (start) {
            Spacer(Modifier.height(14.dp))
            (model.settings.recentSuggestions().ifEmpty { listOf("Ubuntu", "Debian", "Blender") }).take(4).forEach { text ->
                TextButton(onClick = { model.submit(text) }) { Text(text, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun ResultCard(model: SearchModel, hit: Hit) {
    val context = LocalContext.current
    var details by remember { mutableStateOf(false) }
    val saved = model.settings.saved.any { it.key() == hit.key() }
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { model.notice = "No application can open this link." }
    }
    if (details) ResultDetails(model, hit, onClose = {
        details = false
        model.markViewed(hit)
    })
    Card(onClick = {
        if (model.settings.inAppDetails || hit.page.isEmpty()) details = true
        else { open(hit.page); model.markViewed(hit) }
    }, shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(hit.source, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge)
                if (hit.swarm().isNotEmpty()) Text(hit.swarm(), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary)
            }
            Text(hit.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(listOf(if (hit.cat == "Adult") "NSFW" else hit.cat, hit.size(), hit.day)
                .filter(String::isNotEmpty).joinToString("  ·  "), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(2.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { model.resolve(hit) { open(it.magnet()) } }) { Text("Magnet") }
                FilledTonalButton(onClick = { model.saveTorrent(hit) }) { Text("Torrent") }
                TextButton(onClick = { model.bookmark(hit) }) { Text(if (saved) "Unsave" else "Save") }
                if (hit.page.isNotEmpty()) {
                    if (model.settings.inAppDetails) TextButton(onClick = { open(hit.page); model.markViewed(hit) }) { Text("Source") }
                    else TextButton(onClick = { details = true }) { Text("Details") }
                }
            }
        }
    }
}

@Composable
private fun Preferences(model: SearchModel) {
    val settings = model.settings
    var providerName by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("General") }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("General", "Search", "Library", "Providers").forEach { name ->
            FilterChip(tab == name, onClick = { tab = name }, label = { Text(name) })
        }
    }
    key(tab) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (tab == "General") {
                item { Toggle("Dark mode", settings.darkMode) { model.update(settings.copy(darkMode = it)) } }
                if (settings.darkMode) item { Toggle("Pure black", settings.pureBlack) {
                    model.update(settings.copy(pureBlack = it))
                } }
                if (Build.VERSION.SDK_INT >= 31) item { Toggle("Wallpaper colors", settings.dynamicColors) {
                    model.update(settings.copy(dynamicColors = it))
                } }
                item { Toggle("Open details in the app", settings.inAppDetails, "Turn off to open the provider website.") {
                    model.update(settings.copy(inAppDetails = it))
                } }
                item { Toggle("Safe mode", settings.safe, "Filters known adult labels. Results may still be unlabelled.") {
                    model.update(settings.copy(safe = it))
                    model.navigate("Search")
                } }
            }
            if (tab == "Search") {
                item { Toggle("Quick search", settings.quickSearch, "Focus the search field when you open Search.") {
                    model.update(settings.copy(quickSearch = it))
                } }
                item { Toggle("Match all words by default", settings.defaultExact) {
                    model.update(settings.copy(defaultExact = it))
                    if (model.section == "Search") model.refinements = model.refinements.copy(exact = it)
                } }
                item { LimitPicker(model) }
                item { Toggle("Show recent searches", settings.showRecent, "Include history on the home screen and in suggestions.") {
                    model.update(settings.copy(showRecent = it))
                } }
                item { Toggle("Google suggestions", settings.google, "Send partial searches to Google as you type.") {
                    model.update(settings.copy(google = it))
                } }
                item { Toggle("Save new searches to history", settings.rememberHistory) {
                    model.update(settings.copy(rememberHistory = it))
                } }
            }
            if (tab == "Library") {
                item { LibraryTools(model) }
                if (settings.recent.isNotEmpty()) {
                    item {
                        Row {
                            TextButton(onClick = { showHistory = !showHistory }) {
                                Text(if (showHistory) "Hide history" else "History (${settings.recent.size})")
                            }
                            TextButton(onClick = { model.update(settings.copy(recent = emptyList())) }) { Text("Clear search history") }
                        }
                    }
                    if (showHistory) items(settings.recent) { text ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { model.update(settings.copy(recent = settings.recent - text)) }) { Text("Remove") }
                        }
                    }
                }
            }
            if (tab == "Providers") {
                item { IndexerSettings(model) }
                item { ProviderControls(model) }
                item {
                    OutlinedTextField(providerName, { providerName = it }, Modifier.fillMaxWidth(),
                        label = { Text("Find a provider") }, singleLine = true)
                }
                items(sources.filter { it.contains(providerName.trim(), ignoreCase = true) }, key = { it }) { name ->
                    val restricted = settings.safe && name in blocked
                    Toggle(name, !restricted && name in settings.enabled,
                        if (restricted) "Blocked in safe mode" else model.reports[name].orEmpty(), !restricted) { enabled ->
                        val next = if (enabled) settings.enabled + name else settings.enabled - name
                        model.update(settings.copy(enabled = next.distinct()))
                    }
                }
            }
        }
    }
}

@Composable
private fun Toggle(name: String, checked: Boolean, note: String = "", enabled: Boolean = true, change: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = checked, onCheckedChange = change, enabled = enabled)
        }
    }
}

@Composable
private fun Glyph(name: String, side: Int = 24) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(side.dp)) {
        val unit = size.width / 24f
        fun point(x: Int, y: Int) = Offset(x * unit, y * unit)
        fun line(x: Int, y: Int, x2: Int, y2: Int) =
            drawLine(ink, point(x, y), point(x2, y2), 2 * unit, StrokeCap.Round)
        when (name) {
            "Search" -> {
                drawCircle(ink, 7 * unit, point(10, 10), style = Stroke(2 * unit))
                line(15,15,21,21)
            }
            "Latest" -> {
                drawCircle(ink, 9 * unit, style = Stroke(2 * unit))
                line(12,6,12,12)
                line(12,12,16,15)
            }
            "Top" -> {
                line(3,17,9,11)
                line(9,11,13,15)
                line(13,15,21,6)
                line(15,6,21,6)
                line(21,6,21,12)
            }
            else -> {
                line(5,21,5,3)
                line(5,3,19,3)
                line(19,3,19,21)
                line(19,21,12,16)
                line(12,16,5,21)
            }
        }
    }
}
