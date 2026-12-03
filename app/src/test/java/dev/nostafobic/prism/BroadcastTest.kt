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

/** Audit F-11: file broadcasts with a separate viewer role, OTP, Range streaming and caching. */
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

    private fun TestHub.join(id: String, code: String, name: String = "Couch"): Pair<Int, String?> {
        val response = post("/api/b/$id/join", obj("code" to code, "name" to name))
        return (response.responseCode to response.getHeaderField("Set-Cookie")?.substringBefore(';')).also { response.disconnect() }
    }

    @Test fun viewerFlowOverHttps() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val b = hub.start("Movie night", listOf(item("film.mp4", "0123456789"), item("song.mp3", "abcdef", "Music",
            srt = "1\r\n00:00:01,000 --> 00:00:02,500\r\nHello\r\n")), otpRequired = true, maxViewers = 4)
        TestHub(routes(library)).use { server ->
            assertEquals(200, server.status("/b/${b.id}", null))
            val info = server.open("/api/b/${b.id}/info").run { inputStream.bufferedReader().readText().also { disconnect() } }
            assertTrue(JSONObject(info).getBoolean("otp"))
            assertEquals(401, server.status("/api/b/${b.id}/state", null))

            assertEquals(403, server.join(b.id, "WRONG234").first)
            val code = hub.code()
            val (ok, cookie) = server.join(b.id, code.code)
            assertEquals(200, ok)
            assertNotNull(cookie)
            assertTrue(cookie!!.startsWith(BroadcastHub.COOKIE + "="))
            assertEquals(403, server.join(b.id, code.code, "Second").first)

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

            val viewerId = hub.viewers().single().id
            hub.remove(viewerId)
            assertEquals(401, server.status("/api/b/${b.id}/state", cookie))

            val again = server.join(b.id, hub.code().code).second!!
            hub.stop()
            assertEquals(410, server.status("/api/b/${b.id}/state", again))
        }
        access.close()
    }

    @Test fun openBroadcastNeedsNoCodeAndRespectsViewerLimit() {
        val b = hub.start("", listOf(item("a.mp4", "x")), otpRequired = false, maxViewers = 1)
        assertEquals("PRISM broadcast", b.title)
        hub.join(b.id, "", "One", "c1")
        assertEquals(409, runCatching { hub.join(b.id, "", "Two", "c2") }.exceptionOrNull().let { (it as HubError).status })
    }

    @Test fun viewerSessionsExpireAfterFourHours() {
        val b = hub.start("Late", listOf(item("a.mp4", "x")), otpRequired = false, maxViewers = 4)
        val key = hub.join(b.id, "", "One", "c1")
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
