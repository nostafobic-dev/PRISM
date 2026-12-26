package dev.nostafobic.qefto

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.ScrubbingModeParameters
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

/**
 * 2.1.1 (the owner, with a recording: "while swiping multiple times, the video stucks. It's not seamless and instant";
 * N-390): every jump in a video, in Media3's scrubbing mode.
 *
 * A jump used to be sent once, as the finger left the screen. The player then emptied its decoder and read on from the last
 * whole picture before the new place, up to ten seconds of film, at the pace it plays at: the picture stood still for up to
 * a second and a half, and the next swipe began all of it again before anything had shown. Now:
 *  - while a finger swipes over a video on the phone, the picture follows it ([follow]); at the end it's already there;
 *  - the decoder runs as fast as the phone can meanwhile, and a jump forward goes on from the picture it's at;
 *  - one jump at a time: the next one goes to where the finger is by then, not to every place in between;
 *  - playing comes back once the last picture is up, and a swipe before that simply carries on;
 *  - 2.2.1: the picture plays on at once and the sound joins it ([SoundJoin]); it stood still until the sound was heard.
 * A video from the network (the cloud, a hub) moves this way within what's already loaded; past it, as before.
 */
@OptIn(UnstableApi::class)
internal class QuickSeek(private val player: ExoPlayer, private val handler: Handler = Handler(Looper.getMainLooper()), private val sound: SoundJoin? = null,
    /** The jump is over: the picture is up and it plays on. */
    private val settled: () -> Unit = {}) : Player.Listener {

    /** Where the video is going, until its picture is up; null when it isn't jumping. */
    var target: Long? = null
        private set
    /** The jump the player is on, its picture not up yet. */
    private var sent: Long? = null
    /** The last jump whose picture came up. */
    private var shown: Long? = null
    private var held = false
    /** The picture didn't come (slow storage, the network, the very end of a file): the player goes on by itself, as it always did. */
    private val late = Runnable { sent = null; if (held) step() else finish() }

    init {
        // Sound, subtitles and tags wait: with only the picture to move, the player needn't go back to the last whole picture
        // for a jump forward. All three are read again from where they are once it's over.
        player.setScrubbingModeParameters(ScrubbingModeParameters.Builder()
            .setDisabledTrackTypes(setOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT, C.TRACK_TYPE_METADATA)).build())
    }

    /** Whether the picture can go to [ms] this way: a video that can be jumped in, and what's there needn't come over the network. */
    private fun can(ms: Long): Boolean {
        if (player.playbackState == Player.STATE_IDLE || !player.isCurrentMediaItemSeekable || player.videoFormat == null) return false
        // No picture comes up at the very end: that's the file ending.
        if (player.duration != C.TIME_UNSET && ms > player.duration - END_MS) return false
        return onPhone(player.currentMediaItem) || ms in player.currentPosition..player.bufferedPosition
    }

    /** The finger is at [ms] and still down. */
    fun follow(ms: Long) {
        if (!can(ms)) return
        held = true
        go(ms)
    }

    /** Goes to [ms], where the finger left the screen, or a tap or the seek bar said. False: not this way, the caller jumps itself. */
    fun jump(ms: Long): Boolean {
        held = false
        if (!can(ms)) { drop(); return false }
        go(ms)
        return true
    }

    /** The swipe was given up: back to [ms] if the picture had left it. */
    fun letGo(ms: Long?) {
        if (!player.isScrubbingModeEnabled) { held = false; return }
        if (ms == null) { held = false; drop() } else if (!jump(ms)) player.seekTo(ms)
    }

    private fun go(ms: Long) {
        if (!player.isScrubbingModeEnabled) { shown = null; player.isScrubbingModeEnabled = true }
        target = ms
        if (sent == null) step()
    }

    /** The next jump, or the end of them. */
    private fun step() {
        val to = target ?: return
        val at = shown ?: player.currentPosition
        // Nothing to draw again for less than a picture.
        if (kotlin.math.abs(to - at) < SAME_MS) { if (!held) finish(); return }
        sent = to
        player.seekTo(to)
        handler.removeCallbacks(late)
        handler.postDelayed(late, LATE_MS)
    }

    override fun onRenderedFirstFrame() {
        val at = sent ?: return
        sent = null; shown = at
        handler.removeCallbacks(late)
        step()
    }

    private fun finish() {
        val to = target
        val there = shown ?: player.currentPosition
        drop()
        // The last place never got its turn (the picture before it was late).
        if (to != null && kotlin.math.abs(to - there) >= SAME_MS && kotlin.math.abs(to - player.currentPosition) >= SAME_MS) player.seekTo(to)
        settled()
    }

    /** Out of the jumps; [joins]: it plays on in the same video. */
    private fun drop(joins: Boolean = true) {
        handler.removeCallbacks(late)
        target = null; sent = null; shown = null
        if (!player.isScrubbingModeEnabled) return
        if (joins) sound?.expect(SystemClock.elapsedRealtime() * 1_000)
        player.isScrubbingModeEnabled = false
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { held = false; drop(joins = false) }
    override fun onPlayerError(error: PlaybackException) { held = false; drop(joins = false) }

    fun release() { handler.removeCallbacks(late) }

    companion object {
        /** Longest wait for a jump's picture before the player is left to it. */
        const val LATE_MS = 1_200L
        /** Less than this is the same picture (one at 30 a second stands for 33 ms). */
        const val SAME_MS = 30L
        private const val END_MS = 700L

        fun onPhone(item: MediaItem?): Boolean = when (item?.localConfiguration?.uri?.scheme ?: item?.mediaId?.let { android.net.Uri.parse(it).scheme }) {
            "file", "content", "android.resource" -> true
            else -> false
        }
    }
}

