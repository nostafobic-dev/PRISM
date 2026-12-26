package dev.nostafobic.qefto

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random

/** 2.1.1 part 2 (N-406): a browser broadcasts through the hub, over a real server on http://, as browsers use it. */
class PageCastTest {
    @get:Rule val temp = TemporaryFolder()
    @Volatile private var ahead = 0L
    private val clock = { System.currentTimeMillis() + ahead }
    private val access = HubAccess(clock)
    private val casts = PageCasts(access, clock)
    private val own = BroadcastHub(access, clock)
    private lateinit var hub: TestHub
    private val gone = CopyOnWriteArrayList<String>()

    @Before fun start() {
        val files = HubLibrary(temp.newFolder(), access)
        hub = TestHub(object : HubRoutes {
            override val access = this@PageCastTest.access
            override val library = files
            override val broadcast = own
            override val pageCasts = casts
            override fun state(peer: HubPeer) = obj("casts" to array(casts.list().map { it.json() }))
            override fun action(peer: HubPeer, data: JSONObject): JSONObject = throw HubError(404, "Unknown action.")
            override fun castPicture(id: String) = casts.picture(id)
            override fun asset(name: String) = null
        }, plainHttp = true)
        access.removed = { casts.gone(it) }
        casts.ended = { gone += it }
    }
    @After fun stop() { casts.clear(); hub.close(); access.close() }

    private class Answer(val status: Int, val bytes: ByteArray, val cookie: String?, val length: Long) { val json get() = JSONObject(String(bytes)) }

    /** A browser paired with the hub, on plain http. */
    private inner class Browser(val name: String) {
        private val base = "http://127.0.0.1:${hub.http.listeningPort}"
        private val jar = HashMap<String, String>()
        init { ask("/api/pair", obj("name" to name, "code" to access.issue("pair").code)).also { assertEquals(200, it.status) } }
        val id get() = access.peers().first { it.name == name }.id
        fun ask(path: String, json: JSONObject? = null, bytes: ByteArray? = null, range: String? = null, method: String? = null): Answer =
            (URL(base + path).openConnection() as HttpURLConnection).run {
                connectTimeout = 5_000; readTimeout = 30_000; useCaches = false
                synchronized(jar) { if (jar.isNotEmpty()) setRequestProperty("Cookie", jar.entries.joinToString("; ") { "${it.key}=${it.value}" }) }
                range?.let { setRequestProperty("Range", it) }
                method?.let { requestMethod = it }
                val body = json?.toString()?.toByteArray() ?: bytes
                if (body != null) {
                    requestMethod = "POST"; doOutput = true
                    setRequestProperty("Origin", base); setRequestProperty("X-QEFTO", "1")
                    setRequestProperty("Content-Type", if (json != null) "application/json" else "application/octet-stream")
                    outputStream.use { it.write(body) }
                }
                val code = responseCode
                val set = getHeaderField("Set-Cookie")
                set?.substringBefore(';')?.split('=', limit = 2)?.let { (k, v) -> synchronized(jar) { if (v.isEmpty()) jar.remove(k) else jar[k] = v } }
                Answer(code, (if (code < 400) inputStream else errorStream)?.use { it.readBytes() } ?: ByteArray(0), set, getHeaderFieldLong("Content-Length", -1)).also { disconnect() }
            }
        fun act(op: String, vararg more: Pair<String, Any?>) = ask("/api/action", obj("op" to op, *more))
        fun list() = ask("/api/state").json.getJSONArray("casts").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        fun join(id: String, password: String = "") = ask("/api/b/$id/join", if (password.isEmpty()) JSONObject() else obj("password" to password))
        fun live(id: String): DataInputStream = (URL("$base/api/b/$id/live").openConnection() as HttpURLConnection).run {
            readTimeout = 10_000; setRequestProperty("Cookie", synchronized(jar) { jar.entries.joinToString("; ") { "${it.key}=${it.value}" } }); DataInputStream(inputStream)
        }
    }

