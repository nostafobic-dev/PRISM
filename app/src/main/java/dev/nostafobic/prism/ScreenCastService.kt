package dev.nostafobic.prism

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
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runs a live screen cast (decision N-28) as a media-projection foreground service, so it keeps going with
 * PRISM in the background and Android shows its "sharing your screen" indicator the whole time. The cast is a
 * broadcast on the running hub; stopping either one stops the other.
 */
class ScreenCastService : Service() {
    private var caster: ScreenCaster? = null
    private var feed: ScreenFeed? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopSelf(); return START_NOT_STICKY }
        if (caster != null) return START_NOT_STICKY
        val result = intent?.getIntExtra(EXTRA_RESULT, 0) ?: 0
        val consent = intent?.let { IntentCompat.getParcelableExtra(it, EXTRA_DATA, Intent::class.java) }
        val hub = HubService.current.value
        if (consent == null || hub == null) { fail("Start the hub first, then share your screen."); return START_NOT_STICKY }

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Screen cast", NotificationManager.IMPORTANCE_LOW))
        val wantsSound = intent.getBooleanExtra(EXTRA_SOUND, false) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        // Android 14+: the foreground service must be running with the media-projection type before the projection exists.
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (wantsSound) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        try { startForeground(ID, notification("Starting…"), type) }
        catch (e: Exception) { fail(userError(e)); return START_NOT_STICKY }

        val projection = try { getSystemService(MediaProjectionManager::class.java).getMediaProjection(result, consent) }
            catch (e: Exception) { null }
        if (projection == null) { fail("Android didn't allow screen sharing. Try again."); return START_NOT_STICKY }

        val quality = CastQuality.of(intent.getStringExtra(EXTRA_QUALITY))
        val cast = ScreenFeed(audio = wantsSound)
        feed = cast
        val broadcast = try {
            hub.broadcast.startScreen(intent.getStringExtra(EXTRA_TITLE).orEmpty(), cast,
                intent.getBooleanExtra(EXTRA_CODE, true), intent.getIntExtra(EXTRA_MAX, 8))
        } catch (e: Exception) { runCatching { projection.stop() }; fail(userError(e)); return START_NOT_STICKY }
        // The broadcast stopping (Stop in the studio, Stop hub) ends the capture too.
        cast.onClose { ContextCompat.getMainExecutor(this).execute { stopSelf() } }
        ScreenCaster.lastError = ""
        caster = ScreenCaster(this, projection, cast, quality) { ContextCompat.getMainExecutor(this).execute { stopSelf() } }
            .also { it.start(wantsSound) }
        live.value = Live(broadcast.id, quality, wantsSound, System.currentTimeMillis())
        manager.notify(ID, notification(if (broadcast.otpRequired) "Viewers need a code from PRISM" else "Anyone on this Wi-Fi with the link can watch"))
        return START_NOT_STICKY
    }

    private fun fail(message: String) {
        ScreenCaster.lastError = message
        live.value = null
        stopSelf()
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 775, Intent(this, BroadcastActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 776, Intent(this, ScreenCastService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_cast)
            .setContentTitle("Sharing your screen").setContentText(text).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(true).setCategory(Notification.CATEGORY_SERVICE)
            .addAction(Notification.Action.Builder(null, "Stop sharing", stop).build()).build()
    }

    override fun onDestroy() {
        caster?.stop(); caster = null
        val cast = feed
        feed = null
        // If this cast is still the hub's broadcast, end it so viewers see "stopped" at once.
        HubService.current.value?.broadcast?.let { hub -> if (cast != null && hub.current?.screen === cast) hub.stop() }
        cast?.close()
        live.value = null
        super.onDestroy()
    }

    /** What the studio shows about the running cast. */
    data class Live(val broadcastId: String, val quality: CastQuality, val sound: Boolean, val since: Long)

    companion object {
        private const val ID = 775
        private const val CHANNEL = "prism_cast"
        private const val STOP = "prism.cast.STOP"
        private const val EXTRA_RESULT = "result"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_MAX = "max"
        private const val EXTRA_QUALITY = "quality"
        private const val EXTRA_SOUND = "sound"
        private val live = MutableStateFlow<Live?>(null)
        val state: StateFlow<Live?> = live.asStateFlow()

        /** Starts casting with the consent Android returned from the screen-capture prompt. */
        fun start(context: Context, resultCode: Int, data: Intent, title: String, requireCode: Boolean, maxViewers: Int,
            quality: CastQuality, sound: Boolean) {
            ContextCompat.startForegroundService(context, Intent(context, ScreenCastService::class.java)
                .putExtra(EXTRA_RESULT, resultCode).putExtra(EXTRA_DATA, data).putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_CODE, requireCode).putExtra(EXTRA_MAX, maxViewers).putExtra(EXTRA_QUALITY, quality.name)
                .putExtra(EXTRA_SOUND, sound))
        }

        fun stop(context: Context) { context.startService(Intent(context, ScreenCastService::class.java).setAction(STOP)) }

        /** Sound capture needs Android 10+ (always true here) and the record-audio permission. */
        @Suppress("unused") val soundSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    }
}
