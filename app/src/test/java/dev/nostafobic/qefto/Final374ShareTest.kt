package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** 2.1.0 (374): the hub's side of the owner's list: Broadcast's Videos in the theme's colour, and Share with hundreds of files. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final374ShareTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var runtime: HubRuntime? = null
    private val store get() = GrabStore.get(compose.activity)

    @After fun forget() {
        HubService.current.value = null; runtime?.close(); Sharing.hosting(null); Sharing.reset()
        store.setPreferences { it.copy(theme = "system", nightLook = "dark") }
    }

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { devicesAnswer(); Thread.sleep(30); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40)); compose.mainClock.advanceTimeBy(40) }
    }

    private fun page(tab: Destination, look: String) {
        runtime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0).also {
            it.access.pair("Firefox", it.access.issue("pair").code, "192.168.1.41")
            val pair = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val ca = HubTls.certificate(pair, pair, null, emptySet())
            it.tls = HubTls(ca, ca, javax.net.ssl.SSLContext.getDefault())
            HubService.current.value = it; Sharing.hosting(HostRoom(it.access, it.library, it.board))
        }
        store.setPreferences { it.copy(theme = "dark", nightLook = look) }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, Incoming(), {}, tab) }
        settle(2_000)
    }

    private fun shoot(name: String): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "374-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun nodes(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes()
    private fun shows(text: String) = nodes(text).isNotEmpty()

    @Suppress("UNCHECKED_CAST")
    private fun <T> flow(name: String) = Sharing::class.java.getDeclaredField(name).apply { isAccessible = true }.get(Sharing) as MutableStateFlow<List<T>>

    @Test fun videosIsInTheThemesColour() {
        page(Destination.HubBroadcast, "jade")
        assertTrue(shows("New broadcast"))
        val b = shoot("broadcast-jade")
        val videos = compose.onNode(hasText("Videos") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val d = compose.activity.resources.displayMetrics.density
        val at = b.getPixel((videos.left + 20 * d).toInt(), videos.center.y.toInt())
        val gold = QeftoLooks.Jade.palette.accent
        assertTrue(Integer.toHexString(at), kotlin.math.abs((at shr 16 and 255) - gold.red * 255) < 4 && kotlin.math.abs((at shr 8 and 255) - gold.green * 255) < 4 && kotlin.math.abs((at and 255) - gold.blue * 255) < 4)
    }

    @Test fun hundredsOfFilesComeInWithoutMakingARowForEach() {
        page(Destination.HubShare, "jade")
        compose.onNode(hasText("Receive") and hasClickAction()).performClick(); settle(800)
        val came = List(400) { Sharing.Incoming("i$it", "IMG_$it.jpg", "image/jpeg", 2_000_000L + it, "p1", "Pixel 8", Sharing.InPhase.Saved) } +
            Sharing.Incoming("last", "Going now.mp4", "video/mp4", 90_000_000, "p1", "Pixel 8", Sharing.InPhase.Receiving, done = 30_000_000)
        // The hub looks at what came in every second or so and has none of these: they're put back until they're drawn.
        repeat(40) {
            compose.runOnUiThread { flow<Sharing.Incoming>("incomingFlow").value = came }
            shadowOf(Looper.getMainLooper()).idle(); compose.runOnUiThread { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }; compose.mainClock.advanceTimeByFrame()
        }
        assertTrue("the newest first", shows("Going now.mp4"))
        val rows = nodes("From Pixel 8").size
        assertTrue("$rows rows for 401 files", rows in 4..20)
        shoot("receive-many")
    }

    /** 2.1.1 (N-407): they were rows, twenty at first; they're one card, and its page lists them. */
    @Test fun hundredsOfFilesGoOutAsOneCard() {
        page(Destination.HubShare, "jade")
        val pixel = ShareDevice("p1", "Pixel 8", host = false, app = true)
        flow<Sharing.Outgoing>("outgoingFlow").value = List(300) { Sharing.Outgoing(it.toLong(), it.toLong(), "IMG_$it.jpg", 2_000_000, pixel, if (it == 0) Sharing.Phase.Sending else Sharing.Phase.Waiting, 500_000, send = 1, at = it) }
        settle(1_500)
        assertTrue(shows("300 photos")); assertTrue(shows("To Pixel 8")); assertFalse("no row for each", shows("IMG_1.jpg"))
        shoot("send-many")
        compose.onNode(hasText("300 photos") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); settle(1_200)
        assertTrue("what's going stands on top", shows("IMG_0.jpg")); assertTrue(shows("IMG_3.jpg")); assertFalse("three of what's next at first", shows("IMG_4.jpg"))
        shoot("send-many-open")
        compose.onNode(hasText("Show all") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); settle(800)
        assertTrue(shows("IMG_4.jpg")); assertFalse("only as many rows as fit are made", shows("IMG_200.jpg"))
    }
}
