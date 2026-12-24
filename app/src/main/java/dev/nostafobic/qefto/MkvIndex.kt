package dev.nostafobic.qefto

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.ExtractorInput
import java.io.EOFException

/**
 * 2.1.1 (N-392, from the owner's log: "MKV of 114 min without a usable index", and 12 to 17 seconds before a film in the
 * cloud opened where it was left): where the jumps in an MKV can begin, the times of its whole pictures and the places of
 * their clusters. Most films have this list (Cues). Programs that change a film's title or tracks move it behind a second
 * table of contents, which Media3 doesn't follow; [IndexHunt] does, and looks at the end of the file when no table names it.
 */
internal class MkvIndex(val timesUs: LongArray, val positions: LongArray) {
    companion object {
        /**
         * The list in [bytes] from [from] to [to] (what's inside Cues): the places of [video]'s whole pictures, or of the
         * track with the most of them. Null when it can't be this film's: empty, out of order, outside the file or over
         * long before the film is. [segment]: where the places are counted from.
         */
        fun of(bytes: ByteArray, from: Int, to: Int, segment: Long, length: Long, scaleNs: Long, durationUs: Long, video: Int): MkvIndex? {
            val tracks = HashMap<Int, ArrayList<LongArray>>()
            Ebml.inside(bytes, from, to) { point ->
                if (point.id != Ebml.CUE_POINT) return@inside
                var time = -1L
                val places = ArrayList<LongArray>(2)
                Ebml.inside(bytes, point.start, point.end) { e ->
                    if (e.id == Ebml.CUE_TIME) time = Ebml.number(bytes, e)
                    else if (e.id == Ebml.CUE_TRACK_POSITIONS) {
                        var track = 0L; var cluster = -1L
                        Ebml.inside(bytes, e.start, e.end) { p ->
                            if (p.id == Ebml.CUE_TRACK) track = Ebml.number(bytes, p) else if (p.id == Ebml.CUE_CLUSTER) cluster = Ebml.number(bytes, p)
                        }
                        places += longArrayOf(track, cluster)
                    }
                }
                if (time >= 0) for ((track, cluster) in places) if (cluster >= 0) tracks.getOrPut(track.toInt()) { ArrayList() } += longArrayOf(time * scaleNs / 1000, segment + cluster)
            }
            val all = (tracks[video] ?: tracks.values.maxByOrNull { it.size } ?: return null).sortedBy { it[0] }.distinctBy { it[0] }
            val ordered = (1 until all.size).all { all[it][1] >= all[it - 1][1] }
            if (all.size < 2 || !ordered || all.first()[1] < segment || all.last()[1] >= length || all.last()[0] < durationUs / 2) return null
            return MkvIndex(LongArray(all.size) { all[it][0] }, LongArray(all.size) { all[it][1] })
        }

        /**
         * Whether a film played from the cluster [input] is at has a whole picture at or before [untilUs]. Without one the
         * player shows nothing until the next one, seconds past the moment asked. True as well when it can't be told. Only
         * looked at: [input] stays where it is, and what was looked at is read from memory next.
         */
        @OptIn(UnstableApi::class)
        fun wholePictureBy(untilUs: Long, input: ExtractorInput, video: Int, scaleNs: Long): Boolean {
            var bytes = ByteArray(PIECE); var filled = 0
            input.resetPeekPosition()
            fun have(n: Int): Boolean {
                while (filled < n) {
                    if (filled + PIECE > MOST_LOOKED) return false
                    if (bytes.size < filled + PIECE) bytes = bytes.copyOf(minOf(bytes.size * 2, MOST_LOOKED))
                    val left = if (input.length != C.LENGTH_UNSET.toLong()) input.length - input.position - filled else PIECE.toLong()
                    val piece = minOf(PIECE.toLong(), left).toInt()
                    if (piece <= 0 || !input.peekFully(bytes, filled, piece, true)) return false
                    filled += piece
                }
                return true
            }
            /** A block's track, time and flags: a number, two bytes counted from the cluster's time, one byte. */
            fun timeUs(at: Int, clusterTicks: Long): Pair<Int, Long>? {
                val width = Ebml.width(bytes[at]); if (width > 4) return null
                val ticks = ((bytes[at + width].toInt() shl 8) or (bytes[at + width + 1].toInt() and 0xFF)).toShort()
                return Ebml.vint(bytes, at, width).toInt() to (clusterTicks + ticks) * scaleNs / 1000
            }
            try {
                var at = 0; var cluster = 0L
                while (true) {
                    if (!have(at + HEAD)) return true
                    val e = Ebml.at(bytes, at) ?: return true
                    if (e.id == Ebml.CLUSTER) { at = e.start; continue }
                    if (e.size < 0 || e.size > MOST_LOOKED) return true
                    when (e.id) {
                        Ebml.TIMESTAMP -> { cluster = Ebml.number(bytes, e); if (cluster * scaleNs / 1000 > untilUs) return false }
                        Ebml.SIMPLE_BLOCK -> {
                            val (track, time) = timeUs(e.start, cluster) ?: return true
                            if (track == video) {
                                if (bytes[e.start + Ebml.width(bytes[e.start]) + 2].toInt() and 0x80 != 0) return time <= untilUs
                                if (time > untilUs + PAST_US) return false
                            }
                        }
                        Ebml.BLOCK_GROUP -> {
                            if (!have(e.end)) return true
                            var block: Pair<Int, Long>? = null; var whole = true
                            Ebml.inside(bytes, e.start, e.end) { b -> if (b.id == Ebml.BLOCK) block = timeUs(b.start, cluster) else if (b.id == Ebml.REFERENCE) whole = false }
                            block?.let { (track, time) ->
                                if (track == video && whole) return time <= untilUs
                                if (track == video && time > untilUs + PAST_US) return false
                            }
                        }
                    }
                    at = e.end
                }
            } finally { input.resetPeekPosition() }
        }

        private const val PIECE = 256 * 1024
        private const val MOST_LOOKED = 8 shl 20
        private const val HEAD = 32
        /** Pictures aren't stored in the order they show: one this far past the moment means it has been passed. */
        private const val PAST_US = 500_000L
    }
}

