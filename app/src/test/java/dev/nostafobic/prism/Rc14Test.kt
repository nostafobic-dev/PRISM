package dev.nostafobic.prism

import dev.nostafobic.prism.cloud.ChannelMessage
import dev.nostafobic.prism.cloud.CloudBackend
import dev.nostafobic.prism.cloud.CloudCrypto
import dev.nostafobic.prism.cloud.CloudEngine
import dev.nostafobic.prism.cloud.CloudSource
import dev.nostafobic.prism.cloud.CloudTransferException
import dev.nostafobic.prism.cloud.Telegram
import dev.nostafobic.prism.cloud.TelegramException
import dev.nostafobic.prism.cloud.TelegramLimits
import dev.nostafobic.prism.cloud.UploadTrace
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

/**
 * rc14-a (N-280, Phase 0 of the upload performance investigation): every upload part's timing in the beta log, with
 * no names, paths, content or keys, and nothing about how uploads work changed.
 */
class Rc14Test {
    @get:Rule val temp = TemporaryFolder()
    private val lines = mutableListOf<Pair<Boolean, String>>()
    private var now = 1_000_000L
    private val defaultOutput = UploadTrace.output
    private val defaultClock = UploadTrace.clock

    @Before fun listen() {
        UploadTrace.reset()
        UploadTrace.output = { warn, line -> synchronized(lines) { lines += warn to line } }
        UploadTrace.clock = { now }
    }

    @After fun restore() {
        UploadTrace.output = defaultOutput
        UploadTrace.clock = defaultClock
        UploadTrace.reset()
        TelegramLimits.reset()
    }

    private fun text() = synchronized(lines) { lines.joinToString("\n") { it.second } }

