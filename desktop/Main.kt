package io.github.rahulduhan.torrentsearch

import java.awt.*
import java.awt.datatransfer.StringSelection
import java.awt.event.*
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.util.concurrent.*
import javax.swing.*
import javax.swing.border.EmptyBorder

fun later(action: () -> Unit) = SwingUtilities.invokeLater(action)

fun workers(n: Int) = Executors.newFixedThreadPool(n) { Thread(it).apply { isDaemon = true } }
val network = workers(6)
val actions = workers(3)

class Window(val file: File): JPanel(BorderLayout(28, 0)) {
    val state = loadState(file)
    var indexer: Indexer? = null
    val refineButton = Pill("Filters", "Settings") { refine() }
    val retry = Pill("Retry failed") { runSearch(retryOnly = true) }
    val query = SearchField()
    val suggestions = Suggestions(this)
    val nav = mutableMapOf<String, Pill>()
    val heading = label("Search", 26, true)
    val status = label("", 13, false, dim)
    val providerCount = label("", 12, false, dim)
    val go = Pill("", "Go", "primary") { if (canStop()) stop() else submit() }
    val body = panel()
    private var highlight: Point? = null
    val filter = Pill("All categories", "Down", "quiet") { filters() }
    val sorts = SortBy.entries.associateWith { by -> Pill(by.caption) { sortBy(by) } }
    val found = mutableListOf<Hit>()
    val reports = linkedMapOf<String, String>()
    val jobs = mutableListOf<Future<*>>()
    var generation = 0
    var pending = 0
    var mode = "Search"
    var term = ""
    var category = "All categories"
    var refinements = ResultFilters()
    val viewed = mutableSetOf<String>()
    var seeded = false
    var order: SortBy? = null
    var descending = true
    fun sortBy(by: SortBy) {
        descending = if (order == by)!descending else true
        order = by
        if (mode == "Search" || mode == "Bookmarks") {
            if (mode == "Search") {
                state.searchSort = order
                state.searchDescending = descending
            } else {
                state.savedSort = order
                state.savedDescending = descending
            }
            save()
        }
        refresh(resetScroll = true)
    }
    var visibleHits = listOf<Hit>()
    fun enabled() = sources.filter { it in state.enabled && !(state.safe && it in blocked) }
    override fun paintComponent(g: Graphics) {
        with(g as Graphics2D) {
            color = canvasColor
            fillRect(0, 0, width, height)
            if (isWindows) return
            if (!night) {
                glow(40, 0, 620, Color(114, 184, 255, 93))
                glow(20, height, 480, Color(159, 135, 255, 62))
                glow(width, 0, 460, Color(124, 209, 233, 55))
                return
            }
            glow(100, 10, 540, Color(45, 96, 160, 85))
            glow(0, height, 480, Color(91, 61, 158, 65))
            glow(width, 0, 500, Color(44, 70, 122, 46))
            highlight?.let { glow(it.x, it.y, 215, Color(160, 196, 255, 17)) }
        }
    }
    init {
        minimumSize = Dimension(950, 590)
        setSize(1140, 730)
        border = EmptyBorder(14, 14, 14, 25)
        val side = Glass(42, if (night) Color(145, 172, 223, 16) else alpha(Color.WHITE, 130)).apply {
            preferredSize = Dimension(216, 0)
            border = EmptyBorder(28, 13, 18, 13)
        }
        val stack = panel()
        stack.layout = BoxLayout(stack, BoxLayout.Y_AXIS)
        fun addNav(s: String, block: () -> Unit) {
            val b = Pill(s, s, "nav", block)
            nav[s] = b
            stack.add(b)
            stack.add(Box.createVerticalStrut(5))
        }
        fun section(s: String) {
            stack.add(label(s, 12, true, dim).apply { border = EmptyBorder(0, 13, 9, 0); alignmentX = 0f })
        }
        stack.add(label("TorrentSearch", 21, true).apply { border = EmptyBorder(0, 12, 34, 0); alignmentX = 0f })
        section("Discover")
        modes.take(3).forEach { s -> addNav(s) { switch(s) } }
        stack.add(Box.createVerticalStrut(25))
        section("Library")
        addNav("Bookmarks") { switch("Bookmarks") }; addNav("History") { history() }
        stack.add(Box.createVerticalGlue())
        addNav("Providers") { providers() }
        addNav("Settings") { settings() }
        providerCount.border = EmptyBorder(10, 14, 0, 0)
        providerCount.alignmentX = 0f
        stack.add(providerCount)
        side.add(stack)
        add(side, BorderLayout.WEST)
        val page = panel(BorderLayout(0, 18))
        go.preferredSize = Dimension(38, 38)
        go.toolTipText = "Search or stop"
        val bar = panel().apply {
            add(heading); add(row(filter, refineButton, *sorts.values.toTypedArray(), Pill("", "More") {}.apply { addActionListener { this@Window.more(this) } }), BorderLayout.EAST)
        }
        page.add(bar, BorderLayout.NORTH)
        page.add(body)
        page.add(panel().apply {
            add(status)
            add(retry, BorderLayout.EAST)
        }, BorderLayout.SOUTH)
        val content = panel().apply {
            border = EmptyBorder(13, 0, 5, 0)
            add(SearchArea(this@Window, page))
        }
        add(content)
        query.addActionListener { if (!suggestions.choose()) submit() }
        registerKeyboardAction( { query.requestFocusInWindow(); query.selectAll() }, shortcut("meta F"), WHEN_IN_FOCUSED_WINDOW)
        if (!GraphicsEnvironment.isHeadless()) {
            // Keep highlights subtle and stop repainting when the pointer rests.
            val shimmer = Timer(45) {
                val next = mousePosition
                if (next != highlight) { highlight = next; repaint() }
            }
            addHierarchyListener { if (isShowing) shimmer.start() else shimmer.stop() }
        }
        switch("Search")
    }
    fun save() { runCatching { writeJson(file, state) }.onFailure { status.text = "Could not save settings: "+it.message } }
    private fun canStop() = pending>0 && query.text.trim() == term
    fun updateGo() {
        go.icon = Symbol(if (canStop())"Stop" else "Go", 19)
        go.toolTipText = if (canStop())"Stop search" else "Search"
    }
    fun stop() {
        generation++
        jobs.forEach { it.cancel(true) }; jobs.clear(); pending = 0
        reports.replaceAll { _, v -> if (v == "Searching")"Stopped" else v }
        refresh()
    }
    fun switch(s: String) {
        stop()
        suggestions.hideList()
        mode = s
        term = ""
        reports.clear()
        found.clear()
        category = categories.first()
        seeded = false
        refinements = state.initialFilters(s)
        viewed.clear()
        order = state.initialSort(s)
        descending = state.initialDirection(s)
        query.text = ""
        if (s == "Latest" || s == "Top") runSearch() else refresh()
        if (s == "Search") query.requestFocusInWindow()
    }
    fun submit(text: String = query.text.trim()) {
        if (text.isBlank()) { switch("Search"); return }
        if (mode != "Search") { order = state.searchSort; descending = state.searchDescending }
        stop()
        if (mode != "Search") refinements = state.initialFilters("Search")
        if (term != text) viewed.clear()
        mode = "Search"
        term = text
        if (query.text != term) query.text = term
        suggestions.hideList()
        if (state.rememberHistory) state.recent = (listOf(term)+state.recent).distinct().take(20)
        save()
        runSearch()
    }
    fun runSearch(retryOnly: Boolean = false) {
        if (!retryOnly) {
            found.clear()
            reports.clear()
        }
        val ticket = generation
        val q = term
        val group = category
        val section = mode
        val session = indexer
        val active = searchSources(state, mode, session).filter { !retryOnly || reports[it]?.startsWith("Failed") == true }
        pending = active.size
        for (name in active) {
            reports[name] = "Searching"
            jobs += network.submit {
                val result = runCatching { search(name, q, section, group, session) }
                later {
                    if (ticket != generation) return@later
                    result.onSuccess { hits ->
                        found.addAll(hits)
                        reports[name] = "${hits.size} results"
                    }.onFailure { reports[name] = providerFailure(it) }
                    pending--
                    refresh()
                }
            }
        }
        refresh()
    }
    fun refresh(resetScroll: Boolean = false) {
        val start = mode == "Search" && term.isEmpty()
        heading.text = if (mode == "Search" && !start)"Results" else mode
        nav.forEach { (s, b) -> b.isSelected = s == mode; b.foreground = if (s == mode) foregroundInk else dim }
        updateGo()
        filter.text = category
        refineButton.isSelected = seeded || refinements != ResultFilters()
        refineButton.foreground = if (refineButton.isSelected) blue else foregroundInk
        sorts.forEach { (by, b) ->
            b.isSelected = by == order
            b.text = by.caption+if (!b.isSelected)"" else if (descending)"  ↓" else "  ↑"
            b.foreground = if (b.isSelected) blue else foregroundInk
            b.toolTipText = "Sort by "+by.caption.lowercase()+" • click again to reverse"
        }
        providerCount.text = "${searchSources(state, "Search", indexer).size} providers enabled"
        val data = if (mode == "Bookmarks") state.saved else found
        val rows = prepareResults(data, state.safe, category, seeded, order, descending, refinements.predicate(term, viewed), if (mode == "Search") state.resultLimit else 0)
        visibleHits = rows
        val failed = reports.values.count { it.startsWith("Failed") }
        retry.isVisible = pending == 0 && failed > 0
        status.text = when {
            start -> if (state.google)"Google suggestions on   ·   $findShortcut to search" else "Local suggestions   ·   $findShortcut to search"
            mode == "Bookmarks" -> "${rows.size} saved"
            else -> "${rows.size} results    ·    ${reports.size-pending} of ${reports.size} providers finished"+if (failed>0)"    ·    $failed failed" else ""
        }
        val offset = if (resetScroll)0 else (body.components.firstOrNull() as? JScrollPane)?.verticalScrollBar?.value ?: 0
        body.removeAll()
        if (rows.isEmpty()) body.add(emptyView(start)) else {
            val scroll = results()
            body.add(scroll)
            if (offset>0) later { scroll.verticalScrollBar.value = offset }
        }
        body.revalidate()
        body.repaint()
    }
    fun toggle(h: Hit) {
        state.saved = if (state.saved.any { it.key() == h.key() }) state.saved.filterNot { it.key() == h.key() } else listOf(h)+state.saved
        save()
        refresh()
    }
    fun markViewed(h: Hit) {
        if (viewed.add(h.key()) && refinements.hideViewed) refresh()
    }
    fun action(h: Hit, kind: String) {
        status.text = "Preparing $kind…"
        actions.submit {
            runCatching {
                val resolved = h.resolve()
                when (kind) {
                    "Magnet" -> { "Sent to "+openMagnet(resolved.magnet()) }
                    "Torrent" -> "Saved in Downloads   ·   "+download(resolved).name
                    else -> {
                        val link = if (kind == "Copy magnet") resolved.magnet() else resolved.downloadUrl()
                        later { copy(link) }; "Link copied"
                    }
                }
            }.onSuccess { later { markViewed(h); status.text = it } }.onFailure { later { status.text = it.message ?: "Unable to open result" } }
        }
    }
}

fun copy(text: String) = Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)

fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "--test" -> { tests(); extraTests() }
        "--icon" -> makeIcon(File(args[1]))
        else -> later {
            val smoke = args.firstOrNull() == "--smoke"
            try {
                if (!smoke) UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
                cacheDirectory = File(settingsDirectory(), "cache")
                val file = if (smoke) Files.createTempDirectory("ts-test").resolve("state.json").toFile()
                    else File(settingsDirectory(), "state.json")
                applyTheme(loadState(file).darkMode)
                val w = Window(file)
                if (smoke) smokeTest(w) else JFrame("TorrentSearch").apply {
                    defaultCloseOperation = JFrame.EXIT_ON_CLOSE
                    install(w)
                    minimumSize = w.minimumSize
                    size = w.size
                    setLocationRelativeTo(null)
                    isVisible = true
                    w.query.requestFocusInWindow()
                }
            } catch (t: Throwable) { t.printStackTrace(); if (smoke) kotlin.system.exitProcess(1) else JOptionPane.showMessageDialog(null, "Cannot open TorrentSearch: "+t.message) }
        }
    }
}
