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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ChoiceRow
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * N-350 (the owner after rc8: "remove the squish on cards and rows", after a before/after preview): a card or row keeps
 * its size under the finger and after it (rc6 sank it to 97 % and let it spring back past its size), and answers with the
 * buttons' tint instead, which fades once let go. A picked file row keeps its size too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc8CardsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shot(advance: Long): Bitmap {
        compose.mainClock.advanceTimeBy(advance)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun near(a: Int, b: Int, by: Int) =
        abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) <= by && abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) <= by &&
            abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)) <= by

    @Test fun rowsKeepTheirSizeAndTintUnderTheFinger() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(20.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    Box(Modifier.testTag("row")) {
                        ExplorerRow("Holiday 2026.mp4", "1.2 GB · 18 Dec", R.drawable.ic_video, folder = false, selecting = false, selected = false, onClick = {})
                    }
                    GlassPanel {
                        Box(Modifier.testTag("choice")) { ChoiceRow(R.drawable.ic_moon, "Night", "Dark at night, light by day", selected = false, onClick = {}) }
                    }
                }
            }
        }
        shot(1_000)
        for ((tag, words) in listOf("row" to "Holiday 2026.mp4", "choice" to "Night")) {
            val rest = compose.onNodeWithText(words).getBoundsInRoot()
            val box = compose.onNodeWithTag(tag).getBoundsInRoot()
            val d = compose.activity.resources.displayMetrics.density
            // A spot of the row's own surface, right of its words and clear of any mark.
            val spot = android.graphics.Point(((box.right.value - 40f) * d).toInt(), ((box.top.value + box.bottom.value) / 2f * d).toInt())
            val before = shot(0).getPixel(spot.x, spot.y)
            compose.onNodeWithTag(tag).performTouchInput { down(Offset(width * 0.33f, height * 0.5f)) }
            var tinted = false
            for (t in listOf(48L, 64L, 96L, 160L)) {
                val frame = shot(t)
                val now = compose.onNodeWithText(words).getBoundsInRoot()
                assertEquals("$tag held after ${t} ms: its words stay put ($now, at rest $rest)", rest.left.value, now.left.value, 0.5f)
                assertEquals("$tag held: the same width", rest.right.value - rest.left.value, now.right.value - now.left.value, 0.5f)
                if (!near(frame.getPixel(spot.x, spot.y), before, 2)) tinted = true
            }
            assertTrue("$tag: the press tints it", tinted)
            compose.onNodeWithTag(tag).performTouchInput { up() }
            // rc6's spring took it 0.5 % past its size about 0.18 s after letting go: every frame now, it's where it rests.
            repeat(12) {
                shot(32)
                val now = compose.onNodeWithText(words).getBoundsInRoot()
                assertEquals("$tag let go, frame $it: no spring past its size", rest.right.value - rest.left.value, now.right.value - now.left.value, 0.5f)
            }
            assertTrue("$tag: the tint fades once let go", near(shot(600).getPixel(spot.x, spot.y), before, 2))
        }
    }

    @Test fun aPickedFileRowKeepsItsSize() {
        var picked by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(20.dp)) {
                    Box(Modifier.fillMaxWidth()) {
                        ExplorerRow("Holiday 2026.mp4", "1.2 GB · 18 Dec", R.drawable.ic_video, folder = false, selecting = true, selected = picked, onClick = {})
                    }
                }
            }
        }
        shot(1_000)
        val rest = compose.onNodeWithText("Holiday 2026.mp4").getBoundsInRoot()
        compose.runOnIdle { picked = true }
        // beta22 sank a picked row 1.8 % on a bouncy spring.
        for (t in listOf(32L, 64L, 128L, 400L)) {
            shot(t)
            val now = compose.onNodeWithText("Holiday 2026.mp4").getBoundsInRoot()
            assertEquals("picked, after ${t} ms: the row keeps its size", rest.left.value, now.left.value, 0.5f)
        }
    }
}
