package dev.nostafobic.prism

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.BinarySearchSeeker
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser

/**
 * beta45: the player's file readers, with one change: MKV files that know their length but whose index the player
 * can't use become jumpable.
 *
 * Media3 only finds an MKV's index (its cues) through the table at the start of the file; when the index is missing,
 * or that table points to another table instead (the owner's 156-minute MKV), it plays the file but turns jumping
 * off. [SeekingMatroskaExtractor] then searches the file by time instead, as VLC does and as Media3 already does for
 * TS files: it guesses a place, finds the next MKV cluster there, reads its timestamp, and narrows down
 * (Media3's [BinarySearchSeeker]). Nothing in the file changes. Files with a usable index are read as before.
 */
@OptIn(UnstableApi::class)
internal class PrismExtractors : ExtractorsFactory {
    private val inner = DefaultExtractorsFactory()
    // Media3's defaults; the media source factory sets them again through the methods below.
    private var subtitles: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var transcoding = true

    override fun createExtractors(): Array<Extractor> = swap(inner.createExtractors())
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        swap(inner.createExtractors(uri, responseHeaders))

    override fun experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled: Boolean): ExtractorsFactory {
        transcoding = textTrackTranscodingEnabled
        inner.experimentalSetTextTrackTranscodingEnabled(textTrackTranscodingEnabled)
        return this
    }

    override fun setSubtitleParserFactory(subtitleParserFactory: SubtitleParser.Factory): ExtractorsFactory {
        subtitles = subtitleParserFactory
        inner.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }

    override fun experimentalSetCodecsToParseWithinGopSampleDependencies(codecsToParseWithinGopSampleDependencies: Int): ExtractorsFactory {
        inner.experimentalSetCodecsToParseWithinGopSampleDependencies(codecsToParseWithinGopSampleDependencies)
        return this
    }

    private fun swap(all: Array<Extractor>): Array<Extractor> = all.map {
        // The same settings DefaultExtractorsFactory gives its own MKV reader.
        if (it is MatroskaExtractor) SeekingMatroskaExtractor(subtitles, if (transcoding) 0 else MatroskaExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA) else it
    }.toTypedArray()
}

/**
 * Media3's MKV reader that searches by time when the file's index can't be used (see [PrismExtractors]). Media3
 * keeps its reader's main steps final, so this wraps one ([Watched], which only notes the time scale and where the
 * first cluster starts) and steps in before it.
 */
@OptIn(UnstableApi::class)
internal class SeekingMatroskaExtractor(subtitles: SubtitleParser.Factory, flags: Int) : Extractor {
    private val inner = Watched(subtitles, flags)
    private var length = C.LENGTH_UNSET.toLong()
    private var seeker: ClusterSeeker? = null
    /** After a jump: the input may sit mid-element, so the next cluster is found before reading on. */
    private var resync = false

    /** Whether this file is being searched by time (its own index couldn't be used). */
    val searching get() = seeker != null

    override fun sniff(input: ExtractorInput): Boolean = inner.sniff(input)
    override fun release() = inner.release()
    override fun getUnderlyingImplementation(): Extractor = inner

