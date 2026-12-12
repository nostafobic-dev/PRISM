package dev.nostafobic.prism

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.design.PrismLook
import dev.nostafobic.prism.design.PrismMark
import dev.nostafobic.prism.design.PrismPalette
import dev.nostafobic.prism.design.paintSilk
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * beta66 (owner: "make different intros for each theme that match the vibe... redesign the intro animation for each
 * theme... the logo doesn't look fully clear and sharp"). Every theme opens its own way, in its own colours and display
 * face, drawn frame by frame from one clock: vector outlines straight to the screen, nothing scaled up from a bitmap,
 * and the mark's clean geometry (tools/logo/geometry.py). The beats follow each theme's character (Looks.kt):
 *
 *  Light       the pieces swirl in and lock, the tile opens behind them, the name rises letter by letter.
 *  Dark        the classic opening (as Light) in the dark theme's colours (beta79, the owner).
 *  Crema       a cobalt drop falls into an empty cup that fills with espresso, the mark rising with it; the name
 *              slides up, underlined in cobalt.
 *  Linen       the pieces are drawn in fine charcoal lines, then inked; a single blue line runs under the name, set
 *              wide and closing gently.
 *  Matcha      a forest circle settles into the tile, cream pieces unfurl like leaves, pink fizz rises.
 *  Kiln        a bone tile and clay pieces stamp down hard (the screen jolts), an acid spark strikes across, the name is
 *              wiped in behind a green edge.
 *  Voltage     a lime bolt strikes, the screen flashes, snow pieces jolt into place with sparks, the name slams down.
 *
 * rc12 (N-276, owner: "do the theme part"): Sorbet, Polar, Afterhours and Signal retired (removed_features/themes-rc11);
 * seven new themes from the owner's mock-ups, each ending on its app icon:
 *  Zest        a lavender tile is squeezed in, lemon pieces pop out, juice flies and falls, the name bounces up.
 *  Murano      an oxblood glass tile clears, a jade light runs through it and leaves the jade mark, the name refracts in.
 *  Pitlane     carbon streaks rush past, the violet tile brakes in from the left, the pieces lock, the name slams in.
 *  Gallery     the crimson tile is painted in three brush strokes, the linen mark is cut out, the name comes up softly.
 *  Modena      a headlight traces the brick tile, the blue pieces drive in, a gleam runs over the paint.
 *  Grove       a cream cloud rises, the orange tile comes up through it, the forest mark, a checker strip under the name.
 *  Fizz        lime bands swipe across, a lime sticker tile pops on with a hard black shadow, tangerine pieces spin in.
 */

/** Which opening plays, with the size and spacing of its name. */
internal enum class IntroStyle(val wordSize: TextUnit, val tracking: TextUnit) {
    Light(30.sp, 0.45.sp), Dark(30.sp, 0.45.sp),
    Crema(36.sp, 0.sp), Linen(46.sp, 6.sp), Matcha(40.sp, 0.4.sp), Kiln(52.sp, 2.sp), Voltage(60.sp, 1.sp),
    Zest(44.sp, (-0.6).sp), Murano(40.sp, 2.sp), Pitlane(52.sp, 0.5.sp), Gallery(48.sp, 1.sp),
    Modena(40.sp, 1.sp), Grove(58.sp, 3.sp), Fizz(44.sp, (-1).sp);

    companion object {
        fun of(look: PrismLook): IntroStyle =
            entries.firstOrNull { it.name.equals(look.key, ignoreCase = true) } ?: if (look.dark) Dark else Light
    }
}

/** What an opening draws with: the theme's colours, its backdrop glows, the name's letters measured in its face. */
internal class IntroKit(
    val style: IntroStyle,
    val palette: PrismPalette,
    val silk: List<Color>,
    val letters: List<TextLayoutResult>,
    val tracking: Float,
) {
    val width: Float = letters.sumOf { it.size.width.toDouble() }.toFloat() + tracking * (letters.size - 1)
    val height: Float = letters.maxOf { it.size.height }.toFloat()
    /** Each letter's left edge, from the name's left. */
    val offsets: FloatArray = FloatArray(letters.size).also { out ->
        var x = 0f
        letters.forEachIndexed { i, l -> out[i] = x; x += l.size.width + tracking }
    }
    private val measures = PrismMark.paths.map { p -> PathMeasure().also { it.setPath(p, true) } }
    private val parts = List(PrismMark.paths.size) { Path() }

    /** The first [fraction] of piece [i]'s outline (Linen draws the pieces as lines first). */
    fun outline(i: Int, fraction: Float): Path {
        val m = measures[i]
        val d = parts[i]
        d.reset()
        m.getSegment(0f, m.length * fraction.coerceIn(0f, 1f), d, true)
        return d
    }
}

/** Where things sit: the mark's centre and tile size, and the name's top-left. */
private class Stage(val center: Offset, val tile: Float, val wordLeft: Float, val wordTop: Float, val dp: Float)

private fun DrawScope.stage(k: IntroKit): Stage {
    val dp = density
    val tile = minOf(size.width * 0.38f, size.height * 0.22f, 156f * dp)
    val gap = 30f * dp
    val block = tile + gap + k.height
    val top = (size.height - block) / 2f - 12f * dp
    return Stage(Offset(size.width / 2f, top + tile / 2f), tile, size.width / 2f - k.width / 2f, top + tile + gap, dp)
}

/** One frame of the opening at [t] milliseconds. */
internal fun DrawScope.drawIntro(k: IntroKit, t: Float) {
    if (k.silk.isNotEmpty()) paintSilk(0f, k.palette.background, k.silk, k.palette.dark) else drawRect(k.palette.background)
    val s = stage(k)
    when (k.style) {
        IntroStyle.Light -> light(k, s, t)
        IntroStyle.Dark -> dark(k, s, t)
        IntroStyle.Crema -> crema(k, s, t)
        IntroStyle.Linen -> linen(k, s, t)
        IntroStyle.Matcha -> matcha(k, s, t)
        IntroStyle.Kiln -> kiln(k, s, t)
        IntroStyle.Voltage -> voltage(k, s, t)
        IntroStyle.Zest -> zest(k, s, t)
        IntroStyle.Murano -> murano(k, s, t)
        IntroStyle.Pitlane -> pitlane(k, s, t)
        IntroStyle.Gallery -> gallery(k, s, t)
        IntroStyle.Modena -> modena(k, s, t)
        IntroStyle.Grove -> grove(k, s, t)
        IntroStyle.Fizz -> fizz(k, s, t)
    }
}

// ---- Timing curves -------------------------------------------------------------------------------------------------

private fun span(t: Float, start: Float, length: Float) = ((t - start) / length).coerceIn(0f, 1f)
private fun outCubic(x: Float) = 1f - (1f - x).let { it * it * it }
private fun inCubic(x: Float) = x * x * x
private fun inOutCubic(x: Float) = if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
private fun outExpo(x: Float) = if (x >= 1f) 1f else 1f - 2f.pow(-10f * x)

/** A spring from 0 to 1 over [x] 0..1: overshoots and settles; [damping] sets how much, [turns] how often. */
private fun springy(x: Float, damping: Float = 5f, turns: Float = 1f) = when {
    x <= 0f -> 0f
    x >= 1f -> 1f
    else -> 1f - exp(-damping * x) * cos(2f * PI.toFloat() * turns * x)
}

private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f
private fun lerp(a: Offset, b: Offset, f: Float) = Offset(lerp(a.x, b.x, f), lerp(a.y, b.y, f))

// ---- Drawing helpers -----------------------------------------------------------------------------------------------

private val Middle = Offset(50f, 50f)

/** The way out from the mark's centre through piece [i], as a unit vector. */
private fun outward(i: Int): Offset {
    val v = PrismMark.centroids[i] - Middle
    val n = sqrt(v.x * v.x + v.y * v.y).coerceAtLeast(0.001f)
    return Offset(v.x / n, v.y / n)
}

/**
 * Piece [i] of a [glyph]-px mark centred at [center]: moved by [dx]/[dy] px, turned [turn] degrees and scaled around
 * [pivot] (in the mark's 100-unit box; its own centre by default). [stroke] > 0 draws its outline that many px wide.
 */
private fun DrawScope.piece(
    i: Int, center: Offset, glyph: Float, color: Color, alpha: Float = 1f, dx: Float = 0f, dy: Float = 0f,
    turn: Float = 0f, scaleX: Float = 1f, scaleY: Float = scaleX, pivot: Offset? = null, stroke: Float = 0f, path: Path? = null,
) {
    if (alpha <= 0.002f || scaleX <= 0.001f || scaleY <= 0.001f) return
    val unit = glyph / 100f
    val p = (pivot ?: PrismMark.centroids[i]) * unit
    withTransform({
        translate(center.x - glyph / 2f + dx, center.y - glyph / 2f + dy)
        rotate(turn, p)
        scale(scaleX, scaleY, p)
        scale(unit, unit, Offset.Zero)
    }) {
        drawPath(path ?: PrismMark.paths[i], color, alpha.coerceIn(0f, 1f),
            if (stroke > 0f) Stroke(stroke / unit, cap = StrokeCap.Round, join = StrokeJoin.Round) else Fill)
    }
}

/** A rounded tile of [side] px centred at [center]; [round] is the corner as a share of the side. */
private fun DrawScope.tile(center: Offset, side: Float, color: Color, alpha: Float = 1f, round: Float = PrismMark.CORNER,
    scaleX: Float = 1f, scaleY: Float = 1f, stroke: Float = 0f) {
    if (alpha <= 0.002f || side <= 0f) return
    val w = side * scaleX
    val h = side * scaleY
    drawRoundRect(color, Offset(center.x - w / 2f, center.y - h / 2f), Size(w, h), CornerRadius(minOf(w, h) * round),
        if (stroke > 0f) Stroke(stroke) else Fill, alpha.coerceIn(0f, 1f))
}

private fun tilePath(center: Offset, side: Float, round: Float = PrismMark.CORNER) = Path().apply {
    addRoundRect(RoundRect(center.x - side / 2f, center.y - side / 2f, center.x + side / 2f, center.y + side / 2f, CornerRadius(side * round)))
}

/** Letter [i] of the name with its top-left at [x], [y], scaled and turned around its own centre. */
private fun DrawScope.letter(k: IntroKit, i: Int, x: Float, y: Float, color: Color, alpha: Float = 1f, scale: Float = 1f,
    turn: Float = 0f, glow: Shadow? = null) {
    if (alpha <= 0.002f || scale <= 0.001f) return
    val l = k.letters[i]
    val c = Offset(x + l.size.width / 2f, y + l.size.height / 2f)
    withTransform({ rotate(turn, c); scale(scale, scale, c) }) {
        drawText(l, color, Offset(x, y), alpha.coerceIn(0f, 1f), shadow = glow)
    }
}

// ---- The openings ---------------------------------------------------------------------------------------------------

/** Light: the classic opening, re-cut sharp. */
private fun DrawScope.light(k: IntroKit, s: Stage, t: Float) = classic(k, s, t, tileC = PrismMark.Tile, glyphC = Color.White)

/**
 * The classic opening: the pieces swirl in and lock, the tile opens behind them, the name rises letter by letter.
 * beta79 (owner: "in the default dark and light theme, keep the app intro same … restore dark mode's old intro"): the
 * Dark theme plays it too, in its own colours (a light tile and the dark mark), as before beta66.
 */
private fun DrawScope.classic(k: IntroKit, s: Stage, t: Float, tileC: Color, glyphC: Color) {
    val g = s.tile * PrismMark.GLYPH
    val pieces = List(4) { i -> springy(span(t, 80f + i * 80f, 760f), damping = 5.2f, turns = 0.85f) }
    val open = springy(span(t, 860f, 560f), damping = 5.5f, turns = 0.8f)
    fun glyphLayer(color: Color) = pieces.forEachIndexed { i, x ->
        val away = (PrismMark.centroids[i] - Middle) * ((1f - x) * 1.5f) * (g / 100f)
        piece(i, s.center, g, color, alpha = x * 1.8f, dx = away.x, dy = away.y, turn = -80f * (1f - x), pivot = Middle)
    }
    val grow = 0.94f + 0.06f * open
    withTransform({ scale(grow, grow, s.center) }) {
        glyphLayer(tileC)
        if (open > 0f) {
            val side = s.tile * open
            if (open > 0.985f && t > 1300f) {
                tile(s.center, side, tileC)
                glyphLayer(glyphC)
            } else clipPath(tilePath(s.center, side)) {
                drawRect(tileC)
                glyphLayer(glyphC)
            }
        }
    }
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 1000f + i * 45f, 420f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 18f * s.dp, k.palette.ink, alpha = x)
    }
}

