// Cloud › downloads and playback: opening a file, streaming songs and videos, saving to the phone.
// Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import dev.nostafobic.qefto.GrabFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import dev.nostafobic.qefto.cloud.Cloud.Companion.transferKey
import dev.nostafobic.qefto.cloud.Cloud.Companion.VIDEO_AHEAD
import dev.nostafobic.qefto.cloud.Cloud.Companion.SONG_AHEAD
import dev.nostafobic.qefto.cloud.Cloud.Companion.STREAMS_KEPT
import dev.nostafobic.qefto.cloud.Cloud.Companion.STREAMS_BYTES
import dev.nostafobic.qefto.cloud.Cloud.SaveReport

/**
 * Downloads [node] into QEFTO's cache and returns the file (for opening), or throws. The download runs in the
 * cloud's own scope (beta16): leaving the screen that asked for it no longer cancels it (it once failed with
 * "rememberCoroutineScope left the composition"); only Stop all does. Asking again while it runs waits for it.
 * [engine]: the space's, or the one a save out of the Safe began with ([save]).
 */
suspend fun Cloud.fetchToCache(node: CloudNode, space: CloudSpace = CloudSpace.Cloud, engine: CloudEngine? = engineFor(space)): File {
    val key = transferKey(space, node.id)
    val download = synchronized(downloads) {
        downloads[key]?.takeIf { it.isActive } ?: scope.async(start = kotlinx.coroutines.CoroutineStart.LAZY) { fetchNow(node, space, engine) }.also { d ->
            downloads[key] = d
            jobs += d
            d.invokeOnCompletion { synchronized(downloads) { if (downloads[key] === d) downloads.remove(key) }; jobs.remove(d) }
            d.start()
        }
    }
    return download.await()
}

/** Where a file of the Safe is while it's open in Qefto or on its way to the phone; gone once the Safe locks ([dropSafeCopies]). */
private fun Cloud.safeCopies() = place.cache(context, dev.nostafobic.qefto.StorageTidy.SAFE_OPENED)

/**
 * The Safe locks: what was opened from it goes, and a file still on its way to be opened isn't wanted any more. 2.2.1: one
 * being saved to the phone stays until it's saved ([save]); it went too, so the save failed once it was all downloaded.
 */
internal fun Cloud.dropSafeCopies(saves: Boolean = false) {
    val gone = { id: String -> saves || !safeSaves.containsKey(id) }
    synchronized(downloads) { downloads.filterKeys { it.startsWith(transferKey(CloudSpace.Safe, "")) && gone(it.substringAfter(':')) }.values.toList() }.forEach { it.cancel() }
    safeCopies().listFiles()?.forEach { if (gone(it.name)) it.deleteRecursively() }
}

