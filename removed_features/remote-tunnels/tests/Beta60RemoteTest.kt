// Removed from the app's tests in beta75 with the tunnels. As it was in beta74 (commit 951e280); not compiled. See ../README.md.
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
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLSocket

/** beta60 (owner): Remote access sees a connected VPN with the hub off; the other remote options checked too. */
class Beta60VpnTest {
    private val tailscale = VpnLink("Tailscale", "100.107.221.58")

    @Test fun vpnsAreNamedByAddressOrInterface() {
        assertEquals("Tailscale", vpnName("tun0", InetAddress.getByName("100.107.221.58")))
        assertEquals("Tailscale", vpnName("tailscale0", InetAddress.getByName("10.0.0.5")))
        assertEquals("ZeroTier", vpnName("zt7nnig26", InetAddress.getByName("10.147.17.5")))
        assertEquals("WireGuard", vpnName("wg0", InetAddress.getByName("10.8.0.2")))
        // Android's VPN apps mostly share "tun": then it's just a VPN.
        assertEquals("A VPN", vpnName("tun0", InetAddress.getByName("10.8.0.2")))
    }

    @Test fun whatThePageSays() {
        // The owner's case: Tailscale connected, switch on, hub off: green, with the address and what to do.
        val (text, tone) = vpnNote(listOf(tailscale), listening = true, hubOn = false, hubHasThem = false)!!
        assertEquals(NoteTone.Good, tone)
        assertTrue(text, text.startsWith("Tailscale is connected on this phone (100.107.221.58)."))
        assertTrue(text, "Start the hub" in text && "your Tailscale network" in text)
        // Another VPN reads plainly.
        assertTrue(vpnNote(listOf(VpnLink("A VPN", "10.8.0.2")), true, false, false)!!.first.contains("on that network"))
        // The hub is on but hasn't picked the address up yet; then its address is shown as a button instead of a note.
        assertEquals(NoteTone.Good, vpnNote(listOf(tailscale), true, hubOn = true, hubHasThem = false)!!.second)
        assertNull(vpnNote(listOf(tailscale), true, hubOn = true, hubHasThem = true))
        // The switch is off: a hint to turn it on.
        assertEquals(NoteTone.Hint, vpnNote(listOf(tailscale), listening = false, hubOn = false, hubHasThem = false)!!.second)
        // Nothing connected: what to do, only once the switch is on.
        assertEquals(NoteTone.Problem, vpnNote(emptyList(), listening = true, hubOn = true, hubHasThem = false)!!.second)
        assertNull(vpnNote(emptyList(), listening = false, hubOn = false, hubHasThem = false))
    }

    @get:Rule val temp = TemporaryFolder()

    /** Your own tunnel, over the hub's real HTTPS server: its host names (as RemoteAccess gives them) get in, others don't. */
    @Test fun yourOwnTunnelsHostGetsThroughTheHub() {
        val aliases = setOf("hub.example.com", "hub.example.com:443")
        val routes = object : HubRoutes {
            override val access = HubAccess()
            override val library = HubLibrary(temp.newFolder(), access)
            override val broadcast = BroadcastHub(access)
            override fun state(peer: HubPeer) = peer.json()
            override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
            override fun asset(name: String) = "<!doctype html>$name".byteInputStream()
        }
        TestHub(routes) { aliases }.use { hub ->
            fun get(host: String): String {
                val port = hub.http.listeningPort
                val socket = hub.client.socketFactory.createSocket(Socket("127.0.0.1", port), "127.0.0.1", port, true) as SSLSocket
                socket.soTimeout = 5000
                socket.use { s ->
                    s.outputStream.write("GET / HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n\r\n".toByteArray())
                    return s.inputStream.bufferedReader().readLine().orEmpty()
                }
            }
            assertTrue(get("hub.example.com").contains("200"))
            assertTrue(get("hub.example.com:443").contains("200"))
            assertTrue(get("evil.example").contains("403"))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta60RemoteTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val app get() = RuntimeEnvironment.getApplication()

    @After fun reset() { RemoteAccess.save(app, RemoteAccess.Settings()) }

    @Test fun tailscaleShowsWithTheHubOff() {
        RemoteAccess.load(app)
        RemoteAccess.save(app, RemoteAccess.Settings(vpn = true))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle(), dark = true) {
                PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Hub, dev.nostafobic.prism.ui.shell.Destination.Hub,
                    listOf(GlassTab("hub", "Hub", R.drawable.ic_hub)), {}, ToastState(), dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    RemotePage(HubSnapshot(running = false), back = {}, findVpns = { listOf(VpnLink("Tailscale", "100.107.221.58")) })
                }
            }
        }
        val end = System.currentTimeMillis() + 1_500
        while (System.currentTimeMillis() < end) { Thread.sleep(100); compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithText("Tailscale is connected on this phone", substring = true).assertExists()
        compose.onNodeWithText("Start hub").assertExists()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "beta60-remote-tailscale.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Your own tunnel: the public address is in the certificate and accepted as a host name; nothing else is. */
    @Test fun yourOwnTunnelsAddressIsAcceptedAndNothingElse() {
        RemoteAccess.load(app)
        RemoteAccess.save(app, RemoteAccess.Settings(publicAddress = " https://x.playit.gg:12345/ "))
        assertEquals("x.playit.gg:12345", RemoteAccess.settings.value.publicAddress.removePrefix("https://").removeSuffix("/").trim())
        assertEquals(setOf("x.playit.gg"), RemoteAccess.certificateNames())
        assertEquals(setOf("x.playit.gg:12345"), RemoteAccess.hostAliases())
        assertEquals(listOf("https://x.playit.gg:12345"), RemoteAccess.urls())
        // On the default HTTPS port the name alone works too.
        RemoteAccess.save(app, RemoteAccess.Settings(publicAddress = "hub.example.com"))
        assertEquals(setOf("hub.example.com", "hub.example.com:443"), RemoteAccess.hostAliases())
        assertEquals(listOf("https://hub.example.com"), RemoteAccess.urls())

    }
}
