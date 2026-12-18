package dev.nostafobic.qefto

import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.InputStream
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/**
 * 2.0.1 part 4 (N-320): phones pair by proving the hub's code (EC J-PAKE bound to the hub's certificate), and the hub's
 * name (`qefto.local`, answered by multicast DNS). On the plain JVM, like the other hub tests: under Robolectric the
 * hub's server takes its Android path. The port move is [Part4PortTest].
 */
class Part4Test {
    @get:Rule val temp = TemporaryFolder()
    private var time = 5_000_000L
    private val access = HubAccess { time }

    @After fun forget() { PhoneSend.disconnect(); Sharing.reset() }

    private fun hub() = TestHub(transferRoutes(access, HubLibrary(temp.newFolder(), access) { time }) { time })
    private suspend fun settled() = withTimeout(15_000) {
        PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed }
    }

    @Test fun aPhonePairsByProvingTheCode() = runBlocking {
        hub().use { server ->
            WatchTrust.install()
            val code = access.issue("pair").code
            // Typed by hand: no QR code, no fingerprint to compare.
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin.removePrefix("https://"))!!, code)
            val state = settled()
            assertTrue("$state", state is PhoneSend.State.Connected)
            val peer = access.peers().single { it.id != "host" }
            assertEquals("Pixel", peer.name)
            assertTrue("a phone that paired this way is a QEFTO phone", peer.app)
            assertEquals(CodeStatus.Used, access.status("pair", code))
            // The session key came sealed and now opens the hub, through the authority it pinned.
            val link = (state as PhoneSend.State.Connected).link
            assertEquals(WatchTrust.fingerprint(link.watch), link.ca)
            assertEquals("Pixel", PhoneSend.call(link, "GET", "/api/state").getJSONObject("self").getString("name"))
        }
    }

    @Test fun aWrongCodeEndsTheCodeSoTheHubShowsANewOne() = runBlocking {
        hub().use { server ->
            WatchTrust.install()
            val code = access.issue("pair").code
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin)!!, if (code == "ABCD2345") "WXYZ6789" else "ABCD2345")
            val state = settled()
            assertEquals(PhoneSend.WRONG_CODE, (state as PhoneSend.State.Failed).message)
            // Owner: one try per code. The pairing window sees it ended and shows a new one.
            assertEquals(CodeStatus.Refused, access.status("pair", code))
            assertEquals(CodeFailure.Wrong, access.lastFailure("pair"))
            assertTrue(access.peers().none { it.id != "host" })
            // The right code, too late: it's gone.
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin)!!, code)
            assertTrue(settled() is PhoneSend.State.Failed)
            assertTrue(access.peers().none { it.id != "host" })
        }
    }

    @Test fun aQrCodeForAnotherPhoneIsRefused() = runBlocking {
        hub().use { server ->
            WatchTrust.install()
            val code = access.issue("pair").code
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin)!!.copy(ca = "ab".repeat(32)), code)
            val state = settled() as PhoneSend.State.Failed
            assertTrue(state.message, "isn't the one in this QR code" in state.message)
            assertTrue(access.peers().none { it.id != "host" })
        }
    }

    /**
     * Someone in the middle passes every message on, but serves its own certificate: the two sides confirm different
     * chains, so neither accepts the other and no session is made. With the same chain, the same exchange succeeds.
     */
    @Test fun someoneInTheMiddleCantFinish() {
        val hubSees = ByteArray(64) { 1 }
        val phoneSees = ByteArray(64) { 2 }
        fun exchange(typed: String, phoneBinding: ByteArray): Pair<Boolean, String?> {
            val phone = HubPake.participant(HubPake.PHONE, typed)
            val one = access.pake.step(JSONObject().put("step", 1).put("name", "Pixel").put("round1", HubPake.round1(phone.createRound1PayloadToSend())),
                "10.0.0.2", hubSees).json
            phone.validateRound1PayloadReceived(HubPake.round1(one.getJSONObject("round1")))
            val two = access.pake.step(JSONObject().put("step", 2).put("id", one.getString("id"))
                .put("round2", HubPake.round2(phone.createRound2PayloadToSend())), "10.0.0.2", hubSees).json
            phone.validateRound2PayloadReceived(HubPake.round2(two.getJSONObject("round2")))
            // The hub proves nothing before the phone has: a guess learns nothing until it's counted.
            assertFalse(two.has("confirm"))
            val keying = phone.calculateKeyingMaterial()
            val three = runCatching {
                access.pake.step(JSONObject().put("step", 3).put("id", one.getString("id"))
                    .put("confirm", HubPake.confirmation(keying, HubPake.PHONE, phoneBinding)), "10.0.0.2", hubSees)
            }
            val trusted = three.getOrNull()?.let { HubPake.confirms(keying, HubPake.HUB, phoneBinding, it.json.getString("confirm")) } ?: false
            val session = three.getOrNull()?.let { HubPake.open(keying, phoneBinding, it.json.getJSONObject("session")).also { key ->
                assertEquals(it.session, key)
            } }
            return trusted to session
        }
        val code = access.issue("pair").code
        val (trusted, session) = exchange(code, phoneSees)
        assertFalse("the phone must not trust a hub that confirmed another chain", trusted)
        assertNull("the hub must not hand a session to a confirmation of another chain", session)
        assertEquals(CodeStatus.Refused, access.status("pair", code))

        val fresh = access.issue("pair").code
        val (ok, key) = exchange(fresh.lowercase(), hubSees)
        assertTrue(ok)
        assertNotNull(key)
        assertEquals("Pixel", access.session(key!!).name)
    }

    @Test fun eachCodeGetsOneTryAndRunsDontPileUp() {
        val code = access.issue("pair").code
        access.failedPairing("10.0.0.2", code)
        try { access.pairingSecret("10.0.0.3"); fail("an ended code can't be proved") } catch (e: HubError) { assertEquals(403, e.status) }
        // Six wrong tries a minute from one address, as for a typed code.
        repeat(5) { access.issue("pair"); access.failedPairing("10.0.0.2", access.peek("pair")!!.code) }
        access.issue("pair")
        try { access.pairingSecret("10.0.0.2"); fail() } catch (e: HubError) { assertEquals(429, e.status) }
        // Runs from many phones at once stop at the limit.
        val round1 = HubPake.round1(HubPake.participant(HubPake.PHONE, "ABCD2345").createRound1PayloadToSend())
        repeat(HubPake.MAX_RUNS) { i -> access.pake.step(JSONObject().put("step", 1).put("name", "P$i").put("round1", round1), "10.1.0.$i", ByteArray(64)) }
        try {
            access.pake.step(JSONObject().put("step", 1).put("name", "late").put("round1", round1), "10.1.1.1", ByteArray(64)); fail()
        } catch (e: HubError) { assertEquals(429, e.status) }
        // A run is forgotten after a minute.
        time += HubPake.RUN_MS + 1
        access.pake.step(JSONObject().put("step", 1).put("name", "later").put("round1", round1), "10.1.1.1", ByteArray(64))
    }

    @Test fun anOldPhoneIsToldToUpdate() {
        hub().use { server ->
            val response = server.post("/api/pair", obj("name" to "Old phone", "code" to access.issue("pair").code, "app" to true))
            assertEquals(409, response.responseCode)
            val message = JSONObject(response.errorStream.bufferedReader().readText()).getString("error")
            assertTrue(message, message.startsWith("Install QEFTO on this phone"))
            assertTrue(access.oldPhoneAt > 0)
            // Browsers still pair with the code itself. (Its HttpOnly cookie isn't read here: once another test installed
            // QEFTO's cookie handler, the JDK hides it.)
            assertEquals(200, server.post("/api/pair", obj("name" to "Laptop", "code" to access.issue("pair").code)).responseCode)
            assertTrue(access.peers().any { it.name == "Laptop" && !it.app })
        }
    }

    /** A hub on PRISM 2.0.0 or older has no /api/pake and asks this phone to pair first (401). */
    @Test fun anOldHubIsNamed() = runBlocking {
        val (server, done) = oldHub()
        server.use {
            WatchTrust.install()
            PhoneSend.connect("Pixel", PhoneLink.parse("127.0.0.1:${server.localPort}")!!, "ABCD2345")
            assertEquals(PhoneSend.OLD_HUB, (settled() as PhoneSend.State.Failed).message)
            done.join(5000)
        }
    }

    @Test fun theHubsNameIsServedLikeItsAddress() {
        lateinit var server: TestHub
        server = TestHub(transferRoutes(access, HubLibrary(temp.newFolder(), access) { time }) { time }, plainHttp = true,
            localNames = { setOf("${HubName.NAME}:${server.http.listeningPort}") })
        server.use {
            val port = server.http.listeningPort
            fun status(host: String) = Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write("GET /api/state HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n\r\n".toByteArray())
                s.getInputStream().bufferedReader().readLine().split(' ')[1].toInt()
            }
            // Paired or not is the next question (401): the name itself is accepted, on plain HTTP too.
            assertEquals(401, status("${HubName.NAME}:$port"))
            assertEquals(401, status("QEFTO.local:$port"))
            assertEquals(403, status("evil.example:$port"))
            assertEquals(403, status("${HubName.NAME}:${port + 1}"))
        }
    }

    @Test fun theNameIsAnsweredWithTheAddressOnTheAskersNetwork() {
        val wifi = HubLan(InetAddress.getByName("192.168.1.20") as Inet4Address, 24, null)
        val hotspot = HubLan(InetAddress.getByName("10.43.0.1") as Inet4Address, 24, null)
        val lans = listOf(wifi, hotspot)
        fun ask(type: Int, unicast: Boolean = false, name: String = HubName.NAME) =
            Mdns.parse(Mdns.query(77, name, type, unicast), Mdns.query(77, name, type, unicast).size)!!
        fun addresses(r: MdnsReply) = Mdns.parse(r.bytes, r.bytes.size)!!.let { m ->
            m.answers.filter { it.type == Mdns.A }.map { InetAddress.getByAddress(it.data).hostAddress } }
        val laptop = InetAddress.getByName("192.168.1.50")

        // An ordinary question: the answer is multicast on that network, with only the address there.
        val plain = NameResponder.replies(ask(Mdns.A), laptop, Mdns.PORT, HubName.NAME, lans).single()
        assertNull(plain.to)
        assertEquals(listOf("192.168.1.20"), addresses(plain))
        val nsec = Mdns.parse(plain.bytes, plain.bytes.size)!!.additional.single()
        assertEquals(Mdns.NSEC, nsec.type)
        assertEquals(Mdns.TTL, Mdns.parse(plain.bytes, plain.bytes.size)!!.answers.single().ttl)

        // A one-shot question from another port: straight back, its id and question repeated, ten seconds at most.
        val oneShot = NameResponder.replies(ask(Mdns.A, unicast = true), laptop, 40000, HubName.NAME, lans).single()
        assertEquals(InetSocketAddress(laptop, 40000), oneShot.to)
        val read = Mdns.parse(oneShot.bytes, oneShot.bytes.size)!!
        assertEquals(77, read.id)
        assertTrue(read.response)
        assertEquals(HubName.NAME, read.questions.single().name)
        assertEquals(Mdns.LEGACY_TTL, read.answers.single().ttl)

        // Asked for a direct answer: sent to the asker.
        assertEquals(InetSocketAddress(laptop, Mdns.PORT), NameResponder.replies(ask(Mdns.A, unicast = true), laptop, Mdns.PORT, HubName.NAME, lans).single().to)
        // IPv6 only: no IPv6 here, said with NSEC; the address comes along as extra.
        val six = Mdns.parse(NameResponder.replies(ask(Mdns.AAAA), laptop, Mdns.PORT, HubName.NAME, lans).single().bytes, 512)
        assertTrue(six!!.answers.isEmpty())
        assertEquals(setOf(Mdns.A, Mdns.NSEC), six.additional.map { it.type }.toSet())
        // A device on the hotspot gets the hotspot's address; one on a network the hub isn't on gets both.
        assertEquals(listOf("10.43.0.1"), addresses(NameResponder.replies(ask(Mdns.A), InetAddress.getByName("10.43.0.7"), Mdns.PORT, HubName.NAME, lans).single()))
        assertEquals(listOf("192.168.1.20", "10.43.0.1"), addresses(NameResponder.replies(ask(Mdns.A), InetAddress.getByName("172.16.0.9"), Mdns.PORT, HubName.NAME, lans).single()))
        // Any letter case; other names, answers and a hub with no network are left alone.
        assertEquals(1, NameResponder.replies(ask(Mdns.A, name = "QEFTO.LOCAL"), laptop, Mdns.PORT, HubName.NAME, lans).size)
        assertTrue(NameResponder.replies(ask(Mdns.A, name = "printer.local"), laptop, Mdns.PORT, HubName.NAME, lans).isEmpty())
        val answer = Mdns.parse(plain.bytes, plain.bytes.size)!!
        assertTrue(NameResponder.replies(answer, laptop, Mdns.PORT, HubName.NAME, lans).isEmpty())
        assertTrue(NameResponder.replies(ask(Mdns.A), laptop, Mdns.PORT, HubName.NAME, emptyList()).isEmpty())
    }

    @Test fun compressedNamesAreReadAndLoopsAreNot() {
        // A response whose answer names the question by a pointer (0xC00C), as most responders write it.
        val question = Mdns.query(1, HubName.NAME, Mdns.A, unicast = false)
        val header = byteArrayOf(0, 1, 0x84.toByte(), 0, 0, 1, 0, 1, 0, 0, 0, 0)
        val record = byteArrayOf(0xC0.toByte(), 0x0C, 0, 1, 0, 1, 0, 0, 0, 120, 0, 4, 192.toByte(), 168.toByte(), 1, 20)
        val bytes = header + question.copyOfRange(12, question.size) + record
        val message = Mdns.parse(bytes, bytes.size)!!
        assertEquals(HubName.NAME, message.answers.single().name)
        assertEquals("192.168.1.20", InetAddress.getByAddress(message.answers.single().data).hostAddress)
        // A pointer to itself is refused, not followed forever; a cut-off packet too.
        val loop = byteArrayOf(0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0xC0.toByte(), 0x0C, 0, 1, 0, 1)
        assertNull(Mdns.parse(loop, loop.size))
        assertNull(Mdns.parse(bytes, bytes.size - 3))
    }

    /** A joining phone asks for the name itself and gets the hub's address straight back (the real sockets). */
    @Test fun aJoiningPhoneFindsTheHubByName() {
        val port = DatagramSocket(0).use { it.localPort }
        val lan = HubLan(InetAddress.getByName("192.168.1.20") as Inet4Address, 24, null)
        NameResponder(null, port) { listOf(lan) }.use { responder ->
            responder.start()
            val deadline = System.currentTimeMillis() + 10_000
            while (responder.name == null && System.currentTimeMillis() < deadline) Thread.sleep(50)
            assertEquals(HubName.NAME, responder.name)
            assertEquals("192.168.1.20", HubName.ask(HubName.NAME, 8000, port, InetAddress.getByName("127.0.0.1")))
            assertNull(HubName.ask("qefto-9.local", 600, port, InetAddress.getByName("127.0.0.1")))
        }
    }

    @Test fun namesAndAddresses() = runBlocking {
        assertEquals("qefto.local", HubName.candidates.first())
        assertTrue("qefto-2.local" in HubName.candidates)
        assertTrue(HubName.isLocal("qefto.local"))
        assertTrue(HubName.isLocal("Qefto-2.LOCAL"))
        assertFalse(HubName.isLocal("192.168.1.5"))
        assertFalse(HubName.isLocal("example.com"))
        val typed = PhoneLink.parse("192.168.1.5")!!
        assertEquals(typed, HubName.reach(typed))
        // No port typed: the new default.
        assertEquals("https://${HubName.NAME}:31125", PhoneLink.parse(HubName.NAME)!!.base)
        // The hub's certificate names them, for browsers on https://.
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        val root = keys.generateKeyPair()
        val ca = HubTls.certificate(root, root, null, emptySet())
        val leaf = HubTls.certificate(keys.generateKeyPair(), root, ca, setOf("192.168.1.5") + HubName.candidates)
        assertTrue(leaf.subjectAlternativeNames.any { it[1] == "qefto.local" })
        assertTrue(leaf.subjectAlternativeNames.any { it[1] == "192.168.1.5" })
    }

    /** A TLS server that answers every request as PRISM 2.0.0's hub answers /api/pake: 401, pair first. */
    private fun oldHub(): Pair<ServerSocket, Thread> {
        fun keys() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val root = keys(); val leafKey = keys()
        val ca = HubTls.certificate(root, root, null, emptySet())
        val leaf = HubTls.certificate(leafKey, root, ca, setOf("127.0.0.1"))
        val store = KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("s", leafKey.private, CharArray(0), arrayOf(leaf, ca)) }
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
        val ssl = SSLContext.getInstance("TLS", "SunJSSE").apply { init(managers.keyManagers, null, null) }
        val server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val thread = Thread {
            runCatching {
                server.accept().use { raw ->
                    DataInputStream(raw.getInputStream()).readFully(ByteArray(HubHello.BYTES.size))
                    // The JDK's server-mode layering (not in Android's API, so by name, as HubHttp does on the desktop JVM).
                    val tls = javax.net.ssl.SSLSocketFactory::class.java.getMethod("createSocket", Socket::class.java, InputStream::class.java,
                        Boolean::class.javaPrimitiveType).invoke(ssl.socketFactory, raw, null, true) as SSLSocket
                    val head = readHead(tls.inputStream)
                    val length = Regex("(?i)content-length: *(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                    DataInputStream(tls.inputStream).readFully(ByteArray(length))
                    val body = """{"error":"Pair this device to continue."}"""
                    tls.outputStream.write(("HTTP/1.1 401 Unauthorized\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\n" +
                        "Connection: close\r\n\r\n$body").toByteArray())
                    tls.outputStream.flush()
                    tls.close()
                }
            }
        }.apply { isDaemon = true; start() }
        return server to thread
    }

    private fun readHead(input: InputStream): String {
        val out = StringBuilder()
        while (!out.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) break; out.append(b.toChar()) }
        return out.toString()
    }
}

/** 2.0.1 part 4 (owner, item 18): the hub's default port is 31125; a phone on the old default moves once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Part4PortTest {
    @Test fun theDefaultPortMovesOnce() {
        assertEquals(31125, Preferences.HUB_PORT)
        val context = RuntimeEnvironment.getApplication()
        fun prefs(name: String) = context.getSharedPreferences(name, 0)
        // On the old default: moves, and stays moved.
        prefs("a").edit().putInt("hubPort", 7743).commit()
        assertEquals(31125, movedHubPort(prefs("a")))
        assertEquals(31125, prefs("a").getInt("hubPort", 0))
        // Chosen again later on purpose: kept.
        prefs("a").edit().putInt("hubPort", 7743).commit()
        assertEquals(7743, movedHubPort(prefs("a")))
        // A port the user chose: kept. A fresh install: the new default.
        prefs("b").edit().putInt("hubPort", 8080).commit()
        assertEquals(8080, movedHubPort(prefs("b")))
        assertEquals(31125, movedHubPort(prefs("c")))
    }
}
