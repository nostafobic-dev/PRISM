package dev.nostafobic.prism

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DownloadService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var runner: Job? = null
    private var watcher: Job? = null
    private val captionQueue = linkedSetOf<String>()
    private val store by lazy { GrabStore.get(this) }
    private val manager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Download progress", NotificationManager.IMPORTANCE_LOW))
        startForeground(NOTIFICATION, notification(null))
        val id = intent?.getStringExtra("job")
        if (id != null) when (intent.action) {
            ACTION_CANCEL -> cancelJob(this, id)
            ACTION_CAPTION -> captionQueue.add(id)
        }
        if (watcher == null) watcher = scope.launch {
            store.downloads.collect { list ->
                manager.notify(NOTIFICATION, notification(list.firstOrNull {
                    it.state in setOf(JobState.DOWNLOADING, JobState.PROCESSING) || it.addingCaptions
                }))
            }
        }
        if (runner?.isActive != true) runner = scope.launch {
            while (true) {
                val unmetered = DownloadScheduler.unmetered(this@DownloadService)
                val queued = store.downloads.value.lastOrNull { DownloadScheduler.ready(it, System.currentTimeMillis(), unmetered) }
                val caption = captionQueue.firstOrNull()
                when {
                    queued != null -> withContext(Dispatchers.IO) { MediaEngine.download(this@DownloadService, queued, store) }
                    caption != null -> {
                        captionQueue.remove(caption)
                        store.get(caption)?.let { withContext(Dispatchers.IO) { MediaEngine.retryCaptions(this@DownloadService, it, store) } }
                    }
                    else -> break
                }
            }
            // Jobs waiting for a time or for Wi-Fi are handed to WorkManager.
            DownloadScheduler.schedule(this@DownloadService)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        store.downloads.value.firstOrNull { it.state == JobState.DOWNLOADING || it.state == JobState.PROCESSING }
            ?.let { cancelJob(this, it.id) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notification(job: DownloadJob?): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).putExtra("queue", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val build = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_download)
            .setContentTitle(job?.plan?.title ?: getString(R.string.app_name)).setContentText(job?.status ?: "Preparing downloads")
            .setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true)
        if (job != null) {
            build.setProgress(100, job.percent.toInt(), job.state == JobState.PROCESSING || job.addingCaptions || job.percent <= 0)
            if (job.state.active) {
                val cancel = PendingIntent.getService(this, job.id.hashCode(), Intent(this, DownloadService::class.java)
                    .setAction(ACTION_CANCEL).putExtra("job", job.id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                build.addAction(Notification.Action.Builder(null, "Cancel", cancel).build())
            }
        }
        return build.build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_CANCEL = "grab.cancel"
        private const val ACTION_CAPTION = "grab.captions"
        private const val CHANNEL = "grab_downloads"
        private const val NOTIFICATION = 101

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))

        fun retryCaptions(context: Context, id: String) = ContextCompat.startForegroundService(context,
            Intent(context, DownloadService::class.java).setAction(ACTION_CAPTION).putExtra("job", id))

        fun cancelJob(context: Context, id: String) {
            val store = GrabStore.get(context)
            val item = store.get(id) ?: return
            if (item.state == JobState.QUEUED) {
                store.update(id) { it.copy(state = JobState.CANCELLED, status = "Download cancelled") }
            } else if (item.state.active) {
                store.update(id) { it.copy(status = "Cancelling…") }
                MediaEngine.cancel(id)
            }
        }
    }
}
