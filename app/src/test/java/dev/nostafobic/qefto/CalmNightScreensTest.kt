package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalInSheet
import dev.nostafobic.qefto.design.LocalOnGlass
import dev.nostafobic.qefto.design.LocalPalette
import dev.nostafobic.qefto.design.QeftoPalette
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSheet
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.SheetBlurForTests
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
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
 * The calmer night plan, part 3 (N-359, N-362): every screen and pop-up at night. Night pop-ups are a solid step of the
 * page, main actions off-white, icon wells the well, a field's hint readable, the hub's main buttons the main fill.
 * Pictures: calmnight3-<theme>-<tab>.png, calmnight3-popup-<theme>-{dialog,sheet}.png, calmnight3-gallery-<theme>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class CalmNightScreensTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val night = listOf("dark", "orchid", "cobalt", "espresso", "radar", "jade")

    @After fun reset() {
        SheetBlurForTests.on = false; SheetBlurForTests.off = false
        GrabStore.get(compose.activity).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(): Bitmap {
        compose.waitForIdle()
        val window = compose.activity.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        return picture
    }

    /**
     * The app window blurred as Android would blur it behind a pop-up (Robolectric can't; as Rc11Test does), with every
     * pop-up's own window drawn over it (Robolectric draws them apart).
     */
    private fun popUpShot(): Bitmap {
        val page = shoot()
        var blurred = page
        repeat(3) { blurred = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(blurred, page.width / 24, page.height / 24, true), page.width, page.height, true) }
        val picture = blurred.copy(Bitmap.Config.ARGB_8888, true)
        compose.runOnIdle {
            val canvas = Canvas(picture)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
            views.filter { it !== compose.activity.window.decorView && it.isShown && it.width > 0 }.forEach { it.draw(canvas) }
        }
        return picture
    }

    private fun shootTabs(tabs: List<Destination>) {
        val store = GrabStore.get(compose.activity)
        var name by mutableStateOf("dark")
        var tab by mutableStateOf(tabs.first())
        compose.mainClock.autoAdvance = false
        compose.setContent { key(name, tab) { QeftoApp(store, Incoming(), {}, tab) } }
        for (look in night) for (t in tabs) {
            compose.runOnIdle {
                store.setPreferences { it.copy(theme = "dark", dayLook = "light", nightLook = look) }
                name = look; tab = t
            }
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            save(shoot(), "calmnight3-$look-${t.route}")
        }
    }

    @Test fun mediaTabs() = shootTabs(listOf(Destination.Download, Destination.Library, Destination.MediaSettings))
    @Test fun hubTabs() = shootTabs(listOf(Destination.HubShare, Destination.HubBroadcast, Destination.HubSettings))
    @Test fun cloudTabs() = shootTabs(listOf(Destination.Cloud, Destination.CloudBackup, Destination.CloudSettings))
    @Test fun filesTabs() = shootTabs(listOf(Destination.FilesClean, Destination.FilesApps, Destination.FilesSettings))

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Dialog() {
        GlassDialog({}, "Playback", actions = {
            GlassButton("Close player", {}, kind = ButtonKind.Quiet)
            GlassButton("Done", {}, kind = ButtonKind.Primary)
        }) {
            QeftoText("Speed")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("0.5×", "Normal", "1.5×", "2×").forEach { GlassChoiceChip(it, it == "Normal", {}) }
            }
            GlassField("", {}, label = "Name", placeholder = "Pixel 9")
            GlassButton("Sort again", {}, kind = ButtonKind.Secondary)
        }
    }

    @Composable
    private fun Sectioned() {
        QeftoSheet({}, "You", sectioned = true) {
            SectionCard("Storage", detail = "Downloads / Qefto") {
                ToggleRow("Wi-Fi only", "Wait for Wi-Fi before big downloads", true, {})
                GlassButton("Sort again", {}, kind = ButtonKind.Secondary)
            }
            SectionCard("About", detail = "Qefto 2.1.0") { QeftoText("Made on this phone") }
        }
    }

    private fun popUps(blur: Boolean) {
        SheetBlurForTests.on = blur; SheetBlurForTests.off = !blur
        var name by mutableStateOf("dark")
        var which by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        // The theme changes under the open pop-up (a pop-up made again under a key isn't drawn in time here).
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(name), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                    Column(Modifier.padding(24.dp, 120.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SectionCard("Downloads", detail = "3 waiting") { QeftoText("Behind the pop-up") }
                    }
                    if (which == 0) Dialog() else Sectioned()
                }
            }
        }
        for (w in 0..1) for (look in night) {
            compose.runOnIdle { name = look; which = w }
            compose.waitForIdle()
            // The other pop-up first closes, then this one opens.
            compose.mainClock.advanceTimeBy(if (look == night.first()) 4_000 else 2_000)
            compose.waitForIdle()
            save(popUpShot(), "calmnight3-popup-$look-${if (w == 0) "dialog" else "sheet"}${if (blur) "" else "-solid"}")
        }
    }

    @Test fun popUpsAtNight() = popUps(blur = true)

    @Test fun themeGalleryAtNight() {
        SheetBlurForTests.on = true
        val store = GrabStore.get(compose.activity)
        var name by mutableStateOf("dark")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(name), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                    QeftoSheet({}, "Themes", sectioned = true) {
                        SectionCard("Themes") { ThemeGallery(store, Preferences(theme = "dark", dayLook = "light", nightLook = name)) }
                    }
                }
            }
        }
        for (look in night) {
            compose.runOnIdle { name = look }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            save(popUpShot(), "calmnight3-gallery-$look")
        }
    }

    // ---- Checks ------------------------------------------------------------------------------------------------------

    private fun near(pixel: Int, color: Color, by: Int = 3): Boolean {
        val c = color.toArgb()
        return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(c)) <= by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(c)) <= by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(c)) <= by
    }

    private fun hex(pixel: Int) = "#%06X".format(pixel and 0xFFFFFF)

    private fun centre(tag: String): Pair<Int, Int> {
        val b = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        return b.center.x.toInt() to b.center.y.toInt()
    }

    /**
     * A night pop-up (N-362) is no glass: a solid step of the page ([QeftoPalette.surface]) whatever is blurred behind,
     * and what's on it draws as on the page (no [LocalOnGlass], the page's own palette). By day it stays glass.
     */
    @Test fun aNightPopUpIsASolidStepAndDrawsAsThePage() {
        SheetBlurForTests.on = true; SheetBlurForTests.off = false
        var name by mutableStateOf("dark")
        var seen: Triple<Boolean, Boolean, QeftoPalette>? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(name), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                    QeftoSheet({}, "You") {
                        seen = Triple(LocalOnGlass.current, LocalInSheet.current, LocalPalette.current)
                        Box(Modifier.fillMaxWidth().height(32.dp).testTag("gap"))
                    }
                }
            }
        }
        for (look in night + "light") {
            compose.runOnIdle { name = look }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            val p = QeftoLooks.of(look).palette
            val (onGlass, inSheet, palette) = seen!!
            assertTrue("$look: in a sheet", inSheet)
            if (p.dark) {
                assertTrue("$look: nothing on it draws as on glass", !onGlass)
                assertEquals("$look: the page's own palette on it", p, palette)
                val (x, y) = centre("gap")
                val pixel = popUpShot().getPixel(x, y)
                assertTrue("$look: the pop-up is its surface step, solid (${hex(pixel)} vs ${hex(p.surface.toArgb())})", near(pixel, p.surface))
            } else assertTrue("$look: by day the pop-up stays glass", onGlass)
        }
    }

    /** Icon wells at night (N-362): the account's initials and Cloud's hero badge are the well, not the bold colour. */
    @Test fun theInitialsAreAnIconWellAtNight() {
        var name by mutableStateOf("cobalt")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(name)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop().padding(40.dp)) {
                    Box(Modifier.testTag("avatar")) { Avatar(dev.nostafobic.qefto.cloud.CloudProfile("Ann Bee", "annbee"), 64.dp) }
                }
            }
        }
        for (look in night + "linen") {
            compose.runOnIdle { name = look }
            compose.waitForIdle()
            val p = QeftoLooks.of(look).palette
            val b = compose.onNodeWithTag("avatar", useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
            // Inside the circle, left of the letters.
            val pixel = shoot().getPixel((b.left + b.width * 0.18f).toInt(), b.center.y.toInt())
            val want = if (p.dark) p.well else p.accent
            assertTrue("$look: the initials' circle (${hex(pixel)} vs ${hex(want.toArgb())})", near(pixel, want))
        }
        val hero = File("src/main/java/dev/nostafobic/qefto/CloudHomePage.kt").readText()
        assertTrue("Cloud's hero badge is the well at night", hero.contains("background(if (p.dark) p.well else p.accent, CircleShape)"))
        val tour = File("src/main/java/dev/nostafobic/qefto/WelcomeTour.kt").readText()
        assertEquals("the tour's centre pieces take the main fill", 2, Regex("background\\(QeftoColors.PrimaryFill\\)").findAll(tour).count())
    }

    /** A field's hint at night is the muted words, 4.5:1 or more on the well (faint was 3:1). */
    @Test fun aFieldsHintReadsAtNight() {
        val controls = File("src/main/java/dev/nostafobic/qefto/design/Controls.kt").readText()
        assertTrue("the hint is muted at night", controls.contains("color = if (inField.dark) QeftoColors.Muted else QeftoColors.Faint"))
        for (look in night) {
            val p = QeftoLooks.of(look).palette
            val a = p.muted.luminance() + 0.05f; val b = p.well.luminance() + 0.05f
            assertTrue("$look: the hint on the well (${maxOf(a, b) / minOf(a, b)}:1)", maxOf(a, b) / minOf(a, b) >= 4.5f)
        }
    }

    /** The hub's pages: the main button's fill is the theme's main fill (the accent by day, off-white at night). */
    @Test fun theHubsMainButtonTakesTheMainFill() {
        fun hexOf(c: Color) = "#%06x".format(c.toArgb() and 0xFFFFFF)
        for (look in dev.nostafobic.qefto.design.QeftoLooks.all.filter { it.themed }) {
            val vars = WebThemes.vars(look, if (look.dark) "Night" else "Day")
            assertTrue("${look.key}: --primary (${vars.substringAfter("--primary:").take(7)})", vars.contains("--primary:" + hexOf(look.palette.primaryFill)))
            assertTrue("${look.key}: --on-primary", vars.contains("--on-primary:" + hexOf(look.palette.onPrimaryFill)))
            if (look.dark) assertTrue("${look.key}: off-white at night", look.palette.primaryFill.luminance() > 0.8f)
            else assertEquals("${look.key}: the accent by day", look.palette.accent, look.palette.primaryFill)
        }
        val css = File("src/main/assets/hub/themed.css").readText()
        assertTrue("the pages' main buttons read --primary", css.contains(".button.primary{background:var(--primary,var(--accent));color:var(--on-primary,var(--on-accent))"))
    }
}
