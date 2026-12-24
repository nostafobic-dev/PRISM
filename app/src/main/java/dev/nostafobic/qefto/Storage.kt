package dev.nostafobic.qefto

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** A saved file. [existed]: the same file was already there, so nothing was written (beta94). */
data class SavedFile(val uri: Uri, val name: String, val existed: Boolean = false)

/** Reads at most [limit] bytes (InputStream.readNBytes needs Android 13). */
internal fun java.io.InputStream.readUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream(minOf(limit, 64 * 1024))
    val buffer = ByteArray(minOf(limit, 64 * 1024).coerceAtLeast(1))
    while (out.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (count < 0) break
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}

object GrabFiles {
    private val publishLock = Any()
    /** Qefto's own folder in Downloads. 2.1.0-rc7 (owner, N-348): it was "QEFTO" up to rc6; [renameOldFolder]. */
    const val FOLDER = "Qefto"
    const val OLD_FOLDER = "QEFTO"

    /** The folder in Downloads that [choice] saves into. */
    fun folderOf(choice: Destination) = if (choice.label == "Downloads / Grab") "Grab" else FOLDER

    /**
     * 2.1.0-rc7 (N-348): Download/QEFTO becomes Download/Qefto, once, at start. Phone storage ignores case, so a
     * straight rename may change nothing: then it goes by a temporary name, and back as it was if the last step fails.
     * Both folders there (storage that minds case): left alone. Every lookup ignores case, so the files are found
     * either way. True when renamed.
     */
    internal fun renameOldFolder(downloads: File): Boolean {
        val names = downloads.list()?.toSet() ?: return false
        if (OLD_FOLDER !in names || FOLDER in names) return false
        val old = File(downloads, OLD_FOLDER)
        if (!old.isDirectory) return false
        if (old.renameTo(File(downloads, FOLDER)) && FOLDER in downloads.list().orEmpty()) return true
        val step = File(downloads, ".qefto-renaming")
        if (step.exists() || !File(downloads, OLD_FOLDER).renameTo(step)) return false
        if (step.renameTo(File(downloads, FOLDER))) return true
        step.renameTo(old)
        return false
    }

    /** [path] as a LIKE pattern that matches only itself, ignoring case (MediaStore keeps the folder's case as it was). */
    internal fun likeExactly(path: String) = path.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    val sharedGranted get() = Environment.isExternalStorageManager()

    fun lookupDirect(context: Context, path: String): File {
        check(sharedGranted) { msg("Grant All files access in Android Settings to use this folder.") }
        val roots = context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { it.directory?.canonicalFile }
        val text = path.trim().ifEmpty { throw IOException(msg("Choose a download folder.")) }
        val file = (if (text.startsWith('/')) File(text) else File(Environment.getExternalStorageDirectory(), text)).canonicalFile
        val root = roots.firstOrNull { file.path == it.path || file.path.startsWith(it.path + File.separator) }
            ?: throw IOException(msg("Choose a folder on shared storage."))
        val relative = file.relativeTo(root).invariantSeparatorsPath
        check(relative != "Android/data" && !relative.startsWith("Android/data/") &&
            relative != "Android/obb" && !relative.startsWith("Android/obb/")) { msg("Android protects this folder. Choose another.") }
        return file
    }

    /**
     * 2.1.0 (owner after rc13: "if I select the internal storage, qefto doesn't make a Qefto folder"): a typed or
     * browsed folder that is a storage volume's top ([roots]: internal storage, an SD card) saves into [FOLDER] inside
     * it, made when it's chosen, not loose at its top. Any folder below a top is used as it is.
     */
    internal fun ownFolderIn(file: File, roots: List<File>): File =
        if (roots.any { it.path == file.path }) File(file, FOLDER) else file

    /** The storage volumes' tops, for [ownFolderIn]. */
    fun storageRoots(context: Context): List<File> =
        context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { it.directory?.canonicalFile }

    /** What people call a storage volume's top: the phone's own is "Phone storage" (its folder is called 0), an SD card its name (2.1.0, 373). */
    internal fun storageNames(context: Context): Map<String, String> =
        context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { v ->
            v.directory?.canonicalFile?.let { it.path to if (v.isPrimary) tr("Phone storage") else v.getDescription(context).orEmpty().ifBlank { it.name } }
        }.toMap()

