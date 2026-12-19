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
 * beta47 (owner): the locked overlay shows and hides with a tap; the unlock slider answers a tap; the video mini
 * player floats in a box of its own shape (like YouTube's) that the player shrinks onto and grows out of; the
 * Library shows videos two to a row with series grouped. Pictures: app/build/screenshots/beta47-*.png.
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

    private fun player(fromMini: Rect? = null, page: Boolean = false) = compose.setContent {
        QeftoTheme(dark = true) {
            PlayerUi(PlayerView("Dark S01E01", playing = false, video = true, queue = queue), clock, actions, null, null, false, { null }, fromMini = fromMini, page = page) { m ->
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

    @Test fun theMiniBoxTakesTheVideosShape() {
        val wide = MiniBox.size(411.dp, 16f / 9)
        assertEquals(189f, wide.width.value, 0.5f)
        assertEquals(106f, wide.height.value, 0.5f)
        val upright = MiniBox.size(411.dp, 9f / 16)
        assertEquals(200f, upright.height.value, 0.5f) // never taller than 200 dp
        assertEquals(112.5f, upright.width.value, 0.5f)
        // Bottom right, above the tab bar, a margin from the edge.
        val d = Density(3f)
        MiniBox.start = false
        val r = MiniBox.rect(1233f, 2673f, 72f, 16f / 9, d)
        assertEquals(1233f - 16 * 3f, r.right, 1f)
        assertEquals(2673f - 72f - MiniBox.Lift.value * 3f, r.bottom, 1f)
        // 2.1.0 rc3 list, part 3: sized from the shell's slot (the screen less 16 dp each side), as the box itself is,
        // so the picture lands exactly on it (it was sized from the whole width, 15 dp off).
        assertEquals(MiniBox.size(411.dp - 32.dp, 16f / 9).width.value * 3, r.width, 2f)
    }

    @Test fun theVideoGrowsOutOfTheMiniBox() {
        val from = MiniBox.rect(1233f, 2673f, 0f, 16f / 9, Density(3f))
        compose.mainClock.autoAdvance = false
        player(fromMini = from)
        compose.mainClock.advanceTimeBy(16)
        shoot("beta47-grow-start")
        compose.mainClock.advanceTimeBy(140)
        shoot("beta47-grow-middle")
        compose.mainClock.advanceTimeBy(600)
        shoot("beta47-grow-end")
    }

    @Test fun minimizingShrinksOntoTheMiniBoxThenHandsOver() {
        // 2.0.1 part 3: the upright page shrinks into the box (full screen leads to the page first).
        player(page = true)
        compose.mainClock.advanceTimeBy(800)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Minimize player").performClick()
        compose.mainClock.advanceTimeBy(150)
        shoot("beta47-shrink-middle")
        assertTrue("not before the picture has shrunk", calls.none { it == "minimize" })
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf("minimize"), calls.filter { it == "minimize" })
        assertTrue("the box then appears in place", MiniBox.handedOver())
    }

    @Test fun theFloatingMiniBox() {
        val exo = ExoPlayer.Builder(compose.activity).build()
        try {
            compose.setContent {
                QeftoTheme(dark = true) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF15151A))) {
                        FloatingVideo(exo, MiniState(title = "Dark S01E01", playing = true, video = true, aspect = 16f / 9), { 0.4f },
                            Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 82.dp))
                    }
                }
            }
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithContentDescription("Pause").assertExists()
            compose.onNodeWithContentDescription("Stop and close the player").assertExists()
            shoot("beta47-mini-box")
        } finally { exo.release() }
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
