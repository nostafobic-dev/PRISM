package dev.nostafobic.prism.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * An in-app notification (beta59, owner): something that comes up on its own, like files sent to this phone, slides
 * down from the top as a small card instead of a window in the middle of the screen, so whatever you're doing on any
 * side goes on. Its buttons answer it; swiping it up or aside, or its ×, puts it off ([onLater]).
 *
 * [key] says which notice it is: null hides the card, a new key drops the next one in. Windows the user opens
 * themselves (a menu, a code, a confirmation) stay [GlassDialog]s.
 */
/**
 * beta98 (owner: "some notification type confirmation (like file accept confirmation in the hub) is too big. Can you make
 * a compact version? With a minimalistic design according to the theme preset"): an answer on a compact banner. A
 * [primary] one is a small pill with its word (Accept, Copy, Watch); the others are small round icons (Decline, Open).
 */
class BannerAction(@param:DrawableRes val icon: Int, val label: String, val primary: Boolean = false, val danger: Boolean = false, val onClick: () -> Unit)

@Composable
fun TopBanner(
    key: Any?,
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
    laterLabel: String = "Later",
    /** beta98: with answers here the banner is compact: one line of title, a short detail, the answers at its side. */
    actions: List<BannerAction>? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val view = LocalView.current
    val reduced = rememberReducedMotion()
    LaunchedEffect(key) { if (key != null) PrismHaptics.tick(view) }
    AnimatedVisibility(key != null, modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = PrismSpace.l, vertical = PrismSpace.s),
        enter = slideInVertically(if (reduced) tween(0) else spring(dampingRatio = 0.78f, stiffness = 420f)) { -it - 48 } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(if (reduced) 0 else 200)) { -it - 48 } + fadeOut(tween(160))) {
        AnimatedContent(Triple(key, title, detail), transitionSpec = {
            (slideInVertically(spring(dampingRatio = 0.8f, stiffness = 480f)) { -it / 3 } + fadeIn(tween(180, delayMillis = 60))) togetherWith
                (fadeOut(tween(120))) using SizeTransform(clip = false)
        }, contentKey = { it.first }, label = "Banner") { (_, shownTitle, shownDetail) ->
            BannerCard(icon, shownTitle, shownDetail, onLater, laterLabel, actions, content)
        }
    }
}

@Composable
private fun BannerCard(@DrawableRes icon: Int, title: String, detail: String, onLater: () -> Unit, laterLabel: String,
    actions: List<BannerAction>?, content: @Composable ColumnScope.() -> Unit) {
    val compact = actions != null
    val shape = if (compact) RoundedCornerShape(24.dp) else RoundedCornerShape(PrismRadius.card)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val later by rememberUpdatedState(onLater)
    // Dragged with the finger; let go past the line and it flies off that way, otherwise it springs back.
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth()
                .graphicsLayer {
                    translationX = x.value; translationY = y.value.coerceAtMost(0f) + y.value.coerceAtLeast(0f) * 0.2f
                    alpha = (1f - abs(x.value) / (size.width.coerceAtLeast(1f)) - (-y.value).coerceAtLeast(0f) / 400f).coerceIn(0f, 1f)
                }
                .pointerInput(Unit) {
                    val line = 96.dp.toPx()
                    detectDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val gone = abs(x.value) > line || y.value < -line / 2
                                if (gone) {
                                    PrismHaptics.tick(view)
                                    if (abs(x.value) > line) x.animateTo(if (x.value > 0) size.width * 1.2f else -size.width * 1.2f, tween(160))
                                    else y.animateTo(-size.height * 1.5f, tween(160))
                                    later()
                                    x.snapTo(0f); y.snapTo(0f)
                                } else {
                                    launch { x.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f)) }
                                    y.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 500f))
                                }
                            }
                        },
                        onDragCancel = { scope.launch { launch { x.animateTo(0f) }; y.animateTo(0f) } },
                    ) { change, drag ->
                        change.consume()
                        scope.launch { x.snapTo(x.value + drag.x); y.snapTo(y.value + drag.y) }
                    }
                }
                .shadow(22.dp, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x44000000))
                .glass(shape, Prism.glass, solid = true)
                .semantics {
                    paneTitle = title
                    liveRegion = LiveRegionMode.Polite
                    customActions = listOf(CustomAccessibilityAction(laterLabel) { later(); true })
                }
                .padding(if (compact) PrismSpace.m else PrismSpace.l),
            verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) PrismSpace.s + 2.dp else PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(if (compact) 34.dp else 40.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                    PrismIcon(icon, null, size = if (compact) 17.dp else 20.dp, tint = PrismColors.White)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                    PrismText(title, style = if (compact) Prism.type.label else Prism.type.headline, maxLines = if (compact) 1 else Int.MAX_VALUE)
                    if (compact) PrismText(detail, style = Prism.type.caption, color = PrismColors.Muted, maxLines = 2) else Note(detail)
                }
                if (actions == null) GlassIconButton(dev.nostafobic.prism.R.drawable.ic_close, laterLabel, later)
                else actions.forEach { a -> BannerActionButton(a) }
            }
            if (!compact) content()
        }
    }
}

/** One answer on a compact banner: a pill with its word, or a small round icon. */
@Composable
private fun BannerActionButton(action: BannerAction) {
    val p = Prism.palette
    val pill = RoundedCornerShape(50)
    if (action.primary) Row(Modifier.heightIn(min = 36.dp).clip(pill)
        .prismClickable(label = action.label, shape = pill, onClick = action.onClick)
        .background(PrismColors.Accent, pill).padding(horizontal = PrismSpace.m),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        PrismIcon(action.icon, null, size = 15.dp, tint = PrismColors.OnAccent)
        PrismText(action.label, style = Prism.type.label, color = PrismColors.OnAccent, maxLines = 1)
    }
    else Box(Modifier.size(36.dp).clip(CircleShape)
        .prismClickable(label = action.label, shape = CircleShape, onClick = action.onClick)
        .background(p.well, CircleShape).semantics { contentDescription = action.label }, contentAlignment = Alignment.Center) {
        PrismIcon(action.icon, null, size = 16.dp, tint = if (action.danger) p.fault else p.ink)
    }
}
