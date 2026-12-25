package dev.nostafobic.qefto

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import dev.nostafobic.qefto.ui.shell.Destination as Page

/** 2.1.1 part 6: Hub, Share and Broadcast in Bangla, with pictures (app/build/screenshots/bangla-hub-*.png). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BanglaHubScreensTest : BanglaPages() {
    private val wrong = ArrayList<String>()
    private var hub: HubRuntime? = null
    private fun pic(name: String, vararg names: String) { runCatching { shoot("hub-$name", *names, *GIVEN, *(hub?.tls?.fingerprint?.split(":")?.chunked(8)?.map { it.joinToString(":") }?.toTypedArray() ?: emptyArray())) }.onFailure { wrong += it.message.orEmpty() } }

    @Before fun phone() { PhoneFiles.accessCheck = { true } }
    @After fun done() {
        ScreenCastService.turned.value = null
        HubService.current.value = null; hub?.close()
        Sharing.hosting(null); Sharing.reset()
        PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
        assertEquals("", wrong.joinToString("\n"))
    }

    private fun start(devices: Boolean = true) {
        hub = HubRuntime(RuntimeEnvironment.getApplication(), port = 31125).also { h ->
            val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val ca = HubTls.certificate(pair, pair, null, emptySet())
            h.tls = HubTls(ca, ca, SSLContext.getDefault())
            h.urls = listOf("http://192.168.1.23:31125", "http://10.0.0.5:31125")
            if (devices) {
                h.access.pair("Tablet", h.access.issue("pair").code, "192.168.1.40", app = true)
                h.access.pair("Laptop", h.access.issue("pair").code, "192.168.1.41")
            }
        }
        HubService.current.value = hub
        Sharing.hosting(HostRoom(hub!!.access, hub!!.library, hub!!.board))
    }

    private fun tapLast(word: String) { compose.onAllNodes(hasText(word) and hasClickAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performSemanticsAction(SemanticsActions.OnClick); settle(1_200) }

    private fun off(name: String, look: String = "light") {
        app(Page.Hub, look)
        assertTrue(shows("হাব বন্ধ")); pic("off-$name")
        tap(hasText("হাতে লিখুন")); pic("join-$name")
    }
    @Test fun `The hub, off`() = off("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1500dp-xhdpi", fontScale = 1.3f) fun `The hub, off, narrow`() = off("narrow")

    private fun running(name: String, look: String = "light") {
        start()
        app(Page.Hub, look)
        assertTrue(shows("হাব চলছে")); assertTrue(shows("২টি ডিভাইস যুক্ত")); pic("on-$name")
        tap(hasText("পেয়ারিং কোড")); pic("pair-$name")
        tapLast("ঠিক আছে")
        tap(hasText("ব্রাউজার সেটআপ")); pic("browsers-$name")
        change { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tap(hasText("দূরবর্তী সংযোগ")); pic("remote-$name")
        change { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tap(hasText("শেষ করুন")); pic("end-$name")
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h2600dp-xhdpi") fun `The hub, on`() = running("day")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h2600dp-xhdpi") fun `The hub, on, night`() = running("night", "cobalt")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h4200dp-hdpi", fontScale = 1.3f) fun `The hub, on, narrow`() = running("narrow")

    /** 2.1.1, a safer hub: "Encrypted browsers only" (N-410), and who joined, in Qefto and in the pairing window (N-411). */
    private fun safer(name: String, look: String = "light") {
        start()
        fun join(who: String, app: Boolean = false) = hub!!.access.run { pair(who, issue("pair").code, "192.168.1.5${peers().size}", app = app, plain = !app) }
        join("Windows PC"); RoomNotices.reset()
        app(Page.Hub, look); tap(hasText("ব্রাউজার সেটআপ"))
        change { hub!!.access.revoke(hub!!.access.peers().first { it.name == "Laptop" }.id); join("Mac") }; settle(4_000)
        val switches = androidx.compose.ui.test.isToggleable() and hasClickAction()
        compose.onAllNodes(switches).let { all -> all[1] }.performSemanticsAction(SemanticsActions.OnClick); settle(1_200)
        assertTrue(shows("২টি ব্রাউজার বিচ্ছিন্ন করবেন?")); pic("safe-ask-$name", "Windows PC")
        tapLast("চালু করুন")
        // Nobody listens here, so the addresses are given; SafeHub211ScreensTest sees them follow.
        hub!!.urls = listOf("https://192.168.1.23:31125"); hub!!.encryptedOnly = true
        settle(3_000); assertTrue(shows("https://192.168.1.23:31125")); assertTrue(shows(HubTrust.ONLY)); pic("safe-on-$name", "Windows PC")
        change { compose.activity.onBackPressedDispatcher.onBackPressed() }
        IncomingAlert.onScreen(true); RoomNotices.reset()
        change { join("Windows PC") }
        assertTrue(shows("Windows PC হাবে যুক্ত হয়েছে")); assertTrue(shows("এনক্রিপশন নেই · ব্রাউজার"))
        // Narrow and in large words they give way to the arrow. "Not encrypted" comes first in Bangla: cut after "encrypted", it said the opposite.
        if (name == "narrow") giving = linkedSetOf("Windows PC হাবে যুক্ত হয়েছে (…)", "এনক্রিপশন নেই · ব্রাউজার (…)")
        pic("safe-joined-$name", "Windows PC"); giving = emptySet()
        RoomNotices.reset(); settle(1_500)
        tap(hasText("পেয়ারিং কোড")); change { join("Pixel 8", app = true) }; settle(3_000)
        assertTrue(shows("Pixel 8 যুক্ত হয়েছে")); assertTrue(shows("এনক্রিপ্ট করা · Qefto ফোন")); pic("safe-pair-$name", "Windows PC")
        RoomNotices.reset(); IncomingAlert.onScreen(false)
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h2600dp-xhdpi") fun `A safer hub`() = safer("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h4200dp-hdpi", fontScale = 1.3f) fun `A safer hub, narrow`() = safer("narrow", "cobalt")

    @Test @Config(sdk = [36], qualifiers = "w411dp-h1500dp-xhdpi") fun `The hub's settings`() { app(Page.HubSettings); pic("settings") }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h2200dp-xhdpi", fontScale = 1.3f) fun `The hub's settings, narrow`() { start(); app(Page.HubSettings, "orchid"); pic("settings-narrow") }

    private fun broadcast(name: String) {
        app(Page.HubBroadcast); assertTrue(shows("হাব চালু করুন বা যুক্ত হোন")); pic("cast-off-$name")
        tap(hasText("দেখুন")); assertTrue(shows("আগে কোনো হাবে যুক্ত হোন")); pic("watch-off-$name")
    }
    @Test fun `Broadcast, no hub`() = broadcast("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Broadcast, no hub, narrow`() = broadcast("narrow")

    private fun live(name: String, look: String = "light") {
        start()
        app(Page.HubBroadcast, look); pic("cast-new-$name")
        tap(hasText("স্ক্রিন")); assertTrue(shows("আমার স্ক্রিন শেয়ার করুন")); pic("cast-screen-$name")
        change { hub!!.broadcast.start("Movie night", listOf(BroadcastItem("a", "holiday.mp4", "video/mp4", 48_000_000, opener = { throw java.io.IOException() })), 8) }
        settle(1_500)
        assertTrue(shows("এখনো কেউ আসেননি।")); pic("cast-live-$name")
        tap(hasText("থামান")); pic("cast-stop-$name")
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1900dp-xhdpi") fun `Broadcast`() = live("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h2600dp-xhdpi", fontScale = 1.3f) fun `Broadcast, narrow`() = live("narrow", "jade")

    /** N-402: a broadcast's videos on their own page, with the bar for the ticked ones, and the pop-up behind +. */
    private fun videos(name: String, look: String = "light") {
        start()
        app(Page.HubBroadcast, look)
        change { hub!!.broadcast.start("Movie night", listOf("holiday", "notes", "Tablet").mapIndexed { i, n -> BroadcastItem("$i", "$n.mp4", "video/mp4", 48_000_000L * (i + 1), opener = { throw java.io.IOException() }, durationMs = 95_000L * (i + 1)) }, 8) }
        settle(1_500)
        assertTrue(shows("এখন চলছে ৩টি")); tap(SemanticsMatcher("the videos' card") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "ভিডিও খুলুন" }); settle(1_000)
        assertTrue(shows("যেগুলো সরাবেন সেগুলোতে টিক দিন")); pic("videos-$name", "notes")
        tap(hasText("যোগের ক্রম")); assertTrue(shows("বেশি দৈর্ঘ্যের আগে")); pic("videos-sort-$name", "notes"); tapLast("নাম A–Z")
        tap(SemanticsMatcher("ticks one") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "holiday নির্বাচন করুন" })
        assertTrue(shows("১টি নির্বাচিত")); assertTrue(shows("এখন কেউ দেখছেন না")); pic("videos-picked-$name", "notes")
    }
    @Test fun `A broadcast's videos`() = videos("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `A broadcast's videos, narrow`() = videos("narrow", "jade")

    /** N-404: who is live, and the password asked for. */
    private fun others(name: String, look: String = "light") {
        start()
        val list = listOf(RoomCast("aaaaaaaa1", "p1", "Tablet", "Movie night", 9, false, false, true, 0, "x", "", false), RoomCast("aaaaaaaa2", "p2", "Laptop", "holiday", 1, false, true, false, 2, "x", "", false),
            RoomCast("aaaaaaaa3", "p3", "Pixel 8", "holiday", 0, true, false, false, 0, "x", "", false))
        Sharing.hosting(HostRoom(hub!!.access, hub!!.library, hub!!.board, casts = { list.map { obj("id" to it.id, "by" to it.by, "byName" to it.byName, "title" to it.title, "files" to it.files, "screen" to it.screen, "party" to it.party, "locked" to it.locked, "watching" to it.watching) } }))
        app(Page.HubBroadcast, look); tap(hasText("দেখুন")); settle(2_500)
        assertTrue(shows("পাসওয়ার্ড লাগবে")); pic("casts-$name")
    }
    @Test fun `Who is live`() = others("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Who is live, narrow`() = others("narrow", "orchid")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.3f) fun `A password asked for, narrow`() {
        page { PasswordSheet("Movie night", "Tablet", "পাসওয়ার্ড মেলেনি। আর ৪ বার চেষ্টা করা যাবে।", false, {}) {} }; pic("password-narrow")
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> flow(name: String) = Sharing::class.java.getDeclaredField(name).apply { isAccessible = true }.get(Sharing) as MutableStateFlow<List<T>>

    private fun share(name: String, look: String = "light") {
        start()
        app(Page.HubShare, look); pic("send-$name")
        val laptop = Sharing.devices.value.first { it.name == "Laptop" }; val tablet = Sharing.devices.value.first { it.name == "Tablet" }
        change {
            flow<Sharing.Outgoing>("outgoingFlow").value = Sharing.Phase.entries.mapIndexed { i, phase ->
                Sharing.Outgoing(i.toLong(), i.toLong(), "holiday.mp4", 176_000_000, if (i % 2 == 0) laptop else tablet, phase, done = 118_000_000, message = if (phase == Sharing.Phase.Failed) "Not accepted within 5 minutes." else "")
            }
        }
        settle(1_200); assertTrue(shows("৫ মিনিটের মধ্যে কেউ নেয়নি।")); pic("sending-$name")
        change {
            flow<Sharing.Incoming>("incomingFlow").value = Sharing.InPhase.entries.mapIndexed { i, phase ->
                Sharing.Incoming("$i", "notes.pdf", "application/pdf", 4_000_000, if (i % 2 == 0) "host" else "x", "Pixel 8", phase, done = 1_000_000, savedAs = "notes (2).pdf", message = if (phase == Sharing.InPhase.Declined) "Stopped" else "")
            }
        }
        tap(hasText("রিসিভ")); settle(1_200); pic("receive-$name")
        tap(hasText("ক্লিপবোর্ড")); pic("clipboard-empty-$name")
        change { hub!!.board.post(hub!!.access.host, "Rahim"); hub!!.board.post(hub!!.access.peers().first(), "Rahim", HubBoard.targets("x", listOf("host"), hub!!.access.peers() + hub!!.access.host)) }
        settle(2_500); assertTrue(shows("এই ফোন থেকে")); pic("clipboard-$name")
        tap(hasText("কাকে পাঠাবেন")); pic("to-$name")
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h2300dp-xhdpi") fun `Share`() = share("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h3600dp-hdpi", fontScale = 1.3f) fun `Share, narrow`() = share("narrow", "orchid")
    @Test fun `Share, no hub`() { app(Page.HubShare); pic("share-off") }

    @Test fun `A watch party on another phone`() {
        page { dev.nostafobic.qefto.watch.PartyChrome("holiday.mp4", false, { 83_000 }, { 3_723_000 }, true, false, {}, {}, {}) {} }
        assertTrue(shows("হোস্ট থামিয়ে রেখেছেন")); pic("party")
        assertEquals(1, compose.onAllNodes(hasContentDescription("১:২৩ / ১:০২:০৩")).fetchSemanticsNodes().size)
    }

    /** Each case of the words put together from parts, in English as they were and in Bangla. */
    @Test fun `The words of sending`() {
        val a = ShareDevice("1", "Pixel 8", false, true); val b = ShareDevice("2", "Laptop", false, false)
        fun row(key: Long, to: ShareDevice, phase: Sharing.Phase, batch: Long = 1, message: String = "") = Sharing.Outgoing(key, batch, "a.mp4", 100, to, phase, message = message)
        val cases = listOf(
            listOf(row(1, a, Sharing.Phase.Asking)) to ("Waiting for Pixel 8 to accept" to "Pixel 8-এর সম্মতির অপেক্ষায়"),
            listOf(row(1, a, Sharing.Phase.Asking), row(2, b, Sharing.Phase.Asking)) to ("Waiting for 2 devices to accept" to "২টি ডিভাইসের সম্মতির অপেক্ষায়"),
            listOf(row(1, a, Sharing.Phase.Sending)) to ("Sending 1 file to Pixel 8" to "১টি ফাইল পাঠানো হচ্ছে Pixel 8-এ"),
            listOf(row(1, a, Sharing.Phase.Sending), row(2, b, Sharing.Phase.Sending), row(3, a, Sharing.Phase.Sending, 2)) to ("Sending 2 files to 2 devices" to "২টি ফাইল পাঠানো হচ্ছে ২টি ডিভাইসে"),
            listOf(row(1, b, Sharing.Phase.Ready), row(2, b, Sharing.Phase.Ready, 2)) to ("Waiting for Laptop to save them" to "Laptop-এ সেভ হওয়ার অপেক্ষায়"),
            listOf(row(1, a, Sharing.Phase.Done), row(2, b, Sharing.Phase.Done)) to ("Sent to 2 devices" to "২টি ডিভাইসে পাঠানো হয়েছে"),
            listOf(row(1, a, Sharing.Phase.Done), row(2, b, Sharing.Phase.Declined)) to ("Sent to 1 of 2" to "২টি ডিভাইসের মধ্যে ১টিতে পাঠানো হয়েছে"),
            listOf(row(1, a, Sharing.Phase.Done), row(2, a, Sharing.Phase.Failed, 2, "The transfer ended.")) to ("Sent 1 of 2 files" to "২টি ফাইলের মধ্যে ১টি পাঠানো হয়েছে"),
        )
        for ((rows, line) in cases) assertEquals(line.second, sendState(rows).line)
        assertEquals("Pixel 8-এ পৌঁছায়নি: ফাইল পাঠানো শেষ হয়ে গেছে", sendState(cases.last().first).reason)
        // What the hub answers stays English on the way; each phone tells it in its own language.
        val clip = HubBoard.Clip("c", "1", "Pixel 8", "x", 0, mapOf("2" to "Laptop", "host" to "x"))
        assertEquals("to you and 1 more", clip.audience("2")); assertEquals("আপনাকে ও আরও ১ জনকে", told(clip.audience("2")))
        assertEquals("to 2 devices", clip.audience("1")); assertEquals("যাবে ২টি ডিভাইসে", told(clip.audience("1")))
        assertEquals("যাবে Laptop-এ", told(clip.copy(to = mapOf("2" to "Laptop")).audience("1")))
        assertEquals("হাবের ফোনে", told(clip.copy(to = mapOf("host" to "x")).audience("1")))
        assertEquals("অন্য ফোন রাজি হয়নি (503)।", told("The other phone said no (503)."))
        assertEquals("এই ফোনে যুক্ত আছে", true, vpnNote(listOf(VpnLink("A VPN", "10.0.0.2")), true, false, false)!!.first.startsWith("একটি VPN এই ফোনে যুক্ত আছে (10.0.0.2)"))
        QeftoLang.set(RuntimeEnvironment.getApplication(), Lang.English)
        for ((rows, line) in cases) assertEquals(line.first, sendState(rows).line)
        assertEquals("Didn't reach Pixel 8: The transfer ended", sendState(cases.last().first).reason)
        assertEquals("A VPN is connected on this phone (10.0.0.2). Start the hub so devices on that network can reach it.", vpnNote(listOf(VpnLink("A VPN", "10.0.0.2")), true, false, false)!!.first)
        assertEquals("Tailscale is connected on this phone (100.1.1.1). Start the hub so devices in your Tailscale network can reach it.", vpnNote(listOf(VpnLink("Tailscale", "100.1.1.1")), true, false, false)!!.first)
        assertEquals("Hub", tr("Hub"))
    }

    private companion object {
        val GIVEN = arrayOf("Tablet", "Laptop", "Pixel 8", "Rahim", "Movie night", "holiday.mp4", "holiday", "notes (2).pdf", "notes.pdf", "http://", "https://", "this-phone", "qefto.local", "Tailscale", "ZeroTier", "WireGuard", "VPN",
            "Received", "APK", "SHA-256", "Windows", "Mac", "Linux", "Android", "iPhone", "CA certificate", "trusted CA", ".cer", "QR", "All files access", "Settings", "Security", "USB", "PRISM", ".srt", "DCIM", "fps")
    }
}
