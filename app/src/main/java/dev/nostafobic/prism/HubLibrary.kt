package dev.nostafobic.prism

import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import org.json.JSONObject

internal data class HubItem(val id: String, val name: String, val mime: String, val file: File, val digest: String,
    val restricted: Boolean = false, val owner: String? = null, val grants: MutableSet<String> = mutableSetOf()) {
    val size get() = file.length()
    fun visible(who: String) = owner == null || who == owner || who == "host"
    fun allowed(who: String) = visible(who) && (!restricted || who == "host" || who == owner || who in grants)
    fun json(who: String) = obj("id" to id, "name" to name, "mime" to mime, "size" to size, "sha256" to digest,
        "private" to restricted, "allowed" to allowed(who))
}
internal class FileOffer(val id: String, val name: String, val mime: String, val size: Long, val from: HubPeer,
    val to: HubPeer, val file: File, var digest: String, val existing: Boolean, val expires: Long) {
    @Volatile var status = "pending"
    @Volatile var offset = 0L
    /** Taken by the host's Receive screen without a code, and saved into Received once complete (beta11). */
    @Volatile var auto = false
    /** The name it was saved under in Received, or a reason it couldn't be. */
    @Volatile var saved = ""
    @Volatile var saveError = ""
    internal var saving = false
    /** [now] makes the lifetime relative, so the browser's clock does not matter. */
    fun json(now: Long = System.currentTimeMillis()) = obj("id" to id, "name" to name, "mime" to mime, "size" to size,
        "from" to from.id, "to" to to.id, "fromName" to from.name, "toName" to to.name, "status" to status,
        "offset" to offset, "sha256" to digest, "ttlMs" to (expires - now).coerceAtLeast(0))
}

internal fun fileScope(itemId: String) = "file:$itemId"

internal class HubLibrary(private val root: File, private val access: HubAccess, private val clock: () -> Long = System::currentTimeMillis) {
    companion object { const val OFFER_LIFETIME = 120_000L }
    private val items = linkedMapOf<String, HubItem>()
    private val offers = linkedMapOf<String, FileOffer>()
    private var closed = false
    private val maxFile = 8L * 1024 * 1024 * 1024
    private val reserve = 32L * 1024 * 1024

