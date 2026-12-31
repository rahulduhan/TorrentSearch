package io.github.rahulduhan.torrentsearch

import java.awt.*
import java.awt.event.*
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.plaf.basic.*

val primaryInk get() = if (night) Color(0x09213B) else Color.WHITE
val insetColor get() = if (night) Color(0x151E2D) else Color(0xE7EEF8)
val warningInk get() = if (night) Color(0xFFBCAB) else Color(0x9D301B)

fun column(gap: Int, vararg children: JComponent) = panel().apply {
    layout = BoxLayout(this, BoxLayout.Y_AXIS)
    children.forEachIndexed { i, c ->
        if (i > 0) add(Box.createVerticalStrut(gap))
        c.alignmentX = 0f
        c.maximumSize = Dimension(Int.MAX_VALUE, c.preferredSize.height)
        add(c)
    }
}

fun line(title: String, control: JComponent, hint: String = "") = panel(BorderLayout(16, 0)).apply {
    border = EmptyBorder(6, 6, 6, 6)
    val name = label(title, 14, true)
    add(if (hint.isEmpty()) name else column(4, name, label(hint, 13, false, dim)))
    add(panel(GridBagLayout()).apply { add(control) }, BorderLayout.EAST)
}

class Switch(name: String, initial: Boolean) : JToggleButton() {
    init {
        setUI(BasicToggleButtonUI())
        getAccessibleContext().accessibleName = name
        isSelected = initial
        isOpaque = false
        isContentAreaFilled = false
        border = null
        isRolloverEnabled = true
        preferredSize = Dimension(48, 30)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
    }
    override fun paintComponent(g: Graphics) {
        val p = g.create() as Graphics2D
        p.smooth()
        if (hasFocus() || model.isRollover && isEnabled) {
            p.color = blue
            p.stroke = BasicStroke(1.5f)
            p.drawRoundRect(1, 1, 45, 27, 27, 27)
        }
        p.color = when {
            !isEnabled -> alpha(dim, 65)
            isSelected -> blue
            night -> Color(0x63748C)
            else -> Color(0x75839A)
        }
        p.fillRoundRect(4, 4, 40, 22, 22, 22)
        p.color = if (isSelected && isEnabled) primaryInk else Color.WHITE
        p.fillOval(if (isSelected) 25 else 7, 7, 16, 16)
        p.dispose()
    }
}

fun segments(labels: List<String>, selected: Int, choose: (Int) -> Unit): JPanel {
    val track = Glass(38, insetColor)
    track.layout = GridLayout(1, labels.size, 4, 0)
    track.border = EmptyBorder(4, 4, 4, 4)
    val buttons = labels.map { text -> Pill(text, style = "segment") {} }
    fun select(index: Int) {
        buttons.forEachIndexed { i, b ->
            b.isSelected = i == index
            b.foreground = if (i == index) primaryInk else foregroundInk
        }
        choose(index)
    }
    buttons.forEachIndexed { i, b ->
        b.addActionListener { select(i) }
        track.add(b)
    }
    select(selected)
    return track
}

fun roundedInput(field: JTextField, name: String): JPanel {
    field.setUI(if (field is JPasswordField) BasicPasswordFieldUI() else BasicTextFieldUI())
    field.accessibleContext.accessibleName = name
    field.isOpaque = false
    field.border = EmptyBorder(9, 14, 9, 14)
    field.font = face(14)
    field.foreground = foregroundInk
    field.caretColor = foregroundInk
    field.selectionColor = blue
    field.selectedTextColor = primaryInk
    return Glass(32, insetColor).apply { add(field) }
}

