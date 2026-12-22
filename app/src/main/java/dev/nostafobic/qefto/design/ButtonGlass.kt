package dev.nostafobic.qefto.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

/*
 * 2.1.0 buttons (STATUS › Bucket list 7; the owner's prompt of 2026-12-20, N-340: "solid geometry, soft glass, controlled
 * depth"; earlier, 2026-12-19: "remove the bubble effect from buttons and notifications entirely"). Every button's
 * surface and press is drawn here, so the kit's buttons and the hand-made ones answer alike:
 *
 * - Geometry: pills and circles ([QeftoRadius.button] and its siblings: N-340's rounded rectangles went with the owner's
 *   rc5 list, item 1); sizes and 48 dp targets as before.
 * - Glass ([ButtonTone.Glass]): the theme's surface thinned over what's behind ([BUTTON_FROST_LIGHT]/[BUTTON_FROST_DARK]),
 *   tinted toward the theme's words so it stands apart from the card it sits on, and a hairline edge. N-349 (the owner
 *   after rc7: "the buttons are still feeling like an air bubble"): the white light that ran round the top of every pill
 *   and circle is gone (by day it was 85 % white, and on a round end it curved into a bubble's highlight); by night
 *   only a faint line lies along the straight part of the top edge ([BUTTON_LIGHT_NIGHT], none on a circle), dimming
 *   while held. Where the page has a
 *   weave (the glass themes by day) the texture under the button is frosted with the pre-blurred tile the cards use
 *   ([frostedSpot]); a button that floats over the app's recorded screen ([live], the top bar's) blurs what's behind it
 *   for real ([rememberFrost], Android 12+, live blur on). Nothing is blurred per button inside a page: buttons there sit
 *   on cards, where a blur would show nothing and cost a layer each.
 * - Press ([buttonFeedback]): a tint of the button's own word colour and a soft ripple from the finger, in
 *   [BUTTON_PRESS_IN_MS] and out in [BUTTON_PRESS_OUT_MS] on unslop's ease-out curve; no scale, no ring, no bounce, no
 *   glow. A main action's hairline shadow lowers while held. Keyboard focus draws a ring. Remove animations: no ripple.
 * - Main action ([ButtonTone.Accent]): the theme's bold colour, flat: N-349 took its white top light away (a solid
 *   colour with a shine reads as glossy plastic) and cut its shadow by day to a hairline one (unslop's small depth).
 *
 * All animated values are read while drawing, so a press never recomposes the button.
 *
 * Effects (N-341, the owner's adaptive quality prompt): what costs the GPU here follows [LocalEffects]: the live blur
 * ([Effects.buttonBlur]), the frosted weave ([Effects.frostedWeave]), the top light ([Effects.highlight]), the shadows
 * ([Effects.shadow], [buttonShadow]) and the light and shadow easing while held ([Effects.heldDepth]). The press tint, the
 * ripple and the focus ring are the same at every level.
 */

/** What a button's surface is. */
enum class ButtonTone {
    /** Frosted glass in the theme's colours (Copy, Sort again, icon buttons). */
    Glass,
    /**
     * The main action: solid and flat, so its words always read; a hairline shadow by day. Its fill is the theme's
     * [QeftoPalette.primaryFill]: the bold colour by day, off-white with dark words at night (the calmer night, N-361).
     */
    Accent,
    /**
     * The calmer night (N-361): a chosen option drawn as a button (a chosen chip): the theme's bold colour ([accent]), solid
     * and flat like [Accent]. By day the two look alike; at night the main action is off-white and the toned bold
     * colour stays on the selection.
     */
    Chosen,
    /** Risky (Delete, Sign out): frosted glass tinted with the theme's error colour. */
    Danger,
    /** No surface (Cancel, links, icons in a field, the player's controls): only the press shows. */
    Plain,
}

/** unslop's one easing curve (references/tokens.md › Motion), as the jobs mark uses it. */
internal val ButtonEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val BUTTON_PRESS_IN_MS = 90
internal const val BUTTON_PRESS_OUT_MS = 200
internal const val BUTTON_WAVE_MS = 260

