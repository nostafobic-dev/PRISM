package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The press wash on a round button stays inside the circle (owner saw a square around Settings on the dark theme). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class PressWashTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun roundButtonWashStaysInsideTheCircleOnDark() {
        compose.setContent {
            PrismTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background), contentAlignment = Alignment.Center) {
                    GlassIconButton(R.drawable.ic_settings, "Settings", {})
                }
            }
        }
        val button = compose.onNodeWithContentDescription("Settings")
        val box = button.fetchSemanticsNode().boundsInWindow
        val corner = box.left.toInt() + 12 to box.top.toInt() + 12
        val inside = box.center.x.toInt() to box.center.y.toInt() + 30
        val idle = window()
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        val pressed = window()
        // 12 px in from the corner of the 144 px (48 dp) touch box: inside the pressed square, outside the circle.
        assertEquals("corner outside the circle keeps the page colour",
            idle.getPixel(corner.first, corner.second), pressed.getPixel(corner.first, corner.second))
        // The wash still shows inside the circle.
        assertNotEquals("the circle answers the press",
            idle.getPixel(inside.first, inside.second), pressed.getPixel(inside.first, inside.second))
    }

    private fun window(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }
}
