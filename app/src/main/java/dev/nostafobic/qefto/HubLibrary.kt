package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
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

/**
 * 2.1.1 part 3 (N-407): the send a file belongs to, so both sides show one card for it: the sender's own [id] for the
 * send, the file's place [at] in it, how many [files] and [bytes] the whole send has (0: not told), and its [title] when
 * it was a folder.
 */
internal data class SendTag(val id: String, val at: Int = 0, val files: Int = 0, val bytes: Long = 0, val title: String = "") {
    fun json() = obj("id" to id, "at" to at, "files" to files, "bytes" to bytes, "title" to title)

    companion object {
        private val ID = Regex("[A-Za-z0-9_-]{1,64}")
        /** The tag in [data], or null without a sound one (an older page or phone). */
        fun of(data: JSONObject?): SendTag? = data?.optString("id")?.takeIf(ID::matches)?.let {
            SendTag(it, data.optInt("at").coerceAtLeast(0), data.optInt("files").coerceAtLeast(0), data.optLong("bytes").coerceAtLeast(0),
                data.optString("title").ifBlank { null }?.let(::sanitizeName).orEmpty())
        }
    }
}

/** One file of a send as its sender asks to offer it ([HubLibrary.offerAll]). */
internal class FileAsk(val name: String, val mime: String, val size: Long, val sha: String = "", val at: Int = 0, val direct: HubItem? = null)

/**
 * Sends for files that came without a [SendTag] (from an older Qefto): one sender's files belong together while some are
 * still going, and for [CLOSE_MS] after the last one came.
 */
internal class LooseSends(private val clock: () -> Long = System::currentTimeMillis) {
    private class Open(val id: String) { var last = 0L; var count = 0 }
    private val open = HashMap<String, Open>()

    /** The tag for the next file on the way [way] (who sends it to whom); [going]: whether a file of that send is still going. */
    @Synchronized fun tag(way: String, going: (String) -> Boolean): SendTag {
        val now = clock()
        val send = open[way]?.takeIf { now - it.last < CLOSE_MS || going(it.id) } ?: Open(id()).also { open[way] = it }
        send.last = now
        return SendTag(send.id, send.count++)
    }

    companion object { const val CLOSE_MS = 10_000L }
}

internal class FileOffer(val id: String, val name: String, val mime: String, val size: Long, val from: HubPeer,
    val to: HubPeer, val file: File, var digest: String, val existing: Boolean, val expires: Long,
    private val clock: () -> Long = System::currentTimeMillis, val send: SendTag = SendTag(id)) {
    @Volatile var status = "pending"
        set(value) { field = value; if (value in OVER) endedAt = clock() }
    /** N-407: who ended it with a no: its sender ("from"), its recipient ("to"), or its sender leaving it out of the send ("out"). */
    @Volatile var ended = ""
    /** When it was over for both sides: declined, expired, failed, saved or taken; 0 until then. */
    @Volatile var endedAt = 0L
        private set
    @Volatile var offset = 0L
    /** Accepted by this phone's user (beta55: in the app's pop-up), so it's saved into Received once complete. */
    @Volatile var auto = false
    /** The name it was saved under in Received, or a reason it couldn't be. */
    @Volatile var saved = ""
        set(value) { field = value; endedAt = clock() }
    @Volatile var saveError = ""
        set(value) { field = value; endedAt = clock() }
    internal var saving = false
    /** beta59: how much of it the recipient has downloaded from the hub, and whether a QEFTO phone said it has it all. */
    val fetched: Long get() = downloaded.total
    private val downloaded = Covered()
    /** Still on its way: waiting for a yes, or for its bytes. */
    val going get() = status == "pending" || status == "accepted" || status == "transferring"
    /** When the recipient last read a piece of it; 0 before the first. */
    @Volatile var readAt = 0L
        private set
    @Volatile var collected = false
        set(value) { field = value; endedAt = clock() }
    /** 371: the copy behind it was deleted once it had been saved ([HubLibrary.letGo]): nothing to download any more. */
    @Volatile var gone = false
    /** 371: every byte of it has gone out to the recipient. */
    val whole get() = readAt > 0 && fetched >= size
    /** It reached the recipient: saved on the host phone, or taken whole by a QEFTO phone. */
    val delivered get() = saved.isNotEmpty() || collected
    /**
     * 371: [delivered], as the sender is told. A QEFTO phone says so itself; one that read it all and has said nothing for
     * a minute (an older version whose save failed) counts too, so the sender's row ends.
     */
    val reached get() = delivered || (to.app && whole && clock() - readAt >= HubLibrary.SILENT_MS)
    /**
     * beta83: the uploaded bytes hashed as they arrive (chunks come in order), so finishing doesn't read the whole file
     * again. [hashedTo] is how far it got; once it reaches the size, [received] holds the digest.
     */
    internal val running: java.security.MessageDigest = java.security.MessageDigest.getInstance("SHA-256")
    internal var hashedTo = 0L
    internal var received: String? = null
    /** rc17: where a file this phone accepted is written as it arrives (its Received folder); null while staged. */
    @Volatile internal var sink: ReceivedSink? = null
    /** Whether that was tried: a place that can't take it piece by piece isn't asked again. */
    internal var opened = false
    /** The recipient downloaded the bytes from [from] up to [to] (any piece, in any order). */
    fun fetched(from: Long, to: Long) { downloaded.add(from, to.coerceAtMost(size.coerceAtLeast(0))); readAt = clock() }
    fun fetchedTo(at: Long) = fetched(0, at)
    /** [now] makes the lifetime relative, so the browser's clock does not matter. */
    fun json(now: Long = System.currentTimeMillis()) = obj("id" to id, "name" to name, "mime" to mime, "size" to size,
        "from" to from.id, "to" to to.id, "fromName" to from.name, "toName" to to.name, "status" to status,
        "offset" to offset, "sha256" to digest, "ttlMs" to (expires - now).coerceAtLeast(0),
        "fetched" to fetched, "delivered" to reached, "saveError" to saveError, "gone" to gone, "send" to send.json(), "ended" to ended)

    private companion object { val OVER = setOf("declined", "expired", "failed") }
}

