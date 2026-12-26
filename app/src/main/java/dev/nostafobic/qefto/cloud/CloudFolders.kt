// Cloud › folders and files: new folder, rename, move, delete, move between Cloud and Safe, search.
// Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * rc26 (owner: "it allows the user to create multiple folders with the same name"): a name already used in that
 * folder is refused with [takenNote] (the dialogs say so as you type; this catches a double tap and a change from
 * another phone). One folder change at a time ([folderOps]), so two quick taps can't both find the name free.
 */
fun Cloud.makeFolder(parent: String, name: String, encrypted: Boolean, space: CloudSpace = CloudSpace.Cloud, done: (String?) -> Unit = {}) {
    val engine = engineFor(space) ?: return
    scope.launch {
        val result = runCatching {
            folderOps.withLock {
                val clean = CloudOp.cleanName(name)
                engine.index.taken(parent, clean)?.let { throw CloudTransferException(takenNote(it)) }
                engine.makeFolder(parent, clean, encrypted)
            }
        }
        changed(space)
        withContext(Dispatchers.Main) { done(result.exceptionOrNull()?.let(::authError)) }
    }
}

/** Renames [id]; a name another item in its folder has is refused (rc26), and [done] hears why. */
fun Cloud.rename(id: String, name: String, space: CloudSpace = CloudSpace.Cloud, done: (String?) -> Unit = {}) {
    val e = engineFor(space) ?: return
    scope.launch {
        val result = runCatching {
            folderOps.withLock {
                val node = e.index.get(id) ?: return@withLock
                e.index.taken(node.parent, CloudOp.cleanName(name), except = id)?.let { throw CloudTransferException(takenNote(it)) }
                e.rename(id, name)
            }
        }
        changed(space)
        withContext(Dispatchers.Main) { done(result.exceptionOrNull()?.let(::authError)) }
    }
}

/** rc26: what the dialogs and a refused change say when [existing] already has the name. */
fun takenNote(existing: CloudNode) = if (existing.folder) msg("A folder called “{}” is already here. Choose another name.", existing.name)
    else msg("A file called “{}” is already here. Choose another name.", existing.name)

/**
 * 2.0.1 part 2 (owner, item 3: deleting many cloud items is slow on purpose, Telegram limits how fast messages go, and
 * nothing showed it): deletes [ids] one after another as one job, which the top bar's progress mark and its pop-up show
 * with Cancel (what's deleted stays deleted, the rest stays). [done] gets how many went and whether it was stopped,
 * on the main thread.
 */
fun Cloud.deleteMany(ids: List<String>, space: CloudSpace = CloudSpace.Cloud, done: (deleted: Int, stopped: Boolean) -> Unit = { _, _ -> }) =
    oneByOne(ids, space, dev.nostafobic.qefto.JobKind.Delete,
        if (space == CloudSpace.Safe) (if (ids.size == 1) tr("Deleting an item from the Safe") else tr("Deleting {} items from the Safe", ids.size))
            else if (ids.size == 1) tr("Deleting an item from the cloud") else tr("Deleting {} items from the cloud", ids.size), done) { e, id -> e.delete(id) }

/**
 * Moves [ids] into the folder [parent], which the person knows as [into], as one job like [deleteMany]. 2.2.1: each was a call
 * of its own that kept a failure to itself, so "Moved" stood there without internet too. [done] gets how many moved.
 */
fun Cloud.moveMany(ids: List<String>, parent: String, into: String, space: CloudSpace = CloudSpace.Cloud, done: (moved: Int, stopped: Boolean) -> Unit = { _, _ -> }) =
    oneByOne(ids, space, dev.nostafobic.qefto.JobKind.Move, if (ids.size == 1) tr("Moving an item to {}", into) else tr("Moving {} items to {}", ids.size, into), done) { e, id -> e.move(id, parent) }

/** [step] for each of [ids], one after another, shown as the job [title] with Cancel; [done] on the main thread: how many went, and whether it was stopped. */
private fun Cloud.oneByOne(ids: List<String>, space: CloudSpace, kind: dev.nostafobic.qefto.JobKind, title: String, done: (Int, Boolean) -> Unit,
    step: suspend (CloudEngine, String) -> Unit) {
    if (ids.isEmpty()) return
    val e = engineFor(space) ?: return done(0, false)
    val running = arrayOfNulls<kotlinx.coroutines.Job>(1)
    val tracker = dev.nostafobic.qefto.Jobs.track(kind, title, ids.size) { running[0]?.cancel() }
    running[0] = scope.launch {
        var went = 0
        var stopped = false
        try {
            for ((i, id) in ids.withIndex()) {
                ensureActive()
                val name = e.index.get(id)?.name.orEmpty()
                tracker.step(i, name)
                runCatching { step(e, id) }.onSuccess { went++ }.onFailure { if (it is CancellationException) throw it }
                tracker.step(i + 1, name)
                changed(space)
            }
        } catch (c: CancellationException) {
            stopped = true
        } finally {
            tracker.end()
            withContext(kotlinx.coroutines.NonCancellable) {
                changed(space)
                withContext(Dispatchers.Main) { done(went, stopped) }
            }
        }
    }
}

/**
 * beta88 (owner: "there is no option to move a folder/file from cloud → private safe in the cloud explorer"; chose
 * Move, and the other way too; "let the user know what's happening"): moves [ids] (files and folders) from [from]
 * into the folder [parent] of [to]. Telegram can't change how a file is encrypted where it is, so each file is
 * downloaded into QEFTO's private cache, uploaded into the other space (with its key), and deleted from where it was
 * only after that upload is stored. Folders keep their structure; a folder goes once nothing is left in it. Runs on
 * the transfer queue, one file at a time, each as one row ("Moving to the Safe"); [done] gets how many moved and
 * how many failed (those stay where they were).
 */
