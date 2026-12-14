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
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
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
 * A PRISM surface on any shape (beta08, N-37): solid, like the cards in the owner's references. [GlassStyle.Tinted]
 * (intensity 1) means a *well* (icon circles, tracks, selected states); anything else is a card. Dark theme adds a
 * hairline so cards don't melt into the background. The name stays `glass` so every screen picks the new look up.
 * rc7 (owner: frosted glass everywhere "isn't a good idea"): rc5's frosted cards, wells and chips are solid again.
 */
fun Modifier.glass(shape: Shape, style: GlassStyle = GlassStyle.Default, solid: Boolean = false): Modifier = composed {
    val p = LocalPalette.current
    val well = style.intensity >= 0.99f
    val fill = if (well) p.well else p.surface
    // rc11: on a pop-up's glass card ([LocalOnGlass]) a card shows the glass itself (as it showed the sheet's colour
    // before) and a well is a thin film of the ink, so nothing solid sits on the glass.
    if (LocalOnGlass.current && !solid) return@composed if (well) Modifier.clip(shape).background(p.well, shape) else Modifier.clip(shape)
    when (LocalLook.current.surface) {
        SurfaceKind.Classic -> Modifier.clip(shape).background(fill, shape)
            .then(if (p.dark && !well) Modifier.border(1.dp, p.line, shape) else Modifier)
        // beta65: the bold themes' solid colour blocks, edge to edge, no outline.
        SurfaceKind.Flat -> Modifier.clip(shape).background(fill, shape)
        // beta65: tinted glass: the backdrop's glow shows through, with a thin light edge that fades downwards. Menus,
        // dialogs and notices ([solid]) stay opaque so their text reads over anything. rc21: the field frosts its
        // texture under a see-through card ([frostedSpot], [FrostedField]), so the texture doesn't show through sharp.
        SurfaceKind.Glass -> (if (solid) Modifier else Modifier.frostedSpot(shape))
            .clip(shape).background(if (solid) fill else fill.copy(alpha = if (p.dark) 0.62f else 0.68f), shape)
            .border(1.dp, Brush.verticalGradient(listOf(p.ink.copy(alpha = if (p.dark) 0.18f else 0.12f), p.ink.copy(alpha = 0.03f))), shape)
    }
}

/**
 * rc11.1 (owner's shot: "the box shaped white border inside the pop up window … fix it where it exists"): a soft shadow
 * drawn only outside [shape], for surfaces you can see through (glass pop-ups, the frosted tab bar, the notice card,
 * the selection and Send bars in glass themes). Android's elevation shadow ([androidx.compose.ui.draw.shadow]) takes
 * any shape as solid and leaves out what it thinks is hidden under it, a square box inset from the corners, so through
 * glass it showed as a darker frame round a lighter box. This one is drawn once, small, at [SHADOW_SCALE] (a shadow is
 * soft anyway), with [blur] of softness, [drop] lower than the shape, nothing inside it, and redrawn only when the
 * shape's size changes.
 */
fun Modifier.glassShadow(shape: Shape, blur: androidx.compose.ui.unit.Dp, drop: androidx.compose.ui.unit.Dp, color: Color,
    /** rc26: how much of it shows, read at draw (a press fading it in), so it never recomposes anything. */
    alpha: (() -> Float)? = null): Modifier = this.drawWithCache {
    val r = blur.toPx(); val dy = drop.toPx()
    val margin = r * 2f + dy
    val w = ((size.width + margin * 2f) * SHADOW_SCALE).toInt().coerceAtLeast(1)
    val h = ((size.height + margin * 2f) * SHADOW_SCALE).toInt().coerceAtLeast(1)
    val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val outline = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    fun placed(down: Float) = android.graphics.Path(outline.asAndroidPath()).apply {
        transform(android.graphics.Matrix().apply { setTranslate(margin, margin + down); postScale(SHADOW_SCALE, SHADOW_SCALE) })
    }
    android.graphics.Canvas(bitmap).run {
        clipOutPath(placed(0f))
        drawPath(placed(dy), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            if (r > 0f) maskFilter = android.graphics.BlurMaskFilter(r * SHADOW_SCALE, android.graphics.BlurMaskFilter.Blur.NORMAL)
        })
    }
    val image = bitmap.asImageBitmap()
    onDrawBehind {
        val shown = alpha?.invoke()?.coerceIn(0f, 1f) ?: 1f
        if (shown <= 0.004f) return@onDrawBehind
        drawImage(image, dstOffset = androidx.compose.ui.unit.IntOffset(-margin.toInt(), -margin.toInt()),
            dstSize = androidx.compose.ui.unit.IntSize((size.width + margin * 2f).toInt(), (size.height + margin * 2f).toInt()),
            alpha = shown, filterQuality = FilterQuality.Low)
    }
}

/** rc11.1: how small [glassShadow] draws its shadow before stretching it out. */
internal const val SHADOW_SCALE = 0.25f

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
    // rc7 (owner): no glow at the top right, behind the profile picture.
    if (p.dark && spectrum) {
        listOf(
            Triple(p.blue, Offset(w * -0.10f, h * 0.38f), w * 0.80f),
            Triple(p.rose, Offset(w * 1.05f, h * 0.78f), w * 0.70f),
        ).forEach { (color, center, radius) ->
            drawRect(Brush.radialGradient(listOf(color.copy(alpha = 0.07f), Color.Transparent), center, radius))
        }
    }
}
