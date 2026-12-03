package dev.nostafobic.prism

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class VaultRecord(val uri: String, val name: String, val backupId: String, val date: String, val bytes: Long) {
    fun json() = JSONObject().put("uri", uri).put("name", name)
        .put("backup_id", backupId).put("created_utc", date).put("encrypted_bytes", bytes)

    companion object {
        fun read(data: JSONObject) = VaultRecord(data.getString("uri"), data.getString("name"),
            data.getString("backup_id"), data.getString("created_utc"), data.getLong("encrypted_bytes"))
    }
}

object VaultFiles {
    private fun temporary(context: Context): File = File(context.cacheDir, "vault-${UUID.randomUUID()}")
        .apply { check(mkdirs()) { "Couldn't create temporary storage." } }

    fun create(context: Context, carrier: Uri, item: Uri, directory: Boolean, passphrase: CharArray, note: String,
        destination: Destination, progress: (String) -> Unit): Pair<SavedFile, VaultRecord> {
        GrabFiles.validate(context, destination)
        val temp = temporary(context)
        try {
            val videoName = GrabFiles.fileName(context, carrier)
            progress("Reading carrier video")
            val video = GrabFiles.fromUri(context, carrier, File(temp, "carrier"))
            val title = sanitizeName(videoName.substringBeforeLast('.'))
            val extension = videoName.substringAfterLast('.', "mp4")
            val payload = File(temp, "payload")
            val name = if (directory) {
                val folder = DocumentFile.fromTreeUri(context, item) ?: error("Choose the backup folder again.")
                progress("Packing folder into ZIP")
                zip(context, folder, payload)
                sanitizeName(folder.name ?: "backup") + ".zip"
            } else {
                progress("Reading backup file")
                GrabFiles.fromUri(context, item, payload)
                GrabFiles.fileName(context, item)
            }
            val output = File(temp, "vault")
            val header = VaultCodec.create(video, payload, output, passphrase, name, note, progress)
            progress("Saving vault video")
            val saved = GrabFiles.publish(context, output, destination, "$title.vault.$extension")
            val record = record(saved.uri, saved.name, header)
            GrabStore.get(context).remember(record)
            return saved to record
        } finally { passphrase.fill('\u0000'); temp.deleteRecursively() }
    }

    fun restore(context: Context, source: Uri, passphrase: CharArray, destination: Destination,
        verify: Boolean, progress: (String) -> Unit): Pair<VaultCodec.Restored, SavedFile?> {
        if (!verify) GrabFiles.validate(context, destination)
        val temp = temporary(context)
        try {
            progress("Reading vault video")
            val original = GrabFiles.fromUri(context, source, File(temp, "vault"))
            val output = if (verify) null else File(temp, "restored")
            val result = VaultCodec.restore(original, output, passphrase, progress)
            val saved = output?.let { GrabFiles.publish(context, it, destination, result.name) }
            return result to saved
        } finally { passphrase.fill('\u0000'); temp.deleteRecursively() }
    }

    fun inspect(context: Context, source: Uri): VaultRecord {
        val fd = context.contentResolver.openFileDescriptor(source, "r") ?: error("Can't read this vault.")
        return ParcelFileDescriptor.AutoCloseInputStream(fd).use {
            record(source, GrabFiles.fileName(context, source), VaultCodec.inspect(it.channel))
        }
    }

    fun scan(context: Context, source: Uri, recursive: Boolean): List<VaultRecord> {
        val folder = DocumentFile.fromTreeUri(context, source) ?: error("Choose a folder to scan.")
        val results = mutableListOf<VaultRecord>()
        val pending = ArrayDeque<DocumentFile>().apply { add(folder) }
        val visited = mutableSetOf<String>()
        while (pending.isNotEmpty()) {
            val parent = pending.removeFirst()
            if (!visited.add(parent.uri.toString())) continue
            parent.listFiles().forEach { child ->
                if (child.isDirectory) {
                    if (recursive) pending.add(child)
                } else if (child.type?.startsWith("video/") == true ||
                    child.name?.substringAfterLast('.')?.lowercase() in setOf("mp4", "webm", "mkv", "mov", "m4v", "avi")) {
                    runCatching { inspect(context, child.uri) }.getOrNull()?.let(results::add)
                }
            }
        }
        return results.sortedByDescending { runCatching { Instant.parse(it.date) }.getOrDefault(Instant.EPOCH) }
    }

    private fun record(uri: Uri, name: String, header: VaultCodec.VaultHeader) =
        VaultRecord(uri.toString(), name, header.id, header.created, header.encryptedBytes)

    private fun zip(context: Context, folder: DocumentFile, output: File) {
        var files = 0
        ZipOutputStream(output.outputStream().buffered()).use { zip ->
            val folders = ArrayDeque<Pair<DocumentFile, String>>().apply { add(folder to "") }
            val seen = mutableSetOf<String>()
            while (folders.isNotEmpty()) {
                val (parent, prefix) = folders.removeFirst()
                if (!seen.add(parent.uri.toString())) continue
                parent.listFiles().forEach { child ->
                    val name = prefix + sanitizeName(child.name ?: "file")
                    if (child.isDirectory) {
                        folders.add(child to "$name/")
                    } else if (child.isFile) {
                        val input = context.contentResolver.openInputStream(child.uri) ?: error("Can't read $name.")
                        zip.putNextEntry(ZipEntry(name))
                        input.use { it.copyTo(zip) }
                        zip.closeEntry()
                        files++
                    }
                }
            }
        }
        require(files > 0) { "The selected folder has no files." }
    }
}
