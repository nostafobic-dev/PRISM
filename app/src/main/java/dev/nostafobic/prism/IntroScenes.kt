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
 *
 * rc19 (N-287): Kiln, Voltage, Modena, Grove and Fizz retired (their openings are in removed_features/themes-rc19/);
 * the seven night themes, each ending on its app icon:
 *  Obsidian    ripples spread over black glass, the smoked tile forms, molten gold rises through the mark.
 *  Velvet      two deep drapes part, the plum tile glows up behind them, champagne pieces float up.
 *  Tide        water rises in the tile with a rolling wave, the cyan mark bobs up on it, caustic rings drift.
 *  Aurora      stars come out, ribbons of light sweep over the sky, the mint mark lights piece by piece.
 *  Indigo      a saffron cloth unfolds in three panels, shibori rings bloom, the indigo mark, stitches under the name.
 *  Cognac      a cherry seal drops and spreads into the tile, the cream mark is pressed in, a warm gleam.
 *  Slate       cleft layers slide in and stack, a yellow sign flips over them, the mark is cut out, a rule under the name.
 */

/** Which opening plays, with the size and spacing of its name. */
internal enum class IntroStyle(val wordSize: TextUnit, val tracking: TextUnit) {
    Light(30.sp, 0.45.sp), Dark(30.sp, 0.45.sp),
    Crema(36.sp, 0.sp), Linen(46.sp, 6.sp), Matcha(40.sp, 0.4.sp),
    Zest(44.sp, (-0.6).sp), Murano(40.sp, 2.sp), Pitlane(52.sp, 0.5.sp), Gallery(48.sp, 1.sp),
    Obsidian(34.sp, 6.sp), Velvet(50.sp, 0.sp), Tide(42.sp, 1.sp), Aurora(40.sp, 3.sp), Indigo(46.sp, 1.sp),
    Cognac(44.sp, 0.5.sp), Slate(44.sp, 2.sp);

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
        IntroStyle.Zest -> zest(k, s, t)
        IntroStyle.Murano -> murano(k, s, t)
        IntroStyle.Pitlane -> pitlane(k, s, t)
        IntroStyle.Gallery -> gallery(k, s, t)
        IntroStyle.Obsidian -> obsidian(k, s, t)
        IntroStyle.Velvet -> velvet(k, s, t)
        IntroStyle.Tide -> tide(k, s, t)
        IntroStyle.Aurora -> aurora(k, s, t)
        IntroStyle.Indigo -> indigo(k, s, t)
        IntroStyle.Cognac -> cognac(k, s, t)
        IntroStyle.Slate -> slate(k, s, t)
    }
}

// ---- Timing curves -------------------------------------------------------------------------------------------------

private fun span(t: Float, start: Float, length: Float) = ((t - start) / length).coerceIn(0f, 1f)

/**
 * rc25 (N-296): the clock for a motion that never ends by itself (Aurora's sway and twinkling stars): it slows from
 * 500 ms before [IntroTimeline.STILL] and stops there, so every opening is a still picture when the app is composed.
 */
internal fun easedToStill(t: Float): Float {
    val from = IntroTimeline.STILL - 500f
    if (t <= from) return t
    val x = (t - from).coerceAtMost(500f)
    return from + x - x * x / 1_000f
}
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
    // rc25 (N-296): a little closer together and quicker, so the last bubble is gone by 1.7 s (it rose until 1.87 s,
    // through the moment the app is composed behind the opening).
    for (j in 0 until 8) {
        val u = span(t, 560f + j * 55f, 760f)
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
        // rc25 (N-296): every name has landed by 1.7 s, before the app is composed (Matcha's was 1.84 s).
        val x = outCubic(span(t, 960f + i * 45f, 560f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 12f * s.dp, p.title, alpha = x)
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
        val x = outCubic(span(t, 960f + i * 50f, 540f)) // rc25: lands by 1.7 s (was 1.74)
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
        val x = outCubic(span(t, 960f + i * 50f, 540f)) // rc25: lands by 1.7 s (was 1.74)
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 10f * s.dp, p.ink, alpha = x)
    }
}


// ---- rc19 (N-287): the seven night themes, each ending on its app icon (tools/logo/icons.py) -----------------------

