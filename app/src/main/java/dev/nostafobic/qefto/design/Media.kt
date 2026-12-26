package dev.nostafobic.qefto.design

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.width
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.onClick
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineStart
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
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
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
import androidx.compose.ui.unit.offset
import kotlin.math.abs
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
    color: Color = QeftoColors.White,
) {
    var scrub by remember { mutableStateOf<Float?>(null) }
    val grow by animateFloatAsState(if (scrub != null) 1f else 0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow), label = "Seek grow")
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
                contentDescription = tr("Position")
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
                                if ((v == 0f || v == 1f) && v != last) QeftoHaptics.tick(view)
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
                    .background(color, RoundedCornerShape(QeftoRadius.chip))
                    .padding(horizontal = QeftoSpace.m, vertical = QeftoSpace.xs + 2.dp),
            ) { QeftoText(text, style = Qefto.type.label, color = if (color.luminance() > 0.5f) Color(0xFF0E0E10) else Color.White, maxLines = 1) }
        }
    }
}

/** A time label that recomposes on its own, not with the screen around it. */
@Composable
fun MediaTime(ms: () -> Long, format: (Long) -> String, modifier: Modifier = Modifier, color: Color = QeftoColors.Muted) {
    QeftoText(format(ms()), modifier, style = Qefto.type.caption.copy(fontFeatureSettings = "tnum"), color = color, maxLines = 1)
}

/**
 * The big play/pause button in the theme's bold colour like a primary button, the glyph swapping quickly. 2.1.0 buttons
 * (N-340): it tints when pressed (it sank; the faint halo round it is gone), the glyph's swap eases in without a bounce.
 * A disc again ([TransportShape]) since the owner's rc5 list (item 1; N-340 had made it a rounded square).
 */
/** The big play/pause button's shape. */
internal val TransportShape = CircleShape

@Composable
fun TransportButton(playing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 74.dp, glass: Boolean = false) {
    val swap = remember { Animatable(1f) }
    var shown by remember { mutableStateOf(playing) }
    LaunchedEffect(playing) {
        // beta94 (owner's recording: tapping the seek bar made the play/pause button go blank): seeking flips playing
        // off and back on at once, which stopped the swap half-faded; coming back to the shown icon now fades it back in.
        if (shown == playing) { if (swap.value < 1f) swap.animateTo(1f, tween(BUTTON_PRESS_OUT_MS, easing = ButtonEase)); return@LaunchedEffect }
        swap.animateTo(0f, tween(90))
        shown = playing
        swap.animateTo(1f, tween(BUTTON_PRESS_OUT_MS, easing = ButtonEase))
    }
    val label = if (playing) tr("Pause") else tr("Play")
    val iconStyle = LocalIconStyle.current
    // On the page: the theme's solid pill colour (black on light, white on dark). Over video: dark glass, any theme.
    // N-349: its edge a hairline (white at 12 %; at 20 % the ring round the circle read as a bubble's rim). The calmer
    // night (N-362): the song screen's main action, so the main fill.
    val accent = QeftoColors.PrimaryFill
    val shape = TransportShape
    val surface = if (glass) Modifier.background(Color(0x59000000), shape).border(1.dp, Color(0x1FFFFFFF), shape)
    else Modifier.background(accent, shape)
    Box(
        modifier.size(size)
            .buttonClickable(shape, label = label, ink = if (glass) Color.White else QeftoColors.OnPrimaryFill, onClick = onClick)
            .then(surface)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        QeftoIcon(
            if (shown) dev.nostafobic.qefto.R.drawable.ic_pause else dev.nostafobic.qefto.R.drawable.ic_play, null,
            Modifier.graphicsLayer { val s = 0.6f + 0.4f * swap.value; scaleX = s; scaleY = s; alpha = swap.value }
                .then(if (!shown) Modifier.offset(x = size * 0.4f * playGlyphShift(iconStyle)) else Modifier),
            size = size * 0.4f, tint = if (glass) Color.White else QeftoColors.OnPrimaryFill,
        )
    }
}

