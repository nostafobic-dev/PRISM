package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Parcel
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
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
import androidx.core.content.IntentCompat
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.UploadRetry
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 2.2.1: one look through the whole app for one kind of fault: a tap that works without a sign, a failure nobody is told
 * of, the same thing done differently in two places. Each test says what it was.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SmallFaults221Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity
    private val app get() = compose.activity.applicationContext
    private val channel = Channel()
    private val toast = ToastState()
    private val viewer = ImageViewerState()

    private fun fresh() {
        Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
        CloudAccounts.resetForTest(app)
        FakeMedia.rows.clear()
    }

    @Before fun start() { fresh(); Robolectric.buildContentProvider(FakeMedia::class.java).create("media") }
    @After fun done() { fresh(); PhoneFiles.accessCheck = { Environment.isExternalStorageManager() } }

    /** A Telegram channel in memory; [down]: nothing gets through, as without internet. */
    private class Channel : CloudBackend {
        @Volatile var down = false
        @Volatile var fetched = 0
        override val maxPart: Long = 1L shl 30
        private val ids = java.util.concurrent.atomic.AtomicLong(100)
        private val texts = sortedMapOf<Long, String>()
        private val documents = sortedMapOf<Long, ByteArray>()
        private fun online() { if (down) throw CloudTransferException("No connection.") }
        override suspend fun sendText(text: String): Long { online(); return ids.incrementAndGet().also { synchronized(this) { texts[it] = text } } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            online(); return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> texts[it] = c } } }
        }
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            online(); fetched++
            val bytes = synchronized(this) { documents[id] } ?: throw CloudTransferException("missing")
            return File.createTempFile("qefto-dl", ".bin").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { online(); synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { texts.filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private val photo = ByteArrayOutputStream().also { Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

    /** A cloud with [names] in it and a folder Trips. */
    private fun cloud(vararg names: String): Pair<Cloud, CloudEngine> {
        val cloud = Cloud.of(app, CloudAccounts.FIRST)
        cloud.secrets.putPlain(Cloud.CONNECTED, "1")
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), retry = UploadRetry(attempts = 1, firstDelayMs = 1))
        cloud.openForTest(engine, null, null)
        runBlocking {
            engine.makeFolder(CloudIndex.ROOT, "Trips")
            names.forEach { n -> val bytes = if (n.endsWith(".jpg")) photo else ByteArray(900) { 5 }
                engine.upload(CloudSource(n, bytes.size.toLong(), GrabFiles.mimeType(n), 1_700_000_000_000, { ByteArrayInputStream(bytes) }), CloudIndex.ROOT) }
        }
        return cloud to engine
    }

    /** [page] with the shell's bars, a notice and the photo viewer over it. */
    private fun show(page: @Composable () -> Unit) = compose.setContent {
        val bars = remember { ShellBars() }
        QeftoTheme(dark = false) {
            CompositionLocalProvider(LocalToast provides toast, LocalShellBars provides bars, LocalImageViewer provides viewer) {
                Box {
                    Column(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        Box(Modifier.fillMaxWidth()) { bars.top?.invoke() }
                        Box(Modifier.weight(1f)) { page() }
                        Box(Modifier.fillMaxWidth()) { bars.bottom?.invoke() }
                    }
                    ImageViewer(viewer)
                }
            }
        }
    }

    private fun seen(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    /** Waits for [check], letting the main thread run, where the cloud's answers come. */
    private fun soon(check: () -> Boolean) = compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); check() }
    private fun waitFor(text: String) = compose.waitUntil(10_000) { seen(text) }
    private fun search(cloud: Cloud, text: String, found: String) {
        show { CloudSearchPage(cloud, Preferences(), openFolder = { _, _ -> }, moveToSafe = { _, _ -> }) }
        compose.onNode(hasSetTextAction()).performTextInput(text)
        waitFor(found)
    }
    private fun uris(intent: android.content.Intent) = IntentCompat.getParcelableArrayListExtra(intent, "uris", Uri::class.java).orEmpty()

    // --- Cloud › Search, as the explorer ---------------------------------------------------------------------------------

    /** It was downloaded at once, without a word, then opened somewhere. */
    @Test fun aDocumentFromTheCloudsSearchAsksFirst() {
        val (cloud, _) = cloud("Harbour notes.pdf")
        search(cloud, "harbour", "1 match")
        compose.onNodeWithText("Harbour notes.pdf").performClick()
        compose.waitUntil(10_000) { seen("Download this file?") || channel.fetched > 0 }
        assertTrue("asked", seen("Download this file?"))
        assertEquals("nothing fetched yet", 0, channel.fetched)
        assertNull(shadowOf(context).nextStartedActivity)
    }

    /** A song found by a search played alone, so Next did nothing; in a folder the others follow. */
    @Test fun aSongFromTheCloudsSearchHasTheOthersAfterIt() {
        val (cloud, _) = cloud("Harbour one.mp3", "Harbour two.mp3", "Harbour.mp4", "Market.mp3")
        search(cloud, "harbour", "3 matches")
        compose.onNodeWithText("Harbour two.mp3").performClick()
        compose.waitForIdle()
        val intent = shadowOf(context).nextStartedActivity
        assertEquals("the songs it found", setOf("Harbour one.mp3", "Harbour two.mp3"), intent.getStringArrayListExtra("names")!!.toSet())
        assertEquals("Harbour two.mp3", intent.getStringArrayListExtra("names")!![intent.getIntExtra("start", -1)])
    }

    // --- What the cloud couldn't do --------------------------------------------------------------------------------------

    /** "Moved to Trips" stood there whether or not it had moved. */
    @Test fun aMoveThatFailedIsntCalledMoved() {
        val (cloud, engine) = cloud("Harbour notes.pdf")
        search(cloud, "harbour", "1 match")
        compose.onNodeWithText("Harbour notes.pdf").performTouchInput { longClick() }
        waitFor("1 selected")
        channel.down = true
        compose.onNodeWithText("Move").performClick()
        waitFor("Move here")
        compose.onNodeWithText("Trips").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Move here").performClick()
        soon { toast.current != null }
        assertNotEquals("Moved to Trips", toast.current!!.text)
        assertTrue("as a fault", toast.current!!.error)
        assertEquals(CloudIndex.ROOT, engine.index.all().first { it.name == "Harbour notes.pdf" }.parent)
    }

    /** The photo left the viewer as if it had been deleted, and was back in the grid. */
    @Test fun aPhotoThatCouldntBeDeletedIsntCalledDeleted() {
        val (cloud, engine) = cloud("Harbour.jpg")
        search(cloud, "harbour", "1 match")
        compose.onNodeWithText("Harbour.jpg").performClick()
        compose.waitUntil(10_000) { viewer.open }
        channel.down = true
        var gone: Boolean? = null
        kotlinx.coroutines.MainScope().let { scope -> scope.launchDelete { gone = viewer.items.single().delete!!.invoke() == true } }
        soon { gone != null }
        assertEquals(false, gone)
        assertTrue(engine.index.all().any { it.name == "Harbour.jpg" })
    }
    private fun kotlinx.coroutines.CoroutineScope.launchDelete(block: suspend () -> Unit) { this.launch { block() } }

    /** "Uploading report.txt", and then nothing: its folder in the cloud couldn't be made. */
    @Test fun anUploadThatCantStartSaysSo() {
        PhoneFiles.accessCheck = { true }
        cloud().first.phaseState.value = CloudPhase.Ready("Ada")
        channel.down = true
        phone("report.txt", "text/plain")
        show { FilesScreen(GrabStore.get(context), Preferences(), Destination.FilesSearch) {} }
        compose.onNode(hasSetTextAction()).performTextInput("report")
        waitFor("1 match")
        compose.onNodeWithText("report.txt").performTouchInput { longClick() }
        waitFor("1 selected")
        compose.onNodeWithText("To cloud").performClick()
        soon { toast.current?.error == true }
    }

    // --- Files › Search --------------------------------------------------------------------------------------------------

    private fun phone(name: String, mime: String, bytes: ByteArray = "QEFTO $name".toByteArray(), at: Long = System.currentTimeMillis()): File {
        val file = File(File(Environment.getExternalStorageDirectory(), "Download").apply { mkdirs() }, name).apply { writeBytes(bytes) }
        FakeMedia.rows += FakeMedia.Row(file, mime, at)
        return file
    }

    /** Deleted in the viewer, it still stood in the results. */
    @Test fun aPhotoDeletedInTheViewerLeavesTheSearch() {
        PhoneFiles.accessCheck = { true }
        val file = phone("harbour.jpg", "image/jpeg", photo)
        show { FilesScreen(GrabStore.get(context), Preferences(), Destination.FilesSearch) {} }
        compose.onNode(hasSetTextAction()).performTextInput("harbour")
        waitFor("1 match")
        compose.onNodeWithText("harbour.jpg").performClick()
        compose.waitUntil(10_000) { viewer.open }
        val item = viewer.items.single()
        assertEquals(true, runBlocking { item.delete!!.invoke() })
        FakeMedia.rows.clear()
        compose.runOnIdle { viewer.drop(item.key) }
        compose.waitUntil(10_000) { seen("No matches") }
        assertTrue(!file.exists())
    }

    // --- The player ------------------------------------------------------------------------------------------------------

    /** Android passes a screen about 1 MB at most: a tap on one of thousands of songs could close the app. */
    @Test fun aListOfThousandsReachesThePlayer() {
        val names = List(4_000) { "আমার প্রিয় গান $it - a song with a longer name.mp3" }
        val list = names.map { Uri.Builder().scheme("content").authority("${context.packageName}.files").appendPath("phone").appendPath("Music").appendPath(it).build() }
        PlayerActivity.open(context, list, names, start = 2_500)
        val intent = shadowOf(context).nextStartedActivity
        val parcel = Parcel.obtain()
        intent.writeToParcel(parcel, 0)
        println("a list of 4000 songs: ${parcel.dataSize() / 1024} KB")
        assertTrue("${parcel.dataSize() / 1024} KB", parcel.dataSize() < 700 * 1024)
        parcel.recycle()
        assertEquals("the one tapped", list[2_500], uris(intent)[intent.getIntExtra("start", -1)])
        val whole = PlayerActivity.handed!!
        assertEquals("and all the others", list, whole.uris); assertEquals(names, whole.names); assertEquals(2_500, whole.start)
        PlayerActivity.open(context, list.take(3), names.take(3), start = 1)
        assertNull("a short one needs no more than its intent", PlayerActivity.handed)
    }

    // --- The rest --------------------------------------------------------------------------------------------------------

    /** "Couldn't create that folder." didn't say why, and "photo" couldn't become "Photo". */
    @Test fun aNameAlreadyThereIsNamed() {
        val folder = temp.newFolder("Download")
        File(folder, "Trips").mkdirs()
        val note = File(folder, "note.txt").apply { writeText("a") }
        File(folder, "Other.txt").writeText("b")
        assertEquals("Trips", PhoneFiles.taken(folder, " Trips ")?.name)
        assertNull(PhoneFiles.taken(folder, "Trips 2")); assertNull(PhoneFiles.taken(folder, ""))
        assertNull("itself", PhoneFiles.taken(folder, "note.txt", except = note))
        assertNull("never over another file", PhoneFiles.rename(app, note, "Other.txt"))
        assertEquals("b", File(folder, "Other.txt").readText())
        assertEquals("Note.txt", PhoneFiles.rename(app, note, "Note.txt")?.name)
    }

    @Test fun aLinkNothingOpensSaysSo() {
        shadowOf(context.application).checkActivities(true)
        About.openOrSay(context, toast, "https://example.com")
        shadowOf(context.application).checkActivities(false)
        assertEquals("No app on this phone can open this link", toast.current!!.text); assertTrue(toast.current!!.error)
    }

    /** What the viewer did was said behind it: "Saved", or that it couldn't be deleted. In the app itself, for the order of its layers. */
    @Test fun aMessageStandsOverThePhotoViewer() {
        PhoneFiles.accessCheck = { true }
        val file = phone("harbour.jpg", "image/jpeg", photo)
        compose.setContent { QeftoApp(GrabStore.get(context), Incoming(), {}, Destination.FilesSearch) }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("harbour")
        waitFor("1 match")
        compose.onNodeWithText("harbour.jpg").performClick()
        waitFor("Open in…")
        compose.mainClock.advanceTimeBy(1_500)
        val black = shown(); save(black, "before")
        file.delete()
        compose.onNodeWithText("Delete").performClick()
        waitFor("Delete this picture?")
        compose.onAllNodesWithText("Delete")[compose.onAllNodesWithText("Delete").fetchSemanticsNodes().size - 1].performClick()
        waitFor("Couldn't delete harbour.jpg.")
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(900)
        val now = shown(); save(now, "message")
        val card = compose.onAllNodesWithText("Couldn't delete harbour.jpg.", substring = true).fetchSemanticsNodes().also { assertEquals("once", 1, it.size) }.single().boundsInRoot
        var changed = 0
        for (x in card.left.toInt() until card.right.toInt() step 3) for (y in card.top.toInt() until card.bottom.toInt() step 3) if (black.getPixel(x, y) != now.getPixel(x, y)) changed++
        val all = (card.width / 3 * card.height / 3).toInt()
        assertTrue("$changed of $all points", changed > all * 0.8)
    }
    private fun shown(): Bitmap {
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(android.graphics.Canvas(bitmap)) }
        return bitmap
    }
    private fun save(bitmap: Bitmap, name: String) = File("build/screenshots").apply { mkdirs() }.resolve("small221-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
