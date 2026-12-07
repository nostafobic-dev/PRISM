package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.GlassTabBar
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.TransferMeter
import dev.nostafobic.prism.design.TransferRateNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta84 (owner): the app's Send and Receive rows show the speed and time left, as the web page does; and the Glass tab
 * bar's pill zooms past the bar while a finger drags along it (the owner's reference recording), and shrinks back when
 * it lets go. Pictures: app/build/screenshots/beta84-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta84Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun picture(name: String): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    @Test fun theMeterTellsSpeedAndTimeLeft() {
        val meter = TransferMeter()
        meter.add(0, 0)
        meter.add(500, 5_000_000)
        assertNull("not until a second of progress", meter.rate)
        meter.add(1_000, 10_000_000)
        assertEquals(10_000_000f, meter.rate!!, 1f)
        // Only the last five seconds count: a slow start doesn't drag the speed down for long.
        meter.add(7_000, 70_000_000)
        meter.add(8_000, 90_000_000)
        assertEquals(20_000_000f, meter.rate!!, 1f)
        // Back to zero (the next phase): the old speed goes.
        meter.add(8_500, 0)
        assertNull(meter.rate)
        val mb = { b: Long -> "%.1f MB".format(b / 1_000_000f) }
        assertEquals("10.0 MB/s · about 2 min left", TransferMeter.line(10_000_000f, 800_000_000, 2_000_000_000, mb))
        assertEquals("10.0 MB/s · 40 s left", TransferMeter.line(10_000_000f, 1_600_000_000, 2_000_000_000, mb))
        assertEquals("about 1 h 20 min left", TransferMeter.timeLeft(4_800))
        assertNull(TransferMeter.line(null, 0, 10, mb))
    }

    @Test fun aTransferRowShowsItsSpeedAndTimeLeft() {
        var done by mutableLongStateOf(0L)
        var time = 0L
        compose.setContent {
            PrismTheme(dark = false) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(24.dp)) {
                    TransferRateNote("in:1", done, 2_500_000_000, clock = { time })
                }
            }
        }
        for (step in 1..12) { time = step * 500L; done = step * 5_000_000L; compose.waitForIdle() }
        // 10 MB a second, 2.44 GB to go: about 4 minutes.
        assertTrue(compose.onAllNodesWithText("MB/s · about 4 min left", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun theTabBarsPillZoomsWhileDraggingAndSettlesBack() {
        val tabs = listOf(GlassTab("home", "Home", R.drawable.ic_home), GlassTab("queue", "Queue", R.drawable.ic_queue),
            GlassTab("library", "Library", R.drawable.ic_library), GlassTab("settings", "Settings", R.drawable.ic_settings))
        var selected by mutableStateOf("home")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = false) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    GlassTabBar(tabs, selected, { selected = it }, Modifier.align(Alignment.BottomCenter).padding(24.dp).fillMaxWidth().testTag("bar"))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val bar = compose.onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot
        val home = compose.onNodeWithContentDescription("Home").fetchSemanticsNode().boundsInRoot
        val density = compose.activity.resources.displayMetrics.density
        val above = Offset(home.center.x, bar.top - 4 * density)
        fun dark(b: Bitmap, at: Offset) = Color(b.getPixel(at.x.toInt(), at.y.toInt())).let { it.red + it.green + it.blue < 0.6f }
        assertTrue("at rest the pill is inside the bar", !dark(picture("beta84-tabbar-rest"), above))
        // A finger presses on Home and drags along the bar, and stays down.
        compose.onNodeWithTag("bar").performTouchInput {
            down(Offset(home.center.x - bar.left, height / 2f))
            repeat(6) { advanceEventTime(16); moveBy(Offset(12f, 0f)) }
        }
        compose.mainClock.advanceTimeBy(600)
        assertTrue("dragging, the pill grows past the bar's top", dark(picture("beta84-tabbar-dragging"), above))
        compose.onNodeWithTag("bar").performTouchInput { up() }
        // The lift is handled on the next frames; let the clock run as it would on a phone.
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        assertTrue("let go, it shrinks back into the bar", !dark(picture("beta84-tabbar-released"), above))
        assertEquals("home", selected)
    }
}
