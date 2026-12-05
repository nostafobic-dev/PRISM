package dev.nostafobic.prism.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser

/**
 * The PRISM mark (N-38): four rounded triangles turning around a centre, fitted to the owner's 2D logo as clean geometry (beta66, tools/logo/geometry.py).
 * Paths sit in a 100 x 100 box. The launcher icon (res/drawable/ic_prism_launcher.xml), the monochrome icon
 * and the web brand.png use the same outlines (tools/logo/ regenerates all of them).
 */
object PrismMark {
    /** The brand tile colour from the owner's artwork. */
    val Tile = Color(0xFF171A1E)

    /** Top, left, right and bottom piece: the order the opening animation brings them in. */
    val pieces: List<String> = listOf(
        "M41.67,5.2C41.27,1.21 45.71,-1.42 49.02,0.84L90.29,29.08C92.75,30.77 92.12,34.56 89.24,35.36L66.84,41.56C64.62,42.17 62.24,41.8 60.31,40.52L46.88,31.61C45.16,30.47 44.04,28.62 43.83,26.57Z",
        "M10.56,65.05C5.65,67.22 0.71,62.04 3.12,57.24L5.46,52.54C5.76,51.94 6.08,51.35 6.41,50.77L30.14,8.71C31.79,5.78 36.24,6.68 36.61,10.03L40.72,46.75C41.03,49.58 39.47,52.29 36.87,53.44Z",
        "M60.68,55.05C60.68,52.36 62.39,49.97 64.93,49.1L90.57,40.3C94.9,38.81 98.85,43.33 96.8,47.42L96.12,48.79C95.5,50.03 94.78,51.21 93.97,52.33L66.99,89.68C65.01,92.42 60.68,91.02 60.68,87.64Z",
        "M12.65,76.99C9.87,75.23 10.29,71.05 13.37,69.87L48.16,56.57C48.81,56.32 49.5,56.19 50.2,56.19L50.59,56.19C53.17,56.19 55.26,58.29 55.26,60.87L55.26,95.24C55.26,99.05 51.06,101.36 47.84,99.32Z"
    )

    /**
     * The pieces in clockwise order from the top (top, right, bottom, left), one per side of PRISM (beta21): Media,
     * Hub, Cloud and Files. The side you're on is the lit piece.
     */
    val clockwise: List<Int> = listOf(0, 2, 3, 1)

    /** Where each piece's weight sits, so motion can push it out from the centre and back. */
    val centroids: List<Offset> = listOf(Offset(62.4f, 23.7f), Offset(24.6f, 40.3f), Offset(75.0f, 61.8f), Offset(38.8f, 76.8f))

    val paths: List<Path> by lazy { pieces.map { PathParser().parsePathString(it).toPath() } }

    /** The glyph's share of the tile's side, as in the artwork and the launcher icon. */
    const val GLYPH = 0.58f

    /** Corner radius of the rounded-rectangle tile, as a share of its side. */
    const val CORNER = 0.23f

    /** Tile and glyph for the current theme: the dark tile on light pages, the inverse on dark ones. */
    @Composable
    fun colors(): Pair<Color, Color> {
        val palette = Prism.palette
        return if (palette.dark) palette.ink to Tile else Tile to Color.White
    }
}

/** Draws the four pieces scaled to [side] px with the box's top-left corner at [origin]. */
fun DrawScope.drawPrismGlyph(color: Color, side: Float, origin: Offset = Offset.Zero) {
    translate(origin.x, origin.y) {
        scale(side / 100f, side / 100f, pivot = Offset.Zero) {
            PrismMark.paths.forEach { drawPath(it, color) }
        }
    }
}

/** The bare glyph in one colour, centred in the smaller side of [modifier]. */
@Composable
fun PrismGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val side = size.minDimension
        drawPrismGlyph(color, side, Offset((size.width - side) / 2, (size.height - side) / 2))
    }
}