/** How much of the press tint ([BUTTON_PRESSED]), the ripple over it ([BUTTON_WAVE]) and a pointer's hover lay over the button. */
internal const val BUTTON_PRESSED = 0.08f
internal const val BUTTON_WAVE = 0.06f
internal const val BUTTON_HOVER = 0.05f
internal val BUTTON_FOCUS = 2.dp

/**
 * How much of the theme's surface covers what's behind a glass button: by day, by night, over a live blur (the prompt's
 * 65–82 % by day, 55–75 % by night). Measured for the worst case, a white picture behind: white words on Dark's glass
 * stay above 4.5:1 at 0.7 (0.62 gave 4.3:1); the live blur's 0.6 is about rc11's top-bar tint (0.58) over a blur that
 * has already softened and dimmed the page under the top bar (rc22).
 */
internal const val BUTTON_FROST_LIGHT = 0.72f
internal const val BUTTON_FROST_DARK = 0.7f
internal const val BUTTON_FROST_LIVE = 0.6f
/**
 * N-341: a glass button at [EffectLevel.Basic] on a theme with a weave: without the frosted tile the weave would show
 * sharp through it, so the theme's surface covers nearly all of it (and its words read better still).
 */
internal const val BUTTON_FROST_BASIC = 0.9f
/** The tint toward the theme's words that sets a glass button apart from its card (rc28's Secondary was 0.065/0.1). */
internal const val BUTTON_TINT_LIGHT = 0.07f
internal const val BUTTON_TINT_DARK = 0.1f
/** A risky button's tint of the error colour. */
internal const val BUTTON_DANGER_LIGHT = 0.11f
internal const val BUTTON_DANGER_DARK = 0.15f
/** The live blur behind a floating button (the prompt's 12–20 dp; the tab bar's is [CHROME_BLUR]). */
internal val BUTTON_BLUR = 16.dp
/**
 * A main action's shadow by day: a hairline one that only sets its edge on the card (N-349: was 6 dp blur, 2 dp drop at
 * 14 %, which lifted it off the card like something inflated); it lowers to [BUTTON_SHADOW_HELD] of itself while held.
 */
internal val BUTTON_SHADOW_BLUR = 3.dp
internal val BUTTON_SHADOW_DROP = 1.dp
internal val BUTTON_SHADOW = Color(0x1A000000)
/** The floating button's: restrained, enough to sit over a list or a picture (N-349: was 10 dp, 3 dp at 18 %). */
internal val FAB_SHADOW_BLUR = 8.dp
internal val FAB_SHADOW_DROP = 2.dp
internal val FAB_SHADOW = Color(0x1F000000)
internal const val BUTTON_SHADOW_HELD = 0.3f
/** How much of the top light stays while a button is held. */
internal const val BUTTON_LIGHT_HELD = 0.3f
/**
 * N-349: the night glass's top light: white at this share along the straight part of the top edge only, fading out
 * before the round ends (unslop's `inset 0 1px 0 rgba(255,255,255,0.12)` for dark buttons, a touch quieter). By day
 * there's none: white on light glass only ever read as a shine. The calmer night (N-361): 8 %, the kit's top light on
 * the solid night buttons (was 10 % over the night glass).
 */
internal const val BUTTON_LIGHT_NIGHT = 0.08f
/** N-349: a risky button's hairline of the error colour (was 0.2, a pink ring round a pink pill). */
internal const val BUTTON_DANGER_EDGE = 0.14f

/** A button's press, focus and hover, animated; read while drawing ([buttonFeedback], [buttonSurface]). */
@Stable
class ButtonPress internal constructor() {
    /** 0 at rest … 1 held. */
    internal val held = Animatable(0f)
    /** 0 … 1: the ripple spreading from [at]. */
    internal val wave = Animatable(1f)
    internal var at = Offset.Unspecified
    /** Where the drawn pill starts inside the box that takes the tap ([slimButton]): the ripple starts under the finger. */
    internal var origin = Offset.Zero
    internal var focused by mutableStateOf(false)
    internal var hovered by mutableStateOf(false)
    /** Tests: how far into its press the button is. */
    val share: Float get() = held.value
}

