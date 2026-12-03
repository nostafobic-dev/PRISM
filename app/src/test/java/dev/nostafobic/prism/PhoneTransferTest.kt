package dev.nostafobic.prism

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nostafobic.prism.watch.WatchTrust
import kotlinx.coroutines.flow.first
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

/** Hub routes that act like the real hub's offer, finish, decline and state, for phone-to-phone tests. */
internal fun transferRoutes(access: HubAccess, library: HubLibrary, clock: () -> Long) = object : HubRoutes {
    override val access = access
    override val library = library
    override val broadcast = BroadcastHub(access, clock)
    override fun state(peer: HubPeer) = obj("offers" to array(library.offered(peer.id).map { it.json() }))
    override fun action(peer: HubPeer, data: JSONObject): JSONObject {
        val id = data.optString("id")
        when (data.getString("op")) {
            "offer" -> {
                val (offer, code) = library.offer(peer, data.getString("to"), data.optString("name"), data.optString("mime"),
                    data.optLong("size", -1), data.optString("sha256"), null)
                return obj("id" to offer.id, "code" to code.code)
            }
            "finish" -> library.finish(id, peer.id, data.getString("sha256"))
            "decline" -> library.decline(id, peer.id)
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

    @Test fun receiveScreenTakesOffersWithoutACode() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        access.pair("Pixel", access.issue("pair").code, "10.0.0.2")
        val phone = access.peers().first { it.id != "host" }
        // Closed: an offer waits for its code.
        val (waiting, _) = library.offer(phone, "host", "a.bin", "application/octet-stream", 4, "", null)
        assertEquals("pending", waiting.status)
        // Opening the screen takes the waiting one, and new ones straight away.
        library.autoAccept(true)
        assertEquals("accepted", waiting.status)
        assertTrue(waiting.auto)
        val (next, _) = library.offer(phone, "host", "b.bin", "application/octet-stream", 4, "", null)
        assertEquals("accepted", next.status)
        library.chunk(next.id, phone.id, 0, "abcd".toByteArray())
        library.finish(next.id, phone.id, java.security.MessageDigest.getInstance("SHA-256").digest("abcd".toByteArray()).joinToString("") { "%02x".format(it) })
        // Saved once into Received, never twice.
        assertNotNull(library.takeAutoSave(next.id))
        assertNull(library.takeAutoSave(next.id))
        // Closed again: back to codes.
        library.autoAccept(false)
        assertEquals("pending", library.offer(phone, "host", "c.bin", "application/octet-stream", 4, "", null).first.status)
    }

    private fun source(name: String, bytes: ByteArray) = PhoneSend.Source(name, bytes.size.toLong(), "video/mp4") { bytes.inputStream() }

    private suspend fun connected(): PhoneSend.State = withTimeout(10_000) {
        PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed || it is PhoneSend.State.Confirm }
    }

    private suspend fun finished() = withTimeout(20_000) {
        PhoneSend.items.first { list -> list.isNotEmpty() && list.all { it.status == PhoneSend.Status.Done || it.status == PhoneSend.Status.Failed } }
    }

    @After fun forget() { PhoneSend.disconnect(); PhoneSend.clearFinished() }

    /** Sending to another phone end to end, over the hub's real HTTPS server with its own authority (chunks go over POST). */
    @Test fun sendsAFileToAnotherPhonesReceiveScreen() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        library.autoAccept(true)
        TestHub(transferRoutes(access, library) { time }).use { server ->
            WatchTrust.install()
            // What the receiving phone's QR code holds: its address, its authority and its pairing code.
            val ca = WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch)
            val link = PhoneLink.parse(PhoneLink.of(server.origin, ca, access.issue("pair").code))!!
            PhoneSend.connect("Pixel", link, link.code!!)
            assertTrue("${PhoneSend.state.value}", connected() is PhoneSend.State.Connected)

            // Bigger than one 1 MiB chunk, so it goes in three.
            val bytes = Random(7).nextBytes(2 * 1024 * 1024 + 4321)
            PhoneSend.send(listOf(source("holiday.mp4", bytes)))
            val item = finished().single()
            assertEquals(item.message, PhoneSend.Status.Done, item.status)
            val offer = library.offered("host").single()
            assertEquals("complete", offer.status)
            assertEquals("holiday.mp4", offer.name)
            assertArrayEquals(bytes, offer.file.readBytes())
            assertNotNull(library.takeAutoSave(offer.id))
        }
    }

    @Test fun aSenderWaitsUntilReceiveOpens() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            WatchTrust.install()
            val ca = WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch)
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin)!!.copy(ca = ca), access.issue("pair").code)
            assertTrue(connected() is PhoneSend.State.Connected)
            PhoneSend.send(listOf(source("a.mp4", "hello".toByteArray())))
            withTimeout(10_000) { PhoneSend.items.first { list -> list.any { it.status == PhoneSend.Status.NeedsCode } } }
            library.autoAccept(true)
            assertEquals(PhoneSend.Status.Done, finished().single().status)
            assertEquals("hello", library.offered("host").single().file.readText())
        }
    }

    @Test fun aTypedAddressShowsTheFingerprintFirst() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            WatchTrust.install()
            PhoneSend.connect("Pixel", PhoneLink.parse(server.origin.removePrefix("https://"))!!, access.issue("pair").code)
            val step = connected()
            assertTrue("$step", step is PhoneSend.State.Confirm)
            assertEquals(WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch), (step as PhoneSend.State.Confirm).ca)
            PhoneSend.confirm("Pixel", step)
            assertTrue(withTimeout(10_000) { PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed } } is PhoneSend.State.Connected)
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
