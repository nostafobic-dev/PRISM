package dev.nostafobic.qefto.files

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.webkit.MimeTypeMap
import androidx.core.graphics.drawable.toBitmap
import dev.nostafobic.qefto.PictureMemory
import dev.nostafobic.qefto.PreviewCache
import dev.nostafobic.qefto.PreviewSize
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

/** What kind of file this is, for icons, categories and sorting by type. */
enum class FileKind { Folder, Image, Video, Audio, Document, Archive, Apk, Other }

/** A file or folder on the phone's shared storage. */
data class PhoneFile(val path: String, val name: String, val size: Long, val modified: Long, val folder: Boolean, val mime: String = "") {
    val file get() = File(path)
    val kind: FileKind get() = if (folder) FileKind.Folder else PhoneFiles.kind(name, mime)
    val hidden get() = name.startsWith('.')
}

/** The Files side's sections of the phone. */
enum class Category(val label: String) {
    Images(msg("Images")), Videos(msg("Videos")), Audio(msg("Audio")), Documents(msg("Documents")), Archives(msg("Archives")), Apks(msg("APKs"));
}

/** Sort order: field and direction, written like "size" or "-date". */
data class FileSort(val by: String = "name", val descending: Boolean = false) {
    val key get() = (if (descending) "-" else "") + by
    companion object {
        fun of(key: String) = FileSort(key.removePrefix("-").takeIf { it in listOf("name", "size", "date", "type") } ?: "name", key.startsWith("-"))
    }
}

/**
 * The phone's files for the Files side (N-41): folders, categories, search, large files and duplicates. Reads use
 * Android's media index where it can (fast) and the file system for folders. Needs "All files access", which
 * QEFTO already uses for custom download folders; nothing here leaves the phone.
 */
object PhoneFiles {
    val granted get() = runCatching { accessCheck() }.getOrDefault(false)
    /** Android's "All files access" check; tests answer it themselves (Robolectric can't). */
    internal var accessCheck: () -> Boolean = { Environment.isExternalStorageManager() }
    val root: File get() = Environment.getExternalStorageDirectory()

