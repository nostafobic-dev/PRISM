package dev.nostafobic.qefto

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataInputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** N-28: live screen cast fan-out, its wire format, slow viewers, and the viewer API over real HTTPS. */
class ScreenFeedTest {
    @get:Rule val temp = TemporaryFolder()

    private val sps = byteArrayOf(0, 0, 0, 1, 0x67, 0x64, 0x00, 0x28, 0x11)
    private val pps = byteArrayOf(0, 0, 0, 1, 0x68, 0x22)
    private val csd = sps + pps
    private val idr = byteArrayOf(0, 0, 0, 1, 0x65, 1, 2, 3)
    private val delta = byteArrayOf(0, 0, 0, 1, 0x41, 9)

    private class Frame(val type: Int, val flags: Int, val timeUs: Long, val payload: ByteArray)

    private fun DataInputStream.frame(): Frame {
        val type = readUnsignedByte(); val flags = readUnsignedByte(); readShort()
        val length = readInt(); val time = readLong()
        return Frame(type, flags, time, ByteArray(length).also { readFully(it) })
    }

    /** Reads frames, skipping pings. */
    private fun DataInputStream.next(): Frame { while (true) { val f = frame(); if (f.type != ScreenFeed.TYPE_PING) return f } }

    @Test fun codecStringComesFromTheSps() {
        assertEquals("avc1.640028", ScreenFeed.codecString(csd))
        assertEquals("avc1.640028", ScreenFeed.codecString(byteArrayOf(0, 0, 1, 0x67, 0x64, 0x00, 0x28)))
        assertNull(ScreenFeed.codecString(pps))
        assertEquals(2, ScreenFeed.nalUnits(csd).size)
    }

    @Test fun aViewerStartsWithTheFormatAndWaitsForAKeyFrame() {
        val feed = ScreenFeed(audio = true)
        var keyRequests = 0
        feed.onKeyFrameNeeded = { keyRequests++ }
        feed.configureVideo(1280, 720, csd)
        feed.configureAudio(ScreenFeed.AudioInfo("opus", 48_000, 2))
        val viewer = feed.open()
        assertTrue("joining asks the encoder for a key frame", keyRequests >= 1)
        feed.video(delta, key = false, timeUs = 10)   // can't be decoded without a key frame: skipped
        feed.video(idr, key = true, timeUs = 20)
        feed.audio(byteArrayOf(7, 7), timeUs = 25)
        feed.video(delta, key = false, timeUs = 30)

        val input = DataInputStream(viewer)
        val meta = input.next()
        assertEquals(ScreenFeed.TYPE_VIDEO_META, meta.type)
        val info = JSONObject(String(meta.payload))
        assertEquals("avc1.640028", info.getString("codec"))
        assertEquals(1280, info.getInt("width"))
        assertEquals("opus", JSONObject(String(input.next().payload)).getString("codec"))
        val key = input.next()
        assertEquals(ScreenFeed.TYPE_VIDEO, key.type)
        assertEquals(ScreenFeed.FLAG_KEY, key.flags and ScreenFeed.FLAG_KEY)
        assertEquals(20, key.timeUs)
        assertArrayEquals("the SPS/PPS ride in front of every key frame", csd + idr, key.payload)
        assertEquals(ScreenFeed.TYPE_AUDIO, input.next().type)
        val after = input.next()
        assertEquals(30, after.timeUs)
        assertArrayEquals(delta, after.payload)
    }

    @Test fun aSlowViewerSkipsToTheNextKeyFrameWithoutSlowingOthers() {
        var now = 1_000_000L
        val feed = ScreenFeed(audio = false) { now }
        var keyRequests = 0
        feed.onKeyFrameNeeded = { keyRequests++ }
        feed.configureVideo(640, 360, csd)
        val slow = feed.open()
        val fast = feed.open()
        val fastInput = DataInputStream(fast)
        fastInput.next() // meta
        feed.video(idr, true, 0)
        assertEquals(ScreenFeed.TYPE_VIDEO, fastInput.next().type)
        val big = ByteArray(256 * 1024).also { it[3] = 1; it[4] = 0x41 }
        val requestsBefore = keyRequests
        now += 1_000 // key frame requests are throttled; this one comes well after the joins
        // ~4 MB of deltas that the slow viewer never reads. The publisher must never block.
        repeat(16) { i -> feed.video(big, false, 1_000L + i); fastInput.next() }
        assertTrue("falling behind asks for a fresh key frame", keyRequests > requestsBefore)
        feed.video(idr, true, 99_000)
        val input = DataInputStream(slow)
        input.next() // meta
        var frames = 0
        var last: Frame
        do { last = input.next(); frames++ } while (last.timeUs != 99_000L)
        assertTrue("the backlog was dropped instead of queued ($frames frames)", frames < 12)
        assertEquals(ScreenFeed.FLAG_KEY, last.flags and ScreenFeed.FLAG_KEY)
    }

