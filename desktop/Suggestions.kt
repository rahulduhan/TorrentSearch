package io.github.rahulduhan.torrentsearch

import java.awt.*
import java.awt.event.*
import java.util.concurrent.Future
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.event.*

// The field and its suggestions live in one surface. Opening it never moves the results.
class SearchArea(val w: Window, page: JPanel): JLayeredPane() {
    private val suggestions = w.suggestions
    private val veil = object: JComponent() {
        override fun paintComponent(g: Graphics) {
            g.color = if (night) Color(8, 12, 21, 159) else Color(227, 236, 250, 157)
            g.fillRoundRect(0, 0, width, height, 32, 32)
        }
    }
    private val shell = object: Glass() {
        override fun paintComponent(g: Graphics) {
            val open = suggestions.isVisible
            (g as Graphics2D).surface(width, height, if (open)42 else 54,
                if (open) surfaceColor else cardColor, if (open)65 else 35)
        }
    }
    private val content = page
    init {
        val input = panel().apply {
            border = EmptyBorder(8, 18, 8, 9)
            preferredSize = Dimension(0, 54)
            add(label("").apply { icon = Symbol("Search", 22); foreground = dim; border = EmptyBorder(0, 0, 0, 13) }, BorderLayout.WEST)
            add(w.query)
            add(w.go, BorderLayout.EAST)
        }
        shell.add(input, BorderLayout.NORTH)
        shell.add(suggestions)
        veil.isVisible = false
        veil.addMouseListener(object: MouseAdapter() {
            override fun mousePressed(e: MouseEvent) { suggestions.hideList() }
        })
        add(content)
        setLayer(content, 0)
        add(veil)
        setLayer(veil, 1)
        add(shell)
        setLayer(shell, 2)
        suggestions.onChange = { doLayout(); revalidate(); repaint() }
    }
    override fun doLayout() {
        content.setBounds(0, 79, width, (height-79).coerceAtLeast(0))
        veil.setBounds(0, 54, width, height-54)
        veil.isVisible = suggestions.isVisible
        shell.setBounds(0, 0, width, 54+if (suggestions.isVisible) suggestions.preferredSize.height else 0)
    }
}

class Suggestions(private val w: Window): JPanel(GridLayout(0, 1)) {
    private val field = w.query
    private val timer = Timer(260) { request() }.apply { isRepeats = false }
    private var job: Future<*>? = null
    private var version = 0
    private var values = emptyList<String>()
    private var selected = -1
    var onChange: () -> Unit = {}
    init {
        isOpaque = false
        isVisible = false
        border = EmptyBorder(6, 8, 8, 8)
        field.document.addDocumentListener(object: DocumentListener {
            override fun changedUpdate(e: DocumentEvent) = changed()
            override fun removeUpdate(e: DocumentEvent) = changed()
            override fun insertUpdate(e: DocumentEvent) = changed()
        })
        field.addFocusListener(object: FocusAdapter() {
            override fun focusLost(e: FocusEvent) { hideList() }
        })
        field.addKeyListener(object: KeyAdapter() {
            override fun keyPressed(e: KeyEvent) {
                if (!isVisible) return
                when (e.keyCode) {
                    KeyEvent.VK_DOWN -> select((selected+1)%values.size)
                    KeyEvent.VK_UP -> select(if (selected<=0) values.lastIndex else selected-1)
                    KeyEvent.VK_ESCAPE -> hideList()
                    KeyEvent.VK_ENTER -> if (!choose()) return
                    else -> return
                }
                e.consume()
            }
        })
    }
    override fun paintComponent(g: Graphics) {
        g.color = alpha(foregroundInk, 29)
        g.drawLine(20, 0, width-20, 0)
    }
    private fun select(index: Int) {
        selected = index
        components.forEachIndexed { i, c ->
            (c as Pill).isSelected = i == index
            c.foreground = if (i == index) foregroundInk else dim
        }
    }
    fun display(items: List<String>) {
        val previous = values.getOrNull(selected)
        values = items.map { it.trim() }.filter { it.isNotEmpty() && (!w.state.safe || !explicit.containsMatchIn(it)) }
            .distinctBy { it.lowercase() }.take(6)
        removeAll()
        for ((index, s) in values.withIndex()) {
            val kind = if (s in w.state.recent)"History" else "Search"
            val option = Pill(s, kind, "quiet") { w.submit(s) }.apply {
                isFocusable = false
                horizontalAlignment = SwingConstants.LEFT
                font = field.font
                iconTextGap = 15
                border = EmptyBorder(0, 14, 0, 14)
                preferredSize = Dimension(0, 40)
                addMouseMotionListener(object: MouseMotionAdapter() {
                    override fun mouseMoved(e: MouseEvent) { select(index) }
                })
            }
            add(option)
        }
        select(values.indexOfFirst { it == previous })
        isVisible = values.isNotEmpty()
        onChange()
    }
    fun hideList() {
        timer.stop()
        job?.cancel(true)
        version++
        selected = -1
        values = emptyList()
        isVisible = false
        onChange()
    }
    fun choose(): Boolean {
        if (!isVisible) return false
        val s = values.getOrNull(selected) ?: return false
        w.submit(s)
        return true
    }
    private fun changed() {
        w.updateGo()
        timer.stop()
        job?.cancel(true)
        version++
        selected = -1
        if (!field.hasFocus() || field.text.trim().length<2) { hideList(); return }
        val q = field.text.trim()
        display(w.state.recentSuggestions().filter { it.startsWith(q, true) }+values.filter { it.startsWith(q, true) })
        if (w.state.google) timer.restart()
    }
    private fun request() {
        val q = field.text.trim()
        val id = version
        val local = w.state.recentSuggestions().filter { it.startsWith(q, true) }
        job = actions.submit {
            runCatching { suggestionsFor(q) }
                .onSuccess { items -> later { if (id == version && field.hasFocus()) display(local+items) } }
        }
    }
}
