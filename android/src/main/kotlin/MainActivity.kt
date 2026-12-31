package io.github.rahulduhan.torrentsearch

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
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
                background = Color(0xFFF8F9FF), surfaceContainer = Color(0xFFEFF3FC),
                surfaceContainerHigh = Color(0xFFE2EAF8)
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
    var preferences by rememberSaveable { mutableStateOf(false) }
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
    val home = model.section == "Search" && model.submitted.isBlank()
    BackHandler(preferences || model.suggestions.isNotEmpty() || !home) {
        when {
            preferences -> preferences = false
            model.suggestions.isNotEmpty() -> model.dismissSuggestions()
            else -> model.navigate("Search")
        }
    }
    var providerName by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf("General") }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // Restore the navigation row after the keyboard is dismissed with Back.
    LaunchedEffect(typing) {
        if (typing) return@LaunchedEffect
        if (model.suggestions.isNotEmpty()) model.dismissSuggestions()
    }
    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (preferences) {
                    if (tab == "Providers") {
                        OutlinedTextField(providerName, { providerName = it },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                            leadingIcon = { Glyph("Search") },
                            label = { Text("Find a provider") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                    }
                    if (!typing) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("General", "Search", "Library", "Providers").forEach { name ->
                            OptionPill(name, tab == name) { focus.clearFocus(); tab = name }
                        }
                    }
                    Button(onClick = { focus.clearFocus(); preferences = false }, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                } else {
                    if (!typing) Filters(model)
                    if (model.section == "Search") SearchPanel(model)
                    if (!typing) {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            (modes + "Settings").forEach { page ->
                                val selected = page == model.section
                                Surface(onClick = {
                                    focus.clearFocus()
                                    model.dismissSuggestions()
                                    if (page == "Settings") preferences = true
                                    else model.navigate(page)
                                }, modifier = Modifier.weight(1f).semantics { this.selected = selected }, shape = RoundedCornerShape(26.dp),
                                    color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant) {
                                    Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Glyph(page, 21)
                                        Text(if (page == "Bookmarks") "Saved" else page,
                                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().padding(horizontal = 16.dp)) {
            if (preferences) {
                Preferences(model, tab, providerName)
                return@Column
            }
            if (home) {
                Home(model)
                return@Column
            }
            if (model.pending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 10.dp)) {
                item {
                    // The heading scrolls away, letting the first card start within reach.
                    Box(Modifier.fillParentMaxHeight(0.23f), contentAlignment = Alignment.BottomStart) {
                        Text(if (model.section == "Search") model.submitted else model.section,
                            style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (model.reports.isNotEmpty()) item {
                    val failures = model.reports.values.count { it.startsWith("Failed") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${model.rows.size} results  ·  ${model.pending} searching  ·  $failures failed",
                            Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.labelMedium)
                        if (model.pending == 0 && failures > 0) {
                            TextButton(onClick = { model.runSearch(retryOnly = true) }) { Text("Retry failed") }
                        }
                    }
                }
                if (model.rows.isEmpty() && model.pending == 0) item { EmptyLibrary(model) }
                items(model.rows, key = { it.key() }) { hit -> ResultCard(model, hit) }
            }
        }
    }
}

@Composable
private fun Home(model: SearchModel) {
    val recent = model.settings.recentSuggestions()
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val available = maxHeight
            if (available >= 140.dp) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.icon), contentDescription = null,
                    modifier = Modifier.size((available * 0.44f).coerceAtMost(144.dp)))
                Text("TorrentSearch", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                if (available > 175.dp) Text(if (model.indexer != null) "Torznab connected"
                    else "${model.settings.activeSources("Search").size} providers enabled",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (model.suggestions.isEmpty() && WindowInsets.ime.getBottom(LocalDensity.current) == 0) {
            Text(if (recent.isEmpty()) "Try a search" else "Recent searches", modifier = Modifier.align(Alignment.Start),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.ifEmpty { listOf("Ubuntu", "Debian", "Blender") }.take(5).forEach { text ->
                    FilledTonalButton(onClick = { focus.clearFocus(); model.submit(text) }) {
                        Text(text, Modifier.widthIn(max = 180.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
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
    Surface(shape = if (model.suggestions.isEmpty()) RoundedCornerShape(32.dp) else RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            if (model.suggestions.isNotEmpty()) {
                Column(Modifier.weight(1f, fill = false).heightIn(max = 144.dp)
                    .verticalScroll(rememberScrollState())) {
                    model.suggestions.forEach { text ->
                        Text(text, Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { submit(text) }
                            .padding(start = 48.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                            style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            TextField(
                value = model.query, onValueChange = model::type,
                modifier = Modifier.fillMaxWidth().focusRequester(requester), singleLine = true,
                placeholder = { Text("Search torrents") },
                leadingIcon = {
                    if (model.query.isEmpty()) Glyph("Search")
                    else IconButton(onClick = { model.type(""); requester.requestFocus() },
                        modifier = Modifier.semantics { contentDescription = "Clear search" }) { Glyph("Clear") }
                },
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
        }
    }
}

@Composable
private fun Filters(model: SearchModel) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ResultFilterChip(model)
        Box {
            FilterChip(shape = RoundedCornerShape(24.dp), selected = model.category != categories.first(), onClick = { menu = true },
                label = { Text(model.category + " ▾") })
            if (menu) ChoiceSheet("Category", { menu = false }) {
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
        FilterChip(model.seeded, shape = RoundedCornerShape(24.dp), onClick = { model.seeded = !model.seeded }, label = { Text("Seeded only") })
    }
}

@Composable
private fun EmptyLibrary(model: SearchModel) {
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(shape = RoundedCornerShape(30.dp, 14.dp, 30.dp, 14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Box(Modifier.padding(24.dp)) { Glyph(model.section, 36) }
        }
        Spacer(Modifier.height(18.dp))
        Text(when {
            model.section == "Bookmarks" -> "No saved matches"
            else -> "No matches found"
        }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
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
private fun Preferences(model: SearchModel, tab: String, providerName: String) {
    val settings = model.settings
    var showHistory by remember { mutableStateOf(false) }
    key(tab) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            item {
                Box(Modifier.fillParentMaxHeight(0.32f), contentAlignment = Alignment.BottomStart) {
                    Text("Settings", style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(bottom = 12.dp))
                }
            }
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
                if (providerName.isBlank()) {
                    item { IndexerSettings(model) }
                    item { ProviderControls(model) }
                }
                val matches = sources.filter { it.contains(providerName.trim(), ignoreCase = true) }
                if (matches.isEmpty()) item { Text("No matching providers") }
                items(matches, key = { it }) { name ->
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
        Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = change)
            .heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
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
            "Clear" -> {
                line(6,6,18,18)
                line(6,18,18,6)
            }
            "Settings" -> {
                line(3,7,12,7)
                line(18,7,21,7)
                drawCircle(ink, 3 * unit, point(15,7), style = Stroke(2 * unit))
                line(3,17,6,17)
                line(12,17,21,17)
                drawCircle(ink, 3 * unit, point(9,17), style = Stroke(2 * unit))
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
