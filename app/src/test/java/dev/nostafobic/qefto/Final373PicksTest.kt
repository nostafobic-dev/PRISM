package dev.nostafobic.qefto

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.design.LiveBadge
import dev.nostafobic.qefto.design.LiveInk
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoStepSheet
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.StorageVolumeBuilder
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.time.Duration
import kotlin.math.abs

private inline fun <T> HubRuntime.use(block: (HubRuntime) -> T): T = try { block(this) } finally { close() }

/**
 * 2.1.0 (373), the owner's picks: the hub's one link that opens the others, its name there from the start, and the
 * shared clipboard on a phone that joined a hub.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Final373NameTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val lan = HubLan(InetAddress.getByName("192.168.1.20") as Inet4Address, 24, null)
    private val name = "http://qefto.local:31125"
    private val near = "http://192.168.1.23:31125"
    private val vpn = "http://100.101.7.9:31125"

    @Test fun theBestLinkComesFirstAndAMissingNameIsNotMentioned() {
        val all = hubLinks(HubSnapshot(urls = listOf(near, vpn), nameUrl = name, vpnUrls = setOf(vpn)), wifi = true)
        assertEquals(listOf(name, near, vpn), all.map { it.url })
        assertEquals("On this Wi-Fi", all[0].first)
        assertEquals("Address on this Wi-Fi. Use it if the name doesn't open", all[1].other)
        assertTrue(all[2].other.startsWith("Address on the VPN"))
        // No name: the address stands in its place, and nothing says that a name is missing.
        val plain = hubLinks(HubSnapshot(urls = listOf(near, vpn), vpnUrls = setOf(vpn)), wifi = false)
        assertEquals(listOf(near, vpn), plain.map { it.url })
        assertEquals("On this network", plain[0].first)
        assertFalse(plain.any { "name" in it.first || "name" in it.other })
        assertFalse(File("src/main/java/dev/nostafobic/qefto").walkTopDown().filter { it.extension == "kt" }.any { "get its name" in it.readText() })
        assertTrue(hubLinks(HubSnapshot(), wifi = true).isEmpty())
        // On a narrow page the port goes to the next line whole.
        assertEquals("http://qefto.local\u200B:31125", wrapPort(name))
    }

    /** It answered nobody for its first two seconds, while the page already showed the name. */
    @Test fun theNameAnswersAsSoonAsItIsSettled() {
        val port = DatagramSocket(0).use { it.localPort }
        NameResponder(null, port) { listOf(lan) }.use { responder ->
            assertFalse(responder.settled.value)
            responder.start()
            runBlocking { withTimeout(10_000) { responder.settled.first { it } } }
            assertEquals(HubName.NAME, responder.name)
            val asked = System.nanoTime()
            assertEquals("192.168.1.20", HubName.ask(HubName.NAME, 1_500, port, InetAddress.getByName("127.0.0.1")))
            assertTrue("answers at once", System.nanoTime() - asked < 1_400_000_000L)
        }
    }

    @Test fun aHubWithoutANameIsSettledToo() {
        val responder = NameResponder(null, DatagramSocket(0).use { it.localPort }) { emptyList() }
        responder.start(); responder.close()
        runBlocking { withTimeout(10_000) { responder.settled.first { it } } }
        assertNull(responder.name)
        // One in the tests, or on a phone without one, has nothing to wait for.
        HubRuntime(app, port = 0).use { assertTrue(it.nameSettled.value); assertNull(it.nameUrl) }
    }

    @Test fun theHubsStartWaitsForTheNameButNotForLong() = runBlocking {
        val settled = MutableStateFlow(false)
        val switch = MutableStateFlow(HubSwitch(HubTurn.Starting))
        val waiting = async { HubService.awaitName(settled, switch, 5_000) }
        delay(150); assertTrue("still starting", waiting.isActive)
        settled.value = true; withTimeout(1_000) { waiting.await() }
        // Stop while it waits, and a network where nothing answers.
        settled.value = false
        val stopped = async { HubService.awaitName(settled, switch, 5_000) }
        delay(50); switch.value = HubSwitch(HubTurn.Stopping); withTimeout(1_000) { stopped.await() }
        switch.value = HubSwitch(HubTurn.Starting)
        withTimeout(1_000) { HubService.awaitName(settled, switch, 100) }
    }

    /** A name is only offered with an address on the network it's told to. */
    @Test fun aVpnAloneDoesNotCarryTheName() {
        val port = DatagramSocket(0).use { it.localPort }
        HubRuntime(app, port = 31125, names = NameResponder(null, port) { listOf(lan) }).use { hub ->
            runBlocking { withTimeout(10_000) { hub.nameSettled.first { it } } }
            assertNull("no network", hub.nameUrl)
            hub.urls = listOf(vpn); hub.vpnUrls = setOf(vpn)
            assertNull(hub.nameUrl)
            hub.urls = listOf(near, vpn)
            assertEquals(name, hub.nameUrl)
        }
    }

    @Test fun theHubSaysThatItKeepsATextToSome() {
        assertTrue(HubRuntime(app, port = 0).use { it.state(it.access.host).getBoolean("clipTo") })
    }

    @Test fun aFoldersPlaceIsSaidAsPeopleKnowIt() {
        val names = mapOf("/storage/emulated/0" to "Phone storage", "/storage/1A2B-3C4D" to "SD card")
        val top = FolderList("", emptyList(), names)
        assertNull(top.up); assertEquals(0, top.depth)
        val phone = FolderList("/storage/emulated/0", emptyList(), names)
        assertEquals("", phone.up); assertEquals("Phone storage", phone.trail)
        val inside = FolderList("/storage/emulated/0/Movies/Trips", emptyList(), names)
        assertEquals("/storage/emulated/0/Movies", inside.up); assertEquals("Movies", inside.name(inside.up!!))
        assertEquals("Phone storage › Movies › Trips", inside.trail)
        assertEquals("SD card › DCIM", FolderList("/storage/1A2B-3C4D/DCIM", emptyList(), names).trail)
        assertTrue(top.depth < phone.depth && phone.depth < inside.depth)
    }

    @Test fun liveIsReadableInEveryTheme() {
        fun contrast(a: Color, b: Color): Float {
            val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (hi + 0.05f) / (lo + 0.05f)
        }
        QeftoLooks.all.forEach { look ->
            val p = look.palette
            listOf(p.surface, p.background).forEach { back ->
                val pill = (if (p.dark) LiveInk.FillOnDark else LiveInk.FillOnLight).compositeOver(back.compositeOver(p.background))
                val c = contrast(if (p.dark) LiveInk.OnDark else LiveInk.OnLight, pill)
                assertTrue("${look.name}: $c", c >= 4.5f)
            }
        }
        // Over a picture: the brightest one and the darkest.
        listOf(Color.White, Color.Black).forEach { assertTrue(contrast(LiveInk.OnDark, LiveInk.FillOnVideo.compositeOver(it)) >= 4.5f) }
    }
}

