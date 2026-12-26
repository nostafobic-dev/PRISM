package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/*
 * 2.1.1 part 2 (N-406; the owner's "Build it"): broadcasting from a browser. A page can't be a server, so the hub's phone
 * runs the broadcast for it and the page stays open behind it:
 *
 *  - Videos stay on the computer. A viewer's request here is cut into pieces ([PageCast.PIECE]); the page asks what's
 *    wanted ("ask", held open until something is) and sends just those ("piece"). A few pieces are kept in memory, never
 *    on the phone's storage.
 *  - A computer's screen arrives as the packets a phone's own encoder makes ([ScreenFeed]'s wire format, "frames"), only
 *    while someone watches.
 *  - It ends with its page: when that says so, when its device leaves the hub, or after [PageCasts.QUIET_MS] without a word.
 *
 * Nothing of Android's here, so tests run it over real servers.
 */

/** The browsers' broadcasts on this hub: one for each device, a new one in place of its last. */
internal class PageCasts(private val access: HubAccess, private val clock: () -> Long = System::currentTimeMillis) {
    private val casts = LinkedHashMap<String, PageCast>()
    private val pieces = PagePieces(KEPT)
    /** As [BroadcastHub.ended] and [BroadcastHub.taken]: what was prepared for a broadcast or a file goes with it. */
    @Volatile var ended: (String) -> Unit = {}
    @Volatile var taken: (String, String) -> Unit = { _, _ -> }

    private fun all() = synchronized(this) { casts.values.toList() }

    /** Where broadcast [id] runs, when it's a browser's. */
    fun hub(id: String): BroadcastHub? = all().firstOrNull { it.id == id }?.hub

    /** The broadcasts whose page answers. One that's quiet is off the list and back with its next question (N-399). */
    fun list(): List<PageCast> = clock().let { now -> all().filter { now - it.seen < HubAccess.HERE_MS && access.live(it.peer.id) } }
    fun picture(id: String): ByteArray? = list().firstOrNull { it.id == id }?.picture()
    /** Everyone watching a browser's broadcast now: the hub's phone keeps awake for them. */
    fun watching() = all().sumOf { it.hub.activeViewers() }

    /** [peer]'s own broadcast [id]. */
    fun of(peer: HubPeer, id: String): PageCast = all().firstOrNull { it.id == id && it.peer.id == peer.id } ?: throw HubError(410, PageCast.OVER)

    /** What [peer]'s page asks for with `/api/action`. */
    fun action(peer: HubPeer, data: JSONObject): JSONObject {
        if (data.getString("op") == "page") return start(peer, data)
        val cast = of(peer, data.getString("cast"))
        return when (data.getString("op")) {
            "pageAdd" -> cast.add(data)
            "pageAbout" -> cast.about(data)
            // Taken out by whoever broadcasts (2.2.1), or it can't be read there any more: moved, changed or deleted since it was chosen.
            "pageTake" -> {
                val ids = data.optJSONArray("ids")?.let { a -> (0 until minOf(a.length(), BroadcastHub.MAX_ITEMS)).map(a::getString) } ?: listOf(data.getString("id"))
                if (!ids.all(cast::take)) end(cast)
                obj("ok" to true)
            }
            "pageLock" -> { cast.hub.lock(data.optString("password")); obj("ok" to true) }
            "pageEnd" -> { end(cast); obj("ok" to true) }
            else -> throw HubError(404, "Unknown action.")
        }
    }

    private fun start(peer: HubPeer, data: JSONObject): JSONObject {
        val cast = PageCast(peer, BroadcastHub(access, clock), pieces, clock)
        cast.hub.ended = { ended(it) }; cast.hub.taken = { id, item -> taken(id, item) }
        val answer = cast.start(data)
        synchronized(this) { casts.put(peer.id, cast) }?.end()
        return answer
    }

    private fun end(cast: PageCast) { synchronized(this) { casts.values.remove(cast) }; cast.end() }
    /** The hub let this device go. */
    fun gone(peerId: String) { synchronized(this) { casts.remove(peerId) }?.end() }
    /** The same device as someone who watches the others' ([BroadcastHub.gone]). */
    fun left(peerId: String, over: java.io.Closeable? = null) = all().forEach { it.hub.gone(peerId, over) }
    fun expire() { val now = clock(); all().filter { now - it.seen > QUIET_MS }.forEach(::end) }
    fun clear() { all().forEach(::end) }

    companion object {
        val OPS = setOf("page", "pageAdd", "pageAbout", "pageTake", "pageLock", "pageEnd")
        /** A page that said nothing for this long is gone for good: the computer sleeps or its browser was closed hard. */
        const val QUIET_MS = 90_000L
        /** Bytes of the browsers' videos kept in memory, for all of them together. */
        const val KEPT = 24L * 1024 * 1024
    }
}

