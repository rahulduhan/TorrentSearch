package io.github.rahulduhan.torrentsearch

import java.awt.*
import java.awt.geom.*
import javax.swing.*
import javax.swing.border.EmptyBorder
import javax.swing.plaf.basic.BasicButtonUI

var night = true
    private set
val foregroundInk get() = if (night) Color(0xF3F5FE) else Color(0x142238)
val dim get() = if (night) Color(0xB0BDD4) else Color(0x445671)
val blue get() = if (night) Color(0x91C3FF) else Color(0x145FB5)
val canvasColor get() = when {
    isWindows -> if (night) Color(0x202020) else Color(0xF3F3F3)
    night -> Color(0x0D111B)
    else -> Color(0xF3F7FF)
}
val surfaceColor get() = if (night) Color(0x202836) else Color(0xF9FBFF)
val cardColor get() = if (night) alpha(Color.WHITE, 14) else alpha(Color.WHITE, 185)
val clear = Color(0, 0, 0, 0)

fun alpha(c: Color, a: Int) = Color(c.red, c.green, c.blue, a)

fun face(n: Int, bold: Boolean = false) = Font(if (isMac) "Helvetica Neue" else if (isWindows) "Segoe UI" else "SansSerif", if (bold) Font.BOLD else Font.PLAIN, n)

fun label(s: String, n: Int = 14, bold: Boolean = false, c: Color = foregroundInk) = JLabel(s).apply {
    putClientProperty("html.disable", true)
    font = face(n, bold)
    foreground = c
}

fun panel(layout: LayoutManager = BorderLayout()) = JPanel(layout).apply { isOpaque = false }

fun row(vararg parts: Component) = panel(FlowLayout(FlowLayout.LEFT, 7, 0)).apply { parts.forEach { add(it) } }

fun Graphics2D.smooth() {
    setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
}

fun Graphics2D.surface(w: Int, h: Int, r: Int, fill: Color, shine: Int = 35) {
    smooth()
    val radius = if (isWindows) minOf(r, 16) else r
    color = fill
    fillRoundRect(0, 0, w, h, radius, radius)
    paint = GradientPaint(0f, 0f, alpha(foregroundInk, shine), w*.2f, h.toFloat(), alpha(foregroundInk, 5))
    drawRoundRect(0, 0, w-1, h-1, radius, radius)
}

fun Graphics2D.glow(x: Int, y: Int, r: Int, tint: Color) {
    paint = RadialGradientPaint(x.toFloat(), y.toFloat(), r.toFloat(), floatArrayOf(0f, 1f), arrayOf(tint, alpha(tint, 0)))
    fillRect(x-r, y-r, r*2, r*2)
}

open class Glass(val radius: Int = 32, val tint: Color = alpha(foregroundInk, 13)): JPanel(BorderLayout()) {
    init { isOpaque = false }
    override fun paintComponent(g: Graphics) { (g as Graphics2D).surface(width, height, radius, tint) }
}

class Symbol(val name: String, val size: Int = 18): Icon {
    override fun getIconWidth() = size
    override fun getIconHeight() = size
    override fun paintIcon(c: Component, g: Graphics, x: Int, y: Int) {
        val p = g.create() as Graphics2D
        with(p) {
            smooth()
            translate(x, y)
            scale(size/24.0, size/24.0)
            color = c.foreground
            stroke = BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            fun path(vararg points: Int) { for (i in 2 until points.size step 2) drawLine(points[i-2], points[i-1], points[i], points[i+1]) }
            when (name) {
                "Search" -> { drawOval(3, 3, 13, 13); path(15, 15, 21, 21) }
                "Latest" -> { drawOval(3, 3, 18, 18); path(12, 7, 12, 12, 16, 14) }
                "Top" -> { path(3, 17, 10, 10, 14, 14, 21, 6); path(15, 6, 21, 6, 21, 12) }
                "Bookmarks" -> { path(5, 21, 5, 4, 19, 4, 19, 21, 12, 16, 5, 21) }
                "Providers" -> { for (i in listOf(3, 14)) { drawRoundRect(2, i, 20, 7, 5, 5); fillOval(5, i+2, 3, 3) } }
                "Settings" -> { path(3, 7, 6, 7); drawOval(6, 4, 6, 6); path(12, 7, 21, 7); path(3, 17, 12, 17); drawOval(12, 14, 6, 6); path(18, 17, 21, 17) }
                "Magnet" -> { drawArc(4, 3, 16, 16, 0, 180); drawArc(9, 8, 6, 6, 0, 180); path(4, 11, 4, 20, 9, 20, 9, 11); path(15, 11, 15, 20, 20, 20, 20, 11) }
                "Torrent" -> { path(12, 3, 12, 16); path(6, 10, 12, 16, 18, 10); path(3, 16, 3, 21, 21, 21, 21, 16) }
                "Go" -> { path(4, 12, 20, 12); path(13, 5, 20, 12, 13, 19) }
                "Stop" -> fillRoundRect(5, 5, 14, 14, 5, 5)
                "More" -> for (i in listOf(3, 10, 17)) fillOval(i, 10, 4, 4)
                "Tick" -> path(4, 12, 10, 18, 20, 6)
                "Close" -> { path(5, 5, 19, 19); path(19, 5, 5, 19) }
                "Down" -> path(5, 9, 12, 16, 19, 9)
                "History" -> { path(3, 9, 3, 4); path(3, 9, 8, 9); drawArc(4, 4, 16, 16, 155, -295); path(12, 8, 12, 12, 16, 14) }
            }
            dispose()
        }
    }
}

