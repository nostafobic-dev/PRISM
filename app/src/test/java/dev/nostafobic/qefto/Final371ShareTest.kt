package dev.nostafobic.qefto

import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random

private suspend fun <T> until(flow: StateFlow<T>, check: (T) -> Boolean): T = withTimeout(20_000) { flow.first(check) }

/**
 * 2.1.0 (371), part 3, point 10 (the owner: an installed app sent to a browser arrives as a small JSON file): the copy
 * made for sending stays until it has been read whole, and "sent" is said only then.
 */
class Final371ShareTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 3_000_000L
    private val access = HubAccess { time }

    @After fun forget() {
        PhoneSend.disconnect(); Sharing.hosting(null); Sharing.reset()
    }

    private fun TestHub.act(cookie: String, op: String, id: String) =
        post("/api/action", obj("op" to op, "id" to id), cookie).run { responseCode.also { disconnect() } }

    @Test fun anInstalledAppReachesABrowserWhole() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            val cookie = server.pair(access, "Laptop")
            Sharing.hosting(HostRoom(access, library))
            val laptop = until(Sharing.devices) { it.isNotEmpty() }.single()
            val bytes = Random(5).nextBytes(700_000)
            val copy = File(temp.newFolder(), "Notes-1.0.apk").apply { writeBytes(bytes) }
            Sharing.send(listOf(ShareFile("Notes-1.0.apk", -1, "application/vnd.android.package-archive", temp = true) { copy }), listOf(laptop))
            val offer = withTimeout(10_000) { var o: FileOffer? = null; while (o == null) { o = library.offered(laptop.id).firstOrNull(); delay(50) }; o }
            assertEquals(200, server.act(cookie, "accept", offer.id))
            // Its owner taps Save file a moment later.
            until(Sharing.outgoing) { it.single().phase != Sharing.Phase.Asking }
            delay(2_500)
            assertTrue("The copy is gone before the browser saved it", copy.exists())
            assertTrue("Said to be sent before it was", Sharing.outgoing.value.single().phase.active)
            val got = server.open("/api/received/${offer.id}?download=1", cookie).run { responseCode to inputStream.readBytes() }
            assertEquals(200, got.first)
            assertArrayEquals(bytes, got.second)
            until(Sharing.outgoing) { it.single().phase == Sharing.Phase.Done }
        }
    }

    private suspend fun ready() = try { until(Sharing.outgoing) { it.single().phase == Sharing.Phase.Ready } }
        catch (e: kotlinx.coroutines.TimeoutCancellationException) { throw AssertionError("${Sharing.outgoing.value} ${Sharing.room.value} ${Sharing.trouble.value}") }

    /** Sends a copy named [name] from the hub phone to [to]; returns the copy and the offer. */
    private suspend fun sendCopy(library: HubLibrary, to: ShareDevice, bytes: ByteArray, name: String = "Notes-1.0.apk"): Pair<File, FileOffer> {
        val known = library.offered(to.id).map { it.id }.toSet()
        val copy = File(temp.newFolder(), name).apply { writeBytes(bytes) }
        Sharing.send(listOf(ShareFile(name, -1, "application/vnd.android.package-archive", temp = true) { copy }), listOf(to))
        return copy to withTimeout(10_000) { var o: FileOffer? = null; while (o == null) { o = library.offered(to.id).firstOrNull { it.id !in known }; delay(50) }; o }
    }

    @Test fun theCopyGoesOnceItsSavedAndThePageStopsOfferingIt() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            val cookie = server.pair(access, "Laptop")
            Sharing.hosting(HostRoom(access, library))
            val laptop = until(Sharing.devices) { it.isNotEmpty() }.single()
            val bytes = Random(6).nextBytes(300_000)
            val (copy, offer) = sendCopy(library, laptop, bytes)
            assertEquals(200, server.act(cookie, "accept", offer.id))
            ready()
            // Its size is known now, for the progress.
            assertEquals(300_000L, Sharing.outgoing.value.single().size)
            fun get(range: String? = null, save: Boolean = true) = server.open("/api/received/${offer.id}" + if (save) "?download=1" else "", cookie)
                .apply { if (range != null) setRequestProperty("Range", range) }.run { if (responseCode in 200..299) inputStream.readBytes() else null.also { disconnect() } }
            // Looking at it in the page isn't saving it, nor is a browser that fetches the end first.
            assertArrayEquals(bytes, get(save = false))
            assertEquals(0L, offer.fetched)
            assertEquals(100_000, get("bytes=200000-")!!.size)
            until(Sharing.outgoing) { it.single().run { phase == Sharing.Phase.Delivering && done == 100_000L } }
            assertEquals(200_000, get("bytes=0-199999")!!.size)
            until(Sharing.outgoing) { it.single().phase == Sharing.Phase.Done }
            // A download that broke at its very end, or a second Save file, still works for a while, also once the row is cleared.
            Sharing.clearFinished()
            delay(1_000)
            assertArrayEquals(bytes, get())
            assertFalse(offer.json().getBoolean("gone"))
            // (The hub notes the last read a moment after the browser has it, so the clock goes on while waiting.)
            withTimeout(10_000) { while (copy.exists()) { time += HubLibrary.KEEP_COPY_MS + 1; delay(200) } }
            // The page shows no Save file any more, so nobody saves an error message as the app.
            assertTrue(offer.json().getBoolean("gone"))
            assertEquals(403, server.status("/api/received/${offer.id}?download=1", cookie))
        }
    }

    @Test fun stopReallyStopsABrowsersDownload() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            val cookie = server.pair(access, "Laptop")
            Sharing.hosting(HostRoom(access, library))
            val laptop = until(Sharing.devices) { it.isNotEmpty() }.single()
            val bytes = Random(8).nextBytes(12_000_000)
            val (copy, offer) = sendCopy(library, laptop, bytes)
            assertEquals(200, server.act(cookie, "accept", offer.id))
            ready()
            val input = server.open("/api/received/${offer.id}?download=1", cookie).inputStream
            assertEquals(1000, input.readNBytes(1000).size)
            until(Sharing.outgoing) { it.single().phase == Sharing.Phase.Delivering }
            Sharing.stop()
            withTimeout(10_000) { while (offer.status != "declined") delay(20) }
            // The connection breaks off: the browser doesn't take a part for the whole.
            val rest = runCatching { input.readAllBytes().size + 1000 }
            assertTrue("$rest", rest.isFailure || rest.getOrThrow() < bytes.size)
            assertEquals(403, server.status("/api/received/${offer.id}?download=1", cookie))
            // It can be sent again, until the row is cleared.
            assertTrue(copy.exists())
            assertTrue(Sharing.canRetry(Sharing.outgoing.value))
            Sharing.clearFinished()
            withTimeout(10_000) { while (copy.exists()) delay(50) }
        }
    }

    /**
     * 2.1.1: a file offered while the phone was asking the hub what's there isn't in that answer yet. It was taken for one the
     * hub had dropped, and said "Not accepted within 5 minutes." at once.
     */
    @Test fun aFileOfferedWhileThePhoneLooksIsNotGivenUp() = runBlocking<Unit> {
        @Suppress("UNCHECKED_CAST")
        val rows = Sharing::class.java.getDeclaredField("outgoingFlow").apply { isAccessible = true }.get(Sharing) as kotlinx.coroutines.flow.MutableStateFlow<List<Sharing.Outgoing>>
        val laptop = ShareDevice("l", "Laptop", host = false, app = false)
        var during: () -> Unit = { rows.value = listOf(Sharing.Outgoing(1, 1, "a.txt", 10, laptop, Sharing.Phase.Asking, offer = "new")) }
        val room = object : ShareRoom {
            override val me = "me"
            override suspend fun look() = RoomState(me, listOf(laptop), emptyList()).also { during() }
            override suspend fun offer(to: String, file: ShareFile) = "new"
            override suspend fun upload(id: String, file: ShareFile, progress: (Long) -> Unit) = Unit
            override suspend fun answer(id: String, yes: Boolean) = Unit
            override suspend fun withdraw(id: String) = Unit
            override suspend fun fetch(id: String, into: File, progress: (Long) -> Unit) = Unit
            override suspend fun collected(id: String) = Unit
            override suspend fun clip(text: String) = Unit
        }
        Sharing.poll(room)
        assertEquals(Sharing.Phase.Asking, rows.value.single().phase)
        // The next look asks after it: an offer that isn't there now is gone.
        during = {}
        Sharing.poll(room)
        assertEquals(Sharing.Phase.Failed, rows.value.single().phase)
    }

    @Test fun aBrowserThatLeavesEndsTheOffer() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        access.removed = library::revoke
        TestHub(transferRoutes(access, library) { time }).use { server ->
            val cookie = server.pair(access, "Laptop")
            Sharing.hosting(HostRoom(access, library))
            val laptop = until(Sharing.devices) { it.isNotEmpty() }.single()
            val (copy, offer) = sendCopy(library, laptop, ByteArray(2_000))
            assertEquals(200, server.act(cookie, "accept", offer.id))
            ready()
            access.revoke(laptop.id)
            until(Sharing.outgoing) { it.single().phase == Sharing.Phase.Failed }
            Sharing.clearFinished()
            withTimeout(10_000) { while (copy.exists()) delay(50) }
        }
    }

    @Test fun aPhoneHasItOnlyWhenItSaysSo() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            val cookie = "__Host-qefto=" + access.pair("Pixel", access.issue("pair").code, "127.0.0.1", app = true)
            Sharing.hosting(HostRoom(access, library))
            val pixel = until(Sharing.devices) { it.isNotEmpty() }.single()
            val bytes = Random(9).nextBytes(400_000)
            // The same app twice: two copies, and the end of one leaves the other alone.
            val (first, one) = sendCopy(library, pixel, bytes)
            val (second, two) = sendCopy(library, pixel, bytes)
            listOf(one, two).forEach { server.act(cookie, "accept", it.id) }
            server.open("/api/received/${one.id}?download=1", cookie).inputStream.readBytes()
            assertTrue(one.whole)
            delay(2_000)
            // It broke at the very end: the hub has sent it all, the phone hasn't got it all. The rest is still there.
            assertEquals(Sharing.Phase.Delivering, Sharing.outgoing.value.first { it.offer == one.id }.phase)
            val rest = server.open("/api/received/${one.id}?download=1", cookie).apply { setRequestProperty("Range", "bytes=399000-") }.inputStream.readBytes()
            assertArrayEquals(bytes.copyOfRange(399_000, 400_000), rest)
            assertEquals(200, server.act(cookie, "collected", one.id))
            until(Sharing.outgoing) { list -> list.first { it.offer == one.id }.phase == Sharing.Phase.Done }
            withTimeout(10_000) { while (first.exists()) delay(50) }
            assertTrue(second.exists())
            assertArrayEquals(bytes, server.open("/api/received/${two.id}?download=1", cookie).inputStream.readBytes())
            // One that couldn't save it says no: the sender isn't left waiting.
            assertEquals(200, server.act(cookie, "decline", two.id))
            until(Sharing.outgoing) { list -> list.first { it.offer == two.id }.phase == Sharing.Phase.Failed }
        }
    }

    @Test fun aSilentOlderPhoneEndsTheRowAfterAMinute() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val phone = access.session(access.pair("Pixel", access.issue("pair").code, "10.0.0.2", app = true))
        val source = temp.newFile("a.bin").apply { writeBytes(ByteArray(3000)) }
        val offer = library.offer(access.host, phone.id, "a.bin", "", 3000, "", null, HubItem(id(), "a.bin", "", source, ""))
        library.accept(offer.id, phone.id)
        offer.fetched(0, 3000)
        assertFalse(offer.reached)
        time += HubLibrary.SILENT_MS
        assertTrue(offer.reached)
    }

    @Test fun piecesCountOnceInAnyOrder() {
        val c = Covered()
        c.add(10, 20); c.add(30, 40); assertEquals(20L, c.total)
        c.add(12, 18); assertEquals(20L, c.total)
        c.add(20, 30); assertEquals(30L, c.total)
        c.add(5, 12); c.add(38, 50); assertEquals(45L, c.total)
        c.add(0, 100); assertEquals(100L, c.total)
        c.add(7, 7); assertEquals(100L, c.total)
    }

    @Test fun leftoverCopiesAreClearedButNotThisRuns() {
        val cache = temp.newFolder()
        val old = File(cache, "share-app/left/Notes.apk").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(9)) }
        val oldSheet = File(cache, "share-sheet/1700000000000/0-a.jpg").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(9)) }
        val a = SendCopies.folder(cache, SendCopies.APPS)
        val b = SendCopies.folder(cache, SendCopies.APPS)
        assertTrue(a != b && a.isDirectory && b.isDirectory)
        SendCopies.clearLeftovers(cache)
        assertFalse(old.exists() || oldSheet.exists())
        assertTrue(a.isDirectory && b.isDirectory)
        SendCopies.drop(a)
        assertTrue(!a.exists() && b.isDirectory)
    }
}

