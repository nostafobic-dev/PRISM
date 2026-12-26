package dev.nostafobic.qefto.watch

import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.told
import android.media.AudioManager
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import dev.nostafobic.qefto.CastDoor
import dev.nostafobic.qefto.CastGuestClient
import dev.nostafobic.qefto.PasswordSheet
import dev.nostafobic.qefto.PhoneSend
import dev.nostafobic.qefto.Sharing
import dev.nostafobic.qefto.senderName
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import dev.nostafobic.qefto.PlayerLink
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.MediaProgress
import dev.nostafobic.qefto.design.Note
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.nostafobic.qefto.GrabStore
import dev.nostafobic.qefto.PlayerActivity
import dev.nostafobic.qefto.R
import dev.nostafobic.qefto.NoVideoFound
import dev.nostafobic.qefto.OrderButton
import dev.nostafobic.qefto.VideoFinder
import dev.nostafobic.qefto.VideoSort
import dev.nostafobic.qefto.VideoTile
import dev.nostafobic.qefto.found
import dev.nostafobic.qefto.mediaClock
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.MinTouch
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoSystemBars
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Where the viewer is: joining through this phone's hub connection, watching, or done. */
private sealed interface Step {
    data object Joining : Step
    /** [at] is when [state] arrived (elapsed time), so a watch party's position can be carried forward. */
    data class Watching(val client: WatchClient, val state: JSONObject, val at: Long = SystemClock.elapsedRealtime()) : Step
    /** 2.1.1 (N-404): it asks for a password; [error]: why the last one didn't do. */
    data class Locked(val client: WatchClient, val title: String, val who: String, val error: String = "", val busy: Boolean = false) : Step
    data class Ended(val title: String, val message: String, val retry: Boolean = false) : Step
}

/**
 * Watch a broadcast on this hub inside QEFTO (N-44; 2.1.1, N-404: any device's, there where it runs, [CastGuestClient]): its files play in QEFTO's player, a live screen with the phone's
 * hardware decoder. beta69 (owner): only through this phone's connection to the hub (Hub › Connect), with no links or
 * codes; and a watch party follows the host live, with no controls but a LIVE mark, the time, full screen and leave.
 */
