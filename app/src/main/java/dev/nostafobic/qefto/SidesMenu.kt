package dev.nostafobic.qefto

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoMark
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.sideLight
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.Side
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * What the top bar's logo and the sides menu share (beta22.1): whether the menu is wanted, whether any of it is on
 * screen (the logo hides meanwhile, so there's only ever one), where the logo is, and the finger that held the logo
 * while it's still down, so sliding onto a side and letting go picks it.
 */
@Stable
internal class SidesMenuState {
    var open by mutableStateOf(false)
    var visible by mutableStateOf(false)
        internal set
    var anchor by mutableStateOf<Rect?>(null)
    /** The finger that held the logo, in root coordinates, while it's still down. */
    var finger by mutableStateOf<Offset?>(null)
    /** Counts each time that finger lifts. */
    var lifted by mutableIntStateOf(0)
    fun lift() { finger = null; lifted++ }
    /** rc11: how blurred the app behind the menu is, 0 to 1 ([sidesBlur]); read only while drawing. */
    var blur by mutableFloatStateOf(0f)
        internal set
    /**
     * rc11: the side being picked now is hidden under the grown piece, so the frame swaps to it at once instead of
     * turning the qefto ([dev.nostafobic.qefto.ui.shell.QeftoScaffold]'s instant turn).
     */
    var instant = false
        internal set
    /** rc11.1: the frame under the menu, recorded while the menu shows ([sidesFrame]), for the picture of the side being left. */
    internal var frame: androidx.compose.ui.graphics.layer.GraphicsLayer? = null
}

/**
 * rc11 (owner: "instead of theme preset background, use a blur background there, with increased blur effect"): the app
 * behind the sides menu blurred as the menu opens, [SIDES_BLUR] at its fullest. Only with live blur (Android 12+);
 * elsewhere the menu's own page-coloured backdrop hides the app as before.
 */
internal fun Modifier.sidesFrame(state: SidesMenuState, live: Boolean): Modifier = composed {
    val frame = androidx.compose.ui.graphics.rememberGraphicsLayer()
    state.frame = frame
    (if (!live) this else this.graphicsLayer {
        val amount = state.blur
        renderEffect = if (amount > 0.004f) SIDES_BLUR.toPx().let { r -> BlurEffect(r * amount, r * amount, TileMode.Clamp) } else null
    }).drawWithContent {
        // rc11.1: while the menu shows, the frame is drawn through a layer the menu can take a picture of when a side is
        // picked (the side being left, kept round the growing piece while the new side shows inside it).
        if (state.visible) {
            frame.record { this@drawWithContent.drawContent() }
            drawLayer(frame)
        } else drawContent()
    }
}

/**
 * N-359 (the owner after rc14: the menu "was a little bit faster before, now it feels slow and sloppy"): N-354 made
 * every spring critically damped but kept their stiffness, so the opening reached open at about 0.43 s instead of rc11's
 * 0.23 s. A critically damped spring is at 97 % when ω·t ≈ 5.35 (ω = √stiffness), so these are stiffer: open (the
 * tick) at about 0.24 s, folded home (the landing tick, 5 %) at about 0.19 s, still without overshoot. The lifts (420)
 * and the grow after a pick ([SIDES_GROW_MS]) stay as they were.
 */
internal const val SIDES_OPEN_STIFFNESS = 500f      // was 150
internal const val SIDES_FOLD_STIFFNESS = 600f      // was 210
/** A drag on the open menu let go of early: back open. */
internal const val SIDES_REOPEN_STIFFNESS = 500f    // was 220
/** The drag's pull towards the finger, sprung back to nothing. */
internal const val SIDES_PULL_STIFFNESS = 600f      // was 260 and 300
/** The whole logo leaning towards the finger. */
internal const val SIDES_LEAN_STIFFNESS = 400f      // was 260

/**
 * N-359/N-360 (the owner's recording of wrong side switches): holding the logo opens the menu with the finger still on
 * the logo. The menu's logo starts there, small, right under it, so the piece under the thumb was hovered at once; a
 * still finger sends no more moves, so it stayed hovered while the logo flew away, and letting go picked it: a side the
 * owner never chose, or the menu flashing shut when it was the current side. Now the holding finger hovers nothing
 * until the menu is open ([open], at the opening's tick) and has then slid more than the touch slop ([slop]) from where
 * it was at that moment: a deliberate slide. Only a piece hovered by that slide is picked on letting go; otherwise the
 * menu stays open for a tap or a slide.
 */
internal class ArmedSlide(private val slop: Float) {
    private var from: Offset? = null
    /** Whether the menu has come open since the finger went down. */
    var opened = false
        private set
    /** Whether the finger has slid on purpose since: only then does it hover and pick. */
    var armed = false
        private set

    fun reset() { from = null; opened = false; armed = false }

    /** The menu has just come open with the holding finger at [finger] (null: it's off the screen, or not known yet). */
    fun open(finger: Offset?) { opened = true; from = finger }

    /** The holding finger is at [finger]: true once it has slid on purpose, and from then on. */
    fun follow(finger: Offset): Boolean {
        if (armed) return true
        if (!opened) return false
        val start = from ?: finger.also { from = it }
        if ((finger - start).getDistance() > slop) armed = true
        return armed
    }
}

/** rc11: the sides menu's blur radius over the app (owner: "much more" than the notice card's 24 dp). */
internal val SIDES_BLUR = 64.dp

/**
 * rc11: how long the chosen piece takes to grow over the screen (rc11.1: with the new side's page inside it), and, with
 * Android's animations off, how long the menu takes to fade off the new side.
 */
internal const val SIDES_GROW_MS = 440
internal const val SIDES_REVEAL_MS = 210

/**
 * Each piece's outline as a region at 10× the glyph's 100-unit box, to tell exactly whether a finger is on a piece
 * (beta23.1: the nearest piece used to win from anywhere around the logo, so stray touches picked sides).
 */
private val pieceRegions: List<android.graphics.Region> by lazy {
    QeftoMark.paths.map { path ->
        val scaled = android.graphics.Path(path.asAndroidPath()).apply { transform(android.graphics.Matrix().apply { setScale(10f, 10f) }) }
        android.graphics.Region().apply { setPath(scaled, android.graphics.Region(0, 0, 1000, 1000)) }
    }
}

/** Whether [point] (100-unit box) is on piece [piece] or within [margin] units of it. */
private fun onPiece(piece: Int, point: Offset, margin: Float): Boolean {
    val region = pieceRegions[piece]
    if (region.contains((point.x * 10).toInt(), (point.y * 10).toInt())) return true
    if (margin <= 0f) return false
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4f
        if (region.contains(((point.x + cos(a) * margin) * 10).toInt(), ((point.y + sin(a) * margin) * 10).toInt())) return true
    }
    return false
}

