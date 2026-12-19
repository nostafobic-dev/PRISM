package dev.nostafobic.qefto

import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.BarKind
import dev.nostafobic.qefto.design.HostGrotesk
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.Textures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * rc19 (owner: "Remove all the night themes except default one … add four new themes for night mode, so, both day and
 * night mode have equal theme options"; "add best 7"; N-284, N-287): Kiln, Voltage, Modena, Grove and Fizz retired
 * (removed_features/themes-rc19/); Obsidian, Velvet, Tide, Aurora, Indigo, Cognac and Slate came, each whole. Their
 * textures and the pictures of their pages and pop-ups are in Rc18Test (rc18-<theme>-{page,popup}.png); here:
 * rc19-intro-<theme>.png and rc19-gallery.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc19Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val added = listOf("obsidian", "velvet", "tide", "aurora", "indigo", "cognac", "slate")
    private val retired = listOf("kiln", "voltage", "modena", "grove", "fizz")

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
        return maxOf(x, y) / minOf(x, y)
    }

    private fun distance(a: Color, b: Color) =
        kotlin.math.sqrt((a.red - b.red) * (a.red - b.red) + (a.green - b.green) * (a.green - b.green) + (a.blue - b.blue) * (a.blue - b.blue))

    @Test fun dayHasSixAndNightEight() {
        assertEquals(6, QeftoLooks.light.size)  // 2.1.0 (N-338): Crema and Gallery went
        assertEquals(8, QeftoLooks.dark.size)
        assertEquals(listOf("dark") + added, QeftoLooks.dark.map { it.key })
        added.forEach { key ->
            val look = QeftoLooks.of(key)
            assertEquals(key, look.key)
            assertTrue("$key is a night theme", look.dark)
            assertTrue("$key has its own fonts", look.themed)
            // 2.1.0 part 2 (N3, N-326): no texture at night.
            assertNull("$key has no texture", Textures.of(key))
            assertNotNull("$key has an app icon", AppIcons.marks[key])
            assertTrue("$key has its hub web fonts", WebThemes.faces.containsKey(look.type))
            assertEquals("$key has its own opening", key, IntroStyle.of(look).name.lowercase())
        }
    }

    @Test fun theRetiredNightThemesOpenAsDarkAndTheirIconsMoveOn() {
        retired.forEach { old ->
            assertEquals(old, QeftoLooks.Dark, QeftoLooks.of(old))
            assertEquals(old, "dark", QeftoLooks.kept(old, "light"))
            assertFalse("$old is gone", QeftoLooks.all.any { it.key == old })
            assertTrue("$old has no texture", Textures.of(old) == null)
        }
        // A phone that wore the Kiln icon: the next start shows the Dark icon and turns Kiln's entry off.
        val pm = context.packageManager
        val kiln = ComponentName(context, "dev.nostafobic.qefto.IconKiln")
        assertEquals("kept in the manifest, off", PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, pm.getComponentEnabledSetting(kiln))
        assertEquals(false, pm.getActivityInfo(kiln, PackageManager.MATCH_DISABLED_COMPONENTS).enabled)
        AppIcons.apply(context, AppIcons.DEFAULT)
        pm.setComponentEnabledSetting(ComponentName(context, AppIcons.alias(AppIcons.DEFAULT)), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(kiln, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        AppIcons.moveOffRetired(context)
        assertEquals("dark", AppIcons.current(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(kiln))
        // The new themes' icons are there, off until chosen.
        added.forEach { key ->
            val alias = ComponentName(context, AppIcons.alias(key))
            assertEquals(key, false, pm.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS).enabled)
        }
        AppIcons.apply(context, "slate")
        assertEquals("slate", AppIcons.current(context))
        AppIcons.apply(context, AppIcons.DEFAULT)
    }

    @Test fun eachPaletteReadsWhole() {
        added.map { QeftoLooks.of(it) }.forEach { look ->
            val p = look.palette
            val n = look.name
            assertTrue("$n ink on cards", contrast(p.ink, p.surface) >= 4.5f)
            assertTrue("$n secondary on cards", contrast(p.secondary, p.surface) >= 4.5f)
            assertTrue("$n muted on cards", contrast(p.muted, p.surface) >= 4.5f)
            assertTrue("$n faint on cards", contrast(p.faint, p.surface) >= 3f)
            assertTrue("$n ink on the page", contrast(p.ink, p.background) >= 7f)
            assertTrue("$n button words", contrast(p.onAccent, p.accent) >= 4.5f)
            assertTrue("$n buttons stand off the page", contrast(p.accent, p.background) >= 3f)
            assertTrue("$n hero card words", contrast(p.onHero, p.hero) >= 4.5f)
            assertTrue("$n titles", contrast(p.title, p.background) >= 3f)
            assertTrue("$n cards stand off the page", p.surface != p.background && p.well != p.surface && p.line != p.well)
        }
        // Tide and Aurora both glow cyan-green (the plan): their accents stay clearly apart.
        val apart = distance(QeftoLooks.Tide.palette.accent, QeftoLooks.Aurora.palette.accent)
        assertTrue("Tide and Aurora accents apart: $apart", apart > 0.25f)
    }

    @Test fun eachNightThemeIsItsOwn() {
        val looks = added.map { QeftoLooks.of(it) }
        // A display face of its own: not another theme's display or text face.
        looks.forEach { look ->
            QeftoLooks.all.filter { it.key != look.key && it.themed }.forEach { other ->
                assertTrue("${look.name} vs ${other.name}", look.type.display != other.type.display && look.type.display != other.type.text)
            }
        }
        // 2.1.0 part 4 (N9, N-331): one text face, Host Grotesk, in every theme (Design4Test).
        assertEquals(setOf(HostGrotesk), looks.map { it.type.text }.toSet())
        // No two share surface, motion and bar all at once (2.1.0 part 4, N8: no icon style per theme).
        val kinds = looks.map { listOf(it.surface, it.motion, it.bar) }
        assertEquals(kinds.size, kinds.toSet().size)
        // Both surfaces and at least four motions among them.
        assertTrue(looks.any { it.surface == SurfaceKind.Glass } && looks.any { it.surface == SurfaceKind.Flat })
        assertTrue(looks.map { it.motion }.toSet().size >= 4)
        assertTrue(looks.any { it.bar == BarKind.Glass } && looks.any { it.bar == BarKind.Meniscus })
    }

    @Test fun theNightThemesFontsAreBundledWithTheirLicence() {
        val licence = File("../licenses/ThemeFonts-OFL.txt").readText()
        // 2.0.1 part 5b: Obsidian, Indigo and Cognac moved to Unbounded, Lexend and Epilogue (Part5bTest).
        listOf("cinzel", "hanken-grotesk", "cormorant-garamond", "mulish", "quicksand", "nunito-sans", "syne", "inter",
            "zilla-slab", "work-sans", "young-serif", "karla", "overpass", "public-sans", "unbounded", "lexend", "epilogue").forEach { assertTrue(it, licence.contains("- $it:")) }
        added.map { QeftoLooks.of(it) }.forEach { look ->
            val (display, text) = WebThemes.faces.getValue(look.type)
            (display + text).forEach { face -> context.resources.openRawResource(face.res).use { assertTrue(face.name, it.read() >= 0) } }
        }
    }

    // ---- Pictures -------------------------------------------------------------------------------------------------

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(): Bitmap {
        compose.waitForIdle()
        val window = context.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        return picture
    }

    private fun near(pixel: Int, color: Int, by: Int = 14) =
        abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(color)) < by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(color)) < by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(color)) < by

    private fun count(bitmap: Bitmap, color: Int): Int {
        var n = 0
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 3) if (near(bitmap.getPixel(x, y), color)) n++
        return n
    }

    @Test fun eachNightThemesOpeningEndsOnItsIcon() {
        var look by mutableStateOf(QeftoLooks.of("obsidian"))
        compose.mainClock.autoAdvance = false
        compose.setContent { key(look.key) { QeftoIntro(look, {}, {}) } }
        for (name in added) {
            compose.runOnIdle { look = QeftoLooks.of(name) }
            compose.waitForIdle()
            val frames = mutableListOf<Bitmap>()
            var at = 0L
            for (t in listOf(200L, 450L, 700L, 950L, 1200L, 1720L)) {
                compose.mainClock.advanceTimeBy(t - at); at = t
                frames += shoot()
            }
            val w = frames[0].width / 3; val h = frames[0].height / 3
            save(Bitmap.createBitmap(w * frames.size, h, Bitmap.Config.ARGB_8888).also { strip ->
                Canvas(strip).apply { frames.forEachIndexed { i, f -> drawBitmap(Bitmap.createScaledBitmap(f, w, h, true), (i * w).toFloat(), 0f, null) } }
            }, "rc19-intro-$name")
            // Settled: the icon's tile and mark colours are both on screen (tools/logo/icons.py).
            val settled = frames.last()
            val tile = context.getColor(AppIcons.tiles.getValue(name))
            val p = QeftoLooks.of(name).palette
            val mark = mapOf("obsidian" to p.accent, "velvet" to p.accent, "tide" to p.accent, "aurora" to p.accent,
                "indigo" to p.background, "cognac" to p.ink, "slate" to p.background).getValue(name).toArgb()
            assertTrue("$name: its tile colour (${count(settled, tile)})", count(settled, tile) > 900)
            assertTrue("$name: its mark colour (${count(settled, mark)})", count(settled, mark) > 600)
            compose.mainClock.advanceTimeBy(600)
        }
    }

    @Test fun theGalleryByNight() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Obsidian) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(16.dp)) {
                    ThemeGallery(GrabStore.get(compose.activity), Preferences(dayLook = "linen", nightLook = "obsidian"))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        save(shoot(), "rc19-gallery")
        added.forEach { key -> assertTrue(key, compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(QeftoLooks.of(key).name, substring = true))
            .fetchSemanticsNodes().isNotEmpty()) }
    }
}
