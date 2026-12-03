package dev.nostafobic.prism

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** "Download later" and "Wi-Fi only": when a queued job may start, and waking the app to run it. */
object DownloadScheduler {
    enum class When(val label: String) { Now("Now"), Hour("In 1 hour"), Night("Tonight, 1 AM"), Morning("Tomorrow, 6 AM") }

    /** Start time for [choice], from [now] (local time). */
    fun startTime(choice: When, now: Long = System.currentTimeMillis()): Long = when (choice) {
        When.Now -> 0
        When.Hour -> now + 3_600_000
        When.Night, When.Morning -> Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, if (choice == When.Night) 1 else 6); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
    }

    /** True when [job] may start now. */
    fun ready(job: DownloadJob, now: Long, unmetered: Boolean) =
        job.state == JobState.QUEUED && job.plan.notBefore <= now && (!job.plan.wifiOnly || unmetered)

    fun waitingText(plan: DownloadPlan): String = buildList {
        if (plan.notBefore > System.currentTimeMillis()) add("Starts ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(plan.notBefore)}")
        if (plan.wifiOnly) add("Wi-Fi only")
    }.joinToString(" · ").ifBlank { "Waiting for a download slot" }

    fun unmetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Asks WorkManager to wake PRISM when the next waiting job can start (time and/or Wi-Fi). */
    fun schedule(context: Context) {
        val now = System.currentTimeMillis()
        val waiting = GrabStore.get(context).downloads.value.filter { it.state == JobState.QUEUED && it.plan.scheduled }
        val work = WorkManager.getInstance(context)
        if (waiting.isEmpty()) { work.cancelUniqueWork(WORK); return }
        val next = waiting.minOf { it.plan.notBefore }
        val wifi = waiting.filter { it.plan.notBefore <= next + 60_000 }.all { it.plan.wifiOnly }
        val request = OneTimeWorkRequestBuilder<ScheduledDownloadWorker>()
            .setInitialDelay((next - now).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifi) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    private const val WORK = "prism-scheduled-downloads"
}

/** Runs scheduled downloads in the foreground once their time (and Wi-Fi) arrives. */
class ScheduledDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = GrabStore.get(applicationContext)
        runCatching { setForeground(getForegroundInfo()) }
        while (true) {
            val unmetered = DownloadScheduler.unmetered(applicationContext)
            val job = store.downloads.value.lastOrNull { DownloadScheduler.ready(it, System.currentTimeMillis(), unmetered) } ?: break
            runCatching { setForeground(info(job.plan.title.ifBlank { "Scheduled download" })) }
            withContext(Dispatchers.IO) { MediaEngine.download(applicationContext, job, store) }
        }
        DownloadScheduler.schedule(applicationContext)
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info("Starting scheduled downloads")

    private fun info(text: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Scheduled downloads", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(applicationContext, 790, Intent(applicationContext, MainActivity::class.java).putExtra("queue", true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(applicationContext, CHANNEL).setSmallIcon(R.drawable.ic_download)
            .setContentTitle("PRISM scheduled download").setContentText(text).setContentIntent(open).setOngoing(true).build()
        return ForegroundInfo(791, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private companion object { const val CHANNEL = "prism_scheduled" }
}
