package dev.nostafobic.prism

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.Closeable
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** One file moving over the native link: received from the other phone, or sent to it ([outgoing]). */
internal data class LinkTransfer(
    val key: String,
    val name: String,
    val size: Long,
    val done: Long = 0,
    val rate: Double = 0.0,
    val eta: Long = -1,
    val state: State = State.Running,
    val message: String = "",
    val outgoing: Boolean = false,
    /** For a file this phone is sending: the transfer code the other phone's user enters to accept it. */
    val code: String = "",
) {
    /** [Waiting]: sent, not yet accepted on the other phone. [Saved]: received into Received, or fully sent. */
    enum class State { Waiting, Running, Stopped, Saved }
    val fraction get() = if (size > 0) (done.toFloat() / size).coerceIn(0f, 1f) else null
    val detail get() = when (state) {
        State.Running -> LinkMeter.detail(rate, eta).ifBlank { message.ifBlank { "Connecting…" } }
        else -> message
    }
}

/** What the joined phone's Fast transfer panel shows. */
internal data class LinkUi(
    val address: String = "",
    val paired: Boolean = false,
    val entries: List<LinkEntry> = emptyList(),
    val transfers: Map<String, LinkTransfer> = emptyMap(),
    val busy: Boolean = false,
    val message: String = "",
)

/**
 * The joined phone's side of the native link, in both directions: it receives what the hosting phone shares or sends,
 * and sends files to it. It belongs to the running hub, so transfers keep going while the user moves around the app,
 * and stop with the hub. The pairing (token and pinned authority) lives in memory only; pairing again after the hub
 * restarts is deliberate.
 */
