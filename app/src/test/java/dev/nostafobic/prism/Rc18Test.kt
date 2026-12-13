package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.BackdropScroll
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SurfaceKind
import dev.nostafobic.prism.design.Textures
import dev.nostafobic.prism.design.drawTexture
import dev.nostafobic.prism.design.faintTexture
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismBackdrop
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.max
import kotlin.math.min

/*
 * rc18 (owner, N-284; N-286): a texture for every theme that stays. One seamless tile per theme from
 * tools/textures/textures.py, drawn over the page backdrop, under the top bar's and tab bar's strips, faintly on the
 * pop-ups' glass and behind the hub's pages, moving at a quarter of the pages' scrolling (still with Remove
 * animations on). Pictures: app/build/screenshots/rc18-<theme>-{page,popup}.png. The hub pages: tools/hub/theme-check.mjs.
 */
class Rc18Test {
    @get:Rule val temp = TemporaryFolder()

    @Test fun theTileBecomesLightAndShadeAtTheThemesStrengths() {
        val grey = intArrayOf(0xFF000000.toInt(), 0xFF7F7F7F.toInt(), 0xFF808080.toInt(), 0xFFFFFFFF.toInt(), 0xFFC0C0C0.toInt())
        val out = Textures.overlay(grey, light = 0.5f, shade = 0.2f)
        assertEquals("darkest: black at the shade strength", 0x33000000, out[0])
        assertEquals("the middle leaves the page as it is", 0, out[1] ushr 24)
        assertEquals(0, out[2] ushr 24)
        assertEquals("lightest: white at the light strength", 0x80FFFFFF.toInt(), out[3])
        assertEquals("half way up: half the light", 0x40, out[4] ushr 24)
        assertEquals(0xFFFFFF, out[4] and 0xFFFFFF)
    }