/**
 * rc11: how far each piece reaches from its centroid to its nearest edge, in the glyph's 100-unit box: the grow scales
 * a piece until even this, its narrowest reach, covers the screen.
 */
private val pieceReach: List<Float> by lazy {
    QeftoMark.paths.indices.map { piece ->
        val c = QeftoMark.centroids[piece]
        (0 until 48).minOf { i ->
            val a = i * 2f * PI.toFloat() / 48f
            var r = 0f
            while (r < 100f && pieceRegions[piece].contains(((c.x + cos(a) * r) * 10).toInt(), ((c.y + sin(a) * r) * 10).toInt())) r += 0.5f
            r.coerceAtLeast(2f)
        }
    }
}

/** rc11: each piece's box in the glyph's 100-unit space, for its sheen. */
private val pieceBounds: List<Rect> by lazy {
    QeftoMark.paths.map { path -> android.graphics.RectF().also { path.asAndroidPath().computeBounds(it, true) }.let { Rect(it.left, it.top, it.right, it.bottom) } }
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.55f; val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

/** The outer edge of a side's piece in the mark's 100 units, from its left end to its right: its middle, its slope, and out. */
internal class SideEdge(from: Offset, to: Offset, centroid: Offset) {
    val middle = (from + to) / 2f
    val angle = kotlin.math.atan2(to.y - from.y, to.x - from.x) * 180f / PI.toFloat()
    val out = Offset(to.y - from.y, from.x - to.x).let { it / it.getDistance() }.let { n ->
        val away = middle - centroid
        if (n.x * away.x + n.y * away.y < 0f) n * -1f else n
    }
}

/** The outer edges of Media, Hub, Cloud and Files ([QeftoMark.clockwise]). */
internal val sideEdges: List<SideEdge> = listOf(
    Offset(49.02f, 0.84f) to Offset(90.29f, 29.08f), Offset(66.99f, 89.68f) to Offset(93.97f, 52.33f),
    Offset(12.65f, 76.99f) to Offset(47.84f, 99.32f), Offset(6.41f, 50.77f) to Offset(30.14f, 8.71f),
).mapIndexed { k, (from, to) -> SideEdge(from, to, QeftoMark.centroids[QeftoMark.clockwise[k]]) }

/** How far a side's name stands from its piece's edge; its own padding adds 4 dp. */
private val SIDES_NAME_GAP = 2.dp

/**
 * QEFTO's sides as a live, touchable logo (beta22.1, the owner: "make the logo sides moving, real-time zooming in and
 * out, with interaction and motion graphics").
 *
 * - **Opening** (hold the logo): the glyph leaves the top bar on a swinging curve with a twirl and unfolds piece by
 *   piece, each twisting into place (N-354: settling without overshooting).
 * - **Choosing**: keep the finger down and, once the menu is open, slide onto a side (N-359: a deliberate slide, see
 *   [ArmedSlide]), or touch the open logo and slide: the piece under the finger lifts out and grows while the others
 *   make way, with a tick per piece; letting go on it picks it. A plain tap on a piece or its name picks it too. The
 *   grey mark travels to the chosen piece, ticking at each step.
 * - **While open**: the pieces drift gently, and the whole logo leans towards the finger.
 * - **Closing**: drag anywhere off the logo and it shrinks back towards the top bar under the finger, in real time;
 *   let go early and it springs open again, go far enough and it folds home. A tap outside or Back folds it home too.
 *
 * Animated values are read only while drawing and placing.
 */
@Composable
internal fun SidesMenu(state: SidesMenuState, current: Side, pick: (Side) -> Unit) {
    val progress = remember { Animatable(0f) }
    val travel = remember { Animatable(0f) }
    val lifts = remember { List(4) { Animatable(0f) } }
    val lean = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val pull = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    // rc11 (owner: "the chosen piece will grow and the page will switch with the animation"): the chosen piece grows
    // over the screen ([grow], 0 → 1), the new side is put under it, then shows through as it fades ([reveal], 0 → 1).
    val grow = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    var growing by remember { mutableStateOf<Int?>(null) }
    // rc11.1 (owner: the grow "shows a blank screen … instead, it should show the side's page"): once the new side is put
    // under the menu ([swapped]), the growing piece is a window onto it; round it, a picture of the side being left
    // ([leaving]), blurred, keeps the menu's look.
    var swapped by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    // rc11.1: the grow is over: nothing of the menu is drawn while it's put back (a frame of the logo folded home showed).
    var finishing by remember { mutableStateOf(false) }
    val leavingLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var from by remember { mutableIntStateOf(current.ordinal) }
    var chosen by remember { mutableStateOf<Side?>(null) }
    var hovered by remember { mutableStateOf<Int?>(null) }
    val seenLift = remember { intArrayOf(state.lifted) }
    val slop = LocalViewConfiguration.current.touchSlop
    val slide = remember(slop) { ArmedSlide(slop) }

    LaunchedEffect(state.open) {
        if (state.open) {
            from = current.ordinal; chosen = null; hovered = null; travel.snapTo(0f); pull.snapTo(Offset.Zero)
            slide.reset()
            var locked = false
            progress.animateTo(1f, if (reduced) tween(0) else dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = SIDES_OPEN_STIFFNESS)) {
                // N-359: open: from here on the holding finger may slide onto a side.
                if (!locked && value > 0.97f) { locked = true; QeftoHaptics.tick(view); slide.open(state.finger) }
            }
            if (!slide.opened) slide.open(state.finger)
        } else {
            hovered = null
            // rc11: a side picked with the grow is already on screen: nothing folds home.
            if (growing != null) return@LaunchedEffect
            // rc25 (N-296): closed and never opened (the app's first frame, behind the opening): nothing to fold, and
            // no landing tick (it buzzed under the opening's end).
            if (progress.value == 0f && pull.value == Offset.Zero) return@LaunchedEffect
            var home = false
            launch { pull.animateTo(Offset.Zero, spring(dampingRatio = 1f, stiffness = SIDES_PULL_STIFFNESS)) }
            progress.animateTo(0f, if (reduced) tween(0) else dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = SIDES_FOLD_STIFFNESS)) {
                if (!home && value < 0.05f) { home = true; QeftoHaptics.land(view) }
            }
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { state.open || progress.value > 0.002f || growing != null }.collect { state.visible = it } }
    // rc11: the app behind blurs with the menu's opening, and is sharp again once the grown piece covers it.
    LaunchedEffect(Unit) {
        snapshotFlow {
            val open = progress.value.coerceIn(0f, 1f)
            when {
                growing == null -> open
                reduced -> open * (1f - reveal.value)
                // rc11.1: the new side is sharp under the menu; the side being left is the blurred picture round the piece.
                swapped -> 0f
                else -> open
            }
        }.collect { state.blur = it }
    }
    BackHandler(state.open) { state.open = false }
    val visible by remember { derivedStateOf { state.open || progress.value > 0.002f || growing != null } }
    if (!visible) return

    val ink = Qefto.palette.ink
    val background = QeftoColors.Background
    // rc11: frosted where the app behind is blurred live; the solid look stays elsewhere (Android 11, low RAM, live blur off).
    val frosted = Qefto.glass.quality == dev.nostafobic.qefto.design.GlassQuality.Backdrop
    val dark = Qefto.palette.dark
    val breath = if (reduced) null else rememberInfiniteTransition(label = "Sides drift")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart), label = "Drift")
    var origin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val big = minOf(w, h) * 0.62f
        val middle = Offset(w / 2f, h * 0.45f)
        val anchor = state.anchor
        val start = anchor?.center?.minus(origin) ?: Offset(w * 0.1f, h * 0.06f)
        val startSide = anchor?.width ?: (w * 0.08f)
        // The curve it swings along: down first, then across into the middle.
        val control = Offset(lerp(start.x, middle.x, 0.15f), lerp(start.y, middle.y, 1.05f))

        fun p() = progress.value
        fun side() = lerp(startSide, big, p())
        fun centre(): Offset {
            val t = p().coerceIn(0f, 1f)
            val u = 1f - t
            val onCurve = start * (u * u) + control * (2f * u * t) + middle * (t * t)
            // Past 1 (a spring's overshoot; none since N-354) it would keep going a touch beyond the middle, then come back.
            val beyond = (middle - control) * ((p() - 1f).coerceAtLeast(0f) * 0.3f)
            return onCurve + beyond + (lean.value + pull.value) * t
        }
        fun spin(): Float {
            val t = p().coerceIn(0f, 1f)
            return sin(PI.toFloat() * t) * -38f + lean.value.x / w * 18f
        }
        fun local(k: Int): Float = ((p() - k * 0.07f) / 0.79f).coerceIn(0f, 1f)
        fun spreadOf(k: Int): Float {
            val drift = breath?.value?.let { sin((it + k * 0.27f) * 2f * PI.toFloat()) * 0.014f * p().coerceIn(0f, 1f) } ?: 0f
            val pop = if (chosen?.ordinal == k) 0.07f * travel.value else 0f
            return 0.17f * easeOutBack(local(k)) + 0.11f * lifts[k].value + drift + pop
        }
        fun twistOf(k: Int): Float = sin(PI.toFloat() * local(k)) * 30f * (if (k % 2 == 0) 1f else -1f)
        /**
         * Where the middle of piece [k]'s outer edge is on screen, and which way is out from it, turning, twisting and
         * swelling with the piece (2.1.1, the owner's marked photo: the names stand along these edges).
         */
        fun edgeOf(k: Int): Pair<Offset, Offset> {
            val g = side(); val unit = g / 100f
            val centroid = QeftoMark.centroids[QeftoMark.clockwise[k]]
            val edge = sideEdges[k]
            val swell = 1f + 0.14f * lifts[k].value
            fun turned(o: Offset, degrees: Float): Offset {
                val a = degrees * PI.toFloat() / 180f
                return Offset(o.x * cos(a) - o.y * sin(a), o.x * sin(a) + o.y * cos(a))
            }
            val local = centroid + turned((edge.middle - centroid) * swell, twistOf(k)) + (centroid - Offset(50f, 50f)) * spreadOf(k)
            return centre() + turned((local - Offset(50f, 50f)) * unit, spin()) to turned(edge.out, spin() + twistOf(k))
        }
        fun light(): Float = chosen?.let { from + Math.floorMod(it.ordinal - from, 4) * travel.value } ?: from.toFloat()
        /** Where piece [k]'s centre is on screen, with all of the above. */
        fun pieceCentre(k: Int): Offset {
            val g = side(); val unit = g / 100f
            val centroid = QeftoMark.centroids[QeftoMark.clockwise[k]]
            val at = centre() - Offset(g / 2f, g / 2f) + (centroid + (centroid - Offset(50f, 50f)) * spreadOf(k)) * unit
            val a = spin() * PI.toFloat() / 180f
            val d = at - centre()
            return centre() + Offset(d.x * cos(a) - d.y * sin(a), d.x * sin(a) + d.y * cos(a))
        }
        /** Whether [at] (overlay coordinates) is over the logo at all, gaps included. */
        fun overLogo(at: Offset): Boolean = (at - centre()).getDistance() < side() * 0.62f
        /**
         * The piece under [at], or null (beta23.1): only on the piece itself, give or take a few units, a little more for
         * the piece already lifted so it doesn't flicker at its edge. Gaps and the space around pick nothing.
         */
        fun pieceAt(at: Offset): Int? {
            if (!overLogo(at)) return null
            val g = side(); val unit = g / 100f
            val c = centre()
            val a = -spin() * PI.toFloat() / 180f
            val d = at - c
            val upright = c + Offset(d.x * cos(a) - d.y * sin(a), d.x * sin(a) + d.y * cos(a))
            val corner = c - Offset(g / 2f, g / 2f)
            val order = QeftoMark.clockwise.indices.sortedByDescending { if (it == hovered) 1 else 0 }
            for (k in order) {
                val piece = QeftoMark.clockwise[k]
                val centroid = QeftoMark.centroids[piece]
                val away = (centroid - Offset(50f, 50f)) * spreadOf(k)
                var local = (upright - corner) / unit - away
                val grow = 1f + 0.14f * lifts[k].value
                local = centroid + (local - centroid) / grow
                val t = -twistOf(k) * PI.toFloat() / 180f
                val q = local - centroid
                local = centroid + Offset(q.x * cos(t) - q.y * sin(t), q.x * sin(t) + q.y * cos(t))
                if (onPiece(piece, local, if (k == hovered) 6f else 2.5f)) return k
            }
            return null
        }
        fun hover(k: Int?) {
            if (k == hovered) return
            hovered = k
            if (k != null) QeftoHaptics.tick(view)
            lifts.forEachIndexed { i, a -> scope.launch { a.animateTo(if (i == k) 1f else 0f, spring(dampingRatio = 1f, stiffness = 420f)) } }
        }
        fun leanTo(at: Offset?) {
            val target = if (at == null) Offset.Zero else ((at - centre()) * 0.05f).let { o ->
                val max = big * 0.06f
                if (o.getDistance() > max) o * (max / o.getDistance()) else o
            }
            scope.launch { lean.animateTo(target, spring(dampingRatio = 1f, stiffness = SIDES_LEAN_STIFFNESS)) }
        }
        fun choose(k: Int) {
            if (chosen != null || !state.open) return
            val side = Side.entries[k]
            chosen = side
            QeftoHaptics.select(view)
            leanTo(null)
            // rc11: the piece grows into the new side's page (reduced motion: the menu fades off the new side).
            if (side != current) scope.launch {
                growing = k
                // rc11.1: a picture of the side being left (only where it's shown blurred), then the new side goes under
                // the menu at once, and the piece grows over the screen with the new side's page inside it.
                if (!reduced && frosted) leaving = runCatching { state.frame?.toImageBitmap() }.getOrNull()
                state.instant = true
                pick(side)
                swapped = true
                if (!reduced) grow.animateTo(1f, tween(SIDES_GROW_MS, easing = SidesGrowEasing))
                QeftoHaptics.land(view)
                if (reduced) reveal.animateTo(1f, tween(SIDES_REVEAL_MS, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
                finishing = true
                state.open = false
                progress.snapTo(0f); pull.snapTo(Offset.Zero); lean.snapTo(Offset.Zero)
                lifts.forEach { it.snapTo(0f) }
                grow.snapTo(0f); reveal.snapTo(0f)
                hovered = null; chosen = null
                state.instant = false
                swapped = false; leaving = null
                growing = null
                finishing = false
            } else scope.launch {
                val steps = Math.floorMod(side.ordinal - from, 4)
                if (steps > 0 && !reduced) {
                    var passed = 0
                    travel.animateTo(1f, tween(110 * steps + 90, easing = FastOutSlowInEasing)) {
                        val at = (value * steps + 0.08f).toInt()
                        if (at > passed) { passed = at; QeftoHaptics.tick(view) }
                    }
                } else travel.snapTo(1f)
                hover(null)
                pick(side)
                state.open = false
            }
        }

        // The finger that held the logo: once the menu is open, slide onto a side and let go to pick it (N-359: not
        // before, and not without a deliberate slide; see ArmedSlide).
        LaunchedEffect(Unit) {
            snapshotFlow { state.finger }.collect { f ->
                if (f == null || chosen != null) return@collect
                if (!slide.follow(f)) return@collect
                val at = f - origin
                hover(pieceAt(at)); leanTo(at)
            }
        }
        LaunchedEffect(state.lifted) {
            if (state.lifted == seenLift[0]) return@LaunchedEffect
            seenLift[0] = state.lifted
            val slid = slide.armed
            slide.reset()
            if (slid) hovered?.let(::choose) ?: leanTo(null) else leanTo(null)
        }

        /** rc11: how far the grow has gone, 0 → 1. */
        fun g() = if (growing == null) 0f else grow.value
        /**
         * rc11.1: the growing piece's outline on screen, once the new side is under it: it grows from where it is until
         * even its narrowest part covers the screen, moving to the middle as it goes. Null when nothing grows.
         */
        fun window(w: Float, h: Float): androidx.compose.ui.graphics.Path? {
            val big = growing ?: return null
            if (reduced || !swapped) return null
            val grown = grow.value
            val gl = side(); val unit = gl / 100f
            val c = centre(); val corner = c - Offset(gl / 2f, gl / 2f)
            val piece = QeftoMark.clockwise[big]
            val centroid = QeftoMark.centroids[piece]
            val away = (centroid - Offset(50f, 50f)) * spreadOf(big)
            val swell = 1f + 0.14f * lifts[big].value
            val at = pieceCentre(big)
            val reachPx = pieceReach[piece] * unit * swell
            val needed = (kotlin.math.hypot(w / 2f, h / 2f) * 1.06f / reachPx).coerceAtLeast(1f)
            val s = kotlin.math.exp(kotlin.math.ln(needed) * grown)
            val move = (Offset(w / 2f, h / 2f) - at) * grown
            val m = android.graphics.Matrix().apply {
                postScale(swell, swell, centroid.x, centroid.y)
                postRotate(twistOf(big), centroid.x, centroid.y)
                postScale(unit, unit)
                postTranslate(corner.x + away.x * unit, corner.y + away.y * unit)
                postRotate(spin(), c.x, c.y)
                postScale(s, s, at.x, at.y)
                postTranslate(move.x, move.y)
            }
            return android.graphics.Path(QeftoMark.paths[piece].asAndroidPath()).apply { transform(m) }.asComposePath()
        }
        /** rc11: what's left of the menu's words and icons while the piece grows over them. */
        fun words() = if (finishing) 0f else (1f - g() * 3f).coerceIn(0f, 1f) * (if (growing != null && reduced) 1f - reveal.value else 1f)

        // Backdrop: blooms in with the logo; touches here drive the logo. rc11: over the blurred app, a shade (dark
        // themes) or a light veil (light themes) instead of the page colour, so the app shows through, blurred.
        val shade = if (!frosted) background else if (dark) Color.Black.copy(alpha = SIDES_SHADE_DARK) else Color.White.copy(alpha = SIDES_VEIL_LIGHT)
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = (p() * 1.4f).coerceIn(0f, 1f) * (if (growing != null && reduced) 1f - reveal.value else 1f)
        }.drawBehind {
            if (finishing) return@drawBehind
            val hole = window(size.width, size.height)
            if (hole == null) { drawRect(shade); return@drawBehind }
            // rc11.1: everything but the growing piece: the side being left, blurred and shaded as the menu showed it
            // (or the page colour where there's no picture of it); inside the piece, the new side's page.
            clipPath(hole, androidx.compose.ui.graphics.ClipOp.Difference) {
                val picture = leaving
                if (picture != null) {
                    val r = SIDES_BLUR.toPx() * p().coerceIn(0f, 1f)
                    leavingLayer.renderEffect = if (r > 0.5f) BlurEffect(r, r, TileMode.Clamp) else null
                    leavingLayer.record { drawImage(picture, topLeft = -origin) }
                    drawLayer(leavingLayer)
                    drawRect(shade)
                } else drawRect(background)
            }
        }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (chosen != null || !state.open) return@awaitEachGesture
                    // On the logo (gaps included) a finger hovers and picks; elsewhere it closes or zooms back.
                    val onLogo = overLogo(down.position)
                    var total = Offset.Zero
                    var moved = false
                    if (onLogo) { hover(pieceAt(down.position)); leanTo(down.position) }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            when {
                                onLogo -> hovered?.let(::choose) ?: leanTo(null)
                                !moved -> state.open = false
                                // Let go of the real-time zoom: far enough folds it home, otherwise it springs open.
                                progress.value < 0.72f -> state.open = false
                                else -> scope.launch {
                                    launch { pull.animateTo(Offset.Zero, spring(dampingRatio = 1f, stiffness = SIDES_PULL_STIFFNESS)) }
                                    progress.animateTo(1f, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = SIDES_REOPEN_STIFFNESS))
                                }
                            }
                            break
                        }
                        total += change.position - change.previousPosition
                        if (total.getDistance() > viewConfiguration.touchSlop) moved = true
                        if (onLogo) { hover(pieceAt(change.position)); leanTo(change.position) }
                        else if (moved) {
                            val p = (1f - total.getDistance() / (big * 1.25f)).coerceIn(0.05f, 1f)
                            scope.launch { progress.snapTo(p); pull.snapTo(total * 0.35f) }
                        }
                        change.consume()
                    }
                }
            })

        // The logo itself, drawn piece by piece.
        Canvas(Modifier.fillMaxSize()) {
            if (finishing) return@Canvas
            val g = side()
            val unit = g / 100f
            val c = centre()
            val corner = c - Offset(g / 2f, g / 2f)
            val lit = light()
            val anyLift = lifts.maxOf { it.value }
            val grown = g()
            val big = growing
            fun piece(k: Int, extra: Float, fade: Float) {
                val piece = QeftoMark.clockwise[k]
                val centroid = QeftoMark.centroids[piece]
                val away = (centroid - Offset(50f, 50f)) * spreadOf(k)
                val lift = lifts[k].value
                val swell = (1f + 0.14f * lift + (if (chosen?.ordinal == k) 0.06f * travel.value else 0f)) * extra
                val dim = 1f - 0.3f * (anyLift - lift).coerceAtLeast(0f)
                val light = sideLight(lit, k)
                withTransform({
                    translate(corner.x + away.x * unit, corner.y + away.y * unit)
                    scale(unit, unit, pivot = Offset.Zero)
                    rotate(twistOf(k), pivot = centroid)
                    scale(swell, swell, pivot = centroid)
                }) {
                    val path = QeftoMark.paths[piece]
                    if (!frosted) drawPath(path, ink, alpha = (1f - 0.58f * light) * dim * fade)
                    else glassPiece(path, pieceBounds[piece], ink, dark, (SIDES_PIECE - (SIDES_PIECE - SIDES_CURRENT) * light) * dim * fade,
                        SIDES_RIM.toPx() / (unit * swell), fade)
                }
            }
            rotate(spin(), pivot = c) {
                QeftoMark.clockwise.indices.forEach { k ->
                    if (k == big && !reduced) return@forEach
                    // rc11: the others shrink and fade as the chosen piece grows.
                    piece(k, 1f - 0.35f * grown, (1f - grown * 1.8f).coerceIn(0f, 1f) * (if (big != null && reduced) 1f - reveal.value else 1f))
                }
            }
            // rc11.1: the growing piece is a window onto the new side; its glass edge fades as it covers the screen.
            window(size.width, size.height)?.let { hole ->
                val edge = (1f - grown * 1.4f).coerceIn(0f, 1f)
                if (edge > 0f) drawPath(hole, if (frosted) Color.White.copy(alpha = 0.55f * edge) else ink.copy(alpha = 0.5f * edge),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(SIDES_RIM.toPx() * 1.5f))
            }
        }

        QeftoMark.clockwise.indices.forEach { k ->
            val target = Side.entries[k]
            // The side's icon, cut out of its piece; it pops in as the piece unfolds and grows with it when lifted.
            QeftoIcon(target.icon, null, size = 26.dp, tint = background, modifier = Modifier.layout { measurable, constraints ->
                val icon = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(icon.width, icon.height) {
                    val at = pieceCentre(k)
                    icon.place((at.x - icon.width / 2f).toInt(), (at.y - icon.height / 2f).toInt())
                }
            }.graphicsLayer {
                val shown = ((local(k) - 0.45f) / 0.4f).coerceIn(0f, 1f)
                alpha = shown * words()
                val s = (0.4f + 0.6f * easeOutBack(shown)) * (1f + 0.18f * lifts[k].value)
                scaleX = s; scaleY = s
                rotationZ = spin() + twistOf(k)
            })
            // Its name along the piece's outer edge, just off it, sliding out from the piece (2.1.1, the owner's marked
            // photo; it stood level, further out). It turns with the piece.
            QeftoText(target.title, style = Qefto.type.label,
                // rc11: on the frosted menu every name is in the ink (owner's example), over the shade.
                color = if (frosted || target == (chosen ?: current) || hovered == k) QeftoColors.White else QeftoColors.Muted,
                modifier = Modifier.layout { measurable, constraints ->
                    val label = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(label.width, label.height) {
                        val shown = ((local(k) - 0.55f) / 0.4f).coerceIn(0f, 1f)
                        val (edge, out) = edgeOf(k)
                        val at = edge + out * (label.height / 2f + SIDES_NAME_GAP.toPx() * easeOutBack(shown))
                        label.place((at.x - label.width / 2f).toInt(), (at.y - label.height / 2f).toInt())
                    }
                }.graphicsLayer {
                    alpha = ((local(k) - 0.55f) / 0.4f).coerceIn(0f, 1f) * words()
                    rotationZ = sideEdges[k].angle + spin() + twistOf(k)
                }
                    .qeftoClickable(label = "${target.title}: ${target.tagline}", shape = RoundedCornerShape(QeftoRadius.chip)) { choose(k) }
                    .padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs)
                    .semantics { contentDescription = if (target == current) tr("{}, current side", target.title) else target.title })
        }
        QeftoText(tr("Slide to a side, or tap one"), style = Qefto.type.caption, color = if (frosted) ink.copy(alpha = SIDES_HINT) else QeftoColors.Muted, modifier = Modifier.layout { measurable, constraints ->
            val text = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(text.width, text.height) {
                text.place((middle.x - text.width / 2f).toInt(), (middle.y + big / 2f + 84.dp.toPx()).toInt())
            }
        }.graphicsLayer { alpha = ((p() - 0.75f) / 0.25f).coerceIn(0f, 1f) * (1f - lifts.maxOf { it.value } * 0.6f) * words() })
    }
}

