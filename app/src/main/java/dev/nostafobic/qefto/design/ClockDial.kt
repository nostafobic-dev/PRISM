package dev.nostafobic.qefto.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * beta97 (owner: a custom download time, "let them select visually, like a graphical clock"; chose a clock dial): a
 * clock face for twelve hours. One hand sets the hour and the minute together: drag it round (or tap the face) and it
 * moves in [step]-minute steps; [minutes] is the minute of the half day (0 = 12:00, 719 = 11:59), the caller adds AM or
 * PM. A tick each time the hand passes an hour. The face, its numbers and the hand are the theme's.
 */
@Composable
fun ClockDial(minutes: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, step: Int = 5, label: String = tr("Time")) {
    val view = LocalView.current
    val latest by rememberUpdatedState(minutes)
    val change by rememberUpdatedState(onChange)
    val measurer = rememberTextMeasurer()
    val face = QeftoColors.Well
    val ink = QeftoColors.White
    val muted = QeftoColors.Muted
    val accent = QeftoColors.Accent
    val onAccent = QeftoColors.OnAccent
    val numbers = Qefto.type.label
    Box(modifier.aspectRatio(1f)
        .semantics { contentDescription = label; stateDescription = clockText(minutes) }
        .pointerInput(step) {
            fun at(p: Offset): Int {
                val c = Offset(size.width / 2f, size.height / 2f)
                val angle = (atan2((p.x - c.x).toDouble(), (c.y - p.y).toDouble()) + 2 * PI) % (2 * PI)
                val raw = angle / (2 * PI) * 720
                return ((raw / step).roundToInt() * step) % 720
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var last = latest
                fun move(to: Int) {
                    if (to == last) return
                    if (to / 60 != last / 60) QeftoHaptics.tick(view)
                    last = to; change(to)
                }
                move(at(down.position))
                while (true) {
                    val event = awaitPointerEvent()
                    val c = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    c.consume()
                    move(at(c.position))
                }
            }
        }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r = size.minDimension / 2f
            val c = center
            drawCircle(face, r)
            // Minute marks every five minutes, longer on the hours.
            for (i in 0 until 60) {
                val a = i / 60.0 * 2 * PI
                val long = i % 5 == 0
                val outer = r * 0.94f
                val inner = r * (if (long) 0.86f else 0.9f)
                drawLine(if (long) ink.copy(alpha = 0.5f) else muted.copy(alpha = 0.35f),
                    Offset(c.x + (sin(a) * inner).toFloat(), c.y - (cos(a) * inner).toFloat()),
                    Offset(c.x + (sin(a) * outer).toFloat(), c.y - (cos(a) * outer).toFloat()), strokeWidth = (if (long) 2.dp else 1.dp).toPx())
            }
            // The hand first, from the middle to a knob at the time; the hours over it (the one under the knob in the
            // colour that reads on it).
            val a = minutes / 720.0 * 2 * PI
            val tip = Offset(c.x + (sin(a) * r * 0.72f).toFloat(), c.y - (cos(a) * r * 0.72f).toFloat())
            val knob = r * 0.12f
            drawLine(accent, c, tip, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(accent, 5.dp.toPx(), c)
            drawCircle(accent, knob, tip)
            for (h in 0 until 12) {
                val ha = h / 12.0 * 2 * PI
                val p = Offset(c.x + (sin(ha) * r * 0.72f).toFloat(), c.y - (cos(ha) * r * 0.72f).toFloat())
                val under = (p - tip).getDistance() < knob * 0.9f
                val text = num((if (h == 0) 12 else h).toString())
                val layout = measurer.measure(text, TextStyle(fontSize = numbers.fontSize, fontWeight = numbers.fontWeight, color = if (under) onAccent else ink, fontFamily = numbers.fontFamily).forText(text))
                drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
            }
        }
    }
}

/** "2:35" for minute [m] of a half day. */
internal fun clockText(m: Int): String = num("${(m / 60).let { if (it == 0) 12 else it }}:${"%02d".format(m % 60)}")
