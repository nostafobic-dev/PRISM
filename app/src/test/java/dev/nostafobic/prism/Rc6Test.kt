package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassFab
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismHaptics
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.partSlide
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.design.rememberPartSlide
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import javax.net.ssl.SSLContext

/**
 * rc6: the owner's rc2 test list, batch D (item 10, N-251): everything tappable squishes, a light tick on every tap,
 * and a page that changes slides in from its side (Hub → Share → Send's kinds first).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc6Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val heard = mutableListOf<Int>()

    @Before fun listen() { PrismHaptics.enabled = true; PrismHaptics.heard = { heard += it } }

    @After fun forget() {
        PrismHaptics.heard = null
        HubService.current.value?.close(); HubService.current.value = null
        Sharing.hosting(null); Sharing.reset()
    }

    /** Taps a node, with time for the haptics' 32 ms gap to pass first, and returns what it buzzed. */
    private fun buzzOf(tap: () -> Unit): List<Int> {
        ShadowSystemClock.advanceBy(Duration.ofMillis(100))
        heard.clear()
        tap()
        compose.waitForIdle()
        return heard.toList()
    }

    @Test fun everyTapTicksOnceAndAnActionsOwnBuzzWins() {
        var taps = 0
        compose.setContent {
            PrismTheme(dark = true) {
                val view = LocalView.current
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l), verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    GlassButton("Save", { taps++ }, kind = ButtonKind.Primary)
                    GlassButton("Later", { taps++ }, kind = ButtonKind.Quiet)
                    GlassIconButton(R.drawable.ic_close, "Close", { taps++ })
                    GlassFab(R.drawable.ic_share, "Send back", { taps++ })
                    Box(Modifier.fillMaxWidth().height(64.dp).testTag("row").prismClickable(label = "Open row") { taps++ })
                    GlassButton("Done", { taps++; PrismHaptics.confirm(view) })
                    GlassSegmented(listOf(0 to "Send", 1 to "Receive"), 0, { taps++ }, Modifier.fillMaxWidth())
                }
            }
        }
        val tick = HapticFeedbackConstants.SEGMENT_TICK
        assertEquals(listOf(tick), buzzOf { compose.onNodeWithText("Save").performClick() })
        assertEquals(listOf(tick), buzzOf { compose.onNodeWithText("Later").performClick() })
        assertEquals(listOf(tick), buzzOf { compose.onNodeWithContentDescription("Close").performClick() })
        assertEquals(listOf(tick), buzzOf { compose.onNodeWithContentDescription("Send back").performClick() })
        assertEquals(listOf(tick), buzzOf { compose.onNodeWithTag("row").performClick() })
        // The action's own buzz plays instead of the tick, never both.
        assertEquals(listOf(HapticFeedbackConstants.CONFIRM), buzzOf { compose.onNodeWithText("Done").performClick() })
        // The chosen view of a switch still answers a tap; the other one selects.
        assertEquals(listOf(tick), buzzOf { compose.onNodeWithText("Send").performClick() })
        assertEquals(1, buzzOf { compose.onNodeWithText("Receive").performClick() }.size)
        assertEquals(8, taps)
        // Vibration off (You → Vibration): nothing buzzes.
        PrismHaptics.enabled = false
        assertEquals(emptyList<Int>(), buzzOf { compose.onNodeWithText("Save").performClick() })
    }

    @Test fun cardsSinkUnderTheFingerInsteadOfGrowing() {
        compose.setContent {
            PrismTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    androidx.compose.foundation.layout.Row { KindTile("Images", "Newest first", R.drawable.ic_image, Modifier.weight(1f)) {} }
                }
            }
        }
        val card = compose.onNodeWithText("Images")
        val rest = compose.onNodeWithText("Images").getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        card.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        val pressed = compose.onNodeWithText("Images").getBoundsInRoot()
        card.performTouchInput { up() }
        // The title sits at the card's left, so it moves towards the card's middle as the card sinks (it moved out
        // when the card grew), and it shrinks with it.
        assertTrue("pressed: $pressed, at rest: $rest", pressed.left > rest.left && (pressed.right - pressed.left) < (rest.right - rest.left))
        compose.mainClock.advanceTimeBy(1_000)
        val back = compose.onNodeWithText("Images").getBoundsInRoot()
        assertEquals(rest.left.value, back.left.value, 0.5f)
    }

    @Test fun aSeriesGlidesInFromTheRightAndBackFromTheLeft() {
        var open by mutableStateOf<String?>(null)
        compose.setContent {
            PrismTheme(dark = true) {
                val slide = rememberPartSlide(open) { _, to -> to != null }
                LazyColumn(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    item(key = "title") { PrismText("Videos") }
                    if (open == null) item(key = "all") { PrismText("All videos", Modifier.partSlide(slide)) }
                    else item(key = "one") { PrismText("Series", Modifier.partSlide(slide)) }
                }
            }
        }
        val title = compose.onNodeWithText("Videos").getBoundsInRoot()
        val home = compose.onNodeWithText("All videos").getBoundsInRoot()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { open = "Series"; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(48)
        val arriving = compose.onNodeWithText("Series").getBoundsInRoot()
        assertTrue("the series comes from the right: $arriving vs $home", arriving.left > home.left + 8.dp)
        assertEquals("the title stays", title.left.value, compose.onNodeWithText("Videos").getBoundsInRoot().left.value, 0.5f)
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(home.left.value, compose.onNodeWithText("Series").getBoundsInRoot().left.value, 0.5f)
        compose.runOnIdle { open = null; Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(48)
        val back = compose.onNodeWithText("All videos").getBoundsInRoot()
        assertTrue("back comes from the left: $back vs $home", back.left < home.left - 8.dp)
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(home.left.value, compose.onNodeWithText("All videos").getBoundsInRoot().left.value, 0.5f)
    }

    /** A hub phone with a device in its room, so Share shows Send. */
    private fun hosting() {
        val runtime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0)
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val ca = HubTls.certificate(pair, pair, null, emptySet())
        runtime.tls = HubTls(ca, ca, SSLContext.getDefault())
        runtime.urls = listOf("https://192.168.1.23:7743")
        runtime.access.pair("Pixel 8", runtime.access.issue("pair").code, "192.168.1.40", app = true)
        HubService.current.value = runtime
        Sharing.hosting(HostRoom(runtime.access, runtime.library))
    }

    /** Lets the room's background work run for real while the screen's clock steps along. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { Thread.sleep(100); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
    }

    @Test fun sendsKindsSlideInAsPagesWhileSendToStaysStill() {
        hosting()
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, Destination.HubShare) }
        settle(2_000)
        val sendTo = compose.onNodeWithText("Send to").getBoundsInRoot()
        shoot("rc6-send-home")
        compose.onNodeWithText("Installed apps").performClick()
        compose.mainClock.advanceTimeBy(120)
        // Mid-change both pages are there: the kinds leaving, the apps arriving. Send to is drawn by the arriving page,
        // in the same place.
        compose.onNodeWithText("Pick files").assertExists()
        compose.onAllNodesWithText("Installed apps").assertCountEquals(2)
        shoot("rc6-send-moving")
        settle(1_500)
        compose.onNodeWithText("Pick files").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").assertExists()
        val after = compose.onNodeWithText("Send to").getBoundsInRoot()
        assertEquals(sendTo.top.value, after.top.value, 0.5f)
        shoot("rc6-send-apps")
        // Back comes in from the left, to the kinds again.
        compose.onNodeWithContentDescription("Back").performClick()
        settle(1_500)
        compose.onNodeWithText("Pick files").assertExists()
        // Send's own pages don't take the view switch's still band: going to Receive keeps the title and switch still.
        compose.onNodeWithText("Receive").performClick()
        compose.mainClock.advanceTimeBy(120)
        shoot("rc6-send-to-receive")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
