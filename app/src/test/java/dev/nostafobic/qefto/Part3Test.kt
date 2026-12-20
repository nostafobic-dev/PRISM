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
 * 2.0.1 part 3 (the owner's item 10, N-319): the YouTube-like player. A video opens upright on its page (the picture
 * at the top, its details and other videos two to a row under it, its series first); full screen by the corner button
 * or a swipe up; a swipe down or Back leaves one step at a time (full screen → page → box); a seek shows only the
 * loading mark, and taps after a double tap keep skipping. Pictures: part3-*.png.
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
    private val all = queue.mapIndexed { i, e -> ShelfItem.Queued(e.uri, e.title, i) }
    private val video = PlayerView("Dark S01E02", playing = true, video = true, shaped = true, aspect = 16f / 9, wide = true, index = 1, queue = queue,
        details = VideoDetails(1920, 1080, 23.976f, "HEVC", "AAC", 2))

    @Test fun theSeriesComesFirstThenEveryOtherVideo() {
        val (series, others) = PlayerShelf.split(names, { it }) { it == "Dark S01E02.mkv" }
        assertEquals("Dark", series?.title)
        assertEquals(listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Dark S01E03.mkv"), series?.items)
        assertEquals("the rest, the series and the playing one left out", listOf("Holiday in Lisbon.mp4", "Concert.mp4", "Birthday.mp4"), others)

        val (none, rest) = PlayerShelf.split(names, { it }) { it == "Concert.mp4" }
        assertNull("a video on its own has no series", none)
        assertEquals(listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Dark S01E03.mkv", "Holiday in Lisbon.mp4", "Birthday.mp4"), rest)

        val sections = PlayerShelf.sections(ShelfSource.Cloud, all, all[1])
        assertEquals(listOf("Dark", "More videos"), sections.map { it.title })
        assertEquals("In your cloud", sections[1].detail)
        assertTrue(sections[0].series && !sections[1].series)
        assertEquals("Other videos", PlayerShelf.sections(ShelfSource.Phone, all, all[4]).single().title)
    }

    @Test fun aTappedVideoPlaysWithItsSeriesOrTheWholeList() {
        val (series, start) = PlayerShelf.queueFor(names, { it }, "Dark S01E03.mkv")
        assertEquals("the next episode follows", listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Dark S01E03.mkv"), series)
        assertEquals(2, start)
        val (list, at) = PlayerShelf.queueFor(names, { it }, "Concert.mp4")
        assertEquals(names, list)
        assertEquals(4, at)
    }

    @Test fun thePictureBoxAndTheOtherSmallRules() {
        assertEquals("a wide video at its own shape", 411f * 9 / 16, pageStageHeight(411.dp, 860.dp, 16f / 9).value, 0.5f)
        assertEquals("an upright one, no taller than 58 % of the screen", 860f * 0.58f, pageStageHeight(411.dp, 860.dp, 9f / 16).value, 0.5f)
        assertEquals("a very wide one keeps the 16:9 box", 411f * 9 / 16, pageStageHeight(411.dp, 860.dp, 2.39f).value, 0.5f)
        assertTrue(swipeUpFullScreen(rise = 60f * 3, down = 0f, velocityY = 0f, density = 3f))
        assertTrue("a flick", swipeUpFullScreen(rise = 20f * 3, down = 0f, velocityY = -2_000f * 3, density = 3f))
        assertFalse("too short", swipeUpFullScreen(rise = 20f * 3, down = 0f, velocityY = -200f * 3, density = 3f))
        assertFalse("it went down first", swipeUpFullScreen(rise = 60f * 3, down = 40f * 3, velocityY = 0f, density = 3f))
        assertEquals("https://10.0.0.2:31124/api/thumb/a%20b", hubThumb(Uri.parse("https://10.0.0.2:31124/api/file/a%20b")))
        assertNull(hubThumb(Uri.parse("content://media/1")))
        assertTrue("a tap on the same side soon after a skip skips again", skipStreak(1, 1, 1_500, 1_000))
        assertFalse("too late", skipStreak(1, 1, 1_000 + SKIP_STREAK_MS, 1_000))
        assertFalse("the other side", skipStreak(-1, 1, 1_200, 1_000))
        assertFalse("the middle never", skipStreak(0, 0, 1_200, 1_000))
        assertEquals("HEVC", VideoDetails.codec("video/hevc"))
        assertEquals("Dolby Digital Plus", VideoDetails.codec("audio/eac3"))
        assertEquals("5.1", VideoDetails.channels(6))
        // rc31's straight jump from the box into full screen is gone: every video grows back onto its page.
        val main = File("src/main/java/dev/nostafobic/qefto").takeIf { it.isDirectory } ?: File("app/src/main/java/dev/nostafobic/qefto")
        assertFalse(File(main, "PlayerActivity.kt").readText().contains("opensFullScreen"))
    }

    @Test fun aWideVideoOpensUprightOnItsPage() {
        val actions = Recorder()
        val shelf = Shelf(ShelfSource.Phone, PlayerShelf.sections(ShelfSource.Phone, all, all[1]), all[1], all, "Download › Series")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 754_000; duration = 3_120_000 }, actions, null, null, false, { null },
                        page = true, shelf = shelf) { m -> Box(m.background(androidx.compose.ui.graphics.Color(0xFF2C5364))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        save("part3-page")
        // The picture at the top, at its own 16:9: its full-screen button sits at the box's bottom.
        val full = compose.onNodeWithContentDescription("Full screen").fetchSemanticsNode().boundsInRoot
        val width = compose.activity.window.decorView.width.toFloat()
        assertTrue("the box ends about 16:9 down (${full.bottom} of ${width * 9 / 16})", full.bottom <= width * 9 / 16 + 8 * density && full.bottom > width * 9 / 16 - 60 * density)
        compose.onNodeWithContentDescription("Minimize player").assertExists()
        // The title was on the page, under the picture, with its place in the series. 2.1.0 rc3 list, part 2 (owner's
        // item 8): the path line, the quick buttons but Audio & subtitles, the time-left card and Details left the page;
        // the rc5 list, item 7 (Q5, N-345): the title, its series place and Audio & subtitles too (Rc5List2Test).
        compose.onNode(hasText("Dark S01E02") and isHeading()).assertDoesNotExist()
        compose.onNodeWithText("2 of 3 · Dark").assertDoesNotExist()
        compose.onNodeWithText("Audio & subtitles").assertDoesNotExist()
        compose.onNodeWithText("Download › Series").assertDoesNotExist()
        compose.onNodeWithText("Details").assertDoesNotExist()
        compose.onNodeWithText("Loop").assertDoesNotExist()
    }

    @Test fun swipeUpGoesFullScreenAndEachStepDownIsOneStep() {
        val actions = Recorder()
        var page by mutableStateOf(true)
        var sideways by mutableStateOf(false)
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 5_000; duration = 600_000 }, actions, null, null, sideways, { null },
                        page = page, shelf = Shelf(ShelfSource.Queue, emptyList(), null, emptyList())) { m -> Box(m) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        val width = compose.activity.window.decorView.width.toFloat()
        val middle = Offset(width / 2f, width * 9 / 16 / 2f)
        compose.onRoot().performTouchInput { swipe(middle + Offset(0f, 40 * density), middle - Offset(0f, 60 * density), 220) }
        compose.mainClock.advanceTimeBy(300)
        assertEquals("a swipe up the picture asks for full screen", listOf("fullscreen:true"), actions.events)

        // Full screen (sideways): Back leads to the page, never straight to the box.
        actions.events.clear()
        compose.runOnIdle { page = false; sideways = true }
        compose.mainClock.advanceTimeBy(800)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(FULLSCREEN_DROP_MS + 200L)
        assertEquals(listOf("fullscreen:false"), actions.events)

        // …and so does the swipe down the middle.
        actions.events.clear()
        val height = compose.activity.window.decorView.height.toFloat()
        compose.onRoot().performTouchInput { swipe(Offset(width / 2f, height * 0.3f), Offset(width / 2f, height * 0.85f), 260) }
        compose.mainClock.advanceTimeBy(FULLSCREEN_DROP_MS + 200L)
        assertEquals(listOf("fullscreen:false"), actions.events)

        // On the page, a swipe down the picture's middle shrinks it into the box…
        actions.events.clear()
        compose.runOnIdle { page = true; sideways = false }
        compose.mainClock.advanceTimeBy(800)
        compose.onRoot().performTouchInput { swipe(Offset(width / 2f, 60 * density), Offset(width / 2f, 420 * density), 300) }
        compose.mainClock.advanceTimeBy(800)
        assertEquals(listOf("minimize"), actions.events.filter { it == "minimize" || it.startsWith("fullscreen") })
    }

    @Test fun backOnThePageShrinksItIntoTheBox() {
        val actions = Recorder()
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 5_000; duration = 600_000 }, actions, null, null, false, { null },
                        page = true, shelf = Shelf(ShelfSource.Queue, emptyList(), null, emptyList())) { m -> Box(m) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(800)
        assertEquals(listOf("minimize"), actions.events.filter { it == "minimize" || it.startsWith("fullscreen") })
    }

    @Test fun aSeekShowsOnlyTheLoadingMark() {
        var view by mutableStateOf(video)
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(view, PlayerClock().apply { position = 5_000; duration = 600_000 }, Recorder(), null, null, false, { null }) { m -> Box(m) }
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

    @Test fun tapsAfterADoubleTapKeepSkippingAndLeaveTheControlsAlone() {
        val actions = Recorder()
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 60_000; duration = 600_000 }, actions, null, null, false, { null }) { m -> Box(m) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(400)
        val width = compose.activity.window.decorView.width.toFloat()
        val height = compose.activity.window.decorView.height.toFloat()
        val right = Offset(width * 0.88f, height * 0.62f)
        compose.onRoot().performTouchInput { doubleClick(right) }
        compose.mainClock.advanceTimeBy(120)
        compose.onRoot().performTouchInput { click(right) }
        compose.mainClock.advanceTimeBy(120)
        compose.onRoot().performTouchInput { click(right) }
        compose.mainClock.advanceTimeBy(500)
        assertEquals("each tap after the double tap skips again", listOf("skip:10000", "skip:10000", "skip:10000"), actions.events)
        // The controls were up and stay up: no lone tap toggled them.
        compose.onNodeWithContentDescription("Previous").assertExists()
        // Later, a lone tap shows or hides them again.
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().performTouchInput { click(right) }
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithContentDescription("Previous").assertDoesNotExist()
        assertEquals(3, actions.events.size)
    }
}

