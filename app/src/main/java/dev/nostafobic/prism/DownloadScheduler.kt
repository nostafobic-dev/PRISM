package dev.nostafobic.prism

import android.content.Context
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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

/** Runs scheduled downloads in the foreground once their time (and Wi-Fi) arrives, with the same live notification. */
class ScheduledDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val store by lazy { GrabStore.get(applicationContext) }

    override suspend fun doWork(): Result = coroutineScope {
        DownloadNotifications.channels(applicationContext)
        runCatching { setForeground(getForegroundInfo()) }
        val watcher = launch { DownloadNotifications.follow(store) { runCatching { setForeground(info(it)) } } }
        val ran = linkedSetOf<String>()
        while (true) {
            val unmetered = DownloadScheduler.unmetered(applicationContext)
            val job = store.downloads.value.lastOrNull { DownloadScheduler.ready(it, System.currentTimeMillis(), unmetered) } ?: break
            ran += job.id
            withContext(Dispatchers.IO) { MediaEngine.download(applicationContext, job, store) }
        }
        watcher.cancel()
        DownloadScheduler.schedule(applicationContext)
        DownloadNotifications.result(applicationContext, store.downloads.value.filter { it.id in ran })
        Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(DownloadNotice.of(store.downloads.value))

    private fun info(notice: DownloadNotice) =
        ForegroundInfo(791, DownloadNotifications.live(applicationContext, notice), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
}