    fun directFolders(context: Context, path: String): List<File> = lookupDirect(context, path).listFiles()?.filter { it.isDirectory && !it.name.startsWith('.') }
        ?.sortedBy { it.name.lowercase() } ?: emptyList()

    fun validate(context: Context, choice: Destination) {
        when (choice.kind) {
            "direct" -> {
                val dir = lookupDirect(context, choice.path)
                check(dir.isDirectory && dir.canWrite()) { msg("Choose a writable shared-storage folder.") }
            }
            "tree" -> {
                val folder = DocumentFile.fromTreeUri(context, Uri.parse(choice.path))
                check(folder != null && folder.isDirectory && folder.canWrite()) { msg("Choose the storage folder again to grant write access.") }
            }
            "downloads" -> Unit
            else -> error(msg("Unknown save location."))
        }
    }

    /**
     * rc2 (owner's item-1 loophole A: a cloud folder saved "file by file" lost its folders): [inside] is a path of
     * folders under the section (a saved cloud folder's own folders). Each part is cleaned like a file name, so none
     * can climb out ("..", slashes), and empty ones are dropped.
     */
    internal fun insideParts(inside: List<String>) = inside.filter { it.isNotBlank() && it.trim() != "." && it.trim() != ".." }.map(::sanitizeName)

