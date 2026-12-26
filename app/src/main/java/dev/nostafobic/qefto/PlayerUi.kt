package dev.nostafobic.qefto

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.timeText
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import kotlin.math.roundToInt
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassSeekBar
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LevelPill
import dev.nostafobic.qefto.design.MediaButton
import dev.nostafobic.qefto.design.MediaTime
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.design.NowPlayingBars
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoMotion
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoSpinner
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.TransportButton
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/*
 * QEFTO's player screen (docs/DESIGN.md → Player). It is stateless: PlayerActivity feeds it a PlayerView that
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

/**
 * Whether the full-screen button shows (beta60): a wide video can turn sideways. Only a known shape decides; while the
 * next file's shape is still a guess, the last answer stays, so the row's buttons don't jump.
 */
internal fun fullScreenable(previous: Boolean, shaped: Boolean, aspect: Float) = if (shaped) aspect > 1.05f else previous

internal data class PlayerView(
    val title: String = "",
    /** Audio languages and subtitle tracks (beta10, like VLC or MX Player). */
    val audioTracks: List<TrackOption> = emptyList(),
    val textTracks: List<TrackOption> = emptyList(),
    /** The subtitle line(s) to show now. */
    val cue: String = "",
    /** beta88: picture subtitles to show now, placed on the picture. */
    val cueImages: List<CueImage> = emptyList(),
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val video: Boolean = false,
    val aspect: Float = 16f / 9,
    /** beta57: [aspect] is this file's own shape (else a 16:9 guess until the player reports it). */
    val shaped: Boolean = true,
    /** 2.2.1: this file's picture has been on the screen; until then its [poster] stands there, if it has one. */
    val begun: Boolean = true,
    val poster: Poster? = null,
    /** beta60: the last known shape was wide (kept while the next file's shape is still a guess), for the full-screen button. */
    val wide: Boolean = false,
    val index: Int = 0,
    val queue: List<QueueEntry> = emptyList(),
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val shuffle: Boolean = false,
    val speed: Float = 1f,
    val sleep: PlaybackService.Sleep = PlaybackService.Sleep(),
    /** beta89: where this file was resumed (the "Resumed at … · Start over" chip), or -1. */
    val resumedAt: Long = -1,
    /** beta90: the next video and when it starts (uptime ms), while Up next counts down. */
    val upNext: UpNext.Card? = null,
    val error: String = "",
    /** Whether there's an item after or before this one (shuffle and repeat included), for swiping between them. */
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    /** beta44: the player can't jump in this video (saved without an index); [fixing] is the fix's progress, or null. */
    val unseekable: Boolean = false,
    val fixing: Float? = null,
    /** beta44: how the fix went, shown for a few seconds. */
    val fixNote: String = "",
    /** beta46: the player keeps its upright or full-screen mode whatever way the phone is turned (its own sides still turn). */
    val rotationLocked: Boolean = false,
    /** rc23: the video's colours glow into the black around it (YouTube's ambient mode; [AmbientGlow]); rc24: full screen too. */
    val ambient: Boolean = true,
    /** 2.0.1 part 3: what the player has read of the picture and sound, for ⋯ › Details. */
    val details: VideoDetails = VideoDetails(),
    /**
     * 2.1.0 (owner after rc10, N-352): a video playing as audio, its picture off ([video] is false then): the song screen
     * shows, with Play as video.
     */
    val asAudio: Boolean = false,
    /** N-352: every video opens as audio (⋯ › Always play videos as audio, kept in `qefto.player`). */
    val alwaysAudio: Boolean = false,
) {
    val position get() = if (queue.size > 1) tr("{} of {}", index + 1, queue.size) else ""
    val kind get() = queue.getOrNull(index)?.type.orEmpty().let { t ->
        listOf(t, if (video) tr("Video") else if (asAudio) tr("Audio only") else tr("Audio")).filter { it.isNotBlank() }.joinToString(" · ") }
}

/** 2.2.1: the still picture for [uri], a cloud video's own preview. */
@androidx.compose.runtime.Immutable
internal class Poster(val uri: android.net.Uri, val image: androidx.compose.ui.graphics.ImageBitmap)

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
    /** 2.1.1 (N-390): a finger swiping over the video is at [ms]: the picture goes along where it can. [seekTo] ends it. */
    fun follow(ms: Long) {}
    /** The swipe was given up: back to [ms]. */
    fun letGo(ms: Long) {}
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
    /** The item before this one, even late in it (a swipe means the other song, not "start again"). */
    fun previousItem() = previous()
    /**
     * Leaves the song screen for the song bar above the tab bar, still playing (beta21). 2.1.0 (N-352): a video never
     * minimizes: Back and × close it ([stop]).
     */
    fun minimize() = close()
    /** Stops playback and closes the player. */
    fun stop() = close()
    /** N-352: the video playing goes on as audio (its picture off, the song screen), or back to a video. */
    fun playAsAudio(on: Boolean) {}
    /** N-352: ⋯ › Always play videos as audio. */
    fun setAlwaysAudio(on: Boolean) {}
    /** Hands the current item to another app of the user's choice (beta26); null when not allowed (Safe files). */
    val openElsewhere: (() -> Unit)? get() = null
    fun brightness(): Float = 0.5f
    fun setBrightness(level: Float) {}
    fun volume(): Float = 0.5f
    fun setVolume(level: Float) {}
    fun selectAudio(id: String) {}
    /** A subtitle track, or null for none. */
    fun selectSubtitle(id: String?) {}
    /** Picks a subtitle file (SRT, VTT, ASS) from the phone and shows it with this video. */
    fun loadSubtitle() {}
    /** beta44: gives the current video an index so it can be jumped in; null when it can't be fixed here (cloud). */
    val fixSeeking: (() -> Unit)? get() = null
    /** beta46: turns the rotate lock on or off (see [PlayerView.rotationLocked]). */
    fun toggleRotationLock() {}
    /** beta89: back to the beginning of a file that was resumed where it was stopped. */
    fun startOver() {}
    /** beta90: Up next's buttons. */
    fun playNext() {}
    fun cancelNext() {}
    /** rc23: a small copy of the frame showing, at most [maxWidth] wide, to [done] (null when it can't be read). */
    fun frame(maxWidth: Int, done: (android.graphics.Bitmap?) -> Unit) = done(null)
    /** rc23: ambient mode on or off (kept for next time; see [PlayerView.ambient]). */
    fun setAmbient(on: Boolean) {}
}

/** Opens the audio and subtitles sheet from anywhere in the player. */
private val LocalOpenTracks = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

internal val PlayerSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

internal fun speedText(speed: Float) = num((if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().trimEnd('0')) + "×")
internal fun sleepText(sleep: PlaybackService.Sleep) = when {
    sleep.endOfItem -> tr("End of item")
    sleep.until > 0 -> tr("Until {}", timeText(sleep.until))
    else -> tr("Sleep")
}

@Composable
internal fun PlayerUi(
    view: PlayerView,
    clock: PlayerClock,
    actions: PlayerActions,
    art: ImageBitmap?,
    tint: Color?,
    fullscreen: Boolean,
    /** What ⋯ › Details says of where the file is (null while it's read). */
    where: PlayingFile? = null,
    surface: @Composable (Modifier) -> Unit,
) {
    var options by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(false) }
    // rc23 (owner: "add YouTube's … zoom to fill"): the picture fills the screen, its edges cropped, where it's the
    // video's own screen (full screen; a tall video upright). Kept while the player is open, across videos and turns.
    var fill by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val zoomable = view.video && (fullscreen || !view.wide)
    // rc23: ambient mode: the frame's colours, softened, glow around the picture. rc24 (owner: "ambient mode doesn't
    // work"): in full screen's bars too. Not read while a zoomed picture covers the screen.
    val light = rememberAmbientLight(view.video && view.ambient && !(fill && zoomable), view.index, actions, { view.playing }, { clock.position })
    // beta21: on the song screen, swiping down shrinks the player towards the bottom, where the song bar takes over.
    val drop = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalView.current
    val armed = remember { booleanArrayOf(false) }
    val minimize: (Float) -> Unit = { height -> scope.launch { drop.animateTo(height, tween(200)); actions.minimize() } }
    val drag = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragEnd = { if (drop.value > size.height * 0.16f) minimize(size.height.toFloat()) else scope.launch { drop.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f)) } },
            onDragCancel = { scope.launch { drop.animateTo(0f) } },
        ) { change, dy ->
            if (dy > 0 || drop.value > 0) {
                change.consume()
                val next = (drop.value + dy).coerceAtLeast(0f)
                val over = next > size.height * 0.16f
                if (over != armed[0]) { armed[0] = over; QeftoHaptics.threshold(haptics, over) }
                scope.launch { drop.snapTo(next) }
            }
        }
    }
    // 2.1.0 (owner after rc10: "remove the minimize swipe gesture. In fact, remove the minimize option too"; N-352): a
    // video has no box, page or minimize. Back, like ×, closes the player and stops it.
    androidx.activity.compose.BackHandler(enabled = view.video) { actions.stop() }
    val openTracks = { tracks = true }
    androidx.compose.runtime.CompositionLocalProvider(LocalOpenTracks provides openTracks) {
    Box(Modifier.fillMaxSize().background(if (view.video) Color.Black else QeftoColors.Background)) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            if (view.video) return@graphicsLayer
            val t = (drop.value / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
            translationY = drop.value * 0.55f
            val s = 1f - 0.45f * t
            scaleX = s; scaleY = s
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            alpha = 1f - 0.5f * t
            shape = RoundedCornerShape(28.dp * t.coerceAtMost(0.3f) / 0.3f); clip = t > 0f
        }) {
            // beta21: video always fills the screen, upright or sideways as the video is; its options are in the menu.
            if (view.video) VideoStage(view, clock, actions, surface, light, fullscreen = fullscreen, openOptions = { options = true },
                modifier = Modifier.fillMaxSize(), fill = fill, zoomable = zoomable, onFill = { fill = it })
            else {
                Ambient(art, tint, false)
                AudioLayout(view, clock, actions, art, drag) { options = true }
            }
        }
        if (!view.video) ResumeChip(view.resumedAt, actions::startOver, Modifier.align(Alignment.TopCenter))
        UpNextCard(view.upNext, actions, Modifier.align(Alignment.BottomEnd))
        if (options) PlaybackOptions(view, actions, where) { options = false }
        if (tracks) TracksSheet(view, actions) { tracks = false }
    }
    }
}

