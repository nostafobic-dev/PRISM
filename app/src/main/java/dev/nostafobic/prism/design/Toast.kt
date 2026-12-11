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
import androidx.compose.foundation.gestures.detectDragGestures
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
import dev.nostafobic.prism.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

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
 * the top as one frosted card in the theme's colours: a tile whose glyph says what happened, a bold title, a softer
 * line, its action as a pill, and a handle. A newer message morphs into the card already showing (glyph and words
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
            FloatingCard(bounceKey = shown.id, error = shown.error, onDismiss = { state.dismiss(shown.id) },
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

/** One message: the glyph tile, the title and its line, and the action pill. */
@Composable
private fun ToastContent(m: ToastMessage, act: () -> Unit) {
    val p = Prism.palette
    val (title, line) = m.parts
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
        GlyphTile(m.mark.icon, m.error, key = m.id)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(title, style = Prism.type.headline, color = p.ink, maxLines = 2)
            if (line != null) PrismText(line, style = Prism.type.callout, color = p.secondary, maxLines = 3)
        }
        if (m.action != null) NoticePill(m.action, primary = true, onClick = act)
    }
}

/**
 * The card's glyph in a rounded tile (rc4): the theme's colour on a light wash of it, the error colour for errors. It
 * pops in each time the message changes, and an error's tile shakes.
 */
@Composable
internal fun GlyphTile(@DrawableRes icon: Int, error: Boolean, key: Any?, modifier: Modifier = Modifier) {
    val p = Prism.palette
    val ink = remember(p, error) { glyphInk(p, error) }
    val pop = remember(key) { Animatable(0f) }
    val shake = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        pop.snapTo(0f); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f))
        if (error) for (x in listOf(5f, -4f, 3f, -2f, 0f)) shake.animateTo(x, spring(dampingRatio = 0.4f, stiffness = 2200f))
    }
    val tile = RoundedCornerShape(14.dp)
    Box(modifier.size(44.dp).graphicsLayer { translationX = shake.value * density }
        .background(lerp(toastSurface(p), ink, if (p.dark) 0.2f else 0.13f), tile), contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { val s = 0.55f + 0.45f * pop.value; scaleX = s; scaleY = s; rotationZ = (1f - pop.value) * -30f; alpha = pop.value.coerceIn(0f, 1f) }) {
            PrismIcon(icon, null, size = 21.dp, tint = ink)
        }
    }
}

/**
 * The floating card toasts and notices share (rc4, the owner's ColorOS 17 floating notifications): frosted theme
 * glass with a light rim and a soft shadow, rounded like a notification, and a handle at the bottom. Drag it with the
 * finger; let go past the line (up, or to either side) and it flies off and [onDismiss] runs; otherwise it springs
 * back. Each new [bounceKey] gives it a small bounce, the newest taking the place of the one showing.
 */
@Composable
internal fun FloatingCard(bounceKey: Any?, onDismiss: () -> Unit, modifier: Modifier = Modifier, error: Boolean = false,
    dismissLabel: String = "Dismiss", content: @Composable ColumnScope.() -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(28.dp)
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
    val rim = if (error) p.fault.copy(alpha = 0.6f) else if (p.dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.7f)
    Column(
        modifier.widthIn(max = 520.dp).fillMaxWidth()
            .graphicsLayer {
                translationX = drag.value.x
                translationY = drag.value.y.coerceAtMost(0f) + drag.value.y.coerceAtLeast(0f) * 0.2f
                alpha = (1f - abs(drag.value.x) / size.width.coerceAtLeast(1f) - (-drag.value.y).coerceAtLeast(0f) / 320f).coerceIn(0f, 1f)
                scaleX = pop.value; scaleY = pop.value
            }
            .pointerInput(Unit) { dragToDismiss(drag, scope, view) { dismiss() } }
            .shadow(24.dp, shape, clip = false, ambientColor = Color(0x2E000000), spotColor = Color(0x40000000))
            .frost(shape, toastSurface(p))
            .border(1.dp, Brush.verticalGradient(listOf(rim, rim.copy(alpha = rim.alpha * 0.25f))), shape)
            .semantics { customActions = listOf(CustomAccessibilityAction(dismissLabel) { dismiss(); true }) }
            .padding(start = PrismSpace.m, end = PrismSpace.m, top = PrismSpace.m, bottom = PrismSpace.s),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
    ) {
        content()
        // The handle: it says the card can be swiped away.
        Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).background(p.ink.copy(alpha = 0.16f), RoundedCornerShape(50)))
    }
}

/** Drags [drag] with the finger; past the line (a third of the way up, or far to a side) the card flies off. */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.dragToDismiss(
    drag: Animatable<Offset, AnimationVector2D>, scope: kotlinx.coroutines.CoroutineScope, view: android.view.View, gone: () -> Unit) {
    val line = 64.dp.toPx()
    detectDragGestures(
        onDragEnd = {
            scope.launch {
                val side = abs(drag.value.x) > line * 1.5f
                if (side || drag.value.y < -line / 2) {
                    PrismHaptics.tick(view)
                    if (side) drag.animateTo(Offset(if (drag.value.x > 0) size.width * 1.2f else -size.width * 1.2f, drag.value.y), tween(160))
                    gone()
                } else drag.animateTo(Offset.Zero, spring(dampingRatio = 0.7f, stiffness = 500f))
            }
        },
        onDragCancel = { scope.launch { drag.animateTo(Offset.Zero) } },
    ) { change, amount -> change.consume(); scope.launch { drag.snapTo(drag.value + amount) } }
}

/**
 * An answer on a card, as a pill (rc4): [primary] in the theme's accent, [danger] in a wash of the error colour, the
 * others in the theme's well. [icon] goes before the word when given.
 */
@Composable
internal fun NoticePill(label: String, modifier: Modifier = Modifier, primary: Boolean = false, danger: Boolean = false,
    @DrawableRes icon: Int? = null, onClick: () -> Unit) {
    val p = Prism.palette
    val pill = RoundedCornerShape(50)
    val (fill, ink) = when {
        primary -> p.accent to p.onAccent
        danger -> lerp(toastSurface(p), p.fault, if (p.dark) 0.22f else 0.12f) to p.fault
        else -> lerp(toastSurface(p), p.ink, 0.08f) to p.ink
    }
    Row(modifier.heightIn(min = 40.dp).clip(pill).prismClickable(label = label, shape = pill, onClick = onClick)
        .background(fill, pill).padding(horizontal = PrismSpace.l),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) PrismIcon(icon, null, size = 16.dp, tint = ink)
        PrismText(label, style = Prism.type.label, color = ink, maxLines = 1)
    }
}

/** The toast's own colour (beta80): the theme's card, lifted a step toward its text on dark themes so it stands off the cards below. */
internal fun toastSurface(p: PrismPalette): Color =
    if (p.dark) lerp(p.surface, p.ink, 0.07f) else p.surface

/**
 * The glyph's colour on the card (rc4): the theme's accent where it reads on the card (3:1), else its next colour that
 * does, else its text colour; for errors its strong red, else its error colour.
 */
internal fun glyphInk(p: PrismPalette, error: Boolean): Color {
    val card = toastSurface(p)
    val tries = if (error) listOf(p.critical, p.fault) else listOf(p.accent, p.blue, p.violet, p.orange, p.rose)
    return tries.firstOrNull { contrastRatio(it, card) >= 3f } ?: if (error) p.fault else p.ink
}

internal fun contrastRatio(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}
