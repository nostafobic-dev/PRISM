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
 *  Dark        the pieces drift in out of the dark towards a soft light, the tile opens, the name closes up.
 *  Sorbet      a cherry tile pops like jelly, lemon pieces bounce in, sprinkles burst, the name drops and bounces.
 *  Crema       a cobalt drop falls into an empty cup that fills with espresso, the mark rising with it; the name
 *              slides up, underlined in cobalt.
 *  Linen       the pieces are drawn in fine charcoal lines, then inked; a single blue line runs under the name, set
 *              wide and closing gently.
 *  Matcha      a forest circle settles into the tile, cream pieces unfurl like leaves, pink fizz rises.
 *  Kiln        a bone tile and clay pieces stamp down hard (the screen jolts), an acid spark strikes across, the name is
 *              wiped in behind a green edge.
 *  Polar       ice outlines snap in along straight lines, a scan line freezes them solid, a coral pulse at the centre,
 *              the name types in crisply with a coral cursor.
 *  Afterhours  the pieces flicker on like neon in lilac, a lava light sweeps past, the name buzzes on letter by letter.
 *  Signal      rings pulse out, a blue tile locks in, white pieces lock on the beat clockwise, an orange badge pops.
 *  Voltage     a lime bolt strikes, the screen flashes, snow pieces jolt into place with sparks, the name slams down.
 */

/** Which opening plays, with the size and spacing of its name. */
internal enum class IntroStyle(val wordSize: TextUnit, val tracking: TextUnit) {
    Light(30.sp, 0.45.sp), Dark(30.sp, 0.45.sp),
    Sorbet(40.sp, (-0.4).sp), Crema(36.sp, 0.sp), Linen(46.sp, 6.sp), Matcha(40.sp, 0.4.sp),
    Kiln(52.sp, 2.sp), Polar(36.sp, 3.sp), Afterhours(30.sp, 4.sp), Signal(38.sp, (-0.4).sp), Voltage(60.sp, 1.sp);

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
        IntroStyle.Sorbet -> sorbet(k, s, t)
        IntroStyle.Crema -> crema(k, s, t)
        IntroStyle.Linen -> linen(k, s, t)
        IntroStyle.Matcha -> matcha(k, s, t)
        IntroStyle.Kiln -> kiln(k, s, t)
        IntroStyle.Polar -> polar(k, s, t)
        IntroStyle.Afterhours -> afterhours(k, s, t)
        IntroStyle.Signal -> signal(k, s, t)
        IntroStyle.Voltage -> voltage(k, s, t)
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
private fun DrawScope.light(k: IntroKit, s: Stage, t: Float) {
    val tileC = PrismMark.Tile
    val glyphC = Color.White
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

/** Dark: the pieces come out of the dark towards a soft light. */
private fun DrawScope.dark(k: IntroKit, s: Stage, t: Float) {
    val tileC = k.palette.ink
    val glyphC = PrismMark.Tile
    val g = s.tile * PrismMark.GLYPH
    val light = outCubic(span(t, 0f, 1100f))
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.11f * light), Color.Transparent), s.center, s.tile * 1.9f),
        s.tile * 1.9f, s.center)
    val pieces = List(4) { i -> outCubic(span(t, 120f + i * 70f, 820f)) }
    val open = springy(span(t, 780f, 600f), damping = 6f, turns = 0.7f)
    fun glyphLayer(color: Color) = pieces.forEachIndexed { i, x ->
        val away = (PrismMark.centroids[i] - Middle) * ((1f - x) * 0.9f) * (g / 100f)
        piece(i, s.center, g, color, alpha = x, dx = away.x, dy = away.y, scaleX = 1f + 0.25f * (1f - x))
    }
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
    // The name closes up from wide spacing as it fades in.
    val close = outCubic(span(t, 980f, 700f))
    val spread = (1f - close) * 12f * s.dp
    k.letters.indices.forEach { i ->
        val a = outCubic(span(t, 980f + i * 50f, 520f))
        letter(k, i, s.wordLeft + k.offsets[i] + (i - 2) * spread, s.wordTop, k.palette.ink, alpha = a)
    }
}

