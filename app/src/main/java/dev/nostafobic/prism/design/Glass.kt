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

/** Pure numbers behind the glass look, kept separate so they are unit-testable. */
object GlassMath {
    fun clampIntensity(value: Float): Float = if (value.isNaN()) 0.5f else value.coerceIn(0f, 1f)

    /** Opacity of the body tint. Never fully opaque, never fully clear. */
    fun fillAlpha(intensity: Float): Float = lerp(0.46f, 0.90f, clampIntensity(intensity))

    /** Rim light gets slightly stronger as the glass gets clearer, so edges stay readable. */
    fun rimAlpha(intensity: Float): Float = lerp(0.70f, 0.42f, clampIntensity(intensity))

    /** Specular sheen fades as tint takes over. */
    fun sheenAlpha(intensity: Float): Float = lerp(0.22f, 0.10f, clampIntensity(intensity))

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}

/** Applies PRISM glass to any shape: tinted body, specular sheen and a lit rim. */
fun Modifier.glass(shape: Shape, style: GlassStyle = GlassStyle.Default): Modifier {
    val fill = GlassMath.fillAlpha(style.intensity)
    val rim = GlassMath.rimAlpha(style.intensity)
    val sheen = GlassMath.sheenAlpha(style.intensity)
    val body = Brush.linearGradient(
        listOf(
            Color(0xFF2E2F36).copy(alpha = fill),
            Color(0xFF131419).copy(alpha = fill * 0.94f),
            Color(0xFF0A0A0D).copy(alpha = fill),
            Color(0xFF1E1F24).copy(alpha = fill * 0.96f),
        ),
    )
    val rimBrush = Brush.linearGradient(
        listOf(
            Color(0xFFE7ECF8).copy(alpha = rim),
            Color(0xFF4D5060).copy(alpha = rim * 0.45f),
            Color(0xFF3F4249).copy(alpha = rim * 0.20f),
            Color(0xFF6D7384).copy(alpha = rim * 0.85f),
        ),
    )
    return this
        .clip(shape)
        .background(body)
        .drawWithCache {
            val reach = max(size.width, size.height)
            val highlight = Brush.radialGradient(
                listOf(Color(0xFFCDDBE6).copy(alpha = sheen), Color.Transparent),
                center = Offset(size.width * 0.18f, -reach * 0.35f),
                radius = reach * 0.85f,
            )
            onDrawBehind { drawRect(highlight) }
        }
        .border(1.dp, rimBrush, shape)
}

/** A glass panel. Size it to its content; only primary layouts should fill the width. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(PrismRadius.card),
    contentPadding: PaddingValues = PaddingValues(PrismSpace.l),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape, Prism.glass).padding(contentPadding), content = content)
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
fun Modifier.prismField(spectrum: Boolean): Modifier = drawWithCache {
    val small = IntSize(max(1, (size.width / FIELD_SCALE).roundToInt()), max(1, (size.height / FIELD_SCALE).roundToInt()))
    val image = ImageBitmap(small.width, small.height)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(image), Size(small.width.toFloat(), small.height.toFloat())) {
        paintField(spectrum)
    }
    val target = IntSize(size.width.roundToInt(), size.height.roundToInt())
    onDrawBehind { drawImage(image, dstSize = target, filterQuality = FilterQuality.Low) }
}

private const val FIELD_SCALE = 8f

/** The field itself, relative to the current size: black with three faint spectrum glows (or one grey glow). */
internal fun DrawScope.paintField(spectrum: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(PrismColors.Black)
    if (spectrum) {
        listOf(
            Triple(PrismColors.Violet, Offset(w * 0.92f, h * -0.04f), w * 0.95f),
            Triple(PrismColors.Cyan, Offset(w * -0.10f, h * 0.38f), w * 0.80f),
            Triple(PrismColors.Rose, Offset(w * 1.05f, h * 0.78f), w * 0.70f),
        ).forEach { (color, center, radius) ->
            drawRect(Brush.radialGradient(listOf(color.copy(alpha = 0.10f), Color.Transparent), center, radius))
        }
    } else {
        drawRect(Brush.radialGradient(listOf(Color(0x334A505D), Color.Transparent), Offset(w * 0.9f, -w * 0.18f), w))
    }
}
