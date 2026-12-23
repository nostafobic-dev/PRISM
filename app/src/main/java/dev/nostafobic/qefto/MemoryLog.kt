package dev.nostafobic.qefto

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Debug
import java.util.Locale
import kotlin.concurrent.thread

/**
 * The checkup's part 1 (N-365): Qefto's memory in its own log (You → Troubleshooting log), so a slow phone's numbers can
 * be compared before and after a change: how much Qefto takes and of what kind, what its pictures keep, how much the
 * phone has left, and whether Android closed Qefto last time for want of memory. Sizes only; nothing leaves the phone
 * unless the user shares the log.
 */
internal object MemoryLog {
    private const val TAG = "memory"
    /** The least time between two measurements that nothing asked for by name: each takes the phone a moment. */
    private const val EVERY_MS = 60_000L
    @Volatile private var last = 0L

    /** At start: how Qefto ended before, then its memory once the first screen has settled. */
    fun start(context: Context) {
        if (!QeftoLog.enabled) return
        val app = context.applicationContext
        thread(name = "memory-log", isDaemon = true, priority = Thread.MIN_PRIORITY) {
            runCatching { lastEnds(app).forEach { QeftoLog.i(TAG, it) } }
            Thread.sleep(10_000)
            measure(app, "10 s after the start")
        }
    }

    /** Writes [why] and Qefto's memory now, at most once a minute. */
    fun note(context: Context, why: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!QeftoLog.enabled || (last != 0L && now - last < EVERY_MS)) return
        last = now
        val app = context.applicationContext
        // What the pictures keep is read before they're let go.
        val pictures = PictureMemory.describe()
        thread(name = "memory-log", isDaemon = true, priority = Thread.MIN_PRIORITY) { measure(app, why, pictures) }
    }

    private fun measure(context: Context, why: String, pictures: String = PictureMemory.describe()) {
        runCatching { QeftoLog.i(TAG, "$why · ${describe(context, pictures)}") }
    }

    /** "Qefto 212 MB (Java 40, native 90, graphics 35, code 30, other 17) · heap 38 of 256 MB · pictures: … · phone …". */
    fun describe(context: Context, pictures: String = PictureMemory.describe()): String {
        val info = Debug.MemoryInfo().also(Debug::getMemoryInfo)
        fun mb(name: String) = (info.getMemoryStat("summary.$name")?.toLongOrNull() ?: 0) / 1024
        val runtime = Runtime.getRuntime()
        val phone = ActivityManager.MemoryInfo().also { m -> context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(m) }
        return "Qefto ${mb("total-pss")} MB (Java ${mb("java-heap")}, native ${mb("native-heap")}, graphics ${mb("graphics")}, code ${mb("code")}, " +
            "other ${mb("private-other") + mb("system") + mb("stack")}) · heap ${(runtime.totalMemory() - runtime.freeMemory()) shr 20} of ${runtime.maxMemory() shr 20} MB · " +
            "pictures (MB): $pictures · phone ${phone.availMem shr 20} of ${phone.totalMem shr 20} MB free${if (phone.lowMemory) ", low" else ""}"
    }

    /** The last few times Android ended Qefto, newest first: why, and how much it held. */
    private fun lastEnds(context: Context): List<String> =
        context.getSystemService(ActivityManager::class.java)?.getHistoricalProcessExitReasons(context.packageName, 0, 3).orEmpty().map { e ->
            val at = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(java.util.Date(e.timestamp))
            "Ended before ($at): ${reason(e.reason)}" + (if (e.reason == ApplicationExitInfo.REASON_SIGNALED) " ${e.status}" else "") +
                " · ${place(e.importance)}" + (e.description?.take(80)?.let { " · $it" } ?: "") +
                (if (e.pss > 0) " · held ${e.pss / 1024} MB" else "")
        }

    /** 376: with the hub on or files moving (a foreground service) it read "on screen", though another app was. */
    fun place(importance: Int) = when {
        importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND -> "on screen"
        importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE -> "in the background, at work"
        importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE -> "partly on screen"
        else -> "in the background"
    }

    fun reason(code: Int): String = when (code) {
        ApplicationExitInfo.REASON_LOW_MEMORY -> "the phone was out of memory"
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE -> "a crash"
        ApplicationExitInfo.REASON_ANR -> "it stopped answering"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "it used too much"
        ApplicationExitInfo.REASON_USER_REQUESTED, ApplicationExitInfo.REASON_USER_STOPPED -> "closed by the user or an update"
        ApplicationExitInfo.REASON_SIGNALED -> "stopped by Android, signal"
        ApplicationExitInfo.REASON_EXIT_SELF -> "it closed itself"
        else -> "reason $code"
    }
}
