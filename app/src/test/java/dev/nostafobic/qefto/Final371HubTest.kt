package dev.nostafobic.qefto

import android.app.Application
import android.app.Notification
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.SavedStateHandle
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import java.util.concurrent.CountDownLatch
import javax.net.ssl.SSLContext

private fun freePort() = ServerSocket(0).use { it.localPort }

/**
 * 2.1.0 (371), part 3, point 11 (the owner: the page freezes on Stop, and Start gives wrong advice): the hub's service
 * says Starting and Stopping from the tap on, opens and closes off the main thread, one thing after the other.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Final371HubServiceTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private var service: ServiceController<HubService>? = null

    @Before fun port() = GrabStore.get(app).setPreferences { it.copy(hubPort = freePort()) }

    @After fun end() {
        HubService.stop()
        runCatching { service?.destroy() }
    }

    private fun pump(what: String, ms: Long = 20_000, check: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!check()) {
            assertTrue(what, System.currentTimeMillis() < end)
            Thread.sleep(20); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        }
    }

    /** Android makes the service asked for, as it does a moment after the tap. */
    private fun arrive(): ServiceController<HubService> {
        assertNotNull("No service was asked for", shadowOf(app).nextStartedService)
        return Robolectric.buildService(HubService::class.java).create().also { service = it; it.startCommand(0, 1) }
    }

    private fun open(): HubRuntime {
        HubService.start(app); arrive()
        pump("The hub never came") { HubService.current.value != null }
        return HubService.current.value!!
    }

    private val ended get() = shadowOf(service!!.get()).isStoppedBySelf

    @Test fun startShowsAtTheTapAndTheHubComesOnceItHasLooked() {
        HubService.start(app)
        assertEquals(HubTurn.Starting, HubService.switch.value.turn)
        assertNull(HubService.current.value)
        // A second tap asks for nothing more.
        HubService.start(app)
        arrive()
        assertNull(shadowOf(app).nextStartedService)
        assertEquals(HubTurn.Starting, HubService.switch.value.turn)
        pump("The hub never came") { HubService.current.value != null }
        val runtime = HubService.current.value!!
        assertNull(HubService.switch.value.turn)
        // It knows its addresses, or why it has none, from the first moment.
        assertTrue("${runtime.startingError} ${runtime.urls}", runtime.tls != null || runtime.startingError.isNotEmpty())
        assertFalse(ended)
    }

    private val shade get() = app.getSystemService(android.app.NotificationManager::class.java).activeNotifications.map { it.id }

    /** 2.2.1: closed from recents with no network, the hub was on for nobody and its notification stayed. */
    @Test fun closedWithoutANetworkTheHubEndsAndLeavesNoNotification() {
        val runtime = open()
        runtime.urls = listOf("http://192.168.1.5:31125")
        service!!.get().onTaskRemoved(null)
        assertNull("in reach, it goes on without Qefto's page", HubService.switch.value.turn)
        assertEquals(runtime, HubService.current.value)
        assertTrue("${shade}", 773 in shade)
        runtime.urls = emptyList()
        service!!.get().onTaskRemoved(null)
        assertNull(HubService.current.value)
        assertFalse("gone at once: $shade", 773 in shade)
        pump("The hub never closed") { ended }
        assertFalse("and it doesn't come back while the hub closes: $shade", 773 in shade)
    }

    @Test fun stopShowsAtTheTapAndClosesInTheBackground() {
        val runtime = open()
        val go = CountDownLatch(1)
        // Something of the hub's that takes its time to stop.
        runtime.register("slow") { go.await() }
        val base = runtime.base
        assertTrue(base.exists())
        val from = System.nanoTime()
        HubService.stop()
        assertEquals(HubTurn.Stopping, HubService.switch.value.turn)
        assertNull("Nobody can use it any more", HubService.current.value)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("The main thread waited for it", (System.nanoTime() - from) / 1_000_000 < 1_000)
        Thread.sleep(300); shadowOf(Looper.getMainLooper()).idle()
        assertFalse("The service ended before the hub was closed", ended)
        assertEquals("Stopping…", text())
        assertTrue("Stop can't be tapped again there", notification().actions.isNullOrEmpty())
        go.countDown()
        pump("The hub never closed") { ended }
        assertNull(HubService.switch.value.turn)
        assertFalse("Its files are still there", base.exists())
    }

    @Test fun aStartWhileItStopsWaitsItsTurn() {
        val first = open()
        val go = CountDownLatch(1)
        first.register("slow") { go.await() }
        // A new port, as Hub settings does it.
        val port = freePort()
        GrabStore.get(app).setPreferences { it.copy(hubPort = port) }
        assertTrue(HubService.restart(app))
        assertEquals(HubSwitch(HubTurn.Stopping, again = true), HubService.switch.value)
        assertNull("It asked for a second service", shadowOf(app).nextStartedService)
        Thread.sleep(200); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(HubTurn.Stopping, HubService.switch.value.turn)
        go.countDown()
        pump("It didn't open again") { HubService.current.value != null }
        val second = HubService.current.value!!
        assertNotSame(first, second)
        assertEquals(port, second.port)
        assertFalse(ended)
        // The first one's cleaning up didn't take the second one's folder with it.
        Thread.sleep(300)
        assertTrue(second.base.exists())
        // A Stop meanwhile takes the waiting Start back.
        HubService.stop(); HubService.start(app); HubService.stop()
        assertEquals(HubSwitch(HubTurn.Stopping), HubService.switch.value)
        pump("It never closed") { ended }
        assertNull(HubService.current.value)
    }

    @Test fun aHubThatsOffStaysOffWhenItsPortChanges() {
        assertFalse(HubService.restart(app))
        assertEquals(HubSwitch(), HubService.switch.value)
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun stoppedBeforeItWasThere() {
        HubService.start(app); HubService.stop()
        assertEquals(HubTurn.Stopping, HubService.switch.value.turn)
        arrive()
        pump("The service stayed") { ended }
        assertEquals(HubSwitch(), HubService.switch.value)
        assertNull(HubService.current.value)
        // And while it was opening.
        HubService.start(app); arrive(); HubService.stop()
        assertEquals(HubTurn.Stopping, HubService.switch.value.turn)
        pump("The service stayed") { ended }
        assertNull(HubService.current.value)
        assertFalse(File(app.cacheDir, "local-hub").exists())
    }

    private fun notification(): Notification = shadowOf(app.getSystemService(android.app.NotificationManager::class.java)).getNotification(773)
        ?: shadowOf(service!!.get()).lastForegroundNotification
    private fun text() = notification().extras.getString(Notification.EXTRA_TEXT)

    @Test fun theNotificationsStopStopsItTheSameWay() {
        val runtime = open()
        val go = CountDownLatch(1)
        runtime.register("slow") { go.await() }
        // 2.2.1: or that nobody can reach it, on a machine without a network.
        pump("The notification says it's on") { text() == if (runtime.urls.isEmpty()) "No Wi-Fi or hotspot, so no device can reach the hub" else "Local sharing is on" }
        val stop: Intent = shadowOf(notification().actions.single().actionIntent).savedIntent
        service!!.withIntent(stop).startCommand(0, 2)
        assertEquals(HubTurn.Stopping, HubService.switch.value.turn)
        assertNull(HubService.current.value)
        assertFalse(ended)
        go.countDown()
        pump("The hub never closed") { ended }
        assertEquals(2, shadowOf(service!!.get()).stopSelfId)
    }

    @Test fun androidEndingTheServiceClosesTheHubToo() {
        val runtime = open()
        service!!.destroy(); service = null
        assertNull(HubService.current.value)
        assertEquals(HubSwitch(), HubService.switch.value)
        pump("The hub was left open") { !runtime.base.exists() }
    }

    @Test fun thePageKeepsTheHubAsItWasUntilItsGone() {
        val model = HubViewModel(app, SavedStateHandle())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val seen = mutableListOf<HubSnapshot>()
        scope.launch { model.snapshot.collect { seen += it } }
        val runtime = open()
        runtime.access.pair("Laptop", runtime.access.issue("pair").code, "192.168.1.41")
        pump("The page never showed the device") { model.snapshot.value.peers.size == 1 }
        val on = model.snapshot.value
        seen.clear()
        HubService.stop()
        pump("Stopping never showed") { model.snapshot.value.turn == HubTurn.Stopping }
        assertEquals(on.copy(turn = HubTurn.Stopping), model.snapshot.value)
        pump("It never closed") { ended }
        pump("The page still shows it") { !model.snapshot.value.running }
        // One change of layout: on, the same but stopping, off.
        assertEquals(listOf(on.copy(turn = HubTurn.Stopping), HubSnapshot()), seen)
        scope.cancel()
    }
}

