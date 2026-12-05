package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.design.PageChangeMs
import dev.nostafobic.prism.ui.shell.Destination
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
 * beta63 (owner: page changes "just flicker"): every page change opens the new page as a circle from the tap, over the
 * old one, and going back closes it. Pictures mid-change: app/build/screenshots/beta63-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta63Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun app(destination: Destination) {
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, destination) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    @Test fun aTabOpensFromTheTab() {
        app(Destination.Download)
        compose.onNodeWithContentDescription("Queue").performClick()
        compose.mainClock.advanceTimeBy(PageChangeMs / 3L)
        // Both pages are there while it opens.
        assertTrue(compose.onAllNodesWithText("Queue").fetchSemanticsNodes().isNotEmpty())
        shoot("beta63-tab-opening")
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong())
        shoot("beta63-tab-open")
    }

    @Test fun aViewOpensFromTheSwitch() {
        app(Destination.HubBroadcast)
        compose.onNodeWithText("Watch").performClick()
        compose.mainClock.advanceTimeBy(PageChangeMs / 2L)
        shoot("beta63-view-opening")
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong())
        compose.onNodeWithText("Watch a broadcast").assertExists()
    }

    @Test fun aDeeperPageOpensAndClosesBack() {
        app(Destination.Hub)
        compose.onNodeWithText("Remote access").performClick()
        compose.mainClock.advanceTimeBy(PageChangeMs / 2L)
        shoot("beta63-deeper-opening")
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong())
        compose.onNodeWithText("Tailscale").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.mainClock.advanceTimeBy(PageChangeMs / 2L)
        shoot("beta63-deeper-closing")
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong())
        assertEquals(0, compose.onAllNodesWithText("Tailscale").fetchSemanticsNodes().size)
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