private suspend fun Cloud.fetchNow(asked: CloudNode, space: CloudSpace, from: CloudEngine?): File {
    val engine = from ?: throw CloudTransferException(if (space == CloudSpace.Safe) msg("The Safe is locked.") else msg("The cloud is locked."))
    // A file listed with a temporary id (saved by beta14–16 while its message was still sending): read the list
    // again from Telegram, then download from where the file really is (beta17).
    // A locked Safe's list can't be read any more: its key is wiped.
    val node = if (asked.parts.any(::unsentMessageId) && engineFor(space) === engine) {
        QeftoLog.w("cloud", "File ${asked.id} was listed with a temporary id; reading the list again")
        runCatching { engine.rebuild(); changed(space) }
        engine.index.get(asked.id) ?: asked
    } else asked
    val folder = File(if (space == CloudSpace.Safe) safeCopies() else place.cache(context, "cloud-open"), node.id).apply { mkdirs() }
    val target = File(folder, CloudEngine.sanitize(node.name))
    // rc26: opened again, it counts as new for [StorageTidy.pruneOpened] (newest kept).
    if (target.isFile && target.length() == node.size) return target.also { folder.setLastModified(System.currentTimeMillis()) }
    val transfer = CloudTransfer(CloudOp.newId(), node.name, upload = false, total = node.size, node = transferKey(space, asked.id), safe = space == CloudSpace.Safe,
        batch = downloadSends.tag("") { one -> transferState.value.any { it.batch == one && (it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running) } }.id)
    transferState.update { it + transfer }
    CloudService.start(context)
    try {
        downloadGate.withPermit {
            set(transfer.id) { it.copy(state = CloudTransfer.State.Running) }
            val partial = File(folder, target.name + ".part")
            partial.outputStream().use { out -> engine.download(node, out, progressOf(transfer.id)) }
            if (!partial.renameTo(target)) throw CloudTransferException(msg("Couldn't save {}.", node.name))
            set(transfer.id) { it.copy(state = CloudTransfer.State.Done, done = it.total) }
        }
        // rc26 (owner's 8.37 GB): copies of opened cloud files are kept up to 1 GB, newest first; older ones go.
        if (space == CloudSpace.Cloud) runCatching { dev.nostafobic.qefto.StorageTidy.pruneOpened(folder.parentFile!!, dev.nostafobic.qefto.StorageTidy.OPENED_KEEP, except = target) }
        QeftoLog.i("cloud", "Downloaded ${node.id} (${node.size} bytes, ${node.parts.size} part(s))")
        return target
    } catch (e: Exception) {
        val stopped = e is CancellationException
        // Message ids are logged (never names); a * marks an id that isn't a sent message's, which would be a bug.
        QeftoLog.w("cloud", "Download of ${node.id} ${if (stopped) "stopped" else "failed"} · ${node.size} bytes · parts " +
            node.parts.joinToString { "$it" + if (it and 0xFFFFFL != 0L) "*" else "" } + " · ${authError(e)}", if (stopped) null else e)
        // rc7 (owner: "if I stop a download/upload manually, then don't put them into the failed section"): a stopped
        // download's row goes; only a real failure stays under Failed.
        if (stopped) drop(transfer.id) else set(transfer.id) { it.copy(state = CloudTransfer.State.Failed, error = authError(e)) }
        throw e
    } finally { settle() }
}

// ---------------------------------------------------------------------------------------------
// Streaming (beta32)
// ---------------------------------------------------------------------------------------------

/**
 * A reader for streaming node [id] of [space] (see [CloudReader]). Waits up to 20 s for the cloud to open (a
 * song resumed right after QEFTO starts); the Safe must already be open.
 */
suspend fun Cloud.streamReader(space: CloudSpace, id: String): CloudReader {
    val key = "${space.name}:$id"
    synchronized(readers) { readers[key] }?.let { return it }
    val engine = engineFor(space) ?: run {
        if (space == CloudSpace.Safe) throw CloudLockedException(msg("The Safe is locked."))
        resume()
        if (!awaitReady(20_000)) throw CloudLockedException(msg("Open your cloud first."))
        engineFor(space) ?: throw CloudLockedException(msg("Open your cloud first."))
    }
    val node = engine.index.get(id)?.takeIf { !it.folder } ?: throw CloudTransferException(msg("This file isn't in your cloud any more."))
    // Videos need more coming ahead than songs (beta33): several MB a second at higher qualities.
    val reader = engine.reader(node, ahead = if (node.kind == CloudNode.Kind.Video) VIDEO_AHEAD else SONG_AHEAD)
    val dropped = synchronized(readers) {
        readers[key]?.let { return it }
        readers[key] = reader
        val old = ArrayList<CloudReader>()
        // At most six files, and (videos being big) at most 1.5 GB of them. Never one being played or the two
        // newest (playing and next): beta33 dropped a playing video's copy when the next one was readied (beta35).
        while (readers.size > 2 && (readers.size > STREAMS_KEPT || readers.values.sumOf { it.length } > STREAMS_BYTES)) {
            val spare = readers.entries.toList().dropLast(2).firstOrNull { it.value.users.get() == 0 } ?: break
            readers.remove(spare.key); old += spare.value
        }
        old
    }
    QeftoLog.i("cloud", "Streaming ${node.id} (${node.size} bytes, ${node.parts.size} part(s))")
    val backend = backend
    if (dropped.isNotEmpty() && backend != null) scope.launch { dropped.forEach { r -> r.node.parts.forEach { runCatching { backend.release(it) } } } }
    return reader
}

