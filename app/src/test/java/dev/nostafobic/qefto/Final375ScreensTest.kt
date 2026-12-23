package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.ui.shell.Destination as Page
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

/** 2.1.0 (375) on screen: see [Final375Test]. Pictures: app/build/screenshots/375-*.png. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final375ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Suppress("UNCHECKED_CAST")
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        return global.getMethod("getWindowViews").invoke(global.getMethod("getInstance").invoke(null)) as List<View>
    }

    private fun shoot(name: String) {
        val root = windows().last { it.width > 0 && it.height > 0 }
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "375-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun apply() = compose.runOnUiThread { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
    private fun change(what: () -> Unit) { compose.runOnUiThread { what() }; apply() }
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    private fun tap(node: SemanticsNodeInteraction) { node.performSemanticsAction(SemanticsActions.OnClick); apply(); compose.mainClock.advanceTimeByFrame() }
    /** A tab of the tab bar, chosen or not. */
    private fun tab(name: String) = hasContentDescription(name, substring = true) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private val clear = hasContentDescription("Clear the picks")
    private fun there(what: SemanticsMatcher) = compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty()
    private fun queueButton() = compose.onNode(hasText("Queue") and hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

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

    // --- Queue in the tab bar's place -------------------------------------------------------------------------------

    private val link = "https://youtube.com/@samzonebd"
    private fun channel(n: Int, next: Int = 0) = PlaylistDetails(Playlists.normalize(link), "SamZone - Videos", "SamZone",
        List(n) { PlaylistEntry("https://www.youtube.com/watch?v=v$it", "Video number ${it + 1}, with a title long enough to need its second line", 400L + it, "") }, next > 0, next = next)

    /** The whole app on Download's Playlist tab, with the first [n] of a channel's videos read. */
    private fun app(look: String, n: Int = 300, next: Int = 301, test: (GrabStore, DownloadModel) -> Unit) {
        val store = GrabStore.get(compose.activity)
        // Queueing plans the next start; the app sets WorkManager up itself, a test has to.
        runCatching { androidx.work.WorkManager.getInstance(compose.activity) }.onFailure { androidx.work.WorkManager.initialize(compose.activity, androidx.work.Configuration.Builder().build()) }
        try {
            store.setPreferences { it.copy(theme = if (look == "light") "light" else "dark", nightLook = look.takeIf { l -> l != "light" } ?: "dark") }
            compose.mainClock.autoAdvance = false
            compose.setContent { QeftoApp(store, Incoming(link), {}, Page.Download) }
            settle(1_200)
            tap(compose.onNode(hasText("Playlist") and hasClickAction())); settle(600)
            val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
            change { model.arrive(channel(n, next)) }
            settle(1_200)
            test(store, model)
        } finally {
            store.setPreferences { it.copy(theme = "system", nightLook = "dark") }
            store.downloads.value.forEach { store.drop(it.id) }
        }
    }

    @Test fun queueStandsInTheTabBarsPlace() = app("light") { store, model ->
        assertTrue(shows("300 chosen")); assertTrue(shows("MP4, best quality")); assertFalse("the tab bar gave way", there(tab("Library")))
        queueButton().assertIsEnabled()
        shoot("bar-light")
        // Its words open the choices, and say what was chosen.
        tap(compose.onNode(hasText("300 chosen") and hasClickAction())); settle(900)
        assertTrue(shows("Format and quality")); assertTrue(shows("Wi-Fi only")); assertTrue(shows("Downloads run one at a time"))
        shoot("choices-light")
        tap(compose.onNode(hasText("Audio") and hasClickAction() and hasAnyAncestor(isDialog()))); settle(500)
        tap(compose.onNode(hasText("Done") and hasClickAction())); settle(700)
        assertFalse(model.choosing); assertTrue(shows("MP3, best quality"))
        // None chosen: the tab bar is back; one ticked: the bar.
        tap(compose.onNode(clear)); settle(900)
        assertTrue(model.picked.isEmpty()); assertTrue(there(tab("Library"))); assertFalse(there(clear))
        shoot("none-light")
        change { model.pickAll(model.list!!) }; settle(900)
        assertTrue(there(clear))
        // Reading: nothing is queued from half a list.
        change { model.inspecting = true }; settle(200)
        assertTrue(shows("Reading the list")); queueButton().assertIsNotEnabled()
        change { model.inspecting = false }; settle(200)
        tap(queueButton()); settle(1_500)
        assertEquals(300, store.downloads.value.size)
        assertEquals("Video number 300, with a title long enough to need its second line", store.downloads.value.first().plan.title)
        assertTrue("what's queued isn't chosen any more: ${store.downloads.value.first().status}", model.picked.isEmpty())
        assertFalse("the tab bar is back", there(clear)); assertTrue(there(tab("Library")))
        shoot("queued-light")
    }

    @Test fun theBarStaysWhenThePageLeftBehindGoes() = app("jade") { _, model ->
        // Library has bars of its own while selecting; it's gone only after Download has come back.
        change { model.pickNone() }; settle(700)
        tap(compose.onNode(tab("Library"))); settle(1_200)
        change { model.pickAll(model.list!!) }; settle(300)
        assertFalse("another page's bar", there(clear))
        tap(compose.onNode(tab("Download"))); settle(2_500)
        assertTrue("the bar is there once Library is gone", there(clear)); assertTrue(shows("300 chosen"))
        shoot("bar-jade")
    }

    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun onASmallPhoneWithLargeTextTheWordsGiveWay() {
        page("light") {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                QueueBar(1200, false, listChoice(false, "mkv", 1080, "", DownloadScheduler.When.Night, 0, true), {}, {}, {})
            }
        }
        shoot("bar-small")
        val bar = compose.onNode(clear).fetchSemanticsNode().boundsInRoot
        val words = compose.onNode(hasText("1200 chosen") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        val queue = queueButton().fetchSemanticsNode().boundsInRoot
        assertTrue("$bar $words $queue", bar.right <= words.left && words.right <= queue.left)
        assertTrue("Queue is whole", queue.right <= (320 - 16) * 2f)
        assertTrue("the words take a tap", words.width >= 48 * 2f && words.height >= 48 * 2f)
    }

    // --- The next 300 -----------------------------------------------------------------------------------------------

    @Test fun aListThatGoesOnSaysSoAtItsEnd() {
        page("dark") { DownloadScreen(link, {}, Preferences(), {}, {}) }
        tap(compose.onNode(hasText("Playlist") and hasClickAction())); compose.mainClock.advanceTimeBy(600)
        val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
        fun to(item: Int) { compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(item) }; apply(); compose.mainClock.advanceTimeBy(600) }
        change { model.arrive(channel(300, 301)) }; compose.mainClock.advanceTimeBy(1_500)
        assertTrue(shows("first 300 items"))
        // Its title, the link, the head, 50 rows, Show more, the way on.
        to(3 + 51)
        assertTrue(shows("Show 50 more")); assertTrue(shows("Load the next 300"))
        shoot("next-1-offered")
        change { model.more = 350; model.before = 300; model.adding = true; model.inspecting = true }; compose.mainClock.advanceTimeBy(700)
        to(3 + 300)
        assertTrue(shows("Reading the next 300")); assertTrue(shows("Stop here")); assertFalse(shows("Load the next 300"))
        shoot("next-2-reading")
        change { model.arrive(channel(330)) }; compose.mainClock.advanceTimeBy(700)
        to(3 + 330)
        assertTrue(shows("30 more so far")); shoot("next-3-coming")
        change { model.arrive(channel(345, 346)); model.adding = false; model.inspecting = false; model.stuck = "The site stopped answering. Try again." }; compose.mainClock.advanceTimeBy(900)
        to(3 + 345)
        assertTrue(shows("Load the next 300")); assertTrue(shows("The site stopped answering")); shoot("next-4-stuck")
        change { model.arrive(channel(420)); model.stuck = "" }; compose.mainClock.advanceTimeBy(900)
        to(3 + 350)
        assertTrue(shows("Show 50 more")); assertFalse(shows("Load the next 300")); assertEquals(420, model.picked.size)
    }

    // --- Every folder in Custom path --------------------------------------------------------------------------------

    private fun phone(folders: Int): File {
        val app = compose.activity
        ShadowEnvironment.addExternalDir("phone")
        val phone = android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }.canonicalFile
        shadowOf(app.getSystemService(android.os.storage.StorageManager::class.java)).addStorageVolume(
            StorageVolumeBuilder("primary", phone, "Internal", android.os.Process.myUserHandle(), "mounted").setIsPrimary(true).build())
        shadowOf(app.getSystemService(android.app.AppOpsManager::class.java))
            .setMode("android:manage_external_storage", android.os.Process.myUid(), app.packageName, android.app.AppOpsManager.MODE_ALLOWED)
        repeat(folders) { File(phone, "Folder %03d".format(it)).mkdirs() }
        return phone
    }

    private fun until(text: String) {
        val end = System.currentTimeMillis() + 5_000
        while (!shows(text) && System.currentTimeMillis() < end) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeByFrame() }
        assertTrue(text, shows(text)); compose.mainClock.advanceTimeBy(1_200)
    }

    private fun openStorage() {
        page("dark") { DestinationDialog(Destination(), {}, {}) }
        compose.mainClock.advanceTimeBy(1_000)
        tap(compose.onNode(hasText("Custom path") and hasClickAction())); until("Phone storage")
        tap(compose.onNode(hasText("Phone storage") and hasClickAction())); until("Back to all storage")
    }

    @Test fun everyFolderIsThereAndOnlyTheOnesInViewAreMade() {
        phone(240)
        openStorage()
        fun rows() = compose.onAllNodes(hasText("Folder ", substring = true) and hasClickAction()).fetchSemanticsNodes().size
        assertTrue("${rows()} rows are made for 240", rows() in 5..24)
        shoot("folders-1")
        // The last one is the 241st item, after the way back up.
        compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(240) }; apply(); compose.mainClock.advanceTimeBy(600)
        assertTrue("the last folder", shows("Folder 239")); assertFalse(shows("Folder 000"))
        assertTrue("the field and the buttons stay", shows("Shared-storage folder") && shows("Use folder"))
        shoot("folders-2-end")
        // Into one and back up: the list is where it was.
        tap(compose.onNode(hasText("Folder 235") and hasClickAction())); until("No folders in here")
        shoot("folders-3-empty")
        tap(compose.onNode(hasText("Back to Phone storage") and hasClickAction())); until("Folder 235")
        assertFalse(shows("Folder 000"))
    }

    @Test @Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xxhdpi") fun theFoldersFitAPhoneOnItsSide() {
        phone(60)
        openStorage()
        shoot("folders-side-1")
        // The field goes with the list there, so the folders have all the room.
        compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(30) }; apply(); compose.mainClock.advanceTimeBy(600)
        shoot("folders-side-2")
        assertTrue(shows("Use folder")); assertFalse(shows("Shared-storage folder"))
        val rows = compose.onAllNodes(hasText("Folder ", substring = true) and hasClickAction()).fetchSemanticsNodes()
        assertTrue("${rows.size} rows show", rows.size >= 3)
    }
}