/**
 * rc32 (owner, with a screenshot of the paused player: "the pause button … doesn't look centralized"): how far to move
 * the play triangle, as a share of its icon's size, so the triangle's box sits a twelfth of its width right of the
 * circle's centre, half way between the box centred (looks pushed left) and the triangle's centroid centred (looks
 * pushed right). Measured from each style's drawable: Phosphor draws its triangle right of its box's middle already
 * (box centre at 0.594), QEFTO's own nearly in it (0.532); the old fixed nudge of 2.5 % of the button added to
 * Phosphor's put the box 3.5 dp right of centre at 60 dp. `Rc32Test` draws the button in every style and checks.
 */
internal fun playGlyphShift(style: IconStyle): Float = when (style) {
    IconStyle.Qefto -> 0.0152f
    IconStyle.Light -> -0.0378f
    IconStyle.Fill -> -0.0364f
}

/**
 * rc37 (owner, with a screenshot of the Videos page: the play mark on Continue watching "doesn't feel centered"): the
 * play triangle for any round button, [size] wide, moved by [playGlyphShift] as the player's own button is (rc32). The
 * Continue watching card nudged it a fixed 3 dp right on top of Phosphor's own lean, about 3.5 dp right of the middle.
 */
@Composable
fun PlayGlyph(size: Dp, tint: Color, modifier: Modifier = Modifier) {
    QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_play, null, modifier.offset(x = size * playGlyphShift(LocalIconStyle.current)), size = size, tint = tint)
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
    tint: Color = QeftoColors.White,
    scrim: Boolean = false,
    /** The icon's colour while [enabled] is false: the page's faint ink, unless over a picture (2.1.0 rc3 list, part 2). */
    disabledTint: Color = Color.Unspecified,
) {
    val on = active == true
    val color by androidx.compose.animation.animateColorAsState(
        when { !enabled -> disabledTint.takeOrElse { QeftoColors.Faint }; active == false -> QeftoColors.Muted; on -> QeftoColors.Cyan; else -> tint }, label = "Media tint",
    )
    // 2.1.0 buttons (N-340): a tap tints a circle round the icon (beta27's ring, the squish and the icon's pop are
    // gone); over a picture the scrim is that circle too.
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = androidx.compose.ui.platform.LocalView.current
    val shape = RoundedCornerShape(QeftoRadius.iconButton)
    Box(
        modifier.size(size)
            .buttonFeedback(press, shape, if (tint == Color.White) Color.White else color)
            .clickable(source, null, enabled = enabled, onClickLabel = label,
                role = androidx.compose.ui.semantics.Role.Button) { if (active != null) QeftoHaptics.press(view) else QeftoHaptics.tick(view); onClick() }
            .then(if (scrim) Modifier.background(Color(0x47000000), shape) else Modifier)
            .semantics { contentDescription = label; if (active != null) stateDescription = if (on) tr("On") else tr("Off") },
        contentAlignment = Alignment.Center,
    ) {
        QeftoIcon(icon, null, size = iconSize, tint = color)
        if (active != null) {
            val dot by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 1f, stiffness = 700f), label = "Media dot")
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp).size(4.dp)
                .graphicsLayer { scaleX = dot; scaleY = dot; alpha = dot }.background(QeftoColors.Cyan, CircleShape))
        }
    }
}

/**
 * Loading, for the player and the picture viewer. beta89 (owner: "the spinning bar of the video player is old fashioned";
 * chose the QEFTO mark): the mark's four pieces on a soft glass disc, lit one after another clockwise in the theme's
 * accent (its next bright colour where the accent is too dark to read over a picture, like Light's black), each
 * swelling a little as the light reaches it. [color] is the unlit pieces'; unspecified, the lit colour's (rc25: the
 * whole mark in the theme's colour, not white). With reduced motion it's the still mark.
 */
