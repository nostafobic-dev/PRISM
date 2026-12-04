package dev.nostafobic.prism

import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.PhoneKeyboard
import dev.nostafobic.prism.design.PinField
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SecretEntry
import dev.nostafobic.prism.design.SecretSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The Safe's own number pad and keyboard (beta20). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SecureKeysTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun keyboardsFromOtherCompaniesAreSpotted() {
        assertTrue(PhoneKeyboard.thirdParty("com.touchtype.swiftkey", 0))
        assertFalse("pre-installed", PhoneKeyboard.thirdParty("com.sohu.inputmethod.sogou.xiaomi", ApplicationInfo.FLAG_SYSTEM))
        assertFalse("an updated pre-installed one", PhoneKeyboard.thirdParty("com.samsung.android.honeyboard", ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
        assertFalse("Gboard, even from the Play Store", PhoneKeyboard.thirdParty("com.google.android.inputmethod.latin", 0))
    }

    @Test fun thePinIsTypedOnPrismsOwnPad() {
        var done = ""
        compose.setContent {
            PrismTheme(dark = false) {
                var pin by remember { mutableStateOf("") }
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    GlassPanel { PinField(pin, { pin = it }, onDone = { done = it }, corner = {
                        // The fingerprint key as the locked Safe shows it (beta22).
                        dev.nostafobic.prism.design.PrismIcon(R.drawable.ic_fingerprint, "Fingerprint", size = 38.dp, tint = dev.nostafobic.prism.design.PrismColors.White)
                    }) }
                }
            }
        }
        for (d in "1234") compose.onNodeWithContentDescription(d.toString()).performClick()
        compose.onNodeWithContentDescription("Delete").performClick()
        for (d in "456") compose.onNodeWithContentDescription(d.toString()).performClick()
        compose.mainClock.advanceTimeBy(400)
        capture("safe-pin-pad")
        assertEquals("123456", done)
    }

    @Test fun passwordsAreTypedOnPrismsOwnKeyboard() {
        var typed = ""
        compose.setContent {
            PrismTheme(dark = true) {
                var value by remember { mutableStateOf("") }
                typed = value
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    GlassPanel { SecretEntry(listOf(SecretSlot("Safe password", value, { value = it })), "Unlock", ready = value.isNotEmpty(), onDone = {}) }
                }
            }
        }
        compose.onNodeWithContentDescription("Shift").performClick()
        // Shift makes the next letter a capital (its key shows "P"), then letters are small again.
        for (k in listOf("P", "r", "i")) compose.onNodeWithContentDescription(k).performClick()
        compose.onNodeWithContentDescription("Digits and symbols").performClick()
        compose.onNodeWithContentDescription("7").performClick()
        compose.mainClock.advanceTimeBy(400)
        assertEquals("Pri7", typed)
        compose.onNodeWithContentDescription("Letters").performClick()
        compose.mainClock.advanceTimeBy(400)
        capture("safe-keyboard-dark")
    }

    @Test fun theKeyboardInTheLightTheme() {
        compose.setContent {
            PrismTheme(dark = false) {
                var value by remember { mutableStateOf("") }
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    GlassPanel { SecretEntry(listOf(SecretSlot("Safe password", value, { value = it }), SecretSlot("Type it again", "", {})), "Set up", ready = false, onDone = {}) }
                }
            }
        }
        compose.onNodeWithContentDescription("Digits and symbols").performClick()
        compose.mainClock.advanceTimeBy(400)
        capture("safe-keyboard-symbols-light")
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
