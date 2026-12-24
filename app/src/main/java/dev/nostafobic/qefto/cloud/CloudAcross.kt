// Cloud › across accounts (rc34, N-308 Part C): folder backup treating every account as one, every account's
// transfers, move or copy to another account. Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.content.Context
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/*
 * rc34 (N-308, multi-account Part C): what works across the accounts on this phone. Folder backup treats them as one
 * (a file any account has isn't sent again), Backup lists every account's transfers, and a selection moves or copies
 * to another account (downloaded here, uploaded there, encrypted with that account's key).
 */

/** How a note or a row names this account: "@username", or its name for an account without one. */
val Cloud.named: String
    get() = profile.value?.let { p -> if (p.username.isNotBlank()) "@${p.username}" else p.name.ifBlank { null } } ?: tr("another account")

/**
 * This account's file list: the open one, or the one saved on this phone while the account sleeps or waits for its
 * passphrase (it's kept with the sign-in, N-306). Null before the account's cloud ever opened here.
 */
internal fun Cloud.knownIndex(): CloudIndex? =
    engine?.index ?: savedIndex()

/**
 * "Treated as one": the backup keys every account in [clouds] already holds: what QEFTO backed up there (name, size,
 * time taken, kept in each file's entry) and what was skipped because the same content was there (beta18).
 */
internal fun backedUpAnywhere(clouds: List<Cloud>): Set<String> =
    clouds.flatMapTo(HashSet()) { cloud -> cloud.knownIndex()?.sources().orEmpty() + cloud.knownSameContent() }

/** The file lists of [clouds] that are known on this phone, for [sameContentElsewhere]. */
internal fun knownIndexes(clouds: List<Cloud>): List<Pair<Cloud, CloudIndex>> = clouds.mapNotNull { c -> c.knownIndex()?.let { c to it } }

/**
 * The first account in [others] holding a file with this content (the same size and SHA-256, beta18's check), or
 * null. The phone file is read once, and only when some account has a file of its size.
 */
internal suspend fun sameContentElsewhere(others: List<Pair<Cloud, CloudIndex>>, size: Long, open: () -> InputStream): Pair<Cloud, CloudNode>? {
    if (size < 0) return null
    val candidates = others.flatMap { (cloud, index) -> index.all().filter { !it.folder && it.size == size && it.sha256.isNotEmpty() }.map { cloud to it } }
    if (candidates.isEmpty()) return null
    val sha = withContext(Dispatchers.IO) {
        val digest = CloudCrypto.sha256()
        open().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }
    return candidates.firstOrNull { it.second.sha256.equals(sha, ignoreCase = true) }
}

/** The other accounts on this phone, in the list's order (for "Move to @other" and the share sheet's chip). */
fun Cloud.otherAccounts(context: Context): List<Cloud> = CloudAccounts.all(context).filter { it != accountId }.map { Cloud.of(context, it) }

/**
 * Suggestion (2), owner's yes on 2026-12-15 (N-306, built in rc34): moves or [copy]s the items [ids] of this account's
 * cloud into [parent] of [to]'s cloud. Each file is downloaded to the phone, uploaded to [to] (encrypted with its key
 * unless the folder there isn't), and, for a move, deleted here once it's there. One row per file on this account's
 * Backup list, naming the other account ([CloudTransfer.toAccount], both photos). Folders go with their subfolders.
 */
