package dev.nostafobic.qefto

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.util.Size
import android.view.OrientationEventListener
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.rememberGlassQuality
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.nostafobic.qefto.cloud.coverFor
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.nodeFor
import dev.nostafobic.qefto.cloud.thumbnail
import dev.nostafobic.qefto.cloud.warmStream

/**
 * QEFTO's own player for saved files. Audio keeps playing in the background; video can float in PiP and go
 * full screen in landscape. The screen itself is [PlayerUi]; this activity connects it to the media session.
 */
class PlayerActivity : ComponentActivity() {
    /** beta89: where each touch lands, so a dialog or menu it opens grows from there ([dev.nostafobic.qefto.design.TapOrigin]). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) dev.nostafobic.qefto.design.TapOrigin.down(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    private var controller by mutableStateOf<MediaController?>(null)
    private var pip by mutableStateOf(false)
    private var view by mutableStateOf(PlayerView())
    private var art by mutableStateOf<ImageBitmap?>(null)
    private var tint by mutableStateOf<Color?>(null)
    private val clock = PlayerClock()
    private var orientationWatch: OrientationEventListener? = null
    private var secure = false
    /** 2.1.0 (owner after rc13): stopped and closing; nothing the stopped player says reaches the screen. */
    private var leaving = false
    /** 2.2.0: the pop-up window has just gone: opened large again ([onResume] follows) or closed ([onStop] does). */
    private var leftPip = false
    /** The item whose own shape (wide or upright) the screen was last turned to. */
    private var fitted: String? = null
    /** 2.2.1: the last item whose picture has been on the screen ([PlayerView.begun]). */
    private var begun: String? = null
    /** 2.1.1 (N-395): the shape the first video was opened in, known before it was read ([VideoShape]), until it's read. */
    private var openedWide: Boolean? = null
    /** The screen is on its way to its side for a wide video: black until it's there, never the page upright first. */
    private var turning by mutableStateOf(false)
    /** beta46: the rotate lock (kept between videos): no switching between upright and full screen by itself. */
    private val playerPrefs by lazy { getSharedPreferences("qefto.player", MODE_PRIVATE) }
    private var rotationLocked = false
    /** beta44: items already logged as impossible to jump in, and the running fix. */
    private val unseekableLogged = HashSet<String>()
    private var fixJob: kotlinx.coroutines.Job? = null
    /** beta38: music or video screen, from what the player has reported for the current item only. */
    private val kind = ScreenKind()
    /** beta38: the type Android gives content addresses whose name says nothing, asked once per item. */
    private val types = HashMap<String, String>()
    /** Part 3: where the playing video is, for ⋯ › Details (null while it's read). */
    private var where by mutableStateOf<PlayingFile?>(null)
    private var whereJob: kotlinx.coroutines.Job? = null
    private var whereFor: String? = null

    override fun onStart() { super.onStart(); if (secure) secureShowing = true }
    override fun onResume() { super.onResume(); leftPip = false }
    /** Whether the video [intent] opens is wide, or null: known at the tap, or read from the phone's file since then (2.2.1). */
    private fun opening(intent: Intent): Boolean? = if (intent.hasExtra(WIDE)) intent.getBooleanExtra(WIDE, false)
        else VideoShape.read(IntentCompat.getParcelableArrayListExtra(intent, "uris", Uri::class.java)?.getOrNull(intent.getIntExtra("start", 0)))

