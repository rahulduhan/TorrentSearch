package io.github.rahulduhan.torrentsearch

import java.awt.*
import java.awt.event.*
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.plaf.basic.BasicScrollBarUI

fun Window.emptyView(start: Boolean): JPanel {
    val column = panel()
    column.layout = BoxLayout(column, BoxLayout.Y_AXIS)
    fun center(c: JComponent, gap: Int = 10) {
        c.alignmentX = .5f
        column.add(c)
        column.add(Box.createVerticalStrut(gap))
    }
    val headline = when {
        start -> "What are you looking for?"
        pending>0 -> "Searching…"
        mode == "Bookmarks" -> "No bookmarks to show"
        reports.isEmpty() -> "No providers enabled"
        else -> "No matches found"
    }
    val caption = when {
        start -> "Search by name or try a suggestion below."
        pending>0 -> "Waiting for $pending providers"
        mode == "Bookmarks" -> "Use the bookmark icon on a result to save it here."
        else -> "Check your providers or change the filters."
    }
    center(Lens(), 6)
    center(label(headline, 24, true))
    center(label(caption, 15, false, dim), 24)
    if (start) {
        val chips = panel(FlowLayout(FlowLayout.CENTER, 8, 0))
        for (s in state.recent.filter { it.length<22 }.plus(listOf("Ubuntu", "Debian", "Blender")).distinct().take(3)) {
            chips.add(Pill(s) { submit(s) })
        }
        center(chips)
    } else if (pending == 0 && mode != "Bookmarks") center(Pill("Providers", "Providers") { providers() })
    return panel(GridBagLayout()).apply { add(column) }
}

fun Window.results(): JScrollPane {
    val list = panel()
    list.layout = BoxLayout(list, BoxLayout.Y_AXIS)
    for (h in visibleHits) {
        val item = Glass(25, cardColor)
        item.maximumSize = Dimension(Int.MAX_VALUE, 80)
        item.preferredSize = Dimension(600, 80)
        item.border = EmptyBorder(13, 17, 13, 10)
        val info = panel(GridLayout(2, 1, 0, 3))
        info.add(label(h.title, 15, true))
        val metadata = listOf(h.source, if (h.cat == "Adult") "NSFW" else h.cat, h.size(), h.day, if (h.seeds>=0)"${h.seeds} seeds" else "", if (h.peers>=0)"${h.peers} peers" else "").filter(String::isNotEmpty)
        info.add(label(metadata.joinToString("   ·   "), 13, false, dim))
        info.cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        info.addMouseListener(object: MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) { details(h) }
        })
        item.add(info)
        val saved = state.saved.any { it.key() == h.key() }
        val star = Pill("", "Bookmarks", "quiet") { toggle(h) }.apply {
            isSelected = saved
            foreground = if (saved) blue else dim
            toolTipText = if (saved)"Remove bookmark" else "Save bookmark"
        }
        val magnet = Pill("Magnet", "Magnet", "primary") { action(h, "Magnet") }
        magnet.toolTipText = "Open with the system default magnet app"
        val file = Pill("Torrent", "Torrent") { action(h, "Torrent") }
        file.toolTipText = if (h.file.isBlank())"Save .torrent to Downloads • iTorrents cache if needed" else "Save .torrent to Downloads"
        val menu = JPopupMenu()
        menu.entry("Details") { details(h) }
        menu.entry("Open source") { browseUrl(h.page) }
        menu.entry("Copy magnet") { action(h, "Copy magnet") }
        menu.entry("Copy torrent link") { action(h, "Copy torrent link") }
        menu.entry("Copy source link") { copy(h.page) }
        val more = Pill("", "More", "quiet") {}
        more.addActionListener { menu.show(more, -130, more.height) }
        item.componentPopupMenu = menu
        item.add(panel(GridBagLayout()).apply { add(row(magnet, file, star, more)) }, BorderLayout.EAST)
        list.add(item)
        list.add(Box.createVerticalStrut(9))
    }
    return JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER).apply {
        isOpaque = false
        viewport.isOpaque = false
        border = null
        verticalScrollBar.apply {
            unitIncrement = 40
            preferredSize = Dimension(8, 8)
            isOpaque = false
            setUI(object: BasicScrollBarUI() {
                override fun paintTrack(g: Graphics, c: JComponent, r: Rectangle) {}
                override fun paintThumb(g: Graphics, c: JComponent, r: Rectangle) { g.color = alpha(dim, 80); g.fillRoundRect(r.x+2, r.y, 5, r.height, 5, 5) }
                override fun createDecreaseButton(i: Int) = JButton().apply { preferredSize = Dimension(0, 0) }
                override fun createIncreaseButton(i: Int) = createDecreaseButton(i)
            })
        }
    }
}

fun Window.details(h: Hit) {
    markViewed(h)
    val text = JTextArea(listOf(h.title, h.source+"   ·   "+h.cat+"   ·   "+h.size(), h.day, h.swarm(), h.hash, h.note).filter { it.isNotEmpty() }.joinToString("\n\n"), 12, 40)
    text.isEditable = false
    text.lineWrap = true
    text.wrapStyleWord = true
    text.caretPosition = 0
    when (JOptionPane.showOptionDialog(this, JScrollPane(text), "Details", 0, -1, null, arrayOf("Magnet", "Torrent", "Open source", "Close"), "Close")) {
        0 -> action(h, "Magnet")
        1 -> action(h, "Torrent")
        2 -> browseUrl(h.page)
    }
}
