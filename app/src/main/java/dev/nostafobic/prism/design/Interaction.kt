package dev.nostafobic.prism.design

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.key
import androidx.compose.animation.togetherWith
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Motion spec for touch (docs/DESIGN.md → Interaction). One place for the press "squish" and its springs, so
 * every control in PRISM reacts to a finger the same way.
 */
object PrismMotion {
    /** How far a pressed control sinks: buttons and chips. */
    const val PressDepth = 0.955f
    /**
     * Large surfaces (tiles, cards, rows) sink less, or they feel heavy. rc6 (owner's item 10, N-251: "everything
     * tappable squishes"): deeper than beta22's 0.982, which a finger over a card hid.
     */
    const val PressDepthLarge = 0.97f
    /**
     * Going down is quick and critically damped… (beta70: from the chosen motion style, You → Style). rc30: both settle
     * to FINE_SETTLE: with Compose's 0.01 a 0.97 press stopped its bounce back a third of the way into it and jumped.
     */
    val pressIn get() = PrismStyle.motion.finePress()
    /** …coming back overshoots a touch, like iOS 27's liquid glass. */
    val pressOut get() = PrismStyle.motion.fineRelease()
}

/**
 * Haptics paired with motion (beta22: crisper and timed with the animation they belong to). Every buzz goes through
 * here, so [enabled] (You → Vibration) turns them all off, and two never come closer than [GAP_MS] apart, so a fast
 * gesture can't turn into a rattle. Android's own touch-feedback setting still applies on top. Android 14+ gets the
 * finer segment and gesture-threshold effects; Android 11–13 the nearest older ones.
 */
object PrismHaptics {
    @Volatile var enabled = true
    private const val GAP_MS = 32L
    private var last = 0L
    /** How many buzzes were asked for, so [tapped] can tell whether a tap's action gave its own. */
    private var asked = 0

    /** Tests only (R8 strips it): hears each buzz that would play. */
    @androidx.annotation.VisibleForTesting internal var heard: ((Int) -> Unit)? = null

    private fun fire(view: View, constant: Int, gap: Long = GAP_MS) {
        asked++
        if (!enabled) return
        val now = android.os.SystemClock.uptimeMillis()
        if (now - last < gap) return
        last = now
        heard?.invoke(constant)
        runCatching { view.performHapticFeedback(constant) }
    }

    /** The lightest tick: a step passed (a list snapping, a light moving past a piece). */
    fun tick(view: View) = fire(view, if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
    /** rc6 (owner's item 10, N-251: "a light tick on every tap"): the tick a tap gives when its action has none of its own. */
    fun tap(view: View) = fire(view, if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
    /**
     * Runs a tap's [action], then ticks ([tap]) unless the action buzzed its own way (a toggle, a select, a confirm), so
     * every tap is felt once and the richer kinds aren't covered by the tick.
     */
    fun tapped(view: View, action: () -> Unit) {
        val before = asked
        action()
        if (asked == before) tap(view)
    }
    /** A choice made: a tab, a chip, a side. */
    fun select(view: View) = fire(view, if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
    /** An animation arriving where it was going: one crisp tick as it settles. */
    fun land(view: View) = fire(view, if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK)
    /** A swipe crossing the point where letting go acts, and coming back over it. */
    fun threshold(view: View, armed: Boolean = true) = fire(view, when {
        Build.VERSION.SDK_INT >= 34 -> if (armed) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE
        else -> if (armed) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK
    })
    fun toggle(view: View, on: Boolean) = fire(view, when {
        Build.VERSION.SDK_INT >= 34 -> if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        else -> if (on) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK
    })
    /** Something worked (the Safe opened, a selection was carried out). */
    fun confirm(view: View) = fire(view, HapticFeedbackConstants.CONFIRM, 0)
    /** Something was refused (a wrong PIN), with the shake. */
    fun reject(view: View) = fire(view, HapticFeedbackConstants.REJECT, 0)
    /** Something opening out of what was pressed (a menu, the sides). */
    fun pop(view: View) = fire(view, HapticFeedbackConstants.CONTEXT_CLICK)
    fun press(view: View) = fire(view, HapticFeedbackConstants.VIRTUAL_KEY)
    fun longPress(view: View) = fire(view, HapticFeedbackConstants.LONG_PRESS, 0)
    /** A key on PRISM's own keypad or keyboard. */
    fun key(view: View) = fire(view, HapticFeedbackConstants.KEYBOARD_TAP, 0)

    private fun prefs(context: android.content.Context) = context.getSharedPreferences("prism.haptics", android.content.Context.MODE_PRIVATE)
    /** Reads the You → Vibration switch (from PrismApplication). */
    fun load(context: android.content.Context) { enabled = prefs(context).getBoolean("on", true) }
    fun set(context: android.content.Context, on: Boolean) { enabled = on; prefs(context).edit().putBoolean("on", on).apply() }
}

/**
 * The liquid press: while pressed the element sinks to [depth]; released, it springs back with a little overshoot.
 * The scale is applied in a graphics layer read during placement, so pressing never recomposes anything.
 */
fun Modifier.liquidPress(source: InteractionSource, depth: Float = PrismMotion.PressDepth): Modifier =
    this then LiquidPressElement(source, depth)

private data class LiquidPressElement(val source: InteractionSource, val depth: Float) : ModifierNodeElement<LiquidPressNode>() {
    override fun create() = LiquidPressNode(source, depth)
    override fun update(node: LiquidPressNode) { node.update(source, depth) }
}

private class LiquidPressNode(private var source: InteractionSource, private var depth: Float) : Modifier.Node(), LayoutModifierNode {
    private val scale = Animatable(1f)
    private var job: Job? = null

    override fun onAttach() = listen()

    fun update(source: InteractionSource, depth: Float) {
        this.depth = depth
        if (source != this.source) { this.source = source; if (isAttached) listen() }
    }

    private fun listen() {
        job?.cancel()
        job = coroutineScope.launch {
            val presses = mutableListOf<PressInteraction.Press>()
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses += interaction
                    is PressInteraction.Release -> presses -= interaction.press
                    is PressInteraction.Cancel -> presses -= interaction.press
                    else -> return@collect
                }
                val down = presses.isNotEmpty()
                // beta70: the chosen motion style sinks deeper or shallower and springs back its own way.
                launch { scale.animateTo(if (down) PrismStyle.motion.depth(depth) else 1f, if (down) PrismMotion.pressIn else PrismMotion.pressOut) }
            }
        }
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) { val s = scale.value; scaleX = s; scaleY = s }
        }
    }
}

