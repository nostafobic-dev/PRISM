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
import java.io.BufferedInputStream
import java.io.FileInputStream
import java.net.Socket

/**
 * 2.1.1, "Encrypted browsers only" (N-410), over real servers: what http:// still answers, who is let go and who stays,
 * and that a broadcast stops for the ones who go. The hub's [HubHttp] and a broadcasting phone's [CastServer].
 */
class EncryptedOnly211Test {
    @get:Rule val temp = TemporaryFolder()
    private var time = System.currentTimeMillis()
    private val access = HubAccess { time }
    private val broadcasts = BroadcastHub(access) { time }
    @Volatile private var only = false
    private lateinit var hub: TestHub
    private lateinit var away: TestHub
    private lateinit var id: String

    private fun item(text: String = "0123456789") = temp.newFile().apply { writeText(text) }.let { f -> BroadcastItem("film", "film.mp4", "video/mp4", f.length(), "", 42, { FileInputStream(f) }) }

    @Before fun start() {
        id = broadcasts.start("Movie night", listOf(item()), 4).id
        val files = HubLibrary(temp.newFolder(), access)
        val routes = object : HubRoutes {
            override val access = this@EncryptedOnly211Test.access
            override val library = files
            override val broadcast = broadcasts
            override fun state(peer: HubPeer) = peer.json()
            override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
            override fun asset(name: String) = "/* $name */".byteInputStream()
        }
        access.cut = broadcasts::gone
        hub = TestHub(routes, plainHttp = true, localNames = { setOf("qefto.local:31125") }, encryptedOnly = { only })
        away = TestHub(routes, plainHttp = true, encryptedOnly = { only }, vpn = true)
    }
    @After fun stop() { hub.close(); away.close(); broadcasts.stop(); access.close() }

    private class Answer(val status: Int, val headers: Map<String, String>, val body: String) {
        val cookie get() = headers.getValue("set-cookie").substringBefore(';')
        val json get() = JSONObject(body)
    }

