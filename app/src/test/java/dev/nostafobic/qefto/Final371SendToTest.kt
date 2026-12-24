package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * 2.1.0 (371), part 3, point 9 (the owner's pick B): Send to is one line that opens a list, always in the same order,
 * with round ticks; nobody ticked is nobody. Pictures: app/build/screenshots/371-sendto-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final371SendToTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var runtime: HubRuntime? = null

    @After fun forget() {
        HubService.current.value = null; runtime?.close()
        Sharing.hosting(null); Sharing.reset()
    }

    private val tab = ShareDevice("t", "Galaxy Tab", host = false, app = true)
    private val brave = ShareDevice("b", "Brave Browser", host = false, app = false)
    private val fox = ShareDevice("f", "Firefox", host = false, app = false)
    private val here = listOf(fox, brave, tab)

    // --- Who gets it --------------------------------------------------------------------------------------------------

    @Test fun qeftoPhonesFirstThenBrowsersByName() {
        val hub = ShareDevice("host", "QEFTO phone", host = true, app = false)
        val pixel = ShareDevice("p", "pixel 8", host = false, app = true)
        val twin = ShareDevice("a", "Firefox", host = false, app = false)
        val order = listOf(tab, hub, pixel, brave, twin, fox)
        assertEquals(order, order.shuffled(kotlin.random.Random(4)).inOrder())
        assertEquals(order, order.reversed().inOrder())
        assertEquals(listOf("Runs the hub", "Qefto phone", "Browser"), listOf(hub, pixel, fox).map(::deviceKind))
    }

    @Test fun untickingOneKeepsTheOthersAndNobodyIsNobody() {
        val all = SendTo()
        assertEquals("Everyone · 3 devices", all.words(here))
        val two = all.toggle(brave, here)
        assertEquals(listOf(fox, tab), two.devices(here)); assertEquals("2 devices", two.words(here))
        assertEquals(ToggleableState.Indeterminate, two.all(here))
        val one = two.toggle(fox, here)
        assertEquals("Galaxy Tab", one.words(here))
        val none = one.toggle(tab, here)
        assertTrue(none.devices(here).isEmpty()); assertEquals("Nobody ticked", none.words(here))
        assertEquals(ToggleableState.Off, none.all(here))
        // Every one ticked by hand is everyone, and Everyone turns them all off and on.
        assertEquals(all, two.toggle(brave, here))
        assertEquals(all, two.toggleAll()); assertEquals(none, all.toggleAll()); assertEquals(all, none.toggleAll())
    }

    @Test fun whoComesAndGoes() {
        val late = ShareDevice("l", "Edge", host = false, app = false)
        // Everyone takes in who joins later; a choice doesn't.
        assertTrue(SendTo().has(late)); assertEquals(4, SendTo().devices(here + late).size)
        val some = SendTo().toggle(brave, here)
        assertFalse(some.has(late)); assertEquals(2, some.devices(here + late).size)
        // The only one ticked leaves: nobody gets it (it went to everyone), also with one other device left.
        val onlyFox = SendTo(false, setOf("f"))
        assertTrue(onlyFox.devices(listOf(brave)).isEmpty()); assertEquals("Nobody ticked", onlyFox.words(listOf(brave, tab)))
        // The one left out leaves: still a choice, so the next to join isn't taken in unasked.
        assertEquals(ToggleableState.Indeterminate, some.all(listOf(fox, tab)))
        assertFalse(some.has(late))
    }

    @Test fun theChoiceIsKeptWhileThePageIsAway() {
        listOf(SendTo(), SendTo(false), SendTo(false, setOf("a", "b"))).forEach { to ->
            val saved = with(SendTo.Saver) { SaverScope { true }.save(to) }!!
            assertEquals(to, SendTo.Saver.restore(saved))
        }
    }

    // --- The page and its list ----------------------------------------------------------------------------------------

    private fun hosting(): HubRuntime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0).also {
        it.access.pair("Firefox", it.access.issue("pair").code, "192.168.1.41")
        it.access.pair("Brave Browser", it.access.issue("pair").code, "192.168.1.42")
        it.access.pair("Galaxy Tab", it.access.issue("pair").code, "192.168.1.40", app = true)
        runtime = it
        HubService.current.value = it
        Sharing.hosting(HostRoom(it.access, it.library))
    }

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { devicesAnswer(); Thread.sleep(100); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
    }

    private fun page() {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(GrabStore.get(compose.activity), Incoming(), {}, Destination.HubShare) }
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

    private val box = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
    private fun row(name: String): SemanticsNodeInteraction = compose.onNode(hasText(name) and box)
    private fun SemanticsNodeInteraction.is_(state: ToggleableState) = assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, state))
    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

    @Test fun oneLineOpensTheListAndTheListDecides() {
        hosting(); page()
        compose.onNodeWithText("Everyone · 3 devices", substring = true).assertExists()
        shoot("371-sendto-1-line")
        // Something to send: this app itself.
        compose.onNodeWithText("Installed apps").performClick()
        settle(1_500)
        compose.onNode(hasText("Qefto") and hasClickAction()).performClick()
        settle(1_000)
        compose.onNodeWithText("1 picked").assertExists()
        compose.onNodeWithText("to 3 devices", substring = true).assertExists()
        button("Send").assertIsEnabled()

        compose.onNodeWithText("Everyone · 3 devices", substring = true).performClick()
        settle(1_200)
        val tops = listOf("Everyone", "Galaxy Tab", "Brave Browser", "Firefox").map { row(it).is_(ToggleableState.On); row(it).getBoundsInRoot().top }
        assertEquals("Not in order: $tops", tops.sorted(), tops)
        listOf("Everyone", "Galaxy Tab", "Brave Browser", "Firefox").forEach { assertTrue(row(it).getBoundsInRoot().let { b -> b.bottom - b.top } >= 48.dp) }
        compose.onNode(hasText("Qefto phone") and hasText("Galaxy Tab")).assertExists()
        shoot("371-sendto-2-everyone")
        row("Firefox").performClick(); settle(600)
        row("Firefox").is_(ToggleableState.Off); row("Galaxy Tab").is_(ToggleableState.On); row("Everyone").is_(ToggleableState.Indeterminate)
        shoot("371-sendto-3-some")
        row("Everyone").performClick(); settle(400)
        row("Firefox").is_(ToggleableState.On)
        row("Everyone").performClick(); settle(600)
        listOf("Everyone", "Galaxy Tab", "Brave Browser", "Firefox").forEach { row(it).is_(ToggleableState.Off) }
        shoot("371-sendto-4-nobody")
        button("Done").performClick(); settle(1_200)
        row("Firefox").assertDoesNotExist()
        // Nobody ticked: Send is off (it went to everyone).
        compose.onNodeWithText("Nobody ticked", substring = true).assertExists()
        compose.onNodeWithText("nobody ticked", substring = true).assertExists()
        button("Send").assertIsNotEnabled()
        shoot("371-sendto-5-off")
    }

    @Test fun aDeviceThatLeavesGoesFromTheListAndOneThatJoinsComesIn() {
        val hub = hosting(); page()
        compose.onNodeWithText("Everyone · 3 devices", substring = true).performClick(); settle(1_200)
        row("Brave Browser").performClick(); row("Galaxy Tab").performClick(); settle(400)
        // Only Firefox is ticked, and it leaves.
        hub.access.revoke(hub.access.peers().first { it.name == "Firefox" }.id)
        settle(3_000)
        row("Firefox").assertDoesNotExist()
        row("Everyone").is_(ToggleableState.Off)
        hub.access.pair("Edge", hub.access.issue("pair").code, "192.168.1.43")
        settle(3_000)
        row("Edge").is_(ToggleableState.Off)
        assertTrue(row("Edge").getBoundsInRoot().top > row("Brave Browser").getBoundsInRoot().top)
        button("Done").performClick(); settle(1_000)
        compose.onNodeWithText("Nobody ticked", substring = true).assertExists()
    }

    @Test fun oneDeviceIsCalledByItsName() {
        val hub = hosting()
        hub.access.peers().filter { it.name == "Firefox" || it.name == "Brave Browser" }.forEach { hub.access.revoke(it.id) }
        page()
        compose.onNodeWithText("Send to").assertExists()
        compose.onNodeWithText("Galaxy Tab", substring = true).assertExists()
    }

    @Test @Config(qualifiers = "w328dp-h640dp-xxhdpi", fontScale = 1.3f)
    fun aSmallPhoneWithLargeTextAtNight() {
        val to = mutableStateOf(SendTo(false, setOf("b")))
        val long = ShareDevice("x", "Living room tablet with a very long name", host = false, app = true)
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoTheme(dark = true) { SendToSheet(to.value, here + long, {}) { to.value = it } } }
        settle(1_200)
        val name = row("Living room tablet with a very long name").getBoundsInRoot()
        assertTrue("$name", name.right <= 328.dp)
        shoot("371-sendto-6-small")
    }
}
