package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.InetAddress

/**
 * beta81 (owner: "show a note for non-private VPNs"): Remote access tells 1.1.1.1 and other VPNs for the internet
 * apart from private networks (Tailscale, ZeroTier, WireGuard). Pictures: app/build/screenshots/beta81-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta81Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = compose.activity

    @After fun reset() { RemoteAccess.save(app, RemoteAccess.Settings()) }

    @Test fun aVpnThatCarriesEverythingIsToldFromAPrivateNetwork() {
        // 1.1.1.1, Proton, Nord: a default route (IPv4 or IPv6), or OpenVPN's two halves of IPv4.
        assertTrue(carriesEverything(listOf("0.0.0.0" to 0, "172.16.0.2" to 32)))
        assertTrue(carriesEverything(listOf("::" to 0)))
        assertTrue(carriesEverything(listOf("0.0.0.0" to 1, "128.0.0.0" to 1, "10.8.0.0" to 24)))
        // Tailscale, ZeroTier, a WireGuard subnet: only their own addresses.
        assertFalse(carriesEverything(listOf("100.64.0.0" to 10, "fd7a:115c:a1e0::" to 48)))
        assertFalse(carriesEverything(listOf("10.147.17.0" to 24)))
        assertFalse(carriesEverything(listOf("0.0.0.0" to 1)))
        assertFalse(carriesEverything(emptyList()))
    }

    @Test fun oneDotOneDotOneDotOneIsKnownByItsCloudflareAddress() {
        assertTrue(cloudflareAddress(InetAddress.getByName("2606:4700:110:8a36:df92:102a:9602:fa18")))
        assertFalse(cloudflareAddress(InetAddress.getByName("2001:db8::1")))
        assertFalse(cloudflareAddress(InetAddress.getByName("172.16.0.2")))
        assertFalse(cloudflareAddress(InetAddress.getByName("fd7a:115c:a1e0::1")))
    }

    @Test fun theNotesSayWhatEachVpnCanDo() {
        val warp = VpnLink(WARP_NAME, "172.16.0.2", internet = true)
        val other = VpnLink("A VPN", "10.2.0.2", internet = true)
        assertTrue(internetVpnNote(warp).startsWith("1.1.1.1 (WARP) is on."))
        assertTrue(internetVpnNote(warp).contains("Remote access won't work over it"))
        assertTrue(internetVpnNote(other).contains("10.2.0.2") && internetVpnNote(other).contains("your own WireGuard server"))
        // With no private network connected, the status says which ones work.
        assertEquals("Tailscale, ZeroTier or WireGuard isn't connected on this phone. Open one and connect it.",
            vpnNote(emptyList(), listening = true, hubOn = true, hubHasThem = false)!!.first)
    }

    @Test fun remoteAccessWarnsAbout1111AndDoesntOfferItsAddress() {
        RemoteAccess.load(app)
        RemoteAccess.save(app, RemoteAccess.Settings(vpn = true))
        var links by mutableStateOf(listOf(VpnLink(WARP_NAME, "172.16.0.2", internet = true)))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(spectrum = true, glass = GlassStyle(), dark = true) {
                QeftoScaffold(Side.Hub, Destination.Hub, listOf(GlassTab("hub", "Hub", R.drawable.ic_hub)), {}, ToastState(), TitleCollapse(), {}, {}) { _ ->
                    RemotePage(HubSnapshot(running = true, urls = listOf("http://192.168.1.20:7743", "http://172.16.0.2:7743")), back = {},
                        findVpns = { links })
                }
            }
        }
        fun settle() { val end = System.currentTimeMillis() + 2_600; while (System.currentTimeMillis() < end) { Thread.sleep(100); compose.mainClock.advanceTimeBy(100) } }
        fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        settle()
        assertTrue(shows("1.1.1.1 (WARP) is on"))
        assertFalse("not said twice", shows("isn't connected on this phone"))
        assertFalse("1.1.1.1's address isn't offered", shows("http://172.16.0.2:7743"))
        shot("beta81-remote-warp")
        // Another VPN that carries everything: a note that says what it looks like; its address is still there (it may be
        // your own WireGuard server).
        links = listOf(VpnLink("A VPN", "10.2.0.2", internet = true))
        settle()
        assertTrue(shows("This VPN (10.2.0.2) sends all of this phone's internet traffic"))
        shot("beta81-remote-internet-vpn")
        // Tailscale: no note, connected as before.
        links = listOf(VpnLink("Tailscale", "100.107.221.58"))
        settle()
        assertFalse(shows("sends all of this phone's internet traffic") || shows("1.1.1.1 (WARP) is on"))
        assertTrue(shows("Tailscale is connected"))
        // No VPN at all: the status says which ones work.
        links = emptyList()
        settle()
        assertTrue(shows("isn't connected on this phone"))
    }

    private fun shot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