/**
 * The same with a phone that joined, over a connection that breaks or stalls. A class of its own: once a phone has
 * connected, desktop Java hides a browser's HttpOnly cookies from the tests above (each class runs in its own process).
 */
class Final371JoinedShareTest {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess { 3_000_000L }
    private val time = 3_000_000L

    @After fun forget() { PhoneSend.disconnect(); Sharing.hosting(null); Sharing.reset() }

    /** Passes connections on to the hub on [port]; [answer] sees how much of an answer has gone and may stall or cut it (false). */
    private class Wire(private val answer: (Long) -> Boolean) : AutoCloseable {
        private val server = ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val port get() = server.localPort
        @Volatile var to = 0
        init {
            thread(isDaemon = true) {
                while (true) {
                    val phone = runCatching { server.accept() }.getOrNull() ?: return@thread
                    val hub = Socket("127.0.0.1", to)
                    thread(isDaemon = true) { runCatching { phone.getInputStream().copyTo(hub.getOutputStream()) }; runCatching { hub.shutdownOutput() } }
                    thread(isDaemon = true) {
                        runCatching {
                            val buffer = ByteArray(8192); var gone = 0L
                            while (true) {
                                val n = hub.getInputStream().read(buffer); if (n < 0) break
                                gone += n
                                if (!answer(gone)) break
                                phone.getOutputStream().write(buffer, 0, n)
                            }
                        }
                        runCatching { phone.close() }; runCatching { hub.close() }
                    }
                }
            }
        }
        override fun close() = server.close()
    }

