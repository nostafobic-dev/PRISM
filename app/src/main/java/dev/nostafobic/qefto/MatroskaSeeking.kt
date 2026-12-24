package dev.nostafobic.qefto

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
import androidx.media3.extractor.IndexSeekMap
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
 *
 * 2.1.1 (N-392): the file's own index is looked for first, where Media3 doesn't ([IndexHunt]): most of these films have one,
 * and with it a jump goes straight to its place instead of searching, over the network too. The search by time is left for
 * files that truly have none, and begins at a whole picture now, so the picture doesn't stand still after the jump.
 */
@OptIn(UnstableApi::class)
internal class QeftoExtractors : ExtractorsFactory {
    private val inner = DefaultExtractorsFactory()
    // Media3's defaults; the media source factory sets them again through the methods below.
    private var subtitles: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var transcoding = true

    override fun createExtractors(): Array<Extractor> = swap(inner.createExtractors(), null)
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        swap(inner.createExtractors(uri, responseHeaders), uri.toString())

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

    private fun swap(all: Array<Extractor>, file: String?): Array<Extractor> = all.map {
        // The same settings DefaultExtractorsFactory gives its own MKV reader.
        if (it is MatroskaExtractor) SeekingMatroskaExtractor(subtitles, if (transcoding) 0 else MatroskaExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA, file) else it
    }.toTypedArray()
}

/**
 * Media3's MKV reader that finds the index Media3 missed, or searches by time when there's none (see [QeftoExtractors]).
 * Media3 keeps its reader's main steps final, so this wraps one ([Watched], which only notes the time scale, the tables and
 * where the first cluster starts) and steps in before it. [file]: its address, for the index found last time.
 */
@OptIn(UnstableApi::class)
internal class SeekingMatroskaExtractor(subtitles: SubtitleParser.Factory, flags: Int, private val file: String? = null) : Extractor {
    private val inner = Watched(subtitles, flags)
    private var length = C.LENGTH_UNSET.toLong()
    private var seeker: ClusterSeeker? = null
    /** After a jump: the input may sit mid-element, so the next cluster is found before reading on. */
    private var resync = false
    private lateinit var output: ExtractorOutput
    private var durationUs = C.TIME_UNSET
    /** Looking for the file's own index; the reader goes back to [back] after it. */
    private var hunt: IndexHunt? = null
    /** Whether the jumps go by an index found that way. */
    private var hunted = false
    private var back = 0L
    /** The moment asked for, while the place found may still be moved to a whole picture before it. */
    private var goalUs = C.TIME_UNSET
    private var earlier = 0

    /** Whether this file is being searched by time (its own index couldn't be used). */
    val searching get() = seeker != null

    override fun sniff(input: ExtractorInput): Boolean = inner.sniff(input)
    override fun release() = inner.release()
    override fun getUnderlyingImplementation(): Extractor = inner

    override fun init(output: ExtractorOutput) {
        this.output = output
        inner.init(object : ExtractorOutput by output {
            override fun seekMap(seekMap: SeekMap) {
                if (!seekMap.isSeekable && seekMap.durationUs != C.TIME_UNSET && length > 0 && inner.firstCluster != C.INDEX_UNSET.toLong()) {
                    durationUs = seekMap.durationUs
                    val known = file?.let { synchronized(found) { found["$it|$length"] } }
                    if (known != null) use(known)
                    else hunt = IndexHunt(inner.segment, length, inner.tables, inner.firstCluster) { bytes, from, to ->
                        MkvIndex.of(bytes, from, to, inner.segment, length, inner.timecodeScaleNs, durationUs, inner.video)
                    }
                } else output.seekMap(seekMap)
            }
        })
    }

    private fun use(index: MkvIndex) { hunted = true; output.seekMap(IndexSeekMap(index.positions, index.timesUs, durationUs)) }

    private fun searchByTime() {
        val s = ClusterSeeker(durationUs, (inner.firstCluster - 16).coerceAtLeast(0), length, inner.timecodeScaleNs) { resync = true }
        seeker = s
        QeftoLog.i("player", "MKV of ${durationUs / 60_000_000} min without an index: jumps search the file by time")
        output.seekMap(s.seekMap)
    }

    /** One step of the look for the index; at its end, back to where the film was being read. */
    private fun look(hunt: IndexHunt, input: ExtractorInput, seekPosition: PositionHolder): Int {
        val to = hunt.next ?: back
        if (hunt.next == null) {
            this.hunt = null
            val index = hunt.found
            if (index == null) searchByTime() else {
                QeftoLog.i("player", "MKV of ${durationUs / 60_000_000} min: its index found ${hunt.where} (${index.timesUs.size} places)")
                file?.let { synchronized(found) { found["$it|$length"] = index } }
                use(index)
            }
        }
        if (input.position != to) { seekPosition.position = to; return Extractor.RESULT_SEEK }
        if (this.hunt != null) hunt.read(input)
        return Extractor.RESULT_CONTINUE
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        if (input.length != C.LENGTH_UNSET.toLong()) length = input.length
        hunt?.let { return look(it, input, seekPosition) }
        seeker?.let { if (it.isSeeking) return it.handlePendingSeek(input, seekPosition) }
        if (resync) {
            val cluster = skipToCluster(input) ?: return Extractor.RESULT_END_OF_INPUT
            resync = false
            val s = seeker
            if (s != null && goalUs != C.TIME_UNSET && inner.video != 0) {
                val startUs = cluster.ticks * inner.timecodeScaleNs / 1000
                if (earlier < MOST_EARLIER && startUs > 0 && !MkvIndex.wholePictureBy(goalUs, input, inner.video, inner.timecodeScaleNs)) {
                    earlier++
                    s.setSeekTargetUs(startUs - 1)
                    return Extractor.RESULT_CONTINUE
                }
                goalUs = C.TIME_UNSET
            }
        }
        val result = inner.read(input, seekPosition)
        if (hunt == null) return result
        // The film's head has just been read and said nothing of an index.
        if (result == Extractor.RESULT_END_OF_INPUT) { hunt = null; searchByTime(); return result }
        back = if (result == Extractor.RESULT_SEEK) seekPosition.position else input.position
        return Extractor.RESULT_CONTINUE
    }

