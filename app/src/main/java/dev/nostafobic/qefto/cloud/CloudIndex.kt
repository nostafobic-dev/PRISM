package dev.nostafobic.qefto.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/*
 * The cloud's folder tree is a log of small operations, each sent as one message to the QEFTO Cloud channel and
 * encrypted with the master key (decision N-31). Since beta14 an upload's entry usually rides in the caption of the
 * file's own (last) message, and a batch's previews arrive in one pack whose caption says which preview is whose,
 * so a file costs about one message instead of three (N-49). Replaying the log in message order rebuilds the tree on any phone
 * signed into the same account, so two phones stay in step without a server and nothing is ever overwritten.
 */

/** One change to the tree. [at] is the phone's clock, kept for display only; order comes from the channel. */
sealed interface CloudOp {
    val id: String
    val at: Long

    data class MakeFolder(override val id: String, val parent: String, val name: String, val encrypted: Boolean,
        override val at: Long = System.currentTimeMillis()) : CloudOp

    /**
     * A finished upload. [parts] are the channel messages holding the file's bytes in order; a 0 among them means
     * the message this entry rides in (its caption). [key] is the file's own key when it is encrypted (it travels
     * only inside this encrypted entry). [thumb] holds a small preview: the whole message, or [thumbLength] bytes
     * from [thumbAt] when it's one of a pack's previews.
     */
    data class AddFile(
        override val id: String, val parent: String, val name: String, val size: Long, val mime: String,
        val modified: Long, val sha256: String, val encrypted: Boolean, val key: ByteArray?, val parts: List<Long>,
        val thumb: Long? = null, val width: Int = 0, val height: Int = 0, val durationMs: Long = 0,
        /** Set by camera-roll backup so the same photo isn't uploaded twice. */
        val source: String? = null,
        override val at: Long = System.currentTimeMillis(),
        val thumbAt: Long = -1, val thumbLength: Long = 0,
    ) : CloudOp {
        override fun equals(other: Any?) = other is AddFile && id == other.id && parts == other.parts && sha256 == other.sha256
        override fun hashCode() = id.hashCode()
    }

    data class Rename(override val id: String, val name: String, override val at: Long = System.currentTimeMillis()) : CloudOp
    data class Move(override val id: String, val parent: String, override val at: Long = System.currentTimeMillis()) : CloudOp
    data class Remove(override val id: String, override val at: Long = System.currentTimeMillis()) : CloudOp

    /**
     * Previews for files already in the tree, packed one after another into one document (beta14): [items] are
     * (file id, offset, length). [pack] is that document's message, or 0 for the message this entry rides in.
     */
    data class SetThumbs(override val id: String, val items: List<Triple<String, Long, Long>>, val pack: Long = 0,
        override val at: Long = System.currentTimeMillis()) : CloudOp

    /** The Safe was deleted (beta19): other phones forget the Safe's keys they kept. Changes nothing in the tree. */
    data class SafeReset(override val id: String, override val at: Long = System.currentTimeMillis()) : CloudOp

    /**
     * beta72 (N-163): the whole tree as it was once every entry up to message [upTo] was applied, sealed in the document
     * this entry rides with as its caption. [nodes] and [sha256] (of the tree's text) let a reader check it's complete.
     * After writing one, QEFTO deletes the plain entries it covers, so the log stays short.
     */
    data class Checkpoint(override val id: String, val upTo: Long, val nodes: Int, val sha256: String,
        override val at: Long = System.currentTimeMillis()) : CloudOp

    fun json(): JSONObject = when (this) {
        is MakeFolder -> JSONObject().put("op", "mkdir").put("id", id).put("parent", parent).put("name", name).put("enc", encrypted)
        is AddFile -> JSONObject().put("op", "file").put("id", id).put("parent", parent).put("name", name).put("size", size)
            .put("mime", mime).put("mtime", modified).put("sha256", sha256).put("enc", encrypted)
            .put("parts", JSONArray(parts)).apply {
                key?.let { put("key", CloudCrypto.b64(it)) }
                thumb?.let { put("thumb", it) }
                if (width > 0) put("w", width)
                if (height > 0) put("h", height)
                if (durationMs > 0) put("dur", durationMs)
                source?.let { put("src", it) }
                if (thumbLength > 0) { put("ta", thumbAt); put("tl", thumbLength) }
            }
        is Rename -> JSONObject().put("op", "rename").put("id", id).put("name", name)
        is Move -> JSONObject().put("op", "move").put("id", id).put("parent", parent)
        is Remove -> JSONObject().put("op", "rm").put("id", id)
        is SafeReset -> JSONObject().put("op", "safereset").put("id", id)
        is Checkpoint -> JSONObject().put("op", "ckpt").put("id", id).put("upTo", upTo).put("n", nodes).put("sha256", sha256)
        is SetThumbs -> JSONObject().put("op", "thumbs").put("id", id).put("pack", pack)
            .put("items", JSONArray(items.map { (file, offset, length) -> JSONArray(listOf(file, offset, length)) }))
    }.put("at", at)

