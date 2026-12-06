package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.ui.shell.PrismScaffold
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta75 (owner: "remove the others", N-167): Remote access is Tailscale (VPN networks) only; your own tunnel, bore
 * and SSH are in removed_features/remote-tunnels/. Picture: app/build/screenshots/beta75-remote.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta75Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun whatTheRemovedTunnelsKeptIsForgottenAndTheVpnSwitchStays() {
        val prefs = app.getSharedPreferences("prism.remote", android.content.Context.MODE_PRIVATE)
        prefs.edit().putBoolean("vpn", true).putString("public", "x.playit.gg:12345").putString("boreServer", "bore.pub")
            .putString("boreSecret", "s3cret").putString("sshServer", "vps.example.com").putString("sshUser", "you")
            .putInt("sshPublicPort", 8443).putString("sshPin", "vps.example.com:22 SHA256:abc").commit()
        RemoteAccess.forgetRemovedTunnels(app)
        assertTrue(prefs.getBoolean("vpn", false))
        for (key in listOf("public", "boreServer", "boreSecret", "sshServer", "sshUser", "sshPublicPort", "sshPin")) assertFalse(key, prefs.contains(key))
    }

    @Test fun remoteAccessShowsTailscaleOnly() {
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Hub, dev.nostafobic.prism.ui.shell.Destination.Hub,
                    listOf(GlassTab("hub", "Hub", R.drawable.ic_hub)), {}, ToastState(), dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    RemotePage(HubSnapshot(running = true), back = {}, findVpns = { listOf(VpnLink("Tailscale", "100.107.221.58")) })
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Tailscale").assertExists()
        compose.onNodeWithText("Listen on VPN networks").assertExists()
        for (gone in listOf("Your own tunnel", "Quick tunnel with bore", "Your own server (SSH)")) compose.onNodeWithText(gone).assertDoesNotExist()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "beta75-remote.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