/** The clipboard as a joined phone uses it, over the hub's real HTTPS server. */
class Final373JoinedClipTest {
    private val access = HubAccess { 2_000_000L }
    private val board = HubBoard { 2_000_000L }

    @After fun forget() { PhoneSend.disconnect(); Sharing.reset() }

    /** What [HubRuntime] answers a phone about the clipboard; [picks] off is a hub from before 373. */
    private fun routes(picks: Boolean) = object : HubRoutes {
        override val access = this@Final373JoinedClipTest.access
        override val library = HubLibrary(java.nio.file.Files.createTempDirectory("hub").toFile(), access) { 2_000_000L }
        override val broadcast = BroadcastHub(access) { 2_000_000L }
        override fun state(peer: HubPeer) = obj("self" to peer.json(), "devices" to array(access.peers().map { it.json() }), "offers" to array(emptyList<Any>()),
            "clips" to board.json(peer.id)).apply { if (picks) put("clipTo", true) }
        override fun action(peer: HubPeer, data: org.json.JSONObject): org.json.JSONObject {
            when (data.getString("op")) {
                "clip" -> board.post(peer, data.getString("text"), data.optJSONArray("to")?.takeIf { picks }?.let { ids ->
                    HubBoard.targets(peer.id, (0 until ids.length()).map { ids.optString(it) }, access.peers()) })
                "clipRemove" -> board.remove(data.getString("id"), peer.id)
            }
            return obj("ok" to true)
        }
        override fun asset(name: String) = null
    }

