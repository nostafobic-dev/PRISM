package dev.nostafobic.qefto

import android.content.Context
import androidx.compose.runtime.Immutable
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.clearFinished
import dev.nostafobic.qefto.cloud.canRetry
import dev.nostafobic.qefto.cloud.named
import dev.nostafobic.qefto.cloud.retry
import dev.nostafobic.qefto.cloud.stopOne
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.FileJobs
import dev.nostafobic.qefto.files.FileKind
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform

/*
 * 2.1.1 part 3 (N-407; the owner on the demo: "One card per send is right", "Build it"): everything that goes somewhere,
 * as cards: one for each send, however many files it has. A send to several devices has a bar for each ([CardLeg]); the
 * bar has a piece for each file ([pieces]). The same card for files going to other devices, files coming in, the cloud's
 * uploads, downloads and folder backups, and the other jobs you wait on (moving phone files, downloads).
 *
 * This is the cards as values, worked out from the lists each side keeps ([Sharing], [Cloud.ownedTransfers], [FileJobs],
 * [Jobs]) and nothing else, so it's tested without a screen. TransferCards.kt draws them, TransfersPage.kt has their page.
 */

/** Where one file of a card is. [Out]: left out of it, so it doesn't count. */
internal enum class FileAt { Next, Now, Done, Failed, Out }

/** One file of a card. [why]: why it didn't go; [note]: something else to say about it (already in the cloud). */
@Immutable
internal data class CardFile(val id: String, val name: String, val size: Long, val done: Long, val at: FileAt, val why: String = "",
    val note: String = "", val folder: Boolean = false,
    /** Someone waits for this phone's yes to it. */
    val asks: Boolean = false)

/**
 * How a card's way to one device stands. [Asks]: waits for a yes; [Saves]: a browser has to save it; [Stopped]: ended by
 * hand, on either side, before everything was through; [Over]: nothing more to go (some may not have gone).
 */
internal enum class LegAt { Asks, Saves, Going, Declined, Stopped, Over;
    val active get() = this == Asks || this == Saves || this == Going
}

/**
 * A card's files on their way to one device ([name]), or the one way it has. [out]: no connection, it goes on by itself
 * when it's back. Without [files] (a job that only tells how far it is), [part] is its progress and [steps] its count.
 */
@Immutable
internal data class CardLeg(val id: String, val name: String, val at: LegAt, val files: List<CardFile>, val out: Boolean = false,
    val part: Float? = null, val steps: Pair<Int, Int>? = null, val missed: Int = 0) {
    /** Bytes in all and gone, and how many files went, didn't, and are left. Files left out don't count. */
    val bytes: Long
    val done: Long
    val got: Int
    val failed: Int
    val left: Int
    init {
        var all = 0L; var gone = 0L; var ok = 0; var bad = 0; var more = 0
        for (f in files) when (f.at) {
            FileAt.Out -> Unit
            FileAt.Failed -> { all += f.size; bad++ }
            FileAt.Done -> { all += f.size; gone += f.size; ok++ }
            else -> { all += f.size; gone += f.done; more++ }
        }
        bytes = all; done = gone; got = steps?.first ?: ok; failed = bad + missed; left = more
    }
    val count: Int get() = steps?.second ?: (got + failed + left)
    /** 0 to 1; by count when no size is known. */
    val progress: Float get() = part ?: if (bytes > 0) (done.toFloat() / bytes).coerceIn(0f, 1f) else if (count > 0) got.toFloat() / count else 0f
    val percent: Int get() = (progress * 100).toInt()
    val why: String get() = files.firstOrNull { it.at == FileAt.Failed }?.why.orEmpty()
}

/** Which of Transfers' views a card is in; [Other]: in All only. */
internal enum class CardSide { Sending, Receiving, Backup, Other }

/** Where a card comes from, for its buttons ([TransferActions]). */
internal sealed interface CardFrom {
    data class Sent(val send: Long) : CardFrom
    data class Came(val card: String) : CardFrom
    data class CloudRows(val account: String, val batch: String, val backup: Boolean) : CardFrom
    data class PhoneFiles(val id: Long, val over: Boolean) : CardFrom
    /** A job with a page of its own ([Destination]) or none. */
    data class Job(val job: WorkJob) : CardFrom
}