    override fun seek(position: Long, timeUs: Long) {
        inner.seek(position, timeUs)
        if (hunt != null) back = position
        // A place from an index found this way is only trusted to be near a cluster; Media3's own index is left to it.
        resync = position > 0 && (hunted || seeker != null)
        val s = seeker ?: return
        goalUs = if (timeUs != 0L) timeUs else C.TIME_UNSET
        earlier = 0
        if (timeUs != 0L) s.setSeekTargetUs(timeUs)
    }

    /** The reader itself, noting what the look for the index and the time search need. */
    private class Watched(subtitles: SubtitleParser.Factory, flags: Int) : MatroskaExtractor(subtitles, flags) {
        var timecodeScaleNs = 1_000_000L
        var firstCluster = C.INDEX_UNSET.toLong()
        /** Where the film's inside begins: places in its tables are counted from there. */
        var segment = 0L
        /** The other tables of contents its first one names. */
        val tables = ArrayList<Long>()
        /** The first video track's number, 0 without one. */
        var video = 0
        private var track = 0L
        private var entry = 0L
        private var place = -1L

        override fun integerElement(id: Int, value: Long) {
            when (id) {
                ID_TIMESTAMP_SCALE -> if (value > 0) timecodeScaleNs = value
                Ebml.SEEK_POSITION -> place = value
                ID_TRACK_NUMBER -> track = value
                ID_TRACK_TYPE -> kind = value
            }
            super.integerElement(id, value)
        }

        private var kind = 0L

        override fun binaryElement(id: Int, contentSize: Int, input: ExtractorInput) {
            if (id == Ebml.SEEK_ID && contentSize in 1..4) {
                val name = ByteArray(contentSize)
                input.resetPeekPosition(); input.peekFully(name, 0, contentSize); input.resetPeekPosition()
                entry = name.fold(0L) { all, b -> (all shl 8) or (b.toLong() and 0xFF) }
            }
            super.binaryElement(id, contentSize, input)
        }

        override fun startMasterElement(id: Int, contentPosition: Long, contentSize: Long) {
            when (id) {
                ID_CLUSTER_ELEMENT -> if (firstCluster == C.INDEX_UNSET.toLong()) firstCluster = contentPosition
                ID_SEGMENT -> segment = contentPosition
                Ebml.SEEK -> { entry = 0; place = -1 }
                ID_TRACK_ENTRY -> { track = 0; kind = 0 }
            }
            super.startMasterElement(id, contentPosition, contentSize)
        }

        override fun endMasterElement(id: Int) {
            if (id == Ebml.SEEK && entry == Ebml.SEEK_HEAD.toLong() && place >= 0) tables += segment + place
            if (id == ID_TRACK_ENTRY && kind == 1L && video == 0) video = track.toInt()
            super.endMasterElement(id)
        }
    }

    /** Moves [input] to the next cluster's start; null at the end of the file. */
    private fun skipToCluster(input: ExtractorInput): Hit? {
        val buffer = ByteArray(SCAN_BYTES)
        // It nearly always begins right here: a little is enough to see it, over the network too.
        var first = true
        while (true) {
            val left = if (input.length != C.LENGTH_UNSET.toLong()) input.length - input.position else SCAN_BYTES.toLong()
            if (left < MIN_CLUSTER_HEAD) return null
            val n = minOf(if (first) FIRST_BYTES.toLong() else SCAN_BYTES.toLong(), left).toInt()
            first = false
            input.resetPeekPosition()
            if (!input.peekFully(buffer, 0, n, true)) return null
            findCluster(buffer, n)?.let { input.resetPeekPosition(); input.skipFully(it.offset); return it }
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
        private const val ID_CLUSTER_ELEMENT = Ebml.CLUSTER
        private const val ID_SEGMENT = 0x18538067
        private const val ID_TRACK_ENTRY = 0xAE
        private const val ID_TRACK_NUMBER = 0xD7
        private const val ID_TRACK_TYPE = 0x83
        private const val FIRST_BYTES = 4 * 1024
        /** How often the search by time goes to the cluster before, for a whole picture to begin with. */
        private const val MOST_EARLIER = 4
        /** The indexes found lately, by address and length: a film opened again needn't be looked through again. */
        private val found = object : LinkedHashMap<String, MkvIndex>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MkvIndex>) = size > 8
        }

        /** Tests: as after Qefto was closed. */
        fun forget() = synchronized(found) { found.clear() }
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
