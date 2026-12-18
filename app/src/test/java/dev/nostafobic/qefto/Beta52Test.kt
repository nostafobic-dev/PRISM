package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** beta52 (owner): full screen's swipe zones show the first time only; later swipes light nothing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w891dp-h411dp-xxhdpi")
class Beta52Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theZonesAreIntroducedOnce() {
        val context = RuntimeEnvironment.getApplication()
        assertTrue(takeZoneIntro(context))
        assertFalse(takeZoneIntro(context))
        assertFalse(takeZoneIntro(context))
    }

    @Test fun laterSwipesLightNothing() {
        val back = Color(0xFF000000)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(back)) { SwipeZones(VideoZone.Volume, Modifier.fillMaxSize(), intro = false) }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        // The middle of the volume zone (right third) and of the minimize zone stay the video's black.
        assertEquals(back.toArgb(), bitmap.getPixel(root.width * 5 / 6, root.height / 2))
        assertEquals(back.toArgb(), bitmap.getPixel(root.width / 2, root.height / 2))
    }
}