/** Obsidian: ripples spread over black glass, the smoked tile forms, molten gold rises through the mark, the name closes in. */
private fun DrawScope.obsidian(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    for (j in 0 until 3) {
        val u = span(t, 40f + j * 160f, 900f)
        if (u <= 0f || u >= 1f) continue
        tile(s.center, s.tile * (0.3f + 1.4f * outCubic(u)), p.accent, alpha = 0.35f * (1f - u), stroke = 1.2f * s.dp)
    }
    val form = outCubic(span(t, 200f, 620f))
    tile(s.center, s.tile * (0.86f + 0.14f * form), p.surface, alpha = form)
    // The gold rises from the bottom of the tile, a glowing edge on its surface.
    val fill = inOutCubic(span(t, 620f, 640f))
    if (fill > 0f) {
        val level = s.center.y + s.tile / 2f - fill * s.tile
        clipRect(0f, level, size.width, size.height) { for (i in 0 until 4) piece(i, s.center, g, p.accent) }
        if (fill < 1f) clipPath(tilePath(s.center, s.tile)) {
            val glow = 12f * s.dp
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, p.accent.copy(alpha = 0.32f), Color.Transparent), level - glow, level + glow),
                Offset(s.center.x - s.tile / 2f, level - glow), Size(s.tile, glow * 2f))
        }
    }
    sheen(s.center, s.tile, span(t, 1180f, 520f), p.ink, 0.22f)
    val close = outCubic(span(t, 960f, 720f))
    val middle = (k.letters.size - 1) / 2f
    k.letters.indices.forEach { i ->
        letter(k, i, s.wordLeft + k.offsets[i] + (i - middle) * (1f - close) * 14f * s.dp, s.wordTop, p.title, alpha = close)
    }
}

/** Velvet: two deep drapes part, the plum tile glows up behind them, champagne pieces float up, the name drifts in. */
private fun DrawScope.velvet(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val rise = outCubic(span(t, 300f, 800f))
    tile(s.center, s.tile * (0.92f + 0.08f * rise), p.surface, alpha = rise)
    for (i in 0 until 4) {
        val x = outCubic(span(t, 620f + i * 90f, 640f))
        piece(i, s.center, g, p.accent, alpha = x, dy = (1f - x) * 14f * s.dp)
    }
    sheen(s.center, s.tile, span(t, 1150f, 560f), p.accent, 0.2f)
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 940f + i * 55f, 540f)) // rc25: lands by 1.7 s (was 1.9)
        letter(k, i, s.wordLeft + k.offsets[i] + (1f - x) * 12f * s.dp, s.wordTop, p.title, alpha = x)
    }
    // The drapes, over everything until they've drawn back: soft vertical folds, darker where they meet.
    val open = inOutCubic(span(t, 80f, 900f))
    if (open < 1f) {
        val half = size.width / 2f
        val folds = 5
        val w = half / folds
        for (side in 0 until 2) {
            val from = if (side == 0) -half * open else half + half * open
            for (f in 0 until folds) {
                val x = from + f * w
                drawRect(Brush.horizontalGradient(listOf(p.background, p.surface, p.well, p.surface, p.background), x, x + w), Offset(x, 0f), Size(w + 1f, size.height))
            }
            val seam = if (side == 0) from + half else from
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f), Color.Transparent), seam - 18f * s.dp, seam + 18f * s.dp),
                Offset(seam - 18f * s.dp, 0f), Size(36f * s.dp, size.height))
        }
    }
}

/** Tide: water rises in the tile with a rolling wave, the cyan mark bobs up on it, light ripples, the name floats up. */
private fun DrawScope.tide(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val left = s.center.x - s.tile / 2f
    val top = s.center.y - s.tile / 2f
    tile(s.center, s.tile, p.accent, alpha = 0.5f * span(t, 40f, 200f) * (1f - span(t, 900f, 300f)), stroke = 1.5f * s.dp)
    val level = outCubic(span(t, 180f, 900f))
    if (level > 0f) {
        if (t > 1250f) tile(s.center, s.tile, p.surface)
        else {
            val amp = 7f * s.dp * (1f - level)
            val line = top + s.tile - level * (s.tile + amp * 2f) + amp
            val wave = Path().apply {
                moveTo(left, top + s.tile + 2f)
                for (n in 0..24) lineTo(left + s.tile * n / 24f, line + amp * sin(n / 24f * 2f * PI.toFloat() * 1.2f + t * 0.011f))
                lineTo(left + s.tile, top + s.tile + 2f)
                close()
            }
            clipPath(tilePath(s.center, s.tile)) { clipPath(wave) { drawRect(p.surface) } }
        }
    }
    for (i in 0 until 4) {
        val x = springy(span(t, 640f + i * 80f, 700f), damping = 4.2f, turns = 1.3f)
        piece(i, s.center, g, p.accent, alpha = span(t, 640f + i * 80f, 160f), dy = (1f - x) * 18f * s.dp)
    }
    // Caustic rings drift across the water and are gone as it settles.
    val glint = span(t, 700f, 900f)
    if (glint > 0f && glint < 1f) clipPath(tilePath(s.center, s.tile)) {
        for (j in 0 until 5) {
            val cx = left + s.tile * ((j * 0.23f + glint * 0.6f) % 1f)
            val cy = top + s.tile * (0.2f + 0.15f * j + 0.05f * sin(glint * 6f + j))
            drawCircle(p.accent, s.tile * 0.07f, Offset(cx, cy), alpha = 0.2f * sin(glint * PI.toFloat()), style = Stroke(1.2f * s.dp))
        }
    }
    k.letters.indices.forEach { i ->
        val x = springy(span(t, 940f + i * 50f, 560f), damping = 4.6f, turns = 1.1f) // rc25: lands by 1.7 s (was 1.84)
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 16f * s.dp, p.title, alpha = span(t, 940f + i * 50f, 200f))
    }
}

