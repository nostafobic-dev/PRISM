package dev.nostafobic.prism

import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChoiceChip
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassSeekBar
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.LevelPill
import dev.nostafobic.prism.design.MediaButton
import dev.nostafobic.prism.design.MediaTime
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.NowPlayingBars
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismHaptics
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismSpinner
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.TransportButton
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.design.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * PRISM's player screen (docs/DESIGN.md → Player). It is stateless: PlayerActivity feeds it a PlayerView that
 * changes only when something visible changes, and a PlayerClock that only the seek bar and time labels read,
 * so a playing file never recomposes the whole screen.
 */

/** One item in the play queue. */
@Immutable
internal data class QueueEntry(val uri: Uri, val title: String) {
    val type get() = title.substringAfterLast('.', "").uppercase().take(5)
}

/** Everything the player shows except the moving clock. */
@Immutable
/** One audio or subtitle track the player offers; [id] is "group:track" in the player's current tracks. */
internal data class TrackOption(val id: String, val label: String, val selected: Boolean)

internal data class PlayerView(
    val title: String = "",
    /** Audio languages and subtitle tracks (beta10, like VLC or MX Player). */
    val audioTracks: List<TrackOption> = emptyList(),
    val textTracks: List<TrackOption> = emptyList(),
    /** The subtitle line(s) to show now. */
    val cue: String = "",
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val video: Boolean = false,
    val aspect: Float = 16f / 9,
    val index: Int = 0,
    val queue: List<QueueEntry> = emptyList(),
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val shuffle: Boolean = false,
    val speed: Float = 1f,
    val sleep: PlaybackService.Sleep = PlaybackService.Sleep(),
    val error: String = "",
) {
    val position get() = if (queue.size > 1) "${index + 1} of ${queue.size}" else ""
    val kind get() = queue.getOrNull(index)?.type.orEmpty().let { t -> listOf(t, if (video) "Video" else "Audio").filter { it.isNotBlank() }.joinToString(" · ") }
}

/** Position, length and buffer, in milliseconds. */
@Stable
internal class PlayerClock {
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var buffered by mutableLongStateOf(0L)
}

/** What the screen can ask the player (and the window) to do. */
internal interface PlayerActions {
    fun playPause()
    fun seekTo(ms: Long)
    fun skip(ms: Long)
    fun next()
    fun previous()
    fun jump(index: Int)
    fun cycleRepeat()
    fun toggleShuffle()
    fun setSpeed(speed: Float)
    fun setSleep(minutes: Int)
    fun pip()
    fun close()
    fun fullscreen(on: Boolean)
    fun brightness(): Float = 0.5f
    fun setBrightness(level: Float) {}
    fun volume(): Float = 0.5f
    fun setVolume(level: Float) {}
    fun selectAudio(id: String) {}
    /** A subtitle track, or null for none. */
    fun selectSubtitle(id: String?) {}
    /** Picks a subtitle file (SRT, VTT, ASS) from the phone and shows it with this video. */
    fun loadSubtitle() {}
}

/** Opens the audio and subtitles sheet from anywhere in the player. */
private val LocalOpenTracks = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

internal val PlayerSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun speedText(speed: Float) = (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().trimEnd('0')) + "×"
private fun sleepText(sleep: PlaybackService.Sleep) = when {
    sleep.endOfItem -> "End of item"
    sleep.until > 0 -> "Until " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(sleep.until)
    else -> "Sleep"
}

@Composable
internal fun PlayerUi(
    view: PlayerView,
    clock: PlayerClock,
    actions: PlayerActions,
    art: ImageBitmap?,
    tint: Color?,
    fullscreen: Boolean,
    thumbnail: suspend (QueueEntry) -> ImageBitmap?,
    surface: @Composable (Modifier) -> Unit,
) {
    var options by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(false) }
    androidx.compose.runtime.CompositionLocalProvider(LocalOpenTracks provides { tracks = true }) {
    Box(Modifier.fillMaxSize().background(if (view.video && fullscreen) Color.Black else PrismColors.Background)) {
        if (view.video && fullscreen) {
            VideoStage(view, clock, actions, surface, fullscreen = true, openOptions = { options = true }, modifier = Modifier.fillMaxSize())
        } else {
            Ambient(art, tint, view.video)
            if (view.video) VideoLayout(view, clock, actions, tint, thumbnail, surface) { options = true }
            else AudioLayout(view, clock, actions, art, thumbnail) { options = true }
        }
        if (options) PlaybackOptions(view, actions) { options = false }
        if (tracks) TracksSheet(view, actions) { tracks = false }
    }
    }
}