/** The Hub tab while the hub starts and stops. Pictures: app/build/screenshots/371-hub-*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final371HubPageTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var runtime: HubRuntime? = null

    @After fun forget() {
        HubService.switch.value = HubSwitch(); HubService.current.value = null
        runtime?.close(); Sharing.hosting(null); Sharing.reset()
    }

    private fun hub() = HubRuntime(RuntimeEnvironment.getApplication(), port = 0).also { hub ->
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val ca = HubTls.certificate(pair, pair, null, emptySet())
        hub.tls = HubTls(ca, ca, SSLContext.getDefault())
        hub.urls = listOf("http://192.168.1.23:31125")
        hub.access.pair("Galaxy Tab", hub.access.issue("pair").code, "192.168.1.40", app = true)
        hub.access.pair("Firefox", hub.access.issue("pair").code, "192.168.1.41")
        runtime = hub
    }

    private fun show(destination: Destination = Destination.Hub) {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(GrabStore.get(compose.activity), Incoming(), {}, destination) }
    }

    /** Lets the background work run for real while the screen's clock steps along. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { Thread.sleep(100); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    @Test fun startingAndStoppingKeepThePageStill() {
        show()
        settle(1_000)
        compose.onNodeWithText("Hub is off").assertExists()
        shoot("371-hub-1-off")
        // The tap: it says so at once, and gives no advice before the hub has looked.
        HubService.switch.value = HubSwitch(HubTurn.Starting)
        settle(1_000)
        compose.onNodeWithText("Starting…").assertExists()
        compose.onNodeWithText("Getting this phone's address ready").assertExists()
        compose.onNodeWithText("Not on Wi-Fi").assertDoesNotExist()
        compose.onNodeWithText("Join Wi-Fi", substring = true).assertDoesNotExist()
        // The way to join is still there to see, not to use.
        compose.onNodeWithText("Join a hub").assertDoesNotExist()
        button("Stop").assertIsEnabled()
        shoot("371-hub-2-starting")
        HubService.current.value = hub(); HubService.switch.value = HubSwitch()
        settle(2_500)
        compose.onNodeWithText("Hub is running").assertExists()
        compose.onNodeWithText("2 devices connected").assertExists()
        compose.onNodeWithText("Galaxy Tab").assertExists()
        shoot("371-hub-3-running")
        // Stop: the page stays as it was.
        HubService.switch.value = HubSwitch(HubTurn.Stopping); HubService.current.value = null
        settle(1_000)
        compose.onNodeWithText("Stopping…").assertExists()
        compose.onNodeWithText("Disconnecting 2 devices").assertExists()
        button("Stop").assertIsNotEnabled()
        shoot("371-hub-4-stopping")
        HubService.switch.value = HubSwitch()
        settle(1_500)
        compose.onNodeWithText("Hub is off").assertExists()
        compose.onNodeWithText("Join a hub").assertExists()
        compose.onNodeWithText("Galaxy Tab").assertDoesNotExist()
        shoot("371-hub-5-off-again")
    }

    @Test fun whileItStopsTheHubsButtonsDoNothing() {
        HubService.current.value = hub()
        show()
        settle(2_500)
        button("Pairing code").assertExists()
        val at = button("Pairing code").fetchSemanticsNode().boundsInRoot.center
        HubService.switch.value = HubSwitch(HubTurn.Stopping); HubService.current.value = null
        settle(800)
        // TalkBack skips them, and a finger on them opens nothing.
        button("Pairing code").assertDoesNotExist()
        compose.onNodeWithText("Stopping…").performTouchInput { val o = at - compose.onNodeWithText("Stopping…").fetchSemanticsNode().boundsInRoot.topLeft; down(o); up() }
        settle(800)
        compose.onNodeWithText("Pair a device").assertDoesNotExist()
        // The pairing window closes with the hub instead of asking for Wi-Fi.
        HubService.switch.value = HubSwitch(); HubService.current.value = runtime
        settle(2_500)
        button("Pairing code").performClick()
        settle(1_000)
        compose.onNodeWithText("Pair a device").assertExists()
        HubService.switch.value = HubSwitch(HubTurn.Stopping); HubService.current.value = null
        settle(1_200)
        compose.onNodeWithText("Pair a device").assertDoesNotExist()
    }

    @Test fun aHubWithAProblemSaysThatAndNotWiFi() {
        // This phone is on Wi-Fi: only then does the page know better than to ask for it.
        val networks = compose.activity.getSystemService(android.net.ConnectivityManager::class.java)
        shadowOf(networks).setNetworkCapabilities(networks.activeNetwork, org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
            .also { shadowOf(it).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI) })
        HubService.current.value = hub().apply { tls = null; urls = emptyList(); startingError = "Port 31125 is in use." }
        show()
        settle(2_500)
        compose.onNodeWithText("Hub needs attention").assertExists()
        compose.onNodeWithText("Port 31125 is in use.").assertExists()
        compose.onNodeWithText("Not on Wi-Fi").assertDoesNotExist()
        shoot("371-hub-6-problem")
        // One that couldn't open at all says why where it's started.
        HubService.current.value = null; HubService.switch.value = HubSwitch(error = "Cannot prepare local sharing storage.")
        settle(1_200)
        compose.onNodeWithText("Hub is off").assertExists()
        compose.onNodeWithText("Cannot prepare local sharing storage.").assertExists()
    }

    @Test fun theOtherPagesStartButtonSaysStartingToo() {
        show(Destination.HubBroadcast)
        settle(1_200)
        button("Start hub").assertIsEnabled()
        HubService.switch.value = HubSwitch(HubTurn.Starting)
        settle(800)
        button("Starting…").assertIsNotEnabled()
        shoot("371-hub-7-gate")
        // A Start that waits for the closing is on its way too.
        HubService.switch.value = HubSwitch(HubTurn.Stopping, again = true)
        settle(500)
        button("Starting…").assertIsNotEnabled()
    }

    @Test fun hubSettingsStopSaysStopping() {
        HubService.current.value = hub()
        show(Destination.HubSettings)
        settle(2_500)
        button("Stop the hub").assertIsEnabled()
        HubService.switch.value = HubSwitch(HubTurn.Stopping); HubService.current.value = null
        settle(800)
        button("Stopping…").assertIsNotEnabled()
        shoot("371-hub-8-settings")
        HubService.switch.value = HubSwitch()
        settle(1_200)
        button("Stopping…").assertDoesNotExist()
        button("Stop the hub").assertDoesNotExist()
    }

    // --- The sign ---------------------------------------------------------------------------------------------------------

    @Test fun theWavesGoOutwardsWhenItStartsAndInwardsWhenItStops() {
        // When each part is half lit for the first time, the dot first.
        fun half(light: HubLight, i: Int) = (0L..1_200L).first { t -> wave(light, i, t).let { if (light == HubLight.Starting) it >= 0.64f else it <= 0.64f } }
        val out = (0..3).map { half(HubLight.Starting, it) }
        assertEquals(out.sorted(), out); assertEquals(4, out.toSet().size)
        val back = (0..3).map { half(HubLight.Stopping, it) }
        assertEquals(back.sortedDescending(), back); assertEquals(4, back.toSet().size)
    }

    @Test fun theSignInEveryState() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.foundation.layout.Column {
                listOf(false, true).forEach { dark ->
                    QeftoTheme(dark = dark) {
                        Row(Modifier.qeftoField().padding(QeftoSpace.l), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(QeftoSpace.l)) {
                            HubLight.entries.forEach { HubSign(it) }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_550)
        shoot("371-hub-9-sign")
    }
}
