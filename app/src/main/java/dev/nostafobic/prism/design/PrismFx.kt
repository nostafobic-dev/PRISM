package dev.nostafobic.prism.design

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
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
    // beta35: the sweep is slower and eases in and out, so it glides across instead of flashing.
    fun start() = play(FxKind.Sweep, 750, null)
    fun success() = play(FxKind.Success, 650, HapticFeedbackConstants.CONFIRM)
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
            progress.animateTo(1f, tween(if (reduced) 180 else millis, easing = if (next == FxKind.Failure) LinearEasing else FastOutSlowInEasing))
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

/**
 * Draws [fx] over this element, inside [shape] (beta35: it was drawn as a rectangle, so its corners showed past a
 * rounded card). Animated values are read in draw/layer lambdas only.
 */
fun Modifier.prismFx(fx: PrismFx, shape: Shape = RectangleShape): Modifier = composed {
    val p = LocalPalette.current
    // Screen lightens; on the light theme effects are painted over instead, more softly.
    val blend = if (p.dark) BlendMode.Screen else BlendMode.SrcOver
    val spectrum = listOf(p.rose, p.violet, p.blue, p.green)
    Modifier.prismFxDraw(fx, p, blend, spectrum, shape)
}

private fun Modifier.prismFxDraw(fx: PrismFx, p: PrismPalette, blend: BlendMode, spectrum: List<Color>, shape: Shape): Modifier = this
    .graphicsLayer { translationX = fx.shake.value * density }
    .drawWithCache {
        val clip = if (shape === RectangleShape) null else Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        onDrawWithContent {
            drawContent()
            if (fx.progress.value >= 1f) return@onDrawWithContent
            if (clip != null) clipPath(clip) { effect(fx, p, blend, spectrum) } else effect(fx, p, blend, spectrum)
        }
    }

private fun DrawScope.effect(fx: PrismFx, p: PrismPalette, blend: BlendMode, spectrum: List<Color>) {
        val t = fx.progress.value
        // Light rises and falls away again instead of starting at full strength (beta35).
        val fade = if (fx.kind == FxKind.Failure) 1f - t else kotlin.math.sin(Math.PI * t).toFloat()
        if (fx.isReduced) {
            val tint = if (fx.kind == FxKind.Failure) p.fault else p.ink
            drawRect(tint.copy(alpha = 0.10f * (1f - t)))
            return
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
                val peak = if (fx.kind == FxKind.Success) (if (p.dark) 0.34f else 0.14f) else (if (p.dark) 0.22f else 0.10f)
                // Soft edges: the band fades in from clear and back out on both sides.
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, colors.first().copy(alpha = peak * fade * 0.4f)) + colors.map { it.copy(alpha = peak * fade) } +
                            listOf(colors.last().copy(alpha = peak * fade * 0.4f), Color.Transparent),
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

/**
 * A fade for AnimatedVisibility / AnimatedContent content that keeps shadows whole (beta37). Their own fadeIn and
 * fadeOut draw into an offscreen layer cut to the content's bounds, which squares off a shadow that reaches outside
 * it (dialogs, the toast, the tab bar). This applies the alpha to each drawing instead.
 */
fun Modifier.shadowSafeFade(scope: androidx.compose.animation.AnimatedVisibilityScope): Modifier = composed {
    val shown by scope.transition.animateFloat(label = "Fade") { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
    graphicsLayer { alpha = shown; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }
}
