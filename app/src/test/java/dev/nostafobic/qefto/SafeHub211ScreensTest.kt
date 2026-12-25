package dev.nostafobic.qefto

import android.app.Notification
import android.app.NotificationManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import dev.nostafobic.qefto.ui.shell.Destination as Page

/**
 * 2.1.1, a safer hub on the hub's phone: "Encrypted browsers only" in Browser setup (N-410), and who joined (N-411), in
 * Qefto, as a notification and in the pairing window. Pictures: app/build/screenshots/list211-safe-*.png.
 */
class SafeHub211ScreensTest : List211Pages() {
    @After fun forget() { RoomNotices.reset(); RoomNotices.pairing.value = false; IncomingAlert.onScreen(false) }

    private val manager get() = context.getSystemService(NotificationManager::class.java)

    /** A hub that runs, as far as it can tell: this computer's addresses are listened on, by nobody. */
    @Suppress("UNCHECKED_CAST")
    private fun start(shared: Boolean = true): HubRuntime = HubRuntime(RuntimeEnvironment.getApplication(), port = 31125).also { h ->
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val ca = HubTls.certificate(pair, pair, null, emptySet())
        h.tls = HubTls(ca, ca, SSLContext.getDefault())
        val servers = HubRuntime::class.java.getDeclaredField("servers").apply { isAccessible = true }.get(h) as MutableMap<String, HubHttp>
        lanAddresses(RemoteAccess.load(context).vpn).forEach { servers[it] = HubHttp(it, 0, SSLContext.getDefault(), h) }
        h.tell()
        hub = h
        HubService.current.value = h
        if (shared) Sharing.hosting(HostRoom(h.access, h.library, h.board))
    }
    /** The hub's addresses as [HubRuntime.refresh] tells them, on a network of the test's own: the computer it runs on may have none. */
    private fun HubRuntime.tell(vararg vpn: String) = HubRuntime::class.java.getDeclaredMethod("tell", Set::class.java, Set::class.java).apply { isAccessible = true }
        .invoke(this, setOf("127.0.0.1", "192.168.1.23", *vpn), vpn.toSet())
    private fun HubRuntime.join(name: String, app: Boolean = false, plain: Boolean = false, vpn: Boolean = false): HubPeer {
        access.pair(name, access.issue("pair").code, "192.168.1.${40 + access.peers().size}", app = app, plain = plain, vpn = vpn)
        return access.peers().last { it.name == name }
    }
    private fun HubRuntime.names() = access.peers().filter { it.id != "host" }.map { it.name }.sorted()

    /** The switch beside [title]: they stand one under the other. */
    private fun toggle(title: String): SemanticsMatcher {
        val row = compose.onAllNodes(hasText(title)).onFirst().fetchSemanticsNode().boundsInRoot
        val next = compose.onAllNodes(isToggleable()).fetchSemanticsNodes().minBy { kotlin.math.abs(it.boundsInRoot.center.y - row.bottom) }
        return SemanticsMatcher("the switch $title") { it.id == next.id }
    }
    private fun on(title: String) = compose.onAllNodes(toggle(title)).onFirst().fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.On
    private fun until(what: String, met: () -> Boolean) { val end = System.currentTimeMillis() + 5_000; while (!met()) { assertTrue(what, System.currentTimeMillis() < end); step(40) } }

    // ---- The switch (N-410) ------------------------------------------------------------------------------------------

    @Test fun `it never stands without https for browsers, and it's kept`() {
        assertFalse(store.settings.value.encryptedOnly)
        store.setPreferences { it.copy(encryptedOnly = true) }
        assertFalse("browsers would have no way in", store.settings.value.encryptedOnly)
        store.setPreferences { it.copy(encryptedOnly = true, browserTls = true) }
        GrabStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        assertTrue("after Qefto starts again", store.settings.value.encryptedOnly && store.settings.value.browserTls)
        store.setPreferences { it.copy(browserTls = false) }
        assertFalse(store.settings.value.encryptedOnly)
    }

    @Test fun `who it disconnects, in words`() {
        assertEquals("Laptop is connected over http://. It can come back over https:// with a new pairing code.", leavingWords(listOf("Laptop")))
        assertEquals("Laptop and Windows PC are connected over http://. They can come back over https:// with a new pairing code.", leavingWords(listOf("Laptop", "Windows PC")))
        assertEquals("Laptop, Windows PC and 2 more are connected over http://. They can come back over https:// with a new pairing code.", leavingWords(listOf("Laptop", "Windows PC", "Tab", "TV")))
    }

