package dev.nostafobic.qefto

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileInputStream
import java.net.Socket

/**
 * beta71 (owner's plan, step 2; N-161): browsers on Wi-Fi, the hotspot and VPNs use plain HTTP with a warning that
 * suggests the app; tunnels keep HTTPS; QEFTO apps always use HTTPS with the pinned certificate.
 */
class Beta71Test {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private val broadcast = BroadcastHub(access)

    private fun routes() = object : HubRoutes {
        override val access = this@Beta71Test.access
        override val library = HubLibrary(temp.newFolder(), access)
        override val broadcast = this@Beta71Test.broadcast
        override fun state(peer: HubPeer) = peer.json()
        override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
        override fun asset(name: String) = "<!doctype html>$name".byteInputStream()
    }

    /** One plain-HTTP exchange, written by hand so the Host header can be anything. */
    private class Reply(val status: Int, val headers: Map<String, List<String>>, val body: String) {
        fun header(name: String) = headers[name.lowercase()]?.firstOrNull()
    }

    private fun raw(port: Int, method: String, path: String, host: String = "127.0.0.1:$port", headers: Map<String, String> = emptyMap(),
        body: String? = null): Reply = Socket("127.0.0.1", port).use { socket ->
        socket.soTimeout = 4000
        val bytes = body?.toByteArray()
        val head = buildString {
            append("$method $path HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n")
            headers.forEach { (k, v) -> append("$k: $v\r\n") }
            if (bytes != null) append("Content-Type: application/json\r\nContent-Length: ${bytes.size}\r\n")
            append("\r\n")
        }
        socket.getOutputStream().apply { write(head.toByteArray()); bytes?.let(::write); flush() }
        val text = socket.getInputStream().readBytes().toString(Charsets.UTF_8)
        val (top, rest) = text.split("\r\n\r\n", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val lines = top.split("\r\n")
        val found = lines.drop(1).filter { ':' in it }.groupBy({ it.substringBefore(':').trim().lowercase() }, { it.substringAfter(':').trim() })
        Reply(lines[0].split(' ')[1].toInt(), found, rest)
    }

    private fun pairPlain(port: Int, name: String = "Laptop"): Reply = raw(port, "POST", "/api/pair",
        headers = mapOf("Origin" to "http://127.0.0.1:$port", "X-QEFTO" to "1"),
        body = obj("name" to name, "code" to access.issue("pair").code).toString())

    @Test fun wifiAndVpnListenersServeBrowsersOverPlainHttp() {
        TestHub(routes(), plainHttp = true).use { hub ->
            val port = hub.http.listeningPort
            val page = raw(port, "GET", "/")
            assertEquals(200, page.status)
            assertTrue(page.body.contains("index.html"))

            val paired = pairPlain(port)
            assertEquals(200, paired.status)
            val cookie = paired.header("Set-Cookie")!!
            // __Host- cookies must be Secure, which browsers refuse over http: the plain cookie is "qefto", still HttpOnly and strict.
            assertTrue(cookie, cookie.startsWith("qefto="))
            assertTrue(cookie.contains("HttpOnly") && cookie.contains("SameSite=Strict"))
            assertFalse(cookie.contains("Secure"))
            val session = cookie.substringBefore(';')
            assertEquals(200, raw(port, "GET", "/api/state", headers = mapOf("Cookie" to session)).status)
            // The same key under the encrypted cookie's name, or over HTTPS, isn't a session there.
            assertEquals(401, raw(port, "GET", "/api/state", headers = mapOf("Cookie" to "__Host-" + session)).status)
            assertEquals(401, hub.status("/api/state", "__Host-" + session))

            // Writes still need QEFTO's header and this page's own origin, now http://.
            val wrongOrigin = raw(port, "POST", "/api/action", headers = mapOf("Origin" to "https://127.0.0.1:$port", "X-QEFTO" to "1", "Cookie" to session),
                body = obj("op" to "clip", "text" to "hi").toString())
            assertEquals(403, wrongOrigin.status)
            val action = raw(port, "POST", "/api/action", headers = mapOf("Origin" to "http://127.0.0.1:$port", "X-QEFTO" to "1", "Cookie" to session),
                body = obj("op" to "clip", "text" to "hi").toString())
            assertEquals(200, action.status)

            // HTTPS keeps working on the same port, for the app and for anyone who trusted the certificate.
            assertEquals(200, hub.status("/", null))
            val app = hub.pair(access, "Pixel")
            assertTrue(app.startsWith("__Host-qefto="))
            assertEquals(200, hub.status("/api/state", app))
            // An encrypted session isn't accepted in the clear.
            assertEquals(401, raw(port, "GET", "/api/state", headers = mapOf("Cookie" to "qefto=" + app.substringAfter('='))).status)
        }
        access.close()
    }

    @Test fun tunnelsKeepHttps() {
        TestHub(routes(), aliases = { setOf("x.example.com:4242") }, plainHttp = true).use { hub ->
            val port = hub.http.listeningPort
            // A tunnel's name over plain HTTP is sent to https:// at that name, for a moment only (307, not remembered).
            val tunnel = raw(port, "GET", "/b/abcdefgh1234", host = "x.example.com:4242")
            assertEquals(307, tunnel.status)
            assertEquals("https://x.example.com:4242/b/abcdefgh1234", tunnel.header("Location"))
            // Pairing in the clear through a tunnel is refused the same way, before the code is looked at.
            val ticket = access.issue("pair")
            val pairing = raw(port, "POST", "/api/pair", host = "x.example.com:4242",
                headers = mapOf("Origin" to "http://x.example.com:4242", "X-QEFTO" to "1"), body = obj("name" to "Visitor", "code" to ticket.code).toString())
            assertEquals(307, pairing.status)
            assertEquals(CodeStatus.Active, access.status("pair", ticket.code))
            // Unknown names are still refused (DNS rebinding).
            assertEquals(403, raw(port, "GET", "/", host = "evil.example:80").status)
        }
        // Loopback, where QEFTO's own bore tunnel arrives: HTTPS only.
        TestHub(routes()).use { hub ->
            val port = hub.http.listeningPort
            val reply = raw(port, "GET", "/")
            assertEquals(307, reply.status)
            assertEquals("https://127.0.0.1:$port/", reply.header("Location"))
            assertEquals(307, pairPlain(port).status)
        }
        access.close()
    }

    @Test fun aPlainSessionOnlyWorksFromTheAddressThatPaired() {
        val key = access.pair("Laptop", access.issue("pair").code, "192.168.1.40", plain = true)
        assertEquals("Laptop", access.session(key, "192.168.1.40", plain = true).name)
        // A copy of the cookie, seen on the network, is useless from another device.
        assertEquals(401, runCatching { access.session(key, "192.168.1.66", plain = true) }.exceptionOrNull().let { (it as HubError).status })
        // …or over an encrypted connection.
        assertEquals(401, runCatching { access.session(key, "192.168.1.40") }.exceptionOrNull().let { (it as HubError).status })
        // Encrypted sessions (the QEFTO app, the native link) don't depend on the address.
        val app = access.pair("Pixel", access.issue("pair").code, "192.168.1.41", app = true)
        assertEquals("Pixel", access.session(app).name)
        assertEquals("Pixel", access.session(app, "10.9.9.9").name)
        access.close()
    }

    @Test fun broadcastsOverPlainHttpUseTheirOwnCookie() {
        val file = temp.newFile("film.mp4").apply { writeText("0123456789") }
        val b = broadcast.start("Movie night", listOf(BroadcastItem("film", "film.mp4", "video/mp4", file.length(), "", 42, { FileInputStream(file) })), 4)
        TestHub(routes(), plainHttp = true).use { hub ->
            val port = hub.http.listeningPort
            val session = pairPlain(port).header("Set-Cookie")!!.substringBefore(';')
            val joined = raw(port, "POST", "/api/b/${b.id}/join", headers = mapOf("Origin" to "http://127.0.0.1:$port", "X-QEFTO" to "1", "Cookie" to session), body = "{}")
            assertEquals(200, joined.status)
            val viewer = joined.header("Set-Cookie")!!
            assertTrue(viewer, viewer.startsWith("qefto-b=") && !viewer.contains("Secure"))
            val watching = raw(port, "GET", "/api/b/${b.id}/file/film", headers = mapOf("Cookie" to viewer.substringBefore(';')))
            assertEquals(200, watching.status)
            assertEquals("0123456789", watching.body)
        }
        broadcast.stop()
        access.close()
    }

    @Test fun theQrCodeOpensPlainHttpInABrowserButTheAppStaysOnHttps() {
        val ca = "ab".repeat(32)
        val text = PhoneLink.of("http://192.168.1.5:7743", ca.chunked(2).joinToString(":").uppercase(), "ABCD2345")
        assertEquals("http://192.168.1.5:7743/#ca=$ca&pair=ABCD2345", text)
        assertEquals(PhoneLink("https://192.168.1.5:7743", ca, "ABCD2345"), PhoneLink.parse(text))
        // Older QR codes (https://) still work.
        assertEquals(PhoneLink("https://192.168.1.5:7743", ca, "ABCD2345"), PhoneLink.parse(text.replace("http://", "https://")))
        assertEquals(listOf("https://192.168.1.5:7743"), HubTrust.secureAddresses(listOf("http://192.168.1.5:7743", "https://bore.pub:41234")))
    }

    @Test fun theWebPagesWarnOnPlainHttpAndStillCopy() {
        val hub = File("src/main/assets/hub").takeIf { it.isDirectory } ?: File("app/src/main/assets/hub")
        val index = File(hub, "index.html").readText()
        assertTrue(index.contains("id=\"plain-note\""))
        assertTrue(index.contains("use the QEFTO app"))
        val ui = File(hub, "ui.js").readText()
        assertTrue(ui.contains("export function plainLink") && ui.contains("100\\.") && ui.contains("execCommand(\"copy\")"))
        // rc8: the note is held in `note` (it goes after 5 s, Rc8Test); still shown only on a plain link.
        assertTrue(File(hub, "hub.js").readText().contains("const note = by(\"plain-note\");\n note.hidden = !plainLink();"))
        // Only copyText touches the clipboard API (hidden on plain http://), so Copy works on both.
        for (name in listOf("hub.js", "transfer.js", "watch.js")) assertFalse(name, File(hub, name).readText().contains("clipboard.writeText"))
        assertTrue(File(hub, "watch.js").readText().contains("isSecureContext"))
    }
}
