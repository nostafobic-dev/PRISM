package dev.nostafobic.prism.design

import androidx.annotation.DrawableRes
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.lerp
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
import dev.nostafobic.prism.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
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
 * the top as one frosted card (rc7: ColorOS 17's own card, the same in every theme): a tile whose glyph says what
 * happened, a bold title, a softer line, its action as a pill, and a handle. A newer message morphs into the card already showing (glyph and words
 * change in place with a small bounce). Swipe it up or aside to put it away; it goes by itself after a few seconds.
 */
@Composable
fun GlassToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val current = state.current
    if (current != null) LaunchedEffect(current.id) { delay(if (current.action != null) 6_000 else 3_800); state.dismiss(current.id) }
    // The last message stays on the card while it leaves.
    var last by remember { mutableStateOf(current) }
    if (current != null) last = current
    val reduced = rememberReducedMotion()
    AnimatedVisibility(current != null, modifier.fillMaxWidth(),
        enter = if (reduced) fadeIn(snap()) else
            slideInVertically(spring(dampingRatio = 0.74f, stiffness = 380f)) { -it - 80 } + fadeIn(tween(140)) +
                scaleIn(spring(dampingRatio = 0.7f, stiffness = 380f), initialScale = 0.9f),
        exit = if (reduced) fadeOut(snap()) else slideOutVertically(tween(220)) { -it - 80 } + fadeOut(tween(180))) {
        val shown = last ?: return@AnimatedVisibility
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            FloatingCard(bounceKey = shown.id, onDismiss = { state.dismiss(shown.id) },
                modifier = Modifier.shadowSafeFade(this@AnimatedVisibility)) {
                AnimatedContent(shown, contentKey = { it.id }, label = "Toast", transitionSpec = {
                    (fadeIn(tween(160, delayMillis = 40)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 520f), initialScale = 0.92f)) togetherWith
                        (fadeOut(tween(100)) + scaleOut(tween(120), targetScale = 0.96f)) using
                        SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.8f, stiffness = 520f) }
                }) { m -> ToastContent(m, act = { m.onAction?.invoke(); state.dismiss(m.id) }) }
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
 * The inside of a notice card, laid out like ColorOS 17's notifications (rc7, owner: "make it 100% colour 17 type
 * notification, and everything should be 100% identical for every theme"): the icon tile, the bold title with "Just
 * now" at its side (and an arrow that opens text cut short), the message under it, and the answers: pills in a
 * row under it, or, for an accept-or-decline question, two round buttons at its side, like a call (rc8: in the theme's
 * colours).
 */
@Composable
internal fun NoticeBody(@DrawableRes icon: Int, error: Boolean, key: Any?, title: String, text: String?, actions: List<NoticeAction>,
    modifier: Modifier = Modifier) {
    val n = LocalNotice.current
    val call = actions.size == 2 && actions.any { it.accept } && actions.any { it.decline }
    var open by remember(key) { mutableStateOf(false) }
    var more by remember(key) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val alone = text.isNullOrBlank()
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = if (call || alone) Alignment.CenterVertically else Alignment.Top) {
            GlyphTile(icon, error)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    // One line, as on ColorOS, unless it's all the card says.
                    PrismText(title, Modifier.weight(1f), style = NoticeType.title, color = n.title, maxLines = if (alone) 2 else 1)
                    // A call-like question leaves the time out, as ColorOS does, so its title has room.
                    if (!call) PrismText(shownAgo(key), style = NoticeType.time, color = n.time, maxLines = 1)
                    if (more || open) Box(Modifier.size(28.dp).clip(RoundedCornerShape(50))
                        .prismClickable(label = if (open) "Show less" else "Show more", shape = RoundedCornerShape(50)) { open = !open },
                        contentAlignment = Alignment.Center) {
                        PrismIcon(R.drawable.ic_chevron, null, Modifier.graphicsLayer { rotationZ = if (open) -90f else 90f }, size = 16.dp, tint = n.time)
                    }
                }
                if (!text.isNullOrBlank()) PrismText(text, style = NoticeType.text, color = n.text, maxLines = if (open) 12 else 2,
                    onTextLayout = { if (!open) more = it.hasVisualOverflow })
            }
            if (call) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                actions.sortedBy { it.accept }.forEach { a -> CallButton(a) }
            }
        }
        if (!call && actions.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            actions.forEach { a -> NoticePill(a.label, Modifier.weight(1f), onClick = a.onClick) }
        }
    }
}

/**
 * ColorOS's round answer for a call-like question, named for TalkBack. rc8 (owner: "use the theme colour preset as colour
 * notification button"): the theme's accent to accept ([noticeAccent]), its red (Critical) to decline ([noticeDecline]).
 */
