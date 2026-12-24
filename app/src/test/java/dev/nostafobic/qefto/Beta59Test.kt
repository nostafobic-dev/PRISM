package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.TopBanner
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import kotlin.random.Random

private suspend fun <T> until(flow: StateFlow<T>, check: (T) -> Boolean): T = withTimeout(20_000) { flow.first(check) }

/**
 * beta59 (owner): one phone runs the hub, the others join it once, and then anyone sends to anyone: one device or
 * several, through the hub phone, with live progress and declines; the hub phone shares its files without copying.
 */
class Beta59SharingTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 3_000_000L
    private val access = HubAccess { time }

    @After fun forget() { PhoneSend.disconnect(); Sharing.hosting(null); Sharing.reset() }

    private suspend fun join(server: TestHub) {
        WatchTrust.install()
        val ca = WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch)
        PhoneSend.connect("Pixel", PhoneLink.parse(PhoneLink.of(server.origin, ca, access.issue("pair").code))!!, access.peek("pair")!!.code)
        val state = withTimeout(10_000) { PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed } }
        assertTrue("$state", state is PhoneSend.State.Connected)
    }

    @Test fun aJoinedPhoneReceivesFromTheHubPhone() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            val saved = temp.newFolder()
            Sharing.inbox = temp.newFolder()
            Sharing.save = { file, name -> file.copyTo(File(saved, name)); name }
            join(server)
            until(Sharing.devices) { list -> list.any { it.host } }
            val phone = access.peers().first { it.id != "host" }
            // The hub phone offers a file where it is (nothing copied).
            val source = temp.newFile("song.mp3").apply { writeBytes(Random(3).nextBytes(1_300_000)) }
            val offer = library.offer(access.host, phone.id, "song.mp3", "audio/mpeg", source.length(), "", null,
                HubItem(id(), "song.mp3", "audio/mpeg", source, ""))
            until(Sharing.incoming) { list -> list.any { it.id == offer.id && it.phase == Sharing.InPhase.Asking } }
            // The notice names the hub phone plainly.
            assertEquals("Hub phone", senderName(incomingRequests(Sharing.incoming.value).single().from, "QEFTO phone"))
            assertEquals(1, Sharing.answer(listOf(offer.id), true))
            val row = until(Sharing.incoming) { list -> list.any { it.id == offer.id && it.phase == Sharing.InPhase.Saved } }.first { it.id == offer.id }
            assertEquals("song.mp3", row.savedAs)
            assertArrayEquals(source.readBytes(), File(saved, "song.mp3").readBytes())
            // The sender learns it arrived; the hub phone's own file stays.
            assertTrue(offer.collected)
            assertEquals(source.length(), offer.fetched)
            assertTrue(source.exists())
        }
    }

    @Test fun aJoinedPhoneSendsToAnyoneThroughTheHub() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            join(server)
            val laptop = access.session(access.pair("Laptop", access.issue("pair").code, "10.0.0.8"))
            val tablet = access.session(access.pair("Tablet", access.issue("pair").code, "10.0.0.9", app = true))
            val devices = until(Sharing.devices) { it.size == 3 }
            assertEquals(setOf(true), devices.filter { it.id != laptop.id }.map { it.app }.toSet())
            assertFalse(devices.first { it.id == laptop.id }.app)
            // The laptop and the tablet say yes; the hub phone says no.
            val answers = launch(Dispatchers.IO) {
                while (true) {
                    library.waitingFor(laptop.id).forEach { runCatching { library.accept(it.id, laptop.id) } }
                    library.waitingFor(tablet.id).forEach { runCatching { library.accept(it.id, tablet.id) } }
                    library.waitingFor("host").forEach { runCatching { library.decline(it.id, "host") } }
                    delay(50)
                }
            }
            val bytes = Random(9).nextBytes(1024 * 1024 + 77)
            val file = temp.newFile("clip.mp4").apply { writeBytes(bytes) }
            Sharing.send(listOf(ShareFile("clip.mp4", file.length(), "video/mp4") { file }), devices)
            // A browser saves it when it likes (371: the sender waits for that too); a QEFTO phone takes it at once.
            val rows = until(Sharing.outgoing) { list ->
                list.any { it.to.id == laptop.id && it.phase == Sharing.Phase.Ready } &&
                    list.any { it.to.id == tablet.id && it.phase == Sharing.Phase.Delivering } &&
                    list.any { it.to.host && it.phase == Sharing.Phase.Declined }
            }
            val toTablet = library.offered(tablet.id).single()
            assertArrayEquals(bytes, toTablet.file.readBytes())
            library.collected(toTablet.id, tablet.id)
            until(Sharing.outgoing) { list -> list.first { it.to.id == tablet.id }.phase == Sharing.Phase.Done }
            // The copy the hub kept only to pass it on is gone.
            assertFalse(toTablet.file.exists())
            answers.cancel()
        }
    }

    @Test fun stoppingTakesTheOfferBack() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        TestHub(transferRoutes(access, library) { time }).use { server ->
            join(server)
            val host = until(Sharing.devices) { list -> list.any { it.host } }.first { it.host }
            val file = temp.newFile("big.bin").apply { writeBytes(ByteArray(4096)) }
            Sharing.send(listOf(ShareFile("big.bin", file.length(), "application/octet-stream") { file }), listOf(host))
            val asking = until(Sharing.outgoing) { list -> list.any { it.phase == Sharing.Phase.Asking } }.single()
            Sharing.stop(asking.batch)
            assertEquals(Sharing.Phase.Stopped, Sharing.outgoing.value.single().phase)
            withTimeout(10_000) { while (library.offered("host").single().status != "declined") delay(50) }
        }
    }

    @Test fun theHubPhoneSharesItsFilesWhereTheyAre() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val phone = access.session(access.pair("Pixel", access.issue("pair").code, "10.0.0.2", app = true))
        Sharing.hosting(HostRoom(access, library))
        val device = until(Sharing.devices) { list -> list.any { it.id == phone.id } }.first { it.id == phone.id }
        val file = temp.newFile("movie.mkv").apply { writeBytes(ByteArray(10_000) { it.toByte() }) }
        Sharing.send(listOf(ShareFile("movie.mkv", file.length(), "video/x-matroska") { file }), listOf(device))
        val offer = withTimeout(10_000) { var o: FileOffer? = null; while (o == null) { o = library.offered(phone.id).firstOrNull(); delay(50) }; o }
        // Not copied: the offer reads the file itself, and ending it never deletes it.
        assertTrue(offer.existing)
        assertEquals(file, offer.file)
        library.accept(offer.id, phone.id)
        until(Sharing.outgoing) { list -> list.single().phase == Sharing.Phase.Delivering }
        offer.fetchedTo(5_000)
        until(Sharing.outgoing) { list -> list.single().done == 5_000L }
        library.collected(offer.id, phone.id)
        until(Sharing.outgoing) { list -> list.single().phase == Sharing.Phase.Done }
        assertTrue(file.exists())

        // And files sent to the hub phone wait for its yes.
        val incoming = library.offer(phone, "host", "notes.pdf", "application/pdf", 4, "", null)
        until(Sharing.incoming) { list -> list.any { it.id == incoming.id && it.phase == Sharing.InPhase.Asking } }
        assertEquals(1, incomingRequests(Sharing.incoming.value).size)
        Sharing.answer(listOf(incoming.id), true)
        withTimeout(10_000) { while (incoming.status != "accepted") delay(50) }
        assertTrue(incoming.auto)
    }

    @Test fun offersSayHowFarTheRecipientReadThem() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val phone = access.session(access.pair("Pixel", access.issue("pair").code, "10.0.0.2", app = true))
        val source = temp.newFile("a.bin").apply { writeBytes(ByteArray(3000)) }
        val offer = library.offer(access.host, phone.id, "a.bin", "", 3000, "", null, HubItem(id(), "a.bin", "", source, ""))
        library.accept(offer.id, phone.id)
        Fetched(source) { from, to -> offer.fetched(from, to) }.use { input -> input.read(ByteArray(1000)) }
        assertEquals(1000L, offer.json().getLong("fetched"))
        assertFalse(offer.json().getBoolean("delivered"))
        library.collected(offer.id, phone.id)
        assertTrue(offer.json().getBoolean("delivered"))
        assertTrue(source.exists())
    }
}

