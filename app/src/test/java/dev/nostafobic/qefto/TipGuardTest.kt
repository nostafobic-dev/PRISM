package dev.nostafobic.qefto

import android.os.Environment
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.nostafobic.qefto.design.LocalTipAnchors
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.TipAnchors
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.1.0 (370), the owner after testing 369: "if I click/tap somewhere else (unknowingly), while the tip is about to show,
 * the tip just vanishes". 2.1.0 (371), after 370: "remove the empty space to dismiss, only Got it or Skip can dismiss it":
 * a tap beside a tip and Back close nothing, however long it has been up; its buttons answer once it's all there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class TipGuardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity.applicationContext
    private val store get() = GrabStore.get(compose.activity)

    @Before fun start() {
        // Made before a page asks for it on another thread (a race, as in Design2Test).
        Textures.load(context, "light")
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        PhoneFiles.accessCheck = { true }
        Tips.setOn(context, true)
        Tips.walkAgain(context)
    }

    @After fun done() {
        FakeMedia.rows.clear()
        PhoneFiles.accessCheck = { Environment.isExternalStorageManager() }
        Tips.setOn(context, true)
        Tips.walkAgain(context)
        store.setPreferences { it.copy(theme = "system", toured = false, sideHint = false) }
    }

    private fun pass(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    /** A real tap (touch events, not a click action) at a part of the screen: the middle of the page unless said. */
    private fun tap(x: Float = 0.5f, y: Float = 0.6f) {
        compose.onRoot().performTouchInput { click(Offset(width * x, height * y)) }
        // One frame for the tap to be heard, one for the screen to follow it.
        pass(16); pass(16)
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun step(label: String) = compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()

    /** The owner's way in: the privacy page agreed to, the first page up, and a tap in every frame from then on. */
    @Test fun aTapInAnyFrameOfTheFirstRunLeavesItsTipsUp() {
        store.setPreferences { it.copy(theme = "light", toured = true, sideHint = false) }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, Incoming(), {}, Destination.Download) }
        var came = -1
        repeat(90) { frame ->
            compose.onRoot().performTouchInput { click(Offset(width * 0.5f, height * (0.25f + 0.6f * (frame % 7) / 7f))) }
            pass(16)
            if (came < 0 && step("Step 1 of 3")) came = frame
        }
        assertTrue("the tip comes with the page, not after a wait: frame $came", came in 0..10)
        assertTrue(shows("Turn Qefto's sides"))
        assertTrue("still on its first step", step("Step 1 of 3"))
        assertFalse("not seen yet", store.settings.value.sideHint)
        listOf("Queue" to "Step 2 of 3", "Library" to "Step 3 of 3").forEach { (tip, label) ->
            press("Next")
            repeat(60) { tap(y = 0.4f) }
            assertTrue("$tip: no gap and no tap closes it", step(label))
        }
        back()
        assertTrue("nor does Back", step("Step 3 of 3"))
        press("Got it")
        pass(600)
        assertFalse(step("Step 3 of 3"))
        assertTrue("and now it's seen", store.settings.value.sideHint)
        assertTrue("walk:Media" in Tips.seen(context).value.orEmpty())
    }

    private val anchors = TipAnchors()
    private var walk by mutableStateOf<TipWalk?>(TipWalk("walk:Media", listOf(
        TipStep("a", "Queue", "Downloads on their way and done."), TipStep("b", "Library", "Every video and song."))))

    private fun spotlight() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        Box(Modifier.align(Alignment.BottomStart).padding(24.dp).size(56.dp).tipAnchor("a", CircleShape))
                        Box(Modifier.align(Alignment.BottomEnd).padding(24.dp).size(56.dp).tipAnchor("b", CircleShape))
                        TipLayer(anchors, walk, onWalk = { walk = it })
                    }
                }
            }
        }
    }

    private fun back() { compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }; pass(32) }
    private fun press(text: String) {
        val at = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { click(at) }
        pass(32)
    }

    @Test fun nothingButItsButtonsClosesIt() {
        spotlight()
        pass(16)
        repeat(8) { tap(y = 0.2f); back(); pass(100) }
        pass(20_000)
        tap(y = 0.2f); back()
        assertEquals("beside it, Back, and twenty seconds", 0, walk?.at)
        press("Next")
        assertEquals("its button does", 1, walk?.at)
        pass(600)
        press("Got it")
        assertNull(walk)
    }

    @Test fun skipEndsItAll() {
        spotlight()
        pass(600)
        press("Skip")
        assertNull(walk)
    }

    /** A tap already on its way as the tip comes, and the second tap of a double tap on Next, press nothing. */
    @Test fun itsButtonsAnswerOnceItIsAllThere() {
        spotlight()
        pass(60)
        val next = compose.onNodeWithText("Next").fetchSemanticsNode().boundsInRoot.center
        repeat(9) { compose.onRoot().performTouchInput { click(next) }; pass(16) }
        assertEquals("not while it grows", 0, walk?.at)
        pass(400)
        press("Next")
        assertEquals(1, walk?.at)
        // Every tap on Got it in the next quarter of a second, longer than a double tap takes.
        val from = compose.mainClock.currentTime
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        var taps = 0
        while (compose.mainClock.currentTime - from < 250) {
            // On the screen only: in the frame it's first laid out in, not drawn yet, a tip isn't in its place.
            compose.onAllNodesWithText("Got it").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.center?.takeIf { it.y < screen }?.let { at ->
                compose.onRoot().performTouchInput { click(at) }
                taps++
            }
            pass(16)
        }
        assertTrue("$taps taps", taps > 5)
        assertEquals("nor the next one's, after ${compose.mainClock.currentTime - from} ms", 1, walk?.at)
        pass(400)
        press("Got it")
        assertNull(walk)
    }

    /** Android's notification question comes up over the first tip: the second tap where Allow was presses nothing. */
    @Test fun itsButtonsWaitForAndroidsNotificationQuestion() {
        spotlight()
        pass(100)
        focus(false)
        pass(5_000)
        assertTrue("it's there, under the question", shows("Queue"))
        focus(true)
        pass(150)
        press("Next")
        assertEquals("a second tap where Allow was", 0, walk?.at)
        pass(300)
        press("Next")
        assertEquals(1, walk?.at)
    }

    private fun focus(front: Boolean) { compose.runOnUiThread { compose.activity.window.decorView.dispatchWindowFocusChanged(front) }; pass(32) }

    private fun keyboard(height: Int) {
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height)).setVisible(WindowInsetsCompat.Type.ime(), height > 0).build())
        }
        pass(100)
    }

    /** The stray tap that lands in the link box: the keyboard would cover the tip over the tab bar. */
    @Test fun aTipWaitsForTheKeyboardToClose() {
        spotlight()
        pass(100)
        assertTrue(shows("Queue"))
        keyboard(700)
        assertFalse("out of sight under the keyboard", shows("Queue"))
        pass(3_000)
        assertEquals("and not given up", 0, walk?.at)
        keyboard(0)
        assertTrue("back once it closes", shows("Queue"))
    }
}
