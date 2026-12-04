package dev.nostafobic.prism.design

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max

/** The four PRISM motion moments (docs/DESIGN.md). */
enum class FxKind { Bloom, Sweep, Success, Failure }

/**
 * Plays short prism-light effects on one element: refraction bloom (toggle on), light sweep
 * (feature start), prismatic success sweep and a failure shake with red shimmer. Each lasts at most
 * 450 ms. With reduced motion only a brief fade of light plays and nothing moves.
 */
@Stable
class PrismFx internal constructor(
    private val scope: CoroutineScope,
    private val reduced: Boolean,
    private val haptic: (Int) -> Unit,
) {
    internal val progress = Animatable(1f)
    internal val shake = Animatable(0f)
    internal var kind by mutableStateOf(FxKind.Sweep)

    fun bloom() = play(FxKind.Bloom, 300, null)
    fun start() = play(FxKind.Sweep, 450, null)
    fun success() = play(FxKind.Success, 450, HapticFeedbackConstants.CONFIRM)
    fun failure() {
        play(FxKind.Failure, 400, HapticFeedbackConstants.REJECT)
        if (!reduced) scope.launch {
            shake.snapTo(0f)
            shake.animateTo(0f, keyframes {
                durationMillis = 360
                -9f at 45; 8f at 105; -6f at 170; 4f at 235; -2f at 300; 0f at 360
            })
        }
    }

    private fun play(next: FxKind, millis: Int, feedback: Int?) {
        kind = next
        feedback?.let(haptic)
        scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(if (reduced) 180 else millis, easing = if (next == FxKind.Bloom) FastOutSlowInEasing else LinearEasing))
        }
    }

    internal val isReduced get() = reduced
}

@Composable
fun rememberPrismFx(): PrismFx {
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    return remember(scope, reduced, view) { PrismFx(scope, reduced) { if (PrismHaptics.enabled) view.performHapticFeedback(it) } }
}

/** Draws [fx] over this element. Animated values are read in draw/layer lambdas only. */
fun Modifier.prismFx(fx: PrismFx): Modifier = composed {
    val p = LocalPalette.current
    // Screen lightens; on the light theme effects are painted over instead, more softly.
    val blend = if (p.dark) BlendMode.Screen else BlendMode.SrcOver
    val spectrum = listOf(p.rose, p.violet, p.blue, p.green)
    Modifier.prismFxDraw(fx, p, blend, spectrum)
}

private fun Modifier.prismFxDraw(fx: PrismFx, p: PrismPalette, blend: BlendMode, spectrum: List<Color>): Modifier = this
    .graphicsLayer { translationX = fx.shake.value * density }
    .drawWithContent {
        drawContent()
        val t = fx.progress.value
        if (t >= 1f) return@drawWithContent
        val fade = 1f - t
        if (fx.isReduced) {
            val tint = if (fx.kind == FxKind.Failure) p.fault else p.ink
            drawRect(tint.copy(alpha = 0.10f * fade))
            return@drawWithContent
        }
        val w = size.width
        val h = size.height
        when (fx.kind) {
            FxKind.Bloom -> {
                val r = max(w, h) * (0.2f + 0.9f * t)
                drawRect(
                    Brush.radialGradient(
                        spectrum.map { it.copy(alpha = (if (p.dark) 0.32f else 0.16f) * fade) } + Color.Transparent,
                        center = Offset(w / 2, h / 2), radius = r,
                    ),
                    blendMode = blend,
                )
            }
            FxKind.Sweep, FxKind.Success -> {
                val band = max(w, h) * 0.45f
                val x = -band + (w + band * 2) * t
                val colors = if (fx.kind == FxKind.Success) spectrum else listOf(p.ink, p.secondary)
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent) + colors.map { it.copy(alpha = (if (p.dark) 0.38f else 0.14f) * fade) } + Color.Transparent,
                        start = Offset(x - band, 0f), end = Offset(x + band, h),
                    ),
                    blendMode = blend,
                )
            }
            FxKind.Failure -> {
                drawRect(p.fault.copy(alpha = 0.16f * fade))
                val x = w * t
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, p.rose.copy(alpha = 0.35f * fade), Color.Transparent),
                        startX = x - w * 0.3f, endX = x + w * 0.3f,
                    ),
                    blendMode = blend,
                )
            }
        }
    }