/** Dark: the classic opening in the dark theme's colours (beta79, the owner; beta66 to beta78 had its own). */
private fun DrawScope.dark(k: IntroKit, s: Stage, t: Float) = classic(k, s, t, tileC = k.palette.ink, glyphC = PrismMark.Tile)

/** Crema: a cobalt drop fills the cup with espresso. */
private fun DrawScope.crema(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val espresso = p.title
    val g = s.tile * PrismMark.GLYPH
    val left = s.center.x - s.tile / 2f
    val top = s.center.y - s.tile / 2f
    // The empty cup's outline, then the drop.
    tile(s.center, s.tile, espresso, alpha = span(t, 60f, 220f) * (1f - span(t, 1000f, 200f)), stroke = 2.5f * s.dp)
    val fall = span(t, 120f, 360f)
    if (fall > 0f && fall < 1f) {
        val y = lerp(-20f * s.dp, s.center.y + s.tile * 0.2f, inCubic(fall))
        withTransform({ scale(1f, 1f + 0.5f * fall, Offset(s.center.x, y)) }) { drawCircle(p.accent, 9f * s.dp, Offset(s.center.x, y)) }
    }
    val splash = span(t, 480f, 520f)
    if (splash > 0f && splash < 1f) drawCircle(p.accent, s.tile * (0.12f + 0.55f * outCubic(splash)), s.center,
        alpha = 1f - splash, style = Stroke(3f * s.dp))
    // Espresso rises with a moving wave; the mark (in butter) rises with it.
    val level = outCubic(span(t, 480f, 640f))
    if (level > 0f) {
        if (t > 1180f) {
            tile(s.center, s.tile, espresso)
            for (i in 0 until 4) piece(i, s.center, g, p.background)
        } else {
            val amp = 6f * s.dp * (1f - level * 0.8f)
            val surface = top + s.tile - level * (s.tile + amp * 2f) + amp
            val wave = Path().apply {
                moveTo(left, top + s.tile + 2f)
                for (n in 0..24) {
                    val x = left + s.tile * n / 24f
                    lineTo(x, surface + amp * sin(n / 24f * 2f * PI.toFloat() * 1.5f + t * 0.012f))
                }
                lineTo(left + s.tile, top + s.tile + 2f)
                close()
            }
            clipPath(tilePath(s.center, s.tile)) {
                clipPath(wave) {
                    drawRect(espresso)
                    for (i in 0 until 4) piece(i, s.center, g, p.background)
                }
            }
        }
    }
    clipRect(0f, s.wordTop - 4f * s.dp, size.width, s.wordTop + k.height) {
        k.letters.indices.forEach { i ->
            val x = outCubic(span(t, 980f + i * 45f, 440f))
            letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * k.height, espresso)
        }
    }
    val line = outCubic(span(t, 1260f, 420f))
    if (line > 0f) {
        val w = k.width * line
        drawRoundRect(p.accent, Offset(s.center.x - w / 2f, s.wordTop + k.height + 6f * s.dp), Size(w, 5f * s.dp), CornerRadius(2.5f * s.dp))
    }
}