    companion object {
        fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)

        fun read(o: JSONObject): CloudOp {
            val id = o.getString("id")
            require(id.isNotBlank() && id.length <= 64) { "Bad id." }
            val at = o.optLong("at")
            return when (o.getString("op")) {
                "mkdir" -> MakeFolder(id, o.getString("parent"), cleanName(o.getString("name")), o.getBoolean("enc"), at)
                "file" -> AddFile(
                    id, o.getString("parent"), cleanName(o.getString("name")), o.getLong("size"), o.optString("mime", "application/octet-stream"),
                    o.optLong("mtime"), o.optString("sha256"), o.getBoolean("enc"),
                    o.optString("key").takeIf { it.isNotEmpty() }?.let(CloudCrypto::unb64),
                    o.getJSONArray("parts").let { a -> (0 until a.length()).map { a.getLong(it) } },
                    if (o.has("thumb")) o.getLong("thumb") else null, o.optInt("w"), o.optInt("h"), o.optLong("dur"),
                    o.optString("src").takeIf { it.isNotEmpty() }, at, o.optLong("ta", -1), o.optLong("tl"),
                )
                "rename" -> Rename(id, cleanName(o.getString("name")), at)
                "move" -> Move(id, o.getString("parent"), at)
                "rm" -> Remove(id, at)
                "safereset" -> SafeReset(id, at)
                "ckpt" -> Checkpoint(id, o.getLong("upTo"), o.getInt("n"), o.getString("sha256"), at)
                "thumbs" -> SetThumbs(id, o.getJSONArray("items").let { a ->
                    (0 until minOf(a.length(), 200)).map { a.getJSONArray(it).let { t -> Triple(t.getString(0), t.getLong(1), t.getLong(2)) } }
                }, o.optLong("pack"), at)
                else -> throw IllegalArgumentException("Unknown operation.")
            }
        }

        /** Names can't contain path separators or control characters and are at most 255 characters. */
        fun cleanName(name: String): String =
            name.replace(Regex("[\\u0000-\\u001f/\\\\]"), "_").trim().take(255).ifBlank { "Untitled" }
    }
}

/** The text form of log entries and the keychain as they appear in the channel. */
object CloudMessages {
    // 2.1.0-rc6 (owner, N-342 Q2 C): entries and keychains are written with the app's name. PRISM's labels, in every
    // channel made up to rc5, are read forever and turned into these in the background ([relabelled]). The purposes
    // inside the encryption keep PRISM's name: renamed, nothing already sealed would open.
    const val OP = "qefto:op1:"
    const val SAFE_OP = "qefto:sop1:"
    const val KEYCHAIN = "qefto:key1:"
    const val SAFE_KEYCHAIN = "qefto:skey1:"
    const val LEGACY_OP = "prism:op1:"
    const val LEGACY_SAFE_OP = "prism:sop1:"
    const val LEGACY_KEYCHAIN = "prism:key1:"
    const val LEGACY_SAFE_KEYCHAIN = "prism:skey1:"
    private const val OP_PURPOSE = "prism-cloud-op-v1"
    private const val SAFE_OP_PURPOSE = "prism-safe-op-v1"
    /** PRISM's label → today's. */
    private val RENAMED = mapOf(LEGACY_OP to OP, LEGACY_SAFE_OP to SAFE_OP, LEGACY_KEYCHAIN to KEYCHAIN, LEGACY_SAFE_KEYCHAIN to SAFE_KEYCHAIN)

    /** What follows [label] (today's) or its old spelling at the start of [text]; null when it starts with neither. */
    private fun body(text: String, label: String): String? {
        if (text.startsWith(label)) return text.substring(label.length)
        val old = RENAMED.entries.first { it.value == label }.key
        return if (text.startsWith(old)) text.substring(old.length) else null
    }

    /** Whether [text] is a log entry of the main cloud (or the Safe's), whichever name it carries. */
    fun isOp(text: String, safe: Boolean = false) = body(text, if (safe) SAFE_OP else OP) != null
    /** Whether [text] is the cloud's (or the Safe's) keychain, whichever name it carries. */
    fun isKeychain(text: String, safe: Boolean = false) = body(text, if (safe) SAFE_KEYCHAIN else KEYCHAIN) != null

