package dev.nostafobic.qefto

import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassSeekBar
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** beta37: the seek bar follows the finger the whole way, even inside the player's swipe-down area. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta37Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun seekBarFollowsTheFingerAndSeeksOnRelease() {
        var seeked = -1L
        var pulledDown = false
        compose.setContent {
            QeftoTheme {
                // Like the music screen: the whole page shrinks the player when dragged down.
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectVerticalDragGestures { change, _ -> pulledDown = true; change.consume() } }.padding(top = 300.dp)) {
                    GlassSeekBar({ 0L }, { 100_000L }, { seeked = it }, Modifier.testTag("seek"), label = { "at ${it / 1000}" })
                }
            }
        }
        compose.onNodeWithTag("seek").performTouchInput {
            down(Offset(width * 0.1f, centerY))
            // A real thumb wanders up and down a little while it slides.
            moveTo(Offset(width * 0.3f, centerY + 6f)); moveTo(Offset(width * 0.55f, centerY + 40f)); moveTo(Offset(width * 0.8f, centerY + 12f))
        }
        compose.waitForIdle()
        // The time bubble is where the finger is now, not where it went down.
        compose.onNodeWithText("at 80").assertExists()
        assertEquals("nothing seeks until the finger lifts", -1L, seeked)
        compose.onNodeWithTag("seek").performTouchInput { up() }
        compose.waitForIdle()
        assertTrue("seeked to $seeked", seeked in 79_000L..81_000L)
        assertTrue("the swipe-down didn't take the gesture", !pulledDown)
    }

    @Test fun aTapSeeksToo() {
        var seeked = -1L
        compose.setContent { QeftoTheme { GlassSeekBar({ 0L }, { 200_000L }, { seeked = it }, Modifier.testTag("seek")) } }
        compose.onNodeWithTag("seek").performTouchInput { down(Offset(width * 0.25f, centerY)); up() }
        compose.waitForIdle()
        assertTrue("seeked to $seeked", seeked in 49_000L..51_000L)
    }
}
