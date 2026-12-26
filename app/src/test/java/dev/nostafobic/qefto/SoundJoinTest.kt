package dev.nostafobic.qefto

import android.graphics.SurfaceTexture
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaCodecList
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * 2.2.1 (N-422): a jump in a video without the stop after it. The clock by itself, and a real player whose sound comes out
 * [LateSound.DELAY] ms after it's asked for, as on the phone this was measured on. film-sound.mp4 is film.mp4 with a tone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = android.app.Application::class)
class SoundJoinTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    // --- The clock ---------------------------------------------------------------------------------------------------------

    /** One jump to 60 s on a phone whose sound is heard [delay] ms after it's handed over; gives each 10 ms' place and how far the sound that's heard is behind it. */
    private fun jump(join: SoundJoin, delay: Int, speed: Float = 1f, ms: Int = 6_000): List<Pair<Long, Long?>> {
        var now = 5_000_000L
        val from = 60_000_000L
        join.expect(now); join.reset(from, now); join.start(now)
        var next = from; var first = -1L; var handed = 0L
        return (0 until ms step 10).map {
            // The decoder is there after 30 ms, then gives 20 ms of sound at a time, faster than they last.
            if (now - 5_000_000L >= 30_000) repeat(20) { if (first < 0) { if (join.takes(next, now, speed)) { first = next; handed = now }; next += 20_000 } }
            val heard = if (first < 0) null else (first + ((now - handed - delay * 1000L).coerceAtLeast(0) * speed).toLong())
            val place = join.place(heard ?: from, now, speed)
            val out = place to heard?.takeIf { it > first }?.let { place - it }
            now += 10_000
            out
        }
    }
    private fun even(places: List<Pair<Long, Long?>>, speed: Float = 1f) = places.zipWithNext { a, b -> b.first - a.first }.forEachIndexed { i, step ->
        assertTrue("a step of $step µs in 10 ms at ${i * 10} ms", step in (7_900 * speed).toLong()..(12_100 * speed).toLong() + 2_000)
    }

    @Test fun thePictureNeverStandsAndTheSoundComesInStep() {
        for (delay in listOf(40, 120, 320, 500)) {
            val join = SoundJoin()
            val once = jump(join, delay)
            even(once)
            val off = once.mapNotNull { it.second }
            assertTrue("$delay ms: soon in step: ${off[200]}", kotlin.math.abs(off[250]) < 25_000)
            assertFalse("and led by the sound again", join.on)
            assertEquals("its delay is known now", delay * 1000f, join.lag.toFloat(), 11_000f)
            val again = jump(join, delay)
            even(again)
            assertTrue("$delay ms, the next jump: in step from the first sound: ${again.mapNotNull { it.second }.first()}", again.mapNotNull { it.second }.all { kotlin.math.abs(it) < 32_000 })
        }
    }

    @Test fun atDoubleSpeedToo() {
        val join = SoundJoin()
        jump(join, 320, 2f)
        val again = jump(join, 320, 2f)
        even(again, 2f)
        assertTrue(again.mapNotNull { it.second }.all { kotlin.math.abs(it) < 45_000 })
    }

    @Test fun nothingOfASongIsSkipped() {
        val join = SoundJoin()
        join.reset(0, 1_000); join.start(1_000)
        assertFalse(join.on); assertFalse(join.waits(2_000))
        assertTrue("its first sound", join.takes(0, 2_000, 1f))
        assertEquals("led by it", 0L, join.place(0, 200_000, 1f)); assertEquals(50_000L, join.place(50_000, 300_000, 1f))
        join.expect(1_000_000)
        join.reset(0, 2_100_000)
        assertFalse("a jump long ago isn't its", join.on)
    }

    @Test fun withoutSoundThePlayerWaitsAgainAndTheClockNeverGoesBack() {
        val join = SoundJoin()
        join.expect(0); join.reset(10_000_000, 0); join.start(0)
        assertTrue(join.waits(1_400_000)); assertFalse(join.waits(1_600_000))
        val there = join.place(10_000_000, 1_600_000, 1f)
        join.stop(1_600_000)
        assertTrue("then whatever comes is taken", join.takes(10_100_000, 1_600_000, 1f))
        join.start(1_700_000)
        var last = there
        for (i in 1..900) { val now = 1_700_000L + i * 10_000; val p = join.place(10_100_000 + (now - 1_900_000).coerceAtLeast(0), now, 1f); assertTrue(p >= last); last = p }
    }

    @Test fun aFilmPausedThroughItsJumpJoinsWhenItPlaysOn() {
        val join = SoundJoin()
        jump(join, 320)
        val from = 60_000_000L
        var now = 50_000_000L
        join.stop(now)
        join.expect(now); join.reset(from, now)
        val first = generateSequence(from) { it + 20_000 }.first { join.takes(it, now, 1f) }
        assertEquals(from, join.place(first, now, 1f))
        now += 30_000_000
        assertEquals("half a minute later, still there", from, join.place(first, now, 1f))
        join.start(now)
        val began = now
        var last = from
        for (i in 1..500) {
            now += 10_000
            val place = join.place(first + (now - began - 320_000).coerceAtLeast(0), now, 1f)
            assertTrue("${place - last} µs at ${i * 10} ms", place - last in 7_900..14_100); last = place
        }
        assertEquals("in step", first + (now - began - 320_000), last)
    }

    // --- A real player -----------------------------------------------------------------------------------------------------

    /** The phone's sound: what it's given is heard [DELAY] ms later, and its place moves only then. */
    private class LateSound : AudioSink {
        private var first = AudioSink.CURRENT_POSITION_NOT_SET
        private var written = 0L
        private var played = 0L
        private var from = 0L
        private var playing = false
        private var over = false
        private var params = PlaybackParameters.DEFAULT
        private fun now() = SystemClock.elapsedRealtime() * 1000
        private fun ran() = played + if (playing && from != 0L) now() - from else 0
        @Synchronized fun heard(): Long? = if (first == AudioSink.CURRENT_POSITION_NOT_SET || ran() <= DELAY * 1000) null else getCurrentPositionUs(false)
        override fun setListener(listener: AudioSink.Listener) {}
        override fun supportsFormat(format: Format) = getFormatSupport(format) != AudioSink.SINK_FORMAT_UNSUPPORTED
        override fun getFormatSupport(format: Format) = if (format.pcmEncoding == C.ENCODING_PCM_16BIT) AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY else AudioSink.SINK_FORMAT_UNSUPPORTED
        @Synchronized override fun getCurrentPositionUs(sourceEnded: Boolean) =
            if (first == AudioSink.CURRENT_POSITION_NOT_SET) first else (first + (ran() - DELAY * 1000).coerceAtLeast(0)).coerceAtMost(written)
        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {}
        @Synchronized override fun play() { if (!playing) { playing = true; from = if (first == AudioSink.CURRENT_POSITION_NOT_SET) 0 else now() } }
        @Synchronized override fun pause() { played = ran(); playing = false; from = 0 }
        override fun handleDiscontinuity() {}
        @Synchronized override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
            if (first == AudioSink.CURRENT_POSITION_NOT_SET) { first = presentationTimeUs; written = first; if (playing) from = now() }
            if (written - getCurrentPositionUs(false) > 750_000) return false
            written = presentationTimeUs + 64_000
            return true
        }
        override fun playToEndOfStream() { over = true }
        override fun isEnded() = !hasPendingData()
        @Synchronized override fun hasPendingData() = first != AudioSink.CURRENT_POSITION_NOT_SET && written > getCurrentPositionUs(false)
        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) { params = playbackParameters }
        override fun getPlaybackParameters() = params
        override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) {}
        override fun getSkipSilenceEnabled() = false
        override fun setAudioAttributes(audioAttributes: AudioAttributes) {}
        override fun getAudioAttributes(): AudioAttributes? = null
        override fun setAudioSessionId(audioSessionId: Int) {}
        override fun setAuxEffectInfo(auxEffectInfo: AuxEffectInfo) {}
        override fun getAudioTrackBufferSizeUs() = 750_000L
        override fun enableTunnelingV21() {}
        override fun disableTunneling() {}
        override fun setVolume(volume: Float) {}
        @Synchronized override fun flush() { first = AudioSink.CURRENT_POSITION_NOT_SET; written = 0; played = 0; from = 0; over = false }
        override fun reset() = flush()
        companion object { const val DELAY = 320L }
    }

    private var player: ExoPlayer? = null
    @After fun close() { player?.release(); ShadowMediaCodec.clearCodecs(); ShadowMediaCodecList.reset() }

    private fun steps(ms: Int, done: () -> Boolean = { false }): Boolean {
        val deadline = System.nanoTime() + 30_000_000_000L
        var gone = 0
        while (gone < ms && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(5)); Thread.sleep(2); gone += 5
            if (done()) return true
        }
        return false
    }

    private class Shown(val at: Long, val time: Long, val heard: Long?)

    /** Plays the film, jumps three times ahead and once back; gives the longest a picture stood in the two seconds after each, and the sound's distance from it in the seconds after. */
    private fun jumps(joins: Boolean): Pair<List<Long>, List<Long>> {
        fun codec(name: String, format: MediaFormat, more: (MediaCodecInfoBuilder.CodecCapabilitiesBuilder) -> Unit) {
            ShadowMediaCodecList.addCodec(MediaCodecInfoBuilder.newBuilder().setName(name)
                .setCapabilities(MediaCodecInfoBuilder.CodecCapabilitiesBuilder.newBuilder().setMediaFormat(format).also(more).build()).build())
            ShadowMediaCodec.addDecoder(name, ShadowMediaCodec.CodecConfig(100_000, 100_000) { from, to -> to.put(from) })
        }
        codec("test.avc", MediaFormat.createVideoFormat("video/avc", 1920, 1080)) {
            it.setProfileLevels(arrayOf(MediaCodecInfo.CodecProfileLevel().apply { profile = MediaCodecInfo.CodecProfileLevel.AVCProfileHigh; level = MediaCodecInfo.CodecProfileLevel.AVCLevel52 }))
                .setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible))
        }
        codec("test.aac", MediaFormat.createAudioFormat("audio/mp4a-latm", 16_000, 1)) {
            it.setProfileLevels(arrayOf(MediaCodecInfo.CodecProfileLevel().apply { profile = MediaCodecInfo.CodecProfileLevel.AACObjectLC }))
        }
        val sink = LateSound()
        val sound = SoundJoin()
        val p = ExoPlayer.Builder(context, object : QuickRenderers(context, sound) {
            override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink = sink
        }).setLoadControl(PlayerBuffer(96 shl 20)).build()
        player = p
        val quick = QuickSeek(p, sound = sound.takeIf { joins }).also(p::addListener)
        val shown = ConcurrentLinkedQueue<Shown>()
        p.setVideoFrameMetadataListener { timeUs, _, _, _ -> shown += Shown(SystemClock.elapsedRealtime(), timeUs, sink.heard()) }
        p.setVideoSurface(Surface(SurfaceTexture(1)))
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(javaClass.getResource("/player/film-sound.mp4")!!.toURI()))))
        p.prepare(); p.play()
        assertTrue("it plays: ${p.playerError?.cause}", steps(20_000) { p.isPlaying })
        steps(1_500)
        assertTrue("with its sound", sink.heard() != null)
        val stood = ArrayList<Long>(); val apart = ArrayList<Long>()
        for (to in listOf(12_000L, 22_000L, 41_000L, 25_000L)) {
            shown.clear()
            assertTrue(quick.jump(to))
            assertTrue(steps(5_000) { quick.target == null })
            steps(3_000)
            assertNull("${p.playerError?.cause}", p.playerError)
            val all = shown.filter { it.time >= to * 1000 - 45_000 && it.time < to * 1000 + 10_000_000 }
            stood += all.takeWhile { it.at - all.first().at < 2_000 }.zipWithNext { a, b -> b.at - a.at }.max()
            // The sound's place runs from the renderers' own zero, the pictures' from the film's.
            apart += all.mapNotNull { s -> s.heard?.let { s.time - (it - 1_000_000_000_000L) } }.let { it.drop(it.size / 2) }.map { it / 1000 }
        }
        quick.release()
        return stood to apart
    }

    @Test fun aJumpPlaysOnAtOnce() {
        val (before, usual) = jumps(joins = false)
        close()
        val (now, apart) = jumps(joins = true)
        println("a picture stood at most, ms: $before before, $now now; the picture before its sound, ms: ${usual.min()} to ${usual.max()} before, ${apart.min()} to ${apart.max()} now")
        assertTrue("as it was: $before", before.all { it > 250 })
        // 24 pictures a second: one each 42 ms.
        assertTrue("no picture stands: $now", now.all { it <= 80 })
        // A picture is sent a little before it shows, with the player's own clock too.
        assertTrue("as much in step as before: ${apart.min()} to ${apart.max()}, ${usual.min()} to ${usual.max()}", apart.min() >= usual.min() - 20 && apart.max() <= usual.max() + 20)
    }
}
