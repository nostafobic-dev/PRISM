// Removed from the app's tests in beta75 with the tunnels. As it was in beta74 (commit 951e280); not compiled. See ../README.md.
package dev.nostafobic.prism

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Remote access (N-35): addresses, host names in the certificate, the bore tunnel end to end, and the pairing cap. */
class RemoteAccessTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun publicAddressesAreParsedStrictly() {
        assertEquals("example.com" to null, RemoteAccess.parse("example.com"))
        assertEquals("x.playit.gg" to 12345, RemoteAccess.parse("https://X.playit.gg:12345/"))
        assertNull(RemoteAccess.parse("bad host"))
        assertNull(RemoteAccess.parse("a..b"))
        assertNull(RemoteAccess.parse("example.com:99999"))
        assertNull(RemoteAccess.parse(""))
    }

    @Test fun vpnAddressesAreOptInAndPrivateOnly() {
        assertFalse("the normal hub never listens on a VPN", hubInterface("tun0", up = true, loopback = false, pointToPoint = true))
        assertTrue(vpnInterface("tun0", up = true, loopback = false))
        assertTrue(vpnInterface("tailscale0", up = true, loopback = false))
        assertFalse(vpnInterface("rmnet_data0", up = true, loopback = false))
        assertFalse(vpnInterface("wlan0", up = true, loopback = false))
        assertTrue(vpnAddress(InetAddress.getByName("100.101.102.103")))   // Tailscale
        assertTrue(vpnAddress(InetAddress.getByName("10.147.17.5")))       // ZeroTier
        assertFalse(vpnAddress(InetAddress.getByName("8.8.8.8")))
        assertFalse(vpnAddress(InetAddress.getByName("100.128.0.1")))      // outside 100.64/10
    }

    @Test fun certificatesCoverTunnelHostNames() {
        val keys = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }
        val root = keys.generateKeyPair()
        val ca = HubTls.certificate(root, root, null, emptySet())
        val leaf = HubTls.certificate(keys.generateKeyPair(), root, ca, setOf("192.168.1.20", "bore.pub"))
        val names = leaf.subjectAlternativeNames.map { (it[0] as Int) to it[1].toString() }.toSet()
        assertTrue(7 to "192.168.1.20" in names)   // iPAddress
        assertTrue(2 to "bore.pub" in names)       // dNSName
    }

    /** A bore server as the protocol describes it: challenge, Hello, Connection ids, Accept, then raw bytes. */
    private class FakeBore(private val secret: String?) : AutoCloseable {
        val control = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        @Volatile var public: ServerSocket? = null
        private val waiting = ConcurrentHashMap<String, Socket>()
        @Volatile var rejected = 0

        init {
            thread(isDaemon = true) {
                while (!control.isClosed) {
                    val conn = runCatching { control.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) { serve(conn) }
                }
            }
        }

        private fun serve(conn: Socket) {
            val input = conn.getInputStream(); val output = conn.getOutputStream()
            if (secret != null) {
                val challenge = UUID.randomUUID()
                BoreTunnel.send(output, JSONObject().put("Challenge", challenge.toString()))
                val reply = BoreTunnel.read(input)
                if (reply.optString("Authenticate") != BoreTunnel.answer(secret, challenge)) { rejected++; conn.close(); return }
            }
            val message = BoreTunnel.read(input)
            when {
                message.has("Hello") -> {
                    val listener = ServerSocket(0, 50, InetAddress.getLoopbackAddress()).also { public = it }
                    BoreTunnel.send(output, JSONObject().put("Hello", listener.localPort))
                    thread(isDaemon = true) {
                        while (!conn.isClosed) { runCatching { output.write("\"Heartbeat\"".toByteArray()); output.write(0); output.flush() }; Thread.sleep(200) }
                    }
                    while (!listener.isClosed) {
                        val visitor = runCatching { listener.accept() }.getOrNull() ?: break
                        val id = UUID.randomUUID().toString()
                        waiting[id] = visitor
                        synchronized(output) { BoreTunnel.send(output, JSONObject().put("Connection", id)) }
                    }
                }
                message.has("Accept") -> {
                    val visitor = waiting.remove(message.getString("Accept")) ?: return conn.close()
                    thread(isDaemon = true) { runCatching { visitor.getInputStream().copyTo(output) }; runCatching { conn.shutdownOutput() } }
                    runCatching { input.copyTo(visitor.getOutputStream()) }; runCatching { visitor.shutdownOutput() }
                }
            }
        }

        override fun close() { control.close(); public?.close() }
    }

    private fun routes(access: HubAccess) = object : HubRoutes {
        override val access = access
        override val library = HubLibrary(temp.newFolder(), access)
        override val broadcast = BroadcastHub(access)
        override fun state(peer: HubPeer) = peer.json()
        override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
        override fun asset(name: String) = "<!doctype html>$name".byteInputStream()
    }

    private fun waitFor(timeoutMs: Long = 5000, check: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!check()) { check(System.currentTimeMillis() < end) { "timed out" }; Thread.sleep(20) }
    }

    @Test fun theBoreTunnelCarriesHttpsEndToEndAndOnlyAcceptedHostsGetThrough() {
        FakeBore(secret = "my server secret").use { bore ->
            var state: RemoteAccess.Tunnel = RemoteAccess.Tunnel.Off
            val aliases = ConcurrentHashMap.newKeySet<String>()
            TestHub(routes(HubAccess())) { aliases }.use { hub ->
                val tunnel = BoreTunnel("127.0.0.1", bore.control.localPort, "my server secret", "127.0.0.1", hub.http.listeningPort) { state = it }
                tunnel.start(CoroutineScope(SupervisorJob() + Dispatchers.IO))
                try {
                    waitFor { state is RemoteAccess.Tunnel.Open }
                    val publicPort = (state as RemoteAccess.Tunnel.Open).port
                    assertEquals(bore.public!!.localPort, publicPort)
                    fun get(host: String): String {
                        val socket = hub.client.socketFactory.createSocket(Socket("127.0.0.1", publicPort), "127.0.0.1", publicPort, true) as SSLSocket
                        socket.soTimeout = 5000
                        socket.use { s ->
                            s.outputStream.write("GET / HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n\r\n".toByteArray())
                            return s.inputStream.bufferedReader().readLine().orEmpty()
                        }
                    }
                    assertTrue("a host the user didn't set up is refused", get("bore.pub:$publicPort").contains("403"))
                    aliases += "bore.pub:$publicPort"
                    assertTrue("the tunnel's own host name is accepted, over TLS end to end", get("bore.pub:$publicPort").contains("200"))
                    assertTrue(get("evil.example:$publicPort").contains("403"))
                } finally { tunnel.stop() }
            }
        }
        // A client without the right secret is refused by the server.
        FakeBore(secret = "right").use { bore ->
            var state: RemoteAccess.Tunnel = RemoteAccess.Tunnel.Off
            val tunnel = BoreTunnel("127.0.0.1", bore.control.localPort, "wrong", "127.0.0.1", 9) { state = it }
            tunnel.start(CoroutineScope(SupervisorJob() + Dispatchers.IO))
            try { waitFor { bore.rejected > 0 && state is RemoteAccess.Tunnel.Failed } } finally { tunnel.stop() }
        }
    }

    @Test fun wrongCodesFromManyAddressesPausePairingForEveryone() {
        val access = HubAccess()
        access.issue("pair")
        repeat(GLOBAL_FAILURES) { i ->
            val error = runCatching { access.consume("pair", "WRONGCDE", "10.0.0.$i") }.exceptionOrNull() as HubError
            assertEquals(403, error.status)
        }
        val paused = runCatching { access.consume("pair", "WRONGCDE", "10.0.1.1") }.exceptionOrNull() as HubError
        assertEquals("a new address is paused too", 429, paused.status)
    }
}