/** Linen: drawn in fine lines, then inked; one blue line. */
private fun DrawScope.linen(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * 0.74f
    for (i in 0 until 4) {
        val draw = inOutCubic(span(t, 120f + i * 120f, 780f))
        val ink = outCubic(span(t, 840f + i * 60f, 480f))
        if (ink < 1f) piece(i, s.center, g, p.ink, alpha = 1f, stroke = 1.6f * s.dp, path = k.outline(i, draw))
        piece(i, s.center, g, p.ink, alpha = ink)
    }
    val run = inOutCubic(span(t, 320f, 900f))
    if (run > 0f) {
        val y = s.wordTop + k.height + 12f * s.dp
        drawLine(p.accent, Offset(s.wordLeft, y), Offset(s.wordLeft + k.width * run, y), 1.5f * s.dp, StrokeCap.Round)
    }
    val close = outCubic(span(t, 900f, 760f))
    val spread = (1f - close) * 10f * s.dp
    k.letters.indices.forEach { i ->
        val a = outCubic(span(t, 900f + i * 70f, 540f))
        letter(k, i, s.wordLeft + k.offsets[i] + (i - 2) * spread, s.wordTop + (1f - a) * 8f * s.dp, p.ink, alpha = a)
    }
}

/** Matcha: a circle settles into the tile, leaves unfurl, pink fizz rises. */
private fun DrawScope.matcha(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    // Pink fizz rises around the tile (behind it, so it streams past its sides) and is gone before the name settles.
    for (j in 0 until 8) {
        val u = span(t, 560f + j * 70f, 820f)
        if (u <= 0f || u >= 1f) continue
        val x = s.center.x + (j - 3.5f) * s.tile * 0.30f + sin(u * 6f + j) * 6f * s.dp
        val y = s.center.y + s.tile * 0.70f - u * s.tile * 1.5f
        val r = (2f + 3f * u + (j % 3)) * s.dp
        val a = sin(u * PI.toFloat()) * 0.9f
        if (j % 2 == 0) drawCircle(p.accent, r, Offset(x, y), alpha = a)
        else drawCircle(p.accent, r, Offset(x, y), alpha = a, style = Stroke(1.5f * s.dp))
    }
    val m = outCubic(span(t, 80f, 800f))
    tile(s.center, s.tile * (0.55f + 0.45f * m), p.title, alpha = m * 2.5f, round = lerp(0.5f, PrismMark.CORNER, m))
    for (i in 0 until 4) {
        val x = outCubic(span(t, 420f + i * 110f, 720f))
        // Each piece opens from its inner corner, like a leaf from its stem.
        val stem = lerp(PrismMark.centroids[i], Middle, 0.6f)
        piece(i, s.center, g, p.background, alpha = x * 1.5f, scaleX = x, turn = -28f * (1f - x), pivot = stem)
    }
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 1000f + i * 55f, 620f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 12f * s.dp, p.title, alpha = x)
    }
}

