package dev.nostafobic.qefto

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * Where this phone broadcasts from (2.1.1, N-404): its own hub ([HubRuntime]) while that runs, or a server of its own on
 * the hub it joined ([JoinedCast]). The studio and the screen share only know this.
 */
internal interface CastPlace {
    val broadcast: BroadcastHub
    /** Whether a broadcast can start now. */
    val ready: Boolean get() = true
    /** Whether other devices can reach this phone. */
    val reachable: Boolean get() = true
    /** Called before a broadcast starts: gets everything ready, or says why it can't. */
    suspend fun prepare() = Unit
    /** Something about the broadcast changed: tell the others now, not at the next look. */
    fun changed() = Unit
}

/** The place this phone would broadcast from, and the joined hub's when it has one. */
internal object Casting {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val joinedFlow = MutableStateFlow<JoinedCast?>(null)
    val joined: StateFlow<JoinedCast?> = joinedFlow.asStateFlow()
    val now: CastPlace? get() = HubService.current.value as CastPlace? ?: joinedFlow.value
    @Volatile private var attached = false

    /** Follows the hub this phone joins and leaves; called once from the app. */
    fun attach(context: Context) {
        synchronized(this) { if (attached) return; attached = true }
        val app = context.applicationContext
        scope.launch {
            PhoneSend.state.map { (it as? PhoneSend.State.Connected)?.link }.distinctUntilChanged().collect { link -> joined(link?.let { JoinedCast(app, it) }) }
        }
    }

    /** The joined hub's place from now on; the one before ends with its broadcast. */
    internal fun joined(place: JoinedCast?) { val before = joinedFlow.value; joinedFlow.value = place; before?.close() }

    @Composable fun place(): CastPlace? {
        val hub by HubService.current.collectAsState()
        val other by joined.collectAsState()
        return hub as CastPlace? ?: other
    }
}

/**
 * A broadcast of this phone on the hub it joined: its server ([CastServer]) opens with the first broadcast, and the hub is
 * told about it every time something changes, so it's on everyone's list and goes from it at the end.
 */
internal class JoinedCast(context: Context, private val link: PhoneLink,
    /** Asks the hub; a test answers itself. */
    private val ask: suspend (JSONObject) -> JSONObject = { PhoneSend.call(link, "POST", "/api/action", it, readTimeout = 8_000) },
    private val server: CastServer = BroadcastTracks(context.applicationContext).let { t -> CastServer(HubPages(context.applicationContext), t).also { s ->
        s.broadcast.ended = { id -> t.forget(id) }; s.broadcast.taken = { id, item -> t.forget(id, item) } } }) : CastPlace {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val opening = Mutex()
    private val news = Channel<Unit>(Channel.CONFLATED)
    /** The picture on the list, by its first video. */
    private var picture: Pair<String, ByteArray?>? = null
    override val broadcast get() = server.broadcast

    init { scope.launch { tell() } }

    override suspend fun prepare() = opening.withLock { if (server.address.isEmpty() || server.address.substringBeforeLast(':') !in lanAddresses(true)) certify() }

    private suspend fun certify() {
        val key = CastServer.newKey()
        val answer = try { ask(CastServer.certRequest(key)) } catch (e: PhoneSend.HttpFailure) {
            throw if (e.status == 404) IOException(OLD_HUB) else e
        }
        encrypt(answer.optBoolean("encryptedOnly"))
        withContext(Dispatchers.IO) { CastServer.certificate(answer, key, link.ca).let { (host, chain) -> server.open(host, key, chain, vpn = host in vpnAddresses()) } }
        QeftoLog.i("cast", "This phone can broadcast on the hub it joined")
    }

    override fun changed() { news.trySend(Unit) }

    /** Tells the hub what's on: at once when it changes, and every few seconds, as a hub that was away has to hear it again. */
    private suspend fun tell() {
        var last = ""; var told = false; var since = 0L
        while (true) {
            withTimeoutOrNull(LOOK_MS) { news.receive() }
            val cast = broadcast.current
            try {
                if (cast == null) { if (told) { ask(obj("op" to "castEnd")); told = false; last = ""; picture = null }; continue }
                if (server.address.isEmpty()) continue
                val now = server.told()?.toString() ?: continue
                if (now == last && System.currentTimeMillis() - since < AGAIN_MS) continue
                server.ahead = ask(server.told(pictureOf(cast)) ?: continue).getLong("now") - System.currentTimeMillis()
                last = now; told = true; since = System.currentTimeMillis()
            } catch (e: CancellationException) { throw e } catch (e: PhoneSend.HttpFailure) {
                // The hub started again or this phone changed its network: a new certificate, and the broadcast goes on.
                if (e.status == 409) runCatching { opening.withLock { certify() } }.onFailure { QeftoLog.w("cast", "No new certificate: ${userError(it)}", it) }
                else QeftoLog.w("cast", "The hub didn't take the broadcast (${e.status})", e)
            } catch (e: Exception) { QeftoLog.w("cast", "The hub couldn't be told: ${userError(e)}", e) }
        }
    }

    /** A small picture of its first video for the list, made once; none for a screen or behind a password. */
    private fun pictureOf(cast: Broadcast): ByteArray? {
        val item = cast.items.firstOrNull()?.takeIf { !cast.locked } ?: return null
        picture?.takeIf { it.first == item.id }?.let { return it.second }
        return runCatching { item.thumbnail()?.let(::small) }.getOrNull().also { picture = item.id to it }
    }

    private fun small(jpeg: ByteArray): ByteArray? {
        val full = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return null
        val scale = minOf(1f, 320f / maxOf(full.width, full.height))
        val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(full, (full.width * scale).toInt().coerceAtLeast(1), (full.height * scale).toInt().coerceAtLeast(1), true) else full
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 72, it) }.toByteArray().takeIf { it.size <= CastDesk.PICTURE }
    }

    /** The devices still on the hub, as it says with every look ([Sharing]). */
    fun keep(ids: Set<String>) = server.keep(ids)

    /** 2.1.1 (N-410): whether the hub takes only encrypted browsers, as it says with its certificate and with every look. */
    fun encrypt(on: Boolean) = server.encrypt(on)

    /** This phone left the hub: whoever watched is told the broadcast is over. */
    fun close() { scope.cancel(); CoroutineScope(Dispatchers.IO).launch { runCatching { server.close() } } }

    companion object {
        private const val LOOK_MS = 1_000L
        private const val AGAIN_MS = 5_000L
        val OLD_HUB = msg("The hub's phone has an older Qefto, where only it can broadcast. Update Qefto there.")
    }
}

