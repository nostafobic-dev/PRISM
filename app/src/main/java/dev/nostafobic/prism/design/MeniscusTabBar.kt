package dev.nostafobic.prism.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The Meniscus tab bar (beta70, an option in You → Style; the owner described it with a tab bar video): a dark
 * floating bar whose top edge dips around a raised ball. The ball rolls to the chosen tab on the motion style's
 * spring, showing each tab's icon as it passes (with a light tick), the chosen tab's name under it, and a soft glow
 * beneath. Tap a tab, or drag the ball along the bar and let go over one.
 */
@Composable
fun MeniscusTabBar(tabs: List<GlassTab>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    if (tabs.isEmpty()) return
    val p = Prism.palette
    val motion = LocalMotionStyle.current
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    val fly = LocalFlyFx.current
    val density = LocalDensity.current
    // A dark bar: the theme's hero colour where it's dark (Sorbet's cherry, Crema's espresso…), else near-black.
    val bar = if (p.hero.luminance() < 0.3f) p.hero else Color(0xFF141518)
    val ink = if (p.hero.luminance() < 0.3f) p.onHero else Color.White
    val ball = p.accent
    val onBall = p.onAccent
    BoxWithConstraints(modifier.fillMaxWidth().height(BarHeight + Rise).selectableGroup()) {
        val width = with(density) { maxWidth.toPx() }
        // beta76 (owner: the end tabs looked broken): the first and last tab sit far enough from the bar's rounded ends
        // that the dip under the ball never runs into them; the tabs between are spread evenly.
        val gap = with(density) { BarHeight.toPx() / 2f + BallSize.toPx() / 2f * 1.45f * 1.15f }
        val spacing = if (tabs.size > 1) (width - gap * 2) / (tabs.size - 1) else 0f
        val slot = if (tabs.size > 1) spacing else width
        fun centre(i: Int) = if (tabs.size > 1) gap + spacing * i else width / 2f
        val index = tabs.indexOfFirst { it.key == selected }.coerceAtLeast(0)
        val x = remember { Animatable(centre(index)) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(index, width) { x.animateTo(centre(index), if (reduced) snap() else motion.tab()) }
        // The tab under the ball, as it rolls or is dragged: a tick each time it changes.
        fun nearest(at: Float) = if (tabs.size > 1) ((at - gap) / spacing).roundToInt().coerceIn(0, tabs.lastIndex) else 0
        LaunchedEffect(Unit) {
            var last = -1
            snapshotFlow { nearest(x.value) }.collect { n -> if (last >= 0 && n != last) PrismHaptics.tick(view); last = n }
        }
        val ballR = with(density) { BallSize.toPx() } / 2f
        val top = with(density) { Rise.toPx() }
        val barH = with(density) { BarHeight.toPx() }
        val latestSelected = androidx.compose.runtime.rememberUpdatedState(selected)
        val latestSelect = androidx.compose.runtime.rememberUpdatedState(onSelect)
        // beta76 (owner's crash log): the drag outlives a change of side, so it reads the tabs and the chosen one as
        // they are now, never the list it started with.
        val latestTabs = androidx.compose.runtime.rememberUpdatedState(tabs)
        val latestIndex = androidx.compose.runtime.rememberUpdatedState(index)
        // Dragging anywhere on the bar moves the ball (the tabs' taps still choose; a drag cancels the tap it began on).
        Box(Modifier.fillMaxSize().pointerInput(tabs.size, width) {
            detectHorizontalDragGestures(
                onDragStart = { scope.launch { x.stop() } },
                onDragEnd = {
                    val now = latestTabs.value
                    val n = nearest(x.value).coerceIn(0, now.lastIndex)
                    scope.launch { x.animateTo(centre(n), if (reduced) snap() else motion.tab()) }
                    if (now[n].key != latestSelected.value) { PrismHaptics.select(view); latestSelect.value(now[n].key) }
                },
                onDragCancel = { scope.launch { x.animateTo(centre(latestIndex.value), motion.tab()) } },
            ) { change, dx -> change.consume(); scope.launch { x.snapTo((x.value + dx).coerceIn(centre(0), centre(latestTabs.value.lastIndex))) } }
        }) {
        Canvas(Modifier.fillMaxSize()) {
            val bx = x.value
            // The glow under the bar, where the ball is.
            drawCircle(Brush.radialGradient(listOf(ball.copy(alpha = 0.32f), Color.Transparent), Offset(bx, top + barH), ballR * 3.2f),
                ballR * 3.2f, Offset(bx, top + barH))
            drawPath(meniscus(width, top, barH, bx, ballR), bar)
        }
        // The other tabs: quiet icons (the one under the ball fades out as the ball covers it), each a tap target.
        tabs.forEachIndexed { i, tab ->
            val source = remember { MutableInteractionSource() }
            val active = i == index
            Box(
                Modifier.offset { IntOffset((centre(i) - slot / 2f).roundToInt(), top.roundToInt()) }
                    .size(with(density) { slot.toDp() }, BarHeight)
                    .semantics { contentDescription = if (tab.badge > 0) "${tab.label}, ${tab.badge} active" else tab.label }
                    .flyTarget(fly, "tab:${tab.key}")
                    .selectable(selected = active, onClick = { if (!active) PrismHaptics.select(view); onSelect(tab.key) },
                        role = Role.Tab, interactionSource = source, indication = null),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.graphicsLayer { alpha = (abs(x.value - centre(i)) / (slot * 0.6f)).coerceIn(0f, 1f) * 0.62f }) {
                    PrismIcon(tab.icon, null, size = 22.dp, tint = ink)
                }
                if (tab.badge > 0) Box(Modifier.align(Alignment.Center).offset(x = 11.dp, y = (-10).dp).size(8.dp).clip(CircleShape).background(p.blue))
            }
        }
        // The ball: the icon of the tab it's over, and that tab's name beneath it.
        val shownIcon = tabs[nearest(x.value)]
        Box(
            Modifier.offset { IntOffset((x.value - ballR).roundToInt(), (top - ballR + with(density) { 1.dp.toPx() }).roundToInt()) }
                .size(BallSize).shadow(10.dp, CircleShape, ambientColor = ball, spotColor = ball).clip(CircleShape).background(ball),
            contentAlignment = Alignment.Center,
        ) {
            // beta76 (owner's crash log): the fading icon carries its own drawable. It used to look its key up in the tabs,
            // which crashed when the side changed while the old side's icon was still fading out.
            androidx.compose.animation.Crossfade(shownIcon.key to shownIcon.icon, animationSpec = androidx.compose.animation.core.tween(140), label = "Ball icon") { (_, icon) ->
                PrismIcon(icon, null, size = 24.dp, tint = onBall)
            }
        }
        Box(Modifier.offset { IntOffset((x.value - slot / 2f).roundToInt(), (top + barH - with(density) { 22.dp.toPx() }).roundToInt()) }
            .size(with(density) { slot.toDp() }, 18.dp), contentAlignment = Alignment.Center) {
            PrismText(shownIcon.label, style = Prism.type.caption.copy(fontSize = 11.sp), color = ink, maxLines = 1)
        }
        }
    }
}