    private suspend fun join(server: TestHub) {
        WatchTrust.install()
        val ca = WatchTrust.fingerprint(PhoneLink.parse(server.origin)!!.watch)
        val link = PhoneLink.parse(PhoneLink.of(server.origin, ca, access.issue("pair").code))!!
        PhoneSend.connect("Pixel", link, link.code!!)
        val state = withTimeout(10_000) { PhoneSend.state.first { it is PhoneSend.State.Connected || it is PhoneSend.State.Failed } }
        assertTrue("$state", state is PhoneSend.State.Connected)
    }

    private suspend fun firefox(): ShareDevice {
        access.pair("Firefox", access.issue("pair").code, "192.168.1.41")
        return withTimeout(10_000) { Sharing.devices.first { all -> all.any { it.name == "Firefox" } } }.first { it.name == "Firefox" }
    }

    @Test fun itSendsToOneDeviceAndTakesItBack() = runBlocking {
        TestHub(routes(picks = true)).use { server ->
            join(server); val fox = firefox()
            Sharing.postText("for the browser", SendTo(false, setOf(fox.id)))
            assertTrue("not on the hub phone", board.list("host").isEmpty())
            assertEquals(listOf("for the browser"), board.list(fox.id).map { it.text })
            val mine = Sharing.clips.value.single()
            assertEquals("to Firefox", mine.audience); assertEquals(Sharing.me, mine.from)
            Sharing.postText("for all")
            assertEquals(listOf("for all"), board.list("host").map { it.text })
            Sharing.removeText(mine.id)
            assertEquals(listOf("for all"), board.list().map { it.text })
            assertEquals(listOf("for all"), Sharing.clips.value.map { it.text })
            // What another device sent isn't this phone's to remove.
            val theirs = board.post(access.host, "from the hub phone")
            assertNotNull(runCatching { Sharing.removeText(theirs.id) }.exceptionOrNull())
            assertEquals(2, board.list().size)
        }
    }

    /** A hub on an older Qefto would show it to everyone, so nothing leaves the phone; Everyone still works. */
    @Test fun anOlderHubIsNeverSentATextForSome() = runBlocking {
        TestHub(routes(picks = false)).use { server ->
            join(server); val fox = firefox()
            val said = runCatching { Sharing.postText("private", SendTo(false, setOf(fox.id))) }.exceptionOrNull()
            assertEquals(OLD_CLIPBOARD, said?.message)
            assertTrue(board.list().isEmpty())
            Sharing.postText("for all"); assertEquals("for all", board.list().single().text)
        }
    }
}

