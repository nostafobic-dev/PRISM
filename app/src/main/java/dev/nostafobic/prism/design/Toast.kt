package dev.nostafobic.prism.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput

data class ToastMessage(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null,
    val error: Boolean = false, val id: Long = System.nanoTime())

/**
 * Replaces Material snackbars: a short message, with an optional action. beta98: several can show at once, stacked
 * ([stack], oldest first, at most three); [current] is the newest.
 */
@Stable
class ToastState {
    var stack by mutableStateOf<List<ToastMessage>>(emptyList())
        private set
    val current: ToastMessage? get() = stack.lastOrNull()

    fun show(text: String, action: String? = null, error: Boolean = false, onAction: (() -> Unit)? = null) {
        stack = (stack + ToastMessage(text, action, onAction, error)).takeLast(3)
    }

    /** Puts the newest away. */
    fun dismiss() { stack = stack.dropLast(1) }

    fun dismiss(id: Long) { stack = stack.filter { it.id != id } }
}

val LocalToast = staticCompositionLocalOf { ToastState() }

/**
 * beta98 (owner: "I don't like the toast message idea inside the app… make every toast message like an iOS 27 type
 * notification … minimalistic … according to the theme preset"; chose the theme glass banner): a message drops in from
 * the top as a frosted card in the theme's colours: its mark (a drawn tick, or a red cross that shakes), one line, and
 * its action. Swipe it up or aside to put it away; it goes by itself after a few seconds. A new one while one shows
 * comes in on top and the others slide down under it (three at most).
 */
@Composable
fun GlassToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val stack = state.stack
    // Each message keeps its own time.
    stack.forEach { m ->
        androidx.compose.runtime.key(m.id) {
            LaunchedEffect(m.id) { delay(if (m.action != null) 6_000 else 3_500); state.dismiss(m.id) }
        }
    }
    // What's on screen, including what's on its way out.
    val shown = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<ToastMessage>() }
    val seen = androidx.compose.runtime.remember { HashMap<Long, androidx.compose.animation.core.MutableTransitionState<Boolean>>() }
    LaunchedEffect(stack) {
        stack.forEach { m -> if (m.id !in seen) { seen[m.id] = androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true }; shown += m } }
        shown.forEach { m -> if (stack.none { it.id == m.id }) seen[m.id]?.targetState = false }
    }
    val reduced = rememberReducedMotion()
    // Newest on top; the others slide down under it.
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        shown.asReversed().forEach { m ->
            val visible = seen[m.id] ?: return@forEach
            androidx.compose.runtime.key(m.id) {
                // Gone once its exit has played.
                LaunchedEffect(visible.targetState) {
                    if (!visible.targetState) { androidx.compose.runtime.snapshotFlow { visible.isIdle && !visible.currentState }.first { it }; shown.remove(m); seen.remove(m.id) }
                }
                val drag = androidx.compose.runtime.remember(m.id) { androidx.compose.animation.core.Animatable(Offset.Zero, Offset.VectorConverter) }
                AnimatedVisibility(visible,
                    enter = if (reduced) androidx.compose.animation.fadeIn(androidx.compose.animation.core.snap()) else
                        androidx.compose.animation.expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f), expandFrom = Alignment.Top) +
                        slideInVertically(spring(dampingRatio = 0.78f, stiffness = 420f)) { -it - 60 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(140)),
                    exit = if (reduced) androidx.compose.animation.fadeOut(androidx.compose.animation.core.snap()) else
                        androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(240), shrinkTowards = Alignment.Top) +
                        slideOutVertically(androidx.compose.animation.core.tween(220)) { -it } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180))) {
                    Box(Modifier.padding(bottom = PrismSpace.s).graphicsLayer {
                        // The finger's drag: up or aside puts it away.
                        translationY = drag.value.y.coerceAtMost(0f) + drag.value.y.coerceAtLeast(0f) * 0.2f
                        translationX = drag.value.x
                        alpha = (1f - kotlin.math.abs(drag.value.x) / size.width.coerceAtLeast(1f) - (-drag.value.y).coerceAtLeast(0f) / 300f).coerceIn(0f, 1f)
                    }) {
                        ToastCard(m, drag, dismiss = { state.dismiss(m.id) }, act = { m.onAction?.invoke(); state.dismiss(m.id) })
                    }
                }
            }
        }
    }
}

/** One message as a banner card; [depth] is how far behind the newest it is (0 in front). */
@Composable
private fun androidx.compose.animation.AnimatedVisibilityScope.ToastCard(shown: ToastMessage,
    drag: androidx.compose.animation.core.Animatable<Offset, androidx.compose.animation.core.AnimationVector2D>, dismiss: () -> Unit, act: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val p = Prism.palette
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val shake = androidx.compose.runtime.remember(shown.id) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(shown.id) {
        if (shown.error) for (x in listOf(10f, -8f, 6f, -4f, 2f, 0f)) shake.animateTo(x, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 2200f))
    }
    Row(
        Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(min = 56.dp)
            .graphicsLayer { translationX = shake.value * density }
            .pointerInput(shown.id) {
                val line = 64.dp.toPx()
                detectDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (kotlin.math.abs(drag.value.x) > line * 1.5f || drag.value.y < -line / 2) { PrismHaptics.tick(view); dismiss() }
                            else drag.animateTo(Offset.Zero, spring(dampingRatio = 0.7f, stiffness = 500f))
                        }
                    },
                    onDragCancel = { scope.launch { drag.animateTo(Offset.Zero) } },
                ) { change, amount -> change.consume(); scope.launch { drag.snapTo(drag.value + amount) } }
            }
            .shadowSafeFade(this)
            .shadow(18.dp, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x44000000))
            // The theme's card colour, a step lifted on dark themes (beta80: it reads on every theme), with a hairline
            // edge: the error colour for errors.
            .background(toastSurface(p), shape)
            .border(1.dp, if (shown.error) p.fault.copy(alpha = 0.7f) else androidx.compose.ui.graphics.lerp(p.line, p.ink, 0.12f), shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = PrismSpace.m, end = PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // beta27/78: a tick drawn in when something worked; a cross on the theme's strong red when it didn't.
        val mark = androidx.compose.runtime.remember(shown.id) { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(shown.id) { mark.snapTo(0f); mark.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 420f)) }
        if (shown.error) Box(Modifier.size(26.dp).graphicsLayer { val m = mark.value; scaleX = m; scaleY = m; rotationZ = (1f - m) * -90f }
            .background(p.critical, CircleShape), contentAlignment = Alignment.Center) {
            PrismIcon(dev.nostafobic.prism.R.drawable.ic_close, null, size = 15.dp, tint = Color.White)
        }
        else DrawnCheck(true, Modifier.size(26.dp), color = p.accent, ink = p.onAccent, label = null)
        PrismText(shown.text, Modifier.weight(1f).padding(vertical = PrismSpace.m), style = Prism.type.callout, color = p.ink, maxLines = 3)
        val pill = RoundedCornerShape(50)
        if (shown.action != null) Box(Modifier.heightIn(min = 40.dp).clip(pill).prismClickable(label = shown.action, shape = pill, onClick = act)
            .background(p.well, pill).padding(horizontal = PrismSpace.l), contentAlignment = Alignment.Center) {
            PrismText(shown.action, style = Prism.type.label, color = p.ink)
        }
    }
}

/** The toast's own colour (beta80): the theme's card, lifted a step toward its text on dark themes so it stands off the cards below. */
internal fun toastSurface(p: PrismPalette): Color =
    if (p.dark) androidx.compose.ui.graphics.lerp(p.surface, p.ink, 0.07f) else p.surface
