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

/** The spring every page change uses: no bounce, quick but plainly visible. */
private val pageSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 340f)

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
    forward: (from: S, to: S) -> Boolean = { _, _ -> true }, content: @Composable (S) -> Unit) {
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
            PageFrame({ direction.forward }, pinHeader) { content(state) }
        }
    }
}

/** Moves a page during a change: in from its side, or out to the other. Read in the draw phase only. */
@Composable
fun AnimatedVisibilityScope.PageFrame(forward: () -> Boolean, pinHeader: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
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
        translationX = offset()
    }) {
        if (pin != null) CompositionLocalProvider(LocalHeaderPin provides pin) { content() } else content()
    }
}