fun Cloud.sendToAccount(ids: List<String>, to: Cloud, parent: String, copy: Boolean, done: (sent: Int, failed: Int) -> Unit = { _, _ -> }) {
    val source = engine ?: return done(0, ids.size)
    val where = to.named
    val work = ArrayList<Pair<CloudNode, List<String>>>()
    val folders = ArrayList<String>()
    for (id in ids) {
        val node = source.index.get(id) ?: continue
        if (!node.folder) { work += node to emptyList(); continue }
        folders += node.id
        val start = source.index.path(node.id).size - 1
        (listOf(node.id) + source.index.descendants(node.id)).mapNotNull { source.index.get(it) }
            .filter { !it.folder || source.index.children(it.id).isEmpty() }
            .forEach { item -> work += item to source.index.path(item.parent).map { it.name }.drop(start) }
    }
    val batch = CloudOp.newId()
    val title = ids.singleOrNull()?.let { source.index.get(it) }?.takeIf { it.folder }?.name.orEmpty()
    val items = work.map { (node, path) ->
        CloudTransfer(CloudOp.newId(), node.name, upload = true, total = if (node.folder) 0 else node.size * 2, moveTo = where, toAccount = to.accountId, batch = batch, title = title) to (node to path)
    }
    if (items.isEmpty()) return done(0, 0)
    transferState.update { it + items.map { (t, _) -> t } }
    CloudService.start(context)
    transferJob(items.map { it.first.id }, safe = false) {
        var sent = 0
        var failed = 0
        // The other account wakes if it sleeps (N-306) and stays awake while its rows run (busyNow).
        to.resume()
        val target = if (to.awaitReady(90_000)) to.engine else null
        val cache = place.cache(context, "move").apply { mkdirs() }
        for ((transfer, item) in items) queue.withLock {
            ensureActive()
            if (skipStopped(transfer.id)) return@withLock
            val (node, path) = item
            set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
            val result = runCatching { stoppable(transfer.id) {
                val engine = target ?: to.engine ?: throw CloudTransferException(msg("{} isn't open on this phone. Open it, then try again.", where))
                val encrypted = engine.encrypts(parent)
                if (node.folder) { to.ensureFolderIn(engine, path + node.name, encrypted, parent); return@stoppable }
                // Room for one copy on the phone at a time (it's deleted before the next file).
                if (cache.usableSpace < node.size + (64L shl 20)) throw CloudTransferException(
                    msg("Not enough free space on this phone to send it (it needs {} for a moment).", android.text.format.Formatter.formatShortFileSize(context, node.size)))
                val into = to.ensureFolderIn(engine, path, encrypted, parent)
                val dir = File(cache, transfer.id).apply { mkdirs() }
                val file = File(dir, node.name)
                try {
                    file.outputStream().use { out -> source.download(node, out) { d, _ -> set(transfer.id) { it.copy(done = d) } } }
                    if (node.modified > 0) file.setLastModified(node.modified)
                    engine.upload(fileSource(file, node.source), into) { d, _ -> set(transfer.id) { it.copy(done = node.size + d) } }
                } finally { dir.deleteRecursively() }
                // Stored over there: a move takes it from here now.
                if (!copy) source.delete(node.id)
            } }
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
            if (result.exceptionOrNull() is RowStoppedException) return@withLock
            if (result.isSuccess) { sent++; set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) } }
            else {
                failed++
                QeftoLog.w("accounts", "${if (copy) "Copy" else "Move"} to another account failed: ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
                set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
            }
            changed(); to.changed()
        }
        // A moved folder goes once everything in it went (a failure keeps the folder and what's left).
        if (!copy) for (id in folders) if (source.index.descendants(id).none { source.index.get(it)?.folder == false }) runCatching { source.delete(id) }
        changed(); to.changed()
        runCatching { to.sendPreviews() }
        settle()
        withContext(Dispatchers.Main) { done(sent, failed) }
    }
}

/**
 * rc34 (N-308): Bring back from every account on this phone: each account's freed files come down from its own cloud,
 * which wakes for them. [done] gets how many came back and the accounts that couldn't be opened (their files wait).
 */
fun bringBackEverywhere(context: Context, done: (back: Int, waiting: List<String>) -> Unit) {
    val groups = CloudAccounts.all(context).map { Cloud.of(context, it) }
        .mapNotNull { c -> PhoneSpace.freed(context, c.place).takeIf { it.isNotEmpty() }?.let { c to it } }
    if (groups.isEmpty()) return done(0, emptyList())
    val back = java.util.concurrent.atomic.AtomicInteger()
    val left = java.util.concurrent.atomic.AtomicInteger(groups.size)
    val waiting = java.util.Collections.synchronizedList(ArrayList<String>())
    fun finished() { if (left.decrementAndGet() == 0) android.os.Handler(android.os.Looper.getMainLooper()).post { done(back.get(), waiting.toList()) } }
    for ((cloud, items) in groups) cloud.scope.launch {
        cloud.resume()
        if (!cloud.awaitReady(60_000) || cloud.engine == null) { waiting += cloud.named; finished(); return@launch }
        withContext(Dispatchers.Main) { cloud.bringBack(items) { n -> back.addAndGet(n); finished() } }
    }
}
