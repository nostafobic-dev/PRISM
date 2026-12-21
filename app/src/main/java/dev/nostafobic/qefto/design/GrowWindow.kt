package dev.nostafobic.qefto.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * 2.0.1 part 2 (owner, items 3 and 4: a top-bar mark "grows in place into a compact window", and a job's pop-up
 * "shrinks into the top icon"): small cards that come out of a mark and go back into it. Both are drawn in a layer
 * that covers the app (the frame's root Box, above the top bar), in root coordinates; [anchorBounds] notes where a mark
 * is. Their moves are read in the layer's placement, so nothing recomposes while they run.
 */

/** Notes this element's place in root coordinates, for [GrowWindow] and [PopCard]. */
fun Modifier.anchorBounds(found: (Rect) -> Unit): Modifier = onGloballyPositioned { c -> if (c.isAttached) found(c.boundsInRoot()) }

/** How far the window's words wait before showing (as a share of its growth), so they never squeeze. */
private const val WORDS_FROM = 0.45f
private val EDGE = 12.dp

/**
 * A compact window that opens out of [anchor] (a mark's bounds, from [anchorBounds]): it starts at the mark's size and
 * place and grows to its own, its top end staying on the mark's top end (moved in when the screen's edge is near); the
 * words fade in once it's mostly open. Closing runs it back into the mark. A tap outside it or Back closes it.
 */
@Composable
fun GrowWindow(open: Boolean, anchor: Rect?, onDismiss: () -> Unit, label: String, modifier: Modifier = Modifier, width: Dp = 340.dp,
    content: @Composable ColumnScope.() -> Unit) {
    val reduced = rememberReducedMotion()
    val grow = remember { Animatable(0f) }
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(open) {
        when {
            reduced -> grow.snapTo(if (open) 1f else 0f)
            open -> grow.animateTo(1f, fineSpring(dampingRatio = 0.86f, stiffness = 420f))
            else -> grow.animateTo(0f, tween(200, easing = FastOutLinearInEasing))
        }
    }
    val present by remember { derivedStateOf { grow.value > 0f } }
    if (!(open || present) || anchor == null) return
    BackHandler(open) { dismiss() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(QeftoRadius.card)
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        // The shade: light, so the page stays in sight; a tap on it closes the window.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = grow.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.18f))
            .pointerInput(open) { detectTapGestures { if (open) dismiss() } })
        Layout(content = {
            Column(
                modifier.glassShadow(shape, NOTICE_SHADOW, NOTICE_SHADOW_DROP, NOTICE_SHADOW_INK).glass(shape, solid = true)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = label }
                    .padding(QeftoSpace.l),
                verticalArrangement = Arrangement.spacedBy(QeftoSpace.m),
            ) {
                // Scrolls when the screen is short (a phone on its side), with soft edges (2.1.0 part 4, item 4).
                val scroll = rememberScrollState()
                // 2.1.0 rc3 list part 7: the window is a card: on a light one, the card's colours.
                Column(Modifier.graphicsLayer { alpha = ((grow.value - WORDS_FROM) / (1f - WORDS_FROM)).coerceIn(0f, 1f) }
                    .softEdges(scroll).verticalScroll(scroll),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) { OnCard { content() } }
            }
        }) { measurables, constraints ->
            val edge = EDGE.roundToPx()
            val w = minOf(width.roundToPx(), constraints.maxWidth - edge * 2).coerceAtLeast(0)
            val a = anchor.translate(-origin)
            val top = a.top.roundToInt().coerceIn(edge, (constraints.maxHeight - edge).coerceAtLeast(edge))
            val card = measurables.first().measure(Constraints(minWidth = w, maxWidth = w, maxHeight = (constraints.maxHeight - top - edge).coerceAtLeast(0)))
            val x = (a.right.roundToInt() - w).coerceIn(edge, (constraints.maxWidth - w - edge).coerceAtLeast(edge))
            layout(constraints.maxWidth, constraints.maxHeight) {
                card.placeWithLayer(x, top) {
                    val t = grow.value
                    val h = card.height.toFloat().coerceAtLeast(1f)
                    val sx0 = (a.width / w.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                    val sy0 = (a.height / h).coerceIn(0.05f, 1f)
                    // The point that stays put while it grows, so the card starts exactly on the mark.
                    val ox = if (w - a.width > 1f) ((a.left - x) / (w - a.width)).coerceIn(0f, 1f) else 1f
                    val oy = if (h - a.height > 1f) ((a.top - top) / (h - a.height)).coerceIn(0f, 1f) else 0f
                    transformOrigin = TransformOrigin(ox, oy)
                    scaleX = sx0 + (1f - sx0) * t
                    scaleY = sy0 + (1f - sy0) * t
                    // At the mark's size the card's corners aren't the mark's: it comes in over the first part.
                    alpha = (t / 0.25f).coerceIn(0f, 1f)
                }
            }
        }
    }
}

