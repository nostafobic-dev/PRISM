package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.Density
import dev.nostafobic.qefto.design.Qefto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.FrostedField
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalFrostedField
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoMotion
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.qeftoClickable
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
 * rc26 (owner: "when I click a button and swipe, a rectangular box shadow appears inside the button/option … the
 * default dark mode doesn't have this bug"): a card that lifts under the finger (the Photos and Videos tiles, albums,
 * the Safe) cast Android's elevation shadow, which takes the card as solid; through a see-through card a dark box
 * showed inside it while the finger rested on it. The shadow is now drawn only outside the card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc26UiTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun shoot(name: String? = null): Bitmap {
        compose.waitForIdle()
        val window = context.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        if (name != null) {
            val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return picture
    }

    private fun lum(c: Int) = ((c shr 16) and 255) * 0.299 + ((c shr 8) and 255) * 0.587 + (c and 255) * 0.114

    /** The average brightness of an area, in dp from the window's corner. */
    private fun brightness(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        val d = context.resources.displayMetrics.density
        var sum = 0.0; var n = 0
        for (y in (top * d).toInt() until (bottom * d).toInt() step 2) for (x in (left * d).toInt() until (right * d).toInt() step 2) {
            sum += lum(b.getPixel(x, y)); n++
        }
        return sum / n
    }

    @Test fun aLiftingCardsShadowStaysOutsideASeeThroughCard() {
        val look = mutableStateOf("aurora")
        val lift = mutableStateOf(true)
        val source = MutableInteractionSource()
        val shape = RoundedCornerShape(QeftoRadius.tile)
        // Battery saver, so nothing but the press changes (it held the aurora's moving light still until 2.1.0 part 2).
        shadowOf(context.getSystemService(android.os.PowerManager::class.java)).setIsPowerSaveMode(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(look.value) {
                val field = remember { FrostedField() }
                QeftoTheme(look = QeftoLooks.of(look.value), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop(field)) {
                        CompositionLocalProvider(LocalFrostedField provides field) {
                            // The same sink either way, so the only difference held is the lift's shadow.
                            Box(Modifier.padding(top = 300.dp, start = 24.dp, end = 24.dp).fillMaxWidth().height(240.dp)
                                .qeftoClickable(shape = shape, lift = lift.value, depth = QeftoMotion.PressDepthLarge, interactions = source) {}
                                .glass(shape))
                        }
                    }
                }
            }
        }
        /** The card held down, with or without its lift. */
        fun held(theme: String, lifted: Boolean): Bitmap {
            compose.runOnIdle { lift.value = lifted }
            compose.mainClock.advanceTimeBy(500)
            val press = PressInteraction.Press(Offset(100f, 100f))
            compose.runOnIdle { source.tryEmit(press) }
            compose.mainClock.advanceTimeBy(800)
            val picture = shoot(if (lifted) "rc26-lift-$theme-held" else "rc26-lift-$theme-flat")
            compose.runOnIdle { source.tryEmit(PressInteraction.Release(press)) }
            compose.mainClock.advanceTimeBy(1_000)
            return picture
        }
        for (theme in listOf("aurora", "linen", "matcha")) {
            Textures.load(context.applicationContext, theme)
            // The lift is set before the card is made, as in the app (it never changes on a card).
            compose.runOnIdle { lift.value = true; look.value = theme }
            compose.mainClock.advanceTimeBy(1_500)
            val lifted = held(theme, lifted = true)
            val letGo = shoot()
            val flat = held(theme, lifted = false)
            val resting = shoot("rc26-lift-$theme-rest")
            fun area(b: Bitmap, top: Int, bottom: Int, left: Int = 60, right: Int = 351) = brightness(b, left, top, right, bottom)
            // Inside: the card's middle, well within it even once it has sunk. The lift mustn't darken it.
            val inside = area(flat, 360, 480, 80, 331) - area(lifted, 360, 480, 80, 331)
            assertTrue("$theme: nothing darker shows inside the held card (${"%.2f".format(inside)})", abs(inside) < 1.0)
            // Outside, just below it: the shadow is there. A shadow is black over the page: on a night theme's near-black
            // page (2.1.0 part 2: no glows lighten it any more) it can only take a few levels off, so there it must take
            // at least 4 % of the page's brightness; by day 1.5 levels, as before.
            val below = area(flat, 542, 556) - area(lifted, 542, 556)
            val need = if (QeftoLooks.of(theme).dark) 0.04 * area(flat, 542, 556) else 1.5
            assertTrue("$theme: the held card casts its shadow below it (${"%.2f".format(below)}, needs ${"%.2f".format(need)})", below > need)
            // Let go, it's gone.
            val back = area(letGo, 542, 556) - area(resting, 542, 556)
            assertTrue("$theme: let go, the shadow is gone (${"%.2f".format(back)})", abs(back) < 0.5)
            println("rc26 lift $theme: inside ${"%.2f".format(inside)}, below ${"%.2f".format(below)}, after ${"%.2f".format(back)}")
        }
    }

    /**
     * rc26 (owner: "compact the buttons in the cloud card"): Upload, Folder and Sync are 48 dp pills with the icon beside
     * the word; on a narrow phone with large text the words still fit whole.
     */
    @Test fun theCloudCardsButtonsAreCompactPillsAndTheirWordsFit() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Column(Modifier.fillMaxSize().background(Qefto.palette.background).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // A 328 dp phone with ColorOS's larger text, and larger still; then this phone as it comes.
                    for (scale in listOf(1.3f, 1.6f)) Box(Modifier.width(296.dp)) {
                        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = scale)) {
                            HeroCard(128, 6, "2.4 GB", {}, {})
                        }
                    }
                    HeroCard(128, 6, "2.4 GB", {}, {})
                }
            }
        }
        compose.waitForIdle()
        shoot("rc26-cloud-card-buttons")
        // 2.0.1 (owner): Folder went; Upload and Sync stay.
        assertEquals("no Folder button", 0, compose.onAllNodes(hasClickAction() and hasText("Folder")).fetchSemanticsNodes().size)
        for (word in listOf("Upload", "Sync")) {
            val buttons = compose.onAllNodes(hasClickAction() and hasText(word)).fetchSemanticsNodes()
            assertEquals("three cards with $word", 3, buttons.size)
            for (b in buttons) assertEquals("$word is 48 dp tall", 48f, b.size.height / context.resources.displayMetrics.density, 0.6f)
            for (n in compose.onAllNodesWithText(word, useUnmergedTree = true).fetchSemanticsNodes()) {
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                val l = layouts.single()
                assertFalse("$word is whole, not cut short", l.isLineEllipsized(0) || l.multiParagraph.intrinsics.maxIntrinsicWidth > l.size.width + 1)
            }
        }
    }
}
