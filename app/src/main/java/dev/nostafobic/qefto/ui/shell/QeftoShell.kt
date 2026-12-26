package dev.nostafobic.qefto.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.design.BackdropHost
import dev.nostafobic.qefto.design.shadowSafeFade
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.GlassTabBar
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.NOTICE_SIDE
import dev.nostafobic.qefto.design.backdropUpper
import dev.nostafobic.qefto.design.NOTICE_UNDER_BAR
import dev.nostafobic.qefto.design.LocalEntrance
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.scrollEdgeBlur
import dev.nostafobic.qefto.design.pageSurface
import dev.nostafobic.qefto.design.FrostedField
import dev.nostafobic.qefto.design.LocalFrostedField
import dev.nostafobic.qefto.design.LocalPullInset
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Entrance
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.glassShadow
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.tipAnchor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * The checkup's E22: on a short screen the top bar, the title and its line took 30–38 % of the height before any content.
 * There the bar is 48 dp, 8 dp from the page (16 elsewhere), the title a fifth smaller and the side's name on one line.
 */
@Composable
internal fun shortScreen(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 700

private val TopBarHeight: androidx.compose.ui.unit.Dp @Composable get() = if (shortScreen()) 48.dp else 56.dp
private val GlassClearance = 66.dp + QeftoSpace.l + QeftoSpace.s
/** beta70: room above the tab bar for pages and the mini player; the Meniscus bar's ball stands 22 dp higher. */
private val TabBarClearance: androidx.compose.ui.unit.Dp
    @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable
    get() = if (dev.nostafobic.qefto.design.LocalBarStyle.current == dev.nostafobic.qefto.design.BarStyle.Meniscus) GlassClearance + 22.dp else GlassClearance
/** The mini player's height and the gap above it. */
private val MiniRoom = 64.dp + QeftoSpace.s

/**
 * A page's own top bar and bottom bar while it's in a mode of its own (beta22: selecting files). They take the place
 * of the logo row and the tab bar until the page clears them (it must, when it leaves).
 */
@androidx.compose.runtime.Stable
class ShellBars {
    var top by androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)
    var bottom by androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)

    /**
     * What a page calls as it leaves or its mode ends, asked for right after it [set] its bars: those go, and bars another
     * page has set since stay (375: the page left behind goes only once the new one is in place, and took the new one's
     * bar with it).
     */
    fun leaving(set: Boolean): () -> Unit {
        if (!set) return {}
        val top = top
        val bottom = bottom
        return { if (this.top === top) this.top = null; if (this.bottom === bottom) this.bottom = null }
    }
}

val LocalShellBars = staticCompositionLocalOf { ShellBars() }

