package dev.nostafobic.qefto.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** How long the padlock is there, from its first sight to its last. */
internal const val LOCK_TURN_MS = 640

/** When it moves, as shares of [LOCK_TURN_MS]: it's there by [SEEN], its shackle swings until [SWUNG], and from [FADES] it goes. */
private const val SEEN = 0.16f
private const val SWUNG = 0.6f
private const val FADES = 0.72f

/** How far the shackle swings open round its right leg. */
private const val SWING = 26f

/**
 * 376 (the owner: "there's no locking/unlocking animation in the safe"): a padlock over the page whose shackle swings open
 * as [open] turns true and shuts as it turns false, then it's gone. Nothing shows until [open] changes. It takes no taps,
 * says nothing to TalkBack (the page under it does) and isn't there with reduced motion. Read while drawing only.
 */
@Composable
fun LockTurn(open: Boolean, modifier: Modifier = Modifier, side: Dp = 72.dp) {
    val reduced = rememberReducedMotion()
    val was = remember { arrayOf(open) }
    val turn = remember(open) { Animatable(if (was[0] == open || reduced) 1f else 0f) }
    SideEffect { was[0] = open }
    LaunchedEffect(turn) { turn.animateTo(1f, tween(LOCK_TURN_MS, easing = LinearEasing)) }
    val gone by remember(turn) { derivedStateOf { turn.value >= 1f } }
    if (gone) return
    // A main button's colours: over the lock's own keyboard a card's colour was lost among the keys.
    val disc = QeftoColors.PrimaryFill
    val ink = QeftoColors.OnPrimaryFill
    val shackle = remember { Path() }
    Canvas(modifier.size(side).graphicsLayer {
        val t = turn.value
        val come = QeftoEase.transform((t / SEEN).coerceIn(0f, 1f))
        val go = smooth(FADES, 1f, t)
        alpha = come * (1f - go)
        // It comes up a little, and goes the way its page does: nearer as it opens, back as it shuts.
        val s = 0.9f + 0.1f * come + (if (open) 0.08f else -0.06f) * go
        scaleX = s; scaleY = s
    }) {
        val swung = QeftoEase.transform(((turn.value - SEEN) / (SWUNG - SEEN)).coerceIn(0f, 1f))
        drawCircle(disc)
        padlock(if (open) swung else 1f - swung, ink, shackle)
    }
}

/** The app's lock icon, drawn in the middle at 44 % of the disc with its shackle [open] from 0 (shut) to 1. */
private fun DrawScope.padlock(open: Float, ink: androidx.compose.ui.graphics.Color, shackle: Path) {
    val u = size.minDimension * 0.44f / 24f
    val left = center.x - 12f * u
    // The lock's own middle is a little under the icon's.
    val top = center.y - 12.4f * u
    fun at(x: Float, y: Float) = Offset(left + x * u, top + y * u)
    val line = Stroke(1.6f * u, cap = StrokeCap.Round)
    // Its right leg stays in the lock and the left one swings out.
    rotate(SWING * open, at(16f, 9.5f)) {
        shackle.reset()
        shackle.moveTo(at(8f, 9.5f).x, at(8f, 9.5f).y)
        shackle.lineTo(at(8f, 6.5f).x, at(8f, 6.5f).y)
        shackle.arcTo(Rect(at(8f, 2.5f), at(16f, 10.5f)), 180f, 180f, false)
        shackle.lineTo(at(16f, 9.5f).x, at(16f, 9.5f).y)
        drawPath(shackle, ink, style = line)
    }
    drawRoundRect(ink, at(4.5f, 9.5f), Size(15f * u, 11.5f * u), CornerRadius(2f * u), style = line)
    drawCircle(ink, 1.3f * u, at(12f, 15.25f))
}
