package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * 2.1.0 (373), the owner's point 4: Share › Clipboard has Send's "Send to". A text for some is told only to them and its
 * sender. Pictures: app/build/screenshots/373-clip-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final373ClipboardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var runtime: HubRuntime? = null

    @After fun forget() {
        ScreenCastService.turned.value = null
        HubService.current.value = null; runtime?.close()
        Sharing.hosting(null); Sharing.reset()
    }

    private fun hosting(): HubRuntime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0).also {
        it.access.pair("Firefox", it.access.issue("pair").code, "192.168.1.41")
        it.access.pair("Galaxy Tab", it.access.issue("pair").code, "192.168.1.40", app = true)
        runtime = it
        HubService.current.value = it
        Sharing.hosting(HostRoom(it.access, it.library, it.board))
    }

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        // 376: all of [ms] on the page's own clock too; on a busy computer a page was still leaving when the test went on.
        var played = 0L
        while (played < ms || System.currentTimeMillis() < end) { devicesAnswer(); Thread.sleep(50); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); compose.mainClock.advanceTimeBy(50); played += 50 }
        compose.waitForIdle()
    }

    private fun page(tab: Destination) {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(GrabStore.get(compose.activity), Incoming(), {}, tab) }
        settle(2_000)
    }

    /** The page with the sheet's window over it, as on the phone. */
    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            val windows = Class.forName("android.view.WindowManagerGlobal").let { c ->
                @Suppress("UNCHECKED_CAST")
                c.getDeclaredField("mViews").apply { isAccessible = true }.get(c.getMethod("getInstance").invoke(null)) as List<android.view.View>
            }
            windows.filter { it !== root && it.isShown && it is ViewGroup }.forEach { v ->
                val at = IntArray(2); v.getLocationOnScreen(at)
                canvas.save(); canvas.translate(at[0].toFloat(), at[1].toFloat()); v.draw(canvas); canvas.restore()
            }
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private val alice = HubPeer("a", "Alice", Long.MAX_VALUE)
    private val bob = HubPeer("b", "Bob", Long.MAX_VALUE)
    private val carol = HubPeer("c", "Carol", Long.MAX_VALUE)
    private val host = HubPeer("host", "Qefto phone", Long.MAX_VALUE)
    private fun status(block: () -> Unit) = runCatching(block).exceptionOrNull().let { (it as HubError).status }

    @Test fun aTextForSomeIsToldToNobodyElse() {
        val board = HubBoard()
        board.post(alice, "for all")
        val private = board.post(alice, "for Bob", listOf(bob))
        assertEquals(listOf("for Bob", "for all"), board.list("a").map { it.text })
        assertEquals(listOf("for Bob", "for all"), board.list("b").map { it.text })
        // Neither the others nor the hub's own phone.
        listOf("c", "host", "late").forEach { assertEquals(listOf("for all"), board.list(it).map { c -> c.text }) }
        assertFalse(board.json("host").toString().contains("for Bob"))
        assertFalse(board.json("c").toString().contains("Bob"))
        // Who can't see it can't remove it either, and isn't told it's there.
        assertEquals(404, status { board.remove(private.id, "host") })
        assertEquals(404, status { board.remove(private.id, "c") })
        assertEquals(403, status { board.remove(private.id, "b") })
        board.remove(private.id, "a")
        assertEquals(1, board.list().size)
    }

    @Test fun eachIsToldWhoGotItInTheirOwnWords() {
        val board = HubBoard()
        assertEquals("", board.post(alice, "x").audience("b"))
        val one = board.post(alice, "x", listOf(bob))
        assertEquals("to Bob", one.audience("a")); assertEquals("only to you", one.audience("b"))
        val two = board.post(alice, "x", listOf(bob, carol))
        assertEquals("to 2 devices", two.audience("a")); assertEquals("to you and 1 more", two.audience("c"))
        assertEquals("to the hub phone", board.post(alice, "x", listOf(host)).audience("a"))
    }

    @Test fun nobodyAndDevicesThatLeftAreRefused() {
        val peers = listOf(host, alice, bob)
        assertEquals(listOf(bob), HubBoard.targets("a", listOf("b", "gone"), peers))
        assertEquals(400, status { HubBoard.targets("a", emptyList(), peers) })
        assertEquals(409, status { HubBoard.targets("a", listOf("gone"), peers) })
        assertEquals("not to oneself", 409, status { HubBoard.targets("a", listOf("a"), peers) })
        assertEquals(400, status { HubBoard().post(alice, "x", emptyList()) })
    }

    @Test fun aBrowserSendsToOneDevice() {
        val hub = hosting()
        val (fox, tab) = listOf("Firefox", "Galaxy Tab").map { name -> hub.access.peers().first { it.name == name } }
        fun clip(text: String, to: List<String>?) = hub.action(fox, obj("op" to "clip", "text" to text).apply { if (to != null) put("to", org.json.JSONArray(to)) })
        clip("everyone", null); clip("the tab only", listOf(tab.id))
        fun texts(peer: HubPeer) = hub.state(peer).getJSONArray("clips").let { c -> (0 until c.length()).map { c.getJSONObject(it).getString("text") } }
        assertEquals(listOf("the tab only", "everyone"), texts(tab)); assertEquals(listOf("the tab only", "everyone"), texts(fox))
        assertEquals(listOf("everyone"), texts(hub.access.host))
        assertEquals(400, status { clip("nobody", emptyList()) })
        assertEquals(2, hub.board.list().size)
    }

    @Test fun thePageSendsToTheTickedOnes() {
        val hub = hosting(); page(Destination.HubShare)
        compose.onNodeWithText("Clipboard").performClick(); settle(1_200)
        assertTrue(shows("Everyone · 2 devices"))
        shoot("373-clip-1-page")
        button("Send").assertIsNotEnabled()
        compose.onNodeWithText("Everyone · 2 devices", substring = true).performClick(); settle(1_000)
        val box = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
        compose.onNode(hasText("Firefox") and box).performClick(); settle(500)
        shoot("373-clip-2-sheet")
        button("Done").performClick(); settle(1_000)
        assertTrue(shows("Galaxy Tab"))
        compose.onNode(hasSetTextAction()).performTextInput("https://example.org/for-the-tab"); settle(300)
        button("Send").assertIsEnabled().performClick(); settle(2_200)
        val sent = hub.board.list().single()
        assertEquals(listOf("Galaxy Tab"), sent.to?.values?.toList())
        assertTrue(shows("From this phone · to Galaxy Tab"))
        shoot("373-clip-3-sent")
        // The ticked one leaves: Send goes off instead of sending to everyone.
        hub.access.revoke(hub.access.peers().first { it.name == "Galaxy Tab" }.id); settle(3_000)
        compose.onNode(hasSetTextAction()).performTextInput("later"); settle(300)
        assertTrue(shows("Nobody ticked"))
        button("Send").assertIsNotEnabled()
    }
}
