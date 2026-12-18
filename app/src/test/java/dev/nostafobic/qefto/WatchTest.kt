package dev.nostafobic.qefto

import dev.nostafobic.qefto.files.ApkInstaller
import dev.nostafobic.qefto.watch.LiveDecoder
import dev.nostafobic.qefto.watch.WatchClient
import dev.nostafobic.qefto.watch.WatchException
import dev.nostafobic.qefto.watch.WatchLink
import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FileInputStream
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.net.ssl.HttpsURLConnection

/** Watching a friend's broadcast in the app (N-44) and the app installer's bundles (N-43). */
class WatchTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 1_000_000L
    private val access = HubAccess { time }
    private val hub = BroadcastHub(access) { time }

    @Test fun oldBroadcastLinksAreRecognisedButOrdinaryLinksAreNot() {
        val ca = "ab".repeat(32)
        assertTrue(oldBroadcastLink("https://192.168.1.5:7743/b/AbCd1234#ca=$ca"))
        assertTrue(oldBroadcastLink("  192.168.1.5:11410/b/AbCd1234/ "))
        assertTrue(!oldBroadcastLink("https://example.com/video"))
        assertTrue(!oldBroadcastLink("https://example.com/b/someblogpost"))
        assertTrue(!oldBroadcastLink("https://youtu.be/abcdefgh"))
    }

    private fun item(name: String, text: String) = BroadcastItem(name.substringBefore('.'), name, "video/mp4", text.length.toLong(), "", 42,
        { temp.newFile(name + System.nanoTime()).apply { writeText(text) }.let(::FileInputStream) }, null)

    private fun routes(library: HubLibrary) = object : HubRoutes {
        override val access = this@WatchTest.access
        override val library = library
        override val broadcast = hub
        override fun state(peer: HubPeer) = peer.json()
        override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
        override fun asset(name: String) = null
    }

    @Test fun appViewerJoinsAsThePairedPhoneOverPinnedHttpsAndStreams() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val b = hub.start("Movie night", listOf(item("film.mp4", "0123456789")), maxViewers = 4)
        TestHub(routes(library)).use { server ->
            WatchTrust.install()
            val link = WatchLink(server.origin, b.id, null)
            // Unknown authority: refused until the user confirms its fingerprint (Hub › Connect does it once).
            val ca = WatchTrust.fingerprint(link)
            assertEquals(64, ca.length)
            try { WatchClient(link).join(); fail("an unconfirmed authority must be refused") } catch (e: Exception) { assertTrue(e !is WatchException) }

            WatchTrust.trust(link, ca)
            val client = WatchClient(link.copy(ca = ca))
            // beta69: not paired with the hub, no way in.
            try { client.join(); fail() } catch (e: WatchException) { assertEquals(401, e.status) }
            // Paired as Hub › Connect does (2.0.1 part 4: by proving the code): that session is all joining needs.
            val phone = PhoneLink(server.origin, ca, null)
            WatchTrust.keep(phone.hostPort, PhoneSend.SESSION_COOKIE, PhoneSend.pake(phone, "Couch", access.issue("pair").code).session)
            val state = client.join()
            assertEquals("Movie night", state.getString("title"))
            assertEquals("Couch", hub.viewers().single().name)
            // The cookie from joining is sent on the following requests, the player's streaming included.
            assertEquals(1, client.state().getJSONArray("items").length())
            val bytes = (URL(client.file("film")).openConnection() as HttpsURLConnection).run { inputStream.readBytes().also { disconnect() } }
            assertEquals("0123456789", String(bytes))
            client.leave()
            try { client.state(); fail() } catch (e: WatchException) { assertEquals(401, e.status) }
        }
    }

    @Test fun aDifferentAuthorityIsNeverAccepted() = runBlocking {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val b = hub.start("Night", listOf(item("a.mp4", "x")), maxViewers = 2)
        TestHub(routes(library)).use { server ->
            WatchTrust.install()
            val link = WatchLink(server.origin, b.id, null)
            WatchTrust.trust(link, "00".repeat(32))
            try { WatchClient(link).join(); fail("a pin for another authority must not open this one") } catch (e: Exception) { assertTrue(e !is WatchException) }
        }
    }

    @Test fun keyFrameParameterSetsAreSplitOut() {
        val sps = byteArrayOf(0, 0, 0, 1, 0x67, 1, 2, 3)
        val pps = byteArrayOf(0, 0, 0, 1, 0x68, 4, 5)
        val idr = byteArrayOf(0, 0, 1, 0x65, 9, 9, 9)
        assertArrayEquals(sps + pps, LiveDecoder.parameterSets(sps + pps + idr))
        assertNull(LiveDecoder.parameterSets(idr))
        val head = LiveDecoder.opusHead(2, 48000)
        assertEquals(19, head.remaining())
        assertEquals("OpusHead", String(ByteArray(8).also { head.get(it) }))
    }

    @Test fun bundlesInstallBaseFirstThenTheirSplits() {
        val bundle = temp.newFile("Maps-1.0.apks")
        ZipOutputStream(bundle.outputStream()).use { zip ->
            for (name in listOf("split_config.arm64_v8a.apk", "base.apk", "split_config.en.apk", "icon.png", "../evil.apk")) {
                zip.putNextEntry(ZipEntry(name)); zip.write(1); zip.closeEntry()
            }
        }
        assertEquals(listOf("base.apk", "split_config.arm64_v8a.apk", "split_config.en.apk"), ApkInstaller.parts(bundle))
        assertTrue(ApkInstaller.installable("Game.xapk"))
        assertTrue(!ApkInstaller.installable("notes.txt"))
    }
}
