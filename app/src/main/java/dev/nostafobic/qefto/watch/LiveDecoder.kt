package dev.nostafobic.qefto.watch

import dev.nostafobic.qefto.design.msg
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import org.json.JSONObject
import java.io.DataInputStream
import java.io.EOFException
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import javax.net.ssl.HttpsURLConnection

/**
 * Plays a friend's live screen in QEFTO (N-44): reads the broadcast's `/live` stream (ScreenFeed's wire format:
 * a 16-byte header, then H.264 Annex B video or Opus/AAC audio) and decodes it with Android's hardware decoders,
 * the video straight onto [surface]. Runs on its own thread until [stop] or the end of the stream.
 */
class LiveDecoder(
    private val url: String,
    private val surface: Surface,
    private val onSize: (Int, Int) -> Unit,
    private val onEnd: (String) -> Unit,
) {
    @Volatile private var running = true
    private var connection: HttpsURLConnection? = null
    private var video: MediaCodec? = null
    private var audio: MediaCodec? = null
    private var track: AudioTrack? = null
    private var configured = false
    /** Pixels the decoder was made for. */
    private var room = 0
    private val thread = Thread({ run() }, "qefto-live").apply { isDaemon = true }

    fun start() = thread.start()

    fun stop() {
        running = false
        runCatching { connection?.disconnect() }
        thread.interrupt()
    }

    private fun run() {
        var reason = msg("The broadcast ended.")
        try {
            val c = (URL(url).openConnection() as HttpsURLConnection).apply { connectTimeout = 8000; readTimeout = 20000 }
            connection = c
            if (c.responseCode !in 200..299) throw WatchException(c.responseCode, msg("The live screen isn't available."))
            val input = DataInputStream(c.inputStream.buffered(1 shl 16))
            while (running) {
                val type = input.readUnsignedByte()
                val flags = input.readUnsignedByte()
                input.readShort()
                val length = input.readInt()
                val time = input.readLong()
                if (length < 0 || length > 16 * 1024 * 1024) throw EOFException("Bad packet")
                val payload = ByteArray(length).also { input.readFully(it) }
                when (type) {
                    TYPE_VIDEO_META -> setupVideo(JSONObject(String(payload)))
                    TYPE_VIDEO -> feedVideo(payload, time, flags and FLAG_KEY != 0)
                    TYPE_AUDIO_META -> setupAudio(JSONObject(String(payload)))
                    TYPE_AUDIO -> feedAudio(payload, time)
                    TYPE_END -> { reason = runCatching { JSONObject(String(payload)).optString("reason") }.getOrNull()?.ifBlank { null } ?: reason; break }
                }
            }
        } catch (e: Exception) {
            if (running) reason = (e as? WatchException)?.message ?: msg("The live screen stopped. Check the connection.")
        } finally {
            release()
            if (running) onEnd(reason)
        }
    }

    private fun setupVideo(meta: JSONObject) {
        val w = meta.optInt("width", 1280).coerceAtLeast(16)
        val h = meta.optInt("height", 720).coerceAtLeast(16)
        onSize(w, h)
        // A phone's screen only turns, which a decoder takes as it comes. A computer's window can grow (N-406), and pictures
        // too big for the decoder's buffers would be lost: then a new one, which starts at the key frame that follows.
        if (video != null && w * h <= room) return
        runCatching { video?.stop() }; runCatching { video?.release() }; video = null
        configured = false; room = w * h
        video = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
            configure(MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
                setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
            }, surface, null, 0)
            start()
        }
    }

    private fun feedVideo(frame: ByteArray, timeUs: Long, key: Boolean) {
        val codec = video ?: return
        // Start at a key frame; its SPS and PPS (sent in front of every key frame) go in first as codec config.
        if (!configured) {
            if (!key) return
            val config = parameterSets(frame) ?: return
            queue(codec, config, 0, MediaCodec.BUFFER_FLAG_CODEC_CONFIG)
            configured = true
        }
        queue(codec, frame, timeUs, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
        drain(codec, render = true)
    }

    private fun setupAudio(meta: JSONObject) {
        if (audio != null) return
        val rate = meta.optInt("sampleRate", 48000)
        val channels = meta.optInt("channels", 2).coerceIn(1, 2)
        val opus = meta.optString("codec") == "opus"
        val format = if (opus) MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, rate, channels).apply {
            setByteBuffer("csd-0", opusHead(channels, rate))
            setByteBuffer("csd-1", ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(PRE_SKIP_NS).flip() as ByteBuffer)
            setByteBuffer("csd-2", ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).putLong(PRE_ROLL_NS).flip() as ByteBuffer)
        } else MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels).apply {
            meta.optString("description").takeIf { it.isNotBlank() }?.let { setByteBuffer("csd-0", ByteBuffer.wrap(Base64.getDecoder().decode(it))) }
        }
        audio = runCatching { MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply { configure(format, null, null, 0); start() } }.getOrNull()
        val mask = if (channels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT) * 2)
            .setTransferMode(AudioTrack.MODE_STREAM).build().also { it.play() }
    }

    private fun feedAudio(packet: ByteArray, timeUs: Long) {
        val codec = audio ?: return
        queue(codec, packet, timeUs, 0)
        drain(codec, render = false)
    }

    private fun queue(codec: MediaCodec, data: ByteArray, timeUs: Long, flags: Int) {
        val index = codec.dequeueInputBuffer(20_000)
        if (index < 0) return
        val buffer = codec.getInputBuffer(index) ?: return
        buffer.clear()
        if (data.size > buffer.capacity()) { codec.queueInputBuffer(index, 0, 0, timeUs, 0); return }
        buffer.put(data)
        codec.queueInputBuffer(index, 0, data.size, timeUs, flags)
    }

    private fun drain(codec: MediaCodec, render: Boolean) {
        val info = MediaCodec.BufferInfo()
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 0)
            if (index < 0) break
            if (!render && info.size > 0) {
                val out = codec.getOutputBuffer(index)
                if (out != null) {
                    val pcm = ByteArray(info.size)
                    out.position(info.offset); out.get(pcm)
                    track?.write(pcm, 0, pcm.size, AudioTrack.WRITE_NON_BLOCKING)
                }
            }
            // Video frames go to the screen as soon as they're decoded: this is a live screen, not a film.
            codec.releaseOutputBuffer(index, render)
        }
    }

    private fun release() {
        runCatching { video?.stop() }; runCatching { video?.release() }; video = null
        runCatching { audio?.stop() }; runCatching { audio?.release() }; audio = null
        runCatching { track?.stop() }; runCatching { track?.release() }; track = null
        runCatching { connection?.disconnect() }
    }

    companion object {
        private const val TYPE_VIDEO_META = 1
        private const val TYPE_VIDEO = 2
        private const val TYPE_AUDIO_META = 3
        private const val TYPE_AUDIO = 4
        private const val TYPE_END = 6
        private const val FLAG_KEY = 1
        private const val PRE_SKIP_NS = 6_500_000L
        private const val PRE_ROLL_NS = 80_000_000L

        /** The SPS and PPS NAL units at the front of a key frame, with their start codes; null if there are none. */
        internal fun parameterSets(frame: ByteArray): ByteArray? {
            val out = java.io.ByteArrayOutputStream()
            var i = 0
            val starts = ArrayList<Int>()
            while (i + 3 < frame.size) {
                if (frame[i].toInt() == 0 && frame[i + 1].toInt() == 0 && (frame[i + 2].toInt() == 1 || (frame[i + 2].toInt() == 0 && frame[i + 3].toInt() == 1))) {
                    starts += i; i += if (frame[i + 2].toInt() == 1) 3 else 4
                } else i++
            }
            starts.forEachIndexed { n, start ->
                val header = if (frame[start + 2].toInt() == 1) 3 else 4
                val end = starts.getOrNull(n + 1) ?: frame.size
                val type = frame.getOrNull(start + header)?.toInt()?.and(0x1f) ?: return@forEachIndexed
                if (type == 7 || type == 8) out.write(frame, start, end - start)
            }
            return out.toByteArray().takeIf { it.isNotEmpty() }
        }

        /** The OpusHead Android's Opus decoder needs as its first codec-config buffer. */
        internal fun opusHead(channels: Int, rate: Int): ByteBuffer = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("OpusHead".toByteArray()); put(1); put(channels.toByte()); putShort(312); putInt(rate); putShort(0); put(0)
            flip()
        }
    }
}