fun scrolling(content: Component) = JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
    JScrollPane.HORIZONTAL_SCROLLBAR_NEVER).apply {
    setUI(BasicScrollPaneUI())
    isOpaque = false
    viewport.isOpaque = false
    border = null
    viewportBorder = null
    verticalScrollBar.apply {
        unitIncrement = 36
        setUI(object : BasicScrollBarUI() {
            override fun paintTrack(g: Graphics, c: JComponent, r: Rectangle) {}
            override fun paintThumb(g: Graphics, c: JComponent, r: Rectangle) {
                (g as Graphics2D).smooth()
                g.color = alpha(dim, if (isDragging || isThumbRollover) 190 else 105)
                g.fillRoundRect(r.x + 2, r.y, 5, r.height, 5, 5)
            }
            override fun createDecreaseButton(i: Int) = JButton().apply { preferredSize = Dimension(0, 0) }
            override fun createIncreaseButton(i: Int) = createDecreaseButton(i)
        })
        preferredSize = Dimension(10, 8)
        isOpaque = false
    }
}

// Paint inside the window so platform popup backgrounds cannot cover the rounded edges.
class Flyout {
    private val items = mutableListOf<Pill>()
    private var dismiss: () -> Unit = {}
    fun entry(text: String, checked: Boolean = false, action: () -> Unit) {
        items += Pill(text, if (checked) "Tick" else "", "quiet") {
            dismiss()
            action()
        }.apply {
            horizontalAlignment = SwingConstants.LEFT
            isSelected = checked
            foreground = foregroundInk
            border = EmptyBorder(8, 12, 8, 12)
        }
    }

    fun surface(maxHeight: Int): JPanel {
        val rows = panel(GridLayout(0, 1, 0, 2))
        items.forEach { rows.add(it) }
        return Glass(32, surfaceColor).apply {
            border = EmptyBorder(8, 8, 8, 8)
            val pref = rows.preferredSize
            add(if (pref.height + 16 > maxHeight) scrolling(rows) else rows)
            preferredSize = Dimension((pref.width + 30).coerceIn(194, 460), minOf(maxHeight, pref.height + 16))
        }
    }

    fun show(anchor: JComponent, x: Int = 0, y: Int = anchor.height + 5) {
        val root = anchor.rootPane ?: return
        val previous = root.glassPane
        val layer = panel().apply { layout = null }
        val card = surface(root.height - 24)
        val point = SwingUtilities.convertPoint(anchor, x, y, root)
        val size = card.preferredSize
        val left = point.x.coerceIn(8, maxOf(8, root.width - size.width - 8))
        val top = point.y.coerceIn(8, maxOf(8, root.height - size.height - 8))
        card.setBounds(left, top, size.width, size.height)
        layer.add(card)
        dismiss = {
            layer.isVisible = false
            root.glassPane = previous
            anchor.requestFocusInWindow()
        }
        layer.addMouseListener(object : MouseAdapter() {
            override fun mousePressed(e: MouseEvent) = dismiss()
        })
        layer.addMouseWheelListener { it.consume() }
        layer.isFocusCycleRoot = true
        layer.registerKeyboardAction({ dismiss() }, KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        items.forEachIndexed { i, b ->
            for ((key, step) in listOf("UP" to -1, "DOWN" to 1)) {
                b.registerKeyboardAction({
                    val next = items[Math.floorMod(i + step, items.size)]
                    next.requestFocusInWindow()
                    next.scrollRectToVisible(Rectangle(next.size))
                }, KeyStroke.getKeyStroke(key), JComponent.WHEN_FOCUSED)
            }
            b.registerKeyboardAction({ b.doClick() }, KeyStroke.getKeyStroke("ENTER"), JComponent.WHEN_FOCUSED)
        }
        root.glassPane = layer
        layer.isVisible = true
        (items.firstOrNull { it.isSelected } ?: items.firstOrNull())?.requestFocusInWindow()
    }
}

fun picker(options: List<String>, selected: Int, change: (Int) -> Unit): Pill {
    val button = Pill(options[selected], "Down") {}
    button.horizontalTextPosition = SwingConstants.LEFT
    button.iconTextGap = 10
    button.addActionListener {
        val list = Flyout()
        options.forEachIndexed { i, name ->
            list.entry(name, button.text == name) {
                button.text = name
                change(i)
            }
        }
        list.show(button)
    }
    return button
}
