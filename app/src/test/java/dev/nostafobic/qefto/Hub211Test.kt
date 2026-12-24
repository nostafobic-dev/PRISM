package dev.nostafobic.qefto

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileInputStream
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Real devices ask the hub every second or two, and one that's silent for 12 seconds goes from the list (N-399). A page
 * test's made-up devices ask nothing, so its wait calls this at every turn: on a busy machine it can take longer than that.
 */
internal fun devicesAnswer() { HubService.current.value?.access?.let { hub -> hub.peers().forEach { hub.saw(it.id) } } }

/**
 * 2.1.1, the owner's list after rc1, over a real hub server. 5: "It doesn't check if a device got disconnected. Once
 * connected, shows live forever." 6: "There's no option to stop broadcasting selected video files. I need to restart
 * the whole broadcast just to remove a video file."
 */
class Hub211Test {
    @get:Rule val temp = TemporaryFolder()
    private var now = 1_000_000L
    private val access = HubAccess { now }
    private val broadcasts = BroadcastHub(access) { now }
    private lateinit var hub: TestHub

    @Before fun start() {
        val files = HubLibrary(temp.newFolder(), access)
        hub = TestHub(object : HubRoutes {
            override val access = this@Hub211Test.access
            override val library = files
            override val broadcast = broadcasts
            override fun state(peer: HubPeer) = obj("self" to peer.json(), "devices" to array(access.here().map { it.json() }))
            override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
            override fun asset(name: String) = "/* $name */".byteInputStream()
        })
    }

    @After fun stop() { hub.close(); broadcasts.stop(); access.close() }

    private fun device(name: String) = access.peers().first { it.name == name }
    private fun film(id: String, bytes: Long = 10): BroadcastItem {
        val file = temp.newFile("$id.mp4").also { f -> RandomAccessFile(f, "rw").use { it.setLength(bytes) } }
        return BroadcastItem(id, "$id.mp4", "video/mp4", bytes, "", 42, { FileInputStream(file) }, durationMs = 60_000)
    }
    private fun read(path: String, cookie: String) = hub.open(path, cookie).run { inputStream.bufferedReader().use { it.readText() } }

    // ---- 5: who's still there ------------------------------------------------------------------------------------------

    @Test fun aDeviceThatStopsAskingIsAway() {
        val phone = hub.pair(access, "Pixel"); val other = hub.pair(access, "Laptop")
        assertEquals(listOf("host", "Pixel", "Laptop"), access.here().map { it.id.takeIf { id -> id == "host" } ?: it.name })
        now += 8_000; assertEquals(200, hub.status("/api/state", phone))
        now += 8_000
        // The laptop has said nothing for 16 seconds; the phone asked 8 ago.
        assertTrue(device("Pixel").here); assertFalse(device("Laptop").here)
        assertEquals("it says when it was last here", 1_000_000L, device("Laptop").away)
        assertFalse("others don't see it either", "Laptop" in read("/api/state", phone))
        // Its session isn't over: it's back as soon as it asks.
        assertEquals(200, hub.status("/api/state", other))
        assertTrue(device("Laptop").here); assertTrue("Laptop" in read("/api/state", phone))
        // The hub's own phone is always here.
        now += 60_000; assertEquals(listOf("host"), access.here().map { it.id })
    }

    @Test fun aHiddenTabMayAskOnceAMinute() {
        val tab = hub.pair(access, "Laptop")
        assertEquals(200, hub.status("/api/state?hidden=1", tab))
        now += 62_000; assertTrue(device("Laptop").here)
        now += 20_000; assertFalse(device("Laptop").here)
        // In front again, it's held to the short time.
        assertEquals(200, hub.status("/api/state", tab)); now += 13_000
        assertFalse(device("Laptop").here)
    }

    @Test fun closingThePageAndDisconnectingAreKnownAtOnce() {
        val tab = hub.pair(access, "Laptop"); val phone = hub.pair(access, "Pixel")
        assertEquals(200, hub.post("/api/action", obj("op" to "closing"), tab).run { responseCode.also { disconnect() } })
        assertFalse(device("Laptop").here)
        assertEquals("a reload is still paired", 200, hub.status("/api/state", tab)); assertTrue(device("Laptop").here)

        val gone = mutableListOf<String>(); access.removed = { gone += it }
        val id = device("Pixel").id
        assertEquals("the goodbye is answered", 200, hub.post("/api/action", obj("op" to "leave"), phone).run { responseCode.also { disconnect() } })
        assertTrue(access.peers().none { it.name == "Pixel" }); assertEquals(listOf(id), gone)
        assertEquals("its session is over", 401, hub.status("/api/state", phone))
    }

    @Test fun watchingIsBeingHere() {
        val tab = hub.pair(access, "Laptop")
        val id = broadcasts.start("Movie night", listOf(film("a")), 4).id
        val viewer = hub.post("/api/b/$id/join", obj(), tab).run { getHeaderField("Set-Cookie").substringBefore(';').also { disconnect() } }
        now += 20_000; assertFalse(device("Laptop").here)
        assertEquals(200, hub.status("/api/b/$id/state", viewer)); assertTrue(device("Laptop").here)
    }

    // ---- 6: one file out of a running broadcast --------------------------------------------------------------------------

    @Test fun aFileTakenOutStopsAndTheRestGoOn() {
        val size = 64L * 1024 * 1024
        val b = broadcasts.start("Movie night", listOf(film("a", size), film("b", size), film("c")), 4)
        val taken = mutableListOf<String>(); broadcasts.taken = { id, item -> taken += "$id/$item" }
        val tab = hub.pair(access, "Laptop")
        val viewer = hub.post("/api/b/${b.id}/join", obj(), tab).run { getHeaderField("Set-Cookie").substringBefore(';').also { disconnect() } }
        val playing = hub.open("/api/b/${b.id}/file/a", viewer); val stays = hub.open("/api/b/${b.id}/file/b", viewer)
        val a = playing.inputStream; val other = stays.inputStream
        a.readNBytes(100_000); other.readNBytes(100_000)
        broadcasts.startParty("a")

        assertTrue("still on", broadcasts.take("a"))
        assertEquals(listOf("b", "c"), broadcasts.current!!.items.map { it.id }); assertEquals(listOf("${b.id}/a"), taken)
        assertNull("the watch party on it ended", broadcasts.party)
        val rest = try { a.readBytes().size.toLong() } catch (_: IOException) { 0L }
        assertTrue("cut off, not played to its end", 100_000 + rest < size)
        assertEquals("the other file plays on to its end", size, 100_000 + other.readBytes().size.toLong())
        playing.disconnect(); stays.disconnect()
        assertEquals(404, hub.status("/api/b/${b.id}/file/a", viewer))
        val state = JSONObject(read("/api/b/${b.id}/state", viewer)).getJSONArray("items")
        assertEquals(listOf("b", "c"), (0 until state.length()).map { state.getJSONObject(it).getString("id") })

        // A party on another file isn't touched; one asked for twice, or never there, changes nothing.
        broadcasts.startParty("b"); assertTrue(broadcasts.take("c")); assertTrue(broadcasts.take("c")); assertEquals("b", broadcasts.party!!.itemId)
        // It can be put back.
        assertEquals(1, broadcasts.add(listOf(film("a2"))))
        broadcasts.take("a2")
        assertFalse("with its last file gone it stops", broadcasts.take("b")); assertNull(broadcasts.current)
        assertEquals(410, hub.status("/api/b/${b.id}/state", viewer))
    }
}
