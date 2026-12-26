package dev.nostafobic.qefto

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.clearFinished
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.makeFolder
import dev.nostafobic.qefto.cloud.moveMany
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.rename
import dev.nostafobic.qefto.cloud.stopOne
import dev.nostafobic.qefto.cloud.stopTransfers
import dev.nostafobic.qefto.cloud.uploadFiles
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * rc26, the owner's batch before stable: downloads no longer wait behind an upload ("I can't see/download any
 * photos/videos/any files while uploading"), a folder name already used is refused ("it allows the user to create
 * multiple folders with the same name"), and each upload in Backup has its own Stop.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Rc26Test {
    @get:Rule val temp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val cloud get() = Cloud.get(context)

    @After fun reset() {
        runCatching { cloud.stopTransfers() }
        cloud.clearFinished()
        cloud.openForTest(null, null, null)
    }

    /** A Telegram channel in memory. While [gate] is set, each file sent waits for it (and can be cancelled meanwhile). */
    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, Pair<String, ByteArray>>()
        val captioned = sortedMapOf<Long, String>()
        @Volatile var gate: CompletableDeferred<Unit>? = null
        /** The names of the files a send is waiting at the gate with (their parts' temporary names). */
        val held = ConcurrentHashMap.newKeySet<String>()
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            gate?.let { held += file.name; try { it.await() } finally { held -= file.name } }
            progress(file.length())
            val bytes = file.readBytes()
            return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.name to bytes; caption?.let { c -> captioned[it] = c } } }
        }
        override suspend fun messages() = synchronized(this) {
            (texts.keys + documents.keys).sorted().map { id -> ChannelMessage(id, texts[id] ?: captioned[id], id in documents, 0) }
        }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            val (name, bytes) = synchronized(this) { documents[id] } ?: throw CloudTransferException("missing")
            return File.createTempFile("qefto-dl", "-$name").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it); captioned.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun open(channel: Channel): CloudEngine =
        CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder()).also { cloud.openForTest(it, null, null) }

    private fun until(seconds: Int = 20, what: String, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!check()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() > end) fail("timed out: $what")
            Thread.sleep(10)
        }
    }

    private fun file(name: String, size: Int) = temp.newFile(name).apply { writeBytes(ByteArray(size) { (it * 31 + name.length).toByte() }) }

    private fun rowOf(name: String) = cloud.transfers.value.lastOrNull { it.name == name }

    @Test fun aDownloadRunsWhileAnUploadIsGoing() {
        val channel = Channel()
        val engine = open(channel)
        val photo = runBlocking { engine.upload(CloudSource("photo.jpg", 4096, "image/jpeg", 1_700_000_000_000, { ByteArrayInputStream(ByteArray(4096) { 7 }) }), CloudIndex.ROOT) }
        // A big upload starts and holds (Telegram still taking it).
        channel.gate = CompletableDeferred()
        cloud.uploadFiles(listOf(file("big.mp4", 64 * 1024)), CloudIndex.ROOT)
        until(what = "the upload sends") { channel.held.isNotEmpty() }
        assertEquals(CloudTransfer.State.Running, rowOf("big.mp4")?.state)
        // The photo opens now: before rc26 it waited on the same queue until the upload was done.
        val opened = runBlocking { withTimeout(10_000) { cloud.fetchToCache(photo) } }
        assertEquals(4096L, opened.length())
        assertEquals("the upload is still going", CloudTransfer.State.Running, rowOf("big.mp4")?.state)
        channel.gate!!.complete(Unit)
        until(what = "the upload finishes") { rowOf("big.mp4")?.state == CloudTransfer.State.Done }
    }

    @Test fun aNameAlreadyUsedInTheFolderIsRefused() {
        val engine = open(Channel())
        val answers = mutableListOf<String?>()
        // Two quick taps on Create: one folder, and the second is told why.
        cloud.makeFolder(CloudIndex.ROOT, "Photos", true) { answers += it }
        cloud.makeFolder(CloudIndex.ROOT, "Photos", true) { answers += it }
        until(what = "both answers") { answers.size == 2 }
        assertEquals(1, engine.index.children(CloudIndex.ROOT).count { it.name.equals("Photos", true) })
        assertEquals(1, answers.count { it == null })
        assertTrue(answers.filterNotNull().single(), answers.filterNotNull().single().contains("already here"))
        // Case aside too, and a file's name counts.
        answers.clear()
        cloud.makeFolder(CloudIndex.ROOT, "photos", true) { answers += it }
        until(what = "the answer") { answers.size == 1 }
        assertNotNull(answers.single())
        assertEquals("the dialog says it as it's typed", "A folder called “Photos” is already here. Choose another name.",
            cloudNameTaken(engine.index, CloudIndex.ROOT, " PHOTOS "))
        assertNull(cloudNameTaken(engine.index, CloudIndex.ROOT, "Videos"))
        // Renaming onto another's name is refused; renaming to its own name in other letters isn't a clash.
        answers.clear()
        cloud.makeFolder(CloudIndex.ROOT, "Videos", true) { answers += it }
        until(what = "Videos") { answers.size == 1 }
        val videos = engine.index.children(CloudIndex.ROOT).single { it.name == "Videos" }
        answers.clear()
        cloud.rename(videos.id, "Photos") { answers += it }
        until(what = "the rename's answer") { answers.size == 1 }
        assertNotNull(answers.single())
        assertEquals("Videos", engine.index.get(videos.id)!!.name)
        assertNull(cloudNameTaken(engine.index, CloudIndex.ROOT, "VIDEOS", except = videos.id))
        // A folder moved next to its namesake takes "(2)" instead of making two the same.
        answers.clear()
        cloud.makeFolder(videos.id, "Photos", true) { answers += it }
        until(what = "the inner Photos") { answers.size == 1 }
        val inner = engine.index.children(videos.id).single()
        cloud.moveMany(listOf(inner.id), CloudIndex.ROOT, "Cloud Explorer")
        until(what = "the move") { engine.index.get(inner.id)!!.parent == CloudIndex.ROOT }
        assertEquals("Photos (2)", engine.index.get(inner.id)!!.name)
    }

    @Test fun oneRowsStopEndsThatUploadAloneAndTheRestCarryOn() {
        val channel = Channel()
        val engine = open(channel)
        channel.gate = CompletableDeferred()
        val after = ConcurrentHashMap<String, Boolean>()
        cloud.uploadFiles(listOf(file("one.bin", 8192), file("two.bin", 8192), file("three.bin", 8192)), CloudIndex.ROOT) { f, ok -> after[f.name] = ok }
        until(what = "one.bin sends") { channel.held.isNotEmpty() && rowOf("one.bin")?.state == CloudTransfer.State.Running }
        // Stop on a waiting row: it leaves the list and is skipped when its turn comes.
        cloud.stopOne(rowOf("two.bin")!!.id)
        assertNull(rowOf("two.bin"))
        // Stop on the running row: that upload alone ends; the batch goes on with three.bin.
        cloud.stopOne(rowOf("one.bin")!!.id)
        assertNull(rowOf("one.bin"))
        until(what = "three.bin sends") { rowOf("three.bin")?.state == CloudTransfer.State.Running && channel.held.isNotEmpty() }
        channel.gate!!.complete(Unit)
        until(what = "three.bin is done") { rowOf("three.bin")?.state == CloudTransfer.State.Done }
        assertEquals(listOf("three.bin"), engine.index.children(CloudIndex.ROOT).map { it.name })
        // Their temporary copies can go (the share sheet's are deleted when told false), and nothing was left failed.
        until(what = "every file answered") { after.size == 3 }
        assertEquals(mapOf("one.bin" to false, "two.bin" to false, "three.bin" to true), after.toMap())
        assertTrue(cloud.transfers.value.none { it.state == CloudTransfer.State.Failed })
        assertTrue("the stopped one's sent parts were taken back", channel.documents.values.none { it.first.contains("one") })
    }

    @Test fun leftoverSharedCopiesAndWorkFoldersGoAtStartButAnUploadsOwnStays() {
        val files = temp.newFolder("files")
        val shared = File(files, StorageTidy.SHARED)
        // A copy whose upload finished long ago (no journal), and one an unfinished upload still reads from.
        val done = File(shared, "1700000000000/0/holiday.mp4").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(5000)) }
        val going = File(shared, "1700000000001/0/movie.mkv").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(3000)) }
        File(files, "cloud-uploads").mkdirs()
        File(files, "cloud-uploads/u1.json").writeText(org.json.JSONObject().put("v", 2).put("from", "file:${going.path}").toString())
        val freed = StorageTidy.sweepShared(files, System.currentTimeMillis() + 1000)
        assertEquals(5000L, freed)
        assertTrue(!done.exists() && !done.parentFile!!.parentFile!!.exists())
        assertTrue(going.isFile)
        // Made after this start (a share arriving now): never touched.
        val fresh = File(shared, "${System.currentTimeMillis() + 5000}/0/new.jpg").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(10)) }
        fresh.parentFile!!.parentFile!!.setLastModified(System.currentTimeMillis() + 5000)
        StorageTidy.sweepShared(files, System.currentTimeMillis())
        assertTrue(fresh.isFile)
        // An upload's work folder from a QEFTO that closed mid-way goes; one made since this start stays.
        val work = temp.newFolder("qefto-upload")
        val old = File(work, "up-old").apply { mkdirs(); File(this, "part-1").writeBytes(ByteArray(700)); setLastModified(1_000) }
        val now = File(work, "up-now").apply { mkdirs(); File(this, "part-1").writeBytes(ByteArray(10)) }
        assertEquals(700L, StorageTidy.sweepWork(work, System.currentTimeMillis() - 60_000))
        assertTrue(!old.exists() && now.isDirectory)
    }

    @Test fun openedCopiesAreKeptUpToTheirLimitNewestFirst() {
        val opened = temp.newFolder("cloud-open")
        fun copy(id: String, bytes: Int, at: Long, partial: Boolean = false) = File(opened, id).apply {
            mkdirs(); File(this, if (partial) "a.mp4.part" else "a.mp4").writeBytes(ByteArray(bytes)); setLastModified(at)
        }
        val oldest = copy("a", 400, 1_000_000)
        val middle = copy("b", 400, 2_000_000)
        val newest = copy("c", 400, 3_000_000)
        val downloading = copy("d", 900, 500_000, partial = true)
        assertEquals(400L, StorageTidy.pruneOpened(opened, keep = 900))
        assertTrue(!oldest.exists() && middle.exists() && newest.exists())
        assertTrue("one still downloading stays", downloading.exists())
        // The one just opened stays even if it alone is past the limit.
        val big = copy("e", 2000, 4_000_000)
        StorageTidy.pruneOpened(opened, keep = 900, except = File(big, "a.mp4"))
        assertTrue(big.exists())
        assertTrue(StorageTidy.breakdown(context).startsWith("Qefto's storage: files "))
    }
}
