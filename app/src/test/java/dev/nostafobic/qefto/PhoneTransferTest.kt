package dev.nostafobic.qefto

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/**
 * Hub routes that act like the real hub's state, offer, accept, decline, finish and collected, for phone-to-phone
 * tests. A file the host phone accepted is "saved" once it's complete, as the real hub saves it into Received.
 */
/** A hub's files part as it was before 2.1.1, one file at a time. */
internal fun transferRoutes(access: HubAccess, library: HubLibrary, clock: () -> Long): HubRoutes = fileRoutes(access, library, false, clock)
/** The same as it is now (N-407): a send's files together. */
internal fun sendRoutes(access: HubAccess, library: HubLibrary, clock: () -> Long): HubRoutes = fileRoutes(access, library, true, clock)

private fun fileRoutes(access: HubAccess, library: HubLibrary, sends: Boolean, clock: () -> Long) = object : HubRoutes {
    override val access = access
    override val library = library
    override val broadcast = BroadcastHub(access, clock)
    override fun state(peer: HubPeer) = obj("self" to peer.json(), "devices" to array(access.peers().map { it.json() }),
        "offers" to array(library.offered(peer.id).map { it.json() })).apply { if (sends) put("sends", true) }
    override fun action(peer: HubPeer, data: JSONObject): JSONObject {
        val id = data.optString("id")
        if (sends) return checkNotNull(library.action(peer, data) { it.saved = it.name; it.saving = false })
        when (data.getString("op")) {
            "offer" -> {
                val offer = library.offer(peer, data.getString("to"), data.optString("name"), data.optString("mime"),
                    data.optLong("size", -1), data.optString("sha256"), null)
                return obj("id" to offer.id)
            }
            "accept" -> library.accept(id, peer.id)
            "finish" -> {
                library.finish(id, peer.id, data.getString("sha256"))
                library.takeAutoSave(id)?.let { it.saved = it.name; it.saving = false }
            }
            "decline" -> library.decline(id, peer.id)
            "collected" -> library.collected(id, peer.id)
        }
        return obj("ok" to true)
    }
    override fun asset(name: String) = null
}

