// Cloud › pictures: thumbnails, song covers, previews made for uploads, sharp previews kept on the phone.
// Part of Cloud (Cloud.kt holds its state); see docs/SKELETON.md › 4.

package dev.nostafobic.qefto.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Size
import dev.nostafobic.qefto.PictureMemory
import dev.nostafobic.qefto.PreviewSize
import dev.nostafobic.qefto.QeftoLog
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.sync.withPermit
import dev.nostafobic.qefto.GrabFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import dev.nostafobic.qefto.cloud.Cloud.Companion.NO_COVER
import dev.nostafobic.qefto.cloud.Cloud.Companion.PREVIEW_PX
import dev.nostafobic.qefto.cloud.Cloud.Companion.previewJpeg
import dev.nostafobic.qefto.cloud.Cloud.Companion.SHARP_KEEP

/**
 * beta43: a song's cover, for lists, the mini player and the queue. Songs uploaded since beta43 carry it as their
 * preview. For older ones the picture in the song's tags is read from the cloud once (only the parts of the file
 * the tags are in, through the streaming reader), shown, and attached as the file's preview, encrypted like any
 * other, so it isn't read again here or on another phone. Songs without a picture are remembered on this phone
 * (their ids only), so they aren't read again either.
 */
internal suspend fun Cloud.cover(node: CloudNode, space: CloudSpace = CloudSpace.Cloud, size: PreviewSize = PreviewSize.Row): Bitmap? {
    if (node.thumb != null) return thumbnail(node, space, size)
    if (node.folder || node.kind != CloudNode.Kind.Audio || node.size <= 0) return null
    val cache = if (space == CloudSpace.Safe) safeThumbs else thumbs
    // A picture inside a song can be any size: never bigger than the player shows it.
    val px = size.px(context).coerceAtMost(COVER_MOST)
    cache.get(node.id, px)?.let { return it }
    if (node.id in coverPrefs.getStringSet(NO_COVER, emptySet()).orEmpty()) return null
    val engine = engineFor(space) ?: return null
    val found = coverGate.withPermit {
        cache.get(node.id, px)?.let { return it }
        withContext(Dispatchers.IO) { runCatching { songCover(engine.reader(node, ahead = 0)) } }
    }
    // TDLib's copy of the parts read isn't kept, unless the song is being played.
    val playing = synchronized(readers) { "${space.name}:${node.id}" in readers }
    if (!playing) backend?.let { b -> scope.launch { node.parts.forEach { runCatching { b.release(it) } } } }
    val bytes = found.getOrNull()
    if (found.isSuccess && bytes == null) {
        val none = coverPrefs.getStringSet(NO_COVER, emptySet()).orEmpty()
        coverPrefs.edit().putStringSet(NO_COVER, (none + node.id).toList().takeLast(5_000).toSet()).apply()
    }
    found.exceptionOrNull()?.let { QeftoLog.w("cloud", "A song's cover couldn't be read (${node.id}): ${it.javaClass.simpleName}") }
    bytes ?: return null
    val bitmap = withContext(PictureMemory.decoding) { PictureMemory.decode(bytes, px) } ?: return null
    if (engineFor(space) != null) cache.put(node.id, bitmap, if (px == COVER_MOST) Int.MAX_VALUE else PictureMemory.serves(bitmap, px))
    runCatching { engine.addPreview(node, bytes) }
    coverFlush?.cancel()
    coverFlush = scope.launch { delay(8_000); sendPreviews() }
    return bitmap
}

/** The cover of the cloud song at a `qefto-cloud://` [uri] (beta43), or null. */
suspend fun Cloud.coverFor(uri: Uri): Bitmap? {
    val (space, id) = CloudStreams.parse(uri) ?: return null
    val node = engineFor(space)?.index?.get(id) ?: return null
    return cover(node, space, PreviewSize.Full)
}

/** The most a song's own picture is decoded at, its shorter side (the player's covers are this big). */
private const val COVER_MOST = 1024

private val Cloud.coverPrefs get() = context.getSharedPreferences(place.name("qefto.cloud.covers"), Context.MODE_PRIVATE)

// ---------------------------------------------------------------------------------------------
// Sources
// ---------------------------------------------------------------------------------------------

internal fun Cloud.name(uri: Uri) = runCatching { GrabFiles.fileName(context, uri) }.getOrDefault("file")
internal fun Cloud.size(uri: Uri): Long? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
}.getOrNull()

internal fun Cloud.source(uri: Uri, name: String = name(uri), sourceId: String? = null, modified: Long = System.currentTimeMillis()): CloudSource {
    // beta50: a plain "binary file" type from the sending app says nothing; the name's own type is used then.
    val mime = context.contentResolver.getType(uri)?.takeUnless { it.isBlank() || it == "application/octet-stream" } ?: GrabFiles.mimeType(name)
    val visual = mime.startsWith("image/") || mime.startsWith("video/")
    val (w, h, duration) = if (visual) dimensions(uri, mime) else Triple(0, 0, 0L)
    return CloudSource(
        name, size(uri) ?: -1, mime, modified,
        open = { context.contentResolver.openInputStream(uri) ?: throw CloudTransferException(msg("Qefto can't read {}.", name)) },
        // beta43: a song's preview is the cover in its tags.
        thumbnail = if (visual) ({ preview(uri, mime) }) else if (mime.startsWith("audio/")) ({
            runCatching { MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); r.embeddedPicture } }.getOrNull()?.let(::coverPreview)
        }) else null,
        width = w, height = h, durationMs = duration, source = sourceId,
    )
}

