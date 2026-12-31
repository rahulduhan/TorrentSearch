package io.github.rahulduhan.torrentsearch

import java.awt.*
import java.awt.event.KeyEvent
import java.io.File
import javax.swing.*

fun JPopupMenu.entry(s: String, key: String = "", action: () -> Unit) {
    add(JMenuItem(s).apply {
        putClientProperty("html.disable", true)
        if (key.isNotEmpty()) accelerator = shortcut(key)
        addActionListener { action() }
    })
}

fun Window.menus() = JMenuBar().apply {
    fun group(name: String, build: JPopupMenu.() -> Unit) {
        val menu = JMenu(name)
        menu.popupMenu.build()
        add(menu)
    }
    group("File") {
        entry("New Search", "meta N") { switch("Search") }
        entry("Import Bookmarks…") { transfer(true) }
        entry("Export Bookmarks…") { transfer(false) }
        addSeparator()
        entry("Settings…", "meta COMMA") { settings() }
        entry("Close", "meta W") { SwingUtilities.getWindowAncestor(this@menus)?.dispose() }
    }
    group("Edit") {
        entry("Cut", "meta X") { query.cut() }; entry("Copy", "meta C") { query.copy() }
        entry("Paste", "meta V") { query.paste() }; entry("Select All", "meta A") { query.selectAll() }
        entry("Find", "meta F") { query.requestFocusInWindow(); query.selectAll() }
    }
    group("View") {
        modes.forEachIndexed { i, s -> entry(s, "meta ${i+1}") { switch(s) } }
        entry("Stop Search", "meta PERIOD") { stop() }
        entry("History", "meta Y") { history() }
        entry("Providers…", "meta P") { providers() }
    }
    group("Help") {
        entry("UnblockNinja directory") { browseUrl("https://unblockninja.st/") }
        entry("About TorrentSearch") { this@menus.message("About TorrentSearch", "TorrentSearch 1.0.0\nKotlin desktop port of prajwalch/TorrentSearch\nUse only for content you have permission to download.") }
    }
}

fun Window.more(anchor: JComponent) {
    val menu = Flyout()
    menu.entry("Torznab…") { connectIndexer() }
    menu.entry("Providers…") { providers() }
    menu.entry("Import bookmarks…") { transfer(true) }
    menu.entry("Export bookmarks…") { transfer(false) }
    menu.entry("Settings…") { settings() }
    menu.show(anchor, -160)
}

fun Window.categoryList(): Flyout {
    val menu = Flyout()
    for (s in categories.filter { it != "Adult" || !state.safe }) {
        menu.entry(s, s == category) {
            category = s
            if (mode != "Bookmarks" && (term.isNotEmpty() || mode != "Search")) { stop(); runSearch() } else refresh()
        }
    }
    menu.entry("Seeded only", seeded) { seeded = !seeded; refresh() }
    menu.entry("Filter results…") { refine() }
    menu.entry("Reset result filters") {
        seeded = false
        refinements = ResultFilters()
        refresh(true)
    }
    return menu
}

fun Window.filters() { categoryList().show(filter) }

fun Window.history(removing: Boolean = false) {
    val menu = Flyout()
    for (s in state.recent) menu.entry(s.take(60)) {
        if (removing) {
            state.recent = state.recent - s
            save()
            refresh()
        } else submit(s)
    }
    if (state.recent.isEmpty()) menu.entry("No recent searches") {}
    else if (removing) menu.entry("Back") { history() }
    else {
        menu.entry("Remove from history…") { history(true) }
        menu.entry("Clear history") { state.recent = emptyList(); save(); refresh() }
    }
    val b = nav.getValue("History")
    menu.show(b, b.width, 0)
}

fun groupCard(vararg rows: JComponent) = Glass(28, cardColor).apply {
    border = javax.swing.border.EmptyBorder(7, 10, 7, 10)
    add(column(3, *rows))
}

