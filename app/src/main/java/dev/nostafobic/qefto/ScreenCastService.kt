package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the screen share is busy with (2.1.0, 373): from Android's yes until the first picture, or from Stop until it's closed. */
internal enum class CastTurn { Starting, Stopping }

/**
 * Runs a live screen cast (decision N-28) as a media-projection foreground service, so it keeps going with
 * QEFTO in the background and Android shows its "sharing your screen" indicator the whole time. The cast is a
 * broadcast on the running hub; stopping either one stops the other. 2.1.0 (373, the owner: "it feels like the screen is
 * frozen"): [turn] says Starting and Stopping from the tap on, and the closing happens off the main thread.
 */
class ScreenCastService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var caster: ScreenCaster? = null
    private var feed: ScreenFeed? = null
    /** Done once [caster] has let go of the screen. */
    private var released = CompletableDeferred<Unit>()
    private var ending: Job? = null
    /** A share asked for while the last one is still closing. */
    private var next: Intent? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { end(); return START_NOT_STICKY }
        if (ending != null) { next = intent; return START_NOT_STICKY }
        if (caster == null) begin(intent)
        return START_NOT_STICKY
    }

    private fun begin(intent: Intent?) {
        turned.value = CastTurn.Starting
        val since = SystemClock.elapsedRealtime()
        val result = intent?.getIntExtra(EXTRA_RESULT, 0) ?: 0
        val consent = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
        // 2.1.1 (N-404): its own hub, or the one it joined (the studio has it ready by now).
        val hub = Casting.now
        if (consent == null || hub == null) { fail(msg("Start the hub first, then share your screen.")); return }

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Screen cast"), NotificationManager.IMPORTANCE_LOW))
        val wantsSound = intent.getBooleanExtra(EXTRA_SOUND, false) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        // Android 14+: the foreground service must be running with the media-projection type before the projection exists.
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (wantsSound) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        try { startForeground(ID, notification(tr("Starting…")), type) }
        catch (e: Exception) { fail(userError(e)); return }

        val projection = try { getSystemService(MediaProjectionManager::class.java).getMediaProjection(result, consent) }
            catch (e: Exception) { null }
        if (projection == null) { fail(msg("Android didn't allow screen sharing. Try again.")); return }

        val quality = CastQuality.of(intent.getStringExtra(EXTRA_QUALITY))
        val cast = ScreenFeed(audio = wantsSound)
        feed = cast
        val broadcast = try {
            hub.broadcast.startScreen(intent.getStringExtra(EXTRA_TITLE).orEmpty(), cast, intent.getIntExtra(EXTRA_MAX, 8), intent.getStringExtra(EXTRA_PASSWORD).orEmpty())
        } catch (e: Exception) { runCatching { projection.stop() }; fail(userError(e)); return }
        hub.changed(); CastService.start(this)
        ScreenCaster.lastError = ""
        val gone = CompletableDeferred<Unit>()
        released = gone
        caster = ScreenCaster(this, projection, cast, quality) { gone.complete(Unit); ContextCompat.getMainExecutor(this).execute { if (released === gone) end() } }
            .also { it.start(wantsSound) }
        // The broadcast stopping (Stop hub) ends the capture too.
        cast.onClose { ContextCompat.getMainExecutor(this).execute { if (feed === cast) end() } }
        live.value = Live(broadcast.id, quality, wantsSound, System.currentTimeMillis())
        manager.notify(ID, notification(tr("Devices connected to your hub can watch")))
        // On air once there's a picture to see (a phone that never sends one isn't kept waiting for it).
        scope.launch {
            withTimeoutOrNull(PICTURE_WAIT_MS) { while (cast.videoInfo == null) delay(50) }
            hold(since)
            if (feed === cast && turned.value == CastTurn.Starting) turned.value = null
        }
    }

    private fun fail(message: String) {
        ScreenCaster.lastError = message
        live.value = null
        turned.value = null
        stopSelf()
    }

    /**
     * Ends the share: the viewers are told at once, the phone's encoder is closed on its own thread, and the page says
     * Stopping until both are done. Then the service ends too, or starts what was asked for meanwhile.
     */
    private fun end() {
        if (ending != null) return
        turned.value = CastTurn.Stopping
        val since = SystemClock.elapsedRealtime()
        val ended = caster
        val cast = feed
        val gone = released
        // From here on, neither the capture's end nor the broadcast's starts this again.
        released = CompletableDeferred()
        caster = null
        if (ended != null) getSystemService(NotificationManager::class.java).notify(ID, notification(tr("Stopping…"), stop = false))
        ending = scope.launch {
            withContext(Dispatchers.IO) {
                leave(cast)
                if (ended?.end() == true) withTimeoutOrNull(RELEASE_LIMIT_MS) { gone.await() }
                    ?: QeftoLog.w("cast", "The screen capture is still closing after ${RELEASE_LIMIT_MS / 1000} s")
            }
            hold(since)
            feed = null
            live.value = null
            turned.value = null
            ending = null
            val waiting = next
            next = null
            if (waiting != null) begin(waiting) else { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
    }

    /** Starting and Stopping stay up long enough to be read, as the hub's do. */
    private suspend fun hold(since: Long) = delay((HubService.HOLD_MS - (SystemClock.elapsedRealtime() - since)).coerceAtLeast(0))

    private fun notification(text: String, stop: Boolean = true): Notification {
        val open = PendingIntent.getActivity(this, 775, Intent(this, BroadcastActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val end = PendingIntent.getService(this, 776, Intent(this, ScreenCastService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_cast)
            .setContentTitle(tr("Sharing your screen")).setContentText(text).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE)
            .apply { if (stop) addAction(Notification.Action.Builder(null, tr("Stop sharing"), end).build()) }.build()
    }

    override fun onDestroy() {
        // Android ended the service while it was still sharing or closing (it ends by itself only once that's done).
        val cast = feed
        val ended = caster
        feed = null
        caster = null
        scope.cancel()
        if (cast != null || ended != null) CoroutineScope(Dispatchers.IO).launch { leave(cast); ended?.end() }
        if (cast != null || turned.value == CastTurn.Stopping) { live.value = null; turned.value = null }
        super.onDestroy()
    }

    /** What the studio shows about the running cast. */
    data class Live(val broadcastId: String, val quality: CastQuality, val sound: Boolean, val since: Long)

    companion object {
        private const val ID = 775
        private const val CHANNEL = "qefto_cast"
        private const val STOP = "qefto.cast.STOP"
        private const val EXTRA_RESULT = "result"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_MAX = "max"
        private const val EXTRA_QUALITY = "quality"
        private const val EXTRA_SOUND = "sound"
        private const val EXTRA_PASSWORD = "password"
        /** The longest Starting waits for the first picture. */
        private const val PICTURE_WAIT_MS = 3_000L
        /** The longest Stopping waits for the encoder to close. */
        private const val RELEASE_LIMIT_MS = 4_000L
        private val live = MutableStateFlow<Live?>(null)
        val state: StateFlow<Live?> = live.asStateFlow()
        internal val turned = MutableStateFlow<CastTurn?>(null)
        /** What the share is busy with, from the tap; null while it's simply on or off. */
        internal val turn: StateFlow<CastTurn?> = turned.asStateFlow()

        /** If [cast] is still the hub's broadcast, ends it so viewers see "stopped" at once. Without one, a live broadcast nobody feeds. */
        private fun leave(cast: ScreenFeed?) {
            for (place in listOfNotNull<CastPlace>(HubService.current.value, Casting.joined.value))
                place.broadcast.let { hub -> hub.current?.let { if (it.live && (cast == null || it.screen === cast)) { hub.stop(); place.changed() } } }
            cast?.close()
        }

        /** Starts casting with the consent Android returned from the screen-capture prompt. */
        fun start(context: Context, resultCode: Int, data: Intent, title: String, maxViewers: Int,
            quality: CastQuality, sound: Boolean, password: String = "") {
            if (live.value == null) turned.value = CastTurn.Starting
            try { ContextCompat.startForegroundService(context, Intent(context, ScreenCastService::class.java)
                .putExtra(EXTRA_RESULT, resultCode).putExtra(EXTRA_DATA, data).putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_MAX, maxViewers).putExtra(EXTRA_QUALITY, quality.name)
                .putExtra(EXTRA_SOUND, sound).putExtra(EXTRA_PASSWORD, password)) }
            catch (e: Exception) { if (live.value == null) turned.value = null; throw e }
        }

        fun stop(context: Context) {
            turned.value = CastTurn.Stopping
            try { context.startService(Intent(context, ScreenCastService::class.java).setAction(STOP)) }
            catch (e: Exception) { turned.value = null; throw e }
        }
    }
}