/**
 * Part 2 (owner's item 18): where the resume note goes on the time's row ([row] px wide, [band] of it left of the
 * buttons, the time [time] px, the note [note] px): 0 beside the time, 1 over the time (it steps aside), 2 over the
 * whole row (the buttons step aside too). Not [showing]: 0.
 */
internal fun resumeStep(showing: Boolean, row: Int, band: Int, time: Int, note: Int, gap: Int): Int = when {
    !showing -> 0
    (band - note) / 2 >= time + gap -> 0
    note <= band -> 1
    else -> 2
}

/** How long "Resumed at … · Start over" shows after a file opens where it was stopped (beta89). */
internal const val RESUME_NOTE_MS = 5_500L

/**
 * beta89 (owner chose "resume, with Start over"): "Resumed at 16:51 · Start over" for a few seconds after a file opens
 * where it was stopped; Start over goes back to the beginning. Part 2: a song's, at the top (a video's is [ResumeNote]).
 */
@Composable
private fun ResumeChip(at: Long, startOver: () -> Unit, modifier: Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(at) { shown = at >= 0; if (at >= 0) { delay(RESUME_NOTE_MS); shown = false } }
    val reduced = rememberReducedMotion()
    androidx.compose.animation.AnimatedVisibility(shown, modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 64.dp),
        enter = if (reduced) androidx.compose.animation.fadeIn() else androidx.compose.animation.fadeIn(tween(160)) +
            androidx.compose.animation.slideInVertically(spring(dampingRatio = 1f, stiffness = 520f)) { -it / 2 },
        exit = androidx.compose.animation.fadeOut(tween(180))) {
        ResumePill(at) { startOver(); shown = false }
    }
}

/**
 * Part 2 (owner's item 18, N-332): a video's resume note, in the middle of the controls' time row while [at] ≥ 0 (the
 * time it carried on from); it rises a little into place.
 */
@Composable
private fun ResumeNote(at: Long, startOver: () -> Unit, modifier: Modifier) {
    // The last time shown, so the words stay while it fades out.
    var last by remember { androidx.compose.runtime.mutableLongStateOf(at) }
    if (at >= 0) last = at
    val reduced = rememberReducedMotion()
    androidx.compose.animation.AnimatedVisibility(at >= 0, modifier,
        enter = if (reduced) androidx.compose.animation.fadeIn() else androidx.compose.animation.fadeIn(tween(160)) +
            androidx.compose.animation.slideInVertically(spring(dampingRatio = 1f, stiffness = 520f)) { it / 3 },
        exit = androidx.compose.animation.fadeOut(tween(180))) {
        ResumePill(last.coerceAtLeast(0), startOver)
    }
}

/** "Resumed at 16:51" and the Start over button, on a dark pill that reads over any picture. */
@Composable
private fun ResumePill(at: Long, startOver: () -> Unit) {
    Row(Modifier.background(Color(0xB3000000), RoundedCornerShape(50)).padding(start = QeftoSpace.l, end = QeftoSpace.xs, top = QeftoSpace.xxs, bottom = QeftoSpace.xxs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        // Start over is laid out first, so on the narrowest row the words give way, never the button.
        QeftoText(tr("Resumed at {}", mediaClock(at)), Modifier.weight(1f, fill = false), style = Qefto.type.label, color = Color.White, maxLines = 1)
        // 2.1.0 buttons (N-340): no squish. Its round ends stay: it sits inside the note's own round ends.
        Box(Modifier.background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
            .buttonClickable(RoundedCornerShape(50), label = tr("Start over from the beginning"), ink = Color.White, onClick = startOver)
            .padding(horizontal = QeftoSpace.m, vertical = QeftoSpace.xs)) {
            QeftoText(tr("Start over"), style = Qefto.type.label, color = Color.White, maxLines = 1)
        }
    }
}

/**
 * beta90 (owner): "Up next" when a video ends and another follows: its name, a ring counting down the 5 seconds, Play
 * now and Cancel.
 */
@Composable
private fun UpNextCard(card: UpNext.Card?, actions: PlayerActions, modifier: Modifier) {
    var shown by remember { mutableStateOf<UpNext.Card?>(null) }
    if (card != null) shown = card
    val reduced = rememberReducedMotion()
    androidx.compose.animation.AnimatedVisibility(card != null, modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(end = QeftoSpace.l, bottom = 132.dp),
        enter = androidx.compose.animation.fadeIn(tween(160)) + (if (reduced) androidx.compose.animation.EnterTransition.None
            else androidx.compose.animation.slideInHorizontally(spring(dampingRatio = 1f, stiffness = 420f)) { it / 3 }),
        exit = androidx.compose.animation.fadeOut(tween(160))) {
        val c = shown ?: return@AnimatedVisibility
        var left by remember(c) { mutableStateOf(1f) }
        LaunchedEffect(c) {
            while (true) {
                left = ((c.at - android.os.SystemClock.uptimeMillis()).toFloat() / UpNext.COUNTDOWN_MS).coerceIn(0f, 1f)
                if (left <= 0f) break
                delay(50)
            }
        }
        Column(Modifier.widthIn(max = 280.dp).background(Color(0xD9101114), RoundedCornerShape(QeftoRadius.card)).padding(QeftoSpace.m),
            verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                val ring = dev.nostafobic.qefto.design.brightAccent()
                Box(Modifier.size(36.dp).drawBehind {
                    val stroke = 3.dp.toPx()
                    drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                        topLeft = Offset(stroke / 2, stroke / 2), size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke))
                    drawArc(ring, -90f, 360f * left, false, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        topLeft = Offset(stroke / 2, stroke / 2), size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke))
                }, contentAlignment = Alignment.Center) {
                    QeftoText(num("${kotlin.math.ceil(left * UpNext.COUNTDOWN_MS / 1000f).toInt()}"), style = Qefto.type.label, color = Color.White)
                }
                Column(Modifier.weight(1f, fill = false)) {
                    QeftoText(tr("Up next"), style = Qefto.type.caption, color = Color.White.copy(alpha = 0.7f))
                    QeftoText(c.title, style = Qefto.type.label, color = Color.White, maxLines = 2)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                // 2.1.0 buttons (N-340): pills that tint when pressed (they squished).
                val key = RoundedCornerShape(QeftoRadius.button)
                Box(Modifier.weight(1f).background(Color.White.copy(alpha = 0.14f), key)
                    .buttonClickable(key, label = tr("Cancel up next"), ink = Color.White) { actions.cancelNext() }
                    .padding(vertical = QeftoSpace.s), contentAlignment = Alignment.Center) { QeftoText(tr("Cancel"), style = Qefto.type.label, color = Color.White) }
                // 374: in the theme's colour, the one its ring counts down in (it was white in every theme).
                Box(Modifier.weight(1f).background(dev.nostafobic.qefto.design.brightAccent(), key)
                    .buttonClickable(key, label = tr("Play the next video now"), ink = Color(0xFF0E0E10)) { actions.playNext() }
                    .padding(vertical = QeftoSpace.s), contentAlignment = Alignment.Center) { QeftoText(tr("Play now"), style = Qefto.type.label, color = Color(0xFF0E0E10)) }
            }
        }
    }
}

