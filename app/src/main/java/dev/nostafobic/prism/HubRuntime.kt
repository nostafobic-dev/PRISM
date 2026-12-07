package dev.nostafobic.prism

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

internal class HubRuntime(val context: Context, val port: Int = 7743, val linkPort: Int = LinkWire.PORT) : HubRoutes {
    companion object { const val STOP_WAIT_MS = 3_000L }
    override val access = HubAccess()
    val base = File(context.cacheDir, "local-hub").apply {
        if (exists()) deleteRecursively()
        check(mkdirs()) { "Cannot prepare local sharing storage." }
    }
    override val library = HubLibrary(base, access)
    override val broadcast = BroadcastHub(access)
    /** beta53: audio tracks and subtitles prepared for broadcast viewers; dropped when a broadcast ends. */
    override val tracks = BroadcastTracks(context).also { t -> broadcast.ended = { id -> t.forget(id) } }
    val board = HubBoard()
    override val assetVersion = BuildConfig.VERSION_CODE.toString() + "-" + BuildConfig.VERSION_NAME
    private val store = GrabStore.get(context)
    private val workers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val owners = ConcurrentHashMap<String,String>()
    private val collected = ConcurrentHashMap<String,String>()
    private val notices = ConcurrentHashMap<String,String>()
    private val workSlots = Semaphore(2)
    /** Hub-started jobs (downloads, conversions) and how to stop each one (audit F-05, decision D-8). */
    private val running = ConcurrentHashMap<String, () -> Unit>()
    private val servers = linkedMapOf<String,HubHttp>()
    /** Native phone-to-phone listeners (opt-in), one per hub address, sharing the hub's certificate. */
    private val links = linkedMapOf<String, LinkServer>()
    private var linkTls: HubTls? = null
    @Volatile var linkError = ""
    /** This phone's receiving side of the native link. */
    val receiver = LinkReceiver(context, store)
    @Volatile var tls: HubTls? = null
    @Volatile var urls: List<String> = emptyList()
    @Volatile var startingError = ""
    @Volatile var onRevoke: ((String) -> Unit)? = null
    @Volatile private var closed = false
    /** beta71 (N-161): browsers reach the hub on Wi-Fi, hotspot and VPN addresses over plain HTTP. */
    private fun localUrls(hosts: Set<String>) = hosts.filter { it != "127.0.0.1" }.map { "http://$it:$port" }

    init {
        access.removed = { who ->
            library.revoke(who); notices.remove(who)
            owners.entries.removeAll { it.value == who }
            onRevoke?.invoke(who)
        }
        // Fast transfer over Wi-Fi Direct was dropped in beta11 (owner); a beta10 opt-in is turned off here.
        if (store.settings.value.nativeTransfer) store.setPreferences { it.copy(nativeTransfer = false) }
        workers.launch { store.settings.map { it.nativeTransfer }.distinctUntilChanged().collect { syncLinks() } }
    }
    @Synchronized fun refresh() {
        if (closed) return
        val remote = RemoteAccess.load(context)
        val hosts = lanAddresses(remote.vpn)
        if (servers.keys == hosts && tls != null) {
            urls = localUrls(hosts)
            return syncLinks()
        }
        val certs = HubTls.open(context, hosts)
        servers.values.forEach { it.stop() }; servers.clear(); urls = emptyList()
        try {
            for (ip in hosts) {
                // Loopback (this phone itself, and where a tunnel would arrive, N-167): HTTPS only there.
                val listener = HubHttp(ip, port, certs.ssl, this, plainHttp = ip != "127.0.0.1", browserTls = { store.settings.value.browserTls })
                listener.start(20_000, true)
                servers[ip] = listener
            }
            tls = certs
            urls = localUrls(hosts)
            startingError = ""
            syncLinks()
        } catch (e: Exception) {
            servers.values.forEach { it.stop() }; servers.clear(); tls = null
            throw e
        }
    }
    /**
     * Runs the native link listeners when the setting is on: on every hub address except loopback, always with the
     * hub's current certificate (a new certificate restarts them). Off means no listener at all.
     */
    @Synchronized fun syncLinks() {
        if (closed) return
        val certs = tls
        val wanted = if (certs != null && store.settings.value.nativeTransfer) servers.keys.filter { it != "127.0.0.1" }.toSet() else emptySet()
        if (certs !== linkTls) { links.values.forEach { it.close() }; links.clear(); linkTls = certs }
        (links.keys - wanted).forEach { links.remove(it)?.close() }
        var failure = ""
        for (ip in wanted - links.keys) {
            try { links[ip] = LinkServer(ip, linkPort, certs!!.ssl, certs.ca, access, library).start() }
            catch (e: Exception) { failure = "Fast transfer couldn't start on $ip. ${userError(e)}" }
        }
        linkError = failure
    }

