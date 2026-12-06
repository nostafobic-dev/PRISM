package dev.nostafobic.prism

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream

/** Audit F-11: file broadcasts with a separate viewer role, Range streaming and caching; beta69: paired devices only. */
class BroadcastTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 5_000_000L
    private val access = HubAccess { time }
    private val hub = BroadcastHub(access) { time }

    private fun item(name: String, text: String, folder: String = "", srt: String? = null): BroadcastItem {
        val file = temp.newFile(name).apply { writeText(text) }
        val sub = srt?.let { temp.newFile("$name.srt").apply { writeText(it) } }
        return BroadcastItem(name.substringBefore('.'), name, if (name.endsWith(".mp3")) "audio/mpeg" else "video/mp4",
            file.length(), folder, 42, { FileInputStream(file) }, sub?.let { s -> { s.inputStream() } })
    }

    private fun routes(library: HubLibrary) = object : HubRoutes {
        override val access = this@BroadcastTest.access
        override val library = library
        override val broadcast = hub
        override fun state(peer: HubPeer) = peer.json()
        override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
        override fun asset(name: String) = "<!doctype html>$name".byteInputStream()
    }

    private fun TestHub.join(id: String, paired: String?): Pair<Int, String?> {
        val response = post("/api/b/$id/join", obj(), paired)
        return (response.responseCode to response.getHeaderField("Set-Cookie")?.substringBefore(';')).also { response.disconnect() }
    }

    /** A device paired with the hub, as its session cookie. */
    private fun paired(name: String, address: String = "10.0.0.2") = "__Host-prism=" + access.pair(name, access.issue("pair").code, address)
    private fun peer(name: String) = access.session(access.pair(name, access.issue("pair").code, "10.0.0.9"))

    @Test fun pairedViewersOverHttps() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val b = hub.start("Movie night", listOf(item("film.mp4", "0123456789"), item("song.mp3", "abcdef", "Music",
            srt = "1\r\n00:00:01,000 --> 00:00:02,500\r\nHello\r\n")), maxViewers = 4)
        TestHub(routes(library)).use { server ->
            assertEquals(200, server.status("/b/${b.id}", null))
            // beta69 (owner: connect first, then watch): a device that isn't paired with the hub sees nothing and can't join.
            assertEquals(401, server.status("/api/b/${b.id}/info", null))
            assertEquals(401, server.join(b.id, null).first)
            val couch = paired("Couch")
            val info = server.open("/api/b/${b.id}/info", couch).run { JSONObject(inputStream.bufferedReader().readText()).also { disconnect() } }
            assertEquals("Movie night", info.getString("title"))
            assertTrue(!info.has("otp"))
            assertEquals(401, server.status("/api/b/${b.id}/state", null))

            val (ok, first) = server.join(b.id, couch)
            assertEquals(200, ok)
            assertTrue(first!!.startsWith(BroadcastHub.COOKIE + "="))
            // The same device again (a reload) takes its own place: still one viewer, under its paired name.
            val cookie = server.join(b.id, couch).second!!
            assertEquals(1, hub.viewers().size)
            assertEquals("Couch", hub.viewers().single().name)
            assertEquals(401, server.status("/api/b/${b.id}/state", first))

            val state = server.open("/api/b/${b.id}/state", cookie).run { JSONObject(inputStream.bufferedReader().readText()).also { disconnect() } }
            assertEquals("Movie night", state.getString("title"))
            assertEquals(2, state.getJSONArray("items").length())
            assertEquals("Music", state.getJSONArray("items").getJSONObject(1).getString("folder"))

            // The viewer role cannot reach the paired-device API at all.
            assertEquals(401, server.post("/api/action", obj("op" to "analyze", "url" to "https://x.example"), cookie).run { responseCode.also { disconnect() } })
            assertEquals(401, server.status("/api/state", cookie))

            val seek = server.open("/api/b/${b.id}/file/film", cookie).apply { setRequestProperty("Range", "bytes=3-6") }
            assertEquals(206, seek.responseCode)
            assertEquals("bytes 3-6/10", seek.getHeaderField("Content-Range"))
            assertEquals("3456", seek.inputStream.bufferedReader().readText())
            val etag = seek.getHeaderField("ETag")
            assertTrue(seek.getHeaderField("Cache-Control").contains("max-age"))
            seek.disconnect()
            val tail = server.open("/api/b/${b.id}/file/film", cookie).apply { setRequestProperty("Range", "bytes=-3") }
            assertEquals("789", tail.inputStream.bufferedReader().readText()); tail.disconnect()
            val open = server.open("/api/b/${b.id}/file/film", cookie).apply { setRequestProperty("Range", "bytes=8-") }
            assertEquals("89", open.inputStream.bufferedReader().readText()); open.disconnect()
            val cached = server.open("/api/b/${b.id}/file/film", cookie).apply { setRequestProperty("If-None-Match", etag) }
            assertEquals(304, cached.responseCode); cached.disconnect()

            val vtt = server.open("/api/b/${b.id}/sub/song", cookie).run { inputStream.bufferedReader().readText().also { disconnect() } }
            assertTrue(vtt.startsWith("WEBVTT"))
            assertTrue("00:00:01.000 --> 00:00:02.500" in vtt)
            assertEquals(404, server.status("/api/b/${b.id}/file/missing", cookie))

            // The host removes the viewer: its cookie stops working and that device can't come back into this broadcast.
            hub.remove(hub.viewers().single().id)
            assertEquals(401, server.status("/api/b/${b.id}/state", cookie))
            assertEquals(403, server.join(b.id, couch).first)

            // A device disconnected from the hub stops watching at once.
            val laptop = server.join(b.id, paired("Laptop", "10.0.0.3")).second!!
            assertEquals(200, server.status("/api/b/${b.id}/state", laptop))
            access.revoke(hub.viewers().single().peerId)
            assertEquals(401, server.status("/api/b/${b.id}/state", laptop))

            val tablet = server.join(b.id, paired("Tablet", "10.0.0.4")).second!!
            hub.stop()
            assertEquals(410, server.status("/api/b/${b.id}/state", tablet))
            // The next broadcast forgets who was removed from the last one.
            val next = hub.start("Again", listOf(item("again.mp4", "y")), maxViewers = 4)
            assertEquals(200, server.join(next.id, couch).first)
        }
        access.close()
    }

    @Test fun onlyPairedDevicesJoinAndTheLimitHolds() {
        val b = hub.start("", listOf(item("a.mp4", "x")), maxViewers = 1)
        assertEquals("PRISM broadcast", b.title)
        hub.join(b.id, peer("One"), "c1")
        assertEquals(409, runCatching { hub.join(b.id, peer("Two"), "c2") }.exceptionOrNull().let { (it as HubError).status })
    }

    @Test fun viewerSessionsExpireAfterFourHours() {
        val b = hub.start("Late", listOf(item("a.mp4", "x")), maxViewers = 4)
        val key = hub.join(b.id, peer("One"), "c1")
        time += BroadcastHub.SESSION_MS + 1
        assertEquals(401, runCatching { hub.viewer(b.id, key) }.exceptionOrNull().let { (it as HubError).status })
    }

    @Test fun revokedSourceGivesAClearError() {
        val gone = BroadcastItem("g", "gone.mp4", "video/mp4", 10, opener = { throw SecurityException("revoked") })
        assertEquals(410, runCatching { gone.open() }.exceptionOrNull().let { (it as HubError).status })
        val moved = BroadcastItem("m", "moved.mp4", "video/mp4", 10, opener = { FileInputStream(File(temp.root, "nope")) })
        assertEquals(410, runCatching { moved.open() }.exceptionOrNull().let { (it as HubError).status })
    }

    @Test fun srtBecomesVtt() {
        assertEquals("WEBVTT\n\n1\n00:01:02.003 --> 00:01:04.005\nHi\n",
            Subtitles.toVtt("﻿1\r\n00:01:02,003 --> 00:01:04,005\r\nHi\r\n"))
        assertEquals("WEBVTT\n\nkeep", Subtitles.toVtt("WEBVTT\n\nkeep"))
    }
}
