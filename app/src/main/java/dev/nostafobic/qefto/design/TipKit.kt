package dev.nostafobic.qefto.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * 2.0.1 part 5b (the owner's tip designs, N-322): one kit for every tip, from the owner's sheet (made on Linen; every
 * colour here is the theme's own, so each theme gets its version):
 *  - [TipMark]: the mark a tip leads with, by [TipKind]: a bulb (Simple), the QEFTO mark (Feature), and an i, a tick or
 *    an ! on a disc of the theme's accent, success or caution colour (Info, Success, Warning).
 *  - [TipBody]: mark, title, words, a close ✕ and actions; inside the bottom tip card, a bubble and a spotlight.
 *  - [TipInline]: an inline card (B) that lives in a page until it's closed, with a stripe of its colour.
 *  - [TipSpotlight]: every tip that points at a spot ([tipAnchor]): the screen dims but for the spot, cut out in its own
 *    shape with nothing round it (the owner's rc5 list, item 3), with a bubble under or over it, step dots, Skip and
 *    Next. 2.1.0 (371, N-372): floating tips (A) are one too, only its buttons close it, and it grows out of its spot.
 * Shape 24 dp, the theme's card with its soft shadow; none of the motion with reduced motion.
 */

/** What a tip is about, which picks its mark and colour (the owner's variants: info, success, warning). */
enum class TipKind { Simple, Feature, Info, Success, Warning }

/** The colour of a tip of [kind] in the current theme. */
@Composable
@ReadOnlyComposable
fun tipColor(kind: TipKind): Color = when (kind) {
    TipKind.Success -> QeftoColors.Success
    TipKind.Warning -> QeftoColors.Caution
    else -> QeftoColors.Accent
}

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return max(la, lb) / min(la, lb)
}

/** A tip's colour as words on the card: the theme's colour where it reads (3:1), the theme's ink where it wouldn't. */
@Composable
@ReadOnlyComposable
fun tipInk(kind: TipKind): Color {
    val c = tipColor(kind)
    return if (contrast(c, QeftoColors.Surface) >= 3f) c else QeftoColors.White
}

/** The mark a tip leads with ([TipKind]); decorative, the words say it all. */
@Composable
fun TipMark(kind: TipKind, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    when (kind) {
        TipKind.Simple -> Box(modifier.size(size), contentAlignment = Alignment.Center) {
            QeftoIcon(R.drawable.ic_lightbulb, null, size = size * 0.8f, tint = tipColor(kind))
        }
        TipKind.Feature -> Box(modifier.size(size), contentAlignment = Alignment.Center) {
            QeftoGlyph(QeftoColors.White, Modifier.size(size * 0.8f))
        }
        else -> {
            val fill = tipColor(kind)
            val on = if (fill.luminance() > 0.5f) Color(0xFF14161A) else Color.White
            Canvas(modifier.size(size)) {
                val s = this.size.minDimension
                val c = center
                drawCircle(fill.copy(alpha = 0.18f), s / 2f)
                drawCircle(fill, s * 0.38f)
                val w = s * 0.085f
                when (kind) {
                    TipKind.Info -> {
                        drawCircle(on, w * 0.72f, Offset(c.x, c.y - s * 0.15f))
                        drawLine(on, Offset(c.x, c.y - s * 0.03f), Offset(c.x, c.y + s * 0.17f), w, StrokeCap.Round)
                    }
                    TipKind.Warning -> {
                        drawLine(on, Offset(c.x, c.y - s * 0.18f), Offset(c.x, c.y + s * 0.04f), w, StrokeCap.Round)
                        drawCircle(on, w * 0.72f, Offset(c.x, c.y + s * 0.16f))
                    }
                    else -> drawPath(Path().apply {
                        moveTo(c.x - s * 0.15f, c.y + s * 0.01f); lineTo(c.x - s * 0.04f, c.y + s * 0.12f); lineTo(c.x + s * 0.16f, c.y - s * 0.1f)
                    }, on, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

/** Fades a tip in with a slight rise (the owner's sheet: "Fade + slight rise"); at once with reduced motion. */
@Composable
fun rememberTipAppear(): Animatable<Float, AnimationVector1D> {
    val appear = remember { Animatable(0f) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(Unit) { appear.animateTo(1f, if (reduced) snap() else tween(280, easing = FastOutSlowInEasing)) }
    return appear
}

/**
 * 2.1.0 (370, N-369; 371, N-372): a tap already on its way as a tip comes up isn't meant for it, so a tip's buttons answer
 * only once it's all there, and never sooner than this after it came (or after Android's notification question over it was
 * answered: the second tap of a double tap on Allow).
 */
const val TIP_GUARD_MS = 360L

/** Waits [ms] of drawn frames: with Android's animations off too, where an animation would be over at once. */
private suspend fun waitFrames(ms: Long) {
    val from = androidx.compose.runtime.withFrameNanos { it }
    while (androidx.compose.runtime.withFrameNanos { it } - from < ms * 1_000_000L) Unit
}

/** Whether a tip's buttons answer yet: [TIP_GUARD_MS] after [tip] came ([there]: all of it), while Qefto is in front. */
@Composable
fun rememberTipReady(tip: Any?, there: () -> Boolean = { true }): State<Boolean> {
    val ready = remember { mutableStateOf(false) }
    val inFront = LocalWindowInfo.current.isWindowFocused
    val whole by rememberUpdatedState(there)
    LaunchedEffect(tip, inFront) {
        ready.value = false
        if (tip == null || !inFront) return@LaunchedEffect
        waitFrames(TIP_GUARD_MS)
        snapshotFlow { whole() }.first { it }
        ready.value = true
    }
    return ready
}

/** While [blocked], touches stop here: nothing in this element hears them, nor a finger put down then and lifted later. */
fun Modifier.blockTouches(blocked: () -> Boolean): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (blocked()) event.changes.forEach { it.consume() }
        }
    }
}

private fun Modifier.tipAppear(appear: () -> Float) = graphicsLayer {
    val v = appear()
    alpha = v
    translationY = (1f - v) * 8.dp.toPx()
}

/** A word button on a tip: the tip's colour when [strong] (Got it, Guide, Turn on), muted otherwise (Never show, Skip). */
@Composable
fun TipAction(text: String, onClick: () -> Unit, strong: Boolean = true, kind: TipKind = TipKind.Info) {
    // 2.1.0 buttons (N-340): a pill that tints under the finger (it squished). N-344: the pill 34 dp tall in its 48 dp.
    Box(Modifier.defaultMinSize(minHeight = MinTouch)
        .buttonClickable(ButtonSize.Tip.shape(), label = text, ink = if (strong) tipInk(kind) else QeftoColors.Silver, onClick = onClick)
        .padding(horizontal = ButtonSize.Tip.side), contentAlignment = Alignment.Center) {
        QeftoText(text, style = Qefto.type.label, color = if (strong) tipInk(kind) else QeftoColors.Silver)
    }
}

/** The ✕ in a tip's corner: a 48 dp target round a small cross. */
@Composable
private fun TipClose(label: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.size(MinTouch).semantics { contentDescription = label }
        .buttonClickable(RoundedCornerShape(QeftoRadius.iconButton), label = label, ink = QeftoColors.Silver, onClick = onClose),
        contentAlignment = Alignment.Center) {
        QeftoIcon(R.drawable.ic_close, null, size = 16.dp, tint = QeftoColors.Silver)
    }
}

/**
 * A tip's insides: its mark, title and words, the ✕ (when [onClose]) and its [actions], right-aligned under them. [whole]:
 * every word shows, however large the text, scrolling over the buttons where the screen is too short (only its buttons
 * close a bubble, so they're never pushed off it); its height must be bounded then.
 */
@Composable
fun TipBody(kind: TipKind, title: String?, text: String, onClose: (() -> Unit)?, closeLabel: String = tr("Close tip"),
    whole: Boolean = false, actions: (@Composable RowScope.() -> Unit)? = null) {
    Column {
        Row(if (whole) Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()) else Modifier, verticalAlignment = Alignment.Top) {
            TipMark(kind, Modifier.padding(top = QeftoSpace.xxs))
            Column(Modifier.weight(1f).padding(start = QeftoSpace.m, top = QeftoSpace.xs, end = if (onClose == null) QeftoSpace.xs else 0.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                if (!title.isNullOrBlank()) QeftoText(title, style = Qefto.type.headline, color = QeftoColors.White, maxLines = if (whole) Int.MAX_VALUE else 2)
                QeftoText(text, style = Qefto.type.callout, color = QeftoColors.Silver, maxLines = if (whole) Int.MAX_VALUE else 4)
            }
            if (onClose != null) TipClose(closeLabel, onClose, Modifier.offset(y = (-QeftoSpace.s)))
        }
        // N-344: a tip's buttons are drawn small (Got it, Next: 34 dp).
        if (actions != null) CompositionLocalProvider(LocalButtonSize provides ButtonSize.Tip) {
            Row(Modifier.fillMaxWidth().padding(top = QeftoSpace.xxs),
                horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xxs, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

// ---- Where tips point ------------------------------------------------------------------------------------------------

/** The spots tips can point at, by name, in root coordinates ([tipAnchor]); provided by the app's frame. */
@Stable
class TipAnchors {
    private val rects = mutableStateMapOf<String, Rect>()
    private val shapes = mutableStateMapOf<String, Shape>()
    private val places = HashMap<String, androidx.compose.ui.layout.LayoutCoordinates>()
    /** Where [id] is on screen now, or null while it's not showing. */
    fun of(id: String): Rect? = rects[id]
    /** Where all of [id] is, the parts scrolled out of sight too; null while none of it shows. */
    fun wholeOf(id: String): Rect? {
        if (of(id) == null) return null
        val place = places[id]?.takeIf { it.isAttached } ?: return null
        return place.findRootCoordinates().localBoundingBoxOf(place, clipBounds = false)
    }
    /** The top of whatever shows whose name starts with [prefix] (the tab bar's tabs), or null. */
    fun topOf(prefix: String): Float? = rects.entries.filter { it.key.startsWith(prefix) }.minOfOrNull { it.value.top }
    /** [id]'s own outline ([tipAnchor]'s shape), which a spotlight cuts out. */
    fun shapeOf(id: String): Shape = shapes[id] ?: SpotShape
    internal fun put(id: String, rect: Rect?, shape: Shape = SpotShape, place: androidx.compose.ui.layout.LayoutCoordinates? = null) {
        if (rect == null) { rects.remove(id); shapes.remove(id); places.remove(id); return }
        if (place != null) places[id] = place
        if (shapes[id] != shape) shapes[id] = shape
        if (rects[id] != rect) rects[id] = rect
    }

    /**
     * 2.1.0 (owner after rc13: a tip pointing at a small circle where its tab had grown into the lit pill): [id] measured
     * again where it is now. A spot is told it moved only when its own layout changes, not when something it sits in is
     * turned, slid or scaled (a side's turn, a page's glide), so one taken in the middle of a move stayed there. True when
     * it had moved; a spot gone, or with no size left, is let go.
     */
    fun refresh(id: String): Boolean {
        val place = places[id] ?: return false
        val now = if (place.isAttached) place.boundsInRoot().takeIf { it.width > 1f && it.height > 1f } else null
        if (now == null) { val had = id in rects; rects.remove(id); shapes.remove(id); places.remove(id); return had }
        if (rects[id] == now) return false
        rects[id] = now
        return true
    }
}

/**
 * 2.1.0 (owner after rc13): how long a tip on screen keeps measuring its spot again ([TipAnchors.refresh]) each frame:
 * until it has stood still for [TIP_SETTLE_FRAMES] frames running, and never past [TIP_WATCH_FRAMES] (a side's turn and a
 * page's glide are over well inside it).
 */
internal const val TIP_SETTLE_FRAMES = 12
internal const val TIP_WATCH_FRAMES = 240

/** Follows [id] for a tip that has just come up, while what it sits in may still be moving ([TIP_SETTLE_FRAMES]). */
@Composable
fun FollowTipSpot(anchors: TipAnchors, id: String) {
    LaunchedEffect(anchors, id) {
        var still = 0
        var frames = 0
        while (still < TIP_SETTLE_FRAMES && frames < TIP_WATCH_FRAMES) {
            androidx.compose.runtime.withFrameNanos { }
            frames++
            if (anchors.refresh(id)) still = 0 else still++
        }
    }
}

val LocalTipAnchors = staticCompositionLocalOf<TipAnchors?> { null }

/** A spot whose caller names no shape: a tile's corners. */
internal val SpotShape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(QeftoRadius.tile)

/**
 * Names this element [id] so a tip can point at it (a bubble or a spotlight). [shape] is the element's own outline as
 * drawn over these bounds (its card's corners, a button's pill), which a spotlight cuts out exactly (the owner's rc5 list,
 * item 3). Costs nothing without a tip frame.
 */
fun Modifier.tipAnchor(id: String, shape: Shape = SpotShape): Modifier = composed {
    val anchors = LocalTipAnchors.current
    if (anchors == null) this else {
        DisposableEffect(anchors, id) { onDispose { anchors.put(id, null) } }
        onGloballyPositioned { coordinates ->
            val r = coordinates.boundsInRoot()
            anchors.put(id, if (r.width > 1f && r.height > 1f) r else null, shape, coordinates)
        }
    }
}

// ---- The floating glass tip (A) --------------------------------------------------------------------------------------

/** The bubble's outline: a 24 dp card with a soft tail at [tailX], on top ([up]) or underneath. */
private data class TipBubbleShape(val tailX: Float, val up: Boolean, val tail: Dp, val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val t = with(density) { tail.toPx() }
        val top = if (up) t else 0f
        val bottom = if (up) size.height else size.height - t
        val r = with(density) { radius.toPx() }.coerceAtMost((bottom - top) / 2f)
        val w = size.width
        val x = tailX.coerceIn(r + t, (w - r - t).coerceAtLeast(r + t))
        val tw = t * 1.15f
        val tip = t * 0.22f
        val path = Path().apply {
            moveTo(r, top)
            if (up) {
                lineTo(x - tw, top); lineTo(x - tip, tip); cubicTo(x - tip * 0.4f, 0f, x + tip * 0.4f, 0f, x + tip, tip); lineTo(x + tw, top)
            }
            lineTo(w - r, top); arcTo(Rect(w - 2 * r, top, w, top + 2 * r), -90f, 90f, false)
            lineTo(w, bottom - r); arcTo(Rect(w - 2 * r, bottom - 2 * r, w, bottom), 0f, 90f, false)
            if (!up) {
                lineTo(x + tw, bottom); lineTo(x + tip, size.height - tip)
                cubicTo(x + tip * 0.4f, size.height, x - tip * 0.4f, size.height, x - tip, size.height - tip); lineTo(x - tw, bottom)
            }
            lineTo(r, bottom); arcTo(Rect(0f, bottom - 2 * r, 2 * r, bottom), 90f, 90f, false)
            lineTo(0f, top + r); arcTo(Rect(0f, top, 2 * r, top + 2 * r), 180f, 90f, false)
            close()
        }
        return Outline.Generic(path)
    }
}

/** How small a tip is as it starts to grow out of its spot, and as it's gone back into it. */
private const val TIP_GROW_FROM = 0.6f

/**
 * A tip's bubble pointing at [target] (root coordinates): under it where it fits, over it where not, and always whole on
 * the screen (over a spot taller than the room beside it), as only its buttons close it. It grows out of the spot by
 * [grow], 0 to 1, from its tail's tip. Fills its parent, which must sit at the root's corner.
 */
@Composable
private fun TipBubble(target: Rect, grow: () -> Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val over = steadyStatusBars.asPaddingValues().calculateTopPadding() + QeftoSpace.s
    val under = steadyNavigationBars.asPaddingValues().calculateBottomPadding() + QeftoSpace.s
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val tail = 10.dp
        val width = minOf(maxWidth - QeftoSpace.l * 2, 340.dp)
        val sidePx = with(density) { QeftoSpace.l.toPx() }
        val gapPx = with(density) { QeftoSpace.xxs.toPx() }
        val widthPx = with(density) { width.toPx() }
        val fullW = constraints.maxWidth.toFloat()
        val top = with(density) { over.toPx() }
        val bottom = constraints.maxHeight - with(density) { under.toPx() }
        var height by remember { mutableIntStateOf(0) }
        val below = target.bottom + gapPx + height <= bottom || target.top - gapPx - height < top
        val x = (target.center.x - widthPx / 2f).coerceIn(sidePx, (fullW - sidePx - widthPx).coerceAtLeast(sidePx))
        val y = (if (below) target.bottom + gapPx else target.top - gapPx - height).coerceIn(top, (bottom - height).coerceAtLeast(top))
        val shape = remember(target.center.x - x, below) { TipBubbleShape(target.center.x - x, below, tail, QeftoRadius.tile) }
        Column(modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(width).heightIn(max = maxHeight - over - under)
            .onSizeChanged { height = it.height }
            .graphicsLayer {
                val v = if (height == 0) 0f else grow()
                alpha = v
                val s = TIP_GROW_FROM + (1f - TIP_GROW_FROM) * v
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(((target.center.x - x) / widthPx).coerceIn(0f, 1f), if (below) 0f else 1f)
                // A layer of its own would cut its shadow off square while it fades.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .glass(shape, Qefto.glass, solid = true)
            // Its main button is as far from the side as from the bottom.
            .padding(start = QeftoSpace.l, end = QeftoSpace.m, top = (if (below) tail else 0.dp) + QeftoSpace.m,
                bottom = (if (below) 0.dp else tail) + QeftoSpace.xs)) { content() }
    }
}

// ---- The inline card (B) ---------------------------------------------------------------------------------------------

/** A tip that lives in a page until its ✕ is tapped: a card tinted and striped in the tip's colour. */
@Composable
fun TipInline(kind: TipKind, title: String, text: String, onClose: () -> Unit, modifier: Modifier = Modifier,
    action: String? = null, onAction: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(QeftoRadius.tile)
    val color = tipColor(kind)
    val appear = rememberTipAppear()
    Column(modifier.fillMaxWidth()
        .tipAppear { appear.value }
        .glass(shape, Qefto.glass)
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(outline, color.copy(alpha = 0.08f))
            clipPath(Path().apply { addOutline(outline) }) { drawRect(color, size = Size(4.dp.toPx(), size.height)) }
        }
        .padding(start = QeftoSpace.l + QeftoSpace.xs, end = QeftoSpace.xs, top = QeftoSpace.m, bottom = if (action != null) QeftoSpace.xs else QeftoSpace.m)) {
        TipBody(kind, title, text, onClose, actions = if (action != null && onAction != null) ({ TipAction(action, onAction, kind = kind) }) else null)
    }
}

// ---- The spotlight (C) -----------------------------------------------------------------------------------------------

/** 2.1.0 rc3 list, item 3: how dark the screen goes round a spotlight (was 0.58: "the screen behind darker"). */
const val SPOTLIGHT_DIM = 0.7f

/** The bubble keeps this far from its spot (the ring's 6 dp it kept before the owner's rc5 list, item 3). */
val SPOTLIGHT_GAP: Dp = 6.dp

/**
 * The hole a spotlight cuts for [target] (root coordinates): the element itself, [shape] (its own outline: a card's
 * corners, a button's pill, a tab's lit pill) laid over its bounds, nothing added round it (the owner's rc5 list, item 3,
 * N-343: rc5's hole was the spot and 6 dp with the tile's corners, ringed in a white line with a glow, and a tab's a
 * 56 dp circle).
 */
fun spotlightHole(target: Rect, shape: Shape, direction: LayoutDirection, density: Density): Path =
    Path().apply { addOutline(shape.createOutline(target.size, direction, density)); translate(target.topLeft) }

/** One tip as [TipSpotlight] shows it: the spot it points at ([tipAnchor]'s name), its words, and which of [steps] it is. */
@Immutable
data class SpotTip(val anchor: String, val title: String, val text: String, val kind: TipKind = TipKind.Feature,
    val step: Int = 0, val steps: Int = 1, /** Whose step it is: two walks' steps are never the same tip. */ val walk: String = "")

/**
 * 2.1.0 (371; the owner: "there's no animation while the tip appears/dismisses"; version A of the demo, N-370 (9)): the
 * dim comes and goes, a tip grows out of its spot, shrinks as the next one's turn comes while the lit spot slides over,
 * and shrinks back at the end. One easing ([ButtonEase]), no bounce (N-354).
 */
internal const val TIP_DIM_MS = 220
internal const val TIP_GROW_MS = 300
internal const val TIP_SLIDE_MS = 340
internal const val TIP_STEP_OUT_MS = 140
internal const val TIP_OUT_MS = 200
/** How long the main button lights up for, after a tap beside the tip. */
internal const val TIP_LIT_MS = 520
private val TipOutEase = CubicBezierEasing(0.4f, 0f, 0.8f, 0.4f)

/** What [TipSpotlight] has on screen: the dim, the lit spot and the tips (the one leaving is drawn until it's gone). */
@Stable
private class TipLight {
    class Shown(val tip: SpotTip, var spot: Rect, var shape: Shape) { val grow = Animatable(0f) }
    var up by mutableStateOf(false)
    val tips = mutableStateListOf<Shown>()
    /** The tip the light is on. */
    var now by mutableStateOf<Shown?>(null)
    val dim = Animatable(0f)
    /** 0 … 1: the light on its way from [from] to [now]'s spot. */
    val slide = Animatable(1f)
    var from: RoundRect? = null

    suspend fun shrink(leaving: List<Shown>, ms: Int) = coroutineScope {
        leaving.map { launch { it.grow.animateTo(0f, tween(ms, easing = TipOutEase)) } }.joinAll()
        tips.removeAll(leaving)
    }

    fun clear() { tips.clear(); now = null; from = null; up = false }
}

/** Where [shown]'s spot is now, or was last, and its outline. */
private fun TipAnchors.follow(shown: TipLight.Shown, room: SpotRoom): Rect =
    room.cut(of(shown.tip.anchor)?.also { shown.spot = it; shown.shape = shapeOf(shown.tip.anchor) } ?: shown.spot)

/**
 * The room for a spot between the page's bars, in root coordinates: a card that runs on under one is lit only this far, so
 * the bar stays dimmed with the page. A spot that's on a bar itself isn't cut.
 */
@Immutable
data class SpotRoom(val top: Float = Float.NEGATIVE_INFINITY, val bottom: Float = Float.POSITIVE_INFINITY, val gap: Float = 0f) {
    fun cut(spot: Rect): Rect = Rect(spot.left, if (spot.top < top && spot.bottom > top + gap) top + gap else spot.top, spot.right,
        if (spot.bottom > bottom && spot.top < bottom - gap) bottom - gap else spot.bottom)
}

/** The hole for [target] as a rounded rectangle, for the light to slide from one to the next. */
private fun roundHole(target: Rect, shape: Shape, direction: LayoutDirection, density: Density): RoundRect =
    when (val outline = shape.createOutline(target.size, direction, density)) {
        is Outline.Rounded -> outline.roundRect.translate(target.topLeft)
        else -> RoundRect(target, CornerRadius.Zero)
    }

/**
 * A tip on its spot: the screen dims but for the spot ([SpotTip.anchor] in [anchors]), cut out in its own shape with no
 * line or glow round it (the owner's rc5 list, item 3), and a bubble says what it is. Step dots when there are several;
 * Next goes on, Got it ends it, Skip ends the walk early.
 *
 * 2.1.0 (371; the owner: "remove the empty space to dismiss, only Got it or Skip can dismiss it", N-370 (7)): a tap beside
 * the tip closes nothing and lights up its main button for a moment, so the screen doesn't feel stuck; Back does nothing
 * (a swipe in from the edge is Back, the same kind of slip). Nothing on it answers while it comes, and nothing under it
 * until it's gone. [tip] null: it leaves, drawn until it's gone. [room]: how far a spot is lit.
 */
@Composable
fun TipSpotlight(anchors: TipAnchors, tip: SpotTip?, onNext: () -> Unit, onSkip: () -> Unit, room: () -> SpotRoom = { SpotRoom() }) {
    val light = remember { TipLight() }
    val reduced = rememberReducedMotion()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // A tip whose spot has gone keeps its place until it's passed on.
    val here = tip?.takeIf { t -> anchors.of(t.anchor) != null || light.tips.any { it.tip == t } }
    val over = tip == null
    LaunchedEffect(here, over) {
        val leaving = light.tips.filter { it.tip != here }
        if (here != null) {
            val first = !light.up
            val next = light.tips.firstOrNull { it.tip == here } ?: run {
                val spot = anchors.of(here.anchor) ?: return@LaunchedEffect
                TipLight.Shown(here, spot, anchors.shapeOf(here.anchor)).also {
                    light.from = light.now?.let { at ->
                        val lit = roundHole(anchors.follow(at, room()), at.shape, direction, density)
                        lerp(light.from ?: lit, lit, light.slide.value)
                    }
                    light.slide.snapTo(if (first || reduced) 1f else 0f)
                    light.tips += it
                }
            }
            light.now = next
            light.up = true
            if (reduced) {
                light.tips.removeAll(leaving)
                light.dim.snapTo(1f); next.grow.snapTo(1f)
                return@LaunchedEffect
            }
            launch { light.dim.animateTo(1f, tween(TIP_DIM_MS, easing = ButtonEase)) }
            launch { light.slide.animateTo(1f, tween(TIP_SLIDE_MS, easing = ButtonEase)) }
            launch { light.shrink(leaving, TIP_STEP_OUT_MS) }
            next.grow.animateTo(1f, tween(TIP_GROW_MS, delayMillis = if (first) 60 else 120, easing = ButtonEase))
        } else if (light.up) {
            if (reduced) { if (over) { light.dim.snapTo(0f); light.clear() } else light.tips.removeAll(leaving); return@LaunchedEffect }
            // Between two steps, the next one's spot not there yet: the dim stays.
            if (over) launch { light.dim.animateTo(0f, tween(TIP_DIM_MS, delayMillis = 60, easing = ButtonEase)); light.clear() }
            light.shrink(leaving, if (over) TIP_OUT_MS else TIP_STEP_OUT_MS)
        }
    }
    if (!light.up && here == null) return
    // Set again with each tip, so it's over anything a page has put there since.
    androidx.compose.runtime.key(here) { BackHandler { } }
    val ready = rememberTipReady(here) { light.now?.let { it.tip == here && it.grow.value >= 1f } == true }
    val scope = rememberCoroutineScope()
    val lit = remember { Animatable(0f) }
    fun lightUp() { scope.launch {
        // With reduced motion a plain change of colour: an animation would be over before it's seen.
        if (reduced) { lit.snapTo(1f); delay(TIP_LIT_MS.toLong()); lit.snapTo(0f) }
        else { lit.animateTo(1f, tween(TIP_LIT_MS * 3 / 10, easing = ButtonEase)); lit.animateTo(0f, tween(TIP_LIT_MS * 7 / 10, easing = FastOutSlowInEasing)) }
    } }
    Box(Modifier.fillMaxSize().semantics { paneTitle = tr("Guide") }.blockTouches { !ready.value }
        .pointerInput(Unit) { detectTapGestures { lightUp() } }) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = light.dim.value }) {
            val at = light.now ?: return@Canvas
            val spot = anchors.follow(at, room())
            drawRect(Color.Black.copy(alpha = SPOTLIGHT_DIM))
            val from = light.from
            val hole = if (from == null || light.slide.value >= 1f) spotlightHole(spot, at.shape, layoutDirection, this)
                else Path().apply { addRoundRect(lerp(from, roundHole(spot, at.shape, layoutDirection, this@Canvas), light.slide.value)) }
            drawPath(hole, Color.Black, blendMode = BlendMode.Clear)
        }
        light.tips.forEach { shown ->
            androidx.compose.runtime.key(shown) {
                val t = shown.tip
                val last = t.step >= t.steps - 1
                TipBubble(with(density) { anchors.follow(shown, room()).inflate(SPOTLIGHT_GAP.toPx()) }, { shown.grow.value },
                    // The one on its way out says nothing any more.
                    if (t == here) Modifier.semantics { paneTitle = tr("Tip") } else Modifier.clearAndSetSemantics { }) {
                    TipBody(t.kind, t.title, t.text, onClose = null, whole = true) {
                        if (t.steps > 1) {
                            Row(Modifier.weight(1f).padding(start = QeftoSpace.xs).semantics { contentDescription = tr("Step {} of {}", t.step + 1, t.steps) }, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs),
                                verticalAlignment = Alignment.CenterVertically) {
                                repeat(t.steps) { i ->
                                    Box(Modifier.height(6.dp).width(if (i == t.step) 16.dp else 6.dp)
                                        .background(if (i == t.step) QeftoColors.Accent else QeftoColors.Faint, CircleShape))
                                }
                            }
                            if (!last) TipAction(tr("Skip"), onSkip, strong = false)
                        }
                        GlassButton(if (last) tr("Got it") else tr("Next"), onNext, kind = ButtonKind.Primary, lit = { lit.value })
                    }
                }
            }
        }
    }
}
