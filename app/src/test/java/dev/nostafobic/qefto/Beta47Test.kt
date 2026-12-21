package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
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
 * beta47 (owner): the locked overlay shows and hides with a tap; the unlock slider answers a tap; the Library shows
 * videos two to a row with series grouped. (The floating video box went in 2.1.0, N-352.) Pictures:
 * app/build/screenshots/beta47-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta47Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val queue = listOf(QueueEntry(Uri.parse("content://media/1"), "Dark S01E01.mkv"))
    private val clock = PlayerClock().apply { position = 1_234_000; duration = 3_091_000 }
    private val calls = ArrayList<String>()
    private val actions = object : PlayerActions {
        override fun playPause() { calls += "playPause" }
        override fun seekTo(ms: Long) { calls += "seekTo" }
        override fun skip(ms: Long) { calls += "skip" }
        override fun next() {}
        override fun previous() {}
        override fun jump(index: Int) {}
        override fun cycleRepeat() {}
        override fun toggleShuffle() {}
        override fun setSpeed(speed: Float) {}
        override fun setSleep(minutes: Int) {}
        override fun pip() {}
        override fun close() {}
        override fun fullscreen(on: Boolean) {}
        override fun minimize() { calls += "minimize" }
    }
    private val picture = Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))

    private fun player() = compose.setContent {
        QeftoTheme(dark = true) {
            PlayerUi(PlayerView("Dark S01E01", playing = false, video = true, queue = queue), clock, actions, null, null, false) { m ->
                Box(m.background(picture))
            }
        }
    }

    @Test fun oneTapShowsTheLockedOverlayAndTheNextHidesIt() {
        player()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithContentDescription("Lock screen").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Swipe to unlock").assertExists()
        compose.onRoot().performTouchInput { click(Offset(width / 2f, height * 0.3f)) }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Swipe to unlock").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(Offset(width / 2f, height * 0.3f)) }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Swipe to unlock").assertExists()
    }

    @Test fun aTapOnTheSliderOnlyNudgesIt() {
        player()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithContentDescription("Lock screen").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Swipe to unlock").performTouchInput { click(Offset(30.dp.toPx(), centerY)) }
        compose.mainClock.advanceTimeBy(150)
        shoot("beta47-unlock-nudge")
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithContentDescription("Swipe to unlock").assertExists() // still locked
        compose.onNodeWithContentDescription("Play").assertDoesNotExist()
    }

    @Test fun libraryVideosTwoToARowWithSeriesGrouped() {
        fun item(name: String, w: Int, h: Int, ms: Long, i: Int) =
            LibraryItem(Uri.parse("content://media/external/downloads/$i"), name, "video/x-matroska", 700L shl 20, 1_700_000_000_000 - i * 60_000L, "Video", w, h, ms)
        val items = listOf(
            item("Dark S01E02.mkv", 1920, 1080, 3_091_000, 1), item("Munna Bhai M B B S 2003.mkv", 1920, 800, 9_386_000, 2),
            item("Dark S01E01.mkv", 1920, 1080, 3_091_000, 3), item("John Wick 2.mkv", 3840, 1600, 7_320_000, 4),
            item("John Wick (2014).mkv", 1920, 804, 6_060_000, 5), item("Clip.mp4", 1280, 720, 38_000, 6),
        )
        val entries = VideoGroups.group(items) { it.name }
        compose.setContent { QeftoTheme(dark = true) { Box(Modifier.fillMaxSize().background(dev.nostafobic.qefto.design.QeftoColors.Background)) {
            QeftoLazyPage { videoGrid(entries, onOpen = {}, onGroup = {}, onHold = {}) } } } }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Dark").assertExists()
        compose.onNodeWithText("John Wick").assertExists()
        compose.onAllNodesWithText("2 videos").assertCountEquals(2)
        shoot("beta47-library-grid")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
