// Cloud › uploads: files, folders and shared items into the cloud or the Safe, previews sent after.
// Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.net.Uri
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import dev.nostafobic.qefto.cloud.Cloud.Companion.SKIPPED

/**
 * Where uploads are prepared. beta57 (owner: a video uploaded in this session wouldn't play until QEFTO restarted):
 * TDLib keeps the file an upload was sent from as the message's copy, and reads (ReadFilePart) only copies inside
 * its own documents folder; DeleteFile likewise forgets only those. From cloud-temp, outside it, every read of a
 * new upload failed ("File is not inside the cache") until TDLib rechecked at the next start. Inside it, a sent
 * part that QEFTO then deletes is forgotten by DeleteFile and fetched from Telegram (missingCopy, beta50).
 */
internal val Cloud.tempDir get() = File(place.cache(context, "tdlib"), "documents/qefto-upload").apply {
    mkdirs()
    File(context.cacheDir, "cloud-temp").takeIf { it.exists() }?.deleteRecursively()
}

/**
 * Queues [uris] for upload into [parent]. With [removeOriginals], each original is deleted from the phone once
 * its upload is safely stored; [done] gets how many originals couldn't be removed.
 */
fun Cloud.upload(uris: List<Uri>, parent: String, space: CloudSpace = CloudSpace.Cloud, removeOriginals: Boolean = false, done: (Int) -> Unit = {}) =
    uploadIn(uris, parent, space, removeOriginals, CloudOp.newId(), done)

/** [upload] as part of the card [batch] (a file sent again goes back to the one it was in). */
private fun Cloud.uploadIn(uris: List<Uri>, parent: String, space: CloudSpace, removeOriginals: Boolean, batch: String, done: (Int) -> Unit) {
    val engine = engineFor(space) ?: return
    val all = uris.map { uri -> CloudTransfer(CloudOp.newId(), name(uri), upload = true, total = size(uri) ?: -1, batch = batch, safe = space == CloudSpace.Safe) to uri }
    // A file already in this folder (same name and size) isn't uploaded twice.
    val (twice, items) = all.partition { (t, _) -> t.total > 0 && duplicate(engine, parent, t.name, t.total) }
    transferState.update { it + twice.map { (t, _) -> t.copy(state = CloudTransfer.State.Done, done = t.total, error = SKIPPED).stamped() } + items.map { (t, _) -> t } }
    if (items.isEmpty()) return
    CloudService.start(context)
    transferJob(items.map { it.first.id }, space == CloudSpace.Safe) {
        var kept = 0
        for ((transfer, uri) in items) {
            ensureActive()
            queue.withLock {
                if (skipStopped(transfer.id)) return@withLock
                set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
                // The same file (by content) anywhere in this space isn't uploaded again (beta18); the phone copy stays.
                alreadyThere(engine, space, transfer.total) { requireNotNull(context.contentResolver.openInputStream(uri)) { msg("File is unavailable.") } }?.let { note ->
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = note) }
                    if (removeOriginals) kept++
                    return@withLock
                }
                runCatching {
                    // rc15 (N-281): an earlier attempt at the same file into the same folder carries on from its next part.
                    val stops = stopsFor(transfer.id)
                    stoppable(transfer.id) {
                        withJournal(engine, transfer.id, space, "uri:$uri", parent) { journal, resume ->
                            engine.upload(source(uri, transfer.name), parent, journal, resume, stops) { done, total -> set(transfer.id) { it.copy(done = done, total = total) } }
                        }
                    }
                }.onSuccess { node ->
                    QeftoLog.i("cloud", "Uploaded ${node.id} (${node.size} bytes) · parts ${node.parts.joinToString()}")
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }
                    changed(space)
                    if (removeOriginals && !removeOriginal(uri)) kept++
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                    if (e is RowStoppedException) return@onFailure
                    QeftoLog.w("cloud", "Upload failed (${transfer.total} bytes): ${authError(e)}", e)
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(e)) }
                    // beta96: Retry on Backup sends it again.
                    retries[transfer.id] = { uploadIn(listOf(uri), parent, space, removeOriginals, batch) {} }
                }
            }
        }
        sendPreviews()
        settle()
        if (removeOriginals) withContext(Dispatchers.Main) { done(kept) }
    }
}

