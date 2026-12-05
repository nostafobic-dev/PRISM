package dev.nostafobic.prism.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch

/*
 * Feedback for actions (beta27, owner: "the user needs to know if the action worked, by interactive animation, across
 * the app"). Three pieces: a ring that ripples out of a tapped button (with its icon popping), a small icon that flies
 * from the finger to where the result went (the Backup tab, the Queue, the logo) and bounces it on landing, and toasts
 * that pop a tick (or shake a cross).
 */

/** How far [tapPulse]'s ring grows past its control. Containers that clip need this much room around their controls. */
val PulseOutset = 10.dp
/** Room a clipping container (a scroll area) leaves around its content, so [tapPulse] rings at its edges stay whole. */
val PulseRoom = 12.dp

/**
 * beta53 (owner's recording: the copy button's ring was cut off under it). A scroll area clips at its edges, so a ring
 * on a control at its top or bottom was cut. This lets the clipping child reach [room] further up and down while its
 * place in the layout stays the same: it is measured that much taller and placed back by as much. Give the scroll
 * the same padding inside, so its content sits where it did.
 */
fun Modifier.bleedVertical(room: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = room.roundToPx()
    val looser = constraints.copy(
        minHeight = constraints.minHeight + extra * 2,
        maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + extra * 2 else androidx.compose.ui.unit.Constraints.Infinity,
    )
    val placeable = measurable.measure(looser)
    layout(placeable.width, (placeable.height - extra * 2).coerceAtLeast(0)) { placeable.place(0, -extra) }
}

/** The ring and pop for a button: reacts when [source] releases a press. Read only while drawing. */
fun Modifier.tapPulse(source: InteractionSource, shape: Shape = CircleShape, color: Color? = null, outset: androidx.compose.ui.unit.Dp = PulseOutset): Modifier = composed {
    val t = remember { Animatable(1f) }
    val ink = color ?: Prism.palette.ink
    val reduced = rememberReducedMotion()
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release && !reduced) launch { t.snapTo(0f); t.animateTo(1f, tween(460, easing = FastOutSlowInEasing)) }
        }
    }
    this.drawBehind {
        val p = t.value
        if (p >= 1f) return@drawBehind
        val grow = outset.toPx() * p
        val stroke = 2.dp.toPx() * (1f - p)
        val alpha = 0.45f * (1f - p)
        if (shape == CircleShape) drawCircle(ink.copy(alpha = alpha), radius = size.minDimension / 2f + grow, style = Stroke(stroke))
        else drawRoundRect(ink.copy(alpha = alpha), topLeft = Offset(-grow, -grow), size = androidx.compose.ui.geometry.Size(size.width + grow * 2, size.height + grow * 2),
            cornerRadius = CornerRadius(size.height / 2f + grow), style = Stroke(stroke))
    }
}

/** An icon's pop when [source] releases a press: a quick swell and settle. */
fun Modifier.tapPop(source: InteractionSource): Modifier = composed {
    val s = remember { Animatable(1f) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release && !reduced) launch { s.snapTo(0.82f); s.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 520f)) }
        }
    }
    this.graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/** One icon on its way from where the finger was to [target]. */
internal class Flight(val id: Long, @DrawableRes val icon: Int, val from: Offset, val target: String) {
    val progress = Animatable(0f)
}

/** Where things fly to, and what's flying. Provided by the app frame. */
@Stable
class FlyFx {
    internal val flights = mutableStateListOf<Flight>()
    internal val targets = HashMap<String, Rect>()
    internal val arrivals = mutableStateMapOf<String, Int>()
    /** Where the last finger went down, in root coordinates (the frame watches without taking touches). */
    var lastTouch: Offset = Offset.Zero
    /** When it went down (uptime ms): page changes start from the finger only right after a tap (beta63). */
    var touchedAt: Long = 0L

    /** Sends [icon] from [from] (or the last touch) to [target] ("tab:<route>" or "logo"); nothing if [target] isn't on screen. */
    fun fly(@DrawableRes icon: Int, target: String, from: Offset? = null) {
        if (target !in targets) { arrivals[target] = (arrivals[target] ?: 0) + 1; return }
        flights += Flight(System.nanoTime(), icon, from ?: lastTouch, target)
    }
}

val LocalFlyFx = staticCompositionLocalOf { FlyFx() }

/** For tests: how many things have landed on [key]. */
internal fun FlyFx.arrivalsFor(key: String): Int = arrivals[key] ?: 0

/** For tests: whether [key] is registered, and how many are in the air. */
internal fun FlyFx.hasTarget(key: String) = key in targets
internal fun FlyFx.flying() = flights.size

/** For tests: [flyTarget] as a value. */
internal fun FlyTargetForTest(fx: FlyFx, key: String): Modifier = Modifier.flyTarget(fx, key)

/** Registers this element as a place things can fly to. */
fun Modifier.flyTarget(fx: FlyFx, key: String): Modifier = this.onGloballyPositioned { fx.targets[key] = it.boundsInRoot() }

/** Bounces when something lands on [key] (the icon of a tab, the logo). */
fun Modifier.landingBounce(fx: FlyFx, key: String): Modifier = composed {
    val count = fx.arrivals[key] ?: 0
    val s = remember { Animatable(1f) }
    LaunchedEffect(count) { if (count > 0) { s.snapTo(1.38f); s.animateTo(1f, spring(dampingRatio = 0.32f, stiffness = 380f)) } }
    this.graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/** Notes where fingers go down, without taking them, for [FlyFx.fly]. */
fun Modifier.watchTouches(fx: FlyFx): Modifier = this.pointerInput(fx) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.firstOrNull { it.changedToDown() }?.let { fx.lastTouch = it.position; fx.touchedAt = android.os.SystemClock.uptimeMillis() }
        }
    }
}

/**
 * Draws what's flying: an accent disc with the icon, leaving the finger, arcing up and over to the target while it
 * shrinks, then the target bounces with a crisp tick.
 */
@Composable
fun FlyFxHost(fx: FlyFx) {
    val view = LocalView.current
    fx.flights.toList().forEach { flight ->
        key(flight.id) {
            LaunchedEffect(flight.id) {
                flight.progress.animateTo(1f, tween(640, easing = FastOutSlowInEasing))
                fx.arrivals[flight.target] = (fx.arrivals[flight.target] ?: 0) + 1
                PrismHaptics.land(view)
                fx.flights.remove(flight)
            }
            Box(Modifier.size(34.dp).layout { measurable, constraints ->
                val p = measurable.measure(constraints)
                layout(p.width, p.height) {
                    val t = flight.progress.value
                    val to = fx.targets[flight.target]?.center ?: flight.from
                    // Up and over: a curve whose top sits above both ends.
                    val control = Offset((flight.from.x + to.x) / 2f, minOf(flight.from.y, to.y) - 140.dp.toPx())
                    val u = 1f - t
                    val at = flight.from * (u * u) + control * (2f * u * t) + to * (t * t)
                    p.place((at.x - p.width / 2f).toInt(), (at.y - p.height / 2f).toInt())
                }
            }.graphicsLayer {
                val t = flight.progress.value
                val s = if (t < 0.15f) 0.4f + 4f * t else 1f - 0.45f * ((t - 0.15f) / 0.85f)
                scaleX = s; scaleY = s
                alpha = if (t > 0.92f) (1f - t) / 0.08f else 1f
            }.background(PrismColors.Accent, CircleShape).semantics { contentDescription = "Sent" }, contentAlignment = Alignment.Center) {
                PrismIcon(flight.icon, null, size = 17.dp, tint = PrismColors.OnAccent)
            }
        }
    }
}