/** Audio languages and subtitles, picked like in VLC or MX Player, plus a subtitle file from the phone. */
@Composable
private fun TracksSheet(view: PlayerView, actions: PlayerActions, dismiss: () -> Unit) {
    // rc16: Audio and Subtitles each their own card (the owner's sectioned layout, N-282).
    dev.nostafobic.qefto.design.GlassDialog(dismiss, tr("Audio and subtitles"), actions = {
        dev.nostafobic.qefto.design.GlassButton(tr("Done"), dismiss, kind = dev.nostafobic.qefto.design.ButtonKind.Primary)
    }, sectioned = true) {
        dev.nostafobic.qefto.design.SectionCard(tr("Audio"), icon = R.drawable.ic_sound, value = view.audioTracks.firstOrNull { it.selected }?.label,
            spacing = QeftoSpace.xs) {
            if (view.audioTracks.isEmpty()) dev.nostafobic.qefto.design.Note(tr("This file has no separate audio tracks."))
            view.audioTracks.forEach { track -> TrackRow(track.label, track.selected) { actions.selectAudio(track.id) } }
        }
        dev.nostafobic.qefto.design.SectionCard(tr("Subtitles"), icon = R.drawable.ic_subtitles, spacing = QeftoSpace.xs) {
            TrackRow(tr("Off"), view.textTracks.none { it.selected }) { actions.selectSubtitle(null) }
            view.textTracks.forEach { track -> TrackRow(track.label, track.selected) { actions.selectSubtitle(track.id) } }
            dev.nostafobic.qefto.design.GlassButton(tr("Load a subtitle file"), { dismiss(); actions.loadSubtitle() }, Modifier.fillMaxWidth(),
                icon = R.drawable.ic_add, kind = dev.nostafobic.qefto.design.ButtonKind.Quiet)
        }
    }
}

@Composable
private fun TrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.control)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).qeftoClickable(label = label, shape = shape, onClick = onClick)
        .then(if (selected) Modifier.glass(shape, GlassStyle.Tinted) else Modifier).padding(horizontal = QeftoSpace.m),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        QeftoText(label, Modifier.weight(1f), style = Qefto.type.body, maxLines = 1)
        if (selected) QeftoIcon(R.drawable.ic_check, null, size = 18.dp, tint = QeftoColors.White)
    }
}

/** Subtitles drawn over the picture: white text with a soft dark box, readable on any frame. */
@Composable
private fun Cues(text: String, fullscreen: Boolean, lift: CueLift, rise: () -> Float, modifier: Modifier) {
    if (text.isBlank()) return
    // beta43 (owner): plain white text, no box, like VLC and MX Player; a soft shadow keeps it readable on bright
    // scenes. It sits lower than before and moves up only while the controls cover it.
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    Box(modifier.fillMaxWidth().onGloballyPositioned { lift.cueBottom = it.positionInRoot().y + it.size.height }
        .offset { androidx.compose.ui.unit.IntOffset(0, -(lift.needed(8.dp.toPx()) * rise()).roundToInt()) }
        .padding(horizontal = QeftoSpace.l, vertical = if (fullscreen) 20.dp else 6.dp), contentAlignment = Alignment.BottomCenter) {
        QeftoText(text, style = Qefto.type.body.copy(fontSize = if (fullscreen) 20.sp else 16.sp, lineHeight = if (fullscreen) 26.sp else 21.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, d), blurRadius = 5f * d)), color = Color.White)
    }
}

/**
 * beta88: picture subtitles (PGS, VobSub, DVB), drawn on the picture where the file places them. While the controls
 * show they rise just enough to clear the seek bar, like text subtitles.
 */
@Composable
private fun CueImages(images: List<CueImage>, lift: CueLift, rise: () -> Float) {
    if (images.isEmpty()) return
    var frameTop by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()
        .onGloballyPositioned { frameTop = it.positionInRoot().y }
        .graphicsLayer {
            val bottom = frameTop + size.height * images.maxOf { it.top + it.height }
            translationY = if (lift.seekTop.isNaN()) 0f else -((bottom - (lift.seekTop - gap)).coerceAtLeast(0f) * rise())
        }) {
        images.forEach { cue ->
            drawImage(cue.image,
                dstOffset = androidx.compose.ui.unit.IntOffset((cue.left * size.width).roundToInt(), (cue.top * size.height).roundToInt()),
                dstSize = androidx.compose.ui.unit.IntSize((cue.width * size.width).roundToInt().coerceAtLeast(1), (cue.height * size.height).roundToInt().coerceAtLeast(1)))
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Backdrop
// -------------------------------------------------------------------------------------------------

/**
 * Light from the cover: the cover itself, blurred (Android 12+), over two soft glows of its colour. 2.1.0 part 2 (N2):
 * with no cover there is no light to take, so the page stays the theme's own colour (it was a fixed violet glow).
 */
@Composable
private fun Ambient(art: ImageBitmap?, tint: Color?, video: Boolean) {
    val background = QeftoColors.Background
    val color by animateColorAsState(tint ?: background, tween(900), label = "Ambient")
    val lit by animateFloatAsState(if (tint != null) 1f else 0f, tween(900), label = "AmbientLit")
    // Same light on both themes: on paper it's a soft wash of the cover's colour, on dark a deeper glow.
    val dark = Qefto.palette.dark
    val strength = if (dark) 1f else 0.55f
    Box(Modifier.fillMaxSize().drawBehind {
        drawRect(background)
        if (lit <= 0f) return@drawBehind
        drawRect(Brush.radialGradient(listOf(color.copy(alpha = (if (video) 0.30f else 0.62f) * strength * lit), Color.Transparent),
            center = Offset(size.width * 0.28f, size.height * 0.16f), radius = size.maxDimension * 0.72f))
        drawRect(Brush.radialGradient(listOf(color.copy(alpha = (if (video) 0.14f else 0.30f) * strength * lit), Color.Transparent),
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

/**
 * The song (beta21): the cover, title, seek bar and controls on one screen, no list below. Swipe the cover sideways
 * for the next or previous song; swipe down anywhere to shrink the player into the mini player.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioLayout(view: PlayerView, clock: PlayerClock, actions: PlayerActions, art: ImageBitmap?, drag: Modifier, openOptions: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().then(drag).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val artSize = minOf(maxWidth - QeftoSpace.xxl * 2, maxHeight * 0.44f, 400.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = QeftoSpace.xl), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar(view.position.ifBlank { tr("Now playing") }, actions::minimize, openOptions)
            Spacer(Modifier.weight(1f))
            SwipeArt(view, actions) { ArtCard(art, view.playing, artSize) }
            Spacer(Modifier.weight(1f))
            // beta47: a new song's name slides in from the side it came from and the old one slides out.
            androidx.compose.animation.AnimatedContent(view.index to view.title, Modifier.fillMaxWidth(), label = "Song",
                transitionSpec = {
                    val forward = targetState.first >= initialState.first
                    (slideInHorizontally(spring(dampingRatio = 1f, stiffness = 420f)) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { w -> if (forward) -w / 4 else w / 4 } + fadeOut(tween(160)))
                }) { (_, title) ->
                Column(Modifier.fillMaxWidth()) {
                    QeftoText(title.ifBlank { tr("Player") }, style = Qefto.type.title, maxLines = 2,
                        modifier = Modifier.semantics { heading() })
                    QeftoText(view.kind, style = Qefto.type.callout, color = QeftoColors.Muted, maxLines = 1)
                }
            }
            Spacer(Modifier.height(QeftoSpace.l))
            Seek(clock, actions, remaining = true)
            Spacer(Modifier.height(QeftoSpace.s))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                MediaButton(R.drawable.ic_shuffle, tr("Shuffle"), actions::toggleShuffle, active = view.shuffle)
                MediaButton(R.drawable.ic_skip_prev, tr("Previous"), actions::previous, size = 60.dp, iconSize = 34.dp)
                TransportButton(view.playing, actions::playPause, size = 78.dp)
                MediaButton(R.drawable.ic_skip_next, tr("Next"), actions::next, size = 60.dp, iconSize = 34.dp)
                MediaButton(if (view.repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                    repeatLabel(view.repeat), actions::cycleRepeat, active = view.repeat != Player.REPEAT_MODE_OFF)
            }
            Spacer(Modifier.height(QeftoSpace.m))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                // 2.1.0 (N-352): a video playing as audio offers its picture back.
                if (view.asAudio) PlayerChip(R.drawable.ic_video, tr("Play as video"), false, { actions.playAsAudio(false) })
                PlayerChip(R.drawable.ic_speed, speedText(view.speed), view.speed != 1f, openOptions)
                PlayerChip(R.drawable.ic_moon, sleepText(view.sleep), view.sleep.active, openOptions)
                if (view.audioTracks.size > 1) PlayerChip(R.drawable.ic_sound, tr("Audio track"), false, LocalOpenTracks.current)
            }
            if (view.error.isNotBlank()) ErrorNote(view.error, Modifier.padding(top = QeftoSpace.m))
            Spacer(Modifier.height(QeftoSpace.xl))
        }
    }
}

/**
 * Sideways swipes on [content] (beta21): it follows the finger, and past a third of its width it flies out and the
 * next (left) or previous (right) item comes in from the other side. At either end it just gives a little.
 */
@Composable
private fun SwipeArt(view: PlayerView, actions: PlayerActions, content: @Composable () -> Unit) {
    val shift = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalView.current
    val armed = remember { booleanArrayOf(false) }
    val next by androidx.compose.runtime.rememberUpdatedState(view.hasNext)
    val previous by androidx.compose.runtime.rememberUpdatedState(view.hasPrevious)
    Box(Modifier.pointerInput(Unit) {
        val width = size.width.toFloat()
        detectHorizontalDragGestures(
            onDragEnd = {
                val go = when {
                    shift.value < -width / 3f && next -> -1
                    shift.value > width / 3f && previous -> 1
                    else -> 0
                }
                scope.launch {
                    if (go == 0) { armed[0] = false; shift.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f)); return@launch }
                    armed[0] = false
                    shift.animateTo(go * width * 1.2f, tween(160))
                    if (go < 0) actions.next() else actions.previousItem()
                    shift.snapTo(-go * width * 1.2f)
                    var landed = false
                    shift.animateTo(0f, spring(dampingRatio = 1f, stiffness = 380f)) {
                        if (!landed && kotlin.math.abs(value) < width * 0.04f) { landed = true; QeftoHaptics.land(haptics) }
                    }
                }
            },
            onDragCancel = { scope.launch { shift.animateTo(0f) } },
        ) { change, dx ->
            change.consume()
            // Past the first or last item it only gives a little.
            val free = (shift.value + dx).let { if ((it < 0 && !next) || (it > 0 && !previous)) shift.value + dx * 0.25f else it }
            val over = (free < -width / 3f && next) || (free > width / 3f && previous)
            if (over != armed[0]) { armed[0] = over; QeftoHaptics.threshold(haptics, over) }
            scope.launch { shift.snapTo(free) }
        }
    }.graphicsLayer {
        translationX = shift.value
        val t = (kotlin.math.abs(shift.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        rotationZ = shift.value / size.width.coerceAtLeast(1f) * 8f
        alpha = 1f - 0.5f * t
        // beta37: fade each drawing instead of an offscreen layer cut to the card, which squared off its shadow.
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
    }) { content() }
}

@Composable
private fun TopBar(title: String, close: () -> Unit, more: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
        dev.nostafobic.qefto.design.GlassIconButton(R.drawable.ic_expand, tr("Minimize player"), close)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            QeftoText(tr("NOW PLAYING"), style = Qefto.type.caption.copy(letterSpacing = 1.6.sp), color = QeftoColors.Muted)
            QeftoText(title, style = Qefto.type.label, color = QeftoColors.White, maxLines = 1)
        }
        dev.nostafobic.qefto.design.GlassIconButton(R.drawable.ic_more, tr("Playback options"), more)
    }
}

/**
 * The cover: large, rounded and lit; it settles back a little while paused. 2.1.0 part 2 (N2, unslop: no hue gradients
 * on surfaces): a song without a cover shows the theme's own card with the note in its muted colour, where a pink,
 * violet, blue and green gradient was.
 */
@Composable
private fun ArtCard(art: ImageBitmap?, playing: Boolean, size: androidx.compose.ui.unit.Dp) {
    val reduced = rememberReducedMotion()
    val scale by animateFloatAsState(if (playing || reduced) 1f else 0.9f, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 260f), label = "Art")
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier.size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale; shadowElevation = 40.dp.toPx() * scale; this.shape = shape; clip = true }
            .background(Qefto.palette.surface),
        contentAlignment = Alignment.Center,
    ) {
        // beta47: a new cover crossfades in instead of switching at once.
        androidx.compose.animation.Crossfade(art, Modifier.fillMaxSize(), animationSpec = tween(420), label = "Cover") { shown ->
            if (shown != null) Image(shown, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                QeftoIcon(R.drawable.ic_music, null, size = size * 0.26f, tint = QeftoColors.Muted)
            }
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

internal fun repeatLabel(mode: Int) = when (mode) {
    Player.REPEAT_MODE_ONE -> tr("Repeat one")
    Player.REPEAT_MODE_ALL -> tr("Repeat all")
    else -> tr("Repeat off")
}

/**
 * A glass chip with an icon, for player settings that open the options sheet (2.1.0, N-340: a pill that tints when
 * pressed). [side] is the room at its ends, [label] what a tap does where [text] is a short form.
 */
@Composable
internal fun PlayerChip(@DrawableRes icon: Int, text: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    side: Dp = QeftoSpace.m + 2.dp, label: String = text) {
    val shape = RoundedCornerShape(QeftoRadius.buttonCompact)
    Row(
        modifier.heightIn(min = 40.dp).buttonClickable(shape, label = label, onClick = onClick)
            // 2.1.0 (371): by day on a pop-up's glass, one that's off is an outline, as [GlassChoiceChip]: it had no edge there.
            .then(if (!active && dev.nostafobic.qefto.design.LocalOnGlass.current)
                Modifier.border(dev.nostafobic.qefto.design.CHIP_OUTLINE, Qefto.palette.ink.copy(alpha = dev.nostafobic.qefto.design.CHIP_OUTLINE_INK), shape)
                else Modifier.glass(shape, if (active) GlassStyle.Tinted else Qefto.glass))
            .padding(horizontal = side),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp),
    ) {
        QeftoIcon(icon, null, size = 16.dp, tint = if (active) QeftoColors.Cyan else QeftoColors.Silver)
        QeftoText(text, style = Qefto.type.label, color = if (active) QeftoColors.White else QeftoColors.Silver, maxLines = 1)
    }
}

// -------------------------------------------------------------------------------------------------
// Video
// -------------------------------------------------------------------------------------------------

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
                QeftoIcon(R.drawable.ic_play, null, size = 14.dp, tint = Color.White, modifier = Modifier.graphicsLayer {
                    this.alpha = 0.35f + 0.65f * skipLight(run, step)
                    rotationZ = if (side < 0) 180f else 0f
                })
            }
        }
        QeftoText(tr("{} seconds", count * 10), style = Qefto.type.caption, color = Color.White)
    }
}

