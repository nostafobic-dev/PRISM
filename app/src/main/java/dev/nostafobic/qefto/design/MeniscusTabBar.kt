package dev.nostafobic.qefto.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipPath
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
 *
 * beta78 (owner: "add a water drop effect, and the icon you're switching to will pop up … in current mode it just fades
 * out"; chose "drop and ripple"): the ball pulls out of its dip as a drop, stretched with a tail behind it, and lands in
 * the new dip with a splash: the dip sinks and wobbles, a ripple runs out along the bar's edge, a ring spreads, the
 * ball squashes and settles, and the tab's icon pops in and lights up. With reduced motion it just moves.
 *
 * beta89 (owner, from the bucket list: the ball "should take the theme's own colour"): each tab had a colour of its
 * own from the theme's palette; beta94 (owner): every tab the theme's accent, as on the Glass tab bar ([meniscusColours]).
 */
@Composable
fun MeniscusTabBar(tabs: List<GlassTab>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    if (tabs.isEmpty()) return
    val p = Qefto.palette
    val motion = LocalMotionStyle.current
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    val fly = LocalFlyFx.current
    val density = LocalDensity.current
    // A dark bar: the theme's hero colour where it's dark (Zest's charcoal, Crema's espresso…), else near-black.
    val bar = if (p.hero.luminance() < 0.3f) p.hero else Color(0xFF141518)
    val ink = if (p.hero.luminance() < 0.3f) p.onHero else Color.White
    val colours = remember(p, bar) { meniscusColours(p, bar) }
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
        /** The ball's colour at [at]: the two nearest tabs' colours, blended by how far between them it is (read while drawing). */
        fun colourAt(at: Float): Color {
            if (tabs.size < 2) return colours[0]
            val f = ((at - gap) / spacing).coerceIn(0f, tabs.lastIndex.toFloat())
            val i = f.toInt().coerceAtMost(tabs.lastIndex - 1)
            return androidx.compose.ui.graphics.lerp(colours[i % colours.size], colours[(i + 1) % colours.size], f - i)
        }
        val scope = rememberCoroutineScope()
        val drop = remember { Drop() }
        // A finger that stops while dragging: the drop rounds up again.
        LaunchedEffect(Unit) {
            snapshotFlow { drop.lastDragAt }.collectLatest { at ->
                if (at == 0L) return@collectLatest
                kotlinx.coroutines.delay(60)
                androidx.compose.animation.core.animate(drop.dragSpeed, 0f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 300f)) { v, _ -> drop.dragSpeed = v }
            }
        }
        LaunchedEffect(index, width) {
            val moved = drop.lastIndex != index
            drop.lastIndex = index
            drop.from = x.value; drop.to = centre(index)
            x.animateTo(centre(index), if (reduced) snap() else motion.tab())
            if (moved && !reduced) drop.land(x.value)
        }
        // The tab under the ball, as it rolls or is dragged: a tick each time it changes.
        fun nearest(at: Float) = if (tabs.size > 1) ((at - gap) / spacing).roundToInt().coerceIn(0, tabs.lastIndex) else 0
        LaunchedEffect(Unit) {
            var last = -1
            snapshotFlow { nearest(x.value) }.collect { n -> if (last >= 0 && n != last) QeftoHaptics.tick(view); last = n }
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
                onDragStart = { scope.launch { x.stop() }; drop.dragSpeed = 0f; drop.lastDragAt = 0L },
                onDragEnd = {
                    val now = latestTabs.value
                    val n = nearest(x.value).coerceIn(0, now.lastIndex)
                    drop.dragSpeed = 0f
                    drop.from = x.value; drop.to = centre(n)
                    // Let go over the tab already chosen: it still lands, with its splash.
                    if (now[n].key == latestSelected.value) scope.launch {
                        x.animateTo(centre(n), if (reduced) snap() else motion.tab())
                        if (!reduced) drop.land(x.value)
                    } else scope.launch { x.animateTo(centre(n), if (reduced) snap() else motion.tab()) }
                    if (now[n].key != latestSelected.value) { QeftoHaptics.select(view); latestSelect.value(now[n].key) }
                },
                onDragCancel = { drop.dragSpeed = 0f; scope.launch { x.animateTo(centre(latestIndex.value), motion.tab()) } },
            ) { change, dx ->
                change.consume()
                drop.dragged(dx, change.uptimeMillis)
                scope.launch { x.snapTo((x.value + dx).coerceIn(centre(0), centre(latestTabs.value.lastIndex))) }
            }
        }) {
        // rc7 (owner): the dark bar is solid again (rc5 frosted it). rc11 (owner: "increase this blur effect in tab bar
        // too"): frosted again, the chrome's blur under a dark wash thick enough that the white icons always read.
        val frost = rememberFrost(blur = CHROME_BLUR, saturation = CHROME_VIVID)
        val (rimTop, rimBottom) = chromeRim(p.copy(dark = true))
        Canvas(Modifier.fillMaxSize().frostPin(frost)) {
            val bx = x.value
            val t = drop.land.value
            val ball = colourAt(bx)
            // The glow under the bar, where the ball is.
            drawCircle(Brush.radialGradient(listOf(ball.copy(alpha = 0.32f), Color.Transparent), Offset(bx, top + barH), ballR * 3.2f),
                ballR * 3.2f, Offset(bx, top + barH))
            val shape = meniscus(width, top, barH, bx, ballR, depthScale = 1f + 0.12f * splash(t), ripple = ripple(drop.landAt, t, width, barH, ballR))
            if (frost != null) {
                drawFrost(frost, shape, bar.copy(alpha = MENISCUS_WASH))
                clipPath(shape) {
                    drawPath(shape, Brush.verticalGradient(listOf(rimTop, rimBottom), top, top + barH),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(CHROME_RIM.toPx() * 2f))
                }
            } else drawPath(shape, bar)
            if (reduced) return@Canvas
            // The drop's tail, behind the ball as it goes. beta79 (owner: "it lags and jitters"): it grows out of the ball from
            // nothing and back into it, with no step where it appears or vanishes.
            val stretch = drop.stretch(bx, slot)
            if (stretch > 0.001f) drawPath(dropTail(bx, top + with(density) { 1.dp.toPx() }, ballR, stretch, drop.heading), ball)
        }
        // The other tabs: quiet icons (the one under the ball fades out as the ball covers it), each a tap target.
        tabs.forEachIndexed { i, tab ->
            val source = remember { MutableInteractionSource() }
            val active = i == index
            Box(
                Modifier.offset { IntOffset((centre(i) - slot / 2f).roundToInt(), top.roundToInt()) }
                    .size(with(density) { slot.toDp() }, BarHeight)
                    .semantics { contentDescription = tab.spoken }
                    .flyTarget(fly, "tab:${tab.key}")
                    // 2.0.1 part 5b: a tip can point at a tab (TipKit.kt); a spotlight cuts out the tab's slot as a pill
                    // (the owner's rc5 list, item 3).
                    .tipAnchor("tab:${tab.key}", androidx.compose.foundation.shape.RoundedCornerShape(50))
                    .selectable(selected = active, onClick = { if (!active) QeftoHaptics.select(view) else QeftoHaptics.tap(view); onSelect(tab.key) },
                        role = Role.Tab, interactionSource = source, indication = null),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.graphicsLayer { alpha = (abs(x.value - centre(i)) / (slot * 0.6f)).coerceIn(0f, 1f) * 0.62f }) {
                    QeftoIcon(tab.icon, null, size = 22.dp, tint = ink)
                }
                // rc8: red while something new is running or waiting there (TabDots).
                if (tab.badge > 0 || tab.dot) Box(Modifier.align(Alignment.Center).offset(x = 11.dp, y = (-10).dp).size(8.dp).clip(CircleShape)
                    .background(if (tab.dot) QeftoColors.Critical else p.blue))
            }
        }
        // The ball: the icon of the tab it's over, and that tab's name beneath it. beta79: read through derivedStateOf, so
        // the bar recomposes only when that tab changes, not on every frame of the ball's move.
        val shownIndex by remember(tabs.size, width) { androidx.compose.runtime.derivedStateOf { nearest(x.value) } }
        val shownIcon = tabs[shownIndex.coerceIn(0, tabs.lastIndex)]
        Box(
            Modifier.offset { IntOffset((x.value - ballR).roundToInt(), (top - ballR + with(density) { 1.dp.toPx() }).roundToInt()) }
                .graphicsLayer {
                    // Stretched along the way it goes; squashed as it lands, then settling.
                    val stretch = if (reduced) 0f else drop.stretch(x.value, slot)
                    val bump = splash(drop.land.value)
                    scaleX = (1f + 0.14f * stretch) * (1f + 0.06f * bump)
                    scaleY = (1f - 0.08f * stretch) * (1f - 0.07f * bump)
                }
                .size(BallSize)
                .graphicsLayer {
                    val c = colourAt(x.value)
                    shadowElevation = 10.dp.toPx(); shape = CircleShape; clip = true
                    ambientShadowColor = c; spotShadowColor = c
                }
                .drawBehind { drawRect(colourAt(x.value)) },
            contentAlignment = Alignment.Center,
        ) {
            // beta76 (owner's crash log): the changing icon carries its own drawable. It used to look its key up in the tabs,
            // which crashed when the side changed while the old side's icon was still going.
            // beta78 (owner): each tab's icon pops in (from small, past its size, settling) instead of fading.
            val shownColour = colours[shownIndex.coerceIn(0, tabs.lastIndex) % colours.size]
            val onBall = if (shownIndex % colours.size == 0) p.onAccent else meniscusInk(shownColour)
            androidx.compose.animation.AnimatedContent(Triple(shownIcon.key, shownIcon.icon, onBall), transitionSpec = {
                if (reduced) androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(90)) togetherWith
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
                // beta98: the pop takes the Motion style's spring.
                else (androidx.compose.animation.scaleIn(motion.pop(), initialScale = 0.3f) +
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(80))) togetherWith
                    (androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(100), targetScale = 0.5f) +
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100)))
            }, contentAlignment = Alignment.Center, label = "Ball icon") { (_, icon, onBall) ->
                // As it lands the icon grows a little more and settles with the ball. 2.1.0 part 4 (N8): filled, as the
                // selected tab's icon is (with a Phosphor style); the quiet tabs keep their lines.
                QeftoIcon(icon, null, size = 24.dp, tint = onBall, filled = true,
                    modifier = Modifier.graphicsLayer { val pop = 1f + 0.1f * splash(drop.land.value).coerceAtLeast(0f); scaleX = pop; scaleY = pop })
            }
            // The landing lights it up for a moment.
            Box(Modifier.matchParentSize().graphicsLayer { val t = drop.land.value; alpha = if (t >= 1f) 0f else 0.3f * (t * 6f).coerceAtMost(1f) * (1f - t) * (1f - t) }
                .background(Color.White, CircleShape))
        }
        Box(Modifier.offset { IntOffset((x.value - slot / 2f).roundToInt(), (top + barH - with(density) { 22.dp.toPx() }).roundToInt()) }
            .size(with(density) { slot.toDp() }, 18.dp), contentAlignment = Alignment.Center) {
            QeftoText(shownIcon.label, style = Qefto.type.caption.copy(fontSize = 11.sp), color = ink, maxLines = 1)
        }
        }
    }
}