    /** One http:// connection, kept as a browser keeps it; null once the hub has ended it. */
    private inner class Line(private val port: Int = hub.http.listeningPort, private val host: String = "127.0.0.1:$port") : AutoCloseable {
        private val socket = Socket("127.0.0.1", port).apply { soTimeout = 5_000 }
        private val input = BufferedInputStream(socket.getInputStream())
        fun ask(method: String, path: String, cookies: String = "", body: String = "{}"): Answer? = runCatching {
            socket.getOutputStream().apply {
                write(buildString {
                    append("$method $path HTTP/1.1\r\nHost: $host\r\n")
                    if (cookies.isNotEmpty()) append("Cookie: $cookies\r\n")
                    if (method != "GET") append("Origin: http://$host\r\nX-QEFTO: 1\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\n")
                    append("\r\n"); if (method != "GET") append(body)
                }.toByteArray()); flush()
            }
            val status = line()?.split(' ')?.get(1)?.toInt() ?: return null
            val headers = generateSequence { line()?.takeIf { it.isNotEmpty() } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
            val text = if (headers["transfer-encoding"] == "chunked") buildString { while (true) { val n = line()!!.toInt(16); append(String(input.readNBytes(n))); line(); if (n == 0) break } }
                else String(input.readNBytes(headers["content-length"]?.toInt() ?: 0))
            Answer(status, headers, text)
        }.getOrNull()
        private fun line(): String? {
            val text = StringBuilder()
            while (true) { val c = input.read(); if (c < 0) return null; if (c == '\n'.code) return text.toString().trimEnd('\r'); text.append(c.toChar()) }
        }
        override fun close() = socket.close()
    }

    private fun ask(method: String, path: String, cookies: String = "", body: String = "{}", at: TestHub = hub) = Line(at.http.listeningPort).use { it.ask(method, path, cookies, body)!! }
    private fun pair(name: String, at: TestHub = hub) = ask("POST", "/api/pair", body = obj("name" to name, "code" to access.issue("pair").code).toString(), at = at)
    private fun names() = access.peers().filter { it.id != "host" }.map { it.name }

    @Test fun `off, browsers come over http as before`() {
        val laptop = pair("Laptop")
        assertEquals(200, laptop.status)
        assertEquals(200, ask("GET", "/").status)
        assertEquals(200, ask("GET", "/api/state", laptop.cookie).status)
    }

    /** From the tap: the same listener, with nothing started again. */
    @Test fun `on, an http address leads to https, the same page of it`() {
        only = true
        for (path in listOf("/", "/hub.js", "/b/$id")) {
            val answer = ask("GET", path)
            assertEquals(path, 307, answer.status)
            assertEquals("${hub.origin}$path", answer.headers["location"])
        }
        assertEquals("the name on the network too", "https://qefto.local:31125/",
            Line(host = "qefto.local:31125").use { it.ask("GET", "/")!!.headers["location"] })
        assertEquals("https itself answers", 200, hub.status("/", null))
        only = false
        assertEquals("and off again, http does", 200, ask("GET", "/").status)
    }

    @Test fun `on, a page that was open is told where to go, and no code is used up`() {
        val laptop = pair("Laptop").cookie
        only = true
        for ((method, path) in listOf("GET" to "/api/state", "POST" to "/api/action")) {
            val answer = ask(method, path, laptop)
            assertEquals(path, 401, answer.status)
            assertEquals(hub.origin, answer.json.getString("secure"))
            assertEquals("The hub now takes only encrypted browsers. Open ${hub.origin} and pair again.", answer.json.getString("error"))
        }
        val code = access.issue("pair").code
        val refused = ask("POST", "/api/pair", body = obj("name" to "Tablet", "code" to code).toString())
        assertEquals(401, refused.status); assertEquals(hub.origin, refused.json.getString("secure"))
        assertNull(refused.headers["set-cookie"])
        assertEquals("the code still works, over https", 200, hub.post("/api/pair", obj("name" to "Tablet", "code" to code)).responseCode)
        assertFalse("and that browser isn't in the clear", access.peers().single { it.name == "Tablet" }.exposed)
        val watching = ask("GET", "/api/b/$id/state", laptop)
        assertEquals("a Watch page has no pairing form", 401, watching.status); assertFalse(watching.json.has("secure"))
    }

    @Test fun `a VPN's address keeps http, for it is encrypted there`() {
        only = true
        assertEquals(200, ask("GET", "/", at = away).status)
        val laptop = pair("Laptop", away)
        assertEquals(200, laptop.status)
        assertEquals(200, ask("GET", "/api/state", laptop.cookie, at = away).status)
        val peer = access.peers().single { it.name == "Laptop" }
        assertTrue(peer.plain && peer.vpn); assertFalse(peer.exposed)
    }

    @Test fun `only the browsers in the clear are let go`() {
        pair("Laptop"); pair("Windows PC"); pair("Away", away); hub.pair(access, "Encrypted")
        access.pair("Pixel", access.issue("pair").code, "127.0.0.1", app = true)
        val gone = mutableListOf<String>(); access.removed = { gone += it }
        val exposed = access.peers().filter { it.exposed }.map { it.id }
        access.letGoExposed()
        assertEquals(listOf("Away", "Encrypted", "Pixel"), names().sorted())
        assertEquals(exposed.toSet(), gone.toSet()); assertEquals(2, gone.size)
        access.letGoExposed()
        assertEquals("nobody twice", 2, gone.size)
    }

    /** Before, a viewer the hub let go kept its open stream until its page asked something again. */
    @Test fun `what they were watching ends with them`() {
        val laptop = pair("Laptop").cookie
        Line().use { old -> Line().use { stream ->
            val seat = "$laptop; ${old.ask("POST", "/api/b/$id/join", laptop)!!.cookie}"
            assertEquals(200, stream.ask("GET", "/api/b/$id/file/film", seat)?.status)
            assertEquals(1, broadcasts.viewers().size)
            access.letGoExposed()
            assertTrue(broadcasts.viewers().isEmpty())
            assertNull("the stream's connection is cut", stream.ask("GET", "/hub.css"))
        } }
    }

    @Test fun `a goodbye still gets its answer while watching`() {
        val laptop = pair("Laptop").cookie
        Line().use { line ->
            val seat = "$laptop; ${line.ask("POST", "/api/b/$id/join", laptop)!!.cookie}"
            assertEquals(200, line.ask("GET", "/api/b/$id/state", seat)?.status)
            assertEquals(200, line.ask("POST", "/api/action", seat, """{"op":"leave"}""")?.status)
            assertTrue(broadcasts.viewers().isEmpty()); assertTrue(names().isEmpty())
        }
    }

    @Test fun `whoever pairs is told once, and a wrong code isn't`() {
        val told = mutableListOf<HubPeer>(); access.joined = { told += it }
        access.issue("pair")
        assertTrue(ask("POST", "/api/pair", body = obj("name" to "Guess", "code" to "000000").toString()).status in 400..499)
        assertTrue(told.isEmpty())
        pair("Laptop"); hub.pair(access, "Encrypted")
        assertEquals(listOf("Laptop" to true, "Encrypted" to false), told.map { it.name to it.exposed })
    }

    // ---- A phone that broadcasts on the hub it joined ----------------------------------------------------------------

    private val pages = object : Pages { override val version = "1"; override fun asset(name: String) = "/* $name */".byteInputStream() }
    private fun caster(vpn: Boolean) = CastServer(pages, clock = { time }, tls = { key, chain -> jdk(key, chain) }).also { server ->
        val key = CastServer.newKey(); val root = CastServer.newKey()
        val ca = HubTls.certificate(root, root, null, emptySet())
        server.open("127.0.0.1", key, listOf(HubTls.certificate(key, root, ca, setOf("127.0.0.1")), ca), vpn)
        server.broadcast.start("From the Pixel", listOf(item()), 4)
    }
    /** The JDK's provider, as in [TestHub]. */
    private fun jdk(key: java.security.KeyPair, chain: List<java.security.cert.X509Certificate>): javax.net.ssl.SSLContext {
        val store = java.security.KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("k", key.private, CharArray(0), chain.toTypedArray()) }
        val keys = javax.net.ssl.KeyManagerFactory.getInstance(javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
        return javax.net.ssl.SSLContext.getInstance("TLS", "SunJSSE").apply { init(keys.keyManagers, null, null) }
    }

    @Test fun `a joined phone's broadcast follows the hub`() {
        val server = caster(vpn = false)
        try {
            val cast = server.broadcast.current!!.id; val port = server.port
            fun ticket(name: String) = CastTicket.mint(server.ticketKey, cast, CastGuest(name, name, false), time)
            val seat = Line(port).use { it.ask("POST", "/api/ticket", body = obj("ticket" to ticket("laptop")).toString())!! }
            assertEquals(200, seat.status)
            assertEquals(1, server.access.peers().count { it.exposed })
            server.encrypt(true)
            assertTrue("let go at once", server.access.peers().none { it.exposed })
            val page = Line(port).use { it.ask("GET", "/b/$cast")!! }
            assertEquals(307, page.status); assertEquals("https://127.0.0.1:$port/b/$cast", page.headers["location"])
            val kept = ticket("tablet")
            val refused = Line(port).use { it.ask("POST", "/api/ticket", body = obj("ticket" to kept).toString())!! }
            assertEquals(401, refused.status); assertEquals("Open the broadcast again from the hub.", refused.json.getString("error"))
            server.encrypt(false)
            assertEquals("the ticket wasn't used up", 200, Line(port).use { it.ask("POST", "/api/ticket", body = obj("ticket" to kept).toString())!! }.status)
        } finally { server.close() }
    }

    @Test fun `on a VPN its broadcast keeps http too`() {
        val server = caster(vpn = true)
        try {
            server.encrypt(true)
            val ticket = CastTicket.mint(server.ticketKey, server.broadcast.current!!.id, CastGuest("laptop", "Laptop", false), time)
            assertEquals(200, Line(server.port).use { it.ask("POST", "/api/ticket", body = obj("ticket" to ticket).toString())!! }.status)
            assertFalse(server.access.peers().single { it.id == "laptop" }.exposed)
        } finally { server.close() }
    }
}
