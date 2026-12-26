package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
import kotlin.math.abs

/**
 * 2.2.1: the lock over a video answers the finger at once, measured in the player itself, frame by frame (16 ms each):
 * where the lock is when a finger lands and while it moves, how much is worked out anew for each move, and when it opens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SwipeUnlockTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val clock = PlayerClock().apply { position = 1_234_000; duration = 3_091_000 }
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
        override fun toggleRotationLock() {}
    }

    private fun lock() {
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Harbour", playing = false, video = true, queue = listOf(QueueEntry(Uri.parse("content://media/1"), "Harbour.mp4"))), clock, actions, null, null, false) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Lock screen").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private val bar get() = compose.onNodeWithContentDescription("Swipe to unlock")
    private fun frames(n: Int) = repeat(n) { compose.mainClock.advanceTimeByFrame() }
    private fun locked(yes: Boolean) = compose.onAllNodesWithContentDescription("Swipe to unlock").assertCountEquals(if (yes) 1 else 0)

    /** Where the white lock's middle is along the bar, in dp from the bar's left, as drawn; [bright] is less while the bar fades. */
    private fun knob(bright: Int = 245): Float = knobOrNull(bright) ?: error("the lock isn't drawn")
    private fun knobOrNull(bright: Int): Float? {
        val at = bar.fetchSemanticsNode().boundsInWindow
        val density = compose.density.density
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        // Above the label's letters, where only the lock is white.
        val y = (at.center.y - 20 * density).toInt()
        val white = (at.left.toInt()..at.right.toInt()).filter { x -> bitmap.getPixel(x, y).let { minOf(it shr 16 and 255, it shr 8 and 255, it and 255) > bright } }
        if (white.isEmpty()) return null
        return ((white.first() + white.last()) / 2f - at.left) / density
    }

    @Test fun theLockIsUnderTheFingerAtOnce() {
        lock()
        val finger = 140f
        bar.performTouchInput { down(Offset(finger.dp.toPx(), centerY)) }
        frames(5)
        val landed = knob()
        // Then it keeps up: a frame after each move it's where the finger is.
        val lag = (1..8).map { i -> bar.performTouchInput { moveBy(Offset(6.dp.toPx(), 0f)) }; frames(1); abs(knob() - (finger + 6 * i)) }
        println("landed at $landed for $finger; behind while moving: ${lag.map { "%.1f".format(it) }}")
        assertEquals("80 ms after it lands, before it moves", finger, landed, 2f)
        assertTrue("never behind it: $lag", lag.all { it <= 2f })
        bar.performTouchInput { up() }
        frames(60)
        assertEquals("let go, it's back", 30f, knob(), 1f)
        locked(true)
    }

    /** Each move made the whole player work itself out anew, over a playing video. */
    @Test fun aMoveWorksNothingOutAnew() {
        lock()
        frames(12)
        fun changes() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }
        val before = changes()
        bar.performTouchInput { down(Offset(60.dp.toPx(), centerY)) }
        frames(6)
        repeat(20) { bar.performTouchInput { moveBy(Offset(4.dp.toPx(), 0f)) }; frames(1) }
        assertEquals("compositions for a touch and 20 moves", 0L, changes() - before)
        bar.performTouchInput { up() }
    }

    @Test fun atTheEndItOpensAtOnce() {
        lock()
        bar.performTouchInput { down(Offset(100.dp.toPx(), centerY)) }
        repeat(8) { bar.performTouchInput { moveBy(Offset(18.dp.toPx(), 0f)) }; frames(1) }
        // A frame later the buttons are on their way in, and the lock is still at the end: it went back to the start and
        // stood there, over the buttons, for a fifth of a second.
        frames(1)
        compose.onAllNodesWithContentDescription("Play").assertCountEquals(1)
        val seen = ArrayList<Float>()
        while (compose.onAllNodesWithContentDescription("Swipe to unlock").fetchSemanticsNodes().isNotEmpty()) { knobOrNull(150)?.let { seen += it }; frames(1); assertTrue("gone in a blink", seen.size < 8) }
        println("the lock while the bar goes: $seen")
        assertTrue("it stays at the end as it goes: $seen", seen.isNotEmpty() && seen.all { it > 225f })
    }

    /** A quick swipe that lifts early was a miss: the lock went back. */
    @Test fun aQuickSwipeOpensAndASlowHalfDoesNot() {
        lock()
        fun swipe(ms: Long) = bar.performTouchInput { down(Offset(40.dp.toPx(), centerY)); repeat(8) { moveBy(Offset(16.dp.toPx(), 0f), ms / 8) }; up() }
        swipe(640)
        frames(60)
        locked(true)
        swipe(96)
        frames(60)
        locked(false)
    }

    /** It goes after 5 s, but not from under a finger. */
    @Test fun itStaysWhileAFingerIsOnIt() {
        lock()
        bar.performTouchInput { down(Offset(100.dp.toPx(), centerY)) }
        compose.mainClock.advanceTimeBy(7_000)
        locked(true)
        bar.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(6_000)
        locked(false)
    }
}