@Composable
private fun CallButton(a: NoticeAction) {
    val round = RoundedCornerShape(50)
    Box(Modifier.size(44.dp).clip(round).prismClickable(label = a.label, shape = round, onClick = a.onClick)
        .background(if (a.accept) noticeAccent().first else noticeDecline().first, round), contentAlignment = Alignment.Center) {
        PrismIcon(a.icon, a.label, size = 22.dp, tint = if (a.accept) noticeAccent().second else noticeDecline().second)
    }
}

/**
 * The card's icon, in a rounded tile like an app icon on ColorOS (rc7): a glyph that says what happened. rc8: on the
 * theme's accent, or its red (Critical) for an error.
 */
@Composable
internal fun GlyphTile(@DrawableRes icon: Int, error: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(40.dp).background(if (error) PrismColors.Critical else noticeAccent().first, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center) {
        PrismIcon(icon, null, size = 22.dp, tint = if (error) Color.White else noticeAccent().second)
    }
}

/**
 * The floating card toasts and notices share (rc4; rc7 a ColorOS 17 card): ColorOS's light or dark card colour
 * ([NoticeColors]) over the blurred app, thinning towards the bottom, with a light rim and a soft glow in the theme's
 * accent (rc8, [noticeGlass]; it's the only frosted glass left in PRISM), a big radius and a handle at the bottom. Drag
 * it sideways with the finger; let go past the line (to either side) and it flies off and [onDismiss] runs; otherwise
 * it springs back. rc8
 * (owner's recording: a tap meant to swipe it away dragged it up and down): it only ever moves left or right, and a
 * drag up or down isn't taken by the card at all. Each new [bounceKey] gives it a small bounce, the newest taking the
 * place of the one showing.
 */
@Composable
internal fun FloatingCard(bounceKey: Any?, onDismiss: () -> Unit, modifier: Modifier = Modifier,
    dismissLabel: String = "Dismiss", content: @Composable ColumnScope.() -> Unit) {
    val n = noticeColors()
    val shape = RoundedCornerShape(28.dp)
    val glow = PrismColors.Accent
    val below = PrismColors.Background
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val dismiss by rememberUpdatedState(onDismiss)
    val drag = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val pop = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(bounceKey) {
        drag.snapTo(Offset.Zero)
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        pop.snapTo(0.95f); pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
    }
    // The card's own icons and words, whatever the theme and icon style.
    androidx.compose.runtime.CompositionLocalProvider(LocalNotice provides n, LocalIconStyle provides IconStyle.Prism) {
        Column(
            modifier.widthIn(max = 520.dp).fillMaxWidth()
                .graphicsLayer {
                    translationX = drag.value.x
                    alpha = (1f - abs(drag.value.x) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    scaleX = pop.value; scaleY = pop.value
                }
                .pointerInput(Unit) { dragToDismiss(drag, scope, view) { dismiss() } }
                .shadow(22.dp, shape, clip = false, ambientColor = glow.copy(alpha = NOTICE_GLOW), spotColor = glow.copy(alpha = NOTICE_GLOW))
                .noticeGlass(shape, n.card, below)
                .border(1.dp, Brush.verticalGradient(listOf(n.rimTop, n.rim, n.rimBottom)), shape)
                .semantics { customActions = listOf(CustomAccessibilityAction(dismissLabel) { dismiss(); true }) }
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
            // The handle: it says the card can be swiped away.
            Box(Modifier.align(Alignment.CenterHorizontally).size(32.dp, 4.dp).background(n.handle, RoundedCornerShape(50)))
        }
    }
}

/** Drags [drag] sideways with the finger (rc8: never up or down); past the line, far to a side, the card flies off. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.dragToDismiss(
    drag: Animatable<Offset, AnimationVector2D>, scope: kotlinx.coroutines.CoroutineScope, view: android.view.View, gone: () -> Unit) {
    val line = 64.dp.toPx()
    detectHorizontalDragGestures(
        onDragEnd = {
            scope.launch {
                if (abs(drag.value.x) > line * 1.5f) {
                    PrismHaptics.tick(view)
                    drag.animateTo(Offset(if (drag.value.x > 0) size.width * 1.2f else -size.width * 1.2f, 0f), tween(160))
                    gone()
                } else drag.animateTo(Offset.Zero, spring(dampingRatio = 0.7f, stiffness = 500f))
            }
        },
        onDragCancel = { scope.launch { drag.animateTo(Offset.Zero) } },
    ) { change, amount -> change.consume(); scope.launch { drag.snapTo(Offset(drag.value.x + amount, 0f)) } }
}

/**
 * An answer on a notice card: a pill with its word in the middle, like ColorOS's notification buttons (rc7). rc8: in the
 * theme's accent ([noticeAccent]).
 */
@Composable
internal fun NoticePill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val pill = RoundedCornerShape(50)
    Box(modifier.heightIn(min = 40.dp).clip(pill).prismClickable(label = label, shape = pill, onClick = onClick)
        .background(noticeAccent().first, pill).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        PrismText(label, style = NoticeType.pill, color = noticeAccent().second, maxLines = 1)
    }
}