/** A bottom bar in the tab bar's place, 68 dp tall (Share's Send, Download's Queue); [modifier] draws over its glass, under what's on it. */
@Composable
internal fun ShellBarPill(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(68.dp)
            // rc11.1: in glass themes the bar is see-through, so its shadow is drawn outside it only.
            .glassShadow(ShellPill, 18.dp, 6.dp, androidx.compose.ui.graphics.Color(0x2E000000))
            .glass(ShellPill, Qefto.glass, solid = dev.nostafobic.qefto.design.floatsSolid(), raised = false).then(modifier).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

internal val ShellPill = androidx.compose.foundation.shape.RoundedCornerShape(50)

/** How far the page's large title has scrolled away (0 in view, 1 gone): the top bar then names the page. */
class TitleCollapse { var progress by mutableFloatStateOf(0f) }

val LocalTitleCollapse = staticCompositionLocalOf { TitleCollapse() }

/** Where notices and messages stand: under the status bar, at ColorOS's margins. */
@Composable
internal fun Modifier.noticePlace(): Modifier = windowInsetsPadding(dev.nostafobic.qefto.design.steadyStatusBars)
    .padding(start = NOTICE_SIDE, end = NOTICE_SIDE, top = NOTICE_UNDER_BAR)

/**
 * The app frame (N-39): the current side's tabs on the page field, a floating top bar (side button on the left,
 * profile on the right) and the side's tab bar. Turning to another side swings the pages round like the faces of a
 * qefto; switching tabs slides the new page in from the side of its tab.
 */
@Composable
fun QeftoScaffold(
    side: Side,
    selected: Destination,
    tabs: List<GlassTab>,
    onSelect: (String) -> Unit,
    toast: ToastState,
    collapse: TitleCollapse,
    topStart: @Composable () -> Unit,
    topEnd: @Composable () -> Unit,
    mini: (@Composable (Modifier) -> Unit)? = null,
    /** rc4: QEFTO's own notices (files sent to this phone, hub texts, broadcasts), on the frosted glass above the toasts. */
    notices: @Composable () -> Unit = {},
    /** 2.2.1: the picture viewer is over the frame and shows [toast] itself. */
    covered: Boolean = false,
    /** rc11: true while a side change should swap at once instead of turning (the sides menu's grown piece hides it). */
    instantTurn: () -> Boolean = { false },
    /** 2.0.1 part 5 (item 12): a tip, rising above the tab bar (and the mini player) while the page has no bars of its own. */
    tip: (@Composable (Modifier) -> Unit)? = null,
    /** N-367: the tab lit in the bar: [selected], or the tab a page that isn't one (Settings) was opened over. */
    lit: Destination = selected,
    content: @Composable (Destination) -> Unit,
) {
    val bottom = dev.nostafobic.qefto.design.steadyNavigationBars.asPaddingValues().calculateBottomPadding()
    val top = dev.nostafobic.qefto.design.steadyStatusBars.asPaddingValues().calculateTopPadding()
    val contentTop = top + TopBarHeight + QeftoSpace.l + if (shortScreen()) 0.dp else QeftoSpace.s
    // beta21: the mini player sits above the tab bar, so pages end above it too.
    val miniRoom = if (mini != null) MiniRoom else 0.dp
    val padding = PaddingValues(start = QeftoSpace.l, end = QeftoSpace.l, top = contentTop, bottom = bottom + TabBarClearance + QeftoSpace.l + miniRoom)
    // Each tab keeps its saved state (scroll position, filters, search) while another one is shown.
    val pages = rememberSaveableStateHolder()
    val reduced = rememberReducedMotion()
    val turn = remember { object { var last = side; var direction = 1f; val pages = HashMap<Side, Destination>() } }
    turn.pages[side] = selected
    if (turn.last != side) { turn.direction = sign((side.ordinal - turn.last.ordinal).toFloat()).takeIf { it != 0f } ?: 1f; turn.last = side }
    val bars = remember { ShellBars() }
    CompositionLocalProvider(LocalToast provides toast, LocalPagePadding provides padding, LocalPullInset provides contentTop, LocalShellBars provides bars,
        dev.nostafobic.qefto.design.LocalPullBottomInset provides bottom + TabBarClearance + QeftoSpace.l + miniRoom,
        LocalTitleCollapse provides collapse) {
        BackdropHost(
            Modifier.fillMaxSize(),
            content = {
                // rc21 (owner: "remove the texture move when scrolling"): the field and its texture hold still (rc18 moved
                // them at a quarter of the pages' scroll). rc21: the pages' see-through cards tell the field where they
                // are, and it frosts its texture under them (FrostedField).
                val frosted = remember { FrostedField() }
                Box(Modifier.fillMaxSize().qeftoBackdrop(frosted)) { CompositionLocalProvider(LocalFrostedField provides frosted) {
                    // rc22 (owner's ColorOS recordings): a page scrolled up under the top bar blurs and dims the higher it
                    // goes (ScrollEdge.kt); the field behind stays sharp. The zone deepens as the page scrolls.
                    Box(Modifier.fillMaxSize().scrollEdgeBlur(bar = top + QeftoSpace.s + TopBarHeight, rest = contentTop, progress = { collapse.progress })) {
                    AnimatedContent(
                        targetState = side,
                        transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                        label = "Side",
                    ) { face ->
                        // -1 … 0 … 1: where this face is in the turn. Both faces are drawn while it runs.
                        val position by transition.animateFloat(
                            transitionSpec = { if (reduced || instantTurn()) snap() else dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 230f) },
                            label = "Side turn",
                        ) { state ->
                            when (state) {
                                EnterExitState.PreEnter -> turn.direction
                                EnterExitState.Visible -> 0f
                                EnterExitState.PostExit -> -turn.direction
                            }
                        }
                        // rc22: how much of this face shows, for its see-through cards' frost (LocalPageShown).
                        // 2.0.1 (owner's recording: the page left behind "stucks for 1 sec"): the turn ended with the old
                        // face still at 10 %, held through the spring's long settle; it's gone by 70 % of its travel now.
                        val faceShown = remember { { (1f - abs(position) * FACE_FADE).coerceIn(0f, 1f) } }
                        Box(Modifier.fillMaxSize().graphicsLayer {
                            val t = position
                            cameraDistance = 22f * density
                            rotationY = -42f * t
                            translationX = size.width * 0.46f * t
                            val depth = 1f - 0.1f * abs(t)
                            scaleX = depth; scaleY = depth
                            alpha = faceShown()
                        }) { CompositionLocalProvider(dev.nostafobic.qefto.design.LocalPageShown provides faceShown) {
                            // 2.1.0 (371): a first-visit tip comes as the turn ends (TipStage.kt).
                            Box(Modifier.fillMaxSize().tipAnchor(FACE_SPOT + face.key))
                            // The side turning away keeps showing the tab it was on.
                            val page = if (face == side) selected else turn.pages[face] ?: face.home
                            // beta76 (owner: "add the swipe move feature all over the app"): a sideways swipe moves to the
                            // next or previous tab of this side; the side turning away takes no swipes.
                            val keys = tabs.map { it.key }
                            val swipe = if (face != side) null else dev.nostafobic.qefto.design.PageSwipe(
                                can = { forward -> (keys.indexOf(page.route) + if (forward) 1 else -1) in keys.indices && page.route in keys },
                                go = { forward -> keys.getOrNull(keys.indexOf(page.route) + if (forward) 1 else -1)?.let(onSelect) },
                                rubberBand = true)
                            SideFace(page, reduced, swipe) { shown -> pages.SaveableStateProvider(shown.route) { content(shown) } }
                        } }
                    }
                    }
                } }
            },
            chrome = { Chrome(tabs, lit.route, onSelect, toast, topStart, topEnd, mini, bars, notices, covered, tip) },
        )
    }
}

