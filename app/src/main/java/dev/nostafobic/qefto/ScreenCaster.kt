package dev.nostafobic.qefto

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.view.Display
import android.view.Surface
import dev.nostafobic.qefto.design.msg
import kotlin.math.max
import kotlin.math.roundToInt

/** Screen cast quality: the longer side of the picture and the target bit rate. */
enum class CastQuality(val label: String, val longSide: Int, val bitrate: Int, val fps: Int) {
    Smooth(msg("720p · smooth"), 1280, 5_000_000, 30),
    Sharp(msg("1080p · sharp"), 1920, 9_000_000, 30),
    Fluid(msg("720p · 60 fps"), 1280, 7_000_000, 60);

    companion object { fun of(name: String?) = entries.firstOrNull { it.name == name } ?: Smooth }
}

/**
 * Captures the screen (and, if asked, what other apps play) into a [ScreenFeed] (decision N-28).
 *
 * Video: MediaProjection → VirtualDisplay → H.264 hardware encoder (no B-frames, low latency, at least 10 fps
 * even on a still screen so new viewers see a picture quickly). Rotating the phone or resizing a shared app
 * restarts the encoder at the new size; viewers get the new format and the next key frame.
 *
 * Sound: AudioPlaybackCapture (media, games and unknown usages only, never the microphone) → Opus, or AAC
 * where there's no Opus encoder. Apps that opt out of capture stay silent, as Android intends.
 */