/** One send, on one card. [mine]: this phone started it; [over]: when it was over, 0 while it isn't. */
@Immutable
internal data class SendCard(val id: String, val side: CardSide, val kind: JobKind, val title: String, val whom: String, val mine: Boolean,
    val legs: List<CardLeg>, val from: CardFrom, val over: Long = 0, val retry: Boolean = false, val stop: Boolean = true,
    /** The account it goes to, with several on this phone. */
    val account: String = "") {
    val active: Boolean get() = legs.any { it.at.active }
    /** Someone asks this phone for a yes. */
    val asks: Boolean get() = !mine && legs.any { it.at == LegAt.Asks }
    /** Something of it didn't go, or whoever it was for said no. */
    val trouble: Boolean get() = legs.any { !it.at.active && (it.failed > 0 || (mine && it.at == LegAt.Declined)) }
    /** All of it went: the card is one line. */
    val quiet: Boolean get() = legs.all { it.at == LegAt.Over && it.failed == 0 }
    /** What needs you first, then what's going, what didn't go, and what's over. */
    val rank: Int get() = if (asks) 0 else if (active) 1 else if (trouble) 2 else 3
    val bytes: Long get() = legs.maxOf { it.bytes }
    val count: Int get() = legs.maxOf { it.count }
    val home: Destination? get() = (from as? CardFrom.Job)?.job?.home
}

// ---------------------------------------------------------------------------------------------------------------------
// The bar
// ---------------------------------------------------------------------------------------------------------------------

/** One piece of a card's bar: as wide as its file is big ([weight]), filled as far as it is ([fill]); red when it [failed]. */
@Immutable
internal data class Piece(val weight: Float, val fill: Float, val failed: Boolean = false)

/**
 * The bar of [files]: a piece for each, at most about [most]. With more files than that, small neighbours share a piece; one
 * that didn't go keeps its own, unless so many didn't that they'd fill the bar.
 */
internal fun pieces(files: List<CardFile>, most: Int): List<Piece> {
    val counted = files.filter { it.at != FileAt.Out }
    if (counted.isEmpty()) return emptyList()
    val known = counted.sumOf { it.size.coerceAtLeast(0) } > 0
    fun weight(f: CardFile) = if (known) f.size.coerceAtLeast(1).toFloat() else 1f
    val all = counted.sumOf { weight(it).toDouble() }.toFloat()
    val least = if (counted.size > most) all / most else 0f
    val together = counted.count { it.at == FileAt.Failed } > most / 2
    val out = ArrayList<Piece>()
    var wide = 0f; var full = 0f; var bad = false
    fun end() { if (wide > 0f) out += Piece(wide, if (bad) 0f else (full / wide).coerceIn(0f, 1f), bad); wide = 0f; full = 0f }
    for (f in counted) {
        val failed = f.at == FileAt.Failed
        if (failed != bad) end()
        bad = failed
        val w = weight(f)
        wide += w
        full += when (f.at) { FileAt.Done -> w; FileAt.Now, FileAt.Next -> if (known && f.size > 0) w * (f.done.toFloat() / f.size).coerceIn(0f, 1f) else 0f; else -> 0f }
        if (if (failed && !together) true else wide >= least) end()
    }
    end()
    // A failed file alone is drawn at least as wide as the shared pieces, so it's never lost between them.
    return if (least == 0f) out else out.map { if (it.failed && it.weight < least) it.copy(weight = least) else it }
}

// ---------------------------------------------------------------------------------------------------------------------
// The cards, from each side's list
// ---------------------------------------------------------------------------------------------------------------------

