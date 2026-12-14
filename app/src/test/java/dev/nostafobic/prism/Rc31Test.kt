package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.media3.common.Format
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SectionCard
import dev.nostafobic.prism.design.SectionLabel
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
 * rc31 (owner's batch, 2026-12-14): minimizing a sideways video, and opening one from the floating box, no longer turn
 * the screen over black and spin the picture into place (N-304); a long audio track's name no longer stands "Audio" on
 * end in Audio and subtitles; the subtitle picked for a video is kept for that video. Pictures: rc31-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc31Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context get() = compose.activity

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val longTrack = "English / DDP 5.1 / 640Kbps / 48 kHz / 4kHDR / Original audio / Dolby Digital Plus"

    @Test fun aLongTrackNameLeavesTheTitleOnOneLine() {
        // The owner's screenshot: "Audio" broke into a column of letters beside the chosen track's long name.
        compose.setContent {
            PrismTheme(dark = false) {
                Column(Modifier.padding(16.dp).width(340.dp)) {
                    SectionCard("Audio", icon = R.drawable.ic_sound, value = longTrack)
                    SectionLabel("Day theme", longTrack, R.drawable.ic_sound)
                }
            }
        }
        compose.waitForIdle()
        for (title in listOf("Audio", "Day theme")) {
            val box = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("$title stays on one line (${box.width} × ${box.height})", box.width > box.height * 1.4f)
        }
        // The value takes at most half the row and ends in "…".
        val card = compose.onNodeWithText("Audio", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val values = compose.onAllNodes(androidx.compose.ui.test.hasText(longTrack), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(2, values.size)
        val width = with(compose.density) { 340.dp.toPx() }
        values.forEach { assertTrue("the value is cut short (${it.boundsInRoot.width} of $width)", it.boundsInRoot.width <= width * 0.5f + 1f) }
        assertTrue(card.left > 0f)
        save(frame(), "rc31-long-track")
    }

    @Test fun theSubtitlePickedForAVideoIsKeptForIt() {
        fun f(language: String?, label: String? = null) = Format.Builder().setLanguage(language).setLabel(label).build()
        // Two unnamed English tracks (full and SDH), French, and a file loaded from the phone.
        val tracks = listOf("0:0" to f("en"), "1:0" to f("en"), "2:0" to f("fr", "Français"), "3:0" to f(null, "Dark S01E01 · file"))
        val second = PlayerSubtitles.Choice.Track("en", "", 1)
        assertEquals("the second of the two alike", "1:0", PlayerSubtitles.find(tracks, second))
        assertEquals("1:0", PlayerSubtitles.find(tracks, PlayerSubtitles.Choice.Track("eng", "", 1)))
        assertEquals("by language and label", "2:0", PlayerSubtitles.find(tracks, PlayerSubtitles.Choice.Track("fr", "Français", 0)))
        assertEquals("a loaded file by its label", "3:0",
            PlayerSubtitles.find(tracks, PlayerSubtitles.Choice.File("content://x/sub.srt", "application/x-subrip", "Dark S01E01 · file")))
        assertNull("a track the file doesn't have", PlayerSubtitles.find(tracks, PlayerSubtitles.Choice.Track("de", "", 0)))
        // Kept as it was picked, and after PRISM restarts.
        val choices = listOf(PlayerSubtitles.Choice.Off, second, PlayerSubtitles.Choice.File("content://x/sub.srt", "application/x-subrip", "sub · file"))
        choices.forEach { assertEquals(it, PlayerSubtitles.decode(PlayerSubtitles.encode(it))) }
        assertNull(PlayerSubtitles.decode("en"))
        val key = PlaybackMemory.key("Dark S01E01.mkv")
        PlaybackMemory.saveSubtitle(context, key, "Dark S01E01.mkv", second)
        PlaybackMemory.saveSubtitle(context, PlaybackMemory.key("Dark S01E02.mkv"), "Dark S01E02.mkv", PlayerSubtitles.Choice.Off)
        PlaybackMemory.reload()
        assertEquals(second, PlaybackMemory.subtitleFor(context, key))
        assertEquals(PlayerSubtitles.Choice.Off, PlaybackMemory.subtitleFor(context, PlaybackMemory.key("Dark S01E02.mkv")))
        assertNull(PlaybackMemory.subtitleFor(context, PlaybackMemory.key("Another.mkv")))
    }

    @Test fun aWideVideoFromTheBoxOpensInFullScreenAtOnce() {
        assertTrue(PlayerRotation.opensFullScreen(16f / 9, rotationLocked = false, landscapeNow = false))
        assertFalse("the rotate lock keeps it upright", PlayerRotation.opensFullScreen(16f / 9, rotationLocked = true, landscapeNow = false))
        assertFalse("an upright video grows upright", PlayerRotation.opensFullScreen(9f / 16, rotationLocked = false, landscapeNow = false))
        assertFalse("no shape known", PlayerRotation.opensFullScreen(0f, rotationLocked = false, landscapeNow = false))
        assertFalse("already sideways: nothing turns", PlayerRotation.opensFullScreen(16f / 9, rotationLocked = false, landscapeNow = true))
    }

    @Test fun noWindowTurnsThePictureOverBlack() {
        val main = File("src/main/java/dev/nostafobic/prism").takeIf { it.isDirectory } ?: File("app/src/main/java/dev/nostafobic/prism")
        for (name in listOf("PrismActivity.kt", "PlayerActivity.kt", "watch/WatchActivity.kt"))
            assertTrue("$name cuts when the screen turns", File(main, name).readText().contains("ROTATION_ANIMATION_JUMPCUT"))
        // The picture isn't started turned and spun into place after the screen turns (beta21's turn).
        assertFalse(File(main, "PlayerUi.kt").readText().contains("turnedFrom"))
    }

    @Test fun minimizingFromFullScreenNeverShowsThePageSideways() {
        val events = ArrayList<String>()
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
            override fun fullscreen(on: Boolean) { events += "fullscreen:$on" }
            override fun minimize() { events += "minimize" }
            override fun see(through: Boolean) { events += "see:$through" }
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                Box {
                    PlayerUi(PlayerView("Movie", playing = true, video = true, shaped = true, aspect = 16f / 9, index = 0,
                        queue = listOf(QueueEntry(android.net.Uri.parse("content://media/1"), "Movie.mkv"))),
                        PlayerClock().apply { position = 5_000; duration = 600_000 }, actions, null, null, true, { null }) { m -> Box(m) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        events.clear()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(FULLSCREEN_DROP_MS + 120L)
        // Closed straight from full screen: never see-through (the page behind would show sideways), never turned upright.
        assertEquals(listOf("minimize"), events)
    }
}