private fun Cloud.removeOriginal(uri: Uri): Boolean = runCatching {
    android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri)
}.getOrElse { runCatching { context.contentResolver.delete(uri, null, null) > 0 }.getOrDefault(false) }

/**
 * Uploads files from the phone's storage (the Files side, app backups) into [parent]. [after] runs for each file
 * once it's done, uploaded or not, so temporary copies can be removed.
 */
fun Cloud.uploadFiles(files: List<File>, parent: String, space: CloudSpace = CloudSpace.Cloud, after: (File, Boolean) -> Unit = { _, _ -> }) {
    uploadFilesIn(engineFor(space) ?: return, files, parent, space, after)
}

/** [uploadFiles] with [engine] itself (beta88: a folder going into the Safe keeps the engine it started with). */
private fun Cloud.uploadFilesIn(engine: CloudEngine, files: List<File>, parent: String, space: CloudSpace, after: (File, Boolean) -> Unit,
    moves: Map<String, String> = emptyMap(), batch: String = CloudOp.newId(), title: String = "") {
    val all = files.filter { it.isFile }.map { CloudTransfer(CloudOp.newId(), it.name, upload = true, total = it.length(), batch = batch, title = title, safe = space == CloudSpace.Safe) to it }
    val (twice, items) = all.partition { (t, _) -> duplicate(engine, parent, t.name, t.total) }
    transferState.update { it + twice.map { (t, _) -> t.copy(state = CloudTransfer.State.Done, done = t.total, error = SKIPPED).stamped() } + items.map { (t, _) -> t } }
    twice.forEach { (_, f) -> after(f, true) }
    if (items.isEmpty()) return
    CloudService.start(context)
    transferJob(items.map { it.first.id }, space == CloudSpace.Safe) {
        for ((transfer, file) in items) queue.withLock {
            ensureActive()
            if (skipStopped(transfer.id)) { after(file, false); return@withLock }
            set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
            // beta97 (owner: "if some files of the folder already exist in cloud, don't upload the files twice, instead,
            // move the existing files in that uploaded folder"): the cloud's copy moves here instead (asked first).
            moves[file.path]?.let { id -> engine.index.get(id) }?.let { twin ->
                val from = location(space, twin)
                if (runCatching { engine.move(twin.id, parent) }.isSuccess) {
                    set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = msg("Moved here from {} (it was in your cloud already)", from)) }
                    changed(space)
                    after(file, true)
                    return@withLock
                }
            }
            alreadyThere(engine, space, transfer.total) { file.inputStream() }?.let { note ->
                set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = note) }
                after(file, true)
                return@withLock
            }
            val stops = stopsFor(transfer.id)
            val result = runCatching {
                stoppable(transfer.id) {
                    withJournal(engine, transfer.id, space, "file:${file.path}", parent) { journal, resume ->
                        engine.upload(fileSource(file), parent, journal, resume, stops, progressOf(transfer.id))
                    }
                }
            }
            (result.exceptionOrNull() as? CancellationException)?.let { throw it }
            if (result.exceptionOrNull() is RowStoppedException) { after(file, false); return@withLock }
            if (result.isSuccess) { set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }; changed(space) }
            else {
                QeftoLog.w("cloud", "Upload failed (${transfer.total} bytes): ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
                set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
                // beta96: Retry on Backup sends it again.
                retries[transfer.id] = { uploadFilesIn(engine, listOf(file), parent, space, after, batch = batch, title = title) }
            }
            after(file, result.isSuccess)
        }
        sendPreviews()
        settle()
    }
}

/**
 * beta56 (owner): a folder from the Files side goes up whole, as the folder with its sub-folders under [under]
 * (the cloud's "From phone"), each file into the matching cloud folder. Hidden files and folders are left out;
 * a file already in its cloud folder (same name and size) is skipped, so sending a folder again adds only what's
 * new. Returns how many files were queued.
 */
