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
        entry("About TorrentSearch") { JOptionPane.showMessageDialog(this@menus, "TorrentSearch 1.0.0\nKotlin desktop port of prajwalch/TorrentSearch\nUse only for content you have permission to download.") }
    }
}

fun Window.more(w: Window) {
    val menu = JPopupMenu()
    menu.entry("Torznab…") { connectIndexer() }
    menu.entry("Providers…") { providers() }
    menu.entry("Import bookmarks…") { transfer(true) }
    menu.entry("Export bookmarks…") { transfer(false) }
    menu.entry("Settings…") { settings() }
    menu.show(w, w.width-195, 120)
}

fun Window.filters() {
    val menu = JPopupMenu()
    for (s in categories.filter { it != "Adult" || !state.safe }) {
        menu.entry((if (s == category)"✓  " else "    ")+s) {
            category = s
            if (mode != "Bookmarks" && (term.isNotEmpty() || mode != "Search")) { stop(); runSearch() } else refresh()
        }
    }
    menu.addSeparator()
    menu.entry((if (seeded)"✓  " else "    ")+"Seeded only") { seeded = !seeded; refresh() }
    menu.entry("Filter results…") { refine() }
    menu.entry("Reset result filters") {
        seeded = false
        refinements = ResultFilters()
        refresh(true)
    }
    menu.show(filter, 0, filter.height)
}

fun Window.history() {
    val menu = JPopupMenu()
    for (s in state.recent) menu.entry(s.take(60)) { submit(s) }
    if (state.recent.isEmpty()) menu.add(JMenuItem("No recent searches").apply { isEnabled = false })
    else {
        menu.addSeparator()
        val remove = JMenu("Remove from history")
        for (text in state.recent) remove.popupMenu.entry(text.take(60)) {
            state.recent = state.recent - text
            save()
            refresh()
        }
        menu.add(remove)
        menu.entry("Clear history") { state.recent = emptyList(); save(); refresh() }
    }
    val b = nav.getValue("History")
    menu.show(b, b.width, 0)
}

