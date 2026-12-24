package dev.nostafobic.qefto.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlinx.coroutines.launch

/**
 * A red "something's wrong" mark (beta28): a red disc with a white exclamation mark, ringed in [ring] so it stands out
 * on a photo. N-354 (2.1.0, no bounce anywhere): it fades and grows in from 60 % over [CRITICAL_ARRIVE_MS] (it used to
 * spring in past its size), sends one soft ring out over [CRITICAL_HALO_MS], then holds still (the halo used to breathe
 * for as long as it showed). With reduced motion it is simply there. Drawn, never recomposed.
 */
@Composable
fun CriticalBadge(modifier: Modifier = Modifier, size: Dp = 16.dp, ring: Color = QeftoColors.Background, label: String? = null) {
    val red = QeftoColors.Critical
    val reduced = rememberReducedMotion()
    val arrive = remember { Animatable(if (reduced) 1f else 0f) }
    val halo = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduced) { arrive.snapTo(1f); halo.snapTo(1f); return@LaunchedEffect }
        launch { arrive.animateTo(1f, tween(CRITICAL_ARRIVE_MS, easing = QeftoEase)) }
        halo.animateTo(1f, tween(CRITICAL_HALO_MS, easing = QeftoEase))
    }
    Canvas(
        modifier.size(size)
            .graphicsLayer { val s = 0.6f + 0.4f * arrive.value; scaleX = s; scaleY = s; alpha = arrive.value }
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
    ) {
        val r = this.size.minDimension / 2f
        // The one ring grows out of the badge and fades as it goes.
        val h = halo.value
        if (h < 1f) drawCircle(red.copy(alpha = 0.35f * (1f - h)), radius = r * (1f + 0.7f * h))
        drawCircle(ring, radius = r)
        drawCircle(red, radius = r * 0.8f)
        val w = r * 0.22f
        drawLine(Color.White, Offset(center.x, center.y - r * 0.4f), Offset(center.x, center.y + r * 0.08f), strokeWidth = w, cap = StrokeCap.Round)
        drawCircle(Color.White, radius = w * 0.62f, center = Offset(center.x, center.y + r * 0.38f))
    }
}

/** N-354: how long the red mark takes to arrive, and its one ring to spread and fade. */
internal const val CRITICAL_ARRIVE_MS = 200
internal const val CRITICAL_HALO_MS = 700

/**
 * A primary button that presses itself when [seconds] run out (beta28). A ring beside the text empties as the time
 * goes, with the seconds left inside it; only that number recomposes, once a second.
 */
@Composable
fun CountdownButton(text: String, seconds: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val left = remember { Animatable(1f) }
    val view = LocalView.current
    val press by rememberUpdatedState(onClick)
    LaunchedEffect(Unit) {
        left.animateTo(0f, tween(seconds * 1000, easing = LinearEasing))
        QeftoHaptics.confirm(view)
        press()
    }
    val source = remember { MutableInteractionSource() }
    val pressed = rememberButtonPress(source)
    // 2.1.0 buttons (N-340): a main action's pill and press, no ring or squish.
    val shape = RoundedCornerShape(QeftoRadius.button)
    val ink = QeftoColors.OnPrimaryFill
    Row(
        modifier
            .heightIn(min = MinTouch)
            .clickable(interactionSource = source, indication = null, role = Role.Button) { QeftoHaptics.tapped(view, onClick) }
            // N-344: drawn slimmer in the 48 dp that takes the tap, as GlassButton (44 dp across its card).
            .slimButton(LocalButtonSize.current, pressed)
            .buttonSurface(ButtonTone.Accent, shape, pressed)
            .buttonFeedback(pressed, shape, ink)
            .padding(start = QeftoSpace.l, end = QeftoSpace.m, top = QeftoSpace.xs, bottom = QeftoSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QeftoText(text, style = Qefto.type.label, color = ink, maxLines = 1)
        Box(
            Modifier.size(28.dp).drawBehind {
                val stroke = 2.5.dp.toPx()
                val inset = stroke / 2f
                val arc = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                drawArc(ink.copy(alpha = 0.25f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                drawArc(ink, -90f, 360f * left.value, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
            },
            contentAlignment = Alignment.Center,
        ) { SecondsLeft({ left.value }, seconds, ink) }
    }
}

@Composable
private fun SecondsLeft(left: () -> Float, seconds: Int, color: Color) {
    val shown by remember { derivedStateOf { ceil(left() * seconds).toInt().coerceAtLeast(0) } }
    QeftoText(num("$shown"), style = Qefto.type.caption, color = color, maxLines = 1)
}
