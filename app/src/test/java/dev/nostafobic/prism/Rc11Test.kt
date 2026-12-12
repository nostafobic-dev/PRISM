package dev.nostafobic.prism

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
import dev.nostafobic.prism.design.prismBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.BarStyle
import dev.nostafobic.prism.design.GlassQuality
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.ui.shell.LocalPagePadding
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismStyle
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.Styles
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.chromeGlass
import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.PrismScaffold
import dev.nostafobic.prism.ui.shell.Side
import dev.nostafobic.prism.ui.shell.TitleCollapse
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

    @After fun reset() { PrismStyle.set(Styles()) }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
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
            PrismText("VIDEOS", style = Prism.type.largeTitle)
            repeat(5) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(2) { col ->
                        Column(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth().height(110.dp).background(colours[(row * 2 + col) % colours.size], RoundedCornerShape(22.dp))) {
                                Box(Modifier.padding(14.dp).size(60.dp, 30.dp).background(Color.White, RoundedCornerShape(15.dp)))
                            }
                            PrismText("Record_2026-12-0${row + col}", style = Prism.type.body, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    private var look by mutableStateOf("light")

    private fun frame(bar: BarStyle, mini: Boolean = true) {
        PrismStyle.set(Styles(bar = bar))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                PrismScaffold(Side.Cloud, Destination.Cloud, Side.Cloud.tabs.map { GlassTab(it.route, it.label, it.icon) }, {}, ToastState(), TitleCollapse(),
                    topStart = { PrismText("Cloud", style = Prism.type.headline) },
                    topEnd = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { YouButton(null, null) {}; ProfileButton(null, null) {} } },
                    mini = if (mini) ({ m -> Box(m.fillMaxWidth().height(64.dp).chromeGlass(RoundedCornerShape(22.dp))) { PrismText("Record_2026-12-11", Modifier.padding(20.dp)) } }) else null,
                ) { _ -> BusyPage() }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
    }

    @Test fun lookAtTheFrostedChrome() {
        frame(BarStyle.Glass)
        for (bar in listOf(BarStyle.Glass, BarStyle.Meniscus)) {
            PrismStyle.set(Styles(bar = bar))
            compose.waitForIdle()
            for (key in listOf("light", "dark", "kiln", "matcha", "voltage", "crema")) {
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
            PrismTheme(look = PrismLooks.of(look), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().sidesBlur(state, true).prismBackdrop()) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalPagePadding provides androidx.compose.foundation.layout.PaddingValues(top = 90.dp)) {
                            BusyPage()
                        }
                        PrismText(side.title, Modifier.padding(20.dp, 40.dp), style = Prism.type.headline)
                    }
                    SidesMenu(state, side) { side = it; reducedPick(it) }
                }
            }
        }
    }

    @Test fun lookAtTheFrostedSidesMenuAndItsGrow() {
        val state = SidesMenuState()
        sides(state)
        for (key in listOf("dark", "light", "kiln", "matcha")) {
            compose.runOnIdle { look = key; side = Side.Hub; state.open = true }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_800)
            shoot("rc11-sides-$key")
            if (key == "dark" || key == "kiln") {
                compose.onNodeWithText("Cloud").performClick()
                for (t in listOf(120, 220, 330, 420, 600)) {
                    compose.mainClock.advanceTimeBy((if (t == 120) 120 else 100).toLong())
                    shoot("rc11-sides-$key-grow-$t")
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
}
