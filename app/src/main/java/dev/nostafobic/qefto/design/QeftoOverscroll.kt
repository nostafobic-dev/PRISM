package dev.nostafobic.qefto.design

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.exp

/** Where page content starts below the floating top bar, so the pull mark appears just above it. */
val LocalPullInset = compositionLocalOf<Dp> { 0.dp }

/** Where page content ends above the floating tab bar, so the bottom pull shows just below it. */
val LocalPullBottomInset = compositionLocalOf<Dp> { 0.dp }

/** A page's refresh, started by a full pull at the top (beta11). [busy] keeps the spinning mark showing. */
class PullRefresh internal constructor() {
    var busy by mutableStateOf(false)
        internal set
    /**
     * 2.0.1 (owner: "show a refresh animation everytime the user refreshes the page, even if no data is changed"): goes
     * up by one each time a refresh has finished and the mark has landed, as the page fades back in. Counters replay
     * their count on it ([CountUp]) and panels read their state again.
     */
    var round by mutableIntStateOf(0)
        internal set
    internal var start: () -> Unit = {}
}

/** The page's refresh round ([PullRefresh.round]), or 0 on a page that can't refresh. */
@Composable
fun refreshRound(): Int = LocalPullRefresh.current?.round ?: 0

val LocalPullRefresh = compositionLocalOf<PullRefresh?> { null }

/** Lets the page inside refresh with a pull from the top: [onRefresh] runs while the QEFTO mark spins. */
@Composable
fun PullToRefresh(onRefresh: suspend () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val refresh = remember { PullRefresh() }
    refresh.start = {
        if (!refresh.busy) scope.launch {
            refresh.busy = true
            val started = System.currentTimeMillis()
            try { onRefresh() } finally {
                // Long enough to see that something happened, even when the refresh was instant.
                delay((700 - (System.currentTimeMillis() - started)).coerceAtLeast(0))
                refresh.busy = false
            }
        }
    }
    CompositionLocalProvider(LocalPullRefresh provides refresh, content = content)
}

/**
 * rc22: the pull mark's colour: the theme's accent where it stands out on the page (3:1, as a mark needs), else its
 * title colour, then its other colours, else the text colour.
 */
internal fun pullMarkColor(palette: QeftoPalette): Color =
    // 2.1.0 rc3 list part 7: [mark] first, the bold colour or (Cobalt's pink on its blue) the shade of it that reads.
    listOf(palette.mark, palette.accent, palette.title, palette.violet, palette.blue, palette.orange, palette.rose)
        .firstOrNull { contrastRatio(it, palette.background) >= 3f } ?: palette.ink

/**
 * QEFTO's edge behaviour for every scrolling page, instead of Android's stretch. At the top, the page gives a
 * little with growing resistance and the QEFTO mark assembles in the gap (a tick when complete); where the page can
 * refresh, letting go then refreshes while the mark turns, its pieces parting and gathering in time. At the bottom, three dots rise one after another
 * (a soft tick). Flings never bounce. Horizontal lists just stop.
 */
object QeftoOverscrollFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = QeftoOverscroll()
    override fun hashCode(): Int = 0x5052
    override fun equals(other: Any?): Boolean = other === this
}

/** One beat of the refreshing mark: the pieces part and gather once per turn (beta23.1: quicker). */
private const val CYCLE_NANOS = 800_000_000f

/** The top edge's resistance (beta26: 1.3, was 1.6, so a refresh takes a lighter pull). */
private const val TOP_RESISTANCE = 1.3f

/**
 * The refreshing mark always turns at least this many times, so a quick refresh still shows its whole rhythm.
 * beta94 (owner: "the qefto logo rotates 3 times, lower it to 2 times"): 2, was 3.
 */
internal const val MIN_LOOPS = 2

/**
 * 2.0.1: how far the page fades while it refreshes, so a pull always shows the page reloading (then it fades back in
 * with what's new), even when nothing changed.
 */
internal const val REFRESH_VEIL = 0.5f