/** What a send's files are, for its title: "42 photos and videos", "12 documents", a file's own name when it's one. */
internal fun filesTitle(names: List<String>, folder: String = ""): String {
    if (folder.isNotBlank()) return folder
    names.singleOrNull()?.let { return it }
    val kinds = names.mapTo(java.util.EnumSet.noneOf(FileKind::class.java)) { PhoneFiles.kind(it) }
    val n = names.size
    return when {
        kinds == setOf(FileKind.Image) -> tr("{} photos", n)
        kinds == setOf(FileKind.Video) -> tr("{} videos", n)
        kinds == setOf(FileKind.Image, FileKind.Video) -> tr("{} photos and videos", n)
        kinds == setOf(FileKind.Document) -> tr("{} documents", n)
        kinds == setOf(FileKind.Audio) -> tr("{} songs", n)
        kinds == setOf(FileKind.Apk) -> tr("{} apps", n)
        else -> tr("{} files", n)
    }
}

/** The titles worked out so far: a list of a thousand names isn't read again for each step of its bar. */
internal open class CardTitles {
    private val known = HashMap<String, Pair<Any, String>>()
    private val used = HashSet<String>()
    open fun of(card: String, names: List<String>, folder: String = ""): String {
        used += card
        val from = listOf(names.size, names.firstOrNull(), names.lastOrNull(), folder, dev.nostafobic.qefto.design.QeftoLang.current)
        known[card]?.takeIf { it.first == from }?.let { return it.second }
        return filesTitle(names, folder).also { known[card] = from to it }
    }
    fun <T> look(block: () -> T): T { used.clear(); return block().also { known.keys.retainAll(used) } }
}

/** "To Tablet", "To Tablet and Laptop", "To 4 devices". */
internal fun toWhom(names: List<String>) = when (names.size) {
    1 -> tr("To {}", names[0])
    2 -> tr("To {} and {}", names[0], names[1])
    else -> tr("To {} devices", names.size)
}

/** The sends this phone made. [out]: the hub it joined doesn't answer right now. */
internal fun sentCards(rows: List<Sharing.Outgoing>, titles: CardTitles, out: Boolean = false, folder: (Long) -> String = { "" },
    canRetry: (List<Sharing.Outgoing>) -> Boolean = { false }): List<SendCard> = rows.groupBy { it.send }.map { (send, files) ->
    val byDevice = files.groupBy { it.to.id }
    val legs = byDevice.map { (device, list) -> sentLeg(device, list.sortedBy { it.at }, out) }
    SendCard("sent-$send", CardSide.Sending, JobKind.Send, titles.of("sent-$send", counted(legs.maxBy { it.count }.files), folder(send)), toWhom(legs.map { it.name }), mine = true, legs = legs,
        from = CardFrom.Sent(send), over = if (files.any { it.phase.active }) 0 else files.maxOf { it.over },
        retry = legs.any { !it.at.active && (it.failed > 0 || it.at == LegAt.Declined || it.at == LegAt.Stopped) } && canRetry(files))
}

/** The names a title counts: a send's files without those left out of it. */
private fun counted(files: List<CardFile>) = files.filter { it.at != FileAt.Out }.map { it.name }

private fun sentLeg(device: String, rows: List<Sharing.Outgoing>, out: Boolean): CardLeg {
    val to = rows.first().to
    val refused = rows.all { it.phase == Sharing.Phase.Declined }
    val files = rows.map { r ->
        val size = r.size.coerceAtLeast(0)
        val gone = (r.share * size).toLong()
        val at = when (r.phase) {
            Sharing.Phase.Done -> FileAt.Done
            Sharing.Phase.Failed -> FileAt.Failed
            Sharing.Phase.Declined -> if (refused) FileAt.Next else FileAt.Out
            Sharing.Phase.Sending -> FileAt.Now
            Sharing.Phase.Delivering -> if (r.done > 0) FileAt.Now else FileAt.Next
            else -> FileAt.Next
        }
        CardFile(r.key.toString(), r.name, size, gone, at, why = if (at == FileAt.Failed) r.message else "")
    }
    val active = rows.filter { it.phase.active }
    val state = when {
        active.isEmpty() -> when {
            refused -> LegAt.Declined
            rows.any { it.phase == Sharing.Phase.Stopped } -> LegAt.Stopped
            else -> LegAt.Over
        }
        // Nothing said yet: offered, or about to be.
        active.all { it.asking || it.phase == Sharing.Phase.Waiting } && rows.none { it.phase == Sharing.Phase.Done } -> LegAt.Asks
        active.all { it.phase == Sharing.Phase.Ready } -> LegAt.Saves
        else -> LegAt.Going
    }
    return CardLeg(device, senderName(to.id, to.name), state, files, out = out && state.active)
}

