package dev.nostafobic.qefto.cloud

import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.SequenceInputStream
import java.security.DigestOutputStream
import java.util.Collections

/**
 * Where the cloud's bytes live. QEFTO's implementation is the user's own Telegram channel ([TelegramCloud]); tests
 * use an in-memory one. Message ids grow with time, so they double as the log's order.
 */
interface CloudBackend {
    /** Largest file one message may carry (2000 MiB on a normal account, 4000 MiB with Premium). */
    val maxPart: Long
    suspend fun sendText(text: String): Long
    /**
     * Uploads [file] as a document (Telegram shows the file's own name), with [caption] under it when given (a log
     * entry riding with its file, beta14). [progress] gets bytes sent so far.
     */
    suspend fun sendFile(file: File, caption: String? = null, progress: (Long) -> Unit): Long
    /** The longest caption a document may carry; 0 when log entries always go as their own messages. */
    suspend fun captionLimit(): Int = 0
    /** Downloads the document in message [id]; the copy is removed again with [release]. */
    suspend fun fetch(id: Long, progress: (Long) -> Unit): File
    suspend fun release(id: Long)
    suspend fun delete(ids: List<Long>)
    /** Text messages and document captions after [after], oldest first. */
    suspend fun texts(after: Long): List<Pair<Long, String>>
    suspend fun pinned(): Pair<Long, String>?
    suspend fun pin(id: Long)
    /** Every sent message in the channel, oldest first: its text or caption, whether it holds a file, and when it was sent. */
    suspend fun messages(): List<ChannelMessage>
    /**
     * 2.1.0-rc6 (N-342 Q2 C): gives message [id] the text (or, under a file, the caption) [text], the same message and
     * file. True once Telegram has the new text, read back from its answer; false when it won't let the message be edited
     * (or it's gone). Network errors are thrown.
     */
    suspend fun relabel(id: Long, text: String): Boolean = false

    /** The size in bytes of the document in message [id] (beta32, for streaming). */
    suspend fun partSize(id: Long): Long = fetch(id) {}.length().also { release(id) }

    /**
     * [length] bytes at [offset] of the document in message [id], downloading only that range and asking for up to
     * [ahead] more in the background (beta32, for streaming). This fallback downloads the whole document.
     */
    suspend fun readRange(id: Long, offset: Long, length: Int, ahead: Long = 0): ByteArray {
        val file = fetch(id) {}
        try {
            return withContext(Dispatchers.IO) {
                java.io.RandomAccessFile(file, "r").use { f -> ByteArray(length).also { f.seek(offset); f.readFully(it) } }
            }
        } finally { release(id) }
    }
}

/**
 * Random access to a file's plaintext without downloading all of it (beta32), for playing songs straight from the
 * cloud. A read fetches only the 1 MiB segment it falls in (asking Telegram to keep [ahead] bytes coming after it),
 * decrypts that segment on its own (the file format allows it, see [CloudCrypto]) and keeps the last few in memory.
 * Nothing decrypted is written to storage.
 */
class CloudReader internal constructor(private val backend: CloudBackend, val node: CloudNode, private val ahead: Long) {
    /** The plaintext's length. */
    val length: Long get() = node.size
    /** How many players are reading this now (beta35): a file being played is never dropped from TDLib's copy. */
    internal val users = java.util.concurrent.atomic.AtomicInteger(0)
    private val lock = Mutex()
    private var header: ByteArray? = null
    private var sizes: LongArray? = null
    private val cache = LinkedHashMap<Long, ByteArray>(4, 0.75f, true)
    private val stored = if (node.encrypted) CloudCrypto.encryptedSize(node.size) else node.size
    private val segments = if (node.size == 0L) 1L else (node.size + CloudCrypto.SEGMENT - 1) / CloudCrypto.SEGMENT

    /** Copies up to [count] bytes at [position] into [into]; -1 at the end. Waits for the network when it must. */
    suspend fun read(position: Long, into: ByteArray, offset: Int, count: Int): Int {
        if (position >= length || count <= 0) return if (count <= 0) 0 else -1
        val index = position / CloudCrypto.SEGMENT
        val plain = segment(index)
        val at = (position - index * CloudCrypto.SEGMENT).toInt()
        val n = minOf(count, plain.size - at)
        if (n <= 0) return -1
        System.arraycopy(plain, at, into, offset, n)
        return n
    }

    /** Fetches the segment at [position] ahead of time (the start of the next song). */
    suspend fun warm(position: Long = 0) { if (position < length || length == 0L) segment(position / CloudCrypto.SEGMENT) }

    /** Reads just the file's first bytes (beta35): opens the connection to where Telegram keeps the files, ahead of a first play. */
    suspend fun warmHeader() {
        if (header != null || node.size == 0L) return
        lock.withLock { if (header == null) { val head = stored(0, if (node.encrypted) CloudCrypto.HEADER_BYTES else 1, quick = true); if (node.encrypted) header = head } }
    }