/** Kiln: stamped down hard, an acid spark, a hard wipe (rc7: the scene no longer shakes on impact, owner's word). */
private fun DrawScope.kiln(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    run {
        val land = inCubic(span(t, 80f, 200f))
        tile(s.center, s.tile * (1.7f - 0.7f * land), p.ink, alpha = land * 1.6f)
        for (i in 0 until 4) {
            val x = inCubic(span(t, 330f + i * 85f, 160f))
            piece(i, s.center, g, p.background, alpha = x * 1.6f, scaleX = 2f - x)
        }
        // The spark: a slash of acid green across the mark, then a few embers off its end.
        val head = outCubic(span(t, 780f, 260f))
        val tail = outCubic(span(t, 860f, 260f))
        val a = Offset(s.center.x - s.tile * 0.78f, s.center.y + s.tile * 0.78f)
        val b = Offset(s.center.x + s.tile * 0.78f, s.center.y - s.tile * 0.78f)
        if (head > tail) drawLine(p.accent, lerp(a, b, tail), lerp(a, b, head), 5f * s.dp, StrokeCap.Round)
        val ember = span(t, 1000f, 320f)
        if (ember > 0f && ember < 1f) for (j in 0 until 6) {
            val angle = -PI.toFloat() / 4f + (j - 2.5f) * 0.45f
            val dir = Offset(cos(angle), sin(angle))
            val from = b + dir * (6f * s.dp + 26f * s.dp * outCubic(ember))
            drawLine(p.accent, from, from + dir * (7f * s.dp * (1f - ember)), 3f * s.dp, StrokeCap.Round, alpha = 1f - ember)
        }
    }
    val wipe = outExpo(span(t, 980f, 440f))
    if (wipe > 0f) {
        val edge = s.wordLeft - 6f * s.dp + (k.width + 12f * s.dp) * wipe
        clipRect(0f, 0f, edge, size.height) {
            k.letters.indices.forEach { i -> letter(k, i, s.wordLeft + k.offsets[i], s.wordTop, p.ink) }
        }
        val gone = 1f - span(t, 1420f, 160f)
        if (gone > 0f) drawRect(p.accent, Offset(edge, s.wordTop + k.height * 0.12f), Size(6f * s.dp, k.height * 0.76f), alpha = gone)
    }
}