/**
 * PRISM's clickable: liquid press + the soft white wash + a light tick (rc6: on by default). Use it instead of `clickable` for any
 * tappable surface so the whole app answers touch the same way.
 */
fun Modifier.prismClickable(
    enabled: Boolean = true,
    role: Role = Role.Button,
    label: String? = null,
    depth: Float = PrismMotion.PressDepth,
    /** rc6: a light tick on the tap ([PrismHaptics.tapped]); off only where something else answers the finger. */
    haptic: Boolean = true,
    /** The visible surface's shape, so the press wash stays inside it even when the clip comes later in the chain. */
    shape: Shape = RectangleShape,
    /**
     * beta78 (owner: "cards lift slightly on press"): a card's shadow deepens under the finger. rc6 (N-251: everything
     * tappable squishes): it sinks like the other large surfaces instead of growing.
     */
    lift: Boolean = false,
    /** rc10: the press stream, when the caller draws its own feedback too (the notice buttons' glow). */
    interactions: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val own = remember { MutableInteractionSource() }
    val source = interactions ?: own
    val view = LocalView.current
    val indication = remember(shape) { if (shape === RectangleShape) PressIndication else ShapedPressIndication(shape) }
    // rc26: the lift's shadow sinks with the card (inside its press layer), so it hugs the card's edge.
    this.liquidPress(source, if (lift) PrismMotion.PressDepthLarge else depth).then(if (lift) Modifier.pressShadow(source, shape) else Modifier)
        .clickable(source, indication, enabled = enabled, onClickLabel = label, role = role) {
        if (haptic) PrismHaptics.tapped(view, onClick) else onClick()
    }
}

/**
 * [prismClickable] with a long press as well (beta22: hold a file to select it). The long press buzzes with
 * [PrismHaptics.longPress]; a tap ticks (rc6).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.prismCombinedClickable(
    label: String? = null,
    longLabel: String? = null,
    depth: Float = PrismMotion.PressDepth,
    shape: Shape = RectangleShape,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val view = LocalView.current
    val indication = remember(shape) { if (shape === RectangleShape) PressIndication else ShapedPressIndication(shape) }
    this.liquidPress(source, depth).combinedClickable(source, indication, onClickLabel = label, onLongClickLabel = longLabel, role = Role.Button,
        onLongClick = { PrismHaptics.longPress(view); onLongClick() }, onClick = { PrismHaptics.tapped(view, onClick) })
}

/** A "LIVE" pill with a softly pulsing light (still with reduced motion). */
@Composable
fun LiveBadge(modifier: Modifier = Modifier, text: String = "LIVE") {
    val reduced = rememberReducedMotion()
    val pulse = if (reduced) null else rememberInfiniteTransition(label = "Live").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1_400, easing = LinearEasing), RepeatMode.Restart), label = "Live pulse",
    )
    val shape = RoundedCornerShape(50)
    Row(
        modifier.heightIn(min = 26.dp)
            .background(Color(0x33FF5277), shape)
            .border(1.dp, Color(0x66FF8FA8), shape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).drawBehind {
            pulse?.let { p ->
                val t = p.value
                drawCircle(LiveRed.copy(alpha = 0.45f * (1f - t)), radius = size.minDimension / 2 * (1f + 1.4f * t))
            }
            drawCircle(LiveRed)
        })
        PrismText(text, style = Prism.type.caption.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp)),
            color = Color(0xFFFFD6DF), maxLines = 1)
    }
}

