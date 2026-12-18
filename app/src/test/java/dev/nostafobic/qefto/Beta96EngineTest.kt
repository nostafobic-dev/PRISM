package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.UploadJournal
import dev.nostafobic.qefto.cloud.UploadResume
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * beta96 (owner: an upload cut off when QEFTO was closed didn't carry on, and its parts stayed in Telegram): an upload
 * keeps its place after each part and carries on from the next one, making the same bytes again; one that can't is
 * cleared away. Plain JVM, against a channel in memory.
 */
class Beta96EngineTest {
    @get:Rule val temp = TemporaryFolder()

    /** A channel in memory. [dead]: QEFTO was closed (the app's clean-up after a failure never reaches Telegram). */
    private class Memory : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, ByteArray>()
        val captioned = sortedMapOf<Long, String>()
        var failAfterParts = Int.MAX_VALUE
        var dead = false
        var documentsSent = 0
        /** Called as the upload is cut off (QEFTO closing): nothing after it reaches the phone's storage either. */
        var onCut: () -> Unit = {}
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            if (documents.size >= failAfterParts) { onCut(); throw java.io.IOException("QEFTO was closed.") }
            progress(file.length())
            documentsSent++
            return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> captioned[it] = c } } }
        }
        override suspend fun captionLimit() = 1024
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it] ?: captioned[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File =
            File.createTempFile("qefto-dl", ".part").apply { writeBytes(documents[id] ?: throw CloudTransferException("missing")); deleteOnExit() }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { if (!dead) synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it); captioned.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    /** Keeps the last place an upload saved; once QEFTO is "closed" ([frozen]) clearing it doesn't happen. */
    private class Kept : UploadJournal {
        var state: UploadResume? = null
        var frozen = false
        var saves = 0
        override fun save(state: UploadResume) { if (!frozen) { this.state = state; saves++ } }
        override fun clear() { if (!frozen) state = null }
    }

    private fun source(bytes: ByteArray) = CloudSource("film.mkv", bytes.size.toLong(), "video/x-matroska", 1_700_000_000_000, { ByteArrayInputStream(bytes) })

    private fun cutOff(channel: Memory, engine: CloudEngine, bytes: ByteArray, parent: String, afterParts: Int): Kept {
        val journal = Kept()
        channel.failAfterParts = afterParts
        channel.dead = true
        channel.onCut = { journal.frozen = true }
        try { runBlocking { engine.upload(source(bytes), parent, journal) } ; fail("the upload should have been cut off") }
        catch (_: Exception) {}
        journal.frozen = true
        channel.dead = false
        channel.failAfterParts = Int.MAX_VALUE
        return journal
    }

    @Test fun anEncryptedUploadCarriesOnFromItsNextPart() = runBlocking {
        val channel = Memory()
        val master = CloudCrypto.randomKey()
        val bytes = Random(7).nextBytes(5 * 4096 + 1234)
        val engine = CloudEngine(channel, master, temp.newFolder(), encryptedPart = 4096)
        val journal = cutOff(channel, engine, bytes, CloudIndex.ROOT, afterParts = 3)
        assertNotNull(journal.state)
        val state = journal.state!!
        assertEquals("three parts were in the channel when QEFTO closed", 3, state.sent.size)
        assertEquals(3, channel.documents.size)
        assertTrue(state.encrypted); assertEquals(32, state.key!!.size); assertEquals(7, state.prefix!!.size)
        // QEFTO opens again: the same file goes on from the fourth part.
        val sentBefore = channel.documentsSent
        val again = Kept()
        val node = engine.upload(source(bytes), CloudIndex.ROOT, again, state)
        assertEquals("only the parts not yet sent go", CloudCrypto.encryptedSize(bytes.size.toLong()).let { (it + 4095) / 4096 }.toInt() - 3, channel.documentsSent - sentBefore)
        assertEquals("the first three parts are the file's", state.sent, node.parts.take(3))
        assertNull("its place is cleared once it's in", again.state)
        // And it reads back whole, checked against the checksum.
        val out = ByteArrayOutputStream()
        engine.download(node, out)
        assertArrayEquals(bytes, out.toByteArray())
    }

    @Test fun anUploadThatCanNotCarryOnLeavesNothingInTheChannel() = runBlocking {
        val channel = Memory()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), encryptedPart = 4096)
        val journal = cutOff(channel, engine, Random(3).nextBytes(4 * 4096), CloudIndex.ROOT, afterParts = 2)
        assertEquals(2, channel.documents.size)
        assertTrue("its parts go", engine.abandon(journal.state!!))
        assertEquals(0, channel.documents.size)
    }

    @Test fun aChangedFileStartsOverInsteadOfMixingTwoVersions() = runBlocking {
        val channel = Memory()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), encryptedPart = 4096)
        val first = Random(1).nextBytes(4 * 4096)
        val state = cutOff(channel, engine, first, CloudIndex.ROOT, afterParts = 2).state!!
        val changed = Random(2).nextBytes(4 * 4096 + 10)
        val node = engine.upload(source(changed), CloudIndex.ROOT, Kept(), state)
        assertFalse("a new upload, not the old one's parts", node.parts.take(2) == state.sent)
        val out = ByteArrayOutputStream()
        engine.download(node, out)
        assertArrayEquals(changed, out.toByteArray())
    }
}