/** Aurora: stars come out, ribbons of light sweep over the sky, the tile glows up and the mint mark lights piece by piece. */
private fun DrawScope.aurora(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val still = easedToStill(t)
    for (j in 0 until 28) {
        val at = Offset(size.width * ((j * 37) % 100) / 100f, size.height * ((j * 61 + 13) % 100) / 100f)
        val a = span(t, 30f + (j % 7) * 60f, 300f) * (0.35f + 0.3f * sin(still * 0.006f + j))
        drawCircle(p.ink, (0.8f + (j % 3) * 0.5f) * s.dp, at, alpha = a)
    }
    // Three ribbons of rays above the mark, sweeping in from the left and settling faint.
    for (r in 0 until 3) {
        val u = span(t, 100f + r * 150f, 900f)
        if (u <= 0f) continue
        val reach = size.width * outCubic(u)
        val strength = 0.5f - 0.32f * span(t, 1100f, 500f)
        val base = s.center.y - s.tile * (1.45f - r * 0.22f)
        val ray = s.tile * (0.42f - r * 0.08f)
        val tint = if (r == 1) p.ink else p.accent
        for (n in 0..48) {
            val x = size.width * n / 48f
            if (x > reach) break
            val y = base + s.tile * 0.16f * sin(n / 48f * 2f * PI.toFloat() * 1.4f + r * 1.7f + still * 0.0025f)
            drawLine(Brush.verticalGradient(listOf(Color.Transparent, tint.copy(alpha = strength), Color.Transparent), y - ray / 2f, y + ray / 2f),
                Offset(x, y - ray / 2f), Offset(x, y + ray / 2f), size.width / 48f * 0.7f)
        }
    }
    val glow = outCubic(span(t, 500f, 700f))
    if (glow > 0f) drawCircle(Brush.radialGradient(listOf(p.accent.copy(alpha = 0.26f * glow), Color.Transparent), s.center, s.tile * 1.1f),
        s.tile * 1.1f, s.center)
    tile(s.center, s.tile, p.surface, alpha = glow)
    for (i in 0 until 4) {
        val x = outExpo(span(t, 760f + i * 110f, 420f))
        piece(i, s.center, g, p.accent, alpha = x)
        val flash = span(t, 760f + i * 110f, 500f)
        if (flash > 0f && flash < 1f) piece(i, s.center, g, p.accent, alpha = 0.4f * (1f - flash), scaleX = 1f + 0.18f * flash)
    }
    val shade = Shadow(p.accent.copy(alpha = 0.55f), Offset.Zero, 14f * s.dp)
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 960f + i * 50f, 540f)) // rc25: lands by 1.7 s (was 1.8)
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 8f * s.dp, p.title, alpha = x, glow = shade)
    }
}