    /** The page of a broadcasting browser: it answers what the hub asks for, with [files]' bytes. */
    private inner class Page(val browser: Browser, val files: Map<String, ByteArray>, password: String = "", title: String = "Laptop's videos") {
        val id: String; val items: List<String>
        val sent = AtomicInteger()
        @Volatile var running = true
        @Volatile var mute = false
        @Volatile var ended = 0
        private val worker: Thread
        init {
            val start = browser.act("page", "title" to title, "password" to password, "files" to array(files.map { (name, data) -> obj("name" to name, "size" to data.size, "mime" to "video/mp4", "modified" to 5) }))
            assertEquals(String(start.bytes), 200, start.status)
            id = start.json.getString("id"); items = start.json.getJSONArray("items").let { a -> (0 until a.length()).map { a.getString(it) } }
            val source = items.zip(files.values).toMap()
            worker = thread(isDaemon = true) {
                var watching = -1
                while (running) {
                    if (mute) { Thread.sleep(20); continue }
                    val told = browser.ask("/api/page/$id/ask", obj("watching" to watching))
                    if (told.status != 200) { ended = told.status; break }
                    watching = told.json.getInt("watching")
                    val pieces = told.json.getJSONArray("pieces")
                    for (i in 0 until pieces.length()) pieces.getJSONObject(i).let { p ->
                        val at = p.getInt("at"); val size = p.getInt("size")
                        // Counted as it leaves: the viewer can have it before the hub's answer is back here.
                        sent.incrementAndGet()
                        val answer = browser.ask("/api/page/$id/piece/${p.getString("ask")}", bytes = source.getValue(p.getString("id")).copyOfRange(at, at + size))
                        assertEquals(200, answer.status)
                    }
                }
            }
        }
        fun stop() { running = false; worker.join(9_000) }
    }

