package io.github.rahulduhan.torrentsearch

import java.awt.*
import javax.swing.*
import javax.swing.border.EmptyBorder

private fun wrapped(value: String, size: Int) = JTextArea(value).apply {
    isOpaque = false
    isEditable = false
    lineWrap = true
    wrapStyleWord = true
    font = face(size, size > 16)
    foreground = foregroundInk
    caretPosition = 0
}

fun Window.inspector(h: Hit): JPanel {
    val card = Glass(32, cardColor).apply { border = EmptyBorder(22, 24, 22, 24) }
    val header = panel(BorderLayout(0, 12))
    header.add(label(listOf(h.source, h.cat, h.day).filter(String::isNotBlank).joinToString("   ·   "), 13, true, blue), BorderLayout.NORTH)
    header.add(wrapped(h.title, 19).apply { columns = 36 })
    val stats = panel(GridLayout(1, 3, 10, 0))
    for ((key, value) in listOf("Size" to h.size(), "Seeders" to h.seeds.takeIf { it >= 0 }, "Peers" to h.peers.takeIf { it >= 0 })) {
        stats.add(Glass(22, cardColor).apply {
            border = EmptyBorder(12, 14, 12, 14)
            add(label(key, 12, false, dim), BorderLayout.NORTH)
            add(label(value?.toString() ?: "—", 17, true))
        })
    }
    header.add(stats, BorderLayout.SOUTH)
    card.add(header, BorderLayout.NORTH)
    val body = panel(BorderLayout(0, 10)).apply { border = EmptyBorder(18, 0, 0, 0) }
    val note = wrapped(h.note, 14)
    val preview = JLabel().apply { isVisible = false }
    val tools = panel()
    tools.add(label("Info hash", 13, true, dim), BorderLayout.WEST)
    val buttons = row()
    if (h.hash.isNotEmpty()) buttons.add(Pill("Copy hash") { copy(h.hash) })
    if (h.canLoadDescription()) {
        val load = Pill("Load description") {}
        load.addActionListener {
            load.isEnabled = false
            note.text = "Loading…"
            actions.submit {
                val result = runCatching { h.description() }
                later {
                    note.text = result.getOrDefault("Description unavailable. Try Open source.")
                    note.caretPosition = 0
                    load.isEnabled = result.isFailure
                }
            }
        }
        buttons.add(load)
    }
    if (h.source == "YTS" && h.movieId > 0) {
        var info: MovieInfo? = null
        var next = 0
        val load = Pill("Load movie preview") {}
        load.addActionListener {
            load.isEnabled = false
            load.text = "Loading…"
            actions.submit {
                val movie = runCatching { info ?: h.movieInfo() }.getOrNull()
                val url = movie?.images?.getOrNull(next)
                val icon = url?.let { runCatching { thumbnail(previewBytes(it)) }.getOrNull() }
                later {
                    info = movie
                    note.text = movie?.description?.ifBlank { "No description supplied." } ?: "Preview unavailable."
                    note.caretPosition = 0
                    preview.icon = icon
                    preview.isVisible = icon != null
                    val count = movie?.images?.size ?: 0
                    if (count > 0) next = (next + 1) % count
                    load.text = when {
                        count > 1 -> "Next image · ${next + 1}/$count"
                        icon != null -> "Loaded"
                        else -> "Retry preview"
                    }
                    load.isEnabled = count > 1 || icon == null
                    preview.parent.revalidate()
                }
            }
        }
        buttons.add(load)
    }
    tools.add(buttons, BorderLayout.EAST)
    body.add(tools, BorderLayout.NORTH)
    val content = panel(BorderLayout(12, 12))
    content.add(wrapped(h.hash.ifEmpty { "Resolved when you open the magnet" }, 14), BorderLayout.NORTH)
    content.add(preview, BorderLayout.WEST)
    content.add(JScrollPane(note).apply {
        preferredSize = Dimension(440, if (h.note.isEmpty() && !h.canLoadDescription() && h.movieId == 0L) 1 else 130)
        isOpaque = false
        viewport.isOpaque = false
    })
    body.add(content)
    card.add(body)
    return card
}

fun Window.details(h: Hit) {
    markViewed(h)
    val options = mutableListOf("Magnet", "Torrent", "Copy magnet")
    if (h.page.isNotBlank()) options.add("Open source")
    options.add("Close")
    val choice = JOptionPane.showOptionDialog(this, inspector(h), "Torrent details", 0, -1, null, options.toTypedArray(), "Close")
    when (choice) {
        0, 1, 2 -> action(h, options[choice])
        3 -> if (h.page.isNotBlank()) browseUrl(h.page)
    }
}

fun Window.connectIndexer() {
    val url = JTextField(indexer?.endpoint.orEmpty(), 32)
    val key = JPasswordField(32)
    val form = panel(GridLayout(0, 1, 0, 6))
    form.add(label("Jackett or Prowlarr", 18, true))
    form.add(label("HTTPS Torznab endpoint", 13, false, dim))
    form.add(url)
    form.add(label("API key", 13, false, dim))
    form.add(key)
    form.add(label("Connects for this session. New searches go to this indexer.", 13, false, dim))
    val options = if (indexer == null) arrayOf("Test and connect", "Cancel") else arrayOf("Test and replace", "Cancel", "Disconnect")
    val choice = JOptionPane.showOptionDialog(this, form, "Torznab", 0, -1, null, options, options.first())
    if (choice == 2) {
        indexer = null
        switch("Search")
        return
    }
    if (choice != 0) return
    val endpoint = url.text
    val token = String(key.password).trim()
    key.text = ""
    status.text = "Testing indexer…"
    actions.submit {
        val result = runCatching { Indexer(endpoint, token).also { it.checkConnection() } }
        later {
            if (result.isSuccess) {
                indexer = result.getOrThrow()
                refresh()
                status.text = "Torznab connected for this session"
            } else JOptionPane.showMessageDialog(this, "Check the HTTPS endpoint, API key and search support.", "Could not connect", JOptionPane.ERROR_MESSAGE)
        }
    }
}

private fun thumbnail(bytes: ByteArray): ImageIcon =
    javax.imageio.ImageIO.createImageInputStream(bytes.inputStream()).use { stream ->
        val decoder = javax.imageio.ImageIO.getImageReaders(stream).next()
        try {
            decoder.input = stream
            val w = decoder.getWidth(0)
            val h = decoder.getHeight(0)
            require(w in 1..2400 && h in 1..2400)
            val scale = minOf(175.0 / w, 125.0 / h)
            ImageIcon(decoder.read(0).getScaledInstance((w * scale).toInt().coerceAtLeast(1),
                (h * scale).toInt().coerceAtLeast(1), Image.SCALE_SMOOTH))
        } finally {
            decoder.dispose()
        }
    }
