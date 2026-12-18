package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.PhoneSpace
import dev.nostafobic.qefto.cloud.TelegramLimits
import dev.nostafobic.qefto.cloud.deletePhoneBackups
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * beta96 (the owner's list, batch 3: cloud transfers): Free up space finds exact copies only and remembers them for
 * Bring back; this phone's backups leave the cloud (a folder of only them as one); the transfers list in groups.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta96Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity
    private val first = dev.nostafobic.qefto.cloud.AccountPlace(dev.nostafobic.qefto.cloud.CloudAccounts.FIRST)

    @After fun reset() { Cloud.get(context).openForTest(null, null, null) }

    private class Memory : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, ByteArray>()
        val captioned = sortedMapOf<Long, String>()
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long =
            ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> captioned[it] = c } } }
        override suspend fun captionLimit() = 1024
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it] ?: captioned[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File =
            File.createTempFile("qefto-dl", ".part").apply { writeBytes(documents[id] ?: throw CloudTransferException("missing")); deleteOnExit() }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it); captioned.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun source(name: String, bytes: ByteArray, key: String? = null) =
        CloudSource(name, bytes.size.toLong(), "application/octet-stream", 1_700_000_000_000, { ByteArrayInputStream(bytes) }, source = key)

    private fun until(seconds: Int = 20, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!check()) { shadowOf(Looper.getMainLooper()).idle(); if (System.currentTimeMillis() > end) fail("timed out"); Thread.sleep(10) }
    }

    @Test fun freeUpSpaceFindsExactCopiesOnlyAndRemembersThemForBringBack() = runBlocking {
        val engine = CloudEngine(Memory(), CloudCrypto.randomKey(), temp.newFolder())
        val photo = Random(1).nextBytes(20_000)
        val notes = Random(2).nextBytes(3_000)
        engine.upload(source("beach.jpg", photo), CloudIndex.ROOT)
        engine.upload(source("notes.txt", notes), CloudIndex.ROOT)
        val phone = temp.newFolder("phone")
        val dcim = File(phone, "DCIM/Camera").apply { mkdirs() }
        File(dcim, "IMG_1.jpg").writeBytes(photo)                          // an exact copy (another name)
        File(dcim, "IMG_2.jpg").writeBytes(Random(3).nextBytes(20_000))    // the same size, other content
        File(phone, ".hidden").apply { mkdirs() }.resolve("beach.jpg").writeBytes(photo) // hidden: left alone
        File(phone, "Android/data/x").apply { mkdirs() }.resolve("notes.txt").writeBytes(notes) // apps' data: left alone
        File(phone, "Documents").apply { mkdirs() }.resolve("notes copy.txt").writeBytes(notes)
        val copies = PhoneSpace.copies(engine.index, phone)
        assertEquals(setOf("IMG_1.jpg", "notes copy.txt"), copies.map { it.file.name }.toSet())
        dev.nostafobic.qefto.files.PhoneFiles.accessCheck = { true }
        val removed = PhoneSpace.free(context, first, copies)
        assertEquals(2, removed.size)
        assertFalse(File(dcim, "IMG_1.jpg").exists())
        assertTrue("other files stay", File(dcim, "IMG_2.jpg").exists())
        assertEquals("kept for Bring back", removed.map { it.path }.toSet(), PhoneSpace.freed(context, first).map { it.path }.toSet())
        PhoneSpace.forget(context, first, removed.map { it.path }.toSet())
        assertTrue(PhoneSpace.freed(context, first).isEmpty())
    }

    @Test fun thisPhonesBackupsLeaveTheCloudAndNothingElse() {
        val channel = Memory()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        runBlocking {
            val camera = engine.makeFolder(CloudIndex.ROOT, "Camera", true).id
            val shared = engine.makeFolder(CloudIndex.ROOT, "Documents", true).id
            engine.upload(source("IMG_1.jpg", Random(1).nextBytes(5_000), "dir:Camera/IMG_1.jpg:5000:1"), camera)
            engine.upload(source("IMG_2.jpg", Random(2).nextBytes(5_000), "dir:Camera/IMG_2.jpg:5000:2"), camera)
            engine.upload(source("cv.pdf", Random(3).nextBytes(4_000), "dir:Documents/cv.pdf:4000:3"), shared)
            engine.upload(source("other phone.pdf", Random(4).nextBytes(4_000), "dir:Documents/other phone.pdf:4000:4"), shared)
            engine.upload(source("by hand.zip", Random(5).nextBytes(4_000)), shared)
        }
        PhoneSpace.rememberMine(context, first, "dir:Camera/IMG_1.jpg:5000:1")
        PhoneSpace.rememberMine(context, first, "dir:Camera/IMG_2.jpg:5000:2")
        PhoneSpace.rememberMine(context, first, "dir:Documents/cv.pdf:4000:3")
        val mine = PhoneSpace.phoneBackups(context, first, engine.index)
        assertEquals(setOf("IMG_1.jpg", "IMG_2.jpg", "cv.pdf"), mine.map { it.name }.toSet())
        val cloud = Cloud.get(context)
        cloud.openForTest(engine, null, null)
        var gone = -1
        cloud.deletePhoneBackups(mine) { gone = it }
        until { gone >= 0 }
        assertEquals(3, gone)
        val left = engine.index.all().filter { !it.folder }.map { it.name }.toSet()
        assertEquals(setOf("other phone.pdf", "by hand.zip"), left)
        assertTrue("Camera had only this phone's files: it went as one", engine.index.all().none { it.folder && it.name == "Camera" })
        assertTrue("Documents stays", engine.index.all().any { it.folder && it.name == "Documents" })
    }

    @Test fun theTransfersListShowsEveryFileInGroups() {
        val list = buildList {
            add(CloudTransfer("r", "Holiday.mkv", upload = true, done = 4_200_000_000, total = 9_400_000_000, state = CloudTransfer.State.Running))
            repeat(8) { add(CloudTransfer("w$it", "IMG_10$it.jpg", upload = true, total = 3_000_000L + it, state = CloudTransfer.State.Waiting)) }
            add(CloudTransfer("f", "Report.pdf", upload = true, total = 800_000, state = CloudTransfer.State.Failed, error = "Network went away."))
            repeat(3) { add(CloudTransfer("d$it", "Song $it.mp3", upload = false, done = 5_000_000, total = 5_000_000, state = CloudTransfer.State.Done)) }
        }
        compose.setContent {
            QeftoTheme {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    TransfersSummary(list) {}
                    TransferGroupTitle("Now", 1)
                    TransferCard(list[0])
                    TransferGroupTitle("Waiting", 8)
                    list.filter { it.state == CloudTransfer.State.Waiting }.forEach { TransferLine(it, Modifier.padding(horizontal = 8.dp)) }
                    TransferGroupTitle("Failed", 1)
                    TransferCard(list.first { it.state == CloudTransfer.State.Failed })
                    TransferGroupTitle("Done", 3)
                }
            }
        }
        compose.waitForIdle()
        // All eight waiting files are listed (it used to stop at six transfers in all).
        repeat(8) { assertTrue(compose.onAllNodesWithText("IMG_10$it.jpg").fetchSemanticsNodes().isNotEmpty()) }
        assertTrue(compose.onAllNodesWithText("3 of 13 done", substring = true).fetchSemanticsNodes().isNotEmpty())
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "beta96-transfers.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The owner (2026-12-13): the speed-limit note said Telegram slows free accounts "from time to time"; it says when and what lifts it. */
    @Test fun theSpeedLimitNoteSaysWhenTelegramSlowsUploadsAndWhatLiftsIt() {
        val list = listOf(CloudTransfer("r", "Holiday.mkv", upload = true, done = 1_000_000_000, total = 9_400_000_000, state = CloudTransfer.State.Running))
        TelegramLimits.slowed.value = System.currentTimeMillis()
        try {
            compose.setContent { QeftoTheme { Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) { TransfersSummary(list) {} } } }
            compose.waitForIdle()
            assertTrue(compose.onAllNodesWithText("once they have uploaded a lot; Premium lifts it", substring = true).fetchSemanticsNodes().isNotEmpty())
            assertTrue(compose.onAllNodesWithText("from time to time", substring = true).fetchSemanticsNodes().isEmpty())
        } finally {
            TelegramLimits.slowed.value = 0L
        }
    }
}