    fun publish(context: Context, source: File, choice: Destination, requested: String = source.name, inside: List<String> = emptyList()): SavedFile =
        synchronized(publishLock) {
            validate(context, choice)
            require(choice.section in setOf("", "Audio", "Video", "Received", "Images", "Subtitles", "Cloud", "Apps")) { msg("Unknown media folder.") }
            val name = sanitizeName(requested)
            val mime = mimeType(name)
            val parts = insideParts(inside)
            when (choice.kind) {
                "direct" -> {
                    val dir = directFolder(context, choice, parts)
                    val output = uniqueName(name) { File(dir, it).exists() }
                    val staging = File(dir, ".grab-${UUID.randomUUID()}.part")
                    try {
                        source.copyTo(staging)
                        val target = File(dir, output)
                        Files.move(staging.toPath(), target.toPath())
                        android.media.MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mime), null)
                        SavedFile(uriFor(context, target), output)
                    } finally { staging.delete() }
                }
                "tree" -> {
                    val folder = treeFolder(context, choice, parts)
                    val output = uniqueName(name) { folder.findFile(it) != null }
                    val doc = folder.createFile(mime, output) ?: error(msg("The folder couldn't create this file."))
                    try {
                        copyToUri(context, source, doc.uri)
                        SavedFile(doc.uri, doc.name ?: output)
                    } catch (e: Exception) { doc.delete(); throw e }
                }
                else -> {
                    val resolver = context.contentResolver
                    val uri = pendingDownload(context, choice, name, mime, parts)
                    try {
                        copyToUri(context, source, uri)
                        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                        SavedFile(uri, fileName(context, uri))
                    } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
                }
            }
        }

    private fun directFolder(context: Context, choice: Destination, parts: List<String>): File {
        val base = lookupDirect(context, choice.path)
        val top = if (choice.section.isEmpty()) base else File(base, choice.section).also {
            check(it.canonicalFile.parentFile == base && (it.isDirectory || it.mkdir())) { msg("Cannot create the media folder.") }
        }
        return parts.fold(top) { parent, part ->
            File(parent, part).also { check(it.canonicalFile.parentFile == parent.canonicalFile && (it.isDirectory || it.mkdir())) { msg("Cannot create the folder {}.", part) } }
        }
    }

    private fun treeFolder(context: Context, choice: Destination, parts: List<String>): DocumentFile {
        val base = DocumentFile.fromTreeUri(context, Uri.parse(choice.path)) ?: error(msg("Folder access expired."))
        val top = if (choice.section.isEmpty()) base else base.findFile(choice.section)
            ?: base.createDirectory(choice.section) ?: error(msg("Cannot create the media folder."))
        val folder = parts.fold(top) { parent, part ->
            check(parent.isDirectory) { msg("A file uses the folder name {}.", parent.name) }
            parent.findFile(part) ?: parent.createDirectory(part) ?: error(msg("Cannot create the folder {}.", part))
        }
        check(folder.isDirectory) { msg("A file uses the media folder name.") }
        return folder
    }

    /** A new Downloads entry, hidden from other apps until it's marked done (IS_PENDING). */
    private fun pendingDownload(context: Context, choice: Destination, name: String, mime: String, parts: List<String>): Uri =
        context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, (listOf(Environment.DIRECTORY_DOWNLOADS,
                folderOf(choice), choice.section) + parts)
                .filter(String::isNotBlank).joinToString("/", postfix = "/"))
            put(MediaStore.Downloads.IS_PENDING, 1)
        }) ?: error(msg("Downloads couldn't create this file."))

    /**
     * rc17: a file saved as it arrives, written at its offsets straight into [choice]'s folder, so a big file needs its
     * size free once (the hub used to stage it in its cache and copy it, needing twice its size). Downloads: a pending
     * entry, hidden from other apps until [PendingSave.finish]; a chosen folder: its document; All files access: a
     * hidden ".part" file beside where it goes, renamed to a free name when finished. Null when the folder's app can't
     * give a file that can be written at offsets (then the caller stages and copies, as before).
     */
    fun begin(context: Context, choice: Destination, requested: String, inside: List<String> = emptyList()): PendingSave? =
        synchronized(publishLock) {
            validate(context, choice)
            require(choice.section in setOf("", "Audio", "Video", "Received", "Images", "Subtitles", "Cloud", "Apps")) { msg("Unknown media folder.") }
            val name = sanitizeName(requested)
            val mime = mimeType(name)
            val parts = insideParts(inside)
            when (choice.kind) {
                "direct" -> beginIn(context, directFolder(context, choice, parts), name, mime)
                "tree" -> {
                    val folder = treeFolder(context, choice, parts)
                    val output = uniqueName(name) { folder.findFile(it) != null }
                    val doc = folder.createFile(mime, output) ?: error(msg("The folder couldn't create this file."))
                    val channel = seekable(context, doc.uri) ?: run { doc.delete(); return null }
                    PendingSave("tree\t${doc.uri}", channel, done = { SavedFile(doc.uri, doc.name ?: output) }, drop = { doc.delete() })
                }
                else -> {
                    val resolver = context.contentResolver
                    val uri = pendingDownload(context, choice, name, mime, parts)
                    val channel = seekable(context, uri) ?: run { resolver.delete(uri, null, null); return null }
                    PendingSave("media\t$uri", channel, done = {
                        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                        SavedFile(uri, fileName(context, uri))
                    }, drop = { resolver.delete(uri, null, null) })
                }
            }
        }

    /** [begin] for a folder on the phone's storage: a hidden ".part" file there, given a free name when finished. */
    internal fun beginIn(context: Context, dir: File, name: String, mime: String, link: (File) -> Uri = { uriFor(context, it) }): PendingSave {
        val staging = File(dir, ".grab-${UUID.randomUUID()}.part")
        val channel = RandomAccessFile(staging, "rw").channel
        return PendingSave("file\t${staging.path}", channel, done = {
            synchronized(publishLock) {
                val output = uniqueName(name) { File(dir, it).exists() }
                val target = File(dir, output)
                Files.move(staging.toPath(), target.toPath())
                android.media.MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mime), null)
                SavedFile(link(target), output)
            }
        }, drop = { staging.delete() })
    }

    /** A channel writing [uri] at any offset, or null when its app hands over something that can't seek (a pipe). */
    private fun seekable(context: Context, uri: Uri): FileChannel? {
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "rw") }.getOrNull() ?: return null
        val ok = runCatching { android.system.Os.lseek(pfd.fileDescriptor, 0, android.system.OsConstants.SEEK_SET) }.isSuccess
        if (!ok) { runCatching { pfd.close() }; return null }
        // Closing the channel closes its stream, which closes the descriptor.
        return ParcelFileDescriptor.AutoCloseOutputStream(pfd).channel
    }

    /**
     * rc17: bytes free on the storage [choice] saves to, or null when that can't be told (a folder another app
     * provides). Downloads and the phone's own folders are on its shared storage; an SD card folder on that card.
     */
    fun freeSpace(context: Context, choice: Destination): Long? = runCatching {
        when (choice.kind) {
            "direct" -> lookupDirect(context, choice.path).usableSpace
            "tree" -> {
                val uri = Uri.parse(choice.path)
                if (uri.authority != "com.android.externalstorage.documents") return null
                val volume = DocumentsContract.getTreeDocumentId(uri).substringBefore(':')
                val dir = if (volume.equals("primary", true)) Environment.getExternalStorageDirectory()
                    else context.getSystemService(StorageManager::class.java).storageVolumes.firstOrNull { it.uuid.equals(volume, true) }?.directory
                dir?.usableSpace
            }
            else -> Environment.getExternalStorageDirectory().usableSpace
        }
    }.getOrNull()?.takeIf { it > 0 }

    /**
     * beta94 (owner: "before downloading a file from cloud, it doesn't check if the file already exists. It saves
     * duplicate files"): a file named [requested] (as [publish] would name it) and [size] bytes long already in
     * [choice]'s folder, or null.
     */
    fun existing(context: Context, choice: Destination, requested: String, size: Long, inside: List<String> = emptyList()): SavedFile? = runCatching {
        if (size < 0) return null
        val name = sanitizeName(requested)
        val parts = insideParts(inside)
        when (choice.kind) {
            "direct" -> {
                val base = lookupDirect(context, choice.path)
                val top = if (choice.section.isEmpty()) base else File(base, choice.section)
                val file = File(parts.fold(top) { parent, part -> File(parent, part) }, name)
                if (file.isFile && file.length() == size) SavedFile(uriFor(context, file), name, existed = true) else null
            }
            "tree" -> {
                val base = DocumentFile.fromTreeUri(context, Uri.parse(choice.path)) ?: return null
                val top = if (choice.section.isEmpty()) base else base.findFile(choice.section) ?: return null
                val folder = parts.fold(top) { parent, part -> parent.findFile(part) ?: return null }
                folder.findFile(name)?.takeIf { it.isFile && it.length() == size }?.let { SavedFile(it.uri, name, existed = true) }
            }
            else -> {
                val path = (listOf(Environment.DIRECTORY_DOWNLOADS, folderOf(choice), choice.section) + parts)
                    .filter(String::isNotBlank).joinToString("/", postfix = "/")
                val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                context.contentResolver.query(collection, arrayOf(MediaStore.Downloads._ID),
                    "${MediaStore.Downloads.RELATIVE_PATH} LIKE ? ESCAPE '\\' AND ${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.SIZE} = ?",
                    arrayOf(likeExactly(path), name, size.toString()), null)?.use { c ->
                    if (c.moveToFirst()) SavedFile(android.content.ContentUris.withAppendedId(collection, c.getLong(0)), name, existed = true) else null
                }
            }
        }
    }.getOrNull()

    fun copyToUri(context: Context, source: File, uri: Uri) {
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error(msg("Can't write this file."))
        stream.use { output -> source.inputStream().use { it.copyTo(output) } }
    }

    fun fromUri(context: Context, uri: Uri, file: File): File {
        val input = context.contentResolver.openInputStream(uri) ?: error(msg("Can't read this file."))
        file.parentFile?.mkdirs()
        input.use { read -> file.outputStream().use { read.copyTo(it) } }
        return file
    }

    /** Size reported by the provider, or null when it doesn't know. */
    fun size(context: Context, uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
    }.getOrNull()

    fun fileName(context: Context, uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /**
     * beta44: the file on the phone's storage behind [uri] (a file address, QEFTO's own file links, or a media store
     * entry), when QEFTO can read it there; null otherwise (a cloud stream, another app's document).
     */
    fun localFile(context: Context, uri: Uri): File? = runCatching {
        when {
            uri.scheme == "file" -> uri.path?.let(::File)
            uri.authority == "${context.packageName}.files" -> {
                val parts = uri.pathSegments
                val rest = parts.drop(1).joinToString("/")
                when (parts.firstOrNull()) {
                    "shared" -> File(Environment.getExternalStorageDirectory(), rest)
                    "volumes" -> File("/storage", rest)
                    else -> null
                }
            }
            uri.authority == MediaStore.AUTHORITY -> context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                ?.use { if (it.moveToFirst() && !it.isNull(0)) File(it.getString(0)) else null }
            else -> null
        }?.takeIf { it.isFile && it.canRead() }
    }.getOrNull()

    fun mimeType(name: String): String = when (name.substringAfterLast('.').lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "zip" -> "application/zip"
        "json" -> "application/json"
        "srt" -> "application/x-subrip"
        else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.').lowercase())
            ?: "application/octet-stream"
    }

    /** Opens (or shares) [uri] in another app. [options] can carry an opening animation (beta25: growing out of a tile). */
    fun open(context: Context, uri: Uri, name: String, share: Boolean = false, options: android.os.Bundle? = null) {
        val intent = if (share) Intent(Intent.ACTION_SEND).apply {
            type = mimeType(name)
            putExtra(Intent.EXTRA_STREAM, uri)
        } else Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType(name))
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (share) context.startActivity(Intent.createChooser(intent, tr("Share file"))) else context.startActivity(intent, options)
    }
}

