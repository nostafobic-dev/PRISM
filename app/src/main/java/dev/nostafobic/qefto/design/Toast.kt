package dev.nostafobic.qefto.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.nostafobic.qefto.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline

/**
 * What a message is about, as the glyph on its card (rc4, owner: "just with a tick or cross … imagine something
 * better"). Callers may name one; otherwise [of] reads it from the words.
 */
enum class ToastGlyph(@param:DrawableRes val icon: Int) {
    Done(R.drawable.ic_check), Copy(R.drawable.ic_copy), Delete(R.drawable.ic_trash), Upload(R.drawable.ic_cloud_upload),
    Download(R.drawable.ic_download), Star(R.drawable.ic_star_filled), Unstar(R.drawable.ic_star), Share(R.drawable.ic_share),
    Lock(R.drawable.ic_lock), Move(R.drawable.ic_move), Info(R.drawable.ic_info), Error(R.drawable.ic_close);

    companion object {
        private val rules = listOf(
            // Hints and "working on it" first: "Pick files or folders to upload." isn't an upload.
            Regex("^(pick|nothing|no |sorting|preparing|starting|checking|looking|that's|that file)") to Info,
            Regex("\\bstar removed\\b|\\bunstar") to Unstar,
            Regex("\\bstarred\\b|\\bfavou?rite") to Star,
            Regex("\\bcop(y|ied)\\b") to Copy,
            Regex("\\b(delet|remov|clear|trash|forg[oe]t|erase)") to Delete,
            Regex("\\bupload") to Upload,
            Regex("\\b(download|receiv)") to Download,
            Regex("\\b(shar|send|sent\\b)") to Share,
            Regex("\\b(safe|password|passphrase|pin\\b|lock)") to Lock,
            Regex("\\bmov(e|ed|ing)\\b") to Move,
        )

        /** The glyph for [text]: a cross for an error, else the first rule that fits, else a tick. */
        fun of(text: String, error: Boolean): ToastGlyph {
            if (error) return Error
            val words = text.lowercase()
            return rules.firstOrNull { it.first.containsMatchIn(words) }?.second ?: Done
        }
    }
}

data class ToastMessage(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null,
    val error: Boolean = false, val id: Long = System.nanoTime(), val glyph: ToastGlyph? = null, val detail: String? = null) {
    /** The bold first line and the softer second one (rc4): "Nothing to share: the folders are empty." splits at the colon. */
    val parts: Pair<String, String?> get() = toastParts(text, detail)
    val mark: ToastGlyph get() = glyph ?: ToastGlyph.of(text, error)
}

/**
 * A message as a title and a softer line: [detail] when given, else the words after the first ": " or ". " (a title
 * of at most 60 characters; the line starts with a capital).
 */
internal fun toastParts(text: String, detail: String?): Pair<String, String?> {
    if (!detail.isNullOrBlank()) return text to detail
    val cut = listOf(": ", ". ").map { text.indexOf(it) }.filter { it in 1..60 }.minOrNull() ?: return text to null
    val rest = text.substring(cut + 2).trim()
    if (rest.isEmpty()) return text to null
    return text.substring(0, cut).trim() to rest.replaceFirstChar { it.uppercase() }
}

/**
 * Replaces Material snackbars: a short message, with an optional action. rc4 (owner: "it shows three toast
 * notifications at once, make it one"; chose "newest replaces"): one message at a time; a new one takes the place of
 * the one showing.
 */
@Stable
class ToastState {
    var current by mutableStateOf<ToastMessage?>(null)
        private set

    fun show(text: String, action: String? = null, error: Boolean = false, glyph: ToastGlyph? = null, detail: String? = null,
        onAction: (() -> Unit)? = null) {
        current = ToastMessage(text, action, onAction, error, glyph = glyph, detail = detail)
    }

    fun dismiss() { current = null }

    fun dismiss(id: Long) { if (current?.id == id) current = null }
}

val LocalToast = staticCompositionLocalOf { ToastState() }

/**
 * rc4 (owner: the toasts had "no premium feel"; chose a ColorOS 17-style notification card): a message drops in from
 * the top as one frosted card (rc7: ColorOS 17's own card, the same in every theme; rc9: measured from the owner's
 * ColorOS 16/17 screenshots): a tile whose glyph says what happened, the title, its line, its action as a pill, and a
 * handle. A newer message takes the place of the one showing (the words cross-fade, the card eases to its new size,
 * no bounce). Swipe it aside to put it away; it goes by itself after a few seconds.
 */