suspend fun Cloud.uploadFolder(folder: File, under: List<String>, from: String = CloudIndex.ROOT, space: CloudSpace = CloudSpace.Cloud,
    after: (File, Boolean) -> Unit = { _, _ -> }, moves: Map<String, String> = emptyMap()): Int {
    val files = kotlinx.coroutines.withContext(Dispatchers.IO) {
        folder.walkTopDown().onEnter { it == folder || !it.name.startsWith(".") }
            .filter { it.isFile && !it.name.startsWith(".") }.toList()
    }
    // beta72: new folders inside a cloud folder follow it (encrypted or not); at the top they're encrypted, as before.
    // beta88: also into the Safe, where everything is encrypted with the Safe's key (kept to the end if it locks).
    val engine = engineFor(space) ?: throw CloudTransferException(if (space == CloudSpace.Safe) msg("The Safe is locked.") else msg("The cloud is locked."))
    val encrypted = engine.encrypts(from)
    if (files.isEmpty()) { ensureFolderIn(engine, under + folder.name, encrypted, from); return 0 }
    val byFolder = files.groupBy { it.parentFile!!.relativeTo(folder).path }.toSortedMap()
    val batch = CloudOp.newId()
    for ((inside, list) in byFolder) {
        val parent = ensureFolderIn(engine, under + folder.name + inside.split(File.separatorChar).filter { it.isNotBlank() }, encrypted, from)
        uploadFilesIn(engine, list, parent, space, after, moves, batch, folder.name)
    }
    QeftoLog.i("cloud", "Folder queued for upload (${files.size} files in ${byFolder.size} folders)")
    return files.size
}

/** A file on the phone's storage as an upload, with its exact size. */
internal fun Cloud.fileSource(file: File, sourceId: String? = null): CloudSource {
    val uri = Uri.fromFile(file)
    val base = source(uri, file.name, sourceId, file.lastModified())
    return CloudSource(base.name, file.length(), base.mime, base.modified, { file.inputStream() }, base.thumbnail,
        base.width, base.height, base.durationMs, base.source)
}

/**
 * beta72: [folder] from the phone goes up whole into the cloud folder [parent] (the Cloud's Upload picker), off the
 * screen's lifetime so leaving the picker doesn't stop it.
 */
fun Cloud.uploadFolderInto(folder: File, parent: String, space: CloudSpace = CloudSpace.Cloud, removeOriginals: Boolean = false,
    moves: Map<String, String> = emptyMap()) {
    // beta88 (owner: "no folder uploading option in the safe"): into the Safe too. With [removeOriginals] (Move),
    // each file is deleted from the phone once it's stored, then the folders it leaves empty. 371: with the file itself; they
    // had one turn of their own in the queue, which could come before the last files' and left empty folders behind.
    val after: (File, Boolean) -> Unit = if (!removeOriginals) { _, _ -> } else { file, stored ->
        if (stored) runCatching { if (dev.nostafobic.qefto.files.PhoneFiles.delete(context, file)) dropEmptied(folder, file.parentFile) }
    }
    // A job of its own too, so the Safe locking while its folders are being made waits for it.
    transferJob(emptyList(), space == CloudSpace.Safe) {
        runCatching { uploadFolder(folder, emptyList(), parent, space, after, moves) }.onSuccess { files ->
            // Nothing in it to wait for: it's in the cloud, so it goes from the phone.
            if (removeOriginals && files == 0) dropEmptied(folder, folder)
        }.onFailure { e ->
            if (e is CancellationException) throw e
            QeftoLog.w("cloud", "Folder upload: ${e.javaClass.simpleName}")
        }
    }
}

/** Deletes [from] and the folders over it, up to [top], as long as there's no file left in them (a hidden one counts). */
private fun dropEmptied(top: File, from: File?) {
    var dir = from
    while (dir != null && dir.startsWith(top) && dir.walkTopDown().none { it.isFile }) {
        // Folders only, and File.delete takes one only with nothing in it, so a file that comes in meanwhile is safe.
        dir.walkBottomUp().filter { it.isDirectory }.forEach { it.delete() }
        dir = dir.parentFile
    }
}

