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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.HostGrotesk
import dev.nostafobic.qefto.design.LocalContentColor
import dev.nostafobic.qefto.design.OnCard
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoPalette
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.card
import dev.nostafobic.qefto.design.mark
import dev.nostafobic.qefto.design.onCard
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
 * 2.1.0 rc3 list, part 7 (the owner, 2026-12-19: "as the day themes has 6 themes now, you don't need to add 7 night
 * theme, only add these … you name them"; N-339). rc19's seven night themes went (removed_features/night-themes-2.1.0/,
 * a phone wearing one opens in Dark with Dark's icon); the owner's five sets came as Orchid, Cobalt, Espresso, Radar and
 * Jade, so night has six like the day. Each is three exact colours: the page (60 %), cards and others (30 %) and the
 * buttons (10 %). The cards are light on a dark or deep page, so what's drawn on a card takes the cards' own colours
 * ([QeftoPalette.cards], [OnCard]), and a bold fill that doesn't stand 3:1 from what's under it was edged (Q8 A; since
 * the owner's rc5 list, item 4, nothing is edged and [QeftoPalette.accentEdge] only picks the readable mark).
 * Pictures: rc3list7-<theme>-<page>.png, rc3list7-intro-<theme>.png, rc3list7-gallery.png, rc3list7-card-<theme>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List7Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val added = listOf("orchid", "cobalt", "espresso", "radar", "jade")
    private val retired = listOf("obsidian", "velvet", "tide", "aurora", "indigo", "cognac", "slate")

    /** The owner's sets, as sent: page, cards and others, buttons. */
    private val owners = mapOf(
        "orchid" to Triple(0xFF2D1238, 0xFFE6D9F7, 0xFFB0FF1A), "cobalt" to Triple(0xFF0130D8, 0xFFEAF1FF, 0xFFFF2E86),
        "espresso" to Triple(0xFF3A1D12, 0xFFF3E4D0, 0xFF19D3E6), "radar" to Triple(0xFF111A2B, 0xFF9AA4B2, 0xFF3DFF8B),
        "jade" to Triple(0xFF0F5B4A, 0xFFF3EAD8, 0xFFFFD60A))

    @After fun reset() {
        GrabStore.get(context).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
    }

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
        return maxOf(x, y) / minOf(x, y)
    }

    private fun worst(c: Color, a: Color, b: Color) = minOf(contrast(c, a), contrast(c, b))

    // ---- The set ----------------------------------------------------------------------------------------------------

    @Test fun dayAndNightHaveSixEach() {
        assertEquals(listOf("light", "linen", "matcha", "zest", "murano", "pitlane"), QeftoLooks.light.map { it.key })
        assertEquals(listOf("dark") + added, QeftoLooks.dark.map { it.key })
        assertEquals(listOf("Orchid", "Cobalt", "Espresso", "Radar", "Jade"), added.map { QeftoLooks.of(it).name })
        added.forEach { key ->
            val look = QeftoLooks.of(key)
            assertEquals(key, look.key)
            assertTrue("$key is a night theme", look.dark)
            assertTrue("$key has its own title face", look.themed)
            assertEquals("$key's cards are solid blocks", SurfaceKind.Flat, look.surface)
            // The rc5 list (Q3, N-345): rc22's night tile again (part 2 had taken it away).
            assertEquals("$key has rc22's texture", R.raw.texture_linen_night, Textures.of(key)?.res)
            assertNotNull("$key has an app icon", AppIcons.marks[key])
            assertTrue("$key has its hub web fonts", WebThemes.faces.containsKey(look.type))
            assertEquals("$key has its own opening", key, IntroStyle.of(look).name.lowercase())
            assertEquals("$key's text is Host Grotesk", HostGrotesk, look.type.text)
        }
        // A title face of its own: no other theme's.
        added.map { QeftoLooks.of(it) }.forEach { look ->
            QeftoLooks.all.filter { it.key != look.key && it.themed }.forEach { other -> assertTrue("${look.name} vs ${other.name}", look.type.display != other.type.display) }
        }
    }

    @Test fun theOwnersExactColours() {
        owners.forEach { (key, colours) ->
            val look = QeftoLooks.of(key)
            val p = look.palette
            val (page, cards, bold) = colours.toList().map { Color(it) }.let { Triple(it[0], it[1], it[2]) }
            assertEquals("$key page", page, p.background)
            assertEquals("$key cards", cards, p.surface)
            val c = p.cards!!
            assertEquals("$key cards' own", cards, c.surface)
            assertEquals("$key cards' background", cards, c.background)
            assertEquals("$key buttons", bold, p.accent)
            assertEquals("$key buttons on cards", bold, c.accent)
            assertEquals("$key gallery colours", listOf(page, cards, bold), look.swatches.map { it.second })
            assertFalse("$key page is dark", c.dark)
        }
    }

    @Test fun eachSetReadsOnItsPageAndItsCards() {
        added.map { QeftoLooks.of(it) }.forEach { look ->
            val p = look.palette
            val c = p.cards!!
            val n = look.name
            // The page: light words, 7:1 or better for the main ones; the quieter ones 4.5:1, also on the page's wells.
            assertTrue("$n words on the page", worst(p.ink, p.background, p.well) >= 7f)
            listOf("secondary" to p.secondary, "helper" to p.muted, "success" to p.success, "error" to p.fault, "caution" to p.caution).forEach { (what, col) ->
                assertTrue("$n $what on the page ${worst(col, p.background, p.well)}", worst(col, p.background, p.well) >= 4.5f)
            }
            assertTrue("$n control outline on the page", worst(p.faint, p.background, p.well) >= 3f)
            assertTrue("$n titles are the words' colour", p.title == p.ink)
            assertTrue("$n hero words", contrast(p.onHero, p.hero) >= 4.5f)
            // The cards: dark words in a deep shade of the page's hue, 7:1 or better (Radar's steel card allows 7.8:1).
            assertTrue("$n words on the cards ${worst(c.ink, c.surface, c.well)}", worst(c.ink, c.surface, c.well) >= 7f)
            listOf("secondary" to c.secondary, "helper" to c.muted, "success" to c.success, "error" to c.fault, "caution" to c.caution).forEach { (what, col) ->
                assertTrue("$n $what on the cards ${worst(col, c.surface, c.well)}", worst(col, c.surface, c.well) >= 4.5f)
            }
            assertTrue("$n control outline on the cards", worst(c.faint, c.surface, c.well) >= 3f)
            assertTrue("$n marks on the cards", worst(c.blue, c.surface, c.well) >= 3f)
            assertTrue("$n marks on the page", worst(p.blue, p.background, p.well) >= 3f)
            assertTrue("$n the cards stand off the page", contrast(c.surface, p.background) >= 3f)
            // The buttons: their words 4.5:1 on the bold colour, the same on page and card.
            assertTrue("$n button words", contrast(p.onAccent, p.accent) >= 4.5f)
            assertEquals("$n button words on cards", p.onAccent, c.onAccent)
            // Q8 A: flagged exactly where the bold fill alone doesn't stand 3:1 (no longer drawn as an edge since the rc5
            // list, item 4; the flag still picks the readable mark), in a colour that does.
            for ((where, palette, under) in listOf(Triple("page", p, p.background), Triple("cards", c, c.surface))) {
                val needs = contrast(palette.accent, under) < 3f
                assertEquals("$n edge on the $where", needs, palette.accentEdge != null)
                palette.accentEdge?.let { assertTrue("$n edge reads on the $where", contrast(it, under) >= 3f) }
                assertEquals("$n a progress fill on the $where", if (needs) palette.blue else palette.accent, palette.mark)
            }
            assertNull("$n the cards have no cards of their own", c.cards)
        }
        // The owner's sets on light cards: four need the edge there (Cobalt's pink reads 3.09:1 on ice), only Cobalt's on
        // its page (pink on blue, 2.48:1).
        assertEquals(listOf("orchid", "espresso", "radar", "jade"), added.filter { QeftoLooks.of(it).palette.cards!!.accentEdge != null })
        assertEquals(listOf("cobalt"), added.filter { QeftoLooks.of(it).palette.accentEdge != null })
    }

    @Test fun aColourOfThePageBecomesTheSameRoleOnItsCards() {
        val p = QeftoLooks.Orchid.palette
        val c = p.cards!!
        assertEquals(c.ink, p.onCard(p.ink))
        assertEquals(c.muted, p.onCard(p.muted))
        assertEquals(c.fault, p.onCard(p.fault))
        // The bold colour as a mark: the cards' shade that reads.
        assertEquals(c.blue, p.onCard(p.accent))
        // Not a role: as it is. And in a theme without light cards nothing changes.
        assertEquals(Color(0xFF123456), p.onCard(Color(0xFF123456)))
        val light = QeftoLooks.Light.palette
        assertEquals(light.ink, light.onCard(light.ink))
        assertSame(light, light.card)
        assertSame(c, p.card)
        QeftoLooks.all.filter { it.key !in added }.forEach { assertNull("${it.name} has one palette", it.palette.cards) }
    }

    @Test fun onCardSwapsTheColoursInsideACardOnly() {
        var outside: Pair<QeftoPalette, Color>? = null
        var inside: Pair<QeftoPalette, Color>? = null
        var twice: QeftoPalette? = null
        var plain: Pair<QeftoPalette, QeftoPalette>? = null
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Orchid) {
                outside = Qefto.palette to LocalContentColor.current
                OnCard {
                    inside = Qefto.palette to LocalContentColor.current
                    OnCard { twice = Qefto.palette }
                }
            }
            QeftoTheme(look = QeftoLooks.Linen) {
                val before = Qefto.palette
                OnCard { plain = before to Qefto.palette }
            }
        }
        compose.waitForIdle()
        val p = QeftoLooks.Orchid.palette
        assertEquals(p to p.ink, outside)
        assertEquals(p.cards!! to p.cards!!.ink, inside)
        assertSame("a card inside a card keeps the card's colours", p.cards, twice)
        assertEquals("no light cards: nothing changes", plain!!.first, plain!!.second)
    }

    // ---- The retired seven ------------------------------------------------------------------------------------------

    @Test fun theRetiredNightThemesOpenAsDarkAndTheirIconsMoveOn() {
        val pm = context.packageManager
        (retired + listOf("kiln", "voltage", "modena", "grove", "fizz")).forEach { old ->
            assertEquals(old, QeftoLooks.Dark, QeftoLooks.of(old))
            assertEquals(old, "dark", QeftoLooks.kept(old, "light"))
            assertFalse("$old is gone", QeftoLooks.all.any { it.key == old })
            assertFalse("$old has no icon", old in AppIcons.keys || old in AppIcons.tiles || old in AppIcons.marks)
            assertEquals("$old's opening is Dark's", IntroStyle.Dark, IntroStyle.of(QeftoLooks.of(old)))
        }
        retired.forEach { old ->
            assertEquals("$old's icon is gone", 0, context.resources.getIdentifier("ic_qefto_$old", "mipmap", context.packageName))
            // Its launcher entry stays in the manifest, off, with Dark's icon, so a phone wearing it keeps QEFTO.
            val alias = ComponentName(context, "dev.nostafobic.qefto.Icon" + old.replaceFirstChar(Char::uppercase))
            val info = pm.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS)
            assertFalse("$old's entry is off", info.enabled)
            assertEquals("$old's entry shows Dark's icon", R.mipmap.ic_qefto_dark, info.icon)
        }
        // A phone that wore the Velvet icon: the next start shows Dark's and turns Velvet's entry off.
        val velvet = ComponentName(context, "dev.nostafobic.qefto.IconVelvet")
        pm.setComponentEnabledSetting(ComponentName(context, AppIcons.alias(AppIcons.DEFAULT)), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(velvet, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        AppIcons.moveOffRetired(context)
        assertEquals("dark", AppIcons.current(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(velvet))
        // The new themes' icons are there, off until chosen, and can be put on.
        added.forEach { key ->
            val alias = ComponentName(context, AppIcons.alias(key))
            assertEquals(key, false, pm.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS).enabled)
        }
        AppIcons.apply(context, "jade")
        assertEquals("jade", AppIcons.current(context))
        AppIcons.apply(context, AppIcons.DEFAULT)
    }

    @Test fun theFacesAreBundledAndTheRetiredOnesKept() {
        val faces = mapOf("orchid" to "theme_syne_700", "cobalt" to "theme_unbounded_600", "espresso" to "theme_epilogue_800",
            "radar" to "theme_overpass_800", "jade" to "theme_lexend_700")
        faces.forEach { (key, face) ->
            val (display, text) = WebThemes.faces.getValue(QeftoLooks.of(key).type)
            assertEquals(key, listOf(face), display.map { it.name })
            (display + text).forEach { f -> context.resources.openRawResource(f.res).use { assertTrue(f.name, it.read() >= 0) } }
        }
        listOf("theme_quicksand_700", "theme_plus_jakarta_sans_800").forEach {
            assertFalse(it, File("src/main/res/font/$it.ttf").exists())
            assertTrue(it, File("../removed_features/night-themes-2.1.0/app/res/font/$it.ttf").exists())
        }
        assertTrue(File("../removed_features/night-themes-2.1.0/README.md").exists())
        val licence = File("../licenses/ThemeFonts-OFL.txt").readText()
        listOf("syne", "unbounded", "epilogue", "overpass", "lexend", "quicksand", "plus-jakarta-sans").forEach { assertTrue(it, licence.contains("- $it:")) }
        assertTrue(licence.contains("removed_features/night-themes-2.1.0/"))
    }

    // ---- The hub's pages ---------------------------------------------------------------------------------------------

    @Test fun theHubsCardsTakeTheCardsColours() {
        val rules = "body{}"
        val orchid = WebThemes.css(QeftoLooks.Orchid, rules)
        val c = QeftoLooks.Orchid.palette.cards!!
        assertTrue(orchid.contains("--ground:#2d1238")); assertTrue(orchid.contains("--card:#e6d9f7")); assertTrue(orchid.contains("--accent:#b0ff1a"))
        assertTrue("the cards' words inside the cards", orchid.contains(WebThemes.CARD_ELEMENTS + "{--ink:#2d1238"))
        assertTrue(orchid.contains("--well:#%06x".format(c.well.toArgb() and 0xFFFFFF)))
        // The owner's rc5 list (item 4): no edge round the bold buttons, on the cards (Orchid's were edged) or on the
        // page (Cobalt's were); themed.css draws their border in the bold colour itself.
        assertFalse("no edge on the cards", orchid.contains("border-color"))
        val cobalt = WebThemes.css(QeftoLooks.Cobalt, rules)
        assertFalse("no edge on the page", cobalt.contains("border-color"))
        assertFalse(cobalt.contains(".glass .button.primary"))
        // Themes with one palette: no card rules.
        listOf(QeftoLooks.Zest, QeftoLooks.Linen).forEach { assertFalse(it.name, WebThemes.css(it, rules).contains(WebThemes.CARD_ELEMENTS)) }
    }

    // ---- Pictures ----------------------------------------------------------------------------------------------------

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

    private fun count(bitmap: Bitmap, color: Int, step: Int = 3, from: Int = 0, to: Int = bitmap.height): Int {
        var n = 0
        for (y in from until to step step) for (x in 0 until bitmap.width step step) if (near(bitmap.getPixel(x, y), color)) n++
        return n
    }

    @Test fun eachOpeningEndsOnItsIcon() {
        var look by mutableStateOf(QeftoLooks.of("orchid"))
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
            }, "rc3list7-intro-$name")
            // Settled: the icon's tile and mark colours are both on screen (tools/logo/icons.py).
            val settled = frames.last()
            val tile = context.getColor(AppIcons.tiles.getValue(name))
            val p = QeftoLooks.of(name).palette
            val mark = (if (name == "radar") p.accent else p.background).toArgb()
            // Above the name only: the page around the tile can be the mark's colour (Cobalt's, Jade's, Orchid's).
            val top = (settled.height * 0.47f).toInt()
            assertTrue("$name: its tile colour (${count(settled, tile, to = top)})", count(settled, tile, to = top) > 900)
            val tileBox = count(settled, tile, to = top)
            assertTrue("$name: its mark colour inside (${count(settled, mark, to = top)})", count(settled, mark, to = top) > 600 || tileBox > 900)
            compose.mainClock.advanceTimeBy(600)
        }
    }

    @Test fun theGalleryByNight() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Orchid) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(16.dp)) {
                    ThemeGallery(GrabStore.get(compose.activity), Preferences(dayLook = "linen", nightLook = "orchid"))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        save(shoot(), "rc3list7-gallery")
        added.forEach { key -> assertTrue(key, compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(QeftoLooks.of(key).name, substring = true))
            .fetchSemanticsNodes().isNotEmpty()) }
    }

    /** A section card on the page: the owner's card colour, solid (not mixed with the page), and its words the cards'. */
    @Test fun aCardIsTheOwnersColourWithTheCardsWords() {
        var name by mutableStateOf("orchid")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(24.dp)) {
                        Box(Modifier.testTag("card")) {
                            SectionCard("Storage", detail = "Downloads / QEFTO") {
                                QeftoText("WWWWWWWW", style = Qefto.type.largeTitle)
                            }
                        }
                        QeftoText("WWWWWWWW", Modifier.testTag("page").padding(top = 24.dp), style = Qefto.type.largeTitle)
                    }
                }
            }
        }
        for (key in added) {
            compose.runOnIdle { name = key }
            repeat(3) { compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
            val b = shoot()
            save(b, "rc3list7-card-$key")
            val p = QeftoLooks.of(key).palette
            val c = p.cards!!
            val box = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
            // Below its top sheen, at its right end (no words there): the owner's card colour.
            val fill = b.getPixel((box.right - 10f).toInt(), (box.top + box.height * 0.6f).toInt())
            assertTrue("$key: the card is ${Integer.toHexString(c.surface.toArgb())}, not mixed with the page (${Integer.toHexString(fill)})",
                near(fill, c.surface.toArgb(), 4))
            // The words on it are the cards' ink, none the page's.
            val inside = countIn(b, box, c.ink.toArgb())
            assertTrue("$key: the cards' words on the card ($inside)", inside > 200)
            // (Below its lit top half and inside its edge: the sheen and the lit edge are near-white too.)
            val body = androidx.compose.ui.geometry.Rect(box.left + 12f, box.top + box.height * 0.5f, box.right - 12f, box.bottom - 12f)
            // (Where the page's words are about the card's own colour, Cobalt's ice white, there's nothing to tell apart.)
            if (contrast(p.ink, c.surface) > 1.3f) assertEquals("$key: no page words on the card", 0, countIn(b, body, p.ink.toArgb(), by = 8))
            // On the page beside it, the page's words.
            val page = compose.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
            assertTrue("$key: the page's words on the page", countIn(b, page, p.ink.toArgb()) > 200)
        }
    }

    private fun countIn(b: Bitmap, r: androidx.compose.ui.geometry.Rect, color: Int, by: Int = 14): Int {
        var n = 0
        for (y in r.top.toInt().coerceAtLeast(0) until r.bottom.toInt().coerceAtMost(b.height) step 2)
            for (x in r.left.toInt().coerceAtLeast(0) until r.right.toInt().coerceAtMost(b.width) step 2) if (near(b.getPixel(x, y), color, by)) n++
        return n
    }

    /** The real screens in each set (pictures to look at): a few pages of each side, You's cards and the Cloud's home. */
    @Test fun theScreensInEachSet() {
        val store = GrabStore.get(context)
        var dest by mutableStateOf(Destination.Download)
        var look by mutableStateOf(added.first())
        compose.mainClock.autoAdvance = false
        compose.setContent { key(look, dest) { QeftoApp(store, Incoming(), {}, dest) } }
        val pages = listOf(Destination.Download, Destination.MediaSettings, Destination.HubBroadcast, Destination.FilesSettings, Destination.FilesApps)
        for (t in added) for (d in pages) {
            compose.runOnIdle {
                store.setPreferences { it.copy(theme = "dark", dayLook = "light", nightLook = t) }
                look = t; dest = d
            }
            repeat(3) { compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
            val b = shoot()
            // The page is the owner's page colour (the left edge, half way down), under its weave since the rc5 list
            // (Q3): between the weave's darkest shade and lightest light of that colour.
            val page = QeftoLooks.of(t).palette.background.toArgb()
            val weave = Textures.of(t)!!
            val pixel = b.getPixel(4, b.height / 2)
            for (shift in listOf(16, 8, 0)) {
                val c = (pixel shr shift) and 255; val o = (page shr shift) and 255
                assertTrue("$t ${d.route}: the page (${Integer.toHexString(pixel)} over ${Integer.toHexString(page)})",
                    c >= o * (1 - weave.shade) - 3 && c <= o * (1 - weave.light) + 255 * weave.light + 3)
            }
            save(b, "rc3list7-$t-${d.route}")
        }
    }

    @Test fun youAndTheCloudHomeInEachSet() {
        val store = GrabStore.get(context)
        var look by mutableStateOf(added.first())
        var cloud by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val prefs by store.settings.collectAsState()
            key(look, cloud) {
                QeftoTheme(look = QeftoLooks.of(look)) {
                    if (cloud) Column(Modifier.fillMaxSize().background(Qefto.palette.background)) {
                        CloudHomeContent("@you", 497, 12, "21.8 GB", mapOf("photos" to (339 to 327_000_000L), "videos" to (58 to 10_000_000_000L),
                            "audio" to (24 to 482_000_000L), "documents" to (76 to 11_000_000_000L)), emptyList(), {}, {}, {}, {})
                    } else Column(Modifier.fillMaxSize().background(Qefto.palette.background).verticalScroll(rememberScrollState()).padding(16.dp)) {
                        YouCards(store, prefs, null, null, Side.Media, {}, {}, {}, {}, {})
                    }
                }
            }
        }
        for (t in added) for (c in listOf(false, true)) {
            compose.runOnIdle { look = t; cloud = c }
            repeat(3) { compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
            save(shoot(), "rc3list7-$t-${if (c) "cloud-home" else "you"}")
        }
    }
}
