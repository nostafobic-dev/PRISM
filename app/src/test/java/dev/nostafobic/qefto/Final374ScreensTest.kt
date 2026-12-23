package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.StorageVolumeBuilder
import java.io.File
import java.time.Duration
import kotlin.math.abs

/** 2.1.0 (374) on screen: see [Final374Test]. Pictures: app/build/screenshots/374-*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final374ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Suppress("UNCHECKED_CAST")
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        return global.getMethod("getWindowViews").invoke(global.getMethod("getInstance").invoke(null)) as List<View>
    }

    private fun draw(): Bitmap {
        val root = windows().last { it.width > 0 && it.height > 0 }
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun shoot(name: String): Bitmap = draw().also { bitmap ->
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "374-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val density get() = compose.activity.resources.displayMetrics.density
    private fun apply() = compose.runOnUiThread { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
    private fun change(what: () -> Unit) { compose.runOnUiThread { what() }; apply() }
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(node: SemanticsNodeInteraction) { node.performSemanticsAction(SemanticsActions.OnClick); apply(); compose.mainClock.advanceTimeByFrame() }
    private fun top(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot.top / density
    private val boxes = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)

    /** Lets work on other threads finish while the screen's clock steps along. */
    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { Thread.sleep(20); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40)); compose.mainClock.advanceTimeBy(40) }
    }

    private fun page(look: String = "dark", content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look)) {
                CompositionLocalProvider(LocalToast provides ToastState()) { Box(Modifier.fillMaxSize().qeftoField()) { content() } }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
    }

    // --- A channel's 300 videos -------------------------------------------------------------------------------------

    private val link = "https://youtube.com/@samzonebd"
    private fun channel(n: Int) = PlaylistDetails(Playlists.normalize(link), "SamZone - Videos", "SamZone",
        List(n) { PlaylistEntry("https://www.youtube.com/watch?v=v$it", "Video number ${it + 1}, with a title long enough to need its second line", 400L + it, "") }, n >= Playlists.LIMIT)

    @Test fun onlyTheRowsOnScreenAreMade() {
        val queued = ArrayList<String>()
        page("light") { DownloadScreen(link, {}, Preferences(), {}, { queued += "queue" }) }
        tap(compose.onNode(hasText("Playlist") and hasClickAction())); compose.mainClock.advanceTimeBy(600)
        val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
        // The first page of the list, while the rest is still being read.
        change { model.inspecting = true; model.arrive(channel(30)) }
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue(shows("30 so far")); assertTrue(shows("Stop here")); assertTrue(shows("30 chosen"))
        shoot("playlist-1-reading")
        change { model.arrive(channel(300)); model.inspecting = false }
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue(shows("first 300 items")); assertFalse(shows("so far"))
        val made = compose.onAllNodes(boxes).fetchSemanticsNodes().size
        assertTrue("$made rows are made for 300", made in 6..24)
        shoot("playlist-2-whole")
        // A tap on a row unticks it, and only it.
        tap(compose.onAllNodes(boxes)[1]); compose.mainClock.advanceTimeBy(500)
        assertEquals(299, model.picked.size); assertTrue(shows("299 chosen"))
        shoot("playlist-3-ticks")
        // The page's items: its title, the link, the list's head, the rows shown, Show more, the way on (375; the options
        // that stood there are in the list's bar, [Final375ScreensTest]).
        fun to(item: Int) { compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(item) }; apply(); compose.mainClock.advanceTimeBy(600) }
        to(3 + 47)
        assertTrue(shows("Showing 50 of 300. The other 250 are chosen too."))
        shoot("playlist-4-more")
        to(3 + 51); assertTrue(shows("Load the next 300"))
        tap(compose.onNode(hasText("Show 50 more") and hasClickAction())); compose.mainClock.advanceTimeBy(800)
        assertEquals(100, model.more)
        assertTrue(compose.onAllNodes(boxes).fetchSemanticsNodes().size < 24)
        // With everything shown there's nothing more to show.
        change { model.more = 300 }; compose.mainClock.advanceTimeBy(300)
        to(3 + 300); assertTrue(shows("Load the next 300")); assertEquals(299, model.picked.size)
        assertFalse(shows("Show 50 more")); assertTrue(compose.onAllNodes(boxes).fetchSemanticsNodes().size < 24)
        // Coming back to a page that's scrolled leaves it there.
        assertEquals(Playlists.normalize(link), model.arrived)
    }

    // --- Rows that fade in whole ------------------------------------------------------------------------------------

    @Test fun aRowIsWholeWhileItFadesIn() {
        var rows by mutableStateOf<List<String>?>(null)
        page("jade") {
            CompositionLocalProvider(dev.nostafobic.qefto.ui.shell.LocalPagePadding provides androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                QeftoLazyPage {
                    item(key = "title") { QeftoText("Phone storage") }
                    rows?.let { list -> cardItems(list, key = { it }) { ExplorerRow(it, "0 items · Dec 9, 2026", R.drawable.ic_folder, folder = true, selecting = true, selected = false, onClick = {}) } }
                    item(key = "under") { QeftoText("Under", Modifier.testTag("under")) }
                }
            }
        }
        change { rows = listOf("Alarms", "Android", "Audiobooks", "DCIM", "Documents") }
        var checked = 0
        repeat(14) { frame ->
            compose.mainClock.advanceTimeByFrame()
            val names = compose.onAllNodes(hasText("0 items", substring = true) and hasClickAction()).fetchSemanticsNodes()
            if (names.size < 5) return@repeat
            val b = draw()
            if (frame == 8) shoot("rows-fading")
            for (row in names.take(4)) {
                val r = row.boundsInRoot
                val x = (r.right - 40 * density).toInt()
                val high = b.getPixel(x, (r.top + 6 * density).toInt()); val low = b.getPixel(x, (r.bottom - 6 * density).toInt())
                assertTrue("frame $frame: the row's foot is cut (${Integer.toHexString(high)} over ${Integer.toHexString(low)})", near(high, low, 3))
                checked++
            }
        }
        assertTrue("$checked rows looked at", checked >= 20)
        compose.mainClock.advanceTimeBy(1_000)
        // The rows meet, and the page's gap comes after the last one.
        val all = compose.onAllNodes(hasText("0 items", substring = true) and hasClickAction()).fetchSemanticsNodes().map { it.boundsInRoot }
        all.zipWithNext { a, b -> assertEquals(a.bottom, b.top, 1f) }
        assertEquals(16f, top(compose.onNodeWithTag("under")) - all.last().bottom / density, 1f)
        shoot("rows-there")
    }

    private fun near(a: Int, b: Int, by: Int) = listOf(16, 8, 0).all { abs((a shr it and 255) - (b shr it and 255)) <= by }

    // --- A long list in a pop-up ------------------------------------------------------------------------------------

    @Test fun aPopUpGlidesUpToALongListAndDownFromIt() {
        val app = compose.activity
        ShadowEnvironment.addExternalDir("phone")
        val phone = android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }.canonicalFile
        shadowOf(app.getSystemService(android.os.storage.StorageManager::class.java)).addStorageVolume(
            StorageVolumeBuilder("primary", phone, "Internal", android.os.Process.myUserHandle(), "mounted").setIsPrimary(true).build())
        shadowOf(app.getSystemService(android.app.AppOpsManager::class.java))
            .setMode("android:manage_external_storage", android.os.Process.myUid(), app.packageName, android.app.AppOpsManager.MODE_ALLOWED)
        repeat(28) { File(phone, "Folder %02d".format(it)).mkdirs() }
        page("dark") { DestinationDialog(Destination(), {}, {}) }
        compose.mainClock.advanceTimeBy(1_000)
        val title = compose.onNode(hasText("Custom path") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        fun until(text: String) {
            val end = System.currentTimeMillis() + 5_000
            while (!shows(text) && System.currentTimeMillis() < end) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeByFrame() }
            assertTrue(text, shows(text))
        }
        tap(compose.onNode(hasText("Custom path") and hasClickAction())); until("Phone storage"); compose.mainClock.advanceTimeBy(1_200)
        fun run(tapped: String, then: String): List<Float> {
            val from = top(title)
            tap(compose.onNode(hasText(tapped) and hasClickAction())); until(then)
            return listOf(from) + List(60) { n -> if (n == 6) shoot("folders-${if (then.startsWith("Back")) "up" else "down"}"); compose.mainClock.advanceTimeByFrame(); top(title) }
        }
        fun check(what: String, seen: List<Float>) {
            val way = abs(seen.last() - seen.first())
            assertTrue("$what goes a long way: $seen", way > 200f)
            val steps = seen.zipWithNext { a, b -> abs(b - a) }
            assertTrue("$what jumps ${steps.max()} of $way: $seen", steps.max() < way * 0.14f)
            assertTrue("$what waits before it moves: $seen", abs(seen[6] - seen[0]) > way * 0.05f)
            val most = seen.indexOfFirst { abs(it - seen.first()) > way * 0.95f } * 16
            assertTrue("$what takes $most ms: $seen", most in 180..450)
            assertTrue("$what ends at rest", steps.takeLast(5).max() < 0.4f)
        }
        val up = run("Phone storage", "Back to all storage"); check("up", up)
        shoot("folders-long")
        val down = run("Back to all storage", "Movies/Qefto"); check("down", down)
        assertEquals("back where it was", up.first(), down.last(), 1.5f)
    }

    /** What stands under a view that changes, in a pop-up, glides with it. */
    @Test fun whatIsUnderAViewInAPopUpDoesNotJump() {
        var tall by mutableStateOf(false)
        page("dark") {
            dev.nostafobic.qefto.design.QeftoSheet({}, "Pop-up") {
                dev.nostafobic.qefto.design.ViewSwitch(tall) { Box(Modifier.padding(vertical = if (it) 130.dp else 10.dp)) { QeftoText(if (it) "Tall" else "Short") } }
                QeftoText("Below", Modifier.testTag("below"))
            }
        }
        val title = compose.onNode(hasText("Pop-up") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        for (to in listOf(true, false)) {
            change { tall = to }
            val seen = List(60) { compose.mainClock.advanceTimeByFrame(); top(compose.onNodeWithTag("below")) - top(title) }
            assertTrue("it moves: $seen", abs(seen.last() - seen.first()) > 200f)
            assertTrue("it jumps: $seen", seen.zipWithNext { a, b -> abs(b - a) }.max() < 40f)
        }
    }

    // --- The app lock and a keyboard --------------------------------------------------------------------------------

    @OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
    @Test fun aKeyboardReachesNothingUnderTheLock() {
        val app = compose.activity
        var under = 0
        var typed by mutableStateOf("")
        var focus: FocusManager? = null
        var input: InputModeManager? = null
        shadowOf(app.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true)
        app.getSharedPreferences("qefto.lock", android.content.Context.MODE_PRIVATE).edit().putBoolean("on", true).commit()
        try {
            AppLock.unlock()
            compose.mainClock.autoAdvance = false
            compose.setContent {
                focus = LocalFocusManager.current; input = LocalInputModeManager.current
                AppLockGate { QeftoTheme(look = QeftoLooks.of("dark")) { Column {
                    BasicTextField(typed, { typed = it }, Modifier.testTag("field"))
                    Box(Modifier.padding(40.dp).clickable { under++ }) { QeftoText("Private") }
                    Box(Modifier.padding(40.dp).clickable { under++ }) { QeftoText("Private too") }
                } } }
            }
            compose.mainClock.advanceTimeBy(1_500)
            fun next(n: Int = 1) = repeat(n) { compose.runOnUiThread { input!!.requestInputMode(InputMode.Keyboard); focus!!.moveFocus(FocusDirection.Next) }; compose.mainClock.advanceTimeByFrame() }
            fun enter() { compose.onRoot().performKeyInput { pressKey(Key.Enter) }; compose.mainClock.advanceTimeBy(300) }
            // Unlocked, the keyboard works: that's how it got under the cover before.
            next(2); enter(); assertEquals(1, under)
            // A field has it as Qefto locks.
            compose.onNodeWithTag("field").performSemanticsAction(SemanticsActions.RequestFocus); compose.mainClock.advanceTimeByFrame()
            compose.runOnUiThread { AppLock.processStarted(app, false) }; assertTrue(AppLock.locked.value); apply()
            compose.mainClock.advanceTimeBy(1_500)
            compose.onRoot().performKeyInput { pressKey(Key.A) }; compose.mainClock.advanceTimeBy(300)
            assertEquals("nothing is typed under it", "", typed)
            for (way in listOf(FocusDirection.Next, FocusDirection.Previous, FocusDirection.Up, FocusDirection.Down, FocusDirection.Enter)) repeat(5) {
                compose.runOnUiThread { input!!.requestInputMode(InputMode.Keyboard); focus!!.moveFocus(way) }; compose.mainClock.advanceTimeByFrame()
                compose.onRoot().performKeyInput { pressKey(Key.Tab) }; compose.mainClock.advanceTimeByFrame()
                assertFalse("$way", compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true) and hasText("Private", substring = true)).fetchSemanticsNodes().isNotEmpty())
            }
            enter(); assertEquals("nothing under the lock is pressed", 1, under)
            assertTrue("still locked", AppLock.locked.value)
            compose.runOnUiThread { AppLock.unlock() }; apply(); compose.mainClock.advanceTimeBy(500)
            next(2); enter(); assertEquals("and it works again after", 2, under)
        } finally { AppLock.set(app, false) }
    }

    // --- Pictures ----------------------------------------------------------------------------------------------------

    @Test fun picturesOfTheMainButtonAtNight() {
        val store = GrabStore.get(compose.activity)
        try {
            store.setPreferences { it.copy(theme = "dark", nightLook = "jade") }
            compose.mainClock.autoAdvance = false
            compose.setContent { QeftoApp(store, Incoming(), {}, Destination.HubBroadcast) }
            settle(1_500)
            for (look in listOf("jade", "orchid", "cobalt", "espresso", "radar")) {
                change { store.setPreferences { it.copy(nightLook = look) } }; settle(900)
                shoot("night-$look")
            }
        } finally { store.setPreferences { it.copy(theme = "system", nightLook = "dark") } }
    }

    @Test fun picturesOfTheDayAndNightLoop() {
        page("dark") { Box(Modifier.padding(40.dp)) { DayNightTile("light", "dark", 96.dp) } }
        repeat(26) { n -> shoot("loop-%02d".format(n)); compose.mainClock.advanceTimeBy(DayNight.LOOP_MS / 26L) }
    }
}
