package dev.nostafobic.prism.design

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.onClick
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * Media controls (docs/DESIGN.md → Player). Everything that moves with playback (position, buffer, the
 * scrubbing thumb) is read inside draw or layout lambdas, so a playing file never recomposes the screen.
 */

/**
 * Seek bar for media. Tap or drag anywhere; while a finger is down the track thickens, the thumb grows and a
 * glass bubble shows the time under it. The seek happens on release, so dragging doesn't hammer the decoder.
 *
 * [position], [duration] and [buffered] are read only while drawing.
 */
@Composable
fun GlassSeekBar(
    position: () -> Long,
    duration: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    buffered: () -> Long = { 0L },
    onScrubbing: (Boolean) -> Unit = {},
    label: (Long) -> String = { "" },
    /** Ink on the page (follows the theme); white over video. */
    color: Color = PrismColors.White,
    /** beta90: a small picture of the video at a time, shown above the time while scrubbing (seek previews). */
    preview: (suspend (Long) -> androidx.compose.ui.graphics.ImageBitmap?)? = null,
) {
    var scrub by remember { mutableStateOf<Float?>(null) }
    val grow by animateFloatAsState(if (scrub != null) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "Seek grow")
    val view = LocalView.current
    val fraction = { scrub ?: duration().let { d -> if (d > 0) (position().toFloat() / d).coerceIn(0f, 1f) else 0f } }
    fun finish() {
        val f = scrub ?: return
        val d = duration()
        if (d > 0) onSeek((f * d).toLong())
        scrub = null; onScrubbing(false)
    }
    BoxWithConstraints(
        modifier.fillMaxWidth().height(36.dp)
            .semantics {
                contentDescription = "Position"
                val d = duration()
                if (d > 0) {
                    stateDescription = label(position())
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction(), 0f..1f)
                    setProgress { onSeek((it.coerceIn(0f, 1f) * d).toLong()); true }
                }
            }
            // beta37: one handler from press to release. There used to be a tap handler and a drag handler; once the
            // finger moved, the drag took over, the tap gave up and ended the scrub, and the drag then ignored every
            // move, so the thumb stopped following the finger. Every change is consumed, so the swipe-down that
            // shrinks the player (or a sideways swipe) can't take the gesture over either.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (duration() <= 0) return@awaitEachGesture
                    down.consume()
                    scrub = (down.position.x / size.width).coerceIn(0f, 1f); onScrubbing(true)
                    var last = -1f
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) { change.consume(); break }
                            if (change.positionChanged()) {
                                change.consume()
                                val v = (change.position.x / size.width).coerceIn(0f, 1f)
                                if ((v == 0f || v == 1f) && v != last) PrismHaptics.tick(view)
                                last = v; scrub = v
                            }
                        }
                    } finally { finish() }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val width = maxWidth
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val g = grow
            val h = (4.dp + 4.dp * g).toPx()
            val y = (size.height - h) / 2
            val r = CornerRadius(h / 2)
            val f = fraction()
            val d = duration()
            drawRoundRect(color.copy(alpha = 0.16f), Offset(0f, y), Size(size.width, h), r)
            if (d > 0) {
                val b = (buffered().toFloat() / d).coerceIn(f, 1f)
                drawRoundRect(color.copy(alpha = 0.22f), Offset(0f, y), Size(size.width * b, h), r)
            }
            drawRoundRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.55f), color), endX = size.width * f.coerceAtLeast(0.01f)),
                Offset(0f, y), Size(size.width * f, h), r)
            val cx = size.width * f
            val radius = (6.dp + 5.dp * g).toPx()
            drawCircle(color.copy(alpha = 0.18f * g), radius * 2f, Offset(cx.coerceIn(radius, size.width - radius), size.height / 2))
            drawCircle(color, radius, Offset(cx.coerceIn(radius, size.width - radius), size.height / 2))
        }
        // The time bubble follows the thumb while scrubbing.
        if (scrub != null) {
            val text = label(((scrub ?: 0f) * duration()).toLong())
            Box(
                Modifier
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints.copy(minWidth = 0))
                        val x = ((scrub ?: 0f) * width.toPx() - p.width / 2f).roundToInt().coerceIn(0, (width.toPx() - p.width).roundToInt().coerceAtLeast(0))
                        layout(constraints.maxWidth, 0) { p.placeRelative(x, -(p.height + 14.dp.roundToPx())) }
                    }
                    .graphicsLayer { alpha = grow; val s = 0.85f + 0.15f * grow; scaleX = s; scaleY = s }
                    .background(color, RoundedCornerShape(PrismRadius.chip))
                    .padding(horizontal = PrismSpace.m, vertical = PrismSpace.xs + 2.dp),
            ) { PrismText(text, style = Prism.type.label, color = if (color.luminance() > 0.5f) Color(0xFF0E0E10) else Color.White, maxLines = 1) }
            // beta90: the picture at that time, above the time bubble (its own place, so it never covers the bar).
            if (preview != null) Box(
                Modifier
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val x = ((scrub ?: 0f) * width.toPx() - p.width / 2f).roundToInt().coerceIn(0, (width.toPx() - p.width).roundToInt().coerceAtLeast(0))
                        layout(constraints.maxWidth, 0) { p.placeRelative(x, -(p.height + 14.dp.roundToPx() + 66.dp.roundToPx())) }
                    }
                    .graphicsLayer { alpha = grow },
            ) { SeekPreviewSlot(preview, { ((scrub ?: 0f) * duration()).toLong() }) }
        }
    }
}

