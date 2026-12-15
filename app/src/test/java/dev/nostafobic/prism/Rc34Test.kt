package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.work.Configuration
import androidx.work.WorkManager
import dev.nostafobic.prism.cloud.AccountPlace
import dev.nostafobic.prism.cloud.CameraBackup
import dev.nostafobic.prism.cloud.ChannelMessage
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudAccounts
import dev.nostafobic.prism.cloud.CloudBackend
import dev.nostafobic.prism.cloud.CloudCrypto
import dev.nostafobic.prism.cloud.CloudEngine
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudPhase
import dev.nostafobic.prism.cloud.CloudProfile
import dev.nostafobic.prism.cloud.CloudSource
import dev.nostafobic.prism.cloud.CloudTransfer
import dev.nostafobic.prism.cloud.CloudTransferException
import dev.nostafobic.prism.cloud.PhoneSpace
import dev.nostafobic.prism.cloud.TELEGRAM_CACHE_KEEP
import dev.nostafobic.prism.cloud.close
import dev.nostafobic.prism.cloud.knownSameContent
import dev.nostafobic.prism.cloud.openForTest
import dev.nostafobic.prism.cloud.sendToAccount
import dev.nostafobic.prism.cloud.telegramCacheShare
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.files.PhoneFile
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random

/**
 * rc34 (owner, 2026-12-15: "Now part C"): multi-account Part C (N-305, N-308): each backed-up folder goes to its own
 * account and every account is treated as one (a file any account has isn't sent again), Backup lists every account's
 * transfers with their photos, the share sheet's account chip, Telegram's cache shared, Free up space and Bring back
 * in every account, and Move or Copy to another account (suggestion 2). Pictures: rc34-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc34Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity.applicationContext

    private fun fresh() {
        Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
        CloudAccounts.resetForTest(context)
    }

    @Before fun oneAccount() {
        runCatching { WorkManager.getInstance(context) }.onFailure { WorkManager.initialize(context, Configuration.Builder().build()) }
        fresh()
    }

    @After fun dropAccounts() {
        CameraBackup.save(context, CameraBackup.Settings())
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
        fresh()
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
            return File.createTempFile("prism-dl", ".bin").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { texts.filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun engine() = CloudEngine(Channel(), CloudCrypto.randomKey(), temp.newFolder())

    /**
     * Account [id] as [name] (@[user]) with its cloud open in memory. Not marked as signed in, so nothing starts
     * Telegram (it can't load in a JVM test).
     */
    private fun open(id: String, name: String, user: String): Pair<Cloud, CloudEngine> {
        val cloud = Cloud.of(context, id)
        cloud.profileState.value = CloudProfile(name, user)
        val engine = engine()
        cloud.openForTest(engine, null, null)
        cloud.phaseState.value = CloudPhase.Ready(name)
        return cloud to engine
    }

    /** Ada (first, on screen) and Bea, both open. */
    private fun two(): List<Pair<Cloud, CloudEngine>> {
        val second = CloudAccounts.add(context)!!
        return listOf(open(CloudAccounts.FIRST, "Ada Lovelace", "ada"), open(second, "Bea Ross", "bea"))
    }

    private fun source(name: String, bytes: ByteArray, key: String? = null) =
        CloudSource(name, bytes.size.toLong(), "application/octet-stream", 1_700_000_000_000, { ByteArrayInputStream(bytes) }, source = key)

    private fun bytes(engine: CloudEngine, id: String): ByteArray =
        ByteArrayOutputStream().also { out -> runBlocking { engine.download(engine.index.get(id)!!, out) } }.toByteArray()

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(what: String, check: () -> Boolean) {
        val until = System.currentTimeMillis() + 40_000
        while (!check()) {
            assertTrue("timed out: $what", System.currentTimeMillis() < until)
            ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun page(dark: Boolean = true, content: @androidx.compose.runtime.Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
            PrismTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background).padding(16.dp)) { content() }
            }
        }
    }

    @Test fun eachFolderGoesToItsAccountAndAFileAnyAccountHasGoesUpOnce() {
        val (ada, bea) = two()
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { true }
        val phone = temp.newFolder("phone")
        val notes = File(phone, "Notes").apply { mkdirs() }
        val photos = File(phone, "Photos").apply { mkdirs() }
        File(notes, "a.txt").writeBytes(Random(1).nextBytes(3_000))
        File(photos, "b.jpg").writeBytes(Random(2).nextBytes(4_000))
        // Already in Ada's cloud: the same content under another name, and a file Ada's backup already sent.
        val same = Random(3).nextBytes(5_000)
        File(photos, "same.jpg").writeBytes(same)
        runBlocking { ada.second.upload(source("holiday.jpg", same), CloudIndex.ROOT) }
        val known = File(photos, "known.jpg").apply { writeBytes(Random(4).nextBytes(2_000)) }
        runBlocking { ada.second.upload(source("known.jpg", known.readBytes(), CameraBackup.folderKey(photos, known)), CloudIndex.ROOT) }
        // Notes goes to Ada (turned on before rc34: no account of its own), Photos to Bea.
        CameraBackup.save(context, CameraBackup.Settings(folders = listOf(notes.path), accounts = emptyMap()).withFolder(photos.path, bea.first.accountId))
        val settings = CameraBackup.settings(context)
        assertEquals(CloudAccounts.FIRST, settings.accountOf(notes.path, CloudAccounts.all(context)))
        assertEquals(bea.first.accountId, settings.accountOf(photos.path, CloudAccounts.all(context)))

        runBlocking { CameraBackup.run(context, { false }) }
        fun names(engine: CloudEngine) = engine.index.all().filter { !it.folder }.map { it.name }.toSet()
        assertEquals(setOf("holiday.jpg", "known.jpg", "a.txt"), names(ada.second))
        assertEquals("Bea gets only what no account had", setOf("b.jpg"), names(bea.second))
        assertTrue("the twin is remembered, so it isn't checked again",
            bea.first.knownSameContent().contains(CameraBackup.folderKey(photos, File(photos, "same.jpg"))))
        assertTrue(bea.first.transfers.value.any { it.error.startsWith("Same file already in @ada's cloud") })
        // A second pass finds nothing new in either account.
        val before = ada.second.index.all().size + bea.second.index.all().size
        assertEquals(0, runBlocking { CameraBackup.run(context, { false }) })
        assertEquals(before, ada.second.index.all().size + bea.second.index.all().size)
    }

    @Test fun aSignedOutAccountsFoldersStopInsteadOfGoingElsewhere() {
        val (_, bea) = two()
        val ids = CloudAccounts.all(context)
        CameraBackup.save(context, CameraBackup.Settings().withFolder("/storage/emulated/0/Notes", CloudAccounts.FIRST).withFolder("/storage/emulated/0/Photos", bea.first.accountId))
        runBlocking { CloudAccounts.remove(context, bea.first.accountId) }
        val now = CameraBackup.settings(context)
        assertEquals(listOf("/storage/emulated/0/Notes"), now.folders)
        // An account that isn't on the phone sends nothing anywhere.
        assertNull(CameraBackup.Settings(folders = listOf("/x"), accounts = mapOf("/x" to "9")).accountOf("/x", ids))
    }

    @Test fun theFolderListSaysWhichAccountEachFolderGoesToAndItsChipChangesIt() {
        val (_, bea) = two()
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { true }
        val folder = temp.newFolder("Scans").path
        CameraBackup.save(context, CameraBackup.Settings().withFolder(folder, bea.first.accountId))
        var dark by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
                PrismTheme(dark = dark) {
                    Box(Modifier.fillMaxSize().background(PrismColors.Background).verticalScroll(rememberScrollState()).padding(16.dp)) {
                        FolderBackupPanel(addFolder = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        assertTrue("turned on in Bea, it says so in Ada", shows("Backed up to @bea"))
        save(frame(), "rc34-folder-backup-dark")
        dark = false
        save(frame(), "rc34-folder-backup-light")
        compose.onNodeWithContentDescription("Scans goes to @bea. Choose the account", substring = true).performClick()
        compose.waitForIdle()
        assertTrue(shows("Back up Scans to"))
        compose.onNodeWithText("Ada Lovelace").performClick()
        compose.waitForIdle()
        assertEquals(CloudAccounts.FIRST, CameraBackup.settings(context).accountOf(folder, CloudAccounts.all(context)))
        assertFalse(shows("Backed up to @bea"))
    }

    @Test fun backupListsEveryAccountsTransfersAndStopsEachInItsOwnAccount() {
        val (ada, bea) = two()
        ada.first.transferState.value = listOf(CloudTransfer("a1", "ada-file.mp4", upload = true, total = 9_000_000, done = 3_000_000, state = CloudTransfer.State.Running))
        bea.first.transferState.value = listOf(
            CloudTransfer("b1", "bea-file.pdf", upload = true, total = 2_000_000),
            CloudTransfer("b2", "trip.jpg", upload = true, total = 4_000_000, moveTo = "@ada", toAccount = CloudAccounts.FIRST),
        )
        page { BackupPage(ada.first) }
        compose.waitForIdle()
        assertTrue(shows("ada-file.mp4")); assertTrue(shows("bea-file.pdf")); assertTrue(shows("trip.jpg"))
        // Each row says whose it is; a move between accounts names both.
        compose.onNodeWithContentDescription("@bea to @ada").assertExists()
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("@bea")).fetchSemanticsNodes().isNotEmpty())
        assertTrue(shows("1 of 3 done") || shows("0 of 3 done"))
        save(frame(), "rc34-backup-every-account")
        compose.onNodeWithContentDescription("Stop bea-file.pdf").performClick()
        compose.waitForIdle()
        assertTrue(bea.first.transfers.value.none { it.id == "b1" })
        assertEquals("Ada's goes on", 1, ada.first.transfers.value.size)
    }

    @Test fun theShareSheetUploadsToTheAccountOnScreenAndItsChipPicksAnother() {
        val (_, bea) = two()
        var picked by mutableStateOf(CloudAccounts.FIRST)
        page { ShareAccount(picked) { picked = it } }
        compose.waitForIdle()
        assertTrue(shows("Uploads to @ada's cloud"))
        compose.onNodeWithContentDescription("Uploading to @ada. Choose the account", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Bea Ross").performClick()
        compose.waitForIdle()
        assertEquals(bea.first.accountId, picked)
        assertTrue(shows("Uploads to @bea's cloud"))
        // The last folder used is kept per account.
        assertEquals("folder", AccountPlace(CloudAccounts.FIRST).name("folder"))
        assertEquals("folder-${bea.first.accountId}", AccountPlace(bea.first.accountId).name("folder"))
    }

    @Test fun telegramsCacheIsSharedByEveryAccount() {
        assertEquals(TELEGRAM_CACHE_KEEP, telegramCacheShare(1))
        assertEquals(TELEGRAM_CACHE_KEEP / 2, telegramCacheShare(2))
        assertEquals(TELEGRAM_CACHE_KEEP / 5, telegramCacheShare(5))
        assertEquals(TELEGRAM_CACHE_KEEP, telegramCacheShare(0))
    }

    @Test fun freeUpSpaceFindsCopiesInEveryAccountAndRemembersWhose() {
        val (ada, bea) = two()
        val photo = Random(5).nextBytes(20_000)
        val notes = Random(6).nextBytes(3_000)
        runBlocking { ada.second.upload(source("beach.jpg", photo), CloudIndex.ROOT); bea.second.upload(source("notes.txt", notes), CloudIndex.ROOT) }
        val phone = temp.newFolder("phone")
        File(phone, "DCIM").apply { mkdirs() }.resolve("IMG_1.jpg").writeBytes(photo)
        File(phone, "Documents").apply { mkdirs() }.resolve("notes copy.txt").writeBytes(notes)
        File(phone, "Documents").resolve("mine.txt").writeBytes(Random(7).nextBytes(3_000))
        val found = runBlocking { PhoneSpace.copiesIn(listOf(ada.first.accountId to ada.second.index, bea.first.accountId to bea.second.index), phone) }
        assertEquals(mapOf("IMG_1.jpg" to ada.first.accountId, "notes copy.txt" to bea.first.accountId), found.associate { it.second.file.name to it.first })
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { true }
        found.groupBy({ it.first }, { it.second }).forEach { (id, copies) -> PhoneSpace.free(context, AccountPlace(id), copies) }
        // Bring back downloads each from the account whose cloud has it.
        assertEquals(listOf("IMG_1.jpg"), PhoneSpace.freed(context, ada.first.place).map { File(it.path).name })
        assertEquals(listOf("notes copy.txt"), PhoneSpace.freed(context, bea.first.place).map { File(it.path).name })
    }

    @Test fun theCloudMarksOnPhoneFilesCountEveryAccount() {
        val (_, bea) = two()
        runBlocking { bea.second.upload(source("report.pdf", Random(8).nextBytes(1_234)), CloudIndex.ROOT) }
        var marked: Boolean? = null
        page { BackupMarks { marked = LocalBackedUp.current(PhoneFile("/x/report.pdf", "report.pdf", 1_234, 0, false)) } }
        compose.waitForIdle()
        assertEquals("a file only Bea has is marked while Ada is on screen", true, marked)
    }

    @Test fun moveToAnotherAccountTakesFilesAndFoldersAcrossAndCopyLeavesThem() {
        val (ada, bea) = two()
        val photo = Random(9).nextBytes(30_000)
        val text = Random(10).nextBytes(2_000)
        val (trips, file) = runBlocking {
            val trips = ada.second.makeFolder(CloudIndex.ROOT, "Trips")
            ada.second.upload(source("rome.jpg", photo), trips.id)
            trips to ada.second.upload(source("list.txt", text), CloudIndex.ROOT)
        }
        // Copy first: Ada keeps hers.
        var result: Pair<Int, Int>? = null
        ada.first.sendToAccount(listOf(file.id), bea.first, CloudIndex.ROOT, copy = true) { s, f -> result = s to f }
        waitFor("the copy") { result != null }
        assertEquals(1 to 0, result)
        val copied = bea.second.index.all().single { it.name == "list.txt" }
        assertTrue(text.contentEquals(bytes(bea.second, copied.id)))
        assertTrue("a copy stays here", ada.second.index.get(file.id) != null)
        val row = ada.first.transfers.value.single { it.name == "list.txt" }
        assertEquals(bea.first.accountId, row.toAccount); assertEquals("@bea", row.moveTo)
        // Move: the folder and what's in it go across, then leave Ada.
        result = null
        ada.first.sendToAccount(listOf(trips.id), bea.first, CloudIndex.ROOT, copy = false) { s, f -> result = s to f }
        waitFor("the move") { result != null }
        assertEquals(1 to 0, result)
        val moved = bea.second.index.all().single { it.name == "rome.jpg" }
        assertEquals("Trips", bea.second.index.get(moved.parent)?.name)
        assertTrue(photo.contentEquals(bytes(bea.second, moved.id)))
        assertTrue("gone from Ada", ada.second.index.all().none { it.name == "rome.jpg" || it.name == "Trips" })
        assertTrue("encrypted with Bea's key", moved.encrypted)
    }

    @Test fun moveToAnotherAccountFromTheSelectionAsksTheFolderThenGoes() {
        val (ada, bea) = two()
        val text = Random(11).nextBytes(2_500)
        val file = runBlocking { ada.second.upload(source("plan.txt", text), CloudIndex.ROOT) }
        runBlocking { bea.second.makeFolder(CloudIndex.ROOT, "Inbox") }
        var open by mutableStateOf(true)
        page { if (open) SendToAccount(ada.first, SendRequest(listOf(file.id), copy = false), close = { open = false }) }
        compose.waitForIdle()
        // Two accounts: the other one is the target, and its folders are offered.
        assertTrue(shows("Move to @bea"))
        compose.onNodeWithText("Inbox").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Here").performClick()
        compose.waitForIdle()
        assertTrue(shows("Move plan.txt to @bea?"))
        save(frame(), "rc34-move-to-account")
        compose.onNodeWithText("Move").performClick()
        compose.waitForIdle()
        waitFor("the file in Bea's Inbox") { bea.second.index.all().any { it.name == "plan.txt" } && ada.second.index.get(file.id) == null }
        val there = bea.second.index.all().single { it.name == "plan.txt" }
        assertEquals("Inbox", bea.second.index.get(there.parent)?.name)
    }
}
