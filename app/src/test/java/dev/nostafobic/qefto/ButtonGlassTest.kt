package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.toArgb
import dev.nostafobic.qefto.design.QeftoRadius
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassFab
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassPillButton
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * 2.1.0 buttons (STATUS › Bucket list 7, the owner's prompt of 2026-12-20): every kind of button in every theme, on a
 * card, on the page and over a picture; pills and circles again since the owner's rc5 list (item 1). Pictures:
 * app/build/screenshots/buttons-<theme>-<theme>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ButtonGlassTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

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

    private fun near(a: Int, b: Int, by: Int = 10) =
        abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) <= by && abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) <= by &&
            abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)) <= by

    private val density get() = compose.activity.resources.displayMetrics.density

    /** One main action, 300 dp wide, on a plain page in Light: its box in pixels, and the page's colour. */
    private fun mainAction(): Pair<android.graphics.Rect, Int> {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background).padding(40.dp)) {
                    GlassButton("Unlock", {}, Modifier.width(300.dp).testTag("main"), kind = ButtonKind.Primary)
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val b = compose.onNodeWithTag("main").fetchSemanticsNode().boundsInRoot
        return android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()) to QeftoLooks.of("light").palette.background.toArgb()
    }

    @Test fun buttonsArePillsAndCirclesAgain() {
        // The owner's rc5 list (item 1): N-340's rounded rectangles (12, 10, 14, 16 dp) went; every button is fully round.
        listOf(QeftoRadius.button, QeftoRadius.buttonCompact, QeftoRadius.iconButton, QeftoRadius.fab).forEach { assertTrue(it >= 500.dp) }
        val (box, page) = mainAction()
        val bitmap = shot(null, 0)
        val accent = QeftoLooks.of("light").palette.accent.toArgb()
        // 3 dp in and 8 dp down from the corner: inside a 12 dp corner, outside a capsule's (half the button's height).
        val x = box.left + (3 * density).toInt(); val y = box.top + (8 * density).toInt()
        assertTrue("the end is a capsule's", !near(bitmap.getPixel(x, y), accent, 40))
        // The capsule's round end still reaches the edge halfway down.
        assertTrue("the end reaches the edge", near(bitmap.getPixel(box.left + (2 * density).toInt(), box.centerY()), accent, 40))
        assertTrue(near(bitmap.getPixel(box.left - (6 * density).toInt(), box.centerY()), page))
    }

    @Test fun aPressTintsWithoutShrinkingAndLeavesNoRing() {
        val (box, page) = mainAction()
        val before = shot(null, 0)
        // 1 dp inside the left edge, halfway down: a 0.955 squish would pull the edge 7 dp in, off this point.
        val edgeX = box.left + (1.5f * density).toInt()
        val middle = android.graphics.Point(box.centerX(), box.centerY() + (14 * density).toInt())
        compose.onNodeWithTag("main").performTouchInput { down(center) }
        val held = shot("buttons-pressed", 150)
        assertTrue("the edge stays put while held", !near(held.getPixel(edgeX, box.centerY()), page, 20))
        assertTrue("the press tints the button", !near(held.getPixel(middle.x, middle.y), before.getPixel(middle.x, middle.y), 3))
        compose.onNodeWithTag("main").performTouchInput { up() }
        // beta27's ring grew up to 10 dp outside the button for 460 ms after letting go: none now, 6 dp out.
        for (t in listOf(60L, 60L, 60L, 120L)) {
            val after = shot(null, t)
            val out = (6 * density).toInt()
            assertTrue("no ring outside, left", near(after.getPixel(box.left - out, box.centerY()), page, 4))
            assertTrue("no ring outside, top", near(after.getPixel(box.centerX(), box.top - out), page, 4))
        }
        // And it fades back to its resting look.
        val rested = shot(null, 600)
        assertTrue(near(rested.getPixel(middle.x, middle.y), before.getPixel(middle.x, middle.y), 3))
    }


    @Test fun everyKindInEveryTheme() {
        var looks by mutableStateOf(listOf("light", "dark"))
        compose.setContent {
            Row(Modifier.fillMaxSize()) {
                looks.forEach { key ->
                    QeftoTheme(look = QeftoLooks.of(key)) {
                        Column(Modifier.weight(1f).fillMaxHeight().background(QeftoColors.Background).padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            QeftoText(QeftoLooks.of(key).name, style = Qefto.type.headline)
                            GlassPanel {
                                GlassButton("Unlock", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Primary)
                                GlassButton("Unlock", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = false)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassButton("Copy", {}, icon = R.drawable.ic_copy)
                                    GlassButton("Delete", {}, kind = ButtonKind.Danger)
                                }
                                GlassButton("Use PIN instead", {}, icon = R.drawable.ic_keypad, kind = ButtonKind.Chip)
                                GlassButton("Recovery key", {}, icon = R.drawable.ic_key, kind = ButtonKind.Link)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    GlassButton("Cancel", {}, kind = ButtonKind.Quiet)
                                    GlassIconButton(R.drawable.ic_search, "Search", {})
                                    GlassIconButton(R.drawable.ic_close, "Close", {}, enabled = false)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassChoiceChip("All", true, {})
                                    GlassChoiceChip("Videos", false, {})
                                }
                                GlassSegmented(listOf(0 to "Send", 1 to "Receive"), 0, {})
                            }
                            // On the page itself.
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GlassPillButton(R.drawable.ic_folder, "Albums", {})
                                GlassIconButton(R.drawable.ic_more, "More", {})
                            }
                            GlassButton("Sort again", {}, icon = R.drawable.ic_copy)
                            // Over a picture, where glass shows what's behind it.
                            Box(Modifier.fillMaxWidth().height(120.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.media))
                                .background(Brush.linearGradient(listOf(Color(0xFFE0A030), Color(0xFF2050C0), Color(0xFF101418))))) {
                                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassIconButton(R.drawable.ic_play, "Play", {})
                                    GlassPillButton(R.drawable.ic_share, "Share", {})
                                }
                                Box(Modifier.align(androidx.compose.ui.Alignment.BottomStart).padding(8.dp)) {
                                    dev.nostafobic.qefto.design.TransportButton(false, {}, size = 52.dp, glass = true)
                                }
                                Box(Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(8.dp)) { GlassFab(R.drawable.ic_add, "Add", {}) }
                            }
                        }
                    }
                }
            }
        }
        listOf(listOf("light", "dark"), listOf("linen", "matcha"), listOf("zest", "murano"), listOf("pitlane", "orchid"),
            listOf("cobalt", "espresso"), listOf("radar", "jade")).forEach { pair ->
            looks = pair
            shot("buttons-${pair[0]}-${pair[1]}")
        }
    }
}