    private fun video(size: Int) = Random(size).nextBytes(size)
    private fun until(what: String, ms: Long = 9_000, ok: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!ok()) { assertTrue(what, System.currentTimeMillis() < end); Thread.sleep(20) } }

    @Test fun `a browser's videos play on another device, fetched as they're watched`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet")
        val film = video(3_300_000); val clip = video(700)
        val page = Page(laptop, linkedMapOf("Film.mp4" to film, "Clip.mp4" to clip))
        val cast = tablet.list().single()
        assertEquals("Laptop's videos", cast.getString("title")); assertEquals("Laptop", cast.getString("byName")); assertEquals(laptop.id, cast.getString("by"))
        assertEquals(2, cast.getInt("files")); assertEquals("it's on the hub itself", "", cast.getString("address")); assertFalse(cast.getBoolean("locked"))
        val joined = tablet.join(page.id); assertEquals(200, joined.status)
        assertEquals("nothing leaves the computer before someone plays it", 0, page.sent.get())
        // A jump into the middle takes only what's there.
        val middle = tablet.ask("/api/b/${page.id}/file/${page.items[0]}", range = "bytes=3000000-3000099")
        assertEquals(206, middle.status); assertArrayEquals(film.copyOfRange(3_000_000, 3_000_100), middle.bytes)
        until("the pieces around it") { page.sent.get() == 2 }
        assertArrayEquals("the whole of it, in order", film, tablet.ask("/api/b/${page.id}/file/${page.items[0]}").bytes)
        assertArrayEquals(clip, tablet.ask("/api/b/${page.id}/file/${page.items[1]}").bytes)
        assertEquals("each piece came once", 7 + 1, page.sent.get())
        // Someone else watches the same: it's still in memory.
        val phone = Browser("Old phone"); phone.join(page.id)
        assertArrayEquals(film, phone.ask("/api/b/${page.id}/file/${page.items[0]}").bytes)
        assertEquals(8, page.sent.get())
        assertEquals("both are counted", 2, tablet.list().single().getInt("watching"))
        page.stop()
    }

    @Test fun `a question about a video fetches nothing`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, mapOf("Film.mp4" to video(2_000_000)))
        tablet.join(page.id)
        val head = tablet.ask("/api/b/${page.id}/file/${page.items[0]}", method = "HEAD")
        assertEquals(200, head.status); assertEquals(2_000_000L, head.length); Thread.sleep(200); assertEquals(0, page.sent.get())
        page.stop()
    }

    @Test fun `its password is asked for and shows nothing before`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, mapOf("Film.mp4" to video(900)), password = "blue door")
        val picture = byteArrayOf(-1, -40, -1, 1, 2, 3)
        assertEquals(200, laptop.act("pageAbout", "cast" to page.id, "id" to page.items[0], "durationMs" to 61_000, "wide" to true, "picture" to Base64.getEncoder().encodeToString(picture)).status)
        val cast = tablet.list().single(); assertTrue(cast.getBoolean("locked")); assertFalse(cast.getBoolean("picture")); assertEquals(404, tablet.ask("/api/cast/${page.id}").status)
        assertEquals(CastDoor.LOCKED, tablet.join(page.id).status); assertEquals(CastDoor.LOCKED, tablet.join(page.id, "red door").status)
        assertEquals("not without joining", 401, tablet.ask("/api/b/${page.id}/file/${page.items[0]}").status)
        val item = tablet.join(page.id, " blue door ").also { assertEquals(200, it.status) }.json.getJSONArray("items").getJSONObject(0)
        assertEquals(61_000, item.getInt("durationMs")); assertTrue(item.getBoolean("wide"))
        assertArrayEquals(picture, tablet.ask("/api/b/${page.id}/thumb/${page.items[0]}").bytes)
        page.stop()
    }

    @Test fun `a picture that comes later is shown then`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, mapOf("Film.mp4" to video(900)))
        tablet.join(page.id); assertEquals(404, tablet.ask("/api/b/${page.id}/thumb/${page.items[0]}").status)
        fun give(data: ByteArray) = laptop.act("pageAbout", "cast" to page.id, "id" to page.items[0], "picture" to Base64.getEncoder().encodeToString(data)).status
        give("<svg onload=alert(1)>".toByteArray()); assertEquals("only a JPEG", 404, tablet.ask("/api/b/${page.id}/thumb/${page.items[0]}").status)
        give(byteArrayOf(-1, -40, -1, 9)); assertEquals(200, tablet.ask("/api/b/${page.id}/thumb/${page.items[0]}").status)
        assertTrue(tablet.list().single().getBoolean("picture")); assertEquals(200, tablet.ask("/api/cast/${page.id}").status)
        page.stop()
    }

    @Test fun `one browser can watch it and the phone's own at once`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, mapOf("Film.mp4" to "from the laptop".toByteArray()))
        val f = temp.newFile().apply { writeText("from the phone") }
        val b = own.start("Phone", listOf(BroadcastItem("film", "film.mp4", "video/mp4", f.length(), opener = { FileInputStream(f) })), 4)
        assertEquals(200, tablet.join(b.id).status); assertEquals(200, tablet.join(page.id).status)
        assertEquals("from the phone", String(tablet.ask("/api/b/${b.id}/file/film").bytes))
        assertEquals("from the laptop", String(tablet.ask("/api/b/${page.id}/file/${page.items[0]}").bytes))
        assertEquals(200, tablet.ask("/api/b/${page.id}/leave", JSONObject()).status)
        assertEquals("leaving one stays in the other", 200, tablet.ask("/api/b/${b.id}/state").status)
        page.stop()
    }

    @Test fun `only its own page speaks for it`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, mapOf("Film.mp4" to video(900)))
        for (path in listOf("ask", "piece/1", "frames")) assertEquals(path, 410, if (path == "ask") tablet.ask("/api/page/${page.id}/ask", JSONObject()).status else tablet.ask("/api/page/${page.id}/$path", bytes = ByteArray(3)).status)
        for (op in listOf("pageAdd", "pageAbout", "pageTake", "pageLock", "pageEnd")) assertEquals(op, 410, tablet.act(op, "cast" to page.id, "id" to page.items[0]).status)
        assertEquals("still on", 1, tablet.list().size)
        assertEquals("not without a session", 401, (URL("http://127.0.0.1:${hub.http.listeningPort}/api/page/${page.id}/ask").openConnection() as HttpURLConnection).run {
            requestMethod = "POST"; doOutput = true; setRequestProperty("Origin", "http://127.0.0.1:${hub.http.listeningPort}"); setRequestProperty("X-QEFTO", "1")
            setRequestProperty("Content-Type", "application/json"); outputStream.use { it.write("{}".toByteArray()) }; responseCode })
        page.stop()
    }

    @Test fun `it ends with its page`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet")
        val first = Page(laptop, mapOf("Film.mp4" to video(900))); tablet.join(first.id)
        // The page says so.
        assertEquals(200, laptop.act("pageEnd", "cast" to first.id).status)
        until("the page is told") { first.ended == 410 }; assertTrue(tablet.list().isEmpty()); assertEquals(404, tablet.join(first.id).status); assertEquals(listOf(first.id), gone)
        // A new one takes the place of the last.
        val second = Page(laptop, mapOf("Film.mp4" to video(900))); val third = Page(laptop, mapOf("Other.mp4" to video(800)))
        until("the older page is told") { second.ended == 410 }; assertEquals(listOf(third.id), tablet.list().map { it.getString("id") })
        // Quiet for a moment it's off the list, but not over.
        third.mute = true; Thread.sleep(300); ahead += HubAccess.HERE_MS + 8_000; casts.expire(); assertTrue(tablet.list().isEmpty())
        third.mute = false; until("back with its next question") { tablet.list().size == 1 }
        third.stop(); ahead += PageCasts.QUIET_MS + 1_000; casts.expire(); assertTrue(third.id in gone)
        // The device leaves the hub.
        val fourth = Page(laptop, mapOf("Film.mp4" to video(900))); access.revoke(laptop.id); assertTrue(fourth.id in gone); assertTrue(tablet.list().isEmpty())
    }

    @Test fun `a viewer waiting for a page that's gone is let go`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, mapOf("Film.mp4" to video(2_000_000)))
        tablet.join(page.id); page.stop()
        val begun = System.currentTimeMillis()
        thread { Thread.sleep(400); casts.gone(laptop.id) }
        val cut = runCatching { tablet.ask("/api/b/${page.id}/file/${page.items[0]}").bytes.size }
        assertTrue("not taken for the whole", cut.isFailure || cut.getOrThrow() < 2_000_000); assertTrue(System.currentTimeMillis() - begun < 5_000)
    }

    @Test fun `a video that can't be read any more leaves the broadcast`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, linkedMapOf("Film.mp4" to video(900), "Clip.mp4" to video(700)))
        tablet.join(page.id)
        assertEquals(200, laptop.act("pageTake", "cast" to page.id, "id" to page.items[0]).status)
        assertEquals(listOf(page.items[1]), tablet.ask("/api/b/${page.id}/state").json.getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("id") } })
        assertEquals(404, tablet.ask("/api/b/${page.id}/file/${page.items[0]}").status)
        laptop.act("pageTake", "cast" to page.id, "id" to page.items[1]); assertTrue("with its last one it's over", tablet.list().isEmpty())
        page.stop()
    }

    @Test fun `only videos go in, and a long list in parts`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet")
        fun file(name: String, size: Int = 10, mime: String = "") = obj("name" to name, "size" to size, "mime" to mime, "modified" to 1)
        assertEquals(400, laptop.act("page", "files" to array(listOf(file("notes.txt", mime = "text/plain")))).status)
        val start = laptop.act("page", "title" to "Mine", "files" to array(listOf(file("a.mkv"), file("song.mp3", mime = "audio/mpeg"), file("empty.mp4", 0), file("a.mkv")))).json
        val ids = start.getJSONArray("items"); assertTrue(ids.getString(0).isNotEmpty()); assertEquals("", ids.getString(1)); assertEquals("", ids.getString(2)); assertEquals("the same one twice", ids.getString(0), ids.getString(3))
        assertEquals(1, tablet.list().single().getInt("files"))
        assertEquals(200, laptop.act("pageAdd", "cast" to start.getString("id"), "files" to array(listOf(file("b.mp4"), file("../c.mp4", mime = "video/mp4; x=\r\n")))).status)
        val items = tablet.join(start.getString("id")).json.getJSONArray("items")
        assertEquals(listOf("a.mkv", "b.mp4", "..c.mp4"), (0 until 3).map { items.getJSONObject(it).getString("name") })
        assertEquals(listOf("video/x-matroska", "video/mp4", "video/mp4"), (0 until 3).map { items.getJSONObject(it).getString("mime") })
    }

    @Test fun `its password changes while it's on`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val phone = Browser("Old phone"); val page = Page(laptop, mapOf("Film.mp4" to video(900)))
        fun lock(word: String) = assertEquals(200, laptop.act("pageLock", "cast" to page.id, "password" to word).status)
        fun file(who: Browser) = who.ask("/api/b/${page.id}/file/${page.items[0]}").status
        assertEquals(200, tablet.join(page.id).status)
        lock(" blue door ")
        assertTrue(phone.list().single().getBoolean("locked")); assertEquals("who's watching stays", 200, file(tablet))
        assertEquals("a new one is asked", CastDoor.LOCKED, phone.join(page.id).status); assertEquals(401, file(phone)); assertEquals(200, phone.join(page.id, "blue door").status)
        phone.ask("/api/b/${page.id}/leave", JSONObject()); lock("red door")
        assertEquals("the old one is of no use any more", CastDoor.LOCKED, phone.join(page.id, "blue door").status); assertEquals(200, phone.join(page.id, "red door").status)
        lock(""); assertFalse(phone.list().single().getBoolean("locked")); assertEquals("anyone again", 200, Browser("Third").join(page.id).status)
        page.stop()
    }

    @Test fun `several videos leave at once, and the last ones end it`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, linkedMapOf("A.mp4" to video(900), "B.mp4" to video(700), "C.mp4" to video(800), "D.mp4" to video(600)))
        tablet.join(page.id)
        assertEquals(200, laptop.act("pageTake", "cast" to page.id, "ids" to array(page.items.take(2))).status)
        assertEquals(page.items.drop(2), tablet.ask("/api/b/${page.id}/state").json.getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("id") } })
        assertEquals("one that's gone already is no trouble", 200, laptop.act("pageTake", "cast" to page.id, "ids" to array(page.items.take(3))).status); assertEquals(1, tablet.list().single().getInt("files"))
        laptop.act("pageTake", "cast" to page.id, "ids" to array(page.items.drop(3))); assertTrue(tablet.list().isEmpty()); until("the page is told") { page.ended == 410 }
        page.stop()
    }

    @Test fun `the page hears which video is watched`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, linkedMapOf("A.mp4" to video(900), "B.mp4" to video(700))); page.stop()
        fun ask(watching: Int, by: JSONObject?) = laptop.ask("/api/page/${page.id}/ask", obj("watching" to watching, "watched" to by)).json
        tablet.join(page.id); assertEquals("in none yet", 0, ask(0, JSONObject()).getJSONObject("watched").length())
        thread { Thread.sleep(300); tablet.ask("/api/b/${page.id}/state?watching=${page.items[1]}") }
        val told = ask(1, JSONObject()); assertEquals("the same viewer, now in a video", 1, told.getInt("watching")); assertEquals(1, told.getJSONObject("watched").getInt(page.items[1])); assertEquals(1, told.getJSONObject("watched").length())
    }

    @Test fun `its page gets the small pictures back, and no one else`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet"); val page = Page(laptop, mapOf("Film.mp4" to video(900)), password = "blue door"); val picture = byteArrayOf(-1, -40, -1, 7)
        val at = "/api/page/${page.id}/thumb/${page.items[0]}"
        assertEquals("none yet", 404, laptop.ask(at).status); laptop.act("pageAbout", "cast" to page.id, "id" to page.items[0], "picture" to Base64.getEncoder().encodeToString(picture))
        assertArrayEquals(picture, laptop.ask(at).bytes); assertEquals(404, laptop.ask("/api/page/${page.id}/thumb/other").status); assertEquals(410, tablet.ask(at).status)
        page.stop()
    }

    private fun packet(type: Int, data: ByteArray, key: Boolean = false, time: Long = 0) = ScreenFeed.packet(type, if (key) 1 else 0, time, data)
    private class Got(val type: Int, val key: Boolean, val time: Long, val data: ByteArray)
    private fun DataInputStream.packet(): Got { while (true) { val type = read(); val key = read() == 1; readShort(); val n = readInt(); val time = readLong(); val data = ByteArray(n).also(::readFully); if (type != ScreenFeed.TYPE_PING) return Got(type, key, time, data) } }

    @Test fun `a computer's screen reaches its viewers from their first moment`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet")
        val id = laptop.act("page", "title" to "Laptop's screen", "screen" to obj("audio" to true)).json.getString("id")
        fun ask(on: Boolean, watching: Int) = laptop.ask("/api/page/$id/ask", obj("watching" to watching, "on" to on)).json
        val cast = tablet.list().single(); assertTrue(cast.getBoolean("screen"))
        ask(false, -1).let { assertFalse("nobody watches yet, so nothing is sent", it.getBoolean("on")); assertFalse(it.getBoolean("key")) }
        tablet.join(id); assertTrue(tablet.ask("/api/b/$id/state").json.getJSONObject("screen").getBoolean("live"))
        val stream = tablet.live(id)
        var told = ask(false, 1); if (!told.getBoolean("on")) told = ask(false, 1)
        assertTrue(told.getBoolean("on")); assertTrue("a key frame to start with", told.getBoolean("key"))
        val sps = byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0xE0.toByte(), 0x28, 1); val pps = byteArrayOf(0, 0, 0, 1, 0x68, 2, 3); val slice = byteArrayOf(0, 0, 0, 1, 0x65, 9, 9, 9)
        val body = packet(1, """{"width":1280,"height":720}""".toByteArray()) + packet(3, """{"rate":48000,"channels":2}""".toByteArray()) +
            packet(2, sps + pps + slice, key = true, time = 40) + packet(4, byteArrayOf(5, 5), time = 41) + packet(2, byteArrayOf(0, 0, 0, 1, 0x41, 7), time = 73)
        assertEquals(200, laptop.ask("/api/page/$id/frames", bytes = body).status)
        val got = generateSequence { stream.packet() }.take(5).toList().sortedBy { it.type }
        val meta = JSONObject(String(got.first { it.type == 1 }.data)); assertEquals("avc1.42E028", meta.getString("codec")); assertEquals(1280, meta.getInt("width"))
        assertEquals("opus", JSONObject(String(got.first { it.type == 3 }.data)).getString("codec"))
        val frames = got.filter { it.type == 2 }.sortedBy { it.time }; assertTrue(frames[0].key); assertEquals(40L, frames[0].time); assertFalse(frames[1].key)
        assertArrayEquals("as the page made it", sps + pps + slice, frames[0].data)
        // Its own key frame was the one everyone waited for: no other is asked for.
        assertFalse(ask(true, -1).getBoolean("key"))
        assertEquals(400, laptop.ask("/api/page/$id/frames", bytes = byteArrayOf(2, 0, 0)).status); assertEquals(400, laptop.ask("/api/page/$id/frames", bytes = packet(2, ByteArray(9)).copyOf(20)).status)
        // The end reaches who's watching.
        laptop.act("pageEnd", "cast" to id); assertEquals(ScreenFeed.TYPE_END, stream.packet().type)
        assertEquals(410, laptop.ask("/api/page/$id/frames", bytes = body).status)
    }

    @Test fun `whoever watches a screen is always told that it's over`() {
        val laptop = Browser("Laptop"); val tablet = Browser("Tablet")
        repeat(25) {
            val id = laptop.act("page", "title" to "Screen", "screen" to obj("audio" to false)).json.getString("id"); tablet.join(id)
            val stream = tablet.live(id); laptop.act("pageEnd", "cast" to id)
            assertEquals("time $it", ScreenFeed.TYPE_END, stream.packet().type); assertEquals("and nothing after it", -1, stream.read()); stream.close()
        }
    }

    @Test fun `the pages have every element their scripts ask for`() {
        // Watching any screen in a browser failed over one that was gone (up to 2.1.1-rc1).
        val folder = File("src/main/assets/hub").takeIf { it.isDirectory } ?: File("app/src/main/assets/hub")
        for ((page, scripts) in mapOf("index.html" to listOf("hub.js", "golive.js", "onair.js", "transfer.js", "sends.js", "ui.js"), "watch.html" to listOf("watch.js"))) {
            val there = Regex("\\bid=\"([^\"]+)\"").findAll(File(folder, page).readText()).map { it.groupValues[1] }.toSet()
            val asked = scripts.flatMap { script -> Regex("\\bby\\(\"([^\"]+)\"\\)").findAll(File(folder, script).readText()).map { it.groupValues[1] } }.toSet()
            assertTrue(asked.size > 20); assertEquals(page, emptySet<String>(), asked - there)
        }
    }

    @Test fun `memory holds what was read last and no more`() {
        val kept = PagePieces(10)
        kept.put("a/1", ByteArray(4)); kept.put("a/2", ByteArray(4)); kept.get("a/1"); kept.put("b/1", ByteArray(4))
        assertNull("the one not read for longest goes", kept.get("a/2")); assertEquals(4, kept.get("a/1")!!.size)
        kept.drop("a/"); assertNull(kept.get("a/1")); kept.put("b/2", ByteArray(6)); assertEquals(4, kept.get("b/1")!!.size)
    }

    @Test fun `the hub's phone has a session of its own that isn't a device`() {
        val key = access.own(); assertEquals("host", access.session(key).id); assertEquals(listOf("host"), access.peers().map { it.id })
        val next = access.own(); assertEquals(401, runCatching { access.session(key) }.exceptionOrNull().let { (it as HubError).status }); assertEquals("host", access.session(next).id)
        assertEquals("not over http", 401, runCatching { access.session(next, "127.0.0.1", plain = true) }.exceptionOrNull().let { (it as HubError).status })
    }
}
