package dev.nostafobic.qefto.design

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** How long a check takes to draw (beta53, the owner's standards: circle, then tick, about 470 ms). */
const val CHECK_DRAW_MS = 470

/**
 * A check drawn the way it's written (beta53): the circle goes round, fills, then the tick is drawn in. With
 * [circle] false only the tick is drawn (for a ring that's already there). Turning [done] off fades it quickly.
 * Every moving value is read while drawing, and reduced motion shows it at once.
 */
@Composable
fun DrawnCheck(done: Boolean, modifier: Modifier = Modifier, circle: Boolean = true, color: Color = QeftoColors.Accent,
    ink: Color = QeftoColors.OnAccent, label: String? = tr("Done")) {
    val reduced = rememberReducedMotion()
    val t = animateFloatAsState(if (done) 1f else 0f,
        if (reduced) tween(0) else tween(if (done) CHECK_DRAW_MS else 160, easing = FastOutSlowInEasing), label = "Check")
    val tick = remember { Path() }
    val measure = remember { PathMeasure() }
    val piece = remember { Path() }
    Box(modifier.then(if (done && label != null) Modifier.semantics { contentDescription = label } else Modifier).drawBehind {
        val p = t.value
        if (p <= 0.001f) return@drawBehind
        val stroke = (size.minDimension * 0.09f).coerceAtLeast(1.5.dp.toPx())
        // The circle: drawn round over the first half, filled as it closes.
        val ring = if (circle) (p / 0.5f).coerceIn(0f, 1f) else 1f
        if (circle) {
            val inset = stroke / 2
            val arc = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
            drawArc(color, -90f, 360f * ring, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            val fill = ((p - 0.4f) / 0.25f).coerceIn(0f, 1f)
            if (fill > 0f) drawCircle(color.copy(alpha = color.alpha * fill))
        }
        // The tick: drawn from its short stroke to the long one over the second half.
        val draw = if (circle) ((p - 0.5f) / 0.5f).coerceIn(0f, 1f) else p
        if (draw > 0f) {
            val w = size.width; val h = size.height
            tick.reset()
            tick.moveTo(w * 0.29f, h * 0.52f); tick.lineTo(w * 0.44f, h * 0.67f); tick.lineTo(w * 0.72f, h * 0.37f)
            measure.setPath(tick, false)
            piece.reset()
            measure.getSegment(0f, measure.length * draw, piece, true)
            drawPath(piece, if (circle) ink else color, style = Stroke(stroke * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    })
}

/**
 * The tick of a list where several can be on (2.1.0, 371; the owner: "round, like the picked files in Files"): a ring
 * that fills and gets its check, or a dash when only some of what it stands for are on. Its row is what's tapped and
 * tells TalkBack ([androidx.compose.foundation.selection.triStateToggleable]).
 */
@Composable
fun RoundTick(state: ToggleableState, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val spec = if (reduced) tween<Float>(0) else tween(TICK_MS, easing = ButtonEase)
    val on = animateFloatAsState(if (state == ToggleableState.Off) 0f else 1f, spec, label = "Tick")
    // From the dash (0) to the check (1); it stays what it was while the tick goes out.
    val last = remember { floatArrayOf(1f) }
    if (state != ToggleableState.Off) last[0] = if (state == ToggleableState.On) 1f else 0f
    val whole = animateFloatAsState(last[0], spec, label = "Dash to check")
    val ring = QeftoColors.Muted
    val fill = QeftoColors.Accent
    val ink = QeftoColors.OnAccent
    val mark = remember { Path() }
    Box(modifier.size(24.dp).drawBehind {
        val p = on.value
        val line = 1.5.dp.toPx()
        if (p < 1f) drawCircle(ring, size.minDimension / 2 - line, style = Stroke(line))
        if (p <= 0f) return@drawBehind
        drawCircle(fill, (size.minDimension / 2 - line / 2) * p)
        // The dash bends into the check: its three points move, so neither blinks out.
        val w = whole.value
        fun point(dash: Offset, check: Offset) = center + (dash + (check - dash) * w - Offset(0.5f, 0.5f)) * (size.minDimension * p)
        mark.reset()
        point(Offset(0.32f, 0.5f), Offset(0.3f, 0.52f)).let { mark.moveTo(it.x, it.y) }
        point(Offset(0.5f, 0.5f), Offset(0.44f, 0.66f)).let { mark.lineTo(it.x, it.y) }
        point(Offset(0.68f, 0.5f), Offset(0.71f, 0.37f)).let { mark.lineTo(it.x, it.y) }
        drawPath(mark, ink.copy(alpha = ink.alpha * p), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    })
}

/**
 * One line of a list where several can be on, ticked anywhere on it (2.1.0, 371): [lead] (an icon or a small picture), its
 * [name] and [detail], and a [RoundTick]. [cut] is where a name too long for its [lines] is cut. [quiet]: its name and
 * [lead] step back while it's off, for a list where that means it's left alone.
 */
@Composable
fun TickRow(name: String, detail: String, state: ToggleableState, onClick: () -> Unit, modifier: Modifier = Modifier, lines: Int = 2,
    cut: TextOverflow = TextOverflow.Ellipsis, quiet: Boolean = false, lead: @Composable () -> Unit) {
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(QeftoRadius.tile)
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape)
            .buttonFeedback(rememberButtonPress(source), shape, QeftoColors.White)
            .triStateToggleable(state, role = Role.Checkbox, interactionSource = source, indication = null) { QeftoHaptics.select(view); onClick() }
            .padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.s),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.graphicsLayer { alpha = if (quiet && state == ToggleableState.Off) 0.55f else 1f }) { lead() }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(name, style = Qefto.type.headline, maxLines = lines, overflow = cut,
                color = if (quiet && state == ToggleableState.Off) QeftoColors.Muted else Color.Unspecified)
            if (detail.isNotEmpty()) Note(detail)
        }
        RoundTick(state)
    }
}

/** A [TickRow]'s icon, in its round well. */
@Composable
fun TickRowIcon(@androidx.annotation.DrawableRes icon: Int) = Box(Modifier.size(40.dp).background(QeftoColors.Well, CircleShape), contentAlignment = Alignment.Center) {
    QeftoIcon(icon, null, size = 20.dp, tint = QeftoColors.Silver)
}

/** As long as a picked file's check takes in Files. */
private const val TICK_MS = 200
