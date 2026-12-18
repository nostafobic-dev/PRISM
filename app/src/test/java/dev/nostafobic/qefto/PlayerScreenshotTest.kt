package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.common.Player
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The player screen with fake media, for layout checks without a device (app/build/screenshots/player-*.png). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PlayerScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val queue = listOf("Midnight drive.m4a", "Golden hour.mp3", "Neon rain.opus", "Lecture 04.mp4", "Tide.flac")
        .mapIndexed { i, name -> QueueEntry(Uri.parse("content://media/$i"), name) }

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

    private fun cover(): Bitmap = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawRect(0f, 0f, 600f, 600f, Paint().apply {
            shader = LinearGradient(0f, 0f, 600f, 600f, intArrayOf(0xFF7A3CFF.toInt(), 0xFFFF3C8A.toInt(), 0xFFFFB86B.toInt()), null, Shader.TileMode.CLAMP)
        })
    }

    private val clock = PlayerClock().apply { position = 83_000; duration = 214_000; buffered = 120_000 }

    @Test fun audio() {
        val art = cover()
        shoot("player-audio", PlayerView("Golden hour", playing = true, index = 1, queue = queue, repeat = Player.REPEAT_MODE_ALL, speed = 1.25f),
            art.asImageBitmap(), PlayerArt.tint(art), fullscreen = false)
    }

    @Test fun audioDark() {
        val art = cover()
        shoot("player-audio-dark", PlayerView("Golden hour", playing = true, index = 1, queue = queue, repeat = Player.REPEAT_MODE_ALL, speed = 1.25f),
            art.asImageBitmap(), PlayerArt.tint(art), fullscreen = false, dark = true)
    }

    @Test fun videoDark() = shoot("player-video-dark", PlayerView("Lecture 04", playing = false, video = true, index = 3, queue = queue),
        null, Color(0xFF3C7AFF), fullscreen = false, dark = true)

    @Test fun audioWithoutCover() =
        shoot("player-audio-nocover", PlayerView("Neon rain", playing = false, index = 2, queue = queue), null, null, fullscreen = false)

    @Test fun video() = shoot("player-video", PlayerView("Lecture 04", playing = false, video = true, index = 3, queue = queue,
        sleep = PlaybackService.Sleep(endOfItem = true)), null, Color(0xFF3C7AFF), fullscreen = false)

    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    @Test fun videoFullscreen() = shoot("player-video-full", PlayerView("Lecture 04", playing = false, video = true, index = 3, queue = queue),
        null, null, fullscreen = true)

    private fun shoot(name: String, view: PlayerView, art: androidx.compose.ui.graphics.ImageBitmap?, tint: Color?, fullscreen: Boolean, dark: Boolean = false) {
        compose.setContent {
            QeftoTheme(dark = dark) {
                PlayerUi(view, clock, actions, art, tint, fullscreen, { null }) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