/**
 * beta89: the ball's colour on each tab, from the theme's own palette: the accent first, then its blue, violet, green,
 * orange, rose and title colours where they stand out on the [bar] and differ from the ones already taken (themes
 * repeat colours across those roles); a theme left with fewer than three also uses its page colour.
 * Tab i takes colour i, starting over after the last.
 *
 * beta94 (owner: "the meniscus tab buttons show a different colour (each tab button)… make them all same colour. Use
 * the theme's colour which is used for other buttons (like glass tab bar)"): one colour, the theme's accent, on every
 * tab, as the Glass tab bar's.
 */
@Suppress("UNUSED_PARAMETER")
internal fun meniscusColours(p: QeftoPalette, bar: Color): List<Color> = listOf(p.accent)

/** What reads on a ball of colour [c]: near-black or white, whichever stands out more. */
internal fun meniscusInk(c: Color): Color =
    if (contrast(c, Color(0xFF111111)) >= contrast(c, Color.White)) Color(0xFF111111) else Color.White

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
    return kotlin.math.max(x, y) / kotlin.math.min(x, y)
}

/** rc11: how much of the dark bar's colour lies over the blur behind it (dark enough for white icons over a light page). */
internal const val MENISCUS_WASH = 0.74f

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
internal fun meniscus(width: Float, top: Float, height: Float, bx: Float, ballR: Float, depthScale: Float = 1f,
    ripple: ((Float) -> Float)? = null): Path {
    val radius = height / 2f
    val edge = meniscusEdge(width, height, bx, ballR, depthScale)
    fun y(x: Float) = top + edge(x) - (ripple?.invoke(x) ?: 0f)
    return Path().apply {
        moveTo(0f, y(0f))
        var x = 0f
        val step = 2f
        while (x < width) { x = (x + step).coerceAtMost(width); lineTo(x, y(x)) }
        lineTo(width, top + radius)
        arcTo(Rect(width - radius * 2, top + height - radius * 2, width, top + height), 0f, 90f, false)
        arcTo(Rect(0f, top + height - radius * 2, radius * 2, top + height), 90f, 90f, false)
        close()
    }
}