/**
 * The players' decoders, for [QuickSeek]. Scrubbing sets the video decoder to its highest speed. Taking that back for a film
 * that doesn't say its frame rate (most MKVs) made Media3 open the decoder anew, and that one waits for the next whole
 * picture, seconds away: the picture froze after the jump. It gets a plain speed instead, and stays open.
 */
@OptIn(UnstableApi::class)
internal open class QuickRenderers(context: Context, private val sound: SoundJoin = SoundJoin()) : DefaultRenderersFactory(context) {
    override fun buildAudioRenderers(context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
        audioSink: AudioSink, eventHandler: Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>) {
        out.add(JoiningSound(context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink, sound))
    }

    override fun buildVideoRenderers(context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
        eventHandler: Handler, eventListener: VideoRendererEventListener, allowedVideoJoiningTimeMs: Long, out: ArrayList<Renderer>) {
        out.add(Video(MediaCodecVideoRenderer.Builder(context).setCodecAdapterFactory(codecAdapterFactory).setMediaCodecSelector(mediaCodecSelector)
            .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs).setEnableDecoderFallback(enableDecoderFallback)
            .setEventHandler(eventHandler).setEventListener(eventListener).setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)))
    }

    private class Video(builder: Builder) : MediaCodecVideoRenderer(builder) {
        private var raised = false

        override fun handleMessage(messageType: Int, message: Any?) {
            if (messageType == MSG_SET_SCRUBBING_MODE && message != null) raised = true
            super.handleMessage(messageType, message)
        }

        override fun getCodecOperatingRateV23(targetPlaybackSpeed: Float, format: Format, streamFormats: Array<out Format>): Float =
            plainRate(super.getCodecOperatingRateV23(targetPlaybackSpeed, format, streamFormats), raised, targetPlaybackSpeed)
    }

    companion object {
        private const val UNKNOWN = -1f
        /** [rate], or where there's none and the decoder's speed was [raised], enough for 60 pictures a second at [speed]. */
        fun plainRate(rate: Float, raised: Boolean, speed: Float) = if (rate == UNKNOWN && raised) 60f * speed else rate
    }
}
