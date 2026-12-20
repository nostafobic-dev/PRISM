package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.qefto.design.PageChangeMs
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta63 → beta64 (owner: the circle felt choppy and confusing): pages slide side by side, the new one from its side.
 * Pictures mid-change: app/build/screenshots/beta64-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta63Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun app(destination: Destination) {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(GrabStore.get(compose.activity), Incoming(), {}, destination) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun leftOf(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().first().boundsInRoot.left

    @Test fun aTabToTheRightComesFromTheRight() {
        app(Destination.Download)
        val settled = leftOf("Paste a link, choose the quality and Qefto saves it on this phone.")
        compose.onNodeWithContentDescription("Queue").performClick()
        compose.mainClock.advanceTimeBy(90)
        shoot("beta64-tab-moving")
        // Mid-way, Download is leaving to the left.
        assertTrue(leftOf("Paste a link, choose the quality and Qefto saves it on this phone.") < settled)
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong() + 300)
        assertEquals(0, compose.onAllNodesWithText("Paste a link, choose the quality and Qefto saves it on this phone.").fetchSemanticsNodes().size)
        shoot("beta64-tab-settled")
    }

    @Test fun aViewSlidesUnderAStillTitle() {
        app(Destination.HubBroadcast)
        val title = compose.onNode(hasText("Broadcast") and isHeading()).fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Watch").performClick()
        compose.mainClock.advanceTimeBy(90)
        shoot("beta64-view-moving")
        // The new view's content is on its way in from the right; the title is exactly where it was (each view shows
        // it on its side of the moving seam, so together they cover it whole).
        val panel = compose.onNodeWithText("Connect to a hub first").fetchSemanticsNode().boundsInRoot
        assertTrue("$panel", panel.left > title.left + 20)
        val parts = compose.onAllNodes(hasText("Broadcast") and isHeading()).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(title.left, parts.minOf { it.left }, 0.5f)
        assertEquals(title.right, parts.maxOf { it.right }, 0.5f)
        assertTrue("$parts", parts.all { it.top == title.top && it.bottom == title.bottom })
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong() + 300)
        compose.onNodeWithText("Connect to a hub first").assertExists()
    }

    @Test fun deeperComesFromTheRightAndGoesBackRight() {
        app(Destination.Hub)
        compose.onNodeWithText("Remote access").performClick()
        compose.mainClock.advanceTimeBy(90)
        shoot("beta64-deeper-moving")
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong() + 300)
        compose.onNodeWithText("Tailscale").assertExists()
        val settled = leftOf("Tailscale")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.mainClock.advanceTimeBy(90)
        shoot("beta64-back-moving")
        assertTrue(leftOf("Tailscale") > settled)
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong() + 300)
        assertEquals(0, compose.onAllNodesWithText("Tailscale").fetchSemanticsNodes().size)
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