/** Fetches the start of the song at [uri] ahead of time, so Next starts at once (beta32). Replaces the last one asked. */
fun Cloud.warmStream(uri: android.net.Uri) {
    val (space, id) = CloudStreams.parse(uri) ?: return
    warming?.cancel()
    warming = scope.launch {
        runCatching {
            val reader = streamReader(space, id)
            reader.users.incrementAndGet()
            try { reader.warm(0) } finally { reader.users.decrementAndGet() }
        }
    }
}

@Volatile private var connectionWarmed = 0L

/**
 * Opens the connection to where Telegram keeps the cloud's files (beta35), by reading [node]'s first bytes, when a
 * list of songs or videos is shown: the first song tapped then doesn't wait for that connection. At most every
 * five minutes, and only a few kilobytes.
 */
fun Cloud.warmConnection(space: CloudSpace, node: CloudNode) {
    val now = System.currentTimeMillis()
    if (now - connectionWarmed < 300_000) return
    connectionWarmed = now
    scope.launch { runCatching { streamReader(space, node.id).warmHeader() }.onFailure { connectionWarmed = 0 } }
}

/** The cloud file a `qefto-cloud://` address points at, if the cloud is open. */
fun Cloud.nodeFor(uri: android.net.Uri): Pair<CloudSpace, CloudNode>? {
    val (space, id) = CloudStreams.parse(uri) ?: return null
    return engineFor(space)?.index?.get(id)?.let { space to it }
}

internal fun Cloud.dropStreams(space: CloudSpace? = null) {
    warming?.cancel()
    synchronized(readers) { if (space == null) readers.clear() else readers.keys.removeAll { it.startsWith(space.name + ":") } }
}

/** A Safe image, decrypted into memory only (never written to storage). */
suspend fun Cloud.safeImage(node: CloudNode): Bitmap? {
    val engine = safeEngine ?: return null
    val out = java.io.ByteArrayOutputStream()
    engine.download(node, out)
    val bytes = out.toByteArray()
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= 2048 || bounds.outHeight / (sample * 2) >= 2048) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }).also { bytes.fill(0) }
}

/** Saves [node] to the phone (Downloads / Qefto / Cloud, or the chosen folder). */
/**
 * Downloads [node] and saves it in the phone's Cloud folder; finishes even if the screen that asked is left. 2.2.1: and even
 * if the Safe locks meanwhile, as an upload into it does (N-196). It needs only the file's own key, which came with [node]:
 * the Safe's is wiped as it locks, and nothing else of it can be opened with [engine]. The copy made on the way goes as
 * soon as the file is saved.
 */
suspend fun Cloud.save(node: CloudNode, destination: dev.nostafobic.qefto.Destination, space: CloudSpace = CloudSpace.Cloud,
    inside: List<String> = emptyList(), engine: CloudEngine? = engineFor(space)): dev.nostafobic.qefto.SavedFile =
    scope.async {
        // beta94 (owner: saving from the cloud made a second copy of a file already on the phone): the same name and
        // size already in Downloads / Qefto / Cloud is that file; nothing is downloaded.
        // rc2: [inside] is the path of a saved folder's file under Cloud (the folder's own name first).
        withContext(Dispatchers.IO) { GrabFiles.existing(context, destination.copy(section = "Cloud"), node.name, node.size, inside) }?.let { return@async it }
        val safe = space == CloudSpace.Safe
        if (safe) safeSaves.merge(node.id, 1, Int::plus)
        try {
            val file = fetchToCache(node, space, engine)
            withContext(Dispatchers.IO) { GrabFiles.publish(context, file, destination.copy(section = "Cloud"), node.name, inside) }
                // rc26 (owner's 8.37 GB): it's in Downloads now, so the copy fetched for it doesn't stay in QEFTO's cache too.
                .also { if (!safe) runCatching { file.parentFile?.deleteRecursively() } }
        } finally {
            if (safe) {
                safeSaves.computeIfPresent(node.id) { _, n -> (n - 1).takeIf { it > 0 } }
                // It locked while this was on its way, and left the copy for it.
                if (safeEngine == null) dropSafeCopies()
            }
        }
    }.also { d -> jobs += d; d.invokeOnCompletion { jobs.remove(d) } }.await()

