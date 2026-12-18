package dev.nostafobic.qefto

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

/**
 * beta82 (owner: typing the hub's address without http:// made Brave try https:// and warn "Your connection is not
 * private"; chose a fixed hello and to keep encrypted browsers as a switch, N-189): QEFTO apps say [HubHello] before TLS;
 * a browser's TLS attempt is turned away so the browser falls back to http://, unless browsers may use https://.
 */
class Beta82Test {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()

    private fun routes() = object : HubRoutes {
        override val access = this@Beta82Test.access
        override val library = HubLibrary(temp.newFolder(), access)
        override val broadcast = BroadcastHub(access)
        override fun state(peer: HubPeer) = peer.json()
        override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
        override fun asset(name: String) = "<!doctype html>$name".byteInputStream()
    }

    /** What a browser's https:// attempt gets: a TLS handshake with no hello first. */
    private fun browserTls(hub: TestHub): Result<String> = runCatching {
        val port = hub.http.listeningPort
        (hub.client.socketFactory.createSocket(Socket("127.0.0.1", port), "127.0.0.1", port, true) as SSLSocket).use { s ->
            s.soTimeout = 5000
            s.outputStream.write("GET / HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nConnection: close\r\n\r\n".toByteArray())
            s.outputStream.flush()
            s.inputStream.bufferedReader().readLine().orEmpty()
        }
    }

    @Test fun aBrowsersHttpsIsTurnedAwaySoItFallsBackToHttp() {
        TestHub(routes(), plainHttp = true, browserTls = { false }).use { hub ->
            val port = hub.http.listeningPort
            // Brave and Chrome try https:// first for an address typed without http://: no certificate is shown, the
            // handshake fails, and they load http://.
            assertTrue("refused: ${browserTls(hub)}", browserTls(hub).isFailure)
            // What the browser receives is a TLS alert (fatal, handshake_failure), not a certificate.
            Socket("127.0.0.1", port).use { raw ->
                raw.soTimeout = 5000
                // A minimal TLS ClientHello record header is enough for the hub to tell it's TLS without the hello.
                raw.getOutputStream().write(byteArrayOf(0x16, 0x03, 0x01, 0x00, 0x05, 0x01, 0x00, 0x00, 0x01, 0x00))
                raw.getOutputStream().flush()
                val reply = raw.getInputStream().readNBytes(HubHello.REFUSAL.size)
                assertArrayEquals(HubHello.REFUSAL, reply)
            }
            // The same address over http:// works with no warning.
            val plain = (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection).apply { connectTimeout = 4000; readTimeout = 4000 }
            assertEquals(200, plain.responseCode)
            plain.disconnect()
            // A QEFTO app still gets TLS (with the hub's pinned certificate) and can pair.
            assertTrue(hub.pair(access, "QEFTO phone").isNotBlank())
            assertEquals(200, hub.status("/", null))
        }
    }

    @Test fun withHttpsForBrowsersOnTheyGetTlsAsBefore() {
        TestHub(routes(), plainHttp = true, browserTls = { true }).use { hub ->
            assertTrue(browserTls(hub).getOrThrow().contains("200"))
            assertEquals(200, hub.status("/", null))
        }
    }

    @Test fun aWrongHelloIsClosed() {
        TestHub(routes(), plainHttp = true, browserTls = { false }).use { hub ->
            Socket("127.0.0.1", hub.http.listeningPort).use { raw ->
                raw.soTimeout = 5000
                raw.getOutputStream().write("~PRISX/1\n".toByteArray())
                raw.getOutputStream().flush()
                assertEquals(-1, runCatching { raw.getInputStream().read() }.getOrDefault(-1))
            }
        }
    }

    @Test fun onlyHubsHearTheHello() {
        // A server that records the first bytes of each connection.
        ServerSocket(0).use { server ->
            val firsts = java.util.concurrent.LinkedBlockingQueue<Int>()
            val accept = thread {
                repeat(2) { runCatching { server.accept().use { c -> c.soTimeout = 3000; firsts.put(c.getInputStream().read()) } } }
            }
            val port = server.localPort
            val factory = HubHello.factory(javax.net.ssl.SSLContext.getDefault().socketFactory) { it == "127.0.0.1:$port" }
            // A hub: the hello goes first. Any other address ("localhost" here stands for a website): plain TLS.
            for (host in listOf("127.0.0.1", "localhost")) {
                runCatching {
                    (factory.createSocket(Socket("127.0.0.1", port), host, port, true) as SSLSocket).use { it.soTimeout = 1000; it.startHandshake() }
                }
            }
            accept.join(5000)
            assertEquals(HubHello.FIRST, firsts.poll())
            assertEquals(0x16, firsts.poll())
        }
    }

    @Test fun theHelloCantBeMistakenForHttpOrTls() {
        val first = HubHello.BYTES[0].toInt()
        assertEquals(HubHello.FIRST, first)
        assertTrue("not a TLS record", first != 0x16)
        assertTrue("not an HTTP method", first.toChar() !in 'A'..'Z')
        assertTrue(HubHello.readRest(HubHello.BYTES.copyOfRange(1, HubHello.BYTES.size).inputStream()))
        assertTrue(!HubHello.readRest("QEFTO/2\n".toByteArray().inputStream()))
        assertTrue(!HubHello.readRest(ByteArray(0).inputStream()))
    }

    @Test fun theLoopbackListenerSaysWhereToGoWhenBrowsersCantUseHttps() {
        TestHub(routes(), plainHttp = false, browserTls = { false }).use { hub ->
            val port = hub.http.listeningPort
            val plain = (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false; connectTimeout = 4000; readTimeout = 4000
            }
            // Not a redirect to an https:// that would be turned away.
            assertEquals(403, plain.responseCode)
            plain.disconnect()
        }
    }
}
