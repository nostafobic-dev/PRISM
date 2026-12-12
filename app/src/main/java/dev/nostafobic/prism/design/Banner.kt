package dev.nostafobic.prism.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
 * pills under it, and a handle. rc7: ColorOS 17's own card, the same in every theme; an accept-or-decline question
 * gets a red and a green round button at its side, like a call. [framed] false when a frame above already keeps it
 * clear of the status bar and edges.
 */
/**
 * beta98 (owner: "make a compact version"): an answer on the banner. rc7: a grey pill with its word; a [primary] one
 * with a [danger] one beside it (Accept and Decline) are the card's green and red round buttons instead.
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
    // rc9: ColorOS's margins (measured): 18 dp at the sides, 10 dp under the status bar, 8 dp between stacked cards.
    val frame = if (framed) Modifier.statusBarsPadding().padding(start = NOTICE_SIDE, end = NOTICE_SIDE, top = NOTICE_UNDER_BAR, bottom = PrismSpace.s)
        else Modifier.padding(bottom = PrismSpace.s)
    AnimatedVisibility(key != null, modifier.fillMaxWidth().then(frame), enter = noticeEnter(reduced), exit = noticeExit(reduced)) {
        val now = shown[0] ?: return@AnimatedVisibility
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            FloatingCard(bounceKey = now.key, onDismiss = onLater, dismissLabel = laterLabel, modifier = Modifier.shadowSafeFade(this@AnimatedVisibility)) {
                AnimatedContent(now, contentKey = { it.key }, label = "Banner", transitionSpec = { noticeSwap() }) { it.Content() }
            }
        }
    }
}

/** rc9: the floating cards' margins at the screen's sides and under the status bar (measured from ColorOS). */
internal val NOTICE_SIDE = PrismSpace.l + PrismSpace.xxs
internal val NOTICE_UNDER_BAR = PrismSpace.s + PrismSpace.xxs

/** One notice as the card shows it (rc7: the ColorOS 17 card's body, [NoticeBody]). */
private class Shown(val key: Any, @param:DrawableRes val icon: Int, val title: String, val detail: String, val actions: List<BannerAction>?,
    val extra: @Composable ColumnScope.() -> Unit) {
    @Composable
    fun Content() {
        Column(Modifier.fillMaxWidth().semantics {
            paneTitle = title
            liveRegion = LiveRegionMode.Polite
        }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NoticeBody(icon, error = false, key = key, title = title, text = detail,
                actions = actions.orEmpty().map { a -> NoticeAction(a.icon, a.label, accept = a.primary, decline = a.danger, onClick = a.onClick) })
            extra()
        }
    }
}
