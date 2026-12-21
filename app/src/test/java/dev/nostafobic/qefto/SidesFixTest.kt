package dev.nostafobic.qefto

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoMark
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * 2.1.0 calmer night plan part 1 (N-359, the owner after rc14: "fix the mistouch of sides switching … the side option
 * showing animation was a little bit faster before, now it feels slow and sloppy … fix the about icon (left side of its
 * head it cut)"): the finger that held the logo picks only after a deliberate slide once the menu is open, the menu
 * opens and folds quickly again (still without overshoot, N-354), and a tappable section's header no longer clips its
 * icon (the About card's head). Pictures: app/build/screenshots/sidesfix-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SidesFixTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The node tagged [tag] as drawn in the window (captureToImage() waits for a hardware frame Robolectric never makes). */
    private fun picture(tag: String): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val whole = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(android.graphics.Canvas(whole)) }
        val b = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow
        return Bitmap.createBitmap(whole, b.left.toInt(), b.top.toInt(), b.width.toInt(), b.height.toInt())
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The held finger: only a slide after the menu has opened picks
    // -----------------------------------------------------------------------------------------------------------------

    private var side by mutableStateOf(Side.Files)
    private var picks = 0
    private var screen = IntSize.Zero

    private fun menu(state: SidesMenuState) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("jade")) {
                Box(Modifier.fillMaxSize().onSizeChanged { screen = it }) {
                    SidesMenu(state, side) { side = it; picks++ }
                }
            }
        }
        compose.mainClock.advanceTimeBy(100)
    }

    private val density get() = compose.activity.resources.displayMetrics.density

    /** The top bar's logo, where the owner's thumb holds it (32 dp, top left). */
    private fun logo() = Rect(Offset(24f * density, 44f * density), androidx.compose.ui.geometry.Size(32f * density, 32f * density))

    /** Holds the logo: the finger on it, the menu opening (what AppChrome's logo does after the long-press timeout). */
    private fun hold(state: SidesMenuState, at: Offset) {
        compose.runOnIdle { state.anchor = logo(); state.finger = at; state.open = true }
    }

    /**
     * [ms] of frames with a still finger at [at] that keeps reporting tiny moves, as a real one does, one per frame (the
     * test clock moves in whole 16 ms frames).
     */
    private fun stillFinger(state: SidesMenuState, at: Offset, ms: Int, wobbles: Boolean = true) {
        val end = compose.mainClock.currentTime + ms; var i = 0
        while (compose.mainClock.currentTime < end) {
            val wobble = Offset(if (i % 2 == 0) 1.2f else -0.8f, if (i % 3 == 0) 0.9f else -1.1f)
            compose.runOnIdle { if (wobbles && state.finger != null) state.finger = at + wobble }
            compose.mainClock.advanceTimeBy(16)
            i++
        }
    }

    /** Where side [k]'s piece sits on screen once the menu is open (SidesMenu's own geometry at rest). */
    private fun pieceOnScreen(k: Int): Offset {
        val w = screen.width.toFloat(); val h = screen.height.toFloat()
        val big = minOf(w, h) * 0.62f
        val middle = Offset(w / 2f, h * 0.45f)
        val c = QeftoMark.centroids[QeftoMark.clockwise[k]]
        return middle - Offset(big / 2f, big / 2f) + (c + (c - Offset(50f, 50f)) * 0.17f) * (big / 100f)
    }

    /** Where side [k]'s piece is on the top bar's logo, where a thumb holding it may rest. */
    private fun onLogoPiece(k: Int): Offset = logo().topLeft + QeftoMark.centroids[QeftoMark.clockwise[k]] * (logo().width / 100f)

    @Test fun aHeldFingerThatNeverSlidesPicksNothing() {
        val state = SidesMenuState()
        menu(state)
        // As in the owner's recording: from every side, the thumb resting on any of the logo's pieces, held still (or
        // trembling a pixel) while the menu flies out from under it, then let go at any moment.
        for (start in Side.entries) for (piece in Side.entries.indices) for (wobbles in listOf(false, true)) for (letGoAt in listOf(96, 272, 704)) {
            compose.runOnIdle { side = start; picks = 0 }
            compose.mainClock.advanceTimeBy(32)
            val at = onLogoPiece(piece)
            hold(state, at)
            stillFinger(state, at, letGoAt, wobbles)
            if (letGoAt >= 272) assertTrue("the menu had opened under the still finger", opening(state) > 0.97f)
            compose.runOnIdle { state.lift() }
            compose.mainClock.advanceTimeBy(900)
            val how = "held from $start on the logo's ${Side.entries[piece]} piece${if (wobbles) ", trembling," else ""} and let go after $letGoAt ms without sliding"
            assertEquals("$how: the side stays", start, side)
            assertEquals("$how: nothing was picked", 0, picks)
            assertTrue("$how: the menu stays open for a tap or a slide", state.open && state.visible)
            compose.runOnIdle { state.open = false }
            compose.mainClock.advanceTimeBy(900)
            assertTrue("Back or a tap outside folds it", !state.visible)
        }
    }

    @Test fun aFingerSlidingAcrossTheLogoInFlightPicksNothing() {
        // A slide that happens during the flight is not counted: only one started once the menu is open.
        val state = SidesMenuState()
        menu(state)
        compose.runOnIdle { side = Side.Media; picks = 0 }
        val at = onLogoPiece(Side.Files.ordinal)
        hold(state, at)
        val target = pieceOnScreen(Side.Cloud.ordinal)
        // The finger heads for Cloud while the menu opens (8 frames, about 130 ms) and is let go of the moment it's there.
        for (i in 1..8) {
            compose.runOnIdle { state.finger = at + (target - at) * (i / 8f) }
            compose.mainClock.advanceTimeBy(16)
        }
        assertTrue("let go before the menu was open", opening(state) < 0.97f)
        compose.runOnIdle { state.lift() }
        compose.mainClock.advanceTimeBy(900)
        assertEquals(Side.Media, side)
        assertEquals(0, picks)
        assertTrue(state.open)
    }

    @Test fun slidingOntoASideOnceOpenPicksIt() {
        val state = SidesMenuState()
        menu(state)
        for (target in listOf(Side.Cloud, Side.Media, Side.Hub)) {
            compose.runOnIdle { side = Side.Files; picks = 0 }
            compose.mainClock.advanceTimeBy(32)
            val at = logo().center
            hold(state, at)
            stillFinger(state, at, 400)
            assertTrue("open", opening(state) > 0.97f)
            // Now a deliberate slide onto the side's piece, then let go.
            val to = pieceOnScreen(target.ordinal)
            for (i in 1..16) {
                compose.runOnIdle { state.finger = at + (to - at) * (i / 16f) }
                compose.mainClock.advanceTimeBy(16)
            }
            compose.runOnIdle { state.lift() }
            compose.mainClock.advanceTimeBy(1_200)
            assertEquals("slid onto $target and let go: that side", target, side)
            assertTrue("the grown piece is gone", !state.visible)
        }
    }

    @Test fun aSlideShorterThanTheTouchSlopPicksNothing() {
        val state = SidesMenuState()
        menu(state)
        compose.runOnIdle { side = Side.Files; picks = 0 }
        // Held right on the Cloud piece's spot once open, then nudged a little and let go: not a slide.
        val at = logo().center
        hold(state, at)
        stillFinger(state, at, 400)
        val slop = android.view.ViewConfiguration.get(compose.activity).scaledTouchSlop.toFloat()
        compose.runOnIdle { state.finger = at + Offset(slop * 0.6f, 0f) }
        compose.mainClock.advanceTimeBy(16)
        compose.runOnIdle { state.lift() }
        compose.mainClock.advanceTimeBy(900)
        assertEquals(Side.Files, side)
        assertEquals(0, picks)
        assertTrue(state.open)
    }

    @Test fun armedSlideLogic() {
        val slide = ArmedSlide(slop = 10f)
        assertTrue("not before the menu is open", !slide.follow(Offset(0f, 0f)))
        assertTrue(!slide.follow(Offset(200f, 200f)))
        slide.open(Offset(5f, 5f))
        assertTrue("small moves round where the finger was at the opening", !slide.follow(Offset(9f, 11f)))
        assertTrue(!slide.armed)
        assertTrue("past the slop: a slide", slide.follow(Offset(5f, 16f)))
        assertTrue("and it stays one, even back near the start", slide.follow(Offset(5f, 6f)))
        slide.reset()
        assertTrue(!slide.armed && !slide.follow(Offset(100f, 100f)))
        // Opened with no finger on screen (let go during the flight): the first report is where it starts from.
        slide.open(null)
        assertTrue(!slide.follow(Offset(50f, 50f)))
        assertTrue(slide.follow(Offset(50f, 70f)))
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Speed: as quick as before N-354, still without overshoot
    // -----------------------------------------------------------------------------------------------------------------

    /** The spring's value at each 1 ms from 0 to 1 (or 1 to 0), on a fake clock. */
    private fun curve(stiffness: Float, from: Float, to: Float): List<Float> {
        val spec = spring(dampingRatio = 1f, stiffness = stiffness, visibilityThreshold = 0.001f).vectorize(Float.VectorConverter)
        val a = AnimationVector1D(from); val b = AnimationVector1D(to); val v = AnimationVector1D(0f)
        return (0..800).map { ms -> spec.getValueFromNanos(ms * 1_000_000L, a, b, v).value }
    }

    /**
     * How open the menu is (its blur behind follows the opening exactly), once the looper has passed Compose's snapshot
     * notices on: on Robolectric's paused looper they wait for an idle.
     */
    private fun opening(state: SidesMenuState): Float { compose.runOnIdle { }; return state.blur }

    @Test fun theMenuOpensAndFoldsQuicklyAgain() {
        val open = curve(SIDES_OPEN_STIFFNESS, 0f, 1f)
        val tick = open.indexOfFirst { it > 0.97f }
        assertTrue("the opening's tick at $tick ms (rc11: about 230 ms; N-354 made it 430)", tick in 200..280)
        assertTrue("never past open", open.all { it <= 1f + 1e-4f })
        val fold = curve(SIDES_FOLD_STIFFNESS, 1f, 0f)
        val home = fold.indexOfFirst { it < 0.05f }
        assertTrue("folded home (the landing tick) at $home ms", home in 1..250)
        assertTrue("never past home", fold.all { it >= -1e-4f })
        val reopen = curve(SIDES_REOPEN_STIFFNESS, 0.72f, 1f)
        assertTrue("let go of a drag: back open in under 280 ms", reopen.indexOfFirst { it > 0.992f } in 1..280)
        listOf(SIDES_PULL_STIFFNESS, SIDES_LEAN_STIFFNESS).forEach { s ->
            assertTrue("pull and lean settle without overshoot", curve(s, 0f, 1f).all { it <= 1f + 1e-4f })
        }

        // And in the menu itself, frame by frame (the blur behind follows the opening exactly).
        val state = SidesMenuState()
        menu(state)
        compose.runOnIdle { state.anchor = logo(); state.open = true }
        var start = compose.mainClock.currentTime
        while (opening(state) <= 0.97f && compose.mainClock.currentTime - start < 1_000) compose.mainClock.advanceTimeBy(16)
        val opened = compose.mainClock.currentTime - start
        assertTrue("open in the menu at $opened ms (a frame or two after the spring's own)", opened in 200..310)
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { state.open = false }
        start = compose.mainClock.currentTime
        while (opening(state) >= 0.05f && compose.mainClock.currentTime - start < 1_000) compose.mainClock.advanceTimeBy(16)
        val folded = compose.mainClock.currentTime - start
        assertTrue("folded in the menu at $folded ms", folded in 100..280)
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The About icon whole: a tappable section's header no longer clips what's in it
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun theAboutCardsIconIsWhole() {
        // The You sheet's About card's header as drawn on the phone: the icon at the row's top left, beside two lines.
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Box(Modifier.background(Color.Black).width(380.dp).testTag("header")) {
                    dev.nostafobic.qefto.design.SectionHeader("About", "Who makes Qefto, its code, tips and how to say hi", R.drawable.ic_person, onClick = {})
                }
            }
        }
        val row = picture("header")
        val px = (22f * density).toInt(); val top = (2f * density).toInt()
        val b = Bitmap.createBitmap(row, 0, top, px, px)
        save(Bitmap.createScaledBitmap(b, px * 4, px * 4, false), "sidesfix-about-icon")
        // Phosphor's "user" is symmetric about its middle: each pixel matches its mirror. The pill-shaped clip of the row
        // (QeftoRadius.control / 4 = about 250 dp, so the row's half height) cut the head's upper left away.
        var ink = 0L; var off = 0L
        for (y in 0 until b.height) for (x in 0 until b.width / 2) {
            val l = (b.getPixel(x, y) shr 8) and 255
            val r = (b.getPixel(b.width - 1 - x, y) shr 8) and 255
            ink += l + r
            off += abs(l - r)
        }
        assertTrue("the About icon's halves mirror (off by ${off * 100 / ink.coerceAtLeast(1)} % of its ink)", off * 100 < ink * 6)
        // And the ring's upper left, the part that was missing, has ink.
        val s = px / 256f
        val upperLeft = Offset((128 - 70 * 0.707f + 6) * s, (96 - 70 * 0.707f + 6) * s)
        val near = (-2..2).flatMap { dx -> (-2..2).map { dy -> b.getPixel((upperLeft.x + dx).toInt(), (upperLeft.y + dy).toInt()) } }
        assertTrue("the head's upper left is drawn", near.any { ((it shr 8) and 255) > 110 })
    }

    /** The You sheet's About card as the owner saw it, on Dark and on Jade. */
    @Test fun lookAtTheAboutCard() {
        var look by mutableStateOf("dark")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look)) {
                Column(Modifier.background(QeftoColors.Background).padding(16.dp).width(380.dp).testTag("sheet")) {
                    SectionCard("About", detail = "Who makes Qefto, its code, tips and how to say hi", icon = R.drawable.ic_person, onClick = {})
                }
            }
        }
        for (key in listOf("dark", "jade")) {
            compose.runOnIdle { look = key }
            save(picture("sheet"), "sidesfix-about-$key")
        }
    }
}