/** Indigo: a saffron cloth unfolds in three panels, indigo dye blooms in shibori rings and leaves the mark, stitches run under the name. */
private fun DrawScope.indigo(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val left = s.center.x - s.tile / 2f
    val top = s.center.y - s.tile / 2f
    val third = s.tile / 3f
    if (t > 760f) tile(s.center, s.tile, p.accent)
    else clipPath(tilePath(s.center, s.tile)) {
        for (c in 0 until 3) {
            val x = outCubic(span(t, 80f + c * 160f, 360f))
            if (x <= 0f) continue
            val w = third * x + 1f
            drawRect(p.accent, Offset(left + c * third, top), Size(w, s.tile))
            drawRect(Color.Black, Offset(left + c * third + w - 3f * s.dp, top), Size(3f * s.dp, s.tile), alpha = 0.18f * (1f - x))
        }
    }
    val bloom = span(t, 640f, 700f)
    if (bloom > 0f && bloom < 1f) clipPath(tilePath(s.center, s.tile)) {
        for (r in 0 until 4) {
            drawCircle(p.background, s.tile * (0.1f + 0.75f * outCubic(bloom)) * (1f - r * 0.18f), s.center,
                alpha = 0.24f * (1f - bloom), style = Stroke(3f * s.dp))
        }
    }
    for (i in 0 until 4) {
        val x = outCubic(span(t, 720f + i * 70f, 520f))
        piece(i, s.center, g, p.background, alpha = x, scaleX = 0.9f + 0.1f * x)
    }
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 960f + i * 55f, 480f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 10f * s.dp, p.title, alpha = x)
    }
    val run = outCubic(span(t, 1180f, 480f))
    if (run > 0f) {
        val y = s.wordTop + k.height + 8f * s.dp
        val stitch = 6f * s.dp
        val end = s.wordLeft + k.width * run
        var x = s.wordLeft
        while (x < end) {
            drawLine(p.accent, Offset(x, y), Offset(minOf(x + stitch, end), y), 2f * s.dp, StrokeCap.Round)
            x += stitch + 4f * s.dp
        }
    }
}

/** Cognac: a cherry seal drops and spreads into the tile, the cream mark is pressed into it, a warm gleam runs over it. */
private fun DrawScope.cognac(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val spread = outCubic(span(t, 360f, 520f))
    if (spread <= 0f) {
        val drop = inCubic(span(t, 60f, 300f))
        if (drop > 0f) drawCircle(p.accent, s.tile * 0.18f, Offset(s.center.x, lerp(s.center.y - s.tile * 1.3f, s.center.y, drop)))
    } else {
        tile(s.center, s.tile * (0.36f + 0.64f * spread), p.accent, round = lerp(0.5f, PrismMark.CORNER, spread))
        val ring = span(t, 360f, 420f)
        if (ring < 1f) tile(s.center, s.tile * (0.4f + 0.8f * ring), p.accent, alpha = 0.4f * (1f - ring), round = 0.5f, stroke = 2f * s.dp)
    }
    for (i in 0 until 4) {
        val x = outCubic(span(t, 760f + i * 60f, 380f))
        if (x <= 0f) continue
        piece(i, s.center, g, Color.Black, alpha = 0.25f * x, dx = 1.5f * s.dp, dy = 1.5f * s.dp, scaleX = 1.12f - 0.12f * x)
        piece(i, s.center, g, p.ink, alpha = x, scaleX = 1.12f - 0.12f * x)
    }
    sheen(s.center, s.tile, span(t, 1150f, 560f), p.ink, 0.26f)
    k.letters.indices.forEach { i ->
        val x = outCubic(span(t, 980f + i * 55f, 520f))
        letter(k, i, s.wordLeft + k.offsets[i], s.wordTop + (1f - x) * 12f * s.dp, p.title, alpha = x)
    }
}

/** Slate: cleft layers of slate slide in and stack, a yellow sign flips over them, the mark is cut out, the name is set crisply. */
private fun DrawScope.slate(k: IntroKit, s: Stage, t: Float) {
    val p = k.palette
    val g = s.tile * PrismMark.GLYPH
    val left = s.center.x - s.tile / 2f
    val top = s.center.y - s.tile / 2f
    val layer = s.tile / 4f
    val flip = inOutCubic(span(t, 620f, 320f))
    if (flip < 1f) for (l in 0 until 4) {
        val x = outExpo(span(t, 60f + l * 90f, 420f))
        if (x <= 0f) continue
        val from = if (l % 2 == 0) -size.width else size.width
        drawRoundRect(if (l % 2 == 0) p.well else p.line, Offset(left + from * (1f - x), top + l * layer), Size(s.tile, layer - 2f * s.dp),
            CornerRadius(2f * s.dp))
    }
    if (flip > 0f) tile(s.center, s.tile, p.accent, scaleY = flip)
    for (i in 0 until 4) {
        val x = outExpo(span(t, 900f + i * 40f, 260f))
        piece(i, s.center, g, p.background, alpha = span(t, 900f + i * 40f, 80f), scaleX = 1.25f - 0.25f * x)
    }
    // Each letter appears at once, left to right, like a sign being set.
    k.letters.indices.forEach { i -> letter(k, i, s.wordLeft + k.offsets[i], s.wordTop, p.title, alpha = span(t, 1020f + i * 60f, 60f)) }
    val rule = outExpo(span(t, 1320f, 380f))
    if (rule > 0f) drawRect(p.accent, Offset(s.wordLeft, s.wordTop + k.height + 6f * s.dp), Size(k.width * rule, 4f * s.dp))
}
