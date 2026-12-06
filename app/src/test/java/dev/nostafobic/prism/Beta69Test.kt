package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.watch.PartyChrome
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta69 (owner): the watch party plays live in the app, with no controls but LIVE at the top right, the time,
 * full screen and leave. Pictures: app/build/screenshots/beta69-party*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta69Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun thePartyShowsOnlyLiveTheTimeFullScreenAndLeave() {
        var playing by mutableStateOf(true)
        var left = 0
        var full = 0
        compose.setContent {
            PrismTheme(look = PrismLooks.Dark) {
                PartyChrome(title = "Dark S01E03.mkv", playing = playing, position = { 1_234_000L }, duration = { 3_540_000L },
                    chrome = true, full = false, onTap = {}, onLeave = { left++ }, onFull = { full++ }) { modifier ->
                    Box(modifier.aspectRatio(16f / 9).background(Brush.linearGradient(listOf(Color(0xFF203A43), Color(0xFF2C5364), Color(0xFF0F2027)))))
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("LIVE").assertExists()
        compose.onNodeWithText("20:34 / 59:00").assertExists()
        compose.onNodeWithContentDescription("20:34 of 59:00").assertExists()
        // Nothing that would change playback.
        compose.onNodeWithContentDescription("Pause").assertDoesNotExist()
        compose.onNodeWithContentDescription("Play").assertDoesNotExist()
        compose.onNodeWithContentDescription("Leave the watch party").performClick()
        compose.onNodeWithContentDescription("Full screen").performClick()
        assertEquals(1, left)
        assertEquals(1, full)
        shoot("beta69-party")
        compose.runOnIdle { playing = false }
        compose.onNodeWithText("Paused by the host").assertExists()
        shoot("beta69-party-paused")
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