    override fun init(output: ExtractorOutput) {
        inner.init(object : ExtractorOutput by output {
            override fun seekMap(seekMap: SeekMap) {
                if (!seekMap.isSeekable && seekMap.durationUs != C.TIME_UNSET && length > 0 && inner.firstCluster != C.INDEX_UNSET.toLong()) {
                    val s = ClusterSeeker(seekMap.durationUs, (inner.firstCluster - 16).coerceAtLeast(0), length, inner.timecodeScaleNs) { resync = true }
                    seeker = s
                    PrismLog.i("player", "MKV of ${seekMap.durationUs / 60_000_000} min without a usable index: jumps search the file by time")
                    output.seekMap(s.seekMap)
                } else output.seekMap(seekMap)
            }
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (input.length != C.LENGTH_UNSET.toLong()) length = input.length
        seeker?.let { if (it.isSeeking) return it.handlePendingSeek(input, seekPosition) }
        if (resync) {
            if (!skipToCluster(input)) return Extractor.RESULT_END_OF_INPUT
            resync = false
        }
        return inner.read(input, seekPosition)
    }

    override fun seek(position: Long, timeUs: Long) {
        inner.seek(position, timeUs)
        val s = seeker ?: return
        if (timeUs != 0L) s.setSeekTargetUs(timeUs)
        resync = position > 0
    }

    /** The reader itself, noting what the time search needs. */
    private class Watched(subtitles: SubtitleParser.Factory, flags: Int) : MatroskaExtractor(subtitles, flags) {
        var timecodeScaleNs = 1_000_000L
        var firstCluster = C.INDEX_UNSET.toLong()

        override fun integerElement(id: Int, value: Long) {
            if (id == ID_TIMESTAMP_SCALE && value > 0) timecodeScaleNs = value
            super.integerElement(id, value)
        }

        override fun startMasterElement(id: Int, contentPosition: Long, contentSize: Long) {
            if (id == ID_CLUSTER_ELEMENT && firstCluster == C.INDEX_UNSET.toLong()) firstCluster = contentPosition
            super.startMasterElement(id, contentPosition, contentSize)
        }
    }

    /** Moves [input] to the next cluster's start; false at the end of the file. */
    private fun skipToCluster(input: ExtractorInput): Boolean {
        val buffer = ByteArray(SCAN_BYTES)
        while (true) {
            val left = if (input.length != C.LENGTH_UNSET.toLong()) input.length - input.position else SCAN_BYTES.toLong()
            if (left < MIN_CLUSTER_HEAD) return false
            val n = minOf(SCAN_BYTES.toLong(), left).toInt()
            input.resetPeekPosition()
            if (!input.peekFully(buffer, 0, n, true)) return false
            findCluster(buffer, n)?.let { input.resetPeekPosition(); input.skipFully(it.offset); return true }
            input.resetPeekPosition()
            input.skipFully(maxOf(1, n - MIN_CLUSTER_HEAD))
        }
    }

    /** Media3's binary search over the file, by cluster timestamps. */
    private class ClusterSeeker(durationUs: Long, floor: Long, length: Long, scaleNs: Long, private val finished: () -> Unit) :
        BinarySearchSeeker(DefaultSeekTimestampConverter(), Finder(scaleNs), durationUs, 0, durationUs + 1, floor, length, 8 * 1024, 16 * 1024) {
        override fun onSeekOperationFinished(foundTargetFrame: Boolean, resultPosition: Long) = finished()

        private class Finder(private val scaleNs: Long) : TimestampSeeker {
            override fun searchForTimestamp(input: ExtractorInput, targetTimestamp: Long): TimestampSearchResult {
                val start = input.position
                val left = if (input.length != C.LENGTH_UNSET.toLong()) input.length - start else WINDOW_BYTES.toLong()
                val n = minOf(WINDOW_BYTES.toLong(), left).toInt()
                if (n < MIN_CLUSTER_HEAD) return TimestampSearchResult.NO_TIMESTAMP_IN_RANGE_RESULT
                // Every cluster in the window, like Media3's TS seeker reads every timestamp in its window: the last one
                // at or before the moment, followed by one after it, is the place. The range always shrinks: too far
                // moves the top to where this search began; too early moves the bottom past where it began. The window
                // is read a piece at a time and the search stops as soon as it knows (a cloud video downloads less).
                val buffer = ByteArray(n)
                var filled = 0
                var scanned = 0
                var previous = -1L
                var previousUs = 0L
                while (filled < n) {
                    val piece = minOf(PIECE_BYTES, n - filled)
                    if (!input.peekFully(buffer, filled, piece, true)) break
                    filled += piece
                    val end = if (filled == n) filled else filled - MIN_CLUSTER_HEAD
                    while (true) {
                        val hit = findCluster(buffer, end, scanned) ?: break
                        val timeUs = hit.ticks * scaleNs / 1000
                        val position = start + hit.offset
                        if (timeUs > targetTimestamp) {
                            return if (previous < 0) TimestampSearchResult.overestimatedResult(timeUs, start)
                            else TimestampSearchResult.targetFoundResult(previous)
                        }
                        if (targetTimestamp - timeUs <= FOUND_WITHIN_US) return TimestampSearchResult.targetFoundResult(position)
                        previous = position
                        previousUs = timeUs
                        scanned = hit.offset + 4
                    }
                    scanned = maxOf(scanned, end - MIN_CLUSTER_HEAD + 1).coerceAtLeast(0)
                }
                return if (previous < 0) TimestampSearchResult.NO_TIMESTAMP_IN_RANGE_RESULT
                else TimestampSearchResult.underestimatedResult(previousUs, if (previous > start) previous else start + 1)
            }
        }
    }

    internal class Hit(val offset: Int, val ticks: Long)

    internal companion object {
        private const val ID_TIMESTAMP_SCALE = 0x2AD7B1
        private const val ID_CLUSTER_ELEMENT = 0x1F43B675
        private const val SCAN_BYTES = 1 shl 20
        private const val WINDOW_BYTES = 8 shl 20
        private const val PIECE_BYTES = 256 * 1024
        private const val MIN_CLUSTER_HEAD = 32
        /** A cluster starting this little before the asked moment is the place: the frames before it are skipped. */
        private const val FOUND_WITHIN_US = 3_000_000L

        /**
         * The first real cluster in [buffer]: its ID, a valid size, then (after an optional CRC-32) its timestamp
         * element, so four bytes inside a video frame that happen to match the ID aren't taken for one.
         */
        fun findCluster(buffer: ByteArray, n: Int, from: Int = 0): Hit? {
            var i = from
            while (i + MIN_CLUSTER_HEAD <= n) {
                if (buffer[i] == 0x1F.toByte() && buffer[i + 1] == 0x43.toByte() && buffer[i + 2] == 0xB6.toByte() && buffer[i + 3] == 0x75.toByte()) {
                    val first = buffer[i + 4].toInt() and 0xFF
                    if (first != 0) {
                        var j = i + 4 + Integer.numberOfLeadingZeros(first) - 24 + 1
                        if (buffer[j] == 0xBF.toByte() && buffer[j + 1] == 0x84.toByte()) j += 6
                        if (j + 2 < n && buffer[j] == 0xE7.toByte()) {
                            val size = buffer[j + 1].toInt() and 0xFF
                            val bytes = size and 0x0F
                            if (size and 0xF0 == 0x80 && bytes in 1..8 && j + 2 + bytes <= n) {
                                var ticks = 0L
                                for (k in 0 until bytes) ticks = (ticks shl 8) or (buffer[j + 2 + k].toLong() and 0xFF)
                                return Hit(i, ticks)
                            }
                        }
                    }
                }
                i++
            }
            return null
        }
    }
}