/** How far below the bar's top its edge is at each x: 0 on the flat top, the dip under the ball, the rounded ends. */
internal fun meniscusEdge(width: Float, height: Float, bx: Float, ballR: Float, depthScale: Float = 1f): (Float) -> Float {
    val radius = height / 2f
    // A little wider and deeper than the ball, so a thin gap of page shows all round it.
    val depth = ballR * 1.28f * depthScale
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

/**
 * The ball's water-drop motion (beta78). [from]/[to]: the trip it's on, so it stretches most half-way; [dragSpeed]: a
 * finger's speed while dragging it; [land]: 0 → 1 over a landing's splash, at [landAt].
 */
@androidx.compose.runtime.Stable
private class Drop {
    var lastIndex = -1
    var from = 0f
    var to = 0f
    var dragSpeed by androidx.compose.runtime.mutableFloatStateOf(0f)
    var lastDragAt by androidx.compose.runtime.mutableLongStateOf(0L)
    var landAt = 0f
    val land = Animatable(1f)

    /** Which way it's going: +1 right, -1 left. */
    val heading get() = if (dragSpeed != 0f) kotlin.math.sign(dragSpeed) else if (to >= from) 1f else -1f

    /** How stretched the drop is, 0 to 1: half-way along a trip (more on longer ones), or by how fast a finger drags it. */
    fun stretch(at: Float, slot: Float): Float {
        val span = abs(to - from)
        // beta79: a smooth bell over the trip (zero, with zero slope, at both ends), so the drop forms and rounds up again
        // without a twitch, and is round the moment it arrives.
        val along = if (span < 1f) 1f else ((at - from) / (to - from)).coerceIn(0f, 1f)
        val bell = kotlin.math.sin(Math.PI.toFloat() * along).let { it * it }
        val trip = if (span < 1f) 0f else bell * (span / slot).coerceAtMost(1.6f) / 1.6f
        val finger = (abs(dragSpeed) / 1.6f).coerceIn(0f, 1f)
        return kotlin.math.max(trip, finger)
    }

    /** A finger moved it [dx] px at [time] ms. */
    fun dragged(dx: Float, time: Long) {
        val dt = if (lastDragAt == 0L) 16L else (time - lastDragAt).coerceAtLeast(1L)
        lastDragAt = time
        dragSpeed = dragSpeed * 0.5f + (dx / dt) * 0.5f
    }

    suspend fun land(at: Float) {
        landAt = at
        land.snapTo(0f)
        land.animateTo(1f, androidx.compose.animation.core.tween(LAND_MS, easing = androidx.compose.animation.core.LinearEasing))
    }
}

/** A landing's bounce over its splash, 0 → 1: down first, then back up past rest and settling (0 when done). */
private fun splash(t: Float): Float = if (t >= 1f) 0f else kotlin.math.sin(t * Math.PI.toFloat() * 2.5f) * (1f - t) * (1f - t)

/**
 * The ripple a landing sends along the bar's top edge: two crests running out from [at], lower as they go. Returns how
 * far the edge rises at each x (0 once it's over).
 */
private fun ripple(at: Float, t: Float, width: Float, barH: Float, ballR: Float): ((Float) -> Float)? {
    if (t >= 1f) return null
    val reach = ballR * 1.7f + t * width * 0.32f
    // It rises over the first part of the splash instead of appearing at full height (beta79: no jump).
    val height = barH * 0.05f * (t * 5f).coerceAtMost(1f) * (1f - t) * (1f - t)
    val wide = ballR * 0.55f
    return { x -> val d = (abs(x - at) - reach) / wide; height * exp(-d * d) }
}

/** The drop's tail behind the ball at ([bx], [cy]): a taper back from the ball, longer the more it's stretched. */
private fun dropTail(bx: Float, cy: Float, r: Float, stretch: Float, heading: Float): Path {
    val back = -heading
    val length = r * 1.2f * stretch
    val tip = bx + back * (r + length)
    return Path().apply {
        moveTo(bx, cy - r * 0.86f)
        cubicTo(bx + back * r * 0.9f, cy - r * 0.8f, bx + back * (r + length * 0.55f), cy - r * 0.32f, tip, cy)
        cubicTo(bx + back * (r + length * 0.55f), cy + r * 0.32f, bx + back * r * 0.9f, cy + r * 0.8f, bx, cy + r * 0.86f)
        close()
    }
}

/** How long a landing's splash lasts (beta79: shorter and calmer than beta78's 780 ms). */
private const val LAND_MS = 520
