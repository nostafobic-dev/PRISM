// Cloud › folders and files: new folder, rename, move, delete, move between Cloud and Safe, search.
// Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.prism.cloud

import dev.nostafobic.prism.PrismLog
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

fun Cloud.makeFolder(parent: String, name: String, encrypted: Boolean, space: CloudSpace = CloudSpace.Cloud, done: (String?) -> Unit = {}) {
    val engine = engineFor(space) ?: return
    scope.launch {
        val result = runCatching { engine.makeFolder(parent, name, encrypted) }
        changed(space)
        withContext(Dispatchers.Main) { done(result.exceptionOrNull()?.let(::authError)) }
    }
}

fun Cloud.rename(id: String, name: String, space: CloudSpace = CloudSpace.Cloud) { val e = engineFor(space) ?: return; scope.launch { runCatching { e.rename(id, name) }; changed(space) } }
fun Cloud.move(id: String, parent: String, space: CloudSpace = CloudSpace.Cloud) { val e = engineFor(space) ?: return; scope.launch { runCatching { e.move(id, parent) }; changed(space) } }
fun Cloud.delete(id: String, space: CloudSpace = CloudSpace.Cloud) { val e = engineFor(space) ?: return; scope.launch { runCatching { e.delete(id) }; changed(space) } }

/**
 * beta88 (owner: "there is no option to move a folder/file from cloud → private safe in the cloud explorer"; chose
 * Move, and the other way too; "let the user know what's happening"): moves [ids] (files and folders) from [from]
 * into the folder [parent] of [to]. Telegram can't change how a file is encrypted where it is, so each file is
 * downloaded into PRISM's private cache, uploaded into the other space (with its key), and deleted from where it was
 * only after that upload is stored. Folders keep their structure; a folder goes once nothing is left in it. Runs on
 * the transfer queue, one file at a time, each as one row ("Moving to the Safe"); [done] gets how many moved and
 * how many failed (those stay where they were).
 */
fun Cloud.moveAcross(ids: List<String>, from: CloudSpace, to: CloudSpace, parent: String, done: (moved: Int, failed: Int) -> Unit = { _, _ -> }) {
    val source = engineFor(from) ?: return done(0, ids.size)
    val target = engineFor(to) ?: return done(0, ids.size)
    val where = if (to == CloudSpace.Safe) "the Safe" else "the cloud"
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
    val items = work.map { (node, path) -> CloudTransfer(CloudOp.newId(), node.name, upload = true, total = if (node.folder) 0 else node.size * 2, moveTo = where) to (node to path) }
    if (items.isEmpty()) return done(0, 0)
    transferState.update { it + items.map { (t, _) -> t } }
    CloudService.start(context)
    transferJob(items.map { it.first.id }, from == CloudSpace.Safe || to == CloudSpace.Safe) {
        var moved = 0
        var failed = 0
        val cache = File(context.cacheDir, "move").apply { mkdirs() }
        for ((transfer, item) in items) queue.withLock {
            ensureActive()
            val (node, path) = item
            set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
            val result = runCatching {
                val encrypted = target.encrypts(parent)
                if (node.folder) { ensureFolderIn(target, path + node.name, encrypted, parent); return@runCatching }
                // Room for one copy on the phone at a time (it's deleted before the next file).
                if (cache.usableSpace < node.size + (64L shl 20)) throw CloudTransferException(
                    "Not enough free space on this phone to move it (it needs ${android.text.format.Formatter.formatShortFileSize(context, node.size)} for a moment).")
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
            }
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
            if (result.isSuccess) { moved++; set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) } }
            else {
                failed++
                PrismLog.w("cloud", "Move to $where failed: ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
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
    ensureFolderIn(engineFor(space) ?: throw CloudTransferException(if (space == CloudSpace.Safe) "The Safe is locked." else "The cloud is locked."), names, encrypted, from)

/** [ensureFolder] in [engine] itself (beta88: a transfer keeps the engine it started with, even if the Safe locks). */
internal suspend fun Cloud.ensureFolderIn(engine: CloudEngine, names: List<String>, encrypted: Boolean, from: String): String {
    var parent = from
    for (name in names.filter { it.isNotBlank() }) {
        parent = engine.index.children(parent).firstOrNull { it.folder && it.name == name }?.id ?: engine.makeFolder(parent, name, encrypted).id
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
    return (listOf(if (space == CloudSpace.Safe) "Safe" else "Cloud") + parents).joinToString(" / ")
}