@Composable
fun QeftoSpinner(modifier: Modifier = Modifier, size: Dp = 44.dp, color: Color = Color.Unspecified) {
    val reduced = rememberReducedMotion()
    val palette = Qefto.palette
    val lit = brightAccent()
    val unlit = if (color == Color.Unspecified) lit else color
    val light = if (reduced) null else rememberInfiniteTransition(label = "Spinner").animateFloat(
        0f, 4f, infiniteRepeatable(tween(SPIN_MS, easing = LinearEasing)), label = "Light",
    )
    Canvas(modifier.size(size).semantics { contentDescription = tr("Loading") }) {
        val r = this.size.minDimension / 2f
        // The disc: a soft dark glass so the mark reads over any picture, with a faint rim.
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.26f)), center, r), r)
        drawCircle(Color.White.copy(alpha = 0.12f), r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        val glyph = this.size.minDimension * 0.54f
        val unit = glyph / 100f
        val origin = Offset((this.size.width - glyph) / 2f, (this.size.height - glyph) / 2f)
        val at = light?.value ?: -1f
        translate(origin.x, origin.y) {
            QeftoMark.clockwise.forEachIndexed { c, piece ->
                val on = if (at < 0f) 0.5f else sideLight(at, c).let { it * it * (3f - 2f * it) }
                val centroid = QeftoMark.centroids[piece]
                val away = (centroid - Offset(50f, 50f)) * (0.07f * on)
                val grow = 1f + 0.12f * on
                withTransform({
                    translate(away.x * unit, away.y * unit)
                    scale(unit, unit, pivot = Offset.Zero)
                    scale(grow, grow, pivot = centroid)
                }) { drawPath(QeftoMark.paths[piece], androidx.compose.ui.graphics.lerp(unlit.copy(alpha = 0.32f), lit, on)) }
            }
        }
    }
}

/**
 * beta89: the theme's accent where it reads over a picture, else its next bright colour (Light's accent is black):
 * for the spinner and the watched bar on video cards. rc25 (owner: "in pitlane theme, the video buffering logo animates
 * in white colour, while it should be purple/violate"): a coloured accent too dark for a picture (Pitlane's violet,
 * Crema's and Linen's blues, Zest's lavender, Gallery's crimson, Cognac's cherry) is lightened until it reads on dark,
 * its hue kept, instead of falling back to white. A grey accent (Light's black, Dark's white) keeps beta89's rule.
 */
@Composable
fun brightAccent(): Color {
    val palette = Qefto.palette
    return remember(palette) { videoAccent(palette) }
}

/** What [brightAccent] picks for [palette] (outside composition, for tests). */
internal fun videoAccent(palette: QeftoPalette): Color {
    if (Oklab.chroma(palette.accent) >= 0.05) return liftForDark(palette.accent)
    return listOf(palette.accent, palette.blue, palette.violet, palette.orange, palette.rose).firstOrNull { it.luminance() > ON_DARK } ?: Color.White
}

/** The luminance a mark needs to read over a dark picture: 5:1 against black. */
internal const val ON_DARK = 0.2f

/**
 * rc25: [c] made light enough to read on dark ([ON_DARK]): its OKLab lightness raised step by step with the hue kept,
 * the chroma lowered only as far as sRGB needs at each lightness. A colour already light enough comes back as it is.
 */
internal fun liftForDark(c: Color): Color {
    if (c.luminance() >= ON_DARK) return c
    val (l0, a0, b0) = Oklab.of(c)
    val chroma = kotlin.math.hypot(a0, b0)
    val hue = kotlin.math.atan2(b0, a0)
    var l = l0
    while (l < 1.0) {
        l += 0.005
        var ch = chroma
        while (ch > 0.0 && Oklab.toColor(l, ch * kotlin.math.cos(hue), ch * kotlin.math.sin(hue)) == null) ch -= 0.002
        val out = Oklab.toColor(l, ch.coerceAtLeast(0.0) * kotlin.math.cos(hue), ch.coerceAtLeast(0.0) * kotlin.math.sin(hue)) ?: continue
        if (out.luminance() >= ON_DARK) return out
    }
    return Color.White
}

/** OKLab (Björn Ottosson's), enough for [liftForDark]. */
internal object Oklab {
    private fun lin(v: Float): Double = v.toDouble().let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
    private fun gamma(v: Double): Float = (if (v <= 0.0031308) 12.92 * v else 1.055 * Math.pow(v, 1 / 2.4) - 0.055).toFloat()

