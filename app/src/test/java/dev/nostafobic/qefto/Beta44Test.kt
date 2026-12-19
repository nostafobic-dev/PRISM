package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta44: long videos the 10-second buttons and the seek bar couldn't move in. Hour-plus MP4, MKV and TS files made
 * properly can be jumped in (checked while fixing this); a video saved in pieces without an index can't, at any
 * length. Samples in src/test/resources/media: indexed.mp4/.mkv (fine), pieces.mp4 (fragmented, no sidx) and
 * piped.mkv (no cues). Picture: app/build/screenshots/player-video-no-index.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta44Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()

    private fun sample(name: String) = File(javaClass.getResource("/media/$name")!!.toURI())

    @Test fun theCheckAgreesWithThePlayer() {
        assertEquals(true, MediaIndex.seekable(sample("indexed.mp4")))
        assertEquals(true, MediaIndex.seekable(sample("indexed.mkv")))
        assertEquals(false, MediaIndex.seekable(sample("pieces.mp4")))
        assertEquals(false, MediaIndex.seekable(sample("piped.mkv")))
        assertEquals(null, MediaIndex.seekable(temp.newFile("notes.txt").apply { writeText("not a video") }))
    }

    @Test fun theFixCopiesEveryStreamIntoTheSameKindOfFile() {
        assertEquals("mp4", MediaIndex.fixedExtension("Live replay.mp4"))
        assertEquals("mkv", MediaIndex.fixedExtension("Episode.MKV"))
        assertEquals("mkv", MediaIndex.fixedExtension("old clip.flv"))
        val mp4 = MediaIndex.remuxArguments("/in.mp4", "/out.mp4")
        assertTrue(mp4.containsAll(listOf("-map", "0", "-c", "copy", "+faststart")))
        assertFalse("nothing is re-encoded", mp4.any { it.startsWith("libx") || it == "-crf" })
        assertFalse(MediaIndex.remuxArguments("/in.mkv", "/out.mkv").contains("+faststart"))
    }

    @Test fun theFixMakesBothKindsJumpable() {
        // With the computer's FFmpeg (the phone uses the bundled one with the same arguments).
        val ffmpeg = listOf("/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg").map(::File).firstOrNull { it.canExecute() }
        assumeTrue("FFmpeg isn't installed here", ffmpeg != null)
        for ((name, ext) in listOf("pieces.mp4" to "mp4", "piped.mkv" to "mkv")) {
            val out = File(temp.root, "fixed-$name.$ext")
            val process = ProcessBuilder(listOf(ffmpeg!!.path) + MediaIndex.remuxArguments(sample(name).path, out.path)).redirectErrorStream(true).start()
            process.inputStream.readBytes()
            assertEquals("ffmpeg for $name", 0, process.waitFor())
            assertEquals("$name after the fix", true, MediaIndex.seekable(out))
        }
    }

    @Test fun thePlayerSaysWhyAndOffersTheFix() {
        val calls = ArrayList<String>()
        val actions = object : PlayerActions {
            override fun playPause() {}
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
            override val fixSeeking: (() -> Unit) get() = { calls += "fix" }
        }
        val clock = PlayerClock().apply { position = 600_000; duration = 4_380_000 }
        val queue = listOf(QueueEntry(Uri.parse("content://media/1"), "Live replay.mp4"))
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Live replay", playing = false, video = true, queue = queue, unseekable = true), clock, actions, null, null, false, { null }) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("saved without an index", substring = true).assertExists()
        // 2.1.0 rc3 list, part 2: no ±10 s buttons any more; a double tap asks the same of a video that can't jump.
        val root = compose.activity.window.decorView
        compose.onRoot().performTouchInput { doubleClick(androidx.compose.ui.geometry.Offset(root.width * 0.88f, root.height * 0.62f)) }
        compose.mainClock.advanceTimeBy(300)
        assertEquals("a button that can't work doesn't pretend to", emptyList<String>(), calls)
        shoot("player-video-no-index")
        compose.onNodeWithText("Fix").performClick()
        assertEquals(listOf("fix"), calls)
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