/** The pieces read last, so several viewers of one video, or a browser asking for a part again, don't fetch it twice. */
internal class PagePieces(private val most: Long) {
    private val kept = LinkedHashMap<String, ByteArray>(32, 0.75f, true)
    private var bytes = 0L
    @Synchronized fun get(key: String): ByteArray? = kept[key]
    @Synchronized fun put(key: String, data: ByteArray) {
        kept.put(key, data)?.let { bytes -= it.size }
        bytes += data.size
        val oldest = kept.entries.iterator()
        while (bytes > most && oldest.hasNext()) { bytes -= oldest.next().value.size; oldest.remove() }
    }
    @Synchronized fun drop(start: String) { kept.entries.removeAll { (key, data) -> key.startsWith(start).also { if (it) bytes -= data.size } } }
}

/** One browser's broadcast: [hub] serves its viewers like any other, and what they read comes from the page. */
internal class PageCast(val peer: HubPeer, val hub: BroadcastHub, private val pieces: PagePieces, private val clock: () -> Long) {
    private class Ask(val id: String, val key: String, val file: PageFile, val piece: Long, val size: Int) {
        var data: ByteArray? = null
        /** When the page was told, by [System.nanoTime]; null until then. */
        var told: Long? = null
        var waiting = 0
    }

    private val lock = ReentrantLock()
    private val news = lock.newCondition()
    private val wanted = LinkedHashMap<String, Ask>()
    private val files = HashMap<String, PageFile>()
    private var asks = 0L
    private var keyFrame = false
    private var csd = ByteArray(0)
    private var size = 0 to 0
    @Volatile private var settingUp = false
    @Volatile private var over = false
    @Volatile private var broadcast: Broadcast? = null
    /** When the page last said something. */
    @Volatile var seen = clock()
        private set

    val id get() = broadcast?.id.orEmpty()

    fun start(data: JSONObject): JSONObject {
        val title = data.optString("title"); val password = data.optString("password")
        val screen = data.optJSONObject("screen")
        if (screen != null) {
            val feed = ScreenFeed(screen.optBoolean("audio"), clock)
            feed.onKeyFrameNeeded = { if (!settingUp) lock.withLock { keyFrame = true; news.signalAll() } }
            broadcast = hub.startScreen(title, feed, BroadcastHub.MAX_VIEWERS, password)
            return obj("id" to id)
        }
        val (ids, items) = take(data)
        broadcast = hub.start(title, items.distinctBy { it.id }, BroadcastHub.MAX_VIEWERS, password)
        return obj("id" to id, "items" to array(ids))
    }

    /** More of the videos chosen: a long list comes in parts. */
    fun add(data: JSONObject): JSONObject {
        seen = clock()
        val (ids, items) = take(data)
        hub.add(items)
        return obj("items" to array(ids))
    }

    /** The files in [data], and the id of each in the same order: "" for one that isn't a video or is empty. */
    private fun take(data: JSONObject): Pair<List<String>, List<BroadcastItem>> {
        val list = data.optJSONArray("files") ?: throw HubError(400, "No files.")
        insist(list.length() <= BroadcastHub.MAX_ITEMS, 400, msg("A broadcast can hold up to {} files.", BroadcastHub.MAX_ITEMS))
        val items = mutableListOf<BroadcastItem>()
        val ids = (0 until list.length()).map { i ->
            val one = list.getJSONObject(i)
            val name = one.optString("name").filter { !it.isISOControl() && it != '/' && it != '\\' }.trim().take(255)
            val type = one.optString("mime").lowercase().takeIf { VIDEO.matches(it) }
            val bytes = one.optLong("size"); val modified = one.optLong("modified")
            if (name.isEmpty() || bytes <= 0 || !BroadcastMedia.isVideo(name, type)) return@map ""
            // The same file has the same id next time, so a viewer goes on where they stopped.
            val id = hex(MessageDigest.getInstance("SHA-256").digest("$name|$bytes|$modified".toByteArray())).take(20)
            val file = PageFile(id, bytes)
            lock.withLock { files.getOrPut(id) { file } }.let {
                items += BroadcastItem(id, name, type ?: GrabFiles.mimeType(name).takeIf { m -> m.startsWith("video/") } ?: "video/mp4", bytes, modified = modified, far = it)
            }
            id
        }
        return ids to items
    }