class WatchActivity : ComponentActivity() {
    /** beta89: where each touch lands, so a dialog or menu it opens grows from there ([dev.nostafobic.qefto.design.TapOrigin]). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) dev.nostafobic.qefto.design.TapOrigin.down(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    private var client: WatchClient? = null
    @Volatile private var onScreen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // rc31 (N-304): full screen and back cut to the new side, as the player does, instead of Android's turning picture.
        window.attributes = window.attributes.apply { rotationAnimation = android.view.WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT }
        volumeControlStream = AudioManager.STREAM_MUSIC
        WatchTrust.install()
        val id = intent.getStringExtra(BROADCAST).orEmpty()
        val store = GrabStore.get(this)
        setContent { dev.nostafobic.qefto.AppLockGate {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                QeftoSystemBars()
                Viewer(id) { client = it }
            }
        } }
    }

    override fun onResume() { super.onResume(); onScreen = true }
    override fun onPause() { onScreen = false; super.onPause() }

    override fun onDestroy() {
        // Tell the host this viewer left, even as the screen closes.
        client?.let { c -> @Suppress("OPT_IN_USAGE") GlobalScope.launch(NonCancellable) { c.leave() } }
        super.onDestroy()
    }

    /** A watch party began while a file played in QEFTO's player: that stops, and this screen comes back to follow the host. */
    private fun partyStarted() {
        if (onScreen) return
        PlayerLink.acquire(this) { controller -> controller.pause(); PlayerLink.release() }
        startActivity(Intent(this, WatchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }

    @Composable
    private fun Viewer(id: String, watching: (WatchClient?) -> Unit) {
        var step by remember { mutableStateOf<Step>(Step.Joining) }
        var attempt by remember { mutableIntStateOf(0) }
        /** Whose broadcast it is. */
        var who by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        LaunchedEffect(attempt) {
            step = Step.Joining
            val room = Sharing.room.value
            // The hub's phone watches the others' itself; its own authority is the one that vouches for them.
            val hub = (PhoneSend.state.value as? PhoneSend.State.Connected)?.link?.watch
                ?: dev.nostafobic.qefto.HubService.current.value?.here()
            if (room == null || hub == null || id.isBlank()) {
                step = Step.Ended(tr("Not connected"), tr("Connect to the hub in Hub › Connect, then open Broadcast › Watch.")); return@LaunchedEffect
            }
            // Opened from a notice, the list may not be here yet.
            val cast = withTimeoutOrNull(5_000) { Sharing.casts.first { all -> all.any { it.id == id } }.first { it.id == id } }
            if (cast == null) { step = Step.Ended(tr("Broadcast over"), tr("The host stopped this broadcast.")); return@LaunchedEffect }
            who = senderName(cast.by, cast.byName)
            step = runCatching {
                val c = WatchClient(CastGuestClient.way(cast, hub, room::ticket))
                try { Step.Watching(c, CastGuestClient.join(c)) }
                catch (e: WatchException) { if (e.status != CastDoor.LOCKED) throw e; Step.Locked(c, cast.title.ifBlank { tr("Broadcast") }, who) }
            }.getOrElse(::ended)
        }
        fun unlock(at: Step.Locked, word: String) {
            step = at.copy(error = "", busy = true)
            scope.launch {
                step = try {
                    // 2.2.1 (409): its password was taken away meanwhile, so there's nothing to prove.
                    try { CastGuestClient.prove(at.client, watchName(context), word) } catch (e: WatchException) { if (e.status != 409) throw e }
                    Step.Watching(at.client, CastGuestClient.join(at.client))
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                    if (e is WatchException && e.status in setOf(CastDoor.LOCKED, 429)) at.copy(error = told(e.message.orEmpty()), busy = false) else ended(e)
                }
            }
        }
        val current = step
        LaunchedEffect(current) { watching((current as? Step.Watching)?.client) }
        // While watching, follow the host: new files, a watch party starting or moving, the screen, the end.
        if (current is Step.Watching) LaunchedEffect(current.client) {
            var misses = 0
            while (true) {
                val now = (step as? Step.Watching)?.state
                val party = now?.optJSONObject("party")
                delay(if (party != null) 1_000 else 4_000)
                val next = runCatching { current.client.state(party?.optString("item").orEmpty()) }
                next.onSuccess { fresh ->
                    misses = 0
                    if ((step as? Step.Watching)?.client !== current.client) return@LaunchedEffect
                    if (party == null && fresh.optJSONObject("party") != null) partyStarted()
                    step = Step.Watching(current.client, fresh)
                }
                next.onFailure { e -> if (e is WatchException && e.status in setOf(401, 403, 404, 410)) { step = ended(e); return@LaunchedEffect }
                    // N-404: that phone doesn't answer: it may be somewhere else on the network now, or gone.
                    if (++misses >= 3 && current.client.link.base != (PhoneSend.state.value as? PhoneSend.State.Connected)?.link?.base) {
                        val cast = Sharing.casts.value.firstOrNull { it.id == id }
                        if (cast == null) { step = Step.Ended(tr("Broadcast over"), tr("The host stopped this broadcast.")); return@LaunchedEffect }
                        if (cast.address.isNotEmpty() && "https://" + cast.address != current.client.link.base) { attempt++; return@LaunchedEffect }
                    }
                }
            }
        }
        val shown = step
        when {
            shown is Step.Watching && shown.state.optJSONObject("screen") != null -> LiveScreen(shown.client) { step = Step.Ended(tr("Screen sharing ended"), told(it)) }
            shown is Step.Watching && shown.state.optJSONObject("party") != null -> PartyScreen(shown) { finish() }
            // 376: joining gives way to the files, and they to how it ended, under the page's own title.
            else -> Page(onClose = { finish() }) { ViewSwitch(shown, label = "Broadcast", key = { it::class }) { shown ->
                when (shown) {
                    Step.Joining -> Scrolling { GlassPanel { QeftoText(tr("Joining the broadcast…"), style = Qefto.type.headline); GlassProgress(null) } }
                    is Step.Ended -> Scrolling { EmptyState(R.drawable.ic_cast, shown.title, shown.message) {
                        if (shown.retry) GlassButton(tr("Try again"), { attempt++ }, kind = ButtonKind.Primary)
                        else GlassButton(tr("Close"), { finish() }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
                    } }
                    is Step.Locked -> Scrolling { GlassPanel { QeftoText(shown.title, style = Qefto.type.headline); Note(tr("{} asks for a password.", shown.who)) } }
                    is Step.Watching -> Files(shown, who)
                }
            } }
        }
        if (shown is Step.Locked) PasswordSheet(shown.title, shown.who, shown.error, shown.busy, close = { finish() }) { unlock(shown, it) }
    }

    private fun ended(e: Throwable): Step = when ((e as? WatchException)?.status) {
        401 -> Step.Ended(tr("Not connected"), tr("This phone isn't connected to the hub any more. Connect again in Hub › Connect."))
        403 -> Step.Ended(tr("You were removed"), told(e.message ?: msg("The host removed you from this broadcast.")))
        404, 410 -> Step.Ended(tr("Broadcast over"), tr("The host stopped this broadcast."))
        409 -> Step.Ended(tr("Broadcast full"), told(e.message ?: msg("This broadcast is full. Try again later.")), retry = true)
        else -> Step.Ended(tr("Can't reach that device"), told(PhoneSend.friendly(e)), retry = true)
    }

    /** The page's title stays; what's under it scrolls on its own, as the files are a grid that draws only what's on show. */
    @Composable
    private fun Page(onClose: () -> Unit, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxSize().background(QeftoColors.Background).statusBarsPadding()) {
            Row(Modifier.padding(start = QeftoSpace.l, end = QeftoSpace.l, top = QeftoSpace.l), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                GlassIconButton(R.drawable.ic_close, tr("Close"), onClose)
                QeftoText(tr("Broadcast"), style = Qefto.type.title)
            }
            Box(Modifier.weight(1f)) { content() }
        }
    }

    @Composable
    private fun Scrolling(content: @Composable () -> Unit) {
        // 2.1.0 part 4 (item 4): soft edges under the title and above the navigation bar.
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().softEdges(scroll).verticalScroll(scroll).navigationBarsPadding().padding(QeftoSpace.l)) { content() }
    }

    /** The broadcast's files; tapping one plays it, and the rest, in QEFTO's player. */
    @Composable
    private fun Files(step: Step.Watching, who: String) {
        val context = LocalContext.current
        val items = remember(step.state) { step.state.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty() }
        // What plays next follows the list as it's shown, searched and sorted, as in the browser.
        WatchFiles(step.state.optString("title"), who, items, thumb = { loadThumb(step.client, it) }) { items, i ->
            PlayerActivity.open(context, items.map { Uri.parse(step.client.file(it.optString("id"))) }, items.map { it.optString("name") }, i,
                subtitles = items.map { if (it.optBoolean("subtitles")) step.client.sub(it.optString("id")) else "" },
                wide = items[i].let { if (it.has("wide") && !it.isNull("wide")) it.optBoolean("wide") else null })
        }
    }

    /**
     * The watch party (beta69, owner: "fix the app watch party so it follows the host, and remove every control from the
     * watch party player... as it's playing live, just a live logo at the top right corner... keep the seek bar so the
     * user can see the time"). The host's file plays where the host is: a jump moves everyone, small drifts are caught
     * up by playing 5 % faster or slower, pause pauses everyone. Nothing here changes playback: the time bar only shows
     * where it is. Leave and full screen fade with a tap, like any player; LIVE stays.
     */
    @Composable
    private fun PartyScreen(step: Step.Watching, leave: () -> Unit) {
        val context = LocalContext.current
        val party = step.state.optJSONObject("party") ?: return
        val itemId = party.optString("item")
        val item = remember(step.state, itemId) {
            step.state.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optString("id") == itemId } }
        }
        val latest by rememberUpdatedState(step)
        val player = remember { ExoPlayer.Builder(context).setLoadControl(dev.nostafobic.qefto.PlayerBuffer.of(context)).build() }
        DisposableEffect(player) { onDispose { player.release() } }
        var aspect by remember { mutableFloatStateOf(16f / 9) }
        var position by remember { mutableLongStateOf(0L) }
        var duration by remember { mutableLongStateOf(item?.optLong("durationMs") ?: 0L) }
        var chrome by remember { mutableStateOf(true) }
        var full by rememberSaveable { mutableStateOf(false) }
        DisposableEffect(Unit) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val listener = object : Player.Listener {
                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        fun target(s: Step.Watching): Long {
            val p = s.state.optJSONObject("party") ?: return 0
            return p.optLong("positionMs") + if (p.optBoolean("playing")) SystemClock.elapsedRealtime() - s.at else 0
        }
        // The host's file, joined where the host is.
        LaunchedEffect(itemId) {
            val id = itemId.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
            val subtitles = if (item?.optBoolean("subtitles") == true) listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(step.client.sub(id)))
                .setMimeType(MimeTypes.TEXT_VTT).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()) else emptyList()
            player.setMediaItem(MediaItem.Builder().setUri(step.client.file(id)).setSubtitleConfigurations(subtitles).build(), target(latest))
            player.prepare()
        }
        // Follow the host four times a second.
        LaunchedEffect(player) {
            while (true) {
                val s = latest
                val p = s.state.optJSONObject("party")
                if (p != null && p.optString("item") == itemId) {
                    val playing = p.optBoolean("playing")
                    player.playWhenReady = playing
                    if (player.playbackState == Player.STATE_READY) {
                        val drift = player.currentPosition - target(s)
                        when {
                            kotlin.math.abs(drift) > (if (playing) 1_500 else 400) -> { player.seekTo(target(s)); player.setPlaybackSpeed(1f) }
                            playing && kotlin.math.abs(drift) > 250 -> player.setPlaybackSpeed(if (drift > 0) 0.95f else 1.05f)
                            else -> player.setPlaybackSpeed(1f)
                        }
                    }
                }
                position = player.currentPosition.coerceAtLeast(0)
                player.duration.takeIf { it > 0 }?.let { duration = it }
                delay(250)
            }
        }
        LaunchedEffect(chrome) { if (chrome) { delay(3_500); chrome = false } }
        LaunchedEffect(full) {
            requestedOrientation = if (full) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val bars = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            if (full) bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()) else bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        BackHandler(full) { full = false }
        PartyChrome(
            title = item?.optString("name").orEmpty().ifBlank { tr("Watch party") },
            playing = party.optBoolean("playing"), position = { position }, duration = { duration },
            chrome = chrome, full = full, onTap = { chrome = !chrome }, onLeave = leave, onFull = { full = !full },
        ) { modifier ->
            AndroidView(factory = { ctx -> TextureView(ctx).also { player.setVideoTextureView(it) } }, modifier = modifier.aspectRatio(aspect.coerceIn(0.3f, 3f)))
        }
    }

    /** A live screen, full width on black, decoded on this phone. */
    @Composable
    private fun LiveScreen(client: WatchClient, ended: (String) -> Unit) {
        var aspect by remember { mutableFloatStateOf(16f / 9) }
        LaunchedEffect(Unit) { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(factory = { ctx ->
                SurfaceView(ctx).apply {
                    var decoder: LiveDecoder? = null
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(h: SurfaceHolder) {
                            decoder = LiveDecoder(client.live(), h.surface, { w, hgt -> post { aspect = w.toFloat() / hgt } },
                                { reason -> post { ended(reason) } }).also { it.start() }
                        }
                        override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                        override fun surfaceDestroyed(h: SurfaceHolder) { decoder?.stop(); decoder = null }
                    })
                }
            }, modifier = Modifier.fillMaxWidth().aspectRatio(aspect.coerceIn(0.3f, 3f)))
            // beta69: LIVE at the top right, as in the watch party.
            Row(Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(QeftoSpace.l), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(R.drawable.ic_close, tr("Stop watching"), { finish() }, tint = Color.White)
                Box(Modifier.weight(1f))
                dev.nostafobic.qefto.design.LiveBadge(onVideo = true)
            }
        }
    }

    private suspend fun loadThumb(client: WatchClient, item: String): Bitmap? = client.picture(item)?.let { jpeg ->
        withContext(Dispatchers.IO) { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) }
    }

    companion object {
        private const val BROADCAST = "broadcast"
        /** Watches broadcast [id] on the hub this phone joined. */
        fun open(context: Context, id: String) = context.startActivity(intent(context, id))
        /** beta91: also what the "… is live" notification opens. */
        fun intent(context: Context, id: String): Intent =
            Intent(context, WatchActivity::class.java).putExtra(BROADCAST, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

private fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return num(if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60))
}

