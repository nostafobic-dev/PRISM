package dev.nostafobic.qefto

import android.content.Context
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.cancellation.CancellationException

/*
 * beta59 (owner): sharing works between every device in the room, the way a shareit-style app does. Only one phone
 * runs the hub; the others join it once (Hub › Connect) and then send to anyone in the room, one device or all of
 * them, and get files from anyone. A file between two joined phones passes through the hub phone. Nothing moves
 * until its recipient says yes.
 */

/** A device in the room this phone can send to. [app]: a QEFTO phone (it takes files by itself), not a browser. */
internal data class ShareDevice(val id: String, val name: String, val host: Boolean, val app: Boolean)

/**
 * A file picked to send. [file] gives the file on this phone ([temp] ones, like an app's APK, are deleted after, by
 * [discard] when they have a folder of their own).
 */
internal class ShareFile(val name: String, val size: Long, val mime: String, val temp: Boolean = false,
    val discard: (suspend () -> Unit)? = null, val file: suspend () -> File)

/**
 * 371 (point 10): the copies QEFTO makes only to send them (an app's APK, files from Android's share sheet). Each send
 * has a folder of its own, so the same app sent twice is two files and one send never deletes the other's.
 */
internal object SendCopies {
    const val APPS = "share-app"
    const val SHEET = "share-sheet"
    private val mine = ConcurrentHashMap.newKeySet<String>()

    fun folder(cache: File, kind: String): File = File(cache, "$kind/${id()}").also { mine += it.path; it.mkdirs() }
    fun drop(folder: File) { folder.deleteRecursively(); mine -= folder.path }

    /** Deletes what an earlier run of QEFTO left (it was closed while sending): nothing can send those any more. */
    fun clearLeftovers(cache: File) = listOf(APPS, SHEET).forEach { kind ->
        File(cache, kind).listFiles()?.filter { it.path !in mine }?.forEach { it.deleteRecursively() }
    }
}

/** One offer in the room, as the hub tells it. */
internal data class RoomOffer(val id: String, val name: String, val mime: String, val size: Long, val from: String, val fromName: String,
    val to: String, val toName: String, val status: String, val offset: Long, val fetched: Long, val delivered: Boolean,
    val saveError: String = "",
    /** The send it belongs to (2.1.1 part 3, N-407); null from an older hub, which doesn't say. */
    val send: SendTag? = null,
    /** Who said no: "from" its sender, "to" its recipient, "out" its sender leaving it out ([FileOffer.ended]). */
    val ended: String = "")

/** A text or link on the hub's shared clipboard (beta91: announced like files, with Copy). */
internal data class RoomClip(val id: String, val from: String, val fromName: String, val text: String,
    /** Who else got it, as the hub tells this phone ("only to you"); empty for everyone (2.1.0, 373). */
    val audience: String = "")

/** What the room looks like from this phone: who it is there, who else is in, and the offers to and from it. */
internal data class RoomState(val me: String, val devices: List<ShareDevice>, val offers: List<RoomOffer>,
    /** Every broadcast on the hub, this phone's own too (2.1.1, N-404; until then only the hub's phone had one). */
    val casts: List<RoomCast> = emptyList(), val clips: List<RoomClip> = emptyList(),
    /** Whether the hub lets every phone broadcast (an older one doesn't). */
    val everyone: Boolean = true,
    /** The devices still on the hub, told to a phone that broadcasts; null for the others. */
    val castPeers: Set<String>? = null,
    /** 2.1.1 (N-410): the hub takes only encrypted browsers, and so does a broadcast from this phone. */
    val encryptedOnly: Boolean = false)

/** The room this phone is in: its own hub ([HostRoom]) or another phone's that it joined ([JoinedRoom]). */
internal interface ShareRoom {
    val me: String
    suspend fun look(): RoomState
    /** N-407: the hub takes a send's files together ([offerAll], and answers to them); an older one takes them one by one. */
    val sends: Boolean get() = false
    /** Offers [file] to [to]; returns the offer's id. */
    suspend fun offer(to: String, file: ShareFile): String
    /** Offers a send's [files] to [to] together, each with its place in [send]; each gets its offer's id, or why it can't go. */
    suspend fun offerAll(to: String, files: List<Pair<Int, ShareFile>>, send: SendTag): List<Result<String>> =
        files.map { (_, file) -> each { offer(to, file) } }
    /** Sends the bytes of an accepted offer (nothing to do on the hub phone, which shares its files where they are). */
    suspend fun upload(id: String, file: ShareFile, progress: (Long) -> Unit)
    suspend fun answer(id: String, yes: Boolean)
    /** Answers several files of a send together. */
    suspend fun answerAll(ids: List<String>, yes: Boolean) = ids.forEach { answer(it, yes) }
    /** Takes back an offer this phone made. */
    suspend fun withdraw(id: String)
    /** The same for several; [out]: they're left out of a send that goes on. */
    suspend fun withdrawAll(ids: List<String>, out: Boolean = false) = ids.forEach { withdraw(it) }
    /** Downloads an accepted file sent to this phone (a joined phone; the hub phone saves its own as they arrive). */
    suspend fun fetch(id: String, into: File, progress: (Long) -> Unit)
    suspend fun collected(id: String)
    /** 371: whether the copy behind the offers [ids] can be deleted: nobody needs it any more ([HubLibrary.letGo]). */
    fun letGo(ids: Collection<String>): Boolean = true
    /** Puts [text] on the hub's shared clipboard (beta91: from Android's share sheet). */
    suspend fun clip(text: String)
    /** The same for the devices [to] only (2.1.0, 373); an error, and nothing sent, where the hub can't keep it to them. */
    suspend fun clip(text: String, to: Collection<String>): Unit = throw IOException(OLD_CLIPBOARD)
    /** A ticket to broadcast [id] on another device ([CastDesk.ticket]). */
    suspend fun ticket(id: String): JSONObject = throw IOException(msg("This broadcast has ended."))
    /** The small picture of broadcast [id] for the list. */
    suspend fun castPicture(id: String): ByteArray? = null
    /** Takes a text this phone sent off the clipboard again. */
    suspend fun unclip(id: String): Unit = throw IOException(msg("Can't remove this."))
}

/** N-407: how long a transfer waits for a hub that doesn't answer (the Wi-Fi went) before it gives up. */
internal const val OUTAGE_MS = 120_000L