    @Test fun theFieldMovesAtAQuarterOfThePagesScrollAndHoldsStillWithoutAnimations() {
        val scroll = BackdropScroll()
        // Scrolling towards the end: the page's content moves up (negative y).
        scroll.onPostScroll(Offset(0f, -400f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(400f, scroll.scrolled, 0.01f)
        assertEquals("a quarter of the pages' speed", 100f, scroll.shift, 0.01f)
        scroll.onPostScroll(Offset(30f, 0f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals("sideways swipes don't move it", 100f, scroll.shift, 0.01f)
        scroll.onPostScroll(Offset(0f, 160f), Offset.Zero, NestedScrollSource.SideEffect)
        assertEquals("flings move it too, and back", 60f, scroll.shift, 0.01f)
        scroll.moving = false
        scroll.onPostScroll(Offset(0f, -800f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals("Remove animations: still", 60f, scroll.shift, 0.01f)
    }

    @Test fun everyThemeThatStaysHasATextureAndTheLeavingOnesNone() {
        // rc19 (N-287): the seven night themes brought theirs, so every theme has one.
        val staying = listOf("light", "crema", "linen", "matcha", "zest", "murano", "pitlane", "gallery", "dark",
            "obsidian", "velvet", "tide", "aurora", "indigo", "cognac", "slate")
        assertEquals(staying.toSet(), Textures.all.keys)
        assertEquals(PrismLooks.all.map { it.key }.toSet(), Textures.all.keys)
        staying.forEach { assertTrue(it, PrismLooks.all.any { look -> look.key == it }) }
        // rc19 removed these (N-284), so they have none.
        listOf("kiln", "voltage", "modena", "grove", "fizz").forEach { assertNull(it, Textures.of(it)) }
        val files = staying.map { File("src/main/res/raw/texture_$it.webp") }
        files.forEach { assertTrue("${it.name} is there", it.isFile) }
        // The size budget (N-284): 4 MB for 16 textures, so a quarter of a megabyte each on average.
        val total = files.sumOf { it.length() }
        assertTrue("textures take $total bytes", total <= 250_000L * files.size)
        Textures.all.forEach { (key, t) ->
            assertTrue("$key strengths", t.light in 0f..1f && t.shade in 0f..1f)
            assertTrue("$key tile size", t.tileDp in 200..900)
        }
    }

    @Test fun theWebPagesGetTheSameTexture() {
        val zest = WebThemes.css(PrismLooks.Zest, "body{}")
        assertTrue(zest.contains("--texture:url(\"/texture/zest.webp\");--texture-size:23.75rem"))
        assertTrue(zest.contains(".prism-texture{position:fixed;inset:0;z-index:-2;pointer-events:none;"))
        // Plain Light and Dark keep their pages (they follow the browser's mode); only the texture comes, by mode.
        val plain = WebThemes.css(PrismLooks.Light, "body{}")
        assertEquals(plain, WebThemes.css(PrismLooks.Dark, "body{}"))
        assertFalse(plain.contains("--ground")); assertFalse(plain.contains("@font-face"))
        assertTrue(plain.contains("@media (prefers-color-scheme: light){:root{--texture:url(\"/texture/light.webp\");--texture-size:23.75rem}}"))
        assertTrue(plain.contains("@media (prefers-color-scheme: dark){:root{--texture:url(\"/texture/dark.webp\");--texture-size:37.5rem}}"))
        // The pages put the layer in and move it with the page's own scrolling, held still for less motion.
        val script = File("src/main/assets/hub/theme.js").readText()
        assertTrue(script.contains("prism-texture") && script.contains("prefers-reduced-motion: reduce") && script.contains("-0.25 * scrollY"))
    }

    @Test fun theHubServesTheTexturesOfThemesThatHaveOne() {
        val time = 5_000_000L
        val access = HubAccess { time }
        val library = HubLibrary(temp.newFolder(), access) { time }
        val asked = mutableListOf<String>()
        val routes = object : HubRoutes by transferRoutes(access, library, { time }) {
            override fun texture(key: String): ByteArray { asked += key; return ByteArray(3_000) { 7 } }
        }
        TestHub(routes).use { server ->
            server.open("/texture/murano.webp").run {
                assertEquals(200, responseCode); assertEquals("image/webp", contentType)
                assertEquals(3_000, inputStream.readBytes().size); assertEquals("max-age=86400", getHeaderField("Cache-Control")); disconnect()
            }
            assertEquals(404, server.status("/texture/kiln.webp", null))
            assertEquals(404, server.status("/texture/../index.html.webp", null))
            assertEquals(listOf("murano"), asked)
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc18TextureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { GrabStore.get(compose.activity).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") } }

    private fun contrast(a: Color, b: Color): Double {
        val x = a.luminance().toDouble(); val y = b.luminance().toDouble()
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    private fun over(top: Color, alpha: Float, under: Color) = Color(
        top.red * alpha + under.red * (1 - alpha), top.green * alpha + under.green * (1 - alpha), top.blue * alpha + under.blue * (1 - alpha))

    /** The page's darkest and lightest colours under the texture, from the real overlay tile. */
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

    @Test fun wordsReadOnEveryTexture() {
        Textures.all.keys.forEach { key ->
            val look = PrismLooks.of(key)
            val p = look.palette
            val (darkest, lightest) = extremes(key, p.background)
            listOf(darkest, lightest).forEach { page ->
                // Body text 4.5:1 at the texture's darkest and lightest spots; muted words and titles 3:1.
                assertTrue("$key ink ${contrast(p.ink, page)}", contrast(p.ink, page) >= 4.5)
                assertTrue("$key secondary ${contrast(p.secondary, page)}", contrast(p.secondary, page) >= 4.5)
                assertTrue("$key muted ${contrast(p.muted, page)}", contrast(p.muted, page) >= 3.0)
                assertTrue("$key title ${contrast(p.title, page)}", contrast(p.title, page) >= 3.0)
                // Glass themes' cards let the page show through (Modifier.glass).
                if (look.surface == SurfaceKind.Glass) {
                    val card = over(p.surface, if (p.dark) 0.62f else 0.68f, page)
                    assertTrue("$key ink on cards", contrast(p.ink, card) >= 4.5)
                    assertTrue("$key secondary on cards ${contrast(p.secondary, card)}", contrast(p.secondary, card) >= 4.5)
                    assertTrue("$key muted on cards", contrast(p.muted, card) >= 3.0)
                }
            }
        }
    }

    @Test fun theStripsLineUpWithTheFieldBehind() {
        val texture = Textures.load(RuntimeEnvironment.getApplication(), "linen")!!
        val density = Density(2.625f)
        fun draw(width: Int, height: Int, top: Float): IntArray {
            val image = ImageBitmap(width, height)
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(width.toFloat(), height.toFloat())) {
                drawRect(Color(0xFFF5EFE3))
                drawTexture(texture, shift = 437f, top = top)
            }
            return IntArray(width * height).also { image.asAndroidBitmap().getPixels(it, 0, width, 0, 0, width, height) }
        }
        val field = draw(300, 2600, 0f)
        val strip = draw(300, 120, 2400f)
        var worst = 0
        for (y in 0 until 120) for (x in 0 until 300) {
            val a = field[(2400 + y) * 300 + x]; val b = strip[y * 300 + x]
            worst = max(worst, maxOf(kotlin.math.abs((a shr 16 and 255) - (b shr 16 and 255)), kotlin.math.abs((a and 255) - (b and 255))))
        }
        assertTrue("the strip shows the same texture as the field at its place ($worst)", worst <= 3)
    }

    /** The hub's side: each theme's stylesheet and texture as the phone serves them, for tools/hub/theme-check.mjs. */
    @Test fun theHubMakesEachTexturesImage() {
        val context = RuntimeEnvironment.getApplication()
        val folder = File("build/hub-themes").apply { mkdirs() }
        val rules = File("src/main/assets/hub/themed.css").readText()
        Textures.all.keys.forEach { k ->
            File(folder, "theme-$k.css").writeText(WebThemes.css(PrismLooks.of(k), rules))
            val image = java.io.ByteArrayOutputStream().also { Textures.pageBitmap(context, k)!!.compress(Bitmap.CompressFormat.WEBP_LOSSY, 80, it) }.toByteArray()
            assertTrue("$k: ${image.size} bytes", image.size in 2_000..450_000)
            File(folder, "texture-$k.webp").writeBytes(image)
        }
    }

    @Test fun picturesOfEveryThemesPage() {
        val store = GrabStore.get(compose.activity)
        val context = compose.activity.applicationContext
        var key by mutableStateOf("light")
        compose.mainClock.autoAdvance = false
        compose.setContent { androidx.compose.runtime.key(key) { PrismApp(store, Incoming(), {}, Destination.Download) } }
        Textures.all.keys.forEach { k ->
            val look = PrismLooks.of(k)
            Textures.load(context, k)
            compose.runOnIdle {
                store.setPreferences { it.copy(theme = if (look.dark) "dark" else "light", dayLook = if (look.dark) "light" else k, nightLook = if (look.dark) k else "dark") }
                key = k
            }
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            shoot("rc18-$k-page")
        }
    }

    @Test fun picturesOfEveryThemesPopUp() {
        val context = compose.activity.applicationContext
        Textures.load(context, "light")
        var key by mutableStateOf("light")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.key(key) {
                PrismTheme(look = PrismLooks.of(key)) {
                    // The pop-up's card as it is without the phone's blur: the theme's surface with the faint texture.
                    Box(Modifier.fillMaxSize().prismBackdrop()) {
                        val shape = RoundedCornerShape(28.dp)
                        Column(Modifier.align(Alignment.BottomCenter).padding(PrismSpace.m).fillMaxWidth().glass(shape, solid = true).faintTexture(shape)
                            .padding(PrismSpace.xl)) {
                            dev.nostafobic.prism.design.PrismText("Save to", style = Prism.type.title)
                            dev.nostafobic.prism.design.PrismText("Downloads › PRISM › Received", style = Prism.type.body)
                            Box(Modifier.padding(top = PrismSpace.xxl * 4))
                        }
                    }
                }
            }
        }
        Textures.all.keys.forEach { k ->
            Textures.load(context, k)
            compose.runOnIdle { key = k }
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            shoot("rc18-$k-popup")
        }
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
