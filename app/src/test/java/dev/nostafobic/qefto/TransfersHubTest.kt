package dev.nostafobic.qefto

import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

private suspend fun <T> until(flow: StateFlow<T>, check: (T) -> Boolean): T = withTimeout(30_000) { flow.first(check) }

/** Titles without Android's list of file kinds: these tests run on plain Java, for the hub's own TLS. */
private val PLAIN = object : CardTitles() { override fun of(card: String, names: List<String>, folder: String) = "${names.size}" }

/** 2.1.1 part 3 (N-407) over a real server: a send's files go, are answered and are taken back together. The cards: [TransfersTest]. */
class TransfersHubTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 3_000_000L
    private val access = HubAccess { time }

    @After fun forget() { PhoneSend.disconnect(); Sharing.hosting(null); Sharing.reset(); Transfers.reset() }

    // ---- The hub -------------------------------------------------------------------------------------------------------

    private fun phone(name: String) = access.pair(name, access.issue("pair").code, "192.168.1.${name.length + 10}").let { access.peers().first { p -> p.name == name } }

    @Test fun aThousandFilesInOneSend() {
        val library = HubLibrary(temp.newFolder(), access, spaceOf = { Long.MAX_VALUE }) { time }
        val from = phone("Laptop")
        val sent = library.offerAll(from, "host", List(1000) { FileAsk("IMG_$it.jpg", "image/jpeg", 10, at = it) }, SendTag("s", 0, 1000, 10_000, ""))
        assertEquals("the 160th said to restart the hub", 1000, sent.count { it.isSuccess })
        assertEquals((0 until 1000).toList(), library.offered("host").map { it.send.at }.sorted())
        assertEquals(setOf("s"), library.offered("host").map { it.send.id }.toSet())
        assertTrue("more than that waits its turn", library.offerAll(from, "host", listOf(FileAsk("one more.jpg", "", 10)), SendTag("t")).single().isFailure)
        // Said no to: they're over, and there's room again.
        library.offered("host").forEach { library.decline(it.id, "host") }
        assertTrue(library.offerAll(from, "host", listOf(FileAsk("one more.jpg", "", 10)), SendTag("t")).single().isSuccess)
    }

    @Test fun anOlderQeftosFilesAreOneCardToo() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val from = phone("Old phone")
        val a = library.offer(from, "host", "a.jpg", "", 10, "", null)
        time += 500; val b = library.offer(from, "host", "b.jpg", "", 10, "", null)
        assertEquals("offered one by one, together", a.send.id, b.send.id)
        assertEquals(listOf(0, 1), listOf(a.send.at, b.send.at))
        listOf(a, b).forEach { library.decline(it.id, "host") }
        time += 120_000
        assertNotEquals("a later one is another send", a.send.id, library.offer(from, "host", "c.jpg", "", 10, "", null).send.id)
    }

    private fun TestHub.act(cookie: String, body: JSONObject): Pair<Int, JSONObject> = post("/api/action", body, cookie).run {
        val code = responseCode
        code to JSONObject((if (code < 400) inputStream else errorStream).readBytes().decodeToString()).also { disconnect() }
    }
    private fun TestHub.offers(cookie: String) = JSONObject(open("/api/state", cookie).inputStream.readBytes().decodeToString()).getJSONArray("offers").let { a -> List(a.length()) { a.getJSONObject(it) } }

    @Test fun aBrowserOffersManyFilesAtOnceAndAnswersSomeOfThem() = runBlocking<Unit> {
        // The app's own cookies (Watch's), put in by the tests that join a hub, would go along with a browser's.
        val cookies = java.net.CookieHandler.getDefault(); java.net.CookieHandler.setDefault(null)
        try { browsers() } finally { java.net.CookieHandler.setDefault(cookies) }
    }

    private fun browsers() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(sendRoutes(access, library) { time }).use { server ->
            val laptop = server.pair(access, "Laptop"); val tablet = server.pair(access, "Tablet")
            val to = access.peers().first { it.name == "Tablet" }.id
            val send = obj("id" to "abc", "files" to 3, "bytes" to 30, "title" to "")
            val (code, answer) = server.act(laptop, obj("op" to "offers", "to" to to, "send" to send,
                "files" to array(List(3) { obj("name" to "$it.jpg", "size" to 10, "mime" to "image/jpeg", "sha256" to "", "at" to it) } + obj("name" to "bad", "size" to -5, "at" to 3))))
            assertEquals("$answer", 200, code)
            val made = answer.getJSONArray("offers").let { a -> List(a.length()) { a.getJSONObject(it) } }
            assertEquals(3, made.count { it.has("id") })
            assertTrue("one that can't go says why, and the others go", made[3].getString("error").isNotBlank())
            val asked = server.offers(tablet).sortedBy { it.getJSONObject("send").getInt("at") }
            assertEquals(listOf("abc"), asked.map { it.getJSONObject("send").getString("id") }.distinct())
            // Two ticked, one not.
            assertEquals(200, server.act(tablet, obj("op" to "accept", "ids" to JSONArray(asked.take(2).map { it.getString("id") }))).first)
            assertEquals(200, server.act(tablet, obj("op" to "decline", "ids" to JSONArray(listOf(asked[2].getString("id"))))).first)
            val seen = server.offers(laptop).sortedBy { it.getJSONObject("send").getInt("at") }
            assertEquals(listOf("accepted", "accepted", "declined"), seen.map { it.getString("status") })
            assertEquals("to", seen[2].getString("ended"))
            // Left out by the sender: not a stop.
            assertEquals(200, server.act(laptop, obj("op" to "decline", "ids" to JSONArray(listOf(asked[1].getString("id"))), "out" to true)).first)
            assertEquals("out", server.offers(tablet).first { it.getString("id") == asked[1].getString("id") }.getString("ended"))
            // Nobody else's to answer.
            val other = server.pair(access, "Other")
            assertEquals(403, server.act(other, obj("op" to "decline", "ids" to JSONArray(listOf(asked[0].getString("id"))))).first)
            assertEquals("too many at once", 400, server.act(laptop, obj("op" to "offers", "to" to to, "send" to send,
                "files" to array(List(HubLibrary.MOST_WAITING + 1) { obj("name" to "$it", "size" to 1) }))).first)
        }
    }

    // ---- This phone, on a hub ------------------------------------------------------------------------------------------

    private suspend fun join(server: TestHub) {
        WatchTrust.install()
        val link = PhoneLink.parse(PhoneLink.of(server.origin, WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch), access.issue("pair").code))!!
        PhoneSend.connect("Pixel", link, link.code!!)
        val state = withTimeout(10_000) { PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed } }
        assertTrue("$state", state is PhoneSend.State.Connected)
    }

    private fun files(n: Int, size: Int = 40_000) = List(n) { i -> temp.newFile("photo $i ${System.nanoTime()}.jpg").apply { writeBytes(Random(i).nextBytes(size)) } }
    private fun shared(files: List<File>) = files.map { f -> ShareFile(f.name, f.length(), "image/jpeg") { f } }

    /** On a hub from before 2.1.1 the files go one by one, and are one card all the same. */
    @Test fun aSendReachesANewHubAndAnOlderOne() = runBlocking<Unit> {
        for (sends in listOf(true, false)) {
            val library = HubLibrary(temp.newFolder(), access) { time }
            TestHub(if (sends) sendRoutes(access, library) { time } else transferRoutes(access, library) { time }).use { server ->
                join(server)
                val host = until(Sharing.devices) { list -> list.any { it.host } }.first { it.host }
                val files = files(12)
                Sharing.send(shared(files), listOf(host))
                // An older hub is asked for eight at a time, as 2.1.0 does.
                withTimeout(20_000) { while (library.offered("host").count { it.status == "pending" } < if (sends) 12 else 8) delay(20) }
                assertEquals("one send", 1, library.offered("host").map { it.send.id }.distinct().size)
                val card = sentCards(Sharing.outgoing.value, PLAIN).single()
                assertEquals(LegAt.Asks, card.legs.single().at)
                // The phone's owner takes all but the last two.
                val order = files.map { it.name }
                withTimeout(30_000) {
                    while (Sharing.outgoing.value.any { it.phase.active }) {
                        library.offered("host").filter { it.status == "pending" }.forEach { if (order.indexOf(it.name) < 10) library.accept(it.id, "host") else library.decline(it.id, "host") }
                        delay(20)
                    }
                }
                assertEquals(10, Sharing.outgoing.value.count { it.phase == Sharing.Phase.Done })
                assertEquals("still one send", 1, library.offered("host").map { it.send.id }.distinct().size)
                val over = sentCards(Sharing.outgoing.value, PLAIN).single()
                assertTrue("two left out aren't trouble", over.quiet); assertEquals(10, over.legs.single().got)
                assertArrayEquals(files[3].readBytes(), library.offered("host").single { it.name == order[3] }.file.readBytes())
                Sharing.clearSends(setOf((over.from as CardFrom.Sent).send))
                assertTrue(Sharing.outgoing.value.isEmpty())
            }
            forget()
        }
    }

    @Test fun someOfWhatIsAskedIsTakenAndTheRestIsDeclined() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(sendRoutes(access, library) { time }).use { server ->
            val saved = temp.newFolder(); val inbox = temp.newFolder()
            Sharing.inbox = inbox
            Sharing.save = { file, name -> file.copyTo(File(saved, name)); name }
            join(server); until(Sharing.devices) { list -> list.any { it.host } }
            val me = access.peers().first { it.name == "Pixel" }.id
            val files = files(6)
            library.offerAll(access.host, me, files.mapIndexed { i, f -> FileAsk(f.name, "image/jpeg", f.length(), at = i, direct = HubItem(id(), f.name, "image/jpeg", f, "")) }, SendTag("s", 0, 6))
            val rows = until(Sharing.incoming) { it.size == 6 }
            val card = cameCards(rows, PLAIN).single()
            assertTrue(card.asks); assertEquals("6", card.title)
            val yes = card.legs.single().files.filterIndexed { i, _ -> i != 2 && i != 4 }.map { it.id }.toSet()
            assertEquals(4, TransferActions.answer(card, yes))
            until(Sharing.incoming) { list -> list.count { it.phase == Sharing.InPhase.Saved } == 4 && list.none { it.phase.active } }
            assertEquals(4, saved.list()!!.size)
            assertEquals(2, library.offered(me).count { it.status == "declined" && it.ended == "to" })
            val over = cameCards(Sharing.incoming.value, PLAIN).single()
            assertTrue(over.quiet); assertEquals(4, over.legs.single().got)
        }
    }

    @Test fun leavingAFileOutAndStoppingAndSendingTheRestAgain() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(sendRoutes(access, library) { time }).use { server ->
            join(server)
            val host = until(Sharing.devices) { list -> list.any { it.host } }.first { it.host }
            Sharing.send(shared(files(5)), listOf(host))
            withTimeout(20_000) { while (library.offered("host").count { it.status == "pending" } < 5) delay(20) }
            until(Sharing.outgoing) { rows -> rows.all { it.asking } }
            val card = sentCards(Sharing.outgoing.value, PLAIN).single()
            TransferActions.leaveOut(card, card.legs.single().files[1])
            withTimeout(10_000) { while (library.offered("host").none { it.ended == "out" }) delay(20) }
            assertEquals("the send goes on without it", 4, Sharing.outgoing.value.size)
            library.offered("host").filter { it.send.at in setOf(0, 2) }.forEach { library.accept(it.id, "host") }
            until(Sharing.outgoing) { rows -> rows.count { it.phase == Sharing.Phase.Done } == 2 }
            Sharing.stopSend((card.from as CardFrom.Sent).send)
            val stopped = sentCards(until(Sharing.outgoing) { rows -> rows.none { it.phase.active } }, PLAIN, canRetry = Sharing::canRetrySend).single()
            assertEquals(LegAt.Stopped, stopped.legs.single().at); assertTrue(stopped.retry)
            withTimeout(10_000) { while (library.offered("host").count { it.status == "pending" } > 0) delay(20) }
            TransferActions.retry(stopped)
            withTimeout(20_000) { while (library.offered("host").count { it.status == "pending" } < 2) delay(20) }
            assertEquals("only what didn't go, on the same card", listOf(3, 4), library.offered("host").filter { it.status == "pending" }.map { it.send.at }.sorted())
            assertEquals(1, sentCards(Sharing.outgoing.value, PLAIN).size)
        }
    }

    /** The hub's phone goes away in the middle of a send: it waits and goes on by itself. */
    @Test fun aHubThatIsSilentForAWhileDoesntFailTheSend() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val broken = AtomicInteger()
        val real = sendRoutes(access, library) { time }
        val routes = object : HubRoutes by real {
            override fun action(peer: HubPeer, data: JSONObject): JSONObject {
                // An Error ends the connection without an answer, as a phone that leaves the Wi-Fi does.
                if (data.getString("op") == "finish" && broken.getAndIncrement() < 2) throw Error("cut")
                return real.action(peer, data)
            }
        }
        TestHub(routes).use { server ->
            join(server)
            val host = until(Sharing.devices) { list -> list.any { it.host } }.first { it.host }
            Sharing.send(shared(files(3)), listOf(host))
            withTimeout(20_000) { while (library.offered("host").count { it.status == "pending" } < 3) delay(20) }
            library.offered("host").forEach { library.accept(it.id, "host") }
            val rows = until(Sharing.outgoing) { rows -> rows.none { it.phase.active } }
            assertTrue("tried ${broken.get()} times: ${rows.map { it.phase to it.message }}", rows.all { it.phase == Sharing.Phase.Done })
        }
    }
}