/**
 * How lit arrow [step] (0…2) of the skip badge is as [run] goes 0…3 without end. 374: the light goes round, from the last
 * arrow on to the first; it was cut off half lit on the last one and started half lit on the first.
 */
internal fun skipLight(run: Float, step: Int): Float {
    val off = kotlin.math.abs(run - step - 0.5f)
    return 1f - minOf(off, 3f - off).coerceIn(0f, 1f)
}

/** A double tap's "±10 s" wash on one side; repeated taps add up. */
@Stable
private class SeekWash {
    var side by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    val alpha = Animatable(0f)
    /** beta41: the one running show-then-fade, so a quick second tap keeps the badge up instead of an older fade hiding it. */
    var job: kotlinx.coroutines.Job? = null
    private var last = 0L
    fun hit(side: Int) {
        val now = SystemClock.uptimeMillis()
        if (side != this.side || now - last > 900) count = 0
        this.side = side; count++; last = now
    }
}

private enum class Level { Brightness, Volume }

/**
 * Where an up-or-down swipe starts on a video (beta51, owner): the left is brightness, the right volume. 2.1.0 (owner
 * after rc10: "remove the minimize swipe gesture"; N-352): the middle's swipe does nothing up or down (it minimized).
 */
internal enum class VideoZone { Brightness, Middle, Volume }

internal fun videoZone(x: Float, width: Float): VideoZone = when {
    // 2.1.0 rc3 list, part 3 (owner's item 16: "smaller brightness/volume areas"): the outer quarters, the middle half
    // (it was the outer thirds). The double tap keeps its thirds.
    x < width / 4f -> VideoZone.Brightness
    x > width * 3f / 4f -> VideoZone.Volume
    else -> VideoZone.Middle
}

/**
 * rc23 (owner: "when I try to pull down the control center or notification panel, the volume/brightness changes"): the
 * system's own swipes start at the screen's top edge (the notification shade, ColorOS's control centre) and bottom edge
 * (home, recents). Full screen hides the bars, and the swipe that brings them back reaches the player too; upright,
 * one that starts just under the status bar did. A swipe whose touch went down at [y] within [top] px of the top or
 * [bottom] px of the bottom of a screen [height] px tall is the system's: no brightness, volume or seek.
 */
internal fun fromSystemEdge(y: Float, height: Float, top: Float, bottom: Float): Boolean = y < top || y > height - bottom

/** The least height of a system edge band, and how far past the system's own area it reaches (a thumb lands loosely). */
internal val SYSTEM_EDGE_LEAST = 24.dp
internal val SYSTEM_EDGE_SLACK = 16.dp

/** rc23: the top and bottom bands, in px, for [fromSystemEdge]: the status and navigation bars' and the system's gesture areas, shown or not. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun systemEdgeBands(): Pair<Float, Float> {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val least = with(d) { SYSTEM_EDGE_LEAST.toPx() }
    val slack = with(d) { SYSTEM_EDGE_SLACK.toPx() }
    val top = maxOf(WindowInsets.statusBarsIgnoringVisibility.getTop(d), WindowInsets.systemGestures.getTop(d)).toFloat()
    val bottom = maxOf(WindowInsets.navigationBarsIgnoringVisibility.getBottom(d), WindowInsets.systemGestures.getBottom(d)).toFloat()
    return maxOf(top, least) + slack to maxOf(bottom, least) + slack
}

/**
 * rc23: zoom to fill: how much a picture of [aspect] (width / height), fitted whole in a [stageW]×[stageH] screen, grows
 * to cover it (its overflowing edges cropped, as YouTube's "Zoomed to fill"). 1 when it already covers it.
 */
