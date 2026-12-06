package dev.nostafobic.prism.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/*
 * One page motion for the whole app (owner, beta63 → beta64: "a little bit laggy and choppy... make me thinking,
 * what just happened... something I can really see animate... seamless, refined and fluid").
 *
 * Pages move side by side, like turning pages: the new one slides in from the side it lies on (the tab to the right
 * comes from the right; going deeper comes from the right, going back from the left) while the old one slides out the
 * other way. Both stay solid; the app's backdrop stays still behind them. Only each page's layer moves (no redrawing),
 * on a critically damped spring, so it's smooth and settles without a bounce. In a tab with views (SubTabs) the title
 * and switch stay where they are (beta60) and only what's below them moves ([HeaderPin]).
 */

/** About how long a page change takes to settle. */
const val PageChangeMs = 480

/**
 * How a change moves. [Push]: deeper pages and views, side by side across the whole width (beta64). [Glide]: tabs
 * (beta73, owner: switching tabs looked "linear"): the new page glides in from its tab's side over a short way, growing
 * from 96.5 % and fading in, while the old one drifts the other way, settles back a little and fades out first, so the
 * change has depth instead of two pages sliding by at one speed. Both on the motion style's page spring.
 */
enum class PageMotion { Push, Glide }

/** Glide: how far each page travels (share of the width), where it scales from or to, and when it fades. */
private object Glide {
    const val IN = 0.18f
    const val OUT = 0.1f
    const val IN_SCALE = 0.965f
    const val OUT_SCALE = 0.98f
    /**
     * The leaving page is gone after this part of its move; the arriving one fades in from [IN_FROM] to [IN_FADE] of its,
     * so the two barely overlap (no double image of both titles).
     */
    const val OUT_FADE = 0.3f
    const val IN_FROM = 0.2f
    const val IN_FADE = 0.72f
}

/** 0 at [from] or before, 1 at [to] or after, smooth in between. */
private fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The spring every page change uses: no bounce, quick but plainly visible (beta70: the chosen motion style's). */
private val pageSpring get() = PrismStyle.motion.page<Float>()

/** How the next change goes: forward (the new page comes from the right) or back (from the left). */
private class PageDirection { var forward = true }

/**
 * Keeps a page's title and switch still while its view changes (SubTabs). [LargeTitle] reads it and cancels the page's
 * sideways move. Each page's scroll area still clips it to that page's edges, so the leaving view shows its title on
 * one side of the moving seam and the arriving view on the other: together the title and switch look whole and still.
 */
@Stable
class HeaderPin(val offset: () -> Float)

val LocalHeaderPin = compositionLocalOf<HeaderPin?> { null }

/**
 * Shows [target]'s page and moves between pages with PRISM's page motion. [forward] says whether a change from one
 * state to another goes forward (the new page comes from the right). [pinHeader]: the pages' titles stay still.
 */
@Composable
fun <S> PageSwitch(target: S, modifier: Modifier = Modifier, label: String = "Page", pinHeader: Boolean = false,
    motion: PageMotion = PageMotion.Push, forward: (from: S, to: S) -> Boolean = { _, _ -> true }, content: @Composable (S) -> Unit) {
    val direction = remember { PageDirection() }
    // Only the first page's rows ease in (as a page appears); a page changed to moves in as a whole instead.
    val first = remember { target }
    val entrance = LocalEntrance.current
    AnimatedContent(target, modifier, transitionSpec = {
        direction.forward = forward(initialState, targetState)
        // The leaving page stays (alpha 1) until the motion settles; PageFrame moves both.
        ContentTransform(EnterTransition.None, fadeOut(tween(PageChangeMs + 120), targetAlpha = 1f), sizeTransform = SizeTransform(clip = false))
    }, label = label) { state ->
        CompositionLocalProvider(LocalEntrance provides if (state == first) entrance else null) {
            PageFrame({ direction.forward }, pinHeader, motion = motion) { content(state) }
        }
    }
}

/** Moves a page during a change: in from its side, or out to the other. Read in the draw phase only. */
@Composable
fun AnimatedVisibilityScope.PageFrame(forward: () -> Boolean, pinHeader: Boolean, modifier: Modifier = Modifier,
    motion: PageMotion = PageMotion.Push, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    val shown = transition.animateFloat(transitionSpec = { if (reduced) snap() else pageSpring }, label = "Page change") { state ->
        if (state == EnterExitState.Visible) 1f else 0f
    }
    val width = remember { FloatArray(1) }
    val scope = this
    // Where this page is now, in pixels from its place: + to the right, - to the left.
    val offset = remember {
        {
            val side = if (forward()) 1f else -1f
            val away = (1f - shown.value) * width[0]
            if (scope.transition.targetState == EnterExitState.PostExit) -side * away else side * away
        }
    }
    val pin = remember(pinHeader) { if (pinHeader) HeaderPin(offset) else null }
    Box(modifier.fillMaxSize().graphicsLayer {
        width[0] = size.width
        if (motion == PageMotion.Push || pin != null) { translationX = offset(); return@graphicsLayer }
        // Glide: how far along this page's own move is (0 where it starts, 1 settled or gone), past 1 on a springy style.
        val leaving = scope.transition.targetState == EnterExitState.PostExit
        val side = if (forward()) 1f else -1f
        val along = if (leaving) 1f - shown.value else shown.value
        if (leaving) {
            translationX = -side * along * size.width * Glide.OUT
            val s = 1f - (1f - Glide.OUT_SCALE) * along.coerceIn(0f, 1f)
            scaleX = s; scaleY = s
            alpha = 1f - smooth(0f, Glide.OUT_FADE, along)
        } else {
            translationX = side * (1f - along) * size.width * Glide.IN
            val s = Glide.IN_SCALE + (1f - Glide.IN_SCALE) * along
            scaleX = s; scaleY = s
            alpha = smooth(Glide.IN_FROM, Glide.IN_FADE, along)
        }
    }) {
        if (pin != null) CompositionLocalProvider(LocalHeaderPin provides pin) { content() } else content()
    }
}
