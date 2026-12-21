package dev.nostafobic.qefto.design

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/** The four QEFTO motion moments (docs/DESIGN.md). */
enum class FxKind { Bloom, Sweep, Success, Failure }

/**
 * Plays short qefto-light effects on one element: refraction bloom (toggle on), light sweep
 * (feature start), prismatic success sweep and a failure's red shimmer (rc7: without the sideways shake). Each lasts at most
 * 450 ms. With reduced motion only a brief fade of light plays and nothing moves.
 */
@Stable
class QeftoFx internal constructor(
    private val scope: CoroutineScope,
    private val reduced: Boolean,
    private val haptic: (Int) -> Unit,
) {
    internal val progress = Animatable(1f)
    internal var kind by mutableStateOf(FxKind.Sweep)

    fun bloom() = play(FxKind.Bloom, 300, null)
    // beta35: the sweep is slower and eases in and out, so it glides across instead of flashing.
    fun start() = play(FxKind.Sweep, 750, null)
    fun success() = play(FxKind.Success, 650, HapticFeedbackConstants.CONFIRM)
    fun failure() = play(FxKind.Failure, 400, HapticFeedbackConstants.REJECT)
    /** N-354: success's buzz without its sweep, for a card that did something (the sweep is a send-like button's now, [SentFx]). */
    fun confirm() = haptic(HapticFeedbackConstants.CONFIRM)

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

/**
 * N-354 (5) (the owner, 2026-12-21, after the motion preview: "combine this effetcs, for buttons that are similar to
 * send"): a send-like button's answer once the other side has it. [sent] plays [QeftoFx.success]'s sweep across the
 * button and turns its label into a drawn check and [word] for [SENT_HOLD_MS], then back. Call it on the confirmed
 * result only, never on the tap (`personal-app-standards`' rule on transfers). Hand it to [GlassButton]'s `sent`.
 */
@Stable
class SentFx internal constructor(val fx: QeftoFx, val word: String, private val scope: CoroutineScope) {
    /** Whether the button shows the check and [word] now. */
    var showing by mutableStateOf(false)
        private set
    private var hold: Job? = null

    /**
     * [keep] (N-356): the check stays until the button leaves, for a button whose bar goes away after [SENT_HOLD_MS]
     * (Share › Send's), so it doesn't turn back into its label while the bar slides out.
     */
    fun sent(keep: Boolean = false) {
        fx.success()
        hold?.cancel()
        showing = true
        hold = if (keep) null else scope.launch { delay(SENT_HOLD_MS); showing = false }
    }

    fun failure() = fx.failure()
}

@Composable
fun rememberSentFx(word: String = "Sent"): SentFx {
    val fx = rememberQeftoFx()
    val scope = rememberCoroutineScope()
    return remember(fx, scope, word) { SentFx(fx, word, scope) }
}

/** N-354: how long a sent button shows its check and word. */
const val SENT_HOLD_MS = 1_500L
/** N-354: how long a share sheet stays open after [SentFx.sent], so its sweep and check are seen (Back still closes it). */
const val SENT_SHEET_MS = 1_200L
/** N-354: the label's crossfade to the check and back. */
internal const val SENT_FADE_MS = 150

@Composable
fun rememberQeftoFx(): QeftoFx {
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    return remember(scope, reduced, view) { QeftoFx(scope, reduced) { if (QeftoHaptics.enabled) view.performHapticFeedback(it) } }
}

/**
 * Draws [fx] over this element, inside [shape] (beta35: it was drawn as a rectangle, so its corners showed past a
 * rounded card). Animated values are read in draw/layer lambdas only. [button]: the fill it's drawn on, for a filled
 * button ([SentFx] on [GlassButton]).
 */
fun Modifier.qeftoFx(fx: QeftoFx, shape: Shape = RectangleShape, button: Color? = null): Modifier = composed {
    val p = LocalPalette.current
    // Screen lightens; on the light theme effects are painted over instead, more softly. N-354: on a filled button
    // they're always painted over: Screen shows nothing on a white button (Dark's) and little on a mid-tone one
    // (Linen's blue). On a mid-tone fill the colours are lifted toward white first, so the band reads as light passing
    // over (the light themes' own rose, violet, blue and green are deep, and looked like a shadow there); on black
    // they keep their colour, and on a light fill they tint it.
    val blend = if (p.dark && button == null) BlendMode.Screen else BlendMode.SrcOver
    val spectrum = listOf(p.rose, p.violet, p.blue, p.green).let { colours ->
        val lift = button?.luminance()?.let { if (it >= BUTTON_LIGHT) 0f else (it / BUTTON_MID).coerceAtMost(1f) * BAND_LIFT } ?: 0f
        if (lift > 0f) colours.map { lerp(it, Color.White, lift) } else colours
    }
    Modifier.qeftoFxDraw(fx, p, blend, spectrum, shape)
}

private fun Modifier.qeftoFxDraw(fx: QeftoFx, p: QeftoPalette, blend: BlendMode, spectrum: List<Color>, shape: Shape): Modifier = this
    .drawWithCache {
        val clip = if (shape === RectangleShape) null else Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        onDrawWithContent {
            drawContent()
            if (fx.progress.value >= 1f) return@onDrawWithContent
            if (clip != null) clipPath(clip) { effect(fx, p, blend, spectrum) } else effect(fx, p, blend, spectrum)
        }
    }

private fun DrawScope.effect(fx: QeftoFx, p: QeftoPalette, blend: BlendMode, spectrum: List<Color>) {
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
                // N-354: Success is only a send-like button's now ([SUCCESS_ON_BUTTON]); rc11's card-wide one was 0.34 / 0.14.
                val peak = if (fx.kind == FxKind.Success) SUCCESS_ON_BUTTON else (if (p.dark) 0.22f else 0.10f)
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

/** N-354: the success sweep's peak, painted over a send-like button in every theme (NoBounceTest checks it reads). */
internal const val SUCCESS_ON_BUTTON = 0.4f
/**
 * N-354: a button fill at least [BUTTON_LIGHT] light keeps the band's own colours; a darker one gets them lifted toward
 * white, [BAND_LIFT] of the way from a luminance of [BUTTON_MID] up, less on darker fills, none on black.
 */
private const val BUTTON_LIGHT = 0.6f
private const val BUTTON_MID = 0.12f
private const val BAND_LIFT = 0.55f

/**
 * A fade for AnimatedVisibility / AnimatedContent content that keeps shadows whole (beta37). Their own fadeIn and
 * fadeOut draw into an offscreen layer cut to the content's bounds, which squares off a shadow that reaches outside
 * it (dialogs, the toast, the tab bar). This applies the alpha to each drawing instead.
 */
fun Modifier.shadowSafeFade(scope: androidx.compose.animation.AnimatedVisibilityScope): Modifier = composed {
    val shown by scope.transition.animateFloat(label = "Fade") { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
    graphicsLayer { alpha = shown; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }
}