    @Test fun closingEndsEveryStreamWithAReason() {
        val feed = ScreenFeed(audio = false)
        var closed = false
        feed.onClose { closed = true }
        feed.configureVideo(640, 360, csd)
        val viewer = feed.open()
        feed.close()
        assertTrue(closed)
        val input = DataInputStream(viewer)
        input.next() // meta
        val end = input.next()
        assertEquals(ScreenFeed.TYPE_END, end.type)
        assertTrue(JSONObject(String(end.payload)).getString("reason").contains("stopped"))
        assertEquals(-1, viewer.read())
        // Opening after the end gives the end frame straight away.
        val late = DataInputStream(feed.open())
        assertEquals(ScreenFeed.TYPE_END, late.next().type)
    }

    @Test fun idleStreamsSendPings() {
        val feed = ScreenFeed(audio = false)
        val viewer = feed.open()
        val executor = Executors.newSingleThreadExecutor()
        val first = executor.submit<Frame> { DataInputStream(viewer).frame() }
        val frame = first.get(ScreenFeed.PING_MS + 2_000, TimeUnit.MILLISECONDS)
        assertEquals(ScreenFeed.TYPE_PING, frame.type)
        viewer.close()
        executor.shutdownNow()
        assertEquals(0, feed.viewerCount)
    }

    private fun routes(access: HubAccess, hub: BroadcastHub) = object : HubRoutes {
        override val access = access
        override val library = HubLibrary(temp.newFolder(), access)
        override val broadcast = hub
        override fun state(peer: HubPeer) = peer.json()
        override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
        override fun asset(name: String) = "<!doctype html>$name".byteInputStream()
    }

    @Test fun liveScreenOverHttpsForPairedDevices() {
        val access = HubAccess()
        val hub = BroadcastHub(access)
        val feed = ScreenFeed(audio = false)
        feed.configureVideo(1280, 720, csd)
        val b = hub.startScreen("My screen", feed, maxViewers = 4)
        assertTrue(b.live)
        TestHub(routes(access, hub)).use { server ->
            val paired = "__Host-qefto=" + access.pair("Laptop", access.issue("pair").code, "10.0.0.2")
            assertEquals(401, server.status("/api/b/${b.id}/info", null))
            val info = server.open("/api/b/${b.id}/info", paired).run { JSONObject(inputStream.bufferedReader().readText()).also { disconnect() } }
            assertTrue(info.getBoolean("screen"))
            assertFalse(info.has("otp"))
            assertEquals(401, server.status("/api/b/${b.id}/live", null))

            // A paired device joins with nothing to type (beta69).
            val join = server.post("/api/b/${b.id}/join", obj(), paired)
            assertEquals(200, join.responseCode)
            val cookie = join.getHeaderField("Set-Cookie").substringBefore(';')
            val state = JSONObject(join.inputStream.bufferedReader().readText()); join.disconnect()
            assertTrue(state.getJSONObject("screen").getBoolean("live"))
            assertEquals(0, state.getJSONArray("items").length())

            val live = server.open("/api/b/${b.id}/live", cookie)
            assertEquals(200, live.responseCode)
            assertEquals("application/octet-stream", live.contentType)
            assertEquals("no-store", live.getHeaderField("Cache-Control"))
            val input = DataInputStream(live.inputStream)
            assertEquals(ScreenFeed.TYPE_VIDEO_META, input.next().type)
            // Publish until the viewer's stream is attached, then a key frame must arrive.
            val publisher = Executors.newSingleThreadScheduledExecutor()
            publisher.scheduleAtFixedRate({ feed.video(idr, true, System.nanoTime() / 1000) }, 0, 50, TimeUnit.MILLISECONDS)
            val key = input.next()
            assertEquals(ScreenFeed.TYPE_VIDEO, key.type)
            assertArrayEquals(csd + idr, key.payload)
            assertEquals(HubHttp.LIVE_WATCHING, hub.viewers().single().watching)

            // The host removes the viewer: its live stream is cut at once.
            hub.remove(hub.viewers().single().id)
            val cut = runCatching { while (true) input.next() }.exceptionOrNull()
            assertTrue("stream ended after removal", cut != null)
            publisher.shutdownNow()
            live.disconnect()

            // Stopping the broadcast closes the feed.
            hub.stop()
            assertTrue(feed.closed)
        }
    }

    @Test fun aLiveScreenNeedsAPairedDevice() {
        val access = HubAccess()
        val hub = BroadcastHub(access)
        val b = hub.startScreen("", ScreenFeed(audio = true), maxViewers = 2)
        assertEquals("Live screen", b.title)
        TestHub(routes(access, hub)).use { server ->
            assertEquals(401, server.post("/api/b/${b.id}/join", obj()).run { responseCode.also { disconnect() } })
            val ok = server.post("/api/b/${b.id}/join", obj(), "__Host-qefto=" + access.pair("TV", access.issue("pair").code, "10.0.0.5"))
            assertEquals(200, ok.responseCode); ok.disconnect()
        }
        // A watch party makes no sense for a live screen.
        assertEquals(409, runCatching { hub.startParty("x") }.exceptionOrNull().let { (it as HubError).status })
    }

}
