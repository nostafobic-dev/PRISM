package dev.nostafobic.prism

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
import dev.nostafobic.prism.design.PrismTheme
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta40: the owner's recording: in portrait, pressing a skip button showed "10 seconds" on top of that button.
 * Pictures: app/build/screenshots/player-video-skip-{back,forward}.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta40Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val queue = listOf("Lecture 04.mp4", "Lecture 05.mp4").mapIndexed { i, name -> QueueEntry(Uri.parse("content://media/$i"), name) }
    private val clock = PlayerClock().apply { position = 83_000; duration = 3_091_000; buffered = 120_000 }
    private val actions = object : PlayerActions {
        override fun playPause() {}
        override fun seekTo(ms: Long) {}
        override fun skip(ms: Long) {}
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

    @Test fun skipForwardLabelStaysClearOfTheButtons() = press("Forward 10 seconds", "player-video-skip-forward")

    @Test fun skipBackLabelStaysClearOfTheButtons() = press("Back 10 seconds", "player-video-skip-back")

    private fun press(button: String, picture: String) {
        compose.setContent {
            PrismTheme(dark = true) {
                PlayerUi(PlayerView("Lecture 04", playing = true, video = true, index = 0, queue = queue), clock, actions, null, null, false, { null }) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        // The badge's arrows run forever; with the clock held, the screen can settle for the checks below.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(button).performClick()
        compose.mainClock.advanceTimeBy(200)
        val label = compose.onNodeWithText("10 seconds").getBoundsInRoot()
        for (name in listOf("Back 10 seconds", "Forward 10 seconds")) {
            val other = compose.onNodeWithContentDescription(name).getBoundsInRoot()
            assertFalse("\"10 seconds\" ($label) covers $name ($other)", label.toRect().overlaps(other.toRect()))
        }
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$picture.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun DpRect.toRect() = Rect(left.value, top.value, right.value, bottom.value)
}