/**
 * The same picks on screen, and the motions of "Other places: All of them" read frame by frame: nothing on the way may
 * jump. Pictures: app/build/screenshots/373-pick-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final373PicksTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val name = "http://qefto.local:31125"
    private val near = "http://192.168.1.23:31125"
    private val vpn = "http://100.101.7.9:31125"

    @After fun forget() { Sharing.reset() }

    @Suppress("UNCHECKED_CAST")
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        return global.getMethod("getWindowViews").invoke(global.getMethod("getInstance").invoke(null)) as List<View>
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val root = windows().last { it.width > 0 && it.height > 0 }
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "373-pick-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())
    /** What a tap changes is composed from the next frame on. */
    private fun apply() = compose.runOnUiThread { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
    private fun tap(node: SemanticsNodeInteraction) { node.performSemanticsAction(SemanticsActions.OnClick); apply(); compose.mainClock.advanceTimeByFrame() }
    private fun box(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot
    private fun dp(px: Float) = px / compose.activity.resources.displayMetrics.density

    /** Lets work on other threads finish while the screen's clock steps along. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { Thread.sleep(40); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40)); compose.mainClock.advanceTimeBy(40) }
        compose.waitForIdle()
    }

    private fun page(look: () -> String = { "dark" }, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look())) {
                androidx.compose.runtime.CompositionLocalProvider(LocalToast provides ToastState()) {
                    Box(Modifier.fillMaxSize().qeftoField().padding(QeftoSpace.l)) { content() }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
    }

    /** [read] in dp, frame by frame; no step may be longer than [most], and it has to move ([moves]) or stay. */
    private fun glides(what: String, most: Float = 26f, frames: Int = 70, read: () -> Float) {
        val seen = buildList { add(dp(read())); repeat(frames) { compose.mainClock.advanceTimeByFrame(); add(dp(read())) } }
        val steps = seen.zipWithNext { a, b -> abs(b - a) }
        assertTrue("$what moves: $seen", abs(seen.last() - seen.first()) > 4f)
        assertTrue("$what jumps ${steps.max()} of ${abs(seen.last() - seen.first())}: $seen", steps.max() <= maxOf(most, abs(seen.last() - seen.first()) * 0.3f))
        assertTrue("$what ends at rest: ${seen.takeLast(6)}", steps.takeLast(5).max() < 0.6f)
    }

    // --- 2. The hub's link --------------------------------------------------------------------------------------------

    @Test fun oneLinkOpensTheOthersRightThere() {
        var look by mutableStateOf("dark")
        var shown by mutableStateOf(HubSnapshot(running = true, urls = listOf(near, vpn), nameUrl = name, vpnUrls = setOf(vpn)))
        page({ look }) {
            Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                HubLinks(hubLinks(shown, wifi = true))
                QeftoText("Below", Modifier.testTag("below"))
            }
        }
        assertTrue(shows("On this Wi-Fi · 2 more")); assertFalse(shows("192.168.1.23")); assertFalse(shows("100.101.7.9"))
        val words = compose.onNode(hasContentDescription(name, substring = true) and SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
        assertEquals("Collapsed", words.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        shoot("links-1-one")
        tap(words)
        glides("what's under the links") { box(compose.onNodeWithTag("below")).top }
        assertTrue(shows("Use it if the name doesn't open")); assertTrue(shows("On the VPN") || shows("Address on the VPN"))
        assertEquals("Expanded", words.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        shoot("links-2-all")
        // 2.2.1: every link has its own copy button, big enough for a finger, and none a QR code.
        val copies = listOf(name, near, vpn).map { compose.onNode(hasContentDescription("Copy $it")) }
        copies.forEach { assertTrue("${box(it)}", dp(box(it).height) >= 47.5f && dp(box(it).width) >= 47.5f) }
        assertEquals(0, compose.onAllNodes(hasContentDescription("QR code", substring = true)).fetchSemanticsNodes().size)
        fun copied() = compose.activity.getSystemService(android.content.ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString()
        listOf(name, near).forEachIndexed { i, url -> tap(copies[i]); assertEquals(url, copied()) }
        compose.runOnUiThread { look = "linen" }; apply()
        compose.mainClock.advanceTimeBy(1_500); shoot("links-3-linen")
        tap(words); compose.mainClock.advanceTimeBy(1_200)
        assertFalse(shows("Use it if the name doesn't open"))
        // Only an address: it stands there alone, a tap copies it, and there's nothing to open.
        compose.runOnUiThread { shown = HubSnapshot(running = true, urls = listOf(near)) }; apply()
        compose.mainClock.advanceTimeBy(1_200)
        assertTrue(shows("On this Wi-Fi")); assertFalse(shows("more"))
        shoot("links-4-address")
        tap(compose.onNode(hasContentDescription(near, substring = true) and hasClickAction() and !hasContentDescription("Copy", substring = true)))
        assertEquals(near, copied())
    }

    /** A small phone with the largest text: nothing is cut, and the port wraps whole. */
    @Test fun theLinksFitANarrowPageWithLargeText() {
        page({ "light" }) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 2f)) {
                Box(Modifier.padding(end = 90.dp)) { HubLinks(hubLinks(HubSnapshot(urls = listOf(near, vpn), nameUrl = name, vpnUrls = setOf(vpn)), wifi = true)) }
            }
        }
        tap(compose.onNode(hasContentDescription(name, substring = true) and SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)))
        compose.mainClock.advanceTimeBy(1_500)
        shoot("links-5-large-text")
        val copy = box(compose.onNode(hasContentDescription("Copy $vpn")))
        assertTrue("$copy", dp(copy.width) >= 47.5f && dp(copy.height) >= 47.5f)
    }

    // --- 5. Change folder ---------------------------------------------------------------------------------------------

    @Test fun theSaveLocationSlidesAndGoesBackUp() {
        val app = compose.activity
        ShadowEnvironment.addExternalDir("phone")
        val top = android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }.canonicalFile
        shadowOf(app.getSystemService(android.os.storage.StorageManager::class.java)).addStorageVolume(
            StorageVolumeBuilder("primary", top, "Internal", android.os.Process.myUserHandle(), "mounted").setIsPrimary(true).build())
        shadowOf(app.getSystemService(android.app.AppOpsManager::class.java))
            .setMode("android:manage_external_storage", android.os.Process.myUid(), app.packageName, android.app.AppOpsManager.MODE_ALLOWED)
        assertTrue(GrabFiles.sharedGranted)
        val chosen = mutableListOf<Destination>()
        File(top, "Movies/Trips").mkdirs(); File(top, "Music").mkdirs(); File(top, ".hidden").mkdirs()
        page { DestinationDialog(Destination(), {}, { chosen += it }) }
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue(shows("Save location"))
        shoot("folder-1-choices")
        val title = { t: String -> compose.onNode(hasText(t) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)) }
        val rest = box(title("Save location")).left
        tap(compose.onNode(hasText("Custom path") and hasClickAction()))
        // The list is read first, then the page changes once.
        val end = System.currentTimeMillis() + 5_000
        while (compose.onAllNodes(hasText("Use folder")).fetchSemanticsNodes().isEmpty() && System.currentTimeMillis() < end) {
            Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeByFrame()
        }
        val from = box(title("Custom path")).left
        assertTrue("it comes in from the right: $from, rests at $rest", from > rest + 30)
        glides("the title") { box(title("Custom path")).left }
        assertEquals(rest, box(title("Custom path")).left, 2f)
        assertFalse("one page only", shows("Downloads / Qefto"))
        assertTrue(shows("Phone storage"))
        shoot("folder-2-storages")
        tap(compose.onNode(hasText("Phone storage") and hasClickAction())); settle(1_600)
        assertTrue(shows("Back to all storage")); assertTrue(shows("In Phone storage")); assertTrue(shows("Music")); assertFalse(shows(".hidden"))
        assertTrue("a storage's top gets its own folder", shows("Saves in a new Qefto folder here"))
        shoot("folder-3-phone")
        // The pop-up's top glides as the shorter list comes in, with the title on it.
        tap(compose.onNode(hasText("Movies") and hasClickAction()))
        val high = box(title("Custom path")).top
        val seen = mutableListOf(high)
        val until = System.currentTimeMillis() + 2_500
        while (System.currentTimeMillis() < until) { Thread.sleep(4); shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeByFrame(); seen += box(title("Custom path")).top }
        assertTrue("$seen", dp(seen.last() - high) > 40f)
        assertTrue("the top jumps: ${seen.map { dp(it) }.distinct()}", seen.zipWithNext { a, b -> abs(dp(b - a)) }.max() < 36f)
        assertTrue(shows("Back to Phone storage")); assertTrue(shows("In Phone storage › Movies")); assertTrue(shows("Trips"))
        assertFalse(shows("Saves in a new Qefto folder here"))
        shoot("folder-4-movies")
        tap(compose.onNode(hasText("Trips") and hasClickAction())); settle(1_600)
        assertTrue(shows("Back to Movies")); assertTrue(shows("No folders in here"))
        shoot("folder-5-empty")
        tap(compose.onNode(hasText("Back to Movies") and hasClickAction())); settle(1_600)
        assertTrue("the path follows", shows("${top.path}/Movies")); assertTrue(shows("Trips"))
        tap(button("Use folder")); settle(1_000)
        assertEquals(File(top, "Movies").path, chosen.single().path)
        tap(button("Back")); compose.mainClock.advanceTimeBy(1_500)
        assertTrue(shows("Downloads / Qefto")); assertFalse(shows("Use folder"))
    }

    // --- Other places -------------------------------------------------------------------------------------------------

    @Test fun errorsUnfoldAndFoldAwayWithTheirGap() {
        var wrong by mutableStateOf("")
        fun say(text: String) { compose.runOnUiThread { wrong = text }; apply() }
        page {
            Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                NoteUnder(wrong) { QeftoText("Field") }
                QeftoText("Button", Modifier.testTag("button"))
            }
        }
        val closed = box(compose.onNodeWithTag("button")).top
        say("That code is wrong.")
        glides("the button under an error") { box(compose.onNodeWithTag("button")).top }
        assertTrue(shows("That code is wrong."))
        say("")
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
        assertTrue("it keeps its words while it goes", shows("That code is wrong."))
        glides("the button as the error goes") { box(compose.onNodeWithTag("button")).top }
        assertFalse(shows("That code is wrong."))
        assertEquals("no gap is left", closed, box(compose.onNodeWithTag("button")).top, 0.5f)
    }

    @Test fun theSafesWaysSlideAndTheErrorGoesWithIt() {
        page({ "jade" }) { QeftoPage { SafeGate(Cloud.get(compose.activity), SafePhase.Locked("Wrong passphrase.")) } }
        val pin = shows("Enter the Safe's PIN")
        val (here, there) = if (pin) "PIN" to "password" else "password" to "PIN"
        assertTrue(shows("Wrong $here."))
        shoot("safe-1")
        tap(button("Use $there instead"))
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
        assertTrue("both while one takes the other's place", shows("Enter the Safe's $here") && shows("Enter the Safe's $there"))
        compose.mainClock.advanceTimeBy(80); shoot("safe-2-on-the-way")
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue(shows("Enter the Safe's $there")); assertFalse(shows("Enter the Safe's $here"))
        assertFalse("nobody has typed a $there yet", shows("Wrong"))
        tap(button("Recovery key"))
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue(shows("Enter the Safe's recovery key")); assertTrue(shows("Use the $there") || shows("Use the $here"))
        shoot("safe-3-recovery")
    }

    @Test fun thePrivacyPolicySlidesInAndTheRowAboveStays() {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoTheme(look = QeftoLooks.of("dark")) { PrivacyAgreement(onAgree = {}, onDecline = {}, leaving = false, onGone = {}) } }
        compose.mainClock.advanceTimeBy(1_500)
        fun at(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot
        val top = at("Before you start"); assertTrue("$top", top.x > 0 && top.y > 0)
        tap(button("Read the full policy"))
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        assertTrue("both while one takes the other's place", shows("Before you start") && shows("Privacy policy"))
        glides("the full policy, from the right") { at("Privacy policy").x }
        compose.mainClock.advanceTimeBy(60); shoot("privacy-on-the-way")
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals("the page stands where the short one stood", top, at("Privacy policy"))
        assertFalse(shows("Before you start"))
        tap(button("Short version")); compose.mainClock.advanceTimeBy(1_500)
        assertEquals(top, at("Before you start")); assertFalse(shows("Short version"))
    }

    /** After 373 (the owner: "fix the privacy page for TalkBack"): the page was one button with all its words in it. */
    @Test fun talkBackReadsThePrivacyPageLineByLine() {
        var under = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { under++ })
                    PrivacyAgreement(onAgree = {}, onDecline = {}, leaving = false, onGone = {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val policy = PrivacyPolicy.text(compose.activity)
        fun alone(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().config.also {
            assertEquals("$text is read by itself", listOf(text), it[SemanticsProperties.Text].map { t -> t.text })
            assertFalse("$text is no button", SemanticsActions.OnClick in it)
        }
        fun headings() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].single().text }
        alone("Before you start"); PrivacyPolicy.summary(policy).forEach { alone(it) }
        assertEquals(listOf("Before you start"), headings())
        // It still takes every touch where it has no button.
        compose.onNodeWithText("Before you start").performTouchInput { click() }
        compose.mainClock.advanceTimeBy(500); assertEquals("nothing under the page is reached", 0, under)
        tap(button("Read the full policy")); compose.mainClock.advanceTimeBy(1_500)
        val sections = policy.lines().filter { it.startsWith("## ") }.map { PrivacyPolicy.clean(it.removePrefix("## ")) }
        assertTrue("$sections", sections.size > 3)
        assertEquals("the title and every section", listOf("Privacy policy") + sections, headings())
    }

    /** After 373 (the owner: "fix the welcome tour and app lock too"): the same for the tour, whose dots say the slide. */
    @Test fun talkBackReadsTheTourSlideBySlide() {
        var under = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Box(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().clickable { under++ }); WelcomeTour {} }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        fun alone(text: String) = compose.onNodeWithText(text, substring = true).fetchSemanticsNode().config.let {
            assertEquals("$text is read by itself", 1, it[SemanticsProperties.Text].size)
            assertFalse("$text is no button", SemanticsActions.OnClick in it)
        }
        alone("Welcome to Qefto"); alone("One app with four sides")
        val place = compose.onNode(hasContentDescription("Welcome to Qefto, page 1 of 5")).fetchSemanticsNode()
        assertTrue("said as it changes", SemanticsProperties.LiveRegion in place.config)
        compose.onNodeWithText("One app with four sides", substring = true).performTouchInput { click() }
        compose.mainClock.advanceTimeBy(500); assertEquals("nothing under the tour is reached", 0, under)
        tap(button("Next")); compose.mainClock.advanceTimeBy(1_500)
        alone("Paste a link"); compose.onNode(hasContentDescription("Media, page 2 of 5")).assertExists()
        // A swipe still turns the slides.
        compose.onNodeWithText("Paste a link", substring = true).performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(1_500); compose.onNode(hasContentDescription("Hub, page 3 of 5")).assertExists()
    }

    /** The same for the app lock, which still lets nothing through. */
    @Test fun talkBackReadsTheAppLockLineByLine() {
        val app = compose.activity
        var under = 0
        // A phone with a screen lock: without one the cover's own check passes at once.
        shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true)
        app.getSharedPreferences("qefto.lock", android.content.Context.MODE_PRIVATE).edit().putBoolean("on", true).commit()
        try {
            AppLock.processStarted(app, false); assertTrue(AppLock.locked.value)
            compose.mainClock.autoAdvance = false
            compose.setContent { AppLockGate { QeftoTheme(look = QeftoLooks.of("dark")) { Box(Modifier.fillMaxSize().clickable { under++ }) { QeftoText("Private") } } } }
            compose.mainClock.advanceTimeBy(1_500)
            val title = compose.onNodeWithText("Qefto is locked").fetchSemanticsNode().config
            assertEquals(listOf("Qefto is locked"), title[SemanticsProperties.Text].map { it.text })
            assertTrue(SemanticsProperties.Heading in title); assertFalse(SemanticsActions.OnClick in title)
            assertTrue(SemanticsActions.OnClick in button("Unlock").fetchSemanticsNode().config)
            assertFalse("what's covered isn't read", shows("Private"))
            compose.onNodeWithText("Qefto is locked").performTouchInput { click() }
            compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(20f, 20f)) }
            compose.onRoot().performTouchInput { swipeUp() }
            compose.mainClock.advanceTimeBy(500); assertEquals("nothing under the lock is reached", 0, under)
        } finally { AppLock.set(app, false) }
    }

    @Test fun aSheetOfStepsGlidesToItsNewHeight() {
        var step by mutableStateOf(0)
        page {
            QeftoStepSheet({}, step, title = { "Step $it" }, actions = { dev.nostafobic.qefto.design.GlassButton("Next $it", { step = 1 - step }) }, forward = { a, b -> b > a }) { s ->
                Box(Modifier.fillMaxWidth().padding(vertical = if (s == 0) 20.dp else 120.dp)) { QeftoText("Body $s") }
            }
        }
        val low = box(compose.onNodeWithText("Step 0")).top
        val foot = box(compose.onNodeWithText("Next 0")).top
        tap(button("Next 0"))
        glides("the pop-up's title") { box(compose.onNodeWithText("Step 1")).top }
        assertTrue("taller now", box(compose.onNodeWithText("Step 1")).top < low - 100)
        assertEquals("its buttons stay at the bottom", foot, box(compose.onNodeWithText("Next 1")).top, 1f)
        assertFalse(shows("Body 0"))
        tap(button("Next 1")); compose.mainClock.advanceTimeBy(1_500)
        assertEquals(low, box(compose.onNodeWithText("Step 0")).top, 1f)
    }

    // --- 3 and 4 ------------------------------------------------------------------------------------------------------

    @Test fun theLiveBadgeOnAllThemes() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column(Modifier.fillMaxSize().background(Color.Black), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                QeftoLooks.all.chunked(3).forEach { row ->
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { look -> QeftoTheme(look = look) {
                            Column(Modifier.weight(1f).background(QeftoColors.Background).padding(6.dp).background(QeftoColors.Surface).padding(8.dp)) {
                                QeftoText(look.name, style = Qefto.type.caption, color = QeftoColors.White); LiveBadge()
                            }
                        } }
                    }
                }
                Box(Modifier.fillMaxWidth().background(Color.White).padding(8.dp)) { LiveBadge(onVideo = true) }
            }
        }
        compose.mainClock.advanceTimeBy(700)
        shoot("live-every-theme")
    }

    @Test fun aJoinedPhonesClipboard() {
        var wants: Pair<String, SendTo>? = null
        val clips = listOf(RoomClip("1", "me", "Pixel", "https://example.org/mine", "to Firefox"), RoomClip("2", "host", "Rahim's phone", "See you at 8", "only to you"))
        val removed = mutableListOf<String>()
        page({ "linen" }) { ClipboardPage(clips, "me", { text, to -> wants = text to to; true }) { removed += it } }
        assertTrue(shows("Send to")); assertTrue(shows("From this phone · to Firefox")); assertTrue(shows("From Rahim's phone · only to you"))
        shoot("joined-clipboard")
        // Only its own text can be taken back.
        val remove = compose.onAllNodes(hasText("Remove") and hasClickAction())
        assertEquals(1, remove.fetchSemanticsNodes().size)
        tap(remove[0]); compose.mainClock.advanceTimeBy(300); assertEquals(listOf("1"), removed)
        button("Send").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("hello"); compose.mainClock.advanceTimeBy(300)
        button("Send").performClick(); compose.mainClock.advanceTimeBy(600)
        assertEquals("hello", wants?.first); assertTrue(wants!!.second.everyone)
        assertFalse("the field is empty again", shows("hello"))
    }
}
