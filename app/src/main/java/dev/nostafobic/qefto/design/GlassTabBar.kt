package dev.nostafobic.qefto.design

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.launch
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow

/**
 * One entry in a [GlassTabBar]. [dot] (rc8): something new is running or waiting there (TabDots), shown in red; a
 * [badge] count turns red with it.
 */
data class GlassTab(val key: String, val label: String, @param:DrawableRes val icon: Int, val badge: Int = 0, val dot: Boolean = false) {
    /** What a screen reader says for this tab. */
    val spoken: String get() = label + (if (badge > 0) ", $badge active" else "") + (if (dot) ", something new" else "")
}

/**
 * Floating tab bar (beta08, N-37): a white pill on the page; the active tab grows into a solid pill with its icon and
 * label on a spring, the others are quiet icons. Selection ticks the phone.
 *
 * beta78 (owner: "swipe to switch isn't implemented in the glass tab bar … It works fine in meniscus tab bar"): drag
 * along the bar and the tab under the finger lights up (a tick as each one passes); let go to choose it. The solid
 * pill is one shape that travels between tabs, its leading edge first and its trailing edge after, so it stretches
 * like a drop and settles; the chosen tab's icon pops.
 *
 * beta84 (owner's reference recording: "make a tab bar's selection bar zoom in effect … just implement a zoom effect
 * while swiping"): while a finger drags along the bar, the pill grows past the bar's edges (taller and a little wider)
 * and the tab in it grows with it; letting go, it shrinks back into the bar on the chosen tab. The bar's glass is drawn
 * in its own layer so the grown pill isn't cut off at the bar's edge.
 */
