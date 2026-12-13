package dev.nostafobic.prism

import dev.nostafobic.prism.cloud.ChannelMessage
import dev.nostafobic.prism.cloud.CloudBackend
import dev.nostafobic.prism.cloud.CloudCrypto
import dev.nostafobic.prism.cloud.CloudEngine
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudSource
import dev.nostafobic.prism.cloud.CloudTransferException
import dev.nostafobic.prism.cloud.TelegramException
import dev.nostafobic.prism.cloud.UploadJournal
import dev.nostafobic.prism.cloud.UploadJournals
import dev.nostafobic.prism.cloud.UploadResume
import dev.nostafobic.prism.cloud.UploadRetry
import dev.nostafobic.prism.cloud.UploadStops
import dev.nostafobic.prism.cloud.UploadTrace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * rc15 (N-281, Phase 1 of the upload investigation): an interrupted upload keeps the parts it sent and carries on from
 * the next one; a part is only ever skipped when the file still makes exactly those bytes; a changed file starts over
 * with a fresh key and nonce prefix; the user stopping still deletes everything; journals are versioned and cleaned up.
 */
class Rc15Test {
    @get:Rule val temp = TemporaryFolder()
    private val master = CloudCrypto.randomKey()
    private val waits = Collections.synchronizedList(mutableListOf<Long>())
    private val fast = UploadRetry(attempts = 3, firstDelayMs = 10, maxDelayMs = 1_000, sleep = { waits += it })
    private val log = Collections.synchronizedList(mutableListOf<String>())
    private val defaultOutput = UploadTrace.output

    @Before fun setUp() {
        UploadJournals.forgetClaims()
        UploadTrace.output = { _, line -> log += line }
    }
    @After fun tearDown() { UploadTrace.output = defaultOutput; UploadTrace.reset() }

