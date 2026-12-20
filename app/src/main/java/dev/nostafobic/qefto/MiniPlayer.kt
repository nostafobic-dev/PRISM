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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dev.nostafobic.qefto.cloud.coverFor

/** How much room the mini player takes above the tab bar. */
internal val MiniPlayerHeight = 64.dp

/** What the mini player shows of the current item. */
@Immutable
internal data class MiniState(val title: String = "", val playing: Boolean = false, val video: Boolean = false, val aspect: Float = 16f / 9,
    val uri: Uri? = null, val hasNext: Boolean = false, val hasPrevious: Boolean = false, val artwork: Int = 0) {
    companion object {
        /**
         * beta48: what to show next. Closing calls stop() (tracks and size cleared) then clearMediaItems(), and the
         * shell keeps drawing the mini player while it slides away, so a stopped or emptied player keeps the last
         * kind: a closing video stays the box instead of flashing the song bar for a frame.
         */
        fun next(previous: MiniState, p: Player): MiniState {
            val now = of(p)
            val stopped = p.playbackState == Player.STATE_IDLE || p.mediaItemCount == 0
            return if (stopped && previous.video && !now.video) now.copy(video = true, aspect = previous.aspect, title = previous.title) else now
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
            val video = size.width > 0 || p.currentTracks.groups.any { it.type == C.TRACK_TYPE_VIDEO && it.isSelected } ||
                (p.currentTracks.isEmpty && namedVideo(p.currentMediaItem))
            return MiniState(
                title = (SafeMedia.title(p.currentMediaItem) ?: p.mediaMetadata.title?.toString()).orEmpty().substringBeforeLast('.'),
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
 * sideways for the next or previous item; close, or a swipe down (rc3), stops playback.
 */
@Composable
internal fun MiniPlayer(modifier: Modifier = Modifier) {
    val progressInk = dev.nostafobic.qefto.design.Qefto.palette.let { if (it.cards != null) it.cards!!.ink else Color.White }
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
            // beta89: the picture has arrived in the floating box: the frame carried from the player can go.
            override fun onRenderedFirstFrame() = VideoHandoff.drawn()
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
    val cover by produceState<ImageBitmap?>(null, state.uri, state.video, state.artwork) {
        val uri = state.uri
        value = if (uri == null || state.video) null else runCatching {
            // beta43: a song streamed from the cloud shows the cover the player read from it, or its cloud preview.
            if (dev.nostafobic.qefto.cloud.CloudStreams.isCloud(uri)) {
                val embedded = controller?.mediaMetadata?.artworkData?.takeUnless { SafeMedia.isSafe(uri.toString()) }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    embedded?.let(PlayerArt::fromBytes) ?: dev.nostafobic.qefto.cloud.CloudStreams.cloudFor(context, uri).coverFor(uri)
                }?.asImageBitmap()
            } else Thumbnails.load(context, LibraryItem(uri, state.title, "audio/*", 0, 0, ""))
        }.getOrNull()
    }
    // beta47 (owner, like YouTube): a video floats in a box of its own shape; songs keep the bar below.
    if (state.video && c != null) { FloatingVideo(c, state, { progress.floatValue }, modifier); return }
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
                            launch { drop.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 420f)) }
                            shift.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 420f))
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
            .qeftoClickable(label = "Open the player: ${state.title}", shape = shape) { PlayerActivity.expand(context) }
            // rc11: floating chrome, so frosted like the tab bar under it (solid where there's no live blur).
            .chromeGlass(shape)
            .clip(shape)
            .drawBehind {
                // Progress along the bottom edge (2.1.0 rc3 list part 7: on a light card's colour, in the card's ink).
                val h = 2.dp.toPx()
                drawRect(progressInk.copy(alpha = 0.12f), Offset(0f, size.height - h), androidx.compose.ui.geometry.Size(size.width, h))
                drawRect(progressInk.copy(alpha = 0.85f), Offset(0f, size.height - h), androidx.compose.ui.geometry.Size(size.width * progress.floatValue, h))
            },
    ) {
        Row(Modifier.fillMaxSize().padding(start = QeftoSpace.s, end = QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) { dev.nostafobic.qefto.design.OnCard {
            val picture = RoundedCornerShape(10.dp)
            Box(Modifier.height(48.dp).width(if (state.video) 48.dp * state.aspect.coerceIn(0.6f, 1.78f) else 48.dp).clip(picture).background(Color.Black),
                contentAlignment = Alignment.Center) {
                // beta39: only while this screen is in front, so it can't take the picture from the full player.
                if (state.video && c != null) VideoSurface(c, Modifier.fillMaxSize(), MINI, androidx.lifecycle.Lifecycle.State.RESUMED)
                else cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    ?: QeftoIcon(if (state.video) R.drawable.ic_video else R.drawable.ic_music, null, size = 22.dp, tint = Color.White.copy(alpha = 0.8f))
            }
            Column(Modifier.weight(1f)) {
                QeftoText(state.title.ifBlank { "Playing" }, style = Qefto.type.label, maxLines = 1)
                QeftoText(if (state.playing) "Playing" else "Paused", style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 1)
            }
            GlassIconButton(if (state.playing) R.drawable.ic_pause else R.drawable.ic_play, if (state.playing) "Pause" else "Play",
                { c?.run { if (isPlaying) pause() else { if (playbackState == Player.STATE_ENDED) seekTo(0); play() } } })
            GlassIconButton(R.drawable.ic_close, "Stop and close", { c?.run { stop(); clearMediaItems() } }, tint = QeftoColors.Muted,
                modifier = Modifier.semantics { contentDescription = "Stop and close the player" })
        }}
    }
}