    /** What the page found out about one of its videos: how long, how wide, and a small picture. */
    fun about(data: JSONObject): JSONObject {
        seen = clock()
        val item = broadcast?.item(data.getString("id")) ?: throw HubError(410, OVER)
        data.optLong("durationMs").takeIf { it in 1..LONGEST_MS }?.let { item.durationMs = it }
        if (data.has("wide")) item.wide = data.optBoolean("wide")
        val text = data.optString("picture")
        if (text.isNotEmpty() && text.length <= CastDesk.PICTURE * 4 / 3 + 4) {
            runCatching { Base64.getDecoder().decode(text) }.getOrNull()?.takeIf { it.size > 3 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() }
                ?.let { lock.withLock { files[item.id] }?.picture = it }
        }
        return obj("ok" to true)
    }

    /** Takes one video out; false when it was the last. */
    fun take(itemId: String): Boolean {
        val left = hub.take(itemId)
        lock.withLock { files.remove(itemId)?.gone = true; wanted.values.removeAll { it.file.id == itemId }; news.signalAll() }
        pieces.drop("$id/$itemId/")
        return left
    }

    fun end() {
        lock.withLock { over = true; wanted.clear(); news.signalAll() }
        hub.stop()
        pieces.drop("$id/")
    }

    /** The small picture of one of its videos, for the page's own list (2.2.1). */
    fun picture(itemId: String): ByteArray? = lock.withLock { files[itemId] }?.picture

    /** With a password nothing of what's in it shows before. */
    fun picture(): ByteArray? = broadcast?.takeIf { !it.locked && !it.live }?.items?.firstOrNull()?.thumbnail()

    /** As [CastDesk.Entry.json]; no address, since it's here. */
    fun json(): JSONObject = broadcast.let { b -> obj("id" to id, "by" to peer.id, "byName" to peer.name, "title" to b?.title, "files" to (b?.items?.size ?: 0),
        "screen" to (b?.live == true), "party" to false, "locked" to (b?.locked == true), "watching" to hub.activeViewers(), "address" to "", "leaf" to "",
        "picture" to (picture() != null)) }

    /**
     * The page asks what's wanted of it. Held until there's something: pieces to send, a key frame, someone starting or
     * stopping to watch the screen, other viewers than [data] says the page shows (how many, and since 2.2.1 of which
     * video); or [HOLD_MS] at most, so the hub keeps hearing from it. A piece told once is told again after [AGAIN_MS]: that answer may have been lost.
     */
    fun ask(data: JSONObject): JSONObject {
        val known = data.optInt("watching", -1); val wasOn = data.optBoolean("on")
        val knownBy = data.optJSONObject("watched")?.let { w -> w.keys().asSequence().associateWith { w.optInt(it) } }
        val until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(HOLD_MS)
        while (true) {
            seen = clock()
            // Asked before the lock: the broadcast has its own, and it may be waiting for this one.
            val watching = hub.activeViewers(); val by = hub.watched(); val on = (broadcast?.screen?.viewerCount ?: 0) > 0
            lock.withLock {
                insist(!over, 410, OVER)
                val now = System.nanoTime()
                val give = wanted.values.filter { ask -> ask.told?.let { now - it > TimeUnit.MILLISECONDS.toNanos(AGAIN_MS) } != false }.take(MOST)
                if (give.isNotEmpty() || keyFrame || watching != known || (knownBy != null && by != knownBy) || on != wasOn || now >= until) {
                    give.forEach { it.told = now }
                    return obj("pieces" to array(give.map { obj("ask" to it.id, "id" to it.file.id, "at" to it.piece * PIECE, "size" to it.size) }),
                        "key" to keyFrame, "on" to on, "watching" to watching, "watched" to JSONObject(by)).also { keyFrame = false }
                }
                news.awaitNanos(minOf(until - now, TimeUnit.SECONDS.toNanos(1)))
            }
        }
    }

    /** The page sends a piece it was asked for; [read] reads that many bytes. One nobody waits for any more is let go. */
    fun deliver(askId: String, read: (Int) -> ByteArray): JSONObject {
        seen = clock()
        val ask = lock.withLock { insist(!over, 410, OVER); wanted.values.firstOrNull { it.id == askId } } ?: return obj("ok" to false)
        val data = read(ask.size)
        insist(data.size == ask.size, 400, "Not the piece asked for.")
        lock.withLock {
            if (wanted.remove(ask.key, ask)) { ask.data = data; pieces.put(ask.key, data) }
            news.signalAll()
        }
        return obj("ok" to true)
    }