/** Follows [source]'s presses, focus and hover for [buttonFeedback] and [buttonSurface]. */
@Composable
fun rememberButtonPress(source: InteractionSource): ButtonPress {
    val press = remember { ButtonPress() }
    val reduced = rememberReducedMotion()
    LaunchedEffect(source, reduced) {
        val presses = mutableListOf<PressInteraction.Press>()
        var coming: Job? = null
        fun lift(go: PressInteraction.Press) {
            presses -= go
            if (presses.isNotEmpty()) return
            // A quick tap still shows its press in full before it fades.
            val shown = coming
            launch { shown?.join(); if (presses.isEmpty()) press.held.animateTo(0f, tween(BUTTON_PRESS_OUT_MS, easing = ButtonEase)) }
        }
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> {
                    presses += i
                    press.at = i.pressPosition
                    coming = launch { press.held.animateTo(1f, tween(BUTTON_PRESS_IN_MS, easing = ButtonEase)) }
                    if (!reduced) launch { press.wave.snapTo(0f); press.wave.animateTo(1f, tween(BUTTON_WAVE_MS, easing = ButtonEase)) }
                }
                is PressInteraction.Release -> lift(i.press)
                is PressInteraction.Cancel -> lift(i.press)
                is FocusInteraction.Focus -> press.focused = true
                is FocusInteraction.Unfocus -> press.focused = false
                is HoverInteraction.Enter -> press.hovered = true
                is HoverInteraction.Exit -> press.hovered = false
            }
        }
    }
    return press
}

/**
 * The press drawn over a button in [shape]: a tint of [ink] (the button's word colour), a soft ripple from the finger
 * inside the shape, and a ring while it has keyboard focus. Put it before any clip, so the ring shows whole.
 * [touch] false: only the focus ring, no tint, ripple or hover, for options whose sliding highlight is the answer (the
 * tab bar and the segmented control; the owner's rc5 list, items 5 and 6, N-343).
 */
fun Modifier.buttonFeedback(press: ButtonPress, shape: Shape, ink: Color, touch: Boolean = true): Modifier = this.drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val ring = Stroke(BUTTON_FOCUS.toPx())
    onDrawWithContent {
        drawContent()
        if (!touch) { if (press.focused) drawOutline(outline, ink, alpha = 0.85f, style = ring); return@onDrawWithContent }
        val held = press.held.value
        val tint = BUTTON_PRESSED * held + if (press.hovered) BUTTON_HOVER else 0f
        if (tint > 0.002f) drawOutline(outline, ink, alpha = tint.coerceAtMost(1f))
        val wave = press.wave.value
        if (held > 0.002f) {
            val at = press.at.takeIf { it.isSpecified }?.minus(press.origin) ?: center
            val far = max(max(hypot(at.x, at.y), hypot(size.width - at.x, at.y)), max(hypot(at.x, size.height - at.y), hypot(size.width - at.x, size.height - at.y)))
            clipPath(path) { drawCircle(ink, radius = far * (0.25f + 0.75f * wave), center = at, alpha = BUTTON_WAVE * held) }
        }
        if (press.focused) drawOutline(outline, ink, alpha = 0.85f, style = ring)
    }
}

/**
 * A button's surface in [shape] ([ButtonTone]). [card]: drawn in the card's colours wherever it is. [press] dims the
 * top light and lowers the main action's shadow while held;
 * [live] blurs what's behind for real where the button floats over the app's recorded screen (the top bar's; anywhere
 * else there's nothing recorded to blur and it's the frosted tint). Place it where the button's [Modifier.clip] would
 * go: it draws its own shadow outside and everything else inside [shape].
 */