/** Audio languages and subtitles, picked like in VLC or MX Player, plus a subtitle file from the phone. */
@Composable
private fun TracksSheet(view: PlayerView, actions: PlayerActions, dismiss: () -> Unit) {
    dev.nostafobic.prism.design.GlassDialog(dismiss, "Audio and subtitles", actions = {
        dev.nostafobic.prism.design.GlassButton("Done", dismiss, kind = dev.nostafobic.prism.design.ButtonKind.Primary)
    }) {
        dev.nostafobic.prism.design.SectionTitle("Audio")
        if (view.audioTracks.isEmpty()) dev.nostafobic.prism.design.Note("This file has no separate audio tracks.")
        view.audioTracks.forEach { track -> TrackRow(track.label, track.selected) { actions.selectAudio(track.id) } }
        dev.nostafobic.prism.design.GlassDivider()
        dev.nostafobic.prism.design.SectionTitle("Subtitles")
        TrackRow("Off", view.textTracks.none { it.selected }) { actions.selectSubtitle(null) }
        view.textTracks.forEach { track -> TrackRow(track.label, track.selected) { actions.selectSubtitle(track.id) } }
        dev.nostafobic.prism.design.GlassButton("Load a subtitle file", { dismiss(); actions.loadSubtitle() }, Modifier.fillMaxWidth(),
            icon = R.drawable.ic_subtitles, kind = dev.nostafobic.prism.design.ButtonKind.Quiet)
    }
}

@Composable
private fun TrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.control)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).prismClickable(label = label, shape = shape, onClick = onClick)
        .then(if (selected) Modifier.glass(shape, GlassStyle.Tinted) else Modifier).padding(horizontal = PrismSpace.m),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
        PrismText(label, Modifier.weight(1f), style = Prism.type.body, maxLines = 1)
        if (selected) PrismIcon(R.drawable.ic_check, null, size = 18.dp, tint = PrismColors.White)
    }
}

/** Subtitles drawn over the picture: white text with a soft dark box, readable on any frame. */
@Composable
private fun Cues(text: String, fullscreen: Boolean, modifier: Modifier) {
    if (text.isBlank()) return
    Box(modifier.fillMaxWidth().padding(horizontal = PrismSpace.l, vertical = if (fullscreen) 56.dp else PrismSpace.m), contentAlignment = Alignment.BottomCenter) {
        PrismText(text, Modifier.background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
            style = Prism.type.body.copy(fontSize = if (fullscreen) 20.sp else 16.sp, lineHeight = if (fullscreen) 26.sp else 21.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center), color = Color.White)
    }
}

// -------------------------------------------------------------------------------------------------
// Backdrop
// -------------------------------------------------------------------------------------------------

/** Light from the cover: the cover itself, blurred (Android 12+), over two soft glows of its colour. */
@Composable
private fun Ambient(art: ImageBitmap?, tint: Color?, video: Boolean) {
    val color by animateColorAsState(tint ?: Color(0xFF6D5BF6), tween(900), label = "Ambient")
    // Same light on both themes: on paper it's a soft wash of the cover's colour, on dark a deeper glow.
    val dark = Prism.palette.dark
    val background = PrismColors.Background
    val strength = if (dark) 1f else 0.55f
    Box(Modifier.fillMaxSize().drawBehind {
        drawRect(background)
        drawRect(Brush.radialGradient(listOf(color.copy(alpha = (if (video) 0.30f else 0.62f) * strength), Color.Transparent),
            center = Offset(size.width * 0.28f, size.height * 0.16f), radius = size.maxDimension * 0.72f))
        drawRect(Brush.radialGradient(listOf(color.copy(alpha = (if (video) 0.14f else 0.30f) * strength), Color.Transparent),
            center = Offset(size.width * 0.9f, size.height * 0.78f), radius = size.maxDimension * 0.6f))
    })
    if (art != null && !video && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Image(
        art, null,
        Modifier.fillMaxSize().graphicsLayer { alpha = if (dark) 0.5f else 0.32f; scaleX = 1.35f; scaleY = 1.35f; renderEffect = BlurEffect(110f, 110f, TileMode.Clamp) },
        contentScale = ContentScale.Crop,
    )
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(background.copy(alpha = 0.1f), background.copy(alpha = 0.55f), background.copy(alpha = 0.9f)))))
}