/**
 * What a watch party shows over its [picture] (beta69): LIVE at the top right (always), leave at the top left, the
 * file's name, the time and a time bar that only shows where the party is, and full screen. Leave and full screen fade
 * after a moment and come back with a tap. "Paused by the host" when the host pauses.
 */
@Composable
internal fun PartyChrome(
    title: String, playing: Boolean, position: () -> Long, duration: () -> Long, chrome: Boolean, full: Boolean,
    onTap: () -> Unit, onLeave: () -> Unit, onFull: () -> Unit, picture: @Composable (Modifier) -> Unit,
) {
    val fade by androidx.compose.animation.core.animateFloatAsState(if (chrome) 1f else 0f, tween(260), label = "Party chrome")
    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { onTap() } }, contentAlignment = Alignment.Center) {
        picture(Modifier.fillMaxWidth())
        if (!playing) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            QeftoIcon(R.drawable.ic_pause, null, size = 36.dp, tint = Color.White)
            QeftoText(tr("Paused by the host"), style = Qefto.type.label, color = Color.White)
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(QeftoSpace.l), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.graphicsLayer { alpha = fade }) { GlassIconButton(R.drawable.ic_close, tr("Leave the watch party"), { if (fade > 0.1f) onLeave() }, tint = Color.White) }
            Box(Modifier.weight(1f))
            dev.nostafobic.qefto.design.LiveBadge(onVideo = true)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(QeftoSpace.l),
            verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                QeftoText(title, Modifier.weight(1f), style = Qefto.type.headline, color = Color.White, maxLines = 1)
                QeftoText("${clock(position())} / ${clock(duration())}", style = Qefto.type.label, color = Color.White.copy(alpha = 0.85f))
                Box(Modifier.padding(start = QeftoSpace.s).graphicsLayer { alpha = fade }) {
                    GlassIconButton(if (full) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen, if (full) tr("Exit full screen") else tr("Full screen"),
                        { if (fade > 0.1f) onFull() }, tint = Color.White)
                }
            }
            // The time, never a control: it shows where the party is.
            MediaProgress(position, duration, Modifier.semantics { contentDescription = tr("{} of {}", clock(position()), clock(duration())) })
        }
    }
}