@Composable
fun GlassToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val current = state.current
    if (current != null) LaunchedEffect(current.id) { delay(if (current.action != null) 6_000 else 3_800); state.dismiss(current.id) }
    // The last message stays on the card while it leaves.
    var last by remember { mutableStateOf(current) }
    if (current != null) last = current
    val reduced = rememberReducedMotion()
    AnimatedVisibility(current != null, modifier.fillMaxWidth(), enter = noticeEnter(reduced), exit = noticeExit(reduced)) {
        val shown = last ?: return@AnimatedVisibility
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            FloatingCard(bounceKey = shown.id, onDismiss = { state.dismiss(shown.id) }) {
                AnimatedContent(shown, contentKey = { it.id }, label = "Toast", transitionSpec = { noticeSwap() }) { m ->
                    ToastContent(m, act = { m.onAction?.invoke(); state.dismiss(m.id) })
                }
            }
        }
    }
}

/** One message: the glyph tile, the title and its line, and the action as a pill under them. */
@Composable
private fun ToastContent(m: ToastMessage, act: () -> Unit) {
    val (title, line) = m.parts
    NoticeBody(m.mark.icon, m.error, m.id, title, line,
        actions = m.action?.let { listOf(NoticeAction(m.mark.icon, it, onClick = act)) }.orEmpty(),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite })
}

/** An answer on a notice card: a pill with its word; [accept] and [decline] become ColorOS's round call buttons. */
internal class NoticeAction(@param:DrawableRes val icon: Int, val label: String, val accept: Boolean = false, val decline: Boolean = false,
    val onClick: () -> Unit)

/**
 * The inside of a notice card, laid out like ColorOS 16/17's floating notifications (rc7; rc9: measured from the
 * owner's screenshots): the icon tile, the title with "Just now" and an arrow at its side, the message under it on one
 * line, and the answers as grey pills under the words, each as wide as its word. The arrow is there when something is
 * cut short: it opens the whole title and message (the card eases to its new height). An accept-or-decline question is
 * ColorOS's call card instead ([CallBody]).
 */
@Composable
internal fun NoticeBody(@DrawableRes icon: Int, error: Boolean, key: Any?, title: String, text: String?, actions: List<NoticeAction>,
    modifier: Modifier = Modifier) {
    if (actions.size == 2 && actions.any { it.accept } && actions.any { it.decline }) {
        CallBody(icon, error, title, text, actions, modifier); return
    }
    val n = LocalNotice.current
    var open by remember(key) { mutableStateOf(false) }
    var cut by remember(key) { mutableStateOf(false) }
    val alone = text.isNullOrBlank()
    // rc11 (owner: "the tick button feels that it's positioned a little high, and not in the middle"): on a card with no
    // buttons the handle's room below made the tile sit 4 dp above the card's middle; the words and tile come down by
    // [NOTICE_CENTRE_DROP] from that room, so the card keeps its height and the tile sits in its middle.
    Column(modifier.fillMaxWidth().padding(top = if (actions.isEmpty()) NOTICE_CENTRE_DROP else 0.dp,
        bottom = if (actions.isEmpty()) NOTICE_HANDLE_ROOM - NOTICE_CENTRE_DROP else 0.dp)) {
        Row(verticalAlignment = if (alone) Alignment.CenterVertically else Alignment.Top) {
            // Centred on the title and the message's first line, as on ColorOS.
            GlyphTile(icon, error, Modifier.padding(top = if (alone) 0.dp else NOTICE_ICON_DROP))
            Spacer(Modifier.width(NOTICE_TEXT_GAP))
            Column(Modifier.weight(1f).animateContentSize(spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QeftoText(title, Modifier.weight(1f), style = NoticeType.title, color = n.title,
                        maxLines = if (open) 4 else if (alone) 2 else 1, onTextLayout = { if (!open && it.hasVisualOverflow) cut = true })
                    Spacer(Modifier.width(QeftoSpace.s))
                    NoticeTime(key, expandable = cut || open, open = open) { open = !open }
                }
                if (!alone) QeftoText(text, Modifier.padding(top = NOTICE_LINE_GAP), style = NoticeType.text, color = n.text,
                    maxLines = if (open) 12 else 1, onTextLayout = { if (!open && it.hasVisualOverflow) cut = true })
            }
        }
        if (actions.isNotEmpty()) FlowRow(Modifier.padding(start = NOTICE_PILL_INSET, top = NOTICE_PILL_GAP),
            horizontalArrangement = Arrangement.spacedBy(NOTICE_PILL_SPACE), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            actions.forEach { a -> NoticePill(a.label, onClick = a.onClick) }
        }
    }
}

