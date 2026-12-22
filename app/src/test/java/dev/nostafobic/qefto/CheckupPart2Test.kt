package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.EffectLevel
import dev.nostafobic.qefto.design.Effects
import dev.nostafobic.qefto.design.FullEdgeBlur
import dev.nostafobic.qefto.design.FullSoftBlur
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.LoadedTexture
import dev.nostafobic.qefto.design.OneEdgeBlur
import dev.nostafobic.qefto.design.OneSoftBlur
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoEffects
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.drawTexture
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.rememberTexture
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LocalPagePadding
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
import org.junit.After
import org.junit.Assert.assertEquals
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
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.random.Random

/**
 * The checkup's part 2 (N-364, N-366; docs/redesign/CHECKUP-2.1.0.md): one blur at Balanced, one texture as big as the
 * screen draws it, a photo grid grouped by day once. Where Auto starts: EffectQualityTest. Pictures:
 * app/build/screenshots/checkup2-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi")
class CheckupPart2Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val density get() = context.resources.displayMetrics.density
    private val zone: TimeZone = TimeZone.getDefault()

    @After fun reset() {
        QeftoEffects.set(EffectLevel.High)
        TimeZone.setDefault(zone)
    }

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

    private fun lum(c: Int) = ((c shr 16) and 255) * 0.299 + ((c shr 8) and 255) * 0.587 + (c and 255) * 0.114

    /** How much fine detail an area holds: each pixel's distance from its neighbours' average. */
    private fun detail(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        fun at(x: Int, y: Int) = lum(b.getPixel(x, y))
        for (y in top + 3 until bottom - 3 step 2) for (x in left + 3 until right - 3 step 2) {
            sum += abs(at(x, y) - (at(x - 3, y) + at(x + 3, y) + at(x, y - 3) + at(x, y + 3)) / 4); n++
        }
        return sum / n
    }

    /** The mean difference between two pictures' rows [top] until [bottom], 0–255. */
    private fun apart(a: Bitmap, b: Bitmap, top: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        for (y in top until bottom step 2) for (x in 0 until a.width step 2) { sum += abs(lum(a.getPixel(x, y)) - lum(b.getPixel(x, y))); n++ }
        return sum / n
    }

    // C1: one blur at Balanced.

    private var look by mutableStateOf("light")
    private var pageScroll: ScrollState? = null
    private var pageShown = false

    /** A Cloud page of cards in [key] at [level], scrolled up by [by] px. */
    private fun page(key: String, level: EffectLevel, by: Int, name: String? = null): Bitmap {
        Textures.load(context.applicationContext, key)
        QeftoEffects.set(level)
        compose.mainClock.autoAdvance = false
        if (!pageShown) {
            pageShown = true
            compose.setContent {
                key(look) {
                    val collapse = remember { TitleCollapse() }
                    QeftoTheme(look = QeftoLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                        QeftoScaffold(Side.Cloud, Destination.Cloud, Side.Cloud.tabs.map { GlassTab(it.route, it.label, it.icon) }, {}, ToastState(), collapse,
                            topStart = { QeftoText("Cloud", style = Qefto.type.headline) }, topEnd = {}, mini = null) { _ ->
                            val state = rememberScrollState().also { pageScroll = it }
                            LaunchedEffect(state) { snapshotFlow { state.value }.collect { collapse.progress = (it / (80f * density)).coerceIn(0f, 1f) } }
                            Column(Modifier.fillMaxSize().verticalScroll(state).padding(LocalPagePadding.current), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                QeftoText("Search", style = Qefto.type.largeTitle)
                                repeat(14) { i ->
                                    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        QeftoText("Holiday photos $i", style = Qefto.type.headline)
                                        QeftoText("41 folders · 519 files · backed up today", style = Qefto.type.callout)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.runOnIdle { look = key }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500)
        compose.runOnIdle { kotlinx.coroutines.runBlocking { pageScroll!!.scrollTo(by) } }
        compose.mainClock.advanceTimeBy(1_000)
        return shoot(name)
    }

    /** On a screen tall enough for the usual bar, measured under below (the checkup's E22 made a short screen's 48 dp, N-367). */
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun balancedBlursTheScrollEdgeOnceAndLooksAlike() {
        assertEquals(4, FullEdgeBlur.blurs.size)
        assertEquals(1, OneEdgeBlur.blurs.size)
        assertEquals(listOf(true, false, false), listOf(Effects.High, Effects.Balanced, Effects.Basic).map { it.edgeSteps })
        val d = density
        for (key in listOf("light", "dark")) {
            val rest = page(key, EffectLevel.Balanced, 0, "checkup2-edge-$key-balanced-rest")
            val restHigh = page(key, EffectLevel.High, 0)
            assertTrue("$key: at rest the page is sharp, as at High", apart(rest, restHigh, (84 * d).toInt(), (500 * d).toInt()) < 0.5)
            val by = (330 * d).toInt()
            val high = page(key, EffectLevel.High, by, "checkup2-edge-$key-high")
            val one = page(key, EffectLevel.Balanced, by, "checkup2-edge-$key-balanced")
            page(key, EffectLevel.Basic, by, "checkup2-edge-$key-basic")
            // Below the zone (64 + 56 dp down here) nothing differs.
            assertTrue("$key: the page itself is untouched", apart(one, high, (122 * d).toInt(), (500 * d).toInt()) < 0.5)
            // Under the bar and in the zone: as soft as High's, about.
            val x = (150 * d).toInt(); val right = one.width - (20 * d).toInt()
            fun bands(b: Bitmap) = detail(b, x, 0, right, (64 * d).toInt()) to detail(b, x, (64 * d).toInt(), right, (120 * d).toInt())
            val (oneBar, oneZone) = bands(one); val (highBar, highZone) = bands(high)
            val sharp = detail(high, x, (130 * d).toInt(), right, (330 * d).toInt())
            println("EDGE2 $key: under the bar one ${"%.2f".format(oneBar)} high ${"%.2f".format(highBar)}; in the zone one ${"%.2f".format(oneZone)} high ${"%.2f".format(highZone)}; the page ${"%.2f".format(sharp)}; " +
                "mean difference in the zone ${"%.2f".format(apart(one, high, 0, (120 * d).toInt()))}")
            // (Not to nothing: the page's weave behind isn't blurred at any level, and Dark's outweighs the words.)
            assertTrue("$key: as soft under the bar ($oneBar, High $highBar)", oneBar < highBar * 1.1)
            assertTrue("$key: about as soft in the zone ($oneZone, High $highZone)", oneZone < highZone * 1.25)
            if (key == "light") assertTrue("$key: much softer than the page ($oneBar, $oneZone of $sharp)", oneBar < sharp * 0.6 && oneZone < sharp * 0.6)
        }
    }

    private var boxScroll: ScrollState? = null

    @Test fun balancedSoftEdgesFadeToNothingWithOneBlur() {
        assertEquals(3, FullSoftBlur.blurs.size)
        assertEquals(1, OneSoftBlur.blurs.size)
        val d = density
        val top = (60 * d).toInt(); val bottom = (460 * d).toInt()
        QeftoEffects.set(EffectLevel.High)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().background(Qefto.palette.background).padding(top = 60.dp)) {
                    val scroll = rememberScrollState().also { boxScroll = it }
                    Column(Modifier.fillMaxWidth().height(400.dp).softEdges(scroll).verticalScroll(scroll).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(16) { i -> Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(16.dp)) { QeftoText("Holiday photos $i", style = Qefto.type.headline) } }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { kotlinx.coroutines.runBlocking { boxScroll!!.scrollTo((330 * d).toInt()) } }
        compose.mainClock.advanceTimeBy(500)
        val high = shoot("checkup2-soft-high")
        QeftoEffects.set(EffectLevel.Balanced)
        compose.mainClock.advanceTimeBy(500)
        val one = shoot("checkup2-soft-balanced")
        val page = lum(one.getPixel(2, (20 * d).toInt()))
        fun ink(b: Bitmap, from: Int, to: Int): Double { var s = 0.0; var n = 0; for (y in from until to) for (x in (24 * d).toInt() until b.width - (24 * d).toInt() step 3) { s += abs(lum(b.getPixel(x, y)) - page); n++ }; return s / n }
        val content = ink(one, top + (40 * d).toInt(), bottom - (40 * d).toInt())
        assertTrue("nothing left at the top edge", ink(one, top, top + (4 * d).toInt()) < content * 0.08)
        assertTrue("nor at the bottom edge", ink(one, bottom - (4 * d).toInt(), bottom) < content * 0.08)
        assertTrue("the middle is as at High", apart(one, high, top + (34 * d).toInt(), bottom - (34 * d).toInt()) < 0.5)
        println("SOFT2 mean difference at the edges ${"%.2f".format(apart(one, high, top, top + (32 * d).toInt()))}")
    }

    // B5: one texture, as big as it's drawn.

    @Test fun onlyTheThemeOnScreenKeepsItsTextureAtTheScreensSize() {
        val app = context.applicationContext
        val light = Textures.of("light")!!
        assertEquals(720, Textures.tilePx(light, 2f, 1024))
        assertEquals(945, Textures.tilePx(light, 2.625f, 1024))
        assertEquals("never more than the file has", 1024, Textures.tilePx(light, 3.5f, 1024))
        val day = Textures.load(app, "light")!!
        assertEquals(720, day.image.width); assertEquals(720, day.image.height)
        assertSame("made once", day, Textures.load(app, "light"))
        assertSame(day, Textures.cached("light"))
        val night = Textures.load(app, "dark")!!
        assertSame(night, Textures.cached("dark"))
        assertNull("the day theme's is let go", Textures.cached("light"))
        // Another screen density (display size changed in Android's settings): made again at that size.
        assertEquals(945, Textures.load(app, "dark", 2.625f)!!.image.height)
        // The hub's pages still get the file's full size.
        assertEquals(1024, Textures.overlayBitmap(app, "dark")!!.height)
    }

    @Test fun theSmallerTextureLooksTheSame() {
        val app = context.applicationContext
        var drawn by mutableStateOf<LoadedTexture?>(null)
        var ground by mutableStateOf(QeftoLooks.of("light").palette.background)
        compose.setContent { Box(Modifier.fillMaxSize().background(ground).drawBehind { drawn?.let { drawTexture(it) } }) }
        for (key in Textures.all.keys) {
            val t = Textures.of(key)!!
            val full = LoadedTexture(key, Textures.overlayBitmap(app, key)!!.asImageBitmap(), t.tileDp)
            compose.runOnIdle { ground = QeftoLooks.of(key).palette.background; drawn = full }
            val before = shoot(if (key == "light" || key == "dark") "checkup2-weave-$key-before" else null)
            compose.runOnIdle { drawn = Textures.load(app, key) }
            val after = shoot(if (key == "light" || key == "dark") "checkup2-weave-$key-after" else null)
            val was = detail(before, 0, 0, before.width, before.height); val now = detail(after, 0, 0, after.width, after.height)
            val off = apart(before, after, 0, before.height)
            println("WEAVE $key: detail ${"%.3f".format(was)} → ${"%.3f".format(now)}, mean difference ${"%.3f".format(off)} of 255")
            assertTrue("$key: the weave is as strong ($was → $now)", abs(now - was) < was * 0.06 + 0.02)
            assertTrue("$key: in the same place ($off of $was)", off < was * 0.25)
        }
    }

    @Test fun aThemeNeverStartsWithTheLastOnesTexture() {
        var key by mutableStateOf("light")
        val seen = ArrayList<Pair<String, String?>>()
        Textures.load(context.applicationContext, "light")
        compose.setContent { QeftoTheme(look = QeftoLooks.of(key)) { val t = rememberTexture(); seen += key to t?.key; Box(Modifier.fillMaxSize()) } }
        compose.waitForIdle()
        assertEquals("light" to "light", seen.last())
        compose.runOnIdle { key = "dark" }
        // The theme changed is drawn at once; its texture follows as soon as it's made (off the main thread).
        val limit = System.currentTimeMillis() + 10_000
        while (seen.last() != ("dark" to "dark") && System.currentTimeMillis() < limit) { compose.waitForIdle(); Thread.sleep(10) }
        assertEquals("dark" to "dark", seen.last())
        assertTrue("$seen", seen.all { (theme, texture) -> texture == null || texture == theme })
    }

    // C3: grouped once.

    private fun tile(i: Int, date: Long) = GridTile("t$i", date, video = false, label = "Photo $i") { null }

    /** How the days were grouped before N-366: every picture's day from a calendar of its own. */
    private fun reference(tiles: List<GridTile>): List<Pair<Long, List<GridTile>>> = tiles.groupBy {
        if (it.date <= 0) -1L else Calendar.getInstance().apply { timeInMillis = it.date; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }.toList().sortedByDescending { it.first }

    @Test fun daysAreGroupedAsBefore() {
        // New York (a clock change an hour long), Lord Howe (half an hour), Santiago (its clocks change at midnight, so a
        // day starts at 1:00), Kolkata (no change).
        for (name in listOf("America/New_York", "Australia/Lord_Howe", "America/Santiago", "Asia/Kolkata")) {
            TimeZone.setDefault(TimeZone.getTimeZone(name))
            val random = Random(7)
            val year = 365L * 24 * 3_600_000
            val end = 1_765_000_000_000L
            val dates = List(4_000) { if (it % 97 == 0) 0L else end - random.nextLong(2 * year) }
            for (list in listOf(dates.sortedDescending(), dates.sorted(), dates)) {
                val tiles = list.mapIndexed(::tile)
                val was = reference(tiles); val now = groupByDay(tiles)
                assertEquals("$name: the days", was.map { it.first }, now.map { it.first })
                assertEquals("$name: their pictures", was.map { d -> d.second.map { it.key } }, now.map { d -> d.second.map { it.key } })
            }
        }
        assertEquals(emptyList<Any>(), groupByDay(emptyList()))
        val some = List(5) { tile(it, 1_765_000_000_000L - it) }
        assertSame("not grouped: as they come", some, MediaGroups.of(some, grouped = false).tiles)
    }

    @Test fun groupingABigLibraryIsQuick() {
        val tiles = List(10_000) { tile(it, 1_765_000_000_000L - it * 3_600_000L) }
        fun time(block: () -> Unit): Double { repeat(30) { block() }; return List(21) { val t = System.nanoTime(); block(); (System.nanoTime() - t) / 1e6 }.sorted()[10] }
        val was = time { reference(tiles).flatMap { it.second }; reference(tiles) }
        val now = time { MediaGroups.of(tiles, grouped = true) }
        println("GROUP 10,000 photos: ${"%.2f".format(was)} ms each time the grid was built → ${"%.2f".format(now)} ms once")
        assertTrue("$was → $now", now < was)
    }

    @Test fun pickingPicturesDoesntGroupThemAgain() {
        var made = 0
        var selecting by mutableStateOf(false)
        var list by mutableStateOf(List(60) { tile(it, 1_765_000_000_000L - it * 3_600_000L) })
        val selected = mutableStateListOf<String>()
        var touch: MediaGridTouch? = null
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                val state = rememberLazyGridState()
                val t = rememberMediaGridTouch(state, rememberCoroutineScope()).also { touch = it }
                val pictures = rememberMediaGroups(list, grouped = true) { made++; list }
                LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), state) { mediaTiles(pictures, selecting, selected, t, {}, {}) }
            }
        }
        compose.waitForIdle()
        val before = touch!!.tiles
        assertEquals(60, before.size)
        compose.runOnIdle { selecting = true; selected += "t3" }
        compose.waitForIdle()
        compose.runOnIdle { selected += "t4" }
        compose.waitForIdle()
        assertEquals("grouped once", 1, made)
        assertSame(before, touch!!.tiles)
        compose.runOnIdle { list = list.drop(1) }
        compose.waitForIdle()
        assertEquals("again when the pictures change", 2, made)
        assertEquals("t1", touch!!.tiles.first().key)
        assertNotNull(touch!!.boundsOf("t1"))
    }
}