    init { check(root.isDirectory || root.mkdirs()) }
    @Synchronized fun list(who: String) = items.values.filter { it.visible(who) }
    @Synchronized fun offered(who: String): List<FileOffer> {
        expire()
        return offers.values.filter { it.from.id == who || it.to.id == who }.asReversed()
    }
    @Synchronized fun expire() {
        offers.values.filter { it.status == "pending" && it.expires <= clock() }.forEach { cancel(it, "expired") }
    }
    private fun ownedFile(name: String): File {
        val dir = File(root, id())
        check(dir.mkdir()) { "Cannot create transfer staging area." }
        return File(dir, sanitizeName(name))
    }
    private fun capacity(size: Long) {
        val reservations = offers.values.filter { !it.existing && it.status in setOf("pending","accepted","transferring") }
            .sumOf { it.size - it.offset }
        insist(size in 0..maxFile && size <= root.usableSpace - reserve - reservations, 413, "There is insufficient storage for this file.")
    }
    fun import(name: String, mime: String, input: InputStream, size: Long?, restricted: Boolean, owner: String? = null): HubItem {
        val target = synchronized(this) {
            insist(!closed && items.size < 100, 409, "The hub library is full or closed.")
            if (size != null && size >= 0) capacity(size)
            ownedFile(name)
        }
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            var total = 0L
            target.outputStream().use { out ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    insist(total <= maxFile && target.usableSpace > reserve, 413, "This file exceeds the available storage.")
                    hash.update(buffer, 0, count); out.write(buffer, 0, count)
                }
            }
            return synchronized(this) {
                insist(!closed && (owner == null || access.live(owner)), 410, "Session ended.")
                HubItem(id(), target.name, mime, target, hex(hash.digest()), restricted, owner).also { items[it.id] = it }
            }
        } catch (e: Throwable) { target.parentFile?.deleteRecursively(); throw e }
    }
    @Synchronized fun get(itemId: String, who: String, requireAccess: Boolean = true): HubItem {
        val item = items[itemId]?.takeIf { it.visible(who) } ?: throw HubError(404, "File unavailable.")
        insist(!requireAccess || item.allowed(who), 403, "Enter a private streaming code.")
        return item
    }
    /**
     * Viewer code for a private item. Returns the live code unless [replace] is set, so reopening the
     * code sheet never kills a code someone is typing (F-02 §2.2). [rotate] keeps the old code for a short grace.
     */
    @Synchronized fun fileCode(itemId: String, replace: Boolean = false, rotate: Boolean = false): Ticket {
        insist(get(itemId, "host").restricted, 400, "This file is available to paired devices.")
        val scope = fileScope(itemId)
        if (!replace) access.peek(scope)?.let { return it }
        return access.issue(scope, CodeLifetime.VIEWER, if (rotate) CodeLifetime.ROTATION_GRACE else 0)
    }
    @Synchronized fun unlock(itemId: String, who: String, code: String) {
        val item = get(itemId, who, false)
        if (!item.allowed(who)) { access.consume(fileScope(itemId), code, who); item.grants.add(who) }
    }
    @Synchronized fun remove(itemId: String) {
        val item = items.remove(itemId) ?: return
        access.cancel(fileScope(itemId))
        offers.values.filter { it.file == item.file }.forEach { cancel(it, "expired") }
        item.file.parentFile?.deleteRecursively()
    }
    /** Set while the host's Receive screen is open: offers to the host are accepted without the transfer code. */
    @Volatile var autoAcceptToHost = false
        private set

    /**
     * The host's Receive screen opened ([on]) or closed. Opening it also takes the files paired devices already
     * offered, so a sender waiting on it goes on at once.
     */
    @Synchronized fun autoAccept(on: Boolean) {
        autoAcceptToHost = on
        if (!on) return
        expire()
        offers.values.filter { it.to.id == "host" && it.from.id != "host" && !it.existing && it.status == "pending" }.forEach {
            it.status = "accepted"; it.auto = true
            access.cancel("offer:${it.id}")
        }
    }

    @Synchronized fun offer(sender: HubPeer, to: String, name: String, mime: String, size: Long, sha: String,
        itemId: String?, direct: HubItem? = null): Pair<FileOffer, Ticket> {
        expire()
        val receiver = access.peers().firstOrNull { it.id == to && it.id != sender.id } ?: throw HubError(404, "Recipient disconnected.")
        while (offers.size >= 160) {
            val old = offers.values.firstOrNull { it.status in setOf("declined","expired","failed") }
                ?: throw HubError(409, "The transfer list is full. Restart the hub to clear it.")
            offers.remove(old.id)
        }
        insist(offers.values.count { it.from.id == sender.id && it.status == "pending" } < 12, 409, "Too many pending offers.")
        val selected = direct ?: itemId?.let { get(it, sender.id) }
        if (selected == null) {
            capacity(size)
            insist(sha.isEmpty() || sha.matches(Regex("[a-fA-F0-9]{64}")), 400, "Invalid file digest.")
        } else insist(!selected.restricted || sender.id == "host" || selected.owner == sender.id, 403, "Only the owner can forward this private file.")
        val key = id()
        val code = access.issue("offer:$key", CodeLifetime.STANDARD)
        // The offer's own lifetime is fixed and independent of any code TTL (F-02 §2.8).
        val item = FileOffer(key, selected?.name ?: sanitizeName(name), selected?.mime ?: mime, selected?.size ?: size,
            sender, receiver, selected?.file ?: ownedFile(name), selected?.digest ?: sha.lowercase(), selected != null,
            clock() + OFFER_LIFETIME)
        offers[key] = item
        // While this phone's Receive screen is open, files a paired device sends to it are taken without a code (beta11):
        // the sender already proved it knows this phone's pairing code.
        if (autoAcceptToHost && receiver.id == "host" && sender.id != "host" && !item.existing) {
            item.status = "accepted"; item.auto = true
            access.cancel("offer:$key")
        }
        return item to code
    }
    @Synchronized fun accept(id: String, who: String, code: String) {
        val o = find(id)
        insist(o.to.id == who && o.status == "pending", 403, "This offer is unavailable.")
        access.consume("offer:$id", code, who)
        if (o.existing) { o.offset = o.size; o.status = "complete" } else { o.status = "accepted" }
    }
    @Synchronized fun decline(id: String, who: String) {
        val offer = find(id)
        insist(who in listOf(offer.to.id, offer.from.id) && offer.status !in setOf("complete","failed","expired"),
            403, "This offer is unavailable.")
        cancel(offer, "declined")
    }
    private fun cancel(offer: FileOffer, status: String) {
        access.cancel("offer:${offer.id}"); offer.status = status
        if (!offer.existing) offer.file.parentFile?.deleteRecursively()
    }
    @Synchronized private fun find(id: String) = offers[id] ?: throw HubError(404, "Offer not found.")
    fun chunk(id: String, who: String, offset: Long, data: ByteArray): Long {
        val o = find(id)
        synchronized(o) {
            insist(access.live(who) && o.from.id == who && o.status in setOf("accepted","transferring"), 403, "Recipient approval required.")
            insist(o.offset == offset && data.isNotEmpty() && data.size <= 1024 * 1024 && offset + data.size <= o.size,
                409, "Offset changed. Resume from the current byte count.")
            RandomAccessFile(o.file, "rw").use { output -> output.seek(offset); output.write(data) }
            synchronized(this) {
                insist(!closed && access.live(who) && access.live(o.to.id) && o.status in setOf("accepted","transferring"), 410, "Transfer ended.")
                o.status = "transferring"; o.offset += data.size
                return o.offset
            }
        }
    }
    /**
     * Completes an upload whose bytes all arrived, after checking them against [digest]. The browser path re-reads
     * the file to hash it; the native link hashes the bytes as it writes them and passes that as [streamed].
     */
    fun finish(id: String, who: String, digest: String, streamed: String? = null) {
        val o = find(id)
        synchronized(o) {
            insist(o.from.id == who && access.live(who) && !o.existing, 403, "Transfer unavailable.")
            if (o.status == "complete" && o.digest.equals(digest, true)) return
            insist(o.status in setOf("accepted","transferring") && o.offset == o.size, 409, "Resume the incomplete upload.")
            insist(digest.matches(Regex("[A-Fa-f0-9]{64}")), 400, "Enter a SHA-256 digest.")
            if (o.size == 0L) o.file.createNewFile()
            val actual = streamed?.lowercase() ?: MessageDigest.getInstance("SHA-256").let { hash ->
                o.file.inputStream().use { input ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        insist(access.live(who) && o.status in setOf("accepted","transferring"), 410, "Transfer ended.")
                        val count = input.read(buffer); if (count < 0) break
                        hash.update(buffer, 0, count)
                    }
                }
                hex(hash.digest())
            }
            synchronized(this) {
                insist(o.status in setOf("accepted","transferring") && access.live(who), 410, "Transfer ended.")
                if (!actual.equals(digest, true) || (o.digest.isNotBlank() && actual != o.digest)) {
                    cancel(o, "failed"); throw HubError(409, "Integrity check failed. Create a new offer.")
                }
                o.digest = actual; o.status = "complete"
            }
        }
    }
    /** An offer [who] sent, for resuming its upload. */
    @Synchronized fun sent(id: String, who: String): FileOffer = find(id).also {
        insist(it.from.id == who && !it.existing, 403, "This transfer is unavailable.")
    }
    /** An upload the Receive screen took that just completed: returned once, to be saved into Received. */
    @Synchronized fun takeAutoSave(id: String): FileOffer? =
        offers[id]?.takeIf { it.auto && it.status == "complete" && !it.saving && it.saved.isEmpty() }?.also { it.saving = true }

    @Synchronized fun received(id: String, who: String): FileOffer = find(id).also {
        insist(it.to.id == who && it.status == "complete", 403, "This transfer is unavailable.")
    }
    @Synchronized fun revoke(who: String) {
        items.values.forEach { it.grants.remove(who) }
        offers.values.filter { it.from.id == who || it.to.id == who }.forEach { cancel(it, "expired") }
        items.values.filter { it.owner == who }.map { it.id }.forEach(::remove)
    }
    @Synchronized fun close() {
        closed = true
        offers.values.forEach { it.status = "expired" }
        items.clear(); offers.clear(); root.deleteRecursively()
    }
}
