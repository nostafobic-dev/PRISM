package dev.nostafobic.qefto.cloud

import dev.nostafobic.qefto.QeftoLog
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream

/**
 * The checkup's part 1 (N-365): the cloud's (or the Safe's) list of files as kept on this phone, in a file of its own.
 * It was one text inside a SharedPreferences: rebuilt whole for every save (about 110 MB of short-lived memory at 10,000
 * files) and held in memory as long as Qefto ran. Here items are written and read one after another, [CHUNK] bytes at a
 * time, so a save needs the same little memory however big the cloud is.
 *
 * Protected as before: AES-256-GCM, under the phone's Keystore key (the cloud) or the Safe's own key (the Safe). Every
 * save makes a new random key for its chunks and stores it sealed by that key (`wrap`). Each chunk's purpose holds its
 * number and whether it's the last, so chunks can't be swapped, dropped or cut off without the read failing.
 *
 * It's only a copy of what the channel holds: a missing, damaged or older file costs reading some messages again.
 */
internal class CloudIndexFile(private val file: File) {
    /** Raised by [delete], so a save that began before can't put the list of a cloud that was signed out back. */
    @Volatile var epoch = 0
        private set
    private val lock = Any()
    private val writing = Any()

    /** Saves [index], replacing the last save in one step. Nothing is kept if [delete] was called since [since]. */
    fun write(index: CloudIndex, since: Int = epoch, wrap: (ByteArray) -> ByteArray): Unit = synchronized(writing) {
        val folder = requireNotNull(file.parentFile)
        folder.mkdirs()
        val part = File(folder, file.name + ".part")
        val key = CloudCrypto.randomKey()
        try {
            FileOutputStream(part).use { raw ->
                val out = DataOutputStream(raw.buffered())
                out.writeInt(MAGIC)
                out.writeByte(FORMAT)
                val wrapped = wrap(key)
                out.writeInt(wrapped.size); out.write(wrapped)
                val sealed = Chunks(key, out)
                val data = DataOutputStream(sealed)
                val (last, nodes) = index.whole()
                data.writeLong(last); data.writeInt(nodes.size)
                for (n in nodes) { data.node(n); sealed.passOn() }
                sealed.finish()
                out.flush()
                raw.fd.sync()
            }
            synchronized(lock) {
                if (epoch == since && !part.renameTo(file)) throw IOException("The list couldn't be put in place.")
            }
        } finally { key.fill(0); part.delete() }
        Unit
    }