    override fun onStop() {
        if (secure) secureShowing = false
        // A swipe the screen left under the finger doesn't hold the video (N-390).
        PlaybackService.letGo(null)
        super.onStop()
        // 2.2.0: the pop-up window's own ✕ (or dragging it away) closes the video, as ✕ on the player does; its sound
        // doesn't go on without it.
        if (leftPip) { leftPip = false; actions.stop() }
        else if (!isInPictureInPictureMode) floatingState.value = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 2.1.0 (N-341): opened on its own (a share, a notice), it starts the effect level's engine too.
        EffectQuality.install(this)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        secure = intent.getBooleanExtra("secure", false)
        // Safe files: no screenshots, screen recordings or app-switcher previews.
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // beta21: Android's own rotation (the old picture turned over black) is skipped: the screen cuts to the new side.
        // rc31 (N-304): and the picture is simply in its new place, no spin into it.
        window.attributes = window.attributes.apply { rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT }
        // Back leaves a song for the song bar, still playing; a video closes (N-352; PlayerUi's own Back does that).
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = actions.minimize()
        })
        rotationLocked = playerPrefs.getBoolean(ROTATION_LOCKED, false)
        view = view.copy(rotationLocked = rotationLocked, ambient = playerPrefs.getBoolean(AMBIENT, true),
            alwaysAudio = playerPrefs.getBoolean(ALWAYS_AUDIO, false))
        // Locked: the player opens the way the phone is now and stays so (only its sides still turn in full screen).
        if (rotationLocked) lockOrientation(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        // N-395: a video whose shape is known opens in it, before anything shows.
        else if (savedInstanceState == null && !view.alwaysAudio) opening(intent)?.let { wide ->
            val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            openedWide = wide
            if (wide != landscape) lockOrientation(wide)
            turning = wide && !landscape
        }
        val asked = hasFiles(intent)
        // beta27: the app's one shared connection (see PlayerLink), so the mini player can't blank this picture.
        PlayerLink.acquire(this) { c ->
            if (isDestroyed) return@acquire
            controller = c
            if (savedInstanceState == null && asked) play(c, intent)
            // 2.2.0: nothing to show (closed meanwhile): not an empty song screen.
            if (c.mediaItemCount == 0) { close(); return@acquire }
            c.addListener(listener)
            // beta38: joining a player that's already playing (mini player, turned screen): what it reports is real.
            if (savedInstanceState != null || !asked) kind.trustAll(c.currentMediaItem?.mediaId)
            refresh(c, null)
            tick(c)
        }
        val store = GrabStore.get(this)
        lifecycleScope.launch { PlaybackService.sleep.collect { view = view.copy(sleep = it) } }
        // beta90: Up next's card, from the playback service's countdown.
        lifecycleScope.launch { UpNext.card.collect { view = view.copy(upNext = it) } }
        // beta89: a file that was resumed where it was stopped: the chip says so (only for a fresh resume, not an old one).
        lifecycleScope.launch {
            PlaybackMemory.resumed.collect { r ->
                val fresh = r != null && android.os.SystemClock.uptimeMillis() - r.at < 4_000
                view = view.copy(resumedAt = if (fresh) r!!.position else -1L)
            }
        }
        setContent { dev.nostafobic.qefto.AppLockGate {
            val prefs by store.settings.collectAsState()
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val fullscreen = landscape && view.video
            LaunchedEffect(fullscreen) { immersive(fullscreen) }
            // A screen that can't turn (split screen, a tablet that ignores it) shows the page as it is after a moment.
            LaunchedEffect(landscape) { if (!landscape) kotlinx.coroutines.delay(TURN_MS); turning = false }
            LaunchedEffect(view.queue.getOrNull(view.index)?.uri, view.index, view.video || view.asAudio) { if (view.video || view.asAudio) loadWhere() }
            LaunchedEffect(view.queue.getOrNull(view.index)?.uri, view.video) { loadPoster() }
            LaunchedEffect(view.queue.getOrNull(view.index)?.uri, view.video) { loadArt() }
            // The player follows the app's theme; the video itself and the controls over it stay dark.
            QeftoTheme(glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur)), look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                // 2.1.0 (N-352): a video's screen is black, so its bars' marks are light; a song's follow the theme.
                if (!pip) { if (view.video || turning) VideoSystemBars() else dev.nostafobic.qefto.design.QeftoSystemBars() }
                val c = controller
                when {
                    c == null || turning && !landscape -> Box(Modifier.fillMaxSize().background(Color.Black))
                    // beta39: the full player's picture wins over the mini player's while this screen is started (PiP too).
                    pip -> VideoSurface(c, Modifier.fillMaxSize().background(Color.Black), FULL, androidx.lifecycle.Lifecycle.State.STARTED)
                    // 2.1.0 (N-352/N-353): a SurfaceView again, as in 2.0.0. The rc3 list's TextureView (N-335) was there
                    // for the box's path and the full-screen pull (rounded, moving clips), which went with them.
                    else -> PlayerUi(view, clock, actions, art, tint, fullscreen, where = where) { modifier ->
                        VideoSurface(c, modifier, FULL, androidx.lifecycle.Lifecycle.State.STARTED)
                    }
                }
            }
        } }
        androidx.core.content.ContextCompat.registerReceiver(this, pipReceiver, android.content.IntentFilter(PIP_ACTION),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun hasFiles(intent: Intent) = !IntentCompat.getParcelableArrayListExtra(intent, "uris", Uri::class.java).isNullOrEmpty()

    /** Plays the files [intent] asks for ([open]). */
    private fun play(c: MediaController, intent: Intent) {
        val whole = handed?.takeIf { it.id == intent.getLongExtra(LIST, 0) }
        handed = null
        val uris = whole?.uris ?: IntentCompat.getParcelableArrayListExtra(intent, "uris", Uri::class.java).orEmpty()
        val names = whole?.names ?: intent.getStringArrayListExtra("names").orEmpty()
        val subtitles = whole?.subtitles ?: intent.getStringArrayListExtra("subtitles").orEmpty()
        val start = whole?.start ?: intent.getIntExtra("start", 0)
        PlaybackService.markSecure(secure)
        // N-352: what's opened plays as video, or as audio while Always play videos as audio is on.
        c.trackSelectionParameters = audioOnly(c.trackSelectionParameters, view.alwaysAudio)
        c.setMediaItems(uris.mapIndexed { i, uri -> mediaItem(uri, names.getOrNull(i), subtitles.getOrNull(i)) }, start.coerceIn(0, uris.size - 1), 0)
        c.prepare(); c.play()
    }

    /**
     * 2.2.0: a file opened while this screen floats in its pop-up window: Android hands it here (there's only one player)
     * and makes the window large. It used to be passed over, so the old video came back instead of the one tapped.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Only opened again ([expand]): what's playing.
        if (leaving || !hasFiles(intent)) return
        setIntent(intent)
        secure = intent.getBooleanExtra("secure", false)
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        secureShowing = secure && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        fitted = null; openedWide = null
        controller?.let { play(it, intent) }
    }

    /** Leaves with nothing more to show; what plays, if anything, is left alone. */
    private fun close() {
        leaving = true
        controller?.removeListener(listener)
        finish()
        leave(R.anim.player_minimize)
    }

    /** Copies what the screen shows out of the player; the queue is rebuilt only when the playlist changes. */
    private fun refresh(p: Player, events: Player.Events?) {
        val queue = if (events == null || events.contains(Player.EVENT_TIMELINE_CHANGED) || view.queue.size != p.mediaItemCount)
            (0 until p.mediaItemCount).map { i ->
                val item = p.getMediaItemAt(i)
                QueueEntry(Uri.parse(item.mediaId), SafeMedia.title(item).orEmpty())
            } else view.queue
        val size = p.videoSize
        val id = p.currentMediaItem?.mediaId
        // N-390: a jump holds the player for a moment; to the screen a playing video plays on.
        val jumping = p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_SCRUBBING
        val playing = p.isPlaying || jumping && p.playWhenReady
        // beta38: a player handed new files keeps the last file's tracks and picture size until it has read the new one
        // (Media3 does this on purpose), so after a song, a video opened on the music screen for a moment. Those count
        // only once reported for this file; until then its name (or Android's type for it) decides.
        val seen = kind.video(id, events?.contains(Player.EVENT_TRACKS_CHANGED) == true,
            events?.let { it.contains(Player.EVENT_VIDEO_SIZE_CHANGED) || it.contains(Player.EVENT_RENDERED_FIRST_FRAME) } == true,
            p.currentTracks, size, looksLikeVideo(p.currentMediaItem), playing = p.isPlaying && p.playbackState == Player.STATE_READY)
        // 2.1.0 (N-352): with the picture off (Play as audio), a video plays on the song screen.
        val audioOff = videoOff(p.trackSelectionParameters)
        val asAudio = audioOff && (seen || looksLikeVideo(p.currentMediaItem))
        val video = seen && !audioOff
        val own = kind.sizeOf(id, size)
        val shaped = own != null
        // 2.2.1: a player is ready once the first picture is drawn; handed another file, it isn't until that one's is.
        if (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_ENDED) begun = id
        val aspect = if (own != null && own.height > 0) own.width * own.pixelWidthHeightRatio / own.height else 16f / 9
        // N-390: sound and subtitles rest during a jump and come back a moment after it: the ones picked stay marked.
        val sounds = tracks(p, C.TRACK_TYPE_AUDIO)
        val resting = jumping || sounds.none { it.selected } && C.TRACK_TYPE_AUDIO !in p.trackSelectionParameters.disabledTrackTypes &&
            view.audioTracks.any { it.selected } && view.audioTracks.map { it.id } == sounds.map { it.id }
        view = view.copy(
            // beta38: the current file's own name first; the player's merged details can still be the last file's.
            title = (SafeMedia.title(p.currentMediaItem) ?: p.mediaMetadata.title?.toString()).orEmpty().substringBeforeLast('.'),
            playing = playing,
            buffering = p.playbackState == Player.STATE_BUFFERING && p.playWhenReady && !jumping,
            video = video, asAudio = asAudio, aspect = aspect.coerceIn(0.4f, 2.4f), shaped = shaped, begun = id == begun,
            // beta60: decided by known shapes only, so the full-screen button doesn't pop in while the next one loads.
            wide = fullScreenable(view.wide, shaped, aspect),
            index = p.currentMediaItemIndex, queue = queue,
            repeat = p.repeatMode, shuffle = p.shuffleModeEnabled, speed = p.playbackParameters.speed,
            error = p.playerError?.let { e ->
                // beta32: a song (beta33: or video) from the cloud that can't be fetched says so, not "damaged".
                val from = p.currentMediaItem?.localConfiguration?.uri ?: p.currentMediaItem?.mediaId?.let(Uri::parse)
                val unread = e.errorCode in 2000..2999
                if (unread && dev.nostafobic.qefto.cloud.CloudStreams.isCloud(from)) tr("Couldn't reach your cloud. Check your connection; it tries again when you press play.")
                // 2.1.1 (N-400): nor does one from a broadcast, which the host can take out while it plays.
                else if (unread && from?.path?.startsWith("/api/b/") == true) when (e.errorCode) {
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> tr("The host took this file out of the broadcast, or stopped the broadcast.")
                    else -> tr("Couldn't reach the hub. Check your connection; it tries again when you press play.")
                }
                else tr("This file can't be played here. It may be damaged or use an unsupported codec.")
            }.orEmpty(),
            audioTracks = if (resting) view.audioTracks else sounds, textTracks = if (resting) view.textTracks else tracks(p, C.TRACK_TYPE_TEXT),
            hasNext = p.hasNextMediaItem(), hasPrevious = p.hasPreviousMediaItem(),
            unseekable = unseekable(p),
            details = if (!resting && (shaped || events == null || events.contains(Player.EVENT_TRACKS_CHANGED))) details(p, own ?: size) else view.details,
        )
        // beta21: each video plays in its own shape: wide ones sideways and full screen, upright ones upright.
        // beta38: only by its own size, not the one the last video left behind. 2.1.0 (owner after rc10: the player back
        // to 2.0.0's; N-352): a video opens straight in its shape again (2.0.1's upright page first is gone).
        if (video && shaped && id != null && id != fitted && !pip) {
            fitted = id
            // beta46: not with the rotate lock on; the player keeps the mode it's in.
            if (PlayerRotation.fitsVideo(rotationLocked)) {
                PlayerRotation.turn(aspect > PlayerRotation.WIDE, openedWide, resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
                    ?.let(::lockOrientation)
            }
            openedWide = null
        }
        // beta32: a cloud song's cover comes from the song itself, once the player has read its tags.
        if (events != null && events.contains(Player.EVENT_MEDIA_METADATA_CHANGED) && dev.nostafobic.qefto.cloud.CloudStreams.isCloud(view.queue.getOrNull(view.index)?.uri))
            lifecycleScope.launch { loadArt() }
        if (video && playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        updatePip()
    }

    /** beta37/38: whether [item]'s name, or Android's type for its address, says it's a video. */
    private fun looksLikeVideo(item: MediaItem?): Boolean {
        item ?: return false
        val named = SafeMedia.title(item)?.takeIf { '.' in it } ?: Uri.parse(item.mediaId).lastPathSegment.orEmpty()
        val type = GrabFiles.mimeType(named).takeIf { it.startsWith("video/") || it.startsWith("audio/") }
            ?: types.getOrPut(item.mediaId) {
                val uri = Uri.parse(item.mediaId)
                if (uri.scheme == "content") runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty() else ""
            }
        return type.startsWith("video/")
    }

    /**
     * beta44: the player has read the current item and can't jump in it (no index: the 10-second buttons, the seek
     * bar and swiping would do nothing). Written to the beta log once per item: the kind of file, never its name.
     */
    private fun unseekable(p: Player): Boolean {
        if (p.playbackState != Player.STATE_READY || p.isCurrentMediaItemSeekable || p.isCurrentMediaItemLive) return false
        val item = p.currentMediaItem ?: return false
        if (unseekableLogged.add(item.mediaId)) {
            val container = p.currentTracks.groups.firstNotNullOfOrNull { g -> (0 until g.length).firstNotNullOfOrNull { g.getTrackFormat(it).containerMimeType } }
            val where = if (dev.nostafobic.qefto.cloud.CloudStreams.isCloud(Uri.parse(item.mediaId))) "cloud" else "phone"
            QeftoLog.w("player", "Can't jump in this video: ${container ?: "unknown kind"}, length ${if (p.duration == C.TIME_UNSET) "unknown" else "${p.duration / 60_000} min"}, on the $where")
        }
        return true
    }

    /** beta44: "Fix" in the player: the video gets an index (see [SeekFix]) and carries on from where it was. */
    private fun fixSeeking() {
        val c = controller ?: return
        if (fixJob?.isActive == true) return
        val item = c.currentMediaItem ?: return
        val uri = Uri.parse(item.mediaId)
        val index = c.currentMediaItemIndex
        val at = c.currentPosition.coerceAtLeast(0)
        val length = c.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        val name = SafeMedia.title(item).orEmpty()
        val jobId = "index-${System.nanoTime()}"
        fixJob = lifecycleScope.launch {
            view = view.copy(fixing = 0f, fixNote = "")
            try {
                val fixed = withContext(Dispatchers.IO) {
                    SeekFix.run(this@PlayerActivity, uri, name, jobId, length) { p -> runOnUiThread { if (view.fixing != null) view = view.copy(fixing = p) } }
                }
                c.stop()
                c.replaceMediaItem(index, item.buildUpon().setUri(fixed).setMediaId(fixed.toString()).build())
                c.seekTo(index, at)
                c.prepare(); c.play()
                note(tr("Fixed. You can jump anywhere in this video now."))
            } catch (e: kotlinx.coroutines.CancellationException) {
                MediaEngine.cancel(jobId)
                throw e
            } catch (e: Exception) {
                // beta45: the reason is in the beta log (from MediaEngine, without paths or names); here a short line.
                QeftoLog.w("player", "Couldn't add an index: ${e.javaClass.simpleName}")
                note(tr("Couldn't fix this video: {}", told(userError(e).lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().take(160))))
            }
        }
    }

    private fun note(text: String) {
        view = view.copy(fixing = null, fixNote = text)
        lifecycleScope.launch { delay(6_000); if (view.fixNote == text) view = view.copy(fixNote = "") }
    }

    /** The tracks of [type] the player can play, named by language, label and channels. */
    private fun tracks(p: Player, type: Int): List<TrackOption> {
        val out = ArrayList<TrackOption>()
        p.currentTracks.groups.forEachIndexed { g, group ->
            if (group.type != type) return@forEachIndexed
            for (t in 0 until group.length) {
                if (!group.isTrackSupported(t)) continue
                val f = group.getTrackFormat(t)
                val language = f.language?.takeIf { it != "und" && it.isNotBlank() }?.let { dev.nostafobic.qefto.design.spokenLanguage(it) }
                val channels = when (f.channelCount) { 1 -> tr("Mono"); 2 -> tr("Stereo"); 6 -> num("5.1"); 8 -> num("7.1"); else -> null }
                val label = listOfNotNull(f.label?.takeIf { it.isNotBlank() }?.let(::trackLabel), language, if (type == C.TRACK_TYPE_AUDIO) channels else null)
                    .distinct().joinToString(" · ").ifBlank { if (type == C.TRACK_TYPE_AUDIO) tr("Audio {}", out.size + 1) else tr("Subtitles {}", out.size + 1) }
                out += TrackOption("$g:$t", label, group.isTrackSelected(t))
            }
        }
        return out
    }

    /** The moving clock, only while the screen is visible. */
    private fun tick(c: MediaController) = lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                // Leaving (stop): the bar keeps its place while the window goes, not the stopped player's 0.
                if (leaving) break
                // N-390: while it jumps, the place it's going to: the next swipe starts there.
                clock.position = PlaybackService.heading ?: c.currentPosition
                clock.duration = c.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: 0
                clock.buffered = c.bufferedPosition
                delay(if (pip) 1_000 else if (c.isPlaying) 200 else 500)
            }
        }
    }

    /** 2.2.1: a cloud video opens on the picture its tile shows; it was a black screen until the first of it had come. */
    private suspend fun loadPoster() {
        val uri = view.queue.getOrNull(view.index)?.uri ?: return
        if (!view.video || view.begun || !dev.nostafobic.qefto.cloud.CloudStreams.isCloud(uri)) return
        val cloud = dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(this, uri)
        val (space, node) = cloud.nodeFor(uri) ?: return
        val picture = cloud.thumbnail(node, space) ?: return
        view = view.copy(poster = Poster(uri, picture.asImageBitmap()))
    }

    private suspend fun loadArt() {
        val entry = view.queue.getOrNull(view.index) ?: return
        val audio = !view.video
        // beta72: a Safe song's details carry QEFTO's mark, not its cover; its own cover comes from its cloud preview.
        val cloud = dev.nostafobic.qefto.cloud.CloudStreams.isCloud(entry.uri)
        val embedded = if (cloud && !SafeMedia.isSafe(entry.uri.toString())) controller?.mediaMetadata?.artworkData else null
        val bitmap = withContext(Dispatchers.IO) {
            if (cloud) embedded?.let(PlayerArt::fromBytes) ?: runCatching { dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(this@PlayerActivity, entry.uri).coverFor(entry.uri) }.getOrNull()
            else PlayerArt.load(this@PlayerActivity, entry.uri, audio, videoCover = view.asAudio)
        }
        art = if (audio) bitmap?.asImageBitmap() else null
        tint = bitmap?.let(PlayerArt::tint)
    }

    private val actions = object : PlayerActions {
        private val c get() = controller
        override fun playPause() { c?.run { if (isPlaying || PlaybackService.heading != null && playWhenReady) pause() else { if (playbackState == Player.STATE_ENDED) seekTo(0); play() } } }
        override fun seekTo(ms: Long) { if (!PlaybackService.jump(ms)) c?.seekTo(ms); clock.position = ms }
        override fun follow(ms: Long) = PlaybackService.follow(ms)
        override fun letGo(ms: Long) = PlaybackService.letGo(ms)
        override fun skip(ms: Long) {
            val p = c ?: return
            seekTo(((PlaybackService.heading ?: p.currentPosition) + ms).coerceIn(0, p.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE))
        }
        override fun next() { c?.seekToNext() }
        override fun previous() { c?.seekToPrevious() }
        override fun previousItem() { c?.run { if (hasPreviousMediaItem()) seekToPreviousMediaItem() else seekTo(0) } }
        // beta44: only a video on the phone can be fixed here; one from the cloud would have to be uploaded again.
        override val fixSeeking: (() -> Unit)? get() = controller?.currentMediaItem?.mediaId?.let(Uri::parse)
            ?.takeIf { !dev.nostafobic.qefto.cloud.CloudStreams.isCloud(it) && it.scheme != "https" && it.scheme != "http" && !secure }
            ?.let { { fixSeeking() } }
        override val openElsewhere: (() -> Unit)? get() = if (secure) null else ({
            controller?.currentMediaItem?.let { item ->
                val uri = android.net.Uri.parse(item.mediaId)
                controller?.pause()
                // beta32: a streamed cloud song or video is downloaded whole first, then handed over like any file.
                val cloud = dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(this@PlayerActivity, uri)
                val streamed = cloud.nodeFor(uri)
                if (streamed != null) lifecycleScope.launch {
                    // 2.2.1: a whole film can take minutes, and nothing said so.
                    val coming = launch { kotlinx.coroutines.delay(250); android.widget.Toast.makeText(this@PlayerActivity, tr("Getting {} ready…", streamed.second.name), android.widget.Toast.LENGTH_LONG).show() }
                    runCatching { cloud.fetchToCache(streamed.second, streamed.first) }.also { coming.cancel() }
                        .onSuccess { openElsewhere(this@PlayerActivity, GrabFiles.uriFor(this@PlayerActivity, it), streamed.second.name) }
                        .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) android.widget.Toast.makeText(this@PlayerActivity, e.message?.let(::told) ?: tr("Couldn't download it."), android.widget.Toast.LENGTH_SHORT).show() }
                }
                else openElsewhere(this@PlayerActivity, uri, SafeMedia.title(item).orEmpty().ifBlank { GrabFiles.fileName(this@PlayerActivity, uri) })
            }
        })
        override fun minimize() {
            // Safe files never play outside the Safe: leaving the player closes them instead. 2.1.0 (owner after rc10:
            // "remove the minimize option too"; N-352): so does a video; a song (or a video as audio) carries on in the bar.
            if (secure || view.video) { stop(); return }
            floatingState.value = false
            finish(); leave(R.anim.player_minimize)
        }
        override fun stop() {
            // 2.1.0 (owner after rc13, a recording: the song screen flashed as a video closed): the stopped player has no
            // tracks, so the next refresh read the video as a song while the window was still leaving. The screen keeps
            // what it shows until it's gone: no more refreshes from here.
            leaving = true
            controller?.run { removeListener(listener); stop(); clearMediaItems() }
            close()
        }
        override fun jump(index: Int) { c?.run { seekTo(index, 0); play() } }
        override fun cycleRepeat() { c?.run { repeatMode = (repeatMode + 1) % 3 } }
        override fun toggleShuffle() { c?.run { shuffleModeEnabled = !shuffleModeEnabled } }
        override fun setSpeed(speed: Float) { c?.setPlaybackSpeed(speed) }
        override fun setSleep(minutes: Int) = PlaybackService.setSleep(minutes)
        override fun pip() = enterPip()
        override fun close() = finish()
        override fun fullscreen(on: Boolean) = lockOrientation(on)
        override fun playAsAudio(on: Boolean) {
            val c = controller ?: return
            c.trackSelectionParameters = audioOnly(c.trackSelectionParameters, on)
            // The song screen is upright; back as a video, it takes its own shape again.
            if (on) { if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) lockOrientation(false) }
            else fitted = null
            QeftoLog.i("player", if (on) "Playing as audio" else "Playing as video again")
        }
        override fun setAlwaysAudio(on: Boolean) {
            playerPrefs.edit().putBoolean(ALWAYS_AUDIO, on).apply()
            view = view.copy(alwaysAudio = on)
        }
        override fun frame(maxWidth: Int, done: (android.graphics.Bitmap?) -> Unit) {
            // rc23: ambient mode's copy of the frame showing (PixelCopy; null for a protected video or no picture yet).
            val picture = VideoHandoff.findPicture(window.decorView) ?: return done(null)
            VideoHandoff.capture(picture, maxWidth, done)
        }
        override fun setAmbient(on: Boolean) {
            playerPrefs.edit().putBoolean(AMBIENT, on).apply()
            view = view.copy(ambient = on)
        }
        override fun toggleRotationLock() {
            rotationLocked = !rotationLocked
            playerPrefs.edit().putBoolean(ROTATION_LOCKED, rotationLocked).apply()
            view = view.copy(rotationLocked = rotationLocked)
            lockOrientation(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        }

        override fun brightness(): Float {
            val own = window.attributes.screenBrightness
            if (own >= 0) return own
            return runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
        }
        override fun setBrightness(level: Float) {
            window.attributes = window.attributes.apply { screenBrightness = level.coerceIn(0.01f, 1f) }
        }
        private val audio get() = getSystemService(AudioManager::class.java)
        override fun volume(): Float = audio.run { getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
        override fun setVolume(level: Float) {
            audio.run { setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(level * getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0) }
        }

        override fun selectAudio(id: String) {
            choose(C.TRACK_TYPE_AUDIO, id)
            // beta89 (owner: "it doesn't remember which audio track was played last time"): kept for this file, and its
            // language becomes the one other files start in.
            val c = controller ?: return
            val (g, t) = id.split(':').mapNotNull(String::toIntOrNull).takeIf { it.size == 2 } ?: return
            val format = c.currentTracks.groups.getOrNull(g)?.takeIf { t < it.length }?.getTrackFormat(t) ?: return
            val item = c.currentMediaItem
            PlaybackMemory.saveAudio(this@PlayerActivity, PlaybackMemory.keyOf(item), item?.mediaMetadata?.title?.toString().orEmpty(), format.language, format.label)
            format.language?.takeIf { it.isNotBlank() && it != "und" }?.let { language ->
                c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().setPreferredAudioLanguages(language).build()
            }
        }
        override fun startOver() { c?.seekTo(0); PlaybackMemory.clearResumed() }
        override fun playNext() = PlaybackService.playNext()
        override fun cancelNext() = PlaybackService.cancelNext()
        override fun selectSubtitle(id: String?) {
            val c = controller ?: return
            // beta88: remembered for the next videos: Off keeps them off; a track, its language first.
            val remembered = PlayerSubtitles.remembered(c, id)
            playerPrefs.edit().putString(PlayerSubtitles.KEY, remembered).apply()
            c.trackSelectionParameters = PlayerSubtitles.preferences(c.trackSelectionParameters, remembered, PlayerSubtitles.phoneLanguages(this@PlayerActivity))
            // rc31: and for this file itself, exactly that track (or Off), whatever other files do.
            PlayerSubtitles.choiceOf(c, id)?.let { choice ->
                val item = c.currentMediaItem
                PlaybackMemory.saveSubtitle(this@PlayerActivity, PlaybackMemory.keyOf(item), item?.mediaMetadata?.title?.toString().orEmpty(), choice)
            }
            if (id != null) choose(C.TRACK_TYPE_TEXT, id)
        }
        override fun loadSubtitle() { runCatching { subtitlePicker.launch(arrayOf("*/*")) } }
    }

    /** Plays track [id] ("group:track") of [type], overriding the player's own choice. */
    private fun choose(type: Int, id: String) {
        val c = controller ?: return
        val (group, track) = id.split(':').mapNotNull(String::toIntOrNull).takeIf { it.size == 2 } ?: return
        val g = c.currentTracks.groups.getOrNull(group)?.takeIf { it.type == type } ?: return
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(g.mediaTrackGroup, track))
            .build()
    }

    /**
     * rc31: the subtitle file loaded for the video called [name] last time, joined to it again, if it was the subtitle
     * picked for it and the phone still lets QEFTO read it (the playback service then chooses it, [PlayerSubtitles.AutoOn]).
     */
    private fun loadedBefore(name: String): MediaItem.SubtitleConfiguration? {
        val file = PlaybackMemory.subtitleFor(this, PlaybackMemory.key(name)) as? PlayerSubtitles.Choice.File ?: return null
        val uri = Uri.parse(file.uri)
        if (runCatching { contentResolver.openFileDescriptor(uri, "r")?.use { true } }.getOrNull() != true) return null
        return MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(file.mime).setLabel(file.label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
    }

    /** One item for the player: [uri] called [name] (read from the phone when null), with its broadcast [subtitle] link if any. */
    private fun mediaItem(uri: Uri, name: String?, subtitle: String? = null): MediaItem {
        val title = name ?: if (uri.scheme == "https") uri.lastPathSegment.orEmpty() else GrabFiles.fileName(this, uri)
        return MediaItem.Builder().setUri(uri).setMediaId(uri.toString())
            .setSubtitleConfigurations(subtitle?.takeIf { it.isNotBlank() }?.let {
                listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(it)).setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                    .setLabel(SUBTITLES).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build())
            }.orEmpty() + listOfNotNull(if (secure) null else loadedBefore(title)))
            .setMediaMetadata(run {
                // beta72: a Safe file's name stays inside QEFTO; Android shows "From the Safe".
                if (secure) SafeMedia.metadata(this).also { SafeMedia.remember(uri.toString(), title) }
                else MediaMetadata.Builder().setTitle(title).build()
            }).build()
    }

    /**
     * 2.0.1 part 3: where the playing video is and what the phone or cloud knows of it, for ⋯ › Details, read again when
     * it changes (the old one stays meanwhile). Songs have none.
     */
    private fun loadWhere() {
        val entry = view.queue.getOrNull(view.index) ?: return
        val key = "${entry.uri}#${view.index}#${view.queue.size}"
        if (key == whereFor) return
        whereFor = key
        whereJob?.cancel()
        whereJob = lifecycleScope.launch {
            val hidden = GrabStore.get(this@PlayerActivity).settings.value.showHidden
            where = runCatching { PlayingFile.find(this@PlayerActivity, entry, hidden) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; QeftoLog.w("player", "Couldn't read the video's place: ${it.javaClass.simpleName}") }
                .getOrNull() ?: PlayingFile(PlayingFile.Source.Queue)
        }
    }

    /** Part 3: the picture's size, frame rate and kind, and the sound's kind and channels, as the player reads them. */
    private fun details(p: Player, size: androidx.media3.common.VideoSize): VideoDetails {
        fun selected(type: Int) = p.currentTracks.groups.firstOrNull { it.type == type && it.isSelected }
            ?.let { g -> (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let(g::getTrackFormat) }
        val v = selected(C.TRACK_TYPE_VIDEO)
        val a = selected(C.TRACK_TYPE_AUDIO)
        val width = if (size.width > 0) size.width else v?.width?.takeIf { it > 0 } ?: 0
        val height = if (size.height > 0) size.height else v?.height?.takeIf { it > 0 } ?: 0
        return VideoDetails(width, height, v?.frameRate?.takeIf { it > 0f } ?: 0f, VideoDetails.codec(v?.sampleMimeType),
            VideoDetails.codec(a?.sampleMimeType), a?.channelCount?.takeIf { it > 0 } ?: 0)
    }

    /** The label of a subtitle file just loaded, until its track is chosen ([chooseLoadedSubtitle]). */
    private var loadedSubtitle: String? = null

    /** beta95: once the player lists the loaded file's track, it's the one shown. */
    private fun chooseLoadedSubtitle(p: Player) {
        val label = loadedSubtitle ?: return
        val groups = p.currentTracks.groups
        val g = groups.indexOfFirst { it.type == C.TRACK_TYPE_TEXT && (0 until it.length).any { t -> it.getTrackFormat(t).label == label } }
        if (g < 0) return
        val group = groups[g]
        val t = (0 until group.length).first { group.getTrackFormat(it).label == label }
        loadedSubtitle = null
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, t)).build()
    }

    /** A subtitle file picked from the phone joins the current video; playback carries on where it was. */
    private val subtitlePicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val c = controller ?: return@registerForActivityResult
        val item = c.currentMediaItem ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        runCatching { contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = GrabFiles.fileName(this, uri)
        val mime = when (name.substringAfterLast('.').lowercase()) {
            "vtt" -> androidx.media3.common.MimeTypes.TEXT_VTT
            "ass", "ssa" -> androidx.media3.common.MimeTypes.TEXT_SSA
            "ttml", "xml", "dfxp" -> androidx.media3.common.MimeTypes.APPLICATION_TTML
            else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
        }
        // beta95 (owner: "if I download the subtitle individually and load inside the video, it doesn't work"): the file's
        // track is found by its label once the player knows it, and chosen over the video's own (which won by language).
        val label = name.substringBeforeLast('.') + FROM_FILE
        loadedSubtitle = label
        // rc31: this video opens with the file again next time (while the phone still lets QEFTO read it).
        PlaybackMemory.saveSubtitle(this, PlaybackMemory.keyOf(item), item.mediaMetadata.title?.toString().orEmpty(),
            PlayerSubtitles.Choice.File(uri.toString(), mime, label))
        val subtitle = MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(mime).setLabel(label)
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()
        val position = c.currentPosition
        val playing = c.playWhenReady
        val existing = item.localConfiguration?.subtitleConfigurations.orEmpty()
        c.replaceMediaItem(c.currentMediaItemIndex, item.buildUpon().setSubtitleConfigurations(existing + subtitle).build())
        // beta88: a file you load is shown, over a track picked before (and turns subtitles back on after Off).
        if (playerPrefs.getString(PlayerSubtitles.KEY, null) == PlayerSubtitles.OFF) playerPrefs.edit().putString(PlayerSubtitles.KEY, PlayerSubtitles.ANY).apply()
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).build()
        c.seekTo(position)
        c.playWhenReady = playing
    }

    /**
     * Full screen turns the phone to landscape. Once the phone is physically held the matching way, the lock is
     * released, so turning it back by hand leaves full screen the way people expect.
     */
    /**
     * Full screen stays landscape until it's left with the button or Back, whatever the auto-rotate setting (beta11:
     * it used to hand rotation back to Android as soon as the phone was sideways, and with auto-rotate off Android
     * snapped back to portrait). With auto-rotate on, turning the phone upright again also leaves full screen.
     * Leaving keeps portrait until the phone is held upright, then lets Android rotate as usual.
     */
    private fun lockOrientation(fullscreen: Boolean) {
        orientationWatch?.disable()
        requestedOrientation = PlayerRotation.requested(fullscreen, if (rotationLocked) degrees() else null)
        // beta46: with the rotate lock on, that's all: turning the phone doesn't change the mode (full screen still
        // turns between its two sides, being sensor landscape).
        if (!PlayerRotation.followsPhone(rotationLocked)) return
        var sideways = false
        orientationWatch = object : OrientationEventListener(this) {
            override fun onOrientationChanged(angle: Int) {
                if (angle == ORIENTATION_UNKNOWN) return
                val portrait = angle < 25 || angle > 335
                val landscape = angle in 65..115 || angle in 245..295
                if (fullscreen) {
                    if (landscape) sideways = true
                    if (sideways && portrait && autoRotate()) lockOrientation(false)
                } else if (portrait) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    disable()
                }
            }
        }.also { if (it.canDetectOrientation()) it.enable() }
    }

    /** The finishing animation, on every Android version QEFTO runs on. */
    private fun leave(anim: Int) {
        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, anim)
        else @Suppress("DEPRECATION") overridePendingTransition(0, anim)
    }

    private fun degrees(): Int = when (runCatching { display?.rotation }.getOrNull()) {
        android.view.Surface.ROTATION_90 -> 90
        android.view.Surface.ROTATION_180 -> 180
        android.view.Surface.ROTATION_270 -> 270
        else -> 0
    }

    private fun autoRotate() = runCatching { Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION) == 1 }.getOrDefault(false)

    private fun immersive(on: Boolean) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        } else bars.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun pipParams(): PictureInPictureParams {
        val ratio = Rational((view.aspect * 1000).toInt(), 1000).let {
            if (it.toFloat() > 2.39f) Rational(239, 100) else if (it.toFloat() < 0.42f) Rational(42, 100) else it
        }
        return PictureInPictureParams.Builder().setAspectRatio(ratio).setActions(pipActions()).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Swiping home while a video plays floats it, without waiting for onUserLeaveHint.
                setAutoEnterEnabled(view.video && view.playing)
                setSeamlessResizeEnabled(true)
            }
        }.build()
    }

    private fun updatePip() { if (view.video) runCatching { setPictureInPictureParams(pipParams()) } }

    /**
     * beta89 (owner: the pop-up window's buttons were invisible; YouTube's show): QEFTO's own Previous, Play/Pause and
     * Next in the pop-up window, white. Without them Android made its own from the media session, which some phones
     * (HyperOS) draw invisibly. Previous and Next show only when there's an item before or after.
     */
    private fun pipActions(): List<android.app.RemoteAction> {
        fun action(icon: Int, title: String, what: Int) = android.app.RemoteAction(
            android.graphics.drawable.Icon.createWithResource(this, icon).setTint(android.graphics.Color.WHITE), title, title,
            android.app.PendingIntent.getBroadcast(this, what, Intent(PIP_ACTION).setPackage(packageName).putExtra(PIP_WHAT, what),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT))
        return pipKeys(view.hasPrevious, view.playing, view.hasNext).map { (icon, title, what) -> action(icon, title, what) }
    }

    /** The pop-up window's buttons, sent back to this screen (only from QEFTO itself: the receiver isn't exported). */
    private val pipReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val c = controller ?: return
            when (intent.getIntExtra(PIP_WHAT, 0)) {
                PIP_PREVIOUS -> c.seekToPreviousMediaItem()
                PIP_NEXT -> c.seekToNextMediaItem()
                PIP_PLAY_PAUSE -> if (c.isPlaying) c.pause() else { if (c.playbackState == Player.STATE_ENDED) c.seekTo(0); c.play() }
            }
        }
    }

    private fun enterPip() {
        if (!view.video) return
        // Said before the app's page comes back under it, so its bar doesn't show for a moment.
        floatingState.value = runCatching { enterPictureInPictureMode(pipParams()) }.getOrDefault(false)
    }

    /** Leaving the app while a video plays drops it into picture-in-picture (Android 11; 12+ enters on its own). */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && controller?.isPlaying == true && view.video) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
        if (pip) { floatingState.value = true; return }
        // Closed, the screen has stopped by now; on some phones that comes a moment later ([onStop]).
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) actions.stop()
        // Large again: a file opened meanwhile takes its own shape.
        else { leftPip = true; controller?.let { refresh(it, null) } }
    }

    override fun onDestroy() {
        // Taken away in its pop-up window without a word: closed all the same.
        if (pip && isFinishing && !leaving) controller?.run { stop(); clearMediaItems() }
        floatingState.value = false
        runCatching { unregisterReceiver(pipReceiver) }
        orientationWatch?.disable()
        controller?.removeListener(listener)
        controller = null
        PlayerLink.release()
        super.onDestroy()
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            // 2.2.0 (the owner's recording): emptied from elsewhere (the notification, the app's bar), there's nothing
            // left to play here; it used to stay as a song screen that did nothing.
            if (player.mediaItemCount == 0) { close(); return }
            if (events.contains(Player.EVENT_TRACKS_CHANGED)) chooseLoadedSubtitle(player)
            refresh(player, events)
        }
        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            view = view.copy(cue = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n"),
                // beta88: picture subtitles (PGS, VobSub, DVB) have no text; they're drawn where the file places them.
                cueImages = cueGroup.cues.mapNotNull { CueImage.of(it, view.aspect) })
        }
    }

    companion object {
        /** Plays [uris] in QEFTO's player, starting at [start]. */
        /** [subtitles]: for each item, a WebVTT link to show with it or "" (a friend's broadcast, N-44). [wide]: the first
         *  one's shape, where the caller knows it; otherwise [VideoShape] looks. */
        fun open(context: Context, uris: List<Uri>, names: List<String>, start: Int = 0, secure: Boolean = false, subtitles: List<String> = emptyList(),
            wide: Boolean? = null) {
            // 2.2.1: a cloud file's start is asked for at the tap, not once this screen and its player are there.
            uris.getOrNull(start)?.takeIf(dev.nostafobic.qefto.cloud.CloudStreams::isCloud)
                ?.let { dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(context, it).warmStream(it) }
            val shape = wide ?: uris.getOrNull(start)?.let { VideoShape.ask(context, it, names.getOrNull(start).orEmpty(), secure) }
            // 2.2.1: Android passes a screen about 1 MB at most. A list of thousands was more, and the tap closed the app: the
            // intent carries what's around the one tapped, and the whole list waits here for the screen.
            val from = if (uris.size <= CARRIED) 0 else (start - CARRIED / 2).coerceIn(0, uris.size - CARRIED)
            fun <T> List<T>.carried() = ArrayList(drop(from).take(CARRIED))
            handed = if (uris.size <= CARRIED) null else Handed(System.nanoTime(), uris, names, subtitles, start)
            val intent = Intent(context, PlayerActivity::class.java)
                .putParcelableArrayListExtra("uris", uris.carried())
                .putStringArrayListExtra("names", names.carried())
                .putStringArrayListExtra("subtitles", subtitles.carried())
                .putExtra("start", start - from)
                .apply { handed?.let { putExtra(LIST, it.id) } }
                .putExtra("secure", secure)
                .apply { if (shape != null) putExtra(WIDE, shape) }
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // beta97: another app's files (Open with QEFTO) are lent to the player too, which only happens through the
            // intent's own Uris, not its extras.
            // 2.2.1: Qefto's own files need no loan.
            uris.carried().filter { it.scheme == "content" && it.authority?.startsWith(context.packageName) != true }.takeIf { it.isNotEmpty() }?.let { lent ->
                intent.clipData = android.content.ClipData.newRawUri("", lent.first()).apply { lent.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
            }
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent, rise(context))
        }

        /** Opens the player for what's already playing (from the song bar), rising out of it (beta21). */
        fun expand(context: Context) {
            context.startActivity(Intent(context, PlayerActivity::class.java), rise(context))
        }

        /** A list too long for an intent, for the screen on its way ([open]); gone with the process, and then the intent's part plays. */
        internal class Handed(val id: Long, val uris: List<Uri>, val names: List<String>, val subtitles: List<String>, val start: Int)
        @Volatile internal var handed: Handed? = null
            private set
        private const val LIST = "list"
        /** The most items an intent carries: long names in Bangla take over 1 KB each. */
        private const val CARRIED = 300

        /** Whether the video it opens with is wide; left out when that isn't known (N-395). */
        internal const val WIDE = "wide"
        /** How long the page waits for the screen to turn. */
        private const val TURN_MS = 700L
        private const val PIP_ACTION = "dev.nostafobic.qefto.PIP"
        private const val PIP_WHAT = "what"
        internal const val PIP_PREVIOUS = 1
        internal const val PIP_PLAY_PAUSE = 2
        internal const val PIP_NEXT = 3

        private fun rise(context: Context): Bundle? =
            runCatching { android.app.ActivityOptions.makeCustomAnimation(context, R.anim.player_open, R.anim.player_stay).toBundle() }.getOrNull()

        private val floatingState = kotlinx.coroutines.flow.MutableStateFlow(false)
        /** 2.2.0: a video floats in its pop-up window, with buttons of its own: the app's bar doesn't show it a second time. */
        val floating: kotlinx.coroutines.flow.StateFlow<Boolean> = floatingState

        /** True while the player shows a file from the Safe, so the Safe doesn't lock (and delete it) underneath. */
        @Volatile var secureShowing = false
            private set
    }
}

