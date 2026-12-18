package dev.nostafobic.qefto

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Base64

/**
 * Cover art for saved songs.
 *
 * MP3, M4A and FLAC carry the cover as an attached picture, and Opus carries it as a Vorbis-comment
 * `METADATA_BLOCK_PICTURE`. WAV has no cover that Android reads. Every saved song also gets a small companion JPEG
 * in QEFTO's private storage, named after the saved file's URI, so the Queue and Library can show the cover
 * without decoding the audio file, and WAV still has one.
 */
internal object Artwork {
    /** Formats whose files can carry a cover that Android's media apps read. */
    val embeddable = setOf("mp3", "m4a", "flac", "opus")

    /** Longest side of the embedded cover and of the companion thumbnail. */
    const val COVER_PX = 800
    const val COMPANION_PX = 320
    /** Thumbnails larger than this aren't fetched. */
    const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    /** Companions are capped; the oldest go first (the Library still reads embedded covers). */
    private const val STORE_BYTES = 24L * 1024 * 1024

    private fun folder(context: Context) = File(context.filesDir, "artwork")

    /** The companion cover for the saved file at [uri]; the same URI always maps to the same file. */
    fun companion(context: Context, uri: String): File = File(folder(context), sha1(uri) + ".jpg")

    /** Moves [image] into the store as [uri]'s companion and trims the store to its cap. */
    fun keep(context: Context, uri: String, image: File): File? = runCatching {
        val target = companion(context, uri)
        target.parentFile?.mkdirs()
        image.copyTo(target, overwrite = true)
        prune(folder(context), keep = target)
        target
    }.getOrNull()

    /** Removes the oldest companions until the folder is under [limit] bytes. Never removes [keep]. */
    fun prune(folder: File, limit: Long = STORE_BYTES, keep: File? = null) {
        val files = folder.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= limit) break
            if (file == keep) continue
            total -= file.length()
            file.delete()
        }
    }

    /** FFmpeg: any source image to a JPEG no larger than [px] on its longest side. */
    fun jpegArguments(input: String, output: String, px: Int) = listOf(
        "-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-protocol_whitelist", "file",
        "-i", input, "-frames:v", "1", "-an",
        "-vf", "scale='if(gt(iw,ih),min($px,iw),-2)':'if(gt(iw,ih),-2,min($px,ih))'",
        "-q:v", "3", output,
    )

    /** FFmpeg: the picture at stream [stream] of [input] as a companion JPEG. */
    fun extractArguments(input: String, stream: Int, output: String) = listOf(
        "-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-protocol_whitelist", "file",
        "-i", input, "-map", "0:$stream", "-frames:v", "1",
        "-vf", "scale='if(gt(iw,ih),min($COMPANION_PX,iw),-2)':'if(gt(iw,ih),-2,min($COMPANION_PX,ih))'",
        "-q:v", "4", output,
    )

    /**
     * FFmpeg: [audio] with [cover] embedded, copied without re-encoding. For Opus, [metadata] is an ffmetadata
     * file holding the picture block (see [opusMetadata]); the song's own tags are kept.
     */
    fun embedArguments(format: String, audio: String, cover: String, output: String, metadata: String? = null): List<String> {
        val head = listOf("-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-protocol_whitelist", "file", "-i", audio)
        return when (format) {
            "mp3" -> head + listOf("-i", cover, "-map", "0:a", "-map", "1:v", "-c", "copy", "-map_metadata", "0",
                "-id3v2_version", "3", "-metadata:s:v", "title=Album cover", "-metadata:s:v", "comment=Cover (front)",
                "-disposition:v:0", "attached_pic", output)
            "m4a" -> head + listOf("-i", cover, "-map", "0:a", "-map", "1:v", "-c", "copy", "-map_metadata", "0",
                "-disposition:v:0", "attached_pic", output)
            "flac" -> head + listOf("-i", cover, "-map", "0:a", "-map", "1:v", "-c", "copy", "-map_metadata", "0",
                "-metadata:s:v", "comment=Cover (front)", "-disposition:v:0", "attached_pic", output)
            "opus" -> head + listOf("-f", "ffmetadata", "-i", requireNotNull(metadata) { "Opus covers need a metadata file." },
                "-map", "0:a", "-c", "copy", "-map_metadata", "0", "-map_metadata:s:a:0", "0:s:a:0", "-map_metadata:s:a:0", "1:g", output)
            else -> throw IllegalArgumentException("$format files can't carry a cover.")
        }
    }

    /** An ffmetadata file that adds [jpeg] to an Opus song as a front cover. */
    fun opusMetadata(jpeg: ByteArray, width: Int, height: Int): String =
        ";FFMETADATA1\nMETADATA_BLOCK_PICTURE=" + escape(pictureBlock(jpeg, width, height)) + "\n"

    /** A FLAC picture block (type 3, front cover), base64-encoded as Ogg's `METADATA_BLOCK_PICTURE` expects. */
    fun pictureBlock(jpeg: ByteArray, width: Int, height: Int): String {
        val mime = "image/jpeg".toByteArray()
        val description = "Cover (front)".toByteArray()
        val block = ByteBuffer.allocate(4 + 4 + mime.size + 4 + description.size + 4 * 5 + jpeg.size)
            .putInt(3).putInt(mime.size).put(mime).putInt(description.size).put(description)
            .putInt(width).putInt(height).putInt(24).putInt(0).putInt(jpeg.size).put(jpeg)
        return Base64.getEncoder().encodeToString(block.array())
    }

    /** ffmetadata values escape `=`, `;`, `#`, `\` and newlines with a backslash. */
    fun escape(value: String) = value.replace(Regex("""([=;#\\\n])"""), """\\$1""")

    private fun sha1(text: String) = MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }
}
