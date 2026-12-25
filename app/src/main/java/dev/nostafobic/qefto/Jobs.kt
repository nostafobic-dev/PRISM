package dev.nostafobic.qefto

import android.content.Context
import androidx.annotation.DrawableRes
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.stopOne
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.FileJobs
import dev.nostafobic.qefto.files.fileJobNotice
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/*
 * 2.0.1 part 2 (owner, item 3: "a compact icon at the top for every job you wait on … merged with the receive ring";
 * "all sides"): every piece of work QEFTO runs that someone may wait on, as one list, whichever side it belongs to:
 *  - Hub: files going to other devices, files coming in;
 *  - Files: copying, moving, compressing and deleting phone files ([FileJobs]);
 *  - Media: downloads;
 *  - Cloud: uploads, downloads, moves between the cloud and the Safe or accounts, folder backups, and deleting many
 *    items at once (slow on purpose: Telegram limits how fast messages go).
 * The top bar's mark ([JobsMark], JobsMark.kt) shows them; its window cancels them; a job the user starts shows a
 * pop-up first ([JobPopup]). Each source keeps its own state, notification and page; this only reads them.
 */

/** What a job does, and the icon that says it. */
internal enum class JobKind(@param:DrawableRes val icon: Int) {
    Send(R.drawable.ic_upload), Receive(R.drawable.ic_download), Download(R.drawable.ic_download), Upload(R.drawable.ic_cloud_upload),
    CloudDownload(R.drawable.ic_download), Backup(R.drawable.ic_backup), Copy(R.drawable.ic_copy), Move(R.drawable.ic_move),
    Zip(R.drawable.ic_archive), Delete(R.drawable.ic_trash)
}

/** How a job is stopped: a value, so two lists of jobs compare by what they show ([Jobs.stop] does it). */
internal sealed interface JobStop {
    /** The file job going now and those waiting behind it (as the notification's Cancel). */
    data object Files : JobStop
    data class Downloads(val ids: List<String>) : JobStop
    data class CloudRows(val account: String, val ids: List<String>) : JobStop
    /** This backup pass (backup stays on). */
    data object Backup : JobStop
    data object Sending : JobStop
    data class Receiving(val ids: List<String>) : JobStop
    /** A job started through [Jobs.track]. */
    data class Tracked(val key: String) : JobStop
}

/**
 * One job: [done] of [total] items (files, videos, items picked), [progress] 0…1 (by bytes where they're known; null
 * when nothing says how far it is), [home] the page a tap on it opens ([listed]: that page shows its progress in full,
 * so no pop-up is needed there), [announce] when the user started it (it gets the pop-up), [stop] how to cancel it
 * (what's done stays done).
 */
internal data class WorkJob(
    val key: String,
    val kind: JobKind,
    val title: String,
    val detail: String,
    val done: Int,
    val total: Int,
    val progress: Float?,
    val home: Destination?,
    val announce: Boolean,
    val stop: JobStop?,
    val listed: Boolean = true,
) {
    /** "3 / 12", or null for a single item. */
    val count: String? get() = if (total > 1) "${done.coerceAtMost(total)} / $total" else null
    val percent: Int? get() = progress?.let { (it.coerceIn(0f, 1f) * 100).toInt() }
}

/** How far all of [jobs] are, together (each counts the same). */
internal fun overallProgress(jobs: List<WorkJob>): Float =
    if (jobs.isEmpty()) 0f else jobs.sumOf { (it.progress ?: 0f).coerceIn(0f, 1f).toDouble() }.toFloat() / jobs.size

/**
 * Counts a group's items over one run: every id seen waiting or running since the group was last idle. The sources
 * only list what's still going (or keep finished rows for other reasons), so "3 of 12" needs this memory. Not
 * thread-safe: one per collecting flow, used from its combine.
 */
internal class JobRuns {
    private val seen = HashMap<String, LinkedHashSet<String>>()
    private val touched = HashSet<String>()

    /** [active] ids of [group] now; returns (finished, all) for this run. An idle group's run ends. */
    fun count(group: String, active: Collection<String>): Pair<Int, Int> {
        touched += group
        if (active.isEmpty()) { seen.remove(group); return 0 to 0 }
        val all = seen.getOrPut(group) { LinkedHashSet() }
        all += active
        return (all.size - active.toSet().size) to all.size
    }

