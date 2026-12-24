package dev.nostafobic.qefto.design

import androidx.compose.runtime.key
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
 *
 * 2.1.0-rc17 (the checkup's C1, N-366): that's four blurs drawn again on every frame of a scroll. At Balanced it's one
 * ([OneEdgeBlur]) mixed with the sharp pages by the same rule, fading as before; High keeps all four ([FullEdgeBlur]).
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

/** The copies an edge is mixed from ([blurs], soft to strong) and where among them its deepest height sits ([deepest]). */
internal class EdgeSteps(val blurs: List<Dp>, val deepest: Float)
/** N-366: the scroll edge's copies at High and at Balanced; one between the two that show under the bar. */
internal val FullEdgeBlur = EdgeSteps(EDGE_BLURS, EDGE_AT_BAR)
internal val OneEdgeBlur = EdgeSteps(listOf(20.dp), 1f)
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
    val steps = if (LocalEffects.current.edgeSteps) FullEdgeBlur else OneEdgeBlur
    val layers = key(steps) {
        ScrollEdgeLayers(
            pages = rememberGraphicsLayer(), sharp = rememberGraphicsLayer(), zone = rememberGraphicsLayer(),
            raw = steps.blurs.map { rememberGraphicsLayer() }, soft = steps.blurs.map { rememberGraphicsLayer() },
        )
    }
    // A layer of its own, so the silk's slow redraws behind don't blur the pages again; only the pages changing does.
    graphicsLayer().drawWithContent {
        layers.pages.record { this@drawWithContent.drawContent() }
        val barY = bar.toPx()
        val bottom = (rest.toPx() + EDGE_REACH.toPx() * progress().coerceIn(0f, 1f)).coerceIn(barY + 1f, size.height)
        drawScrollEdge(layers, steps, barY, bottom)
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

private fun DrawScope.drawScrollEdge(l: ScrollEdgeLayers, steps: EdgeSteps, barY: Float, bottom: Float) {
    clipRect(top = bottom) { drawLayer(l.pages) }
    // How blurred each height is, 0 (sharp) … the number of copies (the strongest one): 0 at the zone's lower end, rising
    // slowly then faster to EdgeSteps.deepest at the bar's edge (the recordings' curve), the strongest from a third of the
    // way down the bar up.
    val top = steps.blurs.size.toFloat()
    val atBar = steps.deepest
    fun level(y: Float) = if (y >= barY) atBar * Math.pow(1.0 - ((y - barY) / (bottom - barY)).coerceIn(0f, 1f), EDGE_CURVE.toDouble()).toFloat()
        else atBar + (top - atBar) * (1f - ease(barY * 0.35f, barY, y))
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
    steps.blurs.forEachIndexed { i, radius ->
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

/*
 * 2.1.0 rc3 list, part 4 (owner's item 4, recording 12-30-30: "the cards are cut off under the You title by a hard
 * edge"; N-336): wherever content scrolls inside a box of its own (every pop-up, the player's page under the picture,
 * the hub's and jobs' windows, lists inside pop-ups), it goes soft at the box's top and bottom as the page does under
 * the top bar: it loses its detail and fades out toward the edge, through the same blurred copies ([EDGE_BLURS]), and
 * is gone at the edge itself, so nothing is cut by a line. An edge shows only while there's more beyond it, as deep
 * as what's hidden there (up to [SOFT_EDGE]), so a list at rest at its top has a sharp top and a soft bottom. Where
 * there's no live blur, the fade alone.
 */

/** How deep a soft edge reaches into its box, at most (part 4), and at most this share of the box's height. */
internal val SOFT_EDGE = 32.dp
internal const val SOFT_EDGE_SHARE = 0.22f
/** Part 4: how blurred a soft edge is at the edge itself (0 sharp, 1 the first of [EDGE_BLURS] …), and its curve. */
internal const val SOFT_AT_EDGE = 3f
/** N-366: a soft edge's copies at High (all but the strongest of [EDGE_BLURS]) and at Balanced (one). */
internal val FullSoftBlur = EdgeSteps(EDGE_BLURS.dropLast(1), SOFT_AT_EDGE)
internal val OneSoftBlur = EdgeSteps(listOf(6.dp), 1f)

/** Part 4: soft top and bottom edges for a box scrolled by [state] (put it before `verticalScroll`). */
fun Modifier.softEdges(state: androidx.compose.foundation.ScrollState, reach: Dp = SOFT_EDGE): Modifier =
    softEdges({ state.value.toFloat() }, { if (state.maxValue == Int.MAX_VALUE) 0f else (state.maxValue - state.value).toFloat() }, reach)

/** Part 4: soft top and bottom edges for a lazy list scrolled by [state]. */
fun Modifier.softEdges(state: androidx.compose.foundation.lazy.LazyListState, reach: Dp = SOFT_EDGE): Modifier =
    softEdges({ state.hiddenAbove() }, { state.hiddenBelow() }, reach)

/** Part 4: soft top and bottom edges for a lazy grid scrolled by [state] (2.1.1). */
fun Modifier.softEdges(state: androidx.compose.foundation.lazy.grid.LazyGridState, reach: Dp = SOFT_EDGE): Modifier = softEdges(
    { if (state.firstVisibleItemIndex > 0) Float.MAX_VALUE else state.firstVisibleItemScrollOffset.toFloat() },
    {
        val info = state.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        when {
            last == null -> 0f
            last.index < info.totalItemsCount - 1 -> Float.MAX_VALUE
            else -> (last.offset.y + last.size.height - info.viewportEndOffset).toFloat().coerceAtLeast(0f)
        }
    }, reach)

/** How much of a lazy list lies above its box, in px (more than any edge needs once its first item is gone). */
internal fun androidx.compose.foundation.lazy.LazyListState.hiddenAbove(): Float {
    val info = layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return 0f
    if (first.index > 0) return Float.MAX_VALUE
    return (info.viewportStartOffset - first.offset).toFloat().coerceAtLeast(0f)
}

/** How much of a lazy list lies below its box, in px. */
internal fun androidx.compose.foundation.lazy.LazyListState.hiddenBelow(): Float {
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return 0f
    if (last.index < info.totalItemsCount - 1) return Float.MAX_VALUE
    return (last.offset + last.size - info.viewportEndOffset).toFloat().coerceAtLeast(0f)
}

/**
 * Part 4: soft edges for a box whose content goes on [above] and [below] it (px hidden there, read while drawing). Each
 * edge is as deep as what's hidden beyond it, up to [reach].
 */
fun Modifier.softEdges(above: () -> Float, below: () -> Float, reach: Dp = SOFT_EDGE): Modifier = composed {
    val live = Qefto.glass.quality == GlassQuality.Backdrop && LocalView.current.isHardwareAccelerated
    val pages = rememberGraphicsLayer()
    val faded = rememberGraphicsLayer()
    val steps = if (LocalEffects.current.edgeSteps) FullSoftBlur else OneSoftBlur
    val edges = if (!live) null else key(steps) {
        List(2) {
            SoftEdgeLayers(sharp = rememberGraphicsLayer(), zone = rememberGraphicsLayer(),
                raw = steps.blurs.map { rememberGraphicsLayer() }, soft = steps.blurs.map { rememberGraphicsLayer() })
        }
    }
    drawWithContent {
        val most = minOf(reach.toPx(), size.height * SOFT_EDGE_SHARE)
        val top = above().coerceIn(0f, most)
        val bottom = below().coerceIn(0f, most)
        if (top < 0.5f && bottom < 0.5f) { drawContent(); return@drawWithContent }
        pages.record { this@drawWithContent.drawContent() }
        if (edges == null) {
            // No live blur: the fade alone.
            faded.compositingStrategy = CompositingStrategy.Offscreen
            faded.record {
                drawLayer(pages)
                drawRect(fadeMask(top, bottom, size.height), blendMode = BlendMode.DstIn)
            }
            drawLayer(faded)
            return@drawWithContent
        }
        clipRect(top = top, bottom = size.height - bottom) { drawLayer(pages) }
        if (top >= 0.5f) drawSoftEdge(pages, edges[0], steps, from = 0f, to = top, edge = 0f)
        if (bottom >= 0.5f) drawSoftEdge(pages, edges[1], steps, from = size.height - bottom, to = size.height, edge = size.height)
    }
}

private class SoftEdgeLayers(val sharp: GraphicsLayer, val zone: GraphicsLayer, val raw: List<GraphicsLayer>, val soft: List<GraphicsLayer>)

/** Without live blur: none of the content at an edge, all of it past the zones ([top] and [bottom] deep), smooth between. */
private fun fadeMask(top: Float, bottom: Float, height: Float): Brush {
    val steps = 12
    val stops = ArrayList<Pair<Float, Color>>()
    fun stop(y: Float, alpha: Float) { stops += (y / height).coerceIn(0f, 1f) to Color.Black.copy(alpha = alpha) }
    if (top > 0f) for (i in 0..steps) { val y = top * i / steps; stop(y, ease(0f, top, y)) } else stop(0f, 1f)
    if (bottom > 0f) for (i in 0..steps) { val y = height - bottom + bottom * i / steps; stop(y, ease(height, height - bottom, y)) } else stop(height, 1f)
    return Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = height)
}

/**
 * One soft edge: the band [from]…[to] of [pages], whose edge is at [edge] (its top or its bottom), drawn as the sharp
 * content and blurred copies mixed by how near the edge each height is, faded out toward the edge.
 */
private fun DrawScope.drawSoftEdge(pages: GraphicsLayer, l: SoftEdgeLayers, steps: EdgeSteps, from: Float, to: Float, edge: Float) {
    val depth = to - from
    val band = IntSize(ceil(size.width).toInt(), ceil(depth).toInt().coerceAtLeast(1))
    // 0 at the zone's inner end, 1 at the edge (in the band's own heights, 0 at its top).
    fun near(y: Float) = (if (edge <= from) 1f - y / depth else y / depth).coerceIn(0f, 1f)
    fun level(y: Float) = steps.deepest * Math.pow(near(y).toDouble(), EDGE_CURVE.toDouble()).toFloat()
    fun share(i: Int, y: Float) = (1f - kotlin.math.abs(level(y) - i)).coerceIn(0f, 1f)
    fun shown(y: Float) = ease(1f, 0f, near(y))

    l.sharp.compositingStrategy = CompositingStrategy.Offscreen
    l.sharp.record(band) {
        translate(top = -from) { drawLayer(pages) }
        drawRect(mask(depth) { share(0, it) }, blendMode = BlendMode.DstIn)
    }
    l.raw.forEachIndexed { i, raw ->
        val r = steps.blurs[i].toPx()
        // Blurred over the band and a little beyond on the inner side, so its edge there blurs with real neighbours.
        val start = (if (edge <= from) from else from - 2f * r).coerceAtLeast(0f)
        val end = (if (edge <= from) to + 2f * r else to).coerceAtMost(size.height)
        raw.renderEffect = BlurEffect(r, r, TileMode.Decal)
        raw.topLeft = androidx.compose.ui.unit.IntOffset(0, (start - from).toInt())
        raw.record(IntSize(band.width, ceil(end - start).toInt().coerceAtLeast(1))) { translate(top = -start) { drawLayer(pages) } }
        val out = l.soft[i]
        out.compositingStrategy = CompositingStrategy.Offscreen
        out.blendMode = BlendMode.Plus
        out.record(band) {
            drawLayer(raw)
            drawRect(mask(depth) { share(i + 1, it) }, blendMode = BlendMode.DstIn)
        }
    }
    l.zone.compositingStrategy = CompositingStrategy.Offscreen
    l.zone.record(band) {
        drawLayer(l.sharp)
        l.soft.forEach { drawLayer(it) }
        drawRect(mask(depth) { shown(it) }, blendMode = BlendMode.DstIn)
    }
    translate(top = from) { drawLayer(l.zone) }
}
