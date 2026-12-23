package dev.nostafobic.qefto

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.BufferedInputStream
import java.io.FileInputStream
import java.net.Socket

/**
 * 376, the owner: "Everytime I exit from broadcast, I need to press the try again button twice … the web structure
 * collapsed". A browser keeps its connections and sends the next request on one it has used; what a refused request left
 * unread there spoiled that next one, and leaving cut the connection its own answer was due on.
 */
class Final376LeaveTest {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private val broadcasts = BroadcastHub(access)
    private lateinit var hub: TestHub
    private lateinit var id: String

    @Before fun start() {
        val film = temp.newFile("film.mp4").apply { writeText("0123456789") }
        id = broadcasts.start("Movie night", listOf(BroadcastItem("film", "film.mp4", "video/mp4", film.length(), "", 42, { FileInputStream(film) })), 4).id
        val files = HubLibrary(temp.newFolder(), access)
        hub = TestHub(object : HubRoutes {
            override val access = this@Final376LeaveTest.access
            override val library = files
            override val broadcast = broadcasts
            override fun state(peer: HubPeer) = peer.json()
            override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
            override fun asset(name: String) = "/* $name */".byteInputStream()
        }, plainHttp = true)
    }

    @After fun stop() { hub.close(); broadcasts.stop(); access.close() }

    private class Answer(val status: Int, val headers: Map<String, String>, val body: String)

    /** One connection, kept for request after request as a browser keeps it. */
    private inner class Line : AutoCloseable {
        private val origin = "127.0.0.1:${hub.http.listeningPort}"
        private val socket = Socket("127.0.0.1", hub.http.listeningPort).apply { soTimeout = 5_000 }
        private val input = BufferedInputStream(socket.getInputStream())
        /** Null: the hub ended the connection without an answer. */
        fun ask(method: String, path: String, cookies: String = "", body: String? = if (method == "POST") "{}" else null, length: Int? = body?.length, more: String = ""): Answer? {
            val head = buildString {
                append("$method $path HTTP/1.1\r\nHost: $origin\r\n")
                if (cookies.isNotEmpty()) append("Cookie: $cookies\r\n")
                if (method != "GET") append("Origin: http://$origin\r\nX-QEFTO: 1\r\nContent-Type: application/json\r\n")
                if (length != null) append("Content-Length: $length\r\n")
                append(more).append("\r\n").append(body.orEmpty())
            }
            return runCatching {
                socket.getOutputStream().apply { write(head.toByteArray()); flush() }
                val status = line()?.split(' ')?.get(1)?.toInt() ?: return null
                val headers = generateSequence { line()?.takeIf { it.isNotEmpty() } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
                val text = if (headers["transfer-encoding"] == "chunked") buildString {
                    while (true) { val n = line()!!.toInt(16); append(String(input.readNBytes(n))); line(); if (n == 0) break }
                } else if (method == "HEAD") "" else String(input.readNBytes(headers["content-length"]?.toInt() ?: 0))
                Answer(status, headers, text)
            }.getOrNull()
        }
        /** What came after the last answer, though nothing was asked. */
        fun stray(): Int { Thread.sleep(200); return input.available() }
        private fun line(): String? {
            val text = StringBuilder()
            while (true) { val c = input.read(); if (c < 0) return null; if (c == '\n'.code) return text.toString().trimEnd('\r'); text.append(c.toChar()) }
        }
        override fun close() = socket.close()
    }

    private fun paired(name: String = "Laptop") = "qefto=" + access.pair(name, access.issue("pair").code, "127.0.0.1", plain = true)
    private fun Answer?.cookie() = this!!.headers["set-cookie"]!!.substringBefore(';')

    @Test fun leavingIsAnsweredAndJoiningAgainWorksTheFirstTime() {
        val me = paired()
        Line().use { line ->
            repeat(3) { round ->
                val joined = line.ask("POST", "/api/b/$id/join", me)
                assertEquals("round $round: one tap brings you back", 200, joined?.status)
                val seat = "$me; ${joined.cookie()}"
                assertEquals(200, line.ask("GET", "/api/b/$id/state", seat)?.status)
                val left = line.ask("POST", "/api/b/$id/leave", seat)
                assertEquals("round $round: leaving gets its answer", 200, left?.status)
                assertTrue("and drops the cookie", left!!.headers["set-cookie"]!!.contains("Max-Age=0"))
                assertTrue(broadcasts.viewers().isEmpty())
            }
        }
    }

    /** What the browser did with 375: its second try at leaving was refused, and the next request there broke. */
    @Test fun aRefusedRequestLeavesNothingForTheNextOne() {
        val me = paired()
        Line().use { line ->
            assertEquals(401, line.ask("POST", "/api/b/$id/leave", me)?.status)
            assertEquals(200, line.ask("POST", "/api/b/$id/join", me)?.status)
            assertEquals(404, line.ask("POST", "/api/nothing", me, body = "x".repeat(40_000))?.status)
            assertEquals("the page's stylesheet comes whole", "/* hub.css */", line.ask("GET", "/hub.css")?.body)
            assertEquals(401, line.ask("POST", "/api/action", body = """{"op":"clip"}""")?.status)
            assertEquals(200, line.ask("GET", "/")?.status)
            assertEquals("a body nobody expects", 200, line.ask("GET", "/hub.css", body = "GET /x HTTP/1.1\r\n\r\n")?.status)
            assertEquals("isn't taken for a request", "/* hub.js */", line.ask("GET", "/hub.js")?.body)
        }
    }

    /** The page's files asked for again, as browsers do on every visit: "not modified", and not a byte more. */
    @Test fun notModifiedHasNoBody() {
        Line().use { line ->
            for (file in listOf("/hub.css", "/theme.css")) {
                val tag = line.ask("GET", file)!!.headers["etag"]
                assertEquals(304, line.ask("GET", file, more = "Accept-Encoding: gzip, deflate\r\nIf-None-Match: $tag\r\n")?.status)
                assertEquals("$file: bytes nobody asked for", 0, line.stray())
            }
            assertEquals("/* hub.js */", line.ask("GET", "/hub.js")?.body)
            assertEquals("close", line.ask("HEAD", "/hub.css")?.headers?.get("connection"))
        }
    }

    @Test fun whatCantBeReadAwayEndsTheConnection() {
        Line().use { line ->
            val answer = line.ask("POST", "/api/nothing", paired(), length = HubLibrary.MAX_CHUNK + 1)
            assertEquals(404, answer?.status)
            assertEquals("close", answer?.headers?.get("connection")?.lowercase())
            assertEquals(null, line.ask("GET", "/hub.css"))
        }
    }

    /** Joining again over a connection of the old visit answers there; the old visit's other connections still end. */
    @Test fun takingYourPlaceAgainCutsOnlyTheOthers() {
        val me = paired()
        val old = Line(); val other = Line()
        val seat = "$me; ${old.ask("POST", "/api/b/$id/join", me).cookie()}"
        assertEquals(200, old.ask("GET", "/api/b/$id/state", seat)?.status)
        assertEquals(200, other.ask("GET", "/api/b/$id/file/film", seat)?.status)
        assertEquals("answered where it was asked", 200, old.ask("POST", "/api/b/$id/join", seat)?.status)
        assertEquals("the old visit's stream is cut", null, other.ask("GET", "/hub.css"))
        assertEquals(1, broadcasts.viewers().size)
        old.close(); other.close()
    }
}
