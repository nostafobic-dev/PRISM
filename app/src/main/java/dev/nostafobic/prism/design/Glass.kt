package dev.nostafobic.prism.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * How a glass surface is rendered.
 *
 * - [Static]: tinted gradient + rim + specular sheen. Cheap, works everywhere.
 * - [Backdrop]: real blur/refraction of the content behind the surface (milestone M1, see ROADMAP).
 */
enum class GlassQuality { Static, Backdrop }

/**
 * Glass appearance. [intensity] follows the iOS-27-style "clear ↔ tinted" slider:
 * 0 = clear (content behind shows most), 1 = tinted (most opaque, best legibility).
 */
@Immutable
data class GlassStyle(
    val intensity: Float = 0.5f,
    val quality: GlassQuality = GlassQuality.Static,
) {
    companion object {
        val Clear = GlassStyle(intensity = 0f)
        val Default = GlassStyle(intensity = 0.5f)
        val Tinted = GlassStyle(intensity = 1f)
    }
}

/**
 * A PRISM surface on any shape (beta08, N-37). [GlassStyle.Tinted] (intensity 1) means a *well* (icon circles, tracks,
 * selected states); anything else is a card. The name stays `glass` so every screen picks the look up.
 *
 * rc5 (owner's item 8: "implement frosted glass effect across the app. Everywhere … while keeping the theme vibe";
 * chose "frost cards", and for the bold themes "frost in own colour"): every card, well and chip is frosted glass of
 * the theme's own colour: see-through ([glassAlpha]: the page's glow shows through, a little), a faint light along its
 * top and a rim that fades downwards. Menus, dialogs and notices ([solid]) stay nearly opaque so their words read over
 * anything. The accent stays solid (primary buttons, selected states).
 */
fun Modifier.glass(shape: Shape, style: GlassStyle = GlassStyle.Default, solid: Boolean = false): Modifier = composed {
    val p = LocalPalette.current
    val well = style.intensity >= 0.99f
    val fill = if (well) p.well else p.surface
    val kind = LocalLook.current.surface
    val rim = if (kind == SurfaceKind.Glass) Brush.verticalGradient(listOf(p.ink.copy(alpha = if (p.dark) 0.18f else 0.12f), p.ink.copy(alpha = 0.03f)))
        else frostRim(p)
    Modifier.clip(shape).background(fill.copy(alpha = frostAlpha(LocalLook.current, well, solid)), shape)
        .frostSheen(shape)
        .border(1.dp, rim, shape)
}

/**
 * How much of the theme's colour a frosted surface keeps in [look] (rc5): [glassAlpha], raised where needed so its text
 * and muted words read as well as on the solid colour (4.5:1 and 3:1, or the solid colour's own when lower) over the
 * brightest the page gets behind it ([frostBehind]). Worked out once per theme.
 */
internal fun frostAlpha(look: PrismLook, well: Boolean, solid: Boolean): Float = frostAlphas.getOrPut(Triple(look.key, well, solid)) {
    val p = look.palette
    var a = glassAlpha(look.surface, p.dark, well, solid)
    if (solid) return@getOrPut a
    val fill = if (well) p.well else p.surface
    val ink = minOf(4.5f, contrastRatio(p.ink, fill)) - 0.01f
    val muted = minOf(3f, contrastRatio(p.muted, fill)) - 0.01f
    fun reads(alpha: Float) = frostBehind(look).all { under ->
        val card = androidx.compose.ui.graphics.lerp(under, fill, alpha)
        contrastRatio(p.ink, card) >= ink && contrastRatio(p.muted, card) >= muted
    }
    while (a < 0.98f && !reads(a)) a += 0.02f
    a.coerceAtMost(1f)
}

private val frostAlphas = java.util.concurrent.ConcurrentHashMap<Triple<String, Boolean, Boolean>, Float>()

/** What can lie behind a card in [look]: the page, or the page under one of its silk's glows at their strongest. */
internal fun frostBehind(look: PrismLook): List<Color> {
    val p = look.palette
    val strength = if (p.dark) listOf(0.26f, 0.18f, 0.55f) else listOf(0.22f, 0.14f, 0.45f)
    return listOf(p.background) + look.silk.zip(strength).map { (c, a) -> androidx.compose.ui.graphics.lerp(p.background, c, a) }
}

/** How see-through a frosted surface starts out (rc5); [frostAlpha] raises it where words need it. */
internal fun glassAlpha(kind: SurfaceKind, dark: Boolean, well: Boolean, solid: Boolean): Float = when {
    solid -> 0.96f
    kind == SurfaceKind.Glass -> if (dark) 0.62f else 0.68f
    well -> if (dark) 0.74f else 0.8f
    kind == SurfaceKind.Flat -> 0.74f
    else -> if (dark) 0.84f else 0.88f
}

/** Small content-sized label: a short word gets a small box. */
@Composable
fun GlassChip(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = PrismColors.Silver,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .heightIn(min = 28.dp)
            .glass(RoundedCornerShape(PrismRadius.chip), Prism.glass)
            .padding(horizontal = PrismSpace.m - 2.dp, vertical = PrismSpace.xs + 1.dp),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        PrismText(text, style = Prism.type.caption, color = tint, maxLines = 1)
    }
}

/** Tiny status light used inside chips and tiles. */
@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(7.dp).background(color, CircleShape))
}

/**
 * Ambient light field drawn behind every screen. It gives the glass something to refract and
 * carries the spectrum identity without coloring controls.
 *
 * The glows are soft, so they are painted once into a bitmap at 1/[FIELD_SCALE] of the screen size and stretched
 * with filtering. That looks the same as drawing them full size, but each frame costs one texture draw instead of
 * four full-screen gradient passes. This matters because the live blur behind the bars samples this layer too.
 */
fun Modifier.prismField(spectrum: Boolean): Modifier = composed {
    val p = LocalPalette.current
    Modifier.drawWithCache {
        val small = IntSize(max(1, (size.width / FIELD_SCALE).roundToInt()), max(1, (size.height / FIELD_SCALE).roundToInt()))
        val image = ImageBitmap(small.width, small.height)
        CanvasDrawScope().draw(this, layoutDirection, Canvas(image), Size(small.width.toFloat(), small.height.toFloat())) {
            paintField(spectrum, p)
        }
        val target = IntSize(size.width.roundToInt(), size.height.roundToInt())
        onDrawBehind { drawImage(image, dstSize = target, filterQuality = FilterQuality.Low) }
    }
}

private const val FIELD_SCALE = 8f

/** The page background: flat paper (light) or near-black (dark), with a faint spectrum glow in dark when RGB is on. */
internal fun DrawScope.paintField(spectrum: Boolean, p: PrismPalette = LightPalette) {
    val w = size.width
    val h = size.height
    drawRect(p.background)
    if (p.dark && spectrum) {
        listOf(
            Triple(p.violet, Offset(w * 0.92f, h * -0.04f), w * 0.95f),
            Triple(p.blue, Offset(w * -0.10f, h * 0.38f), w * 0.80f),
            Triple(p.rose, Offset(w * 1.05f, h * 0.78f), w * 0.70f),
        ).forEach { (color, center, radius) ->
            drawRect(Brush.radialGradient(listOf(color.copy(alpha = 0.07f), Color.Transparent), center, radius))
        }
    }
}
