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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.LocalPagePlace
import dev.nostafobic.qefto.design.PageMotion
import dev.nostafobic.qefto.design.PagePlace
import dev.nostafobic.qefto.design.PageSwitch
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoField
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
 * 375 (N-381), the owner's recording of 374: Back from a photo and Back again at once, and "the photo still stay for a
 * fraction of a second on the new page". The viewer draws over the whole app and shrank the photo into where its tile
 * had been; now the photo goes with the page it belongs to. Pictures: 375-photo-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ClosingPhotoTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var photos by mutableStateOf(true)
    private lateinit var touch: MediaGridTouch
    private var place: PagePlace? = null

    private fun solid(color: Int): Bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
    private fun blueish(p: Int): Boolean { val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF; return b > r + 60 && b > g + 40 }

    /** A photo grid's page in front of an empty one, changed with [motion], and the viewer over both, as in the app. */
    private fun pages(state: ImageViewerState, motion: PageMotion) {
        val tiles = (0 until 12).map { i -> GridTile("p$i", 0, false, "IMG_$i.jpg") { solid(0xFF2E7D32.toInt()) } }
        val padding = PaddingValues(start = 16.dp, end = 16.dp, top = 200.dp, bottom = 96.dp)
        compose.setContent {
            CompositionLocalProvider(LocalImageViewer provides state) {
                QeftoTheme(dark = false) {
                    Box(Modifier.fillMaxSize().qeftoField()) {
                        PageSwitch(photos, motion = motion, forward = { _, to -> to }) { grid ->
                            if (!grid) Box(Modifier.fillMaxSize()) else Box(Modifier.fillMaxSize().testTag("photos")) {
                                place = LocalPagePlace.current
                                val gridState = rememberLazyGridState()
                                touch = rememberMediaGridTouch(gridState, rememberCoroutineScope(), padding)
                                LazyVerticalGrid(GridCells.Fixed(3), Modifier.mediaGridTouch(touch, mutableStateListOf(), { false }, {}, { _, _ -> }, 0f,
                                    compose.activity.window.decorView), state = gridState, contentPadding = padding,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    mediaTiles(MediaGroups.of(tiles, grouped = false), selecting = false, selected = mutableStateListOf(), touch = touch, tap = {}, hold = {})
                                }
                            }
                        }
                        ImageViewer(state)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The sideways reach of the photo's blue anywhere on screen (every 24th row), null where there's none. */
    private fun photo(name: String? = null): IntRange? {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        if (name != null) {
            val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        var from = Int.MAX_VALUE; var to = -1
        val line = IntArray(bitmap.width)
        for (y in 0 until bitmap.height step 24) {
            bitmap.getPixels(line, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (x in line.indices) if (blueish(line[x])) { if (x < from) from = x; if (x > to) to = x }
        }
        return if (to < 0) null else from..to
    }

    /** Where the photos' page starts now, in px from the left; null once it's gone. */
    private fun page(): Float? = compose.onAllNodesWithTag("photos").fetchSemanticsNodes().firstOrNull()?.positionInRoot?.x

    /** Opens the first photo, goes Back, and [wait] ms later leaves the page too. */
    private fun backTwice(state: ImageViewerState, wait: Long, page: PagePlace?) {
        state.show((0 until 12).map { i -> ViewerItem("p$i", "IMG_$i.jpg", 0, load = { solid(0xFF1565C0.toInt()) }) }, 0,
            boundsOf = { touch.boundsOf(it) }, page = page)
        compose.waitForIdle()
        assertEquals("p0", state.showing)
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle() // the clock stands still: this only lets the app see the Back before time goes on
        compose.mainClock.advanceTimeBy(wait)
        compose.runOnUiThread { photos = false }
        compose.waitForIdle()
    }

    private fun slidesAway(wait: Long, name: String) {
        val state = ImageViewerState()
        pages(state, PageMotion.Push)
        backTwice(state, wait, place)
        var seen = 0
        var moved = 0f
        for (frame in 0 until 90) {
            compose.mainClock.advanceTimeByFrame()
            val at = page()
            val blue = photo(if (frame == 7) name else null)
            if (at != null && at > moved) moved = at
            if (blue == null) { if (state.showing == null && at == null) break; continue }
            if (at == null) throw AssertionError("frame $frame: the photo (at $blue) outlived its page")
            if (at > 40f) seen++
            assertTrue("frame $frame: the photo is at $blue, over the new page: its own starts at $at", blue.first >= at - 2f)
        }
        assertTrue("the page never moved while the photo was closing", seen > 3 && moved > 300f)
        assertNull(state.showing)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertNull(photo())
    }

    @Test fun backTwiceQuicklyTakesThePhotoOutWithItsPage() = slidesAway(96, "375-photo-early")

    @Test fun aPhotoAlmostInItsTileGoesOutWithItToo() = slidesAway(240, "375-photo-late")

    @Test fun aPhotoFadesWithAPageThatFades() {
        val state = ImageViewerState()
        pages(state, PageMotion.Glide)
        backTwice(state, 96, place)
        var last = -1
        var hidden = -1
        for (frame in 0 until 90) {
            compose.mainClock.advanceTimeByFrame()
            if (photo() != null) last = frame
            if (hidden < 0 && (place?.shown?.invoke() ?: 0f) <= 0f) hidden = frame
            if (hidden >= 0 && frame > hidden + 6) break
        }
        assertTrue("the page never faded", hidden > 0)
        assertTrue("the page was gone at frame $hidden, the photo only after frame $last", last <= hidden)
        assertNull(state.showing)
    }
}
