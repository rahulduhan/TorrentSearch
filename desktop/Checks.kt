package io.github.rahulduhan.torrentsearch

import java.io.*
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.nio.file.Files

fun makeIcon(dir: File) {
    val src = ImageIO.read(File(dir, "icon.png"))
    val data = ByteArrayOutputStream()
    val blocks = DataOutputStream(data)
    for ((key, n) in mapOf("icp4" to 16, "icp5" to 32, "icp6" to 64, "ic07" to 128, "ic08" to 256, "ic09" to 512, "ic10" to 1024)) {
        val out = BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        g.drawImage(src.getScaledInstance(n, n, 4), 0, 0, null)
        g.dispose()
        val png = ByteArrayOutputStream()
        ImageIO.write(out, "png", png)
        blocks.writeBytes(key)
        blocks.writeInt(png.size()+8)
        png.writeTo(blocks)
    }
    DataOutputStream(File(dir, "App.icns").outputStream()).use { it.writeBytes("icns"); it.writeInt(data.size()+8); data.writeTo(it) }
}
val hash1 = "a".repeat(40)

fun sample() = archive("""{"response":{"docs":[{"title":"Linux ISO","identifier":"linux","btih":"$hash1","mediatype":"software","item_size":1073741824}]}}""").single()

fun tests() {
    val h = sample()
    check(h.cat == "Apps" && h.size() == "1.0 GiB" && h.magnet().endsWith("Linux%20ISO"))
    check(!h.copy(hash = "bad").valid() && !h.copy(page = "file:///tmp").valid())
    val b = bay("""[{"name":"Test","info_hash":"$hash1","category":"501","id":"1","seeders":"23","added":"1700000000"}]""").single()
    check(b.seeds == 23 && !b.allowed(true) && b.allowed(false))
    val n = nyaa("""<table class="torrent-list"><tbody><tr><td><a href="/?c=1_2">Anime</a></td><td><a href="/view/12">Demo</a></td><td><a href="/download/12.torrent">file</a><a href="magnet:?xt=urn:btih:$hash1">magnet</a></td><td>2.5 MiB</td><td>2026-01-01</td><td>17</td><td>3</td></tr></tbody></table>""").single()
    check(n.file == "https://nyaa.si/download/12.torrent" && n.seeds == 17 && n.size() == "2.5 MiB" && n.cat == "Anime")
    val f = Files.createTempFile("test", ".json").toFile()
    try { writeJson(f, listOf(n)); check(readHits(f) == listOf(n)) } finally { f.delete() }
    println("Passed provider, size, filtering, magnet and bookmark checks")
}

fun extraTests() {
    val old = Files.createTempFile("old-settings", ".json").toFile()
    try {
        old.writeText("""{"enabled":["Internet Archive","Nyaa"],"recent":["Test"]}""")
        val upgraded = loadState(old)
        check(upgraded.rememberHistory && "1337x" in upgraded.enabled && upgraded.recent.single() == "Test" && upgraded.google)
    } finally { old.delete() }
    revisionTests()
    upstreamTests()
    integrationTests()
    check(parseSuggestions("""["ub",["ubuntu","ubuntu linux"]]""").first() == "ubuntu")
    check(csv("""{"torrents":[{"name":"Test","infohash":"$hash1"}]}""").size == 1)
    check(knaben("""{"hits":[{"title":"Test","magnetUrl":"magnet:?xt=urn:btih:$hash1"}]}""").size == 1)
    check(yts("""{"data":{"movies":[{"title_long":"Test","url":"https://yts.bz/","torrents":[{"hash":"$hash1"}]}]}}""").size == 1)
    check(academic("<rss><item><title>Sample Data</title><infohash>$hash1</infohash></item></rss>", "data").size == 1)
    check(releases("""<div class="home_list_entry"><div class="link"><a href="/view">A</a></div><a href="magnet:?xt=urn:btih:$hash1"></a></div>""", true).size == 1)
    check(releases("""<table><tr><td><a class="epinfo" href="/view">B</a><a href="magnet:?xt=urn:btih:$hash1"></a></td></tr></table>""", false).size == 1)
    for (name in mirrors.keys) {
        val item = mirrorRows(name, """<table><tr><td><a href="/torrent/1/">Test</a></td></tr></table>""").single()
        check(item.page == base(name)+"torrent/1/" && item.hash.isEmpty())
    }
    check(infoHash("d4:infod4:name1:xee".toByteArray()) == expectedHash())
    check(runCatching { infoHash("<html>".toByteArray()) }.isFailure)
    check(sample().copy(file = "").downloadUrl().endsWith(hash1.uppercase()+".torrent"))
    println("Passed extra adapters, mirror rows, autocomplete and torrent validation")
}

