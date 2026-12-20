package dev.nostafobic.qefto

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.drawTexture
import dev.nostafobic.qefto.design.faintTexture
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.ui.shell.Destination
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

    // rc21 (owner: "remove the texture move when scrolling"): the parallax test went with the parallax; Rc21Test checks
    // that the field holds still while a page scrolls.

    @Test fun everyThemeThatStaysHasATextureAndTheLeavingOnesNone() {
        // rc19 (N-287): the seven night themes brought theirs, so every theme had one. 2.1.0 part 2 (N3, N-326: "the
        // texture off at night"): only the day themes kept one. The rc5 list, item 2 (Q3, N-345): every theme has one again.
        val staying = listOf("light", "linen", "matcha", "zest", "murano", "pitlane", "dark", "orchid", "cobalt", "espresso", "radar", "jade")
        assertEquals(staying.toSet(), Textures.all.keys)
        assertEquals(QeftoLooks.all.map { it.key }.toSet(), Textures.all.keys)
        staying.forEach { assertTrue(it, QeftoLooks.all.any { look -> look.key == it }) }
        // rc19 removed these (N-284), so they have none.
        listOf("kiln", "voltage", "modena", "grove", "fizz").forEach { assertNull(it, Textures.of(it)) }
        // rc22 (owner: "no more different texture. Make every theme's texture like linen", N-290): one tile, Linen's,
        // for every theme, at the same size; only the strengths are each theme's. The rc5 list (N-345): the night themes
        // draw rc22's own Linen again, the day themes part 2's finer one.
        listOf("texture_linen.webp", "texture_linen_night.webp").forEach {
            val tile = File("src/main/res/raw/$it")
            assertTrue("${tile.name} is there", tile.isFile)
            assertTrue("${tile.name} takes ${tile.length()} bytes", tile.length() <= 400_000L)
        }
        assertEquals("no other tiles", setOf("texture_linen.webp", "texture_linen_night.webp"), File("src/main/res/raw").list()!!.filter { it.startsWith("texture_") }.toSet())
        Textures.all.forEach { (key, t) ->
            assertEquals("$key draws Linen's tile", if (QeftoLooks.of(key).dark) R.raw.texture_linen_night else R.raw.texture_linen, t.res)
            assertEquals("$key draws it as big as Linen", Textures.of("linen")!!.tileDp, t.tileDp)
            assertTrue("$key strengths", t.light in 0f..1f && t.shade in 0f..1f)
        }
    }

    @Test fun theWebPagesGetTheSameTexture() {
        val zest = WebThemes.css(QeftoLooks.Zest, "body{}")
        assertTrue(zest.contains("--texture:url(\"/texture/zest.webp\");--texture-size:22.5rem"))
        assertTrue(zest.contains(".qefto-texture{position:fixed;inset:0;z-index:-2;pointer-events:none;"))
        // Plain Light and Dark keep their pages (they follow the browser's mode); only the texture comes, by mode.
        val plain = WebThemes.css(QeftoLooks.Light, "body{}")
        assertEquals(plain, WebThemes.css(QeftoLooks.Dark, "body{}"))
        assertFalse(plain.contains("--ground")); assertFalse(plain.contains("@font-face"))
        assertTrue(plain.contains("@media (prefers-color-scheme: light){:root{--texture:url(\"/texture/light.webp\");--texture-size:22.5rem}}"))
        // 2.1.0 part 2 (N3) took the browser's dark mode's away; the rc5 list (Q3, N-345) gives Dark's back.
        assertTrue(plain.contains("@media (prefers-color-scheme: dark){:root{--texture:url(\"/texture/dark.webp\");--texture-size:22.5rem}}"))
        // And the named night themes' pages.
        val cobalt = WebThemes.css(QeftoLooks.of("cobalt"), "body{}")
        assertTrue(cobalt.contains("--texture:url(\"/texture/cobalt.webp\")")); assertTrue(cobalt.contains(".qefto-texture{"))
        // The pages put the layer in; rc21 (owner: "remove the texture move when scrolling"): it holds still.
        val script = File("src/main/assets/hub/theme.js").readText()
        assertTrue(script.contains("qefto-texture"))
        assertFalse(script.contains("scrollY") || script.contains("--texture-y"))
        assertFalse(zest.contains("--texture-y"))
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
            // Tide left with rc19's night themes (2.1.0 rc3 list part 7); the rc5 list: the night themes have theirs again.
            assertEquals(404, server.status("/texture/tide.webp", null))
            assertEquals(200, server.status("/texture/cobalt.webp", null))
            assertEquals(404, server.status("/texture/../index.html.webp", null))
            assertEquals(listOf("murano", "cobalt"), asked)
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
            val look = QeftoLooks.of(key)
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
                drawTexture(texture, top = top)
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
        // 2.1.0 part 2 (N3): every theme's stylesheet, and the textures (the night themes' again since the rc5 list).
        QeftoLooks.all.forEach { File(folder, "theme-${it.key}.css").writeText(WebThemes.css(it, rules)) }
        folder.listFiles { f -> f.name.startsWith("texture-") }?.forEach { it.delete() }
        Textures.all.keys.forEach { k ->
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
        compose.setContent { androidx.compose.runtime.key(key) { QeftoApp(store, Incoming(), {}, Destination.Download) } }
        Textures.all.keys.forEach { k ->
            val look = QeftoLooks.of(k)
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
                QeftoTheme(look = QeftoLooks.of(key)) {
                    // The pop-up's card as it is without the phone's blur: the theme's surface with the faint texture.
                    Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                        val shape = RoundedCornerShape(28.dp)
                        Column(Modifier.align(Alignment.BottomCenter).padding(QeftoSpace.m).fillMaxWidth().glass(shape, solid = true).faintTexture(shape)
                            .padding(QeftoSpace.xl)) {
                            dev.nostafobic.qefto.design.QeftoText("Save to", style = Qefto.type.title)
                            dev.nostafobic.qefto.design.QeftoText("Downloads › QEFTO › Received", style = Qefto.type.body)
                            Box(Modifier.padding(top = QeftoSpace.xxl * 4))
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
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