/** [block]'s result or what went wrong; a cancellation goes on. */
private inline fun <T> each(block: () -> T): Result<T> = try { Result.success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

/** 373: a hub on an older Qefto doesn't read who a text is for, and would show it to everyone. */
internal val OLD_CLIPBOARD = msg("The hub phone's Qefto is older and can only send a text to everyone. Update it, or choose Everyone.")

/** This phone's own hub: offers go straight into its library, and its files are shared where they are, never copied. */
internal class HostRoom(private val access: HubAccess, private val library: HubLibrary, private val board: HubBoard? = null,
    /** The hub's list of broadcasts, and a ticket to one for this phone (N-404). */
    private val casts: () -> List<JSONObject> = { emptyList() }, private val ticketTo: ((String) -> JSONObject)? = null,
    private val pictureOf: (String) -> ByteArray? = { null }) : ShareRoom {
    override val me = "host"
    override suspend fun look() = RoomState(me,
        access.here().filter { it.id != me }.map { ShareDevice(it.id, it.name, false, it.app) },
        library.offered(me).map { it.row() }, casts().map(RoomCast::of),
        clips = board?.list(me).orEmpty().map { RoomClip(it.id, it.fromId, it.fromName, it.text, it.audience(me)) })
    override suspend fun ticket(id: String) = ticketTo?.invoke(id) ?: super.ticket(id)
    override suspend fun castPicture(id: String) = withContext(Dispatchers.IO) { pictureOf(id) }
    override suspend fun offer(to: String, file: ShareFile): String = withContext(Dispatchers.IO) {
        val source = file.file()
        // The offer points at the file itself; an offer for an existing file never deletes it.
        val item = HubItem(id(), sanitizeName(file.name), file.mime, source, "")
        library.offer(access.host, to, item.name, file.mime, source.length(), "", null, item).id
    }
    override val sends get() = true
    override suspend fun offerAll(to: String, files: List<Pair<Int, ShareFile>>, send: SendTag): List<Result<String>> = withContext(Dispatchers.IO) {
        // Each file first (an app's copy takes a moment), then all of them into the library at once.
        val asks = files.map { (at, file) -> each {
            val source = file.file()
            FileAsk(sanitizeName(file.name), file.mime, source.length(), at = at, direct = HubItem(id(), sanitizeName(file.name), file.mime, source, ""))
        } }
        val offers = library.offerAll(access.host, to, asks.mapNotNull { it.getOrNull() },
            send.copy(bytes = maxOf(send.bytes, asks.sumOf { it.getOrNull()?.size ?: 0 }))).iterator()
        asks.map { ask -> if (ask.isSuccess) offers.next().map { it.id } else Result.failure(ask.exceptionOrNull()!!) }
    }
    override suspend fun upload(id: String, file: ShareFile, progress: (Long) -> Unit) = Unit
    override suspend fun answer(id: String, yes: Boolean) { if (yes) library.accept(id, me) else library.decline(id, me) }
    override suspend fun withdraw(id: String) { runCatching { library.decline(id, me) } }
    override suspend fun withdrawAll(ids: List<String>, out: Boolean) = ids.forEach { runCatching { library.decline(it, me, out) } }
    override suspend fun fetch(id: String, into: File, progress: (Long) -> Unit) = throw IOException(msg("The hub phone saves its own files."))
    override suspend fun collected(id: String) = Unit
    // The hub phone's files are downloaded from where they are, so a copy made for sending has to outlive that. (A joined
    // phone's have gone up to the hub by then.)
    override fun letGo(ids: Collection<String>) = library.letGo(ids)
    override suspend fun clip(text: String) {
        (board ?: throw IOException(msg("The hub isn't running."))).post(access.host, text)
    }
    override suspend fun clip(text: String, to: Collection<String>) {
        (board ?: throw IOException(msg("The hub isn't running."))).post(access.host, text, HubBoard.targets(me, to, access.peers()))
    }
    override suspend fun unclip(id: String) { board?.remove(id, me) }
}

internal fun FileOffer.row() = RoomOffer(id, name, mime, size, from.id, from.name, to.id, to.name, status, offset, fetched, reached, saveError, send, ended)

/** Another phone's hub, joined with its code (Hub › Connect): everything goes over HTTPS like a paired browser's. */
internal data class JoinedRoom(val link: PhoneLink) : ShareRoom {
    @Volatile override var me = ""
        private set
    /** 373: whether the hub says that it keeps a text to the devices it's for. */
    @Volatile private var picks = false
    @Volatile override var sends = false
        private set

    override suspend fun look(): RoomState {
        val state = PhoneSend.call(link, "GET", "/api/state")
        picks = state.optBoolean("clipTo")
        sends = state.optBoolean("sends")
        me = state.optJSONObject("self")?.optString("id").orEmpty()
        val devices = state.optJSONArray("devices")
        val offers = state.optJSONArray("offers")
        return RoomState(me,
            (0 until (devices?.length() ?: 0)).map { devices!!.getJSONObject(it) }.filter { it.optString("id") != me }
                .map { ShareDevice(it.optString("id"), it.optString("name"), it.optBoolean("host"), it.optBoolean("app") || it.optBoolean("host")) },
            (0 until (offers?.length() ?: 0)).map { offers!!.getJSONObject(it) }.map { o ->
                RoomOffer(o.optString("id"), o.optString("name"), o.optString("mime"), o.optLong("size"), o.optString("from"), o.optString("fromName"),
                    o.optString("to"), o.optString("toName"), o.optString("status"), o.optLong("offset"), o.optLong("fetched"),
                    o.optBoolean("delivered"), o.optString("saveError"), SendTag.of(o.optJSONObject("send")), o.optString("ended"))
            },
            // An older hub only has its own phone's.
            state.optJSONArray("casts")?.let { a -> (0 until a.length()).map { RoomCast.of(a.getJSONObject(it)) } }
                ?: listOfNotNull(state.optJSONObject("broadcast")?.takeIf { it.optBoolean("active") }?.let { RoomCast.of(it.put("by", "host")) }),
            state.optJSONArray("clips").let { clips ->
                (0 until (clips?.length() ?: 0)).map { clips!!.getJSONObject(it) }
                    .map { RoomClip(it.optString("id"), it.optString("from"), it.optString("fromName"), it.optString("text"), it.optString("audience")) }
            },
            everyone = state.has("casts"),
            castPeers = state.optJSONArray("castPeers")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() },
            encryptedOnly = state.optBoolean("encryptedOnly"))
    }

    override suspend fun ticket(id: String) = PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "castTicket").put("id", id))
    override suspend fun castPicture(id: String): ByteArray? = withContext(Dispatchers.IO) {
        (URL("${link.base}/api/cast/$id").openConnection() as HttpsURLConnection).run {
            connectTimeout = 6_000; readTimeout = 8_000
            try { if (responseCode == 200) inputStream.use { it.readUpTo(256 * 1024) } else null } finally { disconnect() }
        }
    }

    override suspend fun offer(to: String, file: ShareFile): String {
        val size = file.size.takeIf { it >= 0 } ?: withContext(Dispatchers.IO) { file.file().length() }
        return PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "offer").put("to", to).put("name", sanitizeName(file.name))
            .put("size", size).put("mime", file.mime).put("sha256", "")).getString("id")
    }

    override suspend fun offerAll(to: String, files: List<Pair<Int, ShareFile>>, send: SendTag): List<Result<String>> {
        if (!sends) return super.offerAll(to, files, send)
        val sizes = files.map { (_, file) -> each { file.size.takeIf { it >= 0 } ?: withContext(Dispatchers.IO) { file.file().length() } } }
        val list = org.json.JSONArray()
        files.zip(sizes).forEach { (one, size) -> size.getOrNull()?.let { list.put(JSONObject().put("at", one.first)
            .put("name", sanitizeName(one.second.name)).put("size", it).put("mime", one.second.mime)) } }
        val known = send.copy(bytes = maxOf(send.bytes, sizes.sumOf { it.getOrNull() ?: 0 }))
        val sent = if (list.length() == 0) null else PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "offers").put("to", to)
            .put("send", known.json()).put("files", list), readTimeout = 60_000).getJSONArray("offers")
        var next = 0
        return sizes.map { size ->
            if (size.isFailure) Result.failure(size.exceptionOrNull()!!)
            else sent!!.getJSONObject(next++).let { o -> o.optString("id").ifEmpty { null }?.let { Result.success(it) } ?: Result.failure(IOException(o.optString("error"))) }
        }
    }

    /**
     * One piece of an upload. The Wi-Fi going for a while doesn't end it (N-407): with the hub out of reach it tries again
     * until it answers, for [OUTAGE_MS] at most, and asks how much arrived, as only the answer may have been lost.
     */
    private suspend fun piece(id: String, offset: Long, buffer: ByteArray, count: Int): Long {
        var tries = 0
        while (true) {
            val e = try { return PhoneSend.chunk(link, id, offset, buffer, count) } catch (e: PhoneSend.HttpFailure) { throw e } catch (e: IOException) { e }
            val there = awaitHub(e).optJSONArray("offers")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("id") == id } }
            val at = there?.takeIf { it.optString("status") in setOf("accepted", "transferring") }?.optLong("offset", -1) ?: throw e
            if (at == offset + count) return at
            if (at != offset || ++tries >= 3) throw e
        }
    }

    /** The hub's state once it answers again after [e]; throws [e] when it doesn't for [OUTAGE_MS]. */
    private suspend fun awaitHub(e: IOException): JSONObject {
        val until = System.nanoTime() + OUTAGE_MS * 1_000_000
        while (true) {
            try { return PhoneSend.call(link, "GET", "/api/state") }
            catch (gone: PhoneSend.HttpFailure) { throw gone }
            catch (_: IOException) { if (System.nanoTime() > until) throw e }
            delay(1_000)
        }
    }

    /** The bytes in 1 MiB pieces, then the hub checks them against their SHA-256. */
    override suspend fun upload(id: String, file: ShareFile, progress: (Long) -> Unit) {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1024 * 1024)
        var offset = 0L
        withContext(Dispatchers.IO) {
            val source = file.file()
            val size = source.length()
            source.inputStream().use { input ->
                while (offset < size) {
                    ensureActive()
                    val count = PhoneSend.fill(input, buffer, minOf(buffer.size.toLong(), size - offset).toInt())
                    if (count <= 0) throw IOException(msg("The file got shorter while sending."))
                    hash.update(buffer, 0, count)
                    offset = piece(id, offset, buffer, count)
                    progress(offset)
                }
            }
        }
        val done = JSONObject().put("op", "finish").put("id", id).put("sha256", hex(hash.digest()))
        // Asked again after an outage: the hub answers a second one the same.
        var tries = 0
        while (true) {
            try { PhoneSend.call(link, "POST", "/api/action", done, readTimeout = 600_000); return } catch (e: PhoneSend.HttpFailure) { throw e }
            catch (e: IOException) { if (++tries >= 3) throw e; awaitHub(e) }
        }
    }

    override suspend fun answer(id: String, yes: Boolean) {
        PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", if (yes) "accept" else "decline").put("id", id))
    }

    override suspend fun withdraw(id: String) {
        runCatching { PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "decline").put("id", id)) }
    }

    override suspend fun answerAll(ids: List<String>, yes: Boolean) {
        if (sends && ids.size > 1) together(ids, yes) else super.answerAll(ids, yes)
    }

    override suspend fun withdrawAll(ids: List<String>, out: Boolean) {
        if (sends) runCatching { together(ids, false, out) } else super.withdrawAll(ids, out)
    }

    private suspend fun together(ids: List<String>, yes: Boolean, out: Boolean = false) {
        PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", if (yes) "accept" else "decline").put("ids", org.json.JSONArray(ids)).put("out", out), readTimeout = 60_000)
    }

    /** Downloads into [into], going on from what's already there if an earlier try broke off. */
    override suspend fun fetch(id: String, into: File, progress: (Long) -> Unit) = withContext(Dispatchers.IO) {
        into.parentFile?.mkdirs()
        val have = if (into.exists()) into.length() else 0L
        val connection = URL("${link.base}/api/received/$id?download=1").openConnection() as HttpsURLConnection
        connection.connectTimeout = 8000; connection.readTimeout = 60_000
        if (have > 0) connection.setRequestProperty("Range", "bytes=$have-")
        try {
            val code = connection.responseCode
            if (code !in 200..299) { PhoneSend.read(connection); throw IOException(msg("The hub said no ({}).", code)) }
            val append = code == 206
            var total = if (append) have else 0L
            connection.inputStream.use { input ->
                java.io.FileOutputStream(into, append).use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n); total += n
                        progress(total)
                    }
                }
            }
        } finally { connection.disconnect() }
    }

    override suspend fun collected(id: String) {
        runCatching { PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "collected").put("id", id)) }
    }
    override suspend fun clip(text: String) {
        PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "clip").put("text", text))
    }
    override suspend fun clip(text: String, to: Collection<String>) {
        if (!picks) throw IOException(OLD_CLIPBOARD)
        PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "clip").put("text", text).put("to", org.json.JSONArray(to.toList())))
    }
    override suspend fun unclip(id: String) {
        PhoneSend.call(link, "POST", "/api/action", JSONObject().put("op", "clipRemove").put("id", id))
    }
}

