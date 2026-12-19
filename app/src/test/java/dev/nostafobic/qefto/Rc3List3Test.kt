package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.After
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
 * 2.1.0 rc3 list, part 3 (the owner's items 8, 9, 11, 16, 20, 21 and 22 with their recordings; N-335): the player's
 * gestures and moves, as YouTube's. The page and the box share one path (PlayerMorph): the picture follows the finger
 * down to the box in the bottom corner (an upright video's went to the top right and vanished), corners rounding all the
 * way; a swipe that went down and came back up returns to the page; a fifth of the way is enough; the page has no
 * brightness or volume swipes; full screen upright gives the page back on a swipe up; a tap hides the controls when
 * paused; pulling the page down by its title goes full screen upright; a wide video's page goes dark before the screen
 * turns (Android's turn takes its backdrop from the screen's edges); the full-screen pull stays square over black.
 * Pictures: rc3list3-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List3Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { MiniBox.incoming = false; MiniBox.start = false; PlayerMorph.rest(); PlayerMorph.liveAt = 0L }

    private val density get() = compose.activity.resources.displayMetrics.density

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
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
        override fun uprightFull() { events += "uprightFull" }
        override fun minimize() { events += "minimize" }
        override fun see(through: Boolean) { events += "see:$through" }
        override fun setBrightness(level: Float) { events += "brightness" }
        override fun setVolume(level: Float) { events += "volume" }
    }

    private val names = listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Holiday in Lisbon.mp4")
    private val queue = names.mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
    private fun video(aspect: Float, playing: Boolean = true) = PlayerView("Dark S01E02", playing = playing, video = true, shaped = true,
        aspect = aspect, wide = aspect > PlayerRotation.WIDE, index = 1, queue = queue)

    private fun player(view: PlayerView, actions: Recorder, page: Boolean = true, fullscreen: Boolean = false, autoAdvance: Boolean = true) {
        compose.mainClock.autoAdvance = autoAdvance
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(view, PlayerClock().apply { position = 5_000; duration = 600_000 }, actions, null, null, fullscreen, { null },
                        page = page, shelf = Shelf(ShelfSource.Queue, emptyList(), null, emptyList())) { m ->
                        Box(m.background(Color(0xFFE04030)).semantics { contentDescription = "picture" })
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
    }

    private fun picture(): Rect = compose.onNodeWithContentDescription("picture").fetchSemanticsNode().boundsInRoot
    private fun window(): Rect = compose.activity.window.decorView.let { Rect(0f, 0f, it.width.toFloat(), it.height.toFloat()) }

    @Test fun theWayToTheBoxIsOnePath() {
        val page = Rect(0f, 100f, 1080f, 707.5f)
        val box = Rect(560f, 1900f, 1032f, 2165.5f)
        assertEquals(page, PlayerMorph.rect(0f, page, box))
        assertEquals(box.left, PlayerMorph.rect(1f, page, box).left, 0.5f)
        assertEquals(box.bottom, PlayerMorph.rect(1f, page, box).bottom, 0.5f)
        // The top follows the finger; the size comes later, so it stays large while dragged (YouTube's 13-34-25).
        val third = PlayerMorph.rect(0.3f, page, box)
        assertEquals(100f + 1800f * 0.3f, third.top, 0.5f)
        assertTrue("still large a third of the way (${third.width})", third.width > page.width * 0.85f)
        assertEquals("the page's shape kept", page.width / page.height, third.width / third.height, 0.01f)
        // The corners round all the way, in one move (Q7), and the app behind comes out of black.
        val d = Density(3f)
        assertEquals(0f, PlayerMorph.radius(0f, d))
        assertEquals(QeftoRadius.media.value * 3f, PlayerMorph.radius(1f, d), 0.01f)
        assertTrue(PlayerMorph.radius(0.5f, d) in 1f..(QeftoRadius.media.value * 3f - 1f))
        assertEquals(1f, PlayerMorph.scrim(0f))
        assertTrue("black at first", PlayerMorph.scrim(0.1f) > 0.85f)
        assertEquals(0f, PlayerMorph.scrim(1f))
        assertEquals("the page gone by the middle", 0f, PlayerMorph.page(0.56f))
        // The page's own place, as the player lays it out: a wide video full width under the status bar.
        val wide = PlayerMorph.pageRect(1233f, 2673f, 90f, 16f / 9, d)
        assertEquals(Rect(0f, 90f, 1233f, 90f + 1233f * 9 / 16), wide)
        val tall = PlayerMorph.pageRect(1233f, 2673f, 90f, 9f / 16, d)
        assertEquals("an upright one as tall as its box, in the middle", 1233f / 2, tall.center.x, 0.5f)
        assertEquals(pageStageHeight(411.dp, ((2673f - 90f) / 3).dp, 9f / 16).value * 3, tall.height, 1f)
    }

    @Test fun anUprightVideoShrinksIntoTheBottomCorner() {
        // Owner's 13-43-36: an upright video's box flew to the right edge near the top and vanished.
        val actions = Recorder()
        player(video(9f / 16), actions, autoAdvance = false)
        val screen = window()
        compose.onNodeWithContentDescription("Minimize player").performClick()
        compose.mainClock.advanceTimeBy(120)
        val middle = picture()
        save(frame(), "rc3list3-shrink-middle")
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(listOf("see:true", "minimize"), actions.events)
        val end = picture()
        save(frame(), "rc3list3-shrink-end")
        val box = MiniBox.rect(screen.width, screen.height, 0f, 9f / 16, Density(density))
        assertTrue("on its way down (${middle.top} → ${end.top})", middle.top < end.top)
        assertEquals("in the bottom corner", box.bottom, end.bottom, 3f)
        assertEquals(box.right, end.right, 3f)
        assertEquals("at the box's size", box.width, end.width, 3f)
        assertTrue("never by the top", end.top > screen.height * 0.5f)
        assertTrue("the box was hidden while the picture travelled", MiniBox.incoming)
    }

    @Test fun thePictureFollowsTheFingerAndAFifthIsEnough() {
        val actions = Recorder()
        player(video(16f / 9), actions)
        val start = picture()
        val x = start.center.x
        val y = start.center.y
        compose.onRoot().performTouchInput { down(Offset(x, y)); moveBy(Offset(0f, 40 * density)); moveBy(Offset(0f, 60 * density)) }
        compose.mainClock.advanceTimeBy(100)
        val held = picture()
        save(frame(), "rc3list3-drag")
        assertEquals("its top with the finger, less the dead zone", start.top + (100 - MinimizeSwipe.DEAD_DP) * density, held.top, 6 * density)
        assertTrue("still large while dragged (${held.width} of ${start.width})", held.width > start.width * 0.9f)
        // Short of a fifth and let go slowly: back onto the page.
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        assertFalse(actions.events.contains("minimize"))
        assertEquals(start.top, picture().top, 1f)
        // A fifth of the way (item 20: it was a third), let go slowly: into the box.
        val reach = MiniBox.rect(window().width, window().height, 0f, 16f / 9, Density(density)).top - start.top
        compose.onRoot().performTouchInput {
            down(Offset(x, y))
            val steps = 30
            repeat(steps) { moveBy(Offset(0f, (reach * 0.22f + MinimizeSwipe.DEAD_DP * density) / steps), delayMillis = 40) }
            up()
        }
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue(actions.events.toString(), actions.events.contains("minimize"))
    }

    @Test fun downAndBackUpReturnsToThePage() {
        // Owner's item 16 (14-22-12): down towards the box and back up in the same move went to full screen.
        val actions = Recorder()
        player(video(9f / 16), actions)
        val start = picture()
        compose.onRoot().performTouchInput {
            down(start.center)
            repeat(10) { moveBy(Offset(0f, 25 * density), delayMillis = 16) }
            repeat(12) { moveBy(Offset(0f, -25 * density), delayMillis = 16) }
            up()
        }
        compose.mainClock.advanceTimeBy(1_200)
        assertFalse("not full screen: ${actions.events}", actions.events.any { it.startsWith("fullscreen") || it == "uprightFull" })
        assertFalse("not the box", actions.events.contains("minimize"))
        assertEquals("back on the page", start.top, picture().top, 1f)
        assertEquals(listOf("see:true", "see:false"), actions.events)
    }

    @Test fun thePageHasNoBrightnessOrVolumeSwipes() {
        // Owner's item 9: on the page, only the swipes to the box and to full screen.
        val actions = Recorder()
        player(video(16f / 9), actions)
        val p = picture()
        compose.onRoot().performTouchInput { swipe(Offset(p.width * 0.1f, p.center.y + 20 * density), Offset(p.width * 0.1f, p.center.y - 30 * density), 300) }
        compose.mainClock.advanceTimeBy(600)
        compose.onRoot().performTouchInput { swipe(Offset(p.width * 0.9f, p.center.y + 20 * density), Offset(p.width * 0.9f, p.center.y - 30 * density), 300) }
        compose.mainClock.advanceTimeBy(600)
        assertFalse(actions.events.toString(), actions.events.contains("brightness") || actions.events.contains("volume"))
        assertTrue("a swipe up at the side opens full screen too", actions.events.contains("fullscreen:true"))
    }

    @Test fun fullScreenUprightGivesThePageBackOnASwipeUp() {
        // Owner's item 9: an upright video's full screen left only on a swipe down.
        val actions = Recorder()
        player(video(9f / 16), actions, page = false)
        val screen = window()
        // The outer quarters are brightness and volume there (item 16: they were the outer thirds)…
        compose.onRoot().performTouchInput { swipe(Offset(screen.width * 0.2f, screen.height * 0.6f), Offset(screen.width * 0.2f, screen.height * 0.4f), 300) }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf("brightness"), actions.events.distinct())
        actions.events.clear()
        // …a third of the way in is the middle now…
        compose.onRoot().performTouchInput { swipe(Offset(screen.width * 0.3f, screen.height * 0.6f), Offset(screen.width * 0.3f, screen.height * 0.35f), 300) }
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf("fullscreen:false"), actions.events)
    }

    @Test fun aTapHidesTheControlsWhenPausedToo() {
        // Owner's item 8: paused, the controls stayed up whatever was tapped.
        val actions = Recorder()
        player(video(16f / 9, playing = false), actions)
        compose.onNodeWithContentDescription("Full screen").assertExists()
        val p = picture()
        compose.onRoot().performTouchInput { click(Offset(p.center.x, p.top + p.height * 0.2f)) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Full screen").assertDoesNotExist()
        compose.onRoot().performTouchInput { click(Offset(p.center.x, p.top + p.height * 0.2f)) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Full screen").assertExists()
    }

    @Test fun pullingThePageDownByItsTitleGoesFullScreenUpright() {
        // Owner's item 8, YouTube's 13-25-37: the page pulled down from its top takes the picture to the screen's middle.
        val actions = Recorder()
        player(video(16f / 9), actions)
        val start = picture()
        val screen = window()
        compose.onRoot().performTouchInput {
            down(Offset(screen.center.x, start.bottom + 60 * density))
            repeat(12) { moveBy(Offset(0f, 12 * density), delayMillis = 16) }
        }
        compose.mainClock.advanceTimeBy(100)
        val pulled = picture()
        save(frame(), "rc3list3-title-pull")
        assertTrue("the picture goes down towards the middle (${start.center.y} → ${pulled.center.y})", pulled.center.y > start.center.y + 60 * density)
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(800)
        assertEquals(listOf("uprightFull"), actions.events)
    }

    @Test fun aWideVideosPageGoesDarkBeforeTheScreenTurns() {
        // Owner's item 21 (15-28-05): Android's turn painted white round the turning picture: its backdrop takes the
        // colour of the screen's edges, and the light page was there. Now the page is black when the turn is asked.
        val actions = Recorder()
        player(video(16f / 9), actions, autoAdvance = false)
        compose.onNodeWithContentDescription("Full screen").performClick()
        compose.mainClock.advanceTimeByFrame()
        assertFalse("not at once", actions.events.contains("fullscreen:true"))
        var asked: Bitmap? = null
        repeat(60) {
            if (asked == null) {
                compose.mainClock.advanceTimeByFrame()
                if (actions.events.contains("fullscreen:true")) asked = frame()
            }
        }
        val shot = asked ?: error("full screen was never asked: ${actions.events}")
        save(shot, "rc3list3-dark-before-turn")
        fun luma(x: Int, y: Int) = shot.getPixel(x, y).let { (android.graphics.Color.red(it) * 3 + android.graphics.Color.green(it) * 6 + android.graphics.Color.blue(it)) / 10 }
        val w = shot.width; val h = shot.height
        // The edges Android reads: the bottom, the sides' lower halves, the top.
        for (x in listOf(2, w / 4, w / 2, w * 3 / 4, w - 3)) assertTrue("bottom edge dark at $x: ${luma(x, h - 3)}", luma(x, h - 3) < 40)
        for (y in listOf(h * 3 / 4, h - 40)) { assertTrue(luma(2, y) < 40); assertTrue(luma(w - 3, y) < 40) }
        val p = picture()
        assertEquals("the picture in the screen's middle", h / 2f, p.center.y, 8 * density)
    }

    @Test fun theFullScreenPullStaysSquareOverBlack() {
        // Owner's item 22 (15-28-05, 6-14 s): the picture's corner poked past its rounded box while pulled down.
        val actions = Recorder()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    PlayerUi(video(16f / 9), PlayerClock().apply { position = 5_000; duration = 600_000 }, actions, null, null, true, { null }) { m ->
                        Box(m.background(Color(0xFFE04030)).semantics { contentDescription = "picture" })
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        val screen = window()
        compose.onRoot().performTouchInput { down(Offset(screen.center.x, screen.height * 0.3f)); repeat(8) { moveBy(Offset(0f, 20 * density), delayMillis = 16) } }
        compose.mainClock.advanceTimeBy(64)
        val p = picture()
        val shot = frame()
        save(shot, "rc3list3-full-pull")
        assertTrue("pulled down (${p.top})", p.top > 10 * density)
        fun red(x: Float, y: Float) = shot.getPixel(x.toInt(), y.toInt()).let { android.graphics.Color.red(it) > 180 && android.graphics.Color.green(it) < 110 }
        // Square: the picture's very corners are the picture's.
        assertTrue("top left corner", red(p.left + 2, p.top + 2))
        assertTrue("bottom right corner", red(p.right - 3, p.bottom - 3))
        // Around it black, never the white under the player (nothing see-through where the picture isn't): the top of
        // the screen, which the pulled-down screen has left.
        val above = shot.getPixel(screen.center.x.toInt(), 6)
        assertTrue("black above it", android.graphics.Color.red(above) < 20 && android.graphics.Color.green(above) < 20)
        compose.onRoot().performTouchInput { up() }
    }

    @Test fun theBoxOpensAlongThePathAtOnceAndTheTakeOverHidesIt() {
        // Owner's item 11 (14-02-02, 13-43-36): the box's way back to the page was jumpy; it waited for the player.
        val exo = androidx.media3.exoplayer.ExoPlayer.Builder(compose.activity).build()
        try {
            compose.mainClock.autoAdvance = false
            MiniBox.start = false
            compose.setContent {
                QeftoTheme(dark = false) {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        FloatingVideo(exo, MiniState(title = "Dark S01E01", playing = true, video = true, aspect = 16f / 9), { 0.4f },
                            Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = MiniBox.Lift))
                    }
                }
            }
            compose.mainClock.advanceTimeBy(800)
            fun box() = compose.onNodeWithContentDescription("Open the player: Dark S01E01").fetchSemanticsNode().boundsInRoot
            val rest = box()
            // A drag up: the box goes up its path, its top with the finger.
            compose.onRoot().performTouchInput { down(rest.center); repeat(10) { moveBy(Offset(0f, -12 * density), delayMillis = 16) } }
            compose.mainClock.advanceTimeBy(64)
            val dragged = box()
            assertTrue("up with the finger (${rest.top} → ${dragged.top})", dragged.top < rest.top - 60 * density)
            assertTrue("and a little bigger", dragged.width > rest.width)
            assertTrue("the app going dark under it", PlayerMorph.scrimShown > 0f)
            // Let go short of a fifth, slowly: back into its corner.
            compose.onRoot().performTouchInput { up() }
            compose.mainClock.advanceTimeBy(1_000)
            assertEquals(rest.top, box().top, 2f)
            assertEquals(0f, PlayerMorph.scrimShown)
            // A tap: it starts opening at once, without waiting for the player…
            // (beside the pause button in its middle)
            compose.onRoot().performTouchInput { click(Offset(rest.left + 20 * density, rest.top + rest.height * 0.8f)) }
            compose.mainClock.advanceTimeBy(120)
            val opening = box()
            save(frame(), "rc3list3-box-opening")
            assertTrue("on its way up and growing", opening.top < rest.top - 100 * density && opening.width > rest.width * 1.2f)
            val (q, _) = PlayerMorph.start()
            assertTrue("the player can pick it up from here ($q)", q in 0.05f..0.95f)
            assertTrue(PlayerMorph.scrimShown > 0f)
            // …and once the player has taken over, the box rests unseen in its corner and the dark layer goes.
            MiniBox.incoming = true
            compose.mainClock.advanceTimeBy(100)
            assertEquals(0f, PlayerMorph.scrimShown)
            assertEquals(rest.top, box().top, 2f)
        } finally { exo.release() }
    }
}