/**
 * Looks for an MKV's index where Media3 doesn't: the tables the first one names ([tables], places in the file), then the
 * file's last [TAIL] bytes. The reader goes to [next] and calls [read] there, until [next] is null.
 */
@OptIn(UnstableApi::class)
internal class IndexHunt(private val segment: Long, private val length: Long, tables: List<Long>, private val firstCluster: Long,
    private val list: (bytes: ByteArray, from: Int, to: Int) -> MkvIndex?) {
    private enum class Look { Table, Index, End }

    private val tables = ArrayDeque(tables.filter { it in segment until length })
    private val seen = HashSet(this.tables)
    private var index: Long? = null
    private var end = true
    private var look = Look.End

    var found: MkvIndex? = null
        private set
    /** Where it was, for the log. */
    val where get() = if (look == Look.End) "at its end" else "through its second table"
    /** The next place to read, or null: found, or not there. */
    var next: Long? = null
        private set

    init { step() }

    private fun step() {
        next = if (found != null) null else index?.also { look = Look.Index; index = null }
            ?: tables.removeFirstOrNull()?.also { look = Look.Table }
            ?: maxOf(length - TAIL, firstCluster).takeIf { end && it < length }?.also { look = Look.End; end = false }
    }

    /** Reads at [next]. Nothing usable there: the next look. A reading that breaks off (the network) starts at [next] again. */
    fun read(input: ExtractorInput) {
        try {
            when (look) {
                Look.Index -> element(input, Ebml.CUES, MOST_INDEX)?.let { found = list(it, 0, it.size) }
                Look.Table -> element(input, Ebml.SEEK_HEAD, MOST_TABLE)?.let(::table)
                Look.End -> ByteArray((length - input.position).toInt()).let { input.readFully(it, 0, it.size); found = last(it) }
            }
        } catch (_: EOFException) { /* A place past the end: a table that isn't this file's any more. */ }
        step()
    }

    /** What's inside the element the input is at, if it's [id] and no longer than [most]. */
    private fun element(input: ExtractorInput, id: Int, most: Int): ByteArray? {
        val head = ByteArray(12)
        input.readFully(head, 0, 5)
        val width = Ebml.width(head[4])
        if (width > 8) return null
        input.readFully(head, 5, width - 1)
        val e = Ebml.at(head, 0)?.takeIf { it.id == id && it.size in 1..most } ?: return null
        return ByteArray(e.size.toInt()).also { input.readFully(it, 0, it.size) }
    }

    private fun table(bytes: ByteArray) = Ebml.inside(bytes, 0, bytes.size) { entry ->
        if (entry.id != Ebml.SEEK) return@inside
        var id = 0L; var place = -1L
        Ebml.inside(bytes, entry.start, entry.end) { e -> if (e.id == Ebml.SEEK_ID) id = Ebml.number(bytes, e) else if (e.id == Ebml.SEEK_POSITION) place = Ebml.number(bytes, e) }
        val at = segment + place
        if (place < 0 || at >= length) return@inside
        if (id == Ebml.CUES.toLong()) index = at else if (id == Ebml.SEEK_HEAD.toLong() && seen.size < 8 && seen.add(at)) tables.addLast(at)
    }

    /** The index in the file's last [bytes]: its name, a length that fits, and what it holds is a list of this film's. */
    private fun last(bytes: ByteArray): MkvIndex? {
        for (i in 0..bytes.size - 16) {
            if (bytes[i] != 0x1C.toByte() || bytes[i + 1] != 0x53.toByte() || bytes[i + 2] != 0xBB.toByte() || bytes[i + 3] != 0x6B.toByte()) continue
            val e = Ebml.at(bytes, i) ?: continue
            if (e.size > 0 && e.start + e.size <= bytes.size) list(bytes, e.start, e.end)?.let { return it }
        }
        return null
    }

    companion object {
        private const val TAIL = 512L * 1024
        private const val MOST_TABLE = 1 shl 20
        private const val MOST_INDEX = 16 shl 20
    }
}

