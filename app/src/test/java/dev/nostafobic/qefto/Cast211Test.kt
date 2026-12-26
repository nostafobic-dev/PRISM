package dev.nostafobic.qefto

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import dev.nostafobic.qefto.ui.shell.Destination as Page

/** 2.1.1 part 2 (N-404), the app's side: going live on a joined phone, who is live, and the password (list211-cast-*.png). */
class Cast211Test : List211Pages() {
    private val root = CastServer.newKey()
    private val ca = HubTls.certificate(root, root, null, emptySet())
    private val access = HubAccess()
    private val desk = CastDesk(access) { { key, address -> listOf(HubTls.certificate(key, root, ca, setOf(address), 2), ca) } }
    private var refuse: Int? = null
    private var asked = mutableListOf<String>()
    private var place: JoinedCast? = null

    @After fun leave() { Casting.joined(null); everyone(true); access.close() }

    private fun everyone(on: Boolean) { @Suppress("UNCHECKED_CAST") (Sharing::class.java.getDeclaredField("everyoneFlow").apply { isAccessible = true }.get(Sharing) as MutableStateFlow<Boolean>).value = on }

    /** This phone on another phone's hub, which answers here ([desk]). */
    private fun joined(): JoinedCast {
        val me = access.session(access.pair("Pixel 8", access.issue("pair").code, "127.0.0.1", app = true))
        val pages = object : Pages { override val version = "1"; override fun asset(name: String) = "".byteInputStream() }
        return JoinedCast(context, PhoneLink("https://192.168.1.23:31125", HubPake.sha256(ca), null), ask = { body ->
            asked += body.getString("op"); refuse?.let { refuse = null; throw PhoneSend.HttpFailure(it, "no") }; access.saw(me.id)
            when (body.getString("op")) { "castCert" -> desk.certify(me, body, "127.0.0.1"); "cast" -> desk.put(me, body, "127.0.0.1"); else -> { desk.end(me.id); obj("ok" to true) } }
        }, server = CastServer(pages)).also { place = it; Casting.joined(it) }
    }
    private fun until(what: String, done: () -> Boolean) { val end = System.currentTimeMillis() + 15_000; while (!done()) { assertTrue(what, System.currentTimeMillis() < end); Thread.sleep(40) } }
    private fun films(n: Int = 3) = items(n)
    /** What's drawn: a hidden password's own letters are known to the test only. */
    private fun drawnText(text: String) = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().any { n ->
        val found = ArrayList<androidx.compose.ui.text.TextLayoutResult>(); compose.runOnUiThread { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(found) }
        found.any { text in it.layoutInput.text.text } }

    @Test fun `the hub hears of a joined phone's broadcast, its changes and its end`() {
        val place = joined()
        runBlocking { place.prepare() }
        place.broadcast.start("Movie night", films(), 4); place.changed()
        until("on the list") { desk.list().size == 1 }
        assertEquals("Movie night", desk.list().single().title); assertEquals(3, desk.list().single().files); assertNotNull("with a small picture", desk.list().single().picture)
        place.broadcast.take("v1"); place.changed(); until("one file less") { desk.list().single().files == 2 }
        // The hub started again and knows nothing: a new certificate, and it's back by itself.
        desk.clear(); refuse = 409; val certificates = asked.count { it == "castCert" }
        until("back on the list") { desk.list().size == 1 && asked.count { it == "castCert" } > certificates }
        place.broadcast.stop(); place.changed(); until("off the list") { desk.list().isEmpty() }; assertTrue("castEnd" in asked)
        // With a password no picture goes to the hub, and the password never does.
        place.broadcast.start("Trip videos", films(), 4, "beach"); place.changed(); until("on again") { desk.list().size == 1 }
        assertTrue(desk.list().single().locked); assertNull(desk.list().single().picture)
        assertFalse("beach" in CastServer(object : Pages { override val version = "1"; override fun asset(name: String) = null }).also { s -> s.broadcast.start("x", films(), 2, "beach") }.told()?.toString().orEmpty())
    }

    @Test fun `an older hub says what to do`() {
        val place = joined(); refuse = 404
        val why = runCatching { runBlocking { place.prepare() } }.exceptionOrNull()!!
        assertEquals("The hub's phone has an older Qefto, where only it can broadcast. Update Qefto there.", why.message)
        everyone(false); app(Page.HubBroadcast); assertTrue(shows("Update the hub's phone")); shoot("cast-old-hub")
    }

