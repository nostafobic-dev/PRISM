package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.BarStyle
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.GlassTabBar
import dev.nostafobic.qefto.design.HostGrotesk
import dev.nostafobic.qefto.design.IconStyle
import dev.nostafobic.qefto.design.LocalIconStyle
import dev.nostafobic.qefto.design.MeniscusTabBar
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.PhosphorIcons
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoLook
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoStyle
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.QeftoTypography
import dev.nostafobic.qefto.design.QeftoVector
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.Styles
import dev.nostafobic.qefto.design.ThemeType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile

/**
 * 2.1.0 design, part 4 (the owner's answers of 2026-12-19, N-326: N8, N9; N-329, N-331). Icons: one family in every theme,
 * as the owner's You → Style pick always made it (themes carry no icon style of their own any more), and the selected
 * tab's icon filled when that pick is a Phosphor weight. Type: Host Grotesk is the text face of every theme, Light and
 * Dark included, and of the hub's pages; each named theme keeps its display face for titles; the wordmark stays.
 * Pictures: app/build/screenshots/design4-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Design4Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun reset() = QeftoStyle.set(Styles())

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shot(name: String): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        save(bitmap, name)
        return bitmap
    }

    // ---- N8: icons ------------------------------------------------------------------------------------------------

    @Test fun themesCarryNoIconStyleOfTheirOwn() {
        // The icons are You → Style's pick in every theme (N-157); the per-theme kind was never read and is gone.
        assertFalse(QeftoLook::class.java.declaredFields.any { it.name == "icons" })
        assertFalse(File("src/main/java/dev/nostafobic/qefto/design/Looks.kt").readText().contains("IconKind"))
    }

    @Test fun theSelectedTabsIconIsFilledInEveryPhosphorWeight() {
        val tabIcons = listOf(R.drawable.ic_download, R.drawable.ic_queue, R.drawable.ic_library, R.drawable.ic_settings, R.drawable.ic_cloud,
            R.drawable.ic_hub, R.drawable.ic_share, R.drawable.ic_folder, R.drawable.ic_search, R.drawable.ic_backup, R.drawable.ic_home)
        tabIcons.forEach { icon ->
            val fill = PhosphorIcons.of(icon, IconStyle.Fill)
            assertNotEquals("$icon has a filled version", icon, fill)
            IconStyle.entries.filter { it != IconStyle.Qefto }.forEach { style -> assertEquals("$style", fill, PhosphorIcons.filled(icon, style)) }
            // QEFTO's own icons have no filled version: the selected tab keeps its icon.
            assertEquals(icon, PhosphorIcons.filled(icon, IconStyle.Qefto))
        }
        // Drawn: a filled icon puts down much more ink than its line version; with QEFTO's own icons nothing changes.
        val cases = listOf(IconStyle.Regular to false, IconStyle.Regular to true, IconStyle.Qefto to false, IconStyle.Qefto to true)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                Row {
                    cases.forEach { (style, filled) ->
                        CompositionLocalProvider(LocalIconStyle provides style) {
                            Box(Modifier.testTag("$style $filled").background(QeftoColors.Background).padding(4.dp)) {
                                QeftoIcon(R.drawable.ic_home, null, size = 48.dp, tint = QeftoColors.White, filled = filled)
                            }
                        }
                    }
                }
            }
        }
        val ink = QeftoLooks.Light.palette.ink
        val window = shot("design4-filled-icons")
        fun ink(style: IconStyle, filled: Boolean): Int {
            val box = compose.onNodeWithTag("$style $filled").fetchSemanticsNode().boundsInRoot
            var n = 0
            for (y in box.top.toInt() until box.bottom.toInt()) for (x in box.left.toInt() until box.right.toInt()) {
                val p = window.getPixel(x, y)
                if (kotlin.math.abs(android.graphics.Color.red(p) - (ink.red * 255).toInt()) < 40 &&
                    kotlin.math.abs(android.graphics.Color.green(p) - (ink.green * 255).toInt()) < 40) n++
            }
            return n
        }
        val line = ink(IconStyle.Regular, false)
        val filled = ink(IconStyle.Regular, true)
        assertTrue("filled $filled vs line $line", filled > line * 2)
        assertEquals(ink(IconStyle.Qefto, false), ink(IconStyle.Qefto, true))
    }

    @Test fun bothTabBarsFillTheSelectedTab() {
        QeftoStyle.set(Styles(MotionStyle.Classic, IconStyle.Regular, BarStyle.Glass))
        val tabs = listOf(GlassTab("download", "Download", R.drawable.ic_download), GlassTab("queue", "Queue", R.drawable.ic_queue),
            GlassTab("library", "Library", R.drawable.ic_library), GlassTab("settings", "Settings", R.drawable.ic_settings))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                listOf(QeftoLooks.Light, QeftoLooks.Dark, QeftoLooks.Crema, QeftoLooks.Tide).forEach { look ->
                    QeftoTheme(look = look) {
                        Column(Modifier.fillMaxWidth().background(QeftoColors.Background).padding(QeftoSpace.m),
                            verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                            // Library's and Settings' filled versions differ most from their lines (Download's barely does).
                            GlassTabBar(tabs, "library", {})
                            MeniscusTabBar(tabs, "settings", {})
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        shot("design4-tabs-regular")
    }

    // ---- N9: Host Grotesk -----------------------------------------------------------------------------------------

    private fun QeftoTypography.text() = listOf(headline, body, callout, label, caption)

    @Test fun hostGroteskIsTheTextFaceOfEveryTheme() {
        QeftoLooks.all.forEach { look ->
            val type = look.type.typography()
            type.text().forEach { assertEquals(look.name, HostGrotesk, it.fontFamily) }
            // Three weights: 400 to read, 500 for captions, 600 for headlines and buttons (unslop: 400 to 600).
            assertEquals(look.name, listOf(FontWeight.SemiBold, null, null, FontWeight.SemiBold, FontWeight.Medium), type.text().map { it.fontWeight })
            assertEquals(QeftoVector, type.wordmark.fontFamily)
            if (look.themed) {
                // Each named theme keeps its display face (with its weight) for page and dialog titles.
                assertEquals(look.name, look.type.display, type.largeTitle.fontFamily)
                assertEquals(look.name, look.type.display, type.title.fontFamily)
                assertNotEquals(look.name, HostGrotesk, look.type.display)
            } else {
                // Light and Dark set their titles in it too, at 600 (Geist's were 700).
                assertEquals(HostGrotesk, type.largeTitle.fontFamily)
                assertEquals(FontWeight.SemiBold, type.largeTitle.fontWeight)
            }
            assertEquals(look.name, HostGrotesk, look.type.text)
        }
        assertEquals(ThemeType.Classic.typography(), QeftoTypography.default())
    }

    /** A TTF's tables, read by hand: enough for the weight, the glyph advances and the character map. */
    private class Ttf(file: File) {
        private val f = RandomAccessFile(file, "r")
        private val tables = HashMap<String, Long>().also { map ->
            f.seek(4); val n = f.readUnsignedShort()
            repeat(n) { i -> f.seek(12L + 16 * i); val tag = ByteArray(4).also { f.readFully(it) }.decodeToString(); f.skipBytes(4); map[tag] = f.readInt().toLong() }
        }
        val weight: Int get() { f.seek(tables.getValue("OS/2") + 4); return f.readUnsignedShort() }
        private val metrics: Int get() { f.seek(tables.getValue("hhea") + 34); return f.readUnsignedShort() }
        fun advance(glyph: Int): Int { f.seek(tables.getValue("hmtx") + 4L * minOf(glyph, metrics - 1)); return f.readUnsignedShort() }
        /** The glyph for [c], from the format 4 subtable (the BMP). */
        fun glyph(c: Char): Int {
            val cmap = tables.getValue("cmap"); f.seek(cmap + 2); val n = f.readUnsignedShort()
            var offset = -1L
            repeat(n) { i -> f.seek(cmap + 4 + 8L * i); val platform = f.readUnsignedShort(); val enc = f.readUnsignedShort(); val o = f.readInt().toLong()
                if (platform == 3 && enc == 1) offset = cmap + o }
            f.seek(offset + 6); val segs = f.readUnsignedShort() / 2
            val base = offset + 14
            fun at(table: Int, i: Int): Int { f.seek(base + table * (2L * segs) + (if (table > 0) 2 else 0) + 2L * i); return f.readUnsignedShort() }
            for (i in 0 until segs) {
                val end = at(0, i); val start = at(1, i)
                if (c.code in start..end) {
                    val delta = at(2, i).toShort().toInt(); val rangeOffset = at(3, i)
                    if (rangeOffset == 0) return (c.code + delta) and 0xFFFF
                    val address = base + 3 * (2L * segs) + 2 + 2L * i + rangeOffset + 2L * (c.code - start)
                    f.seek(address); val g = f.readUnsignedShort(); return if (g == 0) 0 else (g + delta) and 0xFFFF
                }
            }
            return 0
        }
    }

    @Test fun hostGroteskIsBundledWithItsLicence() {
        val fonts = listOf(400, 500, 600).associateWith { Ttf(File("src/main/res/font/theme_host_grotesk_$it.ttf")) }
        fonts.forEach { (w, ttf) -> assertEquals(w, ttf.weight) }
        // Tabular figures by default, and the same widths at every weight (a word never reflows with its weight).
        fonts.values.forEach { ttf -> assertEquals(1, "0123456789".map { ttf.advance(ttf.glyph(it)) }.toSet().size) }
        val sample = "Night drive · 1080p · 812 MB"
        assertEquals(1, fonts.values.map { ttf -> sample.map { ttf.advance(ttf.glyph(it)) } }.toSet().size)
        // Latin Extended: Polish, Czech, Turkish, Hungarian file names keep the face.
        "ąćęłńóśźżčřšžůğışőűçñüßåøæ€→×−•".forEach { c -> assertTrue("$c", fonts.getValue(400).glyph(c) != 0) }
        val licence = File("../licenses/ThemeFonts-OFL.txt").readText()
        assertTrue(licence.contains("- host-grotesk: Copyright 2023 The Host Grotesk Project Authors"))
        // The hub's pages: its plain Light and Dark pages (and the Watch page) load it, every theme's pages use it.
        listOf("hub.css", "watch.css").forEach { css ->
            val text = File("src/main/assets/hub/$css").readText()
            assertTrue(css, text.contains("host-grotesk.woff2") && text.contains("\"Host Grotesk\""))
            assertFalse(css, text.contains("Geist"))
        }
        assertEquals("wOF2", File("src/main/assets/hub/host-grotesk.woff2").readBytes().copyOf(4).decodeToString())
        assertTrue(File("src/main/java/dev/nostafobic/qefto/HubHttp.kt").readText().contains("\"host-grotesk.woff2\" to \"font/woff2\""))
        WebThemes.faces.values.forEach { (_, text) ->
            assertEquals(listOf("theme_host_grotesk_400", "theme_host_grotesk_500", "theme_host_grotesk_600"), text.map { it.name })
        }
        // The faces it replaced are out of the app, kept in removed_features/fonts-2.1.0 with a README (and Geist's licence).
        listOf("geist_regular", "geist_semibold", "geist_bold", "theme_archivo_400", "theme_manrope_400", "theme_dm_sans_400", "theme_rubik_400",
            "theme_outfit_400", "theme_barlow_400", "theme_jost_400", "theme_hanken_grotesk_400", "theme_figtree_400", "theme_nunito_sans_400",
            "theme_inter_400", "theme_work_sans_400", "theme_karla_400", "theme_public_sans_400").forEach {
            assertFalse(it, File("src/main/res/font/$it.ttf").exists())
            assertTrue(it, File("../removed_features/fonts-2.1.0/app/res/font/$it.ttf").exists())
        }
        assertFalse(File("src/main/assets/hub/geist.woff2").exists())
        assertTrue(File("../removed_features/fonts-2.1.0/README.md").exists() && File("../removed_features/fonts-2.1.0/Geist-OFL.txt").exists())
        // The display faces that stay.
        listOf("theme_outfit_700", "theme_rubik_900", "qefto_inlay", "qefto_vector").forEach { assertTrue(it, File("src/main/res/font/$it.ttf").exists()) }
    }

    // ---- Pictures -------------------------------------------------------------------------------------------------

    /** The real Download page in Light, Dark and four themes (docs/redesign/img/before-after-part4.jpg). */
    @Test fun downloadPages() {
        val store = GrabStore.get(compose.activity)
        var key by androidx.compose.runtime.mutableStateOf("light")
        compose.mainClock.autoAdvance = false
        compose.setContent { androidx.compose.runtime.key(key) { QeftoApp(store, Incoming(), {}, dev.nostafobic.qefto.ui.shell.Destination.Download) } }
        listOf("light", "crema", "pitlane", "dark", "tide", "cognac").forEach { look ->
            val night = look == "dark" || QeftoLooks.of(look).dark
            compose.runOnIdle {
                store.setPreferences { it.copy(theme = if (night) "dark" else "light", dayLook = if (night) "light" else look, nightLook = if (night) look else "dark") }
                key = look
            }
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            shot("design4-download-$look")
        }
        compose.runOnIdle { store.setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") } }
    }

    /** A page as the kit draws it: a title, its explanation, a card with a headline, a line, a caption and two buttons. */
    @Test fun pages() {
        QeftoStyle.set(Styles(MotionStyle.Classic, IconStyle.Qefto, BarStyle.Glass))
        val looks = listOf(QeftoLooks.Light, QeftoLooks.Crema, QeftoLooks.Pitlane, QeftoLooks.Dark, QeftoLooks.Tide, QeftoLooks.Cognac)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                looks.chunked(3).forEach { row ->
                    Row(Modifier.weight(1f)) {
                        row.forEach { look -> Box(Modifier.weight(1f).fillMaxSize()) { QeftoTheme(look = look) { Page() } } }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        shot("design4-pages")
    }

    @androidx.compose.runtime.Composable
    private fun Page() {
        Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            QeftoText("Download", style = Qefto.type.largeTitle.copy(fontSize = Qefto.type.largeTitle.fontSize * 0.6f,
                lineHeight = Qefto.type.largeTitle.lineHeight * 0.6f), color = QeftoColors.White)
            QeftoText("Paste a link, choose the quality and QEFTO saves it on this phone.", style = Qefto.type.callout, color = QeftoColors.Silver)
            SectionCard("Night drive · city lights", detail = "1080p · MP4 · 812 MB") {
                QeftoText("Lecture 07 · Linear algebra", style = Qefto.type.body)
                QeftoText("2 min ago · 1,284 files · 21.8 GB", style = Qefto.type.caption, color = QeftoColors.Muted)
                GlassButton("Download", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Primary)
                GlassButton("Paste", {}, Modifier.fillMaxWidth())
            }
        }
    }
}
