package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.After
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

/**
 * 2.1.0 rc3 list, part 3 (the owner's item 8; N-335): a tap hides the controls when paused too. The rest of part 3 (the
 * page and the box on one path, the page's swipes, the pull down by the title, the square full-screen pull) went with
 * the player back to 2.0.0's (N-352; Rc11Test). Pictures: rc3list3-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List3Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private class Recorder : PlayerActions {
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

    private val names = listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Holiday in Lisbon.mp4")
    private val queue = names.mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
    private fun video(aspect: Float, playing: Boolean = true) = PlayerView("Dark S01E02", playing = playing, video = true, shaped = true,
        aspect = aspect, wide = aspect > PlayerRotation.WIDE, index = 1, queue = queue)

    private fun player(view: PlayerView, actions: Recorder) {
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(view, PlayerClock().apply { position = 5_000; duration = 600_000 }, actions, null, null, false) { m ->
                        Box(m.background(Color(0xFFE04030)).semantics { contentDescription = "picture" })
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
    }

    private fun picture(): Rect = compose.onNodeWithContentDescription("picture").fetchSemanticsNode().boundsInRoot

    @Test fun aTapHidesTheControlsWhenPausedToo() {
        // Owner's item 8: paused, the controls stayed up whatever was tapped.
        val actions = Recorder()
        player(video(16f / 9, playing = false), actions)
        compose.onNodeWithContentDescription("Full screen").assertExists()
        val p = picture()
        compose.onRoot().performTouchInput { click(Offset(p.center.x, p.top + p.height * 0.2f)) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Full screen").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(Offset(p.center.x, p.top + p.height * 0.2f)) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Full screen").assertExists()
    }
}
