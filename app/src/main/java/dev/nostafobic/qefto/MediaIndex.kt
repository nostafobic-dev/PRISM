package dev.nostafobic.qefto

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import dev.nostafobic.qefto.design.msg
import java.io.File

/**
 * beta44: whether the player can jump within a video, and the fix when it can't.
 *
 * A video saved in pieces without an index (a fragmented MP4 without `sidx`, an MKV without cues, often a live
 * stream's replay, hence often long) plays from the start, but the player can't jump in it: the 10-second buttons,
 * the seek bar and swiping do nothing. The check uses the player's own file readers (Media3's extractors), so it
 * agrees with the player. The fix copies every stream into a new file of the same kind with an index (FFmpeg,
 * `-c copy`: nothing is re-encoded, so it's quick and the quality is unchanged).
 */
@OptIn(UnstableApi::class)
internal object MediaIndex {
    /** Containers the fix writes as they are; anything else becomes MKV. */
    private val SAME = setOf("mp4", "m4v", "mov", "mkv", "webm")

    /** Whether the player can jump within [file]: true, false, or null when it can't tell (unknown or unreadable). */
    fun seekable(file: File): Boolean? = runCatching { seekMap(file)?.isSeekable }.getOrNull()

    /** The extension a fixed copy of a file named [name] gets. */
    fun fixedExtension(name: String): String = name.substringAfterLast('.', "").lowercase().takeIf { it in SAME } ?: "mkv"

    /** FFmpeg arguments that copy every stream of [input] into [output] with an index; progress lines on stdout. */
    fun remuxArguments(input: String, output: String): List<String> = remuxAttempts(input, output).first()

    /**
     * beta45: the ways to try, in order, all copying without re-encoding. The first keeps every stream. The owner's
     * 156-minute MKV failed with it on the phone (the reason wasn't logged), so the next ones keep only video,
     * audio and subtitles and rebuild messy timestamps, then video and audio alone.
     */
    fun remuxAttempts(input: String, output: String): List<List<String>> {
        val mp4 = output.substringAfterLast('.').lowercase() in setOf("mp4", "m4v", "mov")
        val start = listOf("-y", "-v", "error", "-nostdin", "-progress", "pipe:1", "-nostats")
        val end = (if (mp4) listOf("-movflags", "+faststart") else emptyList()) + output
        val timestamps = listOf("-fflags", "+genpts+discardcorrupt", "-err_detect", "ignore_err")
        return listOf(
            start + listOf("-i", input, "-map", "0", "-dn", "-ignore_unknown", "-c", "copy") + end,
            start + timestamps + listOf("-i", input, "-map", "0:v?", "-map", "0:a?", "-map", "0:s?", "-c", "copy",
                "-avoid_negative_ts", "make_zero", "-max_muxing_queue_size", "9999") + end,
            start + timestamps + listOf("-i", input, "-map", "0:v:0", "-map", "0:a?", "-c", "copy",
                "-avoid_negative_ts", "make_zero", "-max_muxing_queue_size", "9999") + end,
        )
    }

    /** beta45: [text] (an FFmpeg message) with the file's paths and name taken out, for the beta log. */
    fun redact(text: String, vararg files: File): String {
        var out = text
        for (f in files) {
            out = out.replace(f.absolutePath, "<file>").replace(f.name, "<name>")
            f.nameWithoutExtension.takeIf { it.length >= 4 }?.let { out = out.replace(it, "<name>") }
        }
        return out.replace(Regex("(/storage|/sdcard|/data|/mnt)/[^\\s:'\"]*"), "<path>").take(600)
    }

