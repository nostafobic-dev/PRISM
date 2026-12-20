package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudLockedException
import dev.nostafobic.qefto.cloud.CloudMessages
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.Keychain
import dev.nostafobic.qefto.cloud.KeyStep
import dev.nostafobic.qefto.cloud.ChannelChoice
import dev.nostafobic.qefto.cloud.ChannelSearch
import dev.nostafobic.qefto.cloud.channelChoice
import dev.nostafobic.qefto.cloud.keyStep
import dev.nostafobic.qefto.cloud.RecoveryKey
import dev.nostafobic.qefto.cloud.TelegramLimits
import dev.nostafobic.qefto.cloud.unsentMessageId
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/** QEFTO Cloud (N-31): the encryption, the folder log, and uploads/downloads against an in-memory Telegram. */
class CloudTest {
    @get:Rule val temp = TemporaryFolder()

    /** Fast Argon2 settings for tests; the app uses 64 MiB × 3. */
    private val quick = CloudCrypto.Kdf(memoryKiB = 8 * 1024, iterations = 1)

    /**
     * A channel in memory: texts, documents and their captions keyed by increasing message ids. [captionLimit] is
     * Telegram's (1024 on a normal account); 0 makes every log entry its own text message, as before beta14.
     */
    private class FakeChannel(override val maxPart: Long = 1L shl 30, val captions: Int = 1024) : CloudBackend {
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, Pair<String, ByteArray>>()
        val captioned = sortedMapOf<Long, String>()
        /** When each message was sent, for the Safe's "older than ten minutes" rule. */
        val times = sortedMapOf<Long, Long>()
        var pinnedId: Long? = null
        var failAfterParts = Int.MAX_VALUE
        /** The next captioned send reaches the channel, but the sender is told it failed (stopped, connection lost). */
        var loseCaptionedReply = false
        /** beta72: the next document is stored damaged (a byte flipped), as a broken upload would be. */
        var damageNextDocument = false
        var fetched = 0
        /** Every message sent, in order: what Telegram's limits count. */
        val sends get() = synchronized(this) { texts.size + documents.size }
        /** Everything Telegram could read: texts, captions, file names and contents. */
        val everything get() = synchronized(this) { texts.values.joinToString() + captioned.values.joinToString() +
            documents.values.joinToString { it.first + String(it.second, Charsets.ISO_8859_1) } }
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text; times[it] = System.currentTimeMillis() } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            if (documents.size >= failAfterParts) throw java.io.IOException("Network went away.")
            if (caption != null) assertTrue("caption over Telegram's limit", caption.length <= captions)
            progress(file.length())
            val bytes = file.readBytes().also { if (damageNextDocument && it.isNotEmpty()) { damageNextDocument = false; it[it.size / 2] = (it[it.size / 2].toInt() xor 1).toByte() } }
            val id = ids.incrementAndGet().also { synchronized(this) { documents[it] = file.name to bytes; caption?.let { c -> captioned[it] = c }; times[it] = System.currentTimeMillis() } }
            if (caption != null && loseCaptionedReply) { loseCaptionedReply = false; throw java.io.IOException("Connection lost after sending.") }
            return id
        }
        override suspend fun captionLimit() = captions
        override suspend fun messages() = synchronized(this) {
            (texts.keys + documents.keys).sorted().map { id -> dev.nostafobic.qefto.cloud.ChannelMessage(id, texts[id] ?: captioned[id], id in documents, times[id] ?: 0) }
        }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            val (name, bytes) = documents[id] ?: throw CloudTransferException("missing")
            fetched++
            return File.createTempFile("qefto-dl", "-" + name).apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it); captioned.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned() = pinnedId?.let { id -> texts[id]?.let { id to it } }
        override suspend fun pin(id: Long) { pinnedId = id }
    }

    private fun source(name: String, bytes: ByteArray, mime: String = "application/octet-stream", thumb: ByteArray? = null) =
        CloudSource(name, bytes.size.toLong(), mime, 1_700_000_000_000, { ByteArrayInputStream(bytes) }, thumb?.let { t -> { t } })

    // --- Encryption -------------------------------------------------------------------------------

    @Test fun filesRoundTripAtEverySegmentBoundary() {
        val key = CloudCrypto.randomKey()
        for (size in listOf(0, 1, 1000, CloudCrypto.SEGMENT - 1, CloudCrypto.SEGMENT, CloudCrypto.SEGMENT + 1, 3 * CloudCrypto.SEGMENT + 77)) {
            val plain = Random(size).nextBytes(size)
            val sealed = ByteArrayOutputStream()
            val written = CloudCrypto.encrypt(key, ByteArrayInputStream(plain), sealed)
            assertEquals("encrypted size for $size", CloudCrypto.encryptedSize(size.toLong()), written)
            assertEquals(written, sealed.size().toLong())
            assertEquals(size.toLong(), CloudCrypto.plainSize(written))
            val out = ByteArrayOutputStream()
            assertEquals(size.toLong(), CloudCrypto.decrypt(key, ByteArrayInputStream(sealed.toByteArray()), out))
            assertArrayEquals(plain, out.toByteArray())
        }
    }

    @Test fun tamperingTruncationReorderingAndWrongKeysAreCaught() {
        val key = CloudCrypto.randomKey()
        val plain = Random(1).nextBytes(2 * CloudCrypto.SEGMENT + 500)
        val sealed = ByteArrayOutputStream().also { CloudCrypto.encrypt(key, ByteArrayInputStream(plain), it) }.toByteArray()
        fun fails(bytes: ByteArray, k: ByteArray = key) = assertThrows(CloudLockedException::class.java) {
            CloudCrypto.decrypt(k, ByteArrayInputStream(bytes), ByteArrayOutputStream())
        }
        fails(sealed, CloudCrypto.randomKey())                                           // wrong key
        fails(sealed.copyOf().also { it[100] = (it[100] + 1).toByte() })                 // one flipped bit
        val segment = CloudCrypto.SEGMENT + CloudCrypto.TAG_BYTES
        fails(sealed.copyOf(CloudCrypto.HEADER_BYTES + 2 * segment))                     // last segment dropped
        val swapped = sealed.copyOf().also {                                             // first two segments swapped
            System.arraycopy(sealed, 16 + segment, it, 16, segment); System.arraycopy(sealed, 16, it, 16 + segment, segment)
        }
        fails(swapped)
        fails(ByteArray(10))                                                             // not a QEFTO file
        // Any one segment can be read on its own (for seeking).
        val header = sealed.copyOf(16)
        val second = sealed.copyOfRange(16 + segment, 16 + 2 * segment)
        assertArrayEquals(plain.copyOfRange(CloudCrypto.SEGMENT, 2 * CloudCrypto.SEGMENT), CloudCrypto.decryptSegment(key, header, 1, false, second))
    }

    @Test fun keychainOpensWithThePassphraseOrTheRecoveryKeyOnly() {
        val created = Keychain.create("correct horse battery".toCharArray(), quick)
        val restored = Keychain.read(created.keychain.json())
        assertEquals(created.keychain, restored)
        assertArrayEquals(created.masterKey, restored.unlock("correct horse battery".toCharArray()))
        assertThrows(CloudLockedException::class.java) { restored.unlock("correct horse batterY".toCharArray()) }
        val typed = RecoveryKey.format(created.recovery)
        assertTrue(Regex("([0-9A-Z]{4}-){7}[0-9A-Z]{4}").matches(typed))
        // Typed loosely: lower case, spaces, and O/I mixed up with 0/1.
        val loose = typed.lowercase().replace("-", " ").replace('0', 'o').replace('1', 'i')
        assertArrayEquals(created.masterKey, restored.unlockWithRecovery(RecoveryKey.parse(loose)!!))
        assertNull("a typo is caught by the checksum", RecoveryKey.parse(typed.replaceRange(5, 6, if (typed[5] == 'A') "B" else "A")))
        // A new passphrase keeps the same master key and the same recovery key.
        val changed = restored.withPassphrase(created.masterKey, "new phrase here".toCharArray(), quick.copy(salt = CloudCrypto.randomBytes(16)))
        assertArrayEquals(created.masterKey, changed.unlock("new phrase here".toCharArray()))
        assertArrayEquals(created.masterKey, changed.unlockWithRecovery(created.recovery))
        assertThrows(CloudLockedException::class.java) { changed.unlock("correct horse battery".toCharArray()) }
        // Settings planted to exhaust memory are refused.
        val evil = JSONObject(created.keychain.json()).apply { getJSONObject("kdf").put("m", 64 * 1024 * 1024) }
        assertThrows(IllegalArgumentException::class.java) { Keychain.read(evil.toString()) }
    }

    @Test fun logEntriesAreSealedAndCantCrossSpaces() {
        val master = CloudCrypto.randomKey()
        val op = CloudOp.MakeFolder("abc", CloudIndex.ROOT, "Photos", true)
        val text = CloudMessages.op(master, op)
        assertTrue(text.startsWith(CloudMessages.OP))
        assertFalse("the folder name never appears in the channel", text.contains("Photos"))
        assertEquals(op.copy(at = op.at), CloudMessages.readOp(master, text))
        assertNull(CloudMessages.readOp(CloudCrypto.randomKey(), text))
        assertNull("a cloud entry isn't a Safe entry", CloudMessages.readOp(master, text, safe = true))
        assertNull(CloudMessages.readOp(master, "hello"))
        // Names can't smuggle path separators.
        assertEquals("a_b_c", CloudOp.cleanName("a/b\\c"))
    }

    @Test fun indexReplaysMovesRenamesAndDeletesSafely() {
        val index = CloudIndex()
        index.apply(CloudOp.MakeFolder("a", "", "A", true), 1)
        index.apply(CloudOp.MakeFolder("b", "a", "B", false), 2)
        index.apply(CloudOp.AddFile("f", "b", "x.jpg", 10, "image/jpeg", 0, "", false, null, listOf(5)), 3)
        assertFalse("unknown parents are ignored", index.apply(CloudOp.MakeFolder("z", "nope", "Z", true), 4))
        assertFalse("a folder can't move into its own subfolder", index.apply(CloudOp.Move("a", "b"), 5))
        assertTrue(index.apply(CloudOp.Rename("f", "y.jpg"), 6))
        assertEquals(listOf("A", "B", "y.jpg"), index.path("f").map { it.name })
        assertFalse(index.encrypts("b")); assertTrue(index.encrypts("a")); assertTrue(index.encrypts(""))
        assertEquals("y (2).jpg", index.freeName("b", "y.jpg"))
        val saved = CloudIndex.read(JSONObject(index.json().toString()))
        assertEquals(index.all().toSet(), saved.all().toSet())
        assertTrue(index.apply(CloudOp.Remove("a"), 7))
        assertEquals("deleting a folder removes everything in it", 0, index.size)
        assertFalse("replaying is harmless", index.apply(CloudOp.Remove("a"), 7))
    }

    // --- Engine -----------------------------------------------------------------------------------

    @Test fun encryptedUploadsLeaveOnlyCiphertextInTelegramAndComeBackIntact() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        // Small parts so a 2.5 MiB file spans three messages.
        val engine = CloudEngine(channel, master, temp.newFolder(), encryptedPart = 1L shl 20)
        val photos = engine.makeFolder("", "Holiday photos", encrypted = true)
        val secret = ("Meet at 7 behind the old library. ".repeat(80_000)).toByteArray()
        val uploaded = engine.upload(source("plan.txt", secret, "text/plain", thumb = "tiny-preview".toByteArray()), photos.id)
        assertTrue(uploaded.encrypted)
        assertEquals(3, uploaded.parts.size)
        // The preview waits for its pack.
        engine.flushPreviews()
        val node = engine.index.get(uploaded.id)!!
        assertNotNull(node.thumb)
        // Nothing readable in the channel: no names, no content, no preview.
        val everything = channel.everything
        for (leak in listOf("Holiday", "plan.txt", "old library", "tiny-preview")) assertFalse("'$leak' leaked", everything.contains(leak))
        assertTrue(channel.documents.values.all { it.first.endsWith(".qefto") })
        val out = ByteArrayOutputStream()
        engine.download(node, out)
        assertArrayEquals(secret, out.toByteArray())
        assertEquals("tiny-preview", String(engine.thumbnail(node)!!))
    }

    @Test fun unencryptedFoldersUploadFilesAsTheyAreWithTheirNames() = runBlocking {
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val open = engine.makeFolder("", "Shared", encrypted = false)
        val bytes = "just a song".toByteArray()
        val node = engine.upload(source("song.mp3", bytes, "audio/mpeg"), open.id)
        assertFalse(node.encrypted)
        assertEquals("song.mp3", channel.documents[node.parts.single()]!!.first)
        assertArrayEquals(bytes, channel.documents[node.parts.single()]!!.second)
        assertFalse("folder names stay private even here", (channel.texts.values + channel.captioned.values).any { "Shared" in it })
        val out = ByteArrayOutputStream(); engine.download(node, out)
        assertArrayEquals(bytes, out.toByteArray())
    }

    /** beta32: songs stream: any byte range reads back right, across 1 MiB segments and across parts. */
    @Test fun streamingReadsAnyRangeAcrossSegmentsAndParts() = runBlocking {
        val channel = FakeChannel()
        // Parts of 1.5 MiB, so parts and segments break in different places.
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), encryptedPart = 3L shl 19)
        val music = engine.makeFolder("", "Music", encrypted = true)
        val song = Random(7).nextBytes(3 * CloudCrypto.SEGMENT + 12_345)
        val node = engine.upload(source("take.wav", song, "audio/wav"), music.id)
        assertTrue(node.parts.size >= 3)
        val reader = engine.reader(node)
        assertEquals(song.size.toLong(), reader.length)
        // Read the whole song in odd-sized steps, like a player does.
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(100_003)
        var at = 0L
        while (true) {
            val n = reader.read(at, buffer, 0, buffer.size)
            if (n < 0) break
            out.write(buffer, 0, n); at += n
        }
        assertArrayEquals(song, out.toByteArray())
        // Jump around (seeking), including the last bytes and just past a segment's end.
        for (position in listOf(0L, CloudCrypto.SEGMENT - 5L, CloudCrypto.SEGMENT.toLong(), 2L * CloudCrypto.SEGMENT + 999, song.size - 10L)) {
            val n = reader.read(position, buffer, 7, 64)
            assertTrue(n > 0)
            assertArrayEquals("at $position", song.copyOfRange(position.toInt(), position.toInt() + n), buffer.copyOfRange(7, 7 + n))
        }
        assertEquals(-1, reader.read(song.size.toLong(), buffer, 0, 10))
    }

    @Test fun oldFolderBackupsMoveToTheTopWithoutLosingAnything() = runBlocking {
        // beta43 (owner): no extra "Folder backups" folder. Old backups move to the top; a same-named folder there
        // takes their contents; a file whose name is taken stays put (so the old folder stays, holding only it).
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val old = engine.makeFolder(CloudIndex.ROOT, dev.nostafobic.qefto.cloud.CameraBackup.FOLDERS)
        val screenshots = engine.makeFolder(old.id, "Screenshots")
        engine.upload(source("a.png", byteArrayOf(1)), screenshots.id)
        val documents = engine.makeFolder(old.id, "Documents")
        engine.upload(source("cv.pdf", byteArrayOf(2)), documents.id)
        engine.upload(source("notes.txt", byteArrayOf(3)), documents.id)
        // The top already has a "Documents" folder (made by hand) with its own notes.txt.
        val mine = engine.makeFolder(CloudIndex.ROOT, "Documents")
        engine.upload(source("notes.txt", byteArrayOf(9)), mine.id)

        dev.nostafobic.qefto.cloud.CameraBackup.flattenOldFolderBackups(engine)

        fun names(parent: String) = engine.index.children(parent).map { it.name }.sorted()
        val top = engine.index.children(CloudIndex.ROOT)
        assertEquals(listOf("Documents", "Folder backups", "Screenshots"), names(CloudIndex.ROOT))
        assertEquals(listOf("a.png"), names(top.first { it.name == "Screenshots" }.id))
        assertEquals(listOf("cv.pdf", "notes.txt"), names(mine.id))
        assertEquals(9.toByte(), engine.index.children(mine.id).first { it.name == "notes.txt" }.let { n ->
            ByteArray(1).also { engine.reader(n).read(0, it, 0, 1) } }[0])
        // Only the clashing notes.txt is left behind, in the old place.
        val left = engine.index.descendants(old.id).mapNotNull { engine.index.get(it) }.filter { !it.folder }.map { it.name }
        assertEquals(listOf("notes.txt"), left)

        // Without clashes the old folder goes entirely.
        val clean = CloudEngine(FakeChannel(), CloudCrypto.randomKey(), temp.newFolder())
        val gone = clean.makeFolder(CloudIndex.ROOT, dev.nostafobic.qefto.cloud.CameraBackup.FOLDERS)
        clean.upload(source("b.jpg", byteArrayOf(4)), clean.makeFolder(gone.id, "Camera").id)
        dev.nostafobic.qefto.cloud.CameraBackup.flattenOldFolderBackups(clean)
        assertEquals(listOf("Camera"), clean.index.children(CloudIndex.ROOT).map { it.name })
        assertNull(clean.index.get(gone.id))
    }

    @Test fun aSongsCoverIsAttachedLaterAsAnEncryptedPreview() = runBlocking {
        // beta43: songs uploaded before QEFTO made song previews get their cover attached afterwards.
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val music = engine.makeFolder(CloudIndex.ROOT, "Music")
        val song = engine.upload(source("track.mp3", Random(5).nextBytes(5000), "audio/mpeg"), music.id)
        assertNull(song.thumb)
        val cover = "JPEG-COVER-BYTES".toByteArray()
        engine.addPreview(song, cover)
        engine.addPreview(song, cover) // asked twice (two rows at once): queued once
        engine.flushPreviews()
        val now = engine.index.get(song.id)!!
        assertNotNull(now.thumb)
        assertArrayEquals(cover, engine.thumbnail(now))
        assertFalse("the cover is stored encrypted", channel.everything.contains("JPEG-COVER-BYTES"))
        // A file that already has a preview keeps it.
        engine.addPreview(now, "OTHER".toByteArray())
        assertFalse(engine.previewsWaiting())
    }

    @Test fun androidsTagReaderGetsExactlyTheBytesItAsksFor() = runBlocking {
        // beta43: the cover reader hands Android's tag reader the song through the streaming reader, any range.
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val bytes = Random(8).nextBytes(2 * CloudCrypto.SEGMENT + 999)
        val node = engine.upload(source("long.flac", bytes, "audio/flac"), engine.makeFolder(CloudIndex.ROOT, "Music").id)
        val media = dev.nostafobic.qefto.cloud.CloudMediaSource(engine.reader(node, ahead = 0), System.currentTimeMillis() + 60_000)
        assertEquals(bytes.size.toLong(), media.size)
        for (at in listOf(0L, 10L, CloudCrypto.SEGMENT - 5L, 2L * CloudCrypto.SEGMENT + 900)) {
            val want = minOf(4096, bytes.size - at.toInt())
            val buffer = ByteArray(4096)
            assertEquals("read at $at", want, media.readAt(at, buffer, 0, 4096))
            assertArrayEquals(bytes.copyOfRange(at.toInt(), at.toInt() + want), buffer.copyOf(want))
        }
        assertEquals(-1, media.readAt(bytes.size.toLong(), ByteArray(10), 0, 10))
        assertNull(media.failed)
        // Past its time limit it stops and says so (the song isn't then taken for one without a cover).
        val late = dev.nostafobic.qefto.cloud.CloudMediaSource(engine.reader(node, ahead = 0), System.currentTimeMillis() - 1)
        assertEquals(-1, late.readAt(0, ByteArray(10), 0, 10))
        assertNotNull(late.failed)
    }

    @Test fun streamingPlainFilesAndTinyOnes() = runBlocking {
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val open = engine.makeFolder("", "Shared", encrypted = false)
        val song = Random(3).nextBytes(CloudCrypto.SEGMENT + 777)
        val plain = engine.reader(engine.upload(source("a.mp3", song, "audio/mpeg"), open.id))
        val buffer = ByteArray(200)
        assertEquals(200, plain.read(CloudCrypto.SEGMENT - 100L, buffer, 0, 200).let { first ->
            // A read stops at the segment's end; the rest comes with the next read.
            first + plain.read(CloudCrypto.SEGMENT - 100L + first, buffer, first, 200 - first)
        })
        assertArrayEquals(song.copyOfRange(CloudCrypto.SEGMENT - 100, CloudCrypto.SEGMENT + 100), buffer)
        val tiny = engine.reader(engine.upload(source("t.mp3", byteArrayOf(1, 2, 3), "audio/mpeg"), engine.makeFolder("", "Locked").id))
        assertEquals(3, tiny.read(0, buffer, 0, 50))
        assertArrayEquals(byteArrayOf(1, 2, 3), buffer.copyOfRange(0, 3))
        // A changed byte in the channel is caught, not played.
        val locked = engine.upload(source("x.mp3", song, "audio/mpeg"), engine.makeFolder("", "Locked 2").id)
        val (name, bytes) = channel.documents[locked.parts.first()]!!
        bytes[100] = (bytes[100] + 1).toByte()
        channel.documents[locked.parts.first()] = name to bytes
        assertTrue(runCatching { engine.reader(locked).read(0, buffer, 0, 10) }.exceptionOrNull() is CloudLockedException)
    }

    @Test fun aSecondPhoneSeesTheSameTreeAndDeletesReachTelegram() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val phoneA = CloudEngine(channel, master, temp.newFolder())
        val docs = phoneA.makeFolder("", "Docs")
        val file = phoneA.upload(source("a.pdf", ByteArray(5000) { it.toByte() }), docs.id)
        phoneA.rename(file.id, "contract.pdf")
        val phoneB = CloudEngine(channel, master, temp.newFolder())
        assertTrue(phoneB.sync())
        assertEquals(listOf("contract.pdf"), phoneB.index.children(docs.id).map { it.name })
        val out = ByteArrayOutputStream(); phoneB.download(phoneB.index.get(file.id)!!, out)
        assertEquals(5000, out.size())
        // A phone with the wrong key sees nothing.
        val stranger = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        stranger.sync(); assertEquals(0, stranger.index.size)
        // Deleting the folder removes the file's bytes from the channel.
        phoneB.delete(docs.id)
        assertTrue(channel.documents.isEmpty())
        phoneA.sync()
        assertEquals(0, phoneA.index.size)
    }

    @Test fun aFailedUploadLeavesNoOrphanedPartsAndNoEntry() = runBlocking {
        val channel = FakeChannel().apply { failAfterParts = 2 }
        // rc15: without a journal and without retries, a failed upload cleans up as before (Rc15Test has the rest).
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), encryptedPart = 1L shl 20, retry = dev.nostafobic.qefto.cloud.UploadRetry.NONE)
        val big = Random(3).nextBytes(4 * CloudCrypto.SEGMENT)
        val error = runCatching { engine.upload(source("big.bin", big), "") }.exceptionOrNull()
        assertTrue(error is CloudTransferException)
        assertTrue("parts already sent were deleted again", channel.documents.isEmpty())
        assertEquals(0, engine.index.size)
        assertTrue("temporary parts were cleaned up", temp.root.walk().none { it.isFile })
    }

    @Test fun aChangedDownloadIsRejected() = runBlocking {
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val open = engine.makeFolder("", "Plain", encrypted = false)
        val node = engine.upload(source("note.txt", "original".toByteArray()), open.id)
        channel.documents[node.parts.single()] = "note.txt" to "replaced".toByteArray()
        val error = runCatching { engine.download(node, ByteArrayOutputStream()) }.exceptionOrNull()
        assertTrue("SHA-256 check catches a swapped file", error is CloudTransferException)
    }

    @Test fun theSafeAndTheCloudShareAChannelButNotTheirContents() = runBlocking {
        val channel = FakeChannel()
        val cloudKey = CloudCrypto.randomKey()
        val created = Keychain.create("safe phrase here".toCharArray(), quick, purpose = Keychain.SAFE_PURPOSE)
        channel.sendText(CloudMessages.keychain(created.keychain, safe = true))
        val cloud = CloudEngine(channel, cloudKey, temp.newFolder())
        val safe = CloudEngine(channel, created.masterKey, temp.newFolder(), safe = true)
        cloud.makeFolder("", "Holidays")
        // The Safe ignores a request for an unencrypted folder: everything in it is encrypted.
        val folder = safe.makeFolder("", "Passport scans", encrypted = false)
        assertTrue(folder.encrypted)
        val doc = safe.upload(source("passport.pdf", "MRZ<<<SECRET".toByteArray(), "application/pdf"), folder.id)
        assertTrue(doc.encrypted)
        // Each space reads only its own log, and the main cloud's sync hands over the Safe's keychain.
        var spotted: Keychain? = null
        val fresh = CloudEngine(channel, cloudKey, temp.newFolder()).apply { onOtherText = { _, t -> CloudMessages.readKeychain(t, safe = true)?.let { spotted = it } } }
        fresh.sync()
        assertEquals(listOf("Holidays"), fresh.index.all().map { it.name })
        assertEquals(created.keychain, spotted)
        assertArrayEquals(created.masterKey, spotted!!.unlock("safe phrase here".toCharArray()))
        val reopened = CloudEngine(channel, created.masterKey, temp.newFolder(), safe = true)
        reopened.sync()
        assertEquals(setOf("Passport scans", "passport.pdf"), reopened.index.all().map { it.name }.toSet())
        // The cloud's key can't read the Safe's log, and the Safe's keychain isn't the cloud's.
        val withCloudKey = CloudEngine(channel, cloudKey, temp.newFolder(), safe = true)
        withCloudKey.sync()
        assertEquals(0, withCloudKey.index.size)
        assertNull(channel.texts.values.firstNotNullOfOrNull { CloudMessages.readKeychain(it) })
        val all = channel.everything
        for (leak in listOf("Passport", "passport.pdf", "SECRET")) assertFalse("'$leak' leaked", all.contains(leak))
    }

    @Test fun cameraBackupRemembersItemsAcrossPhonesAndPicksTheRightFolders() = runBlocking {
        val camera = dev.nostafobic.qefto.cloud.CameraBackup
        assertTrue(camera.inScope("DCIM/Camera/", dev.nostafobic.qefto.cloud.CameraBackup.Scope.Camera))
        assertFalse(camera.inScope("Pictures/Screenshots/", dev.nostafobic.qefto.cloud.CameraBackup.Scope.Camera))
        assertTrue(camera.inScope("Pictures/Screenshots/", dev.nostafobic.qefto.cloud.CameraBackup.Scope.CameraAndScreenshots))
        assertFalse(camera.inScope("Download/", dev.nostafobic.qefto.cloud.CameraBackup.Scope.CameraAndScreenshots))
        assertTrue(camera.inScope("Download/", dev.nostafobic.qefto.cloud.CameraBackup.Scope.Everything))
        assertEquals("2023-11", camera.month(java.util.GregorianCalendar(2023, 10, 14, 12, 0).timeInMillis))
        val key = camera.key("IMG_0001.jpg", 2_345_678, 1_700_000_000_000)
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val phone = CloudEngine(channel, master, temp.newFolder())
        val roll = phone.makeFolder("", camera.FOLDER)
        val bytes = Random(9).nextBytes(4000)
        phone.upload(CloudSource("IMG_0001.jpg", bytes.size.toLong(), "image/jpeg", 0, { ByteArrayInputStream(bytes) }, source = key), roll.id)
        assertTrue(key in phone.index.sources())
        val other = CloudEngine(channel, master, temp.newFolder()).apply { sync() }
        assertTrue("another phone knows it's already backed up", key in other.index.sources())
        assertFalse("the key travels only inside the encrypted log", channel.everything.contains("IMG_0001"))
    }

    /** Opening the cloud when Telegram doesn't hand over the key message (beta13: "couldn't read your cloud's key" on every other start). */
    @Test fun theSavedKeyOpensTheCloudWhenTelegramDoesNotAnswer() {
        val key = Keychain.create("correct horse battery".toCharArray(), quick).keychain
        val other = Keychain.create("another passphrase".toCharArray(), quick).keychain
        // Telegram answered: unchanged key opens, a changed one asks, an empty channel starts a new cloud.
        assertEquals(KeyStep.Open, keyStep(key, key, hasStoredKey = true, storedForThisChannel = true, emptyChannel = false))
        assertEquals(KeyStep.Unlock, keyStep(key, other, hasStoredKey = true, storedForThisChannel = true, emptyChannel = false))
        assertEquals(KeyStep.Unlock, keyStep(key, null, hasStoredKey = false, storedForThisChannel = false, emptyChannel = false))
        // Telegram didn't answer: this phone's saved key for the same channel opens it.
        assertEquals(KeyStep.Open, keyStep(null, key, hasStoredKey = true, storedForThisChannel = true, emptyChannel = false))
        // ...but never a key saved for another channel, and never a new key for a channel that has messages.
        assertEquals(KeyStep.CantRead, keyStep(null, key, hasStoredKey = true, storedForThisChannel = false, emptyChannel = false))
        assertEquals(KeyStep.CantRead, keyStep(null, null, hasStoredKey = false, storedForThisChannel = false, emptyChannel = false))
        assertEquals(KeyStep.NewPassphrase, keyStep(null, null, hasStoredKey = false, storedForThisChannel = false, emptyChannel = true))
    }

    // --- Fewer messages per upload (beta14, N-49) -------------------------------------------------

    @Test fun aFileCostsOneMessageAndPreviewsShareAPack() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val engine = CloudEngine(channel, master, temp.newFolder())
        val roll = engine.makeFolder("", "Camera")
        val before = channel.sends
        val bytes = (1..12).map { Random(it).nextBytes(3000 + it) }
        val photos = bytes.mapIndexed { i, b -> engine.upload(source("IMG_${i + 1}.jpg", b, "image/jpeg", thumb = "preview ${i + 1}".toByteArray()), roll.id) }
        // Twelve files are twelve messages; the first ten previews went out together as one pack.
        assertEquals(12 + 1, channel.sends - before)
        engine.flushPreviews()
        assertEquals(12 + 2, channel.sends - before)
        assertEquals("only the folder's entry is a text message", 1, channel.texts.size)
        photos.forEachIndexed { i, p -> assertEquals("preview ${i + 1}", String(engine.thumbnail(engine.index.get(p.id)!!)!!)) }
        // Another phone sees every file, with its parts and preview.
        val other = CloudEngine(channel, master, temp.newFolder())
        assertTrue(other.sync())
        assertEquals(12, other.index.children(roll.id).size)
        photos.forEachIndexed { i, p ->
            val node = other.index.get(p.id)!!
            assertEquals(p.parts, node.parts)
            assertEquals("preview ${i + 1}", String(other.thumbnail(node)!!))
            val out = ByteArrayOutputStream(); other.download(node, out)
            assertArrayEquals(bytes[i], out.toByteArray())
        }
        for (leak in listOf("IMG_", "preview", "Camera")) assertFalse("'$leak' leaked", channel.everything.contains(leak))
    }

    @Test fun aLargeFileRecordsAllItsPartsInTheLastPartsCaption() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val engine = CloudEngine(channel, master, temp.newFolder(), encryptedPart = 1L shl 20)
        val big = Random(5).nextBytes(2 * CloudCrypto.SEGMENT + 12345)
        val node = engine.upload(source("film.mkv", big), "")
        assertTrue(node.parts.size >= 2)
        assertEquals("one caption, on the last part", listOf(node.parts.last()), channel.captioned.keys.toList())
        assertTrue("no text message for the upload", channel.texts.isEmpty())
        val other = CloudEngine(channel, master, temp.newFolder()).apply { sync() }
        val out = ByteArrayOutputStream(); other.download(other.index.get(node.id)!!, out)
        assertArrayEquals(big, out.toByteArray())
        // A plain file that ends exactly at the part size: its second part is still known to be the last.
        val plain = FakeChannel(maxPart = 1000)
        val open = CloudEngine(plain, master, temp.newFolder())
        val folder = open.makeFolder("", "Open", encrypted = false)
        val exact = Random(6).nextBytes(2000)
        val split = open.upload(source("exact.bin", exact), folder.id)
        assertEquals(2, split.parts.size)
        assertEquals(listOf(split.parts.last()), plain.captioned.keys.toList())
        val reader = CloudEngine(plain, master, temp.newFolder()).apply { sync() }
        val back = ByteArrayOutputStream(); reader.download(reader.index.get(split.id)!!, back)
        assertArrayEquals(exact, back.toByteArray())
    }

    @Test fun entriesTooLongForACaptionGoAsTheirOwnMessage() = runBlocking {
        for (limit in listOf(300, 0)) {
            val channel = FakeChannel(captions = limit)
            val master = CloudCrypto.randomKey()
            val engine = CloudEngine(channel, master, temp.newFolder())
            val node = engine.upload(source("a very long name ".repeat(12) + ".pdf", "contents".toByteArray(), thumb = "pv".toByteArray()), "")
            engine.flushPreviews()
            assertTrue("limit $limit: the entry is a text message", channel.texts.isNotEmpty())
            val other = CloudEngine(channel, master, temp.newFolder()).apply { sync() }
            val seen = other.index.get(node.id)!!
            assertEquals("pv", String(other.thumbnail(seen)!!))
            val out = ByteArrayOutputStream(); other.download(seen, out)
            assertEquals("contents", String(out.toByteArray()))
        }
    }

    @Test fun deletingKeepsASharedPackUntilItsLastFileGoes() = runBlocking {
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val files = (1..3).map { engine.upload(source("p$it.jpg", Random(it).nextBytes(500), "image/jpeg", thumb = "t$it".toByteArray()), "") }
        engine.flushPreviews()
        val pack = engine.index.get(files[0].id)!!.thumb!!
        assertTrue(files.all { engine.index.get(it.id)!!.thumb == pack })
        engine.delete(files[0].id)
        assertTrue("still used by two files", pack in channel.documents)
        assertEquals("t2", String(engine.thumbnail(engine.index.get(files[1].id)!!)!!))
        engine.delete(files[1].id); engine.delete(files[2].id)
        assertTrue("the pack went with the last file", channel.documents.isEmpty())
    }

    @Test fun filesSavedTheOldWayStillOpen() = runBlocking {
        // Before beta14: the file, its preview and its entry were three messages.
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val key = CloudCrypto.randomKey()
        fun sealed(bytes: ByteArray) = ByteArrayOutputStream().also { CloudCrypto.encrypt(key, ByteArrayInputStream(bytes), it) }.toByteArray()
        val content = "old file".toByteArray()
        val file = temp.newFile("a.prsm").apply { writeBytes(sealed(content)) }
        val preview = temp.newFile("b.prsm").apply { writeBytes(sealed("old preview".toByteArray())) }
        val part = channel.sendFile(file) {}
        val thumb = channel.sendFile(preview) {}
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
        channel.sendText(CloudMessages.op(master, CloudOp.AddFile("old1", "", "old.txt", content.size.toLong(), "text/plain", 0, sha, true, key, listOf(part), thumb)))
        val engine = CloudEngine(channel, master, temp.newFolder()).apply { sync() }
        val node = engine.index.get("old1")!!
        assertEquals("old preview", String(engine.thumbnail(node)!!))
        val out = ByteArrayOutputStream(); engine.download(node, out)
        assertArrayEquals(content, out.toByteArray())
    }

    @Test fun theGapStartsShortAndGrowsWhenTelegramAsksToWait() {
        TelegramLimits.reset()
        try {
            assertEquals(1_500L, TelegramLimits.gapMs)
            // Doubles, at least 2.5 s, at most 10 s.
            TelegramLimits.slowDown(); assertEquals(3_000L, TelegramLimits.gapMs)
            TelegramLimits.slowDown(); assertEquals(6_000L, TelegramLimits.gapMs)
            TelegramLimits.slowDown(); assertEquals(10_000L, TelegramLimits.gapMs)
            repeat(TelegramLimits.CALM_RUN) { TelegramLimits.sent() }
            assertEquals("a calm run speeds up a little", 8_000L, TelegramLimits.gapMs)
            repeat(TelegramLimits.CALM_RUN * 30) { TelegramLimits.sent() }
            assertEquals("never below the start", 1_500L, TelegramLimits.gapMs)
        } finally { TelegramLimits.reset() }
    }

    /** Which channel opens at start (beta15): never a second channel because the first was out of reach. */
    @Test fun aSecondChannelIsMadeOnlyWhenThereCertainlyIsNone() {
        assertEquals(ChannelChoice.Use(-1001), channelChoice(ChannelSearch.Found(-1001), previous = -1002, hasKey = true))
        // Telegram couldn't be asked (offline, still connecting): the channel this phone used, if it holds its key.
        assertEquals(ChannelChoice.Use(-1002), channelChoice(ChannelSearch.Unsure, previous = -1002, hasKey = true))
        assertEquals(ChannelChoice.CantReach, channelChoice(ChannelSearch.Unsure, previous = -1002, hasKey = false))
        assertEquals(ChannelChoice.CantReach, channelChoice(ChannelSearch.Unsure, previous = null, hasKey = false))
        // Only a certain "none" makes a new one.
        assertEquals(ChannelChoice.Create, channelChoice(ChannelSearch.None, previous = null, hasKey = false))
    }

    /** beta16: a file listed on another phone always has its parts ("Telegram says: Not found" on download). */
    @Test fun anUploadThatFailsAfterItsEntryWentOutIsTakenBack() = runBlocking {
        val channel = FakeChannel().apply { loseCaptionedReply = true }
        val master = CloudCrypto.randomKey()
        // rc15: without retries (with them, the part is sent again and the file recorded: Rc15Test).
        val engine = CloudEngine(channel, master, temp.newFolder(), encryptedPart = 1L shl 20, retry = dev.nostafobic.qefto.cloud.UploadRetry.NONE)
        val error = runCatching { engine.upload(source("AdAway.apk", Random(8).nextBytes(2 * CloudCrypto.SEGMENT + 99)), "") }.exceptionOrNull()
        assertTrue(error is CloudTransferException)
        assertEquals("nothing listed here", 0, engine.index.size)
        // The entry reached the channel with the last part, but its earlier parts were deleted: a Remove takes it back.
        val other = CloudEngine(channel, master, temp.newFolder()).apply { sync() }
        assertEquals("nothing listed on another phone either", 0, other.index.size)
    }

    /** beta17: the ids from the owner's log were temporary ones, given while a message is still sending. */
    @Test fun temporaryMessageIdsAreRecognised() {
        for (id in listOf(217055233L, 219152385L, 220200961L)) assertTrue("$id is temporary", unsentMessageId(id))
        assertFalse(unsentMessageId(208L shl 20))
        assertFalse(unsentMessageId(0))
    }

    @Test fun aListSavedWithATemporaryIdIsReadAgainFromTheChannel() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val phone = CloudEngine(channel, master, temp.newFolder())
        val bytes = Random(11).nextBytes(4000)
        val uploaded = phone.upload(source("02-Door-Logo.jpg", bytes, "image/jpeg"), "")
        // What beta14-16 did: read the entry from the message while it was still sending, under its temporary id.
        val (sentId, caption) = channel.captioned.entries.single().toPair()
        val wrong = CloudIndex().apply { apply(CloudMessages.readOp(master, caption)!!, sentId + 777) }
        val broken = CloudEngine(channel, master, temp.newFolder(), index = wrong)
        assertEquals(listOf(sentId + 777), broken.index.get(uploaded.id)!!.parts)
        assertTrue(broken.index.hasUnsentIds { it == sentId + 777 })
        assertFalse(phone.index.hasUnsentIds { it == sentId + 777 })
        // Reading it again from the channel puts the file where it really is.
        broken.rebuild()
        assertEquals(listOf(sentId), broken.index.get(uploaded.id)!!.parts)
        val out = ByteArrayOutputStream(); broken.download(broken.index.get(uploaded.id)!!, out)
        assertArrayEquals(bytes, out.toByteArray())
    }

    /** beta18: the same file, by content, is found anywhere in the space; only same-size files are ever read again. */
    @Test fun theSameFileIsFoundByItsContent() = runBlocking {
        val channel = FakeChannel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val photos = engine.makeFolder("", "Photos")
        val bytes = Random(12).nextBytes(5000)
        val there = engine.upload(source("IMG_0001.jpg", bytes, "image/jpeg"), photos.id)
        // Same content under another name, for another folder: found.
        assertEquals(there.id, engine.sameContent(bytes.size.toLong()) { ByteArrayInputStream(bytes) }?.id)
        // Same size, different content: not the same file.
        assertNull(engine.sameContent(bytes.size.toLong()) { ByteArrayInputStream(Random(13).nextBytes(5000)) })
        // No file of that size: the local file isn't read at all.
        var opened = false
        assertNull(engine.sameContent(1234) { opened = true; ByteArrayInputStream(ByteArray(1234)) })
        assertFalse(opened)
        assertNull("unknown size: no check", engine.sameContent(-1) { ByteArrayInputStream(bytes) })
    }

    /** beta19: deleting a locked Safe removes the Safe's messages and nothing of the main cloud. */
    @Test fun deletingTheSafeRemovesOnlyTheSafe() = runBlocking {
        val channel = FakeChannel()
        val cloudKey = CloudCrypto.randomKey()
        val created = Keychain.create("123456".toCharArray(), quick, purpose = Keychain.SAFE_PURPOSE)
        channel.sendText(CloudMessages.keychain(created.keychain, safe = true))
        val cloud = CloudEngine(channel, cloudKey, temp.newFolder(), encryptedPart = 1L shl 20)
        val safe = CloudEngine(channel, created.masterKey, temp.newFolder(), safe = true)
        // The main cloud: a folder, a file with a preview, a file in parts, and a file saved the old way (three messages).
        val docs = cloud.makeFolder("", "Docs")
        val small = Random(1).nextBytes(3000)
        val big = Random(2).nextBytes(2 * CloudCrypto.SEGMENT + 5)
        val a = cloud.upload(source("a.pdf", small, thumb = "preview a".toByteArray()), docs.id)
        val b = cloud.upload(source("b.mkv", big), docs.id)
        cloud.flushPreviews()
        val key = CloudCrypto.randomKey()
        fun sealed(bytes: ByteArray) = ByteArrayOutputStream().also { CloudCrypto.encrypt(key, ByteArrayInputStream(bytes), it) }.toByteArray()
        val oldPart = channel.sendFile(temp.newFile("o.prsm").apply { writeBytes(sealed("old main".toByteArray())) }) {}
        val oldThumb = channel.sendFile(temp.newFile("t.prsm").apply { writeBytes(sealed("old thumb".toByteArray())) }) {}
        val oldSha = java.security.MessageDigest.getInstance("SHA-256").digest("old main".toByteArray()).joinToString("") { "%02x".format(it) }
        channel.sendText(CloudMessages.op(cloudKey, CloudOp.AddFile("old", docs.id, "old.txt", 8, "text/plain", 0, oldSha, true, key, listOf(oldPart), oldThumb)))
        // The Safe: a file with a preview (new way), and one saved the old way (a part and a text entry).
        safe.upload(source("passport.pdf", Random(3).nextBytes(4000), thumb = "safe preview".toByteArray()), "")
        safe.flushPreviews()
        val safeOldPart = channel.sendFile(temp.newFile("s.prsm").apply { writeBytes(Random(4).nextBytes(500)) }) {}
        channel.sendText(CloudMessages.op(created.masterKey, CloudOp.AddFile("sold", "", "id.jpg", 500, "image/jpeg", 0, "", true, key, listOf(safeOldPart)), safe = true))

        val later = System.currentTimeMillis() + 3_600_000
        // Sent just now, an unlabelled file could be an upload still under way elsewhere: left alone.
        assertFalse(safeOldPart in cloud.safeMessages(channel.messages(), System.currentTimeMillis()))
        // A main entry that can't be read: only the certain Safe messages are chosen.
        val junk = channel.sendText(CloudMessages.OP + "not-readable")
        assertFalse(safeOldPart in cloud.safeMessages(channel.messages(), later))
        channel.delete(listOf(junk))

        channel.delete(cloud.safeMessages(channel.messages(), later))
        // Nothing of the Safe is left: no keychain, no entries, no files.
        assertNull(channel.texts.values.firstNotNullOfOrNull { CloudMessages.readKeychain(it, safe = true) })
        assertTrue((channel.texts.values + channel.captioned.values).none { it.startsWith(CloudMessages.SAFE_OP) })
        assertFalse(safeOldPart in channel.documents)
        assertEquals(0, CloudEngine(channel, created.masterKey, temp.newFolder(), safe = true).apply { sync() }.index.size)
        // The main cloud is whole: every file downloads, previews still open, on a fresh phone too.
        val fresh = CloudEngine(channel, cloudKey, temp.newFolder()).apply { sync() }
        assertEquals(setOf("Docs", "a.pdf", "b.mkv", "old.txt"), fresh.index.all().map { it.name }.toSet())
        for ((node, bytes) in listOf(a to small, b to big, fresh.index.get("old")!! to "old main".toByteArray())) {
            val out = ByteArrayOutputStream(); fresh.download(fresh.index.get(node.id)!!, out)
            assertArrayEquals(bytes, out.toByteArray())
        }
        assertEquals("preview a", String(fresh.thumbnail(fresh.index.get(a.id)!!)!!))
        assertEquals("old thumb", String(fresh.thumbnail(fresh.index.get("old")!!)!!))
    }

    /** beta19: other phones hear that the Safe was deleted, through the main log; older entries mean nothing to the tree. */
    @Test fun otherPhonesHearThatTheSafeWasDeleted() = runBlocking {
        val channel = FakeChannel()
        val key = CloudCrypto.randomKey()
        val phoneA = CloudEngine(channel, key, temp.newFolder())
        val heard = mutableListOf<String>()
        val phoneB = CloudEngine(channel, key, temp.newFolder()).apply { onSafeReset = { heard += it } }
        phoneB.sync()
        val id = phoneA.resetSafe()
        assertFalse("the tree doesn't change", phoneB.sync())
        assertEquals(listOf(id), heard)
    }

    // --- beta72: tidying the log (N-163) ------------------------------------------------------------

    /** Everything a tree holds, in a fixed order, to compare two phones. */
    private fun treeOf(engine: CloudEngine) = engine.index.all().map { listOf(it.id, it.parent, it.name, it.folder, it.encrypted, it.size, it.parts, it.thumb, it.sha256) }
        .sortedBy { it[0] as String }

    /** A phone's busy history: folders, renames, moves, uploads (one with its entry as a text message) and deletions. */
    private suspend fun history(engine: CloudEngine): Map<String, ByteArray> {
        val docs = engine.makeFolder("", "Docs")
        val photos = engine.makeFolder("", "Photos")
        val trip = engine.makeFolder(photos.id, "Trip")
        engine.rename(trip.id, "Rome 2026")
        val a = Random(11).nextBytes(4000)
        val b = Random(12).nextBytes(700)
        val fa = engine.upload(source("a.pdf", a, thumb = "pa".toByteArray()), docs.id)
        val fb = engine.upload(source("b.jpg", b, "image/jpeg"), trip.id)
        engine.flushPreviews()
        engine.move(fb.id, docs.id)
        val gone = engine.makeFolder("", "Old")
        engine.upload(source("old.txt", "bye".toByteArray()), gone.id)
        engine.delete(gone.id)
        repeat(5) { engine.makeFolder(docs.id, "Note $it") }
        engine.rename(fa.id, "contract.pdf")
        return mapOf(fa.id to a, fb.id to b)
    }

    @Test fun aTidyReplacesOldEntriesWithOneCheckpointAndLosesNothing() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val phoneA = CloudEngine(channel, master, temp.newFolder())
        val files = history(phoneA)
        val before = treeOf(phoneA)
        val documents = channel.documents.keys.toSet()
        val plainBefore = channel.texts.size
        // Fewer than the minimum: nothing happens.
        assertNull(phoneA.compact(minimum = plainBefore + 1))
        assertEquals(plainBefore, channel.texts.size)

        val tidy = phoneA.compact(minimum = 1)!!
        assertEquals(plainBefore, tidy.removed)
        // Every plain entry is gone; every file and preview is still there, plus one checkpoint document.
        assertTrue(channel.texts.isEmpty())
        assertEquals(documents + tidy.checkpoint, channel.documents.keys.toSet())
        // The checkpoint shows nothing readable: its caption and its document are sealed.
        assertFalse(channel.everything.contains("contract.pdf"))
        assertEquals(before, treeOf(phoneA))
        assertFalse("the phone that tidied has nothing new to read", phoneA.sync())

        // A new phone reads the same tree from the checkpoint and downloads the files.
        val phoneB = CloudEngine(channel, master, temp.newFolder())
        assertTrue(phoneB.sync())
        assertEquals(before, treeOf(phoneB))
        for ((id, bytes) in files) {
            val out = ByteArrayOutputStream(); phoneB.download(phoneB.index.get(id)!!, out)
            assertArrayEquals(bytes, out.toByteArray())
        }
        assertEquals("pa", String(phoneB.thumbnail(phoneB.index.get(files.keys.first())!!)!!))
        // Later changes still reach everyone, and a second tidy replaces the first checkpoint.
        val later = phoneB.makeFolder("", "Later")
        phoneA.sync()
        assertEquals("Later", phoneA.index.get(later.id)!!.name)
        val second = phoneA.compact(minimum = 1)!!
        assertEquals(2, second.removed)
        assertFalse(tidy.checkpoint in channel.documents)
        assertEquals(treeOf(phoneA), treeOf(CloudEngine(channel, master, temp.newFolder()).apply { sync() }))
    }

    @Test fun aPhoneThatMissedEntriesATidyDeletedTakesTheCheckpoint() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val phoneA = CloudEngine(channel, master, temp.newFolder())
        val phoneB = CloudEngine(channel, master, temp.newFolder())
        val docs = phoneA.makeFolder("", "Docs")
        phoneB.sync()
        // phoneB is away while phoneA changes things and tidies them away.
        phoneA.rename(docs.id, "Papers")
        val inside = phoneA.makeFolder(docs.id, "Taxes")
        phoneA.compact(minimum = 1)!!
        val after = phoneA.makeFolder("", "After")
        assertTrue(phoneB.sync())
        assertEquals("Papers", phoneB.index.get(docs.id)!!.name)
        assertEquals(docs.id, phoneB.index.get(inside.id)!!.parent)
        assertEquals("After", phoneB.index.get(after.id)!!.name)
        assertEquals(treeOf(phoneA), treeOf(phoneB))
    }

    @Test fun twoPhonesTidyingInTurnKeepEveryChange() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val phoneA = CloudEngine(channel, master, temp.newFolder())
        val phoneB = CloudEngine(channel, master, temp.newFolder())
        phoneA.makeFolder("", "One")
        phoneA.makeFolder("", "Two")
        phoneB.sync()
        // phoneB makes a change phoneA hasn't read, and tidies first; phoneA, behind, then has nothing of its own to tidy.
        val three = phoneB.makeFolder("", "Three")
        phoneB.compact(minimum = 1)!!
        assertNull(phoneA.compact(minimum = 1))
        // phoneA reads phoneB's checkpoint (it covers more than phoneA had) and sees the change.
        phoneA.sync()
        assertEquals("Three", phoneA.index.get(three.id)!!.name)
        // phoneA changes and tidies too; a new phone takes the checkpoint that covers the most.
        val four = phoneA.makeFolder("", "Four")
        phoneA.compact(minimum = 1)!!
        val fresh = CloudEngine(channel, master, temp.newFolder()).apply { sync() }
        assertEquals(setOf("One", "Two", "Three", "Four"), fresh.index.all().map { it.name }.toSet())
        assertEquals(four.id, fresh.index.get(four.id)!!.id)
    }

    @Test fun aDamagedCheckpointDeletesNothing() = runBlocking {
        val channel = FakeChannel()
        val master = CloudCrypto.randomKey()
        val phone = CloudEngine(channel, master, temp.newFolder())
        history(phone)
        val texts = channel.texts.toMap()
        val documents = channel.documents.keys.toSet()
        channel.damageNextDocument = true
        assertNull(phone.compact(minimum = 1))
        assertEquals(texts, channel.texts.toMap())
        assertEquals("the damaged checkpoint is taken back", documents, channel.documents.keys.toSet())
        assertEquals(treeOf(phone), treeOf(CloudEngine(channel, master, temp.newFolder()).apply { sync() }))
    }

    @Test fun anAccountWithoutCaptionsIsNotTidied() = runBlocking {
        val channel = FakeChannel(captions = 0)
        val phone = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        repeat(3) { phone.makeFolder("", "F$it") }
        assertNull(phone.compact(minimum = 1))
        assertEquals(3, channel.texts.size)
    }

    @Test fun eachSpaceTidiesOnlyItsOwnEntries() = runBlocking {
        val channel = FakeChannel()
        val cloud = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val safeKey = CloudCrypto.randomKey()
        val safe = CloudEngine(channel, safeKey, temp.newFolder(), safe = true)
        cloud.makeFolder("", "Main")
        safe.makeFolder("", "Private")
        safe.rename(safe.index.all().first().id, "Private 2")
        cloud.compact(minimum = 1)!!
        assertEquals(2, channel.texts.values.count { it.startsWith(CloudMessages.SAFE_OP) })
        safe.compact(minimum = 1)!!
        assertTrue(channel.texts.isEmpty())
        assertEquals(listOf("Private 2"), CloudEngine(channel, safeKey, temp.newFolder(), safe = true).apply { sync() }.index.all().map { it.name })
    }

    /** Deleting the Safe after a tidy: main files whose entries the checkpoint replaced aren't mistaken for the Safe's. */
    @Test fun deletingTheSafeAfterATidyKeepsTheMainCloud() = runBlocking {
        val channel = FakeChannel()
        val cloudKey = CloudCrypto.randomKey()
        val cloud = CloudEngine(channel, cloudKey, temp.newFolder())
        val docs = cloud.makeFolder("", "Docs")
        val key = CloudCrypto.randomKey()
        fun sealed(bytes: ByteArray) = ByteArrayOutputStream().also { CloudCrypto.encrypt(key, ByteArrayInputStream(bytes), it) }.toByteArray()
        // A main file saved the old way: unlabelled part and preview, and its entry as its own text message.
        val oldPart = channel.sendFile(temp.newFile("o.prsm").apply { writeBytes(sealed("old main".toByteArray())) }) {}
        val oldThumb = channel.sendFile(temp.newFile("t.prsm").apply { writeBytes(sealed("old thumb".toByteArray())) }) {}
        val oldSha = java.security.MessageDigest.getInstance("SHA-256").digest("old main".toByteArray()).joinToString("") { "%02x".format(it) }
        channel.sendText(CloudMessages.op(cloudKey, CloudOp.AddFile("old", docs.id, "old.txt", 8, "text/plain", 0, oldSha, true, key, listOf(oldPart), oldThumb)))
        cloud.sync()
        cloud.compact(minimum = 1)!!
        val chosen = cloud.safeMessages(channel.messages(), System.currentTimeMillis() + 3_600_000)
        assertFalse(oldPart in chosen)
        assertFalse(oldThumb in chosen)
    }
}