/**
 * A side's pages. On the side's turn its first page rises a little and its rows ease in (the qefto turn, kept on the
 * owner's word in beta60). beta63/64 (owner: tab changes "just flicker"): moving to another tab uses QEFTO's page
 * motion ([PageSwitch]): the new page comes from its tab's side (beta73: gliding, PageMotion.Glide). Its rows don't ease in on top.
 */
@Composable
private fun SideFace(page: Destination, reduced: Boolean, swipe: dev.nostafobic.qefto.design.PageSwipe?, content: @Composable (Destination) -> Unit) {
    val arrive = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { arrive.animateTo(1f, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 420f)) }
    // rc22: the face's own fade times this rise's, for the see-through cards' frost (LocalPageShown).
    val outer = dev.nostafobic.qefto.design.LocalPageShown.current
    val shown = remember(outer) { { outer() * (0.35f + 0.65f * arrive.value) } }
    Box(Modifier.fillMaxSize().graphicsLayer {
        val t = 1f - arrive.value
        translationY = 18.dp.toPx() * t
        alpha = 0.35f + 0.65f * arrive.value
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }) {
        CompositionLocalProvider(LocalEntrance provides remember { Entrance() }, dev.nostafobic.qefto.design.LocalPageShown provides shown) {
            // beta64: the tab to the right comes in from the right, the one to the left from the left. beta73 (owner: it
            // looked "linear"): tabs glide (a short move with depth and a crossfade) instead of sliding by side by side.
            dev.nostafobic.qefto.design.PageSwitch(page, label = "Tab", motion = dev.nostafobic.qefto.design.PageMotion.Glide, swipe = swipe,
                forward = { from, to -> to.ordinal >= from.ordinal }) { shown -> content(shown) }
        }
    }
}