    /** The screen's packets, one or more after another, as [ScreenFeed] sends them on. */
    fun frames(body: ByteArray): JSONObject {
        seen = clock()
        val feed = broadcast?.screen ?: throw HubError(409, "Not a screen.")
        insist(!over && !feed.closed, 410, OVER)
        var at = 0
        while (at < body.size) {
            insist(body.size - at >= ScreenFeed.HEADER, 400, "Bad frames.")
            val head = ByteBuffer.wrap(body, at, ScreenFeed.HEADER)
            val type = head.get().toInt(); val key = head.get().toInt() and ScreenFeed.FLAG_KEY != 0; head.short
            val length = head.int; val time = head.long
            at += ScreenFeed.HEADER
            insist(length in 0..body.size - at, 400, "Bad frames.")
            val data = body.copyOfRange(at, at + length); at += length
            when (type) {
                ScreenFeed.TYPE_VIDEO_META -> JSONObject(String(data)).let { size = it.getInt("width").coerceIn(2, 8192) to it.getInt("height").coerceIn(2, 8192) }
                ScreenFeed.TYPE_VIDEO -> { if (key) format(feed, data); feed.video(data, key, time) }
                ScreenFeed.TYPE_AUDIO_META -> JSONObject(String(data)).let {
                    feed.configureAudio(ScreenFeed.AudioInfo("opus", it.getInt("rate").coerceIn(8_000, 96_000), it.getInt("channels").coerceIn(1, 2)))
                }
                ScreenFeed.TYPE_AUDIO -> feed.audio(data, time)
                else -> throw HubError(400, "Bad frames.")
            }
        }
        return obj("ok" to true)
    }

    /** The picture's format, read from the key frame itself; told to the viewers when it's a new one. */
    private fun format(feed: ScreenFeed, frame: ByteArray) {
        val sets = ScreenFeed.nalUnits(frame).filter { (s, _) -> s < frame.size && (frame[s].toInt() and 0x1F).let { it == 7 || it == 8 } }
            .fold(ByteArray(0)) { all, (s, e) -> all + START + frame.copyOfRange(s, e) }
        val (width, height) = size
        if (sets.isEmpty() || width == 0) return
        if (sets.contentEquals(csd) && feed.videoInfo?.let { it.width == width && it.height == height } == true) return
        csd = sets
        // A viewer told of a new format waits for a key frame, and this is one.
        settingUp = true
        try { feed.configureVideo(width, height, sets) } finally { settingUp = false }
    }

    /** One of the page's videos, read piece by piece as someone watches it. */
    private inner class PageFile(val id: String, val size: Long) : FarFile {
        @Volatile var gone = false
        @Volatile var picture: ByteArray? = null
        override fun thumbnail() = picture
        override fun open(at: Long): InputStream = Reading(this, at)
    }

    private inner class Reading(private val file: PageFile, private var at: Long) : InputStream() {
        private var piece = ByteArray(0)
        private var number = -1L
        override fun read(): Int { val one = ByteArray(1); return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (at >= file.size) return -1
            val now = at / PIECE
            if (now != number) { piece = piece(file, now); number = now }
            val from = (at - now * PIECE).toInt()
            val n = minOf(len, piece.size - from)
            System.arraycopy(piece, from, b, off, n)
            at += n
            return n
        }
    }

    /** Piece [n] of [file]: one that's kept, or from the page. The next ones are asked for along with it. */
    private fun piece(file: PageFile, n: Long): ByteArray = lock.withLock {
        val here = pieces.get(key(file, n))
        val ask = if (here == null) want(file, n) else null
        for (next in n + 1..n + AHEAD) if (next * PIECE < file.size && pieces.get(key(file, next)) == null) want(file, next)
        if (ask == null) return here!!
        ask.waiting++
        try {
            var left = TimeUnit.MILLISECONDS.toNanos(WAIT_MS)
            while (ask.data == null) {
                if (over || file.gone) throw IOException(OVER)
                if (left <= 0) throw IOException("The page doesn't answer.")
                left = news.awaitNanos(left)
            }
            ask.data!!
        } finally { if (--ask.waiting == 0 && ask.data == null) wanted.remove(ask.key, ask) }
    }

    private fun key(file: PageFile, n: Long) = "$id/${file.id}/$n"
    private fun want(file: PageFile, n: Long): Ask = key(file, n).let { key ->
        wanted.getOrPut(key) { news.signalAll(); Ask((++asks).toString(), key, file, n, minOf(PIECE.toLong(), file.size - n * PIECE).toInt()) }
    }

    companion object {
        /** What a viewer waits for before it plays: small, so jumping around answers soon also on a slow Wi-Fi. */
        const val PIECE = 512 * 1024
        /** Pieces asked for before they're needed. */
        const val AHEAD = 2
        /** Pieces told in one answer. */
        private const val MOST = 8
        /** Under [HubAccess.HERE_MS], so an idle page stays on the list. */
        const val HOLD_MS = 7_000L
        const val AGAIN_MS = 8_000L
        /** How long a viewer's request waits for the page. */
        const val WAIT_MS = 20_000L
        private const val LONGEST_MS = 1_000L * 3_600_000
        private val START = byteArrayOf(0, 0, 0, 1)
        private val VIDEO = Regex("video/[a-z0-9.+-]{1,60}")
        val OVER = msg("This broadcast has ended.")
    }
}