    private suspend fun segment(index: Long): ByteArray = lock.withLock {
        cache[index]?.let { return@withLock it }
        val plain = if (node.encrypted) {
            val key = node.key ?: throw CloudLockedException(msg("This file has no key."))
            val start = CloudCrypto.HEADER_BYTES + index * (CloudCrypto.SEGMENT + CloudCrypto.TAG_BYTES)
            val end = minOf(start + CloudCrypto.SEGMENT + CloudCrypto.TAG_BYTES, stored)
            val known = header
            if (known == null && index == 0L) {
                // beta35: the header and the first segment in one request, so a song starts after one round trip.
                val both = stored(0, end.toInt())
                header = both.copyOfRange(0, CloudCrypto.HEADER_BYTES)
                CloudCrypto.decryptSegment(key, header!!, 0, segments == 1L, both.copyOfRange(CloudCrypto.HEADER_BYTES, both.size))
            } else {
                val head = known ?: stored(0, CloudCrypto.HEADER_BYTES).also { header = it }
                CloudCrypto.decryptSegment(key, head, index, index == segments - 1, stored(start, (end - start).toInt()))
            }
        } else {
            val start = index * CloudCrypto.SEGMENT
            stored(start, minOf(CloudCrypto.SEGMENT.toLong(), node.size - start).toInt())
        }
        cache[index] = plain
        while (cache.size > 3) cache.remove(cache.keys.first())
        plain
    }

    /** [count] bytes at [offset] of the file as stored (ciphertext for encrypted files), across its parts. [quick]: no read-ahead. */
    private suspend fun stored(offset: Long, count: Int, quick: Boolean = false): ByteArray {
        val sizes = sizes ?: (if (node.parts.size == 1) longArrayOf(stored) else LongArray(node.parts.size) { 0 }.also { s ->
            node.parts.forEachIndexed { i, id -> s[i] = backend.partSize(id) }
        }).also { sizes = it }
        val out = ByteArray(count)
        var filled = 0
        var base = 0L
        for ((i, id) in node.parts.withIndex()) {
            val size = sizes[i]
            val at = offset + filled
            if (filled < count && at < base + size) {
                val local = at - base
                val take = minOf(size - local, (count - filled).toLong()).toInt()
                val got = backend.readRange(id, local, take, if (quick) 0 else ahead)
                if (got.size < take) throw CloudTransferException(msg("Telegram sent less of this file than asked."))
                System.arraycopy(got, 0, out, filled, take)
                filled += take
            }
            base += size
        }
        if (filled != count) throw CloudTransferException(msg("A part of this file is missing from the channel."))
        return out
    }
}

/** One message of the channel, for deleting the Safe without its key (beta19). [sent] is in milliseconds. */
data class ChannelMessage(val id: Long, val text: String?, val file: Boolean, val sent: Long)

/** Something to upload. [open] is called once to upload, and once more to compare content when a file of the same size is already there. [size] may be -1 when unknown. */
class CloudSource(
    val name: String, val size: Long, val mime: String, val modified: Long,
    val open: () -> InputStream,
    val thumbnail: (() -> ByteArray?)? = null,
    val width: Int = 0, val height: Int = 0, val durationMs: Long = 0,
    /** A stable id for camera-roll items so they aren't uploaded twice. */
    val source: String? = null,
)