    @Test fun `a joined phone goes live, with a password it can show again`() {
        val place = joined()
        app(Page.HubBroadcast)
        assertTrue("no hub of its own needed", shows("New broadcast")); assertTrue(shows("Without one, every device connected to the hub can watch")); shoot("cast-golive")
        compose.onNode(SemanticsMatcher("the password") { n -> n.config.getOrNull(SemanticsProperties.Password) != null }).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("beach")) }
        settle(600); assertTrue(shows("Between Qefto phones it's never sent, not even to the hub")); assertFalse(drawnText("beach")); shoot("cast-golive-password")
        press("Show the password"); assertTrue(drawnText("beach"))
        runBlocking { place.prepare() }
        change { place.broadcast.start("Cousins", films(), 8, "beach") }; settle(1_500)
        assertFalse(drawnText("beach")); shoot("cast-onair")
        press("Show the password"); assertTrue(drawnText("beach")); shoot("cast-onair-password")
        // 2.2.1: changed while it's on: the hub's list hears of it, never the word.
        until("on the list, locked") { place.changed(); desk.list().singleOrNull()?.locked == true }
        tap(hasText("Change")); type("dunes"); assertFalse(drawnText("dunes")); tap(hasText("Save"))
        assertEquals("dunes", place.broadcast.current!!.password); assertTrue(shows("Password changed")); assertFalse("hidden again", drawnText("dunes"))
        tap(hasText("Change")); tap(hasText("Remove") and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isDialog()))
        assertFalse(place.broadcast.current!!.locked); assertTrue(shows("No password")); assertTrue(shows("Everyone on the hub can watch"))
        until("open on the hub's list") { desk.list().single().locked.not() }
        tap(hasText("Add")); type("beach again"); tap(hasText("Save")); assertEquals("beach again", place.broadcast.current!!.password)
        until("locked on the hub's list") { desk.list().single().locked }
    }
    private fun type(word: String) {
        compose.onNode(SemanticsMatcher("the password") { n -> n.config.getOrNull(SemanticsProperties.Password) != null }).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(word)) }
        settle(600)
    }

    private val some = listOf(
        RoomCast("aaaaaaaa1", "p1", "Old phone", "Trip videos", 9, false, false, true, 0, "192.168.1.50:4000", "", false),
        RoomCast("aaaaaaaa2", "p2", "Tablet", "Birthday films", 14, false, false, false, 2, "192.168.1.51:4000", "", true),
        RoomCast("aaaaaaaa3", "p3", "Desktop phone", "Desktop phone's screen", 0, true, false, false, 1, "192.168.1.52:4000", "", false))
    /** What the hub has on its list now; its page looks about once a second. */
    @Volatile private var live = emptyList<RoomCast>()
    private fun watch(look: String = "jade", list: List<RoomCast> = some) {
        startHub(); live = list
        val picture = java.io.ByteArrayOutputStream().also { scene(4, 320, 180).compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
        Sharing.hosting(HostRoom(hub!!.access, hub!!.library, hub!!.board, casts = { live.map { obj("id" to it.id, "by" to it.by, "byName" to it.byName, "title" to it.title, "files" to it.files,
            "screen" to it.screen, "party" to it.party, "locked" to it.locked, "watching" to it.watching, "address" to it.address, "leaf" to it.leaf, "picture" to it.picture) } }, pictureOf = { picture }))
        app(Page.HubBroadcast, look); tap(hasText("Watch")); settle(3_000)
    }

    @Test fun `who is live, on the hub's own phone too`() {
        watch()
        for (line in listOf("Trip videos", "Old phone · 9 videos", "Asks for a password", "Tablet · 14 videos", "2 watching", "1 watching")) assertTrue(line, shows(line))
        shoot("cast-watch"); assertFalse("a screen has no count of videos", shows("Desktop phone · "))
        // One ends: the others stay.
        live = some.drop(1); val end = System.currentTimeMillis() + 15_000
        while (shows("Trip videos") && System.currentTimeMillis() < end) settle(300)
        assertFalse(shows("Trip videos")); assertTrue(shows("Birthday films"))
    }
    @Test fun `who is live, by day`() { watch("light"); shoot("cast-watch-light") }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h800dp-xhdpi", fontScale = 1.3f) fun `who is live, on a narrow phone with large text`() { watch("espresso"); shoot("cast-watch-narrow") }
    @Test fun `nobody is live`() { watch(list = emptyList()); assertTrue(shows("Nobody is live")); shoot("cast-watch-empty") }

    @Test fun `the password is asked for, and a wrong one says so`() {
        val tried = mutableListOf<String>(); val error = androidx.compose.runtime.mutableStateOf("")
        page { PasswordSheet("Trip videos", "Old phone", error.value, false, {}) { tried += it } }
        assertTrue(shows("Old phone asks for a password."))
        compose.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("sea")) }; settle(500)
        tap(hasText("Watch")); assertEquals(listOf("sea"), tried)
        change { error.value = "That's not the password. 4 tries left." }
        assertTrue(shows("4 tries left")); shoot("cast-password", all = true)
        assertEquals("the wrong one is gone from the field", "", compose.onNode(hasSetTextAction()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text)
    }
}
