package dev.nostafobic.qefto.files

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import dev.nostafobic.qefto.LiveUpdate
import dev.nostafobic.qefto.QeftoActivity
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.R
import dev.nostafobic.qefto.bytesLine
import dev.nostafobic.qefto.design.TransferMeter
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.paceLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * rc20 (owner: a live progress bar "lacks somewhere else"): copying, moving and compressing phone files ran on the
 * Files screen's own scope, with no progress anywhere, and leaving the screen stopped them halfway. They run here now,
 * on QEFTO's own scope, one at a time in the order asked, and [FileJobService] shows the one going (what, how much,
 * the speed, the bar, Cancel) while it takes more than a moment.
 */
object FileJobs {
    enum class Kind(val going: String, val gone: String) {
        Copy("Copying", "Copied"), Move("Moving", "Moved"), Zip("Compressing", "Compressed"),
        /** 2.0.1 part 2 (owner, item 3: copy, move and delete show their progress): a big folder takes a while. */
        Delete("Deleting", "Deleted"),
    }

    /**
     * The job going now: [count] items into [into] (a folder's name, or the archive's), [done] of [bytes] so far,
     * [finished] of the items done (2.0.1 part 2: the pop-up's "3 / 12").
     */
    data class Running(val kind: Kind, val count: Int, val into: String, val name: String, val done: Long, val bytes: Long, val waiting: Int,
        val finished: Int = 0,
        /** N-407: its card's number, and each item with its size, in the order they go. */
        val id: Long = 0, val items: List<Item> = emptyList())

    /** One file or folder of a job, with everything in it. */
    data class Item(val name: String, val size: Long, val folder: Boolean)

    /** N-407: a job that's over, as its card on Transfers: how far it had got, how it ended and when. */
    data class Past(val job: Running, val outcome: Outcome, val at: Long)
    private val pastState = MutableStateFlow<List<Past>>(emptyList())
    /** The last jobs that are over, newest first; gone with the app, and by [forget]. */
    val past: StateFlow<List<Past>> = pastState.asStateFlow()
    fun forget(ids: Set<Long>) = pastState.update { all -> all.filterNot { it.job.id in ids } }
    private val numbers = java.util.concurrent.atomic.AtomicLong(1)