/** "Just now" and, when the words are cut short, ColorOS's thin arrow; the two together open and close the card. */
@Composable
private fun NoticeTime(key: Any?, expandable: Boolean, open: Boolean, toggle: () -> Unit) {
    val n = LocalNotice.current
    val turn = animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow), label = "Arrow")
    val round = RoundedCornerShape(50)
    Row(if (expandable) Modifier.clip(round).qeftoClickable(label = if (open) "Show less" else "Show more", shape = round, onClick = toggle)
        else Modifier, verticalAlignment = Alignment.CenterVertically) {
        QeftoText(shownAgo(key), style = NoticeType.time, color = n.time, maxLines = 1)
        if (expandable) Canvas(Modifier.padding(start = NOTICE_ARROW_GAP).size(NOTICE_ARROW_BOX).graphicsLayer { rotationZ = turn.value }) {
            val w = NOTICE_ARROW_W.toPx(); val h = NOTICE_ARROW_H.toPx()
            val left = (size.width - w) / 2f; val top = (size.height - h) / 2f
            drawPath(Path().apply { moveTo(left, top); lineTo(left + w / 2f, top + h); lineTo(left + w, top) }, n.time,
                style = Stroke(NOTICE_ARROW_LINE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/**
 * ColorOS's call card, for an accept-or-decline question (rc7; rc9 measured): a round tile, the words, and the red and
 * green round buttons at the right, all bigger than a message's.
 */
@Composable
private fun CallBody(@DrawableRes icon: Int, error: Boolean, title: String, text: String?, actions: List<NoticeAction>, modifier: Modifier) {
    val n = LocalNotice.current
    Row(modifier.fillMaxWidth().padding(start = QeftoSpace.xxs, end = QeftoSpace.xxs, top = NOTICE_CALL_TOP, bottom = NOTICE_CALL_BOTTOM),
        verticalAlignment = Alignment.CenterVertically) {
        GlyphTile(icon, error, size = NOTICE_CALL, round = true)
        Spacer(Modifier.width(NOTICE_CALL_TEXT_GAP))
        Column(Modifier.weight(1f)) {
            QeftoText(title, style = NoticeType.title, color = n.title, maxLines = 2)
            if (!text.isNullOrBlank()) QeftoText(text, style = NoticeType.text, color = n.text, maxLines = 2)
        }
        Spacer(Modifier.width(QeftoSpace.m))
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
            actions.sortedBy { it.accept }.forEach { a -> CallButton(a) }
        }
    }
}

/** ColorOS's round answer on a call card, named for TalkBack: its soft red to decline, its green to accept (rc9). */
@Composable
private fun CallButton(a: NoticeAction) {
    val round = RoundedCornerShape(50)
    val source = remember { MutableInteractionSource() }
    val fill = if (a.accept) NOTICE_ACCEPT else NOTICE_DECLINE
    Box(Modifier.size(NOTICE_CALL).pressGlow(source, NOTICE_CALL / 2, fill.copy(alpha = NOTICE_CALL_GLOW), NOTICE_CALL_TRACE).clip(round)
        .qeftoClickable(label = a.label, shape = round, interactions = source, onClick = a.onClick)
        .background(fill, round), contentAlignment = Alignment.Center) {
        QeftoIcon(a.icon, a.label, size = 24.dp, tint = NOTICE_CALL_INK)
    }
}

/**
 * The card's icon, where ColorOS puts the app's icon (rc7): a glyph that says what happened, on the theme's accent
 * (rc8), or its red (Critical) for an error. rc9: an app icon's size and corners, round on a call card.
 */
@Composable
internal fun GlyphTile(@DrawableRes icon: Int, error: Boolean, modifier: Modifier = Modifier, size: Dp = NOTICE_ICON, round: Boolean = false) {
    val shape = if (round) RoundedCornerShape(50) else RoundedCornerShape(size / 4)
    Box(modifier.size(size).background(if (error) QeftoColors.Critical else noticeAccent().first, shape), contentAlignment = Alignment.Center) {
        QeftoIcon(icon, null, size = size * 0.55f, tint = if (error) Color.White else noticeAccent().second)
    }
}

/**
 * The floating card toasts and notices share (rc4; rc7 a ColorOS 17 card; rc9 measured from the owner's screenshots):
 * ColorOS's glass ([noticeGlass]): the app behind, blurred and kept vivid, under a light or dark wash that lets it show
 * through, a hairline of light along the top and bottom edges, a soft grey shadow, 24 dp corners and a handle at the
 * bottom. Drag it sideways with the finger; let go past the line (to either side) and it flies off and [onDismiss]
 * runs; otherwise it eases back (rc10: as ColorOS's heads-up does in the owner's recording, [dragToDismiss]). rc8 (owner's recording: a tap meant to swipe it away dragged it up and down): it only
 * ever moves left or right, and a drag up or down isn't taken by the card at all. Each new [bounceKey] gives it a small
 * settle (rc9: no bounce), the newest taking the place of the one showing.
 */
@Composable
internal fun FloatingCard(bounceKey: Any?, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    dismissLabel: String = "Dismiss", content: @Composable ColumnScope.() -> Unit) {
    val n = noticeColors()
    val shape = RoundedCornerShape(NOTICE_RADIUS)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val dismiss by rememberUpdatedState(onDismiss)
    val drag = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val pop = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(bounceKey) {
        drag.snapTo(Offset.Zero)
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        pop.snapTo(0.98f); pop.animateTo(1f, fineSpring(dampingRatio = 1f, stiffness = 600f))
    }
    // The card's own icons and words, whatever the theme and icon style.
    androidx.compose.runtime.CompositionLocalProvider(LocalNotice provides n, LocalIconStyle provides IconStyle.Qefto) {
        Column(
            modifier.widthIn(max = 520.dp).fillMaxWidth()
                // rc10: the finger is read outside the moving layer; read inside it, each step was measured against
                // where the card had just moved to, so it trailed the finger at about half its speed.
                .pointerInput(Unit) { dragToDismiss(drag, scope, view) { dismiss() } }
                // rc10 (owner's recording): the card moves with the finger whole, never fading; a fade here made the
                // layer draw offscreen, which cut its soft shadow to a sharp-cornered box (the owner's shot).
                .graphicsLayer {
                    translationX = drag.value.x
                    scaleX = pop.value; scaleY = pop.value
                }
                // rc11.1 (owner's shot of a pop-up: Android's elevation shadow shows as a box inside see-through glass):
                // the card's soft grey shadow is drawn outside it only.
                .glassShadow(shape, NOTICE_SHADOW, NOTICE_SHADOW_DROP, NOTICE_SHADOW_INK)
                .noticeGlass(shape, n)
                .semantics { customActions = listOf(CustomAccessibilityAction(dismissLabel) { dismiss(); true }) }
                .padding(start = QeftoSpace.l, end = QeftoSpace.l, top = NOTICE_TOP, bottom = NOTICE_BOTTOM),
            verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs),
        ) {
            content()
            // The handle: it says the card can be swiped away.
            Box(Modifier.align(Alignment.CenterHorizontally).size(NOTICE_HANDLE_W, QeftoSpace.xs).background(n.handle, RoundedCornerShape(50)))
        }
    }
}

/**
 * rc10, from the owner's recording of ColorOS's heads-up (tracked frame by frame): the card drops from two of its own
 * heights above, whole (no fade, no shrink), and settles with ColorOS's slight give, about 10 dp past its place and
 * back ([NOTICE_ENTER_DAMPING], [NOTICE_ENTER_STIFFNESS]); it leaves the same way up, gathering speed. With reduced
 * motion it just appears and goes.
 */
internal fun noticeEnter(reduced: Boolean): EnterTransition = if (reduced) fadeIn(snap()) else
    slideInVertically(spring(dampingRatio = NOTICE_ENTER_DAMPING, stiffness = NOTICE_ENTER_STIFFNESS)) { -it * 2 }

internal fun noticeExit(reduced: Boolean): ExitTransition = if (reduced) fadeOut(snap()) else
    slideOutVertically(tween(NOTICE_LEAVE_MS, easing = FastOutLinearInEasing)) { -it * 2 }

/** rc9: a newer message's words cross-fade while the card eases to their size. */
internal fun noticeSwap(): ContentTransform = ContentTransform(fadeIn(tween(160, delayMillis = 40)), fadeOut(tween(100)),
    sizeTransform = SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 1f, stiffness = 500f) })