    /** [text] with today's label in place of PRISM's, the rest unchanged; null when it doesn't start with one of PRISM's. */
    fun relabelled(text: String): String? = RENAMED.entries.firstOrNull { text.startsWith(it.key) }?.let { it.value + text.substring(it.key.length) }

    fun op(masterKey: ByteArray, op: CloudOp, safe: Boolean = false): String =
        (if (safe) SAFE_OP else OP) + CloudCrypto.b64(CloudCrypto.seal(masterKey, op.json().toString().toByteArray(), if (safe) SAFE_OP_PURPOSE else OP_PURPOSE))

    /** The operation in [text], or null when the text isn't one (or is the other space's, or can't be opened). */
    fun readOp(masterKey: ByteArray, text: String, safe: Boolean = false): CloudOp? {
        val sealed = body(text, if (safe) SAFE_OP else OP) ?: return null
        return runCatching {
            val plain = CloudCrypto.open(masterKey, CloudCrypto.unb64(sealed.trim()), if (safe) SAFE_OP_PURPOSE else OP_PURPOSE)
            CloudOp.read(JSONObject(String(plain)))
        }.getOrNull()
    }

    fun keychain(keychain: Keychain, safe: Boolean = false) = (if (safe) SAFE_KEYCHAIN else KEYCHAIN) + CloudCrypto.b64(keychain.json().toByteArray())
    fun readKeychain(text: String, safe: Boolean = false): Keychain? {
        val encoded = body(text, if (safe) SAFE_KEYCHAIN else KEYCHAIN) ?: return null
        return runCatching { Keychain.read(String(CloudCrypto.unb64(encoded.trim()))) }.getOrNull()
    }
}

/** A folder or file in the tree. [message] is the log message that created it (folders) or its upload entry (files). */
data class CloudNode(
    val id: String, val parent: String, val name: String, val folder: Boolean, val encrypted: Boolean,
    val size: Long = 0, val mime: String = "", val modified: Long = 0, val sha256: String = "",
    val key: ByteArray? = null, val parts: List<Long> = emptyList(), val thumb: Long? = null,
    val width: Int = 0, val height: Int = 0, val durationMs: Long = 0, val source: String? = null,
    val at: Long = 0, val message: Long = 0,
    /** Where this file's preview sits inside the [thumb] message when that's a pack (beta14); -1 for the whole message. */
    val thumbAt: Long = -1, val thumbLength: Long = 0,
) {
    val kind: Kind get() = when {
        folder -> Kind.Folder
        mime.startsWith("image/") -> Kind.Image
        mime.startsWith("video/") -> Kind.Video
        mime.startsWith("audio/") -> Kind.Audio
        // beta50: some apps hand over a song as a plain "binary file", which put it under Documents instead of Audio.
        mime.isBlank() || mime in GENERIC -> byName(name)
        else -> Kind.File
    }
    enum class Kind { Folder, Image, Video, Audio, File }

    companion object {
        private val GENERIC = setOf("application/octet-stream", "binary/octet-stream", "application/ogg", "application/x-ogg", "application/unknown")
        private val AUDIO = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "amr", "mka", "aif", "aiff", "alac", "m4b")
        private val VIDEO = setOf("mp4", "m4v", "mkv", "webm", "mov", "avi", "3gp", "ts", "flv", "wmv", "mpg", "mpeg")
        private val IMAGE = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "avif")

        /** The kind a file's extension says, for files sent without a useful type (beta50). */
        internal fun byName(name: String): Kind = when (name.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)) {
            in AUDIO -> Kind.Audio
            in VIDEO -> Kind.Video
            in IMAGE -> Kind.Image
            else -> Kind.File
        }
    }

    override fun equals(other: Any?) = other is CloudNode && id == other.id && parent == other.parent && name == other.name &&
        folder == other.folder && encrypted == other.encrypted && parts == other.parts && thumb == other.thumb && message == other.message &&
        thumbAt == other.thumbAt
    override fun hashCode() = id.hashCode()
}

/**
 * The tree rebuilt from the log. The root is the empty id and is encrypted. Applying is idempotent and tolerant:
 * entries about unknown items are ignored, and moving a folder into itself or its own subfolder is refused.
 *
 * The checkup's part 1 (N-365): uploads and the channel change the tree on background threads while the screens read it
 * on the main one. Everything here takes [lock] for a moment, and what's handed out ([all], [children], …) is a list of
 * its own that no later change touches; before, a screen drawn just as an upload finished could close Qefto
 * (ConcurrentModificationException). Each folder's items are kept beside the tree ([inside]), so a folder is listed,
 * counted or deleted without going through the whole cloud.
 */
