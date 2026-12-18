package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.ui.shell.PrismScaffold
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext

/**
 * 2.0.1 part 4: how the hub's name and the new pairing read on the hub's phone: the pairing window (the name to type,
 * and the note when a phone on PRISM 2.0.0 or older tried) and Browser setup (the name, and why browsers keep the
 * certificate step). Pictures `part4-pair.png`, `part4-browsers.png`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h1500dp-xxhdpi")
class Part4ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun stop() { HubService.current.value?.close(); HubService.current.value = null }

    private fun authority(): HubTls {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val ca = HubTls.certificate(pair, pair, null, emptySet())
        return HubTls(ca, ca, SSLContext.getDefault())
    }

    private val snapshot get() = HubSnapshot(running = true, ready = true, urls = listOf("http://192.168.1.23:31125"),
        nameUrl = "http://qefto.local:31125", fingerprint = authority().fingerprint)

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun thePairingWindowNamesTheHubAndTheOldPhone() {
        val runtime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0)
        runtime.tls = authority()
        HubService.current.value = runtime
        // A phone on PRISM 2.0.0 tried while the window was open.
        runtime.access.oldPhoneAt = Long.MAX_VALUE
        val shown = snapshot
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismTheme(dark = true) { PairSheet(shown) {} } }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("or type qefto.local:31125 and the code", substring = true).assertExists()
        compose.onNodeWithText("Update PRISM on the other phone", substring = true).assertExists()
        val window = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        val bitmap = Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { window.draw(Canvas(bitmap)) }
        save(bitmap, "part4-pair.png")
    }

    @Test fun browserSetupShowsTheNameAndWhyBrowsersKeepTheCertificate() {
        val shown = snapshot
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Hub, dev.nostafobic.prism.ui.shell.Destination.Hub, listOf(GlassTab("hub", "Hub", R.drawable.ic_hub)), {}, ToastState(), dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    BrowserSetupPage(shown, viewModel()) {}
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("http://qefto.local:31125").assertExists()
        compose.onNodeWithText(HubTrust.NAME).assertExists()
        compose.onNodeWithText(HubTrust.PHONES).assertExists()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        save(bitmap, "part4-browsers.png")
    }
}
