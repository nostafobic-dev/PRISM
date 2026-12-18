package dev.nostafobic.qefto.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/*
 * rc22 (owner, with recordings of ColorOS's Weather and app drawer: "implement the swipe up blur effect on the upper part
 * of the screen like the video I sent you. Make the swipe up effect exactly like them"; N-290): a page scrolled up under
 * the top bar blurs and dims the higher it goes, the bar's words staying sharp over it. Measured from the recordings:
 * content is sharp until about 55 dp below the bar's lower edge, then loses its detail and fades toward the page over
 * that stretch (a quarter of its detail and under half its brightness at the bar's edge), and under the status bar it's
 * a dim blur. Only the pages blur: the field and its texture behind stay as they are, as the recordings' wallpaper does.
 *
 * How: the pages are recorded once ([GraphicsLayer]); below the zone they're drawn as they are. In the zone the sharp
 * pages and three blurred copies ([EDGE_BLURS]) are mixed by height, each height taking the two nearest (their weights add
 * up to one, so it's a true crossfade: a progressive blur), and the mix fades toward the top. A page at rest starts below the zone (the zone
 * ends where pages start); scrolled, the zone reaches [EDGE_REACH] further down, as deep as the recordings'.
 * Where there's no live blur (Android 11, low-RAM phones, blur off) the shell keeps its solid strips instead.
 */

/** How much further down the zone reaches once the page has scrolled ([scrollEdgeBlur]'s progress at 1). */
internal val EDGE_REACH = 40.dp
/**
 * The blurred copies, from soft to strong. The recordings, measured: a row 23 dp under the bar is softened but still
 * reads, one 46 dp under it is all but sharp, the bar's lower edge keeps a quarter of its detail (between the second and
 * third copy here) and the status bar is a haze (the strongest, as the chrome's glass).
 */
internal val EDGE_BLURS = listOf(2.dp, 6.dp, 14.dp, 28.dp)
/** Where the bar's lower edge sits among [EDGE_BLURS] (0 sharp, 1 the first copy …), and how the zone eases to it. */
internal const val EDGE_AT_BAR = 2.5f
internal const val EDGE_CURVE = 1.6f
/** How much of a page shows at the bar's lower edge and at the top of the screen (the recordings: about 0.4 and 0.25). */
internal const val EDGE_DIM_BAR = 0.42f
internal const val EDGE_DIM_TOP = 0.25f

/**
 * The scroll edge's blur over the pages drawn inside: [bar] is where the top bar ends, [rest] where pages start at rest
 * (both from the top of this box), [progress] how far the page has scrolled (0 at rest, 1 after its title's collapse).
 */
fun Modifier.scrollEdgeBlur(bar: Dp, rest: Dp, progress: () -> Float): Modifier = composed {
    val live = Qefto.glass.quality == GlassQuality.Backdrop && LocalView.current.isHardwareAccelerated
    if (!live) return@composed this
    val layers = ScrollEdgeLayers(
        pages = rememberGraphicsLayer(), sharp = rememberGraphicsLayer(), zone = rememberGraphicsLayer(),
        raw = EDGE_BLURS.map { rememberGraphicsLayer() }, soft = EDGE_BLURS.map { rememberGraphicsLayer() },
    )
    // A layer of its own, so the silk's slow redraws behind don't blur the pages again; only the pages changing does.
    graphicsLayer().drawWithContent {
        layers.pages.record { this@drawWithContent.drawContent() }
        val barY = bar.toPx()
        val bottom = (rest.toPx() + EDGE_REACH.toPx() * progress().coerceIn(0f, 1f)).coerceIn(barY + 1f, size.height)
        drawScrollEdge(layers, barY, bottom)
    }
}

private class ScrollEdgeLayers(val pages: GraphicsLayer, val sharp: GraphicsLayer, val zone: GraphicsLayer,
    val raw: List<GraphicsLayer>, val soft: List<GraphicsLayer>)

