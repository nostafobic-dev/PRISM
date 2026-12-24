package dev.nostafobic.qefto

import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import android.content.ComponentName
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.chromeGlass
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dev.nostafobic.qefto.cloud.coverFor

/** How much room the mini player takes above the tab bar. */
internal val MiniPlayerHeight = 64.dp

/** What the mini player shows of the current item. */
@Immutable
internal data class MiniState(val title: String = "", val playing: Boolean = false, val video: Boolean = false, val aspect: Float = 16f / 9,
    val uri: Uri? = null, val hasNext: Boolean = false, val hasPrevious: Boolean = false, val artwork: Int = 0,
    /** 2.1.0 (N-352): a video playing as audio (its picture off): the bar shows a cover, as for a song. */
    val asAudio: Boolean = false) {
    companion object {
        /**
         * beta48: what to show next. Closing calls stop() (tracks and size cleared) then clearMediaItems(), and the
         * shell keeps drawing the mini player while it slides away, so a stopped or emptied player keeps the last
         * kind: a closing video keeps its picture's place instead of changing for a frame.
         */
        fun next(previous: MiniState, p: Player): MiniState {
            val now = of(p)
            val stopped = p.playbackState == Player.STATE_IDLE || p.mediaItemCount == 0
            return when {
                stopped && previous.video && !now.video -> now.copy(video = true, aspect = previous.aspect, title = previous.title)
                // 2.1.0 (371): the same video without a size (the player lets go of it at the end): the shape it had.
                now.video && previous.video && now.uri == previous.uri && p.videoSize.width <= 0 -> now.copy(aspect = previous.aspect)
                else -> now
            }
        }

        /** 2.0.1: the item's own name (or its address's last part) is a video's, by its extension. */
        internal fun namedVideo(item: androidx.media3.common.MediaItem?): Boolean {
            item ?: return false
            val named = (SafeMedia.title(item) ?: item.mediaMetadata.title?.toString())?.takeIf { '.' in it }
                ?: Uri.parse(item.mediaId).lastPathSegment.orEmpty()
            return GrabFiles.mimeType(named).startsWith("video/")
        }

        fun of(p: Player): MiniState {
            val size = p.videoSize
            // 2.0.1 (owner's recording: an offline cloud video minimized "like an audio"): until the file's tracks are
            // read (they never are offline), its name decides, as in the player (PlayerActivity.looksLikeVideo).
            // 2.1.0 (N-352): with the picture off (Play as audio), a video is shown as a song.
            val audioOff = videoOff(p.trackSelectionParameters)
            val seen = size.width > 0 || p.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected } ||
                (p.currentTracks.isEmpty && namedVideo(p.currentMediaItem))
            return MiniState(
                title = (SafeMedia.title(p.currentMediaItem) ?: p.mediaMetadata.title?.toString()).orEmpty().substringBeforeLast('.'),
                playing = p.isPlaying, video = seen && !audioOff, asAudio = audioOff && (seen || namedVideo(p.currentMediaItem)),
                aspect = if (size.width > 0 && size.height > 0) (size.width * size.pixelWidthHeightRatio / size.height).coerceIn(0.5f, 2.4f) else 16f / 9,
                uri = p.currentMediaItem?.mediaId?.let(Uri::parse),
                hasNext = p.hasNextMediaItem(), hasPrevious = p.hasPreviousMediaItem(),
                artwork = p.mediaMetadata.artworkData?.size ?: 0,
            )
        }
    }
}

/**
 * The mini player (beta21), above the tab bar while something plays outside the player: the song's cover (or a
 * video's own picture), its name, play/pause and close. Tap or swipe up to open the player again; swipe sideways for
 * the next or previous item; close, or a swipe down (rc3), stops playback. 2.1.0 (owner after rc10, N-352): no
 * floating box for videos any more (a video closes with the player; one playing as audio is a song here).
 */