/**
 * Sending and receiving for the Share tab (beta59): the devices in the room, the files this phone is sending (one
 * row per file and recipient, with live progress, or that it was declined) and the files sent to it. It follows the
 * hub phone's own hub while that runs, otherwise the hub this phone joined in Hub › Connect.
 */
internal object Sharing {
    /** [Ready] (371): a browser said yes, and the file goes once its owner taps Save file there. */
    enum class Phase { Waiting, Asking, Sending, Ready, Delivering, Done, Declined, Failed, Stopped;
        val active get() = this in setOf(Waiting, Asking, Sending, Ready, Delivering)
    }

    /** One file going to one device. [done] counts bytes: uploaded while Sending, received by them while Delivering. */
    data class Outgoing(val key: Long, val batch: Long, val name: String, val size: Long, val to: ShareDevice, val phase: Phase = Phase.Waiting,
        val done: Long = 0, val message: String = "", val offer: String = "", val uploaded: Boolean = false,
        /** The send it went with (N-407: one card for each) and its place in it. */
        val send: Long = batch, val at: Int = 0,
        /** When it was over (clock time); 0 while it isn't. */
        val over: Long = 0) {
        val progress get() = if (size > 0) (done.toFloat() / size).coerceIn(0f, 1f) else if (phase == Phase.Done) 1f else 0f
        /**
         * How far it is in all, 0 to 1, for the hub mark, the Send bar and the notification: going up to the hub is the
         * first half and their download the second. 371: a browser's too, now that it counts as sent once it's saved there;
         * the hub phone's own file to a browser only has the download ([uploaded] false).
         */
        val share get() = when (phase) {
            Phase.Done -> 1f
            Phase.Sending -> progress * 0.5f
            Phase.Ready -> if (uploaded) 0.5f else 0f
            Phase.Delivering -> if (to.app || uploaded) 0.5f + progress * 0.5f else progress
            else -> 0f
        }
        /** N-356: offered and still waiting for a yes (an accepted one waits for its turn to upload). */
        val asking get() = phase == Phase.Asking && message != READY
    }

