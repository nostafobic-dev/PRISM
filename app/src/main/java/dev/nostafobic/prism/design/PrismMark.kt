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
 * The PRISM mark (N-38): four rounded triangles turning around a centre, traced from the owner's 2D logo.
 * Paths sit in a 100 x 100 box. The launcher icon (res/drawable/ic_prism_launcher.xml), the monochrome icon
 * and the web brand.png use the same outlines (tools/logo/ regenerates all of them).
 */
object PrismMark {
    /** The brand tile colour from the owner's artwork. */
    val Tile = Color(0xFF171A1E)

    /** Top, left, right and bottom piece: the order the opening animation brings them in. */
    val pieces: List<String> = listOf(
        "M41.8,5Q41.8,3.6 42,3.1Q42.1,2.6 42.3,2.2Q42.6,1.9 43,1.4Q43.5,0.9 43.9,0.7Q44.3,0.5 45,0.2Q45.8,0 46.2,0Q46.6,0 47.1,0.1Q47.5,0.1 48.2,0.5Q48.9,0.8 69.8,15.1Q90.7,29.4 91,29.8Q91.3,30.2 91.5,30.5Q91.6,30.8 91.7,31.2Q91.8,31.6 91.8,32Q91.8,32.5 91.7,32.8Q91.6,33.1 91.4,33.6Q91.2,34.1 90.8,34.4Q90.4,34.8 89.9,35.1Q89.5,35.3 77.6,38.5Q65.8,41.8 64.6,41.8Q63.5,41.8 62.8,41.6Q62.2,41.5 61.5,41.2Q60.8,40.9 53.7,36.1Q46.6,31.4 45.8,30.6Q45,29.9 44.9,29.6Q44.7,29.4 44.5,28.9Q44.3,28.5 44.1,28Q44,27.6 43.9,26.9Q43.8,26.3 42.8,16.3Q41.8,6.3 41.8,5Z",
        "M2.8,60.2Q2.8,59.3 2.9,58.6Q3.1,57.9 3.3,57.2Q3.6,56.5 4.4,54.7Q5.3,52.9 11.8,41.3Q18.3,29.7 24.3,19.1Q30.3,8.5 30.8,8.1Q31.3,7.6 31.5,7.4Q31.7,7.3 32.3,7.1Q32.8,7 33.3,7Q33.8,7 34.1,7Q34.4,7.1 34.8,7.4Q35.3,7.6 35.6,7.9Q35.9,8.2 36.1,8.6Q36.4,9 36.7,11.2Q37,13.5 38.9,30.2Q40.7,46.9 40.7,47.6Q40.7,48.3 40.6,49Q40.4,49.7 40.2,50.1Q40.1,50.5 39.8,50.9Q39.5,51.4 38.9,52Q38.2,52.6 37.4,53.1Q36.5,53.6 27.1,57.7Q17.6,61.9 14.2,63.4Q10.8,64.9 10,65.2Q9.1,65.5 8.7,65.6Q8.2,65.6 7.4,65.6Q6.7,65.5 5.8,65.1Q5,64.7 4.4,64.2Q3.9,63.6 3.6,63.2Q3.2,62.7 3.1,62.3Q2.9,61.9 2.9,61.5Q2.8,61.1 2.8,60.2Z",
        "M60.7,71.4Q60.7,54.3 60.8,53.6Q61,52.9 61.3,52.3Q61.6,51.7 61.8,51.4Q62.1,51.1 62.8,50.5Q63.5,49.9 64.1,49.5Q64.7,49.2 77.8,44.7Q90.9,40.2 91.2,40.2Q91.5,40.1 92.3,40.1Q93.2,40.1 93.7,40.2Q94.3,40.4 94.6,40.6Q94.9,40.7 95.1,40.9Q95.4,41 95.9,41.6Q96.4,42.1 96.8,43Q97.2,43.8 97.2,45Q97.2,46.1 97.1,46.4Q97.1,46.8 96.4,48.2Q95.7,49.7 95.3,50.3Q94.9,50.9 87.8,60.8Q80.8,70.6 74.1,79.8Q67.3,89 66.7,89.7Q66.1,90.4 65.9,90.6Q65.6,90.7 65.2,90.9Q64.7,91 63.9,91Q63.2,91 62.6,90.8Q62.1,90.6 61.6,90.1Q61.1,89.6 60.9,89.1Q60.7,88.5 60.7,71.4Z",
        "M10.8,73.5Q10.8,72.8 11.2,72.1Q11.5,71.4 11.7,71Q11.9,70.7 12.4,70.4Q12.8,70.1 22.1,66.6Q31.3,63 40.1,59.7Q48.9,56.4 49.2,56.3Q49.5,56.2 50.4,56.2Q51.2,56.2 51.8,56.3Q52.3,56.5 52.8,56.7Q53.2,57 53.8,57.5Q54.3,58 54.5,58.3Q54.6,58.5 54.9,59.1Q55.1,59.8 55.2,60.1Q55.3,60.5 55.3,78.2Q55.3,95.8 55.2,96.2Q55.1,96.6 54.9,97.1Q54.6,97.7 54.5,97.9Q54.3,98.1 53.8,98.7Q53.2,99.2 52.6,99.5Q52,99.8 51.7,99.9Q51.4,100 50.5,100Q49.7,100 49,99.8Q48.3,99.5 30.3,88.2Q12.4,76.8 11.9,76.3Q11.5,75.8 11.2,75.4Q11,74.9 10.9,74.6Q10.8,74.3 10.8,73.5Z"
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