/** The sends that came to this phone. */
internal fun cameCards(rows: List<Sharing.Incoming>, titles: CardTitles, out: Boolean = false): List<SendCard> = rows.groupBy { it.card }.map { (card, some) ->
    val list = some.sortedBy { it.send?.at ?: 0 }
    val who = senderName(list.first().fromId, list.first().fromName)
    val refused = list.all { it.phase == Sharing.InPhase.Declined }
    val stopped = list.any { it.phase == Sharing.InPhase.Declined && it.message.isNotEmpty() }
    val files = list.map { r ->
        val at = when (r.phase) {
            Sharing.InPhase.Saved -> FileAt.Done
            Sharing.InPhase.Failed -> FileAt.Failed
            // Left out with the tick, or not arrived when it was stopped.
            Sharing.InPhase.Declined -> if (refused || r.message.isNotEmpty()) FileAt.Next else FileAt.Out
            Sharing.InPhase.Saving -> FileAt.Now
            Sharing.InPhase.Receiving -> if (r.done > 0) FileAt.Now else FileAt.Next
            Sharing.InPhase.Asking -> FileAt.Next
        }
        val size = r.size.coerceAtLeast(0)
        CardFile(r.id, r.name, size, if (r.phase == Sharing.InPhase.Saving) size else r.done.coerceIn(0, size), at, why = if (at == FileAt.Failed) r.message else "", asks = r.phase == Sharing.InPhase.Asking)
    }
    val state = when {
        list.any { it.phase == Sharing.InPhase.Asking } -> LegAt.Asks
        list.any { it.phase.active } -> LegAt.Going
        stopped -> LegAt.Stopped
        refused -> LegAt.Declined
        else -> LegAt.Over
    }
    SendCard("came-$card", CardSide.Receiving, JobKind.Receive, titles.of("came-$card", counted(files), list.firstNotNullOfOrNull { it.send?.title?.ifBlank { null } }.orEmpty()),
        tr("From {}", who), mine = false, legs = listOf(CardLeg("me", who, state, files, out = out && state.active)), from = CardFrom.Came(card),
        over = if (state.active) 0 else list.maxOf { it.over })
}

/**
 * The cloud's cards: a folder of a backup, an upload, downloads, a move. [queue]: the backup's files not started yet;
 * [handle]: an account's name when there are several, else null; [offline]: accounts without a connection.
 */