    fun kind(name: String, mime: String = ""): FileKind {
        val type = mime.ifBlank { mimeOf(name) }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            ext == "apk" || ext == "apks" || ext == "xapk" -> FileKind.Apk
            type.startsWith("image/") -> FileKind.Image
            type.startsWith("video/") -> FileKind.Video
            type.startsWith("audio/") -> FileKind.Audio
            ext in ARCHIVES -> FileKind.Archive
            ext in DOCUMENTS || type.startsWith("text/") -> FileKind.Document
            else -> FileKind.Other
        }
    }

    fun mimeOf(name: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.US)) ?: ""

    fun sorted(files: List<PhoneFile>, sort: FileSort): List<PhoneFile> {
        val order = when (sort.by) {
            "size" -> compareBy<PhoneFile> { it.size }
            "date" -> compareBy { it.modified }
            "type" -> compareBy<PhoneFile> { it.kind.ordinal }.thenBy { it.name.substringAfterLast('.', "").lowercase(Locale.US) }
            else -> compareBy { it.name.lowercase(Locale.ROOT) }
        }
        // Folders stay above files whichever way the list is sorted.
        return files.sortedWith(compareBy<PhoneFile> { !it.folder }.then(if (sort.descending) order.reversed() else order))
    }

    /** One folder's contents. */
    suspend fun list(folder: File, hidden: Boolean, sort: FileSort): List<PhoneFile> = withContext(Dispatchers.IO) {
        val children = folder.listFiles().orEmpty().filter { hidden || !it.name.startsWith('.') }
        sorted(children.map { f ->
            PhoneFile(f.path, f.name, if (f.isDirectory) f.list()?.size?.toLong() ?: 0 else f.length(), f.lastModified(), f.isDirectory)
        }, sort)
    }

    /** Space on the phone's shared storage: used and total bytes. */
    fun space(): Pair<Long, Long> = runCatching {
        val stat = StatFs(root.path)
        (stat.totalBytes - stat.availableBytes) to stat.totalBytes
    }.getOrDefault(0L to 0L)

    private val filesUri get() = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

    /** Files from the media index matching [selection], newest first unless sorted later. */
    private fun query(context: Context, selection: String?, args: Array<String>?, limit: Int, order: String = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"): List<PhoneFile> {
        val out = ArrayList<PhoneFile>()
        @Suppress("DEPRECATION")
        val columns = arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.MIME_TYPE)
        val notFolder = "${MediaStore.MediaColumns.SIZE} > 0"
        runCatching {
            context.contentResolver.query(filesUri, columns, if (selection == null) notFolder else "($selection) AND $notFolder", args, order)?.use { c ->
                while (c.moveToNext() && out.size < limit) {
                    val path = c.getString(0) ?: continue
                    val name = c.getString(1) ?: path.substringAfterLast('/')
                    out += PhoneFile(path, name, c.getLong(2), c.getLong(3) * 1000, false, c.getString(4).orEmpty())
                }
            }
        }
        return out
    }

    private fun selection(category: Category): Pair<String, Array<String>> = when (category) {
        Category.Images -> "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?" to arrayOf("image/%")
        Category.Videos -> "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?" to arrayOf("video/%")
        Category.Audio -> "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?" to arrayOf("audio/%")
        Category.Documents -> DOCUMENTS.joinToString(" OR ") { "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" } to DOCUMENTS.map { "%.$it" }.toTypedArray()
        Category.Archives -> ARCHIVES.joinToString(" OR ") { "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" } to ARCHIVES.map { "%.$it" }.toTypedArray()
        Category.Apks -> "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?" to arrayOf("%.apk", "%.apks")
    }

    suspend fun category(context: Context, category: Category, sort: FileSort, hidden: Boolean, limit: Int = 3000): List<PhoneFile> = withContext(Dispatchers.IO) {
        val (where, args) = selection(category)
        sorted(query(context, where, args, limit).filter { hidden || "/." !in it.path }, sort)
    }

    /** beta77 (photo albums): every photo and video on the phone, newest first, without the lists' limit. */
    suspend fun media(context: Context, hidden: Boolean): List<PhoneFile> = withContext(Dispatchers.IO) {
        query(context, "${MediaStore.MediaColumns.MIME_TYPE} LIKE ? OR ${MediaStore.MediaColumns.MIME_TYPE} LIKE ?", arrayOf("image/%", "video/%"), 200_000)
            .filter { (hidden || "/." !in it.path) && "/Android/data/" !in it.path }
    }

    /** How many files each category holds and their total size. */
    suspend fun summary(context: Context): Map<Category, Pair<Int, Long>> = withContext(Dispatchers.IO) {
        Category.entries.associateWith { category ->
            val (where, args) = selection(category)
            var count = 0; var bytes = 0L
            runCatching {
                context.contentResolver.query(filesUri, arrayOf(MediaStore.MediaColumns.SIZE), "($where) AND ${MediaStore.MediaColumns.SIZE} > 0", args, null)?.use { c ->
                    while (c.moveToNext()) { count++; bytes += c.getLong(0) }
                }
            }
            count to bytes
        }
    }

    /** Files and folders whose names contain [text]. */
    suspend fun search(context: Context, text: String, hidden: Boolean, limit: Int = 400): List<PhoneFile> = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.length < 2) return@withContext emptyList()
        val escaped = clean.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        query(context, "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'", arrayOf("%$escaped%"), limit)
            .filter { hidden || "/." !in it.path }
    }

    /** The biggest files over [minBytes], biggest first. */
    suspend fun large(context: Context, minBytes: Long, limit: Int = 300): List<PhoneFile> = withContext(Dispatchers.IO) {
        query(context, "${MediaStore.MediaColumns.SIZE} >= ?", arrayOf(minBytes.toString()), limit, "${MediaStore.MediaColumns.SIZE} DESC")
    }

    /**
     * Groups of identical files (N-41). Files of the same size are compared by a quick fingerprint of their start and
     * end, then by their full SHA-256, so different files are never grouped. Cancellable; [progress] gets checked/total.
     */
    suspend fun duplicates(context: Context, minBytes: Long = 4096, progress: (Int, Int) -> Unit = { _, _ -> }): List<List<PhoneFile>> =
        withContext(Dispatchers.IO) {
            val all = query(context, "${MediaStore.MediaColumns.SIZE} >= ?", arrayOf(minBytes.toString()), 200_000, "${MediaStore.MediaColumns.SIZE} DESC")
                .filter { "/Android/data/" !in it.path && "/Android/obb/" !in it.path && File(it.path).isFile }
            identical(all, progress)
        }

    /** Groups [files] whose contents are exactly the same (same size, same quick fingerprint, same SHA-256). */
    internal suspend fun identical(files: List<PhoneFile>, progress: (Int, Int) -> Unit = { _, _ -> }): List<List<PhoneFile>> {
        val sameSize = files.groupBy { it.size }.values.filter { it.size > 1 }
        val total = sameSize.sumOf { it.size }
        var checked = 0
        val groups = ArrayList<List<PhoneFile>>()
        for (candidates in sameSize) {
            coroutineContext.ensureActive()
            val byQuick = candidates.groupBy { runCatching { quickPrint(File(it.path)) }.getOrNull() }.filterKeys { it != null }.values.filter { it.size > 1 }
            for (group in byQuick) {
                val byFull = group.groupBy { coroutineContext.ensureActive(); runCatching { sha256(File(it.path)) }.getOrNull() }
                    .filterKeys { it != null }.values.filter { it.size > 1 }
                groups += byFull
            }
            checked += candidates.size
            progress(checked, total)
        }
        return groups.sortedByDescending { g -> g.first().size * (g.size - 1) }
    }

    /** Size, the first 64 KB and the last 64 KB: cheap, and different files almost always differ here. */
    private fun quickPrint(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            val buffer = ByteArray(64 * 1024)
            digest.update(length.toString().toByteArray())
            val head = raf.read(buffer).coerceAtLeast(0); digest.update(buffer, 0, head)
            if (length > buffer.size) { raf.seek(length - buffer.size); val tail = raf.read(buffer).coerceAtLeast(0); digest.update(buffer, 0, tail) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1 shl 16).use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) { coroutineContext.ensureActive(); val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Deletes [file] (folders with everything in them) and tells the media index. */
    fun delete(context: Context, file: File): Boolean {
        val ok = if (file.isDirectory) file.deleteRecursively() else file.delete()
        @Suppress("DEPRECATION")
        if (ok) runCatching { context.contentResolver.delete(filesUri, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(file.path)) }
        return ok
    }

    /**
     * 2.0.1 part 2: [delete], a file at a time (deepest first), so a big folder can say how far it is ([moved] gets each
     * file's bytes) and a cancel stops it between two files. True when all of it went.
     */
    suspend fun deleteCounting(context: Context, file: File, moved: (Long) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        if (!file.isDirectory) {
            val size = file.length()
            return@withContext delete(context, file).also { if (it) moved(size) }
        }
        var ok = true
        for (item in file.walkBottomUp()) {
            coroutineContext.ensureActive()
            if (item == file) break
            val size = if (item.isFile) item.length() else 0L
            if (item.delete()) { if (size > 0) moved(size) } else ok = false
        }
        delete(context, file) && ok
    }

    /**
     * What already has [name] in [folder], if anything. 2.2.1: not [except] itself, which the phone's storage also finds under
     * the name in other capitals, so "photo" couldn't become "Photo".
     */
    fun taken(folder: File, name: String, except: File? = null): File? = File(folder, name.trim()).takeIf { there ->
        name.isNotBlank() && there.exists() && (except == null || !runCatching { java.nio.file.Files.isSameFile(there.toPath(), except.toPath()) }.getOrDefault(there == except))
    }

    /** Renames within the same folder; returns the new file or null. */
    fun rename(context: Context, file: File, name: String): File? {
        val clean = name.trim()
        if (clean.isEmpty() || '/' in clean) return null
        val target = File(file.parentFile, clean)
        if (taken(file.parentFile ?: return null, clean, except = file) != null || !file.renameTo(target)) return null
        rescan(context, file.path, target.path)
        return target
    }

    /** [name] in [folder], or "name (2).ext", "name (3).ext"… if that's taken. */
    fun freeName(folder: File, name: String): File {
        var target = File(folder, name)
        if (!target.exists()) return target
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty() || base == name) "" else ".$it" }
        var n = 2
        while (target.exists()) { target = File(folder, "$base ($n)$ext"); n++ }
        return target
    }

    /**
     * Copies [file] (a folder with everything in it) into [folder] under a free name (beta22). Cancellable between
     * files; a half-copied file is removed. Returns the copy, or null. rc20: [moved] hears each block written.
     */
    suspend fun copyInto(context: Context, file: File, folder: File, moved: (Long) -> Unit = {}): File? = withContext(Dispatchers.IO) {
        if (folder.canonicalPath.startsWith(file.canonicalPath + File.separator) || folder.canonicalPath == file.canonicalPath) return@withContext null
        val target = freeName(folder, file.name)
        val ok = runCatching { copy(file, target, moved) }.getOrElse { e -> target.deleteRecursively(); if (e is kotlinx.coroutines.CancellationException) throw e; false }
        if (ok) rescanTree(context, target)
        target.takeIf { ok }
    }

    private suspend fun copy(from: File, to: File, moved: (Long) -> Unit): Boolean {
        coroutineContext.ensureActive()
        if (from.isDirectory) {
            if (!to.mkdirs()) return false
            return from.listFiles().orEmpty().all { copy(it, File(to, it.name), moved) }
        }
        try {
            from.inputStream().use { input -> to.outputStream().use { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) { coroutineContext.ensureActive(); val n = input.read(buffer); if (n < 0) break; output.write(buffer, 0, n); moved(n.toLong()) }
            } }
        } catch (e: Exception) { to.delete(); throw e }
        to.setLastModified(from.lastModified())
        return true
    }

    /** Moves [file] into [folder] under a free name (beta22): a rename on the same storage, else a copy then delete. */
    suspend fun moveInto(context: Context, file: File, folder: File, moved: (Long) -> Unit = {}): File? = withContext(Dispatchers.IO) {
        if (file.parentFile?.canonicalPath == folder.canonicalPath) return@withContext file
        if (folder.canonicalPath.startsWith(file.canonicalPath + File.separator) || folder.canonicalPath == file.canonicalPath) return@withContext null
        val target = freeName(folder, file.name)
        if (file.renameTo(target)) { moved(sizeOf(listOf(target))); forget(context, file); rescanTree(context, target); return@withContext target }
        val copied = copyInto(context, file, folder, moved) ?: return@withContext null
        if (!delete(context, file)) return@withContext copied
        copied
    }

    /**
     * Packs [files] (folders with everything in them) into a ZIP named [name] in [folder] (beta22). Cancellable; a
     * half-written archive is removed. Returns the archive, or null. rc20: [moved] hears each block read.
     */
    suspend fun zip(context: Context, files: List<File>, folder: File, name: String, moved: (Long) -> Unit = {}): File? = withContext(Dispatchers.IO) {
        val target = freeName(folder, if (name.endsWith(".zip", true)) name else "$name.zip")
        val running = coroutineContext
        val ok = try {
            java.util.zip.ZipOutputStream(target.outputStream().buffered()).use { zip ->
                fun add(file: File, path: String) {
                    running.ensureActive()
                    if (file.canonicalPath == target.canonicalPath) return
                    if (file.isDirectory) {
                        zip.putNextEntry(java.util.zip.ZipEntry("$path/")); zip.closeEntry()
                        file.listFiles().orEmpty().forEach { add(it, "$path/${it.name}") }
                    } else {
                        zip.putNextEntry(java.util.zip.ZipEntry(path).apply { time = file.lastModified() })
                        file.inputStream().use { input ->
                            val buffer = ByteArray(256 * 1024)
                            while (true) { running.ensureActive(); val n = input.read(buffer); if (n < 0) break; zip.write(buffer, 0, n); moved(n.toLong()) }
                        }
                        zip.closeEntry()
                    }
                }
                files.forEach { add(it, it.name) }
            }
            true
        } catch (e: Exception) { target.delete(); if (e is kotlinx.coroutines.CancellationException) throw e; false }
        if (ok) rescan(context, target.path)
        target.takeIf { ok }
    }

    /** Total bytes of [files], folders counted with everything in them. */
    suspend fun sizeOf(files: List<File>): Long = withContext(Dispatchers.IO) {
        files.sumOf { f -> if (f.isDirectory) f.walkTopDown().filter { it.isFile }.sumOf { it.length() } else f.length() }
    }

    private fun forget(context: Context, file: File) {
        @Suppress("DEPRECATION")
        runCatching { context.contentResolver.delete(filesUri, "${MediaStore.MediaColumns.DATA} = ?", arrayOf(file.path)) }
    }

    private fun rescanTree(context: Context, root: File) {
        val paths = if (root.isDirectory) root.walkTopDown().filter { it.isFile }.take(2000).map { it.path }.toList() else listOf(root.path)
        if (paths.isNotEmpty()) rescan(context, *paths.toTypedArray())
    }

    fun makeFolder(parent: File, name: String): File? {
        val clean = name.trim()
        if (clean.isEmpty() || '/' in clean) return null
        return File(parent, clean).takeIf { !it.exists() && it.mkdirs() }
    }

    private fun rescan(context: Context, vararg paths: String) =
        android.media.MediaScannerConnection.scanFile(context, paths, null, null)

    // beta91: counted in bytes; N-365: as many as suit the phone, and given back when Android asks (PictureMemory).
    @Volatile private var kept: PreviewCache? = null
    private fun thumbs(context: Context) = kept ?: synchronized(this) { kept ?: PictureMemory.previews("files", PictureMemory.budget(context).files).also { kept = it } }

    /** 2.2.1: [path]'s preview if a list or grid has just shown it, else null; nothing is read for it. */
    internal fun keptThumbnail(context: Context, path: String): Bitmap? = thumbs(context).get(path, 1)

    /**
     * A small preview for images, videos and APKs, big enough for [size], cached in memory. N-365: a few are made at
     * once, not one for every tile a fling passes; tiles gone before their turn are skipped.
     */
    internal suspend fun thumbnail(context: Context, file: PhoneFile, size: PreviewSize = PreviewSize.Tile): Bitmap? {
        val thumbs = thumbs(context)
        val px = size.px(context).coerceAtMost(THUMB_PX)
        thumbs.get(file.path, px)?.let { return it }
        return withContext(PictureMemory.decoding) {
            thumbs.get(file.path, px)?.let { return@withContext it }
            // Android fits a video's frame inside this box: wide enough that a 16:9 one is [px] high.
            val box = (px * 16 / 9).coerceAtMost(THUMB_PX).let { Size(it, it) }
            var serves = px
            val bitmap = runCatching {
                when (file.kind) {
                    FileKind.Image -> picturePreview(file.file, px)?.also { serves = PictureMemory.serves(it, px) }
                        ?: android.media.ThumbnailUtils.createImageThumbnail(file.file, box, null)
                    FileKind.Video -> android.media.ThumbnailUtils.createVideoThumbnail(file.file, box, null)
                    FileKind.Apk -> context.packageManager.getPackageArchiveInfo(file.path, 0)?.applicationInfo?.let { info ->
                        info.sourceDir = file.path; info.publicSourceDir = file.path
                        info.loadIcon(context.packageManager).toBitmap(96, 96)
                    }
                    else -> null
                }
            }.getOrNull()
            // An app's icon is the same everywhere.
            bitmap?.also { thumbs.put(file.path, it, if (file.kind == FileKind.Apk) Int.MAX_VALUE else serves) }
        }
    }

    /**
     * The biggest a file's preview is made, its short side (beta91: was 144 px; beta94: tiles are square crops three to a
     * row, about 410 px wide on a 1280 px screen). N-365: a smaller screen's are as big as its own tiles ([PreviewSize]).
     */
    internal const val THUMB_PX = 480

    /**
     * beta94 (owner: "in the files side, the image preview quality is a little low. But cloud image preview is fine"):
     * a picture's preview decoded from the picture itself, its short side [px]. Android's ThumbnailUtils takes the small
     * preview a camera stores inside the photo (often 320 × 240) and stretches it to the tile, which looked soft next to
     * the cloud's previews (made from the photo). Turned the way the photo says (ImageDecoder reads that itself).
     */
    internal fun picturePreview(file: File, px: Int): Bitmap? =
        runCatching { PictureMemory.decode(android.graphics.ImageDecoder.createSource(file), px) }.getOrNull()

    private val DOCUMENTS = listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "rtf", "md", "csv", "epub", "json", "xml", "html")
    private val ARCHIVES = listOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "zst")
}