/**
 * 371 (point 10): which bytes of a file have been downloaded. A browser may fetch it in parts, its end first, or go on
 * after a break; only the pieces together say it has the whole file (how far the last piece got did before).
 */
internal class Covered {
    /** Start → end of each stretch, never touching another. */
    private val parts = java.util.TreeMap<Long, Long>()
    @Volatile var total = 0L
        private set
    @Synchronized fun add(from: Long, to: Long) {
        if (to <= from) return
        var start = from
        var end = to
        parts.floorEntry(from)?.let { (s, e) ->
            if (e >= to) return
            if (e >= from) { start = s; parts.remove(s); total -= e - s }
        }
        while (true) {
            val (s, e) = parts.ceilingEntry(start) ?: break
            if (s > end) break
            end = maxOf(end, e); parts.remove(s); total -= e - s
        }
        parts[start] = end; total += end - start
    }
}

/**
 * A file being read by its recipient, telling [seen] which bytes went (beta59: the sender's progress). [check] throws once
 * the offer has ended (371: stopped, or the hub closed), so the rest of it isn't sent.
 */
internal class Fetched(file: File, private val check: () -> Unit = {}, private val seen: (from: Long, to: Long) -> Unit) : java.io.FileInputStream(file) {
    private fun sent(count: Int) { if (count > 0) channel.position().let { seen(it - count, it) } }
    override fun read(): Int { check(); return super.read().also { if (it >= 0) sent(1) } }
    override fun read(b: ByteArray, off: Int, len: Int): Int { check(); return super.read(b, off, len).also(::sent) }
    // FileInputStream reads a whole array without going through the method above.
    override fun read(b: ByteArray): Int { check(); return super.read(b).also(::sent) }
    /** An empty file has been read once it's closed. */
    override fun close() { super.close(); seen(0, 0) }
}

internal fun fileScope(itemId: String) = "file:$itemId"

/**
 * rc17 (owner: an 8 GB file sent from a browser said "There is insufficient storage for this file."): where the files
 * this phone accepts are saved (its Received folder). They're written there as they arrive, so a file needs its size
 * free once; before rc17 it was staged in the hub's cache and then copied, needing twice its size for a moment.
 */
internal interface ReceivedPlace {
    /** Bytes free where they're saved, or null when that can't be told (then the hub's own storage is counted). */
    fun free(): Long?
    /** A new file there for [name], to be written piece by piece, or null when the place can't take that (then it's staged and copied, as before). */
    fun open(name: String, mime: String, size: Long): ReceivedSink?
}