    // ---- A channel like Telegram's, which can fail, lose a reply or hang ------------------------------------------

    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        private val ids = AtomicLong(1000)
        val documents: MutableMap<Long, ByteArray> = Collections.synchronizedMap(sortedMapOf())
        val texts: MutableMap<Long, String> = Collections.synchronizedMap(sortedMapOf())
        val captioned: MutableMap<Long, String> = Collections.synchronizedMap(sortedMapOf())
        val deleted: MutableList<Long> = Collections.synchronizedList(mutableListOf())
        @Volatile var calls = 0
        /** Throws what it returns for a send, given the call number and how many documents are stored. */
        @Volatile var failure: (Int, Int) -> Throwable? = { _, _ -> null }
        /** With this many documents stored, the next send hangs (until cancelled); [onHold] runs first. */
        @Volatile var holdAt: Int? = null
        @Volatile var onHold: () -> Unit = {}
        @Volatile var loseCaptionedReply = false
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { texts[it] = text }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            val call = ++calls
            if (holdAt == documents.size) { onHold(); awaitCancellation() }
            failure(call, documents.size)?.let { throw it }
            val id = ids.incrementAndGet()
            documents[id] = file.readBytes()
            caption?.let { captioned[id] = it }
            progress(file.length())
            if (caption != null && loseCaptionedReply) { loseCaptionedReply = false; throw java.io.IOException("Connection lost after sending.") }
            return id
        }
        override suspend fun captionLimit() = 1024
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File =
            File.createTempFile("prism-dl", ".part").apply { writeBytes(documents[id] ?: throw CloudTransferException("missing")); deleteOnExit() }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { deleted += ids; ids.forEach { documents.remove(it); texts.remove(it); captioned.remove(it) } }
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
        override suspend fun messages() = (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it] ?: captioned[it], it in documents, 0) }
    }

    /** A journal kept in memory, as the Cloud keeps one on disk. */
    private class Journal : UploadJournal {
        @Volatile var state: UploadResume? = null
        val saves: MutableList<UploadResume> = Collections.synchronizedList(mutableListOf())
        @Volatile var cleared = false
        override fun save(state: UploadResume) { this.state = state; saves += state; cleared = false }
        override fun clear() { state = null; cleared = true }
    }

    /** A file whose bytes can change between attempts (a phone file edited in place). */
    private class Source(var bytes: ByteArray) {
        fun cloud() = CloudSource("Holiday video.mp4", bytes.size.toLong(), "video/mp4", 1_700_000_000_000, { ByteArrayInputStream(bytes) }, null)
    }

    private fun engine(channel: Channel, retry: UploadRetry = fast) = CloudEngine(channel, master, temp.newFolder(), encryptedPart = 1L shl 20, retry = retry)
    /** About 4.3 MB: five parts of 1 MiB once encrypted. */
    private fun bytes(seed: Int) = Random(seed).nextBytes(4 * (1 shl 20) + 300_000)
    private fun sha(b: ByteArray) = CloudCrypto.sha256().digest(b).joinToString("") { "%02x".format(it) }
    private suspend fun downloaded(engine: CloudEngine, node: CloudNode) = ByteArrayOutputStream().also { engine.download(node, it) }.toByteArray()

    // ---- 1, 2, 10: interrupted after several parts; carried on without sending them again --------------------------

    @Test fun anInterruptedUploadKeepsItsPartsAndCarriesOnWithoutSendingThemAgain() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true)
        val file = Source(bytes(1))
        val journal = Journal()
        // The network goes for good at part 4 (every try fails).
        channel.failure = { _, stored -> if (stored == 3) java.io.IOException("Network went away.") else null }
        val error = runCatching { engine.upload(file.cloud(), folder.id, journal) }.exceptionOrNull()
        assertTrue("$error", error is CloudTransferException)
        assertEquals("three parts stay in the channel", 3, channel.documents.size)
        assertTrue("nothing was deleted", channel.deleted.isEmpty())
        val kept = journal.state!!
        assertEquals(3, kept.sent.size)
        assertEquals("a hash for each part sent", 3, kept.hashes.size)
        assertNotNull("and the part that was going out", kept.pending)
        assertEquals("part 4 was tried 3 times, waiting longer each time", listOf(10L, 20L), waits.toList())
        assertTrue(log.toString(), log.any { it.contains("are kept to carry on from") })
        // Carrying on: only parts 4 and 5 go.
        channel.failure = { _, _ -> null }
        val before = channel.calls
        val node = engine.upload(file.cloud(), folder.id, journal, kept)
        assertEquals("only the two parts not sent yet", 2, channel.calls - before)
        assertEquals(5, node.parts.size)
        assertEquals("the first three are the ones sent before", kept.sent, node.parts.take(3))
        assertTrue(journal.cleared)
        // 10: the file comes back whole, its SHA-256 checked on the way (and recorded as the original's).
        assertEquals(sha(file.bytes), node.sha256)
        assertArrayEquals(file.bytes, downloaded(engine, node))
        assertTrue(log.toString(), log.any { it.contains("the 3 part(s) already sent match the file: carrying on from part 4") })
    }

    // ---- 3: the connection drops during a part --------------------------------------------------------------------

    @Test fun aConnectionDroppedDuringAPartIsSentAgainAndTheUploadGoesOn() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true)
        val file = Source(bytes(2))
        var dropped = false
        channel.failure = { _, stored -> if (stored == 1 && !dropped) { dropped = true; java.io.IOException("Connection reset") } else null }
        val node = engine.upload(file.cloud(), folder.id, Journal())
        assertEquals(listOf(10L), waits.toList())
        assertEquals(5, channel.documents.size)
        assertTrue(channel.deleted.isEmpty())
        assertArrayEquals(file.bytes, downloaded(engine, node))
        assertTrue(log.toString(), log.any { it.contains("part 2/5 failed (IOException) · sending it again in 0.0 s (try 2 of 3)") })
    }

    @Test fun telegramsWaitIsKeptAndALongWaitOrARefusalStopsTheRetries() = runBlocking {
        // A short "retry after": waited as asked.
        run {
            val channel = Channel()
            val engine = engine(channel)
            var asked = false
            channel.failure = { _, stored -> if (stored == 2 && !asked) { asked = true; TelegramException(429, "Too Many Requests: retry after 7") } else null }
            engine.upload(Source(bytes(3)).cloud(), engine.makeFolder("", "A", encrypted = true).id, Journal())
            assertEquals(listOf(7_500L), waits.toList())
        }
        waits.clear()
        // An hour's wait: no retry now; the parts stay for later.
        run {
            val channel = Channel()
            val engine = engine(channel)
            val journal = Journal()
            channel.failure = { _, stored -> if (stored == 2) TelegramException(429, "Too Many Requests: retry after 3600") else null }
            assertTrue(runCatching { engine.upload(Source(bytes(4)).cloud(), engine.makeFolder("", "B", encrypted = true).id, journal) }.isFailure)
            assertTrue(waits.isEmpty())
            assertEquals(2, channel.documents.size)
            assertEquals(2, journal.state!!.sent.size)
        }
        // A refusal for good: sent once, and the parts go (as before rc15).
        run {
            val channel = Channel()
            val engine = engine(channel)
            val journal = Journal()
            channel.failure = { _, stored -> if (stored == 2) TelegramException(403, "CHAT_WRITE_FORBIDDEN") else null }
            assertTrue(runCatching { engine.upload(Source(bytes(5)).cloud(), engine.makeFolder("", "C", encrypted = true).id, journal) }.isFailure)
            assertEquals("not tried again", 3, channel.calls)
            assertTrue("its parts were deleted", channel.documents.isEmpty())
            assertTrue(journal.cleared)
        }
    }

    // ---- 4: PRISM killed mid-part, carried on by the next process -------------------------------------------------

    @Test fun afterPrismIsKilledMidPartTheNextStartCarriesOn() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true)
        val file = Source(bytes(6))
        val journal = Journal()
        var onDisk: UploadResume? = null
        // Part 3 is going out when the process dies: what's on disk then is all the next start has.
        channel.holdAt = 2
        channel.onHold = { onDisk = journal.state }
        val dying = launch(Dispatchers.Default) { runCatching { engine.upload(file.cloud(), folder.id, journal) } }
        withTimeout(20_000) { while (onDisk == null) delay(10) }
        val saved = onDisk!!
        assertEquals(2, saved.sent.size)
        assertNotNull("the part going out is in the journal", saved.pending)
        // The next start: a new engine reads the cloud and carries the upload on.
        channel.holdAt = null
        val next = engine(channel).apply { sync() }
        val before = channel.calls
        val node = next.upload(file.cloud(), folder.id, Journal(), saved)
        assertEquals("parts 3, 4 and 5", 3, channel.calls - before)
        assertEquals(saved.sent, node.parts.take(2))
        assertArrayEquals(file.bytes, downloaded(next, node))
        assertEquals(sha(file.bytes), node.sha256)
        dying.cancel(); dying.join()
        assertTrue("nothing deleted", channel.deleted.isEmpty())
    }

    // ---- 5: a backup stopped by Android carries on in the next run ------------------------------------------------

    @Test fun aBackupStoppedByAndroidCarriesOnInTheNextRun() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Camera roll", encrypted = true)
        val file = Source(bytes(7))
        val journal = Journal()
        channel.holdAt = 3
        var held = false
        channel.onHold = { held = true }
        // WorkManager stops the worker: a cancellation that isn't the user's.
        val stops = UploadStops.probe()
        val run1 = launch(Dispatchers.Default) { runCatching { engine.upload(file.cloud(), folder.id, journal, null, stops) } }
        withTimeout(20_000) { while (!held) delay(10) }
        run1.cancel(); run1.join()
        assertEquals("the parts sent stay", 3, channel.documents.size)
        assertTrue(channel.deleted.isEmpty())
        val kept = journal.state!!
        assertEquals(3, kept.sent.size)
        // The next run carries on.
        channel.holdAt = null
        val before = channel.calls
        val node = engine.upload(file.cloud(), folder.id, journal, kept, UploadStops.probe())
        assertEquals(2, channel.calls - before)
        assertArrayEquals(file.bytes, downloaded(engine, node))
    }

    // ---- 8: the user stops it: parts and journal go ---------------------------------------------------------------

    @Test fun aStopByTheUserDeletesThePartsAndTheJournal() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true)
        val journal = Journal()
        channel.holdAt = 2
        var held = false
        channel.onHold = { held = true }
        val stops = UploadStops.probe()
        val job = launch(Dispatchers.Default) { runCatching { engine.upload(Source(bytes(8)).cloud(), folder.id, journal, null, stops) } }
        withTimeout(20_000) { while (!held) delay(10) }
        UploadStops.byUser()          // Stop all
        job.cancel(); job.join()
        assertTrue("its parts were deleted", channel.documents.isEmpty())
        assertEquals(2, channel.deleted.size)
        assertTrue(journal.cleared)
        assertNull(journal.state)
    }

    // ---- 6, 7: the file changed without changing its size ---------------------------------------------------------

    private suspend fun interruptedAfterTwoParts(channel: Channel, engine: CloudEngine, folder: String, file: Source, journal: Journal): UploadResume {
        channel.failure = { _, stored -> if (stored == 2) java.io.IOException("Network went away.") else null }
        assertTrue(runCatching { engine.upload(file.cloud(), folder, journal) }.isFailure)
        channel.failure = { _, _ -> null }
        return journal.state!!.also { assertEquals(2, it.sent.size); assertNotNull(it.pending) }
    }

    @Test fun aFileChangedInASentPartStartsOverWithAFreshKeyAndNoncePrefix() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true).id
        val file = Source(bytes(9))
        val journal = Journal()
        val old = interruptedAfterTwoParts(channel, engine, folder, file, journal)
        // Edited in place: one byte in part 1, the same size.
        file.bytes = file.bytes.copyOf().also { it[1000] = (it[1000] + 1).toByte() }
        val node = engine.upload(file.cloud(), folder, journal, old)
        assertTrue("the old parts were deleted", channel.deleted.containsAll(old.sent))
        assertFalse(old.sent.any { it in node.parts })
        // 7: a completely fresh key and nonce prefix, so no nonce is used again with other plaintext under the old key.
        assertFalse("a fresh key", node.key!!.contentEquals(old.key!!))
        val fresh = journal.saves.last { it.id == node.id }
        assertFalse("a fresh key in the journal", fresh.key!!.contentEquals(old.key!!))
        assertFalse("a fresh nonce prefix", fresh.prefix!!.contentEquals(old.prefix!!))
        assertArrayEquals("the new content, whole", file.bytes, downloaded(engine, node))
        assertEquals(sha(file.bytes), node.sha256)
        assertTrue(log.toString(), log.any { it.contains("SourceChangedException") && it.contains("are deleted") })
    }

    @Test fun aFileChangedInThePartThatWasGoingOutStartsOverToo() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true).id
        val file = Source(bytes(10))
        val journal = Journal()
        val old = interruptedAfterTwoParts(channel, engine, folder, file, journal)
        // Part 3 (some of it may be on Telegram's servers) changes: it must not go again under the old nonces.
        file.bytes = file.bytes.copyOf().also { it[2 * (1 shl 20) + 5000] = (it[2 * (1 shl 20) + 5000] + 1).toByte() }
        val node = engine.upload(file.cloud(), folder, journal, old)
        assertTrue(channel.deleted.containsAll(old.sent))
        assertFalse(node.key!!.contentEquals(old.key!!))
        assertArrayEquals(file.bytes, downloaded(engine, node))
    }

    @Test fun aFileChangedOnlyWherePartsWereNeverSentCarriesOn() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true).id
        val file = Source(bytes(11))
        val journal = Journal()
        val old = interruptedAfterTwoParts(channel, engine, folder, file, journal)
        // Part 5 never left the phone: its nonces were never used, so carrying on is safe.
        file.bytes = file.bytes.copyOf().also { it[it.size - 10] = (it[it.size - 10] + 1).toByte() }
        val node = engine.upload(file.cloud(), folder, journal, old)
        assertTrue("nothing deleted", channel.deleted.isEmpty())
        assertEquals(old.sent, node.parts.take(2))
        assertArrayEquals("the file as it is now", file.bytes, downloaded(engine, node))
        assertEquals(sha(file.bytes), node.sha256)
    }

    @Test fun aJournalWithoutPartHashesIsNotTrustedItsPartsGo() = runBlocking {
        val channel = Channel()
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true).id
        val file = Source(bytes(12))
        val journal = Journal()
        val kept = interruptedAfterTwoParts(channel, engine, folder, file, journal)
        // As a journal from before rc15 would read: no hashes.
        val old = UploadResume(kept.id, kept.parent, kept.name, kept.encrypted, kept.key, kept.prefix, kept.size, kept.part, kept.sent)
        val node = engine.upload(file.cloud(), folder, journal, old)
        assertTrue(channel.deleted.containsAll(old.sent))
        assertFalse(node.key!!.contentEquals(old.key!!))
        assertArrayEquals(file.bytes, downloaded(engine, node))
    }

    // ---- The last part's reply is lost: the entry is taken back and recorded once ---------------------------------

    @Test fun aLostReplyForTheLastPartIsSentAgainAndTheFileIsListedOnce() = runBlocking {
        val channel = Channel().apply { loseCaptionedReply = true }
        val engine = engine(channel)
        val folder = engine.makeFolder("", "Trips", encrypted = true).id
        val file = Source(bytes(13))
        val node = engine.upload(file.cloud(), folder, Journal())
        assertArrayEquals(file.bytes, downloaded(engine, node))
        val other = CloudEngine(channel, master, temp.newFolder()).apply { sync() }
        val files = other.index.all().filter { !it.folder }
        assertEquals("one file on another phone", 1, files.size)
        assertEquals(node.id, files.single().id)
        assertArrayEquals(file.bytes, downloaded(other, files.single()))
    }

    // ---- 9: journals: versions, damage, cleanup --------------------------------------------------------------------

    private fun store(dir: File = temp.newFolder(), now: Long = 1_000_000_000_000L) =
        UploadJournals(dir, { "sealed:" + CloudCrypto.b64(it) }, { CloudCrypto.unb64(it.removePrefix("sealed:")) }, { now })

    private fun state(sent: List<Long> = listOf(11L, 12L), hashes: List<String> = listOf("a1", "b2")) =
        UploadResume("f1", "dir1", "video.mp4", true, ByteArray(32) { 7 }, ByteArray(7) { 3 }, 5_000_000, 1L shl 20, sent, hashes, "c3")

    @Test fun journalsRoundTripAndTheirVersionIsChecked() {
        val dir = temp.newFolder()
        val store = store(dir)
        store.journal("t1", "cloud", "uri:content://x/1").save(state())
        val good = store.all().single() as UploadJournals.Read.Good
        assertEquals("uri:content://x/1", good.entry.from)
        assertEquals(listOf("a1", "b2"), good.entry.state.hashes)
        assertEquals("c3", good.entry.state.pending)
        assertArrayEquals(ByteArray(32) { 7 }, good.entry.state.key)
        assertTrue("the key is sealed on disk", JSONObject(File(dir, "t1.json").readText()).getString("key").startsWith("sealed:"))
        // Damaged: not JSON.
        File(dir, "t2.json").writeText("{ not json")
        // From before rc15: no version, no hashes.
        File(dir, "t3.json").writeText(JSONObject(File(dir, "t1.json").readText()).apply { remove("v"); remove("hashes"); put("transfer", "t3") }.toString())
        // From a newer PRISM.
        File(dir, "t4.json").writeText(JSONObject(File(dir, "t1.json").readText()).apply { put("v", 99); put("transfer", "t4") }.toString())
        // Version 2 whose hashes don't match its parts.
        File(dir, "t5.json").writeText(JSONObject(File(dir, "t1.json").readText()).apply { put("hashes", org.json.JSONArray(listOf("a1"))); put("transfer", "t5") }.toString())
        val steps = store.plan().associateBy { it.let { s -> when (s) {
            is UploadJournals.Step.CarryOn -> s.entry.file.name
            is UploadJournals.Step.Abandon -> s.file.name
            is UploadJournals.Step.Remove -> s.file.name
            is UploadJournals.Step.Leave -> s.file.name
            is UploadJournals.Step.LeaveForBackup -> s.entry.file.name
        } } }
        assertTrue(steps["t1.json"] is UploadJournals.Step.CarryOn)
        assertTrue("damaged: removed", steps["t2.json"] is UploadJournals.Step.Remove)
        val old = steps["t3.json"] as UploadJournals.Step.Abandon
        assertEquals("its parts are known, so they go", listOf(11L, 12L), old.state!!.sent)
        assertTrue("newer: left alone", steps["t4.json"] is UploadJournals.Step.Leave)
        assertTrue("inconsistent: abandoned", steps["t5.json"] is UploadJournals.Step.Abandon)
    }

    @Test fun journalsAreFoundClaimedLeftForBackupsAndCleanedUpAfterAWeek() {
        val dir = temp.newFolder()
        val start = 1_000_000_000_000L
        store(dir, start).journal("manual", "cloud", "file:/sdcard/a.mp4").save(state())
        store(dir, start).journal("backup", "cloud", "backup:dir:Camera/b.mp4:5000000:1700").save(state())
        store(dir, start).journal("safe", "safe", "uri:content://x/2").save(state())
        val now = store(dir, start + 60_000)
        // Found by where the file is read from and where it goes; not while another upload has it.
        assertEquals("manual", now.find("cloud", "file:/sdcard/a.mp4", "dir1")!!.transfer)
        assertNull("another folder", now.find("cloud", "file:/sdcard/a.mp4", "dir2"))
        assertNull("the Safe's is the Safe's", now.find("cloud", "uri:content://x/2", "dir1"))
        assertTrue(now.claim("manual"))
        assertFalse("only one upload at a time", now.claim("manual"))
        assertNull(now.find("cloud", "file:/sdcard/a.mp4", "dir1"))
        val steps = now.plan()
        assertTrue("in use: left", steps.any { it is UploadJournals.Step.Leave && it.file.name == "manual.json" })
        assertTrue("a backup waits for the next backup run", steps.any { it is UploadJournals.Step.LeaveForBackup && it.entry.transfer == "backup" })
        now.release("manual")
        // A backup of the same file, changed since (new size and time): the old version's journal goes.
        assertEquals(listOf("backup"), now.olderVersions("backup:dir:Camera/b.mp4:5000001:1800").map { it.transfer })
        assertTrue(now.olderVersions("backup:dir:Camera/c.mp4:1:2").isEmpty())
        // A week and a day later, nothing carried on: all abandoned (their parts deleted).
        val later = store(dir, start + 8 * UploadJournals.DAY_MS)
        assertTrue(later.plan().all { it is UploadJournals.Step.Abandon })
        assertEquals("dir:Camera/b.mp4", UploadJournals.backupPath("backup:dir:Camera/b.mp4:5000000:1700"))
    }

    @Test fun recoverableAndPermanentFailuresAreToldApart() {
        assertTrue(UploadRetry.recoverable(java.io.IOException("x")))
        assertTrue(UploadRetry.recoverable(TelegramException(500, "Internal Server Error")))
        assertTrue(UploadRetry.recoverable(TelegramException(400, "FILE_PART_3_MISSING")))
        assertTrue(UploadRetry.recoverable(TelegramException(429, "Too Many Requests: retry after 30")))
        assertFalse("too long to wait now", UploadRetry.recoverable(TelegramException(429, "Too Many Requests: retry after 3600")))
        assertFalse(UploadRetry.recoverable(TelegramException(403, "CHAT_WRITE_FORBIDDEN")))
        assertFalse(UploadRetry.recoverable(TelegramException(400, "FILE_PARTS_INVALID")))
        assertTrue("an hour's wait keeps the parts", UploadRetry.keepsParts(TelegramException(429, "Too Many Requests: retry after 3600")))
        assertTrue(UploadRetry.keepsParts(kotlinx.coroutines.CancellationException("stopped by Android")))
        assertFalse(UploadRetry.keepsParts(TelegramException(403, "CHAT_WRITE_FORBIDDEN")))
        assertFalse(UploadRetry.keepsParts(CloudTransferException("The file changed while it was being uploaded.")))
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L), (2..5).map { UploadRetry().delayBefore(it, java.io.IOException()) })
        assertEquals(60_000L, UploadRetry().delayBefore(12, java.io.IOException()))
    }
}