    /** One look at every source: a group none of them counted in it is idle, so its run ends. */
    fun <T> look(block: () -> T): T {
        touched.clear()
        return block().also { seen.keys.retainAll(touched) }
    }
}

/** A plural for job titles: "1 file", "3 files". */
private fun files(n: Int) = if (n == 1) tr("1 file") else tr("{} files", n)

// ---------------------------------------------------------------------------------------------------------------------
// The sources, as pure functions (tested without Android)
// ---------------------------------------------------------------------------------------------------------------------

/** Files going to other devices, and coming in (accepted ones: those still asking wait for an answer, not a job). */
internal fun hubJobs(outgoing: List<Sharing.Outgoing>, incoming: List<Sharing.Incoming>, runs: JobRuns): List<WorkJob> {
    val out = ArrayList<WorkJob>(2)
    val sending = outgoing.filter { it.phase.active }
    val (sent, sendAll) = runs.count("hub-send", sending.map { "o${it.key}" })
    if (sending.isNotEmpty()) {
        val to = sending.map { it.to.name }.distinct().singleOrNull()
        val now = sending.firstOrNull { it.phase == Sharing.Phase.Sending || it.phase == Sharing.Phase.Delivering } ?: sending.first()
        out += WorkJob("hub-send", JobKind.Send, files(sendAll).let { if (to == null) tr("Sending {}", it) else tr("Sending {} to {}", it, to) }, now.name,
            sent, sendAll, (sent + sending.sumOf { it.share.toDouble() }.toFloat()) / sendAll.coerceAtLeast(1),
            Destination.HubShare, announce = true, stop = JobStop.Sending)
    }
    val receiving = incoming.filter { it.phase == Sharing.InPhase.Receiving || it.phase == Sharing.InPhase.Saving }
    val (got, getAll) = runs.count("hub-receive", receiving.map { "i${it.id}" })
    if (receiving.isNotEmpty()) {
        val from = receiving.map { it.fromName }.distinct().singleOrNull()
        out += WorkJob("hub-receive", JobKind.Receive, files(getAll).let { if (from == null) tr("Receiving {}", it) else tr("Receiving {} from {}", it, from) },
            receiving.first().name, got, getAll,
            (got + receiving.sumOf { (if (it.phase == Sharing.InPhase.Saving) 1f else it.progress).toDouble() }.toFloat()) / getAll.coerceAtLeast(1),
            Destination.HubShare, announce = false, stop = JobStop.Receiving(receiving.map { it.id }))
    }
    return out
}

/**
 * 2.1.0 rc3 list, item 17 (owner: hub sends and receives show on the hub mark only; Q11: no pop-up for them): what the
 * jobs mark, its window and its pop-up show: every job but files going between devices, which the hub mark already
 * shows ("Sending 45%") and its window lists ([HubWindow]).
 */
internal fun markedJobs(all: List<WorkJob>): List<WorkJob> = all.filterNot { it.kind == JobKind.Send || it.kind == JobKind.Receive }

/** The phone-file job going now (copy, move, ZIP or delete), with how many wait behind it. */
internal fun fileJob(running: FileJobs.Running?): WorkJob? {
    running ?: return null
    val kind = when (running.kind) {
        FileJobs.Kind.Copy -> JobKind.Copy
        FileJobs.Kind.Move -> JobKind.Move
        FileJobs.Kind.Zip -> JobKind.Zip
        FileJobs.Kind.Delete -> JobKind.Delete
    }
    val notice = fileJobNotice(running, null)
    val detail = listOfNotNull(running.name.ifBlank { null }, if (running.waiting > 0) tr("{} more waiting", running.waiting) else null).joinToString(" · ")
    val progress = if (running.bytes > 0) (running.done.toFloat() / running.bytes).coerceIn(0f, 1f)
        else running.finished.toFloat() / running.count.coerceAtLeast(1)
    return WorkJob("files", kind, notice.title, detail, running.finished, running.count, progress, Destination.Files, announce = true,
        stop = JobStop.Files, listed = false)
}