internal fun cloudCards(rows: List<Pair<String, CloudTransfer>>, queue: List<CameraBackup.Queued>, titles: CardTitles,
    handle: (String) -> String? = { null }, offline: Set<String> = emptySet(), canRetry: (String, String) -> Boolean = { _, _ -> false }): List<SendCard> {
    val waiting = queue.groupBy { it.account to it.batch }
    val groups = LinkedHashMap<Pair<String, String>, MutableList<CloudTransfer>>()
    for ((account, t) in rows) groups.getOrPut(account to t.batch.ifEmpty { t.id }) { ArrayList() } += t
    waiting.keys.forEach { groups.getOrPut(it) { ArrayList() } }
    return groups.map { (key, list) ->
        val (account, batch) = key
        val next = waiting[key].orEmpty()
        val files = list.map { t ->
            val size = t.total.coerceAtLeast(0)
            CardFile(t.id, t.name, size, t.done.coerceIn(0, size), when (t.state) {
                CloudTransfer.State.Waiting -> FileAt.Next
                CloudTransfer.State.Running -> FileAt.Now
                CloudTransfer.State.Done -> FileAt.Done
                CloudTransfer.State.Failed -> FileAt.Failed
            }, why = if (t.state == CloudTransfer.State.Failed) t.error else "", note = if (t.state == CloudTransfer.State.Failed) "" else t.error)
        } + next.map { CardFile("q:" + it.key, it.name, it.size.coerceAtLeast(0), 0, FileAt.Next) }
        val first = list.firstOrNull()
        val backup = first?.backup ?: true
        val going = next.isNotEmpty() || list.any { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }
        val id = "cloud-$account-$batch"
        val kind = when {
            backup -> JobKind.Backup
            first!!.moveTo.isNotEmpty() -> JobKind.Move
            first.upload -> JobKind.Upload
            else -> JobKind.CloudDownload
        }
        val whom = when {
            backup -> tr("Backup to Qefto Cloud")
            first!!.toAccount.isNotEmpty() -> handle(first.toAccount)?.let { tr("To {}", it) } ?: tr("To another account")
            first.moveTo == CloudTransfer.TO_SAFE || (first.upload && first.moveTo.isEmpty() && first.safe) -> tr("To the Safe")
            first.upload -> tr("To Qefto Cloud")
            first.safe -> tr("From the Safe")
            else -> tr("From Qefto Cloud")
        }
        SendCard(id, CardSide.Backup, kind, titles.of(id, files.map { it.name }, first?.title?.ifBlank { null } ?: next.firstOrNull()?.title.orEmpty()), whom, mine = true,
            legs = listOf(CardLeg("cloud", "", if (going) LegAt.Going else LegAt.Over, files, out = going && account in offline)),
            from = CardFrom.CloudRows(account, batch, backup), over = if (going) 0 else list.maxOfOrNull { it.over } ?: 0,
            retry = !going && list.any { it.state == CloudTransfer.State.Failed && canRetry(account, it.id) }, account = handle(account).orEmpty())
    }
}

/** The phone-file job going now ([now]), and those that are over. */
internal fun fileCards(now: FileJobs.Running?, past: List<FileJobs.Past>): List<SendCard> =
    listOfNotNull(now?.let { fileCard(it, null) }) + past.map { fileCard(it.job, it) }

private fun fileCard(job: FileJobs.Running, past: FileJobs.Past?): SendCard {
    val outcome = past?.outcome
    val ended = outcome != null
    var before = 0L
    // Everything went, unless it was stopped or some couldn't: which ones isn't told, only how many.
    val whole = ended && !outcome!!.stopped && outcome.ok == outcome.count
    val files = job.items.mapIndexed { i, item ->
        val gone = (job.done - before).coerceIn(0, item.size)
        before += item.size
        CardFile("$i", item.name, item.size, gone, when {
            whole || i < job.finished -> FileAt.Done
            !ended && i == job.finished -> FileAt.Now
            else -> FileAt.Next
        }, folder = item.folder)
    }
    val missed = if (ended && !outcome!!.stopped) outcome.count - outcome.ok else 0
    val kind = when (job.kind) {
        FileJobs.Kind.Copy -> JobKind.Copy
        FileJobs.Kind.Move -> JobKind.Move
        FileJobs.Kind.Zip -> JobKind.Zip
        FileJobs.Kind.Delete -> JobKind.Delete
    }
    val one = job.items.singleOrNull()?.name
    val title = when (job.kind) {
        FileJobs.Kind.Copy -> if (one != null) tr("Copying {}", one) else tr("Copying {} items", job.count)
        FileJobs.Kind.Move -> if (one != null) tr("Moving {}", one) else tr("Moving {} items", job.count)
        FileJobs.Kind.Zip -> if (one != null) tr("Compressing {}", one) else tr("Compressing {} items", job.count)
        FileJobs.Kind.Delete -> if (one != null) tr("Deleting {}", one) else tr("Deleting {} items", job.count)
    }.let { if (ended) one ?: if (job.count == 1) tr("1 item") else tr("{} items", job.count) else it }
    val whom = when {
        !ended -> if (job.kind == FileJobs.Kind.Delete) tr("From {}", job.into) else tr("To {}", job.into)
        job.kind == FileJobs.Kind.Copy -> tr("Copied to {}", job.into)
        job.kind == FileJobs.Kind.Move -> tr("Moved to {}", job.into)
        job.kind == FileJobs.Kind.Zip -> tr("Compressed into {}", job.into)
        else -> tr("Deleted from {}", job.into)
    }
    val leg = CardLeg("files", "", when { !ended -> LegAt.Going; outcome!!.stopped -> LegAt.Stopped; else -> LegAt.Over },
        if (missed == 0) files else emptyList(), part = when {
            missed > 0 -> outcome!!.ok.toFloat() / job.count.coerceAtLeast(1)
            job.bytes <= 0 -> if (whole) 1f else job.finished.toFloat() / job.count.coerceAtLeast(1)
            else -> null
        }, steps = if (missed > 0) outcome!!.ok to job.count else null, missed = missed)
    return SendCard("files-${job.id}", CardSide.Other, kind, title, whom, mine = true, legs = listOf(leg), from = CardFrom.PhoneFiles(job.id, ended), over = past?.at ?: 0)
}

