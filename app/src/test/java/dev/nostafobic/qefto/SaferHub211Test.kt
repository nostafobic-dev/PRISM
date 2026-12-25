package dev.nostafobic.qefto

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetSocketAddress
import java.net.Socket

/** 2.1.1, a safer hub (N-409): one device can't take every connection the hub has. Over a real server. */
class SaferHub211Test {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private lateinit var hub: TestHub
    private val open = mutableListOf<Socket>()

    @Before fun start() { hub = TestHub(transferRoutes(access, HubLibrary(temp.newFolder(), access)) { System.currentTimeMillis() }, plainHttp = true) }
    @After fun stop() { open.forEach { runCatching { it.close() } }; hub.close(); access.close() }

    /** A connection from the device at [from], held open; what the hub answers to a question on it. */
    private fun connect(from: String) = Socket().apply {
        bind(InetSocketAddress(from, 0)); connect(InetSocketAddress("127.0.0.1", hub.http.listeningPort), 3_000); soTimeout = 3_000; open += this
    }
    private fun Socket.ask(): Int {
        runCatching { getOutputStream().apply { write("GET /api/state HTTP/1.1\r\nHost: 127.0.0.1:${hub.http.listeningPort}\r\n\r\n".toByteArray()); flush() } }
        val line = StringBuilder(); val input = getInputStream()
        while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; line.append(c.toChar()) }
        return line.split(' ')[1].toInt()
    }
    /** The hub's answer to a new connection from [from]; it isn't paired, so one that gets through is told to pair (401). */
    private fun fresh(from: String) = connect(from).ask()
    /** Holds [n] connections from [from], each one there for sure: its question was answered. */
    private fun hold(from: String, n: Int) = List(n) { connect(from).also { s -> assertEquals("connection ${it + 1} from $from", 401, s.ask()) } }

    @Test fun `one device has its share, and the others still get in`() {
        hold("127.0.0.2", HubHttp.MOST_EACH)
        assertEquals("one more from the same device is turned away", 503, fresh("127.0.0.2"))
        assertEquals("another device isn't", 401, fresh("127.0.0.3"))
    }

    @Test fun `a connection that ends makes room for the next`() {
        val held = hold("127.0.0.2", HubHttp.MOST_EACH)
        assertEquals(503, fresh("127.0.0.2"))
        held.first().close()
        val end = System.currentTimeMillis() + 5_000; var answer = 503
        while (answer == 503 && System.currentTimeMillis() < end) { Thread.sleep(20); answer = fresh("127.0.0.2") }
        assertEquals(401, answer)
    }

    @Test fun `the hub's own limit holds for everyone together`() {
        var left = HubHttp.MAX_CONNECTIONS; var device = 2
        while (left > 0) { val n = minOf(left, HubHttp.MOST_EACH); hold("127.0.0.${device++}", n); left -= n }
        assertEquals(503, fresh("127.0.0.${device}"))
        assertTrue("one device can't fill it", device > 3)
    }
}
