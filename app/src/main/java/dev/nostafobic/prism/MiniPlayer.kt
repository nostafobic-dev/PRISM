package dev.nostafobic.prism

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
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismHaptics
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How much room the mini player takes above the tab bar. */
internal val MiniPlayerHeight = 64.dp

/** What the mini player shows of the current item. */
@Immutable
private data class MiniState(val title: String = "", val playing: Boolean = false, val video: Boolean = false, val aspect: Float = 16f / 9,
    val uri: Uri? = null, val hasNext: Boolean = false, val hasPrevious: Boolean = false, val artwork: Int = 0) {
    companion object {
        fun of(p: Player): MiniState {
            val size = p.videoSize
            val video = size.width > 0 || p.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected }
            return MiniState(
                title = p.mediaMetadata.title?.toString().orEmpty().substringBeforeLast('.'),
                playing = p.isPlaying, video = video,
                aspect = if (size.width > 0 && size.height > 0) (size.width * size.pixelWidthHeightRatio / size.height).coerceIn(0.5f, 2.4f) else 16f / 9,
                uri = p.currentMediaItem?.mediaId?.let(Uri::parse),
                hasNext = p.hasNextMediaItem(), hasPrevious = p.hasPreviousMediaItem(),
                artwork = p.mediaMetadata.artworkData?.size ?: 0,
            )
        }
    }
}

/**
 * The mini player (beta21), above the tab bar while something plays outside the player, like YouTube's: the video
 * itself (or the song's cover), its name, play/pause and close. Tap or swipe up to open the player again; swipe
 * sideways for the next or previous item; close stops playback.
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
        val listener = object : Player.Listener { override fun onEvents(player: Player, events: Player.Events) { state = MiniState.of(player) } }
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
    val cover by produceState<ImageBitmap?>(null, state.uri, state.video, state.artwork) {
        val uri = state.uri
        value = if (uri == null || state.video) null else runCatching {
            // beta43: a song streamed from the cloud shows the cover the player read from it, or its cloud preview.
            if (dev.nostafobic.prism.cloud.CloudStreams.isCloud(uri)) {
                val embedded = controller?.mediaMetadata?.artworkData
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    embedded?.let(PlayerArt::fromBytes) ?: dev.nostafobic.prism.cloud.Cloud.get(context).coverFor(uri)
                }?.asImageBitmap()
            } else Thumbnails.load(context, LibraryItem(uri, state.title, "audio/*", 0, 0, ""))
        }.getOrNull()
    }
    val shift = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(PrismRadius.tile)
    Box(
        modifier.fillMaxWidth().height(MiniPlayerHeight)
            .graphicsLayer { translationX = shift.value; alpha = 1f - (kotlin.math.abs(shift.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.6f) }
            .pointerInput(c) {
                var total = Offset.Zero
                var armed = false
                detectDragGestures(
                    onDragStart = { total = Offset.Zero; armed = false },
                    onDragEnd = {
                        val player = c
                        scope.launch {
                            when {
                                total.y < -40.dp.toPx() && kotlin.math.abs(total.y) > kotlin.math.abs(total.x) -> PlayerActivity.expand(context)
                                total.x < -size.width * 0.25f && player?.hasNextMediaItem() == true -> player.seekToNextMediaItem()
                                total.x > size.width * 0.25f && player?.hasPreviousMediaItem() == true -> player.seekToPreviousMediaItem()
                            }
                            shift.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 420f))
                        }
                    },
                    onDragCancel = { scope.launch { shift.animateTo(0f) } },
                ) { change, drag ->
                    change.consume()
                    total += drag
                    val over = (total.y < -40.dp.toPx() && kotlin.math.abs(total.y) > kotlin.math.abs(total.x)) ||
                        (kotlin.math.abs(total.x) > size.width * 0.25f && kotlin.math.abs(total.x) > kotlin.math.abs(total.y))
                    if (over != armed) { armed = over; PrismHaptics.threshold(haptics, over) }
                    if (kotlin.math.abs(total.x) > kotlin.math.abs(total.y)) scope.launch { shift.snapTo(total.x * 0.5f) }
                }
            }
            .prismClickable(label = "Open the player: ${state.title}", shape = shape) { PlayerActivity.expand(context) }
            .glass(shape, Prism.glass)
            .clip(shape)
            .drawBehind {
                // Progress along the bottom edge.
                val h = 2.dp.toPx()
                drawRect(Color.White.copy(alpha = 0.12f), Offset(0f, size.height - h), androidx.compose.ui.geometry.Size(size.width, h))
                drawRect(Color.White.copy(alpha = 0.85f), Offset(0f, size.height - h), androidx.compose.ui.geometry.Size(size.width * progress.floatValue, h))
            },
    ) {
        Row(Modifier.fillMaxSize().padding(start = PrismSpace.s, end = PrismSpace.xs), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            val picture = RoundedCornerShape(10.dp)
            Box(Modifier.height(48.dp).width(if (state.video) 48.dp * state.aspect.coerceIn(0.6f, 1.78f) else 48.dp).clip(picture).background(Color.Black),
                contentAlignment = Alignment.Center) {
                // beta39: only while this screen is in front, so it can't take the picture from the full player.
                if (state.video && c != null) VideoSurface(c, Modifier.fillMaxSize(), MINI, androidx.lifecycle.Lifecycle.State.RESUMED)
                else cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    ?: PrismIcon(if (state.video) R.drawable.ic_video else R.drawable.ic_music, null, size = 22.dp, tint = Color.White.copy(alpha = 0.8f))
            }
            Column(Modifier.weight(1f)) {
                PrismText(state.title.ifBlank { "Playing" }, style = Prism.type.label, maxLines = 1)
                PrismText(if (state.playing) "Playing" else "Paused", style = Prism.type.caption, color = PrismColors.Muted, maxLines = 1)
            }
            GlassIconButton(if (state.playing) R.drawable.ic_pause else R.drawable.ic_play, if (state.playing) "Pause" else "Play",
                { c?.run { if (isPlaying) pause() else { if (playbackState == Player.STATE_ENDED) seekTo(0); play() } } })
            GlassIconButton(R.drawable.ic_close, "Stop and close", { c?.run { stop(); clearMediaItems() } }, tint = PrismColors.Muted,
                modifier = Modifier.semantics { contentDescription = "Stop and close the player" })
        }
    }
}
