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
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.rememberGlassQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.nostafobic.qefto.cloud.coverFor
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.nodeFor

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
    /** The item whose own shape (wide or upright) the screen was last turned to. */
    private var fitted: String? = null
    /** beta46: the rotate lock (kept between videos): no switching between upright and full screen by itself. */
    private val playerPrefs by lazy { getSharedPreferences("qefto.player", MODE_PRIVATE) }
    private var rotationLocked = false
    /** beta44: items already logged as impossible to jump in, and the running fix. */
    private val unseekableLogged = HashSet<String>()
    private var fixJob: kotlinx.coroutines.Job? = null
    /** beta38: music or video screen, from what the player has reported for the current item only. */
    private val kind = ScreenKind()
    /**
     * beta89: growing out of the floating box: see-through until it covers the screen, and not turned sideways until
     * then (the page behind would turn too).
     */
    private var growing by mutableStateOf(false)
    /** beta38: the type Android gives content addresses whose name says nothing, asked once per item. */
    private val types = HashMap<String, String>()
    /**
     * 2.0.1 part 3 (N-319): full screen while the phone stays upright: a video that isn't wide fills the screen upright
     * (a wide one turns sideways instead). Off: the upright page, the picture at its top.
     */
    private var uprightFull by mutableStateOf(false)
    /**
     * 2.1.0 rc3 list, part 3 (owner's item 21): bumped each time the phone is turned sideways while a video is upright
     * (Android's auto-rotate on): the player then goes full screen itself, the page dark first, so the turn is over black.
     */
    private var tilt by androidx.compose.runtime.mutableIntStateOf(0)
    /** Part 3: the page's other videos for the playing one (null while they load). */
    private var shelf by mutableStateOf<Shelf?>(null)
    private var shelfJob: kotlinx.coroutines.Job? = null
    private var shelfFor: String? = null

    override fun onStart() { super.onStart(); if (secure) secureShowing = true }
    override fun onStop() {
        if (secure) secureShowing = false
        // rc35 (N-309): how long leaving full screen took to cut to the page on this phone, for the next drop's length.
        if (leftFullScreenAt > 0L) {
            val known = playerPrefs.getInt(LEAVE_LATENCY, -1).takeIf { it > 0 }
            FullscreenDrop.learn(known, android.os.SystemClock.uptimeMillis() - leftFullScreenAt)?.let { playerPrefs.edit().putInt(LEAVE_LATENCY, it).apply() }
            leftFullScreenAt = 0L
        }
        super.onStop()
    }

    /** rc35: when the player started leaving full screen for the floating box (0: it didn't). */
    private var leftFullScreenAt = 0L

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
        // Back shrinks the player into the mini player; it keeps playing.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = actions.minimize()
        })
        rotationLocked = playerPrefs.getBoolean(ROTATION_LOCKED, false)
        view = view.copy(rotationLocked = rotationLocked, ambient = playerPrefs.getBoolean(AMBIENT, true))
        // Locked: the player opens the way the phone is now and stays so (only its sides still turn in full screen).
        if (rotationLocked) lockOrientation(resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
        val uris = IntentCompat.getParcelableArrayListExtra(intent, "uris", Uri::class.java).orEmpty()
        val names = intent.getStringArrayListExtra("names").orEmpty()
        val subtitles = intent.getStringArrayListExtra("subtitles").orEmpty()
        val start = intent.getIntExtra("start", 0)
        // Part 2 (owner's item 9): opened from the Library: its items are marked, so the page and the queue follow it.
        val group = if (intent.getBooleanExtra(LIBRARY, false)) LIBRARY else null
        // 2.0.1 part 3 (owner: "wide videos open upright first too"; N-319): from the floating box every video grows back
        // into the upright page, its picture at the top; rc31's straight jump into full screen for a wide one is gone.
        growing = savedInstanceState == null && intent.hasExtra(FROM_MINI)
        // beta27: the app's one shared connection (see PlayerLink), so the mini player can't blank this picture.
        PlayerLink.acquire(this) { c ->
            if (isDestroyed) return@acquire
            controller = c
            if (savedInstanceState == null && uris.isNotEmpty()) {
                PlaybackService.markSecure(secure)
                c.setMediaItems(uris.mapIndexed { i, uri -> mediaItem(uri, names.getOrNull(i), subtitles.getOrNull(i), group) }, start.coerceIn(0, uris.size - 1), 0)
                c.prepare(); c.play()
            }
            c.addListener(listener)
            // beta38: joining a player that's already playing (mini player, turned screen): what it reports is real.
            if (savedInstanceState != null || uris.isEmpty()) kind.trustAll(c.currentMediaItem?.mediaId)
            refresh(c, null)
            tick(c)
        }
        // beta47: opened by tapping the floating mini player: the video grows out of where it was.
        val fromMini = if (savedInstanceState == null) intent.getFloatArrayExtra(FROM_MINI)?.takeIf { it.size == 4 }
            ?.let { androidx.compose.ui.geometry.Rect(it[0], it[1], it[2], it[3]) } else null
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
            // Part 3: upright, a video is on its page unless it was put in full screen there.
            val page = view.video && !landscape && !uprightFull
            LaunchedEffect(fullscreen || (view.video && uprightFull && !landscape)) { immersive(fullscreen || (view.video && uprightFull)) }
            // Part 3 (owner's item 21): a video's upright screens stay upright; a turn sideways is the player's to make.
            LaunchedEffect(view.video, landscape, pip) { if (view.video && !landscape && !pip) lockOrientation(false) }
            LaunchedEffect(view.queue.getOrNull(view.index)?.uri, view.index, view.video) { if (view.video) loadShelf() }
            LaunchedEffect(view.queue.getOrNull(view.index)?.uri, view.video) { loadArt() }
            // The player follows the app's theme; the video itself and the controls over it stay dark.
            QeftoTheme(glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur)), look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                // Part 3: the page's status bar sits on black over the picture (light marks); the rest follows the theme.
                if (!pip) { if (page) PageSystemBars() else dev.nostafobic.qefto.design.QeftoSystemBars() }
                val c = controller
                when {
                    // beta89: growing out of the floating box, nothing covers the page until the picture is there.
                    c == null -> Box(Modifier.fillMaxSize().then(if (growing) Modifier else Modifier.background(Color.Black)))
                    // beta39: the full player's picture wins over the mini player's while this screen is started (PiP too).
                    pip -> VideoSurface(c, Modifier.fillMaxSize().background(Color.Black), FULL, androidx.lifecycle.Lifecycle.State.STARTED)
                    // 2.1.0 rc3 list, part 3 (owner's items 22 and 11, Q7; N-335): a TextureView, drawn with the rest of
                    // the screen, so the picture's moves, fades and rounded corners keep in step with its box (a
                    // SurfaceView is placed apart from the frame and ignores rounded clips: its corner showed past the
                    // box while pulled, and over the see-through window on the way to the box). PiP keeps a SurfaceView.
                    else -> PlayerUi(view, clock, actions, art, tint, fullscreen, ::thumbnail, fromMini = fromMini, page = page, shelf = shelf, onPick = ::pick,
                        tilt = tilt) { modifier ->
                        VideoSurface(c, modifier, FULL, androidx.lifecycle.Lifecycle.State.STARTED, texture = true)
                    }
                }
            }
        } }
        // beta89: the window is see-through only while shrinking into the floating box or growing out of it.
        if (!growing) runCatching { setTranslucent(false) }
        androidx.core.content.ContextCompat.registerReceiver(this, pipReceiver, android.content.IntentFilter(PIP_ACTION),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Copies what the screen shows out of the player; the queue is rebuilt only when the playlist changes. */
    private fun refresh(p: Player, events: Player.Events?) {
        val queue = if (events == null || events.contains(Player.EVENT_TIMELINE_CHANGED) || view.queue.size != p.mediaItemCount)
            (0 until p.mediaItemCount).map { i ->
                val item = p.getMediaItemAt(i)
                QueueEntry(Uri.parse(item.mediaId), SafeMedia.title(item).orEmpty(), groupOf(item))
            } else view.queue
        val size = p.videoSize
        val id = p.currentMediaItem?.mediaId
        // beta38: a player handed new files keeps the last file's tracks and picture size until it has read the new one
        // (Media3 does this on purpose), so after a song, a video opened on the music screen for a moment. Those count
        // only once reported for this file; until then its name (or Android's type for it) decides.
        val video = kind.video(id, events?.contains(Player.EVENT_TRACKS_CHANGED) == true,
            events?.let { it.contains(Player.EVENT_VIDEO_SIZE_CHANGED) || it.contains(Player.EVENT_RENDERED_FIRST_FRAME) } == true,
            p.currentTracks, size, looksLikeVideo(p.currentMediaItem), playing = p.isPlaying && p.playbackState == Player.STATE_READY)
        val shaped = kind.sizeKnown(id, size)
        val aspect = if (shaped && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else 16f / 9
        view = view.copy(
            // beta38: the current file's own name first; the player's merged details can still be the last file's.
            title = (SafeMedia.title(p.currentMediaItem) ?: p.mediaMetadata.title?.toString()).orEmpty().substringBeforeLast('.'),
            playing = p.isPlaying,
            buffering = p.playbackState == Player.STATE_BUFFERING && p.playWhenReady,
            video = video, aspect = aspect.coerceIn(0.4f, 2.4f), shaped = shaped,
            // beta60: decided by known shapes only, so the full-screen button doesn't pop in while the next one loads.
            wide = fullScreenable(view.wide, shaped, aspect),
            index = p.currentMediaItemIndex, queue = queue,
            repeat = p.repeatMode, shuffle = p.shuffleModeEnabled, speed = p.playbackParameters.speed,
            error = p.playerError?.let { e ->
                // beta32: a song (beta33: or video) from the cloud that can't be fetched says so, not "damaged".
                if (dev.nostafobic.qefto.cloud.CloudStreams.isCloud(p.currentMediaItem?.localConfiguration?.uri ?: p.currentMediaItem?.mediaId?.let(Uri::parse)) &&
                    e.errorCode in 2000..2999) "Couldn't reach your cloud. Check your connection; it tries again when you press play."
                else "This file can't be played here. It may be damaged or use an unsupported codec."
            }.orEmpty(),
            audioTracks = tracks(p, C.TRACK_TYPE_AUDIO), textTracks = tracks(p, C.TRACK_TYPE_TEXT),
            hasNext = p.hasNextMediaItem(), hasPrevious = p.hasPreviousMediaItem(),
            unseekable = unseekable(p),
            details = if (shaped || events == null || events.contains(Player.EVENT_TRACKS_CHANGED)) details(p, size) else view.details,
        )
        if (!video && uprightFull) uprightFull = false
        // beta21: each video plays in its own shape: wide ones sideways and full screen, upright ones upright.
        // beta38: only by its own size, not the one the last video left behind.
        // 2.0.1 part 3 (owner: "wide videos open upright first too"; N-319): a video opens on its upright page whatever
        // its shape; full screen is asked for (the button, a swipe up, turning the phone). Once in full screen, each next
        // video still takes its own shape there: a wide one sideways, any other upright.
        if (video && shaped && id != null && id != fitted && !pip && !growing) {
            fitted = id
            val sideways = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            // beta46: not with the rotate lock on; the player keeps the mode it's in.
            if (PlayerRotation.fitsVideo(rotationLocked)) when {
                sideways && aspect <= PlayerRotation.WIDE -> { uprightFull = true; lockOrientation(false) }
                uprightFull && aspect > PlayerRotation.WIDE -> { uprightFull = false; lockOrientation(true) }
            }
        }
        // beta32: a cloud song's cover comes from the song itself, once the player has read its tags.
        if (events != null && events.contains(Player.EVENT_MEDIA_METADATA_CHANGED) && dev.nostafobic.qefto.cloud.CloudStreams.isCloud(view.queue.getOrNull(view.index)?.uri))
            lifecycleScope.launch { loadArt() }
        if (video && p.isPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
                note("Fixed. You can jump anywhere in this video now.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                MediaEngine.cancel(jobId)
                throw e
            } catch (e: Exception) {
                // beta45: the reason is in the beta log (from MediaEngine, without paths or names); here a short line.
                QeftoLog.w("player", "Couldn't add an index: ${e.javaClass.simpleName}")
                note("Couldn't fix this video: ${userError(e).lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().take(160)}")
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
                val language = f.language?.takeIf { it != "und" && it.isNotBlank() }?.let { java.util.Locale.forLanguageTag(it).displayLanguage }
                val channels = when (f.channelCount) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> null }
                val label = listOfNotNull(f.label?.takeIf { it.isNotBlank() }, language, if (type == C.TRACK_TYPE_AUDIO) channels else null)
                    .distinct().joinToString(" · ").ifBlank { (if (type == C.TRACK_TYPE_AUDIO) "Audio " else "Subtitles ") + (out.size + 1) }
                out += TrackOption("$g:$t", label, group.isTrackSelected(t))
            }
        }
        return out
    }

    /** The moving clock, only while the screen is visible. */
    private fun tick(c: MediaController) = lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                clock.position = c.currentPosition
                clock.duration = c.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0) ?: 0
                clock.buffered = c.bufferedPosition
                delay(if (pip) 1_000 else if (c.isPlaying) 200 else 500)
            }
        }
    }

    private suspend fun loadArt() {
        val entry = view.queue.getOrNull(view.index) ?: return
        val audio = !view.video
        // beta72: a Safe song's details carry QEFTO's mark, not its cover; its own cover comes from its cloud preview.
        val cloud = dev.nostafobic.qefto.cloud.CloudStreams.isCloud(entry.uri)
        val embedded = if (cloud && !SafeMedia.isSafe(entry.uri.toString())) controller?.mediaMetadata?.artworkData else null
        val bitmap = withContext(Dispatchers.IO) {
            if (cloud) embedded?.let(PlayerArt::fromBytes) ?: runCatching { dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(this@PlayerActivity, entry.uri).coverFor(entry.uri) }.getOrNull()
            else PlayerArt.load(this@PlayerActivity, entry.uri, audio)
        }
        art = if (audio) bitmap?.asImageBitmap() else null
        tint = bitmap?.let(PlayerArt::tint)
    }

    private suspend fun thumbnail(entry: QueueEntry): ImageBitmap? = when {
        // beta43: cloud songs in the queue show their covers too.
        dev.nostafobic.qefto.cloud.CloudStreams.isCloud(entry.uri) -> dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(this, entry.uri).coverFor(entry.uri)?.asImageBitmap()
        // 2.0.1 part 3: a friend's broadcast: the hub's own small picture of it (never the video itself, read over the network).
        entry.uri.scheme == "https" || entry.uri.scheme == "http" -> hubThumb(entry.uri)?.let { withContext(Dispatchers.IO) { runCatching {
            (java.net.URL(it).openConnection() as java.net.HttpURLConnection).run {
                connectTimeout = 6_000; readTimeout = 8_000
                try { if (responseCode == 200) inputStream.use { s -> BitmapFactory.decodeStream(s) } else null } finally { disconnect() }
            }
        }.getOrNull()?.asImageBitmap() } }
        else -> Thumbnails.load(this, LibraryItem(entry.uri, entry.title, GrabFiles.mimeType(entry.title), 0, 0, ""))
    }

    private val actions = object : PlayerActions {
        private val c get() = controller
        override fun playPause() { c?.run { if (isPlaying) pause() else { if (playbackState == Player.STATE_ENDED) seekTo(0); play() } } }
        override fun seekTo(ms: Long) { c?.seekTo(ms); clock.position = ms }
        override fun skip(ms: Long) {
            val p = c ?: return
            val target = (p.currentPosition + ms).coerceIn(0, p.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE)
            p.seekTo(target); clock.position = target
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
                    runCatching { cloud.fetchToCache(streamed.second, streamed.first) }
                        .onSuccess { openElsewhere(this@PlayerActivity, GrabFiles.uriFor(this@PlayerActivity, it), streamed.second.name) }
                        .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) android.widget.Toast.makeText(this@PlayerActivity, e.message ?: "Couldn't download it.", android.widget.Toast.LENGTH_SHORT).show() }
                }
                else openElsewhere(this@PlayerActivity, uri, SafeMedia.title(item).orEmpty().ifBlank { GrabFiles.fileName(this@PlayerActivity, uri) })
            }
        })
        override fun minimize() {
            // Safe files never play outside the Safe: shrinking the player closes them instead.
            if (secure) { controller?.run { stop(); clearMediaItems() }; finish(); leave(R.anim.player_minimize); return }
            // beta89: the picture has landed on the floating box's place over the page; its last frame goes with it, so
            // the box shows it until the player draws there, and the window goes without an animation of its own.
            val picture = VideoHandoff.findPicture(window.decorView)
            if (picture == null || !view.video) { finish(); leave(R.anim.player_minimize); return }
            if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) leftFullScreenAt = android.os.SystemClock.uptimeMillis()
            VideoHandoff.capture(picture, 640) { still ->
                VideoHandoff.keep(still)
                MiniBox.handoff = android.os.SystemClock.uptimeMillis()
                MiniBox.incoming = false
                // 2.1.0 rc3 list, part 3 (owner's item 11: the box vanished): the box shows under the picture, in the same
                // place, for two frames before this window goes, so there's never a frame with neither.
                val frames = android.view.Choreographer.getInstance()
                frames.postFrameCallback { frames.postFrameCallback { if (!isFinishing) { finish(); leave(0) } } }
                QeftoLog.i("player", "Minimized into the box (shape ${"%.2f".format(java.util.Locale.ROOT, view.aspect)}, frame ${if (still != null) "kept" else "not read"})")
            }
        }
        override fun stop() {
            controller?.run { stop(); clearMediaItems() }
            finish()
            leave(R.anim.player_minimize)
        }
        override fun jump(index: Int) { c?.run { seekTo(index, 0); play() } }
        override fun cycleRepeat() { c?.run { repeatMode = (repeatMode + 1) % 3 } }
        override fun toggleShuffle() { c?.run { shuffleModeEnabled = !shuffleModeEnabled } }
        override fun setSpeed(speed: Float) { c?.setPlaybackSpeed(speed) }
        override fun setSleep(minutes: Int) = PlaybackService.setSleep(minutes)
        override fun pip() = enterPip()
        override fun close() = finish()
        // Part 3: a wide video turns sideways; any other fills the screen upright. Leaving goes back to the page.
        override fun fullscreen(on: Boolean) {
            val sideways = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            when {
                on && view.wide -> { uprightFull = false; lockOrientation(true) }
                on -> uprightFull = true
                else -> { uprightFull = false; if (sideways) lockOrientation(false) }
            }
        }
        override fun uprightFull() { uprightFull = true }
        override fun see(through: Boolean) { runCatching { setTranslucent(through) } }
        override fun frame(maxWidth: Int, done: (android.graphics.Bitmap?) -> Unit) {
            // rc23: ambient mode's copy of the frame showing (PixelCopy; null for a protected video or no picture yet).
            val picture = VideoHandoff.findPicture(window.decorView) ?: return done(null)
            VideoHandoff.capture(picture, maxWidth, done)
        }
        override fun setAmbient(on: Boolean) {
            playerPrefs.edit().putBoolean(AMBIENT, on).apply()
            view = view.copy(ambient = on)
        }
        override fun leaveLatency(): Int = playerPrefs.getInt(LEAVE_LATENCY, -1).takeIf { it > 0 } ?: FullscreenDrop.DEFAULT_LATENCY_MS
        override fun settled() {
            if (!growing) return
            growing = false
            see(false)
            // A moment for the page behind to be covered before the screen may turn sideways for a wide video.
            lifecycleScope.launch { delay(250); controller?.let { refresh(it, null) } }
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

    /**
     * One item for the player: [uri] called [name] (read from the phone when null), with its broadcast [subtitle] link if
     * any. Part 2: [group] marks which group of the page it was queued from ([LIBRARY], [PHONE]), kept with the item.
     */
    private fun mediaItem(uri: Uri, name: String?, subtitle: String? = null, group: String? = null): MediaItem {
        val title = name ?: if (uri.scheme == "https") uri.lastPathSegment.orEmpty() else GrabFiles.fileName(this, uri)
        return MediaItem.Builder().setUri(uri).setMediaId(uri.toString())
            .setSubtitleConfigurations(subtitle?.takeIf { it.isNotBlank() }?.let {
                listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(it)).setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                    .setLabel("Subtitles").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build())
            }.orEmpty() + listOfNotNull(if (secure) null else loadedBefore(title)))
            .setMediaMetadata(run {
                // beta72: a Safe file's name stays inside QEFTO; Android shows "From the Safe".
                if (secure) SafeMedia.metadata(this).also { SafeMedia.remember(uri.toString(), title) }
                else MediaMetadata.Builder().setTitle(title).apply { if (group != null) setExtras(Bundle().apply { putString(GROUP, group) }) }.build()
            }).build()
    }

    /**
     * 2.0.1 part 3: the page's other videos for the one playing, read again when it changes (the list stays up meanwhile,
     * so the page doesn't flash empty). Songs have no page.
     */
    private fun loadShelf() {
        val entry = view.queue.getOrNull(view.index) ?: return
        val key = "${entry.uri}#${view.index}#${view.queue.size}"
        if (key == shelfFor) return
        shelfFor = key
        shelfJob?.cancel()
        val queue = view.queue
        val index = view.index
        shelfJob = lifecycleScope.launch {
            val hidden = GrabStore.get(this@PlayerActivity).settings.value.showHidden
            val loaded = runCatching { PlayerShelf.load(this@PlayerActivity, queue, index, hidden) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; QeftoLog.w("player", "Couldn't list other videos: ${it.javaClass.simpleName}") }
                .getOrNull() ?: Shelf(ShelfSource.Queue, emptyList(), null, emptyList())
            shelf = loaded
            if (loaded.library) followLibrary(loaded)
        }
    }

    /**
     * Part 2 (owner's item 9, N-332): opened from the Library, the player plays what the page lists, in its order: the
     * Library's videos, then the phone's. Once, when the queue is still the Library's own: everything but the playing
     * video is put in that order around it (the playing one never stops).
     */
    private suspend fun followLibrary(page: Shelf) {
        val c = controller ?: return
        val ids = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).mediaId }
        if ((0 until c.mediaItemCount).any { groupOf(c.getMediaItemAt(it)) == PHONE }) return
        val wanted = withContext(Dispatchers.IO) {
            page.all.map { item -> val uri = item.uri(this@PlayerActivity); Triple(uri, item, if (item is ShelfItem.Saved) LIBRARY else PHONE) }
        }
        val wantedIds = wanted.map { it.first.toString() }
        if (wantedIds == ids) return
        val playing = c.currentMediaItemIndex
        val at = wantedIds.indexOf(ids.getOrNull(playing) ?: return).takeIf { it >= 0 } ?: return
        val items = withContext(Dispatchers.IO) { wanted.map { (uri, item, group) -> mediaItem(uri, item.name, group = group) } }
        val p = controller ?: return
        if (p.mediaItemCount != ids.size || p.currentMediaItemIndex != playing) return
        if (playing + 1 < p.mediaItemCount) p.removeMediaItems(playing + 1, p.mediaItemCount)
        if (playing > 0) p.removeMediaItems(0, playing)
        if (at > 0) p.addMediaItems(0, items.subList(0, at))
        if (at + 1 < items.size) p.addMediaItems(items.subList(at + 1, items.size))
    }

    /**
     * Part 3: a video tapped on the page plays here, upright. From the series: the series in order from it. From the
     * rest: its own series if it has one (the next episode follows), else the whole list from it (as Files' Videos).
     * A broadcast's or the queue's own videos are already in the player: it moves to that one.
     */
    private fun pick(section: ShelfSection, item: ShelfItem) {
        val c = controller ?: return
        if (item is ShelfItem.Queued) { c.seekTo(item.index, 0); c.play(); return }
        val page = shelf ?: return
        val all = page.all
        // Part 2: opened from the Library, the queue is the page's order: a tapped video plays from its place in it.
        if (page.library) {
            lifecycleScope.launch {
                val wanted = withContext(Dispatchers.IO) { all.map { it.uri(this@PlayerActivity) } }
                val p = controller ?: return@launch
                val id = wanted[all.indexOf(item).coerceAtLeast(0)].toString()
                val at = (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == id }
                if (at != null) { p.seekTo(at, 0); p.play(); return@launch }
                val items = withContext(Dispatchers.IO) { all.mapIndexed { i, it -> mediaItem(wanted[i], it.name, group = if (it is ShelfItem.Saved) LIBRARY else PHONE) } }
                p.setMediaItems(items, all.indexOf(item).coerceAtLeast(0), 0)
                p.prepare(); p.play()
            }
            return
        }
        val (list, start) = if (section.series) section.items to section.items.indexOf(item).coerceAtLeast(0)
            else PlayerShelf.queueFor(all, { it.name }, item)
        lifecycleScope.launch {
            // Phone addresses are made on the file system's thread (a long list takes a moment).
            val items = withContext(Dispatchers.IO) { list.map { mediaItem(it.uri(this@PlayerActivity), it.name) } }
            val p = controller ?: return@launch
            p.setMediaItems(items, start, 0)
            p.prepare(); p.play()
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
        val label = "${name.substringBeforeLast('.')} · file"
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
        // Part 3: the phone has been held upright since this started (a video turned sideways only counts after that).
        var upright = false
        val video = view.video
        orientationWatch = object : OrientationEventListener(this) {
            override fun onOrientationChanged(angle: Int) {
                if (angle == ORIENTATION_UNKNOWN) return
                val portrait = angle < 25 || angle > 335
                val landscape = angle in 65..115 || angle in 245..295
                if (fullscreen) {
                    if (landscape) sideways = true
                    if (sideways && portrait && autoRotate()) lockOrientation(false)
                } else if (video) {
                    // 2.1.0 rc3 list, part 3 (owner's item 21): a video's page stays upright, as YouTube's, and turned
                    // sideways the player goes full screen itself: Android turning the light page showed white around it.
                    if (portrait) upright = true
                    if (landscape && upright && autoRotate()) { upright = false; tilt++ }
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
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    /** Leaving the app while a video plays drops it into picture-in-picture (Android 11; 12+ enters on its own). */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && controller?.isPlaying == true && view.video) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }

    override fun onDestroy() {
        MiniBox.incoming = false
        runCatching { unregisterReceiver(pipReceiver) }
        orientationWatch?.disable()
        controller?.removeListener(listener)
        controller = null
        PlayerLink.release()
        super.onDestroy()
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_TRACKS_CHANGED)) chooseLoadedSubtitle(player)
            refresh(player, events)
        }
        // beta89: the picture has arrived on this screen's surface: the carried frame can go.
        override fun onRenderedFirstFrame() = VideoHandoff.drawn()
        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            view = view.copy(cue = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n"),
                // beta88: picture subtitles (PGS, VobSub, DVB) have no text; they're drawn where the file places them.
                cueImages = cueGroup.cues.mapNotNull { CueImage.of(it, view.aspect) })
        }
    }

    companion object {
        /** Plays [uris] in QEFTO's player, starting at [start]. */
        /** [subtitles]: for each item, a WebVTT link to show with it or "" (a friend's broadcast, N-44). */
        /** [library]: part 2: the Library's videos (the page then lists the Library and the phone, and plays them so). */
        fun open(context: Context, uris: List<Uri>, names: List<String>, start: Int = 0, secure: Boolean = false, subtitles: List<String> = emptyList(),
            library: Boolean = false) {
            val intent = Intent(context, PlayerActivity::class.java)
                .putParcelableArrayListExtra("uris", ArrayList(uris))
                .putStringArrayListExtra("names", ArrayList(names))
                .putStringArrayListExtra("subtitles", ArrayList(subtitles))
                .putExtra("start", start)
                .putExtra("secure", secure)
                .putExtra(LIBRARY, library)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // beta97: another app's files (Open with QEFTO) are lent to the player too, which only happens through the
            // intent's own Uris, not its extras.
            uris.filter { it.scheme == "content" }.takeIf { it.isNotEmpty() }?.let { lent ->
                intent.clipData = android.content.ClipData.newRawUri("", lent.first()).apply { lent.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
            }
            if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent, rise(context))
        }

        /** Opens the player for what's already playing (from the mini player), rising out of it (beta21). */
        fun expand(context: Context) {
            context.startActivity(Intent(context, PlayerActivity::class.java), rise(context))
        }

        /**
         * beta47: opens the player growing out of the floating mini player at [from] (window pixels), onto its upright page
         * (2.0.1 part 3). [aspect]: the video's shape (rc31; kept with the intent, no longer used to open in full screen).
         */
        fun expand(context: Context, from: androidx.compose.ui.geometry.Rect, aspect: Float = 0f) {
            // beta89: no window animation: the player's first frame is the box itself, and it grows from there over the page.
            val intent = Intent(context, PlayerActivity::class.java).putExtra(FROM_MINI, floatArrayOf(from.left, from.top, from.right, from.bottom))
                .putExtra(ASPECT, aspect)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            context.startActivity(intent)
        }

        internal const val FROM_MINI = "fromMini"
        /** Part 2: where a queued item came from, kept in its metadata's extras ([GROUP]): the Library, or the phone after it. */
        internal const val GROUP = "qefto.group"
        internal const val LIBRARY = "library"
        internal const val PHONE = "phone"

        /** Part 2: the group [item] was queued from, or "". */
        internal fun groupOf(item: MediaItem): String = item.mediaMetadata.extras?.getString(GROUP).orEmpty()
        /** rc31: the floating box's video shape (width over height), with [FROM_MINI]. */
        internal const val ASPECT = "aspect"
        private const val PIP_ACTION = "dev.nostafobic.qefto.PIP"
        private const val PIP_WHAT = "what"
        internal const val PIP_PREVIOUS = 1
        internal const val PIP_PLAY_PAUSE = 2
        internal const val PIP_NEXT = 3

        private fun rise(context: Context): Bundle? =
            runCatching { android.app.ActivityOptions.makeCustomAnimation(context, R.anim.player_open, R.anim.player_stay).toBundle() }.getOrNull()

        /** True while the player shows a file from the Safe, so the Safe doesn't lock (and delete it) underneath. */
        @Volatile var secureShowing = false
            private set
    }
}

