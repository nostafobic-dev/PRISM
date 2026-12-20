package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.GlassTabBar
import dev.nostafobic.qefto.design.Oklab
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoPalette
import dev.nostafobic.qefto.design.QeftoSpinner
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.videoAccent
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * rc25 (the owner's rc22 batch, › rc25 plan): the theme's colour on video instead of white (the buffering mark, the
 * Continue watching bar), no buzz and no moving picture when the app is composed behind the opening, the glass bar's
 * icons never smaller or turned on quick tab changes, and Matcha, Zest, Murano and Pitlane recoloured from
 * docs/redesign/theme-roles.json. Pictures: app/build/screenshots/rc25-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc25Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun near(pixel: Int, color: Color, by: Int = 24): Boolean {
        val c = color.toArgb()
        return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(c)) < by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(c)) < by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(c)) < by
    }

    private fun hue(c: Color) = Oklab.of(c).let { (_, a, b) -> Math.toDegrees(kotlin.math.atan2(b, a)) }

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    // --- 1. The theme's colour on video ---------------------------------------------------------------------------

    @Test fun everyThemesVideoColourReadsOnDarkAndKeepsItsHue() {
        for (look in QeftoLooks.all) {
            val p = look.palette
            val c = videoAccent(p)
            assertTrue("${look.name}: reads over a dark picture (${c.luminance()})", c.luminance() >= 0.2f)
            if (Oklab.chroma(p.accent) >= 0.05) {
                assertNotEquals("${look.name}: its colour, not white", Color.White, c)
                val turn = abs(((hue(c) - hue(p.accent)) + 540) % 360 - 180)
                assertTrue("${look.name}: the accent's hue kept (turned ${"%.1f".format(turn)}°)", turn < 8)
            }
        }
        // The owner's example: Pitlane's buffering mark is violet, not white.
        val pitlane = videoAccent(QeftoLooks.Pitlane.palette)
        assertTrue("Pitlane's is violet: $pitlane", pitlane.blue > pitlane.red && pitlane.red > pitlane.green)
        // Bright accents are used as they are; Light's black still gives its blue.
        assertEquals(QeftoLooks.Radar.palette.accent, videoAccent(QeftoLooks.Radar.palette))
        assertEquals(QeftoLooks.Light.palette.blue, videoAccent(QeftoLooks.Light.palette))
    }

    @Test fun pitlanesBufferingMarkAndWatchedBarAreViolet() {
        val look = QeftoLooks.Pitlane
        val violet = videoAccent(look.palette)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = look) {
                Box(Modifier.fillMaxSize().background(Color(0xFF14161C)), contentAlignment = Alignment.Center) {
                    QeftoSpinner(size = 160.dp)
                }
            }
        }
        compose.mainClock.advanceTimeBy(400)
        val shot = frame()
        save(Bitmap.createBitmap(shot, shot.width / 2 - 300, shot.height / 2 - 300, 600, 600), "rc25-spinner-pitlane")
        var lit = 0; var white = 0
        for (y in shot.height / 2 - 260 until shot.height / 2 + 260 step 2) for (x in shot.width / 2 - 260 until shot.width / 2 + 260 step 2) {
            val px = shot.getPixel(x, y)
            if (near(px, violet, 40)) lit++
            if (android.graphics.Color.red(px) > 225 && android.graphics.Color.green(px) > 225 && android.graphics.Color.blue(px) > 225) white++
        }
        assertTrue("the mark lights violet ($lit)", lit > 200)
        assertEquals("nothing white in the mark", 0, white)
    }

    @Test fun continueWatchingBarIsTheThemesColourInEveryTheme() {
        PlaybackMemory.reload()
        fun item(n: Int, name: String) = LibraryItem(android.net.Uri.parse("content://media/external/video/$n"), name, "video/mp4", 900_000_000, 0, "", 1920, 1080, 6_000_000)
        val items = listOf(item(1, "John Wick Chapter 2.mkv"), item(2, "The Amazing Spider-Man.mkv"))
        PlaybackMemory.savePosition(context, PlaybackMemory.key(items[0].name), items[0].name, "", 2_400_000, 6_000_000, true)
        Thread.sleep(5)
        PlaybackMemory.savePosition(context, PlaybackMemory.key(items[1].name), items[1].name, "", 1_011_000, 6_000_000, true)
        val going = continuing(context, items)
        var look by mutableStateOf(QeftoLooks.Pitlane)
        compose.setContent {
            key(look.key) {
                QeftoTheme(look = look) {
                    Column(Modifier.fillMaxSize().background(dev.nostafobic.qefto.design.QeftoColors.Background).padding(16.dp)) { ContinueWatching(going) {} }
                }
            }
        }
        // A sheet of every theme: the watched bar under each card, and the buffering mark over a dark picture.
        val rows = ArrayList<Bitmap>()
        for (l in QeftoLooks.all) {
            compose.runOnIdle { look = l }
            compose.waitForIdle()
            val shot = frame()
            val bar = videoAccent(l.palette)
            var n = 0
            for (y in 0 until shot.height / 2) for (x in 0 until shot.width step 2) if (near(shot.getPixel(x, y), bar, 20)) n++
            assertTrue("${l.name}: the watched bars in its colour ($n)", n > 40)
            rows += Bitmap.createBitmap(shot, 0, 0, shot.width, (shot.height * 0.3f).toInt())
        }
        val sheet = Bitmap.createBitmap(rows[0].width * 4, rows[0].height * 4, Bitmap.Config.ARGB_8888)
        Canvas(sheet).apply { rows.forEachIndexed { i, b -> drawBitmap(b, (i % 4) * b.width.toFloat(), (i / 4) * b.height.toFloat(), null) } }
        save(Bitmap.createScaledBitmap(sheet, sheet.width / 2, sheet.height / 2, true), "rc25-continue-watching")
    }

    @Test fun theBufferingMarkInEveryTheme() {
        var look by mutableStateOf(QeftoLooks.Light)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(look.key) {
                QeftoTheme(look = look) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF1B1F27)), contentAlignment = Alignment.Center) { QeftoSpinner(size = 120.dp) }
                }
            }
        }
        val cells = ArrayList<Bitmap>()
        for (l in QeftoLooks.all) {
            compose.runOnIdle { look = l }
            compose.mainClock.advanceTimeBy(500)
            val shot = frame()
            cells += Bitmap.createBitmap(shot, shot.width / 2 - 220, shot.height / 2 - 220, 440, 440)
        }
        val sheet = Bitmap.createBitmap(440 * 8, 440 * 2, Bitmap.Config.ARGB_8888)
        Canvas(sheet).apply { cells.forEachIndexed { i, b -> drawBitmap(b, (i % 8) * 440f, (i / 8) * 440f, null) } }
        save(Bitmap.createScaledBitmap(sheet, sheet.width / 2, sheet.height / 2, true), "rc25-spinner-themes")
    }

    // --- 2. The opening's end -------------------------------------------------------------------------------------

    @Test fun theAppsFirstFramesBuzzNothing() {
        val heard = ArrayList<Int>()
        QeftoHaptics.heard = { heard += it }
        try {
            compose.setContent { QeftoApp(GrabStore.get(context), Incoming(), {}, Destination.Download) }
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            assertEquals("no buzz without a touch (the closed sides menu ticked 'landed')", emptyList<Int>(), heard)
        } finally { QeftoHaptics.heard = null }
    }

    @Test fun theAppIsComposedOnlyWhenEveryOpeningHoldsStill() {
        var look by mutableStateOf(QeftoLooks.Light)
        var prepared = 0
        var finished = 0
        val moved = ArrayList<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent { key(look.key) { QeftoIntro(look, { prepared++ }, { finished++ }) } }
        QeftoLooks.all.forEachIndexed { n, l ->
            compose.runOnIdle { look = l }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_300)
            assertEquals("${l.name}: not yet at 1.3 s (it was 1.2 s, mid-move)", n, prepared)
            compose.mainClock.advanceTimeBy(IntroTimeline.STILL - 1_300 + 20)
            val still = frame()
            assertEquals("${l.name}: composed at ${IntroTimeline.STILL} ms", n + 1, prepared)
            compose.mainClock.advanceTimeBy(IntroTimeline.FINISH - IntroTimeline.STILL - 40)
            val later = frame()
            // Seen at an eighth of the size: the name's last letters still ease in by less than a pixel, which a
            // skipped frame can't show; anything that moves visibly would.
            val a = Bitmap.createScaledBitmap(still, still.width / 8, still.height / 8, true)
            val b = Bitmap.createScaledBitmap(later, later.width / 8, later.height / 8, true)
            var most = 0
            for (y in 0 until a.height) for (x in 0 until a.width) {
                val p = a.getPixel(x, y); val q = b.getPixel(x, y)
                most = maxOf(most, abs(android.graphics.Color.red(p) - android.graphics.Color.red(q)),
                    abs(android.graphics.Color.green(p) - android.graphics.Color.green(q)), abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(q)))
            }
            if (most > 12) { moved += "${l.name} by $most"; save(still, "rc25-opening-moved-${l.key}-a"); save(later, "rc25-opening-moved-${l.key}-b") }
            compose.mainClock.advanceTimeBy(800)
            compose.waitForIdle()
            assertEquals("${l.name}: hands over once", n + 1, finished)
        }
        assertEquals("the picture holds still while the app is composed", emptyList<String>(), moved)
    }

    // --- 4. The glass bar's lit icon ----------------------------------------------------------------------------

    @Test fun onQuickTabChangesNoIconGetsSmallerOrTurnsAndNoTabIsSqueezed() {
        // Two changes 120 ms apart (Hub → Share → Broadcast), as quick swipes make, in Pitlane with Playful motion (the
        // deepest old dip: 60 %, turned 16°). Every icon drawn in one green whatever its tint, so the lit one can be
        // measured on the pill or off it.
        val green = Color(0xFF00C853)
        val base = QeftoLooks.of("pitlane")
        val look = base.copy(palette = base.palette.copy(muted = green, onAccent = green), motion = dev.nostafobic.qefto.design.MotionKind.Playful)
        val tabs = listOf(GlassTab("hub", "Hub", R.drawable.ic_hub), GlassTab("share", "Share", R.drawable.ic_share),
            GlassTab("broadcast", "Broadcast", R.drawable.ic_cast), GlassTab("settings", "Settings", R.drawable.ic_settings))
        var selected by mutableStateOf("hub")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = look) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    GlassTabBar(tabs, selected, {}, Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth())
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val density = context.resources.displayMetrics.density
        fun box(name: String) = compose.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot
        // The green drawn in the tab's first 45 dp (its padding, the icon and a little room), as a box: width, height.
        fun icon(bitmap: Bitmap, tab: androidx.compose.ui.geometry.Rect): Pair<Int, Int> {
            var l = Int.MAX_VALUE; var r = -1; var t = Int.MAX_VALUE; var b = -1
            for (y in tab.top.toInt() until tab.bottom.toInt()) for (x in tab.left.toInt() until minOf(bitmap.width, (tab.left + 45 * density).toInt())) {
                val p = bitmap.getPixel(x, y)
                val g = android.graphics.Color.green(p)
                if (g - maxOf(android.graphics.Color.red(p), android.graphics.Color.blue(p)) > 60) { l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y) }
            }
            return (r - l + 1) to (b - t + 1)
        }
        val rest = icon(frame(), box("Broadcast"))
        assertTrue("the quiet Broadcast icon is drawn (${rest.first} px)", rest.first > 50)
        val shots = ArrayList<Bitmap>()
        fun check(at: String) {
            val bitmap = frame()
            for (name in listOf("Hub", "Share", "Broadcast", "Settings")) {
                val width = box(name).width / density
                assertTrue("$at: $name is $width dp wide", width >= 49.5f)
            }
            val (w, h) = icon(bitmap, box("Broadcast"))
            assertTrue("$at: Broadcast's icon is $w×$h px, at rest ${rest.first}×${rest.second}", w >= rest.first - 3 && h >= rest.second - 3)
            val bar = box("Hub").let { (it.top - 12 * density).toInt() to (it.bottom + 12 * density).toInt() }
            shots += Bitmap.createBitmap(bitmap, 0, bar.first, bitmap.width, bar.second - bar.first)
        }
        compose.runOnIdle { selected = "share" }
        repeat(3) { compose.mainClock.advanceTimeBy(40); check("share +${(it + 1) * 40} ms") }
        compose.runOnIdle { selected = "broadcast" }
        repeat(16) { compose.mainClock.advanceTimeBy(32); check("broadcast +${(it + 1) * 32} ms") }
        val strip = Bitmap.createBitmap(shots[0].width, shots.sumOf { it.height }, Bitmap.Config.ARGB_8888)
        Canvas(strip).apply { var y = 0f; for (s in shots) { drawBitmap(s, 0f, y, null); y += s.height } }
        save(strip, "rc25-tab-quick-changes")
    }

    // --- 5. Matcha, Zest, Murano and Pitlane ----------------------------------------------------------------------

    @Test fun theFourHardToReadThemesTakeTheGeneratedRoles() {
        val json = org.json.JSONObject(File("../docs/redesign/theme-roles.json").readText())
        fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)
        for (look in listOf(QeftoLooks.Matcha, QeftoLooks.Zest, QeftoLooks.Murano, QeftoLooks.Pitlane)) {
            val roles = json.getJSONObject(look.key).getJSONObject("roles")
            val p: QeftoPalette = look.palette
            for ((role, colour) in listOf("bgPage" to p.background, "bgCard" to p.surface, "bgCardMuted" to p.well, "borderSubtle" to p.line,
                "textPrimary" to p.ink, "textSecondary" to p.secondary, "textTertiary" to p.muted, "borderControl" to p.faint,
                "accent" to p.accent, "onAccent" to p.onAccent)) {
                assertEquals("${look.name} $role", roles.getString(role), hex(colour))
            }
            for ((where, back) in listOf("page" to p.background, "card" to p.surface, "well" to p.well)) {
                for ((what, text) in listOf("text" to p.ink, "secondary" to p.secondary, "helper text" to p.muted, "title" to p.title))
                    assertTrue("${look.name}: $what on its $where ${contrast(text, back)}", contrast(text, back) >= 4.5)
                assertTrue("${look.name}: accent on its $where ${contrast(p.accent, back)}", contrast(p.accent, back) >= 3.0)
                assertTrue("${look.name}: control outline on its $where ${contrast(p.faint, back)}", contrast(p.faint, back) >= 3.0)
            }
            assertTrue("${look.name}: words on the accent", contrast(p.onAccent, p.accent) >= 4.5)
        }
    }
}