fun Window.providers() {
    val grid = JPanel(GridLayout(0, 2, 10, 2))
    val choices = sources.associateWith { source ->
        if (source == "1337x") { grid.add(label("UnblockNinja", 14, true, blue)); grid.add(label("Search only", 12, false, dim)) }
        val box = JCheckBox(source, source in state.enabled)
        val restricted = state.safe && source in blocked
        box.isEnabled = !restricted
        grid.add(box)
        val report = if (restricted)"Disabled by safe mode" else reports[source] ?: ""
        grid.add(label(report.take(32), 12, false, if (report.startsWith("Failed")) Color(0xFFA18D) else dim).apply { toolTipText = report })
        box
    }
    val frame = panel(BorderLayout(0, 9))
    frame.add(JScrollPane(grid).apply { preferredSize = Dimension(530, 405); verticalScrollBar.unitIncrement = 28 }); frame.add(row(Pill("All") { choices.values.filter { it.isEnabled }.forEach { it.isSelected = true } },
        Pill("None") { choices.values.forEach { it.isSelected = false } },
        Pill("Defaults") { choices.forEach { (name, box) -> box.isSelected = name in State().enabled } },
        Pill("Torznab…") { connectIndexer() },
        Pill("Directory") { browseUrl("https://unblockninja.st/") }), BorderLayout.SOUTH)
    if (JOptionPane.showConfirmDialog(this, frame, "Search providers", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == 0) {
        state.enabled = choices.filterValues { it.isSelected }.keys.toList(); save()
        if (mode != "Bookmarks" && (term.isNotBlank() || mode != "Search")) { stop(); runSearch() } else refresh()
    }
}

fun Window.settings() {
    val theme = JCheckBox("Dark mode", state.darkMode)
    val safe = JCheckBox("Safe mode", state.safe)
    val google = JCheckBox("Google autocomplete", state.google)
    val tabs = JTabbedPane()
    fun section(title: String) = panel(GridLayout(0, 1, 0, 6)).apply {
        border = javax.swing.border.EmptyBorder(16, 18, 16, 18)
        tabs.addTab(title, this)
    }
    val grid = section("General")
    val preferences = section("Search")
    val recent = JCheckBox("Show recent searches and local suggestions", state.showRecent)
    val exact = JCheckBox("Match all words by default", state.defaultExact)
    val details = JCheckBox("Open details in the app", state.inAppDetails)
    val limit = JComboBox(limits.map(::limitLabel).toTypedArray())
    limit.selectedIndex = limits.indexOf(state.resultLimit).coerceAtLeast(0)
    preferences.add(exact)
    preferences.add(row(label("Show up to"), limit))
    preferences.add(label("Search and Bookmarks remember their own sort order.", 13, false, dim))
    grid.add(details)
    grid.add(theme)
    grid.add(safe)
    grid.add(label("Hides known adult labels and both Pirate Bay sources.", 13, false, dim))
    val remember = JCheckBox("Save new searches to history", state.rememberHistory)
    preferences.add(remember)
    preferences.add(recent)
    preferences.add(google)
    preferences.add(label("Sends partial searches to Google. Turn off for local history only.", 13, false, dim))
    grid.add(label("Magnet links", 14, true))
    grid.add(label("Opens with the default magnet app on your system.", 13, false, dim))
    if (JOptionPane.showConfirmDialog(this, tabs, "Settings", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == 0) {
        val themeChanged = state.darkMode != theme.isSelected
        state.darkMode = theme.isSelected
        val changed = state.safe != safe.isSelected
        state.safe = safe.isSelected
        state.rememberHistory = remember.isSelected
        state.google = google.isSelected
        state.showRecent = recent.isSelected
        if (mode == "Search" && state.defaultExact != exact.isSelected) refinements = refinements.copy(exact = exact.isSelected)
        state.defaultExact = exact.isSelected
        state.inAppDetails = details.isSelected
        state.resultLimit = limits[limit.selectedIndex]
        suggestions.hideList()
        save()
        if (changed) switch("Search") else refresh()
        if (themeChanged) changeAppearance()
    }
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
    val alive = JCheckBox("Seeded only", seeded)
    val options = JPanel(GridLayout(0, 1, 0, 4))
    val exact = JCheckBox("Match all search words", current.exact)
    val title = JTextField(current.title, 22)
    if (mode == "Search") options.add(exact) else {
        options.add(JLabel("Title contains"))
        options.add(title)
    }
    val hide = JCheckBox("Hide viewed results", current.hideViewed)
    options.add(hide)
    options.add(alive)
    options.add(JLabel("Uploaded"))
    val dates = JComboBox((UploadWindow.entries.map { it.caption } + "Custom range").toTypedArray())
    dates.selectedIndex = if (current.range == null) current.uploaded.ordinal else dates.itemCount - 1
    options.add(dates)
    fun dateField(day: java.time.LocalDate) = JSpinner(SpinnerDateModel()).apply {
        editor = JSpinner.DateEditor(this, "yyyy-MM-dd")
        value = java.sql.Date.valueOf(day)
    }
    val today = java.time.LocalDate.now()
    val start = dateField(current.range?.start ?: today.minusDays(7))
    val end = dateField(current.range?.endInclusive ?: today)
    val period = row(start, label("to"), end)
    fun showPeriod() {
        val custom = dates.selectedIndex == dates.itemCount - 1
        start.isEnabled = custom
        end.isEnabled = custom
    }
    dates.addActionListener { showPeriod() }
    showPeriod()
    options.add(period)
    val names = if (mode == "Bookmarks") state.saved.map { it.source } else searchSources(state, mode, indexer)
    val list = JPanel(GridLayout(0, 1))
    val choices = names.distinct().sorted().associateWith { name ->
        JCheckBox(name, name !in current.excluded).also { list.add(it) }
    }
    val content = JPanel(BorderLayout(0, 8))
    content.add(options, BorderLayout.NORTH)
    if (choices.isNotEmpty()) {
        options.add(JLabel("Show results from"))
        content.add(JScrollPane(list).apply { preferredSize = Dimension(310, 160) })
    }
    while (JOptionPane.showConfirmDialog(this, content, "Filter results",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
        val preset = UploadWindow.entries.getOrNull(dates.selectedIndex)
        fun day(spinner: JSpinner) = java.sql.Date((spinner.value as java.util.Date).time).toLocalDate()
        val range = if (preset == null) day(start)..day(end) else null
        if (range != null && range.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Choose an end date on or after the start date.")
            continue
        }
        seeded = alive.isSelected
        refinements = ResultFilters(exact.isSelected, hide.isSelected, preset ?: UploadWindow.ANY,
            choices.filterValues { !it.isSelected }.keys.toSet(), title.text.trim(), range)
        refresh(true)
        break
    }
}
