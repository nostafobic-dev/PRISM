package dev.nostafobic.qefto

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

internal class HubRuntime(val context: Context, val port: Int = Preferences.HUB_PORT, names: NameResponder? = null) : HubRoutes {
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
    override val assetVersion = BuildConfig.VERSION_CODE.toString() + "-" + BuildConfig.VERSION_NAME
    private val store = GrabStore.get(context)
    private val workers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Hub-started jobs (downloads, conversions) and how to stop each one (audit F-05, decision D-8). */
    private val running = ConcurrentHashMap<String, () -> Unit>()
    private val servers = linkedMapOf<String,HubHttp>()
    @Volatile var tls: HubTls? = null
    @Volatile var urls: List<String> = emptyList()
    /** The addresses in [urls] that are on a VPN, for the devices away from home (2.1.0, 373). */
    @Volatile var vpnUrls: Set<String> = emptySet()
    @Volatile var startingError = ""
    @Volatile var onRevoke: ((String) -> Unit)? = null
    @Volatile private var closed = false
    /** beta71 (N-161): browsers reach the hub on Wi-Fi, hotspot and VPN addresses over plain HTTP. */
    private fun localUrls(hosts: Set<String>) = hosts.filter { it != "127.0.0.1" }.map { "http://$it:$port" }
    /**
     * 2.0.1 part 4 (item 18, N-320): the hub's name on the network (`qefto.local`), answered by multicast DNS on the
     * phone only (not in the tests, which give it their own [NameResponder]).
     */
    private val names = (names ?: if (onAndroid && android.os.Build.FINGERPRINT != "robolectric") NameResponder(context) else null)?.also { it.start() }
    /** "http://qefto.local:31125" once the name is the hub's and it has a network; null otherwise. A VPN alone doesn't carry the name (373). */
    val nameUrl: String? get() = names?.name?.takeIf { urls.any { it !in vpnUrls } }?.let { "http://$it:$port" }
    /** True once it's known whether the hub has its name on the network it's on (373). */
    val nameSettled: kotlinx.coroutines.flow.StateFlow<Boolean> = this.names?.settled ?: kotlinx.coroutines.flow.MutableStateFlow(true)

    init {
        access.removed = { who ->
            library.revoke(who)
            onRevoke?.invoke(who)
        }
    }
    @Synchronized fun refresh() {
        if (closed) return
        val remote = RemoteAccess.load(context)
        val hosts = lanAddresses(remote.vpn)
        vpnUrls = if (remote.vpn) localUrls(hosts - lanAddresses()).toSet() else emptySet()
        if (servers.keys == hosts && tls != null) {
            urls = localUrls(hosts)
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
                    localNames = { if (lan) setOfNotNull(names?.name?.let { "$it:$port" }) else emptySet() })
                listener.start(20_000, true)
                servers[ip] = listener
            }
            tls = certs
            urls = localUrls(hosts)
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
            closed = true; broadcast.stop(); tracks.close(); board.clear(); access.close(); names?.close()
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

    override fun asset(name: String) = runCatching { context.assets.open("hub/$name") }.getOrNull()
    private val themedRules by lazy { runCatching { context.assets.open("hub/themed.css").bufferedReader().use { it.readText() } }.getOrDefault("") }
    /**
     * beta94 (owner: "changing theme inside the app doesn't change the webpage theme… it should dynamically change"):
     * the theme the phone shows right now (Day or Night from the top bar, or Auto following the phone's dark mode),
     * whatever mode the browser is in. Made again only when the theme changes.
     */
    override fun theme(): String {
        val prefs = store.settings.value
        val dark = prefs.dark ?: ((context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES)
        val key = if (dark) prefs.nightLook else prefs.dayLook
        // 2.1.1 (N-393): and in the phone's language, with its letters.
        val now = key + "|" + WebWords.tag
        themeCache?.let { (k, css) -> if (k == now) return css }
        val look = dev.nostafobic.qefto.design.QeftoLooks.of(key)
        return (WebThemes.css(look, themedRules) + WebWords.css(look)).also { themeCache = now to it }
    }
    @Volatile private var themeCache: Pair<String, String>? = null
    override fun font(name: String) = (WebThemes.fonts[name] ?: WebWords.fonts[name])?.let { runCatching { context.resources.openRawResource(it) }.getOrNull() }
    /** rc18: the theme's page with its texture, as the app shows it, as WebP; made once per theme (the last two kept). */
    override fun texture(key: String): ByteArray? {
        synchronized(textures) { textures[key]?.let { return it } }
        val bitmap = runCatching { dev.nostafobic.qefto.design.Textures.pageBitmap(context, key) }.getOrNull() ?: return null
        val bytes = java.io.ByteArrayOutputStream().also { bitmap.compress(android.graphics.Bitmap.CompressFormat.WEBP_LOSSY, 80, it) }.toByteArray()
        bitmap.recycle()
        synchronized(textures) { textures[key] = bytes; while (textures.size > 2) textures.remove(textures.keys.first()) }
        return bytes
    }
    private val textures = LinkedHashMap<String, ByteArray>()

    /** What paired devices learn about a running broadcast: enough to open and join it (beta69: they're the only viewers). */
    private fun broadcastSummary() = broadcast.current?.let { obj("active" to true, "id" to it.id, "title" to it.title,
        "files" to it.items.size, "screen" to it.live, "party" to (broadcast.party != null)) } ?: obj("active" to false)

    override fun state(peer: HubPeer): JSONObject {
        val who = peer.id
        // stable prep: only what the pages and QEFTO phones read (the old jobs, files, presets and notices are gone).
        return obj("self" to peer.json(), "devices" to array(access.here().map { it.json() }),
            "offers" to array(library.offered(who).map { it.json() }), "broadcast" to broadcastSummary(), "clips" to board.json(who),
            // 373: a joined phone asks this before it sends a text to only some; a hub without it would show it to everyone.
            "clipTo" to true)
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
        when (op) {
            "offer" -> {
                val offer = library.offer(peer, data.getString("to"), data.optString("name"), data.optString("mime"),
                    data.optLong("size", -1), data.optString("sha256"), data.optString("fileId").ifBlank { null })
                return obj("id" to offer.id, "ttlMs" to HubLibrary.OFFER_LIFETIME, "offset" to 0)
            }
            // beta55: the recipient's yes; no transfer code.
            "accept" -> library.accept(key, who)
            "decline" -> library.decline(key, who)
            // beta59: a QEFTO phone has the whole file it accepted.
            "collected" -> library.collected(key, who)
            "finish" -> {
                library.finish(key, who, data.getString("sha256"))
                library.takeAutoSave(key)?.let { offer -> workers.launch { autoSave(offer) } }
            }
            // 373: "to" names the devices it's for; without it (older pages and phones, Everyone) it's for all of them.
            "clip" -> board.post(peer, data.optString("text"), data.optJSONArray("to")?.let { ids ->
                HubBoard.targets(who, (0 until ids.length()).map { ids.optString(it) }, access.peers()) })
            "clipRemove" -> board.remove(key, who)
            "revoke" -> { insist(key != "host", 403, "The host owns this room."); access.revoke(key) }
            else -> throw HubError(404, "Unknown action.")
        }
        return obj("ok" to true)
    }
}

private val onAndroid = runCatching { Class.forName("dalvik.system.VMRuntime") }.isSuccess

/** A copy to iterate while the original changes (beta42). */
internal fun <T> Collection<T>.snapshot(): List<T> = ArrayList(this)
