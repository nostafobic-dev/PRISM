package dev.nostafobic.prism

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

data class SavedFile(val uri: Uri, val name: String)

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
    val sharedGranted get() = Environment.isExternalStorageManager()

    fun lookupDirect(context: Context, path: String): File {
        check(sharedGranted) { "Grant All files access in Android Settings to use this folder." }
        val roots = context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { it.directory?.canonicalFile }
        val text = path.trim().ifEmpty { throw IOException("Choose a download folder.") }
        val file = (if (text.startsWith('/')) File(text) else File(Environment.getExternalStorageDirectory(), text)).canonicalFile
        val root = roots.firstOrNull { file.path == it.path || file.path.startsWith(it.path + File.separator) }
            ?: throw IOException("Choose a folder on shared storage.")
        val relative = file.relativeTo(root).invariantSeparatorsPath
        check(relative != "Android/data" && !relative.startsWith("Android/data/") &&
            relative != "Android/obb" && !relative.startsWith("Android/obb/")) { "Android protects this folder. Choose another." }
        return file
    }

    fun directFolders(context: Context, path: String?): List<File> = if (path == null) {
        if (!sharedGranted) emptyList() else context.getSystemService(StorageManager::class.java).storageVolumes.mapNotNull { it.directory }
    } else lookupDirect(context, path).listFiles()?.filter { it.isDirectory && !it.name.startsWith('.') }
        ?.sortedBy { it.name.lowercase() } ?: emptyList()

    fun validate(context: Context, choice: Destination) {
        when (choice.kind) {
            "direct" -> {
                val dir = lookupDirect(context, choice.path)
                check(dir.isDirectory && dir.canWrite()) { "Choose a writable shared-storage folder." }
            }
            "tree" -> {
                val folder = DocumentFile.fromTreeUri(context, Uri.parse(choice.path))
                check(folder != null && folder.isDirectory && folder.canWrite()) { "Choose the storage folder again to grant write access." }
            }
            "downloads" -> Unit
            else -> error("Unknown save location.")
        }
    }

    fun publish(context: Context, source: File, choice: Destination, requested: String = source.name): SavedFile =
        synchronized(publishLock) {
            validate(context, choice)
            require(choice.section in setOf("", "Audio", "Video", "Received", "Images", "Subtitles", "Cloud", "Apps")) { "Unknown media folder." }
            val name = sanitizeName(requested)
            val mime = mimeType(name)
            when (choice.kind) {
                "direct" -> {
                    val base = lookupDirect(context, choice.path)
                    val dir = if (choice.section.isEmpty()) base else File(base, choice.section).also {
                        check(it.canonicalFile.parentFile == base && (it.isDirectory || it.mkdir())) { "Cannot create the media folder." }
                    }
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
                    val base = DocumentFile.fromTreeUri(context, Uri.parse(choice.path)) ?: error("Folder access expired.")
                    val folder = if (choice.section.isEmpty()) base else base.findFile(choice.section)
                        ?: base.createDirectory(choice.section) ?: error("Cannot create the media folder.")
                    check(folder.isDirectory) { "A file uses the media folder name." }
                    val output = uniqueName(name) { folder.findFile(it) != null }
                    val doc = folder.createFile(mime, output) ?: error("The folder couldn't create this file.")
                    try {
                        copyToUri(context, source, doc.uri)
                        SavedFile(doc.uri, doc.name ?: output)
                    } catch (e: Exception) { doc.delete(); throw e }
                }
                else -> {
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, mime)
                        put(MediaStore.Downloads.RELATIVE_PATH, listOf(Environment.DIRECTORY_DOWNLOADS,
                            if (choice.label == "Downloads / Grab") "Grab" else "PRISM", choice.section)
                            .filter(String::isNotBlank).joinToString("/", postfix = "/"))
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }) ?: error("Downloads couldn't create this file.")
                    try {
                        copyToUri(context, source, uri)
                        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                        SavedFile(uri, fileName(context, uri))
                    } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
                }
            }
        }

    fun copyToUri(context: Context, source: File, uri: Uri) {
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Can't write this file.")
        stream.use { output -> source.inputStream().use { it.copyTo(output) } }
    }

    fun fromUri(context: Context, uri: Uri, file: File): File {
        val input = context.contentResolver.openInputStream(uri) ?: error("Can't read this file.")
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
        if (share) context.startActivity(Intent.createChooser(intent, "Share file")) else context.startActivity(intent, options)
    }
}

fun sanitizeName(text: String): String = text.substringAfterLast('/').substringAfterLast('\\')
    .replace(Regex("[\\x00-\\x1f<>:\"|?*]"), "_").trim().trim('.').take(170).ifBlank { "grab-file" }

private fun uniqueName(name: String, used: (String) -> Boolean): String {
    if (!used(name)) return name
    val stem = name.substringBeforeLast('.', name)
    val ext = if (stem == name) "" else name.substring(stem.length)
    return generateSequence(1) { it + 1 }.map { "$stem ($it)$ext" }.first { !used(it) }
}
