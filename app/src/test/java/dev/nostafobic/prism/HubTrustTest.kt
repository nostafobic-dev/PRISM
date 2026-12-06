package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.ui.shell.PrismScaffold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext

/** The Connect page's certificate guidance: fingerprint formats, the per-platform steps, and how the page looks. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h1500dp-xxhdpi")
class HubTrustTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun authority(): HubTls {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val ca = HubTls.certificate(pair, pair, null, emptySet())
        return HubTls(ca, ca, SSLContext.getDefault())
    }

    @Test fun fingerprintMatchesWhatDesktopToolsPrintForTheExportedFile() {
        val tls = authority()
        // Export and Share write exactly ca.encoded, so certutil/shasum/sha256sum over the file print this.
        val fileHash = MessageDigest.getInstance("SHA-256").digest(tls.ca.encoded).joinToString("") { "%02x".format(it) }
        assertEquals(fileHash, HubTrust.plainHex(tls.fingerprint))
        val lines = HubTrust.fingerprintLines(tls.fingerprint)
        assertEquals(4, lines.size)
        assertTrue(lines.all { it.split(':').size == 8 })
        assertEquals(tls.fingerprint, lines.joinToString(":"))
    }

    @Test fun everyPlatformSaysHowToTrustAndCheckTheFingerprint() {
        for (platform in HubTrust.Platform.entries) {
            val steps = HubTrust.steps(platform).joinToString(" ")
            assertTrue("$platform names the file", steps.contains(HubTrust.FILE))
            assertTrue("$platform checks the fingerprint", steps.contains("SHA") || steps.contains("sha256sum") || steps.contains("shasum"))
            assertTrue("$platform has a trust step", Regex("(?i)trust|CA certificate").containsMatchIn(steps))
        }
        assertTrue("Android says it is a manual Settings step", HubTrust.steps(HubTrust.Platform.Android).any { it.contains("only allows this in Settings") })
        assertTrue("iPhone needs full trust turned on", HubTrust.steps(HubTrust.Platform.Apple).any { it.contains("Certificate Trust Settings") })
    }

    @Test fun connectPage() {
        val tls = authority()
        val snapshot = HubSnapshot(running = true, ready = true, urls = listOf("http://192.168.1.23:7743", "https://bore.pub:41234"), fingerprint = tls.fingerprint)
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Hub, dev.nostafobic.prism.ui.shell.Destination.Hub, listOf(GlassTab("hub", "Hub", R.drawable.ic_hub)), {}, ToastState(), dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    BrowserSetupPage(snapshot, viewModel()) {}
                }
            }
        }
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "hub-connect.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