/** Large cover art for the player, and the colour its light is tinted with. */
internal object PlayerArt {
    private const val COVER_PX = 1024

    /** Songs: the embedded cover, then QEFTO's companion, then Android's thumbnail. Videos: a small frame, for the tint. */
    fun load(context: Context, uri: Uri, audio: Boolean): Bitmap? = runCatching {
        if (audio) {
            retrieve(context, uri) { it.embeddedPicture }?.let { decode(it) }
                ?: Artwork.companion(context, uri.toString()).takeIf { it.isFile }?.let { decode(it.readBytes()) }
                ?: runCatching { context.contentResolver.loadThumbnail(uri, Size(COVER_PX, COVER_PX), null) }.getOrNull()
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
        return if (id != null && id == tracksFor && !tracks.isEmpty)
            shaped || tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
        else shaped || named
    }

    /** Whether [size] is [id]'s own picture size. */
    fun sizeKnown(id: String?, size: androidx.media3.common.VideoSize) = id != null && id == sizeFor && size.width > 0
}

/** 2.0.1 part 3: a broadcast file's picture on its hub (`…/file/<id>` → `…/thumb/<id>`, as [dev.nostafobic.qefto.watch.WatchClient] names them); null for any other address. */
internal fun hubThumb(file: Uri): String? {
    val text = file.toString()
    val at = text.lastIndexOf("/file/").takeIf { it >= 0 } ?: return null
    return text.substring(0, at) + "/thumb/" + text.substring(at + "/file/".length)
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
    /** Whether turning the phone may switch between upright and full screen. */
    fun followsPhone(rotationLocked: Boolean) = !rotationLocked
}

private const val ROTATION_LOCKED = "rotationLocked"
/** rc23: ambient mode on (the default, as YouTube) or off. */
private const val AMBIENT = "ambient"
/** rc35: the learned time from leaving full screen to the page showing (ms), [FullscreenDrop.learn]. */
private const val LEAVE_LATENCY = "leaveLatency"

/**
 * beta89: the pop-up window's buttons, left to right: Previous (when there's an item before), Play or Pause, Next (when
 * there's one after), as (icon, name, what).
 */
internal fun pipKeys(hasPrevious: Boolean, playing: Boolean, hasNext: Boolean): List<Triple<Int, String, Int>> = listOfNotNull(
    if (hasPrevious) Triple(R.drawable.ic_skip_prev, "Previous", PlayerActivity.PIP_PREVIOUS) else null,
    if (playing) Triple(R.drawable.ic_pause, "Pause", PlayerActivity.PIP_PLAY_PAUSE) else Triple(R.drawable.ic_play, "Play", PlayerActivity.PIP_PLAY_PAUSE),
    if (hasNext) Triple(R.drawable.ic_skip_next, "Next", PlayerActivity.PIP_NEXT) else null,
)

