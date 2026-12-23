package dev.nostafobic.qefto.design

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
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import kotlinx.coroutines.launch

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
 * [Open] (376): what a lock or a permission stands before (the Safe, the cloud once it's signed in): forward, the page in
 * front comes nearer and fades, and what's behind it comes up; back, it closes in front of what was open.
 */
enum class PageMotion { Push, Glide, Open }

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

/** Open: how large the page in front is when it's gone, and the one behind before it's there. They fade as [Glide]'s do. */
private object Open {
    const val NEAR = 1.06f
    const val FAR = 0.94f
}

/** 0 at [from] or before, 1 at [to] or after, smooth in between. */
internal fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The spring every page change uses: no bounce, quick but plainly visible (beta70: the chosen motion style's). */
private val pageSpring get() = QeftoStyle.motion.page<Float>()

/**
 * rc30: the same spring for a page's 0…1 share of the way. It settles to under half a pixel instead of jumping the last
 * 1 % of the width (≈ 11 px on the owner's phone) in the final frame: the "tiny stutter before ending" (FINE_SETTLE).
 */
private val pageShare get() = QeftoStyle.motion.finePage()

/** How the next change goes: forward (the new page comes from the right) or back (from the left). */
private class PageDirection { var forward = true }

/**
 * Keeps a page's title and switch still while its view changes (SubTabs). beta78 (owner's recordings: the switch and
 * the title were cut while the views slid, and the switch sat at two heights): [LargeTitle] tells where its switch
 * ends ([header]), and [PageFrame] draws the page in two parts: the band down to there in place, everything below it
 * moved. Nothing is counter-moved inside the page any more, so its scroll area can't clip the title or the switch, and
 * only the arriving view's band is drawn, so there is one switch, never two.
 */
@Stable
class HeaderPin(val offset: () -> Float) {
    /** Where the page and its header are laid out; read when drawing. */
    internal var page: androidx.compose.ui.layout.LayoutCoordinates? = null
    private val marks = ArrayList<androidx.compose.ui.layout.LayoutCoordinates>(2)

    /**
     * Where the still band ends (its bottom). rc6: a view whose own pages move under one switch (Share → Send's places)
     * has a page arriving and one leaving, each telling it; the latest still laid out counts, so the band doesn't drop
     * to nothing when the page that told it last goes.
     */
    var header: androidx.compose.ui.layout.LayoutCoordinates?
        get() = marks.lastOrNull { it.isAttached }
        set(value) {
            marks.removeAll { !it.isAttached || it === value }
            if (value != null) marks += value
        }

    /** The band's bottom in the page's own coordinates, a little below the switch so its shadow isn't cut; 0 without one. */
    internal fun band(extra: Float): Float {
        val p = page ?: return 0f
        val h = header ?: return 0f
        if (!p.isAttached || !h.isAttached) return 0f
        return (p.localPositionOf(h, androidx.compose.ui.geometry.Offset(0f, h.size.height.toFloat())).y + extra).coerceAtLeast(0f)
    }
}

val LocalHeaderPin = compositionLocalOf<HeaderPin?> { null }

/**
 * 375 (N-381): the page around as something drawn over the whole app sees it (the picture viewer), so that can go with
 * the page when it leaves. Both are read while drawing: [corner] is where the page is on screen now, null once it's
 * gone; [shown] is how much of it shows ([LocalPageShown]).
 */
@Stable
class PagePlace internal constructor(val shown: () -> Float) {
    internal var at: androidx.compose.ui.layout.LayoutCoordinates? = null
    fun corner(): androidx.compose.ui.geometry.Offset? = at?.takeIf { it.isAttached }?.localToRoot(androidx.compose.ui.geometry.Offset.Zero)
}

/** The innermost page of a [PageSwitch] around; null outside one. */
val LocalPagePlace = staticCompositionLocalOf<PagePlace?> { null }

/**
 * Swiping between pages (beta76, owner: "add the swipe move feature all over the app"). [can] says whether there's a
 * page that way (forward: the next one, brought by a swipe to the left); [go] moves there. With [rubberBand] the page
 * still gives a little under the finger at the ends and springs back (the tabs, the outermost pages); without it a
 * swipe with no page that way is left to the pages around this one, so a view's last page hands it on to the next tab.
 */
class PageSwipe(val can: (forward: Boolean) -> Boolean, val go: (forward: Boolean) -> Unit, val rubberBand: Boolean = false)

/** How far a swipe must go (share of the width), or how fast, to change the page; how much the page follows the finger. */
private object Swipe {
    const val COMMIT = 0.22f
    val FLING = 800.dp
    const val FOLLOW = 0.5f
    const val EDGE = 0.16f
}

/**
 * Shows [target]'s page and moves between pages with QEFTO's page motion. [forward] says whether a change from one
 * state to another goes forward (the new page comes from the right). [pinHeader]: the pages' titles stay still.
 * [swipe]: a sideways swipe moves to the next or previous page; the page follows the finger, and anything inside that
 * scrolls or drags sideways itself (a slider, a horizontal list) keeps its gesture.
 */
@Composable
fun <S> PageSwitch(target: S, modifier: Modifier = Modifier, label: String = "Page", pinHeader: Boolean = false,
    motion: PageMotion = PageMotion.Push, swipe: PageSwipe? = null, forward: (from: S, to: S) -> Boolean = { _, _ -> true },
    content: @Composable (S) -> Unit) {
    val direction = remember { PageDirection() }
    // Only the first page's rows ease in (as a page appears); a page changed to moves in as a whole instead.
    val first = remember { target }
    val entrance = LocalEntrance.current
    val drag = remember { Animatable(0f) }
    val latest = rememberUpdatedState(swipe)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val reduced = rememberReducedMotion()
    val gestures = if (swipe == null) Modifier else Modifier.pointerInput(Unit) {
        val tracker = VelocityTracker()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val pages = latest.value ?: return@awaitEachGesture
            var forwardSwipe = false
            var edge = false
            // A sideways move this switch can use: a page that way, or the rubber band. Otherwise it's left unclaimed
            // for the switch around this one; a child that scrolls sideways claims it first and this one lets go.
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                val f = over < 0
                val can = pages.can(f)
                if (can || pages.rubberBand) { forwardSwipe = f; edge = !can; change.consume() }
            } ?: return@awaitEachGesture
            tracker.resetTracking()
            tracker.addPosition(start.uptimeMillis, start.position)
            var total = 0f
            scope.launch { drag.stop() }
            val ended = horizontalDrag(start.id) { change ->
                total += change.positionChange().x
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
                val toward = if (forwardSwipe) total.coerceAtMost(0f) else total.coerceAtLeast(0f)
                scope.launch { drag.snapTo(toward * if (edge) Swipe.EDGE else Swipe.FOLLOW) }
            }
            val speed = tracker.calculateVelocity().x
            val far = kotlin.math.abs(total) > size.width * Swipe.COMMIT && (total < 0) == forwardSwipe
            val flung = kotlin.math.abs(speed) > Swipe.FLING.toPx() && (speed < 0) == forwardSwipe
            val now = latest.value
            if (ended && !edge && (far || flung) && now != null && now.can(forwardSwipe)) {
                QeftoHaptics.select(view)
                now.go(forwardSwipe)
            }
            scope.launch { drag.animateTo(0f, if (reduced) snap() else pageSpring) }
        }
    }
    AnimatedContent(target, modifier.then(gestures), transitionSpec = {
        direction.forward = forward(initialState, targetState)
        // The leaving page stays (alpha 1) until the motion settles; PageFrame moves both.
        ContentTransform(EnterTransition.None, fadeOut(tween(PageChangeMs + 120), targetAlpha = 1f), sizeTransform = SizeTransform(clip = false))
    }, label = label) { state ->
        CompositionLocalProvider(LocalEntrance provides if (state == first) entrance else null) {
            PageFrame({ direction.forward }, pinHeader, motion = motion, drag = { drag.value }) { content(state) }
        }
    }
}

