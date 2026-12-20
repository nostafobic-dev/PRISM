package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonSize
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.MinTouch
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.TipAction
import dev.nostafobic.qefto.design.TipBody
import dev.nostafobic.qefto.design.TipKind
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoBackdrop
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 2.1.0 rc5 list, part 2 (the owner's list of 2026-12-20). Slimmer buttons (N-344, the owner: "the 'Got it' button feels
 * too big. There are other buttons too. Can you slim and compact them?"): drawn 40 dp tall, 44 dp across their card and
 * 34 dp in a tip, the 48 dp still taking the tap. Item 2 (Q3, N-345): the night themes' texture as before 2.1.0, rc22's
 * coarser tile at rc22's strength, on the page only. Item 7 (Q5): the player's page starts at the shelf. Item 8: a swipe up
 * from full screen upright (after the title pull) gives the page back, still upright. Pictures: rc5list2-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc5List2Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { MiniBox.incoming = false; MiniBox.start = false; PlayerMorph.rest(); PlayerMorph.liveAt = 0L }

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

    private val px get() = compose.activity.resources.displayMetrics.density

    private fun near(a: Int, b: Int, by: Int) =
        abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) <= by &&
            abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) <= by &&
            abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)) <= by

    /** How tall the fill of [colour] is down the column [x] within [box] (px). */
    private fun drawnHeight(b: Bitmap, box: Rect, x: Float, colour: Int): Int =
        (box.top.toInt() until box.bottom.toInt()).count { near(b.getPixel(x.toInt(), it), colour, 24) }

    // ---- Slimmer buttons (N-344) -----------------------------------------------------------------------------------

    @Test fun buttonsAreDrawnSlimmerInTheSameTapArea() {
        var taps = 0
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                Column(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                    // Wider than its words (not stretched), so a column of its fill is clear of them.
                    GlassButton("Got it", { taps++ }, Modifier.widthIn(min = 200.dp).testTag("words"), kind = ButtonKind.Primary)
                    GlassButton("Continue", {}, Modifier.padding(top = 24.dp).fillMaxWidth().testTag("wide"), kind = ButtonKind.Primary)
                    Box(Modifier.padding(top = 24.dp).fillMaxWidth().background(Color(0xFFF2F2F2)).padding(16.dp)) {
                        TipBody(TipKind.Info, "Hold the logo", "Slide onto a side and let go.", onClose = null) {
                            TipAction("Never show", {}, strong = false)
                            GlassButton("Got it", {}, Modifier.widthIn(min = 160.dp).testTag("tip"), kind = ButtonKind.Primary)
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        val b = shot()
        save(b, "rc5list2-buttons")
        val accent = QeftoLooks.Light.palette.accent.toArgb()
        for ((tag, dp) in listOf("words" to 40, "wide" to 44, "tip" to 34)) {
            val box = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertEquals("$tag: the box that takes the tap stays 48 dp", MinTouch.value, box.height / px, 0.6f)
            val drawn = drawnHeight(b, box, box.left + 30 * px, accent) / px
            assertEquals("$tag: drawn $dp dp tall (was 48)", dp.toFloat(), drawn, 1.5f)
        }
        // The 4 dp above the drawn pill still take the tap.
        compose.onNodeWithTag("words").performTouchInput { click(Offset(centerX, 1.5f * px)) }
        compose.mainClock.advanceTimeBy(400)
        assertEquals("a tap just above the pill presses it", 1, taps)
        // A tip's spotlight round a stretched button is cut to the drawn pill (CloudSettingsPage's Free up space).
        val outline = ButtonSize.Regular.shape(wide = true).createOutline(Size(300f, 144f), LayoutDirection.Ltr, Density(3f)) as Outline.Rounded
        assertEquals(6f, outline.roundRect.top, 0.01f)
        assertEquals(138f, outline.roundRect.bottom, 0.01f)
    }

    // ---- Item 2: the night themes' texture -------------------------------------------------------------------------

    private val night = listOf("dark", "orchid", "cobalt", "espresso", "radar", "jade")

    /** CIE L* of an sRGB colour. */
    private fun lightness(c: Int): Double {
        fun lin(v: Int) = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        val y = 0.2126 * lin((c shr 16) and 255) + 0.7152 * lin((c shr 8) and 255) + 0.0722 * lin(c and 255)
        val f = if (y > 216.0 / 24389) cbrt(y) else y * 24389 / 27 / 116 + 16.0 / 116
        return 116 * f - 16
    }

    /** The mean change in L* the texture makes on [key]'s page (rc22's measure, N-290). */
    private fun meanChange(key: String): Double {
        val overlay = Textures.overlayBitmap(RuntimeEnvironment.getApplication(), key)!!
        val page = QeftoLooks.of(key).palette.background.toArgb()
        val base = lightness(page)
        var sum = 0.0; var n = 0
        for (y in 0 until overlay.height step 4) for (x in 0 until overlay.width step 4) {
            val o = overlay.getPixel(x, y)
            val a = (o ushr 24) / 255.0
            val white = (o and 0xFFFFFF) != 0
            fun mix(ch: Int) = ((ch * (1 - a)) + (if (white) 255 * a else 0.0)).toInt().coerceIn(0, 255)
            val c = (mix((page shr 16) and 255) shl 16) or (mix((page shr 8) and 255) shl 8) or mix(page and 255)
            sum += abs(lightness(c) - base); n++
        }
        return sum / n
    }

    @Test fun theNightThemesHaveRc22sTextureAgain() {
        // Dark at rc22's strengths, the five sets solved by rc22's rule: the tile changes their pages as much as Dark's.
        val dark = Textures.of("dark")!!
        assertEquals(0.21f, dark.light, 0.001f); assertEquals(0.63f, dark.shade, 0.001f)
        val target = meanChange("dark")
        assertEquals("Dark's page changes by rc22's 2.7 L*", 2.7, target, 0.1)
        night.forEach { k ->
            val t = Textures.of(k)
            assertNotNull("$k has a texture again", t)
            assertEquals("$k draws rc22's tile", R.raw.texture_linen_night, t!!.res)
            assertEquals("$k tile size", 360, t.tileDp)
            assertEquals("$k: light and shade 1 : 3", 3f, t.shade / t.light, 0.1f)
            assertEquals("$k changes its page as Dark's does", target, meanChange(k), 0.15)
        }
        // The coarser weave: a thread every ~9.1 px of the 1024 px tile (112 threads), where the day's is every 6.1.
        val overlay = Textures.overlayBitmap(RuntimeEnvironment.getApplication(), "dark")!!
        val w = overlay.width
        val profile = DoubleArray(w)
        for (y in 0 until overlay.height step 2) for (x in 0 until w) {
            val c = overlay.getPixel(x, y)
            val a = (c ushr 24).toDouble()
            profile[x] += if ((c and 0xFFFFFF) == 0) -a else a
        }
        val m = profile.average()
        fun corr(lag: Int) = (0 until w).sumOf { (profile[it] - m) * (profile[(it + lag) % w] - m) }
        val best = (4..14).maxBy { corr(it) }
        assertTrue("a thread every $best px (112 threads: 9.1)", best in 8..10)
    }

    @Test fun aNightPageShowsItsWeaveAndHoldsStillAndItsCardsStayPlain() {
        var name by mutableStateOf("dark")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                        Box(Modifier.padding(top = 300.dp, start = 24.dp, end = 24.dp).fillMaxWidth().height(200.dp).testTag("card")
                            .glass(RoundedCornerShape(QeftoRadius.card)))
                    }
                }
            }
        }
        for (k in night) {
            Textures.load(RuntimeEnvironment.getApplication(), k)
            compose.runOnIdle { name = k }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_000)
            val first = shot()
            save(first, "rc5list2-night-$k")
            val p = QeftoLooks.of(k).palette
            var off = 0
            for (y in 0 until (250 * px).toInt() step 17) for (x in 0 until first.width step 13) if (!near(first.getPixel(x, y), p.background.toArgb(), 1)) off++
            assertTrue("$k: the page shows its weave ($off)", off > 100)
            compose.mainClock.advanceTimeBy(30_000)
            assertTrue("$k: still", first.sameAs(shot()))
            // The five sets' light cards are solid (Q3: the page only).
            val cards = p.cards ?: continue
            val box = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
            var weave = 0; var all = 0
            // Under its sheen (the top half: Glass.kt's raisedCard).
            for (y in (box.top + box.height * 0.55f).toInt() until (box.bottom - 30 * px).toInt() step 7)
                for (x in (box.left + 30 * px).toInt() until (box.right - 30 * px).toInt() step 7) { all++; if (!near(first.getPixel(x, y), cards.surface.toArgb(), 2)) weave++ }
            assertEquals("$k: the light card is its own colour, no weave ($weave of $all)", 0, weave)
        }
    }

    // ---- Items 7 and 8: the player -------------------------------------------------------------------------------

    private class Recorder(val onUpright: () -> Unit = {}, val onPage: () -> Unit = {}) : PlayerActions {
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
        override fun close() {}
        override fun fullscreen(on: Boolean) { events += "fullscreen:$on"; if (!on) onPage() }
        override fun uprightFull() { events += "uprightFull"; onUpright() }
        override fun minimize() { events += "minimize" }
        override fun see(through: Boolean) {}
        override fun setBrightness(level: Float) { events += "brightness" }
        override fun setVolume(level: Float) { events += "volume" }
    }

    private val names = listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Dark S01E03.mkv", "Holiday in Lisbon.mp4")
    private val queue = names.mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
    private val all = queue.mapIndexed { i, e -> ShelfItem.Queued(e.uri, e.title, i) }
    private val video = PlayerView("Dark S01E02", playing = true, video = true, shaped = true, aspect = 16f / 9, wide = true, index = 1, queue = queue,
        details = VideoDetails(1920, 1080, 23.976f, "HEVC", "AAC", 2))

    private fun picture(): Rect = compose.onNodeWithContentDescription("picture").fetchSemanticsNode().boundsInRoot
    private fun window(): Rect = compose.activity.window.decorView.let { Rect(0f, 0f, it.width.toFloat(), it.height.toFloat()) }

    @Test fun thePageStartsAtTheShelf() {
        val shelf = Shelf(ShelfSource.Phone, PlayerShelf.sections(ShelfSource.Phone, all, all[1]), all[1], all, "Download › QEFTO › Video")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 754_000; duration = 3_120_000 }, Recorder(), null, null, false, { null },
                        page = true, shelf = shelf) { m -> Box(m.background(Color(0xFF2C5364)).semantics { contentDescription = "picture" }) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        save(shot(), "rc5list2-page")
        // The series place, the title's grey line and the page's Audio & subtitles chip are gone…
        for (gone in listOf("2 of 3 · Dark", "Audio & subtitles", "52:00 · 1080p")) compose.onNodeWithText(gone).assertDoesNotExist()
        // …the picture keeps its subtitles button (paused or touched, the controls show it)…
        compose.onNodeWithContentDescription("Audio and subtitles").assertExists()
        // …and the shelf's first section starts right under the picture.
        val section = compose.onNodeWithText("3 videos · watching order").fetchSemanticsNode().boundsInRoot
        val p = picture()
        assertTrue("the shelf starts under the picture (${section.top - p.bottom} px)", section.top - p.bottom < 72 * px)
    }

    @Test fun aSwipeUpFromFullScreenUprightGivesThePageBack() {
        // The owner's recording 12-43-05: page → the title pulled down → full screen upright → a swipe up turned the
        // screen sideways (the swipe still ran the page's way into full screen). YouTube's gives the page back.
        var page by mutableStateOf(true)
        val actions = Recorder(onUpright = { page = false }, onPage = { page = true })
        val shelf = Shelf(ShelfSource.Queue, emptyList(), null, emptyList())
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 5_000; duration = 600_000 }, actions, null, null, false, { null },
                        page = page, shelf = shelf) { m -> Box(m.background(Color(0xFFE04030)).semantics { contentDescription = "picture" }) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        val start = picture()
        val screen = window()
        // The title pull (Rc3List3Test's).
        compose.onRoot().performTouchInput {
            down(Offset(screen.center.x, start.bottom + 60 * density))
            repeat(12) { moveBy(Offset(0f, 12 * density), delayMillis = 16) }
            up()
        }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(listOf("uprightFull"), actions.events)
        assertTrue("full screen upright", !page)
        // Up the middle, as in the recording.
        compose.onRoot().performTouchInput { swipe(Offset(screen.center.x, screen.height * 0.6f), Offset(screen.center.x, screen.height * 0.3f), 300) }
        compose.mainClock.advanceTimeBy(1_000)
        save(shot(), "rc5list2-swipe-up-page")
        assertEquals("the page back, not full screen sideways", listOf("uprightFull", "fullscreen:false"), actions.events)
        assertTrue("on the page again", page)
        assertTrue("the picture back at the top (${picture().top})", picture().top < screen.height * 0.15f)
    }
}
