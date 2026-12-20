package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import dev.nostafobic.qefto.design.DarkPalette
import dev.nostafobic.qefto.design.LightPalette
import dev.nostafobic.qefto.design.Oklab
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoPalette
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.safeKey
import dev.nostafobic.qefto.design.card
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
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 2.1.0 design, part 1 (the owner's answers of 2026-12-19, N-326; N-327): the seven named night themes by the owner's
 * rule, "60% dark, 30 light dark, and 10% bold colour" (docs/redesign/tools/night_palettes.py), one toned set of status
 * colours at night, and the Safe card a plain card with the colour on its lock (N6). Pictures:
 * app/build/screenshots/design1-cloud-<theme>.png and design1-safe-<theme>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Design1Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    // 2.1.0 rc3 list part 7 (N-339): the night themes now (the owner's sets).
    private val night = listOf("orchid", "cobalt", "espresso", "radar", "jade")

    /** OKLCH: lightness, chroma, hue in degrees. */
    private fun lch(c: Color): Triple<Double, Double, Double> {
        val (l, a, b) = Oklab.of(c)
        return Triple(l, hypot(a, b), Math.toDegrees(atan2(b, a)).mod(360.0))
    }

    private fun hueGap(a: Double, b: Double) = abs((a - b + 540.0) % 360.0 - 180.0)

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
        return maxOf(x, y) / minOf(x, y)
    }

    // 2.1.0 rc3 list part 7 (N-339): the seven night themes this part built went; the owner's night sets have light cards
    // on their pages and are checked by their own rule in Rc3List7Test. Dark keeps this part's toned status colours.

    @Test fun nightHasOneTonedSetOfStatusColours() {
        // Six tones (docs/redesign/tools/night_palettes.py › TONES): Dark takes green, amber and red. 2.1.0 rc3 list part 7:
        // the night sets take the same hues on their pages, lightened where a page needs it (Rc3List7Test).
        val green = Color(0xFF65D68A); val lime = Color(0xFF97DB55); val amber = Color(0xFFFAAF58)
        val orange = Color(0xFFFE955C); val yellow = Color(0xFFE4D65F); val red = Color(0xFFF9736F)
        assertEquals(Triple(green, amber, red), DarkPalette.let { Triple(it.success, it.caution, it.fault) })
        // Toned, not neon (rc19's were up to OKLCH chroma 0.25).
        listOf(green, lime, amber, orange, yellow, red).forEach { c ->
            val (_, ch, _) = lch(c)
            assertTrue("toned: ${Integer.toHexString(c.toArgb())} C $ch", ch <= 0.19)
        }
        // Dark keeps its neutral look: only its status colours changed.
        assertEquals(Color(0xFF0B0B0D), DarkPalette.background)
        assertEquals(Color(0xFFF4F4F7), DarkPalette.accent)
    }

    // ---- Pictures -------------------------------------------------------------------------------------------------

    private fun shot(name: String): Bitmap {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun near(pixel: Int, color: Int, by: Int) =
        abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(color)) <= by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(color)) <= by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(color)) <= by

    /** The Cloud home on the page as the app draws it, in Light, Dark and every night theme (before/after pictures). */
    @Test fun theCloudHomeInEveryNightTheme() {
        var name by mutableStateOf("light")
        compose.mainClock.autoAdvance = false // the themes' backdrop keeps moving
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                        CloudHomeContent("@you", 497, 12, "21.8 GB", mapOf("photos" to (339 to 327_000_000L), "videos" to (58 to 10_000_000_000L),
                            "audio" to (24 to 482_000_000L), "documents" to (76 to 11_000_000_000L)), emptyList(), {}, {}, {}, {})
                    }
                }
            }
        }
        for (key in listOf("light", "dark") + night) {
            compose.runOnIdle { name = key }
            compose.waitForIdle()
            shot("design1-cloud-$key")
        }
    }

    /** N6: no gradient and no wash; the card is the theme's own, the colour is on the lock. */
    @Test fun theSafeCardIsPlain() {
        var name by mutableStateOf("light")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) {
                        Box(Modifier.testTag("safe")) { SafeCard {} }
                    }
                }
            }
        }
        for (key in listOf("light", "dark", "zest", "orchid", "espresso", "radar")) {
            compose.runOnIdle { name = key }
            compose.waitForIdle()
            val bitmap = shot("design1-safe-$key")
            val box = compose.onNodeWithTag("safe").fetchSemanticsNode().boundsInRoot
            // 2.1.0 rc3 list part 7: a night set's card is light: what's on it takes its cards' colours.
            val p = QeftoLooks.of(key).palette.card
            // Below the card's top sheen, the fill is one colour from left to right (the gradient ran left to right).
            val y = (box.top + box.height * 0.82f).toInt()
            val left = bitmap.getPixel((box.left + box.width * 0.30f).toInt(), y)
            val right = bitmap.getPixel((box.left + box.width * 0.90f).toInt(), y)
            assertTrue("$key: one fill (${Integer.toHexString(left)} vs ${Integer.toHexString(right)})", near(left, right, 4))
            // The lock wears the theme's key colour.
            var lock = 0
            for (yy in box.top.toInt() until box.bottom.toInt() step 2) for (xx in box.left.toInt() until (box.left + box.width * 0.3f).toInt() step 2)
                if (near(bitmap.getPixel(xx, yy), safeKey(p).toArgb(), 18)) lock++
            assertTrue("$key: the lock in ${Integer.toHexString(safeKey(p).toArgb())} ($lock)", lock > 20)
        }
        assertEquals(LightPalette.violet, safeKey(LightPalette))
    }
}
