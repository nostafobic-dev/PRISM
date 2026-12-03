package dev.nostafobic.prism

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.ui.shell.PrismScaffold
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Switching tabs must not reset a section's saved UI state (scroll position, filters, search). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class TabStateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun savedStateSurvivesSwitchingAwayAndBack() {
        var route by mutableStateOf("a")
        val tabs = listOf(GlassTab("a", "A", R.drawable.ic_download), GlassTab("b", "B", R.drawable.ic_queue))
        compose.setContent {
            PrismTheme {
                PrismScaffold(tabs, route, { route = it }, ToastState(), brand = {}, actions = {}) { current ->
                    var taps by rememberSaveable { mutableIntStateOf(0) }
                    if (current == "a") GlassButton("A tapped $taps", { taps++ }) else PrismText("Section B")
                }
            }
        }
        compose.onNodeWithText("A tapped 0").performClick()
        compose.onNodeWithText("A tapped 1").assertExists()
        route = "b"
        compose.waitForIdle()
        compose.onNodeWithText("Section B").assertExists()
        compose.onNodeWithText("A tapped 1").assertDoesNotExist()
        route = "a"
        compose.waitForIdle()
        compose.onNodeWithText("A tapped 1").assertExists()
    }
}

class FrameStatsTest {
    @Test fun countsFramesJankAndSlowestPerSection() {
        FrameStats.reset()
        FrameStats.record("library", 8, jank = false)
        FrameStats.record("library", 40, jank = true)
        FrameStats.record("download", 12, jank = false)
        val stats = FrameStats.snapshot()
        assertEquals(FrameStats.Section(2, 1, 40), stats["library"])
        assertEquals(50.0, stats.getValue("library").jankPercent, 0.001)
        assertEquals("Library: 2 frames · 50.0 % janky · slowest 40 ms\nDownload: 1 frames · 0.0 % janky · slowest 12 ms", FrameStats.text())
        FrameStats.reset()
        assertEquals("No frames recorded yet.", FrameStats.text())
    }
}
