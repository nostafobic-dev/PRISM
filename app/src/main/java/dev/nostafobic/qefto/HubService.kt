package dev.nostafobic.qefto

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
        manager.createNotificationChannel(NotificationChannel("qefto_lan", "Local Hub", NotificationManager.IMPORTANCE_LOW))
        startForeground(773, notification("Local sharing is on"))
        // The port is the user's choice in Hub → Settings (N-39).
        val runtime = HubRuntime(applicationContext, port = GrabStore.get(applicationContext).settings.value.hubPort)
        current.value = runtime
        // beta59: the Share tab sends and receives through this hub while it runs.
        Sharing.hosting(HostRoom(runtime.access, runtime.library, runtime.board))
        // rc4 (item 11): files going in and out show in the notification shade, even with QEFTO closed.
        HubTransferNotices.start(this)
        QeftoLog.i("hub", "Hub started on port ${runtime.port}")
        // Wi-Fi Direct (the Nearby tab) left in beta11 (owner): phones share over Wi-Fi or a hotspot instead.
        scope.launch {
            while (isActive) {
                try { runtime.refresh(); runtime.access.expire(); runtime.library.expire() }
                catch (e: Exception) {
                    if (runtime.startingError != userError(e)) QeftoLog.w("hub", "Hub problem: ${userError(e)}", e)
                    runtime.startingError = userError(e)
                }
                keepAwake(runtime)
                runCatching { IncomingNotice.update(this@HubService, runtime.library.waitingFor("host").map { it.id to it.from.name }) }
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
                .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Qefto:broadcast").apply { setReferenceCounted(false); acquire() }
            if (wakeLock == null) wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Qefto:broadcast").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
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

    private fun releaseLocks() {
        wifiLock?.takeIf { it.isHeld }?.release(); wifiLock = null
        wakeLock?.takeIf { it.isHeld }?.release(); wakeLock = null
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 772, Intent(this, QeftoActivity::class.java).putExtra("hub", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 773, Intent(this, HubService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "qefto_lan").setSmallIcon(R.drawable.ic_hub)
            .setContentTitle("Qefto Local Hub").setContentText(text).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true).addAction(Notification.Action.Builder(null, "Stop hub", stop).build()).build()
    }

    override fun onDestroy() {
        QeftoLog.i("hub", "Hub stopped")
        releaseLocks()
        IncomingNotice.cancel(this)
        Sharing.hosting(null)
        scope.cancel()
        val old = current.value
        current.value = null
        old?.close()
        super.onDestroy()
    }
    companion object {
        private const val STOP = "qefto.hub.STOP"
        internal val current = MutableStateFlow<HubRuntime?>(null)
        fun start(c: Context) { ContextCompat.startForegroundService(c, Intent(c, HubService::class.java)) }
        fun stop(c: Context) { c.stopService(Intent(c, HubService::class.java)) }
    }
}