/** Large cover art for the player, and the colour its light is tinted with. */
internal object PlayerArt {
    private const val COVER_PX = 1024

    /**
     * Songs: the embedded cover, then QEFTO's companion, then Android's thumbnail. Videos: a small frame, for the tint.
     * 2.1.0 (N-352): a video played as audio ([videoCover]) is a song with, at the last, a frame of its own for a cover.
     */
    fun load(context: Context, uri: Uri, audio: Boolean, videoCover: Boolean = false): Bitmap? = runCatching {
        if (audio) {
            retrieve(context, uri) { it.embeddedPicture }?.let { decode(it) }
                ?: Artwork.companion(context, uri.toString()).takeIf { it.isFile }?.let { decode(it.readBytes()) }
                ?: runCatching { context.contentResolver.loadThumbnail(uri, Size(COVER_PX, COVER_PX), null) }.getOrNull()
                ?: if (videoCover) retrieve(context, uri) { it.getScaledFrameAtTime(5_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, COVER_PX, COVER_PX) } else null
        } else retrieve(context, uri) { it.getScaledFrameAtTime(5_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 96, 96) }
    }.getOrNull()

    /** The picture's average colour, lifted so it reads as light on black. */
    fun tint(bitmap: Bitmap): Color {
        val px = Bitmap.createScaledBitmap(bitmap, 1, 1, true).getPixel(0, 0)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(px, hsv)
        hsv[1] = (hsv[1] * 1.35f).coerceIn(0.2f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.45f, 0.85f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun <T> retrieve(context: Context, uri: Uri, read: (MediaMetadataRetriever) -> T?): T? = runCatching {
        MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); read(r) }
    }.getOrNull()