/** Moves a page during a change: in from its side, or out to the other. Read in the draw phase only. */
@Composable
fun AnimatedVisibilityScope.PageFrame(forward: () -> Boolean, pinHeader: Boolean, modifier: Modifier = Modifier,
    motion: PageMotion = PageMotion.Push, drag: () -> Float = { 0f }, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    val shown = transition.animateFloat(transitionSpec = { if (reduced) snap() else pageShare }, label = "Page change") { state ->
        if (state == EnterExitState.Visible) 1f else 0f
    }
    val width = remember { FloatArray(1) }
    val scope = this
    // Where this page is now, in pixels from its place: + to the right, - to the left.
    val offset = remember {
        {
            val side = if (forward()) 1f else -1f
            val away = (1f - shown.value) * width[0]
            (if (scope.transition.targetState == EnterExitState.PostExit) -side * away else side * away) + drag()
        }
    }
    val pin = remember(pinHeader) { if (pinHeader) HeaderPin(offset) else null }
    // How much of this page shows: the glide's fade (a pushed or pinned page moves whole). rc22: the page's see-through
    // cards frost the field behind only this much (LocalPageShown), so a page not shown yet leaves no frosted patches.
    val outer = LocalPageShown.current
    val fade = remember(motion, pin) {
        {
            if (motion == PageMotion.Push || pin != null) 1f else {
                val leaving = scope.transition.targetState == EnterExitState.PostExit
                if (leaving) 1f - smooth(0f, Glide.OUT_FADE, 1f - shown.value) else smooth(Glide.IN_FROM, Glide.IN_FADE, shown.value)
            }
        }
    }
    val pageShown = remember(outer, fade) { { outer() * fade() } }
    val place = remember(pageShown) { PagePlace(pageShown) }
    val bandExtra = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }
    // A pinned page moves when drawn (see HeaderPin); every other page moves its whole layer.
    val split = if (pin == null) Modifier else Modifier
        .onGloballyPositioned { pin.page = it }
        .drawWithContent {
            width[0] = size.width
            val x = offset()
            val leaving = scope.transition.targetState == EnterExitState.PostExit
            if (x == 0f && !leaving) { drawContent(); return@drawWithContent }
            val band = pin.band(bandExtra).coerceAtMost(size.height)
            // The arriving view draws the title and switch in place; the leaving one leaves them to it.
            if (!leaving && band > 0f) clipRect(bottom = band) { this@drawWithContent.drawContent() }
            translate(left = x) { clipRect(top = band) { this@drawWithContent.drawContent() } }
        }
    Box(modifier.fillMaxSize().then(split).graphicsLayer {
        width[0] = size.width
        if (pin != null) return@graphicsLayer
        if (motion == PageMotion.Push) { translationX = offset(); return@graphicsLayer }
        // Glide: how far along this page's own move is (0 where it starts, 1 settled or gone), past 1 on a springy style.
        val leaving = scope.transition.targetState == EnterExitState.PostExit
        val side = if (forward()) 1f else -1f
        val along = if (leaving) 1f - shown.value else shown.value
        if (motion == PageMotion.Open) {
            // The page in front: the one leaving as it opens, the one arriving as it closes.
            val away = if (leaving == forward()) Open.NEAR else Open.FAR
            val s = if (leaving) 1f + (away - 1f) * along.coerceIn(0f, 1f) else away + (1f - away) * along
            scaleX = s; scaleY = s
        } else if (leaving) {
            translationX = -side * along * size.width * Glide.OUT + drag()
            val s = 1f - (1f - Glide.OUT_SCALE) * along.coerceIn(0f, 1f)
            scaleX = s; scaleY = s
        } else {
            translationX = side * (1f - along) * size.width * Glide.IN + drag()
            val s = Glide.IN_SCALE + (1f - Glide.IN_SCALE) * along
            scaleX = s; scaleY = s
        }
        alpha = fade()
    }.onPlaced { place.at = it }) {
        CompositionLocalProvider(LocalPageShown provides pageShown, LocalPagePlace provides place) {
            if (pin != null) CompositionLocalProvider(LocalHeaderPin provides pin) { content() } else content()
        }
    }
}

