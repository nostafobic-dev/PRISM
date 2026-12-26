package dev.nostafobic.qefto

import dev.nostafobic.qefto.watch.WatchClient
import dev.nostafobic.qefto.watch.WatchException
import dev.nostafobic.qefto.watch.WatchLink
import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyPair
import java.security.KeyStore
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * 2.1.1 part 2 (N-404): a phone on a hub broadcasts and others watch it there, over real servers: the hub and two
 * broadcasting phones. The certificates the hub signs, the tickets, the password proved without sending it, and what a hub
 * that isn't honest can't do.
 */
class CastNetTest {
    @get:Rule val temp = TemporaryFolder()
    private var now = System.currentTimeMillis()
    private val root = CastServer.newKey()
    private val ca = HubTls.certificate(root, root, null, emptySet())
    private val caSha get() = HubPake.sha256(ca)
    private val access = HubAccess { now }
    private val desk = CastDesk(access, { now }) { { key, address -> listOf(HubTls.certificate(key, root, ca, setOf(address), 2), ca) } }
    private lateinit var hub: HubHttp
    private val servers = mutableListOf<CastServer>()

    /** The JDK's provider, as in [TestHub]. */
    private fun ssl(key: KeyPair, chain: List<X509Certificate>): SSLContext {
        val store = KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("k", key.private, CharArray(0), chain.toTypedArray()) }
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
        return SSLContext.getInstance("TLS", "SunJSSE").apply { init(keys.keyManagers, null, null) }
    }
    private val pages = object : Pages { override val version = "1"; override fun asset(name: String) = "/* $name */".byteInputStream() }

    @Before fun start() {
        val files = HubLibrary(temp.newFolder(), access); val key = CastServer.newKey()
        hub = HubHttp("127.0.0.1", 0, ssl(key, listOf(HubTls.certificate(key, root, ca, setOf("127.0.0.1")), ca)), object : HubRoutes {
            override val access = this@CastNetTest.access
            override val library = files
            override val broadcast = BroadcastHub(this@CastNetTest.access) { now }
            override fun state(peer: HubPeer) = obj("casts" to array(desk.list().map { it.json() })).also { if (desk.has(peer.id)) it.put("castPeers", array(access.peers().map { p -> p.id })) }
            override fun action(peer: HubPeer, data: JSONObject): JSONObject = when (data.getString("op")) {
                "castTicket" -> desk.ticket(peer, data.getString("id")); "castEnd" -> obj("ok" to true).also { desk.end(peer.id) }; else -> throw HubError(404, "Unknown action.") }
            override fun cast(peer: HubPeer, data: JSONObject, address: String) = if (data.getString("op") == "castCert") desk.certify(peer, data, address) else desk.put(peer, data, address)
            override fun castPicture(id: String) = desk.list().firstOrNull { it.id == id }?.picture
            override fun asset(name: String) = pages.asset(name)
        }).also { it.start(3000, true) }
        access.removed = { desk.gone(it) }
    }
    @After fun stop() { servers.forEach { it.close() }; hub.stop(); access.close() }

    /** A phone paired with the hub, as [PhoneSend] keeps it. */
    private inner class Phone(val name: String) {
        val base = "https://127.0.0.1:${hub.listeningPort}"
        val peer: HubPeer
        private val cookie: String
        init {
            WatchTrust.install(); WatchTrust.trust(WatchLink(base, "", caSha), caSha)
            val key = access.pair(name, access.issue("pair").code, "127.0.0.1", app = true)
            peer = access.session(key); cookie = "__Host-qefto=$key"
        }
        fun ask(body: JSONObject): JSONObject = (URL("$base/api/action").openConnection() as HttpsURLConnection).run {
            requestMethod = "POST"; doOutput = true
            // The cookie by hand: every phone of this test shares one process and so one jar.
            WatchTrust.keep(base.removePrefix("https://"), "__Host-qefto", cookie.substringAfter('='))
            setRequestProperty("X-QEFTO", "1"); setRequestProperty("Origin", base); setRequestProperty("Content-Type", "application/json")
            outputStream.use { it.write(body.toString().toByteArray()) }
            val text = (if (responseCode == 200) inputStream else errorStream).bufferedReader().readText()
            if (responseCode != 200) throw WatchException(responseCode, JSONObject(text).optString("error"))
            JSONObject(text)
        }
        fun state(): JSONObject { WatchTrust.keep(base.removePrefix("https://"), "__Host-qefto", cookie.substringAfter('=')); return JSONObject(URL("$base/api/state").readText()) }
        fun casts() = state().getJSONArray("casts").let { a -> (0 until a.length()).map { RoomCast.of(a.getJSONObject(it)) } }

        /** Opens this phone's server and puts its broadcast on the hub's list, as the app does. */
        fun broadcast(title: String, password: String = "", files: Map<String, String> = mapOf("film" to "0123456789")): CastServer {
            val server = CastServer(pages, clock = { now }, tls = ::ssl).also { servers += it }
            val key = CastServer.newKey()
            val (host, chain) = CastServer.certificate(ask(CastServer.certRequest(key)), key, caSha)
            server.open(host, key, chain)
            server.broadcast.start(title, files.map { (id, text) -> val f = temp.newFile(); f.writeText(text); BroadcastItem(id, "$id.mp4", "video/mp4", f.length(), opener = { FileInputStream(f) }) }, 4, password)
            server.ahead = ask(server.told()!!).getLong("now") - now
            return server
        }
        fun way(cast: RoomCast) = runBlocking { CastGuestClient.way(cast, WatchLink(base, "", caSha)) { ask(obj("op" to "castTicket", "id" to it)) } }
        fun join(cast: RoomCast): Pair<WatchClient, JSONObject> { val c = WatchClient(way(cast)); return c to runBlocking { CastGuestClient.join(c) } }
    }
    private fun status(block: () -> Unit): Int = try { block(); 200 } catch (e: WatchException) { e.status } catch (e: HubError) { e.status }
    private fun read(url: String) = URL(url).readText()

    @Test fun `a joined phone broadcasts and another watches it there`() {
        val pixel = Phone("Pixel"); val tablet = Phone("Tablet")
        val server = pixel.broadcast("Movie night")
        val cast = tablet.casts().single()
        assertEquals("Movie night", cast.title); assertEquals("Pixel", cast.byName); assertFalse(cast.locked); assertEquals(server.address, cast.address)
        val (client, state) = tablet.join(cast)
        assertEquals("film", state.getJSONArray("items").getJSONObject(0).getString("id"))
        assertEquals("the bytes come from the phone itself", "0123456789", read(client.file("film")))
        assertEquals("the host sees who it is", listOf("Tablet"), server.broadcast.viewers().map { it.name })
        // Taken out by the host, it doesn't come back in.
        server.broadcast.remove(server.broadcast.viewers().single().id)
        assertEquals(403, status { runBlocking { client.state() } }.let { if (it == 401) 403 else it }); assertEquals(403, status { tablet.join(cast) })
        // The broadcast ends: it's off the list once the phone says so.
        pixel.ask(obj("op" to "castEnd")); assertTrue(tablet.casts().isEmpty())
    }

    /** 2.1.1 (N-409): a phone has a share of the hub's connections, and a fast scroll through a long list keeps far below it. */
    @Test fun `the pictures of a long list come a few at a time, and all of them come`() {
        val pixel = Phone("Pixel"); val tablet = Phone("Tablet"); val server = pixel.broadcast("Movie night")
        val atOnce = java.util.concurrent.atomic.AtomicInteger(); val most = java.util.concurrent.atomic.AtomicInteger()
        server.broadcast.start("Trip", List(40) { i -> BroadcastItem("v$i", "v$i.mp4", "video/mp4", 1, thumbnailer = {
            most.accumulateAndGet(atOnce.incrementAndGet(), ::maxOf); Thread.sleep(20); atOnce.decrementAndGet(); byteArrayOf(i.toByte())
        }) }, 4)
        pixel.ask(server.told()!!)
        val (client, _) = tablet.join(tablet.casts().single())
        val got = runBlocking { List(40) { i -> async(Dispatchers.IO) { client.picture("v$i") } }.awaitAll() }
        assertEquals(List(40) { listOf(it.toByte()) }, got.map { it?.toList() })
        assertTrue("${most.get()} at once", most.get() in 2..WatchClient.PICTURES)
        assertNull("none for a file that isn't there", runBlocking { client.picture("gone") })
    }

    @Test fun `it serves that broadcast and nothing else`() {
        val pixel = Phone("Pixel"); val tablet = Phone("Tablet"); pixel.broadcast("Movie night")
        val link = tablet.way(tablet.casts().single())
        fun code(path: String) = (URL(link.base + path).openConnection() as HttpURLConnection).run { responseCode.also { disconnect() } }
        for (path in listOf("/", "/index.html", "/api/state", "/api/action", "/api/pair", "/api/received/x", "/api/chunk/x")) assertEquals(path, 404, code(path))
        assertEquals(200, code("/b/${link.id}")); assertEquals(200, code("/watch.css"))
    }

    @Test fun `a ticket is for one device, one broadcast, once, for a minute`() {
        val pixel = Phone("Pixel"); val old = Phone("Old phone"); val tablet = Phone("Tablet")
        val one = pixel.broadcast("One"); val two = old.broadcast("Two")
        val casts = tablet.casts().associateBy { it.title }
        val ticket = tablet.ask(obj("op" to "castTicket", "id" to casts.getValue("One").id)).getString("ticket")
        assertEquals("not for another broadcast", 403, status { two.admit(ticket, "127.0.0.1", false) })
        assertEquals("not changed on its way", 403, status { one.admit(ticket.dropLast(3) + "abc", "127.0.0.1", false) })
        assertNotNull(one.admit(ticket, "127.0.0.1", false))
        assertEquals("once", 403, status { one.admit(ticket, "127.0.0.1", false) })
        val late = tablet.ask(obj("op" to "castTicket", "id" to casts.getValue("One").id)).getString("ticket")
        now += CastTicket.LIFE_MS + CastTicket.CLOCKS_MS + 1_000
        assertEquals("over after a minute", 403, status { one.admit(late, "127.0.0.1", false) })
        // The hub's clock is an hour ahead: the phone counts with that.
        one.ahead = 3_600_000
        assertNotNull(one.admit(CastTicket.mint(one.ticketKey, one.broadcast.current!!.id, CastGuest("t", "Tablet", true), now + 3_600_000), "127.0.0.1", false))
    }

    @Test fun `a password is proved, never sent, and good until the broadcast ends`() {
        val pixel = Phone("Pixel"); val tablet = Phone("Tablet")
        val server = pixel.broadcast("Trip videos", "  সমুদ্র beach ")
        val cast = tablet.casts().single(); assertTrue(cast.locked)
        val client = WatchClient(tablet.way(cast))
        assertEquals("the ticket alone opens nothing", CastDoor.LOCKED, status { runBlocking { CastGuestClient.join(client) } })
        assertEquals("nor the files", 401, status { runBlocking { client.state() } })
        val wrong = runCatching { runBlocking { CastGuestClient.prove(client, "Tablet", "beach") } }.exceptionOrNull() as WatchException
        assertEquals(CastDoor.LOCKED, wrong.status); assertEquals("That's not the password. 4 tries left.", wrong.message)
        runBlocking { CastGuestClient.prove(client, "Tablet", "সমুদ্র beach"); CastGuestClient.join(client) }
        assertEquals("0123456789", read(client.file("film")))
        // Opened again later, it isn't asked for again, though the ticket is a new one.
        val (again, state) = tablet.join(cast); assertEquals("Trip videos", state.getString("title")); runBlocking { again.leave() }
        // Another device has to prove it itself: the pass is for the one that did.
        val other = Phone("Laptop phone"); assertEquals(CastDoor.LOCKED, status { other.join(cast) })
        // A new broadcast, a new door.
        server.broadcast.start("Next", listOf(BroadcastItem("a", "a.mp4", "video/mp4", 1, opener = { throw java.io.IOException() })), 4, "beach"); pixel.ask(server.told()!!)
        assertEquals(CastDoor.LOCKED, status { tablet.join(tablet.casts().single()) })
    }

    @Test fun `five wrong ones wait a minute, and a made-up crowd waits too`() {
        val door = CastDoor("beach") { now }
        for (left in listOf("4 tries", "3 tries", "2 tries", "1 try")) assertEquals("That's not the password. $left left.", (runCatching { door.type("tablet", "sea") }.exceptionOrNull() as HubError).message)
        assertEquals(429, status { door.type("tablet", "sea") }); assertEquals("even the right one", 429, status { door.type("tablet", "beach") })
        // A proof that was already going when the fifth one failed: the same answer, not "-1 tries left".
        assertEquals(429, door.failed("tablet", "beach").status)
        assertTrue("others aren't kept out", door.opens(door.type("phone", "beach"), "phone"))
        now += CastDoor.WAIT_MS + 1; val pass = door.type("tablet", " beach ")
        assertTrue(door.opens(pass, "tablet")); assertFalse("not for someone else", door.opens(pass, "phone")); assertFalse(door.opens("", "tablet"))
        // The hub could make up devices without end: everyone's tries count together.
        repeat(CastDoor.EVERYONE) { i -> runCatching { door.type("made-up-$i", "guess") } }
        assertEquals(429, status { door.type("fresh", "beach") }); now += 600_001; assertNotNull(door.type("fresh", "beach"))
    }

    @Test fun `another certificate for the same address is refused, also the hub's own`() {
        val pixel = Phone("Pixel"); val tablet = Phone("Tablet"); val server = pixel.broadcast("Movie night")
        val (client, _) = tablet.join(tablet.casts().single())
        // A hub that isn't honest signs itself one for that address and stands there.
        val port = server.port; server.close(); servers.remove(server)
        val fake = CastServer.newKey(); val chain = listOf(HubTls.certificate(fake.public, root, ca, setOf("127.0.0.1"), 2), ca)
        val inBetween = HubHttp("127.0.0.1", port, ssl(fake, chain), CastServer(pages, clock = { now }, tls = ::ssl)).also { it.start(3000, true) }
        try {
            // Connections still open to the old server don't count.
            val refused = (0 until 3).map { runCatching { runBlocking { client.state() } }.exceptionOrNull() }.last()
            assertTrue("$refused", refused is javax.net.ssl.SSLException)
        } finally { inBetween.stop() }
    }

    @Test fun `someone in between is found out when the password is proved`() {
        // The phone was told the wrong certificate (the hub lied): the steps pass through someone who sees everything but the password.
        val pixel = Phone("Pixel"); val server = pixel.broadcast("Trip videos", "beach"); val b = server.broadcast.current!!
        val peer = HubPeer("t", "Tablet", Long.MAX_VALUE, app = true)
        val theirs = HubPake.binding(arrayOf(HubTls.certificate(CastServer.newKey().public, root, ca, setOf("127.0.0.1"), 2), ca))
        val real = HubPake.binding(arrayOf(HubTls.certificate(CastServer.newKey().public, root, ca, setOf("127.0.0.1"), 2), ca))
        val me = HubPake.exactly(HubPake.PHONE, "beach"); val desk = server.broadcast.door(b.id, peer).pake
        val one = desk.step(JSONObject().put("step", 1).put("name", "Tablet").put("round1", HubPake.round1(me.createRound1PayloadToSend())), "t", real).json
        me.validateRound1PayloadReceived(HubPake.round1(one.getJSONObject("round1")))
        val two = desk.step(JSONObject().put("step", 2).put("id", one.getString("id")).put("round2", HubPake.round2(me.createRound2PayloadToSend())), "t", real).json
        me.validateRound2PayloadReceived(HubPake.round2(two.getJSONObject("round2")))
        val confirm = HubPake.confirmation(me.calculateKeyingMaterial(), HubPake.PHONE, theirs)
        assertEquals("the right password, but not on this phone's certificate", CastDoor.LOCKED,
            status { desk.step(JSONObject().put("step", 3).put("id", one.getString("id")).put("confirm", confirm), "t", real) })
    }

    @Test fun `the hub signs for the address it sees, and only for phones with Qefto`() {
        val pixel = Phone("Pixel"); val key = CastServer.newKey()
        val (host, chain) = CastServer.certificate(desk.certify(pixel.peer, CastServer.certRequest(key), "192.168.1.40"), key, caSha)
        assertEquals("192.168.1.40", host); assertEquals(listOf("192.168.1.40"), chain[0].subjectAlternativeNames.map { it[1] }); assertEquals(-1, chain[0].basicConstraints)
        assertTrue("not for long", chain[0].notAfter.time - System.currentTimeMillis() < 3 * 86_400_000L)
        val told = obj("op" to "cast", "id" to "abcdefgh1234", "title" to "x", "port" to 4000, "ticket" to java.util.Base64.getEncoder().encodeToString(ByteArray(32)))
        assertEquals("moved to another network: a new certificate first", 409, status { desk.put(pixel.peer, told, "10.0.0.9") })
        desk.put(pixel.peer, told, "192.168.1.40"); assertEquals("192.168.1.40:4000", desk.list().single().address)
        assertEquals(403, status { desk.certify(HubPeer("b", "Browser", Long.MAX_VALUE), CastServer.certRequest(key), "192.168.1.41") })
        // Someone else's authority, or another phone's key, isn't taken for the hub's answer.
        assertEquals(403, status { CastServer.certificate(desk.certify(pixel.peer, CastServer.certRequest(key), "192.168.1.40"), key, "00".repeat(32)) })
        assertEquals(403, status { CastServer.certificate(desk.certify(pixel.peer, CastServer.certRequest(key), "192.168.1.40"), CastServer.newKey(), caSha) })
        // The phone goes quiet: off the list; back: on it again. Let go by the hub: gone.
        now += 13_000; assertTrue(desk.list().isEmpty()); access.saw(pixel.peer.id); assertEquals(1, desk.list().size)
        access.revoke(pixel.peer.id); access.saw(pixel.peer.id); assertTrue(desk.list().isEmpty())
    }

    @Test fun `whoever the hub lets go stops watching too`() {
        val pixel = Phone("Pixel"); val tablet = Phone("Tablet"); val server = pixel.broadcast("Movie night")
        val (client, _) = tablet.join(tablet.casts().single())
        val ids = { pixel.state().getJSONArray("castPeers").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }
        server.keep(ids()); runBlocking { client.state() }
        access.revoke(tablet.peer.id); server.keep(ids())
        assertEquals(401, status { runBlocking { client.state() } })
        // The hub's own phone watches as "host" there and under its own name here.
        val ticket = desk.ticket(access.host, server.broadcast.current!!.id).getString("ticket")
        val key = server.admit(ticket, "127.0.0.1", false); server.keep(ids()); assertEquals(HubAccess.HUB_PHONE, server.access.session(key).id)
    }

    @Test fun `a password given, changed and taken away while it's on`() {
        val pixel = Phone("Pixel"); val server = pixel.broadcast("Trip videos"); val hub = server.broadcast
        val early = Phone("Tablet"); val (watching, _) = early.join(early.casts().single())
        hub.lock(" beach "); pixel.ask(server.told()!!)
        assertEquals("beach", hub.current!!.password); assertTrue("everyone's list says so", early.casts().single().locked)
        runBlocking { watching.state() }; assertEquals("who's watching goes on", "0123456789", read(watching.file("film")))
        val late = Phone("Laptop phone"); assertEquals("who comes now is asked", CastDoor.LOCKED, status { late.join(late.casts().single()) })
        val client = WatchClient(late.way(late.casts().single())); runBlocking { CastGuestClient.prove(client, "Laptop phone", "beach"); CastGuestClient.join(client) }
        // Another one: the pass from before opens nothing, and it isn't taken for open any more.
        hub.lock("dunes"); runBlocking { client.state() }; val id = hub.current!!.id; assertTrue(CastGuestClient.open(id))
        assertEquals(CastDoor.LOCKED, status { runBlocking { CastGuestClient.join(client) } }); assertFalse(CastGuestClient.open(id))
        assertEquals("nor does the old word", CastDoor.LOCKED, status { runBlocking { CastGuestClient.prove(client, "Laptop phone", "beach") } })
        runBlocking { CastGuestClient.prove(client, "Laptop phone", "dunes"); CastGuestClient.join(client) }
        // The same again changes nothing: passes stay good.
        hub.lock("dunes "); runBlocking { CastGuestClient.join(client) }
        // Taken away: open to everyone; one who was typing it has nothing to prove (409), and then simply joins.
        hub.lock(""); pixel.ask(server.told()!!); assertFalse(early.casts().single().locked)
        val typing = Phone("Old phone"); val other = WatchClient(typing.way(typing.casts().single()))
        assertEquals(409, status { runBlocking { CastGuestClient.prove(other, "Old phone", "dunes") } }); runBlocking { CastGuestClient.join(other); other.state() }
        hub.stop(); hub.lock("late"); assertNull("nothing on, nothing to lock", hub.current)
    }

    @Test fun `a browser types the password, and a picture shows only without one`() {
        val pixel = Phone("Pixel"); val server = pixel.broadcast("Trip videos", "beach"); val b = server.broadcast.current!!
        val base = "http://" + server.address
        // By hand: Java's own connection hides HttpOnly cookies once a cookie jar is set, as [WatchTrust] does.
        fun post(path: String, body: JSONObject, cookie: String = ""): Triple<Int, String, String> = java.net.Socket("127.0.0.1", server.port).use { s ->
            val bytes = body.toString().toByteArray()
            s.getOutputStream().apply { write(("POST $path HTTP/1.1\r\nHost: ${server.address}\r\nX-QEFTO: 1\r\nOrigin: $base\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\n" +
                (if (cookie.isEmpty()) "" else "Cookie: $cookie\r\n") + "Connection: close\r\n\r\n").toByteArray()); write(bytes); flush() }
            val (head, text) = s.getInputStream().readBytes().toString(Charsets.UTF_8).split("\r\n\r\n", limit = 2)
            Triple(head.substringAfter(' ').substringBefore(' ').toInt(), head.lines().firstOrNull { it.startsWith("Set-Cookie:", ignoreCase = true) }?.substringAfter(':')?.trim()?.substringBefore(';').orEmpty(), text)
        }
        val (ok, session, _) = post("/api/ticket", obj("ticket" to CastTicket.mint(server.ticketKey, b.id, CastGuest("l", "Laptop", false), now)))
        assertEquals(200, ok); assertTrue(session.startsWith("qefto="))
        assertEquals(CastDoor.LOCKED, post("/api/b/${b.id}/join", obj(), session).first); assertEquals(CastDoor.LOCKED, post("/api/b/${b.id}/join", obj("password" to "sea"), session).first)
        val (joined, viewer, text) = post("/api/b/${b.id}/join", obj("password" to "beach"), session)
        assertEquals(200, joined); assertTrue(viewer.startsWith("qefto-b="))
        assertEquals("a reload brings its pass", 200, post("/api/b/${b.id}/join", obj("pass" to JSONObject(text).getString("pass")), session).first)
        server.broadcast.lock(""); assertEquals("typed just as it was taken away", 200, post("/api/b/${b.id}/join", obj("password" to "beach"), session).first); server.broadcast.lock("beach")
        val picture = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
        assertNull("nothing of a locked one shows", server.told(picture)!!.opt("picture"))
        pixel.ask(server.told()!!); assertNull(desk.list().single().picture)
        server.broadcast.start("Open", listOf(BroadcastItem("a", "a.mp4", "video/mp4", 1, opener = { throw java.io.IOException() })), 4); pixel.ask(server.told(picture)!!)
        assertEquals(5, desk.list().single().picture!!.size); pixel.ask(server.told()!!); assertEquals("kept without being sent again", 5, desk.list().single().picture!!.size)
        assertNotEquals("", desk.list().single().leaf)
    }
}