    /** A cover from a song's own tags (Media3's artwork data), for cloud songs (beta32). */
    fun fromBytes(bytes: ByteArray): Bitmap? = runCatching { decode(bytes) }.getOrNull()

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= COVER_PX && bounds.outHeight / (sample * 2) >= COVER_PX) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

/**
 * beta38: decides between the music and the video screen. A MediaController handed new items keeps the last item's
 * tracks and picture size until the session reports the new ones (Media3's masking), so they count only once they
 * were reported while this item was current. Until then [video]'s `named` hint (the file's name) decides.
 */
internal class ScreenKind {
    private var tracksFor: String? = null
    private var sizeFor: String? = null
    /** The current file's size as last reported, for when the player lets go of it ([sizeOf]). */
    private var current: String? = null
    private var kept: androidx.media3.common.VideoSize? = null

    /** The player's state is real for [id] (joined while it plays, nothing new handed over). */
    fun trustAll(id: String?) { tracksFor = id; sizeFor = id }

    fun video(id: String?, tracksChanged: Boolean, sizeChanged: Boolean, tracks: androidx.media3.common.Tracks,
              size: androidx.media3.common.VideoSize, named: Boolean, playing: Boolean = false): Boolean {
        if (tracksChanged) tracksFor = id
        if (sizeChanged) sizeFor = id
        // beta57 (owner: after a wide video in full screen, an upright one played stretched until reopened): the new
        // size can be reported just before the player says it moved on, so it counted for the old file and the new
        // one kept the 16:9 guess. Once this file's own picture track plays, the size reported is its own.
        if (playing && id != null && id == tracksFor && size.width > 0 &&
            tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }) sizeFor = id
        val shaped = sizeKnown(id, size)
        if (id != current) { current = id; kept = null }
        if (shaped) kept = size
        return if (id != null && id == tracksFor && !tracks.isEmpty)
            shaped || tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        else shaped || named
    }

    /**
     * [id]'s own picture size, or null while it isn't known. 2.1.0 (371; the owner: the picture was squeezed under Up
     * next): stopped at a video's end the player lets go of its decoder and reports 0 × 0 while that video's last frame
     * is still on the screen, and the 16:9 guess took its place. The size it had stays until another file is current.
     */
    fun sizeOf(id: String?, size: androidx.media3.common.VideoSize): androidx.media3.common.VideoSize? =
        if (sizeKnown(id, size)) size else kept.takeIf { id != null && id == current }

    /** Whether [size] is [id]'s own picture size. */
    fun sizeKnown(id: String?, size: androidx.media3.common.VideoSize) = id != null && id == sizeFor && size.width > 0
}

