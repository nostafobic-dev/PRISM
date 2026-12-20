package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.OwnBlur
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SHEET_BLUR
import dev.nostafobic.qefto.design.SHEET_HAND_BACK_MS
import dev.nostafobic.qefto.design.SOFT_EDGE
import dev.nostafobic.qefto.design.SheetBlurForTests
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.hiddenAbove
import dev.nostafobic.qefto.design.hiddenBelow
import dev.nostafobic.qefto.design.softEdges
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.abs

/**
 * 2.1.0 rc3 list, part 4 (the owner's items 2 and 4, recordings 12-18-09, 12-20-03 and 12-30-30; N-336). Item 2: QEFTO
 * blurs what's under a pop-up itself, all the time (Android's blur behind the window was gone once QEFTO had been left
 * and come back to, flashed round a folder picker, and cut off at once when About over You closed); a pop-up over
 * another blurs that one, and closing it hands the sharp picture back smoothly. Item 4: content scrolling inside a box
 * (pop-ups, the player's page, lists in pop-ups) goes soft at the box's top and bottom, as the page does under the top
 * bar, instead of being cut by a line. Pictures: rc3list4-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List4Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { SheetBlurForTests.on = false; SheetBlurForTests.off = false }

    private val density get() = compose.activity.resources.displayMetrics.density
    private val full get() = (SHEET_BLUR.value * density).toInt()

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The activity's window as drawn by the GPU (render effects included). */
    private fun shoot(): Bitmap {
        compose.waitForIdle()
        val window = compose.activity.window
        val picture = Bitmap.createBitmap(window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { window.decorView.draw(Canvas(picture)) }
        return picture
    }

    /** Fine detail in an area: each pixel's distance from its neighbours' average. */
    private fun detail(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        fun lum(x: Int, y: Int) = b.getPixel(x, y).let { ((it shr 16) and 255) * 0.299 + ((it shr 8) and 255) * 0.587 + (it and 255) * 0.114 }
        for (y in top + 3 until bottom - 3) for (x in left + 3 until right - 3 step 2) {
            val around = (lum(x - 3, y) + lum(x + 3, y) + lum(x, y - 3) + lum(x, y + 3)) / 4
            sum += abs(lum(x, y) - around); n++
        }
        return if (n == 0) 0.0 else sum / n
    }

    // ---------------------------------------------------------------------------------------------
    // Item 2: the blur under pop-ups
    // ---------------------------------------------------------------------------------------------

    private var you by mutableStateOf(true)
    private var about by mutableStateOf(false)
    private var page: View? = null
    private var youView: View? = null
    private var gone = false

    /** A page of words with You over it, and About over You when [about] (opened beside it, as YouSheet does). */
    private fun popUps() {
        SheetBlurForTests.on = true
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                page = LocalView.current
                Column(Modifier.fillMaxSize().background(Qefto.palette.background).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(18) { QeftoText("41 GB used · Holiday photos $it", style = Qefto.type.headline) }
                }
                if (you) GlassDialog({ you = false }, "You") {
                    youView = LocalView.current
                    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { gone = true } }
                    repeat(4) { QeftoText("Themes · App icon · Style $it") }
                }
                if (about) GlassDialog({ about = false }, "About QEFTO") { QeftoText("I'm currently 19.") }
            }
        }
        settle()
    }

    /** Lets the windows attach or go (on Robolectric's looper) and the moves run (on the compose clock). */
    private fun settle() = repeat(4) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); compose.mainClock.advanceTimeBy(500) }

    @Test fun aPopUpBlursThePageItselfAndKeepsItWhenQeftoIsLeftAndComesBack() {
        popUps()
        val host = page!!
        assertTrue("the page blurred by QEFTO (${OwnBlur.radius(host)} of $full px)", abs(OwnBlur.radius(host) - full) <= 2)
        // Android isn't asked to blur behind the pop-up's window any more.
        compose.runOnIdle {
            val window = (youView!!.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                ?: generateSequence(youView!!.parent) { it.parent }.filterIsInstance<androidx.compose.ui.window.DialogWindowProvider>().first().window
            assertEquals(0, window.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            assertEquals(0, window.attributes.blurBehindRadius)
        }
        val before = shoot()
        save(before, "rc3list4-blur-open")
        // QEFTO left for the home screen (12-18-09) and back: the page is still blurred, as it was.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.mainClock.advanceTimeBy(1_000)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.mainClock.advanceTimeBy(500)
        assertTrue("still blurred after coming back (${OwnBlur.radius(host)})", abs(OwnBlur.radius(host) - full) <= 2)
        val after = shoot()
        save(after, "rc3list4-blur-back")
        // The words behind are no sharper than they were (the recording showed "41 GB used" readable).
        val w = after.width; val h = after.height
        val sharp = detail(before, 0, 0, w, h / 8)
        val back = detail(after, 0, 0, w, h / 8)
        assertTrue("as soft as before ($back vs $sharp)", back <= sharp * 1.15 + 0.2)
    }

    @Test fun aPopUpOverAnotherBlursThatOneAndHandsItBackSmoothly() {
        popUps()
        val host = page!!
        compose.runOnIdle { about = true }
        settle()
        val sheet = youView!!
        assertTrue("You blurred under About (${OwnBlur.radius(sheet)})", abs(OwnBlur.radius(sheet) - full) <= 2)
        assertTrue("the page stays blurred under both", abs(OwnBlur.radius(host) - full) <= 2)
        // About pulled down (12-20-03): You comes back into focus under the finger, not all at once at the end.
        val seen = ArrayList<Int>()
        val title = compose.onNodeWithText("About QEFTO")
        title.performTouchInput { down(center) }
        repeat(12) {
            title.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 22f * density)) }
            compose.mainClock.advanceTimeByFrame()
            seen += OwnBlur.radius(sheet)
        }
        title.performTouchInput { up() }
        repeat(30) { compose.mainClock.advanceTimeByFrame(); seen += OwnBlur.radius(sheet) }
        settle()
        println("HAND BACK $seen")
        assertEquals("sharp again once About is gone", 0, OwnBlur.radius(sheet))
        val between = seen.filter { it in 3 until full - 2 }
        assertTrue("You eases back through the frames (${seen})", between.size >= 4)
        assertTrue("never blurrier on the way back", seen.zipWithNext().all { (a, b) -> b <= a + 2 })
        assertTrue("the page still blurred under You", abs(OwnBlur.radius(host) - full) <= 2)
    }

    @Test fun aPopUpClosedByAButtonEasesTheBlurAway() {
        // A button closes a pop-up by taking it away at once: the blur it set doesn't snap off with it, it eases away
        // (an animator of SHEET_HAND_BACK_MS; Robolectric runs it in one step, so only its ends are checked here).
        // As on a phone with animations on (with Remove animations, Android ends an animator at once: no ease).
        android.animation.ValueAnimator::class.java.getMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, 1f)
        val px = full // read first: reading the activity lets the looper run
        val view = View(compose.activity)
        OwnBlur.set(view, "pop-up", px)
        OwnBlur.release(view, "pop-up")
        val right = OwnBlur.radius(view)
        assertEquals("not snapped off", px, right)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SHEET_HAND_BACK_MS * 2))
        assertEquals(0, OwnBlur.radius(view))
        // And a real pop-up taken away leaves the page sharp.
        popUps()
        val host = page!!
        compose.runOnIdle { you = false }
        settle()
        assertTrue("gone", gone)
        assertEquals(0, OwnBlur.radius(host))
    }

    @Test fun withoutBlurNothingIsBlurred() {
        SheetBlurForTests.off = true
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                page = LocalView.current
                GlassDialog({}, "You") { QeftoText("Themes") }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(0, OwnBlur.radius(page!!))
    }

    // ---------------------------------------------------------------------------------------------
    // Item 4: soft edges
    // ---------------------------------------------------------------------------------------------

    private var boxQuality by mutableStateOf(GlassQuality.Backdrop)
    private var boxSoft by mutableStateOf(true)
    private var boxScroll: androidx.compose.foundation.ScrollState? = null
    private var boxShown = false

    /** Cards of words in a 400 dp box (soft edges when [soft]), scrolled by [by] px, on the page's colour. */
    private fun softBox(quality: GlassQuality, by: Int, soft: Boolean = true) {
        compose.mainClock.autoAdvance = false
        if (!boxShown) {
            boxShown = true
            compose.setContent {
                QeftoTheme(look = QeftoLooks.of("dark"), glass = GlassStyle(quality = boxQuality)) {
                    Box(Modifier.fillMaxSize().background(Qefto.palette.background).padding(top = 100.dp)) {
                        val scroll = rememberScrollState().also { boxScroll = it }
                        Column(Modifier.fillMaxWidth().height(400.dp).then(if (boxSoft) Modifier.softEdges(scroll) else Modifier).verticalScroll(scroll)
                            .padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(16) { i ->
                                Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp)) {
                                    QeftoText("Holiday photos $i", style = Qefto.type.headline)
                                    QeftoText("41 folders · 519 files · backed up today", style = Qefto.type.callout)
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.runOnIdle { boxQuality = quality; boxSoft = soft }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { kotlinx.coroutines.runBlocking { boxScroll!!.scrollTo(by) } }
        compose.mainClock.advanceTimeBy(500)
    }

    /** How far each row in [from]…[to] (px) is from the page colour, on average: 0 where nothing of the content shows. */
    private fun ink(b: Bitmap, from: Int, to: Int): Double {
        val page = QeftoLooks.of("dark").palette.background
        val pr = (page.red * 255).toInt(); val pg = (page.green * 255).toInt(); val pb = (page.blue * 255).toInt()
        var sum = 0.0; var n = 0
        for (y in from until to) for (x in (24 * density).toInt() until b.width - (24 * density).toInt() step 3) {
            val c = b.getPixel(x, y)
            sum += abs(((c shr 16) and 255) - pr) + abs(((c shr 8) and 255) - pg) + abs((c and 255) - pb); n++
        }
        return sum / n
    }

    @Test fun scrolledContentGoesSoftAtTheBoxsEdgesInsteadOfBeingCut() {
        val d = density
        val top = (100 * d).toInt(); val bottom = (500 * d).toInt(); val zone = (SOFT_EDGE.value * d).toInt()
        // At rest at its top: a sharp top, a soft bottom (more below).
        softBox(GlassQuality.Backdrop, 0)
        val rest = shoot().also { save(it, "rc3list4-soft-rest") }
        // Scrolled into the middle: both edges soft. The same rows without soft edges are cut by a line.
        softBox(GlassQuality.Backdrop, (330 * d).toInt())
        val mid = shoot().also { save(it, "rc3list4-soft-middle") }
        softBox(GlassQuality.Backdrop, (330 * d).toInt(), soft = false)
        val cut = shoot().also { save(it, "rc3list4-soft-cut") }
        // How much the rows stand out from the page on average, across the whole box.
        val content = ink(cut, top, bottom)
        val edgeSoft = ink(mid, top, top + (4 * d).toInt())
        val edgeCut = ink(cut, top, top + (4 * d).toInt())
        val bottomSoft = ink(mid, bottom - (4 * d).toInt(), bottom)
        println("SOFT content $content; top edge: soft $edgeSoft, cut $edgeCut; bottom edge soft $bottomSoft, cut ${ink(cut, bottom - (4 * d).toInt(), bottom)}")
        assertTrue("the cut box has a hard line of rows at its top ($edgeCut vs $content)", edgeCut > content * 0.5)
        assertTrue("nothing left of the rows at the top edge ($edgeSoft)", edgeSoft < content * 0.08)
        assertTrue("nor at the bottom edge ($bottomSoft)", bottomSoft < content * 0.08)
        // Below the top zone the rows are as they were.
        val inner = ink(mid, top + zone + (8 * d).toInt(), bottom - zone - (8 * d).toInt())
        val innerCut = ink(cut, top + zone + (8 * d).toInt(), bottom - zone - (8 * d).toInt())
        assertTrue("untouched between the edges ($inner vs $innerCut)", abs(inner - innerCut) < innerCut * 0.03 + 0.5)
        // The zone loses its detail toward the edge (blurred, not only faded).
        val soft = detail(mid, 0, top + (8 * d).toInt(), mid.width, top + (16 * d).toInt())
        val sharp = detail(cut, 0, top + (8 * d).toInt(), cut.width, top + (16 * d).toInt())
        assertTrue("softened near the edge ($soft vs $sharp)", soft < sharp * 0.5)
        // At rest the top is sharp (nothing above), the bottom soft.
        val restTop = detail(rest, 0, top + (2 * d).toInt(), rest.width, top + (24 * d).toInt())
        softBox(GlassQuality.Backdrop, 0, soft = false)
        val restCut = shoot()
        val restTopCut = detail(restCut, 0, top + (2 * d).toInt(), restCut.width, top + (24 * d).toInt())
        assertTrue("at rest the top is untouched ($restTop vs $restTopCut)", abs(restTop - restTopCut) < restTopCut * 0.05 + 0.2)
        assertTrue("at rest the bottom is soft", ink(rest, bottom - (4 * d).toInt(), bottom) < content * 0.08)
    }

    @Test fun withoutLiveBlurTheEdgesStillFade() {
        val d = density
        val top = (100 * d).toInt()
        softBox(GlassQuality.Static, (330 * d).toInt())
        val faded = shoot().also { save(it, "rc3list4-soft-static") }
        softBox(GlassQuality.Static, (330 * d).toInt(), soft = false)
        val cut = shoot()
        val content = ink(cut, top, (500 * d).toInt())
        val edge = ink(faded, top, top + (4 * d).toInt())
        println("STATIC content $content edge $edge cut ${ink(cut, top, top + (4 * d).toInt())}")
        assertTrue("faded out at the edge ($edge of $content)", edge < content * 0.08)
    }

    private object NoActions : PlayerActions {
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
        override fun startOver() {}
        override fun frame(maxWidth: Int, done: (Bitmap?) -> Unit) = done(null)
    }

    @Test fun thePlayersPageGoesSoftUnderThePicture() {
        val queue = (1..12).map { QueueEntry(android.net.Uri.parse("content://media/$it"), "Holiday in Lisbon, day $it.mp4") }
        val all = queue.mapIndexed { i, e -> ShelfItem.Queued(e.uri, e.title, i) }
        val video = PlayerView("Holiday in Lisbon, day 2", playing = true, video = true, shaped = true, aspect = 16f / 9, wide = true, index = 1,
            queue = queue, hasNext = true, hasPrevious = true)
        val shelf = Shelf(ShelfSource.Phone, PlayerShelf.sections(ShelfSource.Phone, all, all[1]), all[1], all, "Download › QEFTO › Video")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark, glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 754_000; duration = 3_120_000 }, NoActions, null, null, false, { null },
                        page = true, shelf = shelf) { m -> Box(m.background(androidx.compose.ui.graphics.Color(0xFF2C5364))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        // The rc5 list, item 7: the page starts at the shelf (the Audio & subtitles chip this swipe started on went).
        compose.onRoot().performTouchInput {
            swipe(androidx.compose.ui.geometry.Offset(centerX, height * 0.75f), androidx.compose.ui.geometry.Offset(centerX, height * 0.75f - 800f), 400)
        }
        compose.mainClock.advanceTimeBy(1_500)
        val b = shoot()
        save(b, "rc3list4-player-page-scrolled")
        // Right under the picture the page is the page's own colour: no row cut by the picture's edge.
        val stage = (pageStageHeight((b.width / density).dp, (b.height / density).dp, 16f / 9).value * density).toInt()
        val page = QeftoLooks.Dark.palette.background
        val pr = (page.red * 255).toInt(); val pg = (page.green * 255).toInt(); val pb = (page.blue * 255).toInt()
        var far = 0.0; var n = 0
        for (y in stage + 2 until stage + (3 * density).toInt()) for (x in 0 until b.width step 3) {
            val c = b.getPixel(x, y)
            far += abs(((c shr 16) and 255) - pr) + abs(((c shr 8) and 255) - pg) + abs((c and 255) - pb); n++
        }
        println("PAGE under the picture: ${far / n} (stage $stage px)")
        assertTrue("only the page's colour at the picture's edge (${far / n})", far / n < 3.0)
    }

    @Test fun aLazyListKnowsWhatsHiddenAboveAndBelow() {
        var list: LazyListState? = null
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                val state = rememberLazyListState().also { list = it }
                LazyColumn(Modifier.fillMaxWidth().height(300.dp).softEdges(state), state = state, contentPadding = PaddingValues(vertical = 20.dp)) {
                    items(30) { QeftoText("Folder $it", Modifier.height(48.dp)) }
                }
            }
        }
        compose.waitForIdle()
        val l = list!!
        val pad = 20 * density
        compose.runOnIdle {
            assertEquals(0f, l.hiddenAbove(), 0.5f)
            assertTrue("more below", l.hiddenBelow() > 1_000f)
        }
        compose.runOnIdle { kotlinx.coroutines.runBlocking { l.scrollBy(pad + 30f) } }
        compose.runOnIdle { assertEquals("the padding goes first, then the rows", 30f, l.hiddenAbove(), 2f) }
        compose.runOnIdle { kotlinx.coroutines.runBlocking { l.scrollToItem(29) } }
        compose.runOnIdle {
            assertTrue("rows above", l.hiddenAbove() > 1_000f)
            assertEquals("nothing below at the end", 0f, l.hiddenBelow(), 0.5f)
        }
    }
}
