package dev.nostafobic.prism.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max

/*
 * One motion for every page change (beta63, owner: "add some motion graphics while switching pages, keep it identical
 * all over the app"). The new page opens as a circle from where the finger tapped (the tab, the switch, the row) and
 * spreads over the old one, with a thin ring at its edge. Nothing fades out and back in, and what both pages share
 * (the top bar, a title, a switch) stays still, because the edge passes over the same picture (beta60). Going back
 * closes the page into the spot it came from. Used for tabs, views (SubTabs) and going deeper.
 */

/** How long a page change takes. */
const val PageChangeMs = 440

/** How the next page change goes: [back] closes the page on top instead of opening a new one. */
private class PageDirection { var back = false }

/**
 * Shows [target]'s page, and moves between pages with PRISM's page motion. [back] says, for a change from one state to
 * another, whether it goes back (the page closes) rather than forward (a page opens).
 */
@Composable
fun <S> PageSwitch(target: S, modifier: Modifier = Modifier, label: String = "Page", back: (from: S, to: S) -> Boolean = { _, _ -> false },
    content: @Composable (S) -> Unit) {
    val direction = remember { PageDirection() }
    // Only the first page's rows ease in (as a page appears); a page changed to opens with this motion instead.
    val first = remember { target }
    val entrance = LocalEntrance.current
    AnimatedContent(target, modifier, transitionSpec = {
        direction.back = back(initialState, targetState)
        pageChange(direction.back)
    }, label = label) { state ->
        androidx.compose.runtime.CompositionLocalProvider(LocalEntrance provides if (state == first) entrance else null) {
            PageFrame({ direction.back }) { content(state) }
        }
    }
}

/**
 * The transition for a page change: both pages stay in place for its length and [PageFrame] draws the motion. The
 * page that opens is drawn on top; going back, the page that closes is.
 */
fun pageChange(back: Boolean): ContentTransform =
    // The page that leaves stays as it is (alpha 1) for the change's length, under or over the one arriving.
    ContentTransform(EnterTransition.None, fadeOut(tween(PageChangeMs), targetAlpha = 1f),
        targetContentZIndex = if (back) -1f else 1f, sizeTransform = SizeTransform(clip = false))

/** Draws a page during a change: the page on top as a growing (or, going back, shrinking) circle from the tap. */
@Composable
fun AnimatedVisibilityScope.PageFrame(back: () -> Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    val fly = LocalFlyFx.current
    val ink = Prism.palette.ink
    val shown by transition.animateFloat(
        transitionSpec = { if (reduced) snap() else tween(PageChangeMs, easing = FastOutSlowInEasing) },
        label = "Page change",
    ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
    val leaving = transition.targetState == EnterExitState.PostExit
    // Where it starts: the finger, when it went down just now; otherwise the middle (a back gesture, a link).
    val from = remember(leaving) {
        if (android.os.SystemClock.uptimeMillis() - fly.touchedAt < 900) fly.lastTouch else null
    }
    var at by remember { mutableStateOf(Offset.Zero) }
    var window by remember { mutableStateOf(Size.Zero) }
    val palette = LocalPalette.current
    val spectrum = Prism.spectrum
    Box(modifier.fillMaxSize().onGloballyPositioned { at = it.positionInRoot(); window = it.findRootCoordinates().size.toSize() }.drawWithContent {
        val p = shown
        val onTop = if (back()) leaving else !leaving
        if (!onTop || p >= 1f) { drawContent(); return@drawWithContent }
        val center = from?.minus(at) ?: Offset(size.width / 2f, size.height / 2f)
        val reach = max(max(hypot(center.x, center.y), hypot(size.width - center.x, center.y)),
            max(hypot(center.x, size.height - center.y), hypot(size.width - center.x, size.height - center.y)))
        val radius = reach * p
        if (radius <= 0f) return@drawWithContent
        clipPath(Path().apply { addOval(Rect(center, radius)) }) {
            // Pages are drawn on the app's backdrop; the opening page brings that backdrop (the same, placed as on the
            // window) inside its circle, so the old page doesn't show through it.
            translate(-at.x, -at.y) { paintField(spectrum, palette, if (window == Size.Zero) size else window) }
            this@drawWithContent.drawContent()
        }
        // The edge: a thin ring that's clearest as the page starts to open and gone as it fills the screen.
        val edge = 1f - p
        drawCircle(ink.copy(alpha = 0.16f * edge), radius = radius, center = center, style = Stroke(1.5.dp.toPx()))
        drawCircle(ink.copy(alpha = 0.05f * edge), radius = radius + 6.dp.toPx(), center = center, style = Stroke(6.dp.toPx()))
    }) { content() }
}