/** An MKV's building blocks (EBML), read out of bytes: each has a name ([Element.id]), a length, and what's inside it. */
internal object Ebml {
    /** [start]: where its inside begins; [size] is -1 when the file doesn't say. */
    class Element(val id: Int, val start: Int, val size: Long) { val end get() = start + size.toInt() }

    const val CLUSTER = 0x1F43B675
    const val TIMESTAMP = 0xE7
    const val SIMPLE_BLOCK = 0xA3
    const val BLOCK_GROUP = 0xA0
    const val BLOCK = 0xA1
    const val REFERENCE = 0xFB
    const val SEEK_HEAD = 0x114D9B74
    const val SEEK = 0x4DBB
    const val SEEK_ID = 0x53AB
    const val SEEK_POSITION = 0x53AC
    const val CUES = 0x1C53BB6B
    const val CUE_POINT = 0xBB
    const val CUE_TIME = 0xB3
    const val CUE_TRACK_POSITIONS = 0xB7
    const val CUE_TRACK = 0xF7
    const val CUE_CLUSTER = 0xF1

    /** How many bytes a number that starts with [first] takes: 1 to 8 (9: it isn't one). */
    fun width(first: Byte): Int = Integer.numberOfLeadingZeros(first.toInt() and 0xFF) - 23

    fun vint(bytes: ByteArray, at: Int, width: Int): Long {
        var value = bytes[at].toLong() and (0xFF shr width).toLong()
        for (k in 1 until width) value = (value shl 8) or (bytes[at + k].toLong() and 0xFF)
        return value
    }

    /** The element at [at], or null when there's none (or it doesn't fit before [limit]). */
    fun at(bytes: ByteArray, at: Int, limit: Int = bytes.size): Element? {
        if (at >= limit) return null
        val name = width(bytes[at])
        if (name > 4 || at + name >= limit) return null
        var id = 0
        for (k in 0 until name) id = (id shl 8) or (bytes[at + k].toInt() and 0xFF)
        val width = width(bytes[at + name])
        if (width > 8 || at + name + width > limit) return null
        val size = vint(bytes, at + name, width)
        return Element(id, at + name + width, if (size == (1L shl (7 * width)) - 1) -1 else size)
    }

    /** Each element from [from] to [to], as far as they're whole. */
    inline fun inside(bytes: ByteArray, from: Int, to: Int, each: (Element) -> Unit) {
        var at = from
        while (at < to) {
            val e = at(bytes, at, to) ?: return
            if (e.size < 0 || e.start + e.size > to) return
            each(e)
            at = e.end
        }
    }

    fun number(bytes: ByteArray, e: Element): Long {
        var value = 0L
        for (k in e.start until minOf(e.end, bytes.size)) value = (value shl 8) or (bytes[k].toLong() and 0xFF)
        return value
    }
}