// -------------------------------------------------------------------------------------------------
// Audio
// -------------------------------------------------------------------------------------------------

@Composable
private fun AudioLayout(view: PlayerView, clock: PlayerClock, actions: PlayerActions, art: ImageBitmap?,
    thumbnail: suspend (QueueEntry) -> ImageBitmap?, openOptions: () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(bottom = PrismSpace.xxl),
    ) {
        item(key = "hero") {
            BoxWithConstraints(Modifier.fillParentMaxHeight().fillMaxWidth()) {
                val artSize = minOf(maxWidth - PrismSpace.xxl * 2, maxHeight * 0.42f, 400.dp)
                Column(Modifier.fillMaxSize().padding(horizontal = PrismSpace.xl), horizontalAlignment = Alignment.CenterHorizontally) {
                    TopBar(view.position.ifBlank { "Now playing" }, actions::close, openOptions)
                    Spacer(Modifier.weight(1f))
                    ArtCard(art, view.playing, artSize)
                    Spacer(Modifier.weight(1f))
                    Column(Modifier.fillMaxWidth()) {
                        PrismText(view.title.ifBlank { "Player" }, style = Prism.type.title, maxLines = 2,
                            modifier = Modifier.semantics { heading() })
                        PrismText(view.kind, style = Prism.type.callout, color = PrismColors.Muted, maxLines = 1)
                    }
                    Spacer(Modifier.height(PrismSpace.l))
                    Seek(clock, actions, remaining = true)
                    Spacer(Modifier.height(PrismSpace.s))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        MediaButton(R.drawable.ic_shuffle, "Shuffle", actions::toggleShuffle, active = view.shuffle)
                        MediaButton(R.drawable.ic_skip_prev, "Previous", actions::previous, size = 60.dp, iconSize = 34.dp)
                        TransportButton(view.playing, actions::playPause, size = 78.dp)
                        MediaButton(R.drawable.ic_skip_next, "Next", actions::next, size = 60.dp, iconSize = 34.dp)
                        MediaButton(if (view.repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                            repeatLabel(view.repeat), actions::cycleRepeat, active = view.repeat != Player.REPEAT_MODE_OFF)
                    }
                    Spacer(Modifier.height(PrismSpace.m))
                    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        PlayerChip(R.drawable.ic_speed, speedText(view.speed), view.speed != 1f, openOptions)
                        PlayerChip(R.drawable.ic_moon, sleepText(view.sleep), view.sleep.active, openOptions)
                        if (view.audioTracks.size > 1) PlayerChip(R.drawable.ic_sound, "Audio track", false, LocalOpenTracks.current)
                    }
                    if (view.error.isNotBlank()) Note(view.error, PrismColors.Fault, Modifier.padding(top = PrismSpace.m))
                    Spacer(Modifier.height(PrismSpace.l))
                    if (view.queue.size > 1) PrismText("Up next  ↓", style = Prism.type.caption, color = PrismColors.Faint)
                    Spacer(Modifier.height(PrismSpace.s))
                }
            }
        }
        queue(view, actions, thumbnail)
    }
}

@Composable
private fun TopBar(title: String, close: () -> Unit, more: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
        dev.nostafobic.prism.design.GlassIconButton(R.drawable.ic_chevron_back, "Close player", close)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            PrismText("NOW PLAYING", style = Prism.type.caption.copy(letterSpacing = 1.6.sp), color = PrismColors.Muted)
            PrismText(title, style = Prism.type.label, color = PrismColors.White, maxLines = 1)
        }
        dev.nostafobic.prism.design.GlassIconButton(R.drawable.ic_more, "Playback options", more)
    }
}