@Composable
private fun BoxScope.Chrome(
    tabs: List<GlassTab>, selected: String, onSelect: (String) -> Unit, toast: ToastState,
    topStart: @Composable () -> Unit, topEnd: @Composable () -> Unit, mini: (@Composable (Modifier) -> Unit)?, bars: ShellBars,
    notices: @Composable () -> Unit, covered: Boolean, tip: (@Composable (Modifier) -> Unit)? = null,
) {
    val background = QeftoColors.Background
    // rc10 (owner's shot: the top bar showed sharp through the notice card): the strips and the top bar are recorded as
    // the backdrop's upper part, so the notice card drawn over them blurs them with the page.
    Box(Modifier.matchParentSize().backdropUpper()) {
    // Content scrolls under the top bar and tab bar; the page colour fades in behind them so text never clashes.
    // beta21: solid behind the whole top bar, fading only below it, so a page scrolled under it never shows through the
    // logo and the side's name.
    // rc7 (owner: frosted glass "isn't a good idea", and no blurred colour near the profile picture): the strips behind
    // the top bar and the tab bar are the page colour fading out again, with nothing blurred through them.
    // rc18 (N-286): the strips carry the page's texture too, lined up with the field (still since rc21), so it runs on
    // under the bars instead of stopping at a flat band.
    // rc22: where pages blur under the top bar (scrollEdgeBlur, live blur only), these strips would hide it; they stay
    // where there's no live blur (Android 11, low-RAM phones, blur off).
    if (dev.nostafobic.qefto.design.LocalBackdrop.current == null) {
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsPadding(dev.nostafobic.qefto.design.steadyStatusBars).height(TopBarHeight + QeftoSpace.s + QeftoSpace.xl)
        .pageSurface(background, Brush.verticalGradient(0f to background, 0.76f to background, 1f to background.copy(alpha = 0f))))
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(dev.nostafobic.qefto.design.steadyStatusBars.asPaddingValues().calculateTopPadding()).pageSurface(background))
    }
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dev.nostafobic.qefto.design.steadyNavigationBars.asPaddingValues().calculateBottomPadding() + 96.dp)
        .pageSurface(background, Brush.verticalGradient(listOf(background.copy(alpha = 0f), background.copy(alpha = 0.92f), background))))
    // A page's own top bar (beta22) drops in over the logo row and lifts away again.
    AnimatedContent(
        targetState = bars.top,
        modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(dev.nostafobic.qefto.design.steadyStatusBars).padding(horizontal = QeftoSpace.l, vertical = QeftoSpace.s)
            .widthIn(max = 640.dp).fillMaxWidth().height(TopBarHeight),
        // beta37: no clipping and a per-drawing fade (shadowSafeFade), so shadows stay whole while bars swap.
        transitionSpec = {
            androidx.compose.animation.slideInVertically(spring(dampingRatio = 1f, stiffness = 500f)) { -it / 2 } togetherWith
                androidx.compose.animation.slideOutVertically { -it / 3 } using androidx.compose.animation.SizeTransform(clip = false)
        },
        label = "Top bar",
    ) { custom ->
        if (custom != null) Box(Modifier.fillMaxSize().shadowSafeFade(this), contentAlignment = Alignment.CenterStart) { custom() }
        else Row(Modifier.fillMaxSize().shadowSafeFade(this), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s + 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { topStart() }
            topEnd()
        }
    }
    }
    // beta98 (owner: toasts "like an iOS 27 type notification"): from the top, over the top bar. rc4: a notice and a
    // toast showing together stack (the notice first) on the frosted glass, never on top of each other.
    // rc9: at ColorOS's margins (measured from the owner's screenshots).
    androidx.compose.foundation.layout.Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().noticePlace()) {
        notices()
        if (!covered) GlassToastHost(toast)
    }
    // beta22: the mini player rises out of the tab bar and sinks back into it.
    val shown = remember { androidx.compose.runtime.mutableStateOf<(@Composable (Modifier) -> Unit)?>(null) }
    if (mini != null) shown.value = mini
    androidx.compose.animation.AnimatedVisibility(mini != null,
        Modifier.align(Alignment.BottomCenter).windowInsetsPadding(dev.nostafobic.qefto.design.steadyNavigationBars)
            .padding(start = QeftoSpace.l, end = QeftoSpace.l, bottom = TabBarClearance - QeftoSpace.s).widthIn(max = 560.dp),
        enter = androidx.compose.animation.slideInVertically(spring(dampingRatio = 1f, stiffness = 380f)) { it } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutVertically(spring(dampingRatio = 1f, stiffness = 500f)) { it } + androidx.compose.animation.fadeOut(),
    ) { shown.value?.invoke(Modifier) }
    // 2.0.1 part 5 (item 12): a tip rises out of the tab bar the same way, above the mini player when one shows, and
    // steps aside while the page has bars of its own (selecting).
    val tipShown = remember { androidx.compose.runtime.mutableStateOf<(@Composable (Modifier) -> Unit)?>(null) }
    if (tip != null) tipShown.value = tip
    androidx.compose.animation.AnimatedVisibility(tip != null && bars.bottom == null,
        Modifier.align(Alignment.BottomCenter).windowInsetsPadding(dev.nostafobic.qefto.design.steadyNavigationBars)
            .padding(start = QeftoSpace.l, end = QeftoSpace.l, bottom = TabBarClearance - QeftoSpace.s + if (mini != null) MiniRoom else 0.dp).widthIn(max = 560.dp),
        enter = androidx.compose.animation.slideInVertically(spring(dampingRatio = 1f, stiffness = 380f)) { it / 2 } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutVertically(spring(dampingRatio = 1f, stiffness = 500f)) { it / 2 } + androidx.compose.animation.fadeOut(),
    ) { tipShown.value?.invoke(Modifier) }
    // A page's own bottom bar (beta22) rises in place of the tab bar.
    AnimatedContent(
        targetState = bars.bottom,
        modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(dev.nostafobic.qefto.design.steadyNavigationBars)
            .padding(horizontal = QeftoSpace.l, vertical = QeftoSpace.m).widthIn(max = 560.dp).fillMaxWidth(),
        transitionSpec = {
            androidx.compose.animation.slideInVertically(spring(dampingRatio = 1f, stiffness = 420f)) { it } togetherWith
                androidx.compose.animation.slideOutVertically { it } using androidx.compose.animation.SizeTransform(clip = false)
        },
        label = "Bottom bar",
    ) { custom ->
        Box(Modifier.shadowSafeFade(this)) {
            // beta70: the tab bar chosen in You → Style.
            if (custom != null) custom()
            else if (dev.nostafobic.qefto.design.LocalBarStyle.current == dev.nostafobic.qefto.design.BarStyle.Meniscus)
                dev.nostafobic.qefto.design.MeniscusTabBar(tabs = tabs, selected = selected, onSelect = onSelect, modifier = Modifier.tabBarWidth(tabs.size))
            else GlassTabBar(tabs = tabs, selected = selected, onSelect = onSelect, modifier = Modifier.tabBarWidth(tabs.size))
        }
    }
}

