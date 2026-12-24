package dev.nostafobic.qefto.cloud

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.content.ContextCompat
import dev.nostafobic.qefto.QeftoActivity
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.R
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps cloud uploads and downloads running while QEFTO is in the background, with one quiet notification showing
 * what's moving. It stops itself when the queue is empty (nobody else stops it, 376).
 */
class CloudService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watch: Job? = null
    /** beta96 (owner: "there is no live progress notification with a timer/speed for cloud uploads"): the speed of the one moving. */
    private var meter = dev.nostafobic.qefto.design.TransferMeter()
    private var meterFor: String? = null
    private var lastShown = 0L
    private var lastText = ""
    /**
     * 376 (N-382): the newest start this service was handed. It only ever stops for that one: Android then keeps it when
     * a newer start is on its way (the next photo, asked for as the last one ends). Stopped whatever was asked, that start
     * was lost, and Android closes an app whose foreground service goes before it entered the foreground.
     */
    private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        // rc32 (N-305): every account's transfers stop, and the notice shows them all.
        if (intent?.action == STOP_ALL) { Cloud.live().forEach { it.stopTransfers() }; stopSelf(startId); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Cloud transfers"), NotificationManager.IMPORTANCE_LOW))
        runCatching { startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
            .onFailure { QeftoLog.w("cloud", "The transfers' service couldn't enter the foreground", it); stopSelf(startId); return START_NOT_STICKY }
        running = true
        // Looked at afresh for every start: one handed over after its transfer ended would find nobody to stop it.
        watch?.cancel()
        watch = scope.launch {
            Cloud.allTransfers().collectLatest { list ->
                val active = noticeRows(list)
                if (active.isEmpty()) { stopSelf(lastStart); return@collectLatest }
                val current = active.firstOrNull { it.state == CloudTransfer.State.Running } ?: active.first()
                val now = android.os.SystemClock.elapsedRealtime()
                if (meterFor != current.id) { meterFor = current.id; meter = dev.nostafobic.qefto.design.TransferMeter() }
                if (current.state == CloudTransfer.State.Running) meter.add(now, current.done)
                val notice = cloudNotice(current, active.size - 1, if (current.state == CloudTransfer.State.Running) meter.rate else null,
                    current.upload && TelegramLimits.slowedNow())
                // At most about once a second (Android drops quicker updates), and always when what it says changes.
                if (notice.title + notice.text != lastText || now - lastShown >= 1_000) {
                    lastText = notice.title + notice.text; lastShown = now
                    manager.notify(ID, notification(notice))
                }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * rc4 (owner: QEFTO Cloud's notice ran over three lines; "like Brave's"): the file as the title, "18 MB / 2.98 GB"
     * under it, the speed and time left beside the app's name, the bar, and Cancel; a Live Update on Android 16.
     */
    private fun notification(notice: CloudNotice = CloudNotice(tr("Preparing…"), "", null, null, true)): Notification {
        val open = PendingIntent.getActivity(this, ID, Intent(this, QeftoActivity::class.java).putExtra("cloud", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(if (notice.upload) R.drawable.ic_cloud_upload else R.drawable.ic_cloud)
            .setContentTitle(notice.title)
            .setContentText(notice.text.ifBlank { null })
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_PROGRESS)
            // On the lock screen, where it now sits as a Live Update, without the file's name.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(this, CHANNEL).setSmallIcon(if (notice.upload) R.drawable.ic_cloud_upload else R.drawable.ic_cloud)
                .setContentTitle(if (notice.upload) tr("Uploading to Qefto Cloud") else tr("Downloading from Qefto Cloud")).build())
            .apply { if (notice.sub != null) setSubText(notice.sub) }
            .addAction(Notification.Action.Builder(null, tr("Cancel"), PendingIntent.getService(this, ID + 1,
                Intent(this, CloudService::class.java).setAction(STOP_ALL), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
            .apply { if (notice.percent != null) setProgress(100, notice.percent, false) else setProgress(0, 0, true) }
        dev.nostafobic.qefto.LiveUpdate.promote(builder, notice.percent?.let { tr("{}%", it) })
        return builder.build()
    }

    /** Android's limit for this kind of service (6 hours a day in the background): it goes, or Android closes Qefto. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        QeftoLog.i("cloud", "Android's time limit for transfers in the background is reached")
        stopSelf(lastStart)
    }

    override fun onDestroy() { running = false; scope.cancel(); super.onDestroy() }

    private fun CoroutineScope.cancel() = (coroutineContext[Job])?.cancel()

    companion object {
        private const val CHANNEL = "qefto_cloud"
        private const val ID = 781
        private const val STOP_ALL = "dev.nostafobic.qefto.cloud.STOP_ALL"

        fun start(context: Context) { runCatching { ContextCompat.startForegroundService(context, Intent(context, CloudService::class.java)) } }

        /** Whether the service is running in this process now. */
        @Volatile var running = false
            private set

        /**
         * beta96 (owner: after QEFTO was closed, "in the notification bar it says 1 file is uploading, but in the backup
         * list no file is uploading"): a transfer notice left from before QEFTO was closed goes when QEFTO starts.
         */
        fun clearStale(context: Context) {
            if (!running) runCatching { context.getSystemService(NotificationManager::class.java).cancel(ID) }
        }
    }
}

/**
 * The transfers the cloud notification follows: those going or waiting, except a folder backup's (rc20: those are on
 * the backup's own notification, with the whole pass's bar, not twice).
 */
internal fun noticeRows(list: List<CloudTransfer>) =
    list.filter { !it.backup && (it.state == CloudTransfer.State.Running || it.state == CloudTransfer.State.Waiting) }

/** What the cloud transfer notification says (rc4), worked out without Android so it's unit-tested. */
internal data class CloudNotice(val title: String, val text: String, val sub: String?, val percent: Int?, val upload: Boolean)

/**
 * [current] as Brave would say it: its name; "18 MB / 2.98 GB" (and how many more wait); "9.8 MB/s · 3 min left" by
 * the app's name, or that Telegram is slowing uploads.
 */
internal fun cloudNotice(current: CloudTransfer, more: Int, rate: Float?, slowed: Boolean): CloudNotice {
    val waiting = current.state == CloudTransfer.State.Waiting
    val text = listOfNotNull(
        if (waiting) tr("Waiting") else dev.nostafobic.qefto.bytesLine(current.done, current.total),
        if (more > 0) tr("{} more", more) else null,
    ).joinToString(" · ")
    val sub = listOfNotNull(
        if (waiting) null else dev.nostafobic.qefto.paceLine(rate, current.done, current.total),
        if (slowed) tr("Telegram is slowing uploads") else null,
    ).joinToString(" · ").ifBlank { null }
    val percent = current.fraction?.let { (it * 100).toInt().coerceIn(0, 100) }
    return CloudNotice(current.name, text, sub, if (waiting) null else percent, current.upload)
}