/** The cover: large, rounded and lit; it settles back a little while paused. */
@Composable
private fun ArtCard(art: ImageBitmap?, playing: Boolean, size: androidx.compose.ui.unit.Dp) {
    val reduced = rememberReducedMotion()
    val scale by animateFloatAsState(if (playing || reduced) 1f else 0.9f, spring(dampingRatio = 0.62f, stiffness = 260f), label = "Art")
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale; shadowElevation = 40.dp.toPx() * scale; this.shape = shape; clip = true }
            .background(Brush.linearGradient(listOf(Color(0x66FF80AB), Color(0x66C294FB), Color(0x6682E0FF), Color(0x55A7E9AC)))),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Color(0x59000000)), contentAlignment = Alignment.Center) {
            PrismIcon(R.drawable.ic_music, null, size = size * 0.26f, tint = Color.White.copy(alpha = 0.9f))
        }
        // A thin bright rim, like the edge of glass.
        Box(Modifier.fillMaxSize().drawBehind {
            drawRoundRect(Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x14FFFFFF))),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(30.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
        })
    }
}

@Composable
private fun Seek(clock: PlayerClock, actions: PlayerActions, remaining: Boolean, onScrubbing: (Boolean) -> Unit = {}) {
    Column(Modifier.fillMaxWidth()) {
        GlassSeekBar({ clock.position }, { clock.duration }, actions::seekTo, buffered = { clock.buffered }, onScrubbing = onScrubbing, label = ::mediaClock)
        Row(Modifier.fillMaxWidth()) {
            MediaTime({ clock.position }, ::mediaClock)
            Spacer(Modifier.weight(1f))
            MediaTime({ if (remaining) clock.duration - clock.position else clock.duration },
                { if (remaining && clock.duration > 0) "−" + mediaClock(it.coerceAtLeast(0)) else mediaClock(it) })
        }
    }
}

private fun repeatLabel(mode: Int) = when (mode) {
    Player.REPEAT_MODE_ONE -> "Repeat one"
    Player.REPEAT_MODE_ALL -> "Repeat all"
    else -> "Repeat off"
}

/** A glass pill with an icon, for player settings that open the options sheet. */
@Composable
private fun PlayerChip(@DrawableRes icon: Int, text: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.heightIn(min = 40.dp).prismClickable(label = text, shape = shape, onClick = onClick)
            .glass(shape, if (active) GlassStyle.Tinted else Prism.glass)
            .padding(horizontal = PrismSpace.m + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp),
    ) {
        PrismIcon(icon, null, size = 16.dp, tint = if (active) PrismColors.Cyan else PrismColors.Silver)
        PrismText(text, style = Prism.type.label, color = if (active) PrismColors.White else PrismColors.Silver, maxLines = 1)
    }
}

// -------------------------------------------------------------------------------------------------
// Queue
// -------------------------------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.queue(view: PlayerView, actions: PlayerActions, thumbnail: suspend (QueueEntry) -> ImageBitmap?) {
    if (view.queue.size <= 1) return
    item(key = "queue-title") {
        Row(Modifier.fillMaxWidth().padding(horizontal = PrismSpace.xl, vertical = PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
            PrismText("Up next", Modifier.weight(1f).semantics { heading() }, style = Prism.type.headline)
            PrismText(view.position, style = Prism.type.caption, color = PrismColors.Muted)
        }
    }
    itemsIndexed(view.queue, key = { i, e -> "$i:${e.uri}" }) { i, entry ->
        QueueRow(entry, i, i == view.index, view.playing, thumbnail) { actions.jump(i) }
    }
}

@Composable
private fun QueueRow(entry: QueueEntry, index: Int, current: Boolean, playing: Boolean, thumbnail: suspend (QueueEntry) -> ImageBitmap?, onClick: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, entry.uri) { value = runCatching { thumbnail(entry) }.getOrNull() }
    val shape = RoundedCornerShape(PrismRadius.control)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = PrismSpace.m, vertical = 2.dp)
            .prismClickable(label = "Play ${entry.title}", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .then(if (current) Modifier.glass(shape, GlassStyle.Tinted) else Modifier)
            .padding(horizontal = PrismSpace.s, vertical = PrismSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m),
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(PrismColors.Well), contentAlignment = Alignment.Center) {
            picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                ?: PrismIcon(if (entry.type in VideoTypes) R.drawable.ic_video else R.drawable.ic_music, null, size = 20.dp, tint = PrismColors.Muted)
        }
        Column(Modifier.weight(1f)) {
            PrismText(entry.title.substringBeforeLast('.'), style = Prism.type.body.copy(fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal),
                color = if (current) PrismColors.White else PrismColors.Silver, maxLines = 1)
            PrismText(entry.type, style = Prism.type.caption, color = PrismColors.Faint, maxLines = 1)
        }
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            if (current) NowPlayingBars(playing)
            else PrismText("${index + 1}", style = Prism.type.caption, color = PrismColors.Faint)
        }
    }
}