/**
 * A file being saved as it arrives (rc17, [GrabFiles.begin]): written at its offsets, then [finish]ed (made visible
 * under a free name) or [abandon]ed (removed). [location] says where it is, so one left half-written when QEFTO was
 * closed can be found and removed later ([HubReceived]).
 */
class PendingSave internal constructor(val location: String, private val channel: FileChannel,
    private val done: () -> SavedFile, private val drop: () -> Unit) : ReceivedSink {
    private enum class State { Writing, Finished, Abandoned }
    @Volatile private var state = State.Writing

    override fun write(offset: Long, data: ByteArray) {
        check(state == State.Writing) { msg("This file was stopped.") }
        val buffer = ByteBuffer.wrap(data)
        var at = offset
        while (buffer.hasRemaining()) at += channel.write(buffer, at)
    }

    /** Makes it visible under its name (a free one); if that fails it's removed, and the error goes on. */
    fun finish(): SavedFile {
        synchronized(this) {
            check(state == State.Writing) { msg("This file was stopped.") }
            state = State.Finished
        }
        try { channel.close(); return done() } catch (e: Exception) { runCatching(drop); throw e }
    }

    override fun abandon() {
        synchronized(this) {
            if (state != State.Writing) return
            state = State.Abandoned
        }
        runCatching { channel.close() }
        runCatching(drop)
    }
}

