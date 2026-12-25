package dev.nostafobic.qefto

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

internal class HubRuntime(val context: Context, val port: Int = Preferences.HUB_PORT, names: NameResponder? = null) : HubRoutes, CastPlace {
    companion object { const val STOP_WAIT_MS = 3_000L }
    override val access = HubAccess()
    val base = File(context.cacheDir, "local-hub").apply {
        if (exists()) deleteRecursively()
        check(mkdirs()) { msg("Cannot prepare local sharing storage.") }
    }
    /** rc17: files this phone accepts are written straight into Received as they arrive ([HubReceived]). */
    override val library = HubLibrary(base, access, received = HubReceived(context))
    override val broadcast = BroadcastHub(access)
    /** beta53: audio tracks and subtitles prepared for broadcast viewers; dropped when a broadcast ends. */
    override val tracks = BroadcastTracks(context).also { t -> broadcast.ended = { id -> t.forget(id) }; broadcast.taken = { id, item -> t.forget(id, item) } }
    val board = HubBoard()
    /** 2.1.1 (N-404): the broadcasts on the devices of this hub. */
    val casts = CastDesk(access) { tls?.let { t -> t.sign?.let { sign -> { key, address -> listOf(sign(key, address), t.ca) } } } }
    /** 2.1.1 (N-406): the broadcasts that run in browsers' pages, through this phone. */
    override val pageCasts = PageCasts(access).also { p -> p.ended = { id -> tracks.forget(id) }; p.taken = { id, item -> tracks.forget(id, item) } }
    override val assetVersion get() = pages.version
    private val store = GrabStore.get(context)
    private val workers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Hub-started jobs (downloads, conversions) and how to stop each one (audit F-05, decision D-8). */
    private val running = ConcurrentHashMap<String, () -> Unit>()
    private val servers = linkedMapOf<String,HubHttp>()
    @Volatile var tls: HubTls? = null
    @Volatile var urls: List<String> = emptyList()
    /** The addresses in [urls] that are on a VPN, for the devices away from home (2.1.0, 373). They keep http:// (N-410): the VPN encrypts it. */
    @Volatile var vpnUrls: Set<String> = emptySet()
    /** 2.1.1 (N-410): Browser setup › Encrypted browsers only, as [urls] says it; every request asks the setting itself ([shut]). */
    @Volatile var encryptedOnly = false
    private fun shut() = store.settings.value.encryptedOnly
    @Volatile var startingError = ""
    override val ready get() = tls != null
    override val reachable get() = urls.isNotEmpty()
    @Volatile var onRevoke: ((String) -> Unit)? = null
    @Volatile private var closed = false
    /** beta71 (N-161): browsers reach the hub on Wi-Fi, hotspot and VPN addresses over plain HTTP. N-410: or only over HTTPS, but for a VPN's. */
    private fun tell(hosts: Set<String>, vpn: Set<String>) {
        val only = shut()
        vpnUrls = vpn.map { "http://$it:$port" }.toSet()
        urls = hosts.filter { it != "127.0.0.1" }.map { "${if (only && it !in vpn) "https" else "http"}://$it:$port" }
        encryptedOnly = only
    }
    /**
     * 2.0.1 part 4 (item 18, N-320): the hub's name on the network (`qefto.local`), answered by multicast DNS on the
     * phone only (not in the tests, which give it their own [NameResponder]).
     */
    private val names = (names ?: if (onAndroid && android.os.Build.FINGERPRINT != "robolectric") NameResponder(context) else null)?.also { it.start() }
    /** "http://qefto.local:31125" (https:// with [encryptedOnly]) once the name is the hub's and it has a network; null otherwise. A VPN alone doesn't carry the name (373). */
    val nameUrl: String? get() = names?.name?.takeIf { urls.any { it !in vpnUrls } }?.let { "${if (encryptedOnly) "https" else "http"}://$it:$port" }
    /** True once it's known whether the hub has its name on the network it's on (373). */
    val nameSettled: kotlinx.coroutines.flow.StateFlow<Boolean> = this.names?.settled ?: kotlinx.coroutines.flow.MutableStateFlow(true)