private val VideoTypes = setOf("MP4", "M4V", "MKV", "WEBM", "MOV", "3GP", "AVI", "TS")

// -------------------------------------------------------------------------------------------------
// Video
// -------------------------------------------------------------------------------------------------

@Composable
private fun VideoLayout(view: PlayerView, clock: PlayerClock, actions: PlayerActions, tint: Color?,
    thumbnail: suspend (QueueEntry) -> ImageBitmap?, surface: @Composable (Modifier) -> Unit, openOptions: () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        VideoStage(view, clock, actions, surface, fullscreen = false, openOptions = openOptions,
            modifier = Modifier.fillMaxWidth().aspectRatio(view.aspect.coerceIn(1f, 2.4f)))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = PrismSpace.xxl)) {
            item(key = "details") {
                Column(Modifier.fillMaxWidth().padding(PrismSpace.xl), verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    Column {
                        PrismText(view.title.ifBlank { "Player" }, style = Prism.type.title, maxLines = 3, modifier = Modifier.semantics { heading() })
                        PrismText(listOf(view.kind, view.position).filter { it.isNotBlank() }.joinToString(" · "),
                            style = Prism.type.callout, color = PrismColors.Muted, maxLines = 1)
                    }
                    VideoOptions(view, actions, openOptions)
                    if (view.error.isNotBlank()) Note(view.error, PrismColors.Fault)
                }
            }
            queue(view, actions, thumbnail)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoOptions(view: PlayerView, actions: PlayerActions, openOptions: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        PlayerChip(if (view.repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            repeatLabel(view.repeat), view.repeat != Player.REPEAT_MODE_OFF, actions::cycleRepeat)
        if (view.queue.size > 1) PlayerChip(R.drawable.ic_shuffle, "Shuffle", view.shuffle, actions::toggleShuffle)
        PlayerChip(R.drawable.ic_speed, speedText(view.speed), view.speed != 1f, openOptions)
        PlayerChip(R.drawable.ic_moon, sleepText(view.sleep), view.sleep.active, openOptions)
        PlayerChip(R.drawable.ic_subtitles, "Audio & subtitles", view.textTracks.any { it.selected }, LocalOpenTracks.current)
        PlayerChip(R.drawable.ic_pip, "Pop out", false, actions::pip)
    }
}

/** The double-tap badge: three arrows lighting up one after another, and "10 seconds" (or more for repeated taps). */
@Composable
private fun SkipBadge(side: Int, count: Int, alpha: () -> Float, modifier: Modifier) {
    val run by androidx.compose.animation.core.rememberInfiniteTransition(label = "Skip").animateFloat(0f, 3f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(720, easing = androidx.compose.animation.core.LinearEasing)), label = "Arrows")
    Column(modifier.graphicsLayer { this.alpha = alpha() }.background(Color.Black.copy(alpha = 0.38f), RoundedCornerShape(50))
        .padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
            repeat(3) { i ->
                val step = if (side > 0) i else 2 - i
                PrismIcon(R.drawable.ic_play, null, size = 14.dp, tint = Color.White, modifier = Modifier.graphicsLayer {
                    this.alpha = 0.35f + 0.65f * (1f - kotlin.math.abs(run - step - 0.5f).coerceAtMost(1f))
                    rotationZ = if (side < 0) 180f else 0f
                })
            }
        }
        PrismText("${count * 10} seconds", style = Prism.type.caption, color = Color.White)
    }
}

/** A double tap's "±10 s" wash on one side; repeated taps add up. */
@Stable
private class SeekWash {
    var side by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    val alpha = Animatable(0f)
    private var last = 0L
    fun hit(side: Int) {
        val now = SystemClock.uptimeMillis()
        if (side != this.side || now - last > 900) count = 0
        this.side = side; count++; last = now
    }
}

private enum class Level { Brightness, Volume }

