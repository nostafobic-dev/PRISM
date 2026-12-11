package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChip
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassMenu
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.MenuItem
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.contrastRatio
import dev.nostafobic.prism.design.frostAlpha
import dev.nostafobic.prism.design.prismBackdrop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * rc5: the owner's rc2 test list, batch C: every pop-up a slide-up frosted sheet (a right side panel in landscape),
 * and frosted glass across the app (cards, wells, chips, buttons and selections; real blur under floating parts).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc5Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val density get() = context.resources.displayMetrics.density

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The page with the sheet's window drawn over it (the sheet fills the screen now, so it lands at 0, 0). */
    private fun dialogFrame(): Bitmap? {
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

    // -----------------------------------------------------------------------------------------------------------------
    // Item 7: pop-ups slide up
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun aPopUpIsASheetAtTheBottomAndADragDownClosesIt() {
        var open by mutableStateOf(true)
        var closed = 0
        // The themed page's silk drifts for ever: the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("voltage")) {
                Box(Modifier.fillMaxSize().prismBackdrop()) {
                    Column(Modifier.padding(PrismSpace.l, top = 80.dp), verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                        repeat(4) { GlassPanel { Note("A card behind the sheet, number $it.") } }
                    }
                    if (open) GlassDialog({ open = false; closed++ }, "Playback", actions = {
                        GlassButton("Done", { open = false }, kind = ButtonKind.Primary)
                    }) {
                        Note("Speed, sleep timer and the rest.")
                        GlassSegmented(listOf("0.5" to "0.5×", "1" to "1×", "2" to "2×"), "1", {})
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val height = context.resources.displayMetrics.heightPixels
        val title = compose.onNodeWithText("Playback").fetchSemanticsNode().boundsInRoot
        val done = compose.onNodeWithText("Done").fetchSemanticsNode().boundsInRoot
        assertTrue("it sits at the bottom (title at ${title.top} of $height)", title.top > height * 0.5f)
        assertTrue("its answers at the bottom", done.bottom > height * 0.8f)
        dialogFrame()?.let { save(it, "rc5-sheet-voltage") }
        compose.onNodeWithText("Playback").performTouchInput { swipeDown(startY = centerY, endY = centerY + 900f, durationMillis = 200) }
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        assertEquals("dragged down, it closed", 1, closed)
    }

    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    @Test fun inLandscapeItIsARightSidePanel() {
        compose.setContent {
            PrismTheme(look = PrismLooks.of("dark")) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    GlassDialog({}, "Audio and subtitles") { Note("English · Off") }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val width = context.resources.displayMetrics.widthPixels
        val title = compose.onNodeWithText("Audio and subtitles").fetchSemanticsNode().boundsInRoot
        assertTrue("on the right (title at ${title.left} of $width)", title.left > width * 0.5f)
        dialogFrame()?.let { save(it, "rc5-side-panel") }
    }

    @Test fun menusAndChoicesAreSheetsToo() {
        var picked = ""
        var menu by mutableStateOf(true)
        compose.setContent {
            PrismTheme(look = PrismLooks.of("light")) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    if (menu) GlassMenu(listOf(MenuItem(R.drawable.ic_share, "Share") { picked = "share" },
                        MenuItem(R.drawable.ic_trash, "Delete", danger = true) { picked = "delete" }), { menu = false })
                    else GlassSelect("Quality", "720", listOf("480" to "480p", "720" to "720p", "1080" to "1080p"), { picked = it },
                        Modifier.padding(PrismSpace.l))
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        val height = context.resources.displayMetrics.heightPixels
        assertTrue("the menu rises at the bottom", compose.onNodeWithText("Share").fetchSemanticsNode().boundsInRoot.top > height * 0.6f)
        dialogFrame()?.let { save(it, "rc5-menu-light") }
        compose.onNodeWithText("Share").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals("share", picked)
        assertTrue(!menu)
        compose.onNodeWithText("720p").performClick()
        compose.mainClock.advanceTimeBy(800)
        // The choices come up on a sheet titled by the field.
        assertTrue(compose.onNodeWithText("1080p").fetchSemanticsNode().boundsInRoot.top > height * 0.6f)
        compose.onNodeWithText("1080p").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals("1080", picked)
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Item 8: frosted glass
    // -----------------------------------------------------------------------------------------------------------------

    /**
     * Frosted cards let the page through: their words must still read over the brightest the page gets behind them
     * (its colour, or a glow of the silk at its strongest), in every theme.
     */
    @Test fun frostedCardsKeepTheirWordsReadable() {
        val problems = mutableListOf<String>()
        for (look in PrismLooks.all) {
            val p = look.palette
            val dark = p.dark
            // What can be behind a card: the page, or the page under one of the silk's glows at its strongest.
            val glows = look.silk.zip(listOf(if (dark) 0.26f else 0.22f, if (dark) 0.18f else 0.14f, if (dark) 0.55f else 0.45f))
            val behind = listOf(p.background) + glows.map { (c, a) -> lerp(p.background, c, a) }
            for (well in listOf(false, true)) {
                val fill = if (well) p.well else p.surface
                val a = frostAlpha(look, well, solid = false)
                assertTrue("${look.key}: frosted, not solid ($a)", a < 1f)
                // As readable as on the solid colour (4.5:1 for text, 3:1 for muted words, or the solid colour's own when lower).
                val inkGoal = minOf(4.5f, contrastRatio(p.ink, fill)) - 0.02f
                val mutedGoal = minOf(3f, contrastRatio(p.muted, fill)) - 0.02f
                for (under in behind) {
                    val card = lerp(under, fill, a)
                    val ink = contrastRatio(p.ink, card)
                    val muted = contrastRatio(p.muted, card)
                    if (ink < inkGoal) problems += "${look.key} ${if (well) "well" else "card"} ink $ink < $inkGoal over $under"
                    if (muted < mutedGoal) problems += "${look.key} ${if (well) "well" else "card"} muted $muted < $mutedGoal over $under"
                }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test fun lookAtTheFrostedGlassInSixThemes() {
        var key by mutableStateOf("light")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of(key)) {
                Box(Modifier.fillMaxSize().prismBackdrop()) {
                    Column(Modifier.fillMaxWidth().padding(PrismSpace.l, top = 60.dp), verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                        GlassSegmented(listOf("send" to "Send", "receive" to "Receive", "clip" to "Clipboard"), "receive", {}, Modifier.fillMaxWidth())
                        GlassPanel {
                            PrismText("Holiday.mp4", style = dev.nostafobic.prism.design.Prism.type.headline)
                            Note("From Pixel 8 · 4.2 MB · 1.0 MB of 4.2 MB")
                            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                                GlassButton("Open", {}, Modifier.weight(1f), kind = ButtonKind.Primary)
                                GlassButton("Copy", {}, Modifier.weight(1f), kind = ButtonKind.Secondary)
                                GlassButton("Stop", {}, Modifier.weight(1f), kind = ButtonKind.Danger)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) { GlassChip("Video"); GlassChip("4.2 MB"); GlassChip("Received") }
                        GlassPanel { Note("Another card, to see the page's glow through the glass.") }
                    }
                }
            }
        }
        for (look in listOf("light", "dark", "voltage", "sorbet", "polar", "kiln")) {
            key = look
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(600)
            save(frame(), "rc5-glass-$look")
        }
    }
}