/** rc3: how far (of the bar's height) a song's mini bar is pulled down before letting go closes it. */
internal const val MiniBarDismiss = 0.6f

/**
 * beta47: where the floating video box sits, shared with the player so the video can shrink exactly onto it (and grow
 * out of it). It's in the bottom corner above the tab bar (the shell's mini player slot), [Margin] from the side.
 */
internal object MiniBox {
    val Margin = 16.dp
    /**
     * From the bottom of the screen, above the navigation bar: the shell's tab bar clearance less a small gap. 2.1.0 rc3
     * list, part 3: the shell sets it as it places the box (the Meniscus bar stands 22 dp higher than the glass one).
     */
    @Volatile var Lift = 82.dp
    /** Part 3: the box's picture, so the player can take its latest frame as it takes over ([PlayerMorph]). */
    @Volatile var view: java.lang.ref.WeakReference<android.view.View>? = null
    val shape get() = RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.media)
    /** The left corner instead of the right, after it was dragged there. */
    @Volatile var start = false
    /** When the player last handed over to it (the box then appears in place, without its own entrance). */
    @Volatile var handoff = 0L
    fun handedOver() = android.os.SystemClock.uptimeMillis() - handoff < 1_500
    /**
     * beta95 (owner: full screen → minimize "still not seamless… needs some finishing touch"): the player's picture is on
     * its way into the box. The box stays unseen until it lands (its black square showed under the moving picture).
     */
    var incoming by mutableStateOf(false)

    /**
     * rc37 (owner, with a recording: full screen → minimize "there is no animation/transition while switching"): when
     * the player last left full screen for the box (uptime ms; 0: never). The screen's turn stays a cut (N-304); after
     * it, the box glides into its corner from where the upright player shows the video, instead of fading in where it
     * is (its entrance, paused while the player covered the page, finished there).
     */
    var landing by androidx.compose.runtime.mutableLongStateOf(0L)
    fun landingFresh(at: Long) = at > 0L && android.os.SystemClock.uptimeMillis() - at < 1_500

    /** rc37: the glide, as the player grows out of the box (the same spring, the other way). */
    val LandSpring get() = dev.nostafobic.qefto.design.fineSpring(dampingRatio = 0.86f, stiffness = 260f)

    /** rc37: where the glide starts: a video of [aspect] as the upright player shows it, fitted in the [width]×[height] px window, in its middle. */
    fun uprightRect(width: Float, height: Float, aspect: Float): androidx.compose.ui.geometry.Rect {
        val a = aspect.coerceIn(0.5f, 2.4f)
        var w = width
        var h = w / a
        if (h > height) { h = height; w = h * a }
        return androidx.compose.ui.geometry.Rect(width / 2f - w / 2f, height / 2f - h / 2f, width / 2f + w / 2f, height / 2f + h / 2f)
    }

    /** The box for a video of [aspect] on a screen [screenWidth] wide: about half the width, never taller than 200 dp. */
    fun size(screenWidth: androidx.compose.ui.unit.Dp, aspect: Float): androidx.compose.ui.unit.DpSize {
        val a = aspect.coerceIn(0.5f, 2.4f)
        var w = (screenWidth * 0.46f).coerceIn(150.dp, 260.dp)
        var h = w / a
        if (h > 200.dp) { h = 200.dp; w = h * a }
        return androidx.compose.ui.unit.DpSize(w, h)
    }

    /** The box's place in window pixels, on a [width]×[height] px window with [bottomInset] px of navigation bar. */
    fun rect(width: Float, height: Float, bottomInset: Float, aspect: Float, density: androidx.compose.ui.unit.Density): androidx.compose.ui.geometry.Rect =
        with(density) {
            // Part 3: the shell's slot is the screen less [Margin] each side, and the box is sized from that.
            val size = size(width.toDp() - Margin * 2, aspect)
            val w = size.width.toPx()
            val h = size.height.toPx()
            val left = if (start) Margin.toPx() else width - Margin.toPx() - w
            val bottom = height - bottomInset - Lift.toPx()
            androidx.compose.ui.geometry.Rect(left, bottom - h, left + w, bottom)
        }
}

