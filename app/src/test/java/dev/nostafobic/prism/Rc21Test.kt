package dev.nostafobic.prism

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
import dev.nostafobic.prism.design.FrostedField
import dev.nostafobic.prism.design.GlassQuality
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.LocalFrostedField
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SurfaceKind
import dev.nostafobic.prism.design.Textures
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismBackdrop
import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.PrismScaffold
import dev.nostafobic.prism.ui.shell.Side
import dev.nostafobic.prism.ui.shell.TitleCollapse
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
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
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
        // Dark: a still field under its texture, so any change between the two pictures is the texture moving.
        Textures.load(context.applicationContext, "dark")
        val scroll = mutableStateOf<androidx.compose.foundation.ScrollState?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("dark"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                PrismScaffold(Side.Cloud, Destination.Cloud, Side.Cloud.tabs.map { GlassTab(it.route, it.label, it.icon) }, {}, ToastState(), TitleCollapse(),
                    topStart = { PrismText("Cloud", style = Prism.type.headline) }, topEnd = {}, mini = null,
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
        val after = shoot("rc21-still-dark")
        assertTrue("the page scrolled (${scroll.value?.value})", (scroll.value?.value ?: 0) > 200)
        // The middle of the screen: only the field there (the page is empty), away from the bars.
        var changed = 0
        val h = before.height
        for (y in h * 2 / 5 until h * 3 / 5 step 3) for (x in 0 until before.width step 3) if (before.getPixel(x, y) != after.getPixel(x, y)) changed++
        assertEquals("the texture behind didn't move", 0, changed)
    }

    private var look by mutableStateOf("aurora")
    private var frosted by mutableStateOf(true)
    private var turned by mutableStateOf(false)
    private val field = FrostedField()

    /** A see-through card on the field, with or without the field knowing of it ([frosted]), turned or not. */
    private fun card() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                key(frosted) {
                    Box(Modifier.fillMaxSize().prismBackdrop(if (frosted) field else null)) {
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
        val glassy = PrismLooks.all.filter { it.surface == SurfaceKind.Glass }.map { it.key }
        assertEquals("the themes with see-through cards", listOf("linen", "matcha", "murano", "obsidian", "velvet", "tide", "aurora"), glassy)
        card()
        for (key in glassy) {
            Textures.load(context.applicationContext, key)
            assertNotNull("$key has a frosted texture", Textures.cached(key)?.soft)
            compose.runOnIdle { look = key; frosted = false }
            compose.mainClock.advanceTimeBy(1_500)
            val sharp = shoot("rc21-frost-$key-before")
            compose.runOnIdle { frosted = true }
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

    @Test fun cardsInAThemeWithSolidCardsOrTurnedAreLeftOut() {
        Textures.load(context.applicationContext, "slate")
        compose.runOnIdle { look = "slate" }
        card()
        assertEquals("Slate's cards are solid: nothing to frost", 0, field.count)
        assertNull("and its texture has no frosted copy", Textures.cached("slate")?.soft)
        Textures.load(context.applicationContext, "aurora")
        compose.runOnIdle { look = "aurora" }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertEquals("a card that turns see-through says where it is at once", 1, field.count)
        compose.runOnIdle { turned = true }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals("turned in the sides' 3D turn: left out until it's square again", 0, field.count)
        compose.runOnIdle { turned = false }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals(1, field.count)
    }

    @Test fun theFrostFollowsACardAsThePageScrolls() {
        Textures.load(context.applicationContext, "aurora")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("aurora"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().prismBackdrop(field)) {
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
        for (key in listOf("aurora", "tide", "murano")) {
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