/** Voltage: a lime bolt, a flash, a jolt. */
private fun DrawScope.voltage(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * 0.74f
    val zig = listOf(0.10f to 0f, -0.08f to 0.30f, 0.08f to 0.33f, -0.05f to 0.63f, 0.06f to 0.66f, 0f to 1f)
        .map { (fx, fy) -> Offset(s.center.x + fx * s.tile * 1.2f, lerp(-10f * s.dp, s.center.y, fy)) }
    val strike = outCubic(span(t, 80f, 220f))
    val bolt = 1f - span(t, 360f, 200f)
    if (strike > 0f && bolt > 0f) {
        val path = Path().apply {
            moveTo(zig[0].x, zig[0].y)
            val reach = strike * (zig.size - 1)
            for (n in 1 until zig.size) {
                if (n <= reach) lineTo(zig[n].x, zig[n].y)
                else { val f = reach - (n - 1); if (f > 0f) { val q = lerp(zig[n - 1], zig[n], f); lineTo(q.x, q.y) }; break }
            }
        }
        drawPath(path, p.accent, bolt, Stroke(5f * s.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (t >= 300f) {
        val k1 = span(t, 300f, 420f)
        val amp = (1f - k1) * (1f - k1)
        for (i in 0 until 4) {
            piece(i, s.center, g, p.ink,
                dx = amp * 9f * s.dp * sin(t * 0.09f + i * 1.7f), dy = amp * 9f * s.dp * cos(t * 0.11f + i * 2.3f),
                turn = amp * 8f * sin(t * 0.07f + i), scaleX = 1.15f - 0.15f * outCubic(k1))
        }
        val sparks = span(t, 360f, 460f)
        if (sparks < 1f) for (j in 0 until 8) {
            val angle = j * PI.toFloat() / 4f + 0.3f
            val dir = Offset(cos(angle), sin(angle))
            val side = Offset(-dir.y, dir.x) * (3f * s.dp)
            val from = s.center + dir * (s.tile * (0.6f + 0.25f * outCubic(sparks)))
            val step = dir * (4f * s.dp)
            val zag = Path().apply {
                moveTo(from.x, from.y)
                (from + step + side).let { lineTo(it.x, it.y) }
                (from + step * 2f - side).let { lineTo(it.x, it.y) }
                (from + step * 3f).let { lineTo(it.x, it.y) }
            }
            drawPath(zag, p.accent, 1f - sparks, Stroke(2.5f * s.dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    val flash = span(t, 300f, 280f)
    if (flash > 0f && flash < 1f) drawRect(p.accent, alpha = 0.24f * (1f - flash))
    k.letters.indices.forEach { i ->
        val x = inCubic(span(t, 950f + i * 40f, 180f))
        val after = span(t, 1130f + i * 40f, 200f)
        val jolt = if (after > 0f && after < 1f) (1f - after) * 3f * s.dp * sin(after * 40f) else 0f
        letter(k, i, s.wordLeft + k.offsets[i] + jolt, s.wordTop, p.ink, alpha = x * 1.5f, scale = 1.6f - 0.6f * x)
    }
    val zap = outExpo(span(t, 1250f, 320f))
    if (zap > 0f) {
        val w = k.width * zap
        drawRect(p.accent, Offset(s.center.x - w / 2f, s.wordTop + k.height + 4f * s.dp), Size(w, 6f * s.dp))
    }
}

// ---- rc12 (N-276): the seven new themes, each ending on its app icon (tools/logo/icons.py) ------------------------

/** A soft band of [color] across the tile at [center], [at] 0..1 from its top-left corner to past its bottom-right. */
private fun DrawScope.sheen(center: Offset, side: Float, at: Float, color: Color, strength: Float = 0.7f) {
    if (at <= 0f || at >= 1f) return
    clipPath(tilePath(center, side)) {
        withTransform({ rotate(45f, center) }) {
            val x = center.x - side * 1.1f + at * side * 2.2f
            val w = side * 0.42f
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color.copy(alpha = strength), Color.Transparent), x - w, x + w),
                Offset(x - w, center.y - side * 2f), Size(w * 2f, side * 4f))
        }
    }
}

/** Draws [block] only on the near side of a line turned [angle] degrees through [center], [edge] px past it. */
private fun DrawScope.behind(center: Offset, angle: Float, edge: Float, block: DrawScope.() -> Unit) {
    withTransform({ rotate(angle, center) }) {
        clipRect(-size.width * 2f, -size.height * 2f, center.x + edge, size.height * 3f) {
            withTransform({ rotate(-angle, center) }) { block() }
        }
    }
}

/** Zest: a lavender tile is squeezed in, lemon pieces pop out of it, juice flies and falls, the name bounces up. */
private fun DrawScope.zest(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    // The squeeze: drops fan up out of the tile and fall back, gone before the name settles.
    val burst = span(t, 420f, 760f)
    if (burst > 0f && burst < 1f) for (j in 0 until 12) {
        val angle = -PI.toFloat() / 2f + (j - 5.5f) * 0.25f
        val dir = Offset(cos(angle), sin(angle))
        val reach = s.tile * (0.45f + (0.85f + 0.25f * ((j * 7) % 5) / 4f) * burst)
        val at = s.center + dir * reach + Offset(0f, s.tile * 1.5f * burst * burst)
        val r = (4.5f - 2.5f * burst) * s.dp * (if (j % 3 == 0) 1.3f else 1f)
        drawCircle(if (j % 4 == 0) p.ink else p.accent, r, at, alpha = 1f - inCubic(burst))
    }
    val pop = span(t, 60f, 700f)
    val grown = springy(pop, damping = 4.6f, turns = 1.2f)
    val squash = if (pop > 0f && pop < 1f) sin(2f * PI.toFloat() * 1.2f * pop) * exp(-4.5f * pop) else 0f
    tile(s.center, s.tile * grown, p.accent, scaleX = 1f + 0.12f * squash, scaleY = 1f - 0.12f * squash)
    for (i in 0 until 4) {
        val x = springy(span(t, 360f + i * 70f, 560f), damping = 4.4f, turns = 1.2f)
        val inward = outward(i) * ((x - 1f) * 10f * s.dp)
        piece(i, s.center, g, p.background, alpha = x * 3f, scaleX = x, dx = inward.x, dy = inward.y)
    }
    k.letters.indices.forEach { i ->
        val x = springy(span(t, 900f + i * 55f, 600f), damping = 4.8f, turns = 1.1f)
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 26f * s.dp, p.title,
            alpha = span(t, 900f + i * 55f, 120f), scale = 0.6f + 0.4f * x)
    }
}

/** Murano: an oxblood glass tile clears, a jade light runs through it and leaves the jade mark, the name refracts in. */
private fun DrawScope.murano(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    // The glass cools: a wide, faint shape settles into the crisp tile.
    val form = outCubic(span(t, 60f, 760f))
    for (n in 2 downTo 1) tile(s.center, s.tile * (1f + 0.12f * n * (1f - form)), p.ink, alpha = 0.18f * form * (1f - form) * 4f / n)
    tile(s.center, s.tile * (1.14f - 0.14f * form), p.ink, alpha = form)
    // The jade light: the pieces turn jade wherever it has passed.
    val run = inOutCubic(span(t, 520f, 720f))
    if (t > 1260f) for (i in 0 until 4) piece(i, s.center, g, p.accent)
    else if (run > 0f) behind(s.center, 45f, -s.tile * 0.8f + run * s.tile * 1.6f) {
        for (i in 0 until 4) piece(i, s.center, g, p.accent)
    }
    sheen(s.center, s.tile, run, p.accent, 0.55f)
    sheen(s.center, s.tile, run, Color.White, 0.22f)
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 960f + i * 60f, 540f))
        val shift = (1f - x) * 7f * s.dp
        letter(k, i, s.wordLeft + k.offsets[i] + shift, s.wordTop, p.accent, alpha = x * (1f - x) * 2.4f)
        letter(k, i, s.wordLeft + k.offsets[i] - shift * 0.4f, s.wordTop, p.title, alpha = x)
    }
}

