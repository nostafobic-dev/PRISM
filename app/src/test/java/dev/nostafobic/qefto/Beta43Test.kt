package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoTheme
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
 * beta43 (owner): subtitles as plain white text, a little lower; swipe sideways to move through the video like VLC
 * and MX Player; a lock against stray touches. Pictures: app/build/screenshots/player-video-{cues,cues-full,locked}.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta43Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val queue = listOf("Lecture 04.mp4", "Lecture 05.mp4").mapIndexed { i, name -> QueueEntry(Uri.parse("content://media/$i"), name) }
    private val clock = PlayerClock().apply { position = 83_000; duration = 3_091_000; buffered = 120_000 }
    private val calls = ArrayList<String>()
    private val actions = object : PlayerActions {
        override fun playPause() { calls += "playPause" }
        override fun seekTo(ms: Long) { calls += "seekTo $ms" }
        override fun skip(ms: Long) { calls += "skip $ms" }
        override fun next() { calls += "next" }
        override fun previous() { calls += "previous" }
        override fun previousItem() { calls += "previousItem" }
        override fun jump(index: Int) {}
        override fun cycleRepeat() {}
        override fun toggleShuffle() {}
        override fun setSpeed(speed: Float) {}
        override fun setSleep(minutes: Int) {}
        override fun pip() {}
        override fun close() {}
        override fun fullscreen(on: Boolean) {}
    }

    private fun show(view: PlayerView = PlayerView("Lecture 04", playing = false, video = true, index = 0, queue = queue, hasNext = true), fullscreen: Boolean = false) {
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(view, clock, actions, null, null, fullscreen) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFFE8E2D0), Color(0xFFF7F3EA), Color(0xFFB9C7D8)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
    }

    @Test fun aSidewaysSwipeMovesThroughTheVideoAndJumpsWhenLifted() {
        show()
        compose.onRoot().performTouchInput {
            down(Offset(width * 0.25f, height * 0.3f))
            repeat(10) { moveBy(Offset(width * 0.05f, 0f)) }
        }
        compose.mainClock.advanceTimeBy(100)
        // The time it would jump by shows while dragging. 2.0.1 part 5: how far a width goes follows the video's length
        // and the finger's speed (Part5Test checks the amounts); beta43's half width was 45 s on any video.
        compose.onNodeWithText("+", substring = true).assertExists()
        assertTrue("no jump until the finger lifts: $calls", calls.none { it.startsWith("seekTo") })
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(100)
        val seek = calls.single { it.startsWith("seekTo") }.removePrefix("seekTo ").toLong()
        // A brisk half width on this 51-minute lecture: past 45 s, and under half of the 8-minute cap. 2.1.1: a swipe starts
        // in small steps, so half a width is less than half of what a whole one moves.
        assertTrue("jumped to $seek", seek in 83_000 + 45_000..83_000 + SwipeSeek.MAX_SPAN_MS / 2)
        assertTrue("a swipe no longer changes videos: $calls", calls.none { it == "next" || it == "previousItem" })
    }

    @Test fun theLockIgnoresTouchesUntilUnlocked() {
        show()
        compose.onNodeWithContentDescription("Lock screen").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Pause").assertDoesNotExist()
        compose.onNodeWithContentDescription("Play").assertDoesNotExist()
        compose.onNodeWithContentDescription("Swipe to unlock").assertExists()
        shoot("player-video-locked")
        // The unlock slider goes away by itself (beta47: after 5 s).
        compose.mainClock.advanceTimeBy(5_500)
        compose.onNodeWithContentDescription("Swipe to unlock").assertDoesNotExist()
        calls.clear()
        // Double taps and swipes do nothing to the video (beta47: each tap shows or hides the overlay, so a double tap
        // shows it and hides it again; a swipe only shows it).
        compose.onRoot().performTouchInput { doubleClick(Offset(width * 0.85f, height * 0.5f)) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Swipe to unlock").assertDoesNotExist()
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.2f, height * 0.3f), Offset(width * 0.8f, height * 0.3f), 300) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(emptyList<String>(), calls)
        // beta46: unlocking takes a swipe along the slider.
        compose.onNodeWithContentDescription("Swipe to unlock").assertExists()
        compose.onNodeWithContentDescription("Swipe to unlock").performTouchInput {
            swipe(Offset(30.dp.toPx(), centerY), Offset(width - 10f, centerY), 400)
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Play").assertExists()
        compose.onNodeWithContentDescription("Lock screen").assertExists()
    }

    @Test fun subtitlesUpright() {
        show(PlayerView("Lecture 04", playing = true, video = true, index = 0, queue = queue, cue = "Where are you going?\nTo the river, before it gets dark."))
        compose.mainClock.advanceTimeBy(4_000) // the controls hide; the subtitles sit low
        shoot("player-video-cues")
    }

    @Test fun subtitlesFullScreen() {
        show(PlayerView("Lecture 04", playing = true, video = true, index = 0, queue = queue, cue = "Where are you going?\nTo the river, before it gets dark."), fullscreen = true)
        compose.mainClock.advanceTimeBy(4_000)
        shoot("player-video-cues-full")
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