/** Sorbet: jelly pop, bouncing lemon pieces, sprinkles. */
private fun DrawScope.sorbet(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val pop = span(t, 60f, 680f)
    val size = springy(pop, damping = 4.2f, turns = 1.3f)
    val wobble = sin(2f * PI.toFloat() * 1.3f * pop) * exp(-4f * pop) * (if (pop > 0f && pop < 1f) 1f else 0f)
    tile(s.center, s.tile * size, p.title, scaleX = 1f + 0.10f * wobble, scaleY = 1f - 0.10f * wobble)
    for (i in 0 until 4) {
        val x = springy(span(t, 300f + i * 85f, 600f), damping = 4f, turns = 1.25f)
        piece(i, s.center, g, p.accent, alpha = x * 3f, scaleX = x, turn = (if (i % 2 == 0) 18f else -18f) * (1f - x))
    }
    // Sprinkles burst out from behind the tile and fade.
    val burst = span(t, 640f, 760f)
    if (burst > 0f && burst < 1f) {
        val colors = listOf(p.accent, Color.White, p.surface)
        for (j in 0 until 14) {
            val angle = j * (2f * PI.toFloat() / 14f) + (if (j % 2 == 0) 0.12f else -0.1f)
            val reach = s.tile * (0.58f + 0.62f * outCubic(burst) * (if (j % 3 == 0) 1.15f else 1f))
            val dir = Offset(cos(angle), sin(angle))
            val at = s.center + dir * reach
            val spin = angle + 1.2f + burst * 3f * (if (j % 2 == 0) 1f else -1f)
            val half = Offset(cos(spin), sin(spin)) * (5f * s.dp)
            drawLine(colors[j % 3], at - half, at + half, 3.5f * s.dp, StrokeCap.Round, alpha = 1f - span(t, 980f, 420f))
        }
    }
    k.letters.indices.forEach { i ->
        val x = springy(span(t, 880f + i * 60f, 640f), damping = 4.5f, turns = 1.2f)
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop - (1f - x) * 38f * s.dp, p.title,
            alpha = span(t, 880f + i * 60f, 120f), turn = -8f * (1f - x))
    }
}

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

