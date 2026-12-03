package dev.nostafobic.prism

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Turns picked files or a picked folder into [BroadcastItem]s that stream straight from their
 * content Uris (no cache copy), with thumbnails, durations and sidecar subtitles (audit F-11).
 */
internal object BroadcastMedia {
    private val media = setOf("mp4", "m4v", "mov", "mkv", "webm", "3gp", "avi", "ts", "mpg", "mpeg", "ogv",
        "mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav", "weba", "wma", "amr", "aiff")
    private val subtitleExtensions = setOf("srt", "vtt")
    private const val MAX_DEPTH = 6

    fun isMedia(name: String, mime: String?) =
        mime?.startsWith("video/") == true || mime?.startsWith("audio/") == true || name.substringAfterLast('.').lowercase() in media

    /** Items for individually picked files. A picked `.srt`/`.vtt` attaches to the media file with the same name. */
    fun fromFiles(context: Context, uris: List<Uri>): List<BroadcastItem> {
        val entries = uris.map { Entry(it, GrabFiles.fileName(context, it), context.contentResolver.getType(it), size(context, it), 0, "") }
        return build(context, entries)
    }

    /** Items for every media file inside a picked folder tree, keeping sub-folder paths for the file manager. */
    fun fromTree(context: Context, tree: Uri): List<BroadcastItem> {
        val root = DocumentFile.fromTreeUri(context, tree) ?: throw IllegalStateException("This folder is unavailable.")
        val entries = mutableListOf<Entry>()
        fun walk(folder: DocumentFile, path: String, depth: Int) {
            if (depth > MAX_DEPTH || entries.size >= BroadcastHub.MAX_ITEMS * 2) return
            for (child in folder.listFiles().sortedBy { it.name?.lowercase() }) {
                val name = child.name ?: continue
                if (name.startsWith('.')) continue
                if (child.isDirectory) walk(child, if (path.isEmpty()) name else "$path/$name", depth + 1)
                else entries += Entry(child.uri, name, child.type, child.length(), child.lastModified(), path)
            }
        }
        walk(root, "", 0)
        return build(context, entries)
    }

    private data class Entry(val uri: Uri, val name: String, val mime: String?, val size: Long, val modified: Long, val folder: String)

    private val uris = java.util.concurrent.ConcurrentHashMap<String, Uri>()

    private fun build(context: Context, entries: List<Entry>): List<BroadcastItem> {
        val subtitles = entries.filter { it.name.substringAfterLast('.').lowercase() in subtitleExtensions }
            .associateBy { it.folder + "/" + it.name.substringBeforeLast('.').lowercase() }
        return entries.filter { isMedia(it.name, it.mime) }.take(BroadcastHub.MAX_ITEMS).map { entry ->
            val stem = entry.folder + "/" + entry.name.substringBeforeLast('.').lowercase()
            val sidecar = subtitles[stem]
            val mime = entry.mime?.takeIf { it.startsWith("video/") || it.startsWith("audio/") } ?: GrabFiles.mimeType(entry.name)
            BroadcastItem(
                id = itemId(entry.uri),
                name = entry.name,
                mime = mime,
                size = entry.size,
                folder = entry.folder,
                modified = entry.modified,
                opener = { open(context, entry.uri) },
                subtitleOpener = sidecar?.let { s -> { requireNotNull(context.contentResolver.openInputStream(s.uri)) } },
                thumbnailer = { thumbnail(context, entry.uri, mime.startsWith("audio/")) },
            ).also { uris[it.id] = entry.uri }
        }
    }

    /** Stable, opaque id so a viewer's resume position survives a restarted broadcast of the same files. */
    private fun itemId(uri: Uri) = hex(MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())).take(20)

    private fun open(context: Context, uri: Uri): FileInputStream {
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw java.io.FileNotFoundException("unavailable")
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor)
    }

    private fun size(context: Context, uri: Uri): Long =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        } ?: context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L

    /** Fills in durations in the background; viewers see them on their next state refresh. */
    fun measure(context: Context, items: List<BroadcastItem>) {
        items.forEach { item ->
            val uri = uris[item.id] ?: return@forEach
            runCatching {
                MediaMetadataRetriever().use { r ->
                    r.setDataSource(context, uri)
                    item.durationMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                }
            }
        }
    }

    private fun thumbnail(context: Context, uri: Uri, audio: Boolean): ByteArray? = MediaMetadataRetriever().use { r ->
        r.setDataSource(context, uri)
        val bitmap = if (audio) r.embeddedPicture?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
            else r.getScaledFrameAtTime(3_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 270)
        bitmap?.let { jpeg(it) }
    }

    private fun jpeg(source: Bitmap): ByteArray {
        val scale = minOf(1f, 480f / maxOf(source.width, source.height))
        val bitmap = if (scale < 1f) Bitmap.createScaledBitmap(source, (source.width * scale).toInt(), (source.height * scale).toInt(), true) else source
        return ByteArrayOutputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out); out.toByteArray() }
    }
}