class CloudIndex {
    private val lock = Any()
    private val nodes = LinkedHashMap<String, CloudNode>()
    /** The ids directly in each folder, in the order they came. */
    private val inside = HashMap<String, ArrayList<String>>()
    /** Every item, as [all] last handed it out; null once the tree has changed. */
    private var copy: List<CloudNode>? = null
    /** Highest channel message applied. */
    @Volatile var last: Long = 0
        private set

    val size get() = synchronized(lock) { nodes.size }
    fun get(id: String) = synchronized(lock) { nodes[id] }
    /** Every item, as the tree is now. */
    fun all(): List<CloudNode> = synchronized(lock) { copy ?: java.util.Collections.unmodifiableList(ArrayList(nodes.values)).also { copy = it } }

    /** Adds [node], or puts it in the place of the one with its id. Under [lock]. */
    private fun put(node: CloudNode) {
        val old = nodes.put(node.id, node)
        copy = null
        if (old?.parent == node.parent) return
        if (old != null) inside[old.parent]?.remove(node.id)
        inside.getOrPut(node.parent) { ArrayList(4) }.add(node.id)
    }

    /** Applies [op] from channel message [message]. Returns true when the tree changed. */
    fun apply(op: CloudOp, message: Long): Boolean = synchronized(lock) {
        if (message > last) last = message
        when (op) {
            is CloudOp.MakeFolder -> {
                if (nodes.containsKey(op.id) || !exists(op.parent)) false
                else { put(CloudNode(op.id, op.parent, op.name, true, op.encrypted, at = op.at, message = message)); true }
            }
            is CloudOp.AddFile -> {
                if (nodes.containsKey(op.id) || !exists(op.parent)) false
                else {
                    // A 0 part is the message this entry rides in (beta14).
                    put(CloudNode(op.id, op.parent, op.name, false, op.encrypted, op.size, op.mime, op.modified, op.sha256,
                        op.key, op.parts.map { if (it == 0L) message else it }, op.thumb, op.width, op.height, op.durationMs, op.source,
                        op.at, message, op.thumbAt, op.thumbLength))
                    true
                }
            }
            is CloudOp.Rename -> nodes[op.id]?.let { put(it.copy(name = op.name)); true } ?: false
            is CloudOp.Move -> {
                val node = nodes[op.id]
                if (node == null || !exists(op.parent) || op.parent == op.id || (node.folder && isInside(op.parent, op.id))) false
                else { put(node.copy(parent = op.parent)); true }
            }
            is CloudOp.Remove -> {
                val node = nodes[op.id]
                if (node == null) false else {
                    (descendants(op.id) + op.id).forEach { nodes.remove(it); inside.remove(it) }
                    inside[node.parent]?.remove(op.id)
                    copy = null
                    true
                }
            }
            is CloudOp.SafeReset -> false
            // Read by the engine, which swaps in the whole tree it holds when that's newer than what this phone has.
            is CloudOp.Checkpoint -> false
            is CloudOp.SetThumbs -> {
                val pack = if (op.pack != 0L) op.pack else message
                var changed = false
                for ((file, offset, length) in op.items) {
                    val node = nodes[file]?.takeIf { !it.folder && offset >= 0 && length > 0 } ?: continue
                    put(node.copy(thumb = pack, thumbAt = offset, thumbLength = length))
                    changed = true
                }
                changed
            }
        }
    }

    private fun exists(id: String) = id == ROOT || nodes[id]?.folder == true

    /** True when [id] is [ancestor] or lies anywhere below it. */
    fun isInside(id: String, ancestor: String): Boolean = synchronized(lock) {
        var cursor: String? = id
        var guard = 0
        while (cursor != null && cursor != ROOT && guard++ < 10_000) {
            if (cursor == ancestor) return true
            cursor = nodes[cursor]?.parent
        }
        ancestor == ROOT
    }

    /** What's directly in [parent], in the order it came. */
    private fun items(parent: String): List<CloudNode> = synchronized(lock) { inside[parent]?.mapNotNull { nodes[it] }.orEmpty() }

