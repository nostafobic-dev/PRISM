package dev.nostafobic.qefto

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
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.momentText
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.timeText
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.weekdayText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** "Download later" and "Wi-Fi only": when a queued job may start, and waking the app to run it. */
object DownloadScheduler {
    enum class When(private val called: String) {
        Now(msg("Now")), Hour(msg("In 1 hour")), Night(msg("Tonight, 1 AM")), Morning(msg("Tomorrow, 6 AM")), Custom(msg("Pick a time…"));

        val label: String get() = tr(called)
    }

    /**
     * beta97 (owner: "add a custom scheduler option … set when to download the video … in between 72 hours"): the
     * latest a download can be set for, from now.
     */
    const val CUSTOM_MAX_MS = 72 * 3_600_000L

    /** Whether [at] can be a download's start: a little after [now], and no more than 72 hours on. */
    fun customAllowed(at: Long, now: Long = System.currentTimeMillis()) = at > now + 30_000 && at <= now + CUSTOM_MAX_MS

    /** The time [day] days on from [now]'s day, at [hour] (0–23) and [minute]. */
    fun at(day: Int, hour: Int, minute: Int, now: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
        timeInMillis = now; add(Calendar.DAY_OF_YEAR, day)
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** How many days on from [now]'s day [at] is (0 today, 1 tomorrow…). */
    fun dayOf(at: Long, now: Long = System.currentTimeMillis()): Int {
        val a = Calendar.getInstance().apply { timeInMillis = at }
        val n = Calendar.getInstance().apply { timeInMillis = now }
        var days = 0
        while (n.get(Calendar.YEAR) < a.get(Calendar.YEAR) || n.get(Calendar.DAY_OF_YEAR) < a.get(Calendar.DAY_OF_YEAR)) { n.add(Calendar.DAY_OF_YEAR, 1); days++; if (days > 10) break }
        return days
    }

    /** "Today", "Tomorrow" or the weekday ("Wed") of the day [day] days on from [now]. */
    fun dayName(day: Int, now: Long = System.currentTimeMillis()): String = when (day) {
        0 -> tr("Today")
        1 -> tr("Tomorrow")
        else -> weekdayText(at(day, 12, 0, now))
    }

    /** "Tomorrow, 2:35 AM". */
    fun customLabel(at: Long, now: Long = System.currentTimeMillis()): String =
        "${dayName(dayOf(at, now), now)}, ${timeText(at)}"

    /** "in 17 h 20 min". */
    fun fromNow(at: Long, now: Long = System.currentTimeMillis()): String {
        val minutes = ((at - now + 59_999) / 60_000).coerceAtLeast(0)
        return when {
            minutes < 60 -> tr("in {} min", minutes)
            minutes % 60 == 0L -> tr("in {} h", minutes / 60)
            else -> tr("in {} h {} min", minutes / 60, minutes % 60)
        }
    }

    /** Start time for [choice], from [now] (local time). */
    fun startTime(choice: When, now: Long = System.currentTimeMillis(), custom: Long = 0): Long = when (choice) {
        When.Now -> 0
        // A time that passed while the screen was open: now.
        When.Custom -> if (custom > now) custom else 0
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

    /** What [plan] waits for, as its job's status: kept in English. */
    fun waitingText(plan: DownloadPlan): String = buildList {
        if (plan.notBefore > System.currentTimeMillis()) add(STARTS + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(plan.notBefore))
        if (plan.wifiOnly) add(msg("Wi-Fi only"))
    }.joinToString(" · ").ifBlank { msg("Waiting for a download slot") }

    /** [waitingText] of [plan] (or the one its job was given, [status]) in the chosen language, its date too. */
    fun waitingShown(plan: DownloadPlan, status: String = waitingText(plan)): String {
        if (QeftoLang.current == Lang.English) return status
        return status.split(" · ").joinToString(" · ") { if (it.startsWith(STARTS)) tr("Starts {}", momentText(plan.notBefore)) else told(it) }
    }

    fun unmetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Asks WorkManager to wake QEFTO when the next waiting job can start (time and/or Wi-Fi). */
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

    private const val STARTS = "Starts "
    private const val WORK = "qefto-scheduled-downloads"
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
