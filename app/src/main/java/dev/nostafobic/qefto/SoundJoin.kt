package dev.nostafobic.qefto

import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import java.nio.ByteBuffer

/**
 * 2.2.1 (N-422): after a jump in a video the picture plays on at once and the sound joins it, in step.
 *
 * A jump turns the sound off ([QuickSeek]), so its decoder and its way out are made anew after it, and Media3's clock is the
 * sound's: it starts once the sound is heard. Measured on a phone: the new picture was up, then stood for 170 to 250 ms
 * (300 ms from the phone's own sound delay alone). Here the picture has a clock of its own meanwhile ([place]); the sound that
 * would come too late is skipped ([takes]), by as much as the phone takes until a new output is heard ([lag], learnt each time
 * one starts); what's left between the two once it's heard goes by the picture running a little slower or faster, never by a
 * step. Songs, and a video's ordinary start, aren't touched: nothing of them is skipped.
 *
 * Times are in microseconds, `now` the phone's running clock. Only [expect] is called from another thread.
 */
internal class SoundJoin {
    @Volatile private var expected = 0L
    /** From handing a new output its first sound until that's heard, as this phone last took. */
    @Volatile var lag = LAG_US
        private set

    /** The picture has its own clock: from a jump until the sound is in step. */
    var on = false
        private set
    private var clock = 0L
    private var at = 0L
    private var running = false
    private var begun = 0L
    /** Never back behind what the picture showed. */
    private var floor = NONE

    private var first = NONE
    private var since = 0L
    private var heard = false
    /** Not stopped since the first sound was handed over, so its delay can be told. */
    private var whole = true

    /** A jump is over: the sound that starts now joins the picture. */
    fun expect(now: Long) { expected = now + EXPECT_US }

    /** The sound starts anew at [position]: after a jump it joins, otherwise it leads as always. */
    fun reset(position: Long, now: Long) {
        on = now < expected
        expected = 0
        clock = position; at = now; begun = now
        floor = NONE; first = NONE; heard = false; whole = true
    }

    /** A film paused through its jump joins only once it plays on, however long that is. */
    fun start(now: Long) { running = true; at = now; if (on && !heard) begun = now; if (first != NONE) since = now }
    fun stop(now: Long) { if (running && first != NONE && !heard) whole = false; running = false; at = now }

    /** Whether the picture may go on though there's no sound yet. */
    fun waits(now: Long) = on && first == NONE && now - begun < WAIT_US

    /** Whether the sound of [time] is handed over; not while it would be heard after its picture. */
    fun takes(time: Long, now: Long, speed: Float): Boolean {
        if (first != NONE) return true
        // Longer than the player waits: whatever comes is taken.
        if (on && now - begun < WAIT_US) { run(now, speed); if (time < clock + (lag * speed).toLong()) return false }
        first = time; since = now
        return true
    }

    /** Where the picture is; [real]: where the sound that's heard is. */
    fun place(real: Long, now: Long, speed: Float): Long {
        if (first != NONE && !heard && real > first + MOVED_US) {
            heard = true
            if (whole) lag = (now - ((real - first) / speed).toLong() - since).coerceIn(LEAST_US, MOST_US)
        }
        if (on) {
            run(now, speed, if (heard) real else NONE)
            if (heard && kotlin.math.abs(clock - real) < IN_STEP_US || running && now - begun > LONGEST_US) { on = false; floor = clock }
            else return clock
        }
        if (floor != NONE) { if (real < floor) return floor; floor = NONE }
        return real
    }

    /** Moves the picture's clock on, and towards [real], the sound's place: it gets there within a second or so. */
    private fun run(now: Long, speed: Float, real: Long = NONE) {
        if (running) {
            val step = (now - at) * speed
            val ahead = if (real == NONE) 0.0 else (clock + step - real) / PULL_US
            clock += (step * (1.0 - ahead.coerceIn(-PULL, PULL))).toLong()
        }
        at = now
    }

    companion object {
        private const val NONE = Long.MIN_VALUE
        /** Before the first sound was ever heard: a usual phone's. */
        const val LAG_US = 250_000L
        private const val LEAST_US = 20_000L
        private const val MOST_US = 800_000L
        /** How soon after a jump the sound must start to be its. */
        private const val EXPECT_US = 1_000_000L
        /** No sound for this long: the player waits for it, as it always did. */
        private const val WAIT_US = 1_500_000L
        private const val LONGEST_US = 10_000_000L
        private const val MOVED_US = 1_000L
        /** Nobody sees a picture this much off its sound. */
        private const val IN_STEP_US = 2_000L
        /** The most the picture runs slower or faster to get in step. */
        private const val PULL = 0.2
        private const val PULL_US = 500_000.0
    }
}

/** The players' sound, with [join] after a jump. */
@OptIn(UnstableApi::class)
internal class JoiningSound(context: Context, codecs: MediaCodecAdapter.Factory, selector: MediaCodecSelector, fallback: Boolean, handler: Handler?,
    listener: AudioRendererEventListener?, sink: AudioSink, private val join: SoundJoin) : MediaCodecAudioRenderer(context, codecs, selector, fallback, handler, listener, sink) {
    private val now get() = clock.elapsedRealtime() * 1_000
    private val speed get() = playbackParameters.speed
    private var said = 0L

    override fun onPositionReset(positionUs: Long, joining: Boolean, sampleStreamIsResetToKeyFrame: Boolean) {
        super.onPositionReset(positionUs, joining, sampleStreamIsResetToKeyFrame)
        join.reset(positionUs, now)
    }

    override fun onStarted() { super.onStarted(); join.start(now) }
    override fun onStopped() { join.stop(now); super.onStopped() }
    override fun isReady() = super.isReady() || join.waits(now)
    override fun getPositionUs() = join.place(super.getPositionUs(), now, speed).also {
        if (kotlin.math.abs(join.lag - said) > 40_000) { said = join.lag; QeftoLog.i("player", "This phone's sound is heard ${said / 1000} ms after it starts") }
    }

    override fun processOutputBuffer(positionUs: Long, elapsedRealtimeUs: Long, codec: MediaCodecAdapter?, buffer: ByteBuffer?, bufferIndex: Int, bufferFlags: Int,
        sampleCount: Int, bufferPresentationTimeUs: Long, isDecodeOnlyBuffer: Boolean, isLastBuffer: Boolean, format: Format) =
        super.processOutputBuffer(positionUs, elapsedRealtimeUs, codec, buffer, bufferIndex, bufferFlags, sampleCount, bufferPresentationTimeUs,
            isDecodeOnlyBuffer || !join.takes(bufferPresentationTimeUs, now, speed), isLastBuffer, format)
}
