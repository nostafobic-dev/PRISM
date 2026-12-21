package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * 2.0.1 part 3 (the owner's item 10, N-319): a seek shows only the loading mark. The rest of part 3 (the YouTube-like
 * page, the steps down to the box, taps that kept skipping) went with 2.1.0's player back to 2.0.0's (N-352; Rc11Test).
 * Pictures: part3-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Part3Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val density get() = compose.activity.resources.displayMetrics.density

    private fun save(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private class Recorder : PlayerActions {
        val events = ArrayList<String>()
        override fun playPause() { events += "playPause" }
        override fun seekTo(ms: Long) {}
        override fun skip(ms: Long) { events += "skip:$ms" }
        override fun next() {}
        override fun previous() {}
        override fun jump(index: Int) {}
        override fun cycleRepeat() {}
        override fun toggleShuffle() {}
        override fun setSpeed(speed: Float) {}
        override fun setSleep(minutes: Int) {}
        override fun pip() {}
        override fun close() {}
        override fun fullscreen(on: Boolean) { events += "fullscreen:$on" }
        override fun minimize() { events += "minimize" }
    }

    private val names = listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Dark S01E03.mkv", "Holiday in Lisbon.mp4", "Concert.mp4", "Birthday.mp4")
    private val queue = names.mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
    private val video = PlayerView("Dark S01E02", playing = true, video = true, shaped = true, aspect = 16f / 9, wide = true, index = 1, queue = queue,
        details = VideoDetails(1920, 1080, 23.976f, "HEVC", "AAC", 2))

    @Test fun aSeekShowsOnlyTheLoadingMark() {
        var view by mutableStateOf(video)
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(view, PlayerClock().apply { position = 5_000; duration = 600_000 }, Recorder(), null, null, false) { m -> Box(m) }
                }
            }
        }
        // Playing: the controls go after a few seconds.
        compose.mainClock.advanceTimeBy(4_500)
        compose.onNodeWithContentDescription("Previous").assertDoesNotExist()
        // A jump: the player loads (not playing for that moment). Only the loading mark shows; the controls stay away.
        compose.runOnIdle { view = video.copy(playing = false, buffering = true) }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Previous").assertDoesNotExist()
        save("part3-seek-loading")
        compose.runOnIdle { view = video }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Previous").assertDoesNotExist()
        // Paused by the user: they come up, as before.
        compose.runOnIdle { view = video.copy(playing = false) }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Previous").assertExists()
    }
}