/**
 * The notice card's colours (rc7, owner: "100% colour 17 type … 100% identical for every theme"): ColorOS 17's light
 * card, or its dark one when the phone is in dark mode, never the theme's. rc8: its buttons, icon tile and glow take
 * the theme's colours (owner), and the light rim is [rimTop] at the top and [rimBottom] at the bottom.
 */
@androidx.compose.runtime.Immutable
internal class NoticeColors(val card: Color, val title: Color, val text: Color, val time: Color,
    val handle: Color, val rim: Color, val rimTop: Color, val rimBottom: Color)

internal val NoticeLight = NoticeColors(card = Color(0xFFF4F4F6), title = Color(0xE6000000), text = Color(0x99000000), time = Color(0x73000000),
    handle = Color(0x2E000000), rim = Color(0x0F000000),
    rimTop = Color(0xE6FFFFFF), rimBottom = Color(0xB3FFFFFF))
internal val NoticeDark = NoticeColors(card = Color(0xFF2A2A2C), title = Color(0xF2FFFFFF), text = Color(0xA6FFFFFF), time = Color(0x80FFFFFF),
    handle = Color(0x40FFFFFF), rim = Color(0x14FFFFFF),
    rimTop = Color(0x47FFFFFF), rimBottom = Color(0x33FFFFFF))

/**
 * rc8 (owner: "add blur and glow effect on the notification"), from ColorOS 17's call card: with live blur, the card
 * colour lies [NOTICE_TOP] thick at the top and [NOTICE_BOTTOM] at the bottom over the blurred app, which shows through
 * in its own colours, more towards the lower edge. Without live blur the card is solid and the theme's backdrop colour
 * rises from its lower half up to [NOTICE_RISE]. [NOTICE_GLOW] is the soft halo in the theme's accent around it.
 */
internal const val NOTICE_TOP = 0.9f
internal const val NOTICE_BOTTOM = 0.55f
internal const val NOTICE_RISE = 0.35f
internal const val NOTICE_GLOW = 0.5f

/** The card's glass (see [NOTICE_TOP]): blurred app in its own colours under a wash that thins towards the bottom. */
private fun Modifier.noticeGlass(shape: Shape, card: Color, below: Color): Modifier = composed {
    val frost = rememberFrost()
    if (frost == null) return@composed this.drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val rise = Brush.verticalGradient(0.5f to Color.Transparent, 1f to below.copy(alpha = NOTICE_RISE))
        onDrawBehind { drawPath(path, card); drawPath(path, rise) }
    }
    this.frostPlace(frost).drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val wash = Brush.verticalGradient(0f to card.copy(alpha = NOTICE_TOP), 1f to card.copy(alpha = NOTICE_BOTTOM))
        onDrawBehind { drawFrost(frost, path, Color.Transparent); drawPath(path, wash) }
    }
}

/**
 * rc8: the fill and ink of the card's buttons and icon tile: the theme's accent and its ink, or the other way round when
 * the accent hardly stands out from the card (a white accent on the light card, a black one on the dark card).
 */
@Composable
internal fun noticeAccent(): Pair<Color, Color> {
    val accent = PrismColors.Accent; val ink = PrismColors.OnAccent
    return if (contrastRatio(accent, LocalNotice.current.card) >= NOTICE_ACCENT_CONTRAST) accent to ink else ink to accent
}

/** How far the accent must stand out from the card to fill its buttons (otherwise its ink does). */
internal const val NOTICE_ACCENT_CONTRAST = 1.5f

/**
 * rc8: the decline button's fill and glyph: the theme's red (Critical) with a white glyph, or, when the accent button
 * beside it is red too (Sorbet's crimson), a grey button with a red glyph, so yes and no never look alike.
 */
@Composable
internal fun noticeDecline(): Pair<Color, Color> {
    val red = PrismColors.Critical
    val accept = noticeAccent().first
    val alike = abs(accept.red - red.red) + abs(accept.green - red.green) + abs(accept.blue - red.blue) < NOTICE_ALIKE
    return if (alike) LocalNotice.current.title.copy(alpha = 0.1f) to red else red to Color.White
}

/** How close (summed RGB distance) the accept fill may come to the theme's red before declining turns grey. */
internal const val NOTICE_ALIKE = 0.6f

/** The phone's dark mode picks the card, as on ColorOS; PRISM's theme doesn't. */
@Composable
internal fun noticeColors(): NoticeColors = if (androidx.compose.foundation.isSystemInDarkTheme()) NoticeDark else NoticeLight

internal val LocalNotice = staticCompositionLocalOf { NoticeLight }

/** The card's words: the phone's own font at ColorOS's sizes, never the theme's fonts. */
internal object NoticeType {
    val title = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp)
    val text = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp)
    val time = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
    val pill = TextStyle(fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp)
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
