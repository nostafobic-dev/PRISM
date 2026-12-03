package dev.nostafobic.prism.cloud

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
 * Where the cloud's bytes live. PRISM's implementation is the user's own Telegram channel ([TelegramCloud]); tests
 * use an in-memory one. Message ids grow with time, so they double as the log's order.
 */
interface CloudBackend {
    /** Largest file one message may carry (2000 MiB on a normal account, 4000 MiB with Premium). */
    val maxPart: Long
    suspend fun sendText(text: String): Long
    /** Uploads [file] as a document (Telegram shows the file's own name). [progress] gets bytes sent so far. */
    suspend fun sendFile(file: File, progress: (Long) -> Unit): Long
    /** Downloads the document in message [id]; the copy is removed again with [release]. */
    suspend fun fetch(id: Long, progress: (Long) -> Unit): File
    suspend fun release(id: Long)
    suspend fun delete(ids: List<Long>)
    /** Text messages after [after], oldest first. */
    suspend fun texts(after: Long): List<Pair<Long, String>>
    suspend fun pinned(): Pair<Long, String>?
    suspend fun pin(id: Long)
}

/** Something to upload. [open] is called once. [size] may be -1 when unknown. */
class CloudSource(
    val name: String, val size: Long, val mime: String, val modified: Long,
    val open: () -> InputStream,
    val thumbnail: (() -> ByteArray?)? = null,
    val width: Int = 0, val height: Int = 0, val durationMs: Long = 0,
    /** A stable id for camera-roll items so they aren't uploaded twice. */
    val source: String? = null,
)