/**
 * rc6 (owner's item 10, N-251: "a page that changes slides in from its side"): a page that changes in place inside one
 * long list (a series opened among the videos, and back), where [PageSwitch] would lose the list's scroll place. The
 * arriving part glides in from its side (deeper from the right, back from the left) on the page spring and fades in,
 * while what stays (the title, the tools) stays; the part leaving goes at once. Read in the draw phase only.
 */
@Stable
class PartSlide internal constructor(start: Float, internal val side: Float) {
    internal val along = Animatable(start)
}

/** A [PartSlide] that runs each time [key] changes; [deeper] says whether the change goes in (from the right). */
@Composable
fun <K> rememberPartSlide(key: K, deeper: (from: K, to: K) -> Boolean): PartSlide {
    val last = remember { arrayOf<Any?>(key) }
    val reduced = rememberReducedMotion()
    val slide = remember(key) {
        @Suppress("UNCHECKED_CAST") val from = last[0] as K
        last[0] = key
        if (from == key || reduced) PartSlide(1f, 1f) else PartSlide(0f, if (deeper(from, key)) 1f else -1f)
    }
    androidx.compose.runtime.LaunchedEffect(slide) { slide.along.animateTo(1f, pageShare) }
    return slide
}

/** How far an arriving part travels: about a tab page's glide on a phone (18 % of the width). */
private val PartTravel = 72.dp

/** Moves this part of a list with [slide] (see [PartSlide]). */
fun Modifier.partSlide(slide: PartSlide): Modifier = graphicsLayer {
    val along = slide.along.value
    if (along == 1f) return@graphicsLayer
    translationX = slide.side * (1f - along) * PartTravel.toPx()
    alpha = smooth(0f, 0.6f, along)
}
