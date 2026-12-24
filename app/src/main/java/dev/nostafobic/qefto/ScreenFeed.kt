package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong

/**
 * Live screen cast fan-out (decision N-28). The phone's encoder publishes H.264 access units (Annex B) and
 * audio packets here; every viewer gets its own small queue, read as one long byte stream by the hub at
 * `GET /api/b/<id>/live`. The browser decodes it with WebCodecs.
 *
 * Wire format, repeated: a 16-byte header, then the payload.
 * ```
 * u8 type · u8 flags (bit 0 = key frame) · u16 reserved · u32 payload length · i64 timestamp in µs   (big endian)
 * ```
 * A slow viewer never slows the encoder or the other viewers: when its queue passes [QUEUE_LIMIT] its video
 * is dropped up to the next key frame (audio, being tiny, is kept).
 */
internal class ScreenFeed(val audio: Boolean, private val clock: () -> Long = System::currentTimeMillis) {
    data class VideoInfo(val codec: String, val width: Int, val height: Int)
    class AudioInfo(val codec: String, val sampleRate: Int, val channels: Int, val description: ByteArray? = null)

    @Volatile var videoInfo: VideoInfo? = null
        private set
    @Volatile var audioInfo: AudioInfo? = null
        private set
    /** SPS + PPS in Annex B, sent again in front of every key frame so a viewer can start at any key frame. */
    @Volatile private var config: ByteArray = ByteArray(0)
    private val viewers = CopyOnWriteArraySet<Viewer>()
    private val closers = CopyOnWriteArrayList<() -> Unit>()
    @Volatile var closed = false
        private set
    /** Asks the encoder for a key frame (a viewer joined or fell behind). Throttled by [requestKeyFrame]. */
    @Volatile var onKeyFrameNeeded: () -> Unit = {}
    @Volatile private var lastKeyRequest = 0L

    /** Totals for the host's stats line: frames and bytes published since the start. */
    val framesOut = AtomicLong()
    val bytesOut = AtomicLong()
    val viewerCount get() = viewers.size

    /** Called once when the feed closes: the capture service stops itself. */
    fun onClose(action: () -> Unit) { if (closed) action() else closers += action }

    fun configureVideo(width: Int, height: Int, csd: ByteArray) {
        if (closed) return
        config = csd.copyOf()
        val info = VideoInfo(codecString(csd) ?: DEFAULT_CODEC, width, height)
        videoInfo = info
        val meta = packet(TYPE_VIDEO_META, 0, 0, videoJson(info).toByteArray())
        viewers.forEach { it.meta(meta, video = true) }
    }

    fun configureAudio(info: AudioInfo) {
        if (closed || !audio) return
        audioInfo = info
        val meta = packet(TYPE_AUDIO_META, 0, 0, audioJson(info).toByteArray())
        viewers.forEach { it.meta(meta, video = false) }
    }

    fun video(data: ByteArray, key: Boolean, timeUs: Long) {
        if (closed) return
        val payload = if (key && config.isNotEmpty() && !startsWithParameterSets(data)) config + data else data
        val frame = packet(TYPE_VIDEO, if (key) FLAG_KEY else 0, timeUs, payload)
        framesOut.incrementAndGet(); bytesOut.addAndGet(payload.size.toLong())
        viewers.forEach { it.video(frame, key) }
    }

    fun audio(data: ByteArray, timeUs: Long) {
        if (closed || !audio) return
        val frame = packet(TYPE_AUDIO, 0, timeUs, data)
        viewers.forEach { it.audio(frame) }
    }

    /** A new viewer stream. It starts with the current formats and waits for the next key frame. */
    fun open(): Viewer {
        val viewer = Viewer()
        if (closed) { viewer.end(END_STOPPED); return viewer }
        videoInfo?.let { viewer.meta(packet(TYPE_VIDEO_META, 0, 0, videoJson(it).toByteArray()), video = true) }
        audioInfo?.let { viewer.meta(packet(TYPE_AUDIO_META, 0, 0, audioJson(it).toByteArray()), video = false) }
        viewers += viewer
        requestKeyFrame(force = true)
        return viewer
    }

    /** Ends every viewer stream with [reason] and stops accepting frames. */
    fun close(reason: String = END_STOPPED) {
        if (closed) return
        closed = true
        viewers.forEach { it.end(reason) }
        viewers.clear()
        closers.forEach { runCatching(it) }
        closers.clear()
    }

    internal fun requestKeyFrame(force: Boolean = false) {
        val now = clock()
        if (!force && now - lastKeyRequest < KEY_REQUEST_GAP_MS) return
        lastKeyRequest = now
        runCatching { onKeyFrameNeeded() }
    }

    fun json() = obj(
        "live" to !closed, "audio" to audio,
        "width" to (videoInfo?.width ?: 0), "height" to (videoInfo?.height ?: 0),
    )

