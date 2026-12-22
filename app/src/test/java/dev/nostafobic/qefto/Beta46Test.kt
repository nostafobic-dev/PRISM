package dev.nostafobic.qefto

import android.content.pm.ActivityInfo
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
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoTheme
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
 * beta46 (owner): the lock like VLC's idea, swipe to unlock, with the progress shown but not draggable while locked;
 * and a rotate lock. Pictures: app/build/screenshots/player-video-locked-{upright,full}.png, player-video-rotate-lock.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta46Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val queue = listOf("Dark S01E01.mkv").map { QueueEntry(Uri.parse("content://media/1"), it) }
    private val clock = PlayerClock().apply { position = 1_234_000; duration = 3_091_000; buffered = 1_400_000 }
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
        override fun toggleRotationLock() { calls += "rotationLock" }
    }

    private fun show(fullscreen: Boolean = false, rotationLocked: Boolean = false) {
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Dark S01E01", playing = false, video = true, queue = queue, rotationLocked = rotationLocked), clock, actions, null, null, fullscreen) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
    }

    private fun lock() {
        compose.onNodeWithContentDescription("Lock screen").performClick()
        compose.mainClock.advanceTimeBy(500)
    }

    private fun slide(fraction: Float) = compose.onNodeWithContentDescription("Swipe to unlock").performTouchInput {
        val from = 30.dp.toPx()
        swipe(Offset(from, centerY), Offset(from + (width - 2 * from) * fraction, centerY), 400)
    }

    @Test fun lockedShowsWhatsPlayingAndHowFar() {
        show()
        lock()
        compose.onNodeWithText("Dark S01E01").assertExists()
        compose.onNodeWithText("20:34").assertExists() // where it is
        compose.onNodeWithText("−30:57").assertExists() // what's left
        compose.onNodeWithContentDescription("Progress").assertExists()
        shoot("player-video-locked-upright")
        calls.clear()
        // The line only shows: dragging along it while locked does nothing.
        compose.onNodeWithContentDescription("Progress").performTouchInput { swipe(centerLeft, centerRight, 300) }
        compose.mainClock.advanceTimeBy(300)
        assertEquals(emptyList<String>(), calls)
    }

    @Test fun lockedFullScreen() {
        // The checkup's E10 (N-367): full screen's first swipe hint hides the buttons; it has been seen here.
        compose.activity.getSharedPreferences("qefto.player", 0).edit().putInt("zoneIntro", ZONE_INTRO_TIMES).commit()
        show(fullscreen = true)
        lock()
        shoot("player-video-locked-full")
    }

    @Test fun onlyAFullSwipeUnlocks() {
        show()
        lock()
        slide(0.5f)
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithContentDescription("Play").assertDoesNotExist() // still locked
        compose.onNodeWithContentDescription("Swipe to unlock").assertExists()
        slide(1f)
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithContentDescription("Play").assertExists()
        compose.onNodeWithContentDescription("Swipe to unlock").assertDoesNotExist()
    }

    @Test fun theRotateLockButton() {
        show(rotationLocked = true)
        compose.onNodeWithContentDescription("Rotate lock").performClick()
        assertEquals(listOf("rotationLock"), calls)
        shoot("player-video-rotate-lock")
    }

    @Test fun whatTheRotateLockStops() {
        // Off: a wide video turns the screen and turning the phone changes the mode. On: neither.
        assertTrue(PlayerRotation.fitsVideo(rotationLocked = false))
        assertTrue(PlayerRotation.followsPhone(rotationLocked = false))
        assertFalse(PlayerRotation.fitsVideo(rotationLocked = true))
        assertFalse(PlayerRotation.followsPhone(rotationLocked = true))
        // Full screen always turns between its two sides; upright stays upright.
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, PlayerRotation.requested(fullscreen = true))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, PlayerRotation.requested(fullscreen = false))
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