internal class LinkReceiver(private val context: Context, private val store: GrabStore, private val port: Int = LinkWire.PORT) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val flow = MutableStateFlow(LinkUi())
    val states: StateFlow<LinkUi> = flow.asStateFlow()
    @Volatile private var peer: LinkPeer? = null
    private val jobs = ConcurrentHashMap<String, Job>()
    private val connections = ConcurrentHashMap<String, Closeable>()
    /** Transfers the user cancelled: their connection is closed and their part deleted, whatever step they were at. */
    private val stopped = ConcurrentHashMap.newKeySet<String>()
    private val folder = File(context.noBackupFilesDir, "link-parts")
    /** Files this phone is sending, by transfer key: where to read them and the offer they belong to. */
    private val sources = ConcurrentHashMap<String, Source>()
    private class Source(val uri: Uri, val offer: String, val size: Long)
    private var watcher: Job? = null

    init {
        // Parts left from a transfer that was never resumed are dropped after three days.
        folder.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3 * 86_400_000L }?.forEach { it.delete() }
    }

    private fun say(text: String) = flow.update { it.copy(message = text) }

    private fun busy(block: suspend () -> String) {
        if (flow.value.busy) return
        flow.update { it.copy(busy = true, message = "") }
        scope.launch {
            val text = try { block() } catch (e: Exception) { userError(e) }
            flow.update { it.copy(busy = false, message = text) }
        }
    }

    private fun show(key: String, change: (LinkTransfer) -> LinkTransfer) = flow.update {
        val now = it.transfers[key] ?: return@update it
        it.copy(transfers = it.transfers + (key to change(now)))
    }

    fun clearMessage() = say("")

    fun pair(address: String, code: String) {
        val clean = LinkPake.normalize(code)
        if (clean.length != 8) return say("Enter the 8-character pairing code from the other phone.")
        busy {
            val name = (android.os.Build.MODEL ?: "").ifBlank { "Android phone" }
            val paired = LinkClient.pair(address, clean, name, port)
            peer = paired
            flow.update { it.copy(address = address, paired = true, entries = LinkClient.list(paired)) }
            "Paired. Files the other phone shares or sends appear here, and you can send it files."
        }
    }

    /** Refreshes the list quietly; used by the panel's own timer. */
    fun refresh() {
        val current = peer ?: return
        scope.launch { poll(current) }
    }

    private fun poll(current: LinkPeer) {
        runCatching { LinkClient.listing(current) }
            .onSuccess(::sync)
            .onFailure { e -> if (e is HubError && e.status == 401) forget("The other phone ended this session. Pair again.") }
    }

    /** Applies a fresh listing: incoming files, and the other phone's answer to files waiting to be sent. */
    private fun sync(listing: LinkListing) {
        flow.update { it.copy(entries = listing.incoming) }
        for (sent in listing.outgoing) {
            val key = sentKey(sent.id)
            if (flow.value.transfers[key]?.state != LinkTransfer.State.Waiting) continue
            when (sent.status) {
                "accepted", "transferring" -> upload(key)
                "declined" -> show(key) { it.copy(state = LinkTransfer.State.Stopped, code = "", message = "The other phone declined it.") }
                "expired", "failed" -> show(key) {
                    it.copy(state = LinkTransfer.State.Stopped, code = "", message = "It wasn't accepted within 2 minutes. Send it again.")
                }
            }
        }
    }

    fun accept(entry: LinkEntry, code: String) = busy {
        val current = peer ?: return@busy "Pair first."
        if (entry.kind == "offer") LinkClient.accept(current, entry.id, code) else LinkClient.unlock(current, entry.id, code)
        flow.update { it.copy(entries = LinkClient.list(current)) }
        if (entry.kind == "offer") "Accepted. Tap Save to receive it." else "Unlocked."
    }

    // ------------------------------------------------------------------------------------------
    // Receiving
    // ------------------------------------------------------------------------------------------

    fun save(entry: LinkEntry) {
        val current = peer ?: return say("Pair first.")
        if (jobs[entry.key]?.isActive == true) return
        folder.mkdirs()
        val part = part(entry)
        val needed = entry.size - (if (part.isFile) part.length() else 0) + 64L * 1024 * 1024
        if (folder.usableSpace < needed) return say("Not enough free space on this phone for ${entry.name}.")
        val meter = LinkMeter(entry.size)
        stopped.remove(entry.key)
        flow.update {
            it.copy(transfers = it.transfers + (entry.key to LinkTransfer(entry.key, entry.name, entry.size, done = if (part.isFile) part.length() else 0)))
        }
        jobs[entry.key] = scope.launch {
            var shown = 0L
            try {
                LinkClient.download(current, entry, part, opened = { connection ->
                    connections[entry.key] = connection
                    if (entry.key in stopped) connection.close()
                }) { bytes ->
                    if (entry.key in stopped) throw HubError(499, "Cancelled")
                    val now = System.currentTimeMillis()
                    val rate = meter.add(now, bytes)
                    if (now - shown >= 250 || bytes == entry.size) {
                        shown = now
                        show(entry.key) { it.copy(done = bytes, rate = rate, eta = meter.eta(bytes, rate)) }
                    }
                }
                show(entry.key) { it.copy(state = LinkTransfer.State.Running, rate = 0.0, eta = -1, message = "Saving…") }
                val saved = GrabFiles.publish(context, part, store.settings.value.destination.copy(section = "Received"), entry.name)
                part.delete()
                show(entry.key) { it.copy(done = entry.size, state = LinkTransfer.State.Saved, message = "Saved in Received as ${saved.name}") }
            } catch (e: Exception) {
                val cancelled = entry.key in stopped
                if (cancelled) part.delete()
                show(entry.key) {
                    it.copy(state = LinkTransfer.State.Stopped, rate = 0.0, eta = -1,
                        message = if (cancelled) "Cancelled" else userError(e) + if (part.isFile) " · Tap Resume to continue." else "")
                }
            } finally {
                connections.remove(entry.key)
            }
        }
    }

    /** Stops a transfer and deletes what was received so far. */
    fun cancel(entry: LinkEntry) {
        stopped.add(entry.key)
        connections.remove(entry.key)?.let { runCatching { it.close() } }
        val running = jobs.remove(entry.key)?.isActive == true
        if (!running) part(entry).delete()
        show(entry.key) { it.copy(state = LinkTransfer.State.Stopped, rate = 0.0, eta = -1, message = "Cancelled") }
    }

    private fun part(entry: LinkEntry) = File(folder, entry.sha256.ifBlank { entry.key.replace(':', '-') } + ".part")

    // ------------------------------------------------------------------------------------------
    // Sending
    // ------------------------------------------------------------------------------------------

    private fun sentKey(offer: String) = "sent:$offer"

    /**
     * Offers the file at [uri] to the other phone. Its user accepts it in Hub → Files with the code shown here; the
     * upload then starts by itself, read straight from [uri] (no copy).
     */
    fun send(uri: Uri) {
        val current = peer ?: return say("Pair first.")
        busy {
            val resolver = context.contentResolver
            val name = GrabFiles.fileName(context, uri)
            val size = GrabFiles.size(context, uri)
                ?: runCatching { resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull()?.takeIf { it >= 0 }
                ?: throw HubError(400, "PRISM can't tell how big this file is, so it can't send it.")
            val mime = resolver.getType(uri) ?: GrabFiles.mimeType(name)
            // Keeps read access if PRISM's screen is closed before the upload finishes or resumes.
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val offer = LinkClient.offer(current, name, mime, size)
            val key = sentKey(offer.id)
            sources[key] = Source(uri, offer.id, size)
            flow.update {
                it.copy(transfers = it.transfers + (key to LinkTransfer(key, name, size, state = LinkTransfer.State.Waiting,
                    outgoing = true, code = offer.code, message = "Waiting for the other phone to accept")))
            }
            watch()
            "On the other phone open Hub → Files and enter the code ${offer.code}."
        }
    }

    /** Checks often while a sent file waits for its answer, whether or not the panel is on screen. */
    private fun watch() {
        if (watcher?.isActive == true) return
        watcher = scope.launch {
            while (flow.value.transfers.values.any { it.outgoing && it.state == LinkTransfer.State.Waiting }) {
                delay(1_500)
                poll(peer ?: break)
            }
        }
    }

    /** Uploads (or resumes) an accepted file; the other phone says how much it already has. */
    fun upload(key: String) {
        val current = peer ?: return say("Pair first.")
        val source = sources[key] ?: return say("Choose the file again to send it.")
        if (jobs[key]?.isActive == true) return
        stopped.remove(key)
        val meter = LinkMeter(source.size)
        show(key) { it.copy(state = LinkTransfer.State.Running, code = "", rate = 0.0, eta = -1, message = "") }
        jobs[key] = scope.launch {
            var shown = 0L
            try {
                LinkClient.upload(current, source.offer, source.size,
                    open = { context.contentResolver.openInputStream(source.uri) ?: throw HubError(404, "PRISM can no longer read this file.") },
                    opened = { connection -> connections[key] = connection; if (key in stopped) connection.close() },
                ) { bytes ->
                    if (key in stopped) throw HubError(499, "Cancelled")
                    val now = System.currentTimeMillis()
                    val rate = meter.add(now, bytes)
                    if (now - shown >= 250 || bytes == source.size) {
                        shown = now
                        show(key) { it.copy(done = bytes, rate = rate, eta = meter.eta(bytes, rate)) }
                    }
                }
                release(key)
                show(key) {
                    it.copy(done = source.size, state = LinkTransfer.State.Saved, rate = 0.0, eta = -1,
                        message = "Sent and checked. On the other phone, tap Save to Received in Hub → Files.")
                }
            } catch (e: Exception) {
                val cancelled = key in stopped
                show(key) {
                    it.copy(state = LinkTransfer.State.Stopped, rate = 0.0, eta = -1,
                        message = if (cancelled) "Cancelled" else userError(e) + " · Tap Resume to continue.")
                }
            } finally {
                connections.remove(key)
            }
        }
    }

    /** Stops sending and withdraws the offer, so the other phone deletes what arrived. */
    fun cancelSent(key: String) {
        stopped.add(key)
        connections.remove(key)?.let { runCatching { it.close() } }
        jobs.remove(key)?.cancel()
        val source = sources[key]
        val current = peer
        if (source != null && current != null) scope.launch { runCatching { LinkClient.decline(current, source.offer) } }
        release(key)
        show(key) { it.copy(state = LinkTransfer.State.Stopped, code = "", rate = 0.0, eta = -1, message = "Cancelled") }
    }

    /** True while a stopped send can still be resumed (its file is still known). */
    fun resumable(key: String) = sources.containsKey(key)

    private fun release(key: String) {
        val source = sources.remove(key) ?: return
        runCatching { context.contentResolver.releasePersistableUriPermission(source.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    // ------------------------------------------------------------------------------------------

    fun dismiss(key: String) {
        if (flow.value.transfers[key]?.state != LinkTransfer.State.Running) release(key)
        flow.update { it.copy(transfers = it.transfers - key) }
    }

    fun forget(message: String = "") {
        jobs.values.forEach { it.cancel() }; jobs.clear()
        connections.values.forEach { runCatching { it.close() } }; connections.clear()
        sources.keys.snapshot().forEach(::release) // beta42: safe while transfers end meanwhile
        watcher?.cancel()
        peer = null
        flow.value = LinkUi(message = message)
    }

    fun close() {
        forget()
        scope.cancel()
    }
}