    init {
        access.removed = { who ->
            library.revoke(who)
            casts.gone(who)
            pageCasts.gone(who)
            onRevoke?.invoke(who)
        }
        access.cut = { who, over -> broadcast.gone(who, over); pageCasts.left(who, over); if (over == null) runCatching { RoomNotices.removed(context, who) } }
        // Whatever an earlier hub left in the notification shade, if Android ended Qefto with it.
        runCatching { RoomNotices.hubOver(context) }
        access.joined = { runCatching { RoomNotices.joined(context, it) } }
        // From the tap; [refresh] sees it with its next look anyway.
        workers.launch { store.settings.map { it.encryptedOnly }.distinctUntilChanged().drop(1).collect { runCatching { refresh() } } }
    }
    @Synchronized fun refresh() {
        if (closed) return
        val remote = RemoteAccess.load(context)
        val hosts = lanAddresses(remote.vpn)
        val vpn = if (remote.vpn) hosts - lanAddresses() else emptySet()
        // Each time, not only at the tap: one could be pairing just then.
        if (shut()) access.letGoExposed()
        if (servers.keys == hosts && tls != null) {
            tell(hosts, vpn)
            return
        }
        // The names it may take go in the certificate too, for browsers on https:// (Browser setup).
        val certs = HubTls.open(context, hosts + HubName.candidates)
        servers.values.forEach { it.stop() }; servers.clear(); urls = emptyList()
        try {
            for (ip in hosts) {
                // Loopback (this phone itself, and where a tunnel would arrive, N-167): HTTPS only there.
                val lan = ip != "127.0.0.1"
                val listener = HubHttp(ip, port, certs.ssl, this, plainHttp = lan, browserTls = { store.settings.value.browserTls },
                    localNames = { if (lan) setOfNotNull(names?.name?.let { "$it:$port" }) else emptySet() },
                    encryptedOnly = ::shut, vpn = ip in vpn)
                listener.start(20_000, true)
                servers[ip] = listener
            }
            tls = certs
            tell(hosts, vpn)
            startingError = ""
        } catch (e: Exception) {
            servers.values.forEach { it.stop() }; servers.clear(); tls = null
            throw e
        }
    }
    /**
     * Stops the hub. Hub-started downloads and conversions are cancelled (their processes destroyed);
     * the phone's own queue is untouched. Waiting for them happens off the calling thread, up to 3 s,
     * before staged files are deleted.
     */
    fun close() {
        val handles = synchronized(this) {
            if (closed) return
            closed = true; broadcast.stop(); casts.clear(); pageCasts.clear(); tracks.close(); board.clear(); access.close(); names?.close()
            runCatching { RoomNotices.hubOver(context) }
            servers.values.forEach { it.stop() }; servers.clear()
            urls = emptyList(); tls = null; onRevoke = null
            running.values.snapshot() // beta42: safe while tasks end meanwhile
        }
        handles.forEach { runCatching(it) }
        workers.cancel()
        cleaning = Thread({
            val deadline = System.currentTimeMillis() + STOP_WAIT_MS
            while (running.isNotEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(50)
            library.close()
        }, "hub-close").apply { start() }
    }
    @Volatile private var cleaning: Thread? = null
    /** Waits, off the main thread, until [close] has deleted its files: the next hub uses the same folder ([base]). */
    fun awaitClosed(millis: Long) { cleaning?.join(millis) }

    /** Registers a running hub job; returns the function that unregisters it. */
    internal fun register(id: String, cancel: () -> Unit): () -> Unit {
        running[id] = cancel
        if (closed) runCatching(cancel)
        return { running.remove(id) }
    }

    /**
     * 2.1.1 (N-406): where this phone watches a broadcast that runs on its own hub: its own server, with a session of its
     * own. Null while the hub isn't up.
     */
    fun here(): dev.nostafobic.qefto.watch.WatchLink? = tls?.let { t ->
        val ca = HubPake.sha256(t.ca)
        dev.nostafobic.qefto.watch.WatchLink("https://127.0.0.1:$port", "", ca).also {
            dev.nostafobic.qefto.watch.WatchTrust.trust(it, ca)
            dev.nostafobic.qefto.watch.WatchTrust.keep(it.hostPort, "__Host-qefto", access.own())
        }
    }

    private val pages = HubPages(context)
    override fun asset(name: String) = pages.asset(name)
    override fun theme() = pages.theme()
    override fun font(name: String) = pages.font(name)
    override fun texture(key: String) = pages.texture(key)

    /** What paired devices learn about a running broadcast: enough to open and join it (beta69: they're the only viewers). */
    private fun broadcastSummary() = broadcast.current?.let { obj("active" to true, "id" to it.id, "title" to it.title,
        "files" to it.items.size, "screen" to it.live, "party" to (broadcast.party != null)) } ?: obj("active" to false)

    /** 2.1.1 (N-404): every broadcast on this hub, its own phone's first; [RoomCast] on the other side. */
    fun castList(): List<JSONObject> = listOfNotNull(broadcast.current?.let { b -> obj("id" to b.id, "by" to "host", "byName" to access.host.name, "title" to b.title,
        "files" to b.items.size, "screen" to b.live, "party" to (broadcast.party != null), "locked" to b.locked, "watching" to broadcast.activeViewers(),
        "address" to "", "leaf" to "", "picture" to (!b.live && !b.locked)) }) + casts.list().map { it.json() } +
        pageCasts.list().map { it.json() }

    /** A certificate or a place on the list for a joined phone's broadcast; [address] is where it asks from, never this phone's own. */
    override fun cast(peer: HubPeer, data: JSONObject, address: String): JSONObject {
        insist(address !in synchronized(this) { servers.keys.toSet() }, 403, "Not this address.")
        return if (data.optString("op") == "castCert") casts.certify(peer, data, address).put("encryptedOnly", shut()) else casts.put(peer, data, address)
    }

    override fun castPicture(id: String): ByteArray? = broadcast.current?.takeIf { it.id == id }?.let { b -> if (b.locked) null else b.items.firstOrNull()?.thumbnail() }
        ?: casts.list().firstOrNull { it.id == id }?.picture ?: pageCasts.picture(id)

    override fun state(peer: HubPeer): JSONObject {
        val who = peer.id
        // stable prep: only what the pages and QEFTO phones read (the old jobs, files, presets and notices are gone).
        return obj("self" to peer.json(), "devices" to array(access.here().map { it.json() }),
            "offers" to array(library.offered(who).map { it.json() }), "broadcast" to broadcastSummary(), "clips" to board.json(who),
            // 373: a joined phone asks this before it sends a text to only some; a hub without it would show it to everyone.
            // N-407: a send's files can be offered and answered together ("offers", "ids").
            "clipTo" to true, "sends" to true, "casts" to array(castList()),
            // N-406: a page on http:// says where to share the computer's screen, or what to turn on first.
            "https" to store.settings.value.browserTls,
            // N-410: a phone that broadcasts here serves browsers the same way.
            "encryptedOnly" to shut())
            // The one that broadcasts lets go of whoever this hub let go of.
            .also { if (casts.has(who)) it.put("castPeers", array(access.peers().map { p -> p.id })) }
    }

    /**
     * Saves a file the Receive screen took into Received (beta11). rc17: one written there as it arrived is made
     * visible under its name; one staged in the hub's cache (its folder couldn't be written piece by piece) is copied
     * there and its staged copy freed.
     */
    private fun autoSave(offer: FileOffer) {
        try {
            val saved = (offer.sink as? HubReceived.Saving)?.finish()
                ?: GrabFiles.publish(context, offer.file, store.settings.value.destination.copy(section = "Received"), offer.name)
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
        if (op == "revoke") insist(host, 403, msg("Only the host phone can do this."))
        library.action(peer, data) { offer -> workers.launch { autoSave(offer) } }?.let { return it }
        when (op) {
            // 373: "to" names the devices it's for; without it (older pages and phones, Everyone) it's for all of them.
            "clip" -> board.post(peer, data.optString("text"), data.optJSONArray("to")?.let { ids ->
                HubBoard.targets(who, (0 until ids.length()).map { ids.optString(it) }, access.peers()) })
            "clipRemove" -> board.remove(key, who)
            "castEnd" -> casts.end(who)
            "castTicket" -> return casts.ticket(peer, key)
            "revoke" -> { insist(key != "host", 403, "The host owns this room."); access.revoke(key) }
            else -> throw HubError(404, "Unknown action.")
        }
        return obj("ok" to true)
    }
}

private val onAndroid = runCatching { Class.forName("dalvik.system.VMRuntime") }.isSuccess

/** A copy to iterate while the original changes (beta42). */
internal fun <T> Collection<T>.snapshot(): List<T> = ArrayList(this)