/** The upload or download didn't complete; nothing half-done is left in the tree. */
open class CloudTransferException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * beta96 (owner: "if the app is killed in background … reopening the app doesn't resume it … if the resume feature isn't
 * possible, make sure the chunks of broken uploaded files are deleted from telegram"): where an upload is, saved after
 * each part, so it can carry on from the next part after QEFTO was closed (or its parts be deleted when it can't).
 * [key] is the file's own key and [prefix] its nonce prefix: with both, the same file encrypts to the same bytes again,
 * so the parts already sent stay valid. [sent] are their messages, in order.
 */
class UploadResume(val id: String, val parent: String, val name: String, val encrypted: Boolean, val key: ByteArray?,
    val prefix: ByteArray?, val size: Long, val part: Long, val sent: List<Long>,
    /** rc15 (N-281): the SHA-256 of each sent part's stored bytes, in order; a part is skipped only if it's made again the same. */
    val hashes: List<String> = emptyList(),
    /** rc15: the hash of the part that was going out when the upload stopped (some of it may be on Telegram's servers). */
    val pending: String? = null)

/** Where [CloudEngine.upload] keeps its [UploadResume] (a file of QEFTO's, the key sealed by the phone's Keystore). */
interface UploadJournal {
    fun save(state: UploadResume)
    fun clear()
}

/** A message holding part of a file is no longer in the channel (deleted in Telegram, or an upload stopped long ago). */
class CloudPartMissingException(val id: Long) :
    CloudTransferException(msg("Part of this file is no longer in your Qefto Cloud channel (it may have been deleted in Telegram), so it can't be downloaded. You can delete it from the list."))

/**
 * One space of the cloud (the main cloud, or the Safe) on top of a [CloudBackend]: its tree, and the operations
 * that change it. Uploads are encrypted or not according to the folder (decision N-31); the log is always
 * encrypted with [masterKey].
 */
class CloudEngine(
    private val backend: CloudBackend,
    private val masterKey: ByteArray,
    private val temp: File,
    val safe: Boolean = false,
    index: CloudIndex = CloudIndex(),
    /** Encrypted parts are kept smaller than the limit so a phone needs less free space while uploading. */
    private val encryptedPart: Long = 512L shl 20,
    /** rc15 (N-281): how often a part whose send failed for a reason that may pass is sent again. */
    private val retry: UploadRetry = UploadRetry.DEFAULT,
) {
    @Volatile var index: CloudIndex = index
        private set
    private val lock = Mutex()
    /** Bumped whenever the tree changes, for the UI. */
    @Volatile var version = 0L
        private set
    /** Previews of finished uploads waiting to go out together in one pack (beta14): (file id, stored bytes). */
    private val pendingPreviews = mutableListOf<Pair<String, ByteArray>>()
    private val previewLock = Mutex()
    /** The last few preview packs read, so a folder's previews don't download the same pack again and again. */
    private val packs = object : LinkedHashMap<Long, ByteArray>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, ByteArray>?) = size > 4
    }

    /** Told when the main log says the Safe was deleted on another phone (beta19). */
    @Volatile var onSafeReset: ((String) -> Unit)? = null

    /** Sees channel texts that aren't this space's log entries (the Safe's keychain, for one). */
    @Volatile var onOtherText: ((Long, String) -> Unit)? = null

    /** Whether files in a new folder default to encrypted. Safe folders always are. */
    fun encrypts(folder: String) = safe || index.encrypts(folder)

    /**
     * Reads new log entries from the channel. Returns true when the tree changed.
     *
     * beta72 (N-163): when a checkpoint among them covers more than this phone has read (another phone tidied the log,
     * possibly deleting entries this one never saw), its tree replaces this one and only the entries after it are
     * applied. Of several, the one covering the most wins. It's read before anything changes, so a failed download
     * leaves the tree as it was, to try again.
     */
    suspend fun sync(): Boolean = lock.withLock {
        val start = index.last
        val entries = backend.texts(start).map { (id, text) -> Triple(id, text, CloudMessages.readOp(masterKey, text, safe)) }
        val newest = entries.mapNotNull { (id, _, op) -> (op as? CloudOp.Checkpoint)?.takeIf { it.upTo > start }?.let { id to it } }
            .maxByOrNull { it.second.upTo }
        val base = newest?.let { (id, op) -> readCheckpoint(id, op).also { if (it == null) unreadCheckpoints++ } }
        var changed = false
        if (base != null) { index = base; changed = true }
        val covered = base?.last ?: start
        for ((id, text, op) in entries) {
            if (op == null) { onOtherText?.invoke(id, text); continue }
            if (op is CloudOp.SafeReset) onSafeReset?.invoke(op.id)
            if (id <= covered) continue
            if (index.apply(op, id)) changed = true
        }
        if (changed) version++
        changed
    }

    /** Checkpoints this phone couldn't open (damaged; never expected): the tree was read without them. */
    @Volatile var unreadCheckpoints = 0
        private set

    /** The tree in checkpoint [op], from its document in [message]; null when it's damaged. Network errors are thrown. */
    private suspend fun readCheckpoint(message: Long, op: CloudOp.Checkpoint): CloudIndex? {
        val file = backend.fetch(message) {}
        val sealed = try { withContext(Dispatchers.IO) { file.readBytes() } } finally { runCatching { backend.release(message) } }
        return runCatching {
            val text = java.util.zip.GZIPInputStream(CloudCrypto.open(masterKey, sealed, checkpointPurpose).inputStream()).use { it.readBytes() }
            require(hexOf(CloudCrypto.sha256().digest(text)) == op.sha256) { "The checkpoint doesn't match its entry." }
            CloudIndex.read(org.json.JSONObject(String(text))).also { tree ->
                require(tree.size == op.nodes) { "The checkpoint is missing items." }
                tree.readTo(op.upTo)
            }
        }.getOrNull()
    }

    /** Kept with the app's old name through the rename to QEFTO (2.0.1 part 6): existing checkpoints use them. */
    private val checkpointPurpose get() = if (safe) "prism-safe-checkpoint-v1" else "prism-cloud-checkpoint-v1"

    /** What [compact] did: how many old entries went, and the checkpoint message that holds the tree now. */
    data class Tidy(val removed: Int, val checkpoint: Long)

    /**
     * Tidies the log (beta72, owner: "compact the cloud log over time, safely, never losing the index", N-163). Every
     * plain entry this phone has applied (folders made, renames, moves, removals, preview packs' entries, uploads whose
     * entry went as its own message) and older checkpoints are replaced by one checkpoint: the whole tree, sealed with
     * the master key, sent as a document whose caption is the checkpoint's entry. Before anything is deleted, the
     * checkpoint is downloaded again and must give back exactly this tree; otherwise it's deleted itself and nothing
     * else is. Never deleted: anything holding a file's bytes or a preview (and entries riding in their captions),
     * the Safe's deletion notices, keychains, the other space's messages, and anything after the tree's last message.
     * Null when there are fewer than [minimum] entries to tidy, or the account can't carry the entry as a caption.
     */
    suspend fun compact(minimum: Int = COMPACT_MINIMUM): Tidy? = lock.withLock {
        val upTo = index.last
        if (upTo <= 0L) return@withLock null
        val old = backend.messages().filter { it.id <= upTo }.mapNotNull { m ->
            when (CloudMessages.readOp(masterKey, m.text ?: return@mapNotNull null, safe)) {
                null, is CloudOp.SafeReset -> null
                is CloudOp.Checkpoint -> m.id
                else -> m.id.takeIf { !m.file }
            }
        }
        if (old.size < maxOf(1, minimum)) return@withLock null
        val text = index.json().toString().toByteArray()
        val op = CloudOp.Checkpoint(CloudOp.newId(), upTo, index.size, hexOf(CloudCrypto.sha256().digest(text)))
        val caption = CloudMessages.op(masterKey, op, safe)
        if (caption.length > backend.captionLimit()) return@withLock null
        val file = File(temp, "qefto-${op.id}.bin")
        val message = try {
            withContext(Dispatchers.IO) {
                val packed = java.io.ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(text) } }.toByteArray()
                file.writeBytes(CloudCrypto.seal(masterKey, packed, checkpointPurpose))
            }
            backend.sendFile(file, caption) {}
        } finally { file.delete() }
        val back = readCheckpoint(message, op)
        if (back == null || canonical(back) != canonical(index)) {
            runCatching { backend.delete(listOf(message)) }
            return@withLock null
        }
        backend.delete(old)
        Tidy(old.size, message)
    }

    /** The tree's items as text, in a fixed order: two trees are the same when these are. */
    private fun canonical(tree: CloudIndex): List<String> =
        tree.json().getJSONArray("nodes").let { a -> (0 until a.length()).map { a.getJSONObject(it).toString() }.sorted() }

    private fun hexOf(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    /**
     * A file already in this space with exactly the same content as the [size] bytes [open] gives (beta18). Only files
     * of the same size are candidates; only then is the local file read once to compare SHA-256, so most uploads never
     * hash anything twice. Null when there's none.
     */
    suspend fun sameContent(size: Long, open: () -> InputStream): CloudNode? {
        if (size < 0) return null
        val candidates = index.all().filter { !it.folder && it.size == size && it.sha256.isNotEmpty() }
        if (candidates.isEmpty()) return null
        val sha = withContext(Dispatchers.IO) {
            val digest = CloudCrypto.sha256()
            open().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        return candidates.firstOrNull { it.sha256.equals(sha, ignoreCase = true) }
    }

    /**
     * The messages that belong to the Safe, found without the Safe's key (beta19), from [all] the channel's messages.
     * Certainly the Safe's: its log entries and keychains (texts or captions with the Safe's labels). Also files no
     * entry of this (main) cloud has ever pointed to, if sent more than [settleMs] ago, so an upload still under way on
     * another phone is left alone. Never in the list: anything an entry of the main log mentions, the entries
     * themselves, the cloud's keychain, or any other message. If an entry of the main log can't be read, only the
     * certain ones are listed.
     */
    fun safeMessages(all: List<ChannelMessage>, now: Long, settleMs: Long = 10 * 60_000L): List<Long> {
        require(!safe) { "Only the main cloud can tell the Safe's messages apart." }
        val keep = HashSet<Long>()
        var unreadable = false
        for (m in all) {
            val text = m.text ?: continue
            if (CloudMessages.isKeychain(text)) { keep += m.id; continue }
            if (!CloudMessages.isOp(text)) continue
            keep += m.id
            when (val op = CloudMessages.readOp(masterKey, text)) {
                null -> unreadable = true
                is CloudOp.AddFile -> { op.parts.forEach { keep += if (it == 0L) m.id else it }; op.thumb?.let { keep += it } }
                is CloudOp.SetThumbs -> keep += if (op.pack == 0L) m.id else op.pack
                else -> Unit
            }
        }
        // beta72 (N-163): entries a tidy replaced with a checkpoint aren't in the log any more, so everything the tree
        // itself points to is kept too.
        index.all().forEach { n -> keep += n.parts; n.thumb?.let { keep += it }; if (n.message != 0L) keep += n.message }
        val certain = all.filter { m -> m.text?.let { CloudMessages.isOp(it, safe = true) || CloudMessages.isKeychain(it, safe = true) } == true }.map { it.id }
        if (unreadable) return certain
        val likely = all.filter { m -> m.file && m.id !in keep && m.text?.let { CloudMessages.isOp(it) } != true && now - m.sent >= settleMs }.map { it.id }
        return (certain + likely).distinct()
    }

    /** Tells other phones, through this log, that the Safe was deleted (beta19). */
    suspend fun resetSafe(): String = CloudOp.newId().also { commit(CloudOp.SafeReset(it)) }

    /** Forgets the tree and reads it again from the whole log (beta17: repairs ids saved by mistake). */
    suspend fun rebuild(): Boolean {
        lock.withLock { index = CloudIndex(); version++ }
        sync()
        return true
    }

    private suspend fun commit(op: CloudOp): Long {
        val message = backend.sendText(CloudMessages.op(masterKey, op, safe))
        lock.withLock { if (index.apply(op, message)) version++ }
        return message
    }

    suspend fun makeFolder(parent: String, name: String, encrypted: Boolean = encrypts(parent)): CloudNode {
        val op = CloudOp.MakeFolder(CloudOp.newId(), parent, index.freeName(parent, CloudOp.cleanName(name)), safe || encrypted)
        commit(op)
        return index.get(op.id) ?: throw CloudTransferException(msg("The folder couldn't be created."))
    }

    suspend fun rename(id: String, name: String) {
        val node = index.get(id) ?: return
        val clean = CloudOp.cleanName(name)
        if (clean == node.name) return
        commit(CloudOp.Rename(id, index.freeName(node.parent, clean)))
    }

    suspend fun move(id: String, parent: String) {
        val node = index.get(id) ?: return
        if (node.parent == parent || (node.folder && index.isInside(parent, id))) return
        // rc26: never two of the same name side by side: one moved next to its namesake takes "Name (2)" first.
        if (index.taken(parent, node.name, except = id) != null) commit(CloudOp.Rename(id, index.freeName(parent, node.name)))
        commit(CloudOp.Move(id, parent))
    }

    /**
     * beta96: an upload that was cut off and won't carry on: its parts leave the channel, unless it did finish after all
     * (its entry is in the tree), in which case they're the file's. True if parts were deleted.
     */
    suspend fun abandon(state: UploadResume): Boolean {
        if (index.get(state.id) != null || state.sent.isEmpty()) return false
        backend.delete(state.sent)
        return true
    }

    /** Removes [id] (and everything inside it) from the tree and deletes its messages from the channel. */
    suspend fun delete(id: String) {
        val node = index.get(id) ?: return
        val gone = (index.descendants(id) + id).mapNotNull { index.get(it) }
        commit(CloudOp.Remove(id))
        // A preview pack is shared by up to ten files: it goes only with the last file that uses it.
        val packsInUse = index.all().filter { it.thumbLength > 0 }.mapNotNullTo(HashSet()) { it.thumb }
        val previews = gone.mapNotNull { node -> node.thumb?.takeIf { node.thumbLength <= 0 || it !in packsInUse } }
        val messages = (gone.flatMap { it.parts + it.message } + previews).filter { it != 0L }
        if (messages.isNotEmpty() && node.id.isNotEmpty()) runCatching { backend.delete(messages) }
    }

    /**
     * Uploads [source] into [parent]. Encrypted files are encrypted while they're read, in parts of at most
     * [encryptedPart] bytes; at most two parts are on disk at once. [progress] gets (bytes sent, total).
     *
     * rc15 (N-281): with a [journal], an upload that Android, the network or QEFTO closing interrupts keeps the parts it
     * already sent and its journal, so a later call with that [resume] carries on from the next part instead of sending
     * them again; one the user stopped ([stoppedByUser]), whose file changed, or that Telegram or QEFTO refused for good
     * deletes them, as before. A part whose send fails for a reason that may pass is sent again, at most [retry]'s
     * attempts, waiting longer each time (and at least as long as Telegram asks). Before a resumed upload skips a part,
     * that part made again from the file must have the hash the journal kept for it, and so must the part that was going
     * out when it stopped; if not, the file changed: the old parts are deleted and the upload starts over once, with a
     * fresh key and nonce prefix, so no AES-GCM nonce is used again with different plaintext under the same key.
     */
    suspend fun upload(source: CloudSource, parent: String, journal: UploadJournal? = null, resume: UploadResume? = null,
        stoppedByUser: () -> Boolean = { false }, progress: (Long, Long) -> Unit = { _, _ -> }): CloudNode =
        try {
            uploadOnce(source, parent, journal, resume, stoppedByUser, progress)
        } catch (e: SourceChangedException) {
            // The old parts and journal are gone (uploadOnce saw to it): start over, nothing carried on.
            uploadOnce(source, parent, journal, null, stoppedByUser, progress)
        }

    private suspend fun uploadOnce(source: CloudSource, parent: String, journal: UploadJournal?, resume: UploadResume?,
        stoppedByUser: () -> Boolean, progress: (Long, Long) -> Unit): CloudNode = coroutineScope {
        // beta96: carrying on an upload that was cut off (only when nothing about it changed: the same folder, the same
        // encryption, the same size, and the part size this phone uses). rc15: and only with a hash for each part sent.
        val encrypted = encrypts(parent)
        val limit = if (encrypted) minOf(encryptedPart, backend.maxPart) else backend.maxPart
        val going = resume?.takeIf { r -> r.parent == parent && r.encrypted == encrypted && r.size == source.size && r.size >= 0 && r.part == limit &&
            (!r.encrypted || (r.key?.size == 32 && r.prefix?.size == 7)) && r.hashes.size == r.sent.size &&
            index.get(r.id) == null && (parent == CloudIndex.ROOT || index.get(parent) != null) }
        val total = if (source.size < 0) -1 else if (encrypted) CloudCrypto.encryptedSize(source.size) else source.size
        val sent = (going?.sent ?: emptyList()).toMutableList()
        // The parts already in the channel: the writer makes them again (the same bytes) but doesn't hand them over.
        val skip = sent.size
        // rc15 (N-280/N-281): the parts' timing for the beta log only.
        val trace = UploadTrace(total, encrypted, limit, skip).also { it.started() }
        // rc15: a journal that can't be carried on (another folder or size, a part size this phone doesn't use, an older
        // journal without hashes): its parts are deleted first, unless its file made it into the cloud after all.
        if (resume != null && going == null) runCatching {
            if (abandon(resume)) trace.note("an earlier attempt can't be carried on: its ${resume.sent.size} part(s) were deleted")
        }
        // A fresh key and nonce prefix unless carrying on with the very same bytes (checked part by part below).
        val key = if (encrypted) going?.key ?: CloudCrypto.randomKey() else null
        val prefix = if (encrypted) going?.prefix ?: CloudCrypto.randomBytes(7) else null
        val work = File(temp, "up-" + CloudOp.newId()).apply { mkdirs() }
        val name = going?.name ?: index.freeName(parent, CloudOp.cleanName(source.name))
        val digest = CloudCrypto.sha256()
        val parts = Channel<Part>(Channel.RENDEZVOUS)
        var plainBytes = 0L
        // rc15: the SHA-256 of each sent part's stored bytes, in order, kept in the journal.
        val hashes = (going?.hashes ?: emptyList()).toMutableList()
        var writer: kotlinx.coroutines.Deferred<Unit>? = null
        val captions = backend.captionLimit()
        var id = going?.id ?: CloudOp.newId()
        // rc15: the hash of the part going out now (some of it may reach Telegram's servers before it's stored).
        var inFlight: String? = going?.pending
        fun remember() = journal?.let { j -> runCatching { j.save(UploadResume(id, parent, name, encrypted, key, prefix, source.size, limit, sent.toList(), hashes.toList(), inFlight)) } }
        // digest() resets the digest, so it's read once, after the whole file went through it.
        var sha: String? = null
        fun sha() = sha ?: digest.digest().joinToString("") { "%02x".format(it) }.also { sha = it }
        fun entry(partIds: List<Long>) = CloudOp.AddFile(id, parent, name, plainBytes, source.mime, source.modified,
            sha(), encrypted, key, partIds, null, source.width, source.height, source.durationMs, source.source)
        var recorded: CloudOp.AddFile? = null
        try {
            writer = async(Dispatchers.IO) {
                try {
                    val partName: (Int) -> String = { i ->
                        if (encrypted) CloudCrypto.b64(CloudCrypto.randomBytes(9)).replace('-', 'x').replace('_', 'y') + ENCRYPTED_EXTENSION
                        else if (total in 0..limit) sanitize(name) else sanitize(name) + ".%03d".format(i + 1)
                    }
                    // rc15: a part already sent, made again from the file (the same key and nonces), must be what was sent.
                    val check: (Int, String) -> Unit = { i, hash ->
                        if (going?.hashes?.getOrNull(i) != hash) throw SourceChangedException("Part ${i + 1} is no longer what was sent.")
                    }
                    val out = PartWriter(work, limit, partName, skip, check) { part -> if (parts.trySendBlocking(part).isFailure) throw CancellationException("Upload stopped.") }
                    try {
                        source.open().use { input ->
                            if (key != null) CloudCrypto.encrypt(key, input, out, { b, n -> digest.update(b, 0, n); plainBytes += n }, prefix!!)
                            else {
                                val buffer = ByteArray(1 shl 16)
                                while (true) {
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    digest.update(buffer, 0, n); plainBytes += n
                                    out.write(buffer, 0, n)
                                }
                            }
                        }
                    } catch (e: Throwable) {
                        // Never hand over a half-read file's last part as if it were complete.
                        out.abort(); throw e
                    }
                    out.close()
                } finally { parts.close() }
            }
            remember()
            var done = limit * skip
            if (skip > 0) progress(done, total)
            for (part in parts) {
                ensureActive()
                val number = sent.size + 1
                if (number == skip + 1 && skip > 0) {
                    // The writer checked every part already sent before handing this one over.
                    // rc15: the part that was going out when it stopped may be partly on Telegram's servers: it may only go
                    // again with the very same bytes.
                    if (going?.pending != null && going.pending != part.hash) throw SourceChangedException("The part being sent when the upload stopped is no longer the same.")
                    trace.note("the $skip part(s) already sent match the file: carrying on from part $number")
                }
                val base = done
                val length = part.file.length()
                // The last part is handed over only once the whole file was read, so its entry is complete: it rides
                // in that part's caption instead of being a message of its own (beta14).
                var caption = if (part.last && captions > 0) {
                    if (source.size >= 0 && plainBytes != source.size) throw CloudTransferException(msg("The file changed while it was being uploaded."))
                    entry(sent + 0L).let { op -> CloudMessages.op(masterKey, op, safe).takeIf { it.length <= captions }?.let { op to it } }
                } else null
                // Marked before sending: if the upload is stopped while this part goes out, the entry it may have carried is
                // taken back with a Remove, so no other phone keeps a file whose parts were deleted (beta16).
                if (caption != null) recorded = caption.first
                // rc15: in the journal before it goes, so a later attempt knows what may already be on Telegram's servers.
                inFlight = part.hash
                remember()
                val timing = trace.part(number, length, part.file)
                var message: Long? = null
                var attempt = 1
                while (message == null) {
                    try {
                        message = backend.sendFile(part.file, caption?.second) { progress(base + it, total) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        if (attempt >= retry.attempts || !UploadRetry.recoverable(e)) throw e
                        // rc15: the entry may have reached the channel with the message that failed: it's taken back, and
                        // the file is recorded under a new id, in a message of its own, once its last part is in.
                        val carried = caption
                        if (carried != null) {
                            withContext(kotlinx.coroutines.NonCancellable) { kotlinx.coroutines.withTimeoutOrNull(TAKE_BACK_MS) { runCatching { commit(CloudOp.Remove(carried.first.id)) } } }
                            id = CloudOp.newId(); recorded = null; caption = null
                            remember()
                        }
                        attempt++
                        val wait = retry.delayBefore(attempt, e)
                        trace.retrying(timing, attempt, retry.attempts, wait, e)
                        retry.sleep(wait)
                    }
                }
                val stored = message
                sent += stored
                hashes += part.hash
                inFlight = null
                trace.sent(timing)
                if (!part.last) remember()
                caption?.let { c -> lock.withLock { if (index.apply(c.first, stored)) version++ } }
                done += length
                part.file.delete()
            }
            writer.await()
            if (source.size >= 0 && plainBytes != source.size) throw CloudTransferException(msg("The file changed while it was being uploaded."))
            // An entry too long for a caption (a very long name), or a backend without captions: its own message, as before.
            if (recorded == null) { val op = entry(sent.toList()); recorded = op; commit(op) }
            val node = index.get(id) ?: throw CloudTransferException(msg("The upload couldn't be recorded."))
            trace.done()
            journal?.let { j -> runCatching { j.clear() } }
            // The preview waits for the next pack, encrypted with the file's own key when the file is. A preview that
            // can't be made never undoes the upload.
            runCatching {
                source.thumbnail?.let { make -> runCatching { make() }.getOrNull() }?.let { bytes ->
                    val stored = if (key != null) java.io.ByteArrayOutputStream().also { out -> CloudCrypto.encrypt(key, bytes.inputStream(), out) }.toByteArray() else bytes
                    val full = previewLock.withLock { pendingPreviews += id to stored; pendingPreviews.size >= PACK_FILES || pendingPreviews.sumOf { it.second.size } >= PACK_BYTES }
                    if (full) flushPreviews()
                }
            }
            node
        } catch (e: Throwable) {
            val failure = failureOf(e)
            val byUser = runCatching { stoppedByUser() }.getOrDefault(false)
            // rc15: an interruption that leaves the sent parts good to carry on from keeps them and the journal (which
            // already lists them); the user stopping, the file changing or a refusal deletes them, as before.
            val keep = journal != null && !byUser && source.size >= 0 && sent.isNotEmpty() && UploadRetry.keepsParts(failure)
            trace.failed(e, sent.size, kept = keep)
            if (keep) {
                // Stopped while the last part (carrying the entry) went out: the entry is taken back, and the file will be
                // recorded under a new id when it carries on, so no phone lists it before all its parts are in.
                val carried = recorded
                if (carried != null) {
                    withContext(kotlinx.coroutines.NonCancellable) { kotlinx.coroutines.withTimeoutOrNull(TAKE_BACK_MS) { runCatching { commit(CloudOp.Remove(carried.id)) } } }
                    id = CloudOp.newId(); recorded = null
                }
                remember()
            } else {
                // Don't leave orphaned parts in the channel, nor an entry pointing at them.
                if (recorded != null) withContext(kotlinx.coroutines.NonCancellable) { runCatching { commit(CloudOp.Remove(id)) } }
                if (sent.isNotEmpty()) withContext(kotlinx.coroutines.NonCancellable) { runCatching { backend.delete(sent) } }
                journal?.let { j -> runCatching { j.clear() } }
            }
            if (failure is SourceChangedException) throw failure
            throw if (e is CancellationException || e is CloudTransferException) e else CloudTransferException(e.message ?: msg("The upload failed."), e)
        } finally {
            parts.cancel()
            // Let the writer notice and stop before its folder goes, so nothing is left behind.
            writer?.let { withContext(kotlinx.coroutines.NonCancellable) { runCatching { it.join() } } }
            work.deleteRecursively()
        }
    }

    /**
     * Writes [node]'s plaintext to [output], checking its SHA-256. [progress] gets (bytes fetched, total fetched size).
     * Each downloaded part is released as soon as it has been read.
     */
    suspend fun download(node: CloudNode, output: OutputStream, progress: (Long, Long) -> Unit = { _, _ -> }) {
        require(!node.folder) { "Folders can't be downloaded as one file." }
        val total = if (node.encrypted) CloudCrypto.encryptedSize(node.size) else node.size
        val files = mutableListOf<Pair<Long, File>>()
        try {
            var done = 0L
            for (id in node.parts) {
                val base = done
                val file = backend.fetch(id) { progress(base + it, total) }
                files += id to file
                done += file.length()
            }
            withContext(Dispatchers.IO) {
                val streams = files.map { (id, file) -> ReleasingStream(file.inputStream().buffered(1 shl 16)) { runCatching { kotlinx.coroutines.runBlocking { backend.release(id) } } } }
                val input = SequenceInputStream(Collections.enumeration(streams))
                val digest = CloudCrypto.sha256()
                val checked = DigestOutputStream(output, digest)
                input.use {
                    if (node.encrypted) CloudCrypto.decrypt(node.key ?: throw CloudLockedException(msg("This file has no key.")), it, checked)
                    else it.copyTo(checked, 1 shl 16)
                }
                checked.flush()
                val sha = digest.digest().joinToString("") { b -> "%02x".format(b) }
                if (node.sha256.isNotEmpty() && sha != node.sha256) throw CloudTransferException(msg("The downloaded file doesn't match what was uploaded."))
            }
        } finally {
            files.forEach { (id, _) -> runCatching { backend.release(id) } }
        }
    }

    /** Streams [node] (beta32): see [CloudReader]. */
    fun reader(node: CloudNode, ahead: Long = 4L shl 20): CloudReader {
        require(!node.folder) { "Folders can't be played." }
        return CloudReader(backend, node, ahead)
    }

    /** The small preview stored with [node] (a message of its own, or its slice of a pack), or null. */
    suspend fun thumbnail(node: CloudNode): ByteArray? {
        val id = node.thumb ?: return null
        val stored = if (node.thumbLength > 0) {
            val pack = previewLock.withLock { packs[id] } ?: readWhole(id).also { bytes -> previewLock.withLock { packs[id] = bytes } }
            val end = node.thumbAt + node.thumbLength
            if (node.thumbAt < 0 || end > pack.size) return null
            pack.copyOfRange(node.thumbAt.toInt(), end.toInt())
        } else readWhole(id)
        return withContext(Dispatchers.IO) {
            if (node.encrypted) node.key?.let { key -> java.io.ByteArrayOutputStream().also { out -> CloudCrypto.decrypt(key, stored.inputStream(), out) }.toByteArray() }
            else stored
        }
    }

    private suspend fun readWhole(id: Long): ByteArray {
        val file = backend.fetch(id) {}
        try { return withContext(Dispatchers.IO) { file.readBytes() } } finally { runCatching { backend.release(id) } }
    }

    /**
     * Sends the waiting previews as one pack (beta14): one document holding them one after another, its caption the
     * entry that says which bytes belong to which file. Called when ten are waiting, when a batch or backup run ends,
     * and after a quiet minute. If sending fails, they wait for the next try.
     */
    suspend fun flushPreviews() {
        val batch = previewLock.withLock { pendingPreviews.toList().also { pendingPreviews.clear() } }
        if (batch.isEmpty()) return
        val file = File(temp, "pack-" + CloudCrypto.b64(CloudCrypto.randomBytes(9)).replace('-', 'x').replace('_', 'y') + ENCRYPTED_EXTENSION)
        try {
            var offset = 0L
            val items = ArrayList<Triple<String, Long, Long>>()
            withContext(Dispatchers.IO) {
                file.outputStream().buffered().use { out -> for ((fileId, bytes) in batch) { out.write(bytes); items += Triple(fileId, offset, bytes.size.toLong()); offset += bytes.size } }
            }
            val op = CloudOp.SetThumbs(CloudOp.newId(), items)
            val caption = CloudMessages.op(masterKey, op, safe).takeIf { backend.captionLimit().let { limit -> limit > 0 && it.length <= limit } }
            val message = backend.sendFile(file, caption) {}
            if (caption != null) lock.withLock { if (index.apply(op, message)) version++ }
            else commit(op.copy(pack = message))
        } catch (e: Throwable) {
            previewLock.withLock { if (pendingPreviews.size < 200) pendingPreviews.addAll(0, batch) }
            throw e
        } finally { file.delete() }
    }

    /**
     * beta43: attaches [bytes] as the preview of [node], already in the cloud (a song's cover found after it was
     * uploaded). Encrypted with the file's own key like any preview, it goes out with the next pack.
     */
    suspend fun addPreview(node: CloudNode, bytes: ByteArray) {
        if (node.thumb != null || node.folder) return
        val key = if (node.encrypted) node.key ?: return else null
        val stored = if (key != null) withContext(Dispatchers.IO) {
            java.io.ByteArrayOutputStream().also { out -> CloudCrypto.encrypt(key, bytes.inputStream(), out) }.toByteArray()
        } else bytes
        val full = previewLock.withLock {
            if (pendingPreviews.any { it.first == node.id }) return
            pendingPreviews += node.id to stored
            pendingPreviews.size >= PACK_FILES || pendingPreviews.sumOf { it.second.size } >= PACK_BYTES
        }
        if (full) flushPreviews()
    }

    /** Whether previews are waiting for a pack. */
    suspend fun previewsWaiting(): Boolean = previewLock.withLock { pendingPreviews.isNotEmpty() }

    companion object {
        /** A pack goes out once this many previews, or this many bytes of them, are waiting. */
        const val PACK_FILES = 10
        const val PACK_BYTES = 1 shl 20
        /** rc15: how long taking back an entry may take while an upload stops (offline, it can't). */
        const val TAKE_BACK_MS = 20_000L
        /** A tidy runs by itself once this many old entries could go (beta72). */
        const val COMPACT_MINIMUM = 100
        /**
         * The name an encrypted file's document gets (random letters, then this). 2.1.0-rc6 (N-342 Q2 C): ".qefto";
         * documents sent before keep ".prsm", as Telegram renames a file only by sending it again. Neither is ever read.
         */
        const val ENCRYPTED_EXTENSION = ".qefto"

        fun sanitize(name: String) = name.replace(Regex("[\\u0000-\\u001f/\\\\:*?\"<>|]"), "_").take(120).ifBlank { "file" }
    }
}

/** One finished part of an upload; [last] once the whole source has been read. */
/** A part ready to send; [hash] is the SHA-256 of its stored bytes (rc15, kept in the journal). */
private class Part(val file: File, val last: Boolean, val hash: String)

/**
 * Cuts a stream into numbered files of at most [limit] bytes and hands each one over when it's complete. A full
 * part is handed over only when more bytes follow (or at [close], as the last), so the last part is known as such.
 */
/** Bytes that go nowhere (a part already in the channel being made again); OutputStream.nullOutputStream needs API 33. */
private object Discard : OutputStream() {
    override fun write(b: Int) {}
    override fun write(b: ByteArray, off: Int, len: Int) {}
}

private class PartWriter(private val dir: File, private val limit: Long, private val name: (Int) -> String, private val skip: Int = 0,
    /** rc15: a part already in the channel, made again: its number (from 0) and its bytes' hash, to check against the journal. */
    private val skipped: (Int, String) -> Unit = { _, _ -> },
    private val ready: (Part) -> Unit) : OutputStream() {
    /** rc15: the hash of the part being written; read and reset when it's finished. */
    private val digest = CloudCrypto.sha256()
    private var fullHash = ""
    private var index = 0
    private var out: OutputStream? = null
    private var file: File? = null
    private var written = 0L
    private var wroteAny = false
    /** A full part not yet handed over: more bytes may follow, or it's the last. */
    private var full: File? = null

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        var o = off
        var l = len
        while (l > 0) {
            full?.let { ready(Part(it, last = false, fullHash)); full = null }
            if (out == null) open()
            val n = minOf(l.toLong(), limit - written).toInt()
            out!!.write(b, o, n); digest.update(b, o, n); written += n; o += n; l -= n; wroteAny = true
            if (written == limit) finishPart()
        }
    }

    private fun open() {
        // beta96: a part already in the channel is counted but not kept.
        if (index < skip) { index++; file = null; out = Discard; written = 0; return }
        file = File(dir, name(index++))
        out = file!!.outputStream().buffered(1 shl 16)
        written = 0
    }

    private fun finishPart() {
        out?.close(); out = null
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        // rc15: a part already in the channel only has its hash checked; a new one is handed over with its hash.
        if (file == null) skipped(index - 1, hash) else { full = file; fullHash = hash }
        file = null
    }

    override fun close() {
        // An empty plain file still becomes one (empty) part.
        if (!wroteAny && out == null && full == null) open()
        if (out != null) finishPart()
        full?.let { ready(Part(it, last = true, fullHash)); full = null }
    }

    /** Stops after a failure: closes the open part and hands nothing more over. */
    fun abort() {
        runCatching { out?.close() }; out = null; file = null; full = null; digest.reset()
    }
}

/** Runs [onClose] once the stream is closed, so a downloaded part can be removed as soon as it's been read. */
private class ReleasingStream(input: InputStream, private val onClose: () -> Unit) : FilterInputStream(input) {
    private var closed = false
    override fun close() { if (closed) return; closed = true; try { super.close() } finally { onClose() } }
}
