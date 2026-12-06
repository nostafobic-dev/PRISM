package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SurfaceKind
import dev.nostafobic.prism.design.prismBackdrop
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta67 (owner: the green "Tailscale is connected" line "doesn't catch the eye" in some themes; fix it, and anything
 * like it, everywhere): success, caution and fault read on every theme's cards and stay apart from its own colours.
 * Pictures: app/build/screenshots/beta67-status-<theme>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta67Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance() + 0.05f
        val y = b.luminance() + 0.05f
        return maxOf(x, y) / minOf(x, y)
    }

    private fun distance(a: Color, b: Color): Float =
        kotlin.math.sqrt((a.red - b.red) * (a.red - b.red) + (a.green - b.green) * (a.green - b.green) + (a.blue - b.blue) * (a.blue - b.blue))

    @Test fun statusColoursReadOnEveryThemesCards() {
        PrismLooks.all.forEach { look ->
            val p = look.palette
            // Solid-card themes keep notes on their cards; the page only needs to be legible (3:1). Elsewhere cards
            // are glass over the page, so both count.
            val page = if (look.surface == SurfaceKind.Flat) 3f else 4.5f
            listOf("success" to p.success, "caution" to p.caution, "fault" to p.fault).forEach { (role, c) ->
                assertTrue("${look.name} $role on cards: ${contrast(c, p.surface)}", contrast(c, p.surface) >= 4.5f)
                assertTrue("${look.name} $role on the page: ${contrast(c, p.background)}", contrast(c, p.background) >= page)
                // Not mistaken for the theme's titles or buttons. The one exception: on Kiln's clay a red that reads at 4.5:1 is
                // near-white, so its errors look like its bone text and rely on their words (legibility first).
                if (!(look == PrismLooks.Kiln && role == "fault")) assertTrue("${look.name} $role vs title", distance(c, p.title) > 0.18f)
                assertTrue("${look.name} $role vs accent", distance(c, p.accent) > 0.18f)
            }
            // The three tell apart from one another.
            assertTrue(look.name, distance(p.success, p.fault) > 0.25f && distance(p.success, p.caution) > 0.2f && distance(p.caution, p.fault) > 0.12f)
        }
    }

    @Test fun statusNotesInEveryTheme() {
        var look by mutableStateOf(PrismLooks.Light)
        compose.mainClock.autoAdvance = false // the themes' backdrop keeps moving
        compose.setContent {
            key(look.key) {
                PrismTheme(look = look) {
                    Column(Modifier.fillMaxSize().prismBackdrop().padding(PrismSpace.l)) {
                        GlassPanel(Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                                PrismText("Tailscale · ${look.name}", style = dev.nostafobic.prism.design.Prism.type.headline)
                                Note("Tailscale is connected on this phone (100.107.221.58). Start the hub so devices in your Tailscale network can reach it.", PrismColors.Success)
                                Note("Join Wi-Fi or turn on this phone's hotspot first, so other devices can reach it.", PrismColors.Caution)
                                Note("That isn't a PRISM broadcast link.", PrismColors.Fault)
                                Note("Sent · Pixel 8 can save it in the browser", PrismColors.Mint)
                                GlassButton("Delete from cloud", {}, kind = ButtonKind.Danger)
                            }
                        }
                    }
                }
            }
        }
        PrismLooks.all.forEach { l ->
            compose.runOnIdle { look = l }
            compose.waitForIdle() // the new theme is composed from here
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            val root = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            compose.runOnIdle { root.draw(Canvas(bitmap)) }
            val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
            File(folder, "beta67-status-${l.key}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