/** Pitlane: carbon streaks rush past, the violet tile brakes in from the left, the pieces lock, the name slams in. */
private fun DrawScope.pitlane(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    for (j in 0 until 9) {
        val u = span(t, j * 45f, 440f)
        if (u <= 0f || u >= 1f) continue
        val y = s.center.y + (j - 4f) * s.tile * 0.17f
        val len = s.tile * (0.5f + 0.3f * ((j * 5) % 3))
        val head = lerp(size.width, -len, outCubic(u))
        val lit = j % 3 == 1
        drawLine(if (lit) p.accent else p.ink, Offset(head, y), Offset(head + len, y), (if (lit) 3f else 1.5f) * s.dp,
            StrokeCap.Round, alpha = 0.85f * sin(u * PI.toFloat()))
    }
    val brake = outExpo(span(t, 140f, 520f))
    if (brake > 0f) {
        val at = Offset(lerp(-s.tile, s.center.x, brake), s.center.y)
        tile(at, s.tile, p.accent, scaleX = 1f + 0.45f * (1f - brake), scaleY = 1f - 0.1f * (1f - brake))
    }
    for (i in 0 until 4) {
        val x = inCubic(span(t, 600f + i * 55f, 150f))
        piece(i, s.center, g, p.surface, alpha = x * 2f, scaleX = 1.45f - 0.45f * x)
    }
    k.letters.indices.forEach { i ->
        val x = outExpo(span(t, 880f + i * 45f, 420f))
        letter(k, i, s.wordLeft + k.offsets[i] + (1f - x) * 70f * s.dp, s.wordTop, p.ink, alpha = x * 1.6f, turn = -7f * (1f - x))
    }
}