@Composable
fun GlassTabBar(
    tabs: List<GlassTab>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pill = RoundedCornerShape(50)
    val view = LocalView.current
    val fly = LocalFlyFx.current
    val motion = LocalMotionStyle.current
    val reduced = rememberReducedMotion()
    // The tab a dragging finger is over, shown as chosen until it lets go.
    var hover by remember { mutableStateOf<String?>(null) }
    // beta84: how far the pill has grown for a drag (0 at rest, 1 while dragging), read only while drawing.
    var dragging by remember { mutableStateOf(false) }
    // beta98 (owner: "the tab bar doesn't follow how qefto moves styles … when user tap to switch tabs, make sure they
    // follow the moving effects"): the zoom and the pill's travel take the Motion style's springs (N-354: none overshoots).
    val zoom = androidx.compose.animation.core.animateFloatAsState(if (dragging && !reduced) 1f else 0f,
        spring(dampingRatio = motion.tabDamping, stiffness = motion.tabStiffness), label = "Tab zoom")
    val shown = hover?.takeIf { h -> tabs.any { it.key == h } } ?: selected
    val latestShown = rememberUpdatedState(shown)
    val latestSelected = rememberUpdatedState(selected)
    val latestSelect = rememberUpdatedState(onSelect)
    val latestTabs = rememberUpdatedState(tabs)
    // Where the row and each tab are laid out, to place the pill and find the tab under a finger.
    val places = remember { HashMap<String, LayoutCoordinates>() }
    val row = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val edges = remember { PillEdges() }
    edges.style = motion
    fun bounds(key: String): androidx.compose.ui.geometry.Rect? {
        val r = row[0] ?: return null
        val c = places[key] ?: return null
        if (!r.isAttached || !c.isAttached) return null
        return r.localBoundingBoxOf(c, clipBounds = false)
    }
    fun aim() { bounds(latestShown.value)?.let { b -> edges.aimL = b.left; edges.aimR = b.right } }
    LaunchedEffect(shown) { aim() }
    // The pill follows its aim without recomposing the bar. The aim moves every frame while a tab grows, so the edges
    // are stepped each frame toward wherever it is now (restarting a spring every frame would barely move them).
    LaunchedEffect(reduced) {
        androidx.compose.runtime.snapshotFlow { edges.aimL to edges.aimR }.collect {
            if (reduced || edges.left.isNaN()) edges.snap() else if (!edges.moving) launch { edges.glide() }
        }
    }
    fun keyAt(x: Float): String? = latestTabs.value.minByOrNull { t ->
        val b = bounds(t.key) ?: return@minByOrNull Float.MAX_VALUE
        if (x in b.left..b.right) 0f else kotlin.math.min(kotlin.math.abs(x - b.left), kotlin.math.abs(x - b.right))
    }?.key
    val accent = QeftoColors.Accent
    val night = Qefto.palette.dark
    BoxWithConstraints(modifier.height(68.dp)) {
        // The checkup's E20: five tabs on a narrow phone with larger text left "Bro…" of the chosen tab's name. The tabs
        // stand closer until the longest name fits; a name that still doesn't is left out, never cut.
        val words = Qefto.type.label.copy(fontSize = 15.sp)
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val bar = maxWidth
        val names = remember(tabs.map { it.label }, words, density) {
            tabs.associate { it.label to with(density) { measurer.measure(it.label, words, maxLines = 1).size.width.toDp() } }
        }
        val longest = names.values.maxOrNull() ?: 0.dp
        val fit = TabFits.firstOrNull { it.forName(bar, tabs.size) >= longest } ?: TabFits.last()
        val nameRoom = fit.forName(bar, tabs.size)
        // The bar's glass, on its own: glass() clips to the bar, and the pill must be free to grow past it. rc7 (owner:
        // frosted glass "isn't a good idea", only the notification keeps it): the bar was solid again. rc11 (owner:
        // "increase this blur effect in tab bar too"): frosted, the page blurred through the theme's colour.
        Box(Modifier.matchParentSize()
            // rc11.1 (owner's shot: a box inside the glass): a shadow outside the bar only, as the bar is see-through.
            .glassShadow(pill, 18.dp, 6.dp, Color(0x2E000000))
            .chromeGlass(pill))
        // 2.1.0 rc3 list part 7 (N-339): the bar is the card's colour, so its icons and words take the card's colours.
        // The bold pill has no edge (the owner's rc5 list, item 4).
        OnCard {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .onPlaced { row[0] = it; aim() }
                .drawBehind {
                    val l = edges.left; val r = edges.right
                    if (!l.isNaN() && r > l) {
                        // beta84: grown for a drag, 10 dp wider and 13 dp taller on each side at full zoom, past the bar's
                        // edges, with a soft shadow under it that comes with the lift.
                        val z = zoom.value
                        val growX = 10.dp.toPx() * z
                        val growY = 13.dp.toPx() * z
                        val height = size.height + 2 * growY
                        if (z > 0.01f) drawRoundRect(Color.Black.copy(alpha = 0.16f * z.coerceAtMost(1f)), Offset(l - growX, -growY + 4.dp.toPx() * z),
                            Size(r - l + 2 * growX, height), CornerRadius(height / 2f))
                        drawRoundRect(accent, Offset(l - growX, -growY), Size(r - l + 2 * growX, height), CornerRadius(height / 2f))
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { at -> hover = keyAt(at.x); dragging = true },
                        onDragEnd = {
                            val chosen = hover
                            hover = null
                            dragging = false
                            if (chosen != null && chosen != latestSelected.value) { QeftoHaptics.select(view); latestSelect.value(chosen) }
                        },
                        onDragCancel = { hover = null; dragging = false },
                    ) { change, _ ->
                        change.consume()
                        val over = keyAt(change.position.x)
                        if (over != null && over != hover) { QeftoHaptics.tick(view); hover = over }
                    }
                }
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                val source = remember { MutableInteractionSource() }
                val active = tab.key == shown
                // rc25 (owner: "I can still notice some stuttering while switching tabs/sides"; N-297): measured, this
                // colour was the one thing recomposing the app on every frame of a tab change and a side turn (about ten
                // frames of the bar); it's now read only where the icon and the label are drawn.
                // The calmer night (N-361): the quiet tabs in the secondary words on the solid bar.
                val tint = animateColorAsState(if (active) QeftoColors.OnAccent else if (night) QeftoColors.Silver else QeftoColors.Muted, label = "Tab tint")
                Row(
                    Modifier
                        // beta94 (owner: "while swiping the tab bar in glass mode, the icons got smaller… the setting button
                        // got too small"): the quiet tabs are measured first at their full size; the lit one takes what's
                        // left, its label cut short with "…" if it must be, so an icon is never squeezed.
                        .then(if (active) Modifier.weight(1f, fill = false) else Modifier)
                        .fillMaxHeight()
                        // rc25 (owner: "when I swipe to switch tabs, some buttons got smaller and curved … the broadcast
                        // tab logo in hub"; N-298): on two quick changes the tab left a moment ago is still wide, and the
                        // new lit one, given what was left, squeezed its icon and its pill clipped it round. A tab is never
                        // narrower than its icon and padding (for a moment it reaches over its neighbour instead), and
                        // inside it the label is what gives way.
                        .requiredWidthIn(min = TabIcon + (if (active) fit.lit else fit.quiet) * 2)
                        // 2.0.1 part 5b: a tip can point at a tab (TipKit.kt). The owner's rc5 list (item 3): measured
                        // where the lit pill is ([places]), in the pill's shape, so a spotlight's hole is that pill.
                        .tipAnchor("tab:${tab.key}", pill)
                        .onPlaced { places[tab.key] = it; if (tab.key == latestShown.value) aim() }
                        .semantics { contentDescription = tab.spoken }
                        .flyTarget(fly, "tab:${tab.key}")
                        // beta84: the tab in the grown pill grows with it.
                        .graphicsLayer { val g = if (tab.key == latestShown.value) 1f + 0.14f * zoom.value else 1f; scaleX = g; scaleY = g }
                        // 2.1.0 buttons (N-340): no squish. The owner's rc5 list (item 5, N-343): no press tint either,
                        // the pill gliding over is the answer; only a keyboard focus ring.
                        .clip(pill)
                        .buttonFeedback(rememberButtonPress(source), pill, QeftoColors.White, touch = false)
                        .selectable(
                            selected = tab.key == selected,
                            onClick = { if (tab.key != selected) QeftoHaptics.select(view) else QeftoHaptics.tap(view); onSelect(tab.key) },
                            role = Role.Tab,
                            interactionSource = source,
                            indication = null,
                        )
                        .animateContentSize(motion.tab())
                        .padding(horizontal = if (active) fit.lit else fit.quiet),
                    horizontalArrangement = Arrangement.spacedBy(TabGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // beta22: the chosen tab's icon dipped and sprang back; beta78/rc25 it popped and settled. N-354 (2.1.0, no
                    // bounce anywhere): no pop; the pill gliding over and the filled icon say which tab is chosen.
                    Box {
                        // 2.1.0 part 4 (N8): the lit tab's icon is filled (with a Phosphor style; QEFTO's own have no filled version).
                        QeftoIcon(tab.icon, contentDescription = null, size = TabIcon, tint = { tint.value }, filled = active)
                        if (tab.badge > 0) Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp).heightIn(min = 16.dp).widthIn(min = 16.dp)
                                .background(if (tab.dot) QeftoColors.Critical else QeftoColors.Cyan, RoundedCornerShape(50)).padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) { QeftoText(tab.badge.toString(), style = Qefto.type.caption, color = Color.White, maxLines = 1) }
                        else if (tab.dot) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).size(9.dp)
                            .background(QeftoColors.Critical, CircleShape))
                    }
                    // rc25: the label fades in once its pill has most of its room, instead of being cut mid-word
                    // while the pill grows (the tab's size animation clips it).
                    val labelIn = remember { androidx.compose.animation.core.Animatable(if (active) 1f else 0f) }
                    val labelSeen = remember { booleanArrayOf(false) }
                    androidx.compose.runtime.LaunchedEffect(active) {
                        if (active && labelSeen[0] && !reduced) {
                            labelIn.snapTo(0f)
                            kotlinx.coroutines.delay(LABEL_DELAY_MS)
                            labelIn.animateTo(1f, androidx.compose.animation.core.tween(LABEL_FADE_MS))
                        } else labelIn.snapTo(if (active) 1f else 0f)
                        labelSeen[0] = true
                    }
                    if (active && names.getValue(tab.label) <= nameRoom) QeftoText(tab.label, Modifier.weight(1f, fill = false).graphicsLayer { alpha = labelIn.value },
                        style = words, maxLines = 1, tint = { tint.value })
                }
            }
        }
        }
    }
}

