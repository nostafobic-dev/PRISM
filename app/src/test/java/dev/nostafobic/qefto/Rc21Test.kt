package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.FrostedField
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.LocalFrostedField
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * rc21 (owner: "the blur effect isn't properly implemented in the new themes … can you remove the texture move when
 * scrolling?"): the field's texture holds still while pages scroll, and see-through cards show the texture behind them
 * frosted (FrostedField), not sharp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc21Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(name: String? = null): Bitmap {
        compose.waitForIdle()
        val window = context.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        if (name != null) save(picture, name)
        return picture
    }

    /** How much fine detail (the texture) an area holds: each pixel's distance from its neighbours' average. */
    private fun detail(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        fun lum(x: Int, y: Int) = b.getPixel(x, y).let { ((it shr 16) and 255) * 0.299 + ((it shr 8) and 255) * 0.587 + (it and 255) * 0.114 }
        for (y in top + 3 until bottom - 3 step 2) for (x in left + 3 until right - 3 step 2) {
            val around = (lum(x - 3, y) + lum(x + 3, y) + lum(x, y - 3) + lum(x, y + 3)) / 4
            sum += abs(lum(x, y) - around); n++
        }
        return sum / n
    }

    @Test fun theTextureHoldsStillWhileAPageScrolls() {
        // Light: a still field under its texture, so any change between the two pictures is the texture moving. (Dark's
        // until 2.1.0 part 2, which took the night themes' texture away, N3.)
        Textures.load(context.applicationContext, "light")
        val scroll = mutableStateOf<androidx.compose.foundation.ScrollState?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                QeftoScaffold(Side.Cloud, Destination.Cloud, Side.Cloud.tabs.map { GlassTab(it.route, it.label, it.icon) }, {}, ToastState(), TitleCollapse(),
                    topStart = { QeftoText("Cloud", style = Qefto.type.headline) }, topEnd = {}, mini = null,
                ) { _ ->
                    val state = rememberScrollState().also { scroll.value = it }
                    Column(Modifier.fillMaxSize().testTag("page").verticalScroll(state)) { Spacer(Modifier.fillMaxWidth().height(4000.dp)) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val before = shoot()
        compose.onNodeWithTag("page").performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(2_000)
        val after = shoot("rc21-still-light")
        assertTrue("the page scrolled (${scroll.value?.value})", (scroll.value?.value ?: 0) > 200)
        // The middle of the screen: only the field there (the page is empty), away from the bars.
        var changed = 0
        val h = before.height
        for (y in h * 2 / 5 until h * 3 / 5 step 3) for (x in 0 until before.width step 3) if (before.getPixel(x, y) != after.getPixel(x, y)) changed++
        assertEquals("the texture behind didn't move", 0, changed)
    }

    private var look by mutableStateOf("matcha")
    private var frosted by mutableStateOf(true)
    private var turned by mutableStateOf(false)
    private val field = FrostedField()

    /** A see-through card on the field, with or without the field knowing of it ([frosted]), turned or not. */
    private fun card() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                key(frosted) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop(if (frosted) field else null)) {
                        CompositionLocalProvider(LocalFrostedField provides if (frosted) field else null) {
                            Box(Modifier.padding(top = 300.dp, start = 24.dp, end = 24.dp).fillMaxWidth().height(260.dp)
                                .graphicsLayer { rotationY = if (turned) 30f else 0f }
                                .glass(RoundedCornerShape(28.dp)))
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
    }

    /** The card's inside and the page beside it, in pixels. */
    private fun cardArea(b: Bitmap): IntArray { val d = context.resources.displayMetrics.density
        return intArrayOf((60 * d).toInt(), (330 * d).toInt(), b.width - (60 * d).toInt(), (530 * d).toInt()) }

    @Test fun aSeeThroughCardShowsTheTextureBehindItFrosted() {
        val glassy = QeftoLooks.all.filter { it.surface == SurfaceKind.Glass }.map { it.key }
        assertEquals("the themes with see-through cards", listOf("linen", "matcha", "murano"), glassy)  // 2.1.0 rc3 list part 7: the night sets are solid
        // 2.1.0 part 2 (N3): the night ones have no texture, so nothing behind their cards to frost.
        glassy.filter { QeftoLooks.of(it).dark }.forEach { assertNull("$it has no texture at night", Textures.of(it)) }
        card()
        for (key in glassy.filter { !QeftoLooks.of(it).dark }) {
            Textures.load(context.applicationContext, key)
            assertNotNull("$key has a frosted texture", Textures.cached(key)?.soft)
            // Each change reaches the recomposer before the clock moves (2.1.0 part 2: without it each picture showed the
            // state before, which the stronger night textures happened to pass).
            compose.runOnIdle { look = key; frosted = false }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_500)
            val sharp = shoot("rc21-frost-$key-before")
            compose.runOnIdle { frosted = true }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_500)
            val soft = shoot("rc21-frost-$key")
            assertEquals("$key: the field knows of the card", 1, field.count)
            val (l, t, r, b) = cardArea(soft).toList()
            val before = detail(sharp, l, t, r, b); val after = detail(soft, l, t, r, b)
            // Frosted: well under the sharp texture's detail, or down to what's left of any texture (a light card over a
            // faint relief, Murano's, had little to take away).
            assertTrue("$key: the texture behind the card is frosted ($before → $after)", after <= before && (after < before * 0.6 || after < 0.3))
            // Beside the card the field keeps its texture as it was.
            val d = context.resources.displayMetrics.density
            val top = (80 * d).toInt(); val bottom = (260 * d).toInt()
            assertEquals("$key: the page beside it is untouched", detail(sharp, 0, top, soft.width, bottom), detail(soft, 0, top, soft.width, bottom), 0.05)
        }
    }

    /**
     * Lets a change reach the field. 2.1.0 part 2: the night themes' moving silk asked for a frame every 50 ms, so every
     * change here landed at once; on a still page a change that only turns a layer (no recomposition) is drawn on one
     * pass and its card says where it is on the next, so two drawing passes run (as the side turn's own frames do).
     */
    private fun settle() { repeat(2) { compose.waitForIdle(); compose.mainClock.advanceTimeByFrame(); shoot() } }

    @Test fun cardsInAThemeWithSolidCardsOrTurnedAreLeftOut() {
        Textures.load(context.applicationContext, "zest")
        compose.runOnIdle { look = "zest" }
        card()
        settle()
        assertEquals("Zest's cards are solid: nothing to frost", 0, field.count)
        assertNull("and its texture has no frosted copy", Textures.cached("zest")?.soft)
        Textures.load(context.applicationContext, "matcha")
        compose.runOnIdle { look = "matcha" }
        settle()
        assertEquals("a card that turns see-through says where it is at once", 1, field.count)
        compose.runOnIdle { turned = true }
        settle()
        assertEquals("turned in the sides' 3D turn: left out until it's square again", 0, field.count)
        compose.runOnIdle { turned = false }
        settle()
        assertEquals(1, field.count)
    }

    @Test fun theFrostFollowsACardAsThePageScrolls() {
        Textures.load(context.applicationContext, "matcha")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("matcha"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop(field)) {
                    CompositionLocalProvider(LocalFrostedField provides field) {
                        Column(Modifier.fillMaxSize().testTag("page").verticalScroll(rememberScrollState())) {
                            Spacer(Modifier.height(500.dp))
                            Box(Modifier.padding(horizontal = 24.dp).fillMaxWidth().height(260.dp).testTag("card").glass(RoundedCornerShape(28.dp)))
                            Spacer(Modifier.height(3000.dp))
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val start = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("page").performTouchInput { swipeUp(startY = bottom * 0.8f, endY = bottom * 0.5f) }
        compose.mainClock.advanceTimeBy(2_000)
        val moved = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        assertTrue("the card moved up (${start.top} → ${moved.top})", moved.top < start.top - 100)
        val shot = shoot("rc21-frost-scrolled")
        val inside = detail(shot, moved.left.toInt() + 40, moved.top.toInt() + 40, moved.right.toInt() - 40, moved.bottom.toInt() - 40)
        // Where the card was and the page now shows: the sharp texture again.
        val d = context.resources.displayMetrics.density
        val below = detail(shot, 0, (moved.bottom + 30 * d).toInt(), shot.width, (moved.bottom + 230 * d).toInt())
        assertTrue("frosted under the card where it is now ($inside), sharp where it left ($below)", inside < 0.3 && below > inside * 1.5)
    }

    @Test fun theFrostedTileIsSeamlessAndSofterThanTheSharpOne() {
        val app = context.applicationContext
        for (key in listOf("matcha", "linen", "murano")) {
            val soft = Textures.softBitmap(app, key)!!
            val sharp = Textures.overlayBitmap(app, key)!!
            fun alpha(b: Bitmap, x: Int, y: Int) = (b.getPixel(x, y) ushr 24).toDouble()
            fun step(b: Bitmap, x0: Int, x1: Int) = (0 until b.height).sumOf { y -> abs(alpha(b, x0, y) - alpha(b, x1, y)) } / b.height
            fun rough(b: Bitmap) = (1 until b.width).sumOf { x -> step(b, x - 1, x) } / (b.width - 1)
            // Across the tile's seam (last column → first) no bigger a step than between any two columns.
            assertTrue("$key: seamless across (${step(soft, soft.width - 1, 0)} vs ${rough(soft)})", step(soft, soft.width - 1, 0) <= rough(soft) * 3 + 0.5)
            // Per drawn dp, the frosted tile (half size) changes far less from one spot to the next.
            assertTrue("$key: softer (${rough(soft) / 2} vs ${rough(sharp)})", rough(soft) / 2 < rough(sharp) * 0.5)
        }
    }
}