internal fun fillScale(stageW: Float, stageH: Float, aspect: Float): Float {
    if (stageW <= 0f || stageH <= 0f || aspect <= 0f) return 1f
    val screen = stageW / stageH
    return maxOf(screen / aspect, aspect / screen)
}

/** rc23: how far two fingers must spread ([PINCH_OUT]) or close ([PINCH_IN]) to zoom to fill or back. */
internal const val PINCH_OUT = 1.08f
internal const val PINCH_IN = 0.92f

/** Whether a pinch that has spread its fingers to [ratio] times their first distance leaves the picture filling the screen. */
internal fun pinchFill(ratio: Float, filling: Boolean): Boolean = when {
    ratio >= PINCH_OUT -> true
    ratio <= PINCH_IN -> false
    else -> filling
}

/** How long a video may load before the mark says so. */
private const val WAIT_MS = 450L

/** How long "Zoomed to fill" or "Original" shows after a change. */
internal const val ZOOM_NOTE_MS = 1_400L
/** 2.2.1: how long a cloud video's still picture takes to give way to the video itself, playing under it. */
private const val POSTER_MS = 140
/** rc23: "Zoomed to fill" or "Original", over the video for a moment (and read out by screen readers). */
@Composable
private fun ZoomNote(text: String, modifier: Modifier) {
    QeftoText(text, modifier.background(Color(0xB3000000), RoundedCornerShape(50)).padding(horizontal = QeftoSpace.l, vertical = QeftoSpace.s)
        .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, style = Qefto.type.label, color = Color.White)
}

/**
 * The video with its overlay controls. Tap shows or hides them (they hide on their own after 3 s of play),
 * double-tap the left or right third to skip 10 s, the middle to play/pause. Swipe up or down on the left for
 * brightness and on the right for volume (beta51, beta95: upright too). Swiping left or right moves through the video
 * like VLC and MX Player (beta43). The lock (beta43) ignores every touch until it's unlocked. 2.1.0 (N-352): no swipe
 * minimizes; × and Back close the player.
 */
