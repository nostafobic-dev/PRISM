package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.mark
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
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
import kotlin.math.cbrt
import kotlin.math.sqrt

/**
 * The calmer night plan, part 2 (the owner after 2.1.0-rc14: the night sets' light cards and bright colours "hurt the eyes
 * in a dark environment"; "Unslop with the darker Cobalt page (unslop strict)"; N-359, N-361). The five night sets lose
 * their light cards: cards and the tab bar are one step above the page in its own hue, buttons, fields and chips one more,
 * solid, with a hairline and no shadow; the bold colour is toned and kept to the selection; the main button is off-white.
 * Dark keeps its colours, its cards and buttons solid. Colours from docs/redesign/tools/night_sets.py.
 * Pictures: calmnight-<theme>-{files,hub}.png, calmnight-kit-<theme>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class CalmNightTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val sets = listOf("orchid", "cobalt", "espresso", "radar", "jade")
    private val night = listOf("dark") + sets

    @After fun reset() {
        GrabStore.get(compose.activity).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
    }

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
        return maxOf(x, y) / minOf(x, y)
    }

    /** CIE L* (= HCT tone) of [c]. */
    private fun tone(c: Color): Float {
        val y = c.luminance()
        return if (y > 216f / 24389f) 116f * cbrt(y) - 16f else y * 24389f / 27f
    }

    /** CIELAB chroma of [c] (D65). */
    private fun chroma(c: Color): Float {
        fun lin(v: Float) = if (v <= 0.04045f) v / 12.92f else Math.pow((v + 0.055) / 1.055, 2.4).toFloat()
        val r = lin(c.red); val g = lin(c.green); val b = lin(c.blue)
        val x = (0.4124f * r + 0.3576f * g + 0.1805f * b) / 0.95047f
        val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
        val z = (0.0193f * r + 0.1192f * g + 0.9505f * b) / 1.08883f
        fun f(t: Float) = if (t > 0.008856f) cbrt(t) else 7.787f * t + 16f / 116f
        val a = 500f * (f(x) - f(y)); val bb = 200f * (f(y) - f(z))
        return sqrt(a * a + bb * bb)
    }

    // ---- The palettes ------------------------------------------------------------------------------------------------

    /** The table in NEXT_SESSION › 2.1.0 calmer night plan › Part 2, as night_sets.py solved it. */
    @Test fun theTablesColours() {
        val table = mapOf(
            "dark" to listOf(0xFF0B0B0D, 0xFF17171A, 0xFF242428, 0xFF2C2C31, 0xFFF4F4F7, 0xFF0E0E10),
            "orchid" to listOf(0xFF2D1238, 0xFF35203D, 0xFF3F2C45, 0xFF49384D, 0xFFB1D180, 0xFF27132F),
            "cobalt" to listOf(0xFF14151C, 0xFF1F1F25, 0xFF29292E, 0xFF343438, 0xFFFFB1C5, 0xFF1A1B22),
            "espresso" to listOf(0xFF3A1D12, 0xFF432920, 0xFF4D352C, 0xFF574139, 0xFF74D5E2, 0xFF2F140A),
            "radar" to listOf(0xFF111A2B, 0xFF1E2432, 0xFF2A2F3A, 0xFF363A44, 0xFF92D69F, 0xFF131C2D),
            // Jade's page is a mid tone: its cards step down (-3, -6, -9 in tone), so its own words and notes read on them.
            "jade" to listOf(0xFF0F5B4A, 0xFF215244, 0xFF22493E, 0xFF224138, 0xFFE0C563, 0xFF002019))
        table.forEach { (key, c) ->
            val p = QeftoLooks.of(key).palette
            assertEquals("$key: page, surface, well, top step, accent, words on it",
                c.map { Color(it) }, listOf(p.background, p.surface, p.well, p.heroRaised, p.accent, p.onAccent))
        }
        // Cobalt's page, words and moods.
        val cobalt = QeftoLooks.Cobalt
        assertEquals(listOf(Color(0xFFF0EDF1), Color(0xFFACAAB1)), listOf(cobalt.palette.ink, cobalt.palette.secondary))
        assertEquals("Ink navy, soft pink spark", cobalt.mood)
        assertEquals(listOf("Ink navy" to Color(0xFF14151C), "Mist" to Color(0xFFF0EDF1), "Soft pink" to Color(0xFFFFB1C5)), cobalt.swatches)
        assertEquals("Plum night and a soft lime", QeftoLooks.Orchid.mood)
        assertEquals("Espresso and a soft cyan", QeftoLooks.Espresso.mood)
        assertEquals("Midnight navy and soft green", QeftoLooks.Radar.mood)
        assertEquals("Deep jade and soft gold", QeftoLooks.Jade.mood)
        // The names stay.
        assertEquals(listOf("Orchid", "Cobalt", "Espresso", "Radar", "Jade"), sets.map { QeftoLooks.of(it).name })
    }

    @Test fun noLightCardsAndStepsAboveThePage() {
        night.forEach { key ->
            val p = QeftoLooks.of(key).palette
            assertNull("$key has no light cards", p.cards)
            assertNull("$key needs no edge", p.accentEdge)
            assertEquals("$key: a progress fill is the accent", p.accent, p.mark)
            // A step above the page, and the well a step above the card; Jade's (a mid-tone page) step down the same way.
            val way = if (key == "jade") -1f else 1f
            val page = tone(p.background); val card = tone(p.surface); val well = tone(p.well)
            assertTrue("$key: the card a step from the page (${card - page})", way * (card - page) in 2.5f..6f)
            assertTrue("$key: the well a step from the card (${well - card})", way * (well - card) in 2.5f..7f)
            assertTrue("$key: the top step past the well", way * (tone(p.heroRaised) - well) > 0f)
            if (key == "dark") return@forEach
            // The cards' step in the page's own hue: the hero (the Meniscus bar) is the card's step, the dividers the words
            // at 8 % over a card.
            assertEquals("$key: hero is the card's step", p.surface, p.hero)
            val line = p.ink.copy(alpha = 0.08f).compositeOver(p.surface)
            assertTrue("$key: the line is the words at 8 % over a card",
                listOf(line.red - p.line.red, line.green - p.line.green, line.blue - p.line.blue).all { abs(it) < 2f / 255f })
            assertTrue("$key: a divider shows on a card", tone(p.line) - card > 3f)
            // Notes stand apart from the words (Beta80Test's rule, the owner's "catch the eye").
            assertTrue("$key: an error isn't mistaken for words", listOf(p.fault.red - p.ink.red, p.fault.green - p.ink.green,
                p.fault.blue - p.ink.blue).sumOf { (it * it).toDouble() } > 0.09)
        }
    }

    @Test fun everyWordReadsOnPageCardAndWell() {
        night.forEach { key ->
            val p = QeftoLooks.of(key).palette
            for ((where, back) in listOf("page" to p.background, "card" to p.surface, "well" to p.well)) {
                listOf("words" to p.ink, "secondary" to p.secondary, "helper" to p.muted, "success" to p.success, "error" to p.fault,
                    "caution" to p.caution).forEach { (what, c) ->
                    assertTrue("$key: $what on its $where ${contrast(c, back)}", contrast(c, back) >= 4.5f)
                }
                if (where != "card") assertTrue("$key: control outline on its $where", contrast(p.faint, back) >= 3f)
                assertTrue("$key: a colour mark on its $where", contrast(p.mark, back) >= 3f)
            }
            assertTrue("$key: words on the accent", contrast(p.onAccent, p.accent) >= 4.5f)
            assertTrue("$key: words on the main button", contrast(p.onPrimaryFill, p.primaryFill) >= 7f)
        }
    }

    @Test fun theBoldColourTonedAndTheMainButtonOffWhite() {
        sets.forEach { key ->
            val p = QeftoLooks.of(key).palette
            // Toned: tone 80, chroma at most 40 in HCT (here CIELAB's, which runs a little higher).
            assertTrue("$key: accent tone ${tone(p.accent)}", tone(p.accent) in 79f..81f)
            assertTrue("$key: accent chroma ${chroma(p.accent)}", chroma(p.accent) <= 55f)
            assertEquals("$key: the colour-only marks are the toned accent", p.accent, p.blue)
            assertEquals("$key", p.accent, p.rose)
            assertEquals("$key: violet is the words", p.ink, p.violet)
        }
        night.forEach { key ->
            val p = QeftoLooks.of(key).palette
            assertEquals("$key: the main button is the words' off-white", p.ink, p.primaryFill)
            assertEquals("$key: with the accent's dark words", p.onAccent, p.onPrimaryFill)
        }
        // The day themes are as they were: the main button is their bold colour.
        QeftoLooks.light.forEach { look ->
            val p = look.palette
            assertEquals(look.name, p.accent to p.onAccent, p.primaryFill to p.onPrimaryFill)
        }
    }

    // ---- The kit -----------------------------------------------------------------------------------------------------

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(): Bitmap {
        compose.waitForIdle()
        val window = compose.activity.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        return picture
    }

    private fun near(pixel: Int, color: Color, by: Int = 3): Boolean {
        val c = color.toArgb()
        return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(c)) <= by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(c)) <= by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(c)) <= by
    }

    private fun hex(pixel: Int) = "#%06X".format(pixel and 0xFFFFFF)

    /**
     * A section card, a secondary and a main button, on the page: the card exactly its step (solid: no weave, sheen or
     * page mixed in), nothing darker under it (no shadow), the secondary button the well, the main button off-white.
     */
    @Test fun cardsAndButtonsAreSolidStepsWithoutShadow() {
        var name by mutableStateOf("dark")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(24.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                        Box(Modifier.testTag("card")) {
                            SectionCard("Storage", detail = "Downloads / Qefto") { QeftoText("Free 21 GB") }
                        }
                        Box(Modifier.testTag("secondary")) { GlassButton("Sort again", {}, kind = ButtonKind.Secondary) }
                        Box(Modifier.testTag("primary")) { GlassButton("Start hub", {}, kind = ButtonKind.Primary) }
                    }
                }
            }
        }
        for (key in night) {
            compose.runOnIdle { name = key }
            repeat(3) { compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
            val b = shoot()
            save(b, "calmnight-kit-$key")
            val p = QeftoLooks.of(key).palette
            val card = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
            // Near the card's top (where a sheen used to fall) and bottom, clear of the round corners, and at its right end
            // half way down; no words there.
            val d = compose.activity.resources.displayMetrics.density
            val clear = card.right - card.width * 0.25f
            for ((x, y) in listOf(clear to card.top + 3 * d, card.right - 8 * d to card.center.y, clear to card.bottom - 3 * d)) {
                val at = b.getPixel(x.toInt(), y.toInt())
                assertTrue("$key: the card is ${hex(p.surface.toArgb())} at $x,$y, not ${hex(at)}", near(at, p.surface))
            }
            // Just below and beside it: the page, no shadow.
            for ((x, y) in listOf(card.center.x to card.bottom + 2 * d, card.center.x to card.bottom + 6 * d, card.right + 3 * d to card.center.y)) {
                val at = b.getPixel(x.toInt(), y.toInt())
                assertTrue("$key: no shadow round the card (${hex(at)} at $x,$y)", near(at, p.background))
            }
            // Its edge: the words at 8 % over the card, a hairline.
            val edge = b.getPixel((card.right - 0.5f * d).toInt(), card.center.y.toInt())
            assertTrue("$key: the card's hairline (${hex(edge)})", near(edge, p.ink.copy(alpha = 0.08f).compositeOver(p.surface), 6))
            val secondary = compose.onNodeWithTag("secondary").fetchSemanticsNode().boundsInRoot
            val s = b.getPixel((secondary.left + 8 * d).toInt(), secondary.center.y.toInt())
            assertTrue("$key: a secondary button is the well (${hex(s)})", near(s, p.well))
            val below = b.getPixel(secondary.center.x.toInt(), (secondary.bottom + 2 * d).toInt())
            assertTrue("$key: no shadow under the button (${hex(below)})", near(below, p.background))
            val primary = compose.onNodeWithTag("primary").fetchSemanticsNode().boundsInRoot
            val m = b.getPixel((primary.left + 8 * d).toInt(), primary.center.y.toInt())
            assertTrue("$key: the main button is off-white (${hex(m)})", near(m, p.primaryFill))
        }
    }

    // ---- Pictures ----------------------------------------------------------------------------------------------------

    private fun shootThemes(destination: Destination, tag: String) {
        val store = GrabStore.get(compose.activity)
        var key by mutableStateOf("dark")
        compose.mainClock.autoAdvance = false
        compose.setContent { key(key) { QeftoApp(store, Incoming(), {}, destination) } }
        night.forEach { name ->
            compose.runOnIdle {
                store.setPreferences { it.copy(theme = "dark", dayLook = "light", nightLook = name) }
                key = name
            }
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            val b = shoot()
            save(b, "calmnight-$name-$tag")
            // The page is the theme's: its top left corner, under the status bar, is the page colour (or its texture).
            val p = QeftoLooks.of(name).palette
            val corner = b.getPixel(4, b.height / 3)
            assertTrue("$name $tag: the page (${hex(corner)})", near(corner, p.background, 24))
        }
    }

    @Test fun filesBrowseInEveryNightTheme() = shootThemes(Destination.Files, "files")
    @Test fun hubInEveryNightTheme() = shootThemes(Destination.Hub, "hub")
}