/**
 * The video with its overlay controls. Tap shows or hides them (they hide on their own after 3 s of play),
 * double-tap the left or right third to skip 10 s, the middle to play/pause; swipe up or down on the left
 * for brightness and on the right for volume.
 */
@Composable
private fun VideoStage(view: PlayerView, clock: PlayerClock, actions: PlayerActions, surface: @Composable (Modifier) -> Unit,
    fullscreen: Boolean, openOptions: () -> Unit, modifier: Modifier) {
    var chrome by remember { mutableStateOf(true) }
    var poke by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    LaunchedEffect(chrome, view.playing, poke, scrubbing) {
        if (chrome && view.playing && !scrubbing) { delay(3_200); chrome = false }
    }
    val wash = remember { SeekWash() }
    val scope = rememberCoroutineScope()
    val haptics = LocalView.current
    var level by remember { mutableStateOf<Level?>(null) }
    val levelValue = remember { mutableFloatStateOf(0f) }
    val showChrome = chrome || !view.playing || scrubbing

    fun skip(side: Int) {
        actions.skip(side * 10_000L)
        wash.hit(side)
        PrismHaptics.tick(haptics)
        scope.launch { wash.alpha.snapTo(1f); delay(450); wash.alpha.animateTo(0f, tween(380)) }
    }

    BoxWithConstraints(
        modifier.background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { chrome = !chrome; poke++ },
                    onDoubleTap = { o ->
                        val third = size.width / 3f
                        when { o.x < third -> skip(-1); o.x > third * 2 -> skip(1); else -> actions.playPause() }
                    },
                )
            }
            .pointerInput(Unit) {
                var kind = Level.Volume
                detectVerticalDragGestures(
                    onDragStart = { o ->
                        kind = if (o.x < size.width / 2f) Level.Brightness else Level.Volume
                        levelValue.floatValue = if (kind == Level.Brightness) actions.brightness() else actions.volume()
                        level = kind
                    },
                    onDragEnd = { level = null },
                    onDragCancel = { level = null },
                ) { change, dy ->
                    change.consume()
                    val v = (levelValue.floatValue - dy / (size.height * 0.75f)).coerceIn(0f, 1f)
                    levelValue.floatValue = v
                    if (kind == Level.Brightness) actions.setBrightness(v) else actions.setVolume(v)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth / maxHeight > view.aspect
        Box(Modifier.aspectRatio(view.aspect, matchHeightConstraintsFirst = wide)) {
            surface(Modifier.fillMaxSize())
            Cues(view.cue, fullscreen, Modifier.align(Alignment.BottomCenter))
        }

        // Double tap: a small badge on that side, three arrows running and the seconds (YouTube-like, beta11; no wash).
        for (side in listOf(-1, 1)) if (wash.side == side) SkipBadge(side, wash.count, { wash.alpha.value },
            Modifier.align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = if (fullscreen) 72.dp else 36.dp))

        if (view.buffering) PrismSpinner(Modifier.align(Alignment.Center), size = 52.dp)

        level?.let { kind ->
            LevelPill(if (kind == Level.Brightness) R.drawable.ic_brightness else R.drawable.ic_volume, { levelValue.floatValue },
                Modifier.align(Alignment.TopCenter).padding(top = if (fullscreen) PrismSpace.xxxl else PrismSpace.l))
        }

        AnimatedVisibility(showChrome, Modifier.fillMaxSize(), enter = fadeIn(tween(180)), exit = fadeOut(tween(320))) {
            Box(Modifier.fillMaxSize()) {
                // Top: close, title, pop-out and options.
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                        .then(if (fullscreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                        .padding(horizontal = PrismSpace.s, vertical = PrismSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MediaButton(R.drawable.ic_chevron_back, if (fullscreen) "Exit full screen" else "Close player",
                        { if (fullscreen) actions.fullscreen(false) else actions.close() }, iconSize = 22.dp, tint = Color.White)
                    PrismText(if (fullscreen) view.title else "", Modifier.weight(1f), style = Prism.type.headline, color = Color.White, maxLines = 1)
                    MediaButton(R.drawable.ic_pip, "Picture in picture", actions::pip, iconSize = 22.dp, tint = Color.White)
                    MediaButton(R.drawable.ic_more, "Playback options", openOptions, iconSize = 22.dp, tint = Color.White)
                }
                // Middle: skip back, play/pause, skip ahead.
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(if (fullscreen) 44.dp else PrismSpace.xxl),
                    verticalAlignment = Alignment.CenterVertically) {
                    MediaButton(R.drawable.ic_back10, "Back 10 seconds", { skip(-1); poke++ }, size = 56.dp, iconSize = 32.dp, scrim = true, tint = Color.White)
                    if (!view.buffering) TransportButton(view.playing, { actions.playPause(); poke++ }, size = if (fullscreen) 60.dp else 54.dp, glass = true)
                    else Spacer(Modifier.size(if (fullscreen) 76.dp else 66.dp))
                    MediaButton(R.drawable.ic_fwd10, "Forward 10 seconds", { skip(1); poke++ }, size = 56.dp, iconSize = 32.dp, scrim = true, tint = Color.White)
                }
                // Bottom: time, seek, speed and full screen.
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC7000000))))
                        .then(if (fullscreen) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
                        .padding(start = PrismSpace.l, end = PrismSpace.s, top = PrismSpace.xl),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MediaTime({ clock.position }, ::mediaClock, color = Color.White)
                        PrismText("  /  ", style = Prism.type.caption, color = Color.White.copy(alpha = 0.5f))
                        MediaTime({ clock.duration }, ::mediaClock, color = Color.White.copy(alpha = 0.7f))
                        Spacer(Modifier.weight(1f))
                        if (view.queue.size > 1) MediaButton(R.drawable.ic_skip_next, "Next", { actions.next(); poke++ }, iconSize = 22.dp, tint = Color.White)
                        Box(Modifier.size(44.dp).prismClickable(label = "Playback speed", depth = 0.86f, shape = CircleShape, onClick = openOptions)
                            .semantics { contentDescription = "Playback speed ${speedText(view.speed)}" }, contentAlignment = Alignment.Center) {
                            PrismText(speedText(view.speed), style = Prism.type.label, color = if (view.speed != 1f) PrismColors.Cyan else Color.White)
                        }
                        MediaButton(R.drawable.ic_subtitles, "Audio and subtitles", LocalOpenTracks.current, iconSize = 22.dp,
                            tint = if (view.textTracks.any { it.selected }) PrismColors.Cyan else Color.White)
                        MediaButton(if (fullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                            if (fullscreen) "Exit full screen" else "Full screen", { actions.fullscreen(!fullscreen) }, iconSize = 22.dp, tint = Color.White)
                    }
                    Box(Modifier.padding(end = PrismSpace.s)) {
                        GlassSeekBar({ clock.position }, { clock.duration }, { actions.seekTo(it); poke++ }, buffered = { clock.buffered },
                            onScrubbing = { scrubbing = it }, label = ::mediaClock, color = Color.White)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Options sheet
// -------------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackOptions(view: PlayerView, actions: PlayerActions, dismiss: () -> Unit) {
    GlassDialog(dismiss, "Playback", actions = { GlassButton("Done", dismiss, kind = ButtonKind.Primary) }) {
        PrismText("Speed", style = Prism.type.caption, color = PrismColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            PlayerSpeeds.forEach { s -> GlassChoiceChip(if (s == 1f) "Normal" else speedText(s), view.speed == s, { actions.setSpeed(s) }) }
        }
        PrismText("Sleep timer", style = Prism.type.caption, color = PrismColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            val sleep = view.sleep
            GlassChoiceChip("Off", !sleep.active, { actions.setSleep(0) })
            listOf(15, 30, 45, 60).forEach { m -> GlassChoiceChip("$m min", false, { actions.setSleep(m) }) }
            GlassChoiceChip("End of item", sleep.endOfItem, { actions.setSleep(-1) })
        }
        if (view.sleep.until > 0) Note("Stops ${sleepText(view.sleep).lowercase()}, fading out over the last 10 seconds.")
        PrismText("Order", style = Prism.type.caption, color = PrismColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            GlassChoiceChip(repeatLabel(view.repeat), view.repeat != Player.REPEAT_MODE_OFF, actions::cycleRepeat)
            GlassChoiceChip("Shuffle", view.shuffle, actions::toggleShuffle)
        }
    }
}

/** A player position as m:ss or h:mm:ss (the broadcast timelines keep tenths; a player doesn't need them). */
internal fun mediaClock(ms: Long): String = durationText(ms.coerceAtLeast(0) / 1000)