    /** Addresses with a native link listener (for status and tests). */
    val linkAddresses: Set<String> @Synchronized get() = links.keys.toSet()

    /**
     * Stops the hub. Hub-started downloads and conversions are cancelled (their processes destroyed);
     * the phone's own queue is untouched. Waiting for them happens off the calling thread, up to 3 s,
     * before staged files are deleted.
     */
    fun close() {
        val handles = synchronized(this) {
            if (closed) return
            closed = true; broadcast.stop(); tracks.close(); board.clear(); access.close()
            servers.values.forEach { it.stop() }; servers.clear()
            links.values.forEach { it.close() }; links.clear(); linkTls = null
            urls = emptyList(); tls = null; onRevoke = null
            running.values.snapshot() // beta42: safe while tasks end meanwhile
        }
        handles.forEach { runCatching(it) }
        receiver.close()
        workers.cancel()
        Thread({
            val deadline = System.currentTimeMillis() + STOP_WAIT_MS
            while (running.isNotEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(50)
            library.close()
        }, "hub-close").start()
    }

    /** Number of hub-started jobs still running (for tests and status). */
    val activeJobs get() = running.size

    /** Registers a running hub job; returns the function that unregisters it. */
    internal fun register(id: String, cancel: () -> Unit): () -> Unit {
        running[id] = cancel
        if (closed) runCatching(cancel)
        return { running.remove(id) }
    }

    private inline fun <T> tracked(id: String, noinline cancel: () -> Unit, block: () -> T): T {
        val done = register(id, cancel)
        try { return block() } finally { done() }
    }

    /** Publishes a staged library item into Received so it survives the hub stopping (decision D-9). */
    fun saveCopy(itemId: String): SavedFile {
        val item = library.get(itemId, "host")
        return GrabFiles.publish(context, item.file, store.settings.value.destination.copy(section = "Received"), item.name)
    }
    override fun asset(name: String) = runCatching { context.assets.open("hub/$name") }.getOrNull()
    private val themedRules by lazy { runCatching { context.assets.open("hub/themed.css").bufferedReader().use { it.readText() } }.getOrDefault("") }
    override fun theme(): String {
        val prefs = store.settings.value
        return WebThemes.css(dev.nostafobic.prism.design.PrismLooks.of(prefs.dayLook), dev.nostafobic.prism.design.PrismLooks.of(prefs.nightLook), themedRules)
    }
    override fun font(name: String) = WebThemes.fonts[name]?.let { runCatching { context.resources.openRawResource(it) }.getOrNull() }

    /** What paired devices learn about a running broadcast: enough to open and join it (beta69: they're the only viewers). */
    private fun broadcastSummary() = broadcast.current?.let { obj("active" to true, "id" to it.id, "title" to it.title,
        "files" to it.items.size, "screen" to it.live, "party" to (broadcast.party != null)) } ?: obj("active" to false)

    fun hostNotice(): String = notices["host"].orEmpty()

    override fun state(peer: HubPeer): JSONObject {
        val who = peer.id
        val prefs = store.settings.value
        val jobs = store.downloads.value.filter { who == "host" || owners[it.id] == who }.map { job ->
            obj("id" to job.id, "title" to job.plan.title.ifBlank { "Shared link" }, "status" to job.state.label,
                "detail" to job.status, "percent" to job.percent.toDouble(), "dismissible" to (!job.state.active && !job.addingCaptions),
                "retryable" to (job.state in listOf(JobState.FAILED, JobState.CANCELLED)), "retryCaptions" to
                    (job.missingCaptions && !job.addingCaptions && System.currentTimeMillis() >= job.retryAt),
                "fileId" to collected[job.id])
        }
        return obj("self" to peer.json(), "devices" to array(access.peers().map { it.json() }),
            "jobs" to array(jobs), "files" to array(library.list(who).map { it.json(who) }),
            "offers" to array(library.offered(who).map { it.json() }), "broadcast" to broadcastSummary(), "clips" to board.json(),
            "presets" to obj("video" to prefs.videoFormat, "audio" to prefs.audioFormat, "height" to prefs.videoHeight,
                "bitrate" to prefs.audioBitrate), "notices" to array(listOfNotNull(notices[who])))
    }
    fun selected(uri: Uri, restricted: Boolean, owner: String? = null): HubItem {
        val name = GrabFiles.fileName(context, uri)
        val size = runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        } }.getOrNull()
        val type = context.contentResolver.getType(uri) ?: GrabFiles.mimeType(name)
        return requireNotNull(context.contentResolver.openInputStream(uri)) { "File is unavailable." }.use {
            library.import(name, type, it, size, restricted, owner)
        }
    }
    private fun fileUri(who: String, key: String): Uri {
        val file = runCatching { library.get(key, who).file }.getOrElse { library.received(key, who).file }
        return GrabFiles.uriFor(context, file)
    }
    private fun url(data: JSONObject): String {
        val text = normalizedLink(data.optString("url")) ?: throw HubError(400, "Enter a media link.")
        try { OutboundPolicy.check(URI(text)) } catch (e: Exception) {
            throw HubError(400, "Enter a public media site link. ${e.message.orEmpty()}".trim())
        }
        return text
    }

    private fun asyncTool(who: String, operation: () -> String): JSONObject {
        insist(workSlots.tryAcquire(), 429, "Two tools are already working. Try again when one finishes.")
        notices[who] = "Processing on the host phone…"
        workers.launch {
            try { notices[who] = operation() } catch (e: Exception) { notices[who] = userError(e) }
            finally { workSlots.release() }
        }
        return obj("message" to "Processing on the host phone.")
    }
    private fun launchDownload(plan: DownloadPlan, who: String): JSONObject {
        insist(store.downloads.value.count { it.state.active && owners[it.id] == who } < 8, 429, "Eight downloads are already queued.")
        val job = store.enqueue(plan); owners[job.id] = who
        workers.launch {
            // The active connected-device service can fulfill LAN jobs while the phone screen sleeps.
            tracked(job.id, {
                MediaEngine.cancel(job.id)
                store.update(job.id) { if (it.state.active) it.copy(state = JobState.CANCELLED, status = "Stopped with the hub") else it }
            }) { MediaEngine.download(context, job, store) }
            val saved = store.get(job.id)
            if (saved?.state == JobState.DONE && access.live(who) && !closed) {
                runCatching { selected(Uri.parse(saved.uri), true, who) }.onSuccess { collected[job.id] = it.id }
                    .onFailure { notices[who] = "Saved on the phone. ${userError(it)}" }
            }
        }
        return obj("id" to job.id, "message" to "Added to the download queue.")
    }
    /** Saves a file the Receive screen took into Received, then frees its copy in the hub's staging area (beta11). */
    private fun autoSave(offer: FileOffer) {
        try {
            val saved = GrabFiles.publish(context, offer.file, store.settings.value.destination.copy(section = "Received"), offer.name)
            offer.saved = saved.name
            runCatching { offer.file.delete() }
            // beta91 (owner): "Saved to Received · Open".
            runCatching { ReceivedNotice.saved(context, saved) }
        } catch (e: Exception) {
            offer.saveError = userError(e)
        } finally { offer.saving = false }
    }

    override fun action(peer: HubPeer, data: JSONObject): JSONObject {
        val who = peer.id
        val key = data.optString("id")
        val host = who == "host"
        val op = data.getString("op")
        val code = data.optString("code")
        // Downloads, the queue, the converter and private library files left the web hub in beta10 (N-42).
        if (op == "revoke") insist(host, 403, "Only the host phone can do this.")
        when (op) {
            "offer" -> {
                val offer = library.offer(peer, data.getString("to"), data.optString("name"), data.optString("mime"),
                    data.optLong("size", -1), data.optString("sha256"), data.optString("fileId").ifBlank { null })
                return obj("id" to offer.id, "ttlMs" to HubLibrary.OFFER_LIFETIME, "offset" to 0)
            }
            // beta55: the recipient's yes; no transfer code.
            "accept" -> library.accept(key, who)
            "decline" -> library.decline(key, who)
            // beta59: a PRISM phone has the whole file it accepted.
            "collected" -> library.collected(key, who)
            "finish" -> {
                library.finish(key, who, data.getString("sha256"))
                library.takeAutoSave(key)?.let { offer -> workers.launch { autoSave(offer) } }
            }
            "clip" -> board.post(peer, data.optString("text"))
            "clipRemove" -> board.remove(key, who)
            "revoke" -> { insist(key != "host", 403, "The host owns this room."); access.revoke(key) }
            else -> throw HubError(404, "Unknown action.")
        }
        return obj("ok" to true)
    }
}