/** Gallery: the crimson tile is painted in three brush strokes, the linen mark is cut out of it, the name comes up softly. */
private fun DrawScope.gallery(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val left = s.center.x - s.tile / 2f
    val top = s.center.y - s.tile / 2f
    val row = s.tile / 3f
    if (t > 900f) tile(s.center, s.tile, p.accent)
    else clipPath(tilePath(s.center, s.tile)) {
        for (r in 0 until 3) {
            val x = inOutCubic(span(t, 100f + r * 200f, 360f))
            if (x <= 0f) continue
            val reach = (s.tile + row) * x
            val from = if (r % 2 == 0) left - row / 2f else left + s.tile + row / 2f - reach
            val y = top + r * row - row * 0.1f
            drawRoundRect(p.accent, Offset(from, y), Size(reach, row * 1.25f), CornerRadius(row * 0.6f))
            // Dry bristles run ahead of the stroke's head.
            if (x < 1f) for (b in 0 until 5) {
                val by = y + row * (0.15f + 0.24f * b)
                val head = if (r % 2 == 0) from + reach else from
                val ahead = (8f + 6f * ((b * 3) % 4)) * s.dp * (if (r % 2 == 0) 1f else -1f)
                drawLine(p.accent, Offset(head, by), Offset(head + ahead, by), 2f * s.dp, StrokeCap.Round, alpha = 0.55f)
            }
        }
    }
    for (i in 0 until 4) {
        val x = outCubic(span(t, 820f + i * 80f, 420f))
        piece(i, s.center, g, p.background, alpha = x, scaleX = 0.92f + 0.08f * x)
    }
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 960f + i * 60f, 540f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 10f * s.dp, p.ink, alpha = x)
    }
}