class Pill(s: String, iconName: String = "", val style: String = "", action: () -> Unit): JButton(s) {
    init {
        putClientProperty("html.disable", true)
        setUI(BasicButtonUI())
        isContentAreaFilled = false
        isOpaque = false
        isBorderPainted = false
        isFocusPainted = false
        isRolloverEnabled = true
        foreground = if (style == "primary") primaryInk else if (style == "nav") dim else foregroundInk
        font = face(if (style == "nav")15 else 13, style == "primary")
        border = EmptyBorder(8, if (s.isBlank())8 else 14, 8, if (s.isBlank())8 else 14)
        if (iconName.isNotEmpty()) icon = Symbol(iconName, if (style == "nav")20 else 16)
        if (style == "nav") { horizontalAlignment = LEFT; iconTextGap = 12; maximumSize = Dimension(210, 43); alignmentX = 0f }
        isFocusable = true
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        addActionListener { action() }
    }
    override fun paintComponent(g: Graphics) {
        val lit = model.isRollover || hasFocus()
        val fill = when {
            style == "primary" || (style == "segment" && isSelected) -> blue
            style == "segment" && !lit -> clear
            isSelected -> alpha(blue, 47)
            model.isPressed -> alpha(foregroundInk, 45)
            lit -> alpha(foregroundInk, 31)
            style == "nav" || style == "quiet" -> clear
            else -> alpha(foregroundInk, 15)
        }
        if (fill.alpha>0)(g as Graphics2D).surface(width, height, height, fill, if (lit)70 else 33)
        if (hasFocus()) {
            val ring = g.create() as Graphics2D
            ring.smooth()
            ring.color = if (fill == blue) primaryInk else blue
            ring.stroke = BasicStroke(1.5f)
            ring.drawRoundRect(2, 2, width - 5, height - 5, height - 5, height - 5)
            ring.dispose()
        }
        super.paintComponent(g)
    }
}

class SearchField: JTextField() {
    init { isOpaque = false; foreground = foregroundInk; caretColor = foregroundInk; font = face(17); border = EmptyBorder(0, 0, 0, 0); selectionColor = if (night) Color(0x355582) else Color(0xA6D1FF); selectedTextColor = foregroundInk }
    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        if (text.isEmpty()) {
            g.color = dim
            g.font = font
            g.drawString("Search torrents", 1, height/2+6)
        }
    }
}

class Lens: JComponent() {
    init { preferredSize = Dimension(200, 145); alignmentX = .5f }
    override fun paintComponent(g: Graphics) {
        with(g as Graphics2D) {
            smooth()
            translate(width/2, height/2)
            glow(0, 0, 72, Color(80, 141, 255, 54))
            stroke = BasicStroke(1f)
            color = alpha(blue, 30)
            drawOval(-61, -61, 122, 122)
            drawOval(-48, -48, 96, 96)
            stroke = BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            paint = GradientPaint(-26f, -30f, Color(0xDCEEFF), 32f, 35f, Color(0x7595FF))
            drawLine(13, 13, 32, 32)
            drawOval(-33, -33, 52, 52)
            color = alpha(blue, 48)
            fillOval(-32, -32, 50, 50)
            color = Color(0xC3DCFF)
            fillOval(32, -43, 6, 6)
            fillOval(-53, 31, 4, 4)
        }
    }
}

fun applyTheme(dark: Boolean) {
    night = dark
    val bg = surfaceColor
    for (type in listOf("Panel", "Label", "List", "TextArea", "Button", "CheckBox", "Menu", "PopupMenu", "MenuItem", "CheckBoxMenuItem", "MenuBar", "OptionPane", "ScrollPane", "Viewport", "ToolTip", "TextField", "ComboBox", "PasswordField", "TabbedPane")) {
        UIManager.put("$type.background", bg)
        UIManager.put("$type.foreground", foregroundInk)
        UIManager.put("$type.font", face(14))
        UIManager.put("$type.selectionBackground", if (night) Color(0x365379) else Color(0xCDE5FF))
        UIManager.put("$type.selectionForeground", foregroundInk)
    }
    UIManager.put("PopupMenu.border", EmptyBorder(6, 6, 6, 6))
    UIManager.put("ScrollPane.border", EmptyBorder(0, 0, 0, 0))
    UIManager.put("MenuItem.acceleratorForeground", dim)
}