/**
 * rc7 (owner: tapping download showed "Saved 0 of 1" while the download went on): saves [files] one by one on
 * QEFTO's own scope, so leaving the screen that asked (to watch it on Backup) no longer ends the count as a
 * failure; a file the user stopped is counted as stopped, not failed. [done] runs on the main thread.
 */
fun Cloud.saveAll(files: List<Pair<CloudNode, List<String>>>, destination: dev.nostafobic.qefto.Destination, space: CloudSpace,
    done: (SaveReport) -> Unit) {
    // The Safe's as it is now: what was asked for is saved, also what's still waiting its turn when it locks.
    val engine = engineFor(space)
    scope.launch {
        var saved = 0; var already = 0; var failed = 0; var error: String? = null
        for ((node, inside) in files) {
            try { if (save(node, destination, space, inside, engine).existed) already++; saved++ }
            // Stopped (Stop all): this one and the ones after it aren't saved, and aren't failures.
            catch (e: CancellationException) { if (!isActive) throw e; break }
            catch (e: Exception) { failed++; if (error == null) error = e.message ?: msg("Couldn't save {}.", node.name) }
        }
        val report = SaveReport(files.size, saved, already, files.size - saved - failed, error)
        withContext(Dispatchers.Main) { done(report) }
    }
}

/**
 * rc26 (owner: "what's the reason behind this huge storage consumption?"): TDLib keeps what it fetched (every video
 * streamed, every part read) in QEFTO's cache until told otherwise. Trimmed to [TELEGRAM_CACHE_KEEP] at most every
 * six hours when nothing is moving; [manual] (Settings › Clear downloaded copies) empties it. [done] gets the bytes
 * left, or null when transfers or playback are running (then nothing is touched).
 */
fun Cloud.trimTelegramCache(manual: Boolean = false, done: (Long?) -> Unit = {}) {
    val prefs = context.getSharedPreferences(place.name("cloud-cache"), android.content.Context.MODE_PRIVATE)
    val now = System.currentTimeMillis()
    if (!manual && now - prefs.getLong("trimmed", 0) < TRIM_EVERY_MS) return
    // 2.0.1 (owner): with "Clear copies after I leave" on, that clears them; the every-few-hours trim is for when it's off.
    if (!manual && CopiesAutoClear.enabled(context)) return
    val busy = transferState.value.any { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running } ||
        synchronized(readers) { readers.values.any { it.users.get() > 0 } }
    val tdlib = telegram
    if (busy || tdlib == null) { if (manual) done(null); return }
    scope.launch {
        val left = runCatching {
            // rc34 (N-308): the 512 MB is shared by every account on this phone.
            if (manual) tdlib.trimCache(0, 0, 0) else tdlib.trimCache(telegramCacheShare(CloudAccounts.all(context).size), 2 * 24 * 3600, 3600)
        }.onFailure { QeftoLog.w("storage", "Telegram's cache couldn't be trimmed: ${it.javaClass.simpleName}") }.getOrNull()
        if (left != null) {
            prefs.edit().putLong("trimmed", now).apply()
            QeftoLog.i("storage", "Telegram's cache trimmed${if (manual) " (asked)" else ""}: ${dev.nostafobic.qefto.StorageTidy.size(left)} left")
        }
        withContext(Dispatchers.Main) { done(left) }
    }
}

/** rc26: what Telegram's cache may keep between trims (recent videos play again sooner), and how often it's trimmed. */
const val TELEGRAM_CACHE_KEEP = 512L shl 20

/** rc34 (N-308): each account's part of [TELEGRAM_CACHE_KEEP] when [accounts] share it. */
internal fun telegramCacheShare(accounts: Int): Long = TELEGRAM_CACHE_KEEP / accounts.coerceAtLeast(1)
private const val TRIM_EVERY_MS = 6L * 3600 * 1000