    enum class InPhase { Asking, Receiving, Saving, Saved, Declined, Failed;
        val active get() = this in setOf(Asking, Receiving, Saving)
    }

    /** One file sent to this phone. */
    data class Incoming(val id: String, val name: String, val mime: String, val size: Long, val fromId: String, val fromName: String,
        val phase: InPhase, val done: Long = 0, val savedAs: String = "", val message: String = "",
        /** The send it came with (N-407); null: a file by itself. */
        val send: SendTag? = null, val over: Long = 0) {
        /** Its card: the sender's own name for the send, kept apart from other devices'. */
        val card get() = "$fromId/${send?.id ?: id}"
        val progress get() = if (size > 0) (done.toFloat() / size).coerceIn(0f, 1f) else 0f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val hosted = MutableStateFlow<HostRoom?>(null)
    private val roomFlow = MutableStateFlow<ShareRoom?>(null)
    /** The room this phone is in, or null: then the Share tab asks to connect first. */
    val room: StateFlow<ShareRoom?> = roomFlow.asStateFlow()
    private val devicesFlow = MutableStateFlow<List<ShareDevice>>(emptyList())
    val devices: StateFlow<List<ShareDevice>> = devicesFlow.asStateFlow()
    private val outgoingFlow = MutableStateFlow<List<Outgoing>>(emptyList())
    val outgoing: StateFlow<List<Outgoing>> = outgoingFlow.asStateFlow()
    private val incomingFlow = MutableStateFlow<List<Incoming>>(emptyList())
    val incoming: StateFlow<List<Incoming>> = incomingFlow.asStateFlow()
    /** A problem reaching the room, shown in the Share tab ("" when fine). */
    private val troubleFlow = MutableStateFlow("")
    val trouble: StateFlow<String> = troubleFlow.asStateFlow()
    private val castsFlow = MutableStateFlow<List<RoomCast>>(emptyList())
    /** What the other devices on this hub broadcast (2.1.1, N-404), the hub's phone first. */
    val casts: StateFlow<List<RoomCast>> = castsFlow.asStateFlow()
    private val everyoneFlow = MutableStateFlow(true)
    /** False on an older hub, where only its own phone can broadcast. */
    val everyone: StateFlow<Boolean> = everyoneFlow.asStateFlow()
    private val clipsFlow = MutableStateFlow<List<RoomClip>>(emptyList())
    /** The hub's shared clipboard, newest first (beta91: the Receive view shows what others sent). */
    val clips: StateFlow<List<RoomClip>> = clipsFlow.asStateFlow()
    /** This phone's id in the room ("host" on the hub phone), once it has looked. */
    @Volatile var me = ""
        private set

    /** Where a joined phone keeps files while they download, and how it saves them into Received. Set by [attach]. */
    @Volatile internal var inbox: File? = null
    @Volatile internal var save: (File, String) -> String = { _, name -> name }
    @Volatile private var context: Context? = null

    private var next = 0L
    private val sources = ConcurrentHashMap<Long, ShareFile>()
    /** How each send of this phone is called in the room ([SendTag]); [Outgoing.send] is its number here. */
    private val tags = ConcurrentHashMap<Long, SendTag>()
    /** Which send a file belongs to in the room of an older hub, which doesn't say. */
    private val loose = LooseSends()
    private val looseTags = ConcurrentHashMap<String, SendTag>()
    /** 371: every offer made for a batch whose file is a copy ([ShareFile.temp]): it goes once none of them needs it. */
    private val copyOffers = ConcurrentHashMap<Long, MutableSet<String>>()
    private val uploads = ConcurrentHashMap<Long, Job>()
    @Volatile private var sender: Job? = null
    /** Files this joined phone accepted: id → name, until they're saved. */
    private val accepted = ConcurrentHashMap<String, Boolean>()
    @Volatile private var fetcher: Job? = null
    /** Rows a joined phone keeps after the hub forgets their offers (saved, failed). */
    private val kept = ConcurrentHashMap<String, Incoming>()

    init {
        scope.launch {
            combine(hosted, PhoneSend.state) { host, joined -> host ?: (joined as? PhoneSend.State.Connected)?.let { JoinedRoom(it.link) } }
                .distinctUntilChanged().collectLatest { room ->
                    roomFlow.value = room
                    troubleFlow.value = ""
                    if (room == null) { left(); return@collectLatest }
                    var misses = 0
                    while (true) {
                        try {
                            poll(room); misses = 0; troubleFlow.value = ""
                        } catch (e: CancellationException) { throw e } catch (e: Exception) {
                            if (e is PhoneSend.HttpFailure && e.status == 401) { PhoneSend.ended(); return@collectLatest }
                            // 2.1.1 (N-399): a hub that doesn't answer has nobody in it and nothing on, as far as this phone can tell.
                            if (++misses >= 3) { troubleFlow.value = PhoneSend.friendly(e); devicesFlow.value = emptyList(); castsFlow.value = emptyList() }
                        }
                        val busy = outgoingFlow.value.any { it.phase.active && it.phase != Phase.Ready } || incomingFlow.value.any { it.phase == InPhase.Receiving }
                        delay(if (busy) 800 else 1_600)
                    }
                }
        }
    }

    /** Called once from the app: saving into Received, and the incoming-file notification for a joined phone. */
    fun attach(app: Context) {
        if (context != null) return
        val c = app.applicationContext
        context = c
        // rc4 (item 11): sending and receiving show in the notification shade too.
        HubTransferNotices.start(c)
        inbox = File(c.cacheDir, "share-in")
        scope.launch { runCatching { SendCopies.clearLeftovers(c.cacheDir) } }
        save = { file, name ->
            GrabFiles.publish(c, file, GrabStore.get(c).settings.value.destination.copy(section = "Received"), name)
                // beta91 (owner): "Saved to Received · Open" when it's in.
                .also { runCatching { ReceivedNotice.saved(c, it) } }.name
        }
    }

    /** The hub phone's own hub, while it runs (set by HubService). */
    fun hosting(room: HostRoom?) { hosted.value = room }

    // ---------------------------------------------------------------------------------------------------------------
    // Sending
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Sends [files] to each of [to], after anything already going. Returns the batches it made (one per file; N-356:
     * Share › Send's bar follows them until they're delivered), none when there was nothing to send or no hub. [title]: the
     * folder they are, for their card.
     */
    fun send(files: List<ShareFile>, to: List<ShareDevice>, title: String = ""): List<Long> {
        if (files.isEmpty() || to.isEmpty() || roomFlow.value == null) return emptyList()
        val rows = synchronized(this) {
            val send = next++
            tags[send] = SendTag(id(), files = files.size, bytes = files.sumOf { it.size.coerceAtLeast(0) }, title = title)
            files.flatMapIndexed { at, file ->
                val batch = next++
                sources[batch] = file
                to.map { device -> Outgoing(next++, batch, sanitizeName(file.name), file.size, device, send = send, at = at) }
            }
        }
        outgoingFlow.update { it + rows }
        QeftoLog.i("share", "Sending ${files.size} file(s) to ${to.size} device(s)")
        if (sender?.isActive != true) sender = scope.launch { run() }
        return rows.map { it.batch }.distinct()
    }

    /**
     * Offers what waits to go. N-407: a send's files to a device all at once, so it's asked about the whole send; a hub
     * on an older Qefto gets up to eight at a time (it allows twelve for each device). True when it offered something.
     */
    private suspend fun offerWaiting(room: ShareRoom): Boolean {
        val rows = outgoingFlow.value
        val waiting = rows.filter { it.phase == Phase.Waiting && sources.containsKey(it.batch) }
        val parts = if (!room.sends) waiting.take((8 - rows.count { it.asking }).coerceAtLeast(0)).map { listOf(it) }
            else waiting.groupBy { it.send to it.to.id }.values.mapNotNull { part ->
                val asked = rows.count { it.asking && it.to.id == part.first().to.id }
                // Never half of a send: it waits until there's room for all of it.
                part.take(HubLibrary.MOST_WAITING).takeIf { asked + it.size <= HubLibrary.MOST_WAITING }
            }
        for (part in parts) {
            val first = part.first()
            val files = part.map { it.at to (sources[it.batch] ?: return true) }
            val offers = try {
                if (room.sends) room.offerAll(first.to.id, files, tags[first.send] ?: SendTag(id(), files = part.size))
                else listOf(each { room.offer(first.to.id, files.single().second) })
            } catch (e: CancellationException) { throw e } catch (e: Exception) { part.map { Result.failure(e) } }
            val made = part.zip(offers).associate { (row, offer) -> row.key to offer }
            part.zip(files).forEach { (row, file) ->
                made.getValue(row.key).getOrNull()?.let { if (file.second.temp) copyOffers.getOrPut(row.batch) { ConcurrentHashMap.newKeySet() } += it }
            }
            change { row ->
                val offer = made[row.key]
                if (offer == null || row.phase != Phase.Waiting) row
                else offer.fold({ row.copy(phase = Phase.Asking, offer = it) }, { row.copy(phase = Phase.Failed, message = PhoneSend.friendly(it)) })
            }
            // Stopped while the offers were being made: take them back.
            val now = outgoingFlow.value.associate { it.key to it.offer }
            made.mapNotNull { (key, offer) -> offer.getOrNull()?.takeIf { now[key] != it } }.let { if (it.isNotEmpty()) room.withdrawAll(it) }
        }
        return parts.isNotEmpty()
    }

    /**
     * The sending loop: what waits is offered ([offerWaiting]) and each accepted file is uploaded in turn. Answers and the
     * recipients' progress come in through [poll].
     */
    private suspend fun run() {
        while (true) {
            val room = roomFlow.value
            val rows = outgoingFlow.value
            if (room == null) { rows.filter { it.phase.active }.forEach { mark(it.key) { r -> r.copy(phase = Phase.Failed, message = msg("Disconnected")) } }; tidy(); return }
            if (rows.none { it.phase.active }) { tidy(); return }
            var worked = offerWaiting(room)
            // An accepted one: its bytes go up now (a joined phone), then wait for the recipient to take them.
            outgoingFlow.value.firstOrNull { it.phase == Phase.Asking && it.message == READY }?.let { row ->
                worked = true
                mark(row.key) { it.copy(phase = Phase.Sending, message = "", done = 0, uploaded = true) }
                val job = scope.launch {
                    try {
                        room.upload(row.offer, sources.getValue(row.batch)) { at -> mark(row.key) { it.copy(done = at) } }
                        // The hub has it all; now it's the recipient's turn.
                        mark(row.key) { if (it.phase == Phase.Sending) it.copy(phase = Phase.Delivering, done = 0) else it }
                    } catch (e: CancellationException) {
                        scope.launch { room.withdraw(row.offer) }
                        throw e
                    } catch (e: Exception) {
                        QeftoLog.w("share", "Sending a file (${row.size} bytes) failed: ${PhoneSend.friendly(e)}", e)
                        mark(row.key) { if (it.phase == Phase.Sending) it.copy(phase = Phase.Failed, message = PhoneSend.friendly(e)) else it }
                        scope.launch { room.withdraw(row.offer) }
                        if (e is PhoneSend.HttpFailure && e.status == 401) PhoneSend.ended()
                    }
                }
                uploads[row.key] = job
                // Another send is offered at once, not after this one's last file.
                try { while (kotlinx.coroutines.withTimeoutOrNull(400) { job.join() } == null) offerWaiting(room) }
                catch (e: CancellationException) { job.cancel(); throw e } finally { uploads.remove(row.key) }
            }
            if (!worked) delay(400)
        }
    }

    /** Stops [batch] (one file, to everyone it was going to), or everything still going when null. */
    fun stop(batch: Long? = null) = end({ batch == null || it.batch == batch }) { it.copy(phase = Phase.Stopped, message = msg("Stopped")) }

    /** N-407: stops the send [send], to the device [to] alone when it's named. What arrived stays there. */
    fun stopSend(send: Long, to: String? = null) = end({ it.send == send && (to == null || it.to.id == to) }) { it.copy(phase = Phase.Stopped, message = msg("Stopped")) }

    /** Leaves the files [keys] (each to its device) out of their send: they come off the list. */
    fun leaveOut(keys: Set<Long>) = end({ it.key in keys }, out = true) { null }

    private fun end(which: (Outgoing) -> Boolean, out: Boolean = false, change: (Outgoing) -> Outgoing?) {
        val room = roomFlow.value
        val stopping = outgoingFlow.value.filter { it.phase.active && which(it) }
        if (stopping.isEmpty()) return tidy()
        val keys = stopping.mapTo(HashSet()) { it.key }
        stopping.forEach { uploads[it.key]?.cancel() }
        outgoingFlow.update { all -> all.mapNotNull { if (it.key in keys && it.phase.active) change(it)?.stamped() else it } }
        val offers = stopping.mapNotNull { it.offer.ifEmpty { null } }
        if (offers.isNotEmpty() && room != null) scope.launch { room.withdrawAll(offers, out) }
        tidy()
    }

    /** Puts [text] on the hub's shared clipboard, for every connected device (beta91) or only the ones ticked in [to] (373). */
    suspend fun postText(text: String, to: SendTo = SendTo()) = withContext(Dispatchers.IO) {
        val room = roomFlow.value ?: throw IOException(msg("Connect to a hub first."))
        if (to.everyone) room.clip(text) else room.clip(text, to.ids)
        runCatching { poll(room) }
        Unit
    }

    /** Takes a text this phone sent off the clipboard (373). */
    suspend fun removeText(id: String) = withContext(Dispatchers.IO) {
        val room = roomFlow.value ?: throw IOException(msg("Connect to a hub first."))
        room.unclip(id)
        runCatching { poll(room) }
        Unit
    }

    fun clearFinished() { outgoingFlow.update { all -> all.filter { it.phase.active } }; tidy() }

    /** N-407: takes the sends [sends] off the list, those of them that are over. */
    fun clearSends(sends: Set<Long>) {
        val going = outgoingFlow.value.filter { it.phase.active }.mapTo(HashSet()) { it.send }
        outgoingFlow.update { all -> all.filter { it.send !in sends || it.send in going } }
        tidy()
    }

    /** Whether [batch] can be sent again: it failed or was stopped, and its file is still at hand. */
    fun canRetry(rows: List<Outgoing>): Boolean =
        rows.any { it.phase in RETRY } && rows.none { it.phase.active } && sources.containsKey(rows.first().batch) && roomFlow.value != null

    /**
     * beta91 (owner: "Retry a failed transfer"): sends [batch]'s failed or stopped rows again, from the start, to the same
     * devices (by name, if one came back with a new id). Returns false when the file is gone (it was cleared).
     */
    fun retry(batch: Long): Boolean = again { it.batch == batch && it.phase in RETRY }

    /**
     * N-407: sends again what didn't go of the send [send] (or was stopped), to the device [to] alone when it's named; one
     * that said no to all of it is asked again. A file someone left out stays out.
     */
    fun retrySend(send: Long, to: String? = null): Boolean {
        val refused = outgoingFlow.value.filter { it.send == send }.groupBy { it.to.id }.filterValues { files -> files.all { it.phase == Phase.Declined } }.keys
        return again { it.send == send && (to == null || it.to.id == to) && (it.phase in RETRY || (it.phase == Phase.Declined && it.to.id in refused)) }
    }

    /** Whether [retrySend] has anything to send. */
    fun canRetrySend(rows: List<Outgoing>) = roomFlow.value != null && rows.any { sources.containsKey(it.batch) && (it.phase in RETRY || it.phase == Phase.Declined) }

    private fun again(which: (Outgoing) -> Boolean): Boolean {
        if (roomFlow.value == null || outgoingFlow.value.none { which(it) && sources.containsKey(it.batch) }) return false
        val now = devicesFlow.value
        outgoingFlow.update { all ->
            all.map { row ->
                if (!which(row) || !sources.containsKey(row.batch)) return@map row
                val to = now.firstOrNull { it.id == row.to.id } ?: now.firstOrNull { it.name == row.to.name } ?: row.to
                row.copy(phase = Phase.Waiting, done = 0, message = "", offer = "", to = to, uploaded = false, over = 0)
            }
        }
        QeftoLog.i("share", "Sending a file again")
        if (sender?.isActive != true) sender = scope.launch { run() }
        return true
    }

    /** The file of [Outgoing.batch], while it's at hand, for its picture. */
    fun fileOf(batch: Long): ShareFile? = sources[batch]
    /** The folder a send was, or "". */
    fun titleOf(send: Long): String = tags[send]?.title.orEmpty()

    private fun mark(key: Long, change: (Outgoing) -> Outgoing) = change { if (it.key == key) change(it) else it }
    private fun change(one: (Outgoing) -> Outgoing) = outgoingFlow.update { all -> all.map { row -> one(row).let { if (it === row) row else it.stamped() } } }

    /** With the time it was over, for its card. */
    private fun Outgoing.stamped() = if (phase.active || over > 0) this else copy(over = System.currentTimeMillis())

    /**
     * Deletes temporary files (an app's APK) once nothing is sending them any more, nor can send them again, nor (371)
     * may still download them from this phone's hub ([ShareRoom.letGo]).
     */
    @Synchronized private fun tidy() {
        // A refused file can be sent again too (N-407), but isn't kept as a copy for that.
        val busy = outgoingFlow.value.filter { it.phase.active || it.phase in RETRY || (it.phase == Phase.Declined && sources[it.batch]?.temp == false) }.map { it.batch }.toSet()
        tags.keys.retainAll(outgoingFlow.value.mapTo(HashSet()) { it.send })
        sources.entries.removeAll { (batch, file) ->
            if (batch in busy) return@removeAll false
            if (!file.temp) return@removeAll true
            if (roomFlow.value?.letGo(copyOffers[batch].orEmpty()) == false) return@removeAll false
            copyOffers.remove(batch)
            scope.launch { runCatching { file.discard?.invoke() ?: file.file().delete() } }
            true
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Receiving
    // ---------------------------------------------------------------------------------------------------------------

    /** Says yes or no to files sent to this phone. Accepted files are saved in Received as they arrive. */
    fun answer(ids: List<String>, yes: Boolean): Int {
        val room = roomFlow.value ?: return 0
        var done = 0
        val rows = incomingFlow.value.filter { it.id in ids && it.phase == InPhase.Asking }
        // Shown at once; the hub confirms on the next look.
        incomingFlow.update { all -> all.map { if (it.id in ids && it.phase == InPhase.Asking) it.copy(phase = if (yes) InPhase.Receiving else InPhase.Declined) else it } }
        rows.forEach { row -> if (yes) accepted[row.id] = true; done++ }
        scope.launch {
            // An older hub is answered file by file, and one that's gone there doesn't stop the others.
            (if (room.sends) listOf(rows.map { it.id }) else rows.map { listOf(it.id) }).filter { it.isNotEmpty() }.forEach { part ->
                try { room.answerAll(part, yes) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    part.forEach(accepted::remove)
                    incomingFlow.update { all -> all.map { if (it.id in part) it.copy(phase = InPhase.Failed, message = PhoneSend.friendly(e)) else it } }
                }
            }
            runCatching { poll(room) }
        }
        return done
    }

    /** N-407: says yes to the files [yes] of a send and no to the rest of [all]. */
    fun answer(all: List<String>, yes: Set<String>): Int {
        val no = all.filter { it !in yes }
        if (no.isNotEmpty()) answer(no, false)
        return if (yes.isEmpty()) 0 else answer(all.filter { it in yes }, true)
    }

    /** Stops receiving a file (it's declined; the sender sees that). */
    fun stopReceiving(id: String) = stopReceiving(listOf(id))

    /** Files stopped by themselves while the rest of their send goes on ([stopReceiving]'s out). */
    private val leftOut = ConcurrentHashMap.newKeySet<String>()

    /**
     * Stops receiving the files [ids]; a file being saved is here already, and stays. [out] (2.2.1): they're left out of a
     * send that goes on, as the ones unticked before it was accepted.
     */
    fun stopReceiving(ids: Collection<String>, out: Boolean = false) {
        val room = roomFlow.value ?: return
        val going = incomingFlow.value.filter { it.id in ids && it.phase.active && it.phase != InPhase.Saving }.map { it.id }
        if (going.isEmpty()) return
        going.forEach(accepted::remove)
        val stopped = going.toHashSet()
        if (out) leftOut += stopped
        incomingFlow.update { all -> all.map { if (it.id in stopped && it.phase.active) it.copy(phase = InPhase.Declined, message = if (out) "" else msg("Stopped"), over = System.currentTimeMillis()) else it } }
        scope.launch { runCatching { room.answerAll(going, false) } }
    }

    /** N-407: takes the sends [cards] off the list ([Incoming.card]), those of them that are over. */
    fun clearReceived(cards: Set<String>) {
        val going = incomingFlow.value.filter { it.phase.active }.mapTo(HashSet()) { it.card }
        val gone = incomingFlow.value.filter { it.card in cards && it.card !in going }.mapTo(HashSet()) { it.id }
        hidden += gone
        gone.forEach(kept::remove)
        incomingFlow.update { all -> all.filter { it.id !in gone } }
    }

    /** Rows cleared from the list, so the next look doesn't bring them back. */
    private val hidden = ConcurrentHashMap.newKeySet<String>()

    // ---------------------------------------------------------------------------------------------------------------
    // Looking at the room
    // ---------------------------------------------------------------------------------------------------------------

    internal suspend fun poll(room: ShareRoom) {
        // 2.1.1: a file offered while the hub answers isn't in that answer yet; the next look asks after it.
        val asked = outgoingFlow.value.mapTo(HashSet()) { it.offer }
        val state = room.look()
        devicesFlow.value = state.devices
        castsFlow.value = state.casts.filter { it.by != state.me }
        everyoneFlow.value = state.everyone
        state.castPeers?.let { Casting.joined.value?.keep(it) }
        Casting.joined.value?.encrypt(state.encryptedOnly)
        clipsFlow.value = state.clips
        me = state.me
        // beta91 (owner): texts and a broadcast starting are announced like files, with nothing to accept.
        runCatching { RoomNotices.look(context, room, state) }
        val offers = state.offers.associateBy { it.id }
        // What this phone is sending.
        change { row ->
            if (!row.phase.active || row.offer.isEmpty()) return@change row
            val o = offers[row.offer] ?: return@change if (row.offer !in asked) row else when (row.phase) {
                Phase.Asking -> row.copy(phase = Phase.Failed, message = msg("Not accepted within 5 minutes."))
                Phase.Ready -> row.copy(phase = Phase.Failed, message = msg("The transfer ended."))
                // The hub forgets very old offers; a file it had whole was taken.
                Phase.Delivering -> row.copy(phase = Phase.Done, done = row.size)
                else -> row
            }
            // An installed app's size is known once its copy is made.
            outgoingStep(if (row.size < 0) row.copy(size = o.size) else row, o)
        }
        if (sources.values.any { it.temp }) tidy()
        // What's sent to this phone.
        val mine = state.offers.filter { it.to == state.me && it.id !in hidden && it.ended != "out" }
        val fresh = mine.map { o -> incomingRow(if (o.send != null) o else o.copy(send = looseTag(o)), state.me == "host") }
        incomingFlow.update { previous ->
            val before = previous.associateBy { it.id }
            val now = fresh.map { row ->
                val old = before[row.id]
                when {
                    // A joined phone's own download progress and result, which the hub doesn't know.
                    kept[row.id] != null -> kept.getValue(row.id)
                    old != null && old.phase == InPhase.Receiving && row.phase == InPhase.Asking -> old
                    old != null && old.phase == InPhase.Declined && row.phase == InPhase.Asking -> old
                    else -> row
                }
            }
            val gone = previous.filter { p -> p.id !in offers && p.id !in hidden && (kept[p.id] != null || !p.phase.active) }
                .map { kept[it.id] ?: it }
            settled(gone + now, before)
        }
        looseTags.keys.retainAll(incomingFlow.value.mapTo(HashSet()) { it.id })
        // A joined phone downloads what it accepted once the hub has it whole.
        if (state.me != "host" && accepted.isNotEmpty() && fetcher?.isActive != true) {
            val ready = mine.filter { accepted.containsKey(it.id) && it.status == "complete" }
            if (ready.isNotEmpty()) fetcher = scope.launch { ready.forEach { fetchOne(room, it) } }
        }
        if (state.me != "host") context?.let { c -> runCatching { IncomingNotice.update(c, mine.filter { it.status == "pending" }.map { it.id to senderName(it.from, it.fromName) }) } }
    }

    /** [rows] with the time each was over, and without a file's earlier try once it was sent again in the same send. */
    private fun settled(rows: List<Incoming>, before: Map<String, Incoming>): List<Incoming> {
        val again = HashMap<String, String>()
        rows.forEach { row -> row.send?.takeIf { it.files > 0 }?.let { again["${row.card}#${it.at}"] = row.id } }
        return rows.filter { row -> row.phase.active || row.send == null || row.send.files == 0 || again["${row.card}#${row.send.at}"] == row.id }
            .map { row ->
                val over = if (row.phase.active) 0L else before[row.id]?.over?.takeIf { it > 0 } ?: row.over.takeIf { it > 0 } ?: System.currentTimeMillis()
                if (row.over == over) row else row.copy(over = over)
            }
    }

    /** An older hub doesn't say which send a file belongs to: a sender's files that come together are one ([LooseSends]). */
    private fun looseTag(o: RoomOffer) = looseTags.getOrPut(o.id) {
        loose.tag(o.from) { one -> incomingFlow.value.any { it.phase.active && it.send?.id == one } }
    }

    private fun outgoingStep(row: Outgoing, o: RoomOffer): Outgoing = when (o.status) {
        "pending" -> row.copy(phase = Phase.Asking)
        // Accepted: a joined phone uploads it next ([run] picks rows marked READY).
        "accepted", "transferring" -> if (row.phase == Phase.Asking) row.copy(message = READY) else row
        "complete" -> {
            // 371 (point 10): sent once they have it: a QEFTO phone says so, a browser has downloaded all of it. Before, a
            // browser's yes was enough, and a copy made for sending was deleted before anyone could save it.
            val taken = o.delivered || (!row.to.app && o.fetched >= o.size)
            when {
                row.phase == Phase.Sending -> row
                taken -> row.copy(phase = Phase.Done, done = row.size, message = "")
                !row.to.app && o.fetched <= 0 -> row.copy(phase = Phase.Ready, done = 0, message = "")
                else -> row.copy(phase = Phase.Delivering, done = o.fetched, message = "")
            }
        }
        "declined" -> if (row.asking) row.copy(phase = Phase.Declined, message = "") else row.copy(phase = Phase.Failed, message = msg("Stopped by {}", row.to.name))
        "expired" -> row.copy(phase = Phase.Failed, message = if (row.phase == Phase.Asking) msg("Not accepted within 5 minutes.") else msg("The transfer ended."))
        "failed" -> row.copy(phase = Phase.Failed, message = msg("The file didn't check out. Send it again."))
        else -> row
    }

    internal fun incomingRow(o: RoomOffer, host: Boolean): Incoming {
        val base = Incoming(o.id, o.name, o.mime, o.size, o.from, o.fromName, InPhase.Asking, send = o.send)
        return when (o.status) {
            "pending" -> base
            "accepted", "transferring" -> base.copy(phase = InPhase.Receiving, done = o.offset)
            "complete" -> when {
                o.saveError.isNotEmpty() -> base.copy(phase = InPhase.Failed, message = o.saveError)
                o.delivered -> base.copy(phase = InPhase.Saved, done = o.size)
                host -> base.copy(phase = InPhase.Saving, done = o.size)
                else -> base.copy(phase = InPhase.Receiving, done = 0)
            }
            "declined" -> base.copy(phase = InPhase.Declined, message = if (o.ended == "from") msg("Stopped by {}", senderName(o.from, o.fromName)) else "")
            "expired" -> base.copy(phase = InPhase.Failed, message = msg("The transfer ended."))
            else -> base.copy(phase = InPhase.Failed, message = msg("The file didn't check out."))
        }
    }

    /** A joined phone downloads one accepted file, saves it into Received and tells the hub it has it. */
    private suspend fun fetchOne(room: ShareRoom, o: RoomOffer) {
        val folder = File(inbox ?: return, o.id)
        val target = File(folder, sanitizeName(o.name))
        fun show(now: Incoming) {
            val row = if (now.phase.active) now else now.copy(over = System.currentTimeMillis())
            kept[o.id] = row; incomingFlow.update { all -> all.map { if (it.id == o.id) row else it } }
        }
        val base = Incoming(o.id, o.name, o.mime, o.size, o.from, o.fromName, InPhase.Receiving, send = o.send ?: looseTags[o.id])
        show(base)
        var tries = 0
        var out = 0L
        while (true) {
            try {
                // 371: all here already (saving it is what failed): only the save goes again.
                if (!target.isFile || target.length() != o.size) room.fetch(o.id, target) { at ->
                    if (!accepted.containsKey(o.id)) throw IOException(msg("Stopped"))
                    show(base.copy(done = at))
                }
                if (o.size >= 0 && target.length() != o.size) throw IOException(msg("The file arrived incomplete."))
                show(base.copy(phase = InPhase.Saving, done = o.size))
                val name = withContext(Dispatchers.IO) { save(target, o.name) }
                room.collected(o.id)
                show(base.copy(phase = InPhase.Saved, done = o.size, savedAs = name))
                QeftoLog.i("share", "Received a file (${o.size} bytes)")
                break
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (!accepted.containsKey(o.id)) { show(base.copy(phase = InPhase.Declined, message = if (o.id in leftOut) "" else msg("Stopped"))); break }
                // N-407: the hub out of reach (the Wi-Fi went) doesn't count as a try; it goes on where it was once it's back.
                if (e is IOException && e !is PhoneSend.HttpFailure && target.length() != o.size && !answers(room)) {
                    if (out == 0L) out = System.nanoTime()
                    if (System.nanoTime() - out < OUTAGE_MS * 1_000_000) { delay(1_000); continue }
                } else out = 0L
                if (++tries < 3) { delay(1_000L * tries); continue }
                // 371: the sender's row ends too, instead of waiting for this phone to say it has it.
                runCatching { room.answer(o.id, false) }
                QeftoLog.w("share", "Receiving a file (${o.size} bytes) failed: ${PhoneSend.friendly(e)}", e)
                show(base.copy(phase = InPhase.Failed, message = PhoneSend.friendly(e)))
                break
            }
        }
        accepted.remove(o.id)
        withContext(Dispatchers.IO) { folder.deleteRecursively() }
    }

    private suspend fun answers(room: ShareRoom) = try { room.look(); true } catch (e: CancellationException) { throw e } catch (e: Exception) { e is PhoneSend.HttpFailure }

    /** Left the room: what was still going can't finish. */
    private fun left() {
        devicesFlow.value = emptyList()
        castsFlow.value = emptyList()
        everyoneFlow.value = true
        clipsFlow.value = emptyList()
        change { if (it.phase.active) it.copy(phase = Phase.Failed, message = msg("Disconnected")) else it }
        incomingFlow.update { all -> all.filter { !it.phase.active || it.phase == InPhase.Saving }.map { kept[it.id] ?: it } }
        accepted.clear()
        tidy()
    }

    /** For tests: forget everything. */
    internal fun reset() {
        stop(); sender?.cancel(); fetcher?.cancel()
        outgoingFlow.value = emptyList(); incomingFlow.value = emptyList(); clipsFlow.value = emptyList(); kept.clear(); hidden.clear(); accepted.clear(); sources.clear(); copyOffers.clear()
        tags.clear(); looseTags.clear(); leftOut.clear()
        RoomNotices.reset()
    }

    /** What can be sent again ([retry]). */
    private val RETRY = setOf(Phase.Failed, Phase.Stopped)

    /** A row whose offer was accepted and waits for its upload. */
    internal const val READY = "ready"
}