    /** The saved list; null when there's none or it can't be opened or isn't whole. */
    fun read(unwrap: (ByteArray) -> ByteArray?): CloudIndex? {
        if (!file.isFile) return null
        return runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                require(input.readInt() == MAGIC && input.readByte().toInt() == FORMAT) { "Not a saved list." }
                val key = unwrap(input.block(MAX_KEY)) ?: return null
                try {
                    val data = DataInputStream(Opened(key, input))
                    val last = data.readLong()
                    val count = data.readInt()
                    // The same folder id or file type is written with every item: one text of each is kept.
                    val seen = HashMap<String, String>()
                    val nodes = ArrayList<CloudNode>(count.coerceIn(0, 1 shl 16))
                    repeat(count) { nodes += data.node(seen) }
                    require(data.read() < 0) { "More than the list." }
                    CloudIndex.of(last, nodes)
                } finally { key.fill(0) }
            }
        }.getOrNull()
    }

    fun delete() = synchronized(lock) { epoch++; file.delete(); Unit }

    /** Gathers what's written and passes it on in sealed chunks. */
    private class Chunks(private val key: ByteArray, private val out: DataOutputStream) : ByteArrayOutputStream(CHUNK + 4096) {
        private var number = 0

        /** Between items: a chunk goes out once there's enough for one. */
        fun passOn() { if (count >= CHUNK) send(last = false) }
        fun finish() = send(last = true)

        private fun send(last: Boolean) {
            val sealed = CloudCrypto.seal(key, toByteArray(), purpose(number++, last))
            out.writeBoolean(last)
            out.writeInt(sealed.size); out.write(sealed)
            buf.fill(0, 0, count)
            reset()
        }
    }

    /** The chunks [Chunks] wrote, opened one at a time as they're read. */
    private class Opened(private val key: ByteArray, private val input: DataInputStream) : InputStream() {
        private var chunk = ByteArray(0)
        private var at = 0
        private var number = 0
        private var ended = false

        private fun more(): Boolean {
            while (at == chunk.size) {
                if (ended) return false
                val last = input.readBoolean()
                chunk = CloudCrypto.open(key, input.block(MAX_CHUNK), purpose(number++, last))
                at = 0
                ended = last
            }
            return true
        }

        override fun read(): Int = if (more()) chunk[at++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!more()) return -1
            val n = minOf(len, chunk.size - at)
            System.arraycopy(chunk, at, b, off, n)
            at += n
            return n
        }
    }

    companion object {
        private const val MAGIC = 0x51494458 // "QIDX"
        private const val FORMAT = 1
        private const val CHUNK = 64 * 1024
        private const val MAX_KEY = 4096
        private const val MAX_CHUNK = 16 shl 20
        private const val MAX_TEXT = 1 shl 20

        private fun purpose(number: Int, last: Boolean) = "qefto-index-file-v1:$number:${if (last) "end" else "more"}"

        private const val FOLDER = 1
        private const val ENCRYPTED = 2
        private const val KEY = 4
        private const val THUMB = 8
        private const val SOURCE = 16
        /** The SHA-256 is the usual 64 lower-case hex digits: written as its 32 bytes. */
        private const val HEX = 32

        private fun DataOutputStream.node(n: CloudNode) {
            val hash = if (n.sha256.length == 64 && n.sha256.all { it in '0'..'9' || it in 'a'..'f' }) bytesOf(n.sha256) else null
            writeByte((if (n.folder) FOLDER else 0) or (if (n.encrypted) ENCRYPTED else 0) or (if (n.key != null) KEY else 0) or
                (if (n.thumb != null) THUMB else 0) or (if (n.source != null) SOURCE else 0) or (if (hash != null) HEX else 0))
            text(n.id); text(n.parent); text(n.name)
            writeLong(n.at); writeLong(n.message)
            if (n.folder) return
            writeLong(n.size); text(n.mime); writeLong(n.modified)
            if (hash != null) write(hash) else text(n.sha256)
            n.key?.let { writeInt(it.size); write(it) }
            writeInt(n.parts.size); n.parts.forEach(::writeLong)
            n.thumb?.let(::writeLong)
            writeInt(n.width); writeInt(n.height); writeLong(n.durationMs)
            n.source?.let { text(it) }
            writeLong(n.thumbAt); writeLong(n.thumbLength)
        }

        private fun DataInputStream.node(seen: HashMap<String, String>): CloudNode {
            val flags = readUnsignedByte()
            fun has(flag: Int) = flags and flag != 0
            fun shared(text: String) = seen.getOrPut(text) { text }
            val id = text().let { if (has(FOLDER)) shared(it) else it }
            val parent = shared(text())
            val name = text()
            val at = readLong(); val message = readLong()
            if (has(FOLDER)) return CloudNode(id, parent, name, true, has(ENCRYPTED), at = at, message = message)
            val size = readLong(); val mime = shared(text()); val modified = readLong()
            val sha256 = if (has(HEX)) hexOf(ByteArray(32).also(::readFully)) else text()
            val key = if (has(KEY)) block(MAX_KEY) else null
            val count = readInt()
            require(count in 0..MAX_TEXT) { "Too many parts." }
            val parts = if (count == 1) listOf(readLong()) else List(count) { readLong() }
            val thumb = if (has(THUMB)) readLong() else null
            val width = readInt(); val height = readInt(); val duration = readLong()
            val source = if (has(SOURCE)) text() else null
            return CloudNode(id, parent, name, false, has(ENCRYPTED), size, mime, modified, sha256, key, parts, thumb, width, height, duration,
                source, at, message, readLong(), readLong())
        }

        private fun DataOutputStream.text(value: String) { val bytes = value.toByteArray(); writeInt(bytes.size); write(bytes) }
        private fun DataInputStream.text() = String(block(MAX_TEXT))
        private fun DataInputStream.block(most: Int): ByteArray {
            val size = readInt()
            require(size in 0..most) { "Damaged list." }
            return ByteArray(size).also(::readFully)
        }

        private fun bytesOf(hex: String) = ByteArray(hex.length / 2) { ((hex[it * 2].digitToInt(16) shl 4) or hex[it * 2 + 1].digitToInt(16)).toByte() }
        private fun hexOf(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            bytes.forEachIndexed { i, b -> out[i * 2] = DIGITS[(b.toInt() shr 4) and 15]; out[i * 2 + 1] = DIGITS[b.toInt() and 15] }
            return String(out)
        }
        private const val DIGITS = "0123456789abcdef"
    }
}