    /**
     * A channel that answers like TDLib does for PRISM: it finds the part being timed by its file, says when sending
     * starts and when the first and last bytes are up, and takes [seconds] per part on the test's clock.
     */
    private inner class Channel(val seconds: Long = 10, val failAt: Int = Int.MAX_VALUE, val failure: () -> Throwable = { java.io.IOException("x") }) : CloudBackend {
        override val maxPart: Long = 1L shl 30
        private val ids = AtomicLong(1000)
        val documents = sortedMapOf<Long, ByteArray>()
        val texts = sortedMapOf<Long, String>()
        val deleted = mutableListOf<Long>()
        var traced = 0
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { texts[it] = text }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            val part = UploadTrace.partFor(file)
            if (part != null) traced++
            now += 300                       // PRISM's pace
            part?.sending()
            now += 700                       // TDLib starting
            if (documents.size + 1 >= failAt) throw failure()
            part?.uploading(1, file.length(), false)
            now += seconds * 1000            // the bytes going up
            part?.uploading(file.length(), file.length(), true)
            progress(file.length())
            now += 2000                      // Telegram storing the message
            return ids.incrementAndGet().also { documents[it] = file.readBytes() }
        }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File = File.createTempFile("p", "d").apply { writeBytes(documents[id]!!) }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { deleted += ids; ids.forEach { documents.remove(it); texts.remove(it) } }
        override suspend fun texts(after: Long) = texts.filterKeys { it > after }.toList()
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
        override suspend fun messages() = (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it], it in documents, 0) }
    }

    private fun source(name: String, bytes: ByteArray) =
        CloudSource(name, bytes.size.toLong(), "application/octet-stream", 1_700_000_000_000, { ByteArrayInputStream(bytes) }, null)

    @Test fun eachPartsTimeIsSplitAndTheSummaryAddsUp() {
        val trace = UploadTrace(total = 25_000_000, encrypted = true, partSize = 10_000_000, resumed = 0)
        trace.started()
        now += 4_000                                     // reading and encrypting the first part
        val part = trace.part(1, 10_000_000, File("/x/abc.prsm"))
        now += 200; part.sending()                       // pace
        now += 800; part.uploading(65_536, 10_000_000, false)
        now += 10_000; part.uploading(10_000_000, 10_000_000, true)
        now += 2_000; trace.sent(part)
        now += 500; trace.done()
        val partLine = lines.first { it.second.contains("part 1/3") }.second
        assertTrue(partLine, partLine.contains("10.0 MB · wait 4.0 s · pace 0.2 s · start 0.8 s · send 10.0 s (1.00 MB/s) · finish 2.0 s"))
        assertTrue(partLine, partLine.contains("whole part 13.0 s (0.77 MB/s)"))
        assertTrue(partLine, partLine.contains("speed-limit notices 0"))
        val summary = lines.last().second
        assertTrue(summary, summary.contains("done · 10.0 MB in 1 part(s) · 17.5 s"))
        assertTrue(summary, summary.contains("sending 10.0 s (1.00 MB/s)"))
        assertTrue(summary, summary.contains("idle 7.5 s: wait 4.0 s, pace 0.2 s, start 0.8 s, finish 2.0 s"))
        assertTrue(lines.first().second.contains("start · 25.0 MB · encrypted, parts of 9 MiB · 3 part(s)"))
    }

    @Test fun anUploadLogsEveryPartAndNoNameContentOrKey() = runBlocking {
        val channel = Channel(seconds = 4)
        val master = CloudCrypto.randomKey()
        val engine = CloudEngine(channel, master, temp.newFolder(), encryptedPart = 1L shl 20)
        val folder = engine.makeFolder("", "Private letters", encrypted = true)
        val secret = "Meet me behind the old library at seven. ".repeat(60_000).toByteArray()   // about 2.5 MB: three parts
        val node = engine.upload(source("Secret holiday plan.txt", secret), folder.id)
        assertEquals(3, node.parts.size)
        assertEquals("the engine told the channel which part it was each time", 3, channel.traced)
        val log = text()
        val tag = Regex("(u[0-9a-f]{4}): start").find(log)!!.groupValues[1]
        for (n in 1..3) assertTrue(log, log.contains("$tag: part $n/3"))
        assertTrue(log, log.contains("$tag: done · ${UploadTrace.mb(CloudCrypto.encryptedSize(secret.size.toLong()))} in 3 part(s)"))
        assertTrue(log, log.contains("send 4.0 s"))
        // Nothing that identifies the file or the user, no content, no key.
        for (leak in listOf("Secret", "holiday", "plan.txt", "Private", "letters", "library", ".prsm", "prism-upload", "storage", "cache"))
            assertFalse("'$leak' is in the log:\n$log", log.contains(leak))
        assertFalse("no key in the log", log.contains(master.joinToString("") { "%02x".format(it) }))
        assertFalse("nothing key-like", Regex("[0-9a-fA-F]{32}").containsMatchIn(log))
        assertTrue("all of it as information", lines.none { it.first })
    }

    @Test fun aFailedUploadSaysWhereAndWhyWithoutPathsAndStillCleansUpAsBefore() = runBlocking {
        val channel = Channel(failAt = 2, failure = { TelegramException(400, "Failed to open file /storage/emulated/0/Secret/holiday.jpg") })
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), encryptedPart = 1L shl 20)
        val folder = engine.makeFolder("", "Trip", encrypted = true)
        try {
            engine.upload(source("holiday.jpg", ByteArray(2_500_000) { it.toByte() }), folder.id)
            fail("the upload should fail as before")
        } catch (e: CloudTransferException) { /* as before */ }
        // Behaviour unchanged: the part already sent is deleted from the channel.
        assertEquals(1, channel.deleted.size)
        assertTrue(channel.documents.isEmpty())
        val failed = lines.single { it.first }.second
        assertTrue(failed, failed.contains("failed during part 2/3"))
        assertTrue(failed, failed.contains("Telegram 400 Failed to open file <path>"))
        assertTrue(failed, failed.contains("its 1 sent part(s) are deleted (as PRISM does today)"))
        assertFalse(failed, failed.contains("Secret") || failed.contains("holiday") || failed.contains("emulated"))
    }

    @Test fun aStoppedUploadIsLoggedAsStopped() = runBlocking {
        val channel = Channel(failAt = 1, failure = { CancellationException("Upload stopped.") })
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), encryptedPart = 1L shl 20)
        val folder = engine.makeFolder("", "Stop", encrypted = true)
        try { engine.upload(source("a.bin", ByteArray(1_500_000)), folder.id); fail() } catch (e: CancellationException) { /* as before */ }
        val line = lines.single { it.first }.second
        assertTrue(line, line.contains(": stopped during part 1/2"))
        assertTrue(line, line.contains("stopped (CancellationException)"))
        assertFalse(line, line.contains("deleted"))
    }

    @Test fun speedLimitNoticesAreCountedTimedAndDontFloodTheLog() {
        val trace = UploadTrace(total = 20_000_000, encrypted = true, partSize = 10_000_000, resumed = 0)
        trace.started()
        val part = trace.part(1, 10_000_000, File("p"))
        part.sending()
        now += 1_000; UploadTrace.speedLimited()                  // logged
        now += 2_000; UploadTrace.speedLimited()                  // within 10 s: counted, not logged
        now += 3_000; UploadTrace.speedLimited()                  // counted, not logged
        now += 9_000; UploadTrace.speedLimited()                  // logged, saying two more came
        part.uploading(10_000_000, 10_000_000, true)
        trace.sent(part)
        trace.done()
        val notices = lines.filter { it.second.startsWith("speed-limit notice") }.map { it.second }
        assertEquals(notices.toString(), 2, notices.size)
        assertTrue(notices[0], notices[0].contains("notice 1") && notices[0].contains("during ${trace.tag} part 1"))
        assertTrue(notices[1], notices[1].contains("notice 4") && notices[1].contains("2 more since the last line"))
        assertTrue(text(), lines.any { it.second.contains("part 1/2") && it.second.contains("speed-limit notices 4") })
        assertTrue(lines.last().second, lines.last().second.contains("speed-limit notices 4 (first at 1.0 s, last at 15.0 s)"))
    }

    @Test fun floodWaitsReachThePartAndTheWaitIsUnchanged() = runBlocking {
        val telegram = Telegram { error("TDLib isn't started in this test") }
        val trace = UploadTrace(total = 5_000_000, encrypted = false, partSize = 2_000_000_000, resumed = 0)
        val part = trace.part(1, 5_000_000, File("f"))
        var tries = 0
        val heard = mutableListOf<Int>()
        val started = System.currentTimeMillis()
        val result = telegram.patiently(onWait = { heard += it; part.flood(it) }) {
            part.sending()
            if (++tries == 1) throw TelegramException(429, "Too Many Requests: retry after 1")
            "sent"
        }
        assertEquals("sent", result)
        assertEquals(listOf(1), heard)
        assertTrue("still waits as Telegram asked", System.currentTimeMillis() - started >= 1_000)
        part.uploading(5_000_000, 5_000_000, true)
        trace.sent(part)
        val line = lines.single { it.second.contains("part 1/1") }.second
        assertTrue(line, line.contains("flood waits 1 (1 s)") && line.contains("sent 2 times"))
        assertTrue(lines.none { it.second.contains("Too Many") })
    }

    @Test fun reasonsAndNumbersAreFitForTheLog() {
        assertEquals("Telegram 400 FILE_PARTS_INVALID", UploadTrace.reason(TelegramException(400, "FILE_PARTS_INVALID")))
        assertEquals("IOException", UploadTrace.reason(java.io.IOException("open failed: /sdcard/Download/Secret.pdf")))
        assertEquals("Telegram 429 Too Many Requests: retry after 12",
            UploadTrace.reason(CloudTransferException("x", TelegramException(429, "Too Many Requests: retry after 12"))))
        assertEquals("can't read <path> now", UploadTrace.scrub("can't read C:\\Users\\me\\Secret.doc now"))
        assertEquals("3.47 MB/s", UploadTrace.rate(536_870_912, 154_700))
        assertEquals("? MB/s", UploadTrace.rate(10, null))
        assertEquals("512 MiB", UploadTrace.mib(512L shl 20))
        assertEquals("only a part being timed is found", null, UploadTrace.partFor(File("nothing")))
    }
}
