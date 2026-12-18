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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.BarKind
import dev.nostafobic.qefto.design.BarStyle
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoStyle
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SheetBlurForTests
import dev.nostafobic.qefto.design.Styles
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.chromeGlass
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LocalPagePadding
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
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
 * rc12 (owner: "I noticed you didn't do the theme part, so do it now"; N-276): Sorbet, Polar, Afterhours and Signal
 * retired, seven themes from the owner's palette shots. Pictures: app/build/screenshots/rc12-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc12Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    // rc19: Modena, Grove and Fizz left again (removed_features/themes-rc19/; Rc19Test has the night themes).
    private val added = listOf("zest", "murano", "pitlane", "gallery")

    @After fun reset() { QeftoStyle.set(Styles()); SheetBlurForTests.on = false; SheetBlurForTests.off = false }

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

    @Test fun aRetiredThemeOpensAsLightOrDarkAndItsIconMovesOn() {
        assertEquals(QeftoLooks.Light, QeftoLooks.of("sorbet"))
        for (old in listOf("polar", "afterhours", "signal")) assertEquals(old, QeftoLooks.Dark, QeftoLooks.of(old))
        assertEquals("light", QeftoLooks.kept("sorbet", "light"))
        assertEquals("dark", QeftoLooks.kept("signal", "dark"))
        assertEquals("zest", QeftoLooks.kept("zest", "light"))
        assertEquals("a key nobody knows", "dark", QeftoLooks.kept("nope", "dark"))
        for (key in added) assertEquals(key, QeftoLooks.of(key).key)
        // A phone that wore the Polar icon: the next start shows the Dark icon and turns Polar's entry off.
        val pm = context.packageManager
        val polar = ComponentName(context, "dev.nostafobic.qefto.IconPolar")
        assertEquals("kept in the manifest, off", PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, pm.getComponentEnabledSetting(polar))
        assertEquals(false, pm.getActivityInfo(polar, PackageManager.MATCH_DISABLED_COMPONENTS).enabled)
        AppIcons.apply(context, AppIcons.DEFAULT)
        pm.setComponentEnabledSetting(ComponentName(context, AppIcons.alias(AppIcons.DEFAULT)), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(polar, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        AppIcons.moveOffRetired(context)
        assertEquals("dark", AppIcons.current(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(polar))
        AppIcons.moveOffRetired(context) // nothing left to move: no change
        assertEquals("dark", AppIcons.current(context))
        AppIcons.apply(context, AppIcons.DEFAULT)
    }

    @Test fun eachNewThemesOpeningEndsOnItsIcon() {
        var look by mutableStateOf(QeftoLooks.of("zest"))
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
            }, "rc12-intro-$name")
            // Settled: the icon's tile and mark colours are both on screen (tools/logo/icons.py).
            val settled = frames.last()
            val tile = context.getColor(AppIcons.tiles.getValue(name))
            val p = QeftoLooks.of(name).palette
            val mark = mapOf("zest" to p.background, "murano" to p.accent, "pitlane" to p.surface, "gallery" to p.background)
                .getValue(name).toArgb()
            assertTrue("$name: its tile colour", count(settled, tile) > 900)
            assertTrue("$name: its mark colour (${count(settled, mark)})", count(settled, mark) > 600)
            compose.mainClock.advanceTimeBy(600)
        }
    }

    // ---- How the new themes look: a page with the tab bar, and a pop-up -----------------------------------------------

    @Composable
    private fun Page() {
        val pad = LocalPagePadding.current
        Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            QeftoText("Videos", style = Qefto.type.largeTitle)
            repeat(4) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(2) { col ->
                        Column(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().height(110.dp).background(QeftoColors.Surface, RoundedCornerShape(22.dp)))
                            QeftoText("Record_2026-12-0${row * 2 + col}", style = Qefto.type.body, maxLines = 1)
                            QeftoText("12:0${row} · 48 MB", style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Playback(close: () -> Unit) {
        GlassDialog(close, "Playback", actions = {
            GlassButton("Close player", close, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Done", close, kind = ButtonKind.Primary)
        }) {
            QeftoText("Speed", style = Qefto.type.caption, color = QeftoColors.Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("0.5×", "0.75×", "Normal", "1.25×", "1.5×", "2×").forEach { GlassChoiceChip(it, it == "Normal", {}) }
            }
        }
    }

    private var look by mutableStateOf("zest")

    @Test fun lookAtTheNewThemes() {
        SheetBlurForTests.on = true
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                QeftoScaffold(Side.Media, Destination.Library, Side.Media.tabs.map { GlassTab(it.route, it.label, it.icon) }, {}, ToastState(), TitleCollapse(),
                    topStart = { QeftoText("Media", style = Qefto.type.headline) },
                    topEnd = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { YouButton(null, null) {}; ProfileButton(null, null) {} } },
                    mini = { m -> Box(m.fillMaxWidth().height(64.dp).chromeGlass(RoundedCornerShape(22.dp))) { QeftoText("Record_2026-12-12", Modifier.padding(20.dp)) } },
                ) { _ -> Box(Modifier.fillMaxSize().qeftoBackdrop()) { Page() } }
                // The pop-up has its own window: the app window's picture is the page alone.
                Playback {}
            }
        }
        for (name in added) {
            QeftoStyle.set(Styles(bar = if (QeftoLooks.of(name).bar == BarKind.Meniscus) BarStyle.Meniscus else BarStyle.Glass))
            compose.runOnIdle { look = name }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(2_000)
            val page = shoot()
            val under = page
            val w = under.width; val h = under.height
            var blurred = under
            repeat(3) { blurred = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(blurred, w / 24, h / 24, true), w, h, true) }
            val pop = blurred.copy(Bitmap.Config.ARGB_8888, true)
            compose.runOnIdle {
                val canvas = Canvas(pop)
                val global = Class.forName("android.view.WindowManagerGlobal")
                @Suppress("UNCHECKED_CAST")
                val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
                views.filter { it !== context.window.decorView && it.isShown && it.width > 0 }.forEach { it.draw(canvas) }
            }
            save(Bitmap.createBitmap(w * 2, h, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawBitmap(page, 0f, 0f, null); drawBitmap(pop, w.toFloat(), 0f, null) } },
                "rc12-theme-$name")
        }
    }
}
