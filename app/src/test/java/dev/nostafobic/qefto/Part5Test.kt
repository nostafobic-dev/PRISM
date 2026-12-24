package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
 * 2.0.1 part 5: the owner's two additions (the cloud mark on Files' videos and photos; the sideways seek by the video's
 * length and the finger's speed) and item 21 (a picture pulled down leaves an empty block in the grid and lands back in
 * it). Pictures: part5-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Part5Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(): Bitmap {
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

    private fun solid(color: Int): Bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    // ---------------------------------------------------------------------------------------------
    // The sideways seek
    // ---------------------------------------------------------------------------------------------

    @Test fun aWidthFollowsTheVideosLength() {
        fun seconds(minutes: Double) = SwipeSeek.span((minutes * 60_000).toLong()) / 1000
        // Never more than the clip itself (a 10-second clip would get 14.7 s).
        assertEquals(10.0, seconds(10.0 / 60), 0.01)
        assertEquals(25.5, seconds(0.5), 0.1)
        assertEquals(36.0, seconds(1.0), 0.01)
        assertEquals(113.8, seconds(10.0), 0.1)
        assertEquals(180.0, seconds(25.0), 0.01)
        assertEquals(394.4, seconds(120.0), 0.1)
        // Longer videos move further per width, but by a smaller share of themselves.
        val lengths = listOf(1.0, 3.0, 10.0, 25.0, 45.0, 120.0, 180.0)
        lengths.zipWithNext().forEach { (a, b) ->
            assertTrue(seconds(b) > seconds(a))
            assertTrue(seconds(b) / (b * 60) < seconds(a) / (a * 60))
        }
        assertEquals(0.0, SwipeSeek.span(0), 0.0)
    }

    @Test fun quickerSwipesGoFurtherWithinLimits() {
        assertEquals(SwipeSeek.FINE, SwipeSeek.gain(10f), 0.0001f)
        assertEquals(SwipeSeek.FINE, SwipeSeek.gain(SwipeSeek.SLOW_DP_S), 0.0001f)
        assertEquals(1f, SwipeSeek.gain(SwipeSeek.NORMAL_DP_S), 0.0001f)
        assertEquals(SwipeSeek.QUICK, SwipeSeek.gain(SwipeSeek.FAST_DP_S), 0.0001f)
        // The speed limit: faster than FAST_DP_S adds nothing.
        assertEquals(SwipeSeek.QUICK, SwipeSeek.gain(20_000f), 0.0001f)
        var last = 0f
        for (v in 50..4000 step 50) { val g = SwipeSeek.gain(v.toFloat()); assertTrue("gain falls at $v", g >= last - 1e-5f); last = g }
        // The sensitivity limit: a fast width on a 2-hour film is 8 minutes, not 12 or 15.
        assertEquals(8 * 60_000.0, SwipeSeek.width(120 * 60_000L, 5_000f), 0.5)
        // A 25-minute episode: 1:30 slow, 3:00 normal, 5:24 quick.
        assertEquals(90_000.0, SwipeSeek.width(25 * 60_000L, 100f), 1.0)
        assertEquals(180_000.0, SwipeSeek.width(25 * 60_000L, 600f), 1.0)
        assertEquals(324_000.0, SwipeSeek.width(25 * 60_000L, 3_000f), 1.0)
        // A 30-second clip: a quick width is the whole clip, never more.
        assertEquals(30_000.0, SwipeSeek.width(30_000L, 3_000f), 0.5)
    }

    @Test fun thePaceIsSmoothed() {
        val pace = SwipePace()
        pace.start()
        assertEquals(600f, pace.step(9.6f, 16), 0.5f)
        // One uneven event moves the reading only part of the way.
        val after = pace.step(48f, 16)
        assertTrue(after > 600f && after < 3000f)
        assertEquals(SwipeSeek.NORMAL_DP_S, SwipePace().step(5f, 0), 0f)
    }

    @Test fun aQuickSwipeOnThePlayerGoesFurtherThanASlowOne() {
        val seeks = ArrayList<Long>()
        val actions = object : PlayerActions {
            override fun playPause() {}
            override fun seekTo(ms: Long) { seeks += ms }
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
        // A 51-minute episode, 20 minutes in.
        val clock = PlayerClock().apply { position = 1_200_000; duration = 3_091_000 }
        val queue = listOf(QueueEntry(Uri.parse("content://media/1"), "Dark S01E01.mkv"))
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                PlayerUi(PlayerView("Dark S01E01", playing = true, video = true, queue = queue, wide = true), clock, actions, null, null, true) { m ->
                    Box(m.background(Color(0xFF2C5364)))
                }
            }
        }
        compose.waitForIdle()
        fun across(ms: Long): Long {
            compose.onRoot().performTouchInput {
                swipe(Offset(width * 0.25f, height * 0.5f), Offset(width * 0.75f, height * 0.5f), ms)
            }
            compose.waitForIdle()
            return seeks.last() - clock.position
        }
        val slow = across(2_000)
        val quick = across(120)
        val span = SwipeSeek.span(clock.duration)
        // Half a width: the small steps it starts in (2.1.1), then a share of the span by its speed.
        assertTrue("slow $slow", slow > span * 0.04 && slow < span * 0.27)
        assertTrue("quick $quick", quick > span * 0.15 && quick <= span * 0.9 + 1)
        // beta43 gave the same 45 s for both.
        println("part5 swipe: span ${span.toLong()} ms, slow $slow ms, quick $quick ms")
        assertTrue("slow $slow, quick $quick", quick > 2.5 * slow)
        // 2.1.1 (the owner: "it should be 3-7 sec"): a small swipe is a small step, forward or back, slow or quick.
        fun small(dp: Int, ms: Long): Long {
            val d = compose.density.density
            compose.onRoot().performTouchInput { swipe(Offset(width * 0.5f, height * 0.5f), Offset(width * 0.5f + dp * d, height * 0.5f), ms) }
            compose.waitForIdle()
            return seeks.last() - clock.position
        }
        for ((dp, ms) in listOf(60 to 60L, 60 to 400L, 100 to 80L, 100 to 700L)) for (way in listOf(1, -1)) {
            val step = small(dp * way, ms) * way
            assertTrue("$dp dp in $ms ms, way $way: $step ms", step in 3_000L..7_000L)
        }
    }

    @Test fun aSmallSwipeIsThreeToSevenSecondsAndAWholeWidthGoesAsFarAsBefore() {
        for (screen in listOf(320f, 411f, 891f)) for (minutes in listOf(10, 25, 120)) for (speed in listOf(600f, 1_500f)) {
            val length = minutes * 60_000L
            fun at(dp: Float) = SwipeSeek.place(dp, length, speed, screen)
            assertTrue("$screen dp, $minutes min: ${at(45f)}, ${at(90f)}", at(45f) >= 3_000 && at(90f) <= 7_100)
            assertEquals("a whole width", SwipeSeek.width(length, speed), at(screen), 1.0)
            assertEquals("back the way it came", -at(150f), at(-150f), 0.001)
            assertEquals(0.0, at(0f), 0.0)
            // Never backwards, and never a leap from one dp to the next.
            var last = 0.0
            for (dp in 1..screen.toInt()) { val now = at(dp.toFloat()); assertTrue("$dp dp", now > last && now - last < 3_000); last = now }
        }
        // A short clip has less than that to give: even all the way.
        val clip = 30_000L
        assertEquals(SwipeSeek.width(clip, 600f) / 2, SwipeSeek.place(411f / 2, clip, 600f, 411f), 1.0)
        assertEquals(0.0, SwipeSeek.place(50f, 0, 600f, 411f), 0.0)
    }

    // ---------------------------------------------------------------------------------------------
    // The cloud mark on videos and photos
    // ---------------------------------------------------------------------------------------------

    @Test fun videosAndPhotosShowTheCloudMark() {
        val shelf = listOf(
            GridTile("a", 0, false, "IMG_0001.jpg", cloud = true) { solid(0xFF4E7D5B.toInt()) },
            GridTile("b", 0, false, "IMG_0002.jpg") { solid(0xFF8D6E63.toInt()) },
            GridTile("c", 0, true, "VID_0003.mp4", "0:42", cloud = true) { solid(0xFF5C6BC0.toInt()) },
        )
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Column(Modifier.fillMaxSize().qeftoField().padding(QeftoSpace.l), verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        VideoTile("Holiday in Sylhet", "1.2 GB · 2 days ago", null, Modifier.weight(1f), corner = "12:04", backedUp = true, onClick = {}, onHold = null)
                        VideoTile("Screen recording", "48 MB · Today", null, Modifier.weight(1f), corner = "0:31", onClick = {}, onHold = null)
                    }
                    val grid = rememberLazyGridState()
                    val scope = rememberCoroutineScope()
                    val touch = remember { MediaGridTouch(grid, scope) }
                    LazyVerticalGrid(GridCells.Fixed(3), state = grid, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        mediaTiles(MediaGroups.of(shelf, grouped = false), selecting = false, selected = mutableStateListOf(), touch = touch, tap = {}, hold = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        // One video card says it (the other isn't in the cloud), and the two photos' tiles that are.
        assertEquals(1, compose.onAllNodesWithContentDescription("Backed up").fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("IMG_0001.jpg, backed up").assertExists()
        compose.onNodeWithContentDescription("VID_0003.mp4, backed up").assertExists()
        compose.onNodeWithContentDescription("IMG_0002.jpg").assertExists()
        save(shot(), "part5-cloud-marks")
    }

    // ---------------------------------------------------------------------------------------------
    // Item 21: the picture lands back in its empty tile
    // ---------------------------------------------------------------------------------------------

    private val green = 0xFF2E7D32.toInt()

    private fun gridWithViewer(state: ImageViewerState, count: Int, touchOut: (MediaGridTouch) -> Unit) {
        val tiles = (0 until count).map { i -> GridTile("p$i", 0, false, "IMG_$i.jpg") { solid(green) } }
        compose.setContent {
            CompositionLocalProvider(LocalImageViewer provides state) {
                QeftoTheme(dark = false) {
                    Box(Modifier.fillMaxSize().qeftoField()) {
                        val grid = rememberLazyGridState()
                        val scope = rememberCoroutineScope()
                        val touch = remember { MediaGridTouch(grid, scope).also(touchOut) }
                        ViewerFollow(touch)
                        LazyVerticalGrid(GridCells.Fixed(3), Modifier.mediaGridTouch(touch, mutableStateListOf(), { false }, {}, { _, _ -> }, 0f,
                            compose.activity.window.decorView), state = grid, horizontalArrangement = Arrangement.spacedBy(4.dp),
                            // Room above, as the pages' top bar takes (and clear of the viewer's own top bar's words).
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 200.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            mediaTiles(MediaGroups.of(tiles, grouped = false), selecting = false, selected = mutableStateListOf(), touch = touch, tap = {}, hold = {})
                        }
                        ImageViewer(state)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun items(count: Int) = (0 until count).map { i -> ViewerItem("p$i", "IMG_$i.jpg", 0, load = { solid(0xFF1565C0.toInt()) }) }

    private fun greenish(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF; val g = (pixel shr 8) and 0xFF; val b = pixel and 0xFF
        return g > r + 30 && g > b + 30
    }

    @Test fun aPulledPictureLeavesItsTileEmptyAndLandsBackInIt() {
        val state = ImageViewerState()
        lateinit var touch: MediaGridTouch
        gridWithViewer(state, 12) { touch = it }
        val tile = touch.boundsOf("p1")!!
        state.show(items(12), 1, boundsOf = { touch.boundsOf(it) })
        compose.waitForIdle()
        assertTrue(state.open)
        assertEquals("p1", state.showing)
        // Pull down a third of the screen, held: the grid shows through with p1's spot empty, its neighbours still there.
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput {
            down(center)
            repeat(14) { moveBy(Offset(6f, 50f)); }
        }
        compose.mainClock.advanceTimeBy(48)
        val pulled = shot()
        save(pulled, "part5-viewer-pulled")
        val y = tile.center.y.toInt()
        assertFalse("p1's tile should be empty", greenish(pulled.getPixel(tile.center.x.toInt(), y)))
        assertTrue("p0's tile shows", greenish(pulled.getPixel((tile.left - tile.width / 2).toInt(), y)))
        assertTrue("p2's tile shows", greenish(pulled.getPixel((tile.right + tile.width / 2).toInt(), y)))
        // Let go: it shrinks back into the spot and the tile takes over as it lands.
        compose.onRoot().performTouchInput { up() }
        assertFalse(state.open)
        for (i in 0 until 4) { compose.mainClock.advanceTimeBy(64); save(shot(), "part5-viewer-landing-$i") }
        assertEquals("p1", state.showing)
        compose.mainClock.advanceTimeBy(1_500)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertNull(state.showing)
        assertTrue(greenish(shot().getPixel(tile.center.x.toInt(), y)))
    }

    @Test fun aShortPullEasesBackAndStaysOpen() {
        val state = ImageViewerState()
        lateinit var touch: MediaGridTouch
        gridWithViewer(state, 6) { touch = it }
        state.show(items(6), 0, boundsOf = { touch.boundsOf(it) })
        compose.waitForIdle()
        compose.onRoot().performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, 30f), delayMillis = 60) }
            up()
        }
        compose.waitForIdle()
        assertTrue(state.open)
        assertEquals("p0", state.showing)
    }

    @Test fun theGridKeepsThePictureOnShowInView() {
        val state = ImageViewerState()
        lateinit var touch: MediaGridTouch
        gridWithViewer(state, 90) { touch = it }
        assertNull(touch.boundsOf("p70"))
        state.show(items(90), 70, boundsOf = { touch.boundsOf(it) })
        compose.waitForIdle()
        assertEquals("p70", state.showing)
        val shown = touch.boundsOf("p70")
        assertNotNull("the grid scrolled to p70", shown)
        val height = compose.activity.window.decorView.height
        assertTrue(shown!!.top >= 0f && shown.bottom <= height)
    }

    // ---------------------------------------------------------------------------------------------
    // Item 12: tips
    // ---------------------------------------------------------------------------------------------

    private val noon = 1_800_000_000_000L

    @Test fun noTipOnTheFirstLaunchTheBackupTipOnTheSecond() {
        assertNull(Tips.choose(Tips.all, TipFacts(), TipBook(), 1, noon))
        assertEquals("Did you know Qefto can back up your files for you?", Tips.choose(Tips.all, TipFacts(), TipBook(), 2, noon)!!.text)
        // Backing up already: the second launch gets another tip, never the backup one.
        repeat(20) { seed ->
            val other = Tips.choose(Tips.all, TipFacts(backupOn = true), TipBook(), 2, noon, kotlin.random.Random(seed))
            assertNotNull(other); assertTrue(other!!.id != Tips.SECOND)
        }
    }

    @Test fun atMostOneADayRandomNeverTheSameTwiceInARow() {
        val book = TipBook(last = noon, lastId = "themes")
        assertNull(Tips.choose(Tips.all, TipFacts(), book, 9, noon + Tips.GAP_MS - 1))
        val picked = (0 until 200).map { seed -> Tips.choose(Tips.all, TipFacts(), book, 9, noon + Tips.GAP_MS, kotlin.random.Random(seed))!!.id }.toSet()
        assertFalse("themes" in picked)
        // Random, not scripted: many different tips come up.
        assertTrue(picked.size > 10)
        // The clock set back (a day ahead of now) doesn't block tips for good.
        assertNotNull(Tips.choose(Tips.all, TipFacts(), TipBook(last = noon + 86_400_000L), 9, noon))
    }

    @Test fun neverUsedAndDoneTipsStayAway() {
        val facts = TipFacts(backupOn = true, autoClear = true, accounts = 2, themed = true, appLock = true, downloaded = true)
        val book = TipBook(never = setOf("safe"), used = setOf("seek", "zones"))
        val ids = (0 until 300).mapNotNull { Tips.choose(Tips.all, facts, book, 9, noon, kotlin.random.Random(it))?.id }.toSet()
        for (gone in listOf("backup", "storage", "accounts", "themes", "appLock", "link", "safe", "seek", "zones")) assertFalse(gone, gone in ids)
        // Only after something is backed up / a video or song is in the cloud.
        assertFalse("stream" in ids); assertFalse("freeUp" in ids)
        val withMedia = (0 until 300).mapNotNull { Tips.choose(Tips.all, facts.copy(cloudMedia = true, backedUp = true), book, 9, noon, kotlin.random.Random(it))?.id }.toSet()
        assertTrue("stream" in withMedia); assertTrue("freeUp" in withMedia)
        // Everything used: no tip at all.
        assertNull(Tips.choose(Tips.all, facts, TipBook(used = Tips.all.map { it.id }.toSet()), 9, noon))
    }

    @Test fun laterBringsCatchUpWordsAndTheBookRemembers() {
        val context = compose.activity
        val tip = Tips.of("duplicates")!!
        assertEquals(tip.text, Tips.words(tip, Tips.book(context)))
        Tips.later(context, tip)
        assertEquals("Those duplicate files are still hiding somewhere. Want to find them?", Tips.words(tip, Tips.book(context)))
        Tips.never(context, Tips.of("safe")!!)
        Tips.used(context, "seek"); Tips.used(context, "seek")
        Tips.shown(context, tip, noon)
        val book = Tips.book(context)
        assertEquals(setOf("safe"), book.never); assertEquals(setOf("seek"), book.used); assertEquals(noon, book.last); assertEquals("duplicates", book.lastId)
        // Every tip has two different sayings, and the gesture tips (no place to go) say Got it.
        // 2.1.1: the one about Bangla is shown once, ever (LangTest), so it has no catch-up words.
        assertEquals(listOf(Tips.LANGUAGE), Tips.all.filter { it.go != null }.map { it.id })
        Tips.all.filter { it.go == null }.forEach { assertTrue(it.id, it.text != it.again && it.text.isNotBlank() && it.again.isNotBlank()) }
        assertEquals(Tips.all.size, Tips.all.map { it.id }.toSet().size)
        assertNull(Tips.of("seek")!!.guide)
        assertEquals(TipGuide.Tab(dev.nostafobic.qefto.ui.shell.Destination.CloudBackup), Tips.of("backup")!!.guide)
        // The switch.
        assertEquals(true, Tips.on(context).value)
        Tips.setOn(context, false)
        assertEquals(false, Tips.on(context).value)
        Tips.setOn(context, true)
    }

    @Test fun theTipCardAboveTheTabBar() {
        var said = ""
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                dev.nostafobic.qefto.ui.shell.QeftoScaffold(dev.nostafobic.qefto.ui.shell.Side.Files, dev.nostafobic.qefto.ui.shell.Destination.Files,
                    listOf(dev.nostafobic.qefto.design.GlassTab("files", "Browse", R.drawable.ic_folder), dev.nostafobic.qefto.design.GlassTab("files-clean", "Clean", R.drawable.ic_clean)),
                    {}, dev.nostafobic.qefto.design.ToastState(), dev.nostafobic.qefto.ui.shell.TitleCollapse(), {}, {},
                    tip = { m -> TipCard(Tips.of("backup")!!, "Did you know Qefto can back up your files for you?", { said = "later" }, { said = "never" }, { said = "guide" }, m) }) { _ ->
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Did you know Qefto can back up your files for you?").assertExists()
        save(shot(), "part5-tip-dark")
        compose.onNodeWithText("Guide").performClick(); assertEquals("guide", said)
        compose.onNodeWithText("Never show").performClick(); assertEquals("never", said)
        // 2.0.1 part 5b: Later is the ✕ in the card's corner.
        compose.onNodeWithContentDescription("Later").performClick(); assertEquals("later", said)
    }

    @Test fun aGestureTipSaysGotIt() {
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize().qeftoField().padding(QeftoSpace.l)) {
                    TipCard(Tips.of("seek")!!, Tips.of("seek")!!.text, {}, {}, {}, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).padding(bottom = 120.dp))
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Got it").assertExists()
        assertEquals(0, compose.onAllNodesWithContentDescription("Guide").fetchSemanticsNodes().size)
        save(shot(), "part5-tip-light")
    }
}