private class QeftoOverscroll : OverscrollEffect {
    /** Finger travel past the top (positive) or the bottom (negative), in px; what's shown has resistance. */
    private var pull by mutableFloatStateOf(0f)
    /** The refresh spinner's turn, 0…1, while a refresh runs. */
    private var spin by mutableFloatStateOf(0f)
    private var refreshing by mutableStateOf(false)
    /** The page's opacity: [REFRESH_VEIL] while it refreshes, back to 1 as the gap closes. */
    private var veil by mutableFloatStateOf(1f)
    private var limit = 220f
    private var ticked = false
    private val drawNode = PullNode()

    private fun shown(value: Float = pull): Float {
        val cap = if (value >= 0) limit else limit * 0.45f
        return kotlin.math.sign(value) * cap * (1f - exp((-abs(value) / (cap * resistance(value))).toDouble()).toFloat())
    }

    /**
     * How much the edge resists the finger. beta26: the top gives a little more easily (about a fifth less finger travel
     * to refresh); the bottom stays as it was.
     */
    private fun resistance(value: Float) = if (value >= 0) TOP_RESISTANCE else 1.6f

    /**
     * beta94 (owner's recording: after a pull to refresh, taps did nothing for a while): a list whose edge effect is in
     * progress takes every touch as "stop scrolling" and keeps it from the rows. Only the finger's own pull (and the
     * short settle after it) counts; the refresh that follows runs on its own, so the page answers taps at once.
     * 2.1.0 rc3 list, item 6: while that refresh runs the page is locked instead ([PullNode.onPointerEvent]); it answers
     * again as soon as the mark has landed.
     */
    override val isInProgress: Boolean get() = pull != 0f && !refreshing && !settling

    /** The gap closing by itself after a refresh: not the finger's, so it doesn't hold touches either. */
    private var settling = false