/** A file being saved as it arrives (rc17). */
internal interface ReceivedSink {
    /** Writes [data] at [offset]: pieces come in order, and one sent again after a failure overwrites what it left. */
    fun write(offset: Long, data: ByteArray)
    /** Removes what was written: declined, stopped, failed, or the hub closed before it was all in. */
    fun abandon()
}

/**
 * "The host phone doesn't have enough free space for this file: it needs 9.12 GB and has 6.10 GB free." (rc17): which
 * problem it is, with sizes the way Android writes them (1000s, as Files and Settings show them). [passing]: the file
 * only passes through the host phone on its way to another device.
 */
internal fun noRoomMessage(needs: Long, free: Long, passing: Boolean): String {
    val have = free.coerceAtLeast(0)
    var need = shortBytes(needs); var left = shortBytes(have)
    if (need == left && needs != have) {
        // Two sizes that would read the same ("12.3 GB … 12.3 GB") get more digits, in the larger one's unit.
        val (unit, scale) = listOf("TB" to 1e12, "GB" to 1e9, "MB" to 1e6, "kB" to 1e3).firstOrNull { needs >= it.second } ?: ("B" to 1.0)
        for (digits in 1..4) {
            need = String.format(java.util.Locale.US, "%.${digits}f $unit", needs / scale)
            left = String.format(java.util.Locale.US, "%.${digits}f $unit", have / scale)
            if (need != left) break
        }
    }
    return if (passing) msg("The host phone doesn't have enough free space to pass this file on: it needs {} and has {} free.", need, left)
        else msg("The host phone doesn't have enough free space for this file: it needs {} and has {} free.", need, left)
}

/**
 * [received]: where files this phone accepts are written as they arrive (rc17; without it they're staged here and
 * copied once complete). [spaceOf]: free bytes on the volume holding a folder (tests give their own).
 */
