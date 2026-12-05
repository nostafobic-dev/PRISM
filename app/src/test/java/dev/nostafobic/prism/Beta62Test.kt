package dev.nostafobic.prism

import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.design.PrismTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext

/** beta62 (owner's screenshot): the pairing code window has a Copy code button. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta62Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun stop() { HubService.current.value?.close(); HubService.current.value = null }

    @Test fun thePairingCodeCanBeCopied() {
        val runtime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0)
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val ca = HubTls.certificate(pair, pair, null, emptySet())
        runtime.tls = HubTls(ca, ca, SSLContext.getDefault())
        HubService.current.value = runtime
        val snapshot = HubSnapshot(running = true, ready = true, urls = listOf("https://192.168.69.103:7743"), fingerprint = runtime.tls!!.fingerprint)
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismTheme(dark = true) { PairSheet(snapshot) {} } }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Copy code").performClick()
        compose.mainClock.advanceTimeBy(300)
        val code = runtime.access.peek("pair")!!.code
        val clip = compose.activity.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals(code, clip)
        // A picture of the window itself (it's a dialog, drawn in its own window).
        val window = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        val bitmap = android.graphics.Bitmap.createBitmap(window.width, window.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { window.draw(android.graphics.Canvas(bitmap)) }
        val folder = java.io.File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        java.io.File(folder, "beta62-pair-copy.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