/**
 * Drags [drag] sideways with the finger (rc8: never up or down). rc10, from the owner's recording of ColorOS's
 * heads-up (78 frames a second, tracked frame by frame): the card follows the finger one to one, even past half its
 * width. Let go flicked outward faster than [NOTICE_FLING], or past [NOTICE_FAR] of its width and not flicked back,
 * and it flies off that side in a straight line at the finger's speed (at least [NOTICE_FLING], at most
 * [NOTICE_FLY_MS]); otherwise it eases back in [NOTICE_BACK_MS], speeding up then slowing, as ColorOS's did.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.dragToDismiss(
    drag: Animatable<Offset, AnimationVector2D>, scope: kotlinx.coroutines.CoroutineScope, view: android.view.View, gone: () -> Unit) {
    val tracker = VelocityTracker()
    var finger = 0f
    val fling = NOTICE_FLING.toPx()
    fun back() { scope.launch { drag.animateTo(Offset.Zero, tween(NOTICE_BACK_MS, easing = NoticeBackEasing)) } }
    detectHorizontalDragGestures(
        onDragStart = { tracker.resetTracking(); finger = 0f },
        onDragEnd = {
            // The finger's speed, from its own steps.
            val v = tracker.calculateVelocity().x
            val x = drag.value.x
            val side = if (x != 0f) sign(x) else sign(v)
            val outward = v * side
            if (side == 0f || !(outward > fling || (abs(x) > size.width * NOTICE_FAR && outward > -fling))) { back(); return@detectHorizontalDragGestures }
            scope.launch {
                QeftoHaptics.tick(view)
                val target = side * size.width * NOTICE_GONE
                val ms = min(NOTICE_FLY_MS.toFloat(), abs(target - x) / max(outward, fling) * 1000f).roundToInt().coerceAtLeast(1)
                drag.animateTo(Offset(target, 0f), tween(ms, easing = LinearEasing))
                gone()
            }
        },
        onDragCancel = { back() },
    ) { change, amount ->
        change.consume()
        finger += amount
        tracker.addPosition(change.uptimeMillis, Offset(finger, 0f))
        scope.launch { drag.snapTo(Offset(drag.value.x + amount, 0f)) }
    }
}

/** ColorOS's ease back: speeding up then slowing down, the same both halves (Android's accelerate-decelerate curve). */
private val NoticeBackEasing = Easing { (cos((it + 1f) * Math.PI) / 2.0 + 0.5).toFloat() }

