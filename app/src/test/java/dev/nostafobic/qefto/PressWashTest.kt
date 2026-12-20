package dev.nostafobic.qefto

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
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoTheme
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

    /** 2.1.0 buttons (N-340): the icon button is a rounded square (14 dp corners); its press stays inside them. */
    @Test fun iconButtonWashStaysInsideItsCornersOnDark() {
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background), contentAlignment = Alignment.Center) {
                    GlassIconButton(R.drawable.ic_settings, "Settings", {})
                }
            }
        }
        val button = compose.onNodeWithContentDescription("Settings")
        val box = button.fetchSemanticsNode().boundsInWindow
        val corner = box.left.toInt() + 4 to box.top.toInt() + 4
        val inside = box.center.x.toInt() to box.center.y.toInt() + 30
        val idle = window()
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        val pressed = window()
        // 4 px in from the corner of the 144 px (48 dp) touch box: outside the 42 px (14 dp) rounded corner.
        assertEquals("the corner outside the rounded square keeps the page colour",
            idle.getPixel(corner.first, corner.second), pressed.getPixel(corner.first, corner.second))
        // The press still shows inside it.
        assertNotEquals("the button answers the press",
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
