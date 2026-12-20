package dev.nostafobic.qefto

import android.content.Context
import java.io.File
import java.util.Locale

/**
 * rc26 (owner: "what's the reason behind this huge storage consumption?", with Android saying Data 8.37 GB, Cache 0 B):
 * QEFTO's own storage on this phone, kept small and accounted for in the beta log.
 *
 * What it was: a file shared into QEFTO Cloud from another app is first copied into QEFTO's private files ([SHARED]),
 * so its upload can carry on after QEFTO closes. An upload carried on after a restart, or stopped, never deleted that
 * copy, and Clear cache can't reach QEFTO's files (their log: an 8.8 GB video carried on at 12:16; 8.23 GiB plus about
 * 140 MB of QEFTO's own data is the 8.37 "GB" Android showed, in GiB). Now the copy goes when its upload finishes or
 * stops, and anything left behind goes at the next start. Copies of opened cloud files are capped ([OPENED_KEEP]),
 * and Telegram's own cache is trimmed by `Cloud.trimTelegramCache`.
 */
object StorageTidy {
    /** Files shared into QEFTO Cloud from other apps, waiting to upload (in QEFTO's files). */
    const val SHARED = "share-cloud"
    /** rc28: readable copies of opened Safe files, in the cache; never kept past the Safe's lock or QEFTO's process. */
    const val SAFE_OPENED = "safe-open"
    /** Copies of opened cloud files kept in the cache (cloud-open), newest first. */
    const val OPENED_KEEP = 1L shl 30

    /**
     * At start, off the main thread: removes what no upload can use any more (only what was there before this start,
     * so nothing a running upload is writing), then writes where QEFTO's storage goes to the beta log.
     */
    fun run(context: Context) {
        val app = context.applicationContext
        val started = System.currentTimeMillis()
        Thread({
            runCatching {
                // rc32 (N-305): every account's folders ([AccountPlace]); the first account's are today's.
                val places = dev.nostafobic.qefto.cloud.CloudAccounts.all(app).map { dev.nostafobic.qefto.cloud.AccountPlace(it) }
                val freed = sweepShared(app.filesDir, started, places.map { it.files(app, "cloud-uploads") }) +
                    places.sumOf { place ->
                        sweepWork(File(place.cache(app, "tdlib"), "documents/qefto-upload"), started) +
                            sweepWork(place.cache(app, "move"), started) +
                            // rc28 (security check): opened Safe files, readable copies, go when the Safe locks; when
                            // Android closed QEFTO with the Safe open they stayed, so they go at the next start too.
                            sweepWork(place.cache(app, SAFE_OPENED), started) +
                            pruneOpened(place.cache(app, "cloud-open"), OPENED_KEEP / places.size)
                    }
                if (freed > 0) QeftoLog.i("storage", "Removed ${size(freed)} that nothing used any more")
                QeftoLog.i("storage", breakdown(app))
            }.onFailure { QeftoLog.w("storage", "Couldn't tidy Qefto's storage: ${it.javaClass.simpleName}") }
        }, "qefto-storage").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    /**
     * Shared copies in [filesDir] made before [before] that no upload journal reads from any more (their upload
     * finished, was stopped, or won't carry on), and the folders they leave empty. Returns the bytes freed.
     */
    fun sweepShared(filesDir: File, before: Long, journals: List<File> = listOf(File(filesDir, "cloud-uploads"))): Long {
        val root = File(filesDir, SHARED).takeIf { it.isDirectory } ?: return 0
        // rc32: a copy any account's upload still reads from stays.
        val wanted = journals.flatMap { journalSources(it) }.toSet()
        var freed = 0L
        root.listFiles().orEmpty().filter { it.lastModified() < before }.forEach { batch ->
            batch.walkBottomUp().forEach { f ->
                when {
                    f.isFile && "file:${f.path}" !in wanted -> { val n = f.length(); if (f.delete()) freed += n }
                    f.isDirectory && f.listFiles().isNullOrEmpty() -> f.delete()
                }
            }
        }
        return freed
    }

    /** Where every upload journal in [dir] reads its file from ("file:…", "uri:…", "backup:…"). */
    internal fun journalSources(dir: File): Set<String> = dir.listFiles().orEmpty().filter { it.name.endsWith(".json") }
        .mapNotNull { runCatching { org.json.JSONObject(it.readText()).optString("from").takeIf(String::isNotEmpty) }.getOrNull() }.toSet()

    /** Work folders in [dir] left by a QEFTO that closed mid-way (made before [before]); nothing carries on from them. */
    fun sweepWork(dir: File, before: Long): Long {
        var freed = 0L
        dir.listFiles().orEmpty().filter { it.lastModified() < before }.forEach { old ->
            val n = old.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (old.deleteRecursively()) freed += n
        }
        return freed
    }

    /**
     * Opened cloud files beyond [keep] bytes, oldest first (each is one folder); [except] and any still downloading
     * (a ".part" inside) stay. Returns the bytes freed.
     */
    fun pruneOpened(dir: File, keep: Long, except: File? = null): Long {
        val folders = dir.listFiles().orEmpty().filter { it.isDirectory && it.listFiles().orEmpty().none { f -> f.name.endsWith(".part") } }
            .map { it to it.walkTopDown().filter { f -> f.isFile }.sumOf { f -> f.length() } }
            .sortedByDescending { it.first.lastModified() }
        var total = 0L
        var freed = 0L
        for ((folder, bytes) in folders) {
            total += bytes
            if (total > keep && (except == null || !except.path.startsWith(folder.path + File.separator))) {
                if (folder.deleteRecursively()) { freed += bytes; total -= bytes }
            }
        }
        return freed
    }

    /** "files 140 MB (tdlib 40 MB, …) · cache …": QEFTO's own folders only, never a file's name. */
    fun breakdown(context: Context): String {
        val places = listOfNotNull(
            "files" to context.filesDir, "cache" to context.cacheDir, "no-backup" to context.noBackupFilesDir,
            "databases" to context.getDatabasePath("x").parentFile,
            context.getExternalFilesDir(null)?.let { "external" to it }, context.externalCacheDir?.let { "external cache" to it })
        return "Qefto's storage: " + places.joinToString(" · ") { (label, dir) ->
            val parts = dir?.listFiles().orEmpty().map { it.name to it.walkTopDown().filter { f -> f.isFile }.sumOf { f -> f.length() } }
                .sortedByDescending { it.second }
            // Only QEFTO's own folders are named; a loose file could carry the name of one of yours.
            val folders = dir?.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }.toSet()
            val big = parts.filter { it.first in folders && it.second >= 1L shl 20 }.take(5).joinToString { "${it.first} ${size(it.second)}" }
            "$label ${size(parts.sumOf { it.second })}" + if (big.isNotEmpty()) " ($big)" else ""
        }
    }

    fun size(bytes: Long): String = when {
        bytes >= 1L shl 30 -> "%.2f GB".format(Locale.ROOT, bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> "${bytes shr 20} MB"
        else -> "${bytes shr 10} KB"
    }
}