/**
 * An answer on a notice card: ColorOS's pill, as wide as its word, a light grey film over the glass with the word in
 * the card's ink (rc9; rc8's accent pills gave way to the reference's).
 */
@Composable
internal fun NoticePill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val n = LocalNotice.current
    val pill = RoundedCornerShape(50)
    val source = remember { MutableInteractionSource() }
    Box(modifier.heightIn(min = NOTICE_PILL_HEIGHT).pressGlow(source, NOTICE_PILL_HEIGHT / 2, n.glow, n.trace).clip(pill)
        .qeftoClickable(label = label, shape = pill, interactions = source, onClick = onClick)
        .background(n.pill, pill).padding(horizontal = NOTICE_PILL_PAD), contentAlignment = Alignment.Center) {
        QeftoText(label, style = NoticeType.pill, color = n.title, maxLines = 1)
    }
}

/**
 * rc10 (owner: "a subtle glow around the button … a thin glowing border around its perimeter … no permanent glow"):
 * while a notice button is held, a soft glow of [glow] spreads just outside its rounded shape and a thin line of [trace]
 * runs round its edge from the top in both directions, meeting at the bottom ([NOTICE_TRACE_MS]); on letting go both
 * fade ([NOTICE_GLOW_OUT_MS]). Only drawing: the tap, its haptic and TalkBack are the button's own. [corner] is the
 * button's corner radius (half its height for a pill).
 */
