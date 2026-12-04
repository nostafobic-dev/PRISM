package dev.nostafobic.prism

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismHaptics
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMark
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.design.rememberReducedMotion
import dev.nostafobic.prism.design.sideLight
import dev.nostafobic.prism.ui.shell.Side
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
}

/**
 * Each piece's outline as a region at 10× the glyph's 100-unit box, to tell exactly whether a finger is on a piece
 * (beta23.1: the nearest piece used to win from anywhere around the logo, so stray touches picked sides).
 */
private val pieceRegions: List<android.graphics.Region> by lazy {
    PrismMark.paths.map { path ->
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

private fun easeOutBack(t: Float): Float {
    val c1 = 1.55f; val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

/**
 * PRISM's sides as a live, touchable logo (beta22.1, the owner: "make the logo sides moving, real-time zooming in and
 * out, with interaction and motion graphics").
 *
 * - **Opening** (hold the logo): the glyph leaves the top bar on a swinging curve with a twirl and unfolds piece by
 *   piece, each twisting into place and overshooting a little before it settles.
 * - **Choosing**: keep the finger down and slide onto a side, or touch the open logo and slide: the piece under the
 *   finger lifts out and grows while the others make way, with a tick per piece; letting go on it picks it. A plain
 *   tap on a piece or its name picks it too. The grey mark travels to the chosen piece, ticking at each step.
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
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var from by remember { mutableIntStateOf(current.ordinal) }
    var chosen by remember { mutableStateOf<Side?>(null) }
    var hovered by remember { mutableStateOf<Int?>(null) }
    val seenLift = remember { intArrayOf(state.lifted) }

    LaunchedEffect(state.open) {
        if (state.open) {
            from = current.ordinal; chosen = null; hovered = null; travel.snapTo(0f); pull.snapTo(Offset.Zero)
            var locked = false
            progress.animateTo(1f, if (reduced) tween(0) else spring(dampingRatio = 0.6f, stiffness = 150f)) {
                if (!locked && value > 0.97f) { locked = true; PrismHaptics.tick(view) }
            }
        } else {
            hovered = null
            var home = false
            launch { pull.animateTo(Offset.Zero, spring(dampingRatio = 0.9f, stiffness = 300f)) }
            progress.animateTo(0f, if (reduced) tween(0) else spring(dampingRatio = 0.82f, stiffness = 210f)) {
                if (!home && value < 0.05f) { home = true; PrismHaptics.land(view) }
            }
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { state.open || progress.value > 0.002f }.collect { state.visible = it } }
    BackHandler(state.open) { state.open = false }
    val visible by remember { derivedStateOf { state.open || progress.value > 0.002f } }
    if (!visible) return

    val ink = Prism.palette.ink
    val background = PrismColors.Background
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
            // Past 1 (the spring's overshoot) it keeps going a touch beyond the middle, then comes back.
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
        fun light(): Float = chosen?.let { from + Math.floorMod(it.ordinal - from, 4) * travel.value } ?: from.toFloat()
        /** Where piece [k]'s centre is on screen, with all of the above. */
        fun pieceCentre(k: Int): Offset {
            val g = side(); val unit = g / 100f
            val centroid = PrismMark.centroids[PrismMark.clockwise[k]]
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
            val order = PrismMark.clockwise.indices.sortedByDescending { if (it == hovered) 1 else 0 }
            for (k in order) {
                val piece = PrismMark.clockwise[k]
                val centroid = PrismMark.centroids[piece]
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
            if (k != null) PrismHaptics.tick(view)
            lifts.forEachIndexed { i, a -> scope.launch { a.animateTo(if (i == k) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 420f)) } }
        }
        fun leanTo(at: Offset?) {
            val target = if (at == null) Offset.Zero else ((at - centre()) * 0.05f).let { o ->
                val max = big * 0.06f
                if (o.getDistance() > max) o * (max / o.getDistance()) else o
            }
            scope.launch { lean.animateTo(target, spring(dampingRatio = 0.7f, stiffness = 260f)) }
        }
        fun choose(k: Int) {
            if (chosen != null || !state.open) return
            val side = Side.entries[k]
            chosen = side
            PrismHaptics.select(view)
            leanTo(null)
            scope.launch {
                val steps = Math.floorMod(side.ordinal - from, 4)
                if (steps > 0 && !reduced) {
                    var passed = 0
                    travel.animateTo(1f, tween(110 * steps + 90, easing = FastOutSlowInEasing)) {
                        val at = (value * steps + 0.08f).toInt()
                        if (at > passed) { passed = at; PrismHaptics.tick(view) }
                    }
                } else travel.snapTo(1f)
                hover(null)
                pick(side)
                state.open = false
            }
        }

        // The finger that held the logo: slide onto a side, let go to pick it.
        LaunchedEffect(Unit) {
            snapshotFlow { state.finger }.collect { f ->
                if (f == null || chosen != null) return@collect
                val at = f - origin
                hover(pieceAt(at)); leanTo(at)
            }
        }
        LaunchedEffect(state.lifted) {
            if (state.lifted == seenLift[0]) return@LaunchedEffect
            seenLift[0] = state.lifted
            hovered?.let(::choose) ?: leanTo(null)
        }

        // Backdrop: blooms in with the logo; touches here drive the logo.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (p() * 1.4f).coerceIn(0f, 1f) }.background(background)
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
                                    launch { pull.animateTo(Offset.Zero, spring(dampingRatio = 0.6f, stiffness = 260f)) }
                                    progress.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 220f))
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
            val g = side()
            val unit = g / 100f
            val c = centre()
            val corner = c - Offset(g / 2f, g / 2f)
            val lit = light()
            val anyLift = lifts.maxOf { it.value }
            rotate(spin(), pivot = c) {
                PrismMark.clockwise.forEachIndexed { k, piece ->
                    val centroid = PrismMark.centroids[piece]
                    val away = (centroid - Offset(50f, 50f)) * spreadOf(k)
                    val lift = lifts[k].value
                    val grow = 1f + 0.14f * lift + (if (chosen?.ordinal == k) 0.06f * travel.value else 0f)
                    val dim = 1f - 0.3f * (anyLift - lift).coerceAtLeast(0f)
                    val alpha = (1f - 0.58f * sideLight(lit, k)) * dim
                    withTransform({
                        translate(corner.x + away.x * unit, corner.y + away.y * unit)
                        scale(unit, unit, pivot = Offset.Zero)
                        rotate(twistOf(k), pivot = centroid)
                        scale(grow, grow, pivot = centroid)
                    }) { drawPath(PrismMark.paths[piece], ink, alpha = alpha) }
                }
            }
        }

        PrismMark.clockwise.forEachIndexed { k, piece ->
            val target = Side.entries[k]
            val d = PrismMark.centroids[piece] - Offset(50f, 50f)
            val dir = d / d.getDistance()
            // The side's icon, cut out of its piece; it pops in as the piece unfolds and grows with it when lifted.
            PrismIcon(target.icon, null, size = 26.dp, tint = background, modifier = Modifier.layout { measurable, constraints ->
                val icon = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(icon.width, icon.height) {
                    val at = pieceCentre(k)
                    icon.place((at.x - icon.width / 2f).toInt(), (at.y - icon.height / 2f).toInt())
                }
            }.graphicsLayer {
                val shown = ((local(k) - 0.45f) / 0.4f).coerceIn(0f, 1f)
                alpha = shown
                val s = (0.4f + 0.6f * easeOutBack(shown)) * (1f + 0.18f * lifts[k].value)
                scaleX = s; scaleY = s
                rotationZ = spin() + twistOf(k)
            })
            // Its name, sliding out from the piece.
            PrismText(target.title, style = Prism.type.label,
                color = if (target == (chosen ?: current) || hovered == k) PrismColors.White else PrismColors.Muted,
                modifier = Modifier.layout { measurable, constraints ->
                    val label = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    layout(label.width, label.height) {
                        val shown = ((local(k) - 0.55f) / 0.4f).coerceIn(0f, 1f)
                        val reach = side() * 0.5f + (12.dp.toPx() + 18.dp.toPx() * easeOutBack(shown)) + 10.dp.toPx() * lifts[k].value
                        val at = centre() + dir * reach
                        label.place((at.x - label.width / 2f).toInt(), (at.y - label.height / 2f).toInt())
                    }
                }.graphicsLayer { alpha = ((local(k) - 0.55f) / 0.4f).coerceIn(0f, 1f) }
                    .prismClickable(label = "${target.title}: ${target.tagline}", shape = RoundedCornerShape(PrismRadius.chip)) { choose(k) }
                    .padding(horizontal = PrismSpace.s, vertical = PrismSpace.xs)
                    .semantics { contentDescription = target.title + if (target == current) ", current side" else "" })
        }
        PrismText("Slide to a side, or tap one", style = Prism.type.caption, color = PrismColors.Muted, modifier = Modifier.layout { measurable, constraints ->
            val text = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(text.width, text.height) {
                text.place((middle.x - text.width / 2f).toInt(), (middle.y + big / 2f + 84.dp.toPx()).toInt())
            }
        }.graphicsLayer { alpha = ((p() - 0.75f) / 0.25f).coerceIn(0f, 1f) * (1f - lifts.maxOf { it.value } * 0.6f) })
    }
}
