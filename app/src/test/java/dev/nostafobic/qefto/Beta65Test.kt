package dev.nostafobic.qefto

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
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.ui.shell.Destination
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

    @Test fun sixteenThemesWithLightAndDarkUnchanged() {
        // rc12 (N-276): Sorbet, Polar, Afterhours and Signal retired; Zest, Murano, Pitlane, Gallery, Modena, Grove, Fizz came.
        // rc19 (N-287): Kiln, Voltage, Modena, Grove and Fizz retired; seven night themes came, eight by day and eight by night.
        assertEquals(16, QeftoLooks.all.size)
        assertEquals(listOf("light", "crema", "linen", "matcha", "zest", "murano", "pitlane", "gallery"), QeftoLooks.light.map { it.key })
        assertEquals(listOf("dark", "obsidian", "velvet", "tide", "aurora", "indigo", "cognac", "slate"), QeftoLooks.dark.map { it.key })
        // The defaults are exactly the palettes QEFTO had.
        assertEquals(dev.nostafobic.qefto.design.LightPalette, QeftoLooks.Light.palette)
        assertEquals(dev.nostafobic.qefto.design.DarkPalette, QeftoLooks.Dark.palette)
        assertEquals(QeftoLooks.Light, QeftoLooks.of("nope"))
    }

    @Test fun theOwnersExactColours() {
        // Main = page, second = titles, accent = buttons, as read from the reference videos.
        val exact = mapOf(
            "crema" to Triple(0xFFFDE152, 0xFF2B1A12, 0xFF2340FF), "linen" to Triple(0xFFF5EFE3, 0xFF222222, 0xFF2346FF),
            "matcha" to Triple(0xFFF4EAD5, 0xFF1E3B2F, 0xFFFF3EA5),
            // rc12: from the owner's palette shots.
            "zest" to Triple(0xFFFCDA25, 0xFF2A272C, 0xFF954BF6), "murano" to Triple(0xFFDCA997, 0xFF5C1310, 0xFF23B781),
            "pitlane" to Triple(0xFFC6C6D2, 0xFF121216, 0xFF7C23EB), "gallery" to Triple(0xFFE0D1BF, 0xFF01321A, 0xFFBE1838),
            // rc19 (N-284, N-287): the night themes as planned with the owner. 2.1.0 part 1 (N-326, N-327): the same
            // three, rebuilt by the owner's 60/30/10 rule (docs/redesign/tools/night_palettes.py; Design1Test).
            "obsidian" to Triple(0xFF0C0A07, 0xFFF7F1E9, 0xFFFBBE21), "velvet" to Triple(0xFF130A11, 0xFFF7EFF5, 0xFFFFBA7D),
            "tide" to Triple(0xFF031011, 0xFFE9F4F6, 0xFF05E3E5), "aurora" to Triple(0xFF0A0A13, 0xFFF1F1FA, 0xFF4FF3A4),
            "indigo" to Triple(0xFF090D16, 0xFFEEF2FA, 0xFFFFA844), "cognac" to Triple(0xFF130B07, 0xFFF9F0EB, 0xFFF44657),
            "slate" to Triple(0xFF0B1014, 0xFFEBF3F9, 0xFFF8E532))
        // rc25 (N-295): Matcha, Zest, Murano and Pitlane take their page and accent from docs/redesign/theme-roles.json
        // (checked in Rc25Test); their three named colours stay these, the roles' seeds.
        val generated = setOf("matcha", "zest", "murano", "pitlane")
        exact.forEach { (key, colours) ->
            val look = QeftoLooks.of(key)
            assertEquals(key, colours.toList().map { androidx.compose.ui.graphics.Color(it) }, look.swatches.map { it.second })
            if (key in generated) return@forEach
            assertEquals(key, androidx.compose.ui.graphics.Color(colours.first), look.palette.background)
            assertEquals(key, androidx.compose.ui.graphics.Color(colours.third), look.palette.accent)
        }
    }

    @Test fun textReadsOnEveryTheme() {
        QeftoLooks.all.filter { it.themed }.forEach { look ->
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
        var key by androidx.compose.runtime.mutableStateOf("indigo")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.key(key) { QeftoApp(store, Incoming(), {}, destination) }
        }
        QeftoLooks.all.filter { it.themed }.forEach { look ->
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
            QeftoTheme(look = QeftoLooks.Linen) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) {
                    ThemeGallery(GrabStore.get(compose.activity), Preferences(dayLook = "linen", nightLook = "tide"))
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
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(folder, "$name.png").length() > 0)
    }
}
