package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoField
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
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
 * The owner after rc10, with a recording of a Cloud album and one of their phone's gallery: "when I released an image,
 * it misplaced, then I blinked and replaces itself". Measured frame by frame: the picture landed 16 dp left of its tile
 * (the grid's side padding wasn't counted), the spot then stayed empty ~220 ms (the closing spring's tail, the viewer
 * no longer drawing) before the tile came back; and an opening emptied the tile and darkened the page ~110 ms before
 * the picture was drawn, which then popped in half grown (the previous opening's neighbour page counted as decoded).
 * Pictures: rc10-viewer-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc10ViewerTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val green = 0xFF2E7D32.toInt()
    private val blue = 0xFF1565C0.toInt()

    private fun solid(color: Int): Bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    /** A page's photo grid: side padding as the shell gives every page (16 dp), room above for the top bar. */
    private fun grid(state: ImageViewerState, count: Int, touchOut: (MediaGridTouch) -> Unit) {
        val tiles = (0 until count).map { i -> GridTile("p$i", 0, false, "IMG_$i.jpg") { solid(green) } }
        val padding = PaddingValues(start = 16.dp, end = 16.dp, top = 200.dp, bottom = 96.dp)
        compose.setContent {
            CompositionLocalProvider(LocalImageViewer provides state) {
                QeftoTheme(dark = false) {
                    Box(Modifier.fillMaxSize().qeftoField(true)) {
                        val gridState = rememberLazyGridState()
                        val touch = rememberMediaGridTouch(gridState, rememberCoroutineScope(), padding).also(touchOut)
                        ViewerFollow(touch)
                        LazyVerticalGrid(GridCells.Fixed(3), Modifier.mediaGridTouch(touch, mutableStateListOf(), { false }, {}, { _, _ -> }, 0f,
                            compose.activity.window.decorView), state = gridState, contentPadding = padding,
                            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            mediaTiles(MediaGroups.of(tiles, grouped = false), selecting = false, selected = mutableStateListOf(), touch = touch, tap = {}, hold = {})
                        }
                        ImageViewer(state)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Where tile [label] is really drawn, in the root's pixels. */
    private fun drawn(label: String): Rect = with(compose.density) {
        val b = compose.onNodeWithContentDescription(label).getBoundsInRoot()
        Rect(b.left.toPx(), b.top.toPx(), b.right.toPx(), b.bottom.toPx())
    }

    /** The row [y] of the screen as drawn now (a one-pixel strip, so a frame-by-frame look stays quick). */
    private fun row(y: Int): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, 1, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap).apply { translate(0f, -y.toFloat()) }) }
        return bitmap
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun greenish(p: Int): Boolean { val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF; return g > r + 30 && g > b + 30 }
    private fun blueish(p: Int): Boolean { val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF; return b > r + 60 && b > g + 40 }

    @Test fun aTileIsFoundWhereItIsDrawnInAPaddedGrid() {
        val state = ImageViewerState()
        lateinit var touch: MediaGridTouch
        grid(state, 12) { touch = it }
        for (key in listOf("p0", "p1", "p2", "p4")) {
            val real = drawn("IMG_${key.drop(1)}.jpg")
            val told = touch.boundsOf(key)!!
            assertEquals("$key's left", real.left, told.left, 1f)
            assertEquals("$key's top", real.top, told.top, 1f)
            assertEquals("$key's width", real.width, told.width, 1f)
        }
        // A tap just inside a tile's left edge is that tile (it was the one before, or the gap).
        val p1 = drawn("IMG_1.jpg")
        val near = with(compose.density) { 3.dp.toPx() }
        assertEquals("p1", touch.tileAt(Offset(p1.left + near, p1.center.y) - touch.origin)?.first?.key)
        assertEquals("p0", touch.tileAt(Offset(p1.left - near * 3, p1.center.y) - touch.origin)?.first?.key)
    }

    @Test fun aReleasedPictureLandsInItsTileAndTheTileTakesOverInTheSameFrame() {
        val state = ImageViewerState()
        lateinit var touch: MediaGridTouch
        grid(state, 12) { touch = it }
        val tile = drawn("IMG_1.jpg")
        state.show((0 until 12).map { i -> ViewerItem("p$i", "IMG_$i.jpg", 0, load = { solid(blue) }) }, 1, boundsOf = { touch.boundsOf(it) })
        compose.waitForIdle()
        assertEquals("p1", state.showing)
        compose.mainClock.autoAdvance = false
        compose.onRoot().performTouchInput { down(center); repeat(14) { moveBy(Offset(6f, 50f)) } }
        compose.mainClock.advanceTimeBy(48)
        compose.onRoot().performTouchInput { up() }
        // Three points across the tile's spot (just inside each side, and the middle): once the picture covers all
        // three it must stay there, picture or tile, every frame, until the tile has it back.
        val inset = with(compose.density) { 3.dp.toPx() }
        val xs = listOf(tile.left + inset, tile.center.x, tile.right - inset).map { it.toInt() }
        val y = tile.center.y.toInt()
        var arrived = -1
        var after = 0
        for (frame in 0 until 120) {
            compose.mainClock.advanceTimeBy(16)
            val strip = row(y)
            val covered = xs.all { x -> strip.getPixel(x, 0).let { blueish(it) || greenish(it) } }
            if (frame == 6) shot("rc10-viewer-landing")
            if (arrived < 0 && covered && xs.all { blueish(strip.getPixel(it, 0)) }) arrived = frame
            if (arrived >= 0) assertTrue("the spot went empty at frame $frame (the picture arrived at frame $arrived)", covered)
            if (state.showing == null && ++after > 8) break
        }
        assertTrue("the picture never covered its tile's spot (it landed beside it)", arrived >= 0)
        assertNull(state.showing)
        val strip = row(y)
        assertTrue(xs.all { greenish(strip.getPixel(it, 0)) })
        compose.mainClock.autoAdvance = true
        shot("rc10-viewer-landed")
    }

    /** The owner's list after rc10: Back while zoomed in left that page unable to swipe the next time it opened. */
    @Test fun aPictureClosedWhileZoomedStillSwipesNextTime() {
        val state = ImageViewerState()
        lateinit var touch: MediaGridTouch
        grid(state, 6) { touch = it }
        val items = (0 until 6).map { i -> ViewerItem("p$i", "IMG_$i.jpg", 0, load = { solid(blue) }) }
        state.show(items, 1, boundsOf = { touch.boundsOf(it) })
        compose.waitForIdle()
        compose.onRoot().performTouchInput { doubleClick(center) }
        compose.waitForIdle()
        // Closed as Back does, still zoomed in.
        state.open = false
        compose.waitForIdle()
        assertNull(state.showing)
        state.show(items, 1, boundsOf = { touch.boundsOf(it) })
        compose.waitForIdle()
        assertEquals("p1", state.showing)
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals("swiped on to the next picture", "p2", state.showing)
    }

    @Test fun anOpeningWaitsForItsOwnPictureNotTheLastOpeningsNeighbour() {
        val state = ImageViewerState()
        lateinit var touch: MediaGridTouch
        grid(state, 6) { touch = it }
        // Second time round, a picture that takes a moment to decode, as a Cloud photo does (fetched, then decoded).
        var slow = false
        val decoded = CompletableDeferred<Unit>()
        val items = (0 until 6).map { i -> ViewerItem("p$i", "IMG_$i.jpg", 0, load = { if (slow) decoded.await(); solid(blue) }) }
        // First opening: p0, with p1 beside it decoded too (the pager keeps a page each side).
        state.show(items, 0, boundsOf = { touch.boundsOf(it) })
        compose.waitForIdle()
        assertEquals("p0", state.showing)
        state.open = false
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertNull(state.showing)
        val tile = drawn("IMG_1.jpg")
        // Second opening: p1. Its tile stays until this opening's picture is drawn (it emptied at once, and the picture
        // popped in half grown ~110 ms later). The clock is held: while a picture decodes the viewer shows a spinner,
        // so it's never idle.
        slow = true
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { state.show(items, 1, boundsOf = { touch.boundsOf(it) }) }
        Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(160)
        assertTrue(state.open)
        assertNull("p1's tile emptied before its picture was decoded", state.showing)
        assertTrue("p1's tile still shows", greenish(row(tile.center.y.toInt()).getPixel(tile.center.x.toInt(), 0)))
        decoded.complete(Unit)
        compose.mainClock.advanceTimeBy(160)
        assertEquals("p1", state.showing)
        compose.mainClock.autoAdvance = true
    }
}
