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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.CARD_FILL_DARK
import dev.nostafobic.qefto.design.CARD_FILL_FLAT
import dev.nostafobic.qefto.design.CARD_FILL_LIGHT
import dev.nostafobic.qefto.design.DarkPalette
import dev.nostafobic.qefto.design.FrostedField
import dev.nostafobic.qefto.design.LightPalette
import dev.nostafobic.qefto.design.LocalFrostedField
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.safeKey
import dev.nostafobic.qefto.photos.PhotoAlbums
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * rc27 (owner, with a picture of Cloud › Files in Dark: "compact every buttons that looks like a box shape … place the
 * texts beside the icon"; the cards look cheap over the texture, "we need to do something for them so that they
 * seamlessly adopt the bg"): the kinds are compact tiles, the albums' pictures fill their cards, Hub's wide tile and the
 * Safe card are lower; cards are raised out of the textured page (its weave shows through them, an edge lit from above,
 * a soft shadow) instead of opaque slabs with a grey hairline; Dark's Safe is violet, not grey; Albums sits as close to
 * its cards as Kinds. Pictures: app/build/screenshots/rc27-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h1600dp-xxhdpi")
class Rc27Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val density get() = context.resources.displayMetrics.density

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

    /** A stand-in photo: a warm sky over a dark hill. */
    private fun photo(): Bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        c.drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 0f, 300f, 0xFFF2A65A.toInt(), 0xFF6A3D7A.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        c.drawCircle(280f, 120f, 40f, android.graphics.Paint().apply { color = 0xFFFFE3B0.toInt() })
        c.drawOval(-100f, 200f, 500f, 420f, android.graphics.Paint().apply { color = 0xFF1E1A24.toInt() })
    }

    private fun contrast(a: Color, b: Color): Double {
        val x = a.luminance().toDouble(); val y = b.luminance().toDouble()
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    private fun over(top: Color, alpha: Float, under: Color) = Color(
        top.red * alpha + under.red * (1 - alpha), top.green * alpha + under.green * (1 - alpha), top.blue * alpha + under.blue * (1 - alpha))

    /** The page's darkest and lightest colours under the texture, from the real overlay tile (as Rc18Test). */
    private fun extremes(key: String, page: Color): Pair<Color, Color> {
        val overlay = Textures.overlayBitmap(RuntimeEnvironment.getApplication(), key)!!
        val pixels = IntArray(overlay.width * overlay.height).also { overlay.getPixels(it, 0, overlay.width, 0, 0, overlay.width, overlay.height) }
        var shade = 0; var light = 0
        pixels.forEach { p ->
            val a = p ushr 24
            if ((p and 0xFFFFFF) == 0) shade = max(shade, a) else light = max(light, a)
        }
        return over(Color.Black, shade / 255f, page) to over(Color.White, light / 255f, page)
    }

    /**
     * The raised cards let the page show through: their words still read where the texture is darkest and lightest, as
     * well as on the card's solid colour (body text 4.5:1; muted words at least as the project asks of them: 4.5:1 where
     * the solid card gave that, else 3:1).
     */
    @Test fun wordsReadOnRaisedCardsOverEveryTexture() {
        var checked = 0
        Textures.all.keys.forEach { key ->
            val look = QeftoLooks.of(key)
            val p = look.palette
            // The night sets' light cards were solid (N-339); since the calmer night (N-361) every night theme's cards are,
            // Dark's too: nothing shows through them (Rc5List2Test, CalmNightTest).
            if (p.dark) return@forEach
            val fill = when (look.surface) {
                SurfaceKind.Classic -> if (p.dark) CARD_FILL_DARK else CARD_FILL_LIGHT
                SurfaceKind.Flat -> CARD_FILL_FLAT
                SurfaceKind.Glass -> return@forEach // Rc18Test checks the glass themes' see-through cards.
            }
            val (darkest, lightest) = extremes(key, p.background)
            val mutedNeed = if (contrast(p.muted, p.surface) >= 4.5) 4.5 else 3.0
            listOf(darkest, lightest).forEach { page ->
                val card = over(p.surface, fill, page)
                assertTrue("$key ink on cards ${contrast(p.ink, card)}", contrast(p.ink, card) >= 4.5)
                assertTrue("$key secondary on cards ${contrast(p.secondary, card)}", contrast(p.secondary, card) >= 4.5)
                assertTrue("$key muted on cards ${contrast(p.muted, card)} (needs $mutedNeed)", contrast(p.muted, card) >= mutedNeed)
            }
            checked++
        }
        // 2.1.0 part 2 (N3): no texture at night, so only the day themes' cards lay over one; the rc5 list (Q3, N-345)
        // gave the night themes theirs again: Dark's cards too (the five sets' light cards are solid); the calmer night
        // (N-361): every night card is solid.
        assertEquals("Light and the two bold day themes (Crema and Gallery went in 2.1.0, N-338)", 3, checked)
    }

    /** How much the picture changes from one pixel to the next across [dp] (left, top, right, bottom): the weave. */
    private fun grain(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        fun lum(c: Int) = ((c shr 16) and 255) * 0.299 + ((c shr 8) and 255) * 0.587 + (c and 255) * 0.114
        for (y in (top * density).toInt() until (bottom * density).toInt() step 2)
            for (x in (left * density).toInt() until (right * density).toInt() - 1) { sum += abs(lum(b.getPixel(x + 1, y)) - lum(b.getPixel(x, y))); n++ }
        return sum / n
    }

    /**
     * A card shows the page's weave through it, quieter than the page, and a control that only borrows the card's colour
     * (`raised = false`: chips, fields, the floating bars) stays solid as before. In Dark (the owner's theme) until 2.1.0
     * part 2 took the texture off at night (N3); Light's now, finer and fainter.
     */
    @Test fun aLightCardShowsTheWeaveAndAChipStaysSolid() {
        Textures.load(context.applicationContext, "light")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                    Column(Modifier.padding(top = 200.dp, start = 24.dp, end = 24.dp), verticalArrangement = Arrangement.spacedBy(40.dp)) {
                        Box(Modifier.fillMaxWidth().height(200.dp).glass(RoundedCornerShape(QeftoRadius.tile)))
                        Box(Modifier.fillMaxWidth().height(200.dp).glass(RoundedCornerShape(QeftoRadius.tile), raised = false))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val picture = shoot("rc27-light-card-and-chip")
        val page = grain(picture, 40, 20, 370, 180)
        val card = grain(picture, 60, 230, 350, 380)
        val chip = grain(picture, 60, 470, 350, 620)
        println("rc27 weave: page ${"%.2f".format(page)}, card ${"%.2f".format(card)}, solid ${"%.2f".format(chip)}")
        assertTrue("the page has its weave ($page)", page > 1.0)
        assertTrue("the weave shows through the card ($card)", card > 0.15 * page)
        assertTrue("…quieter than on the page ($card < $page)", card < 0.6 * page)
        assertTrue("a solid control shows none of it ($chip)", chip < 0.05 * page)
    }

    /**
     * Dark's accent is white: its Safe card was a grey gradient. Like Light's, it now takes the theme's violet. 2.1.0
     * part 1 (N-327): the card is plain, the colour is on its lock only (Design1Test).
     */
    @Test fun darksSafeCardIsVioletNotGrey() {
        assertEquals(DarkPalette.violet, safeKey(DarkPalette))
        assertEquals(LightPalette.violet, safeKey(LightPalette))
        // Greys have the same red, green and blue; Dark's violet has blue well above the rest.
        safeKey(DarkPalette).let { c -> assertTrue("a colour, not a grey ($c)", c.blue > 1.2f * maxOf(c.red, c.green)) }
        // A theme with a colour of its own keeps it.
        val cognac = QeftoLooks.of("espresso").palette
        assertEquals(cognac.accent, safeKey(cognac))
    }

    /**
     * The kinds are compact tiles, two to a row, 64 dp tall where their words fit on one line; a long title goes on to
     * a second line between its words with its row; on a 328 dp phone with ColorOS's larger text, one to a row; no
     * word is ever cut short.
     */
    @Test fun kindTilesAreCompactAndTheirWordsFit() {
        val items = listOf("Images" to "Newest first", "Videos" to "Newest first", "Documents" to "Newest first",
            "Installed apps" to "On this phone", "APK files" to "Not installed", "Folders" to "Phone storage")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Column(Modifier.fillMaxSize().background(Qefto.palette.background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    KindGrid(items.map { (t, d) -> KindItem(t, d, R.drawable.ic_image) {} })
                    Box(Modifier.width(296.dp)) {
                        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.3f)) {
                            KindGrid(items.map { (t, d) -> KindItem(t, d, R.drawable.ic_image) {} })
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        shoot("rc27-kind-grid")
        fun dp(px: Float) = px / density
        val tiles = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertEquals("six tiles in each grid", 12, tiles.size)
        val (wide, narrow) = tiles.partition { dp(it.boundsInRoot.width) < 250f }
        fun tile(of: List<androidx.compose.ui.semantics.SemanticsNode>, title: String) =
            of.single { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().any { it.text == title } }
        // This phone: two to a row, each half the width; one-line rows exactly a list row's height.
        assertEquals(6, wide.size)
        assertEquals(3, wide.map { it.boundsInRoot.top }.distinct().size)
        wide.forEach { assertEquals("half the width", (411f - 32f - 12f) / 2f, dp(it.boundsInRoot.width), 1f) }
        listOf("Images", "Videos", "APK files", "Folders").forEach { assertEquals("$it is 64 dp tall", 64f, dp(tile(wide, it).boundsInRoot.height), 0.6f) }
        val apps = tile(wide, "Installed apps")
        assertEquals("a row grows together", apps.boundsInRoot.height, tile(wide, "Documents").boundsInRoot.height, 0.5f)
        assertTrue("…and stays well under the old 112 dp (${dp(apps.boundsInRoot.height)})", dp(apps.boundsInRoot.height) < 96f)
        // The narrow phone with large text: one to a row.
        assertEquals(6, narrow.size)
        assertEquals(6, narrow.map { it.boundsInRoot.top }.distinct().size)
        // No title or line cut short anywhere, and a title goes on to its next line only between words.
        for (word in items.flatMap { listOf(it.first, it.second) }.distinct()) {
            for (n in compose.onAllNodesWithText(word, useUnmergedTree = true).fetchSemanticsNodes()) {
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                val l = layouts.singleOrNull() ?: continue
                assertFalse("$word is whole", (0 until l.lineCount).any { l.isLineEllipsized(it) })
                assertTrue("$word breaks only between words", (1 until l.lineCount).all { l.layoutInput.text.text[l.getLineStart(it) - 1] == ' ' })
            }
        }
    }

    /**
     * The Cloud home in the owner's theme and others, over the texture: compact kinds, albums whose picture fills the
     * card, and the Albums label as close to its cards as Kinds is to its tiles, with the edit button still 48 dp.
     */
    @Test fun cloudHomeOverTheTexture() {
        shadowOf(context.getSystemService(android.os.PowerManager::class.java)).setIsPowerSaveMode(true)
        val look = mutableStateOf("dark")
        val stats = mapOf("photos" to (339 to 327_000_000L), "videos" to (58 to 10_000_000_000L), "audio" to (24 to 482_000_000L),
            "docs" to (76 to 11_000_000_000L))
        compose.setContent {
            key(look.value) {
                val field = remember { FrostedField() }
                QeftoTheme(look = QeftoLooks.of(look.value)) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop(field)) {
                        CompositionLocalProvider(LocalFrostedField provides field) {
                            // rc37: the albums left the home for a page of Photos (Rc37Test checks that page).
                            CloudHomeContent("IseeBlueZz", 497, 12, "21.8 GB", CLOUD_KINDS.associate { it.first to (stats[it.first] ?: (76 to 11_000_000_000L)) },
                                emptyList(), {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        for (theme in listOf("dark", "light", "cobalt", "linen", "espresso", "zest", "orchid")) {
            Textures.load(context.applicationContext, theme)
            compose.runOnIdle { look.value = theme }
            compose.mainClock.advanceTimeBy(2_000)
            shoot("rc27-cloud-home-$theme")
            if (theme != "dark") continue
            fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            fun tile(title: String) = compose.onAllNodes(hasClickAction() and hasText(title)).fetchSemanticsNodes().single().boundsInRoot
            val kindsGap = (tile("Photos").top - bounds("Kinds").bottom) / density
            println("rc27 label gap: Kinds ${"%.1f".format(kindsGap)} dp")
            assertEquals("Photos is a compact tile", 64f, tile("Photos").height / density, 0.6f)
        }
    }
}