fun Cloud.moveAcross(ids: List<String>, from: CloudSpace, to: CloudSpace, parent: String, done: (moved: Int, failed: Int) -> Unit = { _, _ -> }) {
    val source = engineFor(from) ?: return done(0, ids.size)
    val target = engineFor(to) ?: return done(0, ids.size)
    val where = if (to == CloudSpace.Safe) CloudTransfer.TO_SAFE else CloudTransfer.TO_CLOUD
    // Every file to move, with the folders above it (from the selected item down); empty folders go as folders.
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
    val items = work.map { (node, path) -> CloudTransfer(CloudOp.newId(), node.name, upload = true, total = if (node.folder) 0 else node.size * 2, moveTo = where, batch = batch, title = title) to (node to path) }
    if (items.isEmpty()) return done(0, 0)
    transferState.update { it + items.map { (t, _) -> t } }
    CloudService.start(context)
    transferJob(items.map { it.first.id }, from == CloudSpace.Safe || to == CloudSpace.Safe) {
        var moved = 0
        var failed = 0
        val cache = place.cache(context, "move").apply { mkdirs() }
        for ((transfer, item) in items) queue.withLock {
            ensureActive()
            if (skipStopped(transfer.id)) return@withLock
            val (node, path) = item
            set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
            val result = runCatching { stoppable(transfer.id) {
                val encrypted = target.encrypts(parent)
                if (node.folder) { ensureFolderIn(target, path + node.name, encrypted, parent); return@stoppable }
                // Room for one copy on the phone at a time (it's deleted before the next file).
                if (cache.usableSpace < node.size + (64L shl 20)) throw CloudTransferException(
                    msg("Not enough free space on this phone to move it (it needs {} for a moment).", android.text.format.Formatter.formatShortFileSize(context, node.size)))
                val into = ensureFolderIn(target, path, encrypted, parent)
                // Under its own name in a folder of its own, so the upload keeps the name and type.
                val dir = File(cache, transfer.id).apply { mkdirs() }
                val copy = File(dir, node.name)
                try {
                    copy.outputStream().use { out -> source.download(node, out) { d, _ -> set(transfer.id) { it.copy(done = d) } } }
                    if (node.modified > 0) copy.setLastModified(node.modified)
                    target.upload(fileSource(copy), into) { d, _ -> set(transfer.id) { it.copy(done = node.size + d) } }
                } finally { dir.deleteRecursively() }
                // Stored over there: now it can go from here.
                source.delete(node.id)
            } }
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
            // rc26: its own Stop: it stays where it was (a copy that reached the other side is kept there too).
            if (result.exceptionOrNull() is RowStoppedException) return@withLock
            if (result.isSuccess) { moved++; set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) } }
            else {
                failed++
                QeftoLog.w("cloud", "Move to $where failed: ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
                set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
            }
            changed(from); changed(to)
        }
        // The selected folders go once everything in them has moved (a failure keeps the folder and what's left).
        for (id in folders) if (source.index.descendants(id).none { source.index.get(it)?.folder == false }) runCatching { source.delete(id) }
        changed(from); changed(to)
        sendPreviews()
        settle()
        withContext(Dispatchers.Main) { done(moved, failed) }
    }
}

/** The folder at [names] under [from] (the top of the cloud), made where missing (encrypted unless [encrypted] is false). */
suspend fun Cloud.ensureFolder(names: List<String>, encrypted: Boolean = true, from: String = CloudIndex.ROOT, space: CloudSpace = CloudSpace.Cloud): String =
    ensureFolderIn(engineFor(space) ?: throw CloudTransferException(if (space == CloudSpace.Safe) tr("The Safe is locked.") else tr("The cloud is locked.")), names, encrypted, from)

/** [ensureFolder] in [engine] itself (beta88: a transfer keeps the engine it started with, even if the Safe locks). */
internal suspend fun Cloud.ensureFolderIn(engine: CloudEngine, names: List<String>, encrypted: Boolean, from: String): String {
    var parent = from
    for (name in names.filter { it.isNotBlank() }) {
        // rc26: "photos" is taken as "Photos" (a new one would become "Photos (2)" and be made again each time).
        parent = engine.index.children(parent).let { c -> c.firstOrNull { it.folder && it.name == name } ?: c.firstOrNull { it.folder && it.name.equals(name, ignoreCase = true) } }?.id
            ?: engine.makeFolder(parent, name, encrypted).id
    }
    changed()
    return parent
}

/** Files and folders in the main cloud (and the Safe while it's open) whose names contain [text]. */
fun Cloud.search(text: String): List<Pair<CloudSpace, CloudNode>> {
    val clean = text.trim().lowercase(Locale.ROOT)
    if (clean.isEmpty()) return emptyList()
    val main = engine?.index?.all().orEmpty().filter { clean in it.name.lowercase(Locale.ROOT) }.map { CloudSpace.Cloud to it }
    val safe = safeEngine?.index?.all().orEmpty().filter { clean in it.name.lowercase(Locale.ROOT) }.map { CloudSpace.Safe to it }
    return (main + safe).sortedWith(compareBy<Pair<CloudSpace, CloudNode>> { !it.second.folder }.thenByDescending { it.second.modified }).take(300)
}

/** Where [node] is: "Cloud / Photos / 2024". */
fun Cloud.location(space: CloudSpace, node: CloudNode): String {
    val index = engineFor(space)?.index ?: return ""
    val parents = index.path(node.parent).map { it.name }
    return (listOf(if (space == CloudSpace.Safe) tr("Safe") else tr("Cloud")) + parents).joinToString(" / ")
}