fun expectedHash() = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-1").digest("d4:name1:xe".toByteArray()))

fun smokeTest(w: Window) {
    fun layoutAll(c: java.awt.Container) { c.doLayout(); c.components.filterIsInstance<java.awt.Container>().forEach { layoutAll(it) } }
    fun capture(name: String) {
        val image = BufferedImage(w.width, w.height, BufferedImage.TYPE_INT_RGB)
        layoutAll(w)
        layoutAll(w)
        w.printAll(image.graphics)
        ImageIO.write(image, "png", File("$name.png"))
    }
    fun captureSheets(view: Window, suffix: String) {
        check(view.state.darkMode == night)
        val pages = listOf(
            "settings" to sheetCard("Settings", SettingsForm(view.state).content, listOf("Save", "Cancel")) {},
            "search" to sheetCard("Settings", SettingsForm(view.state, 1).content, listOf("Save", "Cancel")) {},
            "providers" to sheetCard("Search providers", ProviderForm(view).content, listOf("Save", "Cancel")) {},
            "categories" to view.categoryList().surface(500)
        )
        for ((name, page) in pages) {
            page.size = page.preferredSize
            repeat(3) { layoutAll(page) }
            val image = BufferedImage(page.width, page.height, BufferedImage.TYPE_INT_ARGB)
            image.createGraphics().apply { page.printAll(this); dispose() }
            check(image.getRGB(0, 0) ushr 24 == 0)
            ImageIO.write(image, "png", File("$name-$suffix.png"))
        }
    }
    captureSheets(w, "dark")
    capture("home")
    w.query.text = "ubu"
    w.suggestions.display(listOf("ubuntu", "ubuntu download", "ubuntu desktop", "ubuntu server", "ubuntu linux"))
    check(w.suggestions.components.all { it.font == w.query.font })
    capture("autocomplete")
    val option = w.suggestions.getComponent(0)
    val queryStart = javax.swing.SwingUtilities.convertPoint(w.query, 0, 0, w)
    val suggestionStart = javax.swing.SwingUtilities.convertPoint(option, 14+16+15, 0, w)
    check(queryStart.x == suggestionStart.x && queryStart.y<suggestionStart.y)
    w.suggestions.hideList()
    w.pending = 1
    w.query.text = "fresh"
    check(w.go.toolTipText == "Search")
    w.pending = 0
    val h = sample()
    w.term = "Linux"
    w.query.text = "Linux"
    w.reports["Internet Archive"] = "1 result"
    w.reports["Knaben"] = "1 result"
    w.found.addAll(listOf(h, h.copy(title = "Ubuntu Desktop 24.04 LTS • AMD64", hash = "b".repeat(40), source = "Knaben", seeds = 37, peers = 4, day = "2026-05-21")))
    w.refresh()
    check(w.visibleHits.first().seeds == 37)
    w.seeded = true
    w.refresh()
    check(w.visibleHits.size == 1)
    w.seeded = false
    w.toggle(h)
    w.sorts.getValue(SortBy.PEERS).doClick()
    capture("results")
    val detail = w.inspector(h.copy(note = "A freely distributable Linux installation image.", seeds = 18, peers = 7))
    detail.setSize(555, 380)
    layoutAll(detail)
    layoutAll(detail)
    val render = BufferedImage(555, 380, BufferedImage.TYPE_INT_RGB)
    render.createGraphics().apply {
        color = surfaceColor
        fillRect(0, 0, 555, 380)
        detail.printAll(this)
        dispose()
    }
    ImageIO.write(render, "png", File("details.png"))
    w.switch("Bookmarks")
    check(w.visibleHits == listOf(h))
    check(gson.fromJson(w.file.readText(), State::class.java).saved == listOf(h))
    check(w.menus().menuCount == 4)
    applyTheme(false)
    w.state.darkMode = false
    w.file.writeText(gson.toJson(w.state))
    val light = Window(w.file)
    captureSheets(light, "light")
    light.switch("Bookmarks")
    check(light.visibleHits.single().hash == h.hash)
    val lightImage = BufferedImage(light.width, light.height, BufferedImage.TYPE_INT_RGB)
    layoutAll(light)
    layoutAll(light)
    light.printAll(lightImage.graphics)
    ImageIO.write(lightImage, "png", File("light.png"))
    w.file.delete()
    w.file.parentFile.delete()
    println("Layout, sorting, filtering, persistence, menus and navigation passed")
    kotlin.system.exitProcess(0)
}