internal class HubLibrary(private val root: File, private val access: HubAccess,
    private val received: ReceivedPlace? = null, private val spaceOf: (File) -> Long = { it.usableSpace },
    private val clock: () -> Long = System::currentTimeMillis) {
    /** How long an offer waits for the recipient's yes (beta55: five minutes, as a person now answers a pop-up). */
    companion object {
        const val OFFER_LIFETIME = 300_000L
        /**
         * 371 (point 10): how long a copy made for sending (an app's APK) stays after it has been read whole, for a download
         * that broke at its very end, or a second Save file.
         */
        const val KEEP_COPY_MS = 300_000L
        /** 371: after this long without a word from a QEFTO phone that read the whole file, it's taken to have it. */
        const val SILENT_MS = 60_000L
        /** The largest piece of an upload (beta83: 8 MiB, from 1 MiB, so a browser makes fewer round trips). */
        const val MAX_CHUNK = 8 * 1024 * 1024
        /** The most files one device can have waiting for another's yes: a whole send (2.1.1 part 3; 12 until then). */
        const val MOST_WAITING = 1_000
        /** The most offers in all, and how many are kept once some are over: both sides have seen those [SEEN_MS] after. */
        private const val MOST_OFFERS = 4_000
        private const val KEPT_OFFERS = 300
        private const val SEEN_MS = 15_000L
        /** How many accepted files are opened in Received before their first piece comes; the others with theirs. */
        private const val OPEN_AHEAD = 4
    }
    private val loose = LooseSends(clock)
    private val items = linkedMapOf<String, HubItem>()
    private val offers = linkedMapOf<String, FileOffer>()
    private var closed = false
    /** Left free for the phone itself. rc17: no largest file any more (8 GiB before), only the space. */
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
    /**
     * Room for a [size]-byte file, else a 413 saying how much it needs and how much there is. One this phone keeps
     * ([keeping]) needs it where it's saved; one passing on to another device needs it in the hub's staging area.
     * Every transfer still going keeps what it has left to receive, and [reserve] stays free.
     */
    private fun capacity(size: Long, keeping: Boolean) {
        insist(size >= 0, 400, msg("The file's size is unknown. Choose the file again."))
        val reservations = offers.values.filter { !it.existing && it.status in setOf("pending","accepted","transferring") }
            .sumOf { it.size - it.offset }
        val free = (if (keeping) received?.let { runCatching { it.free() }.getOrNull() } else null) ?: spaceOf(root)
        val room = free - reserve - reservations
        if (size > room) throw HubError(413, noRoomMessage(size, room, passing = !keeping))
    }
    fun import(name: String, mime: String, input: InputStream, size: Long?, restricted: Boolean, owner: String? = null): HubItem {
        val target = synchronized(this) {
            insist(!closed && items.size < 100, 409, msg("The hub library is full or closed."))
            if (size != null && size >= 0) capacity(size, keeping = false)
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
                    if (spaceOf(root) <= reserve) throw HubError(413, noRoomMessage(maxOf(total, size ?: 0), total, passing = false))
                    hash.update(buffer, 0, count); out.write(buffer, 0, count)
                }
            }
            return synchronized(this) {
                insist(!closed && (owner == null || access.live(owner)), 410, msg("Session ended."))
                HubItem(id(), target.name, mime, target, hex(hash.digest()), restricted, owner).also { items[it.id] = it }
            }
        } catch (e: Throwable) { target.parentFile?.deleteRecursively(); throw e }
    }
    @Synchronized fun get(itemId: String, who: String, requireAccess: Boolean = true): HubItem {
        val item = items[itemId]?.takeIf { it.visible(who) } ?: throw HubError(404, msg("File unavailable."))
        insist(!requireAccess || item.allowed(who), 403, "Enter a private streaming code.")
        return item
    }
    /**
     * Viewer code for a private item. Returns the live code unless [replace] is set, so reopening the
     * code sheet never kills a code someone is typing (F-02 §2.2). [rotate] keeps the old code for a short grace.
     */
    @Synchronized fun fileCode(itemId: String, replace: Boolean = false, rotate: Boolean = false): Ticket {
        insist(get(itemId, "host").restricted, 400, msg("This file is available to paired devices."))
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
    /** Offers waiting for [who]'s answer, oldest first (beta55: the app asks about these wherever you are). */
    @Synchronized fun waitingFor(who: String): List<FileOffer> {
        expire()
        return offers.values.filter { it.to.id == who && it.status == "pending" }
    }

    /**
     * Offers a file to [to]. beta55 (owner): no transfer code any more; both sides already paired with a code, and
     * nothing moves until the recipient says yes ([accept]): the app asks in a pop-up, a browser shows Accept.
     */
    @Synchronized fun offer(sender: HubPeer, to: String, name: String, mime: String, size: Long, sha: String,
        itemId: String?, direct: HubItem? = null, send: SendTag? = null): FileOffer {
        expire()
        val receiver = access.peers().firstOrNull { it.id == to && it.id != sender.id } ?: throw HubError(404, msg("Recipient disconnected."))
        makeRoom()
        insist(offers.values.count { it.from.id == sender.id && it.to.id == receiver.id && it.status == "pending" } < MOST_WAITING, 409, msg("Too many pending offers."))
        val selected = direct ?: itemId?.let { get(it, sender.id) }
        if (selected == null) {
            capacity(size, keeping = receiver.id == "host")
            insist(sha.isEmpty() || sha.matches(Regex("[a-fA-F0-9]{64}")), 400, "Invalid file digest.")
        } else insist(!selected.restricted || sender.id == "host" || selected.owner == sender.id, 403, msg("Only the owner can forward this private file."))
        val key = id()
        // The offer's own lifetime is fixed (F-02 §2.8).
        val item = FileOffer(key, selected?.name ?: sanitizeName(name), selected?.mime ?: mime, selected?.size ?: size,
            sender, receiver, selected?.file ?: ownedFile(name), selected?.digest ?: sha.lowercase(), selected != null,
            clock() + OFFER_LIFETIME, clock, send ?: loose.tag("${sender.id}>${receiver.id}") { one -> offers.values.any { it.send.id == one && it.going } })
        offers[key] = item
        return item
    }

    /**
     * 2.1.1 part 3 (N-407): a send's [files] offered to [to] together, so its recipient is asked about all of it at once.
     * Each gets its offer, or the reason it can't go (no space for it, say); the others go all the same.
     */
    @Synchronized fun offerAll(sender: HubPeer, to: String, files: List<FileAsk>, send: SendTag): List<Result<FileOffer>> =
        files.map { f -> runCatching { offer(sender, to, f.name, f.mime, f.size, f.sha, null, f.direct, send.copy(at = f.at)) } }

    /**
     * Lets go of the oldest offers that are over, so a long evening of sending never fills the list. (Until 2.1.1 only the
     * ones that didn't go went, and the 160th file sent said to restart the hub.)
     */
    private fun makeRoom() {
        if (offers.size >= KEPT_OFFERS) {
            val now = clock()
            offers.values.filter { o -> (o.endedAt > 0 && now - o.endedAt >= SEEN_MS) || (o.status == "complete" && o.whole && now - o.readAt >= KEEP_COPY_MS) }
                .take(offers.size - KEPT_OFFERS + 1).forEach { o ->
                    offers.remove(o.id)
                    if (!o.existing) o.file.parentFile?.deleteRecursively()
                }
        }
        insist(offers.size < MOST_OFFERS, 409, msg("The transfer list is full. Restart the hub to clear it."))
    }
    /**
     * The recipient [who] says yes. Files this phone accepts are saved into Received: rc17, written there as they
     * arrive when [received] can open a file for it before the first piece comes, otherwise staged and copied.
     */
    fun accept(id: String, who: String) {
        val o = find(id)
        synchronized(o) {
            synchronized(this) {
                insist(o.to.id == who && o.status == "pending", 403, msg("This offer is unavailable."))
                if (o.existing) { o.offset = o.size; o.status = "complete"; return }
            }
            // 2.1.1 part 3: a yes to a whole send would open hundreds of files at once; the later ones open with their first piece.
            val ahead = who == "host" && synchronized(this) { offers.values.count { it.sink != null && it.going } } < OPEN_AHEAD
            val sink = if (ahead) openIn(o) else null
            synchronized(this) {
                // Declined, stopped or expired while the file was being opened.
                if (o.status != "pending") { sink?.let { runCatching { it.abandon() } }; throw HubError(403, msg("This offer is unavailable.")) }
                o.sink = sink; o.status = "accepted"; if (who == "host") o.auto = true
            }
        }
    }
    private fun openIn(o: FileOffer): ReceivedSink? { o.opened = true; return received?.let { runCatching { it.open(o.name, o.mime, o.size) }.getOrNull() } }
    /** [out]: its sender leaves this one file out of the send, so the recipient's card goes on without it. */
    @Synchronized fun decline(id: String, who: String, out: Boolean = false) {
        val offer = find(id)
        insist(who in listOf(offer.to.id, offer.from.id) && !over(offer, who), 403, msg("This offer is unavailable."))
        if (offer.status != "declined") offer.ended = if (who == offer.to.id) "to" else if (out) "out" else "from"
        cancel(offer, "declined")
    }
    /**
     * Whether nothing is left to stop. 371: a complete one still on its way out can be stopped, by the sender until the
     * recipient has read it all, by the recipient until it says it has it. One this phone keeps is being saved.
     */
    private fun over(offer: FileOffer, who: String) = when (offer.status) {
        "failed", "expired" -> true
        "complete" -> offer.to.id == "host" || offer.delivered || offer.gone || (offer.whole && who != offer.to.id)
        else -> false
    }
    private fun cancel(offer: FileOffer, status: String) {
        // rc17: a file saved as it arrived goes too, unless it was all in (then it's being made visible in Received).
        if (offer.status != "complete") offer.sink?.let { offer.sink = null; runCatching { it.abandon() } }
        offer.status = status
        if (!offer.existing) offer.file.parentFile?.deleteRecursively()
    }
    @Synchronized private fun find(id: String) = offers[id] ?: throw HubError(404, "Offer not found.")
    fun chunk(id: String, who: String, offset: Long, data: ByteArray): Long {
        val o = find(id)
        synchronized(o) {
            insist(access.live(who) && o.from.id == who && o.status in setOf("accepted","transferring"), 403, msg("Recipient approval required."))
            insist(o.offset == offset && data.isNotEmpty() && data.size <= MAX_CHUNK && offset + data.size <= o.size,
                409, "Offset changed. Resume from the current byte count.")
            if (offset == 0L && o.auto && !o.opened) {
                val fresh = openIn(o)
                synchronized(this) {
                    // Stopped while the file was being opened.
                    if (!o.going) { fresh?.let { runCatching { it.abandon() } }; throw HubError(410, msg("Transfer ended.")) }
                    o.sink = fresh
                }
            }
            val sink = o.sink
            try {
                if (sink != null) sink.write(offset, data)
                else RandomAccessFile(o.file, "rw").use { output -> output.seek(offset); output.write(data) }
            } catch (e: java.io.IOException) {
                // rc17: the phone filled up while it arrived (something else took the space): say so, with the sizes.
                val free = (if (sink != null) received?.let { runCatching { it.free() }.getOrNull() } else null) ?: spaceOf(root)
                if (free <= reserve + data.size) throw HubError(413, noRoomMessage(o.size - offset, free, passing = o.to.id != "host"))
                throw e
            }
            synchronized(this) {
                insist(!closed && access.live(who) && access.live(o.to.id) && o.status in setOf("accepted","transferring"), 410, msg("Transfer ended."))
                o.status = "transferring"; o.offset += data.size
            }
            // Counted only once the piece is in, so a refused piece sent again isn't hashed twice.
            if (o.hashedTo == offset) {
                o.running.update(data); o.hashedTo += data.size
                if (o.hashedTo == o.size) o.received = hex(o.running.digest())
            }
            return o.offset
        }
    }
    /**
     * Completes an upload whose bytes all arrived, after checking them against [digest]. The browser path re-reads
     * the file to hash it; the native link hashes the bytes as it writes them and passes that as [streamed].
     */
    fun finish(id: String, who: String, digest: String, streamed: String? = null) {
        val o = find(id)
        synchronized(o) {
            insist(o.from.id == who && access.live(who) && !o.existing, 403, msg("Transfer unavailable."))
            if (o.status == "complete" && o.digest.equals(digest, true)) return
            insist(o.status in setOf("accepted","transferring") && o.offset == o.size, 409, "Resume the incomplete upload.")
            insist(digest.matches(Regex("[A-Fa-f0-9]{64}")), 400, "Enter a SHA-256 digest.")
            if (o.size == 0L && o.sink == null) o.file.createNewFile()
            // beta83: the digest of the bytes as they arrived; a whole re-read only if that couldn't be kept.
            // rc17: an empty file has nothing to read back (its sink may not be readable).
            val actual = streamed?.lowercase() ?: o.received ?: (if (o.size == 0L) hex(o.running.digest()).also { o.received = it } else null)
                ?: MessageDigest.getInstance("SHA-256").let { hash ->
                o.file.inputStream().use { input ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        insist(access.live(who) && o.status in setOf("accepted","transferring"), 410, msg("Transfer ended."))
                        val count = input.read(buffer); if (count < 0) break
                        hash.update(buffer, 0, count)
                    }
                }
                hex(hash.digest())
            }
            synchronized(this) {
                insist(o.status in setOf("accepted","transferring") && access.live(who), 410, msg("Transfer ended."))
                if (!actual.equals(digest, true) || (o.digest.isNotBlank() && actual != o.digest)) {
                    cancel(o, "failed"); throw HubError(409, msg("Integrity check failed. Create a new offer."))
                }
                o.digest = actual; o.status = "complete"
            }
        }
    }
    /** An offer [who] sent, for resuming its upload. */
    @Synchronized fun sent(id: String, who: String): FileOffer = find(id).also {
        insist(it.from.id == who && !it.existing, 403, msg("This transfer is unavailable."))
    }
    /** An upload this phone accepted that just completed: returned once, to be saved into Received. */
    @Synchronized fun takeAutoSave(id: String): FileOffer? =
        offers[id]?.takeIf { it.auto && it.status == "complete" && !it.saving && it.saved.isEmpty() }?.also { it.saving = true }

    @Synchronized fun received(id: String, who: String): FileOffer = find(id).also {
        insist(it.to.id == who && it.status == "complete" && !it.collected && !it.gone, 403, msg("This transfer is unavailable."))
        insist(it.file.isFile, 410, msg("This file isn't on the other phone any more. Ask for it again."))
    }
    /**
     * 371 (point 10): whether the copy that the offers [ids] send can be deleted now. False while one of them waits for a
     * yes, is being read, or was read whole less than [KEEP_COPY_MS] ago. Once it's true nothing can download it any more:
     * the pages stop showing Save file.
     */
    @Synchronized fun letGo(ids: Collection<String>): Boolean {
        val mine = ids.mapNotNull { offers[it] }
        val needed = mine.any { o ->
            when (o.status) {
                "pending", "accepted", "transferring" -> true
                "complete" -> !o.collected && !o.gone && !(o.whole && clock() - o.readAt >= KEEP_COPY_MS)
                else -> false
            }
        }
        if (!needed) mine.forEach { if (it.status == "complete") it.gone = true }
        return !needed
    }
    /**
     * A QEFTO phone [who] saved the whole file (beta59): the sender sees it delivered, and a copy the hub kept only to
     * pass it on is deleted at once. The host's own files it was sending are never touched.
     */
    @Synchronized fun collected(id: String, who: String) {
        val o = find(id)
        insist(o.to.id == who && o.status == "complete", 403, msg("This transfer is unavailable."))
        o.fetchedTo(o.size); o.collected = true
        if (!o.existing) o.file.parentFile?.deleteRecursively()
    }
    @Synchronized fun revoke(who: String) {
        items.values.forEach { it.grants.remove(who) }
        offers.values.filter { it.from.id == who || it.to.id == who }.forEach { cancel(it, "expired") }
        items.values.filter { it.owner == who }.map { it.id }.forEach(::remove)
    }
    @Synchronized fun close() {
        closed = true
        // rc17: files being saved as they arrived go too; complete ones are left to be made visible.
        offers.values.forEach { o -> if (o.status != "complete") o.sink?.let { o.sink = null; runCatching { it.abandon() } }; o.status = "expired" }
        items.clear(); offers.clear(); root.deleteRecursively()
    }
}