    @Test @Config(sdk = [36], qualifiers = "w411dp-h2600dp-xhdpi") fun `turned on in Browser setup, with browsers connected`() {
        val h = start()
        h.join("Laptop", plain = true); h.join("Windows PC", plain = true); h.join("Pixel 8", app = true); h.join("Away", plain = true, vpn = true); h.join("Encrypted")
        RoomNotices.reset()
        app(Page.Hub); tap(hasText("Browser setup"))
        assertTrue(shows(HubTrust.PLAIN)); assertTrue(shows("Off: browsers can connect without encryption, over http://."))
        assertFalse(h.encryptedOnly); assertTrue(h.urls.all { it.startsWith("http://") })
        shoot("safe-off")

        tap(toggle("Encrypted browsers only"))
        assertTrue(shows("Disconnect 2 browsers?")); assertTrue(shows(leavingWords(listOf("Laptop", "Windows PC"))) || shows(leavingWords(listOf("Windows PC", "Laptop"))))
        assertFalse("not before the answer", store.settings.value.encryptedOnly)
        shoot("safe-ask", all = true)
        tap(hasText("Keep"))
        assertFalse(store.settings.value.encryptedOnly); assertEquals(5, h.names().size)

        tap(toggle("Encrypted browsers only")); tap(hasText("Turn on"))
        assertTrue(store.settings.value.encryptedOnly)
        assertTrue("it needs this one", store.settings.value.browserTls && on("Let browsers use https://") && on("Encrypted browsers only"))
        until("only the two are let go") { h.names() == listOf("Away", "Encrypted", "Pixel 8") }
        until("the hub follows") { h.encryptedOnly }
        h.tell(); assertEquals(listOf("https://192.168.1.23:31125"), h.urls)
        until("the page says it") { shows(HubTrust.ONLY) && !shows(HubTrust.PLAIN) }
        assertTrue(h.urls.all { shows(it) })
        assertTrue(shows("On: browsers can only use https://, which is encrypted. Qefto phones connect as before."))
        assertFalse("they are https:// already", shows("Then open the https:// address instead"))
        shoot("safe-on")
        assertTrue("other phones hear it", h.state(h.access.host).getBoolean("encryptedOnly"))

        tap(toggle("Let browsers use https://"))
        assertFalse("without that, this one goes too", store.settings.value.encryptedOnly || on("Encrypted browsers only"))
        until("the hub follows") { !h.encryptedOnly }
        h.tell(); assertEquals(listOf("http://192.168.1.23:31125"), h.urls)
        until("with its warning") { shows(HubTrust.PLAIN) && !shows(HubTrust.ONLY) }
    }

    @Test fun `nobody to disconnect, nothing to ask`() {
        val h = start(); h.join("Pixel 8", app = true); h.join("Encrypted")
        app(Page.Hub); tap(hasText("Browser setup"))
        tap(toggle("Encrypted browsers only"))
        assertFalse(shows("browser?") || shows("browsers?")); assertTrue(store.settings.value.encryptedOnly)
        assertEquals(2, h.names().size)
    }

    @Test fun `a VPN's address keeps http, the others and the name don't`() {
        val h = start()
        store.setPreferences { it.copy(browserTls = true, encryptedOnly = true) }
        // The hub looks at its real addresses first, on a thread of its own.
        until("the switch is heard") { h.encryptedOnly }
        h.tell("100.64.0.9")
        assertEquals(listOf("https://192.168.1.23:31125", "http://100.64.0.9:31125"), h.urls)
        assertEquals(setOf("http://100.64.0.9:31125"), h.vpnUrls)
    }

    /** Someone can pair in the very moment it's turned on: the hub's next look lets them go. */
    @Test fun `one that slipped in is let go with the next look`() {
        val h = start()
        store.setPreferences { it.copy(browserTls = true, encryptedOnly = true) }
        until("the switch is heard") { h.encryptedOnly }
        h.join("Laptop", plain = true); h.join("Encrypted")
        h.refresh()
        assertEquals(listOf("Encrypted"), h.names())
    }

    // ---- Who joined (N-411) ------------------------------------------------------------------------------------------

    @Test fun `in Qefto it comes down from the top, with Remove`() {
        val h = start(); app(Page.Files); IncomingAlert.onScreen(true)
        change { h.join("Windows PC", plain = true) }
        assertTrue(shows("Windows PC joined your hub")); assertTrue(shows("Browser · not encrypted"))
        assertEquals("not a notification too", 0, joinNotes().size)
        shoot("safe-joined")
        press("Remove")
        until("it's off the hub") { h.names().isEmpty() }
        settle(1_500); assertFalse(shows("joined your hub"))
    }

