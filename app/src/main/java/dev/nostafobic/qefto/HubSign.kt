package dev.nostafobic.qefto

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos

/** What the hub's sign, or the screen share's, shows. */
internal enum class HubLight { Off, Starting, On, Stopping, Problem }

/**
 * The hub's sign on its card (2.1.0, 371, the owner's pick A): a dot with three waves. They light up from the dot
 * outwards while the hub starts and go out from the edge inwards while it stops, over and over until it's done; a hub
 * that's on keeps them lit. The words beside it say the same, so it has none of its own. With reduced motion only its
 * colour and light change.
 */
@Composable
internal fun HubSign(light: HubLight, modifier: Modifier = Modifier) = LitSign(light, modifier) { c, parts, unit, corner ->
    drawCircle(c.copy(alpha = c.alpha * parts[0]), 1.5f * unit, corner + Offset(12f, 19.5f) * unit)
    val line = Stroke(2f * unit, cap = StrokeCap.Round)
    ARCS.forEachIndexed { i, a ->
        drawArc(c.copy(alpha = c.alpha * parts[i + 1]), 270f - a.half, 2 * a.half, false,
            corner + Offset(12f - a.radius, a.middle - a.radius) * unit, Size(2 * a.radius * unit, 2 * a.radius * unit), style = line)
    }
}

/**
 * The screen share's sign (2.1.0, 373), lit as the hub's is: a dot, two waves and the screen they come from, as on the
 * Broadcast tab's icon.
 */
@Composable
internal fun CastSign(light: HubLight, modifier: Modifier = Modifier) = LitSign(light, modifier) { c, parts, unit, corner ->
    fun lit(part: Int) = c.copy(alpha = c.alpha * parts[part])
    fun at(x: Float, y: Float) = corner + Offset(x, y) * unit
    val line = Stroke(1.9f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawCircle(lit(0), 1.2f * unit, at(3.5f, 19.5f))
    listOf(3.5f, 7f).forEachIndexed { i, r ->
        drawArc(lit(i + 1), 270f, 90f, false, at(3.5f - r, 19.5f - r), Size(2 * r * unit, 2 * r * unit), style = line)
    }
    val screen = Path().apply {
        fun turn(x: Float, y: Float, from: Float) = arcTo(Rect(at(x, y), Size(5f * unit, 5f * unit)), from, 90f, false)
        at(3.5f, 8.5f).let { moveTo(it.x, it.y) }
        turn(3.5f, 4.5f, 180f); turn(15.5f, 4.5f, 270f); turn(15.5f, 14.5f, 0f)
        at(13.5f, 19.5f).let { lineTo(it.x, it.y) }
    }
    drawPath(screen, lit(3), style = line)
}

/** A sign of [PARTS] parts on its round well: how lit each is, from the first to the last; [draw] gets a 24-unit square's unit and corner. */
@Composable
private fun LitSign(light: HubLight, modifier: Modifier, draw: DrawScope.(Color, FloatArray, Float, Offset) -> Unit) {
    val colour = animateColorAsState(when (light) {
        HubLight.Off -> QeftoColors.Muted
        HubLight.Starting, HubLight.Stopping -> QeftoColors.Caution
        HubLight.On -> QeftoColors.Mint
        HubLight.Problem -> QeftoColors.Fault
    }, tween(300), label = "Hub sign")
    val well = QeftoColors.Well
    val reduced = rememberReducedMotion()
    // How lit each part is, the dot first; [drawn] says that they changed, and only drawing reads it.
    val parts = remember { FloatArray(PARTS) { light.rest } }
    var drawn by remember { mutableIntStateOf(0) }
    LaunchedEffect(light, reduced) {
        val from = parts.copyOf()
        if (reduced) { parts.fill(light.rest); drawn++; return@LaunchedEffect }
        if (light == HubLight.Starting || light == HubLight.Stopping) {
            var began = -1L
            // An infinite animation as such, so it pauses where Android (or a test) holds those.
            while (true) withInfiniteAnimationFrameMillis { now ->
                if (began < 0) began = now
                for (i in parts.indices) parts[i] = from[i] + (wave(light, i, now - began) - from[i]) * ((now - began) / 200f).coerceAtMost(1f)
                drawn++
            }
        } else animate(0f, 1f, animationSpec = tween(SETTLE_MS, easing = FastOutSlowInEasing)) { t, _ ->
            // Lit from the dot outwards, or gone from the edge inwards.
            for (i in parts.indices) {
                val turn = (if (light.rest == 1f) i else PARTS - 1 - i) * 0.15f
                parts[i] = from[i] + (light.rest - from[i]) * ((t - turn) / 0.55f).coerceIn(0f, 1f)
            }
            drawn++
        }
    }
    Box(modifier.size(40.dp).drawBehind {
        drawCircle(well)
        if (drawn < 0) return@drawBehind
        // Drawn on a 24-unit square, 26 dp wide, in the middle of the circle.
        val unit = 26.dp.toPx() / 24f
        val corner = Offset((size.width - 24 * unit) / 2, (size.height - 24 * unit) / 2)
        draw(colour.value, parts, unit, corner)
    })
}

/** How lit part [i] is, [at] ms after Starting or Stopping began: one wave after the other, a round each [ROUND_MS]. */
internal fun wave(light: HubLight, i: Int, at: Long): Float {
    val late = (if (light == HubLight.Starting) i else PARTS - 1 - i) * STEP_MS
    if (at < late) return if (light == HubLight.Starting) UNLIT else 1f
    val swing = (1 - cos(2 * PI * ((at - late) % ROUND_MS) / ROUND_MS).toFloat()) / 2
    return if (light == HubLight.Starting) UNLIT + (1 - UNLIT) * swing else 1 - (1 - UNLIT) * swing
}

private val HubLight.rest get() = if (this == HubLight.Off) UNLIT else 1f

/** A wave over the dot: its circle's middle (down) and radius, and how far it reaches to each side, in degrees. */
private class Arc(val middle: Float, val radius: Float, val half: Float)
private val ARCS = listOf(Arc(20.16f, 5f, 41.3f), Arc(20.02f, 9.5f, 42.4f), Arc(19.78f, 14f, 42.7f))

private const val PARTS = 4
private const val UNLIT = 0.28f
private const val ROUND_MS = 1_200L
private const val STEP_MS = 150L
private const val SETTLE_MS = 420