/** The other jobs you wait on (a playlist's downloads, deleting many cloud files), each as a card without its files. */
internal fun jobCards(jobs: List<WorkJob>): List<SendCard> = jobs.filter { it.kind == JobKind.Download || it.stop is JobStop.Tracked }.map { job ->
    SendCard("job-${job.key}", CardSide.Other, job.kind, job.title, job.detail, mine = true,
        legs = listOf(CardLeg("job", "", LegAt.Going, emptyList(), part = job.progress ?: 0f, steps = job.done to job.total)), from = CardFrom.Job(job), stop = job.stop != null)
}

/** What needs you first ([SendCard.rank]), the newest first in each. */
internal fun ordered(cards: List<SendCard>): List<SendCard> = cards.sortedWith(compareBy<SendCard> { it.rank }.thenByDescending { it.over })

// ---------------------------------------------------------------------------------------------------------------------
// The list, and what its buttons do
// ---------------------------------------------------------------------------------------------------------------------

/** What didn't go and nobody has looked at: files to other devices ([hub], on the hub mark), or anything else. */
internal data class Missed(val hub: Boolean = false, val other: Boolean = false)

internal object Transfers {
    /** At most this often: a fast transfer tells of every piece, and a backup's list may have thousands of files. */
    private const val EVERY_MS = 200L

    /** Every card, worked out off the main thread. [jobs]: [Jobs.all]. */
    fun cards(context: Context, jobs: Flow<List<WorkJob>>): Flow<List<SendCard>> {
        val titles = CardTitles()
        val hub = combine(Sharing.outgoing, Sharing.incoming, Sharing.trouble) { sent, came, trouble -> Triple(sent, came, trouble.isNotEmpty()) }
        val cloud = combine(Cloud.ownedTransfers(context), CameraBackup.queue, Cloud.offline(context)) { rows, queue, off -> Triple(rows, queue, off) }
        val files = combine(FileJobs.running, FileJobs.past) { now, past -> now to past }
        return combine(hub, cloud, files, jobs) { (sent, came, silent), (rows, queue, off), (now, past), others ->
            titles.look {
                ordered(sentCards(sent.sortedByDescending { it.send }, titles, silent, Sharing::titleOf, Sharing::canRetrySend) + cameCards(came, titles, silent) +
                    cloudCards(context, rows, queue, off, titles) + fileCards(now, past) + jobCards(others))
            }
        }.distinctUntilChanged().conflate().transform { emit(it); delay(EVERY_MS) }.flowOn(Dispatchers.Default)
    }

    /** The cloud's cards alone, for Backup. */
    fun cloud(context: Context): Flow<List<SendCard>> {
        val titles = CardTitles()
        return combine(Cloud.ownedTransfers(context), CameraBackup.queue, Cloud.offline(context)) { rows, queue, off -> titles.look { ordered(cloudCards(context, rows, queue, off, titles)) } }
            .distinctUntilChanged().conflate().transform { emit(it); delay(EVERY_MS) }.flowOn(Dispatchers.Default)
    }