/** beta59's screens. Pictures: app/build/screenshots/beta59-*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta59Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()

    @After fun forget() {
        HubService.current.value?.close(); HubService.current.value = null
        Sharing.hosting(null); Sharing.reset()
    }

    @Test fun theNoticeSlidesDownFromTheTop() {
        val request = IncomingRequest("p1", "Pixel 8", listOf(
            Sharing.Incoming("1", "Screenrecorder-2026-12-05-16-54-07-434.mp4", "video/mp4", 3_355_443, "p1", "Pixel 8", Sharing.InPhase.Asking),
            Sharing.Incoming("2", "Holiday.jpg", "image/jpeg", 2_100_000, "p1", "Pixel 8", Sharing.InPhase.Asking)))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    Column(Modifier.padding(top = 140.dp, start = QeftoSpace.l, end = QeftoSpace.l)) {
                        GlassPanel { SectionTitle("Files", "Whatever you were doing goes on underneath."); Note("The notice doesn't cover the middle of the screen.") }
                    }
                    TopBanner("p1", R.drawable.ic_download, "Receive 2 files?", "Pixel 8 wants to send you these", onLater = {}) {
                        IncomingRequestContent(request, accept = {}, decline = {})
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Accept").assertExists()
        shoot("beta59-notice")
    }

    /** A hub phone with two devices in its room. */
    private fun hosting(): HubRuntime {
        val runtime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0)
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val ca = HubTls.certificate(pair, pair, null, emptySet())
        runtime.tls = HubTls(ca, ca, SSLContext.getDefault())
        runtime.urls = listOf("https://192.168.1.23:7743")
        runtime.access.pair("Pixel 8", runtime.access.issue("pair").code, "192.168.1.40", app = true)
        runtime.access.pair("Laptop", runtime.access.issue("pair").code, "192.168.1.41")
        HubService.current.value = runtime
        Sharing.hosting(HostRoom(runtime.access, runtime.library))
        return runtime
    }

    private fun app(destination: Destination) {
        compose.setContent { QeftoApp(GrabStore.get(compose.activity), Incoming(), {}, destination) }
    }

    /** Lets the room's background work run for real while the screen's clock steps along. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { Thread.sleep(100); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
    }

    @Test fun theHubTabHasStatusConnectAndDevices() {
        hosting()
        compose.mainClock.autoAdvance = false
        app(Destination.Hub)
        settle(2_500)
        compose.onNodeWithText("Hub is running").assertExists()
        compose.onNodeWithText("Pairing code").assertExists()
        compose.onNodeWithText("Pixel 8").assertExists()
        shoot("beta59-hub")
        // The top bar's mark says the hub is on (its label is read out as such).
        compose.onNodeWithContentDescription("The hub is on", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test fun theHubTabJoinsAnotherHubWhenOff() {
        compose.mainClock.autoAdvance = false
        app(Destination.Hub)
        settle(800)
        compose.onNodeWithText("Join a hub").assertExists()
        // The checkup's E7 (N-367): the name and the code unfold when wanted.
        compose.onNodeWithText("Pairing code").assertDoesNotExist()
        compose.onNodeWithText("Type it instead").performClick()
        settle(800)
        compose.onNodeWithText("Pairing code").assertExists()
        shoot("beta59-hub-join")
    }

    @Test fun sendShowsWhoAndLiveProgress() = runBlocking<Unit> {
        val runtime = hosting()
        val library = runtime.library
        val devices = until(Sharing.devices) { it.size == 2 }
        val pixel = devices.first { it.app }; val laptop = devices.first { !it.app }
        val holiday = temp.newFile("Holiday.mp4").apply { writeBytes(ByteArray(48_000)) }
        val notes = temp.newFile("Notes.pdf").apply { writeBytes(ByteArray(9_000)) }
        Sharing.send(listOf(ShareFile("Holiday.mp4", holiday.length(), "video/mp4") { holiday }), listOf(pixel, laptop))
        Sharing.send(listOf(ShareFile("Notes.pdf", notes.length(), "application/pdf") { notes }), listOf(pixel))
        withTimeout(10_000) { while (library.offered(pixel.id).size < 2 || library.offered(laptop.id).isEmpty()) delay(50) }
        val toPixel = library.offered(pixel.id).first { it.name == "Holiday.mp4" }
        library.accept(toPixel.id, pixel.id); toPixel.fetchedTo(19_000)
        library.decline(library.offered(laptop.id).single().id, laptop.id)
        until(Sharing.outgoing) { list -> list.any { it.phase == Sharing.Phase.Delivering } && list.any { it.phase == Sharing.Phase.Declined } }
        compose.mainClock.autoAdvance = false
        app(Destination.HubShare)
        settle(2_000)
        // 2.1.1 (N-407): a card for each send, with its own bar for each device.
        compose.onNodeWithText("Holiday.mp4").assertExists(); compose.onNodeWithText("Notes.pdf").assertExists()
        compose.onNodeWithText("To ${pixel.name} and ${laptop.name}").assertExists()
        compose.onNodeWithText("${laptop.name} declined").assertExists()
        compose.onNodeWithText("Images").assertExists()
        shoot("beta59-send")
    }

    @Test fun receiveListsWhatCameInWithPlus() = runBlocking<Unit> {
        val runtime = hosting()
        val library = runtime.library
        val pixel = runtime.access.peers().first { it.app && it.id != "host" }
        val song = library.offer(pixel, "host", "Song.mp3", "audio/mpeg", 4 * 1024 * 1024, "", null)
        library.accept(song.id, "host")
        library.chunk(song.id, pixel.id, 0, ByteArray(1024 * 1024))
        until(Sharing.incoming) { it.size == 1 }
        compose.mainClock.autoAdvance = false
        app(Destination.HubShare)
        settle(1_500)
        compose.onNodeWithText("Receive").performClick()
        settle(1_500)
        compose.onNodeWithText("Song.mp3").assertExists()
        // A new file while the list is open: the notice slides down over the top of the page.
        library.offer(pixel, "host", "Beach.jpg", "image/jpeg", 2_400_000, "", null)
        settle(2_500)
        // beta98: the compact notice: who sends what, with Decline and Accept at its side.
        compose.onNodeWithText("sends a file", substring = true).assertExists()
        // rc7: Accept and Decline are the card's green and red round buttons, named for TalkBack (the list has its own).
        org.junit.Assert.assertTrue("Accept on the notice at the top",
            compose.onAllNodesWithContentDescription("Accept").fetchSemanticsNodes().any { it.boundsInRoot.top < 400f })
        org.junit.Assert.assertTrue("Decline on the notice", compose.onAllNodesWithContentDescription("Decline").fetchSemanticsNodes().any { it.boundsInRoot.top < 400f })
        // 2.1.1 (N-407): offered by the same phone while the song still comes in, without a send's own tag: one card.
        compose.onNodeWithText("2 files").assertExists()
        shoot("beta59-receive")
        // Put off (swiped aside, for later; rc8: the card only swipes sideways, so an upward swipe left it to its 3 s
        // timer), it leaves nothing behind: the top bar under where it was answers at once.
        compose.onNodeWithText("sends a file", substring = true).performTouchInput { swipe(center, androidx.compose.ui.geometry.Offset(centerX + 600f, centerY), 250) }
        settle(800)
        compose.onNodeWithText("sends a file", substring = true).assertDoesNotExist()
        // 2.0.1 part 2: the Hub mark says what the hub is doing; here Song.mp3 is still coming in.
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Receiving", substring = true) and
            androidx.compose.ui.test.hasContentDescription("of the files", substring = true), useUnmergedTree = true).performClick()
        settle(1_000)
        // 2.1.1 (N-407): while files are on their way it opens Transfers.
        org.junit.Assert.assertTrue(compose.onAllNodesWithText("Transfers").fetchSemanticsNodes().isNotEmpty()); compose.onNodeWithText("Receiving").assertExists()
    }

    @Test fun broadcastHasGoLiveAndWatch() {
        compose.mainClock.autoAdvance = false
        app(Destination.HubBroadcast)
        settle(800)
        compose.onNodeWithText("Go live").assertExists()
        compose.onNodeWithText("Watch").performClick()
        settle(800)
        compose.onNodeWithText("Connect to a hub first").assertExists()
        shoot("beta59-watch")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(folder, "$name.png").length() > 0)
    }
}