/**
 * A file name safe to save: no folders, no characters Android or Windows refuse, and short enough.
 *
 * beta42: names used to be cut at 170 characters *including* the extension, and a download's name is cleaned twice
 * (the title, then the title plus ".mp4"), so a long title lost its ".mp4" (Facebook uses the whole post as the
 * title). 170 characters of Bengali or emoji are also over Android's limit of 255 bytes per name. Now only the part
 * before the extension is shortened, by bytes and at whole characters, and the extension is always kept.
 */
fun sanitizeName(text: String): String {
    val clean = text.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[\\x00-\\x1f<>:\"|?*]"), "_").trim().trim('.')
    val dot = clean.lastIndexOf('.')
    val ext = if (dot > 0 && clean.length - dot - 1 in 1..8 && clean.substring(dot + 1).all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' })
        clean.substring(dot) else ""
    val stem = shortenName(clean.substring(0, clean.length - ext.length), NAME_CHARS, NAME_BYTES - ext.toByteArray().size).trim().trimEnd('.')
    return stem.ifBlank { "grab-file" } + ext
}

/** At most [chars] characters and [bytes] UTF-8 bytes of [text], cut between whole characters (emoji, Bengali signs). */
internal fun shortenName(text: String, chars: Int, bytes: Int): String {
    if (text.length <= chars && text.toByteArray().size <= bytes) return text
    val breaks = java.text.BreakIterator.getCharacterInstance().apply { setText(text) }
    var end = 0
    var next = breaks.next()
    while (next != java.text.BreakIterator.DONE && next <= chars && text.substring(0, next).toByteArray().size <= bytes) { end = next; next = breaks.next() }
    return text.substring(0, end)
}

/** Android allows 255 bytes per name; this leaves room for " (12)" when a name is taken. */
private const val NAME_BYTES = 240
private const val NAME_CHARS = 170

private fun uniqueName(name: String, used: (String) -> Boolean): String {
    if (!used(name)) return name
    val stem = name.substringBeforeLast('.', name)
    val ext = if (stem == name) "" else name.substring(stem.length)
    return generateSequence(1) { it + 1 }.map { "$stem ($it)$ext" }.first { !used(it) }
}