class ProviderForm(private val w: Window) {
    val choices = sources.associateWith { name ->
        val restricted = w.state.safe && name in blocked
        Switch(name, name in w.state.enabled && !restricted).apply { isEnabled = !restricted }
    }
    val content = panel(BorderLayout(0, 12))
    init {
        val grid = panel()
        grid.layout = BoxLayout(grid, BoxLayout.Y_AXIS)
        val count = label("", 13, true, blue)
        fun update() {
            count.text = "${choices.values.count { it.isSelected }} enabled"
        }
        for ((name, toggle) in choices) {
            toggle.addItemListener { update() }
            val report = if (!toggle.isEnabled) "Blocked by safe mode" else w.reports[name].orEmpty()
            val item = panel(BorderLayout(12, 0))
            item.border = javax.swing.border.EmptyBorder(5, 10, 5, 10)
            item.maximumSize = Dimension(Int.MAX_VALUE, 40)
            item.add(label(name, 14, false, if (toggle.isEnabled) foregroundInk else dim), BorderLayout.WEST)
            item.add(label(report, 12, false, if (report.startsWith("Failed")) warningInk else dim).apply {
                horizontalAlignment = SwingConstants.RIGHT
                if (report.isNotBlank()) toolTipText = report
            })
            item.add(toggle, BorderLayout.EAST)
            grid.add(item)
        }
        update()
        val tools = panel()
        tools.add(count)
        val defaults = State().enabled
        fun select(match: (String) -> Boolean) {
            choices.forEach { (name, toggle) -> if (toggle.isEnabled) toggle.isSelected = match(name) }
        }
        tools.add(row(Pill("All") { select { true } }, Pill("None") { select { false } },
            Pill("Defaults") { select { it in defaults } }), BorderLayout.EAST)
        content.add(tools, BorderLayout.NORTH)
        content.add(Glass(28, cardColor).apply {
            border = javax.swing.border.EmptyBorder(8, 6, 8, 6)
            add(scrolling(grid).apply { preferredSize = Dimension(475, 310) })
        })
        content.add(row(Pill("Torznab…") { w.connectIndexer() },
            Pill("UnblockNinja directory") { browseUrl("https://unblockninja.st/") }), BorderLayout.SOUTH)
    }
}

fun Window.providers() {
    val form = ProviderForm(this)
    if (sheet("Search providers", form.content, "Save", "Cancel") == 0) {
        state.enabled = form.choices.filter { (name, toggle) ->
            if (toggle.isEnabled) toggle.isSelected else name in state.enabled
        }.keys.toList()
        save()
        if (mode != "Bookmarks" && (term.isNotBlank() || mode != "Search")) { stop(); runSearch() } else refresh()
    }
}

class SettingsForm(state: State, tab: Int = 0) {
    var dark = state.darkMode
    var limit = state.resultLimit
    val safe = Switch("Safe mode", state.safe)
    val details = Switch("Open details in the app", state.inAppDetails)
    val exact = Switch("Match all words", state.defaultExact)
    val remember = Switch("Save new searches", state.rememberHistory)
    val recent = Switch("Show recent searches", state.showRecent)
    val google = Switch("Google autocomplete", state.google)
    val content = panel(BorderLayout(0, 16))
    init {
        val theme = segments(listOf("Light", "Dark"), if (dark) 1 else 0) { dark = it == 1 }
        val limitButton = picker(limits.map(::limitLabel), limits.indexOf(limit).coerceAtLeast(0)) { limit = limits[it] }
        val general = column(12,
            groupCard(line("Appearance", theme), line("Open details in the app", details)),
            groupCard(line("Safe mode", safe, "Hide adult labels and disable both Pirate Bay sources.")),
            line("Magnet links", label("System default", 13, true, blue), "Open in your preferred torrent client."))
        val search = column(12,
            groupCard(line("Match all words by default", exact), line("Result limit", limitButton)),
            groupCard(line("Save new searches to history", remember), line("Show recent searches and local suggestions", recent),
                line("Google autocomplete", google, "Send partial searches to Google as you type.")),
            label("Search and Bookmarks remember their sort orders separately.", 13, false, dim))
        val pages = panel(CardLayout())
        pages.add(general, "0")
        pages.add(search, "1")
        pages.preferredSize = Dimension(maxOf(460, pages.preferredSize.width), pages.preferredSize.height)
        content.add(segments(listOf("General", "Search"), tab) {
            (pages.layout as CardLayout).show(pages, it.toString())
        }, BorderLayout.NORTH)
        content.add(pages)
    }
}

