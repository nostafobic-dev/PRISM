package dev.nostafobic.qefto

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import dev.nostafobic.qefto.cloud.warmStream

/**
 * Owns the in-app player. Playback continues when the app is in the background, with lock-screen
 * and notification controls from Media3's session, and stops at a sleep timer if one is set.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val main = Handler(Looper.getMainLooper())
    private var fade: Runnable? = null
    private var keeper: PlaybackMemory.Keeper? = null
    private var upNext: UpNext? = null
    private var quick: QuickSeek? = null

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // N-390: jumps in a video follow the finger (QuickSeek).
        val sound = SoundJoin()
        val player = ExoPlayer.Builder(this, QuickRenderers(this, sound))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            // beta32: songs straight from the cloud (qefto-cloud://), streamed as they play.
            // beta45: QEFTO's readers: MKVs whose index Media3 can't use are searched by time (QeftoExtractors).
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                androidx.media3.datasource.DefaultDataSource.Factory(this, dev.nostafobic.qefto.cloud.QeftoNetworkDataSource.Factory(this)),
                QeftoExtractors()))
            // N-391: a subtitle or sound track picked before is always the file's own (OwnTracks).
            .setTrackSelector(OwnTracks(this))
            // N-365: a ceiling on what a streamed video keeps in memory, by phone.
            .setLoadControl(PlayerBuffer.of(this))
            .build()
        // beta88: subtitles in your language (or the one you picked last) from the first line; Off stays off, even after
        // QEFTO was closed (see PlayerSubtitles).
        val playerPrefs = getSharedPreferences("qefto.player", MODE_PRIVATE)
        player.trackSelectionParameters = PlayerSubtitles.preferences(player.trackSelectionParameters,
            playerPrefs.getString(PlayerSubtitles.KEY, null), PlayerSubtitles.phoneLanguages(this))
        // beta89 (owner): speed, repeat, shuffle and the audio language kept from before; where each file was stopped, its
        // speed and audio track, put back when it's opened again (PlaybackMemory).
        PlaybackMemory.restore(this, player)
        keeper = PlaybackMemory.Keeper(this, player).also(player::addListener)
        quick = QuickSeek(player, sound = sound) { keeper?.save() }.also(player::addListener)
        // beta90: "Up next" between videos (UpNext); songs play straight on.
        val next = UpNext(player, sleepsAtEnd = { sleepState.value.endOfItem }, onSleep = { clearSleep() }).also(player::addListener)
        upNext = next
        // beta88 (owner: "the subtitles aren't working"): a subtitle track is turned on once each file's tracks are known.
        // rc31: a file's own pick first (PlaybackMemory.subtitleFor).
        player.addListener(PlayerSubtitles.AutoOn(player, { playerPrefs.getString(PlayerSubtitles.KEY, null) }, { PlayerSubtitles.phoneLanguages(this) },
            own = { PlaybackMemory.subtitleFor(this, PlaybackMemory.keyOf(player.currentMediaItem)) }))
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // "End of item" sleep: stop when the item that was playing finishes.
                if (sleepState.value.endOfItem && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) { player.pause(); clearSleep() }
                if (player.playbackState == Player.STATE_READY) warmNext(player)
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && sleepState.value.endOfItem) clearSleep()
                // beta35: the next song is readied only once this one plays, so it never slows this one's start.
                if (state == Player.STATE_READY) warmNext(player)
            }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                activeState.value = player.mediaItemCount > 0
                if (player.mediaItemCount == 0) { secureState.value = false; SafeMedia.forget() }
            }
        })
        // 2.1.0 (371): every Play and Next goes through Up next, which knows what they mean at a video's end.
        session = MediaSession.Builder(this, next.controls).build()
        instance = this
    }

    /** beta32: the start of the next cloud song is fetched while this one plays, so Next starts at once. */
    private fun warmNext(player: Player) {
        val next = player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: return
        val uri = player.getMediaItemAt(next).localConfiguration?.uri ?: return
        if (dev.nostafobic.qefto.cloud.CloudStreams.isCloud(uri)) dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(this, uri).warmStream(uri)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    /** Stop when the user swipes the app away and nothing is playing. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        keeper?.release()
        upNext?.release()
        quick?.release()
        quick = null
        instance = null
        activeState.value = false
        secureState.value = false
        fade?.let(main::removeCallbacks)
        session?.run { player.release(); release() }
        session = null
        clearSleep()
        super.onDestroy()
    }

    private fun schedule(minutes: Int) {
        fade?.let(main::removeCallbacks)
        if (minutes <= 0) return
        val until = System.currentTimeMillis() + minutes * 60_000L
        sleepState.value = Sleep(until, false, minutes)
        val task = Runnable { fadeOut() }
        fade = task
        main.postDelayed(task, minutes * 60_000L - FADE_MS)
    }

    /** Lowers the volume over 10 s, pauses, then restores it for next time. */
    private fun fadeOut() {
        val player = session?.player ?: return
        val start = player.volume
        val steps = 20
        for (i in 1..steps) main.postDelayed({
            player.volume = start * (1f - i.toFloat() / steps)
            if (i == steps) { player.pause(); player.volume = start; clearSleep() }
        }, i * FADE_MS / steps)
    }

    /** [minutes]: the choice that set [until] (beta94: so the options sheet can mark it). */
    data class Sleep(val until: Long = 0, val endOfItem: Boolean = false, val minutes: Int = 0) {
        val active get() = until > 0 || endOfItem
    }

    companion object {
        private const val FADE_MS = 10_000L
        private var instance: PlaybackService? = null
        private val sleepState = MutableStateFlow(Sleep())
        val sleep: StateFlow<Sleep> = sleepState.asStateFlow()

        private val activeState = MutableStateFlow(false)
        /** Whether something is loaded to play (playing or paused): the mini player shows then (beta21). */
        val active: StateFlow<Boolean> = activeState.asStateFlow()

        private val secureState = MutableStateFlow(false)
        /** Whether what's loaded comes from the Safe: it never shows in the mini player, outside the Safe. */
        val secure: StateFlow<Boolean> = secureState.asStateFlow()
        /** beta90: Up next's Play now and Cancel. */
        fun playNext() { instance?.upNext?.playNext() }
        fun cancelNext() { instance?.upNext?.cancel() }

        /** Where a video is jumping to, until its picture is up (N-390); null when it isn't. */
        val heading: Long? get() = instance?.quick?.target
        /** A finger swiping over the video is at [ms]: the picture goes along. */
        fun follow(ms: Long) { instance?.quick?.follow(ms) }
        /** Jumps to [ms] ([QuickSeek]); false: the caller asks the player itself. */
        fun jump(ms: Long): Boolean = instance?.quick?.jump(ms) == true
        /** A swipe was given up (back to [ms]), or its screen is gone (null: it stays where it got to). */
        fun letGo(ms: Long?) { instance?.quick?.letGo(ms) }

        fun markSecure(on: Boolean) { secureState.value = on; if (!on) SafeMedia.forget() }

        /** Sets the sleep timer: minutes > 0, 0 = off, -1 = at the end of the current item. */
        fun setSleep(minutes: Int) {
            val service = instance
            service?.fade?.let(service.main::removeCallbacks)
            when {
                minutes < 0 -> sleepState.value = Sleep(0, true)
                minutes == 0 -> clearSleep()
                else -> service?.schedule(minutes)
            }
        }

        private fun clearSleep() { sleepState.value = Sleep() }
    }
}