internal class ScreenCaster(
    private val context: Context,
    private val projection: MediaProjection,
    private val feed: ScreenFeed,
    private val quality: CastQuality,
    private val onStopped: () -> Unit,
) {
    private val thread = HandlerThread("qefto-cast").apply { start() }
    private val handler = Handler(thread.looper)
    private val displays = context.getSystemService(DisplayManager::class.java)
    private var display: VirtualDisplay? = null
    private var encoder: Encoder? = null
    private var audio: AudioPipe? = null
    @Volatile private var stopped = false
    /** Size of the shared content when it isn't the whole screen (Android 14 single-app sharing). */
    private var contentSize: Pair<Int, Int>? = null

    /** Size and frame rate of the picture being sent, for the host's stats line. */
    @Volatile var size = 0 to 0
        private set

    private val callback = object : MediaProjection.Callback() {
        override fun onStop() { handler.post { stop() } }
        override fun onCapturedContentResize(width: Int, height: Int) {
            handler.post { if (width > 0 && height > 0) { contentSize = width to height; resize() } }
        }
    }

    private val rotation = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) { if (displayId == Display.DEFAULT_DISPLAY && contentSize == null) handler.post { resize() } }
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
    }

    fun start(withAudio: Boolean) {
        // Android 14+ requires the callback before the virtual display exists.
        projection.registerCallback(callback, handler)
        handler.post {
            try {
                val (w, h) = target()
                val e = Encoder(w, h).also { encoder = it }
                display = projection.createVirtualDisplay("Qefto screen cast", w, h, densityDpi(),
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, e.surface, null, handler)
                size = w to h
                feed.onKeyFrameNeeded = { encoder?.requestKeyFrame() }
                displays.registerDisplayListener(rotation, handler)
                if (withAudio) audio = runCatching { AudioPipe(projection, feed).also { it.start() } }.getOrNull()
            } catch (e: Exception) {
                lastError = userError(e)
                stop()
            }
        }
    }

    /** True if sound capture is running (it can fail when another app holds the capture). */
    val sound get() = audio != null

    private fun resize() {
        if (stopped) return
        val (w, h) = target()
        if (w to h == size) return
        val old = encoder
        val next = try { Encoder(w, h) } catch (e: Exception) { lastError = userError(e); return }
        encoder = next
        display?.resize(w, h, densityDpi())
        display?.surface = next.surface
        size = w to h
        old?.release()
    }

    /** The picture size: the screen (or shared app) scaled so its longer side fits the quality, in multiples of 16. */
    private fun target(): Pair<Int, Int> {
        val (rawW, rawH) = contentSize ?: screenSize()
        val scale = minOf(1f, quality.longSide.toFloat() / max(rawW, rawH))
        var w = align((rawW * scale).roundToInt())
        var h = align((rawH * scale).roundToInt())
        val caps = videoCapabilities()
        // Step down until the hardware encoder accepts the size (some cap at 1080p or need smaller frames).
        var guard = 0
        while (caps != null && !caps.isSizeSupported(w, h) && guard++ < 8) { w = align((w * 0.85f).roundToInt()); h = align((h * 0.85f).roundToInt()) }
        return w to h
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        val point = android.graphics.Point()
        displays.getDisplay(Display.DEFAULT_DISPLAY).getRealSize(point)
        return point.x to point.y
    }

    private fun densityDpi() = context.resources.displayMetrics.densityDpi

    private fun align(v: Int) = max(16, v / 16 * 16)

    /**
     * Ends the capture on its own thread ([onStopped] says when it's done): waiting for the encoder there takes up to half
     * a second, which froze the page when the main thread did it (2.1.0, 373). False when it has ended already.
     */
    fun end(): Boolean = handler.post(::stop)

    /** On the capture's own thread. */
    private fun stop() {
        if (stopped) return
        stopped = true
        runCatching { displays.unregisterDisplayListener(rotation) }
        runCatching { projection.unregisterCallback(callback) }
        audio?.stop(); audio = null
        runCatching { display?.release() }; display = null
        encoder?.release(); encoder = null
        runCatching { projection.stop() }
        thread.quitSafely()
        onStopped()
    }

    /** One H.264 encoder with its own drain thread. */
    private inner class Encoder(val width: Int, val height: Int) {
        private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val surface: Surface
        @Volatile private var running = true
        @Volatile private var lastKeyRequest = 0L
        private val drain: Thread

        init {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, quality.bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, quality.fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
                // A still screen produces no frames; repeat the last one so viewers and their decoders keep up.
                setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000)
                setInteger(MediaFormat.KEY_PRIORITY, 0)
                setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
                setInteger(MediaFormat.KEY_LATENCY, 1)
                highProfile()?.let { (profile, level) ->
                    setInteger(MediaFormat.KEY_PROFILE, profile); setInteger(MediaFormat.KEY_LEVEL, level)
                }
            }
            try {
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            } catch (e: Exception) {
                // Some encoders refuse the profile or latency keys: fall back to the plain format.
                format.removeKey(MediaFormat.KEY_PROFILE); format.removeKey(MediaFormat.KEY_LEVEL); format.removeKey(MediaFormat.KEY_LATENCY)
                codec.reset()
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            surface = codec.createInputSurface()
            codec.start()
            drain = Thread(::drainLoop, "qefto-cast-video").apply { start() }
        }

        private fun drainLoop() {
            val info = MediaCodec.BufferInfo()
            while (running) {
                val index = try { codec.dequeueOutputBuffer(info, 20_000) } catch (_: IllegalStateException) { break }
                when {
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = codec.outputFormat
                        val csd = listOfNotNull(format.getByteBuffer("csd-0"), format.getByteBuffer("csd-1"))
                            .fold(ByteArray(0)) { acc, b -> acc + ByteArray(b.remaining()).also { b.duplicate().get(it) } }
                        if (csd.isNotEmpty()) feed.configureVideo(width, height, csd)
                    }
                    index >= 0 -> {
                        val buffer = codec.getOutputBuffer(index)
                        if (buffer != null && info.size > 0) {
                            buffer.position(info.offset); buffer.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size).also { buffer.get(it) }
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) feed.configureVideo(width, height, bytes)
                            else feed.video(bytes, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0, info.presentationTimeUs)
                        }
                        runCatching { codec.releaseOutputBuffer(index, false) }
                    }
                }
            }
        }

        fun requestKeyFrame() {
            val now = System.currentTimeMillis()
            if (now - lastKeyRequest < 300) return
            lastKeyRequest = now
            runCatching { codec.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) }) }
        }

        fun release() {
            running = false
            runCatching { drain.join(500) }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { surface.release() }
        }

        private fun highProfile(): Pair<Int, Int>? {
            val caps = encoderInfo()?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC) ?: return null
            val high = caps.profileLevels.filter { it.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh }.maxByOrNull { it.level }
            return high?.let { it.profile to it.level }
        }
    }

    /** Captures what other apps play and encodes it into small packets for the feed. */
    private class AudioPipe(projection: MediaProjection, private val feed: ScreenFeed) {
        private val opus = encoderFor(MediaFormat.MIMETYPE_AUDIO_OPUS) != null
        private val codec: MediaCodec = MediaCodec.createEncoderByType(if (opus) MediaFormat.MIMETYPE_AUDIO_OPUS else MediaFormat.MIMETYPE_AUDIO_AAC)
        @SuppressLint("MissingPermission") // The service only asks for sound once RECORD_AUDIO is granted.
        private val record: AudioRecord = AudioRecord.Builder()
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build())
            .setBufferSizeInBytes(max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT) * 2, 16_384))
            .setAudioPlaybackCaptureConfig(AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build())
            .build()
        @Volatile private var running = true
        private var reader: Thread? = null
        private var drain: Thread? = null

        fun start() {
            check(record.state == AudioRecord.STATE_INITIALIZED) { msg("Sound capture is unavailable on this phone.") }
            val format = MediaFormat.createAudioFormat(if (opus) MediaFormat.MIMETYPE_AUDIO_OPUS else MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                if (!opus) setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            // Opus needs no description in WebCodecs; AAC's AudioSpecificConfig arrives as the codec-config buffer.
            if (opus) feed.configureAudio(ScreenFeed.AudioInfo("opus", RATE, 2))
            record.startRecording()
            reader = Thread(::readLoop, "qefto-cast-sound").apply { start() }
            drain = Thread(::drainLoop, "qefto-cast-sound-out").apply { start() }
        }

        private fun readLoop() {
            val pcm = ByteArray(3_840) // 20 ms of 48 kHz stereo 16-bit
            var samples = 0L
            var startUs = -1L
            while (running) {
                val read = record.read(pcm, 0, pcm.size)
                if (read <= 0) { if (read < 0) break else continue }
                if (startUs < 0) startUs = System.nanoTime() / 1000 - read / 4 * 1_000_000L / RATE
                val index = try { codec.dequeueInputBuffer(20_000) } catch (_: IllegalStateException) { break }
                if (index < 0) continue // the encoder is behind: drop this slice rather than build up delay
                val input = codec.getInputBuffer(index) ?: continue
                input.clear()
                val n = minOf(read, input.remaining())
                input.put(pcm, 0, n)
                runCatching { codec.queueInputBuffer(index, 0, n, startUs + samples * 1_000_000L / RATE, 0) }
                samples += n / 4
            }
        }

        private fun drainLoop() {
            val info = MediaCodec.BufferInfo()
            while (running) {
                val index = try { codec.dequeueOutputBuffer(info, 20_000) } catch (_: IllegalStateException) { break }
                if (index < 0) continue
                val buffer = codec.getOutputBuffer(index)
                if (buffer != null && info.size > 0) {
                    buffer.position(info.offset); buffer.limit(info.offset + info.size)
                    val bytes = ByteArray(info.size).also { buffer.get(it) }
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                        if (!opus) feed.configureAudio(ScreenFeed.AudioInfo("mp4a.40.2", RATE, 2, bytes))
                    } else feed.audio(bytes, info.presentationTimeUs)
                }
                runCatching { codec.releaseOutputBuffer(index, false) }
            }
        }

        fun stop() {
            running = false
            runCatching { record.stop() }
            runCatching { reader?.join(500) }
            runCatching { drain?.join(500) }
            runCatching { record.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }

        companion object { const val RATE = 48_000 }
    }

    companion object {
        /** The last capture error, for the studio to show. */
        @Volatile var lastError = ""

        private fun encoderInfo(): MediaCodecInfo? = encoderFor(MediaFormat.MIMETYPE_VIDEO_AVC)

        private fun videoCapabilities() = encoderInfo()?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)?.videoCapabilities

        /** The first hardware encoder for [mime] (software as a fallback). */
        fun encoderFor(mime: String): MediaCodecInfo? {
            val all = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
            return all.firstOrNull { Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || it.isHardwareAccelerated } ?: all.firstOrNull()
        }
    }
}