@Composable
private fun VideoStage(view: PlayerView, clock: PlayerClock, actions: PlayerActions, surface: @Composable (Modifier) -> Unit,
    light: AmbientLight, fullscreen: Boolean, openOptions: () -> Unit, modifier: Modifier,
    fill: Boolean = false, zoomable: Boolean = false, onFill: (Boolean) -> Unit = {}) {
    var chrome by remember { mutableStateOf(true) }
    var poke by remember { mutableIntStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    // 2.1.0 rc3 list, part 2 (owner's item 18, N-332): "Resumed at … · Start over" sits on the time's row, in its
    // middle, for a few seconds after a file opens where it was stopped (beta89); the controls stay up meanwhile.
    var resume by remember { androidx.compose.runtime.mutableLongStateOf(-1L) }
    LaunchedEffect(view.resumedAt) {
        resume = view.resumedAt
        if (resume >= 0) { chrome = true; delay(RESUME_NOTE_MS); resume = -1L }
    }
    // The checkup's E10: in full screen the swipe zones' introduction has the picture to itself; the controls come in as it
    // goes, or at a tap. Upright its words sit above the buttons (beta95), so nothing waits there.
    var introShown by remember { mutableStateOf(false) }
    val introducing = introShown && fullscreen
    var introEnded by remember { mutableStateOf(false) }
    LaunchedEffect(chrome, view.playing, poke, scrubbing, resume >= 0, introducing) {
        if (chrome && view.playing && !scrubbing && resume < 0 && !introducing) { delay(3_200); chrome = false }
    }
    // 2.1.0 rc3 list, part 3 (owner's item 8: "a tap on the picture hides the controls when paused too"): a pause brings
    // them up, and a tap then hides them; they used to stay up as long as it was paused.
    LaunchedEffect(view.playing, view.buffering) { if (!view.playing && !view.buffering) chrome = true }
    val wash = remember { SeekWash() }
    // beta79: where the subtitles and the seek bar are, so the subtitles clear the seek bar and no more.
    val cueLift = remember { CueLift() }
    val scope = rememberCoroutineScope()
    val haptics = LocalView.current
    var level by remember { mutableStateOf<Level?>(null) }
    val levelValue = remember { mutableFloatStateOf(0f) }
    // beta51: the full-screen zone a swipe started in, lit while the finger is down during the zones' introduction.
    var activeZone by remember { mutableStateOf<VideoZone?>(null) }
    // beta43: the lock (no touch does anything but show the unlock button) and the sideways seek's target.
    var locked by remember { mutableStateOf(false) }
    var unlockShown by remember { mutableStateOf(false) }
    // beta47 (owner): one tap shows the locked overlay, the next hides it; untouched, it goes after 5 s.
    // 2.2.1: a finger on the slider holds it there. Read here only: a poke for each move composed the whole player anew.
    val unlocking = remember { mutableStateOf(false) }
    LaunchedEffect(locked, unlockShown, poke) {
        if (locked && unlockShown) androidx.compose.runtime.snapshotFlow { unlocking.value }.collectLatest { if (!it) { delay(5_000); unlockShown = false } }
    }
    androidx.activity.compose.BackHandler(enabled = locked) { unlockShown = true; poke++ }
    var seeking by remember { mutableStateOf(false) }
    // 2.0.1 part 5: the player's gestures tell the tips they're known.
    val tipContext = androidx.compose.ui.platform.LocalContext.current
    val seekFrom = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val seekTo = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    val latestActions by androidx.compose.runtime.rememberUpdatedState(actions)
    // The screen left in the middle of a swipe (it turned, the player closed): the video doesn't wait for a finger that's gone.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (seeking) latestActions.letGo(seekFrom.longValue) } }
    // N-390: the loading mark is for a wait. It stood on the picture for a moment after every jump.
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(view.buffering) { if (view.buffering) { delay(WAIT_MS); waiting = true } else waiting = false }
    // Part 3 (owner: a seek by swipe or double tap "shows only the loading mark, never the whole controls flashing"):
    // the player isn't playing while it loads after a jump, which used to bring every control up for a moment; only a
    // pause by the user does now. The loading mark shows on its own (below).
    val showChrome = (chrome || scrubbing) && !locked && !introducing
    val reduced = rememberReducedMotion()
    // rc23: where each touch went down, and the bands at the screen's edges where the system's own swipes start.
    val downY = remember { FloatArray(1) }
    val edges by androidx.compose.runtime.rememberUpdatedState(systemEdgeBands())
    fun systemSwipe(height: Int) = fromSystemEdge(downY[0], height.toFloat(), edges.first, edges.second)
    // rc23: zoom to fill: the picture's scale (1 = whole, shown fitted), following a pinch while [pinching].
    val zoom = remember { Animatable(1f) }
    var pinching by remember { mutableStateOf(false) }
    val currentFill by androidx.compose.runtime.rememberUpdatedState(fill)
    val currentAspect by androidx.compose.runtime.rememberUpdatedState(view.aspect)
    var zoomNote by remember { mutableStateOf<String?>(null) }
    val fillSeen = remember { booleanArrayOf(false) }
    LaunchedEffect(fill) {
        // Says what the picture now does, as YouTube does ("Zoomed to fill", "Original"); not when the player opens.
        if (!fillSeen[0]) { fillSeen[0] = true; return@LaunchedEffect }
        zoomNote = if (fill) tr("Zoomed to fill") else trAs("Original", tr("Original size"))
        delay(ZOOM_NOTE_MS); zoomNote = null
    }

    fun skip(side: Int) {
        // beta44: in a video without an index nothing would happen; the controls come up with the note and the fix.
        if (view.unseekable) { chrome = true; poke++; return }
        actions.skip(side * 10_000L)
        wash.hit(side)
        QeftoHaptics.tick(haptics)
        wash.job?.cancel()
        wash.job = scope.launch { wash.alpha.snapTo(1f); delay(600); wash.alpha.animateTo(0f, tween(300)) }
    }

    BoxWithConstraints(
        modifier.background(Color.Black)
            .then(if (locked) Modifier.pointerInput("locked") {
                // beta43: locked, a tap only brings up the unlock button.
                // beta47: a tap shows or hides the overlay; a swipe only shows it; the slider's own touches are its own.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var moved = false
                    var taken = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (change.isConsumed) taken = true
                        if (!change.pressed) break
                    }
                    if (!taken) { unlockShown = if (moved) true else !unlockShown; poke++ }
                }
            } else Modifier
            .pointerInput(Unit) {
                // rc23: the swipes below learn where a touch went down (they hear of it only past the touch slop).
                awaitEachGesture { downY[0] = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial).position.y }
            }
            .pointerInput(zoomable) {
                if (!zoomable) return@pointerInput
                // rc23 (owner: "zoom to fill", as YouTube): two fingers spreading fill the screen, pinching in shows the
                // whole picture again. The picture follows the fingers and settles when they lift; from the second finger
                // on, the touch is the pinch's (it's taken before the swipes and taps see it, so they let go).
                val first = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = first)
                    var start = 0f
                    var from = 1f
                    var wants = currentFill
                    try {
                        while (true) {
                            val event = awaitPointerEvent(first)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size < 2 && start == 0f) continue
                            event.changes.forEach { it.consume() }
                            if (pressed.size < 2) continue
                            val apart = (pressed[0].position - pressed[1].position).getDistance()
                            if (start == 0f) { start = apart.coerceAtLeast(1f); from = zoom.value; pinching = true; continue }
                            val ratio = apart / start
                            val most = fillScale(size.width.toFloat(), size.height.toFloat(), currentAspect)
                            scope.launch { zoom.snapTo((from * ratio).coerceIn(PINCH_IN, most / PINCH_IN)) }
                            val now = pinchFill(ratio, currentFill)
                            if (now != wants) { wants = now; QeftoHaptics.select(haptics) }
                        }
                        if (start > 0f && wants != currentFill) onFill(wants)
                    } finally {
                        pinching = false
                    }
                }
            }
            .pointerInput(Unit) {
                // 2.1.0 (N-352): a tap shows or hides the controls and a double tap skips (sides) or plays and pauses
                // (middle), as in 2.0.0; 2.0.1's run of taps that kept skipping, as on YouTube, went with the rest of it.
                detectTapGestures(
                    onTap = { if (introducing) { introEnded = true; chrome = true } else chrome = !chrome; poke++ },
                    onDoubleTap = { o ->
                        val third = size.width / 3f
                        when { o.x < third -> skip(-1); o.x > third * 2 -> skip(1); else -> actions.playPause() }
                    },
                )
            }
            .pointerInput(Unit) {
                // beta51 (owner): brightness on the left, volume on the right. beta95 (owner: "swipe to control volume and
                // brightness doesn't work on portrait mode, apply same rules like full screen mode"): upright too.
                // rc23 (owner: "when I try to pull down the control center or notification panel, the volume/brightness
                // changes"): a swipe that starts at the top or bottom edge is the system's, and does nothing here (no zone).
                // 2.1.0 (N-352): the middle's swipe down minimized; it does nothing now.
                var zone: VideoZone? = null
                detectVerticalDragGestures(
                    onDragStart = { o ->
                        zone = if (systemSwipe(size.height)) null else videoZone(o.x, size.width.toFloat())
                        activeZone = zone
                        if (zone != null && zone != VideoZone.Middle) {
                            // 2.0.1 part 5: the zones' tip is for those who haven't used them.
                            Tips.used(tipContext, "zones")
                            val kind = if (zone == VideoZone.Brightness) Level.Brightness else Level.Volume
                            levelValue.floatValue = if (kind == Level.Brightness) actions.brightness() else actions.volume()
                            level = kind
                        }
                    },
                    onDragEnd = { level = null; activeZone = null },
                    onDragCancel = { level = null; activeZone = null },
                ) { change, dy ->
                    if (zone == null || zone == VideoZone.Middle) return@detectVerticalDragGestures
                    change.consume()
                    val v = (levelValue.floatValue - dy / (size.height * 0.75f)).coerceIn(0f, 1f)
                    levelValue.floatValue = v
                    if (zone == VideoZone.Brightness) actions.setBrightness(v) else actions.setVolume(v)
                }
            }
            .pointerInput(Unit) {
                // beta43 (owner): a sideways swipe moves through the video like VLC and MX Player; the time shows while
                // dragging and the player jumps there when the finger lifts (one jump, which also suits videos
                // streamed from the cloud). 2.0.1 part 5 (owner): how far a width goes follows the video's length and
                // the finger's speed, within limits (SwipeSeek in SwipeZones.kt). 2.1.1: a small swipe is a small step, and
                // the picture goes along with the finger (N-390, QuickSeek), so it's there as the finger lifts.
                val pace = SwipePace()
                var exact = 0.0
                var moved = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        // rc23: nor does a sideways one from those edges (a shade pulled down at a slant).
                        val system = systemSwipe(size.height)
                        seekFrom.longValue = clock.position; seekTo.longValue = clock.position
                        exact = clock.position.toDouble(); moved = 0f; pace.start()
                        seeking = !system && clock.duration > 0 && !view.unseekable
                        if (seeking) { QeftoHaptics.tick(haptics); Tips.used(tipContext, "seek") } else if (!system && view.unseekable) { chrome = true; poke++ }
                    },
                    onDragEnd = { if (seeking) { actions.seekTo(seekTo.longValue); poke++ }; seeking = false },
                    onDragCancel = { if (seeking) actions.letGo(seekFrom.longValue); seeking = false },
                ) { change, dx ->
                    if (!seeking) return@detectHorizontalDragGestures
                    change.consume()
                    val speed = pace.step(dx / density, change.uptimeMillis - change.previousUptimeMillis)
                    fun place(dp: Float) = SwipeSeek.place(dp, clock.duration, speed, size.width / density)
                    val now = moved + dx / density
                    exact = (exact + place(now) - place(moved)).coerceIn(0.0, clock.duration.toDouble())
                    moved = now
                    seekTo.longValue = exact.toLong()
                    actions.follow(seekTo.longValue)
                }
            }),
        contentAlignment = Alignment.Center,
    ) {
        // 2.2.1: a video from the cloud stands as its preview until its own first picture, in its own shape already.
        val poster = view.poster?.takeIf { it.uri == view.queue.getOrNull(view.index)?.uri }
        val aspect = if (view.shaped || poster == null) view.aspect else (poster.image.width.toFloat() / poster.image.height).coerceIn(0.4f, 2.4f)
        val wide = maxWidth / maxHeight > aspect
        val stageW = constraints.maxWidth.toFloat()
        val stageH = constraints.maxHeight.toFloat()
        val zoomTo = if (fill && zoomable) fillScale(stageW, stageH, view.aspect) else 1f
        LaunchedEffect(zoomTo, pinching) {
            if (!pinching) { if (reduced) zoom.snapTo(zoomTo) else zoom.animateTo(zoomTo, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 380f)) }
        }
        if (view.ambient) AmbientGlow(light, view.aspect, { 1f }, Modifier.fillMaxSize())
        // rc31 (owner: "the screen should stay static without showing any transition effect"; N-304): after the screen
        // turns, the picture is simply in its new place. beta21 started it as it was on screen, turned 90°, and spun it
        // into place over black, which read as a stutter on every turn (minimize, the mini player, full screen, the phone).
        Box(Modifier.aspectRatio(aspect, matchHeightConstraintsFirst = wide)) {
            // beta57: while a new file's shape isn't known yet (a moment after moving on), its picture waits unseen
            // instead of showing stretched to the last one's shape; it fades in once it fits (and the screen has turned).
            val guessing = !view.shaped
            var hidden by remember { mutableStateOf(false) }
            LaunchedEffect(view.index, guessing) {
                hidden = guessing
                if (guessing) { delay(900); hidden = false }
            }
            val show = animateFloatAsState(if (hidden) 0f else 1f, tween(if (hidden) 0 else 220), label = "Picture shown")
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = show.value; val z = zoom.value; scaleX = z; scaleY = z }) { surface(Modifier.fillMaxSize()) }
            if (poster != null) {
                val standing = !view.begun && view.error.isEmpty()
                val still = animateFloatAsState(if (standing) 1f else 0f, tween(if (standing) 0 else POSTER_MS), label = "Poster")
                androidx.compose.foundation.Image(poster.image, null, Modifier.fillMaxSize().graphicsLayer { alpha = still.value },
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            }
            // beta43: the subtitles move up out of the way only when the controls cover the bottom of the picture.
            // beta79 (owner: "the subtitle goes up almost to the middle … it should be positioned a little up from the seek
            // bar"): they rise only as far as needed to clear the seek bar, measured, and settle back when it goes.
            val rise by animateFloatAsState(if (showChrome) 1f else 0f, tween(220), label = "Cue lift")
            Cues(view.cue, fullscreen, cueLift, { rise }, Modifier.align(Alignment.BottomCenter))
            CueImages(view.cueImages, cueLift, { rise })
        }

        // Double tap: a small badge on that side, three arrows running and the seconds (YouTube-like, beta11; no wash).
        // beta41 (owner): on the upright screen the badge takes the place of its skip button, which steps aside while
        // the badge shows and comes back after (taps on that spot still skip and add up). Full screen keeps the badge
        // at the side, where there's room.
        val middle = if (waiting) 66.dp else 54.dp
        for (side in listOf(-1, 1)) if (wash.side == side) SkipBadge(side, wash.count, { wash.alpha.value },
            if (fullscreen) Modifier.align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 72.dp)
            else Modifier.align(Alignment.Center).offset(x = (middle / 2 + QeftoSpace.xxl + 28.dp) * side))
        /** beta41: a skip button fades out while its badge stands in its place (upright screen only). */
        fun Modifier.underBadge(side: Int) = graphicsLayer { if (!fullscreen && wash.side == side) alpha = 1f - wash.alpha.value }

        if (waiting) QeftoSpinner(Modifier.align(Alignment.Center), size = 52.dp)

        // beta51: the player shows its swipe zones the first time (beta52: only then, no light on later swipes).
        SwipeZones(activeZone.takeUnless { locked }, Modifier.fillMaxSize(), labelsAt = if (fullscreen) 0.5f else 0.3f,
            onIntro = { introShown = it }, ended = introEnded)

        val note = zoomNote
        if (note != null && level == null) ZoomNote(note, Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 64.dp))

        level?.let { kind ->
            LevelPill(if (kind == Level.Brightness) R.drawable.ic_brightness else R.drawable.ic_volume, { levelValue.floatValue },
                Modifier.align(Alignment.TopCenter).padding(top = if (fullscreen) QeftoSpace.xxxl else QeftoSpace.l))
        }

        AnimatedVisibility(showChrome, Modifier.fillMaxSize(), enter = fadeIn(tween(180)), exit = fadeOut(tween(320))) {
            Box(Modifier.fillMaxSize()) {
                // Top: close, title, pop-out and options.
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        // beta47: the bars glide in from their edges and the middle buttons grow in, instead of all fading.
                        .animateEnterExit(enter = slideInVertically(spring(dampingRatio = 1f, stiffness = 520f)) { -it / 2 } + fadeIn(tween(160)),
                            exit = slideOutVertically(tween(260)) { -it / 3 } + fadeOut(tween(220)))
                        .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 2.1.0 (owner after rc10, N-352): × closes the player and stops the video (⌄ minimized it).
                    MediaButton(R.drawable.ic_close, tr("Close player"), actions::stop, iconSize = 24.dp, tint = Color.White)
                    Column(Modifier.weight(1f)) {
                        QeftoText(view.title, style = Qefto.type.headline, color = Color.White, maxLines = 1)
                        if (view.position.isNotBlank()) QeftoText(view.position, style = Qefto.type.caption, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                    }
                    // beta43: lock the screen against stray touches (VLC, MX Player).
                    MediaButton(R.drawable.ic_lock_line, tr("Lock screen"), { locked = true; unlockShown = true; poke++ }, iconSize = 22.dp, tint = Color.White)
                    // beta46: keep upright or full screen however the phone is turned.
                    MediaButton(if (view.rotationLocked) R.drawable.ic_rotate_lock else R.drawable.ic_rotate_auto, tr("Rotate lock"),
                        { actions.toggleRotationLock(); poke++ }, iconSize = 22.dp, active = view.rotationLocked, tint = Color.White)
                    MediaButton(R.drawable.ic_pip, tr("Picture in picture"), actions::pip, iconSize = 22.dp, tint = Color.White)
                    MediaButton(R.drawable.ic_more, tr("Playback options"), openOptions, iconSize = 22.dp, tint = Color.White)
                }
                // Middle: previous, play/pause, next. 2.1.0 rc3 list, part 2 (owner's item 12, N-332): previous and next
                // took the ±10 s buttons' place, upright and in full screen; a double tap still skips 10 s.
                Row(Modifier.align(Alignment.Center)
                    .animateEnterExit(enter = scaleIn(dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 520f), initialScale = 0.86f) + fadeIn(tween(160)),
                        exit = scaleOut(tween(220), targetScale = 0.92f) + fadeOut(tween(200)))
                    .graphicsLayer { alpha = if (seeking) 0f else 1f },
                    horizontalArrangement = Arrangement.spacedBy(if (fullscreen) 44.dp else QeftoSpace.xxl),
                    verticalAlignment = Alignment.CenterVertically) {
                    val skipSize = 56.dp
                    // Previous starts this video over when it's more than a few seconds in, else goes to the one before
                    // (beta79); with nothing before it, it still starts over. Next is there when something follows.
                    MediaButton(R.drawable.ic_skip_prev, tr("Previous"), { actions.previous(); poke++ }, Modifier.underBadge(-1), size = skipSize,
                        iconSize = 30.dp, scrim = true, tint = Color.White)
                    if (!waiting) TransportButton(view.playing, { actions.playPause(); poke++ }, size = if (fullscreen) 60.dp else 54.dp, glass = true)
                    else Spacer(Modifier.size(if (fullscreen) 76.dp else 66.dp))
                    MediaButton(R.drawable.ic_skip_next, tr("Next"), { actions.next(); poke++ }, Modifier.underBadge(1), size = skipSize,
                        iconSize = 30.dp, enabled = view.hasNext, scrim = true, tint = Color.White, disabledTint = Color.White.copy(alpha = 0.38f))
                }
                // Bottom: time, seek, speed and full screen.
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .animateEnterExit(enter = slideInVertically(spring(dampingRatio = 1f, stiffness = 520f)) { it / 2 } + fadeIn(tween(160)),
                            exit = slideOutVertically(tween(260)) { it / 3 } + fadeOut(tween(220)))
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC7000000))))
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = QeftoSpace.l, end = QeftoSpace.s, top = QeftoSpace.xl, bottom = if (fullscreen) 0.dp else QeftoSpace.l),
                ) {
                    // Part 2 (owner's item 12): previous and next moved to the middle, and speed (the "1×" button) to ⋯.
                    // Item 18: the resume note in the middle of what's left of the row. Where it can't sit beside the time,
                    // the time steps aside while it shows, as a skip button does for its
                    // badge (beta41); where it doesn't fit beside the buttons either (a narrow phone with large text), they
                    // step aside too and it has the whole row.
                    val row = remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    val band = remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    val time = remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    val note = remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { QeftoSpace.s.roundToPx() }
                    val step = resumeStep(resume >= 0, row.intValue, band.intValue, time.intValue, note.intValue, gap)
                    val timeAway by animateFloatAsState(if (step >= 1) 1f else 0f, tween(180), label = "Time steps aside")
                    val buttonsAway by animateFloatAsState(if (step >= 2) 1f else 0f, tween(180), label = "Buttons step aside")
                    Box(Modifier.onSizeChanged { row.intValue = it.width }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).onSizeChanged { band.intValue = it.width }) {
                            Row(Modifier.align(Alignment.CenterStart).onSizeChanged { time.intValue = it.width }
                                .graphicsLayer { alpha = 1f - timeAway }, verticalAlignment = Alignment.CenterVertically) {
                                MediaTime({ clock.position }, ::mediaClock, color = Color.White)
                                QeftoText("  /  ", style = Qefto.type.caption, color = Color.White.copy(alpha = 0.5f))
                                MediaTime({ clock.duration }, ::mediaClock, color = Color.White.copy(alpha = 0.7f))
                            }
                        }
                        val aside = Modifier.graphicsLayer { alpha = 1f - buttonsAway }
                        MediaButton(R.drawable.ic_subtitles, tr("Audio and subtitles"), LocalOpenTracks.current, aside, iconSize = 22.dp,
                            enabled = step < 2, tint = if (view.textTracks.any { it.selected }) QeftoColors.Cyan else Color.White, disabledTint = Color.White)
                        // Only a wide video can turn sideways; an upright one already fills the screen. beta60 (owner's
                        // recording: Next and 1x jumped left after Next): the next video's shape isn't known for a moment
                        // and used to count as wide, so this button popped in and out. It now follows known shapes only
                        // and keeps the last video's answer meanwhile. 2.1.0 (N-352): as in 2.0.0 again.
                        if (view.wide || fullscreen) MediaButton(if (fullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen,
                            if (fullscreen) tr("Upright") else tr("Full screen"), { actions.fullscreen(!fullscreen); poke++ }, aside, iconSize = 22.dp,
                            enabled = step < 2, tint = Color.White, disabledTint = Color.White)
                    }
                    ResumeNote(resume, { actions.startOver(); resume = -1L; poke++ },
                        Modifier.align(Alignment.CenterStart).onSizeChanged { note.intValue = it.width }
                            .offset { androidx.compose.ui.unit.IntOffset(((if (step >= 2) row.intValue else band.intValue) - note.intValue).coerceAtLeast(0) / 2, 0) })
                    }
                    Box(Modifier.padding(end = QeftoSpace.s).onGloballyPositioned { cueLift.seekTop = it.positionInRoot().y }) {
                        GlassSeekBar({ clock.position }, { clock.duration }, { actions.seekTo(it); poke++ }, buffered = { clock.buffered },
                            // beta94: over the video in the theme's bright colour (it was white), like the level bars.
                            onScrubbing = { scrubbing = it }, label = ::mediaClock, color = dev.nostafobic.qefto.design.brightAccent())
                    }
                }
            }
        }

        // beta44: this video can't be jumped in: say why, and offer the fix.
        AnimatedVisibility(!locked && (view.fixing != null || view.fixNote.isNotBlank() || (view.unseekable && showChrome)),
            Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(180)), exit = fadeOut(tween(320))) {
            SeekNotice(view, actions.fixSeeking, Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 64.dp, start = QeftoSpace.l, end = QeftoSpace.l))
        }

        // beta43: while swiping sideways, how far and where to, in place of the middle buttons.
        if (seeking) SeekReadout({ seekTo.longValue - seekFrom.longValue }, { seekTo.longValue }, clock.duration, Modifier.align(Alignment.Center))

        // beta46 (owner, VLC's idea): locked, a tap shows what's playing, how far it is (the line only shows; it can't
        // be dragged) and a slider that only a swipe unlocks. It goes away by itself while nothing is touched.
        // 2.2.1: unlocked, it's gone in a blink: the controls come in where its title and line stand, and both showed.
        AnimatedVisibility(locked && unlockShown, Modifier.fillMaxSize(), enter = fadeIn(tween(160)), exit = fadeOut(tween(if (locked) 260 else 60))) {
            Box(Modifier.fillMaxSize()) {
                QeftoText(view.title, Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                    .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = QeftoSpace.xl, vertical = QeftoSpace.m),
                    style = Qefto.type.headline.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), color = Color.White, maxLines = 1)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xC7000000))))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = QeftoSpace.xl, end = QeftoSpace.xl, top = QeftoSpace.xxl, bottom = if (fullscreen) QeftoSpace.m else QeftoSpace.xl),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MediaTime({ clock.position }, ::mediaClock, color = Color.White)
                        Spacer(Modifier.weight(1f))
                        MediaTime({ (clock.duration - clock.position).coerceAtLeast(0) }, { "−" + mediaClock(it) }, color = Color.White.copy(alpha = 0.7f))
                    }
                    dev.nostafobic.qefto.design.MediaProgress({ clock.position }, { clock.duration }, Modifier.semantics { contentDescription = tr("Progress") },
                        buffered = { clock.buffered }, color = dev.nostafobic.qefto.design.brightAccent())
                    Spacer(Modifier.height(QeftoSpace.s))
                    dev.nostafobic.qefto.design.SwipeToUnlock(onUnlock = { locked = false; unlockShown = false; chrome = true; poke++ }, onHold = { unlocking.value = it })
                }
            }
        }
    }
}