/**
 * beta47 (owner, like YouTube's): the video floating in a rounded box of its own shape. Tap or swipe up: the player
 * grows out of it. Drag it sideways: it moves to the other corner. Drag it down: it closes. Pause and close sit on it.
 *
 * 2.1.0 rc3 list, part 3 (owner's item 11: "the box's way back is jumpy", "reopening jumps"; N-335): opening follows
 * the same path as minimizing ([PlayerMorph]), drawn here at once, the app going dark under it, while the player starts;
 * the player then takes over from wherever the box has got to, at the same pace, and hides it. A swipe up moves the
 * box along that path under the finger, its top with the finger.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun FloatingVideo(c: Player, state: MiniState, progress: () -> Float, modifier: Modifier) {
    val context = LocalContext.current
    val haptics = LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scope = rememberCoroutineScope()
    var start by remember { mutableStateOf(MiniBox.start) }
    val drag = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val gone = remember { Animatable(0f) }
    val appear = remember { Animatable(if (MiniBox.handedOver()) 1f else 0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 0.72f, stiffness = 420f)) }
    // rc37: just after the player left full screen, the box starts at the upright player's place (0) and glides in (1).
    val landing = MiniBox.landing
    val land = remember(landing) { Animatable(if (MiniBox.landingFresh(landing)) 0f else 1f) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(land) {
        if (land.value >= 1f) return@LaunchedEffect
        appear.snapTo(1f)
        // Once the page is in front (Android's cut made), not while it waits behind the player.
        lifecycle.currentStateFlow.first { it.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) }
        land.animateTo(1f, MiniBox.LandSpring)
        // Landed: a page made again later (the phone turned) shows the box in place.
        if (MiniBox.landing == landing) MiniBox.landing = 0L
    }
    var bounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var picture by remember { mutableStateOf<android.view.View?>(null) }
    val screen = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBarsIgnoringVisibility.getTop(density).toFloat()
    // Part 3: where the box is on its way to the player's page (1: in its corner; 0: the picture's place on the page).
    val morph = remember { Animatable(1f) }
    val pageRect = { PlayerMorph.pageRect(screen.width.toFloat(), screen.height.toFloat(), statusTop, state.aspect, density) }
    var opening by remember { mutableStateOf(false) }
    // The player has taken over (it hides the box) or is shrinking into it: the box rests in its corner, unseen.
    val hidden = MiniBox.incoming
    LaunchedEffect(hidden) {
        if (hidden) { opening = false; morph.snapTo(1f); PlayerMorph.rest() }
    }
    // The box's own marks come in once the player has handed over to it (they're not on the player's picture).
    val marks = remember { Animatable(if (hidden) 0f else 1f) }
    LaunchedEffect(hidden) { if (hidden) marks.snapTo(0f) else marks.animateTo(1f, tween(220)) }
    DisposableEffect(Unit) { onDispose { PlayerMorph.rest() } }
    /** The path's black over the app and the page's colour under the picture, for the shell to draw under the box. */
    fun shade(q: Float) {
        val rect = PlayerMorph.rect(q, pageRect(), bounds)
        PlayerMorph.scrimShown = if (q < 1f) PlayerMorph.scrim(q) else 0f
        PlayerMorph.panelTop = rect.bottom
        PlayerMorph.panelShown = if (q < 1f) PlayerMorph.page(q) else 0f
    }
    /**
     * Opens the player, the box carrying on along the path from where it is ([velocity]: q a second, negative towards
     * the page) until the player takes over. The box's last frame goes with it (VideoHandoff), so the player's picture
     * never starts black.
     */
    val open = { velocity: Float ->
        if (!opening) {
            opening = true
            QeftoHaptics.select(haptics)
            val rest = bounds
            val view = picture
            if (view != null) VideoHandoff.capture(view, 640) { still -> VideoHandoff.keep(still); PlayerActivity.expand(context, rest, state.aspect) }
            else PlayerActivity.expand(context, rest, state.aspect)
            scope.launch {
                drag.snapTo(Offset.Zero)
                PlayerMorph.write(morph.value, velocity)
                morph.animateTo(0f, PlayerMorph.openSpring(), initialVelocity = velocity) { PlayerMorph.write(value, this.velocity); shade(value) }
                // At the page's place: wait for the player there; if it never comes, back into the corner.
                delay(2_500)
                if (opening && !MiniBox.incoming) {
                    opening = false
                    morph.animateTo(1f, MiniBox.LandSpring) { shade(value) }
                    PlayerMorph.rest()
                }
            }
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val box = MiniBox.size(maxWidth, state.aspect)
        val travel = with(density) { (maxWidth - box.width).toPx() }
        val shape = MiniBox.shape
        /** How far up the path a drag of [y] px (negative: up) has taken the box, as q. */
        fun along(y: Float): Float {
            val reach = (bounds.top - pageRect().top).coerceAtLeast(1f)
            return (1f + y / reach).coerceIn(0f, 1f)
        }
        Box(Modifier.align(if (start) Alignment.BottomStart else Alignment.BottomEnd).size(box.width, box.height)
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .graphicsLayer {
                val t = land.value
                if (t < 1f) {
                    // rc37: gliding in from the upright player's place, the corners rounding and the shadow coming as it lands.
                    val b = bounds
                    if (b.width <= 0f || b.height <= 0f) { alpha = 0f; return@graphicsLayer }
                    val from = MiniBox.uprightRect(screen.width.toFloat(), screen.height.toFloat(), b.width / b.height)
                    val grown = from.width / b.width
                    val s = grown + (1f - grown) * t
                    translationX = (from.center.x - b.center.x) * (1f - t)
                    translationY = (from.center.y - b.center.y) * (1f - t)
                    scaleX = s; scaleY = s
                    this.shape = RoundedCornerShape(QeftoRadius.media.toPx() * t / s); clip = true
                    shadowElevation = 14.dp.toPx() * t
                    return@graphicsLayer
                }
                val q = morph.value
                if (q < 1f && bounds.width > 0f && bounds.height > 0f) {
                    // Part 3: on the path to the player's page, the corners squaring as it grows.
                    val r = PlayerMorph.rect(q, pageRect(), bounds)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    scaleX = r.width / bounds.width
                    scaleY = r.height / bounds.height
                    translationX = r.left - bounds.left
                    translationY = r.top - bounds.top
                    this.shape = RoundedCornerShape(PlayerMorph.radius(q, this) / scaleX.coerceAtLeast(0.01f)); clip = true
                    shadowElevation = 14.dp.toPx() * q
                    alpha = if (hidden) 0f else 1f
                    return@graphicsLayer
                }
                translationX = drag.value.x
                translationY = drag.value.y + gone.value * box.height.toPx()
                val s = 0.82f + 0.18f * appear.value
                scaleX = s; scaleY = s
                alpha = if (hidden) 0f else appear.value * (1f - gone.value)
                shadowElevation = if (hidden) 0f else 14.dp.toPx() * (1f - gone.value)
                this.shape = shape; clip = true
            }
            .background(Color.Black)
            .pointerInput(c) {
                var armed = false
                // Whether this drag moves the box up its path (it went up first) rather than sideways or down, and how far.
                var up = false
                var upBy = 0f
                val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                detectDragGestures(
                    onDragStart = { up = false; upBy = 0f; speed.resetTracking() },
                    onDragEnd = {
                        val (x, y) = drag.value
                        val v = speed.calculateVelocity().y
                        scope.launch {
                            when {
                                up -> {
                                    // Up a fifth of the way, or flicked up: the player opens from here; else back down.
                                    val reach = (bounds.top - pageRect().top).coerceAtLeast(1f)
                                    val flick = v <= -PlayerMorph.FLICK_DP_S * density.density && morph.value < 0.98f
                                    if (v < PlayerMorph.FLICK_DP_S * density.density && (morph.value <= 1f - PlayerMorph.SHARE || flick)) open((v / reach).coerceAtMost(0f))
                                    else { morph.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 420f)) { shade(value) }; PlayerMorph.rest() }
                                }
                                // Down: away it goes, and playback stops.
                                y > box.height.toPx() * 0.55f -> {
                                    gone.animateTo(1f, tween(180))
                                    c.stop(); c.clearMediaItems()
                                }
                                // Past the middle: the other corner.
                                kotlin.math.abs(x) > travel / 2 -> {
                                    val toStart = x < 0 && !start
                                    val toEnd = x > 0 && start
                                    if (toStart || toEnd) {
                                        start = !start; MiniBox.start = start
                                        drag.snapTo(Offset(if (toStart) x + travel else x - travel, y))
                                    }
                                    drag.animateTo(Offset.Zero, spring(dampingRatio = 0.75f, stiffness = 360f))
                                }
                                else -> drag.animateTo(Offset.Zero, spring(dampingRatio = 0.75f, stiffness = 420f))
                            }
                            armed = false
                        }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(Offset.Zero) }; scope.launch { if (!opening) { morph.animateTo(1f) { shade(value) }; PlayerMorph.rest() } } },
                ) { change, delta ->
                    change.consume()
                    if (opening) return@detectDragGestures
                    speed.addPosition(change.uptimeMillis, change.position)
                    val next = drag.value + delta
                    if (!up && drag.value == Offset.Zero && delta.y < 0f && -delta.y > kotlin.math.abs(delta.x)) up = true
                    if (up) {
                        // The box goes up its path, its top with the finger.
                        upBy = (upBy + delta.y).coerceAtMost(0f)
                        val q = along(upBy)
                        val over = q <= 1f - PlayerMorph.SHARE
                        if (over != armed) { armed = over; QeftoHaptics.threshold(haptics, over) }
                        scope.launch { morph.snapTo(q); shade(q) }
                        return@detectDragGestures
                    }
                    val over = next.y > box.height.toPx() * 0.55f || kotlin.math.abs(next.x) > travel / 2
                    if (over != armed) { armed = over; QeftoHaptics.threshold(haptics, over) }
                    scope.launch { drag.snapTo(next) }
                }
            }
            .pointerInput(c) { detectTapGestures(onTap = { open(0f) }) }
            .semantics { contentDescription = "Open the player: ${state.title}" }) {
            // beta39: only while this screen is in front; beta47: a TextureView, so the rounded corners hold.
            VideoSurface(c, Modifier.fillMaxSize(), MINI, androidx.lifecycle.Lifecycle.State.RESUMED, texture = true,
                onView = { picture = it; MiniBox.view = java.lang.ref.WeakReference(it) })
            // beta89: the player's last frame, until the box has its own (no black moment after minimizing).
            HandoffStill(Modifier.fillMaxSize())
            // rc37: the box's own marks come in over the last part of the glide (they'd be drawn grown before). Part 3:
            // they go as it opens and come in once the player has handed over to it.
            Box(Modifier.fillMaxSize().graphicsLayer {
                alpha = ((land.value - 0.6f) / 0.4f).coerceIn(0f, 1f) * ((morph.value - 0.8f) / 0.2f).coerceIn(0f, 1f) * marks.value
            }) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent, Color(0x55000000)))))
            // 2.1.0 buttons (N-340): rounded squares that tint when pressed (were squishing circles).
            Box(Modifier.align(Alignment.Center).size(40.dp).background(Color(0x66000000), RoundedCornerShape(QeftoRadius.button))
                .buttonClickable(RoundedCornerShape(QeftoRadius.button), label = if (state.playing) "Pause" else "Play", ink = Color.White) {
                    c.run { if (isPlaying) pause() else { if (playbackState == Player.STATE_ENDED) seekTo(0); play() } }
                }.semantics { contentDescription = if (state.playing) "Pause" else "Play" }, contentAlignment = Alignment.Center) {
                if (state.playing) QeftoIcon(R.drawable.ic_pause, null, size = 20.dp, tint = Color.White)
                else dev.nostafobic.qefto.design.PlayGlyph(20.dp, Color.White)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp).background(Color(0x66000000), RoundedCornerShape(8.dp))
                .buttonClickable(RoundedCornerShape(8.dp), label = "Stop and close the player", ink = Color.White) {
                    scope.launch { gone.animateTo(1f, tween(160)); c.stop(); c.clearMediaItems() }
                }.semantics { contentDescription = "Stop and close the player" }, contentAlignment = Alignment.Center) {
                QeftoIcon(R.drawable.ic_close, null, size = 14.dp, tint = Color.White)
            }
            // Progress along the bottom edge.
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).drawBehind {
                drawRect(Color.White.copy(alpha = 0.22f))
                drawRect(Color.White, size = androidx.compose.ui.geometry.Size(size.width * progress(), size.height))
            })
            }
        }
    }
}