/** A time label that recomposes on its own, not with the screen around it. */
@Composable
fun MediaTime(ms: () -> Long, format: (Long) -> String, modifier: Modifier = Modifier, color: Color = PrismColors.Muted) {
    PrismText(format(ms()), modifier, style = Prism.type.caption.copy(fontFeatureSettings = "tnum"), color = color, maxLines = 1)
}

/**
 * The big play/pause disc: polished silver like a primary button, the glyph swapping with a quick spring. A
 * press sinks it further than ordinary buttons.
 */
@Composable
fun TransportButton(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 74.dp, glass: Boolean = false) {
    val swap = remember { Animatable(1f) }
    var shown by remember { mutableStateOf(playing) }
    LaunchedEffect(playing) {
        if (shown == playing) return@LaunchedEffect
        swap.animateTo(0f, tween(90))
        shown = playing
        swap.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 900f))
    }
    val label = if (playing) "Pause" else "Play"
    // On the page: the theme's solid pill colour (black on light, white on dark). Over video: dark glass, any theme.
    val accent = PrismColors.Accent
    val surface = if (glass) Modifier.background(Color(0x59000000), CircleShape).border(1.dp, Color(0x33FFFFFF), CircleShape)
    else Modifier.background(accent, CircleShape)
    Box(
        modifier.size(size)
            .drawBehind { if (!glass) drawCircle(accent.copy(alpha = 0.08f), this.size.minDimension * 0.62f) }
            .prismClickable(label = label, depth = 0.9f, haptic = true, shape = CircleShape, onClick = onClick)
            .then(surface)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        PrismIcon(
            if (shown) dev.nostafobic.prism.R.drawable.ic_pause else dev.nostafobic.prism.R.drawable.ic_play, null,
            Modifier.graphicsLayer { val s = 0.6f + 0.4f * swap.value; scaleX = s; scaleY = s; alpha = swap.value }
                .then(if (!shown) Modifier.offset(x = size * 0.025f) else Modifier),
            size = size * 0.4f, tint = if (glass) Color.White else PrismColors.OnAccent,
        )
    }
}

/**
 * A borderless media icon button (transport rows, overlays). [active] adds the spectrum-lit dot below the icon
 * used for repeat and shuffle.
 */
