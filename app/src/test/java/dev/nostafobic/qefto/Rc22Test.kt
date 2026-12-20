package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
import dev.nostafobic.qefto.design.FrostedField
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalFrostedField
import dev.nostafobic.qefto.design.PageMotion
import dev.nostafobic.qefto.design.PageSwitch
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.pullMarkColor
import dev.nostafobic.qefto.design.contrastRatio
import org.junit.Assert.assertEquals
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
 * rc22 (owner's recordings and words: "Fix this blur issue while changing tabs", "make every theme's texture like
 * linen", "the swipe up blur effect on the upper part of the screen", "change the refresh icon colour according to
 * theme").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc22Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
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
        if (name != null) save(picture, name)
        return picture
    }

    /** How much fine detail (the texture) an area holds: each pixel's distance from its neighbours' average. */
    private fun detail(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        fun lum(x: Int, y: Int) = b.getPixel(x, y).let { ((it shr 16) and 255) * 0.299 + ((it shr 8) and 255) * 0.587 + (it and 255) * 0.114 }
        for (y in top + 3 until bottom - 3 step 2) for (x in left + 3 until right - 3 step 2) {
            val around = (lum(x - 3, y) + lum(x + 3, y) + lum(x, y - 3) + lum(x, y + 3)) / 4
            sum += abs(lum(x, y) - around); n++
        }
        return sum / n
    }

    private var tab by mutableStateOf("plain")

    @Test fun aPageNotShownYetLeavesNoFrostedPatchesWhileTabsChange() {
        // Matcha: a day theme with see-through cards (Aurora's until 2.1.0 part 2 took the night themes' texture, N3).
        Textures.load(context.applicationContext, "matcha")
        val field = FrostedField()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("matcha"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop(field)) {
                    CompositionLocalProvider(LocalFrostedField provides field) {
                        PageSwitch(tab, motion = PageMotion.Glide, forward = { _, to -> to == "cards" }) { shown ->
                            // An empty page, and one with a big see-through card where the empty one shows the field.
                            Box(Modifier.fillMaxSize()) {
                                if (shown == "cards") Box(Modifier.padding(top = 300.dp, start = 24.dp, end = 24.dp).fillMaxWidth().height(260.dp)
                                    .glass(RoundedCornerShape(28.dp)))
                            }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val d = context.resources.displayMetrics.density
        // Where the card will be, away from where it glides in from (the right).
        fun area(b: Bitmap) = detail(b, (40 * d).toInt(), (330 * d).toInt(), (220 * d).toInt(), (530 * d).toInt())
        // The texture may not be in the cache when the field is composed: in the full suite an earlier test's load can
        // finish on Dispatchers.Default and push it out (the cache keeps two), and the field then loads it again in the
        // background, in real time. rc23's one failure was that: the baseline was the bare page (0.49 against 8.5), so
        // the first checks passed for nothing and "left, the field is sharp again" failed. Wait until it's drawn.
        var sharp = area(shoot())
        val waitUntil = System.currentTimeMillis() + 10_000
        while (sharp <= 3.0 && System.currentTimeMillis() < waitUntil) {
            Thread.sleep(20)
            compose.mainClock.advanceTimeByFrame()
            sharp = area(shoot())
        }
        assertTrue("the field draws its texture before tabs change ($sharp)", sharp > 3.0)
        shoot("rc22-tabs-plain")
        // Each change reaches the recomposer before the clock moves (2.1.0 part 2: without it each picture showed the
        // state before, which Aurora's stronger texture happened to pass).
        compose.runOnIdle { tab = "cards" }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
        val starting = area(shoot("rc22-tabs-arriving"))
        assertTrue("the card's page isn't shown yet: no frosted patch where it will be ($sharp → $starting)", starting > sharp * 0.85)
        compose.mainClock.advanceTimeBy(2_000)
        val settled = area(shoot("rc22-tabs-cards"))
        assertTrue("shown, its card frosts the field ($sharp → $settled)", settled < sharp * 0.6)
        // And back: the card's page fades out, and with it the frost.
        compose.runOnIdle { tab = "plain" }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        val back = area(shoot())
        assertTrue("left, the field is sharp again ($sharp → $back)", abs(back - sharp) < sharp * 0.1)
    }

    @Test fun thePullMarkTakesTheThemesColour() {
        QeftoLooks.all.forEach { look ->
            val p = look.palette
            val mark = pullMarkColor(p)
            assertTrue("${look.key}: the mark stands out on the page", contrastRatio(mark, p.background) >= 3f)
            // Every coloured theme's mark is one of its colours, not its text colour (white on the night themes).
            if (look.themed && p.dark) assertTrue("${look.key}: a theme colour, not the white text", mark != p.ink)
        }
        assertEquals(QeftoLooks.of("espresso").palette.accent, pullMarkColor(QeftoLooks.of("espresso").palette))
        assertEquals(QeftoLooks.of("orchid").palette.accent, pullMarkColor(QeftoLooks.of("orchid").palette))
        assertEquals(QeftoLooks.of("pitlane").palette.accent, pullMarkColor(QeftoLooks.of("pitlane").palette))
    }

    private var edgeKey by mutableStateOf("orchid")
    private var edgeQuality by mutableStateOf(GlassQuality.Backdrop)
    private val edgeScroll = mutableStateOf<androidx.compose.foundation.ScrollState?>(null)
    private var edgeShown = false

    /** [key]'s look; "<theme>-plain" is that theme without its texture (no texture has that key). */
    private fun lookOf(key: String) = if (key.endsWith("-plain")) QeftoLooks.of(key.removeSuffix("-plain")).copy(key = key) else QeftoLooks.of(key)

    /** A Cloud page full of rows and cards, in [key], scrolled up by [by] (0: at rest). */
    private fun scrolledPage(key: String, quality: GlassQuality, by: Int): Pair<Bitmap, Float> {
        Textures.load(context.applicationContext, key)
        compose.mainClock.autoAdvance = false
        if (!edgeShown) {
            edgeShown = true
            compose.setContent {
                androidx.compose.runtime.key(edgeKey, edgeQuality) {
                    val collapse = androidx.compose.runtime.remember { TitleCollapse() }
                    QeftoTheme(look = lookOf(edgeKey), glass = GlassStyle(quality = edgeQuality)) {
                        QeftoScaffold(Side.Cloud, Destination.Cloud, Side.Cloud.tabs.map { GlassTab(it.route, it.label, it.icon) }, {}, ToastState(), collapse,
                            topStart = { QeftoText("Cloud", style = Qefto.type.headline) }, topEnd = {}, mini = null,
                        ) { _ ->
                            val state = rememberScrollState().also { edgeScroll.value = it }
                            androidx.compose.runtime.LaunchedEffect(state) {
                                androidx.compose.runtime.snapshotFlow { state.value }.collect { collapse.progress = (it / (80f * context.resources.displayMetrics.density)).coerceIn(0f, 1f) }
                            }
                            Column(Modifier.fillMaxSize().testTag("page").verticalScroll(state).padding(dev.nostafobic.qefto.ui.shell.LocalPagePadding.current),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                QeftoText("Search", style = Qefto.type.largeTitle)
                                repeat(14) { i ->
                                    Column(Modifier.fillMaxWidth().testTag("card").glass(RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        compose.runOnIdle { edgeKey = key; edgeQuality = quality }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500)
        compose.runOnIdle { kotlinx.coroutines.runBlocking { edgeScroll.value!!.scrollTo(by) } }
        compose.mainClock.advanceTimeBy(1_000)
        return shoot("rc22-edge-$key-$by-${quality.name.lowercase()}") to context.resources.displayMetrics.density
    }

    /** Detail between [from] and [to] px from the top, right of the top bar's words (the bar's own words stay sharp). */
    private fun band(b: Bitmap, d: Float, from: Float, to: Float) = detail(b, (150 * d).toInt(), from.toInt(), b.width - (20 * d).toInt(), to.toInt())

    /** One card and the gap after it, in px: a window this tall holds the same mix of words and gaps wherever it starts. */
    private fun period(): Float = compose.onAllNodesWithTag("card").fetchSemanticsNodes().maxOf { it.boundsInRoot.height } + 12 * context.resources.displayMetrics.density

    @Test fun aPageScrolledUpBlursAndDimsUnderTheTopBarLikeColorOS() {
        // The rc5 list (Q3, N-345): Dark without its weave, not Orchid. The night weave is back and isn't blurred (only
        // the scrolling content is, as on ColorOS); its coarse grain under the bar outweighed the words' detail, on
        // Orchid's light cards (whose words this page draws faint, in the page's light ink) and on Dark's (the weave
        // shows through them). What's measured here is the content's blur; Rc21Test checks the field holds still.
        for (key in listOf("dark-plain", "linen")) {
            val (rest, d) = scrolledPage(key, GlassQuality.Backdrop, 0)
            // At rest the page starts below the zone: its title is as sharp as the page further down.
            val restTitle = detail(rest, 0, (84 * d).toInt(), rest.width, (124 * d).toInt())
            val (still, _) = scrolledPage(key, GlassQuality.Static, 0)
            val stillTitle = detail(still, 0, (84 * d).toInt(), still.width, (124 * d).toInt())
            assertTrue("$key: at rest the title is untouched ($restTitle vs $stillTitle)", abs(restTitle - stillTitle) < stillTitle * 0.12)
            // Robolectric draws no status bar: the top bar ends 64 dp down, the zone (scrolled) 56 dp below that.
            // Averaged over three scroll positions a third of a card apart (rc30): where the words land in the zone
            // depends on the theme's fonts (Linen's taller Manrope put a card's words just under the zone at the list's
            // end, where 600 dp landed).
            val p = period()
            val parts = (0 until 3).map { k ->
                val (up, _) = scrolledPage(key, GlassQuality.Backdrop, (300 * d + k * p / 3).toInt())
                val sharp = band(up, d, 140 * d, 140 * d + 2 * p)
                band(up, d, 0f, p) / sharp to band(up, d, 64 * d, 64 * d + p) / sharp
            }
            println("EDGE $key by position: " + parts.joinToString { "%.2f/%.2f".format(it.first, it.second) })
            val underBar = parts.map { it.first }.average()
            val belowBar = parts.map { it.second }.average()
            println("EDGE $key period ${p / d} dp: from the top ${"%.2f".format(underBar)}, from the bar's edge ${"%.2f".format(belowBar)}")
            // ColorOS (the owner's recording): about a tenth of the detail under the status bar and the bar, a quarter
            // at the bar's edge, all of it again 55 dp below.
            assertTrue("$key: blurred under the bar ($underBar)", underBar < 0.3)
            assertTrue("$key: going soft toward the bar ($belowBar)", belowBar in 0.3..0.85)
        }
    }
}