/** The app logo: the glyph on a rounded-rectangle tile, following the light and dark themes. */
@Composable
fun PrismMarkTile(modifier: Modifier = Modifier) {
    val (tile, glyph) = PrismMark.colors()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(
            Modifier.fillMaxSize().clip(RoundedCornerShape(side * PrismMark.CORNER)).background(tile),
            contentAlignment = Alignment.Center
        ) {
            PrismGlyph(glyph, Modifier.fillMaxSize(PrismMark.GLYPH))
        }
    }
}

/**
 * How lit side [c] (clockwise order) is when the mark stands at [position]: 1 on its own piece, fading to 0 one
 * piece away. [position] counts sides and keeps growing while the mark turns (5.0 is side 1 again).
 */
fun sideLight(position: Float, c: Int): Float {
    val p = ((position % 4f) + 4f) % 4f
    var d = kotlin.math.abs(p - c)
    if (d > 2f) d = 4f - d
    return (1f - d).coerceIn(0f, 1f)
}

/**
 * The glyph with the current side's piece marked (beta21; beta22: the marked piece is grey and the other three are
 * full ink, as the owner asked). [burst] (0…1) pushes the pieces out from the centre and gives the glyph a little
 * twist while it turns to another side. [lit] is the marked piece's strength; [spread] parts the pieces; [pop] grows
 * one.
 */
fun DrawScope.drawSideGlyph(color: Color, side: Float, origin: Offset, position: Float, burst: Float, lit: Float = 0.42f,
    spread: Float = 0f, pop: (Int) -> Float = { 0f }) {
    val unit = side / 100f
    translate(origin.x, origin.y) {
        rotate(burst * 26f, pivot = Offset(side / 2f, side / 2f)) {
            PrismMark.clockwise.forEachIndexed { c, piece ->
                val light = sideLight(position, c)
                val centroid = PrismMark.centroids[piece]
                val away = (centroid - Offset(50f, 50f)) * (burst * 0.2f + light * burst * 0.12f + spread)
                val grow = 1f + 0.1f * light * burst + pop(c)
                withTransform({
                    translate(away.x * unit, away.y * unit)
                    scale(unit, unit, pivot = Offset.Zero)
                    scale(grow, grow, pivot = centroid)
                }) { drawPath(PrismMark.paths[piece], color, alpha = 1f - (1f - lit) * light) }
            }
        }
    }
}

/** Where piece [c]'s centre is drawn (clockwise order) by [drawSideGlyph] with no burst, in the same coordinates. */
fun sidePieceCentre(c: Int, side: Float, origin: Offset, spread: Float): Offset {
    val centroid = PrismMark.centroids[PrismMark.clockwise[c]]
    val at = centroid + (centroid - Offset(50f, 50f)) * spread
    return origin + at * (side / 100f)
}

/**
 * The top bar's logo (beta22): the bare glyph, black on light pages and white on dark ones, no tile, with the side
 * you're on in grey ([position] and [burst] are read while drawing).
 */
@Composable
fun PrismSideGlyph(position: () -> Float, burst: () -> Float, modifier: Modifier = Modifier) {
    val ink = Prism.palette.ink
    Canvas(modifier) {
        val g = size.minDimension
        drawSideGlyph(ink, g, Offset((size.width - g) / 2f, (size.height - g) / 2f), position(), burst())
    }
}

/** The logo tile with the current side's piece lit ([position] and [burst] are read while drawing). */
@Composable
fun PrismSideMark(position: () -> Float, burst: () -> Float, modifier: Modifier = Modifier) {
    val (tile, glyph) = PrismMark.colors()
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(side * PrismMark.CORNER)).background(tile)) {
            val g = size.minDimension * PrismMark.GLYPH
            drawSideGlyph(glyph, g, Offset((size.width - g) / 2f, (size.height - g) / 2f), position(), burst())
        }
    }
}