@Composable
fun MediaButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = MinTouch,
    iconSize: Dp = 26.dp,
    active: Boolean? = null,
    enabled: Boolean = true,
    tint: Color = PrismColors.White,
    scrim: Boolean = false,
) {
    val on = active == true
    val color by androidx.compose.animation.animateColorAsState(
        when { !enabled -> PrismColors.Faint; active == false -> PrismColors.Muted; on -> PrismColors.Cyan; else -> tint }, label = "Media tint",
    )
    // beta27: the ring and pop on every player button, so each tap visibly lands.
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val view = androidx.compose.ui.platform.LocalView.current
    Box(
        modifier.size(size)
            .tapPulse(source, color = if (tint == Color.White) Color.White else null)
            .liquidPress(source, 0.86f)
            .clickable(source, remember { ShapedPressIndication(CircleShape) }, enabled = enabled, onClickLabel = label,
                role = androidx.compose.ui.semantics.Role.Button) { if (active != null) PrismHaptics.press(view) else PrismHaptics.tick(view); onClick() }
            .then(if (scrim) Modifier.background(Color(0x47000000), CircleShape) else Modifier)
            .semantics { contentDescription = label; if (active != null) stateDescription = if (on) "On" else "Off" },
        contentAlignment = Alignment.Center,
    ) {
        PrismIcon(icon, null, size = iconSize, tint = color, modifier = Modifier.tapPop(source))
        if (active != null) {
            val dot by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "Media dot")
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(4.dp)
                .graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }.background(PrismColors.Cyan, CircleShape))
        }
    }
}

/**
 * Loading, for the player and the picture viewer. beta89 (owner: "the spinning bar of the video player is old fashioned";
 * chose the PRISM mark): the mark's four pieces on a soft glass disc, lit one after another clockwise in the theme's
 * accent (its next bright colour where the accent is too dark to read over a picture, like Light's black), each
 * swelling a little as the light reaches it. [color] is the unlit pieces'. With reduced motion it's the still mark.
 */
@Composable
fun PrismSpinner(modifier: Modifier = Modifier, size: Dp = 44.dp, color: Color = Color.White) {
    val reduced = rememberReducedMotion()
    val palette = Prism.palette
    val lit = brightAccent()
    val light = if (reduced) null else rememberInfiniteTransition(label = "Spinner").animateFloat(
        0f, 4f, infiniteRepeatable(tween(SPIN_MS, easing = LinearEasing)), label = "Light",
    )
    Canvas(modifier.size(size).semantics { contentDescription = "Loading" }) {
        val r = this.size.minDimension / 2f
        // The disc: a soft dark glass so the mark reads over any picture, with a faint rim.
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.26f)), center, r), r)
        drawCircle(Color.White.copy(alpha = 0.12f), r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        val glyph = this.size.minDimension * 0.54f
        val unit = glyph / 100f
        val origin = Offset((this.size.width - glyph) / 2f, (this.size.height - glyph) / 2f)
        val at = light?.value ?: -1f
        translate(origin.x, origin.y) {
            PrismMark.clockwise.forEachIndexed { c, piece ->
                val on = if (at < 0f) 0.5f else sideLight(at, c).let { it * it * (3f - 2f * it) }
                val centroid = PrismMark.centroids[piece]
                val away = (centroid - Offset(50f, 50f)) * (0.07f * on)
                val grow = 1f + 0.12f * on
                withTransform({
                    translate(away.x * unit, away.y * unit)
                    scale(unit, unit, pivot = Offset.Zero)
                    scale(grow, grow, pivot = centroid)
                }) { drawPath(PrismMark.paths[piece], androidx.compose.ui.graphics.lerp(color.copy(alpha = 0.32f), lit, on)) }
            }
        }
    }
}

/**
 * beta89: the theme's accent where it reads over a picture, else its next bright colour (Light's accent is black):
 * for the spinner and the watched bar on video cards.
 */
@Composable
fun brightAccent(): Color {
    val palette = Prism.palette
    return remember(palette) {
        listOf(palette.accent, palette.blue, palette.violet, palette.orange, palette.rose).firstOrNull { it.luminance() > 0.2f } ?: Color.White
    }
}