private val LiveRed = Color(0xFFFF4D6D)

/** A small round light for "on" states, with a soft halo. */
@Composable
fun GlowDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(10.dp).drawBehind {
        drawCircle(color.copy(alpha = 0.25f), radius = size.minDimension * 0.8f)
        drawCircle(color, radius = size.minDimension / 2.6f)
    })
}


// ---------------------------------------------------------------------------------------------
// Motion (beta08, N-37)
// ---------------------------------------------------------------------------------------------

/**
 * Hands out the order in which a freshly opened page's sections appear, so they rise in one after another. Anything
 * composed later (scrolling, updates) shows at once: entrance motion only plays when a page opens.
 */
class Entrance {
    internal val start = android.os.SystemClock.uptimeMillis()
    private val counter = java.util.concurrent.atomic.AtomicInteger(0)
    internal fun next() = counter.getAndIncrement()
}

val LocalEntrance = androidx.compose.runtime.staticCompositionLocalOf<Entrance?> { null }

/** Rises in (fade + 18 dp lift on a soft spring), staggered by order, when the page has just opened. */
fun Modifier.entrance(): Modifier = composed {
    val entrance = LocalEntrance.current
    val reduced = rememberReducedMotion()
    val order = remember { if (entrance != null && android.os.SystemClock.uptimeMillis() - entrance.start < 600) entrance.next() else -1 }
    if (order < 0 || reduced) return@composed Modifier
    val t = remember { Animatable(0f) }
    val motion = LocalMotionStyle.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(minOf(order, 9) * motion.entranceStepMs)
        t.animateTo(1f, motion.fineEntrance())
    }
    Modifier.graphicsLayer { alpha = t.value.coerceIn(0f, 1f); translationY = (1f - t.value) * motion.entranceRiseDp.dp.toPx() }
}

/** A slow, gentle float for empty-state icons. Still with reduced motion. */
fun Modifier.floating(): Modifier = composed {
    if (rememberReducedMotion()) return@composed Modifier
    val phase = androidx.compose.animation.core.rememberInfiniteTransition(label = "Float").animateFloat(
        0f, 1f, infiniteRepeatable(tween(3_200, easing = LinearEasing), RepeatMode.Restart), label = "Float phase",
    )
    Modifier.graphicsLayer { translationY = kotlin.math.sin(phase.value * 2 * Math.PI).toFloat() * 4.dp.toPx() }
}