/**
 * rc11: a frosted piece of the menu (owner's example): the ink as light glass over the blurred app ([fill] its opacity),
 * a soft sheen from its top and a hairline of light round its edge ([rim] wide in the path's units), [fade] taking the
 * sheen and rim away. Drawn in the glyph's 100-unit space.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.glassPiece(path: androidx.compose.ui.graphics.Path, box: Rect, ink: Color, dark: Boolean,
    fill: Float, rim: Float, fade: Float) {
    if (fill > 0f) drawPath(path, ink, alpha = fill)
    if (fade <= 0f) return
    val shine = if (dark) Color.White else Color.White
    drawPath(path, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(shine.copy(alpha = (if (dark) 0.22f else 0.16f) * fade), Color.Transparent),
        box.top, box.bottom))
    clipPath(path) {
        drawPath(path, androidx.compose.ui.graphics.Brush.verticalGradient(
            listOf(shine.copy(alpha = (if (dark) 0.55f else 0.4f) * fade), shine.copy(alpha = (if (dark) 0.12f else 0.1f) * fade)), box.top, box.bottom),
            style = androidx.compose.ui.graphics.drawscope.Stroke(rim * 2f))
    }
}

/** rc11: the grow's pace: it gathers speed, then slows as it covers the screen. */
/** rc11: the grow's curve (2.1.0 rc3 list part 6: the theme grow's too, ThemeGrow.kt). */
internal val SidesGrowEasing = androidx.compose.animation.core.CubicBezierEasing(0.45f, 0f, 0.2f, 1f)

/** rc11, measured on the owner's example: the pieces' glass (light grey over the darkened blur), the current side's darker. */
internal const val SIDES_PIECE = 0.56f
internal const val SIDES_CURRENT = 0.21f
internal val SIDES_RIM = 1.dp
/** rc11: the shade over the blurred app in dark themes, the light veil in light themes, and the hint's ink. */
internal const val SIDES_SHADE_DARK = 0.42f
internal const val SIDES_VEIL_LIGHT = 0.46f
internal const val SIDES_HINT = 0.62f