    /** Reads [file] with the player's readers until one of them knows how (and whether) it can jump. */
    private fun seekMap(file: File): SeekMap? {
        val uri = Uri.fromFile(file)
        // beta45: the player's own readers (QeftoExtractors), so MKVs it can search by time count as jumpable.
        val extractor = QeftoExtractors().createExtractors(uri, emptyMap()).firstOrNull { e ->
            val source = FileDataSource()
            try {
                val length = source.open(DataSpec(uri))
                runCatching { e.sniff(DefaultExtractorInput(source, 0, length)) }.getOrDefault(false)
            } finally { source.close() }
        } ?: return null
        var map: SeekMap? = null
        extractor.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = Discard
            override fun endTracks() {}
            override fun seekMap(seekMap: SeekMap) { map = seekMap }
        })
        val holder = PositionHolder()
        var position = 0L
        var reads = 0
        val deadline = System.currentTimeMillis() + 10_000
        try {
            while (map == null && reads < 200_000 && System.currentTimeMillis() < deadline) {
                val source = FileDataSource()
                try {
                    val length = source.open(DataSpec.Builder().setUri(uri).setPosition(position).build())
                    val input = DefaultExtractorInput(source, position, if (length == C.LENGTH_UNSET.toLong()) C.LENGTH_UNSET.toLong() else position + length)
                    var result = Extractor.RESULT_CONTINUE
                    while (result == Extractor.RESULT_CONTINUE && map == null) { result = extractor.read(input, holder); reads++ }
                    when (result) {
                        Extractor.RESULT_SEEK -> position = holder.position
                        Extractor.RESULT_END_OF_INPUT -> return map
                    }
                } finally { source.close() }
            }
        } finally { extractor.release() }
        return map
    }

    /** Samples are read and thrown away: only the index matters here. */
    private object Discard : TrackOutput {
        private val scratch = ByteArray(16 * 1024)
        override fun format(format: Format) {}
        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int =
            input.read(scratch, 0, minOf(length, scratch.size))
        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) { data.skipBytes(length) }
        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {}
    }
}

/**
 * beta44: "Fix this video" in the player: gives a local video that can't be jumped in an index. The fixed file is
 * written next to the original under a temporary name and then renamed over it, so the original stays whole until
 * the new one is complete and checked; where that folder can't be written to, a fixed copy goes to Downloads /
 * QEFTO / Video instead. Returns the fixed file's address for the player.
 */
internal object SeekFix {
    fun run(context: android.content.Context, uri: Uri, name: String, jobId: String, durationMs: Long, onProgress: (Float) -> Unit): Uri {
        val original = GrabFiles.localFile(context, uri)
        val ext = MediaIndex.fixedExtension(name.ifBlank { original?.name ?: "video.mkv" })
        val work = File(context.cacheDir, "index-$jobId").apply { deleteRecursively(); mkdirs() }
        try {
            val folder = original?.parentFile?.takeIf { it.canWrite() }
            val size = original?.length() ?: GrabFiles.size(context, uri) ?: 0L
            val room = (folder ?: work).usableSpace - (if (original == null) size else 0L)
            if (room < size + (64L shl 20)) throw java.io.IOException(msg("Not enough free space to fix this video (it needs about {}).", android.text.format.Formatter.formatShortFileSize(context, size)))
            val input = original ?: GrabFiles.fromUri(context, uri, File(work, "source"))
            val output = File(folder ?: work, (if (folder != null) ".qefto-index-$jobId" else "indexed") + ".$ext")
            try {
                MediaEngine.addIndex(context, input, output, jobId, durationMs, onProgress)
                if (folder != null && original != null) {
                    val stem = original.nameWithoutExtension
                    var target = File(folder, "$stem.$ext")
                    if (target != original && target.exists()) target = generateSequence(1) { it + 1 }.map { File(folder, "$stem ($it).$ext") }.first { !it.exists() }
                    java.nio.file.Files.move(output.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
                    if (target != original) original.delete() // a kind the player can't jump in (FLV…) became MKV
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(target.path, original.path).distinct().toTypedArray(), null, null)
                    QeftoLog.i("player", "Added an index to a .${original.extension} video in place")
                    return GrabFiles.uriFor(context, target)
                }
                val stem = (original?.nameWithoutExtension ?: name.substringBeforeLast('.')).ifBlank { "video" }
                val saved = GrabFiles.publish(context, output, Destination().forMedia(audio = false), "$stem (fixed).$ext")
                QeftoLog.i("player", "Saved an indexed copy of a video Qefto can't change in place")
                return saved.uri
            } finally { output.delete() }
        } finally { work.deleteRecursively() }
    }
}