/** 0 at [from] or before, 1 at [to] or after, smooth in between (either way round). */
private fun ease(from: Float, to: Float, x: Float): Float {
    if (from == to) return if (x >= to) 1f else 0f
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** A top-to-bottom alpha mask over 0…[height], sampled from [alpha] (a smooth curve, drawn as many short straight steps). */
private fun mask(height: Float, alpha: (Float) -> Float): Brush {
    val steps = 24
    val stops = Array(steps + 1) { i ->
        val f = i / steps.toFloat()
        f to Color.Black.copy(alpha = alpha(f * height).coerceIn(0f, 1f))
    }
    return Brush.verticalGradient(*stops, startY = 0f, endY = height)
}

private fun DrawScope.drawScrollEdge(l: ScrollEdgeLayers, barY: Float, bottom: Float) {
    clipRect(top = bottom) { drawLayer(l.pages) }
    // How blurred each height is, 0 (sharp) … EDGE_BLURS.size (the strongest copy): 0 at the zone's lower end, rising
    // slowly then faster to EDGE_AT_BAR at the bar's edge (the recordings' curve), the strongest from a third of the way
    // down the bar up.
    val top = EDGE_BLURS.size.toFloat()
    fun level(y: Float) = if (y >= barY) EDGE_AT_BAR * Math.pow(1.0 - ((y - barY) / (bottom - barY)).coerceIn(0f, 1f), EDGE_CURVE.toDouble()).toFloat()
        else EDGE_AT_BAR + (top - EDGE_AT_BAR) * (1f - ease(barY * 0.35f, barY, y))
    // A copy's share at each height: the two nearest levels share it.
    fun share(i: Int, y: Float) = (1f - kotlin.math.abs(level(y) - i)).coerceIn(0f, 1f)
    // How much of the page shows: all of it below the zone, EDGE_DIM_BAR at the bar's edge, EDGE_DIM_TOP at the top.
    fun shown(y: Float) = if (y >= barY) EDGE_DIM_BAR + (1f - EDGE_DIM_BAR) * ease(barY, bottom, y)
        else EDGE_DIM_TOP + (EDGE_DIM_BAR - EDGE_DIM_TOP) * ease(0f, barY, y)
    val zoneSize = IntSize(ceil(size.width).toInt(), ceil(bottom).toInt())

    l.sharp.compositingStrategy = CompositingStrategy.Offscreen
    l.sharp.record(zoneSize) {
        drawLayer(l.pages)
        drawRect(mask(bottom) { share(0, it) }, blendMode = BlendMode.DstIn)
    }
    val step = 1.dp.toPx()
    EDGE_BLURS.forEachIndexed { i, radius ->
        val r = radius.toPx()
        val raw = l.raw[i]
        // Each copy is blurred only over the heights it's used at (the strong ones near the top, the soft ones below the
        // bar), taking in a little more each side so its edges blur with real neighbours.
        var from = bottom; var to = 0f
        var y = 0f
        while (y <= bottom) { if (share(i + 1, y) > 0f) { from = minOf(from, y); to = maxOf(to, y) }; y += step }
        val out = l.soft[i]
        if (from > to) { out.record(IntSize(1, 1)) {}; return@forEachIndexed }
        val start = (from - 2f * r - step).coerceAtLeast(0f).toInt()
        val end = ceil(to + 2f * r + step).toInt().coerceAtMost(ceil(size.height).toInt())
        raw.renderEffect = BlurEffect(r, r, TileMode.Decal)
        raw.topLeft = androidx.compose.ui.unit.IntOffset(0, start)
        raw.record(IntSize(zoneSize.width, (end - start).coerceAtLeast(1))) { translate(top = -start.toFloat()) { drawLayer(l.pages) } }
        out.compositingStrategy = CompositingStrategy.Offscreen
        // Added, not laid over: the shares make one whole at every height.
        out.blendMode = BlendMode.Plus
        out.record(zoneSize) {
            drawLayer(raw)
            drawRect(mask(bottom) { share(i + 1, it) }, blendMode = BlendMode.DstIn)
        }
    }
    l.zone.compositingStrategy = CompositingStrategy.Offscreen
    l.zone.record(zoneSize) {
        drawLayer(l.sharp)
        l.soft.forEach { drawLayer(it) }
        drawRect(mask(bottom) { shown(it) }, blendMode = BlendMode.DstIn)
    }
    drawLayer(l.zone)
}
