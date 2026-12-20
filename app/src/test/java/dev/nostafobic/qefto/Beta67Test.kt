package dev.nostafobic.qefto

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
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SurfaceKind
import dev.nostafobic.qefto.design.qeftoBackdrop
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
        QeftoLooks.all.forEach { look ->
            val p = look.palette
            // Solid-card themes keep notes on their cards; the page only needs to be legible (3:1). Elsewhere cards
            // are glass over the page, so both count.
            val page = if (look.surface == SurfaceKind.Flat) 3f else 4.5f
            // 2.1.0 rc3 list part 7 (N-339): a theme with light cards on a dark page has the cards' own status colours.
            val k = p.cards ?: p
            listOf(Triple("success", p.success, k.success), Triple("caution", p.caution, k.caution), Triple("fault", p.fault, k.fault)).forEach { (role, c, onCard) ->
                assertTrue("${look.name} $role on cards: ${contrast(onCard, k.surface)}", contrast(onCard, k.surface) >= 4.5f)
                assertTrue("${look.name} $role on the page: ${contrast(c, p.background)}", contrast(c, p.background) >= page)
                // Not mistaken for the theme's titles or buttons (rc19: Kiln, whose clay allowed no other red, is gone).
                assertTrue("${look.name} $role vs title", distance(c, p.title) > 0.18f)
                assertTrue("${look.name} $role vs accent", distance(c, p.accent) > 0.18f)
            }
            // The three tell apart from one another.
            assertTrue(look.name, distance(p.success, p.fault) > 0.25f && distance(p.success, p.caution) > 0.2f && distance(p.caution, p.fault) > 0.12f)
        }
    }

    @Test fun statusNotesInEveryTheme() {
        var look by mutableStateOf(QeftoLooks.Light)
        compose.mainClock.autoAdvance = false // the themes' backdrop keeps moving
        compose.setContent {
            key(look.key) {
                QeftoTheme(look = look) {
                    Column(Modifier.fillMaxSize().qeftoBackdrop().padding(QeftoSpace.l)) {
                        GlassPanel(Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                                QeftoText("Tailscale · ${look.name}", style = dev.nostafobic.qefto.design.Qefto.type.headline)
                                Note("Tailscale is connected on this phone (100.107.221.58). Start the hub so devices in your Tailscale network can reach it.", QeftoColors.Success)
                                Note("Join Wi-Fi or turn on this phone's hotspot first, so other devices can reach it.", QeftoColors.Caution)
                                Note("That isn't a QEFTO broadcast link.", QeftoColors.Fault)
                                Note("Sent · Pixel 8 can save it in the browser", QeftoColors.Mint)
                                GlassButton("Delete from cloud", {}, kind = ButtonKind.Danger)
                            }
                        }
                    }
                }
            }
        }
        QeftoLooks.all.forEach { l ->
            compose.runOnIdle { look = l }
            compose.waitForIdle() // the new theme is composed from here
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            val root = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            compose.runOnIdle { root.draw(Canvas(bitmap)) }
            val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
            File(folder, "beta67-status-${l.key}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