    fun of(c: Color): Triple<Double, Double, Double> {
        val r = lin(c.red); val g = lin(c.green); val b = lin(c.blue)
        val l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return Triple(0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s)
    }

    fun chroma(c: Color): Double = of(c).let { (_, a, b) -> kotlin.math.hypot(a, b) }

    /** The sRGB colour at OKLab ([l], [a], [b]), or null when it lies outside sRGB. */
    fun toColor(l: Double, a: Double, b: Double): Color? {
        val l3 = (l + 0.3963377774 * a + 0.2158037573 * b).let { it * it * it }
        val m3 = (l - 0.1055613458 * a - 0.0638541728 * b).let { it * it * it }
        val s3 = (l - 0.0894841775 * a - 1.2914855480 * b).let { it * it * it }
        val r = 4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3
        val g = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3
        val bl = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3
        val slack = 1e-4
        if (listOf(r, g, bl).any { it < -slack || it > 1 + slack }) return null
        return Color(gamma(r.coerceIn(0.0, 1.0)), gamma(g.coerceIn(0.0, 1.0)), gamma(bl.coerceIn(0.0, 1.0)))
    }
}

/**
 * rc3: the theme's colour for a mark on white (the player's unlock knob): its accent where that reads on white (at
 * least 2.5:1, so Cognac's cherry and Gallery's crimson stay), else its page colour, then its other colours (Slate's
 * slate behind its yellow, Aurora's night behind its mint), else near black.
 */
@Composable
fun accentOnWhite(): Color {
    val palette = Qefto.palette
    return remember(palette) { onWhite(palette) }
}

internal fun onWhite(palette: QeftoPalette): Color {
    // 2.0.1 (owner: "the lock icon's colour changes with the day themes, but not with night themes"): a night theme's
    // light accent is deepened (its hue kept) until it reads on white, instead of falling back to the page's black.
    if (Oklab.chroma(palette.accent) >= 0.05) return deepenForWhite(palette.accent)
    return listOf(palette.accent, palette.background, palette.blue, palette.violet, palette.orange, palette.rose, palette.onAccent)
        .firstOrNull { (1.05f / (it.luminance() + 0.05f)) >= 2.5f } ?: Color(0xFF111111)
}

/**
 * 2.0.1: [c] as it is when it reads on white (2.5:1), else made darker step by step in OKLab with its hue kept (the
 * chroma lowered only as far as sRGB needs) until it reads at 3:1. The reverse of [liftForDark].
 */
internal fun deepenForWhite(c: Color): Color {
    fun onWhite(x: Color) = 1.05f / (x.luminance() + 0.05f)
    if (onWhite(c) >= 2.5f) return c
    val (l0, a0, b0) = Oklab.of(c)
    val chroma = kotlin.math.hypot(a0, b0)
    val hue = kotlin.math.atan2(b0, a0)
    var l = l0
    while (l > 0.0) {
        l -= 0.005
        var ch = chroma
        while (ch > 0.0 && Oklab.toColor(l, ch * kotlin.math.cos(hue), ch * kotlin.math.sin(hue)) == null) ch -= 0.002
        val out = Oklab.toColor(l, ch.coerceAtLeast(0.0) * kotlin.math.cos(hue), ch.coerceAtLeast(0.0) * kotlin.math.sin(hue)) ?: continue
        if (onWhite(out) >= 3f) return out
    }
    return Color(0xFF111111)
}

/** One turn of the light round the mark's four pieces. */
private const val SPIN_MS = 1_200