    private suspend fun join(server: TestHub, wire: Wire) {
        wire.to = server.http.listeningPort
        WatchTrust.install()
        val ca = WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch)
        val code = access.issue("pair").code
        PhoneSend.connect("Pixel", PhoneLink.parse(PhoneLink.of("https://127.0.0.1:${wire.port}", ca, code))!!, code)
        val state = withTimeout(10_000) { PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed } }
        assertTrue("$state", state is PhoneSend.State.Connected)
    }

    @Test fun aBreakNearTheEndGoesOnAndSavesTheWholeApp() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val cuts = AtomicInteger()
        val wire = Wire { gone -> !(gone > 1_250_000 && cuts.getAndIncrement() == 0) }
        TestHub(transferRoutes(access, library) { time }, aliases = { setOf("127.0.0.1:${wire.port}") }).use { server ->
            val saved = temp.newFolder()
            val tries = AtomicInteger()
            Sharing.inbox = temp.newFolder()
            // The first save fails too: only the save goes again, not the download.
            Sharing.save = { file, name -> if (tries.getAndIncrement() == 0) throw java.io.IOException("Busy"); file.copyTo(File(saved, name)); name }
            join(server, wire)
            until(Sharing.devices) { list -> list.any { it.host } }
            val phone = access.peers().first { it.id != "host" }
            val source = temp.newFile("Notes-1.0.apk").apply { writeBytes(Random(3).nextBytes(1_300_000)) }
            val offer = library.offer(access.host, phone.id, source.name, "", source.length(), "", null, HubItem(id(), source.name, "", source, ""))
            until(Sharing.incoming) { list -> list.any { it.id == offer.id } }
            Sharing.answer(listOf(offer.id), true)
            until(Sharing.incoming) { list -> list.any { it.id == offer.id && it.phase == Sharing.InPhase.Saved } }
            assertTrue("The connection never broke", cuts.get() > 0)
            assertEquals(2, tries.get())
            assertArrayEquals(source.readBytes(), File(saved, source.name).readBytes())
            withTimeout(10_000) { while (!offer.collected) delay(20) }
        }
        wire.close()
    }

    @Test fun stoppingAReceiveStopsItAndTellsTheSender() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val go = CountDownLatch(1)
        val wire = Wire { gone -> if (gone > 600_000) go.await(); true }
        TestHub(transferRoutes(access, library) { time }, aliases = { setOf("127.0.0.1:${wire.port}") }).use { server ->
            Sharing.inbox = temp.newFolder()
            val saves = AtomicInteger()
            Sharing.save = { _, name -> saves.incrementAndGet(); name }
            join(server, wire)
            until(Sharing.devices) { list -> list.any { it.host } }
            val phone = access.peers().first { it.id != "host" }
            val source = temp.newFile("big.apk").apply { writeBytes(ByteArray(20_000_000)) }
            val offer = library.offer(access.host, phone.id, source.name, "", source.length(), "", null, HubItem(id(), source.name, "", source, ""))
            until(Sharing.incoming) { list -> list.any { it.id == offer.id } }
            Sharing.answer(listOf(offer.id), true)
            until(Sharing.incoming) { list -> list.any { it.id == offer.id && it.done > 300_000 } }
            Sharing.stopReceiving(offer.id)
            withTimeout(10_000) { while (offer.status != "declined") delay(20) }
            go.countDown()
            delay(3_000)
            val row = Sharing.incoming.value.single { it.id == offer.id }
            assertEquals(Sharing.InPhase.Declined, row.phase)
            assertEquals("Stopped", row.message)
            assertEquals(0, saves.get())
        }
        wire.close()
    }
}
