package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** beta60 (owner's player rule): the full-screen button follows known shapes only. */
class Beta60PlayerTest {
    @Test fun theFullScreenButtonWaitsForTheRealShape() {
        // An upright video, then Next: while the next one's shape is a guess, nothing changes.
        assertFalse(fullScreenable(previous = false, shaped = false, aspect = 16f / 9))
        // Its real shape is wide: now it shows.
        assertTrue(fullScreenable(previous = false, shaped = true, aspect = 16f / 9))
        // A wide video, then Next: it stays while the guess lasts, and goes once the next one turns out upright.
        assertTrue(fullScreenable(previous = true, shaped = false, aspect = 16f / 9))
        assertFalse(fullScreenable(previous = true, shaped = true, aspect = 9f / 16))
    }
}

/**
 * beta60 (owner's recordings): switching tabs and views doesn't load the whole screen again. The title and the switch
 * stay where they are, and the new view is simply there. Pictures: app/build/screenshots/beta60-*.png, taken 50 ms
 * after the tap.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta60Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun app(destination: Destination) {
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, destination) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    @Test fun switchingViewsKeepsTheTitleAndSwitchStill() {
        app(Destination.HubBroadcast)
        val title = compose.onNode(hasText("Broadcast") and isHeading()).fetchSemanticsNode().boundsInRoot
        val switch = compose.onNodeWithText("Go live").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Watch").performClick()
        compose.mainClock.advanceTimeBy(50)
        // 50 ms later the other view is on its way in (beta64: sliding from its side), and the title and switch
        // haven't moved.
        compose.onNodeWithText("Connect to a hub first").assertExists()
        val parts = compose.onAllNodes(hasText("Broadcast") and isHeading()).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(title.left, parts.minOf { it.left }, 0.5f)
        assertEquals(title.right, parts.maxOf { it.right }, 0.5f)
        assertTrue(compose.onAllNodesWithText("Go live").fetchSemanticsNodes().any { it.boundsInRoot.top == switch.top })
        // Once the change is over, only the new view is left.
        compose.mainClock.advanceTimeBy(dev.nostafobic.prism.design.PageChangeMs + 200L)
        assertEquals(0, compose.onAllNodesWithText("Start the hub").fetchSemanticsNodes().size)
        shoot("beta60-view-switch")
    }

    @Test fun switchingTabsShowsThePageAtOnce() {
        app(Destination.Hub)
        compose.onNodeWithContentDescription("Share").performClick()
        compose.mainClock.advanceTimeBy(50)
        compose.onNodeWithText("Connect first").assertExists()
        shoot("beta60-tab-switch")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(folder, "$name.png").length() > 0)
    }
}