/**
 * What a broadcast has to play: [items] as the hub tells them, their pictures from [thumb]; [play] opens one, by its place
 * in the list as it's shown. 2.1.1 (N-402): a search by name and an order, as on the host's list.
 */
@Composable
internal fun WatchFiles(title: String, who: String, items: List<JSONObject>, thumb: suspend (String) -> Bitmap?, play: (List<JSONObject>, Int) -> Unit) {
    val state = rememberLazyGridState()
    var words by rememberSaveable { mutableStateOf("") }
    var sorted by rememberSaveable { mutableStateOf(VideoSort.Added.name) }
    val sort = VideoSort.of(sorted)
    val shown = remember(items, words, sorted) { items.found(words, sort, { it.optString("name") }, { it.optString("folder") }, { it.optLong("size") }, { it.optLong("durationMs") }) }
    val below = QeftoSpace.l + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize().imePadding().softEdges(state), state,
        // With the order button there's room under the last row, so it never stands on a video's name.
        contentPadding = PaddingValues(start = QeftoSpace.l, end = QeftoSpace.l, top = QeftoSpace.l, bottom = below + if (items.size > 1) MinTouch + QeftoSpace.m else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                QeftoText(title.ifBlank { tr("Broadcast") }, style = Qefto.type.largeTitle)
                Note(if (items.size == 1) tr("1 video from {}", who) else tr("{} videos from {}", items.size, who))
            }
        }
        if (items.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
            EmptyState(R.drawable.ic_play, tr("Nothing to play yet"), tr("Files the host adds appear here."))
        }
        else item(key = "find", span = { GridItemSpan(maxLineSpan) }) { VideoFinder(words) { words = it } }
        if (items.isNotEmpty() && shown.isEmpty()) item(key = "nothing", span = { GridItemSpan(maxLineSpan) }) { NoVideoFound(words) }
        // One the host adds or takes out: the others move up or make room.
        itemsIndexed(shown, key = { i, item -> item.optString("id").ifBlank { "$i" } }) { i, item -> FileCard(item, Modifier.animateItem(), thumb) { play(shown, i) } }
    }
    if (items.size > 1) OrderButton(sort, Modifier.align(Alignment.BottomStart).padding(start = QeftoSpace.l, bottom = below)) { sorted = it.name }
    }
}

@Composable
private fun FileCard(item: JSONObject, modifier: Modifier, load: suspend (String) -> Bitmap?, play: () -> Unit) {
    val id = item.optString("id")
    val thumb by produceState<ImageBitmap?>(null, id) { value = load(id)?.asImageBitmap() }
    val audio = item.optBoolean("audio") || item.optString("mime").startsWith("audio/")
    val ms = item.optLong("durationMs")
    VideoTile(item.optString("name").let { it.substringBeforeLast('.').ifBlank { it } },
        listOfNotNull(item.optString("folder").takeIf { it.isNotBlank() }, item.optLong("size").takeIf { it > 0 }?.let { num(Formatter.formatShortFileSize(LocalContext.current, it)) },
            if (item.optBoolean("subtitles")) tr("Subtitles") else null)
            .joinToString(" · ").ifBlank { if (audio) tr("Audio") else tr("Video") },
        thumb, modifier, corner = if (ms > 0) mediaClock(ms) else null, icon = if (audio) R.drawable.ic_music else R.drawable.ic_video, onClick = play, onHold = null)
}