private val BarHeight = 64.dp
private val BallSize = 50.dp
/** How far the ball stands above the bar. */
private val Rise = 26.dp

/**
 * The bar's outline: a pill whose top edge dips smoothly around the ball at [bx] (a bell-shaped curve, so the edge
 * flows into the dip with no corner), deep enough to cradle the ball's lower half.
 *
 * beta76 (owner: the end tabs looked broken): the dip used to be held away from the rounded ends, so over the first and
 * last tab it sat beside the ball and left a lump of bar next to it. Now the dip always sits under the ball, and near
 * an end the top edge is whichever is lower, the dip or the rounded end, blended so the two meet without a crease.
 */
internal fun meniscus(width: Float, top: Float, height: Float, bx: Float, ballR: Float): Path {
    val radius = height / 2f
    val edge = meniscusEdge(width, height, bx, ballR)
    return Path().apply {
        moveTo(0f, top + edge(0f))
        var x = 0f
        val step = 2f
        while (x < width) { x = (x + step).coerceAtMost(width); lineTo(x, top + edge(x)) }
        lineTo(width, top + radius)
        arcTo(Rect(width - radius * 2, top + height - radius * 2, width, top + height), 0f, 90f, false)
        arcTo(Rect(0f, top + height - radius * 2, radius * 2, top + height), 90f, 90f, false)
        close()
    }
}

/** How far below the bar's top its edge is at each x: 0 on the flat top, the dip under the ball, the rounded ends. */
internal fun meniscusEdge(width: Float, height: Float, bx: Float, ballR: Float): (Float) -> Float {
    val radius = height / 2f
    // A little wider and deeper than the ball, so a thin gap of page shows all round it.
    val depth = ballR * 1.28f
    val spread = ballR * 1.45f
    val blend = radius * 0.35f
    fun end(x: Float): Float {
        val d = when { x < radius -> radius - x; x > width - radius -> x - (width - radius); else -> return 0f }.coerceAtMost(radius)
        return radius - kotlin.math.sqrt(radius * radius - d * d)
    }
    fun dip(x: Float): Float { val u = (x - bx) / spread; return depth * exp(-u * u) }
    // The lower of the two (y grows downward), rounded only where they cross with both well below the top, so the flat
    // top stays exactly where it was.
    return { x ->
        val a = end(x); val b = dip(x)
        val t = (kotlin.math.min(a, b) / blend).coerceIn(0f, 1f)
        val k = blend * t * t * (3f - 2f * t)
        if (k < 0.01f) kotlin.math.max(a, b)
        else {
            val h = (0.5f + 0.5f * (a - b) / k).coerceIn(0f, 1f)
            b + (a - b) * h + k * h * (1f - h)
        }
    }
}