/** Four bouncing bars that mark the item that's playing; they rest when paused or with reduced motion. */
@Composable
fun NowPlayingBars(playing: Boolean, modifier: Modifier = Modifier, color: Color = QeftoColors.Cyan) {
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
        modifier.background(Color(0xB3000000), RoundedCornerShape(50)).padding(horizontal = QeftoSpace.m, vertical = QeftoSpace.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(QeftoSpace.s),
    ) {
        QeftoIcon(icon, null, size = 18.dp, tint = Color.White)
        // beta94 (owner: "colour the brightness and volume bars too"): filled in the theme's colour.
        val fill = brightAccent()
        Canvas(Modifier.size(width = 120.dp, height = 6.dp)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(Color(0x33FFFFFF), cornerRadius = r)
            drawRoundRect(fill, size = Size(size.width * level().coerceIn(0f, 1f), size.height), cornerRadius = r)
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
 * beta47: while dragged, a soft trail fills behind the knob and the label fades under it; at rest a glint runs across the
 * label. Letting go before the end sends the knob back. Accessibility services get an "Unlock" action instead of the swipe.
 *
 * 2.2.1 (as VLC's does it): the swipe starts anywhere on the bar. The knob goes to the finger as it lands and stays under
 * it, and it unlocks the moment the finger gets to the end, without letting go; a quick swipe that lifts a little early
 * counts too ([THROW]). A touch near the end isn't a swipe: the finger has to go [LEAST] of the way itself. Unlocked, the
 * knob stays at the end while whoever shows the bar takes it away. Where the knob is, is read only while drawing, so a
 * move composes nothing and lays nothing out. [onHold] says when a finger lands on it (true) and when it's gone.
 */
@Composable
fun SwipeToUnlock(onUnlock: () -> Unit, modifier: Modifier = Modifier, label: String = tr("Swipe to unlock"), onHold: (Boolean) -> Unit = {}) {
    val knob = 52.dp
    val pad = 4.dp
    /** Where the knob is while no finger holds it: nudged, or on its way back or to the end. */
    val travel = remember { Animatable(0f) }
    /** Where the finger wants the knob ([held]), and how far behind it still is: it closes that as the finger lands. */
    val aim = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val behind = remember { Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    val end = { (width - with(density) { (knob + pad * 2).toPx() }).coerceAtLeast(1f) }
    val at = { if (held) (aim.floatValue - behind.value).coerceIn(0f, end()) else travel.value }
    val hold by androidx.compose.runtime.rememberUpdatedState(onHold)
    val unlock by androidx.compose.runtime.rememberUpdatedState(onUnlock)
    val glint by androidx.compose.animation.core.rememberInfiniteTransition(label = "Glint").animateFloat(-0.4f, 1.4f,
        androidx.compose.animation.core.infiniteRepeatable(tween(2_200, delayMillis = 600, easing = androidx.compose.animation.core.LinearEasing)), label = "Glint")
    val shape = RoundedCornerShape(50)
    // beta94 (owner: "instead of white lock button, use theme preset colours"): the trail in the theme's colour (its
    // bright one, so it reads over any video). rc3 (owner: "the bg would be white, and only the icon would be theme's
    // colour"): a white knob, the lock on it in the theme's colour that reads on white.
    val accent = brightAccent()
    val lockInk = accentOnWhite()
    /** From where the finger had it, [then] on. */
    fun release(then: suspend () -> Unit) {
        val from = at()
        scope.launch(start = CoroutineStart.UNDISPATCHED) { travel.snapTo(from); held = false; then() }
    }
    val back = spring<Float>(dampingRatio = 1f, stiffness = 460f)
    /** Unlocked at once; the knob runs the little that's left, and waits there while the bar goes. */
    fun open() {
        release { travel.animateTo(end(), tween(60, easing = androidx.compose.animation.core.LinearOutSlowInEasing)); kotlinx.coroutines.delay(400); travel.animateTo(0f, back) }
        unlock()
        QeftoHaptics.confirm(view)
    }
    /** A tap on the knob itself moves nothing, so it shows the way: part of it, and back. */
    fun nudge() {
        QeftoHaptics.tick(view)
        release { travel.animateTo(end() * 0.32f, tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)); travel.animateTo(0f, back) }
    }
    Box(modifier.width(264.dp).height(knob + pad * 2)
        // The finger may land a little beside it.
        .touchRoom(16.dp, 12.dp) { room ->
            Modifier.pointerInput(Unit) {
                val centre = with(density) { (room + pad + knob / 2).toPx() }
                awaitEachGesture {
                    // Taken here, or the video under it would answer the tap by hiding the bar.
                    val down = awaitFirstDown().also { it.consume() }
                    val speed = VelocityTracker().apply { addPointerInputChange(down) }
                    fun follow(x: Float) { aim.floatValue = (x - centre).coerceIn(0f, end()) }
                    // It goes to the finger as it lands, not once it moves: nothing to wait for, nothing to catch up with later.
                    val from = at()
                    follow(down.position.x)
                    val gap = aim.floatValue - from
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { travel.stop(); behind.snapTo(gap); held = true; behind.animateTo(0f, tween(60, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
                    hold(true)
                    var opened = false; var moved = false
                    /** Far enough by the finger's own way, not only by where it landed. */
                    fun swiped(x: Float) = x - down.position.x >= LEAST.toPx()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            val taken = change == null || change.isConsumed
                            event.changes.forEach { it.consume() }
                            if (change == null || !change.pressed || taken) {
                                if (opened) break
                                val x = change?.position?.x ?: down.position.x
                                val thrown = aim.floatValue >= end() / 2 && aim.floatValue + speed.calculateVelocity().x * THROW >= end()
                                when {
                                    !taken && swiped(x) && (aim.floatValue >= end() * NEARLY || thrown) -> open()
                                    !taken && !moved && abs(gap) < (knob / 2).toPx() -> nudge()
                                    else -> release { travel.animateTo(0f, back) }
                                }
                                break
                            }
                            // Unlocked already: the rest of this touch does nothing more.
                            if (opened) continue
                            speed.addPointerInputChange(change)
                            if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop) moved = true
                            follow(change.position.x)
                            if (swiped(change.position.x) && aim.floatValue >= end()) { opened = true; open() }
                        }
                    } finally { hold(false) }
                }
            }
        }
        .background(Color(0x99000000), shape).border(1.dp, Color(0x33FFFFFF), shape)
        .onSizeChanged { width = it.width }
        // The trail behind the knob, growing with it.
        .drawBehind {
            val now = at()
            val reach = now + with(density) { (knob + pad * 2).toPx() }
            if (now > 0f) drawRoundRect(accent.copy(alpha = 0.16f + 0.2f * (now / end()).coerceIn(0f, 1f)),
                size = Size(reach.coerceAtMost(size.width), size.height), cornerRadius = CornerRadius(size.height / 2))
        }
        .semantics { contentDescription = label; onClick(label = tr("Unlock")) { onUnlock(); true } },
        contentAlignment = Alignment.CenterStart) {
        QeftoText(label, Modifier.align(Alignment.Center).padding(start = knob)
            .graphicsLayer { alpha = 1f - (at() / end()).coerceIn(0f, 1f) * 1.4f; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // The glint, only at rest.
                if (at() == 0f) {
                    val x = size.width * glint
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White, Color.Transparent), start = Offset(x - size.width * 0.25f, 0f), end = Offset(x + size.width * 0.25f, 0f)),
                        blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop)
                }
            },
            style = Qefto.type.label, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
        Box(Modifier.padding(pad).size(knob)
            .graphicsLayer { val p = (at() / end()).coerceIn(0f, 1f); translationX = at(); scaleX = 1f + 0.06f * p; scaleY = 1f + 0.06f * p }
            .shadow(6.dp, CircleShape, clip = false)
            .background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
            QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_lock, null, size = 22.dp, tint = lockInk)
        }
    }
}

/** How far the finger itself has to go on [SwipeToUnlock]. */
private val LEAST = 56.dp
/** Let go from here on, it unlocks as well. */
private const val NEARLY = 0.85f
/** A finger that lifts while it's still going fast would have gone on this long (s). */
private const val THROW = 0.1f

/** Room for the finger around a part, [x] at its sides and [y] above and below, that takes none in the layout. [input] gets [x]. */
private fun Modifier.touchRoom(x: Dp, y: Dp, input: (Dp) -> Modifier): Modifier = layout { measurable, c ->
    val dx = x.roundToPx(); val dy = y.roundToPx()
    val part = measurable.measure(c.offset(dx * 2, dy * 2))
    layout((part.width - dx * 2).coerceAtLeast(0), (part.height - dy * 2).coerceAtLeast(0)) { part.place(-dx, -dy) }
}.then(input(x)).padding(horizontal = x, vertical = y)