/** Uploads already-built sources (folder backup: rows marked [CloudTransfer.backup]); returns how many succeeded. */
suspend fun Cloud.uploadSources(sources: List<CloudSource>, parent: String, onEach: (CloudSource, Boolean) -> Unit = { _, _ -> },
    stopped: (CloudSource) -> Unit = {}, elsewhere: List<Pair<Cloud, CloudIndex>> = emptyList(), batch: String = "", title: String = ""): Int {
    val engine = engine ?: return 0
    var ok = 0
    for (source in sources) {
        val transfer = CloudTransfer(CloudOp.newId(), source.name, upload = true, total = source.size, backup = true, batch = batch, title = title)
        transferState.update { it + transfer }
        queue.withLock {
            // rc26: its own Stop in Backup came first: this file waits for the next backup pass ([stopped]).
            if (skipStopped(transfer.id)) { stopped(source); return@withLock }
            set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
            // A backed-up photo or file whose content is already in the cloud counts as backed up (beta18).
            alreadyThere(engine, CloudSpace.Cloud, source.size, source.open)?.let { note ->
                ok++
                source.source?.let(::rememberSameContent)
                set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = note) }
                onEach(source, true)
                return@withLock
            }
            // rc34 (N-308, "treated as one"): the same content in another account on this phone counts as backed up too.
            if (elsewhere.isNotEmpty()) runCatching { sameContentElsewhere(elsewhere, source.size, source.open) }.getOrNull()?.let { (other, twin) ->
                QeftoLog.i("backup", "Skipped a file already in another account (${source.size} bytes)")
                ok++
                source.source?.let(::rememberSameContent)
                set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total, error = msg("Same file already in {}'s cloud ({}), skipped", other.named, twin.name)) }
                onEach(source, true)
                return@withLock
            }
            // rc15 (N-281): a backup carries on across runs (a background job stopped by Android, QEFTO closed): the
            // journal is found by the backup's key, and an older version of the same file's journal goes first.
            val from = source.source?.let { "backup:$it" } ?: "backup-once:${transfer.id}"
            runCatching {
                journals.olderVersions(from).forEach { old ->
                    if (journals.claim(old.transfer)) try { if (engine.abandon(old.state)) QeftoLog.i("cloud", "An older version's backup parts were deleted") ; old.file.delete() } finally { journals.release(old.transfer) }
                }
            }
            val stops = stopsFor(transfer.id)
            val result = runCatching {
                stoppable(transfer.id) {
                    withJournal(engine, transfer.id, CloudSpace.Cloud, from, parent) { journal, resume ->
                        engine.upload(source, parent, journal, resume, stops, progressOf(transfer.id))
                    }
                }
            }
            if (result.exceptionOrNull() is RowStoppedException) {
                QeftoLog.i("backup", "One file stopped by its own Stop (${transfer.total} bytes); the backup goes on")
                stopped(source)
                return@withLock
            }
            if (result.isSuccess) {
                ok++; set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }; changed()
                // beta96: known as this phone's backup later (Cloud → Settings → This phone's backups).
                source.source?.let { runCatching { PhoneSpace.rememberMine(context, place, it) } }
            }
            else {
                QeftoLog.w("cloud", "Backup upload failed (${transfer.total} bytes): ${authError(result.exceptionOrNull()!!)}", result.exceptionOrNull())
                set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(result.exceptionOrNull()!!)) }
            }
            onEach(source, result.isSuccess)
        }
    }
    // Backups upload one file per call: the waiting previews go out with the tenth, at the end of the run, or
    // after a quiet 45 seconds.
    if (ok > 0) previewsSoon()
    settle()
    return ok
}

private fun Cloud.previewsSoon() {
    previewTimer?.cancel()
    previewTimer = scope.launch { delay(45_000); sendPreviews() }
}

/** Sends the previews waiting for a pack (beta14), for the Cloud and the Safe, and shows them. */
suspend fun Cloud.sendPreviews() {
    for ((space, engine) in listOf(CloudSpace.Cloud to engine, CloudSpace.Safe to safeEngine)) {
        val e = engine ?: continue
        if (!e.previewsWaiting()) continue
        val sent = runCatching { e.flushPreviews() }
        sent.exceptionOrNull()?.let { QeftoLog.w("cloud", "A preview pack couldn't be sent; it waits for the next try", it) }
        if (sent.isSuccess) { QeftoLog.i("cloud", "Preview pack sent (${space.name})"); changed(space) }
    }
}