/** The upload or download didn't complete; nothing half-done is left in the tree. */
class CloudTransferException(message: String, cause: Throwable? = null) : Exception(message, cause)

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
) {
    @Volatile var index: CloudIndex = index
        private set
    private val lock = Mutex()
    /** Bumped whenever the tree changes, for the UI. */
    @Volatile var version = 0L
        private set
    /** Sees channel texts that aren't this space's log entries (the Safe's keychain, for one). */
    @Volatile var onOtherText: ((Long, String) -> Unit)? = null

    /** Whether files in a new folder default to encrypted. Safe folders always are. */
    fun encrypts(folder: String) = safe || index.encrypts(folder)

    /** Reads new log entries from the channel. Returns true when the tree changed. */
    suspend fun sync(): Boolean = lock.withLock {
        var changed = false
        for ((id, text) in backend.texts(index.last)) {
            val op = CloudMessages.readOp(masterKey, text, safe)
            if (op == null) { onOtherText?.invoke(id, text); continue }
            if (index.apply(op, id)) changed = true
        }
        if (changed) version++
        changed
    }

    private suspend fun commit(op: CloudOp): Long {
        val message = backend.sendText(CloudMessages.op(masterKey, op, safe))
        lock.withLock { if (index.apply(op, message)) version++ }
        return message
    }

    suspend fun makeFolder(parent: String, name: String, encrypted: Boolean = encrypts(parent)): CloudNode {
        val op = CloudOp.MakeFolder(CloudOp.newId(), parent, index.freeName(parent, CloudOp.cleanName(name)), safe || encrypted)
        commit(op)
        return index.get(op.id) ?: throw CloudTransferException("The folder couldn't be created.")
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
        commit(CloudOp.Move(id, parent))
    }

    /** Removes [id] (and everything inside it) from the tree and deletes its messages from the channel. */
    suspend fun delete(id: String) {
        val node = index.get(id) ?: return
        val gone = (index.descendants(id) + id).mapNotNull { index.get(it) }
        commit(CloudOp.Remove(id))
        val messages = gone.flatMap { it.parts + listOfNotNull(it.thumb) + it.message }.filter { it != 0L }
        if (messages.isNotEmpty() && node.id.isNotEmpty()) runCatching { backend.delete(messages) }
    }

    /**
     * Uploads [source] into [parent]. Encrypted files are encrypted while they're read, in parts of at most
     * [encryptedPart] bytes; at most two parts are on disk at once. [progress] gets (bytes sent, total).
     */
    suspend fun upload(source: CloudSource, parent: String, progress: (Long, Long) -> Unit = { _, _ -> }): CloudNode = coroutineScope {
        val encrypted = encrypts(parent)
        val key = if (encrypted) CloudCrypto.randomKey() else null
        val limit = if (encrypted) minOf(encryptedPart, backend.maxPart) else backend.maxPart
        val total = if (source.size < 0) -1 else if (encrypted) CloudCrypto.encryptedSize(source.size) else source.size
        val work = File(temp, "up-" + CloudOp.newId()).apply { mkdirs() }
        val name = index.freeName(parent, CloudOp.cleanName(source.name))
        val digest = CloudCrypto.sha256()
        val parts = Channel<File>(Channel.RENDEZVOUS)
        var plainBytes = 0L
        val sent = mutableListOf<Long>()
        var writer: kotlinx.coroutines.Deferred<Unit>? = null
        try {
            writer = async(Dispatchers.IO) {
                try {
                    val partName: (Int) -> String = { i ->
                        if (encrypted) CloudCrypto.b64(CloudCrypto.randomBytes(9)).replace('-', 'x').replace('_', 'y') + ".prsm"
                        else if (total in 0..limit) sanitize(name) else sanitize(name) + ".%03d".format(i + 1)
                    }
                    PartWriter(work, limit, partName) { file -> if (parts.trySendBlocking(file).isFailure) throw CancellationException("Upload stopped.") }.use { out ->
                        source.open().use { input ->
                            if (key != null) CloudCrypto.encrypt(key, input, out) { b, n -> digest.update(b, 0, n); plainBytes += n }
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
                    }
                } finally { parts.close() }
            }
            var done = 0L
            for (part in parts) {
                ensureActive()
                val base = done
                val length = part.length()
                sent += backend.sendFile(part) { progress(base + it, total) }
                done += length
                part.delete()
            }
            writer.await()
            if (source.size >= 0 && plainBytes != source.size) throw CloudTransferException("The file changed while it was being uploaded.")
            val thumb = source.thumbnail?.let { make -> runCatching { make() }.getOrNull() }?.let { bytes ->
                val file = File(work, if (encrypted) CloudCrypto.b64(CloudCrypto.randomBytes(9)).replace('-', 'x').replace('_', 'y') + ".prsm" else "thumb-${sanitize(name)}.jpg")
                if (key != null) file.outputStream().use { out -> CloudCrypto.encrypt(key, bytes.inputStream(), out) } else file.writeBytes(bytes)
                runCatching { backend.sendFile(file) {} }.getOrNull().also { file.delete() }
            }
            val op = CloudOp.AddFile(CloudOp.newId(), parent, name, plainBytes, source.mime, source.modified,
                digest.digest().joinToString("") { "%02x".format(it) }, encrypted, key, sent.toList(), thumb,
                source.width, source.height, source.durationMs, source.source)
            commit(op)
            index.get(op.id) ?: throw CloudTransferException("The upload couldn't be recorded.")
        } catch (e: Throwable) {
            // Don't leave orphaned parts in the channel.
            if (sent.isNotEmpty()) withContext(kotlinx.coroutines.NonCancellable) { runCatching { backend.delete(sent) } }
            throw if (e is CancellationException || e is CloudTransferException) e else CloudTransferException(e.message ?: "The upload failed.", e)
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
                    if (node.encrypted) CloudCrypto.decrypt(node.key ?: throw CloudLockedException("This file has no key."), it, checked)
                    else it.copyTo(checked, 1 shl 16)
                }
                checked.flush()
                val sha = digest.digest().joinToString("") { b -> "%02x".format(b) }
                if (node.sha256.isNotEmpty() && sha != node.sha256) throw CloudTransferException("The downloaded file doesn't match what was uploaded.")
            }
        } finally {
            files.forEach { (id, _) -> runCatching { backend.release(id) } }
        }
    }

    /** The small preview stored with [node], or null. */
    suspend fun thumbnail(node: CloudNode): ByteArray? {
        val id = node.thumb ?: return null
        val file = backend.fetch(id) {}
        try {
            return withContext(Dispatchers.IO) {
                if (node.encrypted) node.key?.let { key -> java.io.ByteArrayOutputStream().also { out -> file.inputStream().use { CloudCrypto.decrypt(key, it, out) } }.toByteArray() }
                else file.readBytes()
            }
        } finally { runCatching { backend.release(id) } }
    }

    companion object {
        fun sanitize(name: String) = name.replace(Regex("[\\u0000-\\u001f/\\\\:*?\"<>|]"), "_").take(120).ifBlank { "file" }
    }
}

/** Cuts a stream into numbered files of at most [limit] bytes and hands each one over when it's complete. */
private class PartWriter(private val dir: File, private val limit: Long, private val name: (Int) -> String, private val ready: (File) -> Unit) : OutputStream() {
    private var index = 0
    private var out: OutputStream? = null
    private var file: File? = null
    private var written = 0L
    private var wroteAny = false

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        var o = off
        var l = len
        while (l > 0) {
            if (out == null) open()
            val n = minOf(l.toLong(), limit - written).toInt()
            out!!.write(b, o, n); written += n; o += n; l -= n; wroteAny = true
            if (written == limit) finishPart()
        }
    }

    private fun open() {
        file = File(dir, name(index++))
        out = file!!.outputStream().buffered(1 shl 16)
        written = 0
    }

    private fun finishPart() {
        out?.close(); out = null
        file?.let(ready); file = null
    }

    override fun close() {
        // An empty plain file still becomes one (empty) part.
        if (!wroteAny && out == null) open()
        if (out != null) finishPart()
    }
}

/** Runs [onClose] once the stream is closed, so a downloaded part can be removed as soon as it's been read. */
private class ReleasingStream(input: InputStream, private val onClose: () -> Unit) : FilterInputStream(input) {
    private var closed = false
    override fun close() { if (closed) return; closed = true; try { super.close() } finally { onClose() } }
}