/**
 * The glass bar's solid pill: its two edges, each on its own spring. Moving right, the right edge leads (quick) and the
 * left one trails (slower), so the pill stretches toward where it's going and gathers up when it lands; moving left,
 * the other way round. [aimL]/[aimR] are where the chosen tab is now; [glide] steps both edges each frame until they
 * rest there, so a moving aim (a tab still growing) is followed smoothly.
 */
@androidx.compose.runtime.Stable
internal class PillEdges {
    var left by mutableFloatStateOf(Float.NaN)
    var right by mutableFloatStateOf(Float.NaN)
    var aimL by mutableFloatStateOf(0f)
    var aimR by mutableFloatStateOf(0f)
    var moving = false
    /** beta98: the Motion style whose tab spring the edges follow (Classic gives the beta78 feel). */
    var style: MotionStyle = MotionStyle.Classic
    private var speedL = 0f
    private var speedR = 0f

    fun snap() { if (aimR > aimL) { left = aimL; right = aimR; speedL = 0f; speedR = 0f } }

    suspend fun glide() {
        moving = true
        try {
            var last = androidx.compose.runtime.withFrameNanos { it }
            while (true) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                val dt = ((now - last) / 1e9f).coerceIn(0f, 1f / 30f)
                last = now
                if (aimR <= aimL) continue
                val rightward = aimL + aimR > left + right
                val lead = lead(style); val trail = trail(style)
                val (kL, zL) = if (rightward) trail else lead
                val (kR, zR) = if (rightward) lead else trail
                speedL += (kL * (aimL - left) - 2f * zL * kotlin.math.sqrt(kL) * speedL) * dt
                speedR += (kR * (aimR - right) - 2f * zR * kotlin.math.sqrt(kR) * speedR) * dt
                left += speedL * dt
                right += speedR * dt
                if (kotlin.math.abs(aimL - left) < 0.5f && kotlin.math.abs(aimR - right) < 0.5f && kotlin.math.abs(speedL) < 8f && kotlin.math.abs(speedR) < 8f) {
                    snap(); break
                }
            }
        } finally { moving = false }
    }

    companion object {
        /** (stiffness, damping ratio). The leading edge: quick, about 0.3 s; the trailing one about half again as long. */
        val LEAD = 700f to 1f
        val TRAIL = 260f to 1f
        /** beta98: the edges from [style]'s tab spring, [LEAD] and [TRAIL] at Classic's speed; N-354: damping 1, no overshoot. */
        fun lead(style: MotionStyle) = style.tabStiffness * (LEAD.first / 420f) to style.tabDamping
        fun trail(style: MotionStyle) = style.tabStiffness * (TRAIL.first / 420f) to (style.tabDamping + 0.08f).coerceAtMost(1f)
    }
}

/** rc25: a tab's icon, and between it and the chosen tab's name. */
private val TabIcon = 22.dp
private val TabGap = 8.dp
/** The room on each side of a quiet tab's icon and of the lit tab ([GlassTabBar]'s tabs never get narrower than icon and room). */
private class TabFit(val quiet: Dp, val lit: Dp) {
    /** What's left for the lit tab's name in a bar [width] wide with [count] tabs (6 dp at each end). */
    fun forName(width: Dp, count: Int): Dp = width - 12.dp - (TabIcon + quiet * 2) * (count - 1) - TabIcon - TabGap - lit * 2
}
/** Roomiest first; the second keeps a quiet tab 48 dp wide, the last 44. */
private val TabFits = listOf(TabFit(14.dp, 18.dp), TabFit(13.dp, 14.dp), TabFit(11.dp, 12.dp))
/** rc25: the lit tab's label waits until its pill has grown most of the way, then fades in. */
private const val LABEL_DELAY_MS = 110L
private const val LABEL_FADE_MS = 150
