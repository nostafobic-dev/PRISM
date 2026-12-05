package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage
import dev.nostafobic.prism.ui.shell.PrismScaffold
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Random

/**
 * The receiving phone's Fast transfer end to end with Conscrypt (Android's TLS) on both sides: pairing, saving into
 * Received, cancelling, and how the panel looks.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h1500dp-xxhdpi")
class LinkReceiverTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private var server: LinkServer? = null
    private var receiver: LinkReceiver? = null

    @After fun stop() { receiver?.close(); server?.close(); access.close() }

    private fun until(what: String, test: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 20_000
        while (!test()) {
            check(System.currentTimeMillis() < deadline) { "Timed out waiting for $what: ${receiver?.states?.value}" }
            Thread.sleep(20)
        }
    }

    @Test fun pairsSavesIntoReceivedAndCancels() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val library = HubLibrary(temp.newFolder("hub"), access)
        // Conscrypt on both ends, as on two phones (the JDK's TLS server can't run inside Robolectric's sandbox).
        val hub = NativeLinkTest.Hub.create("127.0.0.1", provider = null)
        assertEquals("Conscrypt", hub.ssl.provider.name)
        val link = LinkServer("127.0.0.1", 0, hub.ssl, hub.ca, access, library).start().also { server = it }
        val bytes = ByteArray(2 * 1024 * 1024 + 5).also { Random(4).nextBytes(it) }
        // A generic file type: Robolectric's MediaStore files video/* under Movies and refuses Download/, which real
        // Android 11+ allows for the Downloads collection that publish() uses.
        library.import("holiday.bin", "application/octet-stream", ByteArrayInputStream(bytes), bytes.size.toLong(), restricted = false)
        val big = ByteArray(24 * 1024 * 1024).also { Random(5).nextBytes(it) }
        library.import("long.mkv", "video/x-matroska", ByteArrayInputStream(big), big.size.toLong(), restricted = false)

        val target = LinkReceiver(context, GrabStore.get(context), port = link.port).also { receiver = it }
        target.pair("127.0.0.1", "ABCD2345")
        until("the wrong-code reply") { target.states.value.message.isNotBlank() }
        assertTrue(target.states.value.message, target.states.value.message.contains("incorrect"))
        assertEquals(false, target.states.value.paired)

        target.pair("127.0.0.1", access.issue("pair").code)
        until("pairing") { target.states.value.paired && !target.states.value.busy }
        assertEquals(setOf("holiday.bin", "long.mkv"), target.states.value.entries.map { it.name }.toSet())

        val holiday = target.states.value.entries.single { it.name == "holiday.bin" }
        target.save(holiday)
        until("the save") { target.states.value.transfers[holiday.key]?.state.let { it != null && it != LinkTransfer.State.Running } }
        val saved = target.states.value.transfers.getValue(holiday.key)
        assertEquals(saved.message, LinkTransfer.State.Saved, saved.state)
        assertTrue(saved.message, saved.message.startsWith("Saved in Received as holiday"))
        assertEquals(bytes.size.toLong(), saved.done)
        assertTrue("no part is left behind", File(context.noBackupFilesDir, "link-parts").listFiles().orEmpty().isEmpty())

        // Cancel stops the transfer and deletes what had arrived.
        val long = target.states.value.entries.single { it.name == "long.mkv" }
        target.save(long)
        target.cancel(long)
        until("the cancel") { target.states.value.transfers[long.key]?.state == LinkTransfer.State.Stopped }
        assertEquals("Cancelled", target.states.value.transfers.getValue(long.key).message)
        until("the part to go") { File(context.noBackupFilesDir, "link-parts").listFiles().orEmpty().none { it.name.startsWith(long.sha256) } }

        // The other direction: this phone sends a file; it waits for the code, then uploads by itself.
        val outgoing = File(temp.root, "notes.bin").apply { writeBytes(ByteArray(3 * 1024 * 1024 + 9).also { Random(6).nextBytes(it) }) }
        target.send(android.net.Uri.fromFile(outgoing))
        until("the offer") { target.states.value.transfers.values.any { it.outgoing && it.state == LinkTransfer.State.Waiting } }
        val waiting = target.states.value.transfers.values.single { it.outgoing }
        assertEquals("notes.bin", waiting.name)
        assertEquals("", waiting.code) // beta55: no transfer code; the host's user accepts
        val id = waiting.key.removePrefix("sent:")
        assertEquals("pending", library.offered("host").single { it.id == id }.status)
        library.accept(id, "host") // the host's user says yes
        until("the upload") { target.states.value.transfers.getValue(waiting.key).state.let { it != LinkTransfer.State.Waiting && it != LinkTransfer.State.Running } }
        val sent = target.states.value.transfers.getValue(waiting.key)
        assertEquals(sent.message, LinkTransfer.State.Saved, sent.state)
        assertArrayEquals(outgoing.readBytes(), library.received(id, "host").file.readBytes())

        target.forget("Unpaired.")
        assertEquals(false, target.states.value.paired)
    }

    private fun shoot(name: String, link: LinkUi) {
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Hub, dev.nostafobic.prism.ui.shell.Destination.Hub, listOf(GlassTab("hub", "Hub", R.drawable.ic_hub)), {}, ToastState(), dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    PrismPage {
                        LargeTitle("Nearby", "Connect two Android phones directly, without a router. One sends, the other receives.", onBack = {})
                        FastTransferPanel("192.168.49.1", link, null)
                    }
                }
            }
        }
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun panelBeforePairing() = shoot("nearby-fast-pair", LinkUi())

    @Test fun panelWithTransfers() {
        val mib = 1024L * 1024
        val entries = listOf(
            LinkEntry("offer", "1", "Concert 4K.mp4", "video/mp4", 1_840 * mib, "a".repeat(64), "pending"),
            LinkEntry("offer", "2", "Holiday album.zip", "application/zip", 612 * mib, "b".repeat(64), "ready"),
            LinkEntry("file", "3", "Podcast episode 12.mp3", "audio/mpeg", 48 * mib, "c".repeat(64), "ready"),
            LinkEntry("file", "4", "Diary.mp4", "video/mp4", 230 * mib, "d".repeat(64), "locked"),
        )
        val transfers = mapOf(
            entries[1].key to LinkTransfer(entries[1].key, entries[1].name, entries[1].size, done = 251 * mib, rate = 31.4 * mib, eta = 12),
            entries[2].key to LinkTransfer(entries[2].key, entries[2].name, entries[2].size, done = 48 * mib,
                state = LinkTransfer.State.Saved, message = "Saved in Received as Podcast episode 12.mp3"),
            "sent:a" to LinkTransfer("sent:a", "Trip photos.zip", 820 * mib, state = LinkTransfer.State.Waiting, outgoing = true,
                code = "K7MQ4XPA", message = "Waiting for the other phone to accept"),
            "sent:b" to LinkTransfer("sent:b", "Interview.wav", 96 * mib, done = 40 * mib, rate = 28.2 * mib, eta = 2, outgoing = true),
        )
        shoot("nearby-fast-transfer", LinkUi(address = "192.168.49.1", paired = true, entries = entries, transfers = transfers))
    }
}