/**
 * What a paired device asks of its files: the hub's "offer", "offers", "accept", "decline", "collected" and "finish"; null
 * for anything else. [save] gets a file that this phone accepted and has whole now.
 */
internal fun HubLibrary.action(peer: HubPeer, data: JSONObject, save: (FileOffer) -> Unit): JSONObject? {
    val who = peer.id
    val key = data.optString("id")
    when (data.getString("op")) {
        "offer" -> {
            val offer = offer(peer, data.getString("to"), data.optString("name"), data.optString("mime"),
                data.optLong("size", -1), data.optString("sha256"), data.optString("fileId").ifBlank { null }, send = SendTag.of(data.optJSONObject("send")))
            return obj("id" to offer.id, "ttlMs" to HubLibrary.OFFER_LIFETIME, "offset" to 0)
        }
        // N-407: every file of a send at once; each answers with its offer's id, or why it can't go.
        "offers" -> {
            val files = data.getJSONArray("files")
            insist(files.length() in 1..HubLibrary.MOST_WAITING, 400, msg("Send up to {} files at a time.", HubLibrary.MOST_WAITING))
            val send = SendTag.of(data.optJSONObject("send")) ?: throw HubError(400, "Name the send.")
            val sent = offerAll(peer, data.getString("to"), (0 until files.length()).map { files.getJSONObject(it) }.mapIndexed { i, f ->
                FileAsk(f.optString("name"), f.optString("mime"), f.optLong("size", -1), f.optString("sha256"), f.optInt("at", i))
            }, send)
            return obj("ttlMs" to HubLibrary.OFFER_LIFETIME, "offers" to array(sent.map { one ->
                one.fold({ obj("id" to it.id) }, { obj("error" to if (it is HubError) it.message.orEmpty() else userError(it)) }) }))
        }
        // beta55: the recipient's yes; no transfer code. N-407: "ids" answers a send's files together.
        "accept" -> each(data, key) { accept(it, who) }
        "decline" -> each(data, key) { decline(it, who, out = data.optBoolean("out")) }
        // beta59: a QEFTO phone has the whole file it accepted.
        "collected" -> collected(key, who)
        "finish" -> {
            finish(key, who, data.getString("sha256"))
            takeAutoSave(key)?.let(save)
        }
        else -> return null
    }
    return obj("ok" to true)
}

/** Does [one] for each of [data]'s "ids", or for [key] alone; an id that can't be answered any more doesn't stop the others. */
private fun each(data: JSONObject, key: String, one: (String) -> Unit) {
    val ids = data.optJSONArray("ids") ?: return one(key)
    val gone = (0 until ids.length()).mapNotNull { i -> runCatching { one(ids.optString(i)) }.exceptionOrNull() }
    if (gone.isNotEmpty() && gone.size == ids.length()) throw gone.first()
}
