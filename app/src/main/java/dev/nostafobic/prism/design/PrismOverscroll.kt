package dev.nostafobic.prism.design

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp

/** Where page content starts below the floating top bar, so the pull mark appears just above it. */
val LocalPullInset = compositionLocalOf<Dp> { 0.dp }

/**
 * PRISM's edge behaviour for every scrolling page, instead of Android's stretch (owner: the page moving at its ends
 * "feels like a website"). Pulling down at the top lets the page give a little, with growing resistance, and the
 * PRISM mark assembles in the gap; a light tick says it's complete. At the bottom the page simply stops with a soft
 * tick. Flings never bounce. Horizontal lists just stop.
 */
object PrismOverscrollFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = PrismOverscroll()
    override fun hashCode(): Int = 0x5052
    override fun equals(other: Any?): Boolean = other === this
}

private class PrismOverscroll : OverscrollEffect {
    /** Finger travel past the top, in px; what's shown is this with resistance ([shown]). */
    private var pull by mutableFloatStateOf(0f)
    private var limit = 220f
    private var ticked = false
    private var endTicked = false
    private val drawNode = PullNode()

    private fun shown(): Float = limit * (1f - exp((-pull / (limit * 1.6f)).toDouble()).toFloat())

    override val isInProgress: Boolean get() = pull != 0f

    override val node: DelegatableNode get() = drawNode

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        // Only vertical pages get the pull; horizontal rows and side-swipes simply stop at their ends.
        if (abs(delta.x) > abs(delta.y)) return performScroll(delta)
        var used = Offset.Zero
        var rest = delta
        // Scrolling back up while pulled first closes the gap.
        if (pull > 0f && delta.y < 0f) {
            val close = maxOf(delta.y, -pull)
            pull += close
            used += Offset(0f, close)
            rest -= Offset(0f, close)
        }
        val scrolled = performScroll(rest)
        val left = rest - scrolled
        val user = source == NestedScrollSource.UserInput
        if (user && left.y > 0.5f) {
            pull += left.y
            if (!ticked && shown() >= limit * 0.78f) { ticked = true; drawNode.tick() }
            return used + scrolled + left
        }
        if (user && left.y < -0.5f) {
            if (!endTicked) { endTicked = true; drawNode.tick() }
        } else if (abs(scrolled.y) > 0.5f) endTicked = false
        return used + scrolled
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        val start = pull
        if (start > 0f) {
            // Release: the gap closes on a spring and the pieces fly apart again.
            AnimationState(start).animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 420f)) { pull = value.coerceAtLeast(0f) }
            pull = 0f
        }
        ticked = false
        endTicked = false
        performFling(if (start > 0f && velocity.y > 0f) Velocity.Zero else velocity)
    }

    /** Moves the content down by the pull and draws the assembling mark in the space it opens. */
    private inner class PullNode : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
        fun tick() {
            if (!isAttached) return
            runCatching { currentValueOf(LocalView).performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }

        override fun ContentDrawScope.draw() {
            limit = 84.dp.toPx()
            val gap = if (pull > 0f) shown() else 0f
            if (gap < 0.5f) { drawContent(); return }
            withTransform({ translate(top = gap) }) { this@draw.drawContent() }
            // Only full pages show the mark; small scrolling boxes just open a little.
            if (size.height < 320.dp.toPx()) return
            val progress = (gap / (limit * 0.78f)).coerceIn(0f, 1f)
            val side = 30.dp.toPx()
            val top = currentValueOf(LocalPullInset).toPx()
            val origin = Offset((size.width - side) / 2f, top + (gap - side) / 2f)
            val ink = currentValueOf(LocalPalette).ink
            val unit = side / 100f
            PrismMark.paths.forEachIndexed { i, path ->
                // Each piece flies in from its own direction and turns into place as the pull grows.
                val p = ((progress - i * 0.08f) / 0.76f).coerceIn(0f, 1f)
                val away = (PrismMark.centroids[i] - Offset(50f, 50f)) * ((1f - p) * 1.4f)
                withTransform({
                    translate(origin.x + away.x * unit, origin.y + away.y * unit)
                    rotate(-70f * (1f - p), pivot = Offset(side / 2f, side / 2f))
                    scale(unit, unit, pivot = Offset.Zero)
                }) { drawPath(path, ink, alpha = p) }
            }
        }
    }
}