/** Share › Receive (beta11): the address in its QR code, and files taken without a code while it's open. */
class ReceiveScreenTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 2_000_000L
    private val access = HubAccess { time }

    @Test fun receiveLinksCarryAddressFingerprintAndCode() {
        val ca = "AB:".repeat(31) + "AB"
        val text = PhoneLink.of("https://192.168.1.5:7743", ca, "ABCD2345")
        assertEquals("https://192.168.1.5:7743/#ca=${"ab".repeat(32)}&pair=ABCD2345", text)
        assertEquals(PhoneLink("https://192.168.1.5:7743", "ab".repeat(32), "ABCD2345"), PhoneLink.parse(text))
        // Typed by hand: no scheme, no port (the hub's default), or another port.
        assertEquals(PhoneLink("https://192.168.1.5:${Preferences.HUB_PORT}", null, null), PhoneLink.parse(" 192.168.1.5 "))
        assertEquals(PhoneLink("https://phone.local:8443", null, null), PhoneLink.parse("phone.local:8443/"))
        assertNull(PhoneLink.parse(""))
        assertNull(PhoneLink.parse("192.168.1.5:99999"))
        assertNull(PhoneLink.parse("https://192.168.1.5:7743/b/AbCd1234"))
        assertNull(PhoneLink.parse("https://example.com/some/page"))
        // A broken fingerprint or code is dropped, not trusted.
        assertNull(PhoneLink.parse("192.168.1.5:7743/#ca=1234&pair=AB")!!.ca)
    }

    @Test fun offersWaitForThePhonesYes() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        access.pair("Pixel", access.issue("pair").code, "10.0.0.2")
        val phone = access.peers().first { it.id != "host" }
        // beta55 (owner): nothing is taken on its own; the app asks (IncomingFiles) and the user says yes.
        val waiting = library.offer(phone, "host", "a.bin", "application/octet-stream", 4, "", null)
        val other = library.offer(phone, "host", "b.bin", "application/octet-stream", 4, "", null)
        assertEquals("pending", waiting.status)
        assertEquals(listOf(waiting.id, other.id), library.waitingFor("host").map { it.id })
        val asked = incomingRequests(library.waitingFor("host").map { Sharing.incomingRow(it.row(), host = true) })
        assertEquals(1, asked.size)
        assertEquals(8L, asked.single().bytes)
        library.accept(waiting.id, "host")
        assertEquals("accepted", waiting.status)
        assertTrue(waiting.auto)
        library.decline(other.id, "host")
        assertTrue(library.waitingFor("host").isEmpty())
        library.chunk(waiting.id, phone.id, 0, "abcd".toByteArray())
        library.finish(waiting.id, phone.id, java.security.MessageDigest.getInstance("SHA-256").digest("abcd".toByteArray()).joinToString("") { "%02x".format(it) })
        // Saved once into Received, never twice.
        assertNotNull(library.takeAutoSave(waiting.id))
        assertNull(library.takeAutoSave(waiting.id))
        // Unanswered for five minutes: it expires.
        val late = library.offer(phone, "host", "c.bin", "application/octet-stream", 4, "", null)
        time += HubLibrary.OFFER_LIFETIME + 1
        assertTrue(library.waitingFor("host").isEmpty())
        assertEquals("expired", late.status)
    }

    /** What the pop-up does when the user taps Accept: every waiting file from that sender is taken. */
    private fun acceptAll(library: HubLibrary) = library.waitingFor("host").forEach { runCatching { library.accept(it.id, "host") } }

    private fun source(name: String, bytes: ByteArray): ShareFile {
        val file = temp.newFile(name).apply { writeBytes(bytes) }
        return ShareFile(name, bytes.size.toLong(), "video/mp4") { file }
    }

    private suspend fun connected(): PhoneSend.State = withTimeout(10_000) {
        PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed }
    }

    private suspend fun finished() = withTimeout(20_000) {
        Sharing.outgoing.first { list -> list.isNotEmpty() && list.none { it.phase.active } }
    }

    /** The host phone, as a joined phone sees it in the room. */
    private suspend fun hostDevice() = withTimeout(10_000) { Sharing.devices.first { list -> list.any { it.host } } }.first { it.host }

    @After fun forget() { PhoneSend.disconnect(); Sharing.reset() }

    /** Sending to the hub phone end to end, over the hub's real HTTPS server with its own authority (chunks go over POST). */
    @Test fun sendsAFileToTheHubPhone() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            // The hub phone's user taps Accept as soon as the notice shows.
            val yes = launch(kotlinx.coroutines.Dispatchers.IO) { while (true) { acceptAll(library); kotlinx.coroutines.delay(50) } }
            WatchTrust.install()
            // What the hub phone's QR code holds: its address, its authority and its pairing code.
            val ca = WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch)
            val link = PhoneLink.parse(PhoneLink.of(server.origin, ca, access.issue("pair").code))!!
            PhoneSend.connect("Pixel", link, link.code!!)
            assertTrue("${PhoneSend.state.value}", connected() is PhoneSend.State.Connected)
            // beta59: a QEFTO phone tells the hub it is one.
            assertTrue(access.peers().first { it.id != "host" }.app)

            // Bigger than one 1 MiB chunk, so it goes in three.
            val bytes = Random(7).nextBytes(2 * 1024 * 1024 + 4321)
            Sharing.send(listOf(source("holiday.mp4", bytes)), listOf(hostDevice()))
            val item = finished().single()
            assertEquals(item.message, Sharing.Phase.Done, item.phase)
            val offer = library.offered("host").single()
            assertEquals("complete", offer.status)
            assertEquals("holiday.mp4", offer.name)
            assertArrayEquals(bytes, offer.file.readBytes())
            assertTrue(offer.delivered)
            yes.cancel()
        }
    }

    @Test fun aSenderWaitsForTheYes() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            WatchTrust.install()
            val ca = WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch)
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin)!!.copy(ca = ca), access.issue("pair").code)
            assertTrue(connected() is PhoneSend.State.Connected)
            Sharing.send(listOf(source("a.mp4", "hello".toByteArray())), listOf(hostDevice()))
            withTimeout(10_000) { Sharing.outgoing.first { list -> list.any { it.phase == Sharing.Phase.Asking } } }
            acceptAll(library)
            assertEquals(Sharing.Phase.Done, finished().single().phase)
            assertEquals("hello", library.offered("host").single().file.readText())
        }
    }

    /** 2.0.1 part 4 (N-320): a typed address pairs by the code alone; the code proves the other phone (J-PAKE). */
    @Test fun aTypedAddressPairsByTheCodeAlone() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            WatchTrust.install()
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin.removePrefix("https://"))!!, access.issue("pair").code)
            val step = connected()
            assertTrue("$step", step is PhoneSend.State.Connected)
            assertEquals(WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch), (step as PhoneSend.State.Connected).link.ca)
            // A QR code from another phone (another authority) is refused.
            PhoneSend.disconnect()
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin)!!.copy(ca = "ab".repeat(32)), "ABCD2345")
            assertTrue(connected() is PhoneSend.State.Failed)
        }
    }
}

/** QR codes read back from a picture (beta11). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class QrScanTest {
    @Test fun aQrCodeIsReadBackFromAPicture() {
        val text = PhoneLink.of("https://192.168.1.5:7743", "cd".repeat(32), "WXYZ2345")
        val matrix = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, 600, 600)
        val pixels = IntArray(matrix.width * matrix.height) { i -> if (matrix[i % matrix.width, i / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
        val bitmap = Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        assertEquals(text, decodeQr(bitmap))
        // A dark-mode screen shows it light on dark.
        val inverted = Bitmap.createBitmap(pixels.map { it xor 0x00FFFFFF }.toIntArray(), matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        assertEquals(text, decodeQr(inverted))
        assertNull(decodeQr(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)))
    }
}