@Composable
private fun Modifier.pressGlow(source: InteractionSource, corner: Dp, glow: Color, trace: Color): Modifier {
    val shown = remember { Animatable(0f) }
    val run = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    LaunchedEffect(source) {
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> {
                    scope.launch { shown.animateTo(1f, tween(NOTICE_GLOW_IN_MS)) }
                    scope.launch {
                        if (reduced) run.snapTo(1f) else {
                            if (shown.value < 0.05f) run.snapTo(0f)
                            run.animateTo(1f, tween(NOTICE_TRACE_MS, easing = FastOutSlowInEasing))
                        }
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel ->
                    scope.launch { shown.animateTo(0f, tween(NOTICE_GLOW_OUT_MS)) }
            }
        }
    }
    return this.drawWithCache {
        val r = corner.toPx().coerceAtMost(size.minDimension / 2f)
        val w = size.width
        val h = size.height
        // The edge, clockwise from the top middle, so the line can run out both ways from there.
        val edge = Path().apply {
            moveTo(w / 2f, 0f)
            lineTo(w - r, 0f)
            arcTo(androidx.compose.ui.geometry.Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
            lineTo(w, h - r)
            arcTo(androidx.compose.ui.geometry.Rect(w - 2 * r, h - 2 * r, w, h), 0f, 90f, false)
            lineTo(r, h)
            arcTo(androidx.compose.ui.geometry.Rect(0f, h - 2 * r, 2 * r, h), 90f, 90f, false)
            lineTo(0f, r)
            arcTo(androidx.compose.ui.geometry.Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
            close()
        }
        val measure = PathMeasure().apply { setPath(edge, false) }
        val length = measure.length
        val line = Path()
        val halo = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = android.graphics.BlurMaskFilter(NOTICE_GLOW.toPx(), android.graphics.BlurMaskFilter.Blur.OUTER)
        }
        val soft = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = NOTICE_TRACE_W.toPx() * 3f
            strokeCap = android.graphics.Paint.Cap.ROUND
            maskFilter = android.graphics.BlurMaskFilter(NOTICE_TRACE_W.toPx() * 2f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        val stroke = Stroke(NOTICE_TRACE_W.toPx(), cap = StrokeCap.Round)
        onDrawWithContent {
            val a = shown.value
            if (a > 0.001f) {
                halo.color = glow.copy(alpha = glow.alpha * a).toArgb()
                drawIntoCanvas { it.nativeCanvas.drawPath(edge.asAndroidPath(), halo) }
            }
            drawContent()
            if (a > 0.001f && run.value > 0f) {
                val half = length / 2f * run.value
                line.reset()
                measure.getSegment(0f, half, line, true)
                measure.getSegment(length - half, length, line, true)
                soft.color = trace.copy(alpha = trace.alpha * a * 0.5f).toArgb()
                drawIntoCanvas { it.nativeCanvas.drawPath(line.asAndroidPath(), soft) }
                drawPath(line, trace.copy(alpha = trace.alpha * a), style = stroke)
            }
        }
    }
}

/**
 * The notice card's colours (rc7, owner: "100% colour 17 type … 100% identical for every theme"): ColorOS's light card,
 * or its dark one when the phone is in dark mode, never the theme's. rc9, measured from the owner's screenshots:
 * [glass] is the wash over the blurred app (white at 58 % or grey at 50 %, so the app shows through; the grey a little
 * thicker than ColorOS's ~40 % so white words still read over a light photo), [card] the solid card where
 * there's no live blur (Android 11 and older, low-RAM phones, live blur off, tests), the words in one ink with the time
 * softer, [pill] a film over the glass, and the light [rimTop] and [rimBottom] along the top and bottom edges only.
 */
@androidx.compose.runtime.Immutable
internal class NoticeColors(val glass: Color, val card: Color, val title: Color, val text: Color, val time: Color,
    val pill: Color, val handle: Color, val rimTop: Color, val rimBottom: Color,
    /** rc10: how much a bright page behind is toned down before the wash ([rememberFrost]'s tame): only the dark card. */
    val tame: Float = 0f,
    /** rc10: a held button's glow and the line round its edge ([pressGlow]). */
    val glow: Color = Color.Transparent, val trace: Color = Color.Transparent)

internal val NoticeLight = NoticeColors(glass = Color(0x94F7F7F8), card = Color(0xFFF4F4F6), title = Color(0xE6000000), text = Color(0xDE000000),
    time = Color(0x8C000000), pill = Color(0x12000000), handle = Color(0x29000000), rimTop = Color(0x8CFFFFFF), rimBottom = Color(0x80FFFFFF),
    glow = Color(0xCCFFFFFF), trace = Color(0xF2FFFFFF))
internal val NoticeDark = NoticeColors(glass = Color(0x80686868), card = Color(0xFF353537), title = Color(0xFFFFFFFF), text = Color(0xF2FFFFFF),
    time = Color(0x8CFFFFFF), pill = Color(0x1AFFFFFF), handle = Color(0x91FFFFFF), rimTop = Color(0x3DFFFFFF), rimBottom = Color(0x47FFFFFF),
    tame = 0.6f, glow = Color(0x40FFFFFF), trace = Color(0xD9FFFFFF))

/**
 * rc9: the card's sizes, measured from the owner's ColorOS 16/17 screenshots (a 375 dp card on a 411 dp screen). The
 * card: [NOTICE_RADIUS] corners, the words [NOTICE_TOP] from the top, the handle [NOTICE_BOTTOM] from the bottom; the
 * icon [NOTICE_ICON], [NOTICE_TEXT_GAP] before the words; pills [NOTICE_PILL_HEIGHT] high, [NOTICE_PILL_GAP] under the
 * message, [NOTICE_PILL_SPACE] apart, starting [NOTICE_PILL_INSET] in; the call card's tile and buttons [NOTICE_CALL].
 */
internal val NOTICE_RADIUS = 24.dp
internal val NOTICE_TOP = 13.dp
internal val NOTICE_BOTTOM = 7.dp
internal val NOTICE_ICON = 36.dp
internal val NOTICE_ICON_DROP = 3.dp
internal val NOTICE_TEXT_GAP = 14.dp
/** Between the title's and the message's (trimmed) line boxes: their baselines 21 dp apart, as measured. */
internal val NOTICE_LINE_GAP = 2.5.dp
internal val NOTICE_PILL_HEIGHT = 31.dp
internal val NOTICE_PILL_PAD = 14.dp
internal val NOTICE_PILL_GAP = 17.dp
internal val NOTICE_PILL_SPACE = 14.dp
internal val NOTICE_PILL_INSET = 45.dp
internal val NOTICE_HANDLE_W = 40.dp
internal val NOTICE_HANDLE_ROOM = 6.dp
/** rc11: how far a card without buttons brings its words and tile down from the handle's room, to sit in its middle. */
internal val NOTICE_CENTRE_DROP = 4.dp
internal val NOTICE_CALL = 47.dp
internal val NOTICE_CALL_TOP = 10.dp
internal val NOTICE_CALL_BOTTOM = 8.dp
internal val NOTICE_CALL_TEXT_GAP = 10.dp
internal val NOTICE_ARROW_GAP = 6.dp
internal val NOTICE_ARROW_BOX = 12.dp
internal val NOTICE_ARROW_W = 9.dp
internal val NOTICE_ARROW_H = 4.5.dp
internal val NOTICE_ARROW_LINE = 1.4.dp

/** ColorOS's soft red and green call buttons and their white glyph (rc9, from the owner's screenshot). */
internal val NOTICE_DECLINE = Color(0xFFE66A5E)
internal val NOTICE_ACCEPT = Color(0xFF5DBA80)
internal val NOTICE_CALL_INK = Color(0xEBFFFFFF)

/**
 * rc9: ColorOS's glass, measured: a Gaussian blur of about 7 dp (rc10, owner: "increase backdrop blur substantially":
 * about 14 dp, [NOTICE_BLUR] radius, taking in what's around the card too) with the colours behind boosted
 * ([NOTICE_VIVID]) so they still show through the wash, the [NOTICE_RIM] hairline of light, and a soft grey shadow
 * ([NOTICE_SHADOW]; no coloured glow).
 */
internal val NOTICE_BLUR = 24.dp
internal const val NOTICE_VIVID = 1.8f
internal val NOTICE_RIM = 1.dp
internal val NOTICE_SHADOW = 10.dp
/** rc11.1: the card's shadow drawn outside it ([glassShadow]): how far below it, and how dark. */
internal val NOTICE_SHADOW_DROP = 4.dp
internal val NOTICE_SHADOW_INK = Color(0x2E000000)

/** rc10: the card's motion, from the owner's recording of ColorOS's heads-up ([noticeEnter], [dragToDismiss]). */
internal const val NOTICE_ENTER_DAMPING = 0.7f
internal const val NOTICE_ENTER_STIFFNESS = 150f
internal const val NOTICE_LEAVE_MS = 260
internal val NOTICE_FLING = 500.dp
internal const val NOTICE_FAR = 0.6f
internal const val NOTICE_GONE = 1.15f
internal const val NOTICE_FLY_MS = 400
internal const val NOTICE_BACK_MS = 150

/** rc10: a held button's glow ([pressGlow]): its spread, the line round its edge, and how fast each comes and goes. */
internal val NOTICE_GLOW = 7.dp
internal val NOTICE_TRACE_W = 1.2.dp
internal const val NOTICE_GLOW_IN_MS = 90
internal const val NOTICE_TRACE_MS = 420
internal const val NOTICE_GLOW_OUT_MS = 280
internal const val NOTICE_CALL_GLOW = 0.6f
internal val NOTICE_CALL_TRACE = Color(0xCCFFFFFF)

/**
 * The card's glass (rc9): with live blur, the app behind blurred ([NOTICE_BLUR], [NOTICE_VIVID]) under the even [NoticeColors.glass]
 * wash; without it, the solid [NoticeColors.card]. Then the hairline of light along the top and bottom edges, fading out
 * round the corners, none down the sides (as on ColorOS).
 */
private fun Modifier.noticeGlass(shape: Shape, n: NoticeColors): Modifier = composed {
    val frost = rememberFrost(blur = NOTICE_BLUR, saturation = NOTICE_VIVID, spread = true, tame = n.tame)
    this.frostPin(frost).drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val edge = (NOTICE_RADIUS.toPx() / size.height.coerceAtLeast(1f)).coerceIn(0f, 0.5f)
        val light = Brush.verticalGradient(0f to n.rimTop, edge to Color.Transparent, (1f - edge) to Color.Transparent, 1f to n.rimBottom)
        val rim = Stroke(NOTICE_RIM.toPx() * 2f)
        onDrawBehind {
            if (frost != null) drawFrost(frost, path, n.glass) else drawPath(path, n.card)
            clipPath(path) { drawPath(path, light, style = rim) }
        }
    }
}

/**
 * rc8: the fill and ink of the card's icon tile: the theme's accent and its ink, or the other way round when the accent
 * hardly stands out from the card (a white accent on the light card, a black one on the dark card).
 */
@Composable
internal fun noticeAccent(): Pair<Color, Color> {
    val accent = QeftoColors.Accent; val ink = QeftoColors.OnAccent
    return if (contrastRatio(accent, LocalNotice.current.card) >= NOTICE_ACCENT_CONTRAST) accent to ink else ink to accent
}

/** How far the accent must stand out from the card to fill its icon tile (otherwise its ink does). */
internal const val NOTICE_ACCENT_CONTRAST = 1.5f

/** The phone's dark mode picks the card, as on ColorOS; QEFTO's theme doesn't. */
@Composable
internal fun noticeColors(): NoticeColors = if (androidx.compose.foundation.isSystemInDarkTheme()) NoticeDark else NoticeLight

internal val LocalNotice = staticCompositionLocalOf { NoticeLight }

/** The card's words: the phone's own font at ColorOS's sizes (rc9: measured), never the theme's fonts; nothing bold. */
internal object NoticeType {
    val title = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp)
    val text = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 20.5.sp)
    val time = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 18.sp)
    val pill = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 18.sp)
}

/** "Just now", then "2 min ago", for a card shown since [key] came. */
@Composable
internal fun shownAgo(key: Any?): String {
    val since = remember(key) { android.os.SystemClock.elapsedRealtime() }
    var now by remember(key) { androidx.compose.runtime.mutableLongStateOf(since) }
    LaunchedEffect(key) { while (true) { delay(30_000); now = android.os.SystemClock.elapsedRealtime() } }
    val minutes = (now - since) / 60_000
    return if (minutes < 1) "Just now" else "$minutes min ago"
}

internal fun contrastRatio(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}