/** One turn of the light round the mark's four pieces. */
private const val SPIN_MS = 1_200

/** Four bouncing bars that mark the item that's playing; they rest when paused or with reduced motion. */
@Composable
fun NowPlayingBars(playing: Boolean, modifier: Modifier = Modifier, color: Color = PrismColors.Cyan) {
    val reduced = rememberReducedMotion()
    val phase = if (reduced || !playing) null else rememberInfiniteTransition(label = "Bars").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart), label = "Bars phase",
    )
    Canvas(modifier.size(16.dp)) {
        val w = size.width / 7
        val t = phase?.value ?: -1f
        for (i in 0 until 4) {
            val level = if (t < 0) 0.35f + 0.12f * (i % 2) else
                0.25f + 0.75f * ((kotlin.math.sin((t + i * 0.27f) * 2 * Math.PI).toFloat() + 1f) / 2f)
            val h = size.height * level
            drawRoundRect(color, Offset(i * w * 2, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}

/**
 * A level pill (brightness, volume) shown while a vertical swipe changes it. [level] is read while drawing.
 */
@Composable
fun LevelPill(@DrawableRes icon: Int, level: () -> Float, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(
        modifier.background(Color(0xB3000000), RoundedCornerShape(50)).padding(horizontal = PrismSpace.m, vertical = PrismSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PrismSpace.s),
    ) {
        PrismIcon(icon, null, size = 18.dp, tint = Color.White)
        Canvas(Modifier.size(width = 120.dp, height = 6.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Color(0x33FFFFFF), cornerRadius = r)
            drawRoundRect(Color.White, size = Size(size.width * level().coerceIn(0f, 1f), size.height), cornerRadius = r)
        }
    }
}

/**
 * beta46: the playing position as a thin line, for looking only (the locked player). Reads the clock while drawing,
 * so only this line redraws as the video plays.
 */
@Composable
fun MediaProgress(position: () -> Long, duration: () -> Long, modifier: Modifier = Modifier, buffered: () -> Long = { 0L }, color: Color = Color.White) {
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        val d = duration().coerceAtLeast(1)
        val f = (position().toFloat() / d).coerceIn(0f, 1f)
        val b = (buffered().toFloat() / d).coerceIn(f, 1f)
        val r = CornerRadius(size.height / 2)
        drawRoundRect(color.copy(alpha = 0.22f), cornerRadius = r)
        drawRoundRect(color.copy(alpha = 0.38f), size = Size(size.width * b, size.height), cornerRadius = r)
        drawRoundRect(color, size = Size(size.width * f, size.height), cornerRadius = r)
    }
}

/**
 * beta46: a slider that only a deliberate swipe moves to the end (the locked player, like VLC's idea).
 * beta47 (owner: "interactive like VLC"): a tap on it nudges the knob part way and lets it spring back, to show
 * the gesture; while dragged, a soft trail fills behind the knob and the label fades under it; at rest a glint
 * runs across the label. Letting go before the end sends the knob back. Accessibility services get an "Unlock"
 * action instead of the swipe. [onTouch] is called while it's touched.
 */
@Composable
fun SwipeToUnlock(onUnlock: () -> Unit, modifier: Modifier = Modifier, label: String = "Swipe to unlock", onTouch: () -> Unit = {}) {
    val knob = 52.dp
    val pad = 4.dp
    val travel = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    val end = { (width - with(density) { (knob + pad * 2).toPx() }).coerceAtLeast(1f) }
    val glint by androidx.compose.animation.core.rememberInfiniteTransition(label = "Glint").animateFloat(-0.4f, 1.4f,
        androidx.compose.animation.core.infiniteRepeatable(tween(2_200, delayMillis = 600, easing = androidx.compose.animation.core.LinearEasing)), label = "Glint")
    val shape = RoundedCornerShape(50)
    fun nudge() {
        onTouch()
        PrismHaptics.tick(view)
        scope.launch {
            travel.animateTo(end() * 0.32f, tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            travel.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 380f))
        }
    }
    Box(modifier.width(264.dp).height(knob + pad * 2).background(Color(0x99000000), shape).border(1.dp, Color(0x33FFFFFF), shape)
        .onSizeChanged { width = it.width }
        // The trail behind the knob, growing with it.
        .drawBehind {
            val reach = travel.value + with(density) { (knob + pad * 2).toPx() }
            if (travel.value > 0f) drawRoundRect(Color.White.copy(alpha = 0.10f + 0.12f * (travel.value / end()).coerceIn(0f, 1f)),
                size = Size(reach.coerceAtMost(size.width), size.height), cornerRadius = CornerRadius(size.height / 2))
        }
        .pointerInput(Unit) { detectTapGestures(onTap = { nudge() }) }
        .semantics { contentDescription = label; onClick(label = "Unlock") { onUnlock(); true } },
        contentAlignment = Alignment.CenterStart) {
        PrismText(label, Modifier.align(Alignment.Center).padding(start = knob)
            .graphicsLayer { alpha = 1f - (travel.value / end()).coerceIn(0f, 1f) * 1.4f; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // The glint, only at rest.
                if (travel.value == 0f) {
                    val x = size.width * glint
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White, Color.Transparent), start = Offset(x - size.width * 0.25f, 0f), end = Offset(x + size.width * 0.25f, 0f)),
                        blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
                }
            },
            style = Prism.type.label, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
        Box(Modifier.padding(pad).size(knob).offset { IntOffset(travel.value.roundToInt(), 0) }
            .graphicsLayer { val p = (travel.value / end()).coerceIn(0f, 1f); scaleX = 1f + 0.06f * p; scaleY = 1f + 0.06f * p }
            .background(Color.White, CircleShape)
            .pointerInput(Unit) { detectTapGestures(onTap = { nudge() }) }
            .pointerInput(Unit) {
                var armed = false
                detectHorizontalDragGestures(
                    onDragStart = { onTouch() },
                    onDragEnd = {
                        scope.launch {
                            if (travel.value >= end() * 0.85f) {
                                travel.animateTo(end(), tween(120))
                                PrismHaptics.confirm(view)
                                onUnlock()
                                travel.snapTo(0f)
                            } else travel.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 460f))
                            armed = false
                        }
                    },
                    onDragCancel = { scope.launch { travel.animateTo(0f) }; armed = false },
                ) { change, dx ->
                    change.consume()
                    onTouch()
                    val next = (travel.value + dx).coerceIn(0f, end())
                    val over = next >= end() * 0.85f
                    if (over != armed) { armed = over; PrismHaptics.threshold(view, over) }
                    scope.launch { travel.snapTo(next) }
                }
            }, contentAlignment = Alignment.Center) {
            PrismIcon(dev.nostafobic.prism.R.drawable.ic_lock, null, size = 22.dp, tint = Color(0xFF15151A))
        }
    }
}

/** beta90: the seek bubble's picture slot; the player fills it ([dev.nostafobic.prism.SeekPreview] does the reading). */
@Composable
internal fun SeekPreviewSlot(preview: suspend (Long) -> androidx.compose.ui.graphics.ImageBitmap?, ms: () -> Long) {
    var shown by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    val bucket = ms() / 2_000L
    LaunchedEffect(bucket) { preview(bucket * 2_000L)?.let { shown = it } }
    val image = shown ?: return
    val shape = RoundedCornerShape(10.dp)
    androidx.compose.foundation.Image(image, null, Modifier.padding(bottom = PrismSpace.xs).width(160.dp)
        .aspectRatio(image.width.toFloat() / image.height.coerceAtLeast(1)).then(Modifier.clipShape(shape)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
}


private fun Modifier.clipShape(shape: androidx.compose.ui.graphics.Shape) = this.clip(shape)