/** Modena: a headlight traces the brick tile, the blue pieces drive in, a gleam runs over the paint, the name glides in. */
private fun DrawScope.modena(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val trace = inOutCubic(span(t, 60f, 620f))
    if (trace > 0f) {
        val rim = tilePath(s.center, s.tile)
        val m = PathMeasure().apply { setPath(rim, false) }
        val drawn = Path().also { m.getSegment(0f, m.length * trace, it, true) }
        tile(s.center, s.tile, p.background, alpha = trace)
        drawPath(drawn, p.ink, 0.42f, Stroke(1.5f * s.dp))
        val light = 1f - span(t, 620f, 260f)
        if (light > 0f) {
            val head = m.getPosition(m.length * trace)
            drawCircle(p.accent, 9f * s.dp, head, alpha = 0.25f * light)
            drawCircle(p.accent, 4f * s.dp, head, alpha = light)
        }
    }
    for (i in 0 until 4) {
        val x = outCubic(span(t, 520f + i * 90f, 520f))
        piece(i, s.center, g, p.accent, alpha = x * 1.5f, dx = -(1f - x) * 24f * s.dp)
    }
    sheen(s.center, s.tile, span(t, 1020f, 520f), p.ink, 0.35f)
    k.letters.indices.forEach { i ->
        val x = outExpo(span(t, 900f + i * 45f, 520f))
        letter(k, i, s.wordLeft + k.offsets[i] - (1f - x) * 30f * s.dp, s.wordTop, p.ink, alpha = x)
    }
}

/** Grove: a cream cloud rises, the orange tile comes up through it, the forest mark is cut in, a checker strip runs out. */
private fun DrawScope.grove(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    for (j in 0 until 7) {
        val u = span(t, 40f + j * 70f, 900f)
        if (u <= 0f || u >= 1f) continue
        val x = s.center.x + (j - 3f) * s.tile * 0.2f + sin(u * 3f + j) * 4f * s.dp
        val y = s.center.y + s.tile * 0.75f - u * s.tile * 1.3f
        drawCircle(p.ink, s.tile * (0.16f + 0.22f * u), Offset(x, y), alpha = 0.22f * sin(u * PI.toFloat()))
    }
    val rise = springy(span(t, 200f, 640f), damping = 5.4f, turns = 0.9f)
    tile(Offset(s.center.x, s.center.y + (1f - rise) * 60f * s.dp), s.tile, p.accent, alpha = span(t, 200f, 160f))
    for (i in 0 until 4) {
        val x = springy(span(t, 560f + i * 70f, 520f), damping = 5f, turns = 1f)
        piece(i, s.center, g, p.background, alpha = x * 3f, scaleX = x)
    }
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 900f + i * 50f, 460f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 16f * s.dp, p.ink, alpha = x)
    }
    val run = outCubic(span(t, 1150f, 450f))
    if (run > 0f) {
        val cell = 5f * s.dp
        val y = s.wordTop + k.height + 8f * s.dp
        val cells = (k.width / cell).toInt()
        clipRect(s.wordLeft, y, s.wordLeft + k.width * run, y + cell * 2f) {
            for (c in 0 until cells) for (r in 0 until 2) {
                drawRect(if ((c + r) % 2 == 0) p.accent else p.ink, Offset(s.wordLeft + c * cell, y + r * cell), Size(cell, cell))
            }
        }
    }
}

/** Fizz: bands swipe across, a lime sticker tile pops on with a hard black shadow, tangerine pieces spin in, the name zooms. */
private fun DrawScope.fizz(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    withTransform({ rotate(-30f, s.center) }) {
        for (b in 0 until 3) {
            val u = span(t, 60f + b * 90f, 560f)
            if (u <= 0f || u >= 1f) continue
            val w = s.tile * (0.42f - 0.1f * b)
            val x = lerp(-size.width - w, size.width * 2f, outCubic(u))
            drawRect(if (b == 1) p.ink else p.accent, Offset(x, -size.height), Size(w, size.height * 3f))
        }
    }
    val pop = springy(span(t, 380f, 560f), damping = 4.8f, turns = 1.1f)
    if (pop > 0f) withTransform({ rotate(-12f * (1f - pop), s.center) }) {
        val side = s.tile * pop
        tile(s.center + Offset(6f, 6f) * s.dp, side, p.hero)
        tile(s.center, side, p.accent)
        tile(s.center, side, p.hero, stroke = 2.5f * s.dp)
    }
    for (i in 0 until 4) {
        val x = springy(span(t, 560f + i * 60f, 520f), damping = 5f, turns = 1.1f)
        piece(i, s.center, g, p.background, alpha = x * 3f, scaleX = x, turn = 90f * (1f - x))
    }
    val shade = Shadow(p.hero, Offset(2.5f, 2.5f) * s.dp, 0f)
    k.letters.indices.forEach { i ->
        val x = outExpo(span(t, 900f + i * 50f, 420f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop, p.ink, alpha = x * 1.4f, scale = 1.8f - 0.8f * x, glow = shade)
    }
}
