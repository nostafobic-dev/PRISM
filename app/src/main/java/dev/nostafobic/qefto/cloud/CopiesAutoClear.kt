package dev.nostafobic.qefto.cloud

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.nostafobic.qefto.QeftoLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 2.0.1 (owner, item 6: "automatically delete the downloaded copies, 10 minutes after clearing the app from recents"):
 * Android doesn't tell an app that it was cleared from recents, so with this on, the copies of cloud files QEFTO
 * downloaded to show or play (Telegram's cache and opened cloud files; never files saved to the phone) are cleared
 * 10 minutes after QEFTO leaves the screen. Coming back sooner keeps them. Something still uploading or playing keeps
 * its account's copies until it stops. If Android stops QEFTO before the 10 minutes are up, or holds the timer back,
 * they're cleared the next time QEFTO starts, and QEFTO says so. Off by default; while it's off, Telegram's cache is
 * trimmed to [TELEGRAM_CACHE_KEEP] every few hours as before.
 */
object CopiesAutoClear {
    private const val PREFS = "copies-auto-clear"
    private const val ON = "on"
    private const val LEFT_AT = "leftAt"
    private const val NOTICE = "notice"
    private const val WORK = "qefto-copies-clear"
    private const val TRASH = "copies-trash"
    const val AFTER_MINUTES = 10L

    private val noticeState = MutableStateFlow<Long?>(null)

    /** Bytes cleared at a start because the timer couldn't run in the background: the app says so once, then [noticed]. */
    val notice: StateFlow<Long?> = noticeState.asStateFlow()

    private var started = 0
    private val work = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(ON, false)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(ON, on).remove(LEFT_AT).apply()
        if (!on) runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
    }

    /** The time away after which the copies go. */
    internal fun overdue(leftAt: Long, now: Long): Boolean = leftAt > 0 && now - leftAt >= TimeUnit.MINUTES.toMillis(AFTER_MINUTES)

    /**
     * At the process's start (QeftoApplication, before any account opens): copies whose 10 minutes passed while QEFTO
     * was stopped are moved aside at once, so Telegram starts on an empty cache, and deleted in the background.
     */
    fun install(app: Application) {
        val prefs = prefs(app)
        noticeState.value = prefs.getLong(NOTICE, 0).takeIf { it > 0 }
        val leftAt = prefs.getLong(LEFT_AT, 0)
        if (leftAt > 0 && enabled(app) && overdue(leftAt, System.currentTimeMillis())) {
            prefs.edit().remove(LEFT_AT).apply()
            val aside = CloudAccounts.all(app).flatMap { id -> moveAside(app, AccountPlace(id), tdlib = true) }
            QeftoLog.i("storage", "Qefto was stopped before its downloaded copies were cleared; clearing them now")
            Thread({ val freed = aside.sumOf(::sizeOf); deleteTrash(app); tell(app, freed) }, "copies-clear").apply { priority = Thread.MIN_PRIORITY }.start()
        } else Thread({ deleteTrash(app) }, "copies-trash").apply { priority = Thread.MIN_PRIORITY }.start()
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { if (started++ == 0) back(app) }
            override fun onActivityStopped(activity: Activity) { if (--started == 0 && !activity.isChangingConfigurations) left(app) }
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** QEFTO left the screen: the copies go in 10 minutes, unless it comes back first. */
    internal fun left(context: Context) {
        if (!enabled(context)) return
        prefs(context).edit().putLong(LEFT_AT, System.currentTimeMillis()).apply()
        schedule(context, AFTER_MINUTES)
    }

    /** QEFTO is on screen again: the timer stops; if its time passed without it running, the copies go now. */
    internal fun back(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
        val leftAt = prefs(context).getLong(LEFT_AT, 0)
        if (leftAt <= 0) return
        prefs(context).edit().remove(LEFT_AT).apply()
        if (!enabled(context) || !overdue(leftAt, System.currentTimeMillis())) return
        QeftoLog.i("storage", "The downloaded copies' timer didn't run in the background; clearing them now")
        work.launch { tell(context, clear(context).first) }
    }

    private fun schedule(context: Context, minutes: Long) {
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<CopiesClearWorker>().setInitialDelay(minutes, TimeUnit.MINUTES).build())
        }
    }

    /** The timer ran: clears every account's copies; one still uploading or playing keeps its own for another round. */
    internal suspend fun timerRan(context: Context) {
        if (!enabled(context) || prefs(context).getLong(LEFT_AT, 0) <= 0 || started > 0) return
        val (freed, waiting) = clear(context)
        QeftoLog.i("storage", "Downloaded copies cleared after Qefto left the screen: ${dev.nostafobic.qefto.StorageTidy.size(freed)}" +
            if (waiting) " (an account still busy keeps its own for now)" else "")
        if (waiting) schedule(context, AFTER_MINUTES) else prefs(context).edit().remove(LEFT_AT).apply()
    }

    /**
     * Clears each account's opened cloud files and Telegram's cache: through Telegram where its account is open (and
     * not while it uploads or plays), else straight from the folder, which no Telegram is using then. Returns the
     * bytes cleared, and whether a busy account kept its copies.
     */
    internal suspend fun clear(context: Context): Pair<Long, Boolean> {
        var freed = 0L
        var waiting = false
        val live = Cloud.live().associateBy { it.accountId }
        for (id in CloudAccounts.all(context)) {
            val place = AccountPlace(id)
            val cloud = live[id]
            if (cloud == null) {
                freed += withContext(Dispatchers.IO) { moveAside(context, place, tdlib = true).sumOf(::sizeOf) }
                continue
            }
            val before = withContext(Dispatchers.IO) { sizeOf(place.cache(context, AccountPlace.OPENED)) + sizeOf(place.cache(context, "tdlib")) }
            val tdlib = cloud.telegram
            if (cloud.copiesBusy()) { waiting = true; continue }
            withContext(Dispatchers.IO) { moveAside(context, place, tdlib = false) }
            // An account asleep (or not signed in) keeps its Telegram cache until it opens again: its folder may be in use soon.
            if (tdlib != null) runCatching { tdlib.trimCache(0, 0, 0) }.onFailure { QeftoLog.w("storage", "Telegram's cache couldn't be cleared: ${it.javaClass.simpleName}") }
            freed += (before - withContext(Dispatchers.IO) { sizeOf(place.cache(context, AccountPlace.OPENED)) + sizeOf(place.cache(context, "tdlib")) }).coerceAtLeast(0)
        }
        withContext(Dispatchers.IO) { deleteTrash(context) }
        return freed to waiting
    }

    /** Moves the account's opened files (and with [tdlib], Telegram's cache folder) into the trash, to delete. */
    private fun moveAside(context: Context, place: AccountPlace, tdlib: Boolean): List<File> {
        val trash = File(context.cacheDir, TRASH).apply { mkdirs() }
        return listOfNotNull(AccountPlace.OPENED, if (tdlib) "tdlib" else null).mapNotNull { base ->
            val folder = place.cache(context, base)
            if (!folder.exists()) return@mapNotNull null
            val aside = File(trash, "${place.name(base)}-${System.nanoTime()}")
            if (folder.renameTo(aside)) aside else { folder.listFiles()?.forEach { it.deleteRecursively() }; null }
        }
    }

    private fun deleteTrash(context: Context) { File(context.cacheDir, TRASH).takeIf { it.exists() }?.deleteRecursively() }

    private fun sizeOf(file: File): Long = if (!file.exists()) 0 else file.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun tell(context: Context, freed: Long) {
        prefs(context).edit().putLong(NOTICE, freed.coerceAtLeast(1)).apply()
        noticeState.value = freed.coerceAtLeast(1)
    }

    /** The app showed [notice]. */
    fun noticed(context: Context) {
        prefs(context).edit().remove(NOTICE).apply()
        noticeState.value = null
    }
}

/** Uploads, downloads or playback still using this account's copies. */
internal fun Cloud.copiesBusy(): Boolean =
    transferState.value.any { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running } ||
        synchronized(readers) { readers.values.any { it.users.get() > 0 } }

/** [CopiesAutoClear]'s 10-minute timer. */
class CopiesClearWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { CopiesAutoClear.timerRan(applicationContext) }
            .onFailure { QeftoLog.w("storage", "Clearing the downloaded copies failed: ${it.javaClass.simpleName}") }
        return Result.success()
    }
}