    /** The same as they are now (a screen's first frame). */
    fun cloudNow(context: Context) = ordered(cloudCards(context, Cloud.ownedTransfersNow(context), CameraBackup.queue.value, emptySet(), CardTitles()))

    private fun cloudCards(context: Context, rows: List<Pair<Cloud, CloudTransfer>>, queue: List<CameraBackup.Queued>, off: Set<String>, titles: CardTitles): List<SendCard> {
        val clouds = HashMap<String, Cloud>()
        rows.forEach { (c, _) -> clouds[c.accountId] = c }
        val many = dev.nostafobic.qefto.cloud.CloudAccounts.all(context).size > 1
        return cloudCards(rows.map { (c, t) -> c.accountId to t }, queue, titles, handle = { id -> if (many) Cloud.of(context, id).name() else null },
            offline = off, canRetry = { account, id -> clouds[account]?.canRetry(id) == true })
    }

    // -- What the top bar's marks say about a send that didn't go ------------------------------------------------------

    /** The sends with trouble that were looked at (Transfers was open): the mark says it once. */
    private val looked = MutableStateFlow<Set<String>>(emptySet())

    /** A send's own trouble: another try that fails again is a new one. */
    private fun mark(card: SendCard) = card.id + "@" + card.over

    /** Whether something this phone started didn't go, and nobody has looked yet: hub sends, and everything else. */
    fun missed(cards: List<SendCard>, seen: Set<String>): Missed {
        val bad = cards.filter { it.mine && it.trouble && !it.active && mark(it) !in seen }
        return Missed(hub = bad.any { it.side == CardSide.Sending }, other = bad.any { it.side != CardSide.Sending })
    }

    /** The same as it changes. Only lists that have trouble in them are made into cards. */
    fun missed(context: Context): Flow<Missed> {
        val titles = CardTitles()
        val hub = Sharing.outgoing.map { rows -> if (rows.none { it.phase == Sharing.Phase.Failed || it.phase == Sharing.Phase.Declined }) emptyList() else sentCards(rows, titles) }.distinctUntilChanged()
        val cloud = combine(Cloud.ownedTransfers(context), CameraBackup.queue) { rows, queue ->
            if (rows.none { it.second.state == CloudTransfer.State.Failed }) emptyList() else cloudCards(rows.map { (c, t) -> c.accountId to t }, queue, titles).filter { it.trouble && !it.active }
        }.distinctUntilChanged()
        val files = FileJobs.past.map { fileCards(null, it) }
        return combine(hub, cloud, files, looked) { a, b, c, seen -> missed(a + b + c, seen) }.distinctUntilChanged().conflate().flowOn(Dispatchers.Default)
    }

    /** Transfers is on screen: what didn't go was looked at. */
    fun look(cards: List<SendCard>) { looked.value = cards.filter { it.trouble && !it.active }.map(::mark).toSet() }

    internal fun reset() { looked.value = emptySet() }
}

/** An account by its handle, or its number while its profile isn't read yet. */
private fun Cloud.name() = profile.value?.at() ?: named

/** What a card's buttons do, on whichever side it is from. */
internal object TransferActions {
    private fun cloud(account: String) = Cloud.live().firstOrNull { it.accountId == account }
    private fun rows(from: CardFrom.CloudRows) = cloud(from.account)?.transfers?.value.orEmpty().filter { it.batch.ifEmpty { it.id } == from.batch }

    /** Stops [card], or only its way to [leg]. What arrived stays there. */
    fun stop(context: Context, card: SendCard, leg: CardLeg? = null) {
        when (val from = card.from) {
            is CardFrom.Sent -> Sharing.stopSend(from.send, leg?.id)
            is CardFrom.Came -> Sharing.stopReceiving(Sharing.incoming.value.filter { it.card == from.card }.map { it.id })
            is CardFrom.CloudRows -> {
                val next = CameraBackup.queue.value.filter { it.account == from.account && it.batch == from.batch }
                CameraBackup.skip(next.mapTo(HashSet()) { it.key })
                val cloud = cloud(from.account) ?: return
                rows(from).filter { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }
                    // The waiting ones first, so stopping the one going doesn't start the next.
                    .sortedBy { it.state == CloudTransfer.State.Running }.forEach { cloud.stopOne(it.id) }
            }
            is CardFrom.PhoneFiles -> FileJobs.cancelAll()
            is CardFrom.Job -> Jobs.stop(context, from.job)
        }
    }

