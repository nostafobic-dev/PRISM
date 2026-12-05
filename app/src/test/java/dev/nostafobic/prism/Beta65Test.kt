package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** beta65 (owner): nine theme presets beside Light and Dark. */
class Beta65ThemesTest {
    private fun lum(c: androidx.compose.ui.graphics.Color): Double {
        fun ch(v: Float) = if (v <= 0.03928f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }
    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val (x, y) = listOf(lum(a), lum(b)).sortedDescending(); return (x + 0.05) / (y + 0.05)
    }

    @Test fun elevenThemesWithLightAndDarkUnchanged() {
        assertEquals(11, PrismLooks.all.size)
        assertEquals(listOf("light", "sorbet", "crema", "linen", "matcha"), PrismLooks.light.map { it.key })
        assertEquals(listOf("dark", "kiln", "polar", "afterhours", "signal", "voltage"), PrismLooks.dark.map { it.key })
        // The defaults are exactly the palettes PRISM had.
        assertEquals(dev.nostafobic.prism.design.LightPalette, PrismLooks.Light.palette)
        assertEquals(dev.nostafobic.prism.design.DarkPalette, PrismLooks.Dark.palette)
        assertEquals(PrismLooks.Light, PrismLooks.of("nope"))
    }

    @Test fun theOwnersExactColours() {
        // Main = page, second = titles, accent = buttons, as read from the reference videos.
        val exact = mapOf("kiln" to Triple(0xFFC15334, 0xFFF2E8DC, 0xFFB6FF2E), "sorbet" to Triple(0xFFFB86B6, 0xFFB0122B, 0xFFFFF04D),
            "crema" to Triple(0xFFFDE152, 0xFF2B1A12, 0xFF2340FF), "linen" to Triple(0xFFF5EFE3, 0xFF222222, 0xFF2346FF),
            "matcha" to Triple(0xFFF4EAD5, 0xFF1E3B2F, 0xFFFF3EA5), "polar" to Triple(0xFF060D20, 0xFFDCEBFF, 0xFFFF5C7A),
            "afterhours" to Triple(0xFF0A0910, 0xFFC9B6FF, 0xFFFF5B1F), "signal" to Triple(0xFF090A10, 0xFF2F6BFF, 0xFFFF7A1A),
            "voltage" to Triple(0xFF2A3BF5, 0xFFF6F4EE, 0xFFD6FF3D))
        exact.forEach { (key, colours) ->
            val look = PrismLooks.of(key)
            assertEquals(key, colours.toList().map { androidx.compose.ui.graphics.Color(it) }, look.swatches.map { it.second })
            assertEquals(key, androidx.compose.ui.graphics.Color(colours.first), look.palette.background)
            assertEquals(key, androidx.compose.ui.graphics.Color(colours.third), look.palette.accent)
        }
    }

    @Test fun textReadsOnEveryTheme() {
        PrismLooks.all.filter { it.themed }.forEach { look ->
            val p = look.palette
            // Body text on cards, button labels and the hero card read comfortably; on the bare page at least for titles.
            assertTrue("${look.name} ink on cards", contrast(p.ink, p.surface) >= 4.5)
            assertTrue("${look.name} button labels", contrast(p.onAccent, p.accent) >= 4.5)
            assertTrue("${look.name} hero", contrast(p.onHero, p.hero) >= 4.5)
            assertTrue("${look.name} titles", contrast(p.title, p.background) >= 3.0)
            // Light themes carry dark text and dark ones light text, by their main colour.
            assertEquals(look.name, p.dark, lum(p.background) < lum(p.ink))
        }
    }
}

/** Pictures of every theme: app/build/screenshots/theme-*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta65Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() { GrabStore.get(compose.activity).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") } }

    private fun shootThemes(destination: Destination, tag: String) {
        val store = GrabStore.get(compose.activity)
        var key by androidx.compose.runtime.mutableStateOf("kiln")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.key(key) { PrismApp(store, Incoming(), {}, destination) }
        }
        PrismLooks.all.filter { it.themed }.forEach { look ->
            compose.runOnIdle {
                store.setPreferences { it.copy(theme = if (look.dark) "dark" else "light", dayLook = look.key, nightLook = look.key) }
                key = look.key
            }
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            shoot("theme-${look.key}-$tag")
        }
    }

    @Test fun downloadInEveryTheme() = shootThemes(Destination.Download, "download")
    @Test fun hubInEveryTheme() = shootThemes(Destination.Hub, "hub")

    @Test fun theGallery() {
        compose.setContent {
            PrismTheme(look = PrismLooks.Linen) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    ThemeGallery(GrabStore.get(compose.activity), Preferences(dayLook = "linen", nightLook = "afterhours"))
                }
            }
        }
        compose.waitForIdle()
        shoot("theme-gallery")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(folder, "$name.png").length() > 0)
    }
}