fun Modifier.buttonSurface(tone: ButtonTone, shape: Shape, press: ButtonPress? = null, enabled: Boolean = true, live: Boolean = false,
    /** Accent only: false where the caller draws its own shadow (the FAB's). */
    raised: Boolean = true): Modifier =
    if (tone == ButtonTone.Plain) this else composed {
        val p = LocalPalette.current
        val fx = LocalEffects.current
        // N-341: below High the light and the shadow stay where they are while held; only the press tint and ripple move.
        val held: () -> Float = if (fx.heldDepth) { { press?.held?.value ?: 0f } } else NotHeld
        if (tone == ButtonTone.Accent) return@composed accentSurface(shape, p, p.primaryFill, held, enabled, raised, fx)
        if (tone == ButtonTone.Chosen) return@composed accentSurface(shape, p, p.accent, held, enabled, raised, fx)
        val onGlass = LocalOnGlass.current
        // The calmer night (the owner after rc14; N-359, N-361): at night a button is a solid block one step above the
        // card ([QeftoPalette.well]) with the hairline and the top light: no live blur, no frosted weave, no tint, no
        // shadow (unslop: "Secondary: the raised surface with a hairline"). A pop-up's glass keeps its film (part 3).
        val night = p.dark
        // N-341: below High a floating button doesn't blur on its own; the scroll edge's blur under the top bar shows.
        val frost = if (live && !onGlass && fx.buttonBlur && !night) rememberFrost(blur = BUTTON_BLUR) else null
        val weave = frost == null && !onGlass && !night && LocalLook.current.surface == SurfaceKind.Glass
        val texture = weave && fx.frostedWeave
        // On a pop-up's glass the sheet already frosts what's behind: only the tint and the edges.
        val plate = when {
            onGlass -> Color.Transparent
            night -> p.well
            else -> p.surface
        }
        val share = when {
            night -> 1f
            frost != null -> BUTTON_FROST_LIVE
            weave && !texture -> BUTTON_FROST_BASIC
            p.dark -> BUTTON_FROST_DARK
            else -> BUTTON_FROST_LIGHT
        }
        val danger = tone == ButtonTone.Danger
        val tint = if (danger) p.fault else p.ink
        // At night (not on a pop-up's glass) the well is the step: no tint over it, and a risky button is told by its red
        // words and hairline, which keep 4.5:1 on the well (a red tint under them would take that away).
        val tintShare = if (night && !onGlass) 0f else (if (danger) (if (p.dark) BUTTON_DANGER_DARK else BUTTON_DANGER_LIGHT) else if (p.dark) BUTTON_TINT_DARK else BUTTON_TINT_LIGHT) *
            if (enabled) 1f else 0.55f
        (if (texture) Modifier.frostedSpot(shape) else Modifier)
            .then(if (frost != null) Modifier.frostPin(frost) else Modifier)
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val path = Path().apply { addOutline(outline) }
                val edges = ButtonEdges(shape, size, layoutDirection, this, p, danger)
                onDrawBehind {
                    when {
                        frost != null -> drawFrost(frost, path, plate.copy(alpha = share * plate.alpha))
                        plate.alpha > 0f -> drawOutline(outline, plate, alpha = share)
                    }
                    if (tintShare > 0f) drawOutline(outline, tint, alpha = tintShare)
                    edges.draw(this, if (enabled && fx.highlight) 1f - (1f - BUTTON_LIGHT_HELD) * held() else 0f)
                }
            }
    }

/**
 * The main action ([fill]: [QeftoPalette.primaryFill]) or a chosen option ([QeftoPalette.accent]): solid (the well while it
 * can't be used), flat: no top light since N-349, no edge round it on any theme (the owner's rc5 list, item 4: N-339's
 * edge on the night sets' light cards is gone).
 */
private fun Modifier.accentSurface(shape: Shape, p: QeftoPalette, fill: Color, held: () -> Float, enabled: Boolean, raised: Boolean,
    fx: Effects): Modifier = this
    // By day a hairline neutral shadow sets its edge on the card; it lowers while held. By night depth comes from the
    // colour alone. N-341: still below High, none in Basic.
    .then(if (raised && enabled && !p.dark && fx.shadow) Modifier.glassShadow(shape, BUTTON_SHADOW_BLUR, BUTTON_SHADOW_DROP, BUTTON_SHADOW,
        alpha = if (fx.heldDepth) { { 1f - (1f - BUTTON_SHADOW_HELD) * held() } } else null) else Modifier)
    .drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val shown = if (enabled) fill else p.well
        onDrawBehind { drawOutline(outline, shown) }
    }

/**
 * 2.1.0 (371, N-372): a main action lit up by [share], drawn over its surface and under its word: in the theme's accent at
 * night, where the button is off-white; where the button is the accent itself, a clearly lighter shade of it (a darker one
 * of a light accent), so its word still reads.
 */
internal fun Modifier.buttonLit(shape: Shape, share: () -> Float): Modifier = composed {
    val colour = litColour(LocalPalette.current)
    drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        onDrawBehind { val s = share(); if (s > 0.004f) drawOutline(outline, colour, alpha = s.coerceAtMost(1f)) }
    }
}