/**
 * rc3: which of these APK [files] are for an app on this phone (the Cloud's Upload → APKs marks them "Installed"). An
 * app counts when it shows in the launcher, the apps QEFTO can see (the manifest's queries); a split .apks isn't read.
 */
suspend fun PhoneFiles.installedApks(context: Context, files: List<PhoneFile>): Set<String> = withContext(Dispatchers.IO) {
    val apks = files.filter { !it.folder && it.name.endsWith(".apk", ignoreCase = true) }
    if (apks.isEmpty()) return@withContext emptySet()
    val pm = context.packageManager
    val installed = runCatching {
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())
    apks.filter { file -> runCatching { pm.getPackageArchiveInfo(file.path, 0)?.packageName in installed }.getOrDefault(false) }.map { it.path }.toSet()
}

/** Files the user starred, by path, kept on this phone. */
object Starred {
    private val state = MutableStateFlow<Set<String>>(emptySet())
    val paths: StateFlow<Set<String>> = state.asStateFlow()
    private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences("qefto.files", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        state.value = prefs(context).getStringSet("starred", emptySet()).orEmpty().toSet()
    }

    fun toggle(context: Context, path: String) {
        load(context)
        val next = if (path in state.value) state.value - path else state.value + path
        state.value = next
        prefs(context).edit().putStringSet("starred", next).apply()
    }
}