    override val node: DelegatableNode get() = drawNode

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        if (abs(delta.x) > abs(delta.y)) return performScroll(delta)
        // beta94: pushing the page up while it refreshes closes the gap first (the refresh goes on), then scrolls.
        if (refreshing) {
            if (pull > 0f && delta.y < 0f) {
                val close = maxOf(delta.y, -pull)
                pull += close
                return Offset(0f, close) + performScroll(delta - Offset(0f, close))
            }
            return performScroll(delta)
        }
        var used = Offset.Zero
        var rest = delta
        // Scrolling back while pulled first closes the gap.
        if ((pull > 0f && delta.y < 0f) || (pull < 0f && delta.y > 0f)) {
            val close = if (pull > 0f) maxOf(delta.y, -pull) else minOf(delta.y, -pull)
            pull += close
            used += Offset(0f, close)
            rest -= Offset(0f, close)
        }
        val scrolled = performScroll(rest)
        val left = rest - scrolled
        if (source == NestedScrollSource.UserInput && abs(left.y) > 0.5f) {
            pull += left.y
            if (!ticked && abs(shown()) >= (if (pull > 0) limit else limit * 0.45f) * 0.78f) { ticked = true; drawNode.tick() }
            return used + scrolled + left
        }
        return used + scrolled
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        val start = pull
        if (refreshing) { performFling(velocity); return }
        val armed = start > 0f && shown(start) >= limit * 0.78f
        val refresh = drawNode.refresh()
        if (armed && refresh != null && drawNode.isAttached) {
            // beta94: the refresh runs on the page's own time, not inside the fling (which kept the list "busy" for as
            // long as it lasted, so taps were swallowed): hold the gap open while the mark spins, then let it close.
            refreshing = true
            ticked = false
            drawNode.coroutineScope.launch { hold(refresh) }
            performFling(Velocity.Zero)
            return
        }
        if (pull != 0f) {
            AnimationState(pull).animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) { pull = value }
            pull = 0f
        }
        ticked = false
        spin = 0f
        performFling(if (start != 0f) Velocity.Zero else velocity)
    }

    /** Opens the gap a little, runs [refresh] while the mark turns ([MIN_LOOPS] beats at least), then closes it. */
    private suspend fun hold(refresh: PullRefresh) {
        try {
            AnimationState(pull).animateTo(holdRaw(limit * 0.62f), spring(dampingRatio = 0.9f, stiffness = 500f)) { pull = value }
            refresh.start()
            withTimeoutOrNull(20_000) {
                kotlinx.coroutines.coroutineScope {
                    val loops = androidx.compose.runtime.mutableIntStateOf(0)
                    val spinner = launch {
                        var last = 0L
                        while (true) withFrameNanos { t ->
                            if (last != 0L) { val next = spin + (t - last) / CYCLE_NANOS; if (next >= 1f) loops.intValue++; spin = next % 1f }
                            last = t
                        }
                    }
                    val fading = launch { AnimationState(veil).animateTo(REFRESH_VEIL, tween(240)) { veil = value } }
                    delay(50)
                    snapshotFlow { refresh.busy }.first { !it }
                    // At least MIN_LOOPS beats, then finish the one under way: the pieces gathered, the mark upright.
                    val target = maxOf(MIN_LOOPS, loops.intValue + 1)
                    snapshotFlow { loops.intValue }.first { it >= target }
                    spinner.cancel()
                    fading.cancel()
                    drawNode.land()
                }
            }
            settling = true
            refreshing = false
            spin = 0f
            refresh.round++
            // The page fades back in, with what's new, as the gap closes.
            kotlinx.coroutines.coroutineScope {
                launch { if (veil < 1f) AnimationState(veil).animateTo(1f, tween(420, easing = FastOutSlowInEasing)) { veil = value } }
                if (pull != 0f) AnimationState(pull).animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) { pull = value }
            }
        } finally {
            // Also when the page goes away mid-refresh: never left "refreshing".
            settling = false
            refreshing = false
            pull = 0f
            spin = 0f
            veil = 1f
        }
    }

    /** The finger travel that shows [target] px (the inverse of [shown]). */
    private fun holdRaw(target: Float): Float = -limit * TOP_RESISTANCE * kotlin.math.ln(1f - target / limit)

    /** The gap the page shows now, in px (positive at the top). */
    private fun gap(): Float = if (pull != 0f) shown() else 0f

    /**
     * Moves the content by the pull and draws the mark (top) or the dots (bottom) in the space it opens. beta94: the
     * content moves in a layer, so a tap lands on the row where it's drawn (drawing it moved left touches where it was).
     */
    private inner class PullNode : Modifier.Node(), LayoutModifierNode, DrawModifierNode, CompositionLocalConsumerModifierNode,
        PointerInputModifierNode {
        /**
         * 2.1.0 rc3 list, item 6 (owner: "the page greys but still takes taps"; Q10, N-332): while it refreshes the page
         * is locked: every touch on it is taken here, before its rows and its scrolling see it, until the mark has landed
         * and the page fades back in. Only the page: the top bar and the tab bar are outside it and stay usable. (beta94
         * let taps through on purpose; the greyed page now says it's busy, and a tap on it waits for the refresh.)
         */
        override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
            if (refreshing && pass == PointerEventPass.Initial) pointerEvent.changes.forEach { it.consume() }
        }

        override fun onCancelPointerInput() {}

        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            limit = 84.dp.toPx()
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) { placeable.placeWithLayer(0, 0) { translationY = gap().let { if (abs(it) < 0.5f) 0f else it } } }
        }

        fun tick() {
            if (!isAttached) return
            QeftoHaptics.threshold(currentValueOf(LocalView))
        }

        fun refresh(): PullRefresh? = if (isAttached) currentValueOf(LocalPullRefresh) else null

        /** The refresh is done and the mark has gathered: one crisp tick (beta22). */
        fun land() { if (isAttached) QeftoHaptics.land(currentValueOf(LocalView)) }

        private val veilPaint = Paint()

        override fun ContentDrawScope.draw() {
            limit = 84.dp.toPx()
            if (veil < 0.995f) {
                // The page under the mark, faded while it refreshes (the mark itself stays solid).
                veilPaint.alpha = veil
                drawContext.canvas.saveLayer(Rect(Offset.Zero, size), veilPaint)
                drawContent()
                drawContext.canvas.restore()
            } else drawContent()
            val gap = gap()
            if (abs(gap) < 0.5f) return
            // Only full pages show the animation; small scrolling boxes just give a little.
            if (size.height < 320.dp.toPx()) return
            // rc22 (owner: "change the refresh icon colour according to theme. Now, it's always white"): the theme's
            // colour, not its text colour (white on every night theme); the bottom dots too.
            val ink = pullMarkColor(currentValueOf(LocalPalette))
            // rc3 (owner: "the refresh logo is positioned lower than the older one … the bottom three dots are overlapping
            // with the texts"): this node draws inside its own placement, the layer that moves the content by the gap
            // (beta94), so the mark landed one gap down on the page and the dots one gap up on its last row. Drawn back
            // by the gap, they sit in the space the pull opens again (Rc3Test).
            withTransform({ translate(top = -gap) }) { if (gap > 0) top(gap, ink) else bottom(-gap, ink) }
        }

        private fun DrawScope.top(gap: Float, ink: androidx.compose.ui.graphics.Color) {
            val progress = (gap / (limit * 0.78f)).coerceIn(0f, 1f)
            val side = 30.dp.toPx()
            val origin = Offset((size.width - side) / 2f, currentValueOf(LocalPullInset).toPx() + (gap - side) / 2f)
            val unit = side / 100f
            val center = Offset(side / 2f, side / 2f)
            // beta21, while refreshing: one beat per turn. The pieces part and fly out as the mark speeds round, then
            // gather and lock together as it slows upright again, one shortly after another.
            val turn = if (refreshing) easeInOut(spin) * 360f else 0f
            QeftoMark.paths.forEachIndexed { i, path ->
                // Each piece flies in from its own direction as the pull grows.
                val p = if (refreshing) 1f else ((progress - i * 0.08f) / 0.76f).coerceIn(0f, 1f)
                val beat = if (refreshing) (((spin - i * 0.05f) % 1f) + 1f) % 1f else 0f
                val apart = if (refreshing) (1f - kotlin.math.cos(beat * 2f * Math.PI.toFloat())) / 2f else 0f
                val centroid = QeftoMark.centroids[i]
                val away = (centroid - Offset(50f, 50f)) * ((1f - p) * 1.4f + apart * 0.75f)
                val shrink = 1f - 0.18f * apart
                withTransform({
                    rotate(turn, pivot = origin + center)
                    translate(origin.x + away.x * unit, origin.y + away.y * unit)
                    rotate(if (refreshing) 0f else -70f * (1f - p), pivot = center)
                    scale(unit, unit, pivot = Offset.Zero)
                    scale(shrink, shrink, pivot = centroid)
                }) { drawPath(path, ink, alpha = p * (1f - 0.3f * apart)) }
            }
        }

        private fun easeInOut(t: Float): Float = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

        private fun DrawScope.bottom(gap: Float, ink: androidx.compose.ui.graphics.Color) {
            val progress = (gap / (limit * 0.45f * 0.78f)).coerceIn(0f, 1f)
            val base = size.height - currentValueOf(LocalPullBottomInset).toPx()
            val dot = 7.dp.toPx()
            val space = 14.dp.toPx()
            for (i in 0 until 3) {
                // Three dots rise in turn and grow into short bars: the end of the page.
                val p = ((progress - i * 0.18f) / 0.64f).coerceIn(0f, 1f)
                val height = dot + p * 6.dp.toPx()
                val x = size.width / 2f + (i - 1) * space - dot / 2f
                val y = base - gap / 2f - height / 2f + (1f - p) * 10.dp.toPx()
                drawRoundRect(ink, Offset(x, y), Size(dot, height), CornerRadius(dot / 2f), alpha = 0.25f + 0.6f * p)
            }
        }
    }
}