internal fun litColour(p: QeftoPalette): Color = when {
    p.accent != p.primaryFill -> p.accent
    p.accent.luminance() > 0.5f -> lerp(p.accent, Color.Black, 0.3f)
    else -> lerp(p.accent, Color.White, 0.35f)
}

/** N-341: a press that never moves the light or the shadow (below [EffectLevel.High]). */
private val NotHeld: () -> Float = { 0f }

/**
 * N-341: a floating button's own shadow ([glassShadow], the FAB's), as [LocalEffects] allows: lowering while [press] is
 * held at High, still at Balanced (made once), none at Basic, where the button's solid colour sets it apart.
 */
fun Modifier.buttonShadow(shape: Shape, blur: Dp, drop: Dp, color: Color, press: ButtonPress? = null): Modifier = composed {
    val fx = LocalEffects.current
    when {
        !fx.shadow -> Modifier
        fx.heldDepth && press != null -> Modifier.glassShadow(shape, blur, drop, color, alpha = { 1f - (1f - BUTTON_SHADOW_HELD) * press.share })
        else -> Modifier.glassShadow(shape, blur, drop, color)
    }
}

/** [shape]'s outline [by] px smaller each way, to draw a hairline inside its edge (translate by [by] / 2). */
private fun inset(shape: Shape, size: Size, direction: LayoutDirection, density: Density, by: Float): Outline =
    shape.createOutline(Size((size.width - by).coerceAtLeast(0f), (size.height - by).coerceAtLeast(0f)), direction, density)

/**
 * A glass button's edges: a hairline in the theme's words (or its error colour) all round, the same strength all the way
 * round (N-349: no brighter top). By night, over it, a faint light along the straight part of the top edge
 * ([topLight]), which dims while held.
 */
private class ButtonEdges(shape: Shape, size: Size, direction: LayoutDirection, density: Density, p: QeftoPalette, danger: Boolean) {
    private val px = with(density) { 1.dp.toPx() }
    private val outline = inset(shape, size, direction, density, px)
    private val stroke = Stroke(px)
    private val hairline = (if (danger) p.fault else p.ink).let { it.copy(alpha = (if (danger) BUTTON_DANGER_EDGE else 0.08f) * it.alpha) }
    private val light = if (p.dark) topLight(shape.createOutline(size, direction, density), px) else null

    fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, lit: Float) = with(scope) {
        translate(px / 2f, px / 2f) { drawOutline(outline, hairline, style = stroke) }
        if (light != null && lit > 0.01f) drawLine(light.first, light.second.first, light.second.second, strokeWidth = px, alpha = lit)
    }
}

/**
 * N-349: the night glass's top light, as a brush and the line it's drawn along: the straight part of [outline]'s top edge,
 * half a pixel in, fading in from each end ([BUTTON_LIGHT_NIGHT] in the middle). None where the top has no straight part
 * worth lighting (a circle, a short pill), so no round end ever catches it.
 */
internal fun topLight(outline: Outline, px: Float): Pair<Brush, Pair<Offset, Offset>>? {
    val r = when (outline) {
        is Outline.Rounded -> outline.roundRect
        is Outline.Rectangle -> outline.rect.let { RoundRect(it, CornerRadius.Zero) }
        else -> return null
    }
    val from = r.left + r.topLeftCornerRadius.x
    val to = r.right - r.topRightCornerRadius.x
    if (to - from < px * 12f) return null
    val y = r.top + px / 2f
    val white = Color.White.copy(alpha = BUTTON_LIGHT_NIGHT)
    val brush = Brush.horizontalGradient(0f to Color.Transparent, 0.2f to white, 0.8f to white, 1f to Color.Transparent, startX = from, endX = to)
    return brush to (Offset(from, y) to Offset(to, y))
}