/** beta46: the orientation the player asks Android for, and what the rotate lock stops. */
internal object PlayerRotation {
    /**
     * Full screen turns between both landscape sides; upright stays upright. beta95 (owner: "make sure rotate lock button
     * prevents the screen rotate by side"): with the rotate lock on ([lockedAt]: the screen's turn now, in degrees), full
     * screen stays on the side it's on (on the usual side when it starts upright).
     */
    fun requested(fullscreen: Boolean, lockedAt: Int? = null): Int = when {
        !fullscreen -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        lockedAt == null -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        lockedAt == 270 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        else -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }
    /** A video wider than this (width over height) turns the screen sideways in full screen (part 3: when full screen is asked for). */
    const val WIDE = 1.05f
    /** Whether a newly read video turns the screen to its own shape (wide: full screen). */
    fun fitsVideo(rotationLocked: Boolean) = !rotationLocked
    /**
     * N-395: what a video that has just been read does to the screen: true turns it sideways, false upright, null leaves
     * it. [opened]: the shape the player was opened in, for the first video; the turn it asked for may still be under way.
     */
    fun turn(wide: Boolean, opened: Boolean?, landscape: Boolean): Boolean? = when {
        wide == opened -> null
        wide -> true
        landscape || opened == true -> false
        else -> null
    }
    /** Whether turning the phone may switch between upright and full screen. */
    fun followsPhone(rotationLocked: Boolean) = !rotationLocked
}

