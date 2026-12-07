package dev.nostafobic.prism.cloud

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
import dev.nostafobic.prism.PrismActivity
import dev.nostafobic.prism.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps cloud uploads and downloads running while PRISM is in the background, with one quiet notification showing
 * what's moving. It stops itself when the queue is empty.
 */
class CloudService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watch: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopSelf(); return START_NOT_STICKY }
        if (intent?.action == STOP_ALL) { Cloud.get(this).stopTransfers(); stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Cloud transfers", NotificationManager.IMPORTANCE_LOW))
        runCatching { startForeground(ID, notification("Preparing…", null), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
            .onFailure { stopSelf(); return START_NOT_STICKY }
        if (watch == null) watch = scope.launch {
            Cloud.get(this@CloudService).transfers.collectLatest { list ->
                val active = list.filter { it.state == CloudTransfer.State.Running || it.state == CloudTransfer.State.Waiting }
                if (active.isEmpty()) { stopSelf(); return@collectLatest }
                val current = active.firstOrNull { it.state == CloudTransfer.State.Running } ?: active.first()
                val verb = if (current.upload) "Uploading" else "Downloading"
                val done = list.count { it.state == CloudTransfer.State.Done }
                val more = if (active.size > 1) " · ${active.size - 1} more" else ""
                val percent = current.fraction?.let { " · ${(it * 100).toInt()}%" }.orEmpty()
                manager.notify(ID, notification("$verb ${current.name}$percent$more", current.fraction, if (done > 0) "$done done" else null))
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(text: String, progress: Float?, sub: String? = null): Notification {
        val open = PendingIntent.getActivity(this, ID, Intent(this, PrismActivity::class.java).putExtra("cloud", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_cloud)
            .setContentTitle("PRISM Cloud")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply { if (sub != null) setSubText(sub) }
            .addAction(Notification.Action.Builder(null, "Stop", PendingIntent.getService(this, ID + 1,
                Intent(this, CloudService::class.java).setAction(STOP_ALL), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
            .apply { if (progress != null) setProgress(1000, (progress * 1000).toInt(), false) else setProgress(0, 0, true) }
            .build()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun CoroutineScope.cancel() = (coroutineContext[Job])?.cancel()

    companion object {
        private const val CHANNEL = "prism_cloud"
        private const val ID = 781
        private const val STOP = "dev.nostafobic.prism.cloud.STOP"
        private const val STOP_ALL = "dev.nostafobic.prism.cloud.STOP_ALL"

        fun start(context: Context) { runCatching { ContextCompat.startForegroundService(context, Intent(context, CloudService::class.java)) } }
        fun stop(context: Context) { runCatching { context.startService(Intent(context, CloudService::class.java).setAction(STOP)) } }
    }
}