/**
 * [clickable] for a button: [buttonFeedback] in [shape] with [ink] (the theme's words by default), a light tick on the
 * tap (rc6) unless the action buzzes its own way, and nothing that scales. For hand-made buttons that draw their own
 * surface; [interactions] when the caller follows the press too.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.buttonClickable(
    shape: Shape,
    label: String? = null,
    ink: Color = Color.Unspecified,
    enabled: Boolean = true,
    role: Role = Role.Button,
    haptic: Boolean = true,
    interactions: MutableInteractionSource? = null,
    /** A hold as well (beta22's long press, buzzing with [QeftoHaptics.longPress]), named [longLabel] for TalkBack. */
    onLongClick: (() -> Unit)? = null,
    longLabel: String? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = interactions ?: remember { MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = LocalView.current
    val tint = if (ink.isSpecified) ink else LocalPalette.current.ink
    val tap = { if (haptic) QeftoHaptics.tapped(view, onClick) else onClick() }
    this.buttonFeedback(press, shape, tint).then(
        if (onLongClick == null) Modifier.clickable(source, null, enabled = enabled, onClickLabel = label, role = role, onClick = tap)
        else Modifier.combinedClickable(source, null, enabled = enabled, onClickLabel = label, role = role, onLongClickLabel = longLabel,
            onLongClick = { QeftoHaptics.longPress(view); onLongClick() }, onClick = tap))
}

/**
 * A rounded shape (a pill at [QeftoRadius.buttonCompact]) drawn [inset] in from the top and bottom of its box: the Chip kind is drawn 36 dp tall inside the
 * 48 dp it can be tapped in.
 */
class InsetRoundedShape(private val radius: Dp, private val inset: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val i = with(density) { inset.toPx() }.coerceAtMost(size.height / 2f)
        val r = with(density) { radius.toPx() }.coerceAtMost((size.height - 2 * i) / 2f)
        return Outline.Rounded(RoundRect(0f, i, size.width, size.height - i, CornerRadius(r)))
    }
    override fun equals(other: Any?) = other is InsetRoundedShape && other.radius == radius && other.inset == inset
    override fun hashCode() = radius.hashCode() * 31 + inset.hashCode()
}

/**
 * N-344 (the owner, after rc5: "the 'Got it' button feels too big. There are other buttons too. Can you slim and
 * compact them?"): how tall a button with words is drawn in the middle of the 48 dp it can still be tapped in, and the
 * room at its ends. Material 3's geometry under N-340's glass. Icon buttons, chips and the top bar's pills keep theirs.
 */
@Immutable
class ButtonSize internal constructor(
    /** Drawn height of a button as wide as its words. */
    val height: Dp,
    /** Drawn height when what holds it sets its width: a full-width button, or one of a row sharing it. */
    val wide: Dp,
    /** Room between the pill's ends and its words. */
    val side: Dp,
) {
    /** The drawn pill inside the button's 48 dp box, for a tip's spotlight round it ([tipAnchor]). */
    fun shape(wide: Boolean = false): Shape = InsetRoundedShape(QeftoRadius.button, (MinTouch - if (wide) this.wide else height) / 2)

    companion object {
        /** 40 dp, 44 dp full width, 16 dp ends. */
        val Regular = ButtonSize(40.dp, 44.dp, QeftoSpace.l)
        /** In a tip (Got it, Next, Skip, Never show): 34 dp, 14 dp ends. */
        val Tip = ButtonSize(34.dp, 34.dp, 14.dp)
    }
}

/** The size [GlassButton] draws at: [ButtonSize.Regular]; a tip's actions ([TipBody]) set [ButtonSize.Tip]. */
val LocalButtonSize = staticCompositionLocalOf { ButtonSize.Regular }

/**
 * Draws what follows [size]'s height tall ([ButtonSize.wide] when its width is set from outside) in the middle of the
 * box, which stays at least [MinTouch] (the caller's `heightIn`); words that need more grow it. Put it after the
 * button's [clickable], so the whole box still takes the tap and TalkBack's frame, and before its [buttonSurface] and
 * [buttonFeedback]; [press] keeps the ripple under the finger.
 */
fun Modifier.slimButton(size: ButtonSize, press: ButtonPress? = null): Modifier = layout { measurable, c ->
    val stretched = c.hasBoundedWidth && c.minWidth == c.maxWidth
    val drawn = (if (stretched) size.wide else size.height).roundToPx()
    val inset = ((c.minHeight - drawn) / 2).coerceAtLeast(0)
    val p = measurable.measure(c.offset(vertical = -2 * inset))
    layout(p.width, p.height + 2 * inset) {
        press?.origin = Offset(0f, inset.toFloat())
        p.place(0, inset)
    }
}
