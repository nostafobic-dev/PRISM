package dev.nostafobic.qefto

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * beta90 (owner: "add those optional ideas"): "Up next" at the end of a video in a folder or series. The player stops
 * at the end of each video that has another one after it (songs play straight on, as before), shows the next one's
 * name with a 5-second countdown, then plays it, unless you tap Cancel (it stays at the end) or Play now. The
 * countdown runs in the playback service, so it goes on in the floating box, the pop-up window or with the screen off.
 *
 * 2.1.0 (371; N-371): Play at that end starts the same video again ([controls]): it is what's on the screen, and on the
 * last video of a list Play already did. Only Play now, Next and the countdown go on to the next one.
 */
internal class UpNext(private val player: ExoPlayer, private val handler: Handler = Handler(Looper.getMainLooper()),
    /** The sleep timer's "end of this item": then nothing comes next. */
    private val sleepsAtEnd: () -> Boolean = { false }, private val onSleep: () -> Unit = {}) : Player.Listener {

    /** The next video's name and when it starts (uptime ms). */
    data class Card(val title: String, val at: Long)

    private val go = Runnable { playNext() }

    /** Stopped at the end of a video with another one after it, whether or not the card still shows. */
    private var atEnd = false

    /**
     * The player for the media session, so for every Play button there is: the player's screens, the song bar, the pop-up
     * window, the notification, a headset. There, at a video's end, Play means "again" (Media3's own Play goes on to
     * the next one), and Next plays what it opens, as the countdown would have (it opened paused).
     */
    val controls: Player = object : ForwardingPlayer(player) {
        override fun play() { again(); super.play() }
        override fun setPlayWhenReady(playWhenReady: Boolean) { if (playWhenReady) again(); super.setPlayWhenReady(playWhenReady) }
        override fun seekToNext() = onward { super.seekToNext() }
        override fun seekToNextMediaItem() = onward { super.seekToNextMediaItem() }

        private fun again() {
            if (!atEnd) return
            cancel()
            super.seekTo(0)
        }

        private inline fun onward(next: () -> Unit) {
            val ended = atEnd
            next()
            if (ended) super.play()
        }
    }

    private fun video() = player.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO } || player.videoSize.width > 0

    /** Stop at the end only of a video with something after it (and not while repeating it). */
    fun update() {
        player.pauseAtEndOfMediaItems = video() && player.hasNextMediaItem() && player.repeatMode != Player.REPEAT_MODE_ONE
    }

    fun playNext() {
        handler.removeCallbacks(go)
        if (state.value == null) return
        state.value = null
        if (player.hasNextMediaItem()) { player.seekToNextMediaItem(); player.play() }
    }

    fun cancel() {
        handler.removeCallbacks(go)
        state.value = null
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) { atEnd = false; if (state.value != null) cancel(); return }
        if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) return
        atEnd = true
        if (!player.hasNextMediaItem()) return
        if (sleepsAtEnd()) { onSleep(); return }
        val next = player.getMediaItemAt(player.nextMediaItemIndex)
        val title = (SafeMedia.title(next) ?: next.mediaMetadata.title?.toString()).orEmpty().substringBeforeLast('.').ifBlank { tr("Next video") }
        state.value = Card(title, SystemClock.uptimeMillis() + COUNTDOWN_MS)
        handler.postDelayed(go, COUNTDOWN_MS)
    }

    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { atEnd = false; cancel(); update() }
    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) = update()
    override fun onRepeatModeChanged(repeatMode: Int) = update()
    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) = update()
    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        // A seek back into the video: no next one yet.
        if (reason != Player.DISCONTINUITY_REASON_SEEK) return
        atEnd = false
        if (state.value != null) cancel()
    }

    fun release() { handler.removeCallbacks(go); state.value = null }

    companion object {
        const val COUNTDOWN_MS = 5_000L
        private val state = MutableStateFlow<Card?>(null)
        /** What the player shows: the next video and when it starts, or null. */
        val card: StateFlow<Card?> = state.asStateFlow()
    }
}
