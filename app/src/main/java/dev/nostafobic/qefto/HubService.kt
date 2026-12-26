package dev.nostafobic.qefto

import android.app.*
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** What the hub is busy with (2.1.0, 371): opening, until it has looked for this phone's addresses, or closing. */
internal enum class HubTurn { Starting, Stopping }

/**
 * The hub's switch, as it was last tapped: [turn] from the tap until it's done, null once the hub is simply on or off.
 * [again]: a Start that came while it closes, waiting its turn; [restart]: that start is on its way. [error]: why it
 * couldn't open.
 */
internal data class HubSwitch(val turn: HubTurn? = null, val again: Boolean = false, val restart: Boolean = false, val error: String = "") {
    /** The hub is opening, or will as soon as it has closed. */
    val coming get() = turn == HubTurn.Starting || again
}

/**
 * Runs the hub. 2.1.0 (371, the owner: "the page freezes on Stop"): it opens and closes off the main thread, one thing
 * after the other ([run]), while [switch] says what it's doing from the tap on. The service stays until the closing is
 * done, so Android doesn't end the app halfway.
 */
class HubService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var turns: Job? = null
    private var lastStart = 0
    /** The hub this service made and hasn't closed yet, [gone] once Android has ended the service. */
    @Volatile private var mine: HubRuntime? = null
    @Volatile private var gone = false

    /** 2.2.1: Qefto was closed from recents (its page isn't there any more), and since when nobody can reach the hub, 0 while they can. */
    @Volatile private var closed = false
    private var unreached = 0L
    /** Its notification is gone already ([endUnreached]): what it does until it's closed isn't said any more, or that would stay behind. */
    @Volatile private var quiet = false

    /**
     * 2.2.1: closed from recents while there's no Wi-Fi, hotspot or VPN, the hub is on for nobody, and its notification
     * stayed as if it weren't. It stops, the notification first: some phones end Qefto a moment after this.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        closed = true
        val runtime = current.value
        if (runtime != null && lost(runtime.urls, closed = true, unreached = GONE_MS)) endUnreached()
    }

    private fun endUnreached() {
        QeftoLog.i("hub", "Qefto was closed and there's no network: the hub stops")
        quiet = true
        stopForeground(STOP_FOREGROUND_REMOVE)
        runCatching { RoomNotices.hubOver(this) }
        IncomingNotice.cancel(this)
        stop()
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        if (intent?.action == STOP) {
            stop()
            if (turns?.isActive != true) stopSelf(startId)
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("qefto_lan", tr("Local Hub"), NotificationManager.IMPORTANCE_LOW))
        quiet = false
        if (shownText.isEmpty()) shownText = tr("Starting…")
        startForeground(773, notification(shownText))
        if (turns?.isActive != true) turns = scope.launch { run() }
        return START_NOT_STICKY
    }

    /** Opens the hub, waits for Stop, closes it; and again when a Start came meanwhile. Then the service ends. */
    private suspend fun run() {
        while (true) {
            open()?.let { runtime ->
                val looking = if (switch.value.turn == HubTurn.Starting) on(runtime) else null
                switch.first { it.turn == HubTurn.Stopping }
                close(runtime, looking)
            }
            if (!switch.value.again) break
            switch.value = HubSwitch(HubTurn.Starting, restart = true)
        }
        if (switch.value.turn != null) switch.value = HubSwitch()
        shownText = ""
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(lastStart)
    }

    /** A hub that has looked for its addresses once, so what the Hub page says about Wi-Fi is true. Null: it's stopped before that, or can't. */
    private suspend fun open(): HubRuntime? {
        if (switch.value.turn != HubTurn.Starting) return null
        say(tr("Starting…"))
        val since = SystemClock.elapsedRealtime()
        closing?.let { withTimeoutOrNull(CLOSE_LIMIT_MS) { it.join() } }
        val runtime = try {
            withContext(Dispatchers.IO) {
                // The port is the user's choice in Hub → Settings (N-39).
                HubRuntime(applicationContext, port = GrabStore.get(applicationContext).settings.value.hubPort).also {
                    mine = it
                    if (gone) it.close() else look(it)
                }
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            QeftoLog.w("hub", "The hub couldn't start: ${userError(e)}", e)
            switch.value = HubSwitch(error = userError(e))
            return null
        }
        // 2.1.0 (373; the owner: "qefto.local pops in later … show both at the same time"): the page changes once the hub
        // knows whether it has its name, so the name and the address come together. One with no network has none to wait for.
        if (runtime.urls.any { it !in runtime.vpnUrls }) awaitName(runtime.nameSettled, switch)
        hold(since) { switch.value.turn == HubTurn.Stopping }
        return runtime
    }

    /** The hub is there: everyone may use it. Returns the job that keeps looking after it. */
    private fun on(runtime: HubRuntime): Job {
        current.value = runtime
        // beta59: the Share tab sends and receives through this hub while it runs.
        Sharing.hosting(HostRoom(runtime.access, runtime.library, runtime.board, runtime::castList, { runtime.casts.ticket(runtime.access.host, it) }, runtime::castPicture))
        // rc4 (item 11): files going in and out show in the notification shade, even with QEFTO closed.
        HubTransferNotices.start(this)
        switch.value = HubSwitch()
        QeftoLog.i("hub", "Hub started on port ${runtime.port}")
        // Wi-Fi Direct (the Nearby tab) left in beta11 (owner): phones share over Wi-Fi or a hotspot instead.
        return scope.launch(Dispatchers.IO) {
            while (isActive) {
                keepAwake(runtime)
                runCatching { IncomingNotice.update(this@HubService, runtime.library.waitingFor("host").map { it.id to it.from.name }) }
                delay(1500)
                look(runtime)
                // 2.2.1: the network went after Qefto was closed. A short gap in the Wi-Fi doesn't end the hub.
                val now = SystemClock.elapsedRealtime()
                if (IncomingAlert.visible) closed = false
                unreached = if (runtime.urls.isNotEmpty()) 0L else if (unreached == 0L) now else unreached
                if (lost(runtime.urls, closed, if (unreached == 0L) 0L else now - unreached)) { withContext(Dispatchers.Main) { endUnreached() }; break }
            }
        }
    }

    private fun look(runtime: HubRuntime) {
        try { runtime.refresh(); runtime.access.expire(); runtime.library.expire(); runtime.pageCasts.expire() }
        catch (e: Exception) {
            if (runtime.startingError != userError(e)) QeftoLog.w("hub", "Hub problem: ${userError(e)}", e)
            runtime.startingError = userError(e)
        }
    }

    /** Nobody can use the hub from here on; its servers, sessions and staged files go in the background. */
    private suspend fun close(runtime: HubRuntime, looking: Job?) {
        val since = SystemClock.elapsedRealtime()
        looking?.cancel()
        leave(runtime)
        say(tr("Stopping…"), stop = false)
        val shut = shut(runtime, looking)
        if (withTimeoutOrNull(CLOSE_LIMIT_MS) { shut.join() } == null) QeftoLog.w("hub", "The hub is still closing after ${CLOSE_LIMIT_MS / 1000} s")
        mine = null
        IncomingNotice.cancel(this)
        QeftoLog.i("hub", "Hub stopped")
        hold(since) { switch.value.again }
    }

    private fun leave(runtime: HubRuntime) {
        if (current.value === runtime) { current.value = null; Sharing.hosting(null) }
        releaseLocks()
    }

    /** Starting and Stopping stay up for at least [HOLD_MS], so they can be read instead of flashing by; not when [skip]. */
    private suspend fun hold(since: Long, skip: () -> Boolean) {
        val rest = HOLD_MS - (SystemClock.elapsedRealtime() - since)
        if (rest > 0) withTimeoutOrNull(rest) { switch.first { skip() } }
    }

    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var shownText = ""

    /**
     * While someone is watching a broadcast, keep Wi-Fi at full speed and the CPU awake so playback
     * doesn't stall with the screen off; release both as soon as nobody is watching (audit C18).
     */
    private suspend fun keepAwake(runtime: HubRuntime) {
        val b = runtime.broadcast.current
        val watching = if (b == null) 0 else runtime.broadcast.activeViewers()
        // On the main thread, where the hub is stopped too: nothing is taken or said once it's closing.
        withContext(Dispatchers.Main) {
            // N-406: a browser's broadcast goes through this phone too.
            if (watching + runtime.pageCasts.watching() > 0) {
                if (wifiLock == null) wifiLock = getSystemService(WifiManager::class.java)
                    .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Qefto:broadcast").apply { setReferenceCounted(false); acquire() }
                if (wakeLock == null) wakeLock = getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Qefto:broadcast").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
            } else releaseLocks()
            say(when {
                // 2.2.1: it said that it was on, and to how many it broadcast, with nobody able to reach it.
                runtime.urls.isEmpty() -> tr("No Wi-Fi or hotspot, so no device can reach the hub")
                b == null -> tr("Local sharing is on")
                b.live -> tr("Sharing your screen · {} watching", watching)
                b.items.size == 1 -> tr("Broadcasting 1 file · {} watching", watching)
                else -> tr("Broadcasting {} files · {} watching", b.items.size, watching)
            })
        }
    }

    private fun say(text: String, stop: Boolean = true) {
        if (text == shownText || quiet) return
        shownText = text
        getSystemService(NotificationManager::class.java).notify(773, notification(text, stop))
    }

    private fun releaseLocks() {
        wifiLock?.takeIf { it.isHeld }?.release(); wifiLock = null
        wakeLock?.takeIf { it.isHeld }?.release(); wakeLock = null
    }

    private fun notification(text: String, stop: Boolean = true): Notification {
        val open = PendingIntent.getActivity(this, 772, Intent(this, QeftoActivity::class.java).putExtra("hub", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val end = PendingIntent.getService(this, 773, Intent(this, HubService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "qefto_lan").setSmallIcon(R.drawable.ic_hub)
            .setContentTitle(tr("Qefto Local Hub")).setContentText(text).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true)
            .apply { if (stop) addAction(Notification.Action.Builder(null, tr("Stop hub"), end).build()) }.build()
    }

    override fun onDestroy() {
        // Android ended the service while the hub was still there (it ends by itself only once it has closed).
        val cut = turns?.isActive == true
        gone = true
        scope.cancel()
        releaseLocks()
        if (cut) {
            mine?.let { leave(it); shut(it, null) }
            IncomingNotice.cancel(this)
            switch.value = HubSwitch()
            QeftoLog.i("hub", "Hub stopped with its service")
        }
        super.onDestroy()
    }

    companion object {
        private const val STOP = "qefto.hub.STOP"
        /** How long a hub nobody can reach stays on once Qefto was closed. */
        internal const val GONE_MS = 60_000L
        /** Whether a hub at [urls] stops by itself: Qefto was [closed] and nobody could reach it for [unreached] ms. */
        internal fun lost(urls: List<String>, closed: Boolean, unreached: Long) = closed && urls.isEmpty() && unreached >= GONE_MS

        /** What an earlier hub left in the notification shade when the phone ended Qefto with it: none runs as Qefto starts. */
        fun clearLeftovers(context: Context) {
            context.getSystemService(NotificationManager::class.java)?.cancel(773)
            RoomNotices.hubOver(context)
            IncomingNotice.cancel(context)
        }

        /** The shortest Starting and Stopping are shown. */
        internal const val HOLD_MS = 500L
        /** The longest the hub's start waits for its name (373): asking takes 0.75 s, and as long again if another hub has it. */
        internal const val NAME_LIMIT_MS = 2_000L
        /** Until the hub knows whether it has its name, Stop is tapped, or [limit] is over (373). */
        internal suspend fun awaitName(settled: kotlinx.coroutines.flow.StateFlow<Boolean>, switch: kotlinx.coroutines.flow.StateFlow<HubSwitch>, limit: Long = NAME_LIMIT_MS) {
            withTimeoutOrNull(limit) { combine(settled, switch) { known, now -> known || now.turn == HubTurn.Stopping }.first { it } }
        }
        /** How long the service waits for a hub to close (its jobs get [HubRuntime.STOP_WAIT_MS] of it). */
        private const val CLOSE_LIMIT_MS = 10_000L

        /** The hub that can be used; null while it opens and from the tap on Stop. */
        internal val current = MutableStateFlow<HubRuntime?>(null)
        internal val switch = MutableStateFlow(HubSwitch())
        /** Outlives the service: a hub is always closed to its end, and the next one waits for that (one folder, one port). */
        private val process = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        @Volatile private var closing: Job? = null

        private fun shut(runtime: HubRuntime, looking: Job?): Job = process.launch {
            looking?.join()
            runCatching { runtime.close() }.onFailure { QeftoLog.w("hub", "Closing the hub: ${it.message}", it) }
            runtime.awaitClosed(CLOSE_LIMIT_MS)
        }.also { closing = it }

        /** Ends the session of device [peerId], off the main thread: from the notice that it joined, or the pairing window. */
        internal fun remove(peerId: String) { val hub = current.value ?: return; process.launch { hub.access.revoke(peerId) } }

        /** On the main thread, as [stop]. While the hub closes, it opens again once that's done. */
        fun start(c: Context) {
            val now = switch.value
            when {
                now.turn == HubTurn.Stopping -> switch.value = now.copy(again = true)
                now.turn == HubTurn.Starting || current.value != null -> Unit
                else -> {
                    switch.value = HubSwitch(HubTurn.Starting)
                    try { ContextCompat.startForegroundService(c, Intent(c, HubService::class.java)) }
                    catch (e: Exception) { switch.value = HubSwitch(); throw e }
                }
            }
        }
        fun stop() {
            val now = switch.value
            if (now.turn == HubTurn.Stopping) { if (now.again) switch.value = now.copy(again = false) }
            else if (now.turn != null || current.value != null) switch.value = HubSwitch(HubTurn.Stopping)
        }
        /** A hub that's on takes its new port; one that's off stays off (false). */
        fun restart(c: Context): Boolean {
            val on = current.value != null || switch.value.coming
            if (on) { stop(); start(c) }
            return on
        }
    }
}