/**
 * Keeps a joined phone's broadcast going with Qefto closed or the screen off, as [HubService] does for the hub's: a
 * notification with Stop, Wi-Fi at full speed and the phone awake while someone watches. It ends with the broadcast.
 */
class CastService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var following = false
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var shown = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            end()
            if (!following) stopSelf(startId)
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, tr("Broadcasts from this phone"), NotificationManager.IMPORTANCE_LOW))
        startForeground(ID, notification(tr("Starting…")))
        if (!following) { following = true; scope.launch { follow() } }
        return START_NOT_STICKY
    }

    /** 2.2.1: closed from recents while the hub is out of reach: nobody can watch, so it ends with Qefto, as the hub does ([HubService]). */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (Sharing.trouble.value.isEmpty()) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        end()
    }

    private fun end() {
        val place = Casting.joined.value ?: return
        scope.launch(Dispatchers.IO) { if (place.broadcast.current?.live == true) ScreenCastService.stop(this@CastService) else place.broadcast.stop(); place.changed() }
    }

    private suspend fun follow() {
        var quiet = 0
        // A broadcast is there a moment after the start; a new one right after the last keeps the service.
        while (quiet < 3) {
            val hub = Casting.joined.value?.broadcast
            val cast = hub?.current
            if (cast == null) { quiet++; awake(0) } else {
                quiet = 0
                val watching = hub.activeViewers()
                awake(watching)
                val text = when {
                    // 2.2.1: nobody can watch while the hub is out of reach; it went on saying how many do.
                    Sharing.trouble.value.isNotEmpty() -> tr("The hub isn't answering. It goes on by itself when it's back")
                    cast.live -> tr("Sharing your screen · {} watching", watching)
                    cast.items.size == 1 -> tr("Broadcasting 1 file · {} watching", watching)
                    else -> tr("Broadcasting {} files · {} watching", cast.items.size, watching)
                }
                if (text != shown) { shown = text; getSystemService(NotificationManager::class.java).notify(ID, notification(text)) }
            }
            delay(1_000)
        }
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    private fun awake(watching: Int) {
        if (watching > 0) {
            if (wifiLock == null) wifiLock = getSystemService(WifiManager::class.java)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Qefto:cast").apply { setReferenceCounted(false); acquire() }
            if (wakeLock == null) wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Qefto:cast").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
        } else {
            wifiLock?.takeIf { it.isHeld }?.release(); wifiLock = null
            wakeLock?.takeIf { it.isHeld }?.release(); wakeLock = null
        }
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, ID, Intent(this, BroadcastActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val end = PendingIntent.getService(this, ID, Intent(this, CastService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_cast).setContentTitle(tr("Your broadcast is on")).setContentText(text)
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE)
            .addAction(Notification.Action.Builder(null, tr("Stop"), end).build()).build()
    }

    override fun onDestroy() { awake(0); scope.cancel(); super.onDestroy() }

    companion object {
        private const val ID = 778
        private const val CHANNEL = "qefto_cast_joined"
        private const val STOP = "qefto.casting.STOP"
        /** For a broadcast on a joined hub; the hub's own phone has [HubService]. */
        fun start(context: Context) {
            if (HubService.current.value != null || Casting.joined.value == null) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, CastService::class.java)) }
                .onFailure { QeftoLog.w("cast", "The broadcast's service didn't start: ${userError(it)}", it) }
        }
    }
}
