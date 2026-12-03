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

    init {
        access.removed = { who ->
            library.revoke(who); notices.remove(who)
            owners.entries.removeAll { it.value == who }
            onRevoke?.invoke(who)
        }
        workers.launch { store.settings.map { it.nativeTransfer }.distinctUntilChanged().collect { syncLinks() } }
    }
    @Synchronized fun refresh() {
        if (closed) return
        val hosts = lanAddresses()
        if (servers.keys == hosts && tls != null) return syncLinks()
        val certs = HubTls.open(context, hosts)
        servers.values.forEach { it.stop() }; servers.clear(); urls = emptyList()
        try {
            for (ip in hosts) {
                val listener = HubHttp(ip, port, certs.ssl, this)
                listener.start(20_000, true)
                servers[ip] = listener
            }
            tls = certs
            urls = hosts.filter { it != "127.0.0.1" }.map { "https://$it:$port" }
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
            closed = true; broadcast.stop(); board.clear(); access.close()
            servers.values.forEach { it.stop() }; servers.clear()
            links.values.forEach { it.close() }; links.clear(); linkTls = null
            urls = emptyList(); tls = null; onRevoke = null
            running.values.toList()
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

    /** What paired browsers learn about a running broadcast: enough to open its page, never a code. */
    private fun broadcastSummary() = broadcast.current?.let { obj("active" to true, "id" to it.id, "title" to it.title,
        "otp" to it.otpRequired, "files" to it.items.size, "screen" to it.live) } ?: obj("active" to false)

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
    override fun action(peer: HubPeer, data: JSONObject): JSONObject {
        val who = peer.id
        val key = data.optString("id")
        val host = who == "host"
        val op = data.getString("op")
        val code = data.optString("code")
        if (op in setOf("revoke","fileCode")) insist(host, 403, "Only the host phone can do this.")
        when (op) {
            "analyze" -> {
                insist(workSlots.tryAcquire(), 429, "Host phone is processing another request.")
                try {
                    val info = MediaEngine.analyze(context, url(data), useCookies = false)
                    return obj("title" to info.title, "heights" to array(info.heights), "languages" to array(info.languages),
                        "captions" to array(info.captions.map { obj("key" to it.key, "name" to it.name) }))
                } finally { workSlots.release() }
            }
            "enqueue" -> {
                val audio = data.optString("kind") == "audio"
                val p = store.settings.value
                val format = data.optString("format").ifBlank { if (audio) p.audioFormat else p.videoFormat }.lowercase()
                insist(format in (if (audio) audioFormats else videoFormats), 400, "Unsupported media format.")
                val quality = data.optString("quality")
                val cap = data.optJSONArray("captionKeys")
                val captions = (0 until minOf(cap?.length() ?: 0,12)).map { cap!!.getString(it).take(80) }
                val height = quality.removeSuffix("p").toIntOrNull()?.takeIf { it in 0..8640 } ?: p.videoHeight
                val rate = quality.removeSuffix("k").takeIf { it in bitrates } ?: p.audioBitrate
                return launchDownload(DownloadPlan(url(data), "", "", audio, format, height, rate, data.optString("language").take(24),
                    if (audio) emptyList() else captions, p.destination.forMedia(audio), false), who)
            }
            "retry", "dismiss", "retryCaptions", "cancel" -> {
                val job = store.get(key)?.takeIf { host || owners[key] == who } ?: throw HubError(404, "Download unavailable.")
                when (op) {
                    "retry" -> {
                        insist(job.state in listOf(JobState.CANCELLED, JobState.FAILED), 409, "This download cannot be retried.")
                        return launchDownload(job.plan, who)
                    }
                    "dismiss" -> insist(store.dismiss(key) != null, 409, "Wait until the download stops.")
                    "cancel" -> DownloadService.cancelJob(context, key)
                    else -> {
                        insist(job.missingCaptions && !job.addingCaptions && System.currentTimeMillis() >= job.retryAt, 409, "Subtitles are not ready to retry.")
                        return asyncTool(who) {
                            tracked(key, { MediaEngine.cancel(key) }) { MediaEngine.retryCaptions(context, job, store) }
                            val result = store.get(key)
                            if (result != null && !result.missingCaptions && result.uri.isNotEmpty() && access.live(who))
                                collected[key] = selected(Uri.parse(result.uri), true, who).id
                            result?.status ?: "Subtitle retry finished."
                        }
                    }
                }
            }
            "offer" -> {
                val (offer, t) = library.offer(peer, data.getString("to"), data.optString("name"), data.optString("mime"),
                    data.optLong("size", -1), data.optString("sha256"), data.optString("fileId").ifBlank { null })
                return obj("id" to offer.id, "code" to t.code, "ttlMs" to t.ttlMs, "offset" to 0)
            }
            "accept" -> library.accept(key, who, code)
            "decline" -> library.decline(key, who)
            "finish" -> library.finish(key, who, data.getString("sha256"))
            "unlockFile" -> library.unlock(key, who, code)
            "clip" -> board.post(peer, data.optString("text"))
            "clipRemove" -> board.remove(key, who)
            "fileCode" -> return library.fileCode(key, data.optBoolean("replace")).let { obj("code" to it.code, "ttlMs" to it.remaining(System.currentTimeMillis())) }
            "revoke" -> { insist(key != "host", 403, "The host owns this room."); access.revoke(key) }
            "convert" -> {
                val batch = data.optJSONArray("ids")
                val ids = if (batch == null) listOf(key) else {
                    insist(batch.length() in 1..50, 400, "Choose up to 50 media files.")
                    (0 until batch.length()).map { batch.getString(it) }.distinct()
                }
                val sources = ids.map { fileUri(who, it) }
                val format = data.getString("format").lowercase()
                insist(format in videoFormats || format in audioFormats, 400, "Unsupported output format.")
                return asyncTool(who) {
                    var done = 0; var failure = ""
                    for (source in sources) {
                        insist(access.live(who) && !closed, 410, "Session ended.")
                        try {
                            // Browser conversions are staged for that browser only; no second copy on the phone (F-04 §4.15).
                            val job = id()
                            tracked(job, { MediaEngine.cancel(job) }) {
                                MediaEngine.convert(context, source, format, store.settings.value, job) { output, name ->
                                    output.inputStream().use { library.import(name, GrabFiles.mimeType(name), it, output.length(), true, who) }
                                }
                            }
                            done++
                        } catch (e: Exception) { failure = userError(e) }
                    }
                    "$done of ${sources.size} converted" + if (failure.isBlank()) "." else " · $failure"
                }
            }
            "vault" -> {
                val mode = data.optString("mode")
                insist(mode in setOf("enc","dec","verify"), 400, "Choose a vault operation.")
                val src = fileUri(who, key)
                val payload = if (mode == "enc") fileUri(who, data.optString("payloadId")) else null
                val pass = data.optString("password").toCharArray()
                insist(pass.size in 1..1024, 400, "Enter a passphrase up to 1,024 characters.")
                val note = data.optString("note").take(2000)
                return asyncTool(who) {
                    try {
                        val dest = store.settings.value.destination
                        val result = if (mode == "enc") VaultFiles.create(context, src, payload!!, false, pass, note, dest) {}.first
                            else VaultFiles.restore(context, src, pass, dest, mode == "verify") {}.second
                        if (result == null) "Vault verified." else {
                            selected(result.uri, true, who); "Saved · ${result.name}"
                        }
                    } finally { pass.fill('\u0000') }
                }
            }
            else -> throw HubError(404, "Unknown action.")
        }
        return obj("ok" to true)
    }
}
