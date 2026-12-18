package dev.nostafobic.qefto

import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta95 (the owner's list, batch 2: the player): brightness and volume swipes upright too, the rotate lock keeping full
 * screen on its side, subtitle files that have lines, and Continue watching for cloud videos.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta95Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity

    private val queue = listOf("Dark S01E01.mkv").map { QueueEntry(Uri.parse("content://media/1"), it) }
    private val clock = PlayerClock().apply { position = 1_234_000; duration = 3_091_000 }
    private val calls = ArrayList<String>()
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
        override fun fullscreen(on: Boolean) { calls += "fullscreen $on" }
        override fun setBrightness(level: Float) { calls += "brightness" }
        override fun setVolume(level: Float) { calls += "volume" }
        override fun see(through: Boolean) { calls += "see $through" }
    }

    @Test fun uprightVideosTakeTheSameSwipesAsFullScreen() {
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Dark S01E01", playing = true, video = true, queue = queue), clock, actions, null, null, false, { null }) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFFE07A5F)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        fun swipeAt(x: Float, up: Boolean) = compose.onRoot().performTouchInput {
            // Down: far enough to leave full screen (a short one gives the picture back; Part3Test).
            val from = if (up) height * 0.62f else height * 0.3f
            val to = if (up) height * 0.38f else height * 0.85f
            swipe(Offset(width * x, from), Offset(width * x, to), 350)
        }
        swipeAt(0.15f, up = true)
        compose.mainClock.advanceTimeBy(500)
        assertTrue("the left third is brightness upright too: $calls", "brightness" in calls)
        assertFalse("not the box", calls.any { it.startsWith("see") })
        calls.clear()
        swipeAt(0.85f, up = true)
        compose.mainClock.advanceTimeBy(500)
        assertTrue("the right third is volume: $calls", "volume" in calls)
        calls.clear()
        // The middle third's swipe down leaves: 2.0.1 part 3, this full-height picture is full screen now, so it leads to
        // the upright page (whose own swipe down shrinks it into the box, Part3Test), never straight to the box.
        swipeAt(0.5f, up = false)
        compose.mainClock.advanceTimeBy(FULLSCREEN_DROP_MS + 200L)
        assertTrue("the middle third leaves full screen: $calls", "fullscreen false" in calls)
        assertFalse(calls.contains("brightness") || calls.contains("volume") || calls.contains("see true"))
    }

    @Test fun theRotateLockKeepsFullScreenOnItsSide() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, PlayerRotation.requested(true))
        assertEquals("locked on the usual side", ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, PlayerRotation.requested(true, 90))
        assertEquals("locked on the other side", ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE, PlayerRotation.requested(true, 270))
        assertEquals("starting upright: the usual side", ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, PlayerRotation.requested(true, 0))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, PlayerRotation.requested(false, 90))
    }

    @Test fun aSubtitleFileCountsOnlyWithLines() {
        fun file(name: String, text: String) = File(temp.root, name).apply { writeText(text) }
        assertTrue(CaptionText.hasCues(file("a.vtt", "WEBVTT\n\n00:00:01.000 --> 00:00:02.000\nHello\n")))
        assertTrue(CaptionText.hasCues(file("b.srt", "1\n00:00:01,000 --> 00:00:02,000\nHello\n")))
        assertTrue(CaptionText.hasCues(file("c.ass", "[Events]\nDialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,Hello\n")))
        // What YouTube's subtitle addresses give without the proof yt-dlp makes: a header and nothing else, or nothing.
        assertFalse(CaptionText.hasCues(file("d.vtt", "WEBVTT\nKind: captions\nLanguage: en\n\n")))
        assertFalse(CaptionText.hasCues(file("e.vtt", "")))
    }

    @Test fun cloudVideosStoppedPartWayContinue() {
        PlaybackMemory.reload()
        fun node(id: String, name: String) = CloudNode(id, "root", name, folder = false, encrypted = true, size = 900_000_000,
            mime = "video/x-matroska", modified = 1_000, width = 1920, height = 1080, durationMs = 6_000_000)
        val nodes = listOf(node("a", "Arrival.mkv"), node("b", "Dune.mkv"), node("c", "Heat.mkv"))
        PlaybackMemory.savePosition(context, PlaybackMemory.key("Dune.mkv"), "Dune.mkv", "", 2_400_000, 6_000_000, true)
        val items = nodes.map { cloudLibraryItem(CloudSpace.Cloud, it, dev.nostafobic.qefto.cloud.CloudAccounts.FIRST) }
        assertTrue("streamed from the cloud", items.all { dev.nostafobic.qefto.cloud.CloudStreams.isCloud(it.uri) })
        val going = continuing(context, items)
        assertEquals(listOf("Dune.mkv"), going.map { it.name })
        PlaybackMemory.forgetAll(context)
    }
}
