package dev.nostafobic.prism

import dev.nostafobic.prism.cloud.CloudBackend
import dev.nostafobic.prism.cloud.CloudCrypto
import dev.nostafobic.prism.cloud.CloudEngine
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudLockedException
import dev.nostafobic.prism.cloud.CloudMessages
import dev.nostafobic.prism.cloud.CloudOp
import dev.nostafobic.prism.cloud.CloudSource
import dev.nostafobic.prism.cloud.CloudTransferException
import dev.nostafobic.prism.cloud.Keychain
import dev.nostafobic.prism.cloud.KeyStep
import dev.nostafobic.prism.cloud.keyStep
import dev.nostafobic.prism.cloud.RecoveryKey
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

/** PRISM Cloud (N-31): the encryption, the folder log, and uploads/downloads against an in-memory Telegram. */
class CloudTest {
    @get:Rule val temp = TemporaryFolder()

    /** Fast Argon2 settings for tests; the app uses 64 MiB × 3. */
    private val quick = CloudCrypto.Kdf(memoryKiB = 8 * 1024, iterations = 1)

    /** A channel in memory: texts and documents keyed by increasing message ids. */
    private class FakeChannel(override val maxPart: Long = 1L shl 30) : CloudBackend {
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, Pair<String, ByteArray>>()
        var pinnedId: Long? = null
        var failAfterParts = Int.MAX_VALUE
        var fetched = 0
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, progress: (Long) -> Unit): Long {
            if (documents.size >= failAfterParts) throw java.io.IOException("Network went away.")
            progress(file.length())
            return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.name to file.readBytes() } }
        }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            val (name, bytes) = documents[id] ?: throw CloudTransferException("missing")
            fetched++
            return File.createTempFile("prism-dl", "-" + name).apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { texts.filterKeys { it > after }.toList() }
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
        fails(ByteArray(10))                                                             // not a PRISM file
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
        val node = engine.upload(source("plan.txt", secret, "text/plain", thumb = "tiny-preview".toByteArray()), photos.id)
        assertTrue(node.encrypted)
        assertEquals(3, node.parts.size)
        assertNotNull(node.thumb)
        // Nothing readable in the channel: no names, no content, no preview.
        val everything = channel.texts.values.joinToString() + channel.documents.values.joinToString { it.first + String(it.second, Charsets.ISO_8859_1) }
        for (leak in listOf("Holiday", "plan.txt", "old library", "tiny-preview")) assertFalse("'$leak' leaked", everything.contains(leak))
        assertTrue(channel.documents.values.all { it.first.endsWith(".prsm") })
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
        assertFalse("folder names stay private even here", channel.texts.values.any { "Shared" in it })
        val out = ByteArrayOutputStream(); engine.download(node, out)
        assertArrayEquals(bytes, out.toByteArray())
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
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder(), encryptedPart = 1L shl 20)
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
        val all = channel.texts.values.joinToString() + channel.documents.values.joinToString { it.first + String(it.second, Charsets.ISO_8859_1) }
        for (leak in listOf("Passport", "passport.pdf", "SECRET")) assertFalse("'$leak' leaked", all.contains(leak))
    }

    @Test fun cameraBackupRemembersItemsAcrossPhonesAndPicksTheRightFolders() = runBlocking {
        val camera = dev.nostafobic.prism.cloud.CameraBackup
        assertTrue(camera.inScope("DCIM/Camera/", dev.nostafobic.prism.cloud.CameraBackup.Scope.Camera))
        assertFalse(camera.inScope("Pictures/Screenshots/", dev.nostafobic.prism.cloud.CameraBackup.Scope.Camera))
        assertTrue(camera.inScope("Pictures/Screenshots/", dev.nostafobic.prism.cloud.CameraBackup.Scope.CameraAndScreenshots))
        assertFalse(camera.inScope("Download/", dev.nostafobic.prism.cloud.CameraBackup.Scope.CameraAndScreenshots))
        assertTrue(camera.inScope("Download/", dev.nostafobic.prism.cloud.CameraBackup.Scope.Everything))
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
        assertFalse("the key travels only inside the encrypted log", channel.texts.values.any { "IMG_0001" in it })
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
}
