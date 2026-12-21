package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.SheetBlurForTests
import dev.nostafobic.qefto.design.SHEET_GLASS_MAX
import dev.nostafobic.qefto.design.filmFor
import dev.nostafobic.qefto.design.brightestBands
import dev.nostafobic.qefto.design.contrastRatio
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.BarStyle
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.ui.shell.LocalPagePadding
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoStyle
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Styles
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.ToastGlyph
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.chromeGlass
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * rc11 (owner: "increase this blur effect in tab bar too … grow effect animation while switching the sides … use a blur
 * background there … same change for all pop up windows … the tick button feels … a little high"): frosted floating
 * chrome, the frosted side picker and its grow, floating frosted pop-ups, and icons centred in their boxes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc11Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    @After fun reset() { QeftoStyle.set(Styles()); SheetBlurForTests.on = false; SheetBlurForTests.off = false }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The window as the phone draws it (live blur included). */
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

    /** A busy page like the owner's Videos page: coloured thumbnails, titles, down to the bottom of the screen. */
    @Composable
    private fun BusyPage() {
        val pad = LocalPagePadding.current
        val colours = listOf(Color(0xFF1FA34A), Color(0xFF0B0B0F), Color(0xFF2D6BFF), Color(0xFFF2C14E), Color(0xFFE5484D), Color(0xFFF4F4F4))
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            QeftoText("VIDEOS", style = Qefto.type.largeTitle)
            repeat(5) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(2) { col ->
                        Column(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().height(110.dp).background(colours[(row * 2 + col) % colours.size], RoundedCornerShape(22.dp))) {
                                Box(Modifier.padding(14.dp).size(60.dp, 30.dp).background(Color.White, RoundedCornerShape(15.dp)))
                            }
                            QeftoText("Record_2026-12-0${row + col}", style = Qefto.type.body, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    private var look by mutableStateOf("light")

    private fun frame(bar: BarStyle, mini: Boolean = true) {
        QeftoStyle.set(Styles(bar = bar))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                QeftoScaffold(Side.Cloud, Destination.Cloud, Side.Cloud.tabs.map { GlassTab(it.route, it.label, it.icon) }, {}, ToastState(), TitleCollapse(),
                    topStart = { QeftoText("Cloud", style = Qefto.type.headline) },
                    topEnd = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { YouButton(null, null) {}; ProfileButton(null, null) {} } },
                    mini = if (mini) ({ m -> Box(m.fillMaxWidth().height(64.dp).chromeGlass(RoundedCornerShape(22.dp))) { QeftoText("Record_2026-12-11", Modifier.padding(20.dp)) } }) else null,
                ) { _ -> BusyPage() }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
    }

    @Test fun lookAtTheFrostedChrome() {
        frame(BarStyle.Glass)
        for (bar in listOf(BarStyle.Glass, BarStyle.Meniscus)) {
            QeftoStyle.set(Styles(bar = bar))
            compose.waitForIdle()
            for (key in listOf("light", "dark", "jade", "matcha", "radar", "zest")) {
                compose.runOnIdle { look = key }
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(600)
                shoot("rc11-chrome-${bar.key}-$key")
            }
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // B: the sides menu, frosted, and the grow
    // -----------------------------------------------------------------------------------------------------------------

    private var side by mutableStateOf(Side.Hub)

    private fun sides(state: SidesMenuState, reducedPick: (Side) -> Unit = {}) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().sidesFrame(state, true).qeftoBackdrop()) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalPagePadding provides androidx.compose.foundation.layout.PaddingValues(top = 90.dp)) {
                            BusyPage()
                        }
                        QeftoText(side.title, Modifier.padding(20.dp, 40.dp), style = Qefto.type.headline)
                        // Each side's page differs: a block in its own colour in the middle.
                        Box(Modifier.align(androidx.compose.ui.Alignment.Center).size(220.dp).background(sideColour(side)))
                    }
                    SidesMenu(state, side) { side = it; reducedPick(it) }
                }
            }
        }
    }

    private fun sideColour(s: Side) = when (s) { Side.Cloud -> Color(0xFF2D6BFF); Side.Files -> Color(0xFF1FA34A); else -> Color(0xFFE5484D) }

    @Test fun lookAtTheFrostedSidesMenuAndItsGrow() {
        val state = SidesMenuState()
        sides(state)
        for (key in listOf("dark", "light", "jade", "matcha")) {
            compose.runOnIdle { look = key; side = Side.Hub; state.open = true }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_800)
            shoot("rc11-sides-$key")
            if (key == "dark" || key == "jade") {
                compose.onNodeWithText("Cloud").performClick()
                for (t in listOf(120, 220, 330, 420, 600)) {
                    compose.mainClock.advanceTimeBy((if (t == 120) 120 else 100).toLong())
                    val picture = shoot("rc11-sides-$key-grow-$t")
                    // rc11.1 (owner: the grow showed a blank screen): inside the growing piece, the new side's page.
                    if (t == 330) {
                        val c = picture.getPixel(picture.width / 2, picture.height / 2)
                        val want = sideColour(Side.Cloud)
                        val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
                        assertTrue("the middle shows Cloud's page sharp mid-grow (got $r,$g,$b)",
                            kotlin.math.abs(r - want.red * 255) < 30 && kotlin.math.abs(g - want.green * 255) < 30 && kotlin.math.abs(b - want.blue * 255) < 30)
                    }
                }
                compose.mainClock.advanceTimeBy(600)
                assertEquals("the chosen side is shown", Side.Cloud, side)
                assertTrue("the menu is gone", !state.visible)
                assertEquals("the app behind is sharp again", 0f, state.blur)
            } else {
                compose.runOnIdle { state.open = false }
                compose.waitForIdle()
                compose.mainClock.advanceTimeBy(1_200)
            }
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // C: every pop-up a floating glass card
    // -----------------------------------------------------------------------------------------------------------------

    /**
     * The app window blurred as Android would blur it behind the pop-up (Robolectric can't), with the pop-up's own
     * window drawn over it.
     */
    private fun popUpShot(name: String): Bitmap {
        val page = shoot()
        val w = page.width; val h = page.height
        var blurred = page
        repeat(3) { blurred = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(blurred, w / 24, h / 24, true), w, h, true) }
        val picture = blurred.copy(Bitmap.Config.ARGB_8888, true)
        compose.runOnIdle {
            val canvas = Canvas(picture)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
            views.filter { it !== context.window.decorView && it.isShown && it.width > 0 }.forEach { it.draw(canvas) }
        }
        save(picture, name)
        return picture
    }

    private enum class Behind { Video, LightPage, BrightPage }

    @Composable
    private fun BehindScene(behind: Behind) {
        when (behind) {
            Behind.Video -> Box(Modifier.fillMaxSize().background(Color(0xFF2A2326))) {
                Box(Modifier.padding(top = 200.dp, start = 30.dp).size(350.dp, 200.dp).background(Color(0xFFE9E4EC), RoundedCornerShape(24.dp))) {
                    QeftoText("ফড়িং 2.0", Modifier.padding(30.dp), style = Qefto.type.largeTitle, color = Color(0xFFD0148C))
                }
                Box(Modifier.padding(top = 520.dp, start = 60.dp).size(260.dp, 300.dp).background(Color(0xFF8A3D5E), RoundedCornerShape(120.dp)))
            }
            Behind.LightPage -> Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPagePadding provides androidx.compose.foundation.layout.PaddingValues(top = 90.dp)) { BusyPage() }
            }
            Behind.BrightPage -> Box(Modifier.fillMaxSize().background(Color(0xFFF7F7F7))) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPagePadding provides androidx.compose.foundation.layout.PaddingValues(top = 90.dp)) { BusyPage() }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun PlaybackLike(close: () -> Unit) {
        GlassDialog(close, "Playback", actions = {
            GlassButton("Close player", close, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Done", close, kind = ButtonKind.Primary)
        }) {
            QeftoText("Speed", style = Qefto.type.caption, color = dev.nostafobic.qefto.design.QeftoColors.Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("0.5×", "0.75×", "Normal", "1.25×", "1.5×", "1.75×", "2×").forEach { GlassChoiceChip(it, it == "Normal", {}) }
            }
            QeftoText("Sleep timer", style = Qefto.type.caption, color = dev.nostafobic.qefto.design.QeftoColors.Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Off", "15 min", "30 min", "45 min", "60 min", "End of item").forEach { GlassChoiceChip(it, it == "Off", {}) }
            }
            QeftoText("Order", style = Qefto.type.caption, color = dev.nostafobic.qefto.design.QeftoColors.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { GlassChoiceChip("Repeat off", false, {}); GlassChoiceChip("Shuffle", false, {}) }
        }
    }

    private var behind by mutableStateOf(Behind.Video)

    private fun popUp(blur: Boolean) {
        SheetBlurForTests.on = blur; SheetBlurForTests.off = !blur
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize()) { BehindScene(behind); PlaybackLike {} }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
    }

    @Test fun lookAtTheFloatingGlassPopUps() {
        popUp(blur = true)
        for ((key, scene) in listOf("jade" to Behind.Video, "dark" to Behind.Video, "light" to Behind.LightPage, "matcha" to Behind.LightPage, "dark" to Behind.BrightPage)) {
            compose.runOnIdle { look = key; behind = scene }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(2_000)
            popUpShot("rc11-popup-$key-${scene.name}")
        }
        // It floats: the gap below it and at its sides.
        val done = compose.onNodeWithText("Done").fetchSemanticsNode().boundsInRoot
        val density = context.resources.displayMetrics.density
        assertTrue("above the bottom edge by its gap (Done at ${done.bottom})", done.bottom < context.resources.displayMetrics.heightPixels - 30 * density)
    }

    @Test fun withoutTheBlurTheCardIsSolid() {
        compose.runOnIdle { look = "jade" }
        popUp(blur = false)
        popUpShot("rc11-popup-jade-solid")
    }

    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    @Test fun inLandscapeTheSidePanelFloatsToo() {
        compose.runOnIdle { look = "dark" }
        popUp(blur = true)
        popUpShot("rc11-popup-landscape")
        val title = compose.onNodeWithText("Playback").fetchSemanticsNode().boundsInRoot
        assertTrue("on the right", title.left > context.resources.displayMetrics.widthPixels * 0.5f)
    }

    /** The dark card's film keeps white words readable over anything: glass at most [SHEET_GLASS_MAX]. */
    @Test fun theDarkCardsFilmKeepsWhiteWordsReadable() {
        for (bright in listOf(20f, 60f, 95f, 140f, 200f, 255f)) {
            val film = filmFor(bright)
            val glass = bright * (1f - film) * (1f - 0.12f) + 255f * 0.12f
            val grey = Color(glass / 255f, glass / 255f, glass / 255f)
            assertTrue("white on the glass over $bright reads (glass $glass, film $film)", contrastRatio(Color.White, grey) >= 4.5f)
        }
        assertTrue("over a dark page the film stays thin, as in the owner's example", filmFor(80f) < 0.2f)
        // A bright video frame behind the card's top, a dark page behind the rest: only the top bands darken.
        val behind = Bitmap.createBitmap(36, 40, Bitmap.Config.ARGB_8888)
        for (y in 0 until 40) for (x in 0 until 36) behind.setPixel(x, y, if (y < 8) android.graphics.Color.rgb(235, 228, 236) else android.graphics.Color.rgb(60, 45, 52))
        val films = brightestBands(behind, 4, 8).map(::filmFor)
        assertTrue("the top band is darkened (${films.first()})", films.first() > 0.55f)
        assertTrue("the bottom band keeps the example's light glass (${films.last()})", films.last() < 0.2f)
    }

    // -----------------------------------------------------------------------------------------------------------------
    // D: icons in the middle of what holds them
    // -----------------------------------------------------------------------------------------------------------------

    /** The owner's shot: "App icon now matches Signal." with its tick tile sitting above the card's middle. */
    @Test fun theNoticesTickTileSitsInTheCardsMiddle() {
        val toast = ToastState()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("orchid")) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101114))) {
                    Box(Modifier.padding(top = 60.dp, start = 18.dp, end = 18.dp)) { GlassToastHost(toast) }
                }
            }
        }
        for (text in listOf("App icon now matches Signal.", "Copied")) {
            compose.runOnIdle { toast.show(text, glyph = ToastGlyph.Done) }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_200)
            val picture = shoot("rc11-notice-tile-${text.length}")
            // The card: what's lighter than the page; the tile: the square inside it that isn't the card's near-white (rc19:
            // Tide's cyan is too light for the light card, so the tile takes its ink, with the cyan tick on it; Kiln's lime
            // before; 2.1.0: Orchid's lime; the calmer night, N-361: Orchid's toned lime stands out, so the tile is the lime).
            var top = -1; var bottom = -1; var tileTop = -1; var tileBottom = -1
            val x = picture.width / 2
            for (y in 0 until picture.height / 2) {
                val c = picture.getPixel(x, y)
                if (((c shr 8) and 255) > 90) { if (top < 0) top = y; bottom = y }
            }
            val tileX = (60 * context.resources.displayMetrics.density).toInt()
            for (y in top.coerceAtLeast(0)..bottom.coerceAtLeast(0)) {
                val c = picture.getPixel(tileX, y)
                if (((c shr 16) and 255) < 200 || (c and 255) < 200) { if (tileTop < 0) tileTop = y; tileBottom = y }
            }
            val density = context.resources.displayMetrics.density
            val off = ((tileTop + tileBottom) / 2f - (top + bottom) / 2f) / density
            println("NOTICE '$text' card $top-$bottom tile $tileTop-$tileBottom off ${"%.2f".format(off)} dp")
            assertTrue("the tick tile is in the card's middle for '$text' (off by $off dp)", kotlin.math.abs(off) <= 0.75f)
            compose.runOnIdle { toast.current?.let { toast.dismiss(it.id) } }
            compose.mainClock.advanceTimeBy(800)
        }
    }

    /**
     * Every QEFTO icon's ink sits within 0.8 dp of the middle of its box at 22 dp (rc11 moved close, key, flash off,
     * music, paste, queue and wifi). Phosphor's own (play, lock, shield, speed, nature, queue) are left as Phosphor drew
     * them: they're placed by eye (a play triangle's weight, a lock's body), not by their outline.
     */
    @Test fun everyQeftoIconSitsInTheMiddle() {
        val off = mutableListOf<String>()
        for (field in R.drawable::class.java.fields) {
            if (!field.name.startsWith("ic_")) continue
            val d = runCatching { context.getDrawable(field.getInt(null)) }.getOrNull() as? android.graphics.drawable.VectorDrawable ?: continue
            val px = 440
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, px, px); d.draw(Canvas(b))
            var minX = px; var minY = px; var maxX = -1; var maxY = -1
            for (y in 0 until px) for (x in 0 until px) if ((b.getPixel(x, y) ushr 24) > 64) {
                if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
            }
            if (maxX < 0) continue
            val dx = ((minX + maxX + 1) / 2f - px / 2f) * 22f / px; val dy = ((minY + maxY + 1) / 2f - px / 2f) * 22f / px
            if (kotlin.math.abs(dx) > 0.8f || kotlin.math.abs(dy) > 0.8f) off += "${field.name} (${"%.2f".format(dx)}, ${"%.2f".format(dy)})"
        }
        assertTrue("icons off the middle: $off", off.isEmpty())
    }

    /** Android's "Remove animations": picking a side fades the menu away over it, with no grow. */
    @Test fun withAnimationsOffThePickFadesInstead() {
        android.provider.Settings.Global.putFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        try {
            val state = SidesMenuState()
            look = "dark"
            sides(state)
            compose.runOnIdle { side = Side.Hub; state.open = true }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(600)
            assertTrue("open at once", state.visible)
            compose.onNodeWithText("Files").performClick()
            compose.mainClock.advanceTimeBy(100)
            assertEquals("the side is there at once, under the fading menu", Side.Files, side)
            shoot("rc11-sides-reduced-fading")
            compose.mainClock.advanceTimeBy(400)
            assertTrue("the menu has faded away", !state.visible)
        } finally {
            android.provider.Settings.Global.putFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
    }
}