/** Downloads (and their conversions) as one job: a playlist is one thing to wait on. */
internal fun downloadJob(list: List<DownloadJob>, runs: JobRuns): WorkJob? {
    val active = list.filter { it.state.active }
    val (finished, all) = runs.count("downloads", active.map { it.id })
    if (active.isEmpty()) return null
    val now = active.firstOrNull { it.state != JobState.QUEUED } ?: active.first()
    val title = if (all == 1) now.plan.title.ifBlank { tr("Downloading") } else tr("Downloading {} items", all)
    val detail = if (all == 1) listOfNotNull(now.state.label, bytesLine(now.done, now.size), now.speed.ifBlank { null }?.let(::num)).joinToString(" · ")
        else now.plan.title
    val progress = (finished + active.sumOf { (it.percent / 100f).coerceIn(0f, 1f).toDouble() }.toFloat()) / all.coerceAtLeast(1)
    return WorkJob("downloads", JobKind.Download, title, detail, finished, all, progress, Destination.Queue, announce = true,
        stop = JobStop.Downloads(active.map { it.id }))
}

/**
 * The cloud's transfers, one job per account and kind of work: uploads, downloads, moves (to the Safe, the cloud or
 * another account) and the folder backup ([pass]: where the backup pass is). [handle] names an account when there
 * are several ("@name"), else null.
 */
internal fun cloudJobs(rows: List<Pair<String, CloudTransfer>>, pass: CameraBackup.Pass?, runs: JobRuns, handle: (String) -> String?): List<WorkJob> {
    val out = ArrayList<WorkJob>()
    val active = rows.filter { (_, t) -> t.state == CloudTransfer.State.Waiting || t.state == CloudTransfer.State.Running }
    val backups = active.filter { it.second.backup }
    if (pass != null || backups.isNotEmpty()) {
        val row = backups.firstOrNull { it.second.state == CloudTransfer.State.Running }?.second
        val title = if (pass == null || pass.count <= 1) tr("Backing up your folders") else tr("Backing up {} files", pass.count)
        val done = pass?.let { (it.before + (row?.done ?: 0L).coerceIn(0, it.size)).coerceAtMost(it.bytes) } ?: 0L
        val progress = when {
            pass == null -> null
            pass.bytes > 0 -> done.toFloat() / pass.bytes
            else -> pass.index.toFloat() / pass.count.coerceAtLeast(1)
        }
        out += WorkJob("cloud-backup", JobKind.Backup, title, pass?.name ?: row?.name ?: tr("Looking for new files"),
            pass?.index ?: 0, pass?.count ?: 0, progress, Destination.CloudBackup, announce = false, stop = JobStop.Backup)
    }
    val groups = active.filterNot { it.second.backup }.groupBy { (account, t) ->
        account + "|" + when {
            t.moveTo.isNotEmpty() -> "move:" + t.moveTo + ":" + t.toAccount
            t.upload -> "up"
            else -> "down"
        }
    }
    for ((group, list) in groups) {
        val (account, what) = group.split('|', limit = 2)
        val (finished, all) = runs.count("cloud:$group", list.map { it.second.id })
        val first = list.first().second
        val now = list.firstOrNull { it.second.state == CloudTransfer.State.Running }?.second ?: first
        val kind = when {
            what.startsWith("move:") -> JobKind.Move
            first.upload -> JobKind.Upload
            else -> JobKind.CloudDownload
        }
        val n = files(all)
        val where = handle(account)?.let { " · $it" }.orEmpty()
        val title = when (kind) {
            JobKind.Move -> when {
                first.toAccount.isNotEmpty() -> tr("Moving {} to another account", n)
                first.moveTo == CloudTransfer.TO_SAFE -> tr("Moving {} to the Safe", n)
                else -> tr("Moving {} to the cloud", n)
            }
            JobKind.Upload -> tr("Uploading {}", n)
            else -> tr("Downloading {} from the cloud", n)
        }
        val progress = (finished + list.sumOf { (it.second.fraction ?: 0f).toDouble() }.toFloat()) / all.coerceAtLeast(1)
        out += WorkJob("cloud:$group", kind, title, now.name + where, finished, all, progress, Destination.CloudBackup,
            announce = kind != JobKind.CloudDownload, stop = JobStop.CloudRows(account, list.map { it.second.id }))
    }
    return out
}