/**
 * A pop-up card in the middle of the screen (shade behind it) that comes in with a small grow, and leaves either into
 * [into] (a mark's bounds: it shrinks and flies into it, "Hide") or where it is ([into] null: it fades). [onOutside]
 * runs for a tap on the shade, and for Back.
 */
@Composable
fun PopCard(visible: Boolean, into: Rect?, onOutside: () -> Unit, label: String, modifier: Modifier = Modifier, width: Dp = 300.dp,
    content: @Composable ColumnScope.() -> Unit) {
    val reduced = rememberReducedMotion()
    val shown = remember { Animatable(0f) }
    val away = remember { Animatable(0f) }
    val outside by rememberUpdatedState(onOutside)
    val target by rememberUpdatedState(into)
    LaunchedEffect(visible) {
        if (visible) {
            away.snapTo(0f)
            // N-351 (the owner: no bounce on notifications): it grows in and stops (its spring was 0.72-damped, past full size).
            if (reduced) shown.snapTo(1f) else shown.animateTo(1f, fineSpring(dampingRatio = 1f, stiffness = 420f))
        } else if (reduced) { shown.snapTo(0f) }
        else if (target != null) { away.animateTo(1f, tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing)); shown.snapTo(0f); away.snapTo(0f) }
        else shown.animateTo(0f, tween(180, easing = FastOutLinearInEasing))
    }
    val present by remember { derivedStateOf { shown.value > 0f } }
    if (!(visible || present)) return
    BackHandler(visible) { outside() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shape = RoundedCornerShape(QeftoRadius.card)
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (shown.value * (1f - away.value)).coerceIn(0f, 1f) }
            .background(Color.Black.copy(alpha = 0.28f)).pointerInput(visible) { detectTapGestures { if (visible) outside() } })
        Layout(content = {
            Column(
                modifier.glassShadow(shape, NOTICE_SHADOW, NOTICE_SHADOW_DROP, NOTICE_SHADOW_INK).glass(shape, solid = true)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = label }
                    .padding(QeftoSpace.l),
                verticalArrangement = Arrangement.spacedBy(QeftoSpace.m),
            ) { OnCard { content() } }
        }) { measurables, constraints ->
            val edge = EDGE.roundToPx()
            val w = minOf(width.roundToPx(), constraints.maxWidth - edge * 2).coerceAtLeast(0)
            val card = measurables.first().measure(Constraints(minWidth = w, maxWidth = w, maxHeight = (constraints.maxHeight - edge * 2).coerceAtLeast(0)))
            val x = (constraints.maxWidth - w) / 2
            val y = (constraints.maxHeight - card.height) / 2
            layout(constraints.maxWidth, constraints.maxHeight) {
                card.placeWithLayer(x, y) {
                    val s = shown.value
                    val t = away.value
                    val mark = target?.translate(-origin)
                    var scale = 0.9f + 0.1f * s
                    if (mark != null && t > 0f) {
                        // Into the mark: its centre goes to the mark's centre as it shrinks to about the mark's size.
                        val end = (mark.width / w.coerceAtLeast(1)).coerceIn(0.05f, 1f)
                        scale *= 1f + (end - 1f) * t
                        translationX = (mark.center.x - (x + w / 2f)) * t
                        translationY = (mark.center.y - (y + card.height / 2f)) * t
                    }
                    scaleX = scale; scaleY = scale
                    alpha = (s * (1f - ((t - 0.6f) / 0.4f).coerceIn(0f, 1f))).coerceIn(0f, 1f)
                }
            }
        }
    }
}
