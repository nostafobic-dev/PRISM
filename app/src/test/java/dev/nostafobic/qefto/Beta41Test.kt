package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.DpRect
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta40: the owner's recording: in portrait, pressing a skip button showed "10 seconds" on top of that button.
 * beta41 (owner): the badge takes the pressed button's place while it shows (the button fades out and comes back),
 * clear of the other buttons, and taps on that spot keep adding 10 seconds.
 * 2.1.0 rc3 list, part 2 (owner's item 12): the ±10 s buttons are gone, Previous and Next stand in their place; a
 * double tap still skips, and its badge stands where Previous or Next is on that side.
 * Pictures: app/build/screenshots/player-video-skip-{back,forward,thrice}.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta41Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val queue = listOf("Lecture 04.mp4", "Lecture 05.mp4").mapIndexed { i, name -> QueueEntry(Uri.parse("content://media/$i"), name) }
    private val clock = PlayerClock().apply { position = 83_000; duration = 3_091_000; buffered = 120_000 }
    private val skipped = ArrayList<Long>()
    private val actions = object : PlayerActions {
        override fun playPause() {}
        override fun seekTo(ms: Long) {}
        override fun skip(ms: Long) { skipped += ms }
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
    }

    @Test fun skipForwardBadgeStandsInTheButtonsPlace() = press("Next", "Previous", 1, "player-video-skip-forward")

    @Test fun skipBackBadgeStandsInTheButtonsPlace() = press("Previous", "Next", 1, "player-video-skip-back")

    @Test fun tapsOnThatSpotAddUp() {
        press("Next", "Previous", 3, "player-video-skip-thrice")
        assertEquals(listOf(10_000L, 10_000L, 10_000L), skipped)
    }

    private fun press(button: String, other: String, times: Int, picture: String) {
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Lecture 04", playing = true, video = true, index = 0, queue = queue), clock, actions, null, null, false, { null }) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        // The badge's arrows run forever; with the clock held, the screen can settle for the checks below.
        compose.mainClock.autoAdvance = false
        // A double tap on that side of the picture, then single taps there (part 3: each keeps skipping).
        val screen = compose.activity.window.decorView
        val spot = androidx.compose.ui.geometry.Offset(screen.width * (if (button == "Next") 0.88f else 0.12f), screen.height * 0.62f)
        compose.onRoot().performTouchInput { doubleClick(spot) }
        compose.mainClock.advanceTimeBy(150)
        repeat(times - 1) {
            compose.onRoot().performTouchInput { click(spot) }
            compose.mainClock.advanceTimeBy(150)
        }
        val label = compose.onNodeWithText("${times * 10} seconds").getBoundsInRoot().toRect()
        val pressed = compose.onNodeWithContentDescription(button).getBoundsInRoot().toRect()
        assertEquals("the badge stands where $button is", pressed.center.x, label.center.x, 1f)
        // The text sits under the badge's arrows, so it's a little below the badge's middle: within the button's height.
        assertTrue("the badge stands where $button is ($label, $pressed)", label.center.y in pressed.top..pressed.bottom)
        for (name in listOf(other, "Pause")) {
            val bounds = compose.onNodeWithContentDescription(name).getBoundsInRoot().toRect()
            assertFalse("\"${times * 10} seconds\" ($label) covers $name ($bounds)", label.overlaps(bounds))
        }
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$picture.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun DpRect.toRect() = Rect(left.value, top.value, right.value, bottom.value)
}