/** A broadcast's subtitles, and the end of a subtitle file's name someone loaded: kept with the video, so in English ([trackLabel]). */
private const val SUBTITLES = "Subtitles"
private const val FROM_FILE = " · file"

/** A track's own [label], as the player lists it. */
internal fun trackLabel(label: String): String = when {
    label == SUBTITLES -> tr("Subtitles")
    label.endsWith(FROM_FILE) -> tr("{} · file", label.removeSuffix(FROM_FILE))
    else -> label
}

private const val ROTATION_LOCKED = "rotationLocked"
/** rc23: ambient mode on (the default, as YouTube) or off. */
private const val AMBIENT = "ambient"
/** 2.1.0 (N-352): Always play videos as audio. */
internal const val ALWAYS_AUDIO = "alwaysAudio"

/** N-352: whether the player's picture is off (Play as audio). */
internal fun videoOff(params: androidx.media3.common.TrackSelectionParameters): Boolean = C.TRACK_TYPE_VIDEO in params.disabledTrackTypes

/** N-352: [params] with the picture off ([on]: nothing decoded; the sound plays as a song's) or back on. */
internal fun audioOnly(params: androidx.media3.common.TrackSelectionParameters, on: Boolean): androidx.media3.common.TrackSelectionParameters =
    if (videoOff(params) == on) params else params.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, on).build()

