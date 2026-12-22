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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 2.1.0, the owner's rc10 list, part 2 (N-352): the player back to 2.0.0's. No page, box or minimize: ⌄ and Back close
 * a video and stop it, the middle's swipe down does nothing, full screen is the wide video's button again. Play as
 * audio (⋯ › Audio only): the video's sound on the song screen, its picture off, Play as video to go back, and Always
 * play videos as audio, kept. Pictures: app/build/screenshots/rc10player-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc10PlayerTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun save(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A pop-up is a window of its own: the newest window's picture. */
    private fun saveTop(name: String) {
        compose.waitForIdle()
        val global = Class.forName("android.view.WindowManagerGlobal")
        @Suppress("UNCHECKED_CAST")
        val views = global.getMethod("getWindowViews").invoke(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
        val root = views.last()
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private class Recorder : PlayerActions {
        val events = ArrayList<String>()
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
        override fun close() { events += "close" }
        override fun fullscreen(on: Boolean) { events += "fullscreen:$on" }
        override fun minimize() { events += "minimize" }
        override fun stop() { events += "stop" }
        override fun playAsAudio(on: Boolean) { events += "audio:$on" }
        override fun setAlwaysAudio(on: Boolean) { events += "always:$on" }
        override fun setBrightness(level: Float) { events += "brightness" }
        override fun setVolume(level: Float) { events += "volume" }
    }

    private val queue = listOf("Dark S01E01.mkv", "Dark S01E02.mkv").mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
    private val wide = PlayerView("Dark S01E02", playing = true, video = true, shaped = true, aspect = 16f / 9, wide = true, index = 1, queue = queue,
        details = VideoDetails(1920, 1080, 23.976f, "HEVC", "AAC", 2), hasPrevious = true)
    private val tall = wide.copy(title = "Holiday reel", aspect = 9f / 16, wide = false)

    private fun player(view: () -> PlayerView, actions: Recorder, fullscreen: () -> Boolean = { false }) {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(view(), PlayerClock().apply { position = 60_000; duration = 3_120_000 }, actions, null, null, fullscreen()) { m ->
                        Box(m.background(Color(0xFF2C5364)))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
    }

    @Test fun theChevronClosesTheVideoAndStopsIt() {
        val actions = Recorder()
        player({ wide.copy(playing = false) }, actions)
        save("rc10player-upright")
        compose.onNodeWithContentDescription("Minimize player").assertDoesNotExist()
        compose.onNodeWithContentDescription("Close player").performClick()
        compose.mainClock.advanceTimeBy(400)
        assertEquals(listOf("stop"), actions.events)
    }

    @Test fun backClosesTheVideoUprightAndInFullScreen() {
        val actions = Recorder()
        var fullscreen by mutableStateOf(false)
        player({ wide }, actions) { fullscreen }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(400)
        assertEquals("upright: Back closes, never minimizes", listOf("stop"), actions.events)
        compose.runOnIdle { fullscreen = true }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(400)
        assertEquals("full screen: Back closes too, no step back to a page", listOf("stop", "stop"), actions.events)
    }

    @Test fun theMiddlesSwipeDownDoesNothing() {
        val actions = Recorder()
        player({ wide }, actions, { true })
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.5f, height * 0.25f), Offset(width * 0.5f, height * 0.9f), 300) }
        compose.mainClock.advanceTimeBy(800)
        assertTrue("no minimize, no leaving full screen: ${actions.events}", actions.events.isEmpty())
        // The sides still set brightness and volume.
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.1f, height * 0.7f), Offset(width * 0.1f, height * 0.4f), 300) }
        compose.mainClock.advanceTimeBy(400)
        assertTrue("brightness: ${actions.events}", actions.events.isNotEmpty() && actions.events.all { it == "brightness" })
    }

    @Test fun fullScreenIsTheWideVideosButtonAgain() {
        // The checkup's E10 (N-367): full screen's first swipe hint hides the buttons; it has been seen here.
        compose.activity.getSharedPreferences("qefto.player", 0).edit().putInt("zoneIntro", ZONE_INTRO_TIMES).commit()
        val actions = Recorder()
        var view by mutableStateOf(tall.copy(playing = false))
        var fullscreen by mutableStateOf(false)
        player({ view }, actions) { fullscreen }
        // A tall video already fills the screen upright: no full-screen button (2.0.0's rule).
        compose.onNodeWithContentDescription("Full screen").assertDoesNotExist()
        compose.runOnIdle { view = wide.copy(playing = false) }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Full screen").performClick()
        compose.runOnIdle { fullscreen = true }
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithContentDescription("Upright").performClick()
        assertEquals(listOf("fullscreen:true", "fullscreen:false"), actions.events)
    }

    @Test fun playAsAudioAndItsSwitchAreInTheMenu() {
        val actions = Recorder()
        var view by mutableStateOf(wide.copy(playing = false))
        player({ view }, actions)
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Audio only").assertExists()
        compose.onNodeWithText("Always play videos as audio").assertExists()
        saveTop("rc10player-menu-audio-only")
        compose.onNode(isToggleable()).performClick()
        compose.runOnIdle { view = view.copy(alwaysAudio = true) }
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText("Play as audio").performClick()
        compose.mainClock.advanceTimeBy(800)
        assertEquals(listOf("always:true", "audio:true"), actions.events)
    }

    @Test fun asAudioTheSongScreenShowsWithPlayAsVideo() {
        val actions = Recorder()
        // What the activity reports for a video with its picture off: the song screen, and Play as video on it.
        player({ wide.copy(video = false, asAudio = true) }, actions)
        save("rc10player-as-audio")
        compose.onNodeWithContentDescription("Close player").assertDoesNotExist()
        compose.onNodeWithText("Play as video").performClick()
        assertEquals(listOf("audio:false"), actions.events)
        // Leaving it keeps the sound going with the song bar, as a song's does.
        actions.events.clear()
        compose.onNodeWithContentDescription("Minimize player").performClick()
        compose.mainClock.advanceTimeBy(400)
        assertEquals(listOf("minimize"), actions.events)
        // ⋯ offers the picture back too.
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Audio only").assertExists()
        assertEquals("on the song screen and in ⋯", 2, compose.onAllNodesWithText("Play as video").fetchSemanticsNodes().size)
        saveTop("rc10player-as-audio-menu")
    }

    @Test fun aSongHasNoAudioOnlySection() {
        player({ PlayerView("Song", playing = false, video = false, queue = listOf(QueueEntry(Uri.parse("content://media/9"), "Song.mp3"))) }, Recorder())
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Audio only").assertDoesNotExist()
        compose.onNodeWithText("Play as video").assertDoesNotExist()
    }

    @Test fun thePictureIsTurnedOffInThePlayersTrackChoice() {
        val context = RuntimeEnvironment.getApplication()
        val start = TrackSelectionParameters.Builder(context).build()
        assertFalse(videoOff(start))
        val off = audioOnly(start, true)
        assertTrue("the picture's tracks are off", C.TRACK_TYPE_VIDEO in off.disabledTrackTypes)
        assertTrue(videoOff(off))
        assertFalse("the sound stays", C.TRACK_TYPE_AUDIO in off.disabledTrackTypes)
        assertSame("already so: unchanged", off, audioOnly(off, true))
        assertFalse("back on", videoOff(audioOnly(off, false)))
    }

    @Test fun thePageBoxAndMinimizeAreGone() {
        val main = File("src/main/java/dev/nostafobic/qefto").takeIf { it.isDirectory } ?: File("app/src/main/java/dev/nostafobic/qefto")
        for (gone in listOf("PlayerPage.kt", "PlayerMorph.kt")) assertFalse("$gone is gone", File(main, gone).exists())
        val mini = File(main, "MiniPlayer.kt").readText()
        assertFalse("no floating box", mini.contains("FloatingVideo") || mini.contains("object MiniBox"))
        val ui = File(main, "PlayerUi.kt").readText()
        for (gone in listOf("MinimizeSwipe", "VideoLift", "skipStreak", "FullscreenDrop")) assertFalse("$gone is gone", ui.contains(gone))
    }
}