/** A number that counts up to [value] the first time and glides between values after that. */
@Composable
fun CountUp(value: Long, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = Prism.type.largeTitle,
    color: Color = Color.Unspecified, format: (Long) -> String = { it.toString() }) {
    val reduced = rememberReducedMotion()
    val shown = remember { Animatable(if (reduced) value.toFloat() else 0f) }
    // 2.0.1 (owner: the count replays on a tab change, but a pull to refresh didn't): a refresh counts up again.
    val round = refreshRound()
    val counted = remember { intArrayOf(round) }
    androidx.compose.runtime.LaunchedEffect(value, round) {
        if (round != counted[0]) { counted[0] = round; if (!reduced) shown.snapTo(0f) }
        if (reduced) shown.snapTo(value.toFloat()) else shown.animateTo(value.toFloat(), tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    PrismText(format(shown.value.toLong()), modifier, style = style, color = color, maxLines = 1)
}

/**
 * A status dot that changes colour smoothly and sends out one ring when [key] changes to a new state (beta53, the
 * Hub's on/off): the ring says "this just changed", then the dot stays still. Reduced motion keeps only the colour.
 */
@Composable
fun StateDot(color: Color, key: Any?, modifier: Modifier = Modifier) {
    val shown = androidx.compose.animation.animateColorAsState(color, androidx.compose.animation.core.tween(380), label = "State dot")
    val ring = remember { androidx.compose.animation.core.Animatable(1f) }
    val reduced = rememberReducedMotion()
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(key) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (!reduced) { ring.snapTo(0f); ring.animateTo(1f, androidx.compose.animation.core.tween(720, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    }
    Box(modifier.size(10.dp).drawBehind {
        val c = shown.value
        val p = ring.value
        if (p < 1f) drawCircle(c.copy(alpha = 0.5f * (1f - p)), radius = size.minDimension / 2f + size.minDimension * 1.3f * p,
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        drawCircle(c.copy(alpha = 0.22f), radius = size.minDimension * 0.8f)
        drawCircle(c, radius = size.minDimension / 2.6f)
    })
}

/**
 * beta78: a card's shadow deepens while it's pressed (rc6: while the card sinks, [prismClickable]'s `lift`).
 * rc26 (owner: "when I click a button and swipe, a rectangular box shadow appears inside the button … the default dark
 * mode doesn't have this bug"): it was Android's elevation shadow, which takes the card as solid and leaves a box
 * inset from its corners; through the see-through glass themes' cards (the Photos and Videos tiles, albums) that box
 * showed while a finger rested on the card, as at the start of a swipe. Now it's [glassShadow], drawn only outside
 * the card, faded in by the press and read at draw.
 */
fun Modifier.pressShadow(source: InteractionSource, shape: Shape): Modifier = composed {
    val pressed = source.collectIsPressedAsState()
    val rise = androidx.compose.animation.core.animateFloatAsState(if (pressed.value) 1f else 0f,
        spring(dampingRatio = 0.6f, stiffness = 500f), label = "Lift")
    Modifier.glassShadow(shape, blur = 14.dp, drop = 6.dp, color = Color.Black.copy(alpha = 0.32f), alpha = { rise.value })
}

/**
 * Text whose numbers roll when they change (beta78, owner chose "numbers roll"): each changed digit slides out as the
 * new one comes in, up when the number grows and down when it shrinks, each a moment after the digit to its right, so
 * a count ticks over like a meter. The words around the numbers stay still; figures are tabular, so nothing shifts
 * sideways. With reduced motion it's plain text.
 */
@Composable
fun RollingText(text: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = Prism.type.callout,
    color: Color = PrismColors.Muted) {
    val tabular = style.copy(fontFeatureSettings = "tnum")
    if (rememberReducedMotion()) { PrismText(text, modifier, style = tabular, color = color, maxLines = 1); return }
    val parts = remember(text) { Regex("[0-9]+|[^0-9]+").findAll(text).map { it.value }.toList() }
    // The last value of each number, to know which way it rolls.
    val last = remember { HashMap<Int, Long>() }
    Row(modifier.clearAndSetSemantics { this.text = androidx.compose.ui.text.AnnotatedString(text) }) {
        parts.forEachIndexed { i, part ->
            if (part[0].isDigit()) {
                val now = part.toLongOrNull() ?: 0L
                val up = now >= (last[i] ?: now)
                LaunchedEffect(now) { last[i] = now }
                // Digits are counted from the right, so 99 → 100 rolls the last two and brings in the 1.
                Row {
                    part.forEachIndexed { k, digit ->
                        val place = part.length - 1 - k
                        key(place) {
                            androidx.compose.animation.AnimatedContent(digit, transitionSpec = {
                                val delay = place * 30
                                (androidx.compose.animation.slideInVertically(tween(220, delay)) { h -> if (up) h else -h } +
                                    androidx.compose.animation.fadeIn(tween(160, delay))) togetherWith
                                    (androidx.compose.animation.slideOutVertically(tween(220, delay)) { h -> if (up) -h else h } +
                                        androidx.compose.animation.fadeOut(tween(140, delay)))
                            }, label = "Digit") { d -> PrismText(d.toString(), style = tabular, color = color, maxLines = 1) }
                        }
                    }
                }
            } else PrismText(part, style = tabular, color = color, maxLines = 1)
        }
    }
}

/**
 * A picture that fades in when it arrives (beta78, owner chose "thumbnails fade in instead of popping in"), in the
 * place that was already kept for it, so nothing moves.
 */
@Composable
fun FadeInImage(bitmap: android.graphics.Bitmap, modifier: Modifier = Modifier,
    contentScale: androidx.compose.ui.layout.ContentScale = androidx.compose.ui.layout.ContentScale.Crop) =
    FadeInImage(remember(bitmap) { bitmap.asImageBitmap() }, modifier, contentScale)

@Composable
fun FadeInImage(image: androidx.compose.ui.graphics.ImageBitmap, modifier: Modifier = Modifier,
    contentScale: androidx.compose.ui.layout.ContentScale = androidx.compose.ui.layout.ContentScale.Crop) {
    val reduced = rememberReducedMotion()
    val alpha = remember(image) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(image) { alpha.animateTo(1f, tween(220)) }
    androidx.compose.foundation.Image(image, null, modifier.graphicsLayer { this.alpha = alpha.value }, contentScale = contentScale)
}
