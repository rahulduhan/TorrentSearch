package io.github.rahulduhan.torrentsearch

import java.awt.Color
import java.awt.Desktop
import java.io.File
import java.net.URI
import javax.swing.JFrame
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

val isMac = System.getProperty("os.name").startsWith("Mac")
val isWindows = System.getProperty("os.name").startsWith("Windows")
val findShortcut = if (isMac) "⌘F" else "Ctrl+F"

fun shortcut(value: String): KeyStroke = KeyStroke.getKeyStroke(
    if (isMac) value else value.replace("meta ", "ctrl ")
)

fun settingsDirectory(): File {
    val home = System.getProperty("user.home")
    return when {
        isMac -> File(home, "Library/Application Support/TorrentSearch")
        isWindows -> File(System.getenv("APPDATA") ?: home, "TorrentSearch")
        else -> File(System.getenv("XDG_CONFIG_HOME") ?: "$home/.config", "torrentsearch")
    }
}

// Desktop.browse uses ShellExecute on Windows. Never pass a user URI to a command shell.
fun openExternal(uri: URI) {
    require(uri.scheme in setOf("https", "http", "magnet"))
    if (isWindows) {
        Desktop.getDesktop().browse(uri)
    } else {
        val opener = if (isMac) "/usr/bin/open" else "xdg-open"
        check(ProcessBuilder(opener, uri.toASCIIString()).start().waitFor() == 0) {
            "No default app for this link. Check your system settings."
        }
    }
}

fun openMagnet(link: String): String {
    require(link.startsWith("magnet:?xt=urn:btih:"))
    openExternal(URI(link))
    return "your default app"
}

fun browseUrl(url: String) {
    if (http(url)) actions.execute {
        runCatching { openExternal(URI(url)) }.onFailure { error ->
            later { javax.swing.JOptionPane.showMessageDialog(null, error.message) }
        }
    }
}

fun JFrame.install(view: Window) {
    if (isMac) {
        rootPane.putClientProperty("apple.awt.windowAppearance",
            if (night) "NSAppearanceNameDarkAqua" else "NSAppearanceNameAqua")
        rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
        rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
    }
    background = canvasColor
    contentPane = view
    jMenuBar = view.menus()
    revalidate()
    repaint()
    view.query.requestFocusInWindow()
}

// Swing caches component colors. Rebuild only the view and keep the last completed results.
fun Window.changeAppearance() {
    val frame = SwingUtilities.getWindowAncestor(this) as? JFrame ?: return
    stop()
    applyTheme(state.darkMode)
    val next = Window(file)
    next.indexer = indexer
    next.mode = mode
    next.term = term
    next.query.text = query.text
    next.order = order
    next.descending = descending
    next.category = category
    next.seeded = seeded
    next.refinements = refinements
    next.viewed.addAll(viewed)
    next.found.addAll(found)
    next.reports.putAll(reports)
    next.refresh()
    frame.install(next)
}