private fun Cloud.dimensions(uri: Uri, mime: String): Triple<Int, Int, Long> = runCatching {
    if (mime.startsWith("video/")) MediaMetadataRetriever().use { r ->
        r.setDataSource(context, uri)
        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        // 2.1.1 (N-395): as it's watched; a camera writes a video filmed upright sideways, with a note to turn it.
        val turned = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0) % 180 != 0
        Triple(if (turned) h else w, if (turned) w else h,
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
    } else {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        Triple(o.outWidth.coerceAtLeast(0), o.outHeight.coerceAtLeast(0), 0L)
    }
}.getOrDefault(Triple(0, 0, 0L))

/**
 * A JPEG preview, made on the phone. beta91 (owner: "the preview image quality are pretty low … including cloud"):
 * longest side [PREVIEW_PX] (it was 320 px, blurry on today's screens).
 */
private fun Cloud.preview(uri: Uri, mime: String): ByteArray? {
    val px = PREVIEW_PX
    val bitmap = runCatching { context.contentResolver.loadThumbnail(uri, Size(px, px), null) }.getOrNull()
        ?: if (mime.startsWith("video/")) runCatching {
            MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); r.getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, px, px) }
        }.getOrNull()
        else runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= px && bounds.outHeight / (sample * 2) >= px) sample *= 2
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }.getOrNull()
    bitmap ?: return null
    return previewJpeg(bitmap)
}

/** beta91: sharp previews of cloud photos opened on this phone, sealed with its Keystore key (never the Safe's). */
internal val Cloud.sharpDir get() = place.files(context, "cloud-sharp")

/**
 * beta91 (owner chose "new ones + as you view"): a photo uploaded before beta91 has a small preview. When it's
 * opened full screen (downloaded then anyway), a sharp one is made from it and kept on this phone, sealed like the
 * cloud's other data, so its tile is sharp from then on. The newest [SHARP_KEEP] are kept; signing out removes them.
 */
suspend fun Cloud.keepSharpPreview(node: CloudNode, file: File) = withContext(Dispatchers.IO) {
    if (node.kind != CloudNode.Kind.Image || File(sharpDir, node.id).exists()) return@withContext
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= PREVIEW_PX && bounds.outHeight / (sample * 2) >= PREVIEW_PX) sample *= 2
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return@runCatching
        sharpDir.mkdirs()
        File(sharpDir, node.id).writeText(secrets.seal(previewJpeg(bitmap)))
        thumbs.remove(node.id)
        val kept = sharpDir.listFiles().orEmpty()
        if (kept.size > SHARP_KEEP) kept.sortedBy { it.lastModified() }.take(kept.size - SHARP_KEEP).forEach { old -> old.delete() }
    }.onFailure { QeftoLog.w("cloud", "A sharp preview couldn't be kept: ${it.javaClass.simpleName}") }
}

internal fun Cloud.sharpPreview(node: CloudNode, px: Int): Bitmap? {
    val f = File(sharpDir, node.id).takeIf { it.isFile } ?: return null
    val bytes = runCatching { secrets.open(f.readText()) }.getOrNull() ?: return null
    return PictureMemory.decode(bytes, px)
}

/**
 * beta43: the picture in a cloud song's tags, as a preview, or null when it has none. Android's tag reader asks for
 * the parts of the file it needs and [reader] fetches just those. Throws when the cloud couldn't be read (so the song
 * isn't taken for one without a cover).
 */
internal fun songCover(reader: CloudReader, timeLimitMs: Long = 25_000): ByteArray? {
    val source = CloudMediaSource(reader, System.currentTimeMillis() + timeLimitMs)
    val picture = try {
        MediaMetadataRetriever().use { r -> r.setDataSource(source); r.embeddedPicture }
    } catch (e: Exception) {
        if (source.failed != null) throw java.io.IOException("The song couldn't be read from the cloud.", source.failed)
        null
    }
    source.failed?.let { throw java.io.IOException("The song couldn't be read from the cloud.", it) }
    return picture?.let(::coverPreview)
}

/** A cloud file as Android's media data source (beta43): reads go to the streaming reader; nothing after [deadline]. */
internal class CloudMediaSource(private val reader: CloudReader, private val deadline: Long) : android.media.MediaDataSource() {
    @Volatile var failed: Throwable? = null
    override fun getSize() = reader.length
    override fun close() {}
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= reader.length || size <= 0) return -1
        if (failed != null || System.currentTimeMillis() > deadline) { if (failed == null) failed = java.io.IOException("Too slow."); return -1 }
        var done = 0
        try {
            while (done < size) {
                val n = kotlinx.coroutines.runBlocking { reader.read(position + done, buffer, offset + done, size - done) }
                if (n <= 0) break
                done += n
            }
        } catch (e: Exception) { failed = e; return -1 }
        return if (done == 0) -1 else done
    }
}