    /** One viewer's queue, read by the hub as the body of its `/live` response. */
    inner class Viewer internal constructor() : InputStream() {
        private val lock = Object()
        private val queue = ArrayDeque<Packet>()
        private var queued = 0L
        private var current: ByteArray? = null
        private var position = 0
        private var needKey = true
        private var ended = false
        private var finishing = false

        internal fun meta(frame: ByteArray, video: Boolean) = synchronized(lock) {
            if (finishing) return
            push(Packet(frame, video = false))
            // A new video format can't continue the old one: wait for its first key frame.
            if (video) { needKey = true; requestKeyFrame(force = true) }
        }

        internal fun video(frame: ByteArray, key: Boolean) = synchronized(lock) {
            if (finishing) return
            if (needKey && !key) return
            if (queued + frame.size > QUEUE_LIMIT) {
                // Too slow for the stream: forget the video that's waiting and restart at a key frame.
                dropVideo()
                needKey = true
                requestKeyFrame()
                if (!key) return
            }
            needKey = false
            push(Packet(frame, video = true))
        }

        internal fun audio(frame: ByteArray) = synchronized(lock) {
            if (finishing || queued + frame.size > QUEUE_LIMIT + AUDIO_SLACK) return
            push(Packet(frame, video = false))
        }

        /** Sends an end frame with [reason]; the stream finishes once the viewer has read it. */
        internal fun end(reason: String) = synchronized(lock) {
            if (finishing) return
            dropVideo()
            push(Packet(packet(TYPE_END, 0, 0, obj("reason" to reason).toString().toByteArray()), video = false))
            finishing = true
            lock.notifyAll()
        }

        private fun push(packet: Packet) {
            queue.addLast(packet); queued += packet.bytes.size
            lock.notifyAll()
        }

        private fun dropVideo() {
            val kept = queue.filterNot { it.video }
            queue.clear(); queue.addAll(kept)
            queued = kept.sumOf { it.bytes.size.toLong() }
        }

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            synchronized(lock) {
                while (current == null) {
                    val next = queue.removeFirstOrNull()
                    if (next != null) { current = next.bytes; position = 0; queued -= next.bytes.size; break }
                    if (ended || finishing) return -1
                    val until = System.currentTimeMillis() + PING_MS
                    while (queue.isEmpty() && !ended && !finishing) {
                        val wait = until - System.currentTimeMillis()
                        if (wait <= 0) break
                        lock.wait(wait)
                    }
                    // Nothing to say for a while: a ping keeps the connection alive and lets a dead one fail fast.
                    if (queue.isEmpty() && !ended && !finishing) push(Packet(PING, video = false))
                }
                val bytes = current!!
                val n = minOf(len, bytes.size - position)
                System.arraycopy(bytes, position, b, off, n)
                position += n
                if (position == bytes.size) current = null
                return n
            }
        }

        override fun available(): Int = synchronized(lock) { (current?.let { it.size - position } ?: 0) }

        override fun close() {
            synchronized(lock) { ended = true; queue.clear(); queued = 0; current = null; lock.notifyAll() }
            viewers.remove(this)
        }
    }

    private class Packet(val bytes: ByteArray, val video: Boolean)

    companion object {
        const val TYPE_VIDEO_META = 1
        const val TYPE_VIDEO = 2
        const val TYPE_AUDIO_META = 3
        const val TYPE_AUDIO = 4
        const val TYPE_PING = 5
        const val TYPE_END = 6
        const val FLAG_KEY = 1
        const val HEADER = 16
        const val DEFAULT_CODEC = "avc1.42E01F"
        val END_STOPPED = msg("The host stopped sharing their screen.")
        /** About 2 s of 1080p video: past this a viewer is too slow and skips ahead to the next key frame. */
        const val QUEUE_LIMIT = 2L * 1024 * 1024
        private const val AUDIO_SLACK = 256L * 1024
        const val PING_MS = 2_000L
        private const val KEY_REQUEST_GAP_MS = 400L
        private val PING = packet(TYPE_PING, 0, 0, ByteArray(0))

        fun packet(type: Int, flags: Int, timeUs: Long, payload: ByteArray): ByteArray =
            ByteBuffer.allocate(HEADER + payload.size).apply {
                put(type.toByte()); put(flags.toByte()); putShort(0); putInt(payload.size); putLong(timeUs); put(payload)
            }.array()

        /** WebCodecs codec string (`avc1.PPCCLL`) from the SPS in [csd], or null if there's no SPS. */
        fun codecString(csd: ByteArray): String? {
            val sps = nalUnits(csd).firstOrNull { (it.first < csd.size) && (csd[it.first].toInt() and 0x1F) == 7 } ?: return null
            val start = sps.first
            if (start + 3 >= csd.size) return null
            return "avc1.%02X%02X%02X".format(csd[start + 1].toInt() and 0xFF, csd[start + 2].toInt() and 0xFF, csd[start + 3].toInt() and 0xFF)
        }

        /** (start, end) of each NAL unit's payload (after its start code) in an Annex B buffer. */
        fun nalUnits(data: ByteArray): List<Pair<Int, Int>> {
            val starts = mutableListOf<Int>()
            var i = 0
            while (i + 2 < data.size) {
                if (data[i].toInt() == 0 && data[i + 1].toInt() == 0 && data[i + 2].toInt() == 1) { starts += i + 3; i += 3 } else i++
            }
            return starts.mapIndexed { n, s ->
                var end = if (n + 1 < starts.size) starts[n + 1] - 3 else data.size
                if (n + 1 < starts.size && end > s && data[end - 1].toInt() == 0) end-- // 4-byte start code
                s to end
            }
        }

        private fun startsWithParameterSets(data: ByteArray): Boolean =
            nalUnits(data).firstOrNull()?.let { (s, _) -> s < data.size && (data[s].toInt() and 0x1F) == 7 } == true

        private fun videoJson(info: VideoInfo) = obj("codec" to info.codec, "width" to info.width, "height" to info.height).toString()

        private fun audioJson(info: AudioInfo) = obj(
            "codec" to info.codec, "sampleRate" to info.sampleRate, "channels" to info.channels,
            "description" to info.description?.let { Base64.getEncoder().encodeToString(it) },
        ).toString()
    }
}
