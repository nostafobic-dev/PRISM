package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalOnGlass
import dev.nostafobic.qefto.design.LocalPalette
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SheetBlurForTests
import dev.nostafobic.qefto.design.glassPalette
import dev.nostafobic.qefto.design.sheetGlass
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * rc16: the owner's three points of 2026-12-13: the app lock's timer (it locked at once), the theme chips too small
 * for what's drawn in them, and the example "You" screen's sectioned layout, across You and the pop-ups and settings
 * pages where it fits (N-282, N-283).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc16Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    @After fun reset() {
        AppLock.set(context, false)
        context.getSharedPreferences("qefto.lock", 0).edit().clear().commit()
        SheetBlurForTests.on = false
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The app's window with any pop-up window drawn over it. */
    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { it.draw(canvas) }
        }
        return bitmap
    }

    // ---------------------------------------------------------------------------------------------
    // App lock
    // ---------------------------------------------------------------------------------------------

    @Test fun theLockDecision() {
        val boot = 7
        assertTrue("never went to the background: a first start, or stopped while on screen", AppLock.shouldLock(null, 10_000, boot, 120_000))
        val away = AppLock.Away(at = 10_000, boot = boot, closed = false)
        assertFalse("30 s of 2 min", AppLock.shouldLock(away, 40_000, boot, 120_000))
        assertTrue("2 min of 2 min", AppLock.shouldLock(away, 130_000, boot, 120_000))
        assertTrue("When I leave", AppLock.shouldLock(away, 10_001, boot, 0))
        assertTrue("the phone restarted", AppLock.shouldLock(away, 40_000, boot + 1, 120_000))
        assertTrue("uptime went backwards (a restart where there's no boot count)", AppLock.shouldLock(away, 5_000, boot, 120_000))
        assertTrue("backed out of", AppLock.shouldLock(away.copy(closed = true), 40_000, boot, 120_000))
        assertTrue("closed from the recent apps", AppLock.shouldLock(away, 40_000, boot, 120_000, closedFromRecents = true))
    }

    @Test fun theDelayHoldsWhenAndroidClosesQeftoInTheBackground() {
        val app = context.application
        AppLock.set(app, true)
        AppLock.setAfter(app, 120_000)
        // A first start asks.
        AppLock.processStarted(app, closedFromRecents = false)
        AppLock.screenStarted(app)
        assertTrue("a first start asks", AppLock.locked.value)
        AppLock.unlock()
        // Leave for 30 s with the process kept: still open.
        AppLock.screenStopped(app, changing = false, closing = false)
        assertFalse("2 min: not on leaving", AppLock.locked.value)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(30))
        AppLock.screenStarted(app)
        assertFalse("30 s away", AppLock.locked.value)
        // Leave again; Android closes QEFTO's process; 40 s later it's opened again. The owner's bug: it locked here.
        AppLock.screenStopped(app, false, false)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(40))
        AppLock.processStarted(app, false)
        assertFalse("the process was closed, but only 40 s went by", AppLock.locked.value)
        AppLock.screenStarted(app)
        assertFalse("40 s away, in a new process", AppLock.locked.value)
        // Away 3 minutes, the process closed meanwhile: locked.
        AppLock.screenStopped(app, false, false)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(3))
        AppLock.processStarted(app, false)
        AppLock.screenStarted(app)
        assertTrue("3 min away", AppLock.locked.value)
        AppLock.unlock()
        // Closed from the recent apps: asks however soon.
        AppLock.screenStopped(app, false, false)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        AppLock.processStarted(app, closedFromRecents = true)
        AppLock.screenStarted(app)
        assertTrue("closed from the recent apps", AppLock.locked.value)
        AppLock.unlock()
        // Backed out of QEFTO: locks as it goes.
        AppLock.screenStopped(app, changing = false, closing = true)
        assertTrue("backed out", AppLock.locked.value)
        AppLock.unlock()
        AppLock.screenStarted(app)
        assertTrue("and asks when it's back", AppLock.locked.value)
        AppLock.unlock()
        // A rotation isn't leaving.
        AppLock.screenStopped(app, changing = true, closing = false)
        ShadowSystemClock.advanceBy(Duration.ofMinutes(5))
        AppLock.screenStarted(app)
        assertFalse("a rotation", AppLock.locked.value)
        // When I leave: at once.
        AppLock.setAfter(app, 0)
        AppLock.screenStopped(app, false, false)
        assertTrue("When I leave", AppLock.locked.value)
    }

    @Test fun aStopWithoutARecordIsTheLockCoversOwnCheck() {
        val app = context.application
        AppLock.set(app, true)
        AppLock.setAfter(app, 0)
        AppLock.processStarted(app, false)
        AppLock.screenStarted(app)
        AppLock.unlock()
        // The screen-lock page stopped QEFTO while the check was up: nothing was written, so coming back doesn't lock again.
        context.getSharedPreferences("qefto.lock", 0).edit().remove("awayAt").commit()
        AppLock.screenStarted(app)
        assertFalse(AppLock.locked.value)
    }

    // ---------------------------------------------------------------------------------------------
    // Theme previews and the icon grid
    // ---------------------------------------------------------------------------------------------

    @Test fun previewsAndIconsKeepTheirRoom() {
        assertEquals("the owner's sheet: four previews to a row", 4, themeColumns(296.dp, 8.dp))
        assertEquals("narrower than four 56 dp previews: three", 3, themeColumns(240.dp, 8.dp))
        assertEquals("six 48 dp icon cells", 6, iconColumns(296.dp))
        assertEquals("five where six would be under 48 dp", 5, iconColumns(280.dp))
        val keys = (QeftoLooks.light + QeftoLooks.dark).map { it.key }
        val order = iconOrder(keys, current = "orchid", day = "linen", night = "orchid")
        assertEquals("in use, then the day theme's", listOf("orchid", "linen"), order.take(2))
        assertEquals("every icon once", keys.toSet(), order.toSet())
        assertEquals(keys.size, order.size)
    }

    @Test fun theIconRowOpensToEveryIcon() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Orchid) {
                Column(Modifier.fillMaxSize().background(QeftoLooks.Orchid.palette.background).padding(16.dp).width(296.dp),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) { AppIconSettings() }
            }
        }
        compose.waitForIdle()
        fun icons() = compose.onAllNodes(hasContentDescription(" icon", substring = true)).fetchSemanticsNodes()
            .filter { node -> node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].none { it.startsWith("Show ") } }
        assertEquals("five, and the cell that opens the rest", 5, icons().size)
        compose.onNodeWithContentDescription("Show all 12 icons").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val all = icons()
        assertEquals(12, all.size)  // 2.1.0 (N-338): Crema and Gallery went; rc3 list part 7 (N-339): seven night themes for five
        val widths = all.map { it.boundsInRoot.width }
        val density = context.resources.displayMetrics.density
        assertTrue("every cell the same, at least 48 dp: $widths", widths.max() - widths.min() < 1.5f && widths.min() >= 48 * density - 1)
        save(frame(), "rc16-app-icons-open")
    }

    @Config(qualifiers = "w411dp-h1800dp-xxhdpi")
    @Test fun thePreviewsAtEveryWidthAndTextSize() {
        compose.setContent {
            val store = GrabStore.get(context)
            val prefs by store.settings.collectAsState()
            // The phone's text at its largest: the previews are sized in dp, so their insides keep their places.
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.6f)) {
                QeftoTheme(look = QeftoLooks.Linen) {
                    Column(Modifier.fillMaxSize().background(QeftoLooks.Linen.palette.background).padding(8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        listOf(240, 296, 380).forEach { w -> Box(Modifier.width(w.dp)) { ThemeGallery(store, prefs) } }
                    }
                }
            }
        }
        compose.waitForIdle()
        val previews = QeftoLooks.all.sumOf { look -> compose.onAllNodes(hasContentDescription("${look.name}. ${look.mood}")).fetchSemanticsNodes().size }
        assertEquals("every theme, three times", 3 * QeftoLooks.all.size, previews)
        save(frame(), "rc16-theme-previews")
    }

    // ---------------------------------------------------------------------------------------------
    // You, sectioned
    // ---------------------------------------------------------------------------------------------

    /** Every card of You at once, on glass as in the pop-up. */
    private fun everyCardOfYou(look: dev.nostafobic.qefto.design.QeftoLook, name: String) {
        val profile = CloudProfile("ISeeBlueZz", "IseeBlueZz")
        val store = GrabStore.get(context)
        store.setPreferences { it.copy(dayLook = "linen", nightLook = "orchid") }
        AppLock.set(context, true)
        AppLock.setAfter(context, 120_000)
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = look) {
                val p = look.palette
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(p.background, p.accent.copy(alpha = 0.5f), p.background)))) {
                    val shape = RoundedCornerShape(28.dp)
                    Column(Modifier.padding(16.dp).fillMaxWidth().sheetGlass(shape, true, p, GlassStyle.Default).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        // The calmer night (N-362): a night pop-up is solid, and what's on it draws as on the page.
                        CompositionLocalProvider(LocalPalette provides if (p.dark) p else glassPalette(p), LocalOnGlass provides !p.dark) {
                            YouCards(store, prefs, profile, null, Side.Media, {}, {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        save(frame(), "rc16-you-cards-$name")
    }

    @Config(qualifiers = "w411dp-h2800dp-xxhdpi")
    @Test fun lookAtEveryCardOfYouByDay() = everyCardOfYou(QeftoLooks.Linen, "light")

    @Config(qualifiers = "w411dp-h2800dp-xxhdpi")
    @Test fun lookAtEveryCardOfYouByNight() = everyCardOfYou(QeftoLooks.Orchid, "dark")

    /** The real pop-up, its top and after scrolling to App lock, with the glass on. */
    @Test fun lookAtTheYouSheet() {
        SheetBlurForTests.on = true
        val store = GrabStore.get(context)
        store.setPreferences { it.copy(dayLook = "linen", nightLook = "orchid", theme = "dark") }
        AppLock.set(context, true)
        AppLock.setAfter(context, 120_000)
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = QeftoLooks.Orchid) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(QeftoLooks.Orchid.palette.background, QeftoLooks.Orchid.palette.accent)))) {
                    YouSheet(store, prefs, CloudProfile("ISeeBlueZz", "IseeBlueZz"), null, Side.Media, {}, {}, {}, {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        save(frame(), "rc16-you-sheet-top")
        compose.onNodeWithText("Lock after").performScrollTo()
        compose.mainClock.advanceTimeBy(600)
        save(frame(), "rc16-you-sheet-lock")
    }
}