/**
 * beta72 (owner: hide the Safe's file names in the media notification). What Android shows of a file from the Safe (the
 * notification, the lock screen, Bluetooth, watches and apps allowed to see what's playing): "From the Safe" by QEFTO,
 * with QEFTO's mark. Set on the item itself, so it also covers the title, artist, album and cover inside the file (an
 * item's own details win over the file's when the player merges them). The real names stay in this process, in memory
 * only, for QEFTO's own player screens.
 */
internal object SafeMedia {
    private val names = java.util.concurrent.ConcurrentHashMap<String, String>()
    @Volatile private var mark: ByteArray? = null

    /** The details Android gets for every Safe item. */
    fun metadata(context: android.content.Context): androidx.media3.common.MediaMetadata = androidx.media3.common.MediaMetadata.Builder()
        .setTitle(tr("From the Safe")).setDisplayTitle(tr("From the Safe")).setArtist("Qefto").setAlbumTitle("").setAlbumArtist("").setSubtitle("").setDescription("")
        .setGenre("").setComposer("").setWriter("").setConductor("")
        .setArtworkData(brand(context), androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        .build()

    private fun brand(context: android.content.Context): ByteArray? = mark ?: runCatching {
        context.assets.open("hub/brand.png").use { it.readBytes() }
    }.getOrNull()?.also { mark = it }

    fun remember(mediaId: String, name: String) { names[mediaId] = name }
    fun forget() = names.clear()
    fun isSafe(mediaId: String?) = mediaId != null && names.containsKey(mediaId)

    /** What QEFTO's own screens call [item]: its real name for a Safe file, else the name it was given. */
    fun title(item: MediaItem?): String? = item?.let { names[it.mediaId] ?: it.mediaMetadata.title?.toString() }
}

/**
 * One connection to QEFTO's player for the whole app (beta27). The full player and the mini player used to have one
 * each; when the mini player's picture went away its connection switched the video output off for both, so the full
 * player showed black (with sound) until the file was opened again. Sharing one connection means a screen only ever
 * removes its own picture. Counted: released when no screen uses it.
 */
internal object PlayerLink {
    private var future: com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.MediaController>? = null
    private var users = 0

    fun acquire(context: android.content.Context, ready: (androidx.media3.session.MediaController) -> Unit) {
        val app = context.applicationContext
        users++
        val current = future?.takeIf { f -> !f.isCancelled && (!f.isDone || runCatching { f.get().isConnected }.getOrDefault(false)) }
            ?: androidx.media3.session.MediaController.Builder(app, androidx.media3.session.SessionToken(app, android.content.ComponentName(app, PlaybackService::class.java)))
                .buildAsync().also { future = it }
        current.addListener({ runCatching { current.get() }.getOrNull()?.let(ready) }, androidx.core.content.ContextCompat.getMainExecutor(app))
    }

    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) { future?.let { androidx.media3.session.MediaController.releaseFuture(it) }; future = null }
    }
}