/** Kiln: stamped down hard, an acid spark, a hard wipe. */
private fun DrawScope.kiln(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val impacts = listOf(280f) + List(4) { 490f + it * 85f }
    var shakeX = 0f
    var shakeY = 0f
    impacts.forEachIndexed { n, at ->
        val u = span(t, at, 240f)
        if (u > 0f && u < 1f) {
            val fall = (1f - u) * (1f - u) * (if (n == 0) 1f else 0.55f)
            shakeX += fall * sin(u * PI.toFloat() * 7f) * 5f * s.dp
            shakeY += fall * cos(u * PI.toFloat() * 6f) * 3f * s.dp
        }
    }
    withTransform({ translate(shakeX, shakeY) }) {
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

/** Polar: ice outlines snap in, a scan freezes them, a coral pulse, crisp type. */
private fun DrawScope.polar(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * 0.74f
    for (i in 0 until 4) {
        val x = outExpo(span(t, 100f + i * 70f, 540f))
        val off = outward(i) * ((1f - x) * 48f * s.dp)
        piece(i, s.center, g, p.ink, alpha = x * (1f - span(t, 1000f, 200f)), dx = off.x, dy = off.y, stroke = 1.4f * s.dp)
    }
    val top = s.center.y - g / 2f - 4f * s.dp
    val scan = inOutCubic(span(t, 560f, 440f))
    if (t > 1000f) for (i in 0 until 4) piece(i, s.center, g, p.ink)
    else if (scan > 0f) {
        val y = top + scan * (g + 8f * s.dp)
        clipRect(0f, 0f, size.width, y) { for (i in 0 until 4) piece(i, s.center, g, p.ink) }
        drawLine(p.ink, Offset(s.center.x - g * 0.65f, y), Offset(s.center.x + g * 0.65f, y), 1.2f * s.dp, alpha = sin(scan * PI.toFloat()))
    }
    val dot = springy(span(t, 950f, 500f), damping = 5f, turns = 1.1f)
    if (dot > 0f) drawCircle(p.accent, 5f * s.dp * dot, s.center)
    val ring = span(t, 990f, 620f)
    if (ring > 0f && ring < 1f) drawCircle(p.accent, 5f * s.dp + 30f * s.dp * outCubic(ring), s.center, alpha = 1f - ring, style = Stroke(1.5f * s.dp))
    var shown = 0f
    clipRect(0f, s.wordTop - 2f * s.dp, size.width, s.wordTop + k.height) {
        k.letters.indices.forEach { i ->
            val x = outExpo(span(t, 1000f + i * 40f, 380f))
            if (x > 0f) shown = s.wordLeft + k.offsets[i] + k.letters[i].size.width
            letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * k.height, p.ink)
        }
    }
    val cursor = span(t, 1000f, 60f) * (1f - span(t, 1640f, 120f))
    if (cursor > 0f) {
        val blink = if (t > 1300f && ((t - 1300f) / 170f).toInt() % 2 == 1) 0.2f else 1f
        drawRect(p.accent, Offset(shown + 4f * s.dp, s.wordTop + k.height * 0.18f), Size(3f * s.dp, k.height * 0.64f), alpha = cursor * blink)
    }
}

/** How lit a neon tube is [ms] after it's switched on: a couple of buzzing flickers, then steady. */
private fun flicker(ms: Float): Float = when {
    ms < 0f -> 0f
    ms < 60f -> 0f
    ms < 110f -> 1f
    ms < 170f -> 0.15f
    ms < 230f -> 1f
    ms < 260f -> 0.4f
    else -> 1f
}

/** Afterhours: neon in lilac, a lava light sweeping past. */
private fun DrawScope.afterhours(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val neon = p.title
    val g = s.tile * 0.74f
    val sweep = inOutCubic(span(t, 700f, 800f))
    if (sweep > 0f && sweep < 1f) {
        val c = Offset(lerp(-s.tile, size.width + s.tile, sweep), s.center.y)
        drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.38f), Color.Transparent), c, s.tile * 1.15f), s.tile * 1.15f, c)
    }
    val fill = outCubic(span(t, 760f, 320f))
    for (i in 0 until 4) {
        val a = flicker(t - (160f + i * 90f))
        piece(i, s.center, g, neon, alpha = 0.10f * a, stroke = 10f * s.dp)
        piece(i, s.center, g, neon, alpha = 0.22f * a, stroke = 5f * s.dp)
        piece(i, s.center, g, neon, alpha = a, stroke = 2f * s.dp)
        piece(i, s.center, g, neon, alpha = fill * 0.92f)
    }
    val glow = Shadow(neon.copy(alpha = 0.75f), Offset.Zero, 14f * s.dp)
    listOf(2, 0, 4, 1, 3).forEachIndexed { order, i ->
        val a = flicker((t - (950f + order * 70f)) / 0.6f)
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop, neon, alpha = a, glow = glow)
    }
    val bar = flicker((t - 1320f) / 0.6f)
    if (bar > 0f) drawLine(p.accent, Offset(s.wordLeft, s.wordTop + k.height + 8f * s.dp), Offset(s.wordLeft + k.width, s.wordTop + k.height + 8f * s.dp),
        2.5f * s.dp, StrokeCap.Round, alpha = bar * 0.9f)
}

/** Signal: rings pulse out, the tile and pieces lock in on the beat. */
private fun DrawScope.signal(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    for (j in 0 until 4) {
        val u = span(t, 80f + j * 230f, 900f)
        if (u > 0f && u < 1f) drawCircle(p.hero, s.tile * (0.3f + 1.1f * outCubic(u)), s.center, alpha = (1f - u) * 0.6f, style = Stroke(2f * s.dp))
    }
    val lock = outExpo(span(t, 300f, 420f))
    tile(s.center, s.tile * (0.6f + 0.4f * lock), p.hero, alpha = lock * 1.4f)
    PrismMark.clockwise.forEachIndexed { c, i ->
        val x = outExpo(span(t, 520f + c * 110f, 280f))
        piece(i, s.center, g, p.onHero, alpha = x * 1.4f, scaleX = 1.35f - 0.35f * x)
    }
    val badge = springy(span(t, 1000f, 460f), damping = 4.5f, turns = 1.2f)
    if (badge > 0f) {
        val at = Offset(s.center.x + s.tile * 0.42f, s.center.y - s.tile * 0.42f)
        drawCircle(p.background, (9f + 3f) * s.dp * badge, at)
        drawCircle(p.accent, 9f * s.dp * badge, at)
    }
    clipRect(0f, s.wordTop - 2f * s.dp, size.width, s.wordTop + k.height) {
        k.letters.indices.forEach { i ->
            val x = outExpo(span(t, 1000f + i * 35f, 440f))
            letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * k.height * 0.9f, p.ink)
        }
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

/** True once the mark and name are fully in place (tests check the last frame is still). */
internal const val INTRO_SETTLED_MS = 1700f

