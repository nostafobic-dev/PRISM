package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.nostafobic.qefto.design.GlassSeekBar
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * beta90 (owner: "add those optional ideas"): Up next between videos, with a 5-second countdown (Play now, Cancel),
 * (beta91: the seek previews were dropped at the owner's word). Pictures: app/build/screenshots/beta90-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta90Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun exo() = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(context), QeftoExtractors())).build()

    private fun media(name: String): MediaItem {
        val uri = Uri.fromFile(File(javaClass.getResource("/subs/$name")!!.toURI()))
        return MediaItem.Builder().setUri(uri).setMediaId(uri.toString()).setMediaMetadata(MediaMetadata.Builder().setTitle(name).build()).build()
    }

    /**
     * Lets [max] steps of 50 ms pass, or, with [until], steps until it holds. The player decodes on its own thread in
     * real time, so a wait for it is bounded by 30 s of real time, not a count of steps: GitHub's slower machines
     * (2 cores) needed more steps than a count allowed and failed now and then.
     */
    private fun idle(max: Int = 120, until: (() -> Boolean)? = null) {
        val deadline = System.nanoTime() + 30_000_000_000L
        var n = 0
        while (if (until == null) n++ < max else System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)); Thread.sleep(3)
            if (until?.invoke() == true) return
        }
    }

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun aVideoEndsWithUpNextThenTheNextPlays() {
        val p = exo()
        val upNext = UpNext(p).also(p::addListener)
        p.setMediaItems(listOf(media("twoaudio.mkv"), media("subonly-default.mkv")))
        p.prepare(); p.play()
        idle { p.playbackState == androidx.media3.common.Player.STATE_READY && p.pauseAtEndOfMediaItems }
        assertTrue("a video with another after it stops at its end", p.pauseAtEndOfMediaItems)
        p.seekTo(73_500)
        idle { UpNext.card.value != null }
        val card = UpNext.card.value
        assertNotNull("Up next shows", card)
        assertEquals("subonly-default", card!!.title)
        assertEquals("still on the first video, at its end", 0, p.currentMediaItemIndex)
        // Cancel: it stays where it is.
        upNext.cancel()
        idle(max = 140)
        assertNull(UpNext.card.value)
        assertEquals(0, p.currentMediaItemIndex)
        // Again, and let the 5 s run out: the next one plays.
        p.seekTo(73_500); p.play()
        idle { UpNext.card.value != null }
        assertNotNull(UpNext.card.value)
        idle { p.currentMediaItemIndex == 1 }
        assertEquals(1, p.currentMediaItemIndex)
        assertTrue(p.playWhenReady)
        assertNull(UpNext.card.value)
        upNext.release(); p.release()
    }

    @Test fun songsAndFilesWithoutAPictureGoStraightOn() {
        val p = exo()
        p.addListener(UpNext(p))
        p.setMediaItems(listOf(media("subonly-default.mkv"), media("subonly-nodefault.mkv")))
        p.prepare(); p.play()
        idle { p.currentMediaItemIndex == 1 }
        assertEquals(1, p.currentMediaItemIndex)
        assertTrue(!p.pauseAtEndOfMediaItems)
        assertNull(UpNext.card.value)
        p.release()
    }

    @Test fun theUpNextCardCountsDown() {
        compose.mainClock.autoAdvance = false
        var played = false; var cancelled = false
        val actions = object : PlayerActions {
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
            override fun playNext() { played = true }
            override fun cancelNext() { cancelled = true }
        }
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Dark S01E01", playing = false, video = true, shaped = true, aspect = 16f / 9, index = 0,
                    queue = listOf(QueueEntry(Uri.parse("content://media/1"), "Dark S01E01.mkv"), QueueEntry(Uri.parse("content://media/2"), "Dark S01E02.mkv")),
                    upNext = UpNext.Card("Dark S01E02", android.os.SystemClock.uptimeMillis() + 5_000)),
                    PlayerClock().apply { position = 3_100_000; duration = 3_100_000 }, actions, null, null, false, { null }) { m -> Box(m.background(Color(0xFF203050))) }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        assertTrue(compose.onAllNodesWithText("Up next").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Dark S01E02").fetchSemanticsNodes().isNotEmpty())
        save(frame(), "beta90-up-next")
        compose.onNodeWithText("Play now").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Cancel").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(played); assertTrue(cancelled)
    }

}
