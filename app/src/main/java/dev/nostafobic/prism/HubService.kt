package dev.nostafobic.prism

import android.app.*
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

class HubService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopSelf(); return START_NOT_STICKY }
        if (current.value != null) return START_NOT_STICKY
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("prism_lan", "Local Hub", NotificationManager.IMPORTANCE_LOW))
        startForeground(773, notification("Local sharing is on"))
        // The port is the user's choice in Hub → Settings (N-39).
        val runtime = HubRuntime(applicationContext, port = GrabStore.get(applicationContext).settings.value.hubPort)
        current.value = runtime
        PrismLog.i("hub", "Hub started on port ${runtime.port}")
        // Wi-Fi Direct (the Nearby tab) left in beta11 (owner): phones share over Wi-Fi or a hotspot instead.
        scope.launch {
            while (isActive) {
                try { runtime.refresh(); runtime.access.expire(); runtime.library.expire() }
                catch (e: Exception) {
                    if (runtime.startingError != userError(e)) PrismLog.w("hub", "Hub problem: ${userError(e)}", e)
                    runtime.startingError = userError(e)
                }
                keepAwake(runtime)
                runCatching { announceIncoming(runtime) }
                delay(1500)
            }
        }
        return START_NOT_STICKY
    }
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var shownText = ""

    /**
     * While someone is watching a broadcast, keep Wi-Fi at full speed and the CPU awake so playback
     * doesn't stall with the screen off; release both as soon as nobody is watching (audit C18).
     */
    private fun keepAwake(runtime: HubRuntime) {
        val b = runtime.broadcast.current
        val watching = if (b == null) 0 else runtime.broadcast.activeViewers()
        if (watching > 0) {
            if (wifiLock == null) wifiLock = getSystemService(WifiManager::class.java)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "PRISM:broadcast").apply { setReferenceCounted(false); acquire() }
            if (wakeLock == null) wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PRISM:broadcast").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
        } else releaseLocks()
        val text = when {
            b == null -> "Local sharing is on"
            b.live -> "Sharing your screen · $watching watching"
            else -> "Broadcasting ${b.items.size} ${if (b.items.size == 1) "file" else "files"} · $watching watching"
        }
        if (text != shownText) {
            shownText = text
            getSystemService(NotificationManager::class.java).notify(773, notification(text))
        }
    }

    private val announced = mutableSetOf<String>()

    /**
     * beta55 (owner): a file sent to this phone while PRISM isn't on screen gets a notification that opens it, where
     * the pop-up asks. It names the sender and how many files, never the files (it can show on the lock screen).
     */
    private fun announceIncoming(runtime: HubRuntime) {
        val manager = getSystemService(NotificationManager::class.java)
        val waiting = runtime.library.waitingFor("host")
        if (waiting.isEmpty()) { if (announced.isNotEmpty()) { manager.cancel(INCOMING); announced.clear() }; return }
        announced.retainAll(waiting.map { it.id }.toSet())
        val fresh = waiting.filter { it.id !in announced }
        announced += fresh.map { it.id }
        if (fresh.isEmpty()) return
        if (IncomingAlert.visible) { manager.cancel(INCOMING); return }
        manager.createNotificationChannel(NotificationChannel("prism_incoming", "Files sent to this phone", NotificationManager.IMPORTANCE_HIGH))
        val senders = waiting.map { it.from.name.ifBlank { "A paired device" } }.distinct()
        val title = senders.first() + (if (senders.size > 1) " and others" else "") +
            " wants to send you " + (if (waiting.size == 1) "a file" else "${waiting.size} files")
        val open = PendingIntent.getActivity(this, INCOMING, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(INCOMING, Notification.Builder(this, "prism_incoming").setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title).setContentText("Open PRISM to accept or decline.").setContentIntent(open)
            .setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE).build())
    }

    private fun releaseLocks() {
        wifiLock?.takeIf { it.isHeld }?.release(); wifiLock = null
        wakeLock?.takeIf { it.isHeld }?.release(); wakeLock = null
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 772, Intent(this, MainActivity::class.java).putExtra("hub", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 773, Intent(this, HubService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "prism_lan").setSmallIcon(R.drawable.ic_hub)
            .setContentTitle("PRISM Local Hub").setContentText(text).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true).addAction(Notification.Action.Builder(null, "Stop hub", stop).build()).build()
    }

    override fun onDestroy() {
        PrismLog.i("hub", "Hub stopped")
        releaseLocks()
        getSystemService(NotificationManager::class.java).cancel(INCOMING)
        scope.cancel()
        val old = current.value
        current.value = null; nearby?.close(); nearby = null
        old?.close()
        super.onDestroy()
    }
    companion object {
        private const val STOP = "prism.hub.STOP"
        private const val INCOMING = 774
        internal val current = MutableStateFlow<HubRuntime?>(null)
        internal var nearby: NearbyLinks? = null
        fun start(c: Context) { ContextCompat.startForegroundService(c, Intent(c, HubService::class.java)) }
        fun stop(c: Context) { c.stopService(Intent(c, HubService::class.java)) }
    }
}
