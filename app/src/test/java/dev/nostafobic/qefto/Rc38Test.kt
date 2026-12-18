package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.res.ResourcesCompat
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LocalShellBars
import dev.nostafobic.qefto.ui.shell.ShellBars
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * rc38 (owner, 2026-12-15, with a recording and a screenshot, before stable): hold to select in Search (Cloud and
 * Files): a held result is picked, not opened in its folder, and the bars are the explorer's (Save/To cloud, Move,
 * Share/Copy, Delete, More); the lock screen's logo is the icon of the theme on screen. Pictures: rc38-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc38Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity.applicationContext

    private fun fresh() {
        Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
        CloudAccounts.resetForTest(context)
    }

    @Before fun start() {
        fresh()
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
    }

    @After fun done() {
        fresh()
        FakeMedia.rows.clear()
        PhoneFiles.accessCheck = { Environment.isExternalStorageManager() }
        AppLock.set(context, false)
        GrabStore.get(context).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
    }

    /** A Telegram channel in memory: texts and files. */
    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        private val ids = java.util.concurrent.atomic.AtomicLong(100)
        private val texts = sortedMapOf<Long, String>()
        private val documents = sortedMapOf<Long, ByteArray>()
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            progress(file.length())
            return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> texts[it] = c } } }
        }
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            val bytes = synchronized(this) { documents[id] } ?: throw CloudTransferException("missing")
            return File.createTempFile("qefto-dl", ".bin").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { texts.filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** [page] with the shell's top bar (where a selection's count shows) and tab bar (its actions) under it. */
    private fun withBars(page: @androidx.compose.runtime.Composable () -> Unit) = compose.setContent {
        val bars = remember { ShellBars() }
        QeftoTheme(dark = false) {
            CompositionLocalProvider(LocalToast provides remember { ToastState() }, LocalShellBars provides bars) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    Box(Modifier.fillMaxWidth()) { bars.top?.invoke() }
                    Box(Modifier.weight(1f)) { page() }
                    Box(Modifier.fillMaxWidth()) { bars.bottom?.invoke() }
                }
            }
        }
    }

    @Test fun holdingACloudSearchResultPicksItInsteadOfOpeningItsFolder() = runBlocking {
        val cloud = Cloud.of(context, CloudAccounts.FIRST)
        cloud.secrets.putPlain(Cloud.CONNECTED, "1")
        cloud.profileState.value = CloudProfile("Ada Lovelace", "ada")
        val engine = CloudEngine(Channel(), CloudCrypto.randomKey(), temp.newFolder())
        cloud.openForTest(engine, null, null)
        engine.makeFolder(CloudIndex.ROOT, "Receipts 2024")
        engine.makeFolder(CloudIndex.ROOT, "Receipts 2025")
        engine.makeFolder(CloudIndex.ROOT, "Holiday")
        var opened: String? = null
        withBars { CloudSearchPage(cloud, Preferences(), openFolder = { _, folder -> opened = folder }, moveToSafe = { _, _ -> }) }
        compose.onNode(hasSetTextAction()).performTextInput("receipts")
        waitFor("2 matches")
        // Hold: picked, the explorer's bars, and no folder opened (a hold used to open the folder it's in).
        compose.onNodeWithText("Receipts 2024").performTouchInput { longClick() }
        waitFor("1 selected")
        assertNull("a hold no longer opens the result's folder", opened)
        listOf("Save", "Move", "Share", "Delete", "More").forEach { compose.onNodeWithText(it).assertExists() }
        // A tap picks more while selecting (it no longer opens the folder either).
        compose.onNodeWithText("Receipts 2025").performClick()
        waitFor("2 selected")
        assertNull(opened)
        save(frame(), "rc38-cloud-search-selected")
        // Select none, then one: More has Show in folder (what a hold did before), which ends the selection.
        compose.onNodeWithText("Select none").performClick()
        compose.onNodeWithText("Receipts 2025").performClick()
        waitFor("1 selected")
        compose.onNodeWithText("More").performClick()
        waitFor("Show in folder")
        listOf("Rename", "Move to the Safe", "Star", "Details", "Invert selection").forEach { compose.onNodeWithText(it).assertExists() }
        save(frame(), "rc38-cloud-search-more")
        compose.onNodeWithText("Show in folder").performClick()
        compose.waitForIdle()
        assertEquals(CloudIndex.ROOT, opened)
        assertEquals(0, compose.onAllNodesWithText("1 selected").fetchSemanticsNodes().size)
        // Delete from Search: the picks leave the cloud and the results.
        opened = null
        compose.onNodeWithText("Receipts 2024").performTouchInput { longClick() }
        waitFor("1 selected")
        compose.onNodeWithText("Delete").performClick()
        waitFor("Cancel")
        compose.onAllNodesWithText("Delete")[compose.onAllNodesWithText("Delete").fetchSemanticsNodes().size - 1].performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Receipts 2024").fetchSemanticsNodes().isEmpty() }
        assertFalse(engine.index.all().any { it.name == "Receipts 2024" })
        assertTrue(engine.index.all().any { it.name == "Receipts 2025" })
        Unit
    }

    @Test fun holdingAFilesSearchResultPicksItWithBrowsesActions() {
        PhoneFiles.accessCheck = { true }
        val root = Environment.getExternalStorageDirectory()
        val folder = File(root, "Download").apply { mkdirs() }
        val now = System.currentTimeMillis()
        listOf("report-one.txt", "report-two.txt", "holiday.txt").forEachIndexed { i, name ->
            val file = File(folder, name).apply { writeText("QEFTO $name") }
            FakeMedia.rows += FakeMedia.Row(file, "text/plain", now - i * 1000L)
        }
        withBars { FilesScreen(GrabStore.get(compose.activity), Preferences(), Destination.FilesSearch) {} }
        compose.onNode(hasSetTextAction()).performTextInput("report")
        waitFor("2 matches")
        compose.onNodeWithText("report-one.txt").performTouchInput { longClick() }
        waitFor("1 selected")
        listOf("To cloud", "Move", "Copy", "Delete", "More").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("report-two.txt").performClick()
        waitFor("2 selected")
        save(frame(), "rc38-files-search-selected")
        compose.onNodeWithText("More").performClick()
        waitFor("Compress to ZIP")
        listOf("Share", "Star", "Details", "Move to the Safe", "Invert selection").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Invert selection").performClick()
        waitFor("Select files")
        // Delete: the files leave the phone and the results.
        compose.onNodeWithText("report-two.txt").performClick()
        waitFor("1 selected")
        compose.onNodeWithText("Delete").performClick()
        waitFor("Cancel")
        compose.onAllNodesWithText("Delete")[compose.onAllNodesWithText("Delete").fetchSemanticsNodes().size - 1].performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("report-two.txt").fetchSemanticsNodes().isEmpty() }
        assertFalse(File(folder, "report-two.txt").exists())
        assertTrue(File(folder, "report-one.txt").exists())
    }

    @Test fun theLockScreenShowsTheIconOfTheThemeOnScreen() {
        GrabStore.get(context).setPreferences { it.copy(theme = "dark", dayLook = "light", nightLook = "velvet") }
        // A phone with a screen lock (without one the cover's check passes at once and the cover goes).
        org.robolectric.Shadows.shadowOf(context.getSystemService(android.app.KeyguardManager::class.java)).setIsDeviceSecure(true)
        AppLock.set(context, true)
        AppLock.processStarted(context, closedFromRecents = false)
        assertTrue(AppLock.locked.value)
        compose.setContent { AppLockGate { } }
        waitFor("QEFTO is locked")
        val shot = frame()
        save(shot, "rc38-lock-velvet")
        // The 72 dp icon sits above the title: its tile is Velvet's (the plain mark's was the page's ink, a light tile).
        val tile = ResourcesCompat.getColor(context.resources, AppIcons.tiles.getValue("velvet"), null)
        val dp = context.resources.displayMetrics.density
        val x = shot.width / 2 + (24 * dp).toInt()
        fun near(a: Int, b: Int) = kotlin.math.abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) < 6 &&
            kotlin.math.abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) < 6 &&
            kotlin.math.abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)) < 6
        // Down the screen 24 dp right of the middle (beside the mark, inside the tile's corner); the cover is centred.
        val column = (0 until shot.height).map { shot.getPixel(x, it) }
        val hits = column.count { near(it, tile) }
        assertTrue("the lock screen's icon tile is Velvet's (${Integer.toHexString(tile)}): $hits pixels of it", hits > (40 * dp).toInt())
    }
}