    /** A folder's contents: folders first, then files, each newest first (beta25: dates by default across QEFTO). */
    fun children(parent: String): List<CloudNode> = items(parent)
        .sortedWith(compareByDescending<CloudNode> { it.folder }.thenByDescending { if (it.at > 0) it.at else it.modified }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    fun descendants(id: String): List<String> = under(id).map { it.id }

    /** Everything below [id], however deep. */
    private fun under(id: String): List<CloudNode> = synchronized(lock) {
        val out = ArrayList<CloudNode>()
        val stack = ArrayDeque(listOf(id))
        while (stack.isNotEmpty()) items(stack.removeLast()).forEach { out += it; if (it.folder) stack += it.id }
        out
    }

    /** Folders from the root down to [id] (excluding the root). */
    fun path(id: String): List<CloudNode> = synchronized(lock) {
        val out = mutableListOf<CloudNode>()
        var cursor = nodes[id]
        var guard = 0
        while (cursor != null && guard++ < 10_000) { out += cursor; cursor = nodes[cursor.parent] }
        out.reversed()
    }

    /** Whether new files in [folder] are encrypted. */
    fun encrypts(folder: String) = folder == ROOT || get(folder)?.encrypted ?: true

    /** Total bytes and file count under [folder] (the whole cloud for the root). */
    fun usage(folder: String = ROOT): Pair<Long, Int> {
        val files = (if (folder == ROOT) all() else under(folder)).filter { !it.folder }
        return files.sumOf { it.size } to files.size
    }

    /** Whether any id in the tree is one [unsent] says isn't a sent message (a temporary id saved by mistake, beta17). */
    fun hasUnsentIds(unsent: (Long) -> Boolean): Boolean = unsent(last) ||
        all().any { n -> n.parts.any(unsent) || n.thumb?.let(unsent) == true || (n.message != 0L && unsent(n.message)) }

    /** Sources already backed up (camera roll). */
    fun sources(): Set<String> = all().mapNotNullTo(HashSet()) { it.source }

    /** A name not used by another item in [parent]: "photo.jpg", "photo (2).jpg", … */
    /**
     * rc26 (owner: "it allows the user to create multiple folders with the same name"): what already has [name] in
     * [parent] (folders and files, case aside, as [freeName] counts them), apart from [except]; null when it's free.
     */
    fun taken(parent: String, name: String, except: String? = null): CloudNode? =
        items(parent).firstOrNull { it.id != except && it.name.lowercase() == name.lowercase() }

    fun freeName(parent: String, name: String): String {
        val taken = items(parent).mapTo(HashSet()) { it.name.lowercase() }
        if (name.lowercase() !in taken) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot); val ext = name.substring(dot)
        var n = 2
        while ("$base ($n)$ext".lowercase() in taken) n++
        return "$base ($n)$ext"
    }

    /** Sets the highest message counted as read (a checkpoint's tree, read to the message it covers). */
    internal fun readTo(message: Long) { last = message }

    /** The highest message applied and every item, taken together: a saved list never claims a message whose item it lacks. */
    internal fun whole(): Pair<Long, List<CloudNode>> = synchronized(lock) { last to all() }

    /** The tree as text, for a checkpoint in the channel (and the list on this phone before [CloudIndexFile]). */
    fun json(): JSONObject = whole().let { (last, all) -> JSONObject().put("last", last).put("nodes", JSONArray(all.map { n ->
        JSONObject().put("message", n.message).put("op", (if (n.folder) CloudOp.MakeFolder(n.id, n.parent, n.name, n.encrypted, n.at)
            else CloudOp.AddFile(n.id, n.parent, n.name, n.size, n.mime, n.modified, n.sha256, n.encrypted, n.key, n.parts, n.thumb,
                n.width, n.height, n.durationMs, n.source, n.at, n.thumbAt, n.thumbLength)).json())
    })) }

    companion object {
        const val ROOT = ""

        /** The tree [whole] gave, from the phone's own copy of it ([CloudIndexFile]). */
        internal fun of(last: Long, nodes: List<CloudNode>) = CloudIndex().also { index ->
            synchronized(index.lock) { nodes.forEach(index::put); index.last = last }
        }

        /** Rebuilds an index saved by [json]. Parents are restored before children. */
        fun read(json: JSONObject): CloudIndex {
            val index = CloudIndex()
            val array = json.getJSONArray("nodes")
            val pending = (0 until array.length()).map { array.getJSONObject(it) }.map { it.getLong("message") to CloudOp.read(it.getJSONObject("op")) }.toMutableList()
            var progress = true
            while (pending.isNotEmpty() && progress) {
                progress = false
                val it = pending.iterator()
                while (it.hasNext()) { val (message, op) = it.next(); if (index.apply(op, message)) { it.remove(); progress = true } }
            }
            index.last = maxOf(index.last, json.optLong("last"))
            return index
        }
    }
}
