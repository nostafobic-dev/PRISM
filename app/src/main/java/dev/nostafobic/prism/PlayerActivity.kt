package dev.nostafobic.prism

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import com.google.common.util.concurrent.MoreExecutors
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChoiceChip
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.GlassSlider
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.StatusDot
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismField
import dev.nostafobic.prism.design.rememberGlassQuality
import kotlinx.coroutines.delay

/** PRISM's own player for saved files. Audio keeps playing in the background; video can float in PiP. */
class PlayerActivity : ComponentActivity() {
    private var controller by mutableStateOf<MediaController?>(null)
    private var pip by mutableStateOf(false)
    private var hasVideo by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val uris = IntentCompat.getParcelableArrayListExtra(intent, "uris", Uri::class.java).orEmpty()
        val names = intent.getStringArrayListExtra("names").orEmpty()
        val start = intent.getIntExtra("start", 0)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            if (savedInstanceState == null && uris.isNotEmpty()) {
                c.setMediaItems(uris.mapIndexed { i, uri ->
                    MediaItem.Builder().setUri(uri).setMediaId(uri.toString())
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(names.getOrNull(i) ?: GrabFiles.fileName(this, uri)).build()).build()
                }, start.coerceIn(0, uris.size - 1), 0)
                c.prepare(); c.play()
            }
        }, MoreExecutors.directExecutor())
        val store = GrabStore.get(this)
        setContent {
            val prefs by store.settings.collectAsState()
            PrismTheme(spectrum = prefs.rgb, glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur))) {
                Box(Modifier.fillMaxSize().prismField(prefs.rgb)) {
                    controller?.let { PlayerScreen(it, pip, ::enterPip, { hasVideo = it }, ::finish) }
                }
            }
        }
    }

    private fun enterPip() {
        if (!hasVideo) return
        val size = controller?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0) Rational(size.width, size.height).let {
            if (it.toFloat() > 2.39f) Rational(239, 100) else if (it.toFloat() < 0.42f) Rational(42, 100) else it
        } else Rational(16, 9)
        runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build()) }
    }

    /** Leaving the app while a video plays drops it into picture-in-picture. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (controller?.isPlaying == true && hasVideo) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }

    override fun onDestroy() {
        controller?.release()
        super.onDestroy()
    }

    companion object {
        /** Plays [uris] in PRISM's player, starting at [start]. */
        fun open(context: Context, uris: List<Uri>, names: List<String>, start: Int = 0) {
            context.startActivity(Intent(context, PlayerActivity::class.java)
                .putParcelableArrayListExtra("uris", ArrayList(uris))
                .putStringArrayListExtra("names", ArrayList(names))
                .putExtra("start", start)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerScreen(player: MediaController, pip: Boolean, enterPip: () -> Unit, reportVideo: (Boolean) -> Unit, close: () -> Unit) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(player.isPlaying) }
    var index by remember { mutableIntStateOf(player.currentMediaItemIndex) }
    var video by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var repeat by remember { mutableIntStateOf(player.repeatMode) }
    var shuffle by remember { mutableStateOf(player.shuffleModeEnabled) }
    var speed by remember { mutableFloatStateOf(player.playbackParameters.speed) }
    var error by remember { mutableStateOf("") }
    val sleep by PlaybackService.sleep.collectAsState()
    LaunchedEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                playing = p.isPlaying; index = p.currentMediaItemIndex
                video = p.videoSize.width > 0 || (p.currentTracks.groups.any { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO && it.isSelected })
                reportVideo(video)
                repeat = p.repeatMode; shuffle = p.shuffleModeEnabled; speed = p.playbackParameters.speed
                error = p.playerError?.let { "This file can't be played here. It may be damaged or use an unsupported codec." }.orEmpty()
            }
        }
        player.addListener(listener)
        while (true) {
            position = player.currentPosition; duration = player.duration.coerceAtLeast(0)
            delay(if (pip) 1000 else 250)
        }
    }
    if (pip) {
        PlayerSurface(player, Modifier.fillMaxSize().background(Color.Black), surfaceType = SURFACE_TYPE_SURFACE_VIEW)
        return
    }
    val title = player.mediaMetadata.title?.toString().orEmpty()
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(PrismSpace.l),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            GlassIconButton(R.drawable.ic_chevron_back, "Close player", close)
            PrismText(title.ifBlank { "Player" }, Modifier.weight(1f), style = Prism.type.headline, maxLines = 2)
            if (video) GlassIconButton(R.drawable.ic_image, "Picture in picture", enterPip)
        }
        Box(Modifier.fillMaxWidth().aspectRatio(if (video) 16f / 9 else 1.6f).glass(RoundedCornerShape(26.dp), GlassStyle.Tinted),
            contentAlignment = Alignment.Center) {
            if (video) PlayerSurface(player, Modifier.fillMaxSize(), surfaceType = SURFACE_TYPE_SURFACE_VIEW)
            else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                PrismIcon(R.drawable.ic_music, null, size = 56.dp, tint = PrismColors.Silver)
                Note("Keeps playing when you leave PRISM")
            }
        }
        if (error.isNotBlank()) Note(error, PrismColors.Fault)
        GlassPanel {
            val shown = dragging?.let { (it * duration).toLong() } ?: position
            GlassSlider(if (duration > 0) (dragging ?: (position.toFloat() / duration)).coerceIn(0f, 1f) else 0f, { dragging = it }, "Position")
            LaunchedEffect(dragging) {
                val target = dragging ?: return@LaunchedEffect
                delay(250)
                if (dragging == target) { player.seekTo((target * duration).toLong()); dragging = null }
            }
            Row { PrismText(clock(shown), style = Prism.type.caption, color = PrismColors.Muted); Box(Modifier.weight(1f)); PrismText(clock(duration), style = Prism.type.caption, color = PrismColors.Muted) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                GlassButton("⏮︎", { player.seekToPrevious() }, kind = ButtonKind.Quiet)
                GlassButton("−10", { player.seekBack() }, kind = ButtonKind.Quiet)
                GlassButton(if (playing) "Pause" else "Play", { if (playing) player.pause() else player.play() }, kind = ButtonKind.Primary,
                    icon = if (playing) null else R.drawable.ic_play)
                GlassButton("+10", { player.seekForward() }, kind = ButtonKind.Quiet)
                GlassButton("⏭︎", { player.seekToNext() }, kind = ButtonKind.Quiet)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                GlassChoiceChip(when (repeat) { Player.REPEAT_MODE_ONE -> "Repeat one"; Player.REPEAT_MODE_ALL -> "Repeat all"; else -> "Repeat off" },
                    repeat != Player.REPEAT_MODE_OFF, { player.repeatMode = (repeat + 1) % 3 })
                GlassChoiceChip("Shuffle", shuffle, { player.shuffleModeEnabled = !shuffle })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                GlassSelect("Speed", speed.toString(), listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).map { it.toString() to "${it}×" },
                    { player.setPlaybackSpeed(it.toFloat()) }, Modifier.weight(1f))
                GlassSelect("Sleep timer", when { sleep.endOfItem -> "-1"; sleep.until > 0 -> "on"; else -> "0" },
                    listOf("0" to "Off", "15" to "15 min", "30" to "30 min", "45" to "45 min", "60" to "60 min", "-1" to "End of item") +
                        (if (sleep.until > 0) listOf("on" to "Until ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(sleep.until)}") else emptyList()),
                    { if (it != "on") PlaybackService.setSleep(it.toInt()) }, Modifier.weight(1f))
            }
        }
        if (player.mediaItemCount > 1) GlassPanel {
            SectionTitle("Up next", "${player.mediaItemCount} items")
            (0 until player.mediaItemCount).forEach { i ->
                val item = player.getMediaItemAt(i)
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { player.seekTo(i, 0); player.play() }.padding(vertical = PrismSpace.xs),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    if (i == index) StatusDot(PrismColors.Cyan) else Box(Modifier.size(7.dp))
                    PrismText(item.mediaMetadata.title?.toString().orEmpty(), Modifier.weight(1f), style = Prism.type.body,
                        color = if (i == index) PrismColors.White else PrismColors.Muted, maxLines = 1)
                }
            }
        }
    }
}