/**
 * N-367 (the owner: with Settings gone, three tabs leave "so much empty space between each buttons … make them shorter"):
 * a bar of three tabs is as wide as keeps them about as far apart as four are in the full one, in the middle; four or
 * more fill the width. Turning to a side with another number of tabs, it eases to its new width with the turn. The
 * chosen tab's name takes part of it, so that part grows with larger text. The width is read while laying out.
 */
private fun Modifier.tabBarWidth(count: Int): Modifier = composed {
    val short = androidx.compose.animation.core.animateFloatAsState(if (count <= 3) 1f else 0f,
        if (rememberReducedMotion()) snap() else spring(dampingRatio = 1f, stiffness = 230f), label = "Tab bar width")
    layout { bar, c ->
        val full = c.maxWidth
        val three = (THREE_TABS_ROOM.toPx() + THREE_TABS_NAME.toPx() * 6f).roundToInt().coerceAtMost(full)
        val width = (full + (three - full) * short.value).roundToInt()
        val placed = bar.measure(c.copy(minWidth = width, maxWidth = width))
        layout(full, placed.height) { placed.place((full - width) / 2, 0) }
    }
}

/** A three-tab bar's icons, their room and the gaps; and the size its longest name is set in, about six of it wide. */
private val THREE_TABS_ROOM = 214.dp
private val THREE_TABS_NAME = 15.sp

/** 2.1.0 (371): a side's whole page is a spot by this and its key ([dev.nostafobic.qefto.design.tipAnchor]), so a tip can tell when its turn is over. */
internal const val FACE_SPOT = "face:"

/** 2.0.1: a side turning away is fully faded at 1 / [FACE_FADE] of its travel (rc22 left it at 10 % to the end). */
internal const val FACE_FADE = 1.45f
