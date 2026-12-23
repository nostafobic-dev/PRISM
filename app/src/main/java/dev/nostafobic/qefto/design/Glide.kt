package dev.nostafobic.qefto.design

import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * 2.1.0 (374; the owner's recordings of 2026-12-23: "the tab bar glitches", "some animations suddenly become fast"):
 * motion that stays itself on a slow phone and with long content.
 */

/**
 * A value following a target that may move every frame (the tab bar's pill, a pop-up's height), stepped a frame at a time.
 *
 * The step is the spring's exact solution. Until 373 the pill added speed × time by hand, which only works while a frame
 * is short: for its leading edge, any frame of about 32 ms or more made each step overshoot by more than it corrected,
 * so on a busy page the pill shot off both ends of the screen. The exact step can't, however long the frame.
 */
internal class Chase(start: Float = Float.NaN) {
    var at = start
        private set
    var speed = 0f
        private set

    fun snap(to: Float) { at = to; speed = 0f }

    /** One frame of [nanos] toward [target]; a frame that came late counts as [LONGEST_FRAME], so it goes on from where it was. */
    fun step(target: Float, nanos: Long, stiffness: Float, damping: Float = 1f) {
        val spring = FloatSpringSpec(damping, stiffness)
        val dt = nanos.coerceIn(0L, LONGEST_FRAME)
        val next = spring.getValueFromNanos(dt, at, target, speed)
        speed = spring.getVelocityFromNanos(dt, at, target, speed)
        at = next
    }

    /** Within [near] of [target] and slower than [slow] a second. */
    fun rests(target: Float, near: Float = 0.5f, slow: Float = 8f) = abs(target - at) < near && abs(speed) < slow

    companion object { const val LONGEST_FRAME = 33_333_333L }
}

/**
 * Heights beyond [cap] (what a screen can show) are passed over at once, off screen, so the part you see moves at the
 * spring's own pace. Without it a list ten screens long, unfolding in the same third of a second as a line of text, shot
 * past; and folding, nothing moved until the last screenful went by in a few frames.
 */
internal class WithinScreen(private val spec: FiniteAnimationSpec<IntSize>, private val cap: Int) : FiniteAnimationSpec<IntSize> {
    override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<IntSize, V>): VectorizedFiniteAnimationSpec<V> {
        val inner = spec.vectorize(converter)
        fun V.seen(): V = converter.convertFromVector(this).let { if (it.height > cap) converter.convertToVector(IntSize(it.width, cap)) else this }
        return object : VectorizedFiniteAnimationSpec<V> {
            override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V) =
                inner.getDurationNanos(initialValue.seen(), targetValue.seen(), initialVelocity)
            override fun getEndVelocity(initialValue: V, targetValue: V, initialVelocity: V) =
                inner.getEndVelocity(initialValue.seen(), targetValue.seen(), initialVelocity)
            override fun getValueFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
                if (playTimeNanos >= getDurationNanos(initialValue, targetValue, initialVelocity)) targetValue
                else inner.getValueFromNanos(playTimeNanos, initialValue.seen(), targetValue.seen(), initialVelocity)
            override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
                inner.getVelocityFromNanos(playTimeNanos, initialValue.seen(), targetValue.seen(), initialVelocity)
        }
    }

    override fun equals(other: Any?) = other is WithinScreen && other.cap == cap && other.spec == spec
    override fun hashCode() = spec.hashCode() * 31 + cap
}

/** A spring for a height that comes and goes ([Unfold], [ViewSwitch]): [WithinScreen] of this window. */
@Composable
internal fun heightSpring(stiffness: Float = UNFOLD_STIFFNESS): FiniteAnimationSpec<IntSize> {
    val window = LocalWindowInfo.current.containerSize.height
    return remember(window, stiffness) {
        val spec = spring(dampingRatio = 1f, stiffness = stiffness, visibilityThreshold = IntSize(1, 1))
        if (window <= 0) spec else WithinScreen(spec, window)
    }
}

/**
 * What a pop-up shows of its content, gliding to its new height when that jumps ([JUMP] or more: another folder's list,
 * another view). It's the height on screen that glides, never the content's own, which may be many screens long. What
 * grows a little each frame by its own motion is followed as it is, and so is a new limit (the keyboard, a turned phone).
 * 375: a limit that moves a little, as a line unfolds above a list of its own ([sheetList]), doesn't end a glide.
 */
@Composable
internal fun Modifier.glidingHeight(): Modifier =
    if (rememberReducedMotion()) this else clipHeight(QeftoSpace.xl) then GlidingHeightElement

private data object GlidingHeightElement : ModifierNodeElement<GlidingHeightNode>() {
    override fun create() = GlidingHeightNode()
    override fun update(node: GlidingHeightNode) = Unit
}

private class GlidingHeightNode : Modifier.Node(), LayoutModifierNode {
    private val shown = Chase()
    private var target = -1
    private var limit = -1
    private var glide: Job? = null

    override fun onReset() { glide?.cancel(); glide = null; target = -1; limit = -1 }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        val height = placeable.height
        val gliding = glide?.isActive == true
        if (target < 0 || (limit != constraints.maxHeight && abs(constraints.maxHeight - limit) >= JUMP.roundToPx())) { glide?.cancel(); shown.snap(height.toFloat()) }
        else if (!gliding) { if (abs(height - target) < JUMP.roundToPx()) shown.snap(height.toFloat()) else if (height != target) start() }
        target = height
        limit = constraints.maxHeight
        return layout(placeable.width, constraints.constrainHeight(shown.at.roundToInt())) { placeable.place(0, 0) }
    }

    /** Toward [target], which may move on the way (a list that arrives, a line that unfolds). */
    private fun start() {
        glide = coroutineScope.launch {
            var last = withFrameNanos { it }
            while (!shown.rests(target.toFloat())) {
                val now = withFrameNanos { it }
                shown.step(target.toFloat(), now - last, SHEET_GLIDE)
                last = now
                invalidateMeasurement()
            }
            shown.snap(target.toFloat())
            invalidateMeasurement()
        }
    }
}

/** A change of height at least this big is a jump, to glide; a smaller one is something's own motion. */
private val JUMP = 40.dp

/** A little under a third of a second for most of the way, however far it is (a whole screen, or a row or two). */
private const val SHEET_GLIDE = 300f