    /** How a job ended: [ok] of [count] items, the archive for a ZIP, or [stopped] by Cancel. */
    data class Outcome(val kind: Kind, val count: Int, val ok: Int, val into: String, val zip: File? = null, val stopped: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Mutex()
    private val jobs = mutableSetOf<Job>()
    private val state = MutableStateFlow<Running?>(null)
    val running: StateFlow<Running?> = state.asStateFlow()

    /** Copies (or moves, [moving]) [files] into [target]; [done] hears how it went, on the main thread. */
    fun copy(context: Context, files: List<File>, target: File, moving: Boolean, done: (Outcome) -> Unit) {
        val kind = if (moving) Kind.Move else Kind.Copy
        val into = target.name.ifBlank { tr("Internal storage") }
        run(context.applicationContext, kind, files, into, done) { moved ->
            var ok = 0
            for (file in files) {
                state.update { it?.copy(name = file.name) }
                if ((if (moving) PhoneFiles.moveInto(context, file, target, moved) else PhoneFiles.copyInto(context, file, target, moved)) != null) ok++
                state.update { it?.copy(finished = it.finished + 1) }
            }
            Outcome(kind, files.size, ok, into)
        }
    }

    /**
     * 2.0.1 part 2: deletes [files] (folders with everything in them) one file at a time, so it shows how far it is and
     * Cancel stops it between two files (what's gone stays gone); [done] hears how it went, on the main thread.
     */
    fun delete(context: Context, files: List<File>, done: (Outcome) -> Unit) {
        val into = files.firstOrNull()?.parentFile?.name?.ifBlank { null } ?: tr("Internal storage")
        run(context.applicationContext, Kind.Delete, files, into, done) { moved ->
            var ok = 0
            for (file in files) {
                state.update { it?.copy(name = file.name) }
                if (PhoneFiles.deleteCounting(context, file, moved)) ok++
                state.update { it?.copy(finished = it.finished + 1) }
            }
            Outcome(Kind.Delete, files.size, ok, into)
        }
    }

    /** Packs [files] into a ZIP named [name] in [folder]; [done] hears how it went, on the main thread. */
    fun zip(context: Context, files: List<File>, folder: File, name: String, done: (Outcome) -> Unit) {
        val archive = if (name.endsWith(".zip", true)) name else "$name.zip"
        run(context.applicationContext, Kind.Zip, files, archive, done) { moved ->
            state.update { it?.copy(name = files.singleOrNull()?.name ?: tr("{} items", files.size)) }
            val zip = PhoneFiles.zip(context, files, folder, name, moved)
            Outcome(Kind.Zip, files.size, if (zip != null) files.size else 0, archive, zip)
        }
    }

    /** Cancel on the notification: the job going stops (its half-written file is removed) and the waiting ones go. */
    fun cancelAll() { synchronized(jobs) { jobs.toList() }.forEach { it.cancel() } }

    private fun run(context: Context, kind: Kind, files: List<File>, into: String, done: (Outcome) -> Unit,
        work: suspend (moved: (Long) -> Unit) -> Outcome) {
        // Started ATOMIC, inside the lock on [jobs]: one cancelled at once still runs to its first wait and says it stopped.
        synchronized(jobs) {
            val job = scope.launch(start = CoroutineStart.ATOMIC) {
                val me = coroutineContext[Job]
                var mine: Running? = null
                val outcome = try {
                    queue.withLock {
                        val items = files.map { Item(it.name, PhoneFiles.sizeOf(listOf(it)), it.isDirectory) }
                        val started = Running(kind, files.size, into, files.firstOrNull()?.name.orEmpty(), 0, items.sumOf { it.size }, waiting(), id = numbers.getAndIncrement(), items = items)
                        mine = started
                        state.value = started
                        // A job over in a moment shows no notification; a longer one does, until the last one ends.
                        val notice = launch { delay(SHOW_AFTER_MS); FileJobService.start(context) }
                        try { work { n -> state.update { it?.copy(done = it.done + n) } } } finally { notice.cancel(); mine = state.value?.takeIf { it.id == started.id } ?: started }
                    }
                } catch (e: CancellationException) {
                    Outcome(kind, files.size, 0, into, stopped = true)
                } catch (e: Exception) {
                    QeftoLog.w("files", "${kind.going} failed: ${e.javaClass.simpleName}")
                    Outcome(kind, files.size, 0, into)
                } finally {
                    // The next job waiting takes over the notification; after the last one it goes.
                    if (synchronized(jobs) { jobs.none { it !== me && it.isActive } }) state.value = null
                }
                mine?.let { job -> pastState.update { all -> (listOf(Past(job, outcome, System.currentTimeMillis())) + all).take(PAST_KEPT) } }
                // Also after Cancel, so the screen can say it stopped.
                withContext(NonCancellable + Dispatchers.Main) { done(outcome) }
            }
            jobs += job
            job.invokeOnCompletion { synchronized(jobs) { jobs -= job }; state.update { it?.copy(waiting = waiting()) } }
        }
    }

    private fun waiting() = (synchronized(jobs) { jobs.count { it.isActive } } - 1).coerceAtLeast(0)

    private const val PAST_KEPT = 20

    /** How long a job runs before its notification shows. */
    internal const val SHOW_AFTER_MS = 700L
}

/** What the file job notification says (worked out without Android, so it's unit-tested). */
internal data class FileJobNotice(val title: String, val text: String, val sub: String?, val percent: Int?)

/** "Copying 3 items to Download", the item going and "1.2 GB / 3.4 GB", the speed and time left, and the bar. */
internal fun fileJobNotice(job: FileJobs.Running, rate: Float?): FileJobNotice {
    val one = job.count == 1
    val title = when (job.kind) {
        FileJobs.Kind.Copy -> if (one) tr("Copying an item to {}", job.into) else tr("Copying {} items to {}", job.count, job.into)
        FileJobs.Kind.Move -> if (one) tr("Moving an item to {}", job.into) else tr("Moving {} items to {}", job.count, job.into)
        FileJobs.Kind.Zip -> if (one) tr("Compressing an item into {}", job.into) else tr("Compressing {} items into {}", job.count, job.into)
        FileJobs.Kind.Delete -> if (one) tr("Deleting an item") else tr("Deleting {} items", job.count)
    }
    val text = listOfNotNull(job.name.ifBlank { null }, bytesLine(job.done, job.bytes), if (job.waiting > 0) tr("{} more waiting", job.waiting) else null)
        .joinToString(" · ")
    val percent = if (job.bytes > 0) (job.done * 100 / job.bytes).toInt().coerceIn(0, 100) else null
    return FileJobNotice(title, text, paceLine(rate, job.done, job.bytes), percent)
}

/** Keeps a file job going while QEFTO is in the background, with its notification; it stops when none is left. */
class FileJobService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var follow: Job? = null
    /** 376 (N-382): the newest start handed over, the only one this stops for (see CloudService). */
    private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        if (intent?.action == CANCEL) {
            FileJobs.cancelAll()
            if (follow?.isActive != true) stopSelf(startId)
            return START_NOT_STICKY
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Copying and moving files"), NotificationManager.IMPORTANCE_LOW))
        // Into the foreground first, always: a service started for it that stops without has QEFTO closed by Android.
        val first = FileJobs.running.value
        val notice = first?.let { fileJobNotice(it, null) } ?: FileJobNotice(tr("Working on your files"), "", null, null)
        runCatching { startForeground(ID, notification(notice), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
            .onFailure { stopSelf(startId); return START_NOT_STICKY }
        // The job was over before the service started.
        if (first == null && follow?.isActive != true) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(startId); return START_NOT_STICKY }
        if (follow?.isActive == true) return START_NOT_STICKY
        follow = scope.launch {
            val meter = TransferMeter()
            var shown = ""
            while (true) {
                val job = FileJobs.running.value ?: break
                meter.add(SystemClock.elapsedRealtime(), job.done)
                val notice = fileJobNotice(job, meter.rate)
                // About once a second (Android drops quicker updates).
                if (notice.toString() != shown) { shown = notice.toString(); manager.notify(ID, notification(notice)) }
                delay(1_000)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(lastStart)
        }
        return START_NOT_STICKY
    }

    private fun notification(notice: FileJobNotice): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, ID, Intent(this, QeftoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
        val cancel = PendingIntent.getService(this, ID + 1, Intent(this, FileJobService::class.java).setAction(CANCEL), flags)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_folder)
            .setContentTitle(notice.title).setContentText(notice.text)
            .setContentIntent(open).setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setProgress(100, notice.percent ?: 0, notice.percent == null)
            // The files' names stay off the lock screen.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_folder).setContentTitle(tr("Working on your files")).build())
            .addAction(Notification.Action.Builder(null, tr("Cancel"), cancel).build())
        notice.sub?.let { builder.setSubText(it) }
        LiveUpdate.promote(builder, notice.percent?.let { "$it%" })
        return builder.build()
    }

    /** Android's limit for this kind of service (6 hours a day in the background): it goes, or Android closes Qefto. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf(lastStart)

    override fun onDestroy() { scope.coroutineContext[Job]?.cancel(); super.onDestroy() }

    companion object {
        private const val CHANNEL = "qefto_files"
        private const val ID = 797
        private const val CANCEL = "dev.nostafobic.qefto.files.CANCEL"

        fun start(context: Context) { runCatching { ContextCompat.startForegroundService(context, Intent(context, FileJobService::class.java)) } }
    }
}