/** Runs [save] for what this channel is told: soon after the first change, then at most every few seconds while more come. */
internal suspend fun kotlinx.coroutines.channels.Channel<Unit>.paced(soonMs: Long = 800, everyMs: Long = 4_000, save: () -> Unit) {
    for (change in this) {
        kotlinx.coroutines.delay(soonMs)
        // What changed while it waited is in this save too.
        tryReceive()
        val started = System.nanoTime()
        save()
        // A big list on a slow phone takes longer to save: never more than about a twentieth of the time.
        kotlinx.coroutines.delay(maxOf(everyMs, (System.nanoTime() - started) / 1_000_000 * 20))
    }
}

// ---------------------------------------------------------------------------------------------
// Cloud: its list and the Safe's (Cloud.kt holds the files and what asks for a save)
// ---------------------------------------------------------------------------------------------

/** Saves the open cloud's list. The old one inside the settings ([Cloud.INDEX], before N-365) goes once this one is there. */
internal fun Cloud.saveIndex() {
    val since = indexFile.epoch
    val engine = engine ?: return
    runCatching {
        indexFile.write(engine.index, since) { secrets.seal(it).toByteArray() }
        if (secrets.plain(Cloud.INDEX) != null) secrets.clear(Cloud.INDEX)
    }.onFailure { QeftoLog.w("cloud", "The file list couldn't be saved on this phone: ${it.javaClass.simpleName}") }
}

/** The cloud's list saved on this phone (the newer one, should an old build have left its own), or null. */
internal fun Cloud.savedIndex(): CloudIndex? {
    val old = if (secrets.plain(Cloud.INDEX) == null) null
        else runCatching { secrets.get(Cloud.INDEX)?.let { CloudIndex.read(JSONObject(String(it))) } }.getOrNull()
    return listOfNotNull(indexFile.read { secrets.open(String(it)) }, old).maxByOrNull { it.last }
}

/**
 * Saves the open Safe's list, under a copy of the Safe's key. Locking the Safe wipes its key where it stands; before
 * N-365 a save still at work then could seal the list with the wiped key, all zeros, which protects nothing. The key is
 * wiped only after it stops being [Cloud.safeKey], so a copy taken while it still is one is whole.
 */
internal fun Cloud.saveSafeIndex() {
    val since = safeIndexFile.epoch
    val engine = safeEngine ?: return
    val held = safeKey ?: return
    val key = held.copyOf()
    try {
        if (safeKey === held) saveSafeIndex(engine, key, since)
    } finally { key.fill(0) }
}

internal fun Cloud.saveSafeIndex(engine: CloudEngine, key: ByteArray, since: Int = safeIndexFile.epoch) {
    runCatching {
        safeIndexFile.write(engine.index, since) { CloudCrypto.seal(key, it, Cloud.SAFE_INDEX_PURPOSE) }
        if (secrets.plain(Cloud.SAFE_INDEX) != null) secrets.clear(Cloud.SAFE_INDEX)
    }.onFailure { QeftoLog.w("safe", "The Safe's list couldn't be saved on this phone: ${it.javaClass.simpleName}") }
}

/** The Safe's list saved on this phone, opened with the Safe's [key], or null. */
internal fun Cloud.savedSafeIndex(key: ByteArray): CloudIndex? {
    val old = secrets.plain(Cloud.SAFE_INDEX)?.let {
        runCatching { CloudIndex.read(JSONObject(String(CloudCrypto.open(key, CloudCrypto.unb64(it), Cloud.SAFE_INDEX_PURPOSE)))) }.getOrNull()
    }
    val kept = safeIndexFile.read { runCatching { CloudCrypto.open(key, it, Cloud.SAFE_INDEX_PURPOSE) }.getOrNull() }
    return listOfNotNull(kept, old).maxByOrNull { it.last }
}

/** Signed out, or a new cloud started: neither list stays on this phone. */
internal fun Cloud.forgetIndexes() { indexFile.delete(); safeIndexFile.delete() }