fun revisionTests() {
    val h = sample()
    check(java.net.URI(h.magnet()).scheme == "magnet")
    val a = h.copy(peers = 25, day = "2025-09-12")
    val b = h.copy(peers = 0, day = "2026-01-02")
    val data = listOf(h, b, a)
    val many = b.copy(seeds = 40)
    val few = a.copy(seeds = 0)
    val unknown = h.copy(seeds = -1)
    val swarm = listOf(unknown, few, many)
    check(sortedHits(swarm, null, true) == listOf(many, few, unknown))
    check(sortedHits(swarm, null, false) == listOf(few, many, unknown))
    check(sortedHits(data, SortBy.PEERS, true) == listOf(a, b, h))
    check(sortedHits(data, SortBy.PEERS, false) == listOf(b, a, h))
    check(sortedHits(data, SortBy.UPLOAD, true) == listOf(b, a, h))
    check(sortedHits(data, SortBy.UPLOAD, false) == listOf(a, b, h))
    val link = "magnet:?xt=urn:btih:$hash1"
    val magnet = "<a href='$link'>m</a>"
    val title = "<a href='/view'>Test</a>"
    fun table(id: String, row: String) = "<table $id><tbody><tr>$row</tr></tbody></table>"
    val rows = mapOf(
        "LinuxTracker" to table("class='torrent-table'", "<td><a class='torrent-name' href='/torrents/$hash1/'>Test</a></td><td></td><td>Jan 2, 2026</td><td>1 GiB</td><td class='seeds'>3</td><td class='leeches'>2</td>"),
        "Tokyo Toshokan" to table("class='listing'", "<td class='desc-top'>$magnet$title</td></tr><tr><td class='desc-bot'>1 GiB | 2026-01-02</td>"),
        "DMHY" to table("id='topic_list'", "<td>2026/01/02</td><td></td><td class='title'>$title</td><td>$magnet</td><td>1GB</td>"),
        "Mikan" to "<table><tr class='js-search-results-row'><td></td><td>$title<a data-clipboard-text='$link'></a></td><td>1GB</td><td>2026/01/02</td></tr></table>",
        "Rutor" to "<div id='index'>"+table("", "<td>02-Янв-26</td><td>$title$magnet$title</td><td>1 GB</td><td></td>")+"</div>",
        "BitSearch" to "<div class='space-y-4'><div><div><h3>$title</h3>$magnet<span data-swarm-field='leechers'>7</span></div></div></div>"
    )
    for ((name, html) in rows) {
        val hit = parseListings(name, html, "https://example.test/").single()
        check(hit.hash == hash1)
        if (name != "BitSearch") check(hit.day == "2026-01-02") { name+" "+hit.day }
    }
    check(subsPlease("""{"Demo":{"downloads":[{"magnet":"$link","res":"720"}]}}""").single().hash == hash1)
    println("Passed seven source fixtures, default routing and both directions of all three sorts")
}

fun upstreamTests() {
    val date = java.time.LocalDate.of(2026, 1, 1)
    val hit = sample().copy(title = "Café.Test_2x01", day = "2025-12-31")
    val filter = ResultFilters(exact = true, uploaded = UploadWindow.YESTERDAY)
    val match = filter.predicate("Cafe Test S02E01", emptySet(), date)
    check(match(hit) && !match(hit.copy(day = "")))
    check(!match(hit.copy(title = "Cafe.Test.S02E010")))
    check(!match(hit.copy(title = "Cafe.S02E01")))
    check(!filter.copy(hideViewed = true).predicate("", setOf(hit.key()), date)(hit))
    check(UploadWindow.MONTH.dates(date) == date.minusMonths(1)..date.minusDays(1))
    check(UploadWindow.YEAR.dates(date) == date.minusYears(1)..date.minusDays(1))
    check(UploadWindow.WEEK.dates(date)!!.endInclusive < date)
    val alternative = hit.copy(source = "Nyaa")
    val exclude = ResultFilters(excluded = setOf(hit.source)).predicate("", emptySet())
    check(prepareResults(listOf(hit, alternative), true, categories.first(), false, null, true, exclude) == listOf(alternative))
    val state = State(safe = false, enabled = sources.toList())
    check(modes == listOf("Search", "Bookmarks"))
    check(state.activeSources() == sources.toList())
    check("BangumiMoe" !in State().enabled)
    check(listingUrl("Rutor", "a b", "Books").endsWith("/11/010/2/a%20b"))
    check(listingUrl("BitSearch", "linux", "Movies").endsWith("&category=2"))
    val row = org.jsoup.Jsoup.parse("<table><tr><td><a href='/?cat=12'>Example</a></td></tr></table>").selectFirst("tr")!!
    check(listingCategory("Tokyo Toshokan", row, "Anime") == "Adult")
    val data = """{"torrents":[{"title":"Demo","magnet":"magnet:?xt=urn:btih:$hash1","_id":"ab12",
        "seeders":15,"leechers":2,"publish_time":"2026-01-01T11:30:00Z","size":"1 GiB"}]}"""
    val parsed = bangumi(data).single()
    check(parsed.day == "2026-01-01" && parsed.peers == 2 && parsed.hash == hash1)
    check(readHits(gson.toJson(listOf(parsed)).byteInputStream()) == listOf(parsed))
    check(runCatching { readHits("[{}]".byteInputStream()) }.isFailure)
    check(providerFailure(java.net.SocketTimeoutException()).contains("Timed out"))
    println("Passed title, episode, calendar, viewed, provider, search and bookmark import checks")
}

