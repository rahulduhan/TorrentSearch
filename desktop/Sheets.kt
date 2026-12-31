package io.github.rahulduhan.torrentsearch

import java.awt.*
import java.awt.event.*
import javax.swing.*
import javax.swing.border.EmptyBorder

fun sheetCard(title: String, body: JComponent, actions: List<String>, finish: (Int) -> Unit): JPanel {
    val card = Glass(44, surfaceColor)
    card.border = EmptyBorder(21, 23, 20, 23)
    val header = panel()
    header.border = EmptyBorder(0, 0, 16, 0)
    header.add(label(title, 21, true))
    header.add(Pill("", "Close", "quiet") { finish(-1) }.apply {
        accessibleContext.accessibleName = "Close"
        toolTipText = "Close"
    }, BorderLayout.EAST)
    card.add(header, BorderLayout.NORTH)
    card.add(body)
    val footer = panel(FlowLayout(FlowLayout.RIGHT, 6, 0))
    footer.border = EmptyBorder(18, 0, 0, 0)
    for (i in actions.indices.reversed()) {
        footer.add(Pill(actions[i], style = if (i == 0) "primary" else "") { finish(i) }.apply {
            border = EmptyBorder(9, 19, 9, 19)
        })
    }
    card.add(footer, BorderLayout.SOUTH)
    return card
}

fun Window.sheet(title: String, body: JComponent, vararg actions: String): Int {
    suggestions.hideList()
    val owner = SwingUtilities.getWindowAncestor(this)
    val dialog = JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL)
    dialog.isUndecorated = true
    dialog.defaultCloseOperation = WindowConstants.DISPOSE_ON_CLOSE
    val translucent = dialog.graphicsConfiguration.device.isWindowTranslucencySupported(
        GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)
    dialog.background = if (translucent) clear else surfaceColor
    dialog.rootPane.isOpaque = false
    dialog.rootPane.border = null
    var choice = -1
    val card = sheetCard(title, body, actions.toList()) { choice = it; dialog.dispose() }
    dialog.contentPane = card
    val root = dialog.rootPane
    val footer = (card.layout as BorderLayout).getLayoutComponent(BorderLayout.SOUTH) as JPanel
    root.defaultButton = footer.components.last() as JButton
    root.registerKeyboardAction({ dialog.dispose() }, KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW)
    val drag = object : MouseAdapter() {
        var origin = Point()
        override fun mousePressed(e: MouseEvent) { origin = Point(e.xOnScreen - dialog.x, e.yOnScreen - dialog.y) }
        override fun mouseDragged(e: MouseEvent) { dialog.setLocation(e.xOnScreen - origin.x, e.yOnScreen - origin.y) }
    }
    card.addMouseListener(drag)
    card.addMouseMotionListener(drag)
    dialog.pack()
    dialog.setLocationRelativeTo(this)
    dialog.isVisible = true
    return choice
}

fun Window.message(title: String, text: String) {
    sheet(title, label(text, 14), "Done")
}
