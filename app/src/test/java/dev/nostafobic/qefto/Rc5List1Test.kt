package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.GlassTabBar
import dev.nostafobic.qefto.design.GlassToggle
import dev.nostafobic.qefto.design.LocalTipAnchors
import dev.nostafobic.qefto.design.OnCard
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLook
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SPOTLIGHT_DIM
import dev.nostafobic.qefto.design.TipAnchors
import dev.nostafobic.qefto.design.tipAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sqrt

/**
 * 2.1.0 rc5 list, part 1 (the owner's list of 2026-12-20, N-343): the kit. Item 1: buttons pills and circles again
 * (ButtonGlassTest checks the shapes). Item 4: no edge round the night sets' bold fills (the main button, a switch that's
 * on, the tab bar's lit pill). Items 5 and 6: no press tint on the tab bar or the segmented control's options, and a swipe
 * across the control leaves none behind. Item 3: the spotlight's hole is the element itself, in its own shape, with no
 * line or glow round it; a tab's is the pill it lights in. Pictures: rc5list1-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc5List1Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun fresh() {
        compose.activity.getSharedPreferences("qefto.tips", 0).edit().clear().commit()
        Tips.forget()
    }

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
    private fun dp(v: Float) = (v * px).toInt()

    private fun rgb(c: Int) = floatArrayOf(((c shr 16) and 0xFF).toFloat(), ((c shr 8) and 0xFF).toFloat(), (c and 0xFF).toFloat())
    private fun distance(a: Int, b: Int): Float = rgb(a).zip(rgb(b).toList()).map { (x, y) -> (x - y) * (x - y) }.sum().let { sqrt(it) }

    // ---- Item 4: no edge round a bold fill -----------------------------------------------------------------------------

    private var edgeLook by mutableStateOf(QeftoLooks.Cobalt)

    @Test fun theBoldFillsHaveNoEdgeOnTheNightSets() {
        compose.setContent {
            key(edgeLook.key) {
                QeftoTheme(look = edgeLook) {
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(24.dp)) {
                        // On the page (Cobalt's pink was edged there) and on a card (Orchid's and Jade's light cards were;
                        // since the calmer night, N-361, a card is a step of the page and the main button off-white).
                        GlassButton("Unlock", {}, Modifier.fillMaxWidth().testTag("page"), kind = ButtonKind.Primary)
                        Box(Modifier.padding(top = 24.dp).testTag("pageToggle")) { GlassToggle(true, {}) }
                        Box(Modifier.padding(top = 24.dp).fillMaxWidth().background(QeftoColors.Surface).padding(24.dp)) {
                            OnCard {
                                Column {
                                    GlassButton("Unlock", {}, Modifier.fillMaxWidth().testTag("card"), kind = ButtonKind.Primary)
                                    Box(Modifier.padding(top = 24.dp).testTag("cardToggle")) { GlassToggle(true, {}) }
                                }
                            }
                        }
                    }
                }
            }
        }
        listOf(QeftoLooks.Cobalt to "page", QeftoLooks.Orchid to "card", QeftoLooks.Jade to "card", QeftoLooks.Espresso to "card").forEach { (look, where) ->
            compose.runOnIdle { edgeLook = look }
            compose.mainClock.advanceTimeBy(1_000)
            val b = shot()
            save(b, "rc5list1-edge-${look.key}")
            // The calmer night (N-361): no light cards and no edge flag; the main button is the off-white primary fill,
            // the switch the toned bold colour.
            val palette = look.palette
            assertNull("${look.key}: no light cards", palette.cards)
            assertNull("${look.key}: no edge needed", palette.accentEdge)
            val accent = palette.primaryFill.toArgb()
            val main = compose.onNodeWithTag(where).fetchSemanticsNode().boundsInRoot
            // Inside the button's top edge, over its middle: the bold colour itself (the 1.5 dp edge was there; the
            // top light is a 1 dp hairline fading down, so 1.4 dp in is under it). N-344: a full-width button is drawn
            // 44 dp tall in the middle of its 48 dp, so its top is 2 dp down.
            val top = b.getPixel(main.center.x.toInt(), main.top.toInt() + dp(2f + 1.4f))
            assertTrue("${look.key}: no edge on the button's top (${distance(top, accent)})", distance(top, accent) < 40f)
            val end = b.getPixel(main.left.toInt() + dp(2f), main.center.y.toInt())
            assertTrue("${look.key}: no edge on the button's end (${distance(end, accent)})", distance(end, accent) < 12f)
            val toggle = compose.onNodeWithTag("${where}Toggle").fetchSemanticsNode().boundsInRoot
            // The switch's track, on: 1 dp inside its bottom edge, left of the knob.
            val track = b.getPixel(toggle.left.toInt() + dp(14f), toggle.bottom.toInt() - dp(1f))
            val on = palette.accent.toArgb()
            assertTrue("${look.key}: no edge on the switch (${distance(track, on)})", distance(track, on) < 12f)
        }
    }

    // ---- Items 5 and 6: no press tint on the tab bar or the segmented control ------------------------------------------

    private val tabs = listOf(GlassTab("files", "Files", R.drawable.ic_folder), GlassTab("clean", "Clean", R.drawable.ic_clean),
        GlassTab("search", "Search", R.drawable.ic_search), GlassTab("settings", "Settings", R.drawable.ic_settings))

    @Test fun aHeldTabShowsNoTintAndTheLitPillNoEdge() {
        val anchors = TipAnchors()
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Jade) {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        GlassTabBar(tabs, "clean", {}, Modifier.align(Alignment.BottomCenter).padding(24.dp).fillMaxWidth().testTag("bar"))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val idle = shot()
        val bar = compose.onNodeWithTag("bar").fetchSemanticsNode().boundsInRoot
        // The grid tab (picture 5's arrow): held on the last tab, Settings, well away from the lit Clean.
        val at = Offset(bar.right - dp(40f), bar.center.y)
        compose.onNodeWithTag("bar").performTouchInput { down(at - bar.topLeft) }
        compose.mainClock.advanceTimeBy(400)
        val held = shot()
        save(held, "rc5list1-tab-held")
        // Over the held tab, beside its icon (the icon itself is the same in both): no grey patch.
        listOf(at + Offset(dp(14f).toFloat(), 0f), at + Offset(0f, dp(18f).toFloat()), at - Offset(dp(14f).toFloat(), 0f)).forEach { p ->
            assertEquals("no tint at $p", idle.getPixel(p.x.toInt(), p.y.toInt()), held.getPixel(p.x.toInt(), p.y.toInt()))
        }
        compose.onNodeWithTag("bar").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        // The lit pill on Jade's light bar: the bold colour right to its edge (it had a dark 1.5 dp edge, picture 5). The
        // tab measured for tips is exactly the pill (TipAnchors).
        val b = idle
        val lit = assertNotNullRect(anchors.of("tab:clean"))
        val accent = QeftoLooks.Jade.palette.accent.toArgb()
        val inside = b.getPixel(lit.left.toInt() + dp(1.2f), lit.center.y.toInt())
        assertTrue("the lit pill's end is the bold colour (${distance(inside, accent)})", distance(inside, accent) < 12f)
        val top = b.getPixel(lit.center.x.toInt() - dp(20f), lit.top.toInt() + dp(1f))
        assertTrue("the lit pill's top is the bold colour (${distance(top, accent)})", distance(top, accent) < 12f)
    }

    private fun assertNotNullRect(r: androidx.compose.ui.geometry.Rect?): androidx.compose.ui.geometry.Rect { assertNotNull(r); return r!! }

    private var chosen by mutableStateOf(0)

    private fun segmented(look: QeftoLook) {
        compose.setContent {
            QeftoTheme(look = look) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background).padding(24.dp)) {
                    GlassSegmented(listOf(0 to "Shorts", 1 to "Audio"), chosen, { chosen = it }, Modifier.width(300.dp).testTag("seg"))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
    }

    @Test fun aHeldSegmentShowsNoTintAndASwipeLeavesNone() {
        segmented(QeftoLooks.Dark)
        val seg = compose.onNodeWithTag("seg").fetchSemanticsNode().boundsInRoot
        // Pictures 7-8: held on the option that isn't chosen, its grey patch touched the highlight. Now: nothing.
        val idle = shot()
        val audio = Offset(seg.left + seg.width * 0.75f, seg.center.y)
        compose.onNodeWithTag("seg").performTouchInput { down(audio - seg.topLeft) }
        compose.mainClock.advanceTimeBy(400)
        val held = shot()
        save(held, "rc5list1-segment-held")
        // Over the held option, above its word and by its sides, and right beside the highlight.
        listOf(audio + Offset(0f, -dp(13f).toFloat()), audio + Offset(dp(50f).toFloat(), 0f), Offset(seg.center.x + dp(8f), seg.center.y)).forEach { p ->
            assertEquals("no tint at $p", idle.getPixel(p.x.toInt(), p.y.toInt()), held.getPixel(p.x.toInt(), p.y.toInt()))
        }
        compose.onNodeWithTag("seg").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("the tap still chose it", 1, chosen)
        // The control as Audio left it, for comparing.
        val restedOnAudio = shot()
        // Back to Shorts, then a swipe from Shorts across to Audio: once it settles, nothing is left on Shorts (or
        // anywhere): the same picture as Audio chosen by a tap.
        compose.runOnIdle { chosen = 0 }
        compose.mainClock.advanceTimeBy(1_000)
        val shorts = Offset(seg.width * 0.25f, seg.height / 2f)
        compose.onNodeWithTag("seg").performTouchInput {
            down(shorts)
            repeat(10) { i -> moveTo(shorts + Offset(seg.width * 0.05f * (i + 1), 0f)); advanceEventTime(16) }
            up()
        }
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals("the swipe chose Audio", 1, chosen)
        val swiped = shot()
        save(swiped, "rc5list1-segment-swiped")
        val left = Offset(seg.left + seg.width * 0.25f, seg.center.y)
        listOf(left + Offset(0f, -dp(13f).toFloat()), left + Offset(dp(50f).toFloat(), 0f), left - Offset(dp(50f).toFloat(), 0f)).forEach { p ->
            assertEquals("nothing left on Shorts at $p", restedOnAudio.getPixel(p.x.toInt(), p.y.toInt()), swiped.getPixel(p.x.toInt(), p.y.toInt()))
        }
    }

    // ---- Item 3: the spotlight is the element itself -------------------------------------------------------------------

    private val page = Color(0xFF808080)
    private val spot = Color(0xFF2E7D5B)
    private var sceneLook by mutableStateOf(QeftoLooks.Light)
    private var sceneWalk by mutableStateOf<TipWalk?>(null)

    /** A grey page, a card at (40, 200) dp, 240 × 100 with 28 dp corners, and a tab-sized pill at (152, 668), 96 × 64. */
    private fun spotlightScene() {
        val anchors = TipAnchors()
        compose.setContent {
            key(sceneLook.key) {
                QeftoTheme(look = sceneLook) {
                    CompositionLocalProvider(LocalTipAnchors provides anchors) {
                        Box(Modifier.fillMaxSize().background(page)) {
                            Box(Modifier.offset(40.dp, 200.dp).size(240.dp, 100.dp).tipAnchor("card", RoundedCornerShape(28.dp)).background(spot))
                            Box(Modifier.offset(152.dp, 668.dp).size(96.dp, 64.dp).tipAnchor("${TAB_SPOT}clean", RoundedCornerShape(50)).background(spot))
                            TipLayer(anchors, null, sceneWalk, onBubbleDone = {}, onWalk = { sceneWalk = it })
                        }
                    }
                }
            }
        }
    }

    private fun show(look: QeftoLook, walk: TipWalk) {
        compose.runOnIdle { sceneLook = look; sceneWalk = walk }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun dimmed(c: Color) = Color(c.red * (1 - SPOTLIGHT_DIM), c.green * (1 - SPOTLIGHT_DIM), c.blue * (1 - SPOTLIGHT_DIM)).toArgb()

    @Test fun theHoleIsTheCardItselfWithNothingRoundIt() {
        spotlightScene()
        listOf(QeftoLooks.Light, QeftoLooks.Dark, QeftoLooks.Cobalt, QeftoLooks.Linen).forEach { look ->
            show(look, TipWalk("walk:test", listOf(TipStep("card", "Storage at a glance", "How much is used and free."))))
            val b = shot()
            save(b, "rc5list1-spot-${look.key}")
            val dim = dimmed(page)
            assertTrue("${look.key}: dimmed away from it", distance(b.getPixel(dp(20f), dp(120f)), dim) < 8f)
            // The card, right to its edge, is clear.
            listOf(41f to 250f, 279f to 250f, 160f to 201f, 160f to 299f).forEach { (x, y) ->
                assertEquals("${look.key}: clear at $x, $y", spot.toArgb(), b.getPixel(dp(x), dp(y)))
            }
            // Just outside it, 2, 6 and 12 dp out: the plain dim (no white line, no glow).
            listOf(38f, 34f, 28f).forEach { x ->
                assertTrue("${look.key}: no ring $x dp (${distance(b.getPixel(dp(x), dp(250f)), dim)})", distance(b.getPixel(dp(x), dp(250f)), dim) < 6f)
            }
            assertTrue("${look.key}: no ring above", distance(b.getPixel(dp(160f), dp(196f)), dim) < 6f)
            // Its corners are the card's 28 dp: 4 dp in from the box's corner is outside them, so dimmed.
            assertTrue("${look.key}: the card's corner", distance(b.getPixel(dp(44f), dp(204f)), dimmed(spot)) < 8f)
        }
    }

    @Test fun aTabsHoleIsThePillItLightsIn() {
        spotlightScene()
        show(QeftoLooks.Dark, TipWalk("walk:test", listOf(TipStep("${TAB_SPOT}clean", "Clean", "Finds exact duplicates."))))
        val b = shot()
        save(b, "rc5list1-spot-tab")
        // The whole pill is clear, its round ends too (rc5's 56 dp circle left its ends dimmed) …
        listOf(200f to 700f, 154f to 700f, 246f to 700f, 200f to 669f, 200f to 731f).forEach { (x, y) ->
            assertEquals("clear at $x, $y", spot.toArgb(), b.getPixel(dp(x), dp(y)))
        }
        // … its corners are rounded off (half its 64 dp height) …
        assertTrue(distance(b.getPixel(dp(156f), dp(672f)), dimmed(spot)) < 8f)
        // … and round it, only the dim.
        assertTrue(distance(b.getPixel(dp(148f), dp(700f)), dimmed(page)) < 6f)
        assertTrue(distance(b.getPixel(dp(200f), dp(663f)), dimmed(page)) < 6f)
    }

    /** Pictures for the owner: Files' walk over the real tab bar, in five themes, the storage card and a tab. */
    @Test fun spotlightPictures() {
        var look by mutableStateOf(QeftoLooks.Light)
        var walk by mutableStateOf<TipWalk?>(null)
        val anchors = TipAnchors()
        compose.setContent {
            key(look.key) {
                QeftoTheme(look = look) {
                    CompositionLocalProvider(LocalTipAnchors provides anchors) {
                        Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                            Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 140.dp).fillMaxWidth().size(0.dp, 132.dp)
                                .tipAnchor("files.storage", RoundedCornerShape(28.dp)).background(QeftoColors.Surface, RoundedCornerShape(28.dp)))
                            GlassTabBar(tabs, "files", {}, Modifier.align(Alignment.BottomCenter).padding(24.dp).fillMaxWidth())
                            TipLayer(anchors, null, walk, onBubbleDone = {}, onWalk = { walk = it })
                        }
                    }
                }
            }
        }
        listOf(QeftoLooks.Light, QeftoLooks.Dark, QeftoLooks.Cobalt, QeftoLooks.Jade, QeftoLooks.Linen).forEach { l ->
            compose.runOnIdle { look = l; walk = null }
            compose.mainClock.advanceTimeBy(1_000)
            val plain = shot()
            compose.runOnIdle { walk = TipWalk("walk:test", listOf(TipStep("files.storage", "Storage at a glance", "How much of this phone is used and free."))) }
            compose.mainClock.advanceTimeBy(1_000)
            save(shot(), "rc5list1-walk-${l.key}-card")
            compose.runOnIdle { walk = TipWalk("walk:test2", listOf(TipStep("${TAB_SPOT}clean", "Clean", "Finds exact duplicates and big files."))) }
            compose.mainClock.advanceTimeBy(1_000)
            val b = shot()
            save(b, "rc5list1-walk-${l.key}-tab")
            // The quiet Clean tab's hole is its slot's pill: inside it the bar shows as it is (low in it, away from the
            // bubble's soft shadow), outside it the dim.
            val r = anchors.of("${TAB_SPOT}clean")!!
            val inside = android.graphics.Point(r.center.x.toInt(), r.bottom.toInt() - dp(6f))
            assertTrue("${l.key}: the tab's pill is clear (${rgb(plain.getPixel(inside.x, inside.y)).toList()} → ${rgb(b.getPixel(inside.x, inside.y)).toList()})",
                distance(plain.getPixel(inside.x, inside.y), b.getPixel(inside.x, inside.y)) < 4f)
            val above = android.graphics.Point(r.center.x.toInt(), r.top.toInt() - dp(3f))
            assertTrue("${l.key}: dimmed just above it", distance(b.getPixel(above.x, above.y), plain.getPixel(above.x, above.y)) > 20f)
        }
    }
}
