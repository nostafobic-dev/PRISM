// Design kit › accounts (rc33, N-307): the ring in an account's colour, the swipe that switches accounts on an account
// photo (as Google's apps), and the compact account chip the cloud's pages carry. See docs/SKELETON.md › 7.

package dev.nostafobic.qefto.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

/**
 * rc33 (owner's suggestion 3, N-307): a ring in an account's colour ([QeftoColors.account]) round a round photo, with a
 * small gap so the photo's own edge still reads. Null draws nothing and keeps the size.
 */
fun Modifier.accountRing(color: Color?, width: Dp = ACCOUNT_RING, gap: Dp = ACCOUNT_RING_GAP): Modifier =
    if (color == null) this else this.border(width, color, CircleShape).padding(width + gap)

/** The ring round an account photo and the gap inside it. */
val ACCOUNT_RING = 2.dp
val ACCOUNT_RING_GAP = 1.5.dp

/** How far a finger goes before a swipe on an account photo switches accounts. */
val SWIPE_STEP = 22.dp
/** How far the photo slides out (and the next one in from the other side) when it switches. */
val SWIPE_TRAVEL = 26.dp

/** Where a swiped account photo is ([swipeToSwitch] moves it, [swipeShown] draws it there). */
@Stable
class SwipeSwitch {
    internal val offset = Animatable(Offset.Zero, Offset.VectorConverter)
    /** Where the photo is now, in px (tests). */
    val at: Offset get() = offset.value
}

@Composable
fun rememberSwipeSwitch(): SwipeSwitch = remember { SwipeSwitch() }

/**
 * rc33 (owner: "swipe account bar (upper right corner) to switch accounts like google", N-305/N-307): reads a swipe on
 * this element, sideways or up and down. The photo follows the finger ([swipeShown], read at draw), and past
 * [SWIPE_STEP] slides out the way the finger went while [onStep] switches: +1 (left or down) for the next account, -1
 * (right or up) for the one before; it returns whether it switched. The next photo then slides in from the other side
 * with a tick. Shorter swipes spring back. A tap is left to the element's own click; TalkBack gets "Next account" and
 * "Previous account" actions.
 */
fun Modifier.swipeToSwitch(state: SwipeSwitch, enabled: Boolean, onStep: (Int) -> Boolean): Modifier = if (!enabled) this else composed {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val step = with(density) { SWIPE_STEP.toPx() }
    val travel = with(density) { SWIPE_TRAVEL.toPx() }
    val stepNow by rememberUpdatedState(onStep)
    val settle = spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = Offset(0.1f, 0.1f))
    this.semantics {
        customActions = listOf(
            CustomAccessibilityAction(tr("Next account")) { stepNow(1) },
            CustomAccessibilityAction(tr("Previous account")) { stepNow(-1) },
        )
    }.pointerInput(state) {
        var drag = Offset.Zero
        detectDragGestures(
            onDragStart = { drag = Offset.Zero },
            onDragCancel = { scope.launch { state.offset.animateTo(Offset.Zero, settle) } },
            onDragEnd = {
                val sideways = abs(drag.x) >= abs(drag.y)
                val along = if (sideways) drag.x else drag.y
                scope.launch {
                    if (abs(along) < step) { state.offset.animateTo(Offset.Zero, settle); return@launch }
                    val axis = if (sideways) Offset(1f, 0f) else Offset(0f, 1f)
                    val way = sign(along)
                    val next = if (sideways) (if (along < 0) 1 else -1) else (if (along > 0) 1 else -1)
                    state.offset.animateTo(axis * (way * travel), tween(90))
                    if (stepNow(next)) {
                        QeftoHaptics.tick(view)
                        state.offset.snapTo(axis * (-way * travel))
                    }
                    state.offset.animateTo(Offset.Zero, settle)
                }
            },
        ) { change, amount ->
            change.consume()
            drag += amount
            // The photo follows the finger along the swipe's main way, more and more slowly up to SWIPE_TRAVEL.
            val pulled = if (abs(drag.x) >= abs(drag.y)) Offset(travel * tanh(drag.x / travel), 0f) else Offset(0f, travel * tanh(drag.y / travel))
            scope.launch { state.offset.snapTo(pulled) }
        }
    }
}

/** Draws the swiped photo where [state] has it, fading as it leaves (read at draw, so a swipe recomposes nothing). */
fun Modifier.swipeShown(state: SwipeSwitch): Modifier = this.graphicsLayer {
    val at = state.offset.value
    translationX = at.x
    translationY = at.y
    val gone = (maxOf(abs(at.x), abs(at.y)) / (SWIPE_TRAVEL.toPx() * 1.15f)).coerceIn(0f, 1f)
    alpha = 1f - gone * 0.85f
}

/**
 * rc33 (N-305 Part B, N-307): the compact account chip at the top of the cloud's pages (Files, a folder, a kind,
 * Search, Backup): the account's photo (or [initials]) 32 dp in a ring of its colour, with a small switch mark; 48 dp
 * to touch. A tap does [onClick] (the next account, or a small menu with more than two); with [onStep] a swipe on it
 * switches too ([swipeToSwitch]).
 */
@Composable
fun AccountChip(photo: ImageBitmap?, initials: String, ring: Color, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    problem: Boolean = false, onStep: ((Int) -> Boolean)? = null) {
    val source = remember { MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = LocalView.current
    val swipe = rememberSwipeSwitch()
    // 2.1.0 buttons (N-340): the photo stays round (a person's picture); a tap tints the circle round it, no ring or squish.
    Box(
        modifier.size(MinTouch)
            .swipeToSwitch(swipe, enabled = onStep != null) { onStep?.invoke(it) == true }
            .buttonFeedback(press, CircleShape, QeftoColors.White)
            .clickable(source, null, onClickLabel = label, role = Role.Button) { QeftoHaptics.tapped(view, onClick) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(ACCOUNT_CHIP).swipeShown(swipe)) {
            // Initials in the theme's ink on its well (the account colours under small text would fall below 4.5:1).
            Box(Modifier.fillMaxSize().accountRing(ring).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
                if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else QeftoText(initials, style = Qefto.type.caption, color = QeftoColors.White, maxLines = 1)
            }
            // The switch mark (or the problem mark) at the photo's corner, on the page's colour so it stands apart.
            val mark = 15.dp
            if (problem) CriticalBadge(Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp), mark)
            else Box(Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp).size(mark).clip(CircleShape).background(QeftoColors.Background)
                .padding(1.5.dp).clip(CircleShape).background(ring), contentAlignment = Alignment.Center) {
                // White on every account colour is at least 3.4:1 (a mark, not text).
                QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_swap, null, size = 9.dp, tint = Color.White)
            }
        }
    }
}

/** The account chip's photo. */
val ACCOUNT_CHIP = 32.dp