// ---------------------------------------------------------------------------------------------------------------------
// The list
// ---------------------------------------------------------------------------------------------------------------------

internal object Jobs {
    private val tracked = MutableStateFlow<Map<String, WorkJob>>(emptyMap())
    private val cancels = ConcurrentHashMap<String, () -> Unit>()
    private val next = AtomicLong(1)

    /**
     * Work that no other list holds (deleting many cloud items), shown while it runs: [total] items, [cancel] stops
     * what's left. Call [Tracker.step] as items go and [Tracker.end] when it's over (also after a cancel).
     */
    fun track(kind: JobKind, title: String, total: Int, home: Destination? = null, announce: Boolean = true, cancel: () -> Unit): Tracker {
        val key = "track:" + next.getAndIncrement()
        cancels[key] = cancel
        tracked.update { it + (key to WorkJob(key, kind, title, "", 0, total, 0f, home, announce, JobStop.Tracked(key), listed = false)) }
        return Tracker(key)
    }

    class Tracker internal constructor(private val key: String) {
        fun step(done: Int, detail: String = "") = tracked.update { all ->
            val job = all[key] ?: return@update all
            all + (key to job.copy(done = done, detail = detail.ifBlank { job.detail }, progress = done.toFloat() / job.total.coerceAtLeast(1)))
        }
        fun end() { cancels.remove(key); tracked.update { it - key } }
    }

    /** For tests. */
    internal val trackedNow: StateFlow<Map<String, WorkJob>> get() = tracked.asStateFlow()

    /** Every job running now, in the order they started. */
    fun all(context: Context, downloads: StateFlow<List<DownloadJob>>): Flow<List<WorkJob>> {
        val runs = JobRuns()
        val order = LinkedHashMap<String, Long>()
        var tick = 0L
        val hub = combine(Sharing.outgoing, Sharing.incoming) { o, i -> o to i }
        val cloud = combine(Cloud.ownedTransfers(context), CameraBackup.pass) { rows, pass -> rows to pass }
        return combine(hub, FileJobs.running, downloads, cloud, tracked) { (outgoing, incoming), files, media, (rows, pass), pushed ->
            val byId = HashMap<String, Cloud>()
            // 374: the finished ones, thousands after a long backup, are passed over once.
            val going = ArrayList<Pair<String, CloudTransfer>>()
            for ((c, t) in rows) {
                byId[c.accountId] = c
                if (t.state == CloudTransfer.State.Waiting || t.state == CloudTransfer.State.Running) going += c.accountId to t
            }
            val many = byId.size > 1
            val list = runs.look {
                hubJobs(outgoing, incoming, runs) + listOfNotNull(fileJob(files), downloadJob(media, runs)) +
                    cloudJobs(going, pass, runs) { id -> if (many) byId[id]?.profile?.value?.handle else null } +
                    pushed.values
            }
            order.keys.retainAll(list.map { it.key }.toSet())
            list.forEach { order.getOrPut(it.key) { tick++ } }
            list.sortedBy { order[it.key] }
        }
    }

    /** Cancels [job]: what's done stays done, the rest stops. */
    fun stop(context: Context, job: WorkJob) {
        when (val how = job.stop ?: return) {
            JobStop.Files -> FileJobs.cancelAll()
            is JobStop.Downloads -> how.ids.forEach { DownloadService.cancelJob(context, it) }
            is JobStop.CloudRows -> Cloud.live().firstOrNull { it.accountId == how.account }?.let { c -> how.ids.forEach(c::stopOne) }
            JobStop.Backup -> CameraBackup.stop(context)
            JobStop.Sending -> Sharing.stop()
            is JobStop.Receiving -> how.ids.forEach(Sharing::stopReceiving)
            is JobStop.Tracked -> cancels[how.key]?.invoke()
        }
    }

    fun stopAll(context: Context, jobs: List<WorkJob>) = jobs.forEach { stop(context, it) }

    /** Tests start from nothing. */
    internal fun reset() { tracked.value = emptyMap(); cancels.clear() }
}