fun integrationTests() {
    val indexer = Indexer("https://example.test/indexer/", "private-key")
    check(indexer.endpoint == "https://example.test/indexer/api")
    check(runCatching { Indexer("http://example.test", "") }.isFailure)
    check(runCatching { Indexer("https://example.test/api?apikey=secret", "") }.isFailure)
    val rss = """<rss xmlns:torznab="urn:torznab"><channel><item>
        <title>Example</title><size>1073741824</size><category>5000</category>
        <link>https://example.test/file?apikey=private-key</link>
        <pubDate>Thu, 1 Jan 2026 01:00:00 +0000</pubDate>
        <torznab:attr name="category" value="5070"/>
        <torznab:attr name="seeders" value="4"/>
        <torznab:attr name="infohash" value="$hash1"/>
        </item><item><title>Missing hash</title></item></channel></rss>"""
    val hit = indexer.parse(rss).single()
    check(hit.cat == "Anime" && hit.seeds == 4 && hit.day == "2026-01-01")
    check(!gson.toJson(hit).contains("private-key") && hit.page.isBlank())
    check(indexer.parse(rss.replace("5070", "6010")).single().allowed(true).not())
    check(indexer.parse(rss.replace("infohash", "magneturl").replace(hash1, "magnet:?xt=urn:btih:$hash1")).single().hash == hash1)
    check(runCatching { indexer.parse("<error code='100'/>") }.isFailure)
    check(searchSources(State(), null).none { it == INDEXER })
    check(searchSources(State(), indexer).last() == INDEXER)
    val day = java.time.LocalDate.parse(hit.day)
    val accept = ResultFilters(range = day..day).predicate("", emptySet())
    check(accept(hit) && !accept(hit.copy(day = "2025-12-31")))
    check(prepareResults(listOf(hit, hit.copy(hash = "b".repeat(40), peers = 8)), true,
        categories.first(), false, SortBy.PEERS, true, limit = 1).single().peers == 8)
    val nyaa = hit.copy(source = "Nyaa", page = "https://nyaa.si/view/123")
    check(nyaa.canLoadDescription() && !nyaa.copy(page = "https://nyaa.si.example.test/").canLoadDescription())
    check(nyaa.extractDescription("<div id='torrent-description'>Test<script>bad</script></div>") == "Test")
    val movie = hit.copy(source = "YTS", movieId = 42)
    val body = """{"data":{"movie":{"id":42,"torrents":[{"hash":"$hash1"}],"description_full":"Sample",
        "medium_cover_image":"https://yts.bz/assets/images/movies/demo/cover.jpg",
        "medium_screenshot_image1":"https://untrusted.example/image.jpg"}}}"""
    check(movie.parseMovie(body).images.size == 1)
    check(runCatching { movie.copy(movieId = 43).parseMovie(body) }.isFailure)
    val old = gson.fromJson("""{"saved":[],"recent":["Linux"]}""", State::class.java)
    check(old.inAppDetails && old.recentSuggestions().size == 1 && old.resultLimit == 0)
    check(old.copy(showRecent = false).recentSuggestions().isEmpty())
    println("Passed Torznab, date range, result cap, description and preferences checks")
}
