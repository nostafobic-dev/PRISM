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
import androidx.compose.animation.scaleIn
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import android.os.SystemClock
import kotlinx.coroutines.delay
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
 * side goes on. Its buttons answer it; swiping it up or aside puts it off ([onLater]).
 *
 * [key] says which notice it is: null hides the card, a new key morphs the card into the next one. Windows the user
 * opens themselves (a menu, a code, a confirmation) stay [GlassDialog]s.
 *
 * rc4 (owner: "in-app notices too", like ColorOS 17's floating notifications): the same frosted card as the toasts
 * ([FloatingCard]): the notice's glyph in a tile, a bold title with "Just now" at its side, the message, its answers as
 * pills under it, and a handle. [framed] false when a frame above already keeps it clear of the status bar and edges.
 */
/**
 * beta98 (owner: "make a compact version"): an answer on the banner. rc4: every answer is a pill with its word; a
 * [primary] one in the theme's accent (Accept, Copy, Watch), a [danger] one in a wash of red (Decline).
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
    /** beta98: with answers here the banner is compact: one line of title, a short detail, the answers under it. */
    actions: List<BannerAction>? = null,
    framed: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val view = LocalView.current
    val reduced = rememberReducedMotion()
    LaunchedEffect(key) { if (key != null) PrismHaptics.tick(view) }
    // What the card shows stays while it leaves.
    val shown = remember { arrayOfNulls<Shown>(1) }
    if (key != null) shown[0] = Shown(key, icon, title, detail, actions, content)
    val frame = if (framed) Modifier.statusBarsPadding().padding(horizontal = PrismSpace.l, vertical = PrismSpace.s) else Modifier.padding(bottom = PrismSpace.s)
    AnimatedVisibility(key != null, modifier.fillMaxWidth().then(frame),
        enter = if (reduced) fadeIn(tween(0)) else slideInVertically(spring(dampingRatio = 0.74f, stiffness = 380f)) { -it - 80 } + fadeIn(tween(160)) +
            scaleIn(spring(dampingRatio = 0.7f, stiffness = 380f), initialScale = 0.9f),
        exit = slideOutVertically(tween(if (reduced) 0 else 220)) { -it - 80 } + fadeOut(tween(160))) {
        val now = shown[0] ?: return@AnimatedVisibility
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            FloatingCard(bounceKey = now.key, onDismiss = onLater, dismissLabel = laterLabel, modifier = Modifier.shadowSafeFade(this@AnimatedVisibility)) {
                AnimatedContent(now, contentKey = { it.key }, label = "Banner", transitionSpec = {
                    (fadeIn(tween(160, delayMillis = 40)) + scaleIn(spring(dampingRatio = 0.6f, stiffness = 520f), initialScale = 0.92f)) togetherWith
                        fadeOut(tween(100)) using SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.8f, stiffness = 520f) }
                }) { it.Content(onLater, laterLabel) }
            }
        }
    }
}

/** One notice as the card shows it. */
private class Shown(val key: Any, @param:DrawableRes val icon: Int, val title: String, val detail: String, val actions: List<BannerAction>?,
    val extra: @Composable ColumnScope.() -> Unit) {
    @Composable
    fun Content(onLater: () -> Unit, laterLabel: String) {
        val p = Prism.palette
        val compact = actions != null
        Column(Modifier.fillMaxWidth().semantics {
            paneTitle = title
            liveRegion = LiveRegionMode.Polite
        }, verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                GlyphTile(icon, error = false, key = key)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                        PrismText(title, Modifier.weight(1f), style = Prism.type.headline, color = p.ink, maxLines = if (compact) 1 else 2)
                        PrismText(shownAgo(key), style = Prism.type.caption, color = p.muted, maxLines = 1)
                    }
                    PrismText(detail, style = Prism.type.callout, color = p.secondary, maxLines = if (compact) 2 else Int.MAX_VALUE)
                }
                if (!compact) GlassIconButton(dev.nostafobic.prism.R.drawable.ic_close, laterLabel, onLater)
            }
            if (!actions.isNullOrEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                actions.forEach { a -> NoticePill(a.label, Modifier.weight(1f), primary = a.primary, danger = a.danger, icon = a.icon, onClick = a.onClick) }
            }
            if (!compact) extra()
        }
    }
}

/** "Just now", then "2 min ago", for a notice shown since [key] came. */
@Composable
private fun shownAgo(key: Any?): String {
    val since = remember(key) { SystemClock.elapsedRealtime() }
    var now by remember(key) { mutableLongStateOf(since) }
    LaunchedEffect(key) { while (true) { delay(30_000); now = SystemClock.elapsedRealtime() } }
    val minutes = (now - since) / 60_000
    return if (minutes < 1) "Just now" else "$minutes min ago"
}