/** beta44: why the 10-second buttons, the seek bar and swiping do nothing in this video, and the way out. */
@Composable
private fun SeekNotice(view: PlayerView, fix: (() -> Unit)?, modifier: Modifier) {
    Row(modifier.background(Color(0xCC000000), RoundedCornerShape(18.dp)).padding(start = QeftoSpace.m, end = QeftoSpace.xs, top = QeftoSpace.xs, bottom = QeftoSpace.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        val text = when {
            view.fixing != null -> tr("Adding an index… {}%", (view.fixing * 100).toInt())
            view.fixNote.isNotBlank() -> view.fixNote
            fix != null -> tr("This video was saved without an index, so it can't jump. Fixing it takes a moment and changes nothing else.")
            else -> tr("This video was saved without an index, so it can't jump.")
        }
        QeftoText(text, Modifier.weight(1f, fill = false).padding(vertical = QeftoSpace.xs), style = Qefto.type.caption, color = Color.White)
        if (fix != null && view.fixing == null && view.fixNote.isBlank() && view.unseekable)
            dev.nostafobic.qefto.design.GlassButton(tr("Fix"), fix, kind = dev.nostafobic.qefto.design.ButtonKind.Primary)
    }
}

/** The sideways seek's readout (beta43): "+0:32" and where that lands. Reads its numbers here, so only this redraws. */
@Composable
private fun SeekReadout(delta: () -> Long, target: () -> Long, duration: Long, modifier: Modifier) {
    Column(modifier.background(Color(0xB3000000), RoundedCornerShape(20.dp)).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val d = delta()
        QeftoText((if (d < 0) "−" else "+") + mediaClock(kotlin.math.abs(d)), style = Qefto.type.title, color = Color.White)
        QeftoText("${mediaClock(target())} / ${mediaClock(duration)}", style = Qefto.type.caption, color = Color.White.copy(alpha = 0.75f))
    }
}

// -------------------------------------------------------------------------------------------------
// Options sheet
// -------------------------------------------------------------------------------------------------

/** 2.1.0 (371): the room at a Playback option's ends: with it "Audio & subtitles" fits half of the narrowest side panel (320 dp). */
private val OPTION_SIDE = QeftoSpace.s + 2.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackOptions(view: PlayerView, actions: PlayerActions, where: PlayingFile?, dismiss: () -> Unit) {
    val openTracks = LocalOpenTracks.current
    // rc16: Speed, Sleep timer and Order each their own card (the owner's sectioned layout, N-282).
    GlassDialog(dismiss, tr("Playback"), actions = {
        GlassButton(tr("Close player"), { dismiss(); actions.stop() }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Done"), dismiss, kind = ButtonKind.Primary)
    }, sectioned = true) {
        // beta21: what used to sit under the video lives here, with speed, sleep and order. 2.1.0 (371): two by two (they
        // were as wide as their words, so nothing lined up); "Open in…" is the picture viewer's word for it.
        dev.nostafobic.qefto.design.PairGrid {
            PlayerChip(R.drawable.ic_subtitles, if (view.video) tr("Audio & subtitles") else tr("Audio track"), view.textTracks.any { it.selected }, { dismiss(); openTracks() },
                side = OPTION_SIDE)
            if (view.video) PlayerChip(R.drawable.ic_pip, tr("Pop out"), false, { dismiss(); actions.pip() }, side = OPTION_SIDE)
            actions.openElsewhere?.let { open -> PlayerChip(R.drawable.ic_link, tr("Open in…"), false, { dismiss(); open() }, side = OPTION_SIDE, label = tr("Open in another app")) }
            // rc23: ambient mode on or off. rc24 (owner: "remove the zoom to fill button from the three dot menu"): zoom to
            // fill is the pinch's alone.
            if (view.video) PlayerChip(R.drawable.ic_sun, tr("Ambient mode"), view.ambient, { actions.setAmbient(!view.ambient) },
                Modifier.semantics { stateDescription = if (view.ambient) tr("On") else tr("Off") }, side = OPTION_SIDE)
        }
        // 2.1.0 (owner after rc10: "An option to automatically play videos as audio. A button to play videos as audio";
        // N-352): the video's sound goes on like a song, its picture off (nothing decoded), and keeps playing with the
        // song bar and the notification once the player is left.
        if (view.video || view.asAudio) dev.nostafobic.qefto.design.SectionCard(tr("Audio only"), icon = R.drawable.ic_music) {
            GlassButton(if (view.asAudio) tr("Play as video") else tr("Play as audio"), { dismiss(); actions.playAsAudio(!view.asAudio) },
                Modifier.fillMaxWidth(), icon = if (view.asAudio) R.drawable.ic_video else R.drawable.ic_music, kind = ButtonKind.Secondary)
            dev.nostafobic.qefto.design.ToggleRow(tr("Always play videos as audio"), tr("Videos you open start with their picture off, like songs."),
                view.alwaysAudio, actions::setAlwaysAudio)
        }
        dev.nostafobic.qefto.design.SectionCard(tr("Speed"), icon = R.drawable.ic_speed) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                PlayerSpeeds.forEach { s -> GlassChoiceChip(if (s == 1f) tr("Normal") else speedText(s), view.speed == s, { actions.setSpeed(s) }) }
            }
        }
        dev.nostafobic.qefto.design.SectionCard(tr("Sleep timer"), icon = R.drawable.ic_schedule) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                val sleep = view.sleep
                GlassChoiceChip(tr("Off"), !sleep.active, { actions.setSleep(0) })
                // beta94 (owner's recording: picking a time dimmed Off but marked nothing): the time chosen is marked.
                listOf(15, 30, 45, 60).forEach { m -> GlassChoiceChip(tr("{} min", m), sleep.until > 0 && sleep.minutes == m, { actions.setSleep(m) }) }
                GlassChoiceChip(tr("End of item"), sleep.endOfItem, { actions.setSleep(-1) })
            }
            if (view.sleep.active) {
                // 2.0.1 part 5: a sleep timer set retires its tip.
                val tipContext = androidx.compose.ui.platform.LocalContext.current
                LaunchedEffect(Unit) { Tips.used(tipContext, "sleep") }
            }
            if (view.sleep.until > 0) Note(tr("Stops at {}, fading out over the last 10 seconds.", timeText(view.sleep.until)))
        }
        dev.nostafobic.qefto.design.SectionCard(tr("Order"), icon = R.drawable.ic_shuffle) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                GlassChoiceChip(repeatLabel(view.repeat), view.repeat != Player.REPEAT_MODE_OFF, actions::cycleRepeat)
                GlassChoiceChip(tr("Shuffle"), view.shuffle, actions::toggleShuffle)
            }
        }
        // Part 2 (owner's item 8, N-332): the video's details moved here from its page.
        if (view.video || view.asAudio) DetailsSection(view, where)
    }
}

/** A player position as m:ss or h:mm:ss (the broadcast timelines keep tenths; a player doesn't need them). */
internal fun mediaClock(ms: Long): String = num(durationText(ms.coerceAtLeast(0) / 1000))

/**
 * Where the subtitles and the seek bar are laid out (beta79), so the subtitles rise just enough to clear the seek bar
 * while the controls show: [needed] is how far, in pixels, the subtitles' bottom must go up to sit [gap] above it.
 */
internal class CueLift {
    // State, so the subtitles are placed again once the seek bar has been laid out (on the first frame it hasn't yet).
    var cueBottom by androidx.compose.runtime.mutableFloatStateOf(Float.NaN)
    var seekTop by androidx.compose.runtime.mutableFloatStateOf(Float.NaN)

    fun needed(gap: Float): Float =
        if (cueBottom.isNaN() || seekTop.isNaN()) 0f else (cueBottom - (seekTop - gap)).coerceAtLeast(0f)
}