/** An installed app that can be backed up. */
data class InstalledApp(val pkg: String, val label: String, val version: String, val size: Long, val system: Boolean, val split: Boolean,
    val installed: Long, val info: ApplicationInfo)

/**
 * Backs up installed apps (N-41): each app's APK (or its base and split APKs together as an .apks file) is copied to
 * Downloads / Qefto / Apps. QEFTO sees the apps that show in the launcher, and nothing about them leaves the phone.
 */
object AppBackup {
    private val icons = object : LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }.also { PictureMemory.watch("app icons", it) }

    suspend fun apps(context: Context, system: Boolean): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.toSet()
        launchable.mapNotNull { pkg ->
            runCatching {
                val packageInfo = pm.getPackageInfo(pkg, 0)
                val info = packageInfo.applicationInfo ?: return@runCatching null
                val isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0 && info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP == 0
                if (isSystem && !system) return@runCatching null
                val files = listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()
                InstalledApp(pkg, info.loadLabel(pm).toString(), packageInfo.versionName.orEmpty(), files.sumOf { File(it).length() },
                    isSystem, !info.splitSourceDirs.isNullOrEmpty(), packageInfo.firstInstallTime, info)
            }.getOrNull()
        }.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    suspend fun icon(context: Context, app: InstalledApp): Bitmap? {
        icons.get(app.pkg)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { app.info.loadIcon(context.packageManager).toBitmap(96, 96) }.getOrNull()?.also { icons.put(app.pkg, it) }
        }
    }

    /** A file name safe for any file system. */
    fun fileName(app: InstalledApp) =
        "${app.label}-${app.version}".replace(Regex("[^A-Za-z0-9._ -]"), "_").replace(' ', '_').take(80) + if (app.split) ".apks" else ".apk"

    /**
     * Writes the app's APK, or an .apks bundle with its split parts, to a temporary file and returns it. The caller
     * publishes it (Downloads / Qefto / Apps) or uploads it to QEFTO Cloud, then deletes it. A send gives its own [folder].
     */
    suspend fun export(context: Context, app: InstalledApp, folder: File = File(context.cacheDir, "app-backup")): File = withContext(Dispatchers.IO) {
        folder.mkdirs()
        val target = File(folder, fileName(app))
        if (!app.split) File(app.info.sourceDir).copyTo(target, overwrite = true)
        else ZipOutputStream(target.outputStream().buffered()).use { zip ->
            (listOf(app.info.sourceDir) + app.info.splitSourceDirs.orEmpty()).forEach { path ->
                coroutineContext.ensureActive()
                val part = File(path)
                zip.putNextEntry(ZipEntry(if (path == app.info.sourceDir) "base.apk" else part.name))
                part.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        target
    }
}