    @Test fun `it goes by itself, and the device stays`() {
        val h = start(); app(Page.Files); IncomingAlert.onScreen(true)
        change { h.join("Pixel 8", app = true) }
        assertTrue(shows("Pixel 8 joined your hub")); assertTrue(shows("Qefto phone · encrypted"))
        shoot("safe-joined-phone")
        settle(9_000)
        assertFalse(shows("joined your hub")); assertEquals(listOf("Pixel 8"), h.names())
    }

    @Test fun `what each one is`() {
        val h = start()
        assertEquals("Browser · not encrypted", joinWords(h.join("a", plain = true)))
        assertEquals("Browser · encrypted", joinWords(h.join("b")))
        assertEquals("a VPN encrypts it", "Browser · encrypted", joinWords(h.join("c", plain = true, vpn = true)))
        assertEquals("Qefto phone · encrypted", joinWords(h.join("d", app = true)))
    }

    /** A device that could send texts until its notice is pushed out would never be seen. */
    @Test fun `no number of texts pushes it out`() {
        val h = start(shared = false); IncomingAlert.onScreen(true)
        h.join("Windows PC", plain = true)
        val room = HostRoom(h.access, h.library, h.board)
        RoomNotices.look(context, room, RoomState("host", emptyList(), emptyList(), emptyList(), emptyList()))
        RoomNotices.look(context, room, RoomState("host", emptyList(), emptyList(), emptyList(), (1..20).map { RoomClip("c$it", "x", "Windows PC", "text $it") }))
        assertEquals("Windows PC", RoomNotices.shown.value.filterIsInstance<RoomNotices.Joined>().single().peer.name)
        assertEquals(6, RoomNotices.shown.value.count { it is RoomNotices.Text })
    }

    private fun joinNotes() = shadowOf(manager).allNotifications.filter { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.endsWith("joined your hub") == true }

    @Test fun `outside Qefto it's a notification that stays, with Remove`() {
        val h = start()
        h.join("Windows PC", plain = true)
        assertTrue(RoomNotices.shown.value.isEmpty())
        val note = joinNotes().single()
        assertEquals("Windows PC joined your hub", note.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Browser · not encrypted. Remove it if you don't know it.", note.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("nothing takes it away after a while", 0, note.timeoutAfter)
        assertEquals(listOf("Remove"), note.actions.map { it.title.toString() })
        ShareActionReceiver().onReceive(context, shadowOf(note.actions.single().actionIntent).savedIntent)
        until("it's off the hub") { h.names().isEmpty() }
        assertTrue(joinNotes().isEmpty())
    }

    @Test fun `one of several goes, the others' notifications stay`() {
        val h = start()
        val first = h.join("Laptop", plain = true); h.join("Windows PC", plain = true)
        assertEquals(2, joinNotes().size)
        h.access.revoke(first.id)
        assertEquals("Windows PC joined your hub", joinNotes().single().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        h.close()
        assertTrue("the hub stopped", joinNotes().isEmpty())
    }

    /** Someone who used the code and left at once was still here. */
    @Test fun `one that left by itself is still told of`() {
        val h = start()
        val peer = h.join("Windows PC", plain = true)
        h.access.revoke(peer.id, over = java.io.Closeable { })
        assertTrue(h.names().isEmpty()); assertEquals(1, joinNotes().size)
    }

    @Test @Config(sdk = [36], qualifiers = "w411dp-h1100dp-xhdpi") fun `the pairing window says it itself`() {
        val h = start(); h.join("Tablet", app = true); RoomNotices.reset()
        app(Page.Hub); IncomingAlert.onScreen(true)
        tap(hasText("Pairing code"))
        assertTrue(RoomNotices.pairing.value); assertFalse("it was here before", shows("Tablet joined"))
        shoot("safe-pair", all = true)
        change { h.join("Windows PC", plain = true) }; settle(2_500)
        assertTrue(shows("Windows PC joined")); assertTrue(shows("Browser · not encrypted"))
        assertFalse("not said twice", shows("joined your hub")); assertTrue(RoomNotices.shown.value.isEmpty())
        shoot("safe-pair-joined", all = true)
        change { h.join("Pixel 8", app = true) }; settle(2_500)
        assertTrue(shows("Pixel 8 joined") && shows("Windows PC joined"))
        shoot("safe-pair-two", all = true)
        // The newest is on top; its Remove is the first one.
        tap(hasText("Remove"))
        until("the newest is off the hub") { h.names() == listOf("Tablet", "Windows PC") }
        settle(2_500); assertFalse(shows("Pixel 8 joined")); assertTrue(shows("Windows PC joined"))
        tap(hasText("Done"))
        assertFalse(RoomNotices.pairing.value); assertFalse("nor afterwards", shows("joined your hub"))
    }
}
