package dev.nostafobic.qefto.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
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
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * 2.0.1 part 5b (the owner's tip designs, N-322): one kit for every tip, from the owner's sheet (made on Linen; every
 * colour here is the theme's own, so each theme gets its version):
 *  - [TipMark]: the mark a tip leads with, by [TipKind]: a bulb (Simple), the QEFTO mark (Feature), and an i, a tick or
 *    an ! on a disc of the theme's accent, success or caution colour (Info, Success, Warning).
 *  - [TipBody]: mark, title, words, a close ✕ and actions; inside the bottom tip card, a bubble and a spotlight.
 *  - [TipBubble]: a floating glass tip (A) pointing at a spot on screen ([tipAnchor]), below it or above it.
 *  - [TipInline]: an inline card (B) that lives in a page until it's closed, with a stripe of its colour.
 *  - [TipSpotlight]: a coachmark (C): the screen dims but for one spot, cut out in the spot's own shape with nothing
 *    round it (the owner's rc5 list, item 3), with a bubble, step dots, Skip and Next.
 * Shape 24 dp, the theme's glass with its soft shadow, fade + slight rise in (none with reduced motion).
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
 * 2.1.0 (370), the owner after 369: a tap meant for the page, made just as a tip came up, closed the tip before it was
 * read (N-369). How long a tip that covers the page has to have been fully in sight before a tap beside it (or Back)
 * closes it: longer than a tap already on its way takes to land, short enough (under a second with the fade in) that the
 * screen never feels stuck.
 */
const val TIP_GUARD_MS = 500L

/**
 * Whether a tap beside a tip may close it yet ([TIP_GUARD_MS] after [appear] is done). The time counts only while QEFTO
 * is what's in front: under Android's notification question, on the first run, nobody has seen the tip yet.
 */
@Composable
fun rememberTipClosable(appear: Animatable<Float, AnimationVector1D>): State<Boolean> {
    val closable = remember { mutableStateOf(false) }
    val inFront = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(inFront) {
        closable.value = false
        if (!inFront) return@LaunchedEffect
        while (appear.value < 1f) androidx.compose.runtime.withFrameNanos { }
        delay(TIP_GUARD_MS)
        closable.value = true
    }
    return closable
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

/** A tip's insides: its mark, title and words, the ✕ (when [onClose]) and its [actions], right-aligned under them. */
@Composable
fun TipBody(kind: TipKind, title: String?, text: String, onClose: (() -> Unit)?, closeLabel: String = "Close tip",
    actions: (@Composable RowScope.() -> Unit)? = null) {
    Column {
        Row(verticalAlignment = Alignment.Top) {
            TipMark(kind, Modifier.padding(top = QeftoSpace.xxs))
            Column(Modifier.weight(1f).padding(start = QeftoSpace.m, top = QeftoSpace.xs, end = if (onClose == null) QeftoSpace.s else 0.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                if (!title.isNullOrBlank()) QeftoText(title, style = Qefto.type.headline, color = QeftoColors.White, maxLines = 2)
                QeftoText(text, style = Qefto.type.callout, color = QeftoColors.Silver, maxLines = 4)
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

/**
 * A floating glass tip pointing at [target] (root coordinates): under it when it fits above [keepClear] from the
 * bottom (the tab bar), over it when not. Fills its parent, which must sit at the root's corner.
 */
@Composable
fun TipBubble(target: Rect, modifier: Modifier = Modifier, keepClear: Dp = 0.dp,
    /** Solid glass (over the spotlight's dim, see-through glass would turn grey). */
    solid: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val tail = 10.dp
        val width = minOf(maxWidth - QeftoSpace.l * 2, 340.dp)
        val sidePx = with(density) { QeftoSpace.l.toPx() }
        val gapPx = with(density) { QeftoSpace.xxs.toPx() }
        val widthPx = with(density) { width.toPx() }
        val clearPx = with(density) { keepClear.toPx() }
        val fullW = constraints.maxWidth.toFloat()
        val fullH = constraints.maxHeight.toFloat()
        var height by remember { mutableIntStateOf(0) }
        val below = target.bottom + gapPx + height <= fullH - clearPx || target.top - gapPx - height < 0f
        val x = (target.center.x - widthPx / 2f).coerceIn(sidePx, (fullW - sidePx - widthPx).coerceAtLeast(sidePx))
        val y = if (below) target.bottom + gapPx else target.top - gapPx - height
        val shape = remember(target.center.x - x, below) { TipBubbleShape(target.center.x - x, below, tail, QeftoRadius.tile) }
        val appear = rememberTipAppear()
        Column(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(width)
            .onSizeChanged { height = it.height }
            .tipAppear { if (height == 0) 0f else appear.value }
            .semantics { paneTitle = "Tip" }
            // Taps on the bubble stay on it (under a spotlight, they'd close it).
            .pointerInput(Unit) { detectTapGestures { } }
            .glass(shape, Qefto.glass, solid = solid)
            .padding(start = QeftoSpace.l, end = QeftoSpace.xs, top = (if (below) tail else 0.dp) + QeftoSpace.m,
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

/**
 * A coachmark: the screen dims but for [target] (root coordinates), cut out in its own [shape] ([tipAnchor]'s), with no
 * line or glow round it (the owner's rc5 list, item 3), and a bubble says what it is. Step dots when there are several
 * [steps]; Next goes on, Skip ends it, and so do Back and a tap on the dim once it has been in sight for a moment
 * ([rememberTipClosable]). Nothing on it answers while it fades in.
 */
@Composable
fun TipSpotlight(target: Rect, step: Int, steps: Int, title: String, text: String, onNext: () -> Unit, onSkip: () -> Unit,
    kind: TipKind = TipKind.Feature, keepClear: Dp = 0.dp, shape: Shape = SpotShape) {
    val appear = rememberTipAppear()
    val closable = rememberTipClosable(appear)
    val accent = QeftoColors.Accent
    val density = LocalDensity.current
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    val hole = remember(target, shape, direction, density) { spotlightHole(target, shape, direction, density) }
    val clear = remember(target, density) { with(density) { target.inflate(SPOTLIGHT_GAP.toPx()) } }
    BackHandler { if (closable.value) onSkip() }
    Box(Modifier.fillMaxSize().semantics { paneTitle = "Guide" }.blockTouches { appear.value < 1f }) {
        Canvas(Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = appear.value }
            .blockTouches { !closable.value }
            .pointerInput(Unit) { detectTapGestures { onSkip() } }) {
            drawRect(Color.Black.copy(alpha = SPOTLIGHT_DIM))
            drawPath(hole, Color.Black, blendMode = BlendMode.Clear)
        }
        TipBubble(clear, keepClear = keepClear, solid = true) {
            TipBody(kind, title, text, onClose = null) {
                if (steps > 1) {
                    Row(Modifier.weight(1f).padding(start = QeftoSpace.xs).semantics { contentDescription = "Step ${step + 1} of $steps" }, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs),
                        verticalAlignment = Alignment.CenterVertically) {
                        repeat(steps) { i ->
                            Box(Modifier.height(6.dp).width(if (i == step) 16.dp else 6.dp)
                                .background(if (i == step) accent else QeftoColors.Faint, CircleShape))
                        }
                    }
                    if (step < steps - 1) TipAction("Skip", onSkip, strong = false)
                }
                GlassButton(if (step < steps - 1) "Next" else "Got it", onNext, kind = ButtonKind.Primary)
            }
        }
    }
}