@Composable
internal fun MiniPlayer(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptics = LocalView.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var state by remember { mutableStateOf(MiniState()) }
    val progress = remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) {
        // beta27: the same connection as the full player (PlayerLink), so neither can take the other's picture away.
        var connected: MediaController? = null
        var gone = false
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) { state = MiniState.next(state, player) }
        }
        PlayerLink.acquire(context) { c ->
            if (gone) return@acquire
            connected = c; c.addListener(listener); state = MiniState.of(c); controller = c
        }
        onDispose { gone = true; connected?.removeListener(listener); controller = null; PlayerLink.release() }
    }
    val c = controller
    // The thin progress line moves only while this is on screen, read in the draw phase.
    LaunchedEffect(c) {
        while (c != null) {
            val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 }
            progress.floatValue = if (duration != null) (c.currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
            delay(500)
        }
    }
    val cover by produceState<ImageBitmap?>(null, state.uri, state.video, state.asAudio, state.artwork) {
        val uri = state.uri
        value = if (uri == null || state.video) null else runCatching {
            // beta43: a song streamed from the cloud shows the cover the player read from it, or its cloud preview.
            if (dev.nostafobic.qefto.cloud.CloudStreams.isCloud(uri)) {
                val embedded = controller?.mediaMetadata?.artworkData?.takeUnless { SafeMedia.isSafe(uri.toString()) }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    embedded?.let(PlayerArt::fromBytes) ?: dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(context, uri).coverFor(uri)
                }?.asImageBitmap()
            } else Thumbnails.load(context, LibraryItem(uri, state.title, if (state.asAudio) "video/*" else "audio/*", 0, 0, ""))
        }.getOrNull()
    }
    val shift = remember { Animatable(0f) }
    // rc3 (owner: "add swipe down to dismiss for audios too"): pulled down, the bar follows the finger and fades; let go
    // past [MiniBarDismiss] of its height and it slides away and playback stops, as the floating video box does.
    val drop = remember { Animatable(0f) }
    LaunchedEffect(state.uri) { if (state.uri != null) drop.snapTo(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(QeftoRadius.tile)
    Box(
        modifier.fillMaxWidth().height(MiniPlayerHeight)
            .graphicsLayer {
                translationX = shift.value
                translationY = drop.value
                alpha = 1f - (kotlin.math.abs(shift.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.6f) -
                    (drop.value / (size.height * 1.6f)).coerceIn(0f, 0.9f)
            }
            .pointerInput(c) {
                var total = Offset.Zero
                var armed = false
                fun down() = total.y > 0f && total.y > kotlin.math.abs(total.x)
                detectDragGestures(
                    onDragStart = { total = Offset.Zero; armed = false },
                    onDragEnd = {
                        val player = c
                        scope.launch {
                            if (down() && total.y > size.height * MiniBarDismiss && player != null) {
                                // Away it goes, then playback stops.
                                drop.animateTo(size.height * 1.6f, tween(170))
                                player.stop(); player.clearMediaItems()
                                return@launch
                            }
                            when {
                                total.y < -40.dp.toPx() && kotlin.math.abs(total.y) > kotlin.math.abs(total.x) -> PlayerActivity.expand(context)
                                total.x < -size.width * 0.25f && player?.hasNextMediaItem() == true -> player.seekToNextMediaItem()
                                total.x > size.width * 0.25f && player?.hasPreviousMediaItem() == true -> player.seekToPreviousMediaItem()
                            }
                            launch { drop.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f)) }
                            shift.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f))
                        }
                    },
                    onDragCancel = { scope.launch { shift.animateTo(0f) }; scope.launch { drop.animateTo(0f) } },
                ) { change, drag ->
                    change.consume()
                    total += drag
                    val over = (total.y < -40.dp.toPx() && kotlin.math.abs(total.y) > kotlin.math.abs(total.x)) ||
                        (kotlin.math.abs(total.x) > size.width * 0.25f && kotlin.math.abs(total.x) > kotlin.math.abs(total.y)) ||
                        (down() && total.y > size.height * MiniBarDismiss)
                    if (over != armed) { armed = over; QeftoHaptics.threshold(haptics, over) }
                    if (kotlin.math.abs(total.x) > kotlin.math.abs(total.y)) scope.launch { shift.snapTo(total.x * 0.5f) }
                    scope.launch { drop.snapTo(if (down()) total.y else 0f) }
                }
            }
            .qeftoClickable(label = tr("Open the player: {}", state.title), shape = shape) { PlayerActivity.expand(context) }
            // rc11: floating chrome, so frosted like the tab bar under it (solid where there's no live blur).
            .chromeGlass(shape)
            .clip(shape)
            .drawBehind {
                // Progress along the bottom edge.
                val h = 2.dp.toPx()
                drawRect(Color.White.copy(alpha = 0.12f), Offset(0f, size.height - h), androidx.compose.ui.geometry.Size(size.width, h))
                drawRect(Color.White.copy(alpha = 0.85f), Offset(0f, size.height - h), androidx.compose.ui.geometry.Size(size.width * progress.floatValue, h))
            },
    ) {
        Row(Modifier.fillMaxSize().padding(start = QeftoSpace.s, end = QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
            val picture = RoundedCornerShape(10.dp)
            Box(Modifier.height(48.dp).width(if (state.video) 48.dp * state.aspect.coerceIn(0.6f, 1.78f) else 48.dp).clip(picture).background(Color.Black),
                contentAlignment = Alignment.Center) {
                // beta39: only while this screen is in front, so it can't take the picture from the full player.
                // A TextureView, so the small picture keeps its rounded corners (a SurfaceView ignores the clip).
                if (state.video && c != null) VideoSurface(c, Modifier.fillMaxSize(), MINI, androidx.lifecycle.Lifecycle.State.RESUMED, texture = true)
                else cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    ?: QeftoIcon(if (state.video) R.drawable.ic_video else R.drawable.ic_music, null, size = 22.dp, tint = Color.White.copy(alpha = 0.8f))
            }
            Column(Modifier.weight(1f)) {
                QeftoText(state.title.ifBlank { tr("Playing") }, style = Qefto.type.label, maxLines = 1)
                QeftoText(if (state.playing) tr("Playing") else tr("Paused"), style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 1)
            }
            GlassIconButton(if (state.playing) R.drawable.ic_pause else R.drawable.ic_play, if (state.playing) tr("Pause") else tr("Play"),
                { c?.run { if (isPlaying) pause() else { if (playbackState == Player.STATE_ENDED) seekTo(0); play() } } })
            GlassIconButton(R.drawable.ic_close, tr("Stop and close"), { c?.run { stop(); clearMediaItems() } }, tint = QeftoColors.Muted,
                modifier = Modifier.semantics { contentDescription = tr("Stop and close the player") })
        }
    }
}

/** rc3: how far (of the bar's height) the mini bar is pulled down before letting go closes it. */
internal const val MiniBarDismiss = 0.6f
