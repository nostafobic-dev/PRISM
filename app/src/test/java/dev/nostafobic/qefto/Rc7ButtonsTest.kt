package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassToggle
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * N-349 (the owner after rc7: "the buttons are still feeling like an air bubble"; their buttons prompt again, shapes and
 * sizes kept): no white light curving round the top of a glass button, no shine on the main action, and a switch whose
 * knob slides without stretching like a drop or overshooting.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc7ButtonsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val density get() = compose.activity.resources.displayMetrics.density
    private fun px(dp: Float) = (dp * density).toInt()

    private fun shot(advance: Long): Bitmap {
        compose.mainClock.advanceTimeBy(advance)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun light(c: Int) = (android.graphics.Color.red(c) * 299 + android.graphics.Color.green(c) * 587 + android.graphics.Color.blue(c) * 114) / 1000
    private fun near(a: Int, b: Int, by: Int) =
        abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) <= by && abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) <= by &&
            abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)) <= by

    private fun box(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.let {
        android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt())
    }

    /** The brightest pixel across a drawn edge at [x], [y] ± a few pixels: a light along the edge shows here. */
    private fun edge(b: Bitmap, x: Int, y: Int) = (y - 2..y + 3).maxOf { light(b.getPixel(x, it)) }

    private var look by mutableStateOf("light")

    private fun buttons() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look)) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    GlassButton("Sort again", {}, Modifier.testTag("glass"))
                    GlassButton("Unlock", {}, Modifier.width(300.dp).testTag("main"), kind = ButtonKind.Primary)
                    GlassIconButton(dev.nostafobic.qefto.R.drawable.ic_more, "More", {}, Modifier.testTag("icon"))
                }
            }
        }
    }

    @Test fun aGlassButtonsTopEdgeIsNoBrighterThanItsBottom() {
        buttons()
        for (key in listOf("light", "linen", "dark")) {
            look = key
            // A theme change eases its colours over; let it finish.
            val bitmap = shot(2_000)
            // The glass button, sized by its words: 40 dp drawn in the middle of its 48 dp (N-344), so its edges are 4 dp in. rc7 laid white
            // (85 % by day) along the top half of its outline, the round ends' arcs included.
            val g = box("glass")
            val top = edge(bitmap, g.centerX(), g.top + px(4f))
            val bottom = edge(bitmap, g.centerX(), g.bottom - px(4f) - 1)
            // By night the faint line along the flat of the top (white 10 %) lifts it about 20 levels over the hairline;
            // rc7's 16 % made it about 32. By day nothing.
            val allowed = if (QeftoLooks.of(key).palette.dark) 24 else 3
            assertTrue("$key: the top edge ($top) is about the bottom's ($bottom)", top - bottom <= allowed)
            // At the round end's shoulder, 45° up the arc: no light by day or by night.
            val r = px(20f)
            val sx = g.left + r - (r * 0.7071f).toInt() + 1
            val sy = g.top + px(4f) + r - (r * 0.7071f).toInt() + 1
            val shoulder = (-2..2).maxOf { light(bitmap.getPixel(sx + it, sy + it)) }
            val lowShoulder = (-2..2).maxOf { light(bitmap.getPixel(sx + it, g.bottom - px(4f) - r + (r * 0.7071f).toInt() - 1 - it)) }
            assertTrue("$key: the round end's shoulder ($shoulder) isn't lit over its lower one ($lowShoulder)", shoulder - lowShoulder <= 3)
            // A circle has no straight top to light at all.
            val i = box("icon")
            val circleTop = edge(bitmap, i.centerX(), i.top)
            val circleBottom = edge(bitmap, i.centerX(), i.bottom - 1)
            assertTrue("$key: the circle's top ($circleTop) is about its bottom ($circleBottom)", circleTop - circleBottom <= 3)
        }
    }

    @Test fun theMainActionIsFlatColour() {
        buttons()
        for (key in listOf("light", "linen", "dark")) {
            look = key
            // A theme change eases its colours over; let it finish.
            val bitmap = shot(2_000)
            val m = box("main")
            val accent = QeftoLooks.of(key).palette.accent.toArgb()
            // 300 dp wide, so drawn 44 dp tall in its 48 (N-344): its edges are 2 dp in. rc7 drew a white line (22 %) inside
            // its top edge: 1.5 dp in, at the middle, it's the accent itself now.
            val y = m.top + px(2f) + px(1.5f)
            val top = bitmap.getPixel(m.centerX(), y)
            assertTrue("$key: no shine along the main action's top (${Integer.toHexString(top)}, accent ${Integer.toHexString(accent)})", near(top, accent, 6))
            // Its shadow by day is a hairline: 6 dp under the drawn bottom the page shows unchanged (rc7's 6 dp blur
            // dropped 2 dp still darkened it there).
            val page = QeftoLooks.of(key).palette.background.toArgb()
            val under = bitmap.getPixel(m.centerX(), m.bottom - px(2f) + px(6f))
            assertTrue("$key: no shadow 6 dp under it (${Integer.toHexString(under)} on ${Integer.toHexString(page)})", near(under, page, 3))
        }
    }

    @Test fun theSwitchSlidesWithoutStretchingOrOvershooting() {
        compose.mainClock.autoAdvance = false
        var on by mutableStateOf(false)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(40.dp)) {
                    GlassToggle(on, { on = it }, Modifier.testTag("switch"))
                }
            }
        }
        shot(500)
        val t = box("switch")
        val y = t.centerY()
        val white = android.graphics.Color.WHITE
        // Held down: rc7's knob stretched 6 dp towards where it would go, over this point 3 dp past its right edge.
        compose.onNodeWithTag("switch").performTouchInput { down(center) }
        val held = shot(300)
        assertTrue("the knob doesn't stretch while held", !near(held.getPixel(t.left + px(33f), y), white, 8))
        compose.onNodeWithTag("switch").performTouchInput { up() }
        // On its way across it never reaches past where it stops (22 + 28 = 50 dp of the 52): rc7's spring overshot.
        var last = -1
        repeat(30) {
            val frame = shot(16)
            assertTrue("no overshoot at frame $it", !near(frame.getPixel(t.left + px(51.2f), y), white, 8))
            // And the knob's left edge only ever moves right.
            val left = (t.left until t.left + px(52f)).firstOrNull { x -> near(frame.getPixel(x, y), white, 8) } ?: last
            assertTrue("the knob moves one way (frame $it: $left after $last)", left >= last)
            last = left
        }
        assertTrue(on)
    }
}
