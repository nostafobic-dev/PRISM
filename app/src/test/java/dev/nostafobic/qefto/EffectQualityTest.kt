package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.metrics.performance.FrameDataApi31
import dev.nostafobic.qefto.design.BUTTON_FROST_BASIC
import dev.nostafobic.qefto.design.BUTTON_FROST_DARK
import dev.nostafobic.qefto.design.BUTTON_FROST_LIGHT
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EffectLevel
import dev.nostafobic.qefto.design.Effects
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassFab
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassPillButton
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalEffects
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoEffects
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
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
import java.io.File
import kotlin.math.abs

/**
 * 2.1.0 adaptive effect quality (the owner's prompt, docs/redesign/ADAPTIVE-QUALITY-PROMPT.md; N-341): Auto's decisions
 * on a clock of its own, where it starts on different phones, the ceilings, a locked level that nothing overrides, the
 * three levels drawn in several themes, and You → Style → Effects. Pictures: app/build/screenshots/effects-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class EffectQualityTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var clock = 0L
    private fun governor(start: EffectLevel = EffectLevel.High, ceiling: EffectLevel = EffectLevel.High) = EffectGovernor(start, ceiling) { clock }

    /** One window of frames, [slow] of them slow to draw; whether the level changed. */
    private fun EffectGovernor.window(slow: Int, check: () -> Unit = {}): Boolean {
        var changed = false
        repeat(EffectGovernor.WINDOW) { changed = frame(it < slow, check) || changed }
        return changed
    }

    @After fun reset() {
        EffectQuality.useForTests(null)
        EffectQuality.choose("auto")
        QeftoEffects.set(EffectLevel.High)
    }

    @Test fun neverDownOnOneSlowFrameOrOneSlowWindow() {
        val g = governor(); clock = 10_000
        assertFalse(g.window(slow = 1))
        // A whole window of slow frames once (a page opening, a heavy picture) isn't sustained.
        assertFalse(g.window(slow = EffectGovernor.WINDOW))
        assertFalse(g.window(slow = 0))
        assertFalse(g.window(slow = EffectGovernor.WINDOW))
        assertEquals(EffectLevel.High, g.level)
        // Two slow windows in a row are.
        assertTrue(g.window(slow = EffectGovernor.SLOW))
        assertEquals(EffectLevel.Balanced, g.level)
        assertEquals(EffectLevel.Balanced, g.learned)
    }

    @Test fun oneStepAtATimeAndItSettlesFirst() {
        val g = governor(); clock = 10_000
        g.window(30); g.window(30)
        assertEquals(EffectLevel.Balanced, g.level)
        // Right after a change: the next window isn't judged, and nothing steps down before SETTLE_MS.
        clock += 1_000
        repeat(4) { assertFalse(g.window(EffectGovernor.WINDOW)) }
        assertEquals(EffectLevel.Balanced, g.level)
        clock += EffectGovernor.SETTLE_MS
        assertTrue(g.window(EffectGovernor.WINDOW))
        assertEquals(EffectLevel.Basic, g.level)
        // Basic is the floor.
        clock += 60_000
        repeat(6) { assertFalse(g.window(EffectGovernor.WINDOW)) }
        assertEquals(EffectLevel.Basic, g.level)
    }

    @Test fun upOnlyAfterALongCalmAndTheWait() {
        val g = governor(start = EffectLevel.Balanced); clock = 30_000
        repeat(EffectGovernor.UP_AFTER + 2) { assertFalse(g.window(0)) }
        assertEquals("calm, but not a minute at this level yet", EffectLevel.Balanced, g.level)
        clock = EffectGovernor.RESTORE_WAIT_MS + 1
        assertTrue(g.window(1))
        assertEquals(EffectLevel.High, g.level)
        assertEquals(EffectLevel.High, g.learned)
        // A window in between (neither calm nor slow) starts the calm over.
        val h = governor(start = EffectLevel.Basic); clock = 0
        repeat(EffectGovernor.UP_AFTER - 1) { h.window(0) }
        h.window(5)
        clock = EffectGovernor.RESTORE_WAIT_MS * 2
        assertFalse(h.window(0))
        assertEquals(EffectLevel.Basic, h.level)
    }

    @Test fun comingBackDownSoonAfterGoingUpDoublesTheWait() {
        val g = governor(start = EffectLevel.Balanced); clock = 0
        repeat(EffectGovernor.UP_AFTER) { g.window(0) }
        clock = 61_000
        assertTrue(g.window(0))
        assertEquals(EffectLevel.High, g.level)
        // High didn't keep up after all: down again within FLAP_MS, and the next try waits twice as long.
        clock = 70_000
        g.window(0) // the settle window
        g.window(20); assertTrue(g.window(20))
        assertEquals(EffectLevel.Balanced, g.level)
        assertEquals(EffectGovernor.RESTORE_WAIT_MS * 2, g.restoreWait)
        clock = 70_000 + EffectGovernor.RESTORE_WAIT_MS + 1
        repeat(EffectGovernor.UP_AFTER + 1) { assertFalse(g.window(0)) }
        clock = 70_000 + EffectGovernor.RESTORE_WAIT_MS * 2 + 1
        assertTrue(g.window(0))
        assertEquals(EffectLevel.High, g.level)
    }

    @Test fun heatMemoryAndBatterySaverAreCeilings() {
        val g = governor(); clock = 10_000
        assertTrue(g.limits(thermal = thermalCeiling(PowerManager.THERMAL_STATUS_MODERATE)))
        assertEquals(EffectLevel.Balanced, g.level)
        assertTrue(g.limits(thermal = thermalCeiling(PowerManager.THERMAL_STATUS_SEVERE)))
        assertEquals(EffectLevel.Basic, g.level)
        // Cooled down: no jump back, it climbs one step at a time after calm frames.
        assertFalse(g.limits(thermal = thermalCeiling(PowerManager.THERMAL_STATUS_NONE)))
        assertEquals(EffectLevel.Basic, g.level)
        assertEquals("the heat isn't the frames' doing", EffectLevel.High, g.learned)
        clock += EffectGovernor.RESTORE_WAIT_MS + 1
        repeat(EffectGovernor.UP_AFTER + 1) { g.window(0) }
        assertEquals(EffectLevel.Balanced, g.level)
        // Battery saver holds it at Balanced however calm.
        g.limits(saver = EffectLevel.Balanced)
        clock += EffectGovernor.RESTORE_WAIT_MS * 10
        repeat(EffectGovernor.UP_AFTER * 3) { g.window(0) }
        assertEquals(EffectLevel.Balanced, g.level)
        // A memory warning found just before a step up takes it down instead.
        g.limits(saver = EffectLevel.High)
        clock += EffectGovernor.RESTORE_WAIT_MS * 10
        var changed = false
        repeat(EffectGovernor.UP_AFTER + 1) { changed = g.window(0) { g.limits(memory = EffectLevel.Basic) } || changed }
        assertTrue(changed)
        assertEquals(EffectLevel.Basic, g.level)

        assertEquals(EffectLevel.High, thermalCeiling(PowerManager.THERMAL_STATUS_LIGHT))
        assertEquals(EffectLevel.Basic, thermalCeiling(PowerManager.THERMAL_STATUS_SHUTDOWN))
        @Suppress("DEPRECATION")
        assertEquals(EffectLevel.Balanced, memoryCeiling(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertEquals(null, memoryCeiling(android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
    }

    @Test fun whereAutoStartsOnDifferentPhones() {
        fun start(lowRam: Boolean = false, heap: Int = 256, memMb: Long = 7_400, cores: Int = 8, pc: Int = 0) =
            assessDevice(DeviceSignals(lowRam, heap, memMb, cores, pc))
        // N-366: without a performance class nothing starts at High, however much memory and however many cores; it may
        // climb there on its frames.
        assertEquals(DeviceStart(EffectLevel.Balanced, EffectLevel.High), start())
        assertEquals(DeviceStart(EffectLevel.Balanced, EffectLevel.High), start(heap = 512, memMb = 15_000, cores = 8))
        assertEquals(DeviceStart(EffectLevel.High, EffectLevel.High), start(heap = 128, memMb = 3_600, cores = 4, pc = Build.VERSION_CODES.S))
        // An Android Go phone never draws High.
        assertEquals(DeviceStart(EffectLevel.Basic, EffectLevel.Balanced), start(lowRam = true, pc = Build.VERSION_CODES.TIRAMISU))
        // Lots of memory alone isn't enough.
        assertEquals(EffectLevel.Balanced, start(heap = 128, memMb = 12_000, cores = 4).start)
        assertEquals(EffectLevel.Balanced, start(heap = 192, memMb = 3_600, cores = 8).start)
        assertEquals(EffectLevel.Basic, start(heap = 96, memMb = 1_800, cores = 4).start)
        // Where Android says nothing, nothing counts against the phone.
        assertEquals(EffectLevel.Balanced, start(heap = 0, memMb = 0, cores = 0).start)
        // A learned level never goes past the phone's ceiling.
        assertEquals(EffectLevel.Balanced, EffectGovernor(EffectLevel.High, EffectLevel.Balanced) { 0L }.level)
    }

    /** A frame whose drawing (render thread and GPU) took 27 ms of a 16.7 ms deadline. */
    private fun drawingBound() = FrameDataApi31(0, 3_000_000, 8_000_000, 30_000_000, 13_333_333, true, emptyList())
    /** A frame late because the app's own work took 30 ms; the drawing took 6. */
    private fun mainThreadBound() = FrameDataApi31(0, 30_000_000, 33_000_000, 36_000_000, 19_333_333, true, emptyList())

    @Test fun aLockedLevelIsNeverOverriddenAndOnlyTheDrawingCounts() {
        val g = governor(); clock = 10_000
        EffectQuality.useForTests(g)
        EffectQuality.choose("high")
        repeat(EffectGovernor.WINDOW * 4) { EffectQuality.frame(drawingBound()) }
        assertEquals(EffectLevel.High, QeftoEffects.level)
        assertEquals("frames aren't even counted while locked", EffectLevel.High, g.level)
        EffectQuality.choose("basic")
        assertEquals(EffectLevel.Basic, QeftoEffects.level)
        EffectQuality.choose("balanced")
        assertEquals(EffectLevel.Balanced, QeftoEffects.level)
        EffectQuality.choose("auto")
        assertEquals(EffectLevel.High, QeftoEffects.level)
        // Late frames that the app's own work made late aren't the effects' fault.
        repeat(EffectGovernor.WINDOW * 4) { EffectQuality.frame(mainThreadBound()) }
        assertEquals(EffectLevel.High, QeftoEffects.level)
        repeat(EffectGovernor.WINDOW * 2) { EffectQuality.frame(drawingBound()) }
        assertEquals(EffectLevel.Balanced, QeftoEffects.level)
        assertEquals(EffectLevel.Balanced, EffectQuality.autoLevel.value)
        // Locking High again shows High at once, whatever Auto found.
        EffectQuality.choose("high")
        assertEquals(EffectLevel.High, QeftoEffects.level)
        assertEquals(EffectLevel.Balanced, EffectQuality.autoLevel.value)
    }

    @Test fun theChoiceIsKeptAndAutoIsTheDefault() {
        assertEquals("auto", Preferences().effects)
        assertEquals(EffectsChoice.Auto, EffectsChoice.of("something else"))
        assertEquals(listOf("Auto", "High", "Balanced", "Basic"), EffectsChoice.entries.map { it.label })
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(effects = "basic") }
        assertEquals(EffectLevel.Basic, QeftoEffects.level)
        assertEquals("basic", store.settings.value.effects)
        store.setPreferences { it.copy(effects = "auto") }
        assertEquals(EffectLevel.High, QeftoEffects.level)
    }

    @Test fun theThemeFollowsTheLevelAndBasicHasNoLiveBlur() {
        var seen: Pair<GlassQuality, Effects>? = null
        var look by mutableStateOf("dark")
        compose.setContent {
            QeftoTheme(glass = GlassStyle(quality = GlassQuality.Backdrop), look = QeftoLooks.of(look)) {
                seen = Qefto.glass.quality to LocalEffects.current
            }
        }
        compose.waitForIdle()
        assertEquals(GlassQuality.Backdrop to Effects.High, seen)
        QeftoEffects.set(EffectLevel.Balanced)
        compose.waitForIdle()
        assertEquals(GlassQuality.Backdrop to Effects.Balanced, seen)
        QeftoEffects.set(EffectLevel.Basic)
        compose.waitForIdle()
        assertEquals(GlassQuality.Static to Effects.Basic, seen)
        // Changing the level never changes the theme, nor the theme the level.
        look = "orchid"
        compose.waitForIdle()
        assertEquals(GlassQuality.Static to Effects.Basic, seen)
        assertEquals(EffectLevel.Basic, QeftoEffects.level)
        // Basic's glass covers more of what's behind than High's, so its words read at least as well.
        assertTrue(BUTTON_FROST_BASIC > BUTTON_FROST_LIGHT && BUTTON_FROST_BASIC > BUTTON_FROST_DARK)
    }

    private fun shot(name: String?, advance: Long = 1_000): Bitmap {
        compose.mainClock.advanceTimeBy(advance)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        if (name != null) {
            val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return bitmap
    }

    private val density get() = compose.activity.resources.displayMetrics.density
    private fun grey(c: Int) = (android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c)) / 3f

    @Test fun theMainActionsShadowByLevel() {
        var level by mutableStateOf(EffectLevel.High)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                CompositionLocalProvider(LocalEffects provides Effects.of(level)) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background).padding(40.dp)) {
                        GlassButton("Unlock", {}, Modifier.width(300.dp).testTag("main"), kind = ButtonKind.Primary)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val b = compose.onNodeWithTag("main").fetchSemanticsNode().boundsInRoot
        // N-344: 300 dp wide, the button is drawn 44 dp tall in its 48 dp, so its drawn bottom is 2 dp up. N-349: its shadow
        // by day is a hairline (3 dp blur, 1 dp drop), read 1 dp under the drawn bottom (rc7's 6 dp shadow was read 4.5 dp under).
        val x = b.center.x.toInt(); val y = (b.bottom - 1f * density).toInt()
        val page = QeftoLooks.of("light").palette.background.toArgb()
        fun under(name: String? = null) = shot(name, 300).getPixel(x, y)
        fun pressedUnder(): Float {
            compose.onNodeWithTag("main").performTouchInput { down(center) }
            val held = grey(shot(null, 200).getPixel(x, y))
            compose.onNodeWithTag("main").performTouchInput { up() }
            shot(null, 600)
            return held
        }
        val high = under()
        assertTrue("High: a shadow under it (${grey(page)} / ${grey(high)})", grey(page) - grey(high) >= 3f)
        assertTrue("High: the shadow lowers while held", pressedUnder() - grey(high) >= 2f)
        level = EffectLevel.Balanced
        compose.waitForIdle()
        val balanced = under()
        assertTrue("Balanced: still a shadow", grey(page) - grey(balanced) >= 3f)
        val balancedHeld = pressedUnder()
        assertTrue("Balanced: it stays put while held ($balancedHeld / ${grey(balanced)}, page ${grey(page)}, High ${grey(high)})", abs(balancedHeld - grey(balanced)) <= 1f)
        level = EffectLevel.Basic
        compose.waitForIdle()
        assertTrue("Basic: no shadow", abs(grey(under()) - grey(page)) <= 1f)
    }

    @Test fun threeLevelsInSeveralThemes() {
        var key by mutableStateOf("light")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(key)) {
                Row(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    EffectLevel.entries.reversed().forEach { level ->
                        CompositionLocalProvider(LocalEffects provides Effects.of(level)) {
                            Column(Modifier.weight(1f).fillMaxHeight().padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                QeftoText("${QeftoLooks.of(key).name} · ${level.label}", style = Qefto.type.label, maxLines = 1)
                                GlassPanel {
                                    GlassButton("Unlock", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Primary)
                                    GlassButton("Copy", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_copy)
                                    GlassButton("Delete", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Danger)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        GlassIconButton(R.drawable.ic_search, "Search", {})
                                        GlassChoiceChip("All", true, {})
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    GlassIconButton(R.drawable.ic_more, "More", {})
                                    GlassPillButton(R.drawable.ic_folder, "Albums", {})
                                }
                                GlassButton("Sort again", {}, icon = R.drawable.ic_copy)
                                Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(QeftoRadius.media))
                                    .background(Brush.linearGradient(listOf(Color(0xFFF2F2F2), Color(0xFFE0A030), Color(0xFF2050C0), Color(0xFF101418))))) {
                                    Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        GlassIconButton(R.drawable.ic_play, "Play", {})
                                        GlassIconButton(R.drawable.ic_share, "Share", {})
                                    }
                                    Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) { GlassFab(R.drawable.ic_add, "Add", {}) }
                                }
                            }
                        }
                    }
                }
            }
        }
        listOf("light", "dark", "linen", "murano", "zest", "orchid", "jade").forEach { key = it; shot("effects-$it") }
    }

    @Test fun youStyleEffects() {
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(motion = "classic", bar = "glass", effects = "auto") }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = QeftoLooks.Dark) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) { StylePicker(store, prefs) }
            }
        }
        shot("effects-style-auto", 800)
        compose.onNodeWithText("Auto · High").assertExists()
        compose.onNodeWithContentDescription("Basic effects", substring = true).performClick()
        shot("effects-style-basic", 800)
        assertEquals("basic", store.settings.value.effects)
        assertEquals(EffectLevel.Basic, QeftoEffects.level)
        compose.onNodeWithText(EffectsChoice.Basic.mood).assertExists()
        compose.onNodeWithContentDescription("Auto effects", substring = true).performClick()
        shot(null, 800)
        assertEquals(EffectLevel.High, QeftoEffects.level)
        store.setPreferences { it.copy(effects = "auto") }
    }
}