fun Window.settings() {
    val form = SettingsForm(state)
    if (sheet("Settings", form.content, "Save", "Cancel") != 0) return
    val themeChanged = state.darkMode != form.dark
    val changed = state.safe != form.safe.isSelected
    state.darkMode = form.dark
    state.safe = form.safe.isSelected
    state.rememberHistory = form.remember.isSelected
    state.google = form.google.isSelected
    state.showRecent = form.recent.isSelected
    if (mode == "Search" && state.defaultExact != form.exact.isSelected) refinements = refinements.copy(exact = form.exact.isSelected)
    state.defaultExact = form.exact.isSelected
    state.inAppDetails = form.details.isSelected
    state.resultLimit = form.limit
    suggestions.hideList()
    save()
    if (changed) switch("Search") else refresh()
    if (themeChanged) changeAppearance()
}

fun Window.transfer(importing: Boolean) {
    val dialog = FileDialog(SwingUtilities.getWindowAncestor(this) as Frame, if (importing)"Import bookmarks" else "Export bookmarks",
        if (importing) FileDialog.LOAD else FileDialog.SAVE)
    if (!importing) dialog.file = "Bookmarks.json"
    dialog.isVisible = true
    val path = File(dialog.directory, dialog.file ?: return)
    runCatching {
        if (importing) {
            state.saved = (state.saved+readHits(path)).distinctBy(Hit::key)
            save()
            switch("Bookmarks")
        } else { writeJson(path, state.saved); status.text = "Exported ${state.saved.size} bookmarks" }
    }.onFailure { status.text = "Bookmark transfer failed: "+it.message }
}

fun Window.refine() {
    val current = refinements
    val alive = Switch("Seeded only", seeded)
    val exact = Switch("Match all words", current.exact)
    val title = JTextField(current.title, 17)
    val hide = Switch("Hide viewed results", current.hideViewed)
    val today = java.time.LocalDate.now()
    val from = JTextField((current.range?.start ?: today.minusDays(7)).toString(), 9)
    val to = JTextField((current.range?.endInclusive ?: today).toString(), 9)
    val period = line("YYYY-MM-DD", row(roundedInput(from, "From"), label("to"), roundedInput(to, "To")))
    var preset = if (current.range == null) current.uploaded else null
    val dates = picker(UploadWindow.entries.map { it.caption } + "Custom range",
        preset?.ordinal ?: UploadWindow.entries.size) { index ->
        preset = UploadWindow.entries.getOrNull(index)
        period.isVisible = preset == null
    }
    val names = if (mode == "Bookmarks") state.saved.map { it.source } else searchSources(state, mode, indexer)
    val choices = names.distinct().sorted().associateWith { Switch(it, it !in current.excluded) }
    val fields = groupCard(
        if (mode == "Search") line("Match all words", exact) else line("Title contains", roundedInput(title, "Title contains")),
        line("Hide viewed results", hide), line("Seeded only", alive), line("Uploaded", dates), period)
    val content = panel(BorderLayout(0, 12))
    content.add(fields, BorderLayout.NORTH)
    if (choices.isNotEmpty()) {
        val rows = column(0, *choices.map { (name, toggle) -> line(name, toggle) }.toTypedArray())
        content.add(column(8, label("Show results from", 13, true, dim),
            scrolling(rows).apply { preferredSize = Dimension(420, 136) }))
    }
    // Reserve space for the custom date controls before opening the sheet.
    content.preferredSize = content.preferredSize
    period.isVisible = preset == null
    while (sheet("Filter results", content, "Apply", "Cancel", "Reset").let { choice ->
            if (choice == 2) {
                seeded = false
                refinements = ResultFilters()
                refresh(true)
            }
            choice == 0
        }) {
        val range = if (preset == null) runCatching {
            java.time.LocalDate.parse(from.text.trim())..java.time.LocalDate.parse(to.text.trim())
        }.getOrNull() else null
        if (preset == null && (range == null || range.isEmpty())) {
            message("Check dates", "Use YYYY-MM-DD with the start date first.")
            continue
        }
        seeded = alive.isSelected
        refinements = ResultFilters(exact.isSelected, hide.isSelected, preset ?: UploadWindow.ANY,
            choices.filterValues { !it.isSelected }.keys.toSet(), title.text.trim(), range)
        refresh(true)
        break
    }
}
