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
 * the tip just vanishes". A tap beside a tip does nothing until the tip has been in sight for a moment, then closes it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class TipGuardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity.applicationContext
    private val store get() = GrabStore.get(compose.activity)

    @Before fun start() {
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

    /** The owner's way in: the privacy page agreed to, the first page up, a tap before and as each first-run tip comes. */
    @Test fun aStrayTapOnTheFirstRunLeavesItsTipsUp() {
        store.setPreferences { it.copy(theme = "light", toured = true, sideHint = false) }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, Incoming(), {}, Destination.Download) }
        pass(200)
        tap()
        assertFalse("tapped before the hint is drawn", store.settings.value.sideHint)
        val gotIt = compose.onNodeWithText("Got it").fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput { click(gotIt) }
        pass(32)
        assertFalse("its button can't be pressed before it's drawn either", store.settings.value.sideHint)
        pass(350)
        tap()
        assertFalse("tapped as it fades in", store.settings.value.sideHint)
        pass(200)
        tap()
        assertFalse("tapped just after", store.settings.value.sideHint)
        assertTrue(shows("Turn Qefto's sides"))
        pass(600)
        tap()
        assertTrue("then a tap beside it closes it", store.settings.value.sideHint)
        pass(100)
        assertFalse(shows("Turn Qefto's sides"))

        // The Media walk's spotlight comes next.
        repeat(80) { if (!step("Step 1 of 2")) pass(32) }
        assertTrue("the walk is up", step("Step 1 of 2"))
        tap()
        pass(250)
        tap()
        assertTrue("taps as it comes up leave it", step("Step 1 of 2"))
        pass(700)
        tap()
        assertFalse("then a tap beside it ends it", step("Step 1 of 2"))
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
                        TipLayer(anchors, null, walk, onBubbleDone = {}, onWalk = { walk = it })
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

    /** It never feels stuck: the tip's own buttons answer once it's in, and everything does within a second. */
    @Test fun theTipsOwnButtonsAnswerBeforeTheScreenRoundItDoes() {
        spotlight()
        pass(400)
        tap(y = 0.2f); back()
        assertEquals("beside it and Back: not yet", 0, walk?.at)
        press("Next")
        assertEquals("its button: yes", 1, walk?.at)
        // The next step has its own moment (the second tap of a double tap on Next lands beside it, or on Got it).
        tap(y = 0.2f)
        assertEquals(1, walk?.at)
        pass(850)
        tap(y = 0.2f)
        assertNull("a second after it came, a tap beside it closes it", walk)
    }

    @Test fun backClosesItAfterTheSameMoment() {
        spotlight()
        pass(1_000)
        back()
        assertNull(walk)
    }

    /** A finger already down when the moment ends isn't a tap meant for the tip. */
    @Test fun aFingerPutDownTooEarlyDoesNothingWhenLifted() {
        spotlight()
        pass(300)
        compose.onRoot().performTouchInput { down(Offset(width / 2f, height * 0.2f)) }
        pass(300)
        pass(300)
        compose.onRoot().performTouchInput { up() }
        pass(32)
        assertEquals(0, walk?.at)
        tap(y = 0.2f)
        assertNull("the next one does", walk)
    }

    /** Android's notification question comes up over the first tip; the moment starts once it's answered. */
    @Test fun theMomentWaitsForAndroidsNotificationQuestion() {
        spotlight()
        pass(100)
        focus(false)
        pass(5_000)
        focus(true)
        pass(200)
        tap(y = 0.2f)
        assertEquals("a second tap where Allow was", 0, walk?.at)
        pass(400)
        tap(y = 0.2f)
        assertNull(walk)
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