/** 2.1.0 (N-352): a video's system bars: light marks over its black screen, whatever the theme. */
@androidx.compose.runtime.Composable
internal fun VideoSystemBars() {
    val activity = androidx.compose.ui.platform.LocalContext.current as? ComponentActivity ?: return
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val clear = android.graphics.Color.TRANSPARENT
        activity.enableEdgeToEdge(SystemBarStyle.dark(clear), SystemBarStyle.dark(clear))
    }
}

/**
 * beta89: the pop-up window's buttons, left to right: Previous (when there's an item before), Play or Pause, Next (when
 * there's one after), as (icon, name, what).
 */
internal fun pipKeys(hasPrevious: Boolean, playing: Boolean, hasNext: Boolean): List<Triple<Int, String, Int>> = listOfNotNull(
    if (hasPrevious) Triple(R.drawable.ic_skip_prev, tr("Previous"), PlayerActivity.PIP_PREVIOUS) else null,
    if (playing) Triple(R.drawable.ic_pause, tr("Pause"), PlayerActivity.PIP_PLAY_PAUSE) else Triple(R.drawable.ic_play, tr("Play"), PlayerActivity.PIP_PLAY_PAUSE),
    if (hasNext) Triple(R.drawable.ic_skip_next, tr("Next"), PlayerActivity.PIP_NEXT) else null,
)