    fun retry(card: SendCard, leg: CardLeg? = null) {
        when (val from = card.from) {
            is CardFrom.Sent -> Sharing.retrySend(from.send, leg?.id)
            is CardFrom.CloudRows -> cloud(from.account)?.let { c -> c.retry(rows(from).filter { it.state == CloudTransfer.State.Failed }.map { it.id }) }
            else -> Unit
        }
    }

    /**
     * Whether [file] can be left out of [card] while the rest goes on: one still to come, and (2.2.1) the one going now,
     * received ones too. Not one that's here and only being saved; a card's only file has the card's own Stop.
     */
    fun canLeaveOut(card: SendCard, leg: CardLeg, file: CardFile) = leg.at.active && !card.asks && leg.count > 1 && when (file.at) {
        FileAt.Next -> card.from is CardFrom.Sent || card.from is CardFrom.CloudRows || card.from is CardFrom.Came
        FileAt.Now -> card.from is CardFrom.Sent || card.from is CardFrom.CloudRows || card.from is CardFrom.Came && file.done < file.size
        else -> false
    }

    fun leaveOut(card: SendCard, file: CardFile) {
        when (val from = card.from) {
            is CardFrom.Sent -> file.id.toLongOrNull()?.let { Sharing.leaveOut(setOf(it)) }
            is CardFrom.Came -> Sharing.stopReceiving(listOf(file.id), out = true)
            is CardFrom.CloudRows -> if (file.id.startsWith("q:")) CameraBackup.skip(setOf(file.id.removePrefix("q:"))) else cloud(from.account)?.stopOne(file.id)
            else -> Unit
        }
    }

    /** A small picture of a photo or video this phone sends, while its file is at hand. */
    suspend fun picture(context: Context, card: SendCard, file: CardFile): android.graphics.Bitmap? {
        if (card.from !is CardFrom.Sent || PhoneFiles.kind(file.name) !in setOf(FileKind.Image, FileKind.Video)) return null
        val row = Sharing.outgoing.value.firstOrNull { it.key.toString() == file.id } ?: return null
        // A copy made for sending isn't made again for its picture.
        val source = Sharing.fileOf(row.batch)?.takeIf { !it.temp } ?: return null
        val at = runCatching { source.file() }.getOrNull()?.takeIf { it.isFile } ?: return null
        return PhoneFiles.thumbnail(context, dev.nostafobic.qefto.files.PhoneFile(at.path, at.name, at.length(), at.lastModified(), false, source.mime))
    }

    /** Says yes to the files [yes] of what's asked, no to its others; returns how many were accepted. */
    fun answer(card: SendCard, yes: Set<String>): Int {
        val from = card.from as? CardFrom.Came ?: return 0
        return Sharing.answer(Sharing.incoming.value.filter { it.card == from.card && it.phase == Sharing.InPhase.Asking }.map { it.id }, yes)
    }

    /** Takes [cards] off the lists: those that are over. */
    fun clear(cards: List<SendCard>) {
        val over = cards.filter { !it.active }
        Sharing.clearSends(over.mapNotNullTo(HashSet()) { (it.from as? CardFrom.Sent)?.send })
        Sharing.clearReceived(over.mapNotNullTo(HashSet()) { (it.from as? CardFrom.Came)?.card })
        over.mapNotNull { it.from as? CardFrom.CloudRows }.groupBy { it.account }.forEach { (account, list) ->
            val batches = list.mapTo(HashSet()) { it.batch }
            cloud(account)?.clearFinished { it.batch.ifEmpty { it.id } in batches }
        }
        FileJobs.forget(over.mapNotNullTo(HashSet()) { (it.from as? CardFrom.PhoneFiles)?.id })
    }
}
