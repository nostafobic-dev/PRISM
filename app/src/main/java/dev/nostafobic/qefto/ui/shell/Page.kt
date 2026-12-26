package dev.nostafobic.qefto.ui.shell

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.R
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.MinTouch
import dev.nostafobic.qefto.design.PageViews
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.ViewTabs
import dev.nostafobic.qefto.design.forText
import dev.nostafobic.qefto.design.pageViews
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.viewTabsWidth

/** Padding that keeps page content clear of the floating top bar and tab bar. */
val LocalPagePadding = compositionLocalOf { PaddingValues(16.dp) }

/** The views of the tab a page is in ([SubTabs]): its title carries the switch between them. */
val LocalPageViews = compositionLocalOf<PageViews?> { null }

/** N-367: where a page opened over a tab goes back to (Settings): its title gets the back button unless it has its own. */
val LocalPageBack = compositionLocalOf<(() -> Unit)?> { null }

/** A scrolling page of grouped sections. Its title hands over to the top bar as it scrolls away. */
@Composable
fun QeftoPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    ReportCollapse(scroll)
    CompositionLocalProvider(LocalPageVisit provides rememberPageVisit()) {
        Column(
            modifier.fillMaxSize().imePadding().verticalScroll(scroll).padding(LocalPagePadding.current),
            verticalArrangement = Arrangement.spacedBy(QeftoSpace.l),
            content = content,
        )
    }
}

/**
 * A page for long lists (Queue, Library): only the rows on screen are composed and measured. The list
 * state is saved, so the scroll position survives switching tabs.
 */
@Composable
fun QeftoLazyPage(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) {
    ReportCollapse(state)
    // 374: the page's gap comes after each item instead of from the list, so rows of one card can go without it
    // ([PageRows]); the last item's comes off the page's end.
    val padding = LocalPagePadding.current
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    val inner = PaddingValues(padding.calculateStartPadding(direction), padding.calculateTopPadding(), padding.calculateEndPadding(direction),
        (padding.calculateBottomPadding() - QeftoSpace.l).coerceAtLeast(0.dp))
    // 2.1.0 part 3 (N7): the visit belongs to the page, not to the title's row, which a list lets go of off screen.
    CompositionLocalProvider(LocalPageVisit provides rememberPageVisit()) {
        LazyColumn(
            modifier.fillMaxSize().imePadding(),
            state = state,
            contentPadding = inner,
        ) { PageRows(this, QeftoSpace.l).content() }
    }
}

/**
 * 374 (the owner: "the lists got cut and then the bottom part of every list restored"): a [QeftoLazyPage]'s items, each
 * with the page's [gap] after it, but for the rows of one card ([joined]), which stand edge to edge. They used to take
 * 16 dp less room than they drew, to close the list's own gap; a row fading in or out is drawn in a layer as big as its
 * room, so its last 16 dp were cut off until the fade was over. Now a row's room is what it draws.
 */
internal class PageRows(private val list: LazyListScope, private val gap: androidx.compose.ui.unit.Dp) : LazyListScope by list {
    override fun item(key: Any?, contentType: Any?, content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit) =
        list.item(key, contentType) { content(); PageGap(this@PageRows.gap) }

    override fun items(count: Int, key: ((index: Int) -> Any)?, contentType: (index: Int) -> Any?,
        itemContent: @Composable androidx.compose.foundation.lazy.LazyItemScope.(index: Int) -> Unit) =
        list.items(count, key, contentType) { itemContent(it); PageGap(this@PageRows.gap) }

    /** Rows of one card: the gap comes after the last one only. */
    fun joined(count: Int, key: (Int) -> Any, contentType: (Int) -> Any?, row: @Composable androidx.compose.foundation.lazy.LazyItemScope.(Int) -> Unit) =
        list.items(count, key, contentType) { row(it); if (it == count - 1) PageGap(this@PageRows.gap) }
}

@Composable private fun PageGap(gap: androidx.compose.ui.unit.Dp) = androidx.compose.foundation.layout.Spacer(Modifier.height(gap))

/** How far a page scrolls before its title counts as gone (beta21: a little further, so small scrolls don't swap names). */
private val CollapseSpan = 80.dp

/**
 * A page laid out as a grid (beta25: photos and videos, like Google Photos' comfortable view). [content] adds full-width
 * items (title, tools, day headers) with `span = { GridItemSpan(maxLineSpan) }` and tiles between them.
 */
@Composable
fun QeftoLazyGridPage(modifier: Modifier = Modifier, state: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(),
    columns: Int = 3, spacing: androidx.compose.ui.unit.Dp = 4.dp, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    val collapse = LocalTitleCollapse.current
    val span = with(LocalDensity.current) { CollapseSpan.toPx() }
    LaunchedEffect(state, collapse) {
        snapshotFlow { if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / span).coerceIn(0f, 1f) }
            .collect { collapse.progress = it }
    }
    CompositionLocalProvider(LocalPageVisit provides rememberPageVisit()) {
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
            modifier = modifier.fillMaxSize(),
            state = state,
            contentPadding = LocalPagePadding.current,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

@Composable
private fun ReportCollapse(scroll: ScrollState) {
    val collapse = LocalTitleCollapse.current
    val span = with(LocalDensity.current) { CollapseSpan.toPx() }
    LaunchedEffect(scroll, collapse) {
        snapshotFlow { (scroll.value / span).coerceIn(0f, 1f) }.collect { collapse.progress = it }
    }
}

@Composable
private fun ReportCollapse(state: LazyListState) {
    val collapse = LocalTitleCollapse.current
    val span = with(LocalDensity.current) { CollapseSpan.toPx() }
    LaunchedEffect(state, collapse) {
        snapshotFlow { if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / span).coerceIn(0f, 1f) }
            .collect { collapse.progress = it }
    }
}

/**
 * Large title at the top of a page, with an optional back button for nested pages and the switch between the page's
 * [views]. 2.2.1: the switch is slim and stands beside the title, so the page starts a row higher; where the two don't fit
 * beside each other (many or long names, larger text, a [trailing] of its own) it's a slim row under the title.
 * [summary] is live information about the page (counts, a folder's path, the account) and always shows; [intro] is the
 * page's explanation, shown until the page has been left once (2.1.0 part 3, N7: [PageIntros]). With both, the
 * explanation follows the summary on the same line.
 */
@Composable
fun LargeTitle(title: String, summary: String? = null, onBack: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
    intro: PageIntro? = null, views: PageViews? = LocalPageViews.current) {
    // beta64: in a tab with views, the title and the switch stay still while the view moves (the page motion's pin). The
    // two are one still band in the same place on every view (beta78); each view's own line comes under it and moves with it.
    val pin = dev.nostafobic.qefto.design.LocalHeaderPin.current
    val back = onBack ?: LocalPageBack.current
    // 2.1.0 part 3 (N4, N-330): sentence case and the text colour in every theme (beta65 set some in capitals and
    // in the theme's second colour, `palette.title`, which the opening still uses).
    val large = Qefto.type.largeTitle
    val small = large.copy(fontSize = large.fontSize * 0.8f, lineHeight = large.lineHeight * 0.8f)
    val usual = if (shortScreen()) small else large
    @Composable
    fun Line(style: TextStyle, lines: Int = Int.MAX_VALUE, end: (@Composable () -> Unit)? = trailing) =
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            if (back != null) GlassIconButton(R.drawable.ic_chevron_back, tr("Back"), back)
            QeftoText(title, style = style, color = Qefto.palette.ink, maxLines = lines, modifier = Modifier.weight(1f).semantics { heading() })
            end?.invoke()
        }
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
        if (views == null) Line(usual)
        else BoxWithConstraints(if (pin == null) Modifier else Modifier.onGloballyPositioned { pin.header = it }) {
            val room = maxWidth - viewTabsWidth(views) - QeftoSpace.m - if (back != null) MinTouch + QeftoSpace.m else 0.dp
            val fits = if (trailing != null) null else titleThatFits(title, listOf(usual, small), room)
            if (fits != null) Line(fits, lines = 1) { ViewTabs(views) }
            else Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) { Line(small); ViewTabs(views, wide = true) }
        }
        val explains = intro != null && (LocalPageVisit.current ?: rememberPageVisit()).shows(intro.key)
        val line = listOfNotNull(summary?.takeIf { it.isNotBlank() }, intro?.text?.takeIf { explains }).joinToString(" ")
        if (line.isNotEmpty()) QeftoText(line, style = Qefto.type.callout, color = QeftoColors.Muted)
    }
}

/** The first of [styles] in which [title] stands on one line in [room]; null where it fits in none. */
@Composable
private fun titleThatFits(title: String, styles: List<TextStyle>, room: Dp): TextStyle? {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(title, styles, room, density) {
        val wide = with(density) { room.toPx() }
        styles.firstOrNull { measurer.measure(title, it.forText(title), maxLines = 1).size.width <= wide }
    }
}

/**
 * A tab with two or more views (Share: Send and Receive). The switch sits by the page title of whichever view
 * is showing ([LargeTitle]), so the page keeps one heading and one place to change view. beta60 (owner's recordings): the title and
 * the switch stay where they are, without the whole page fading out and in; the highlight's place lives here
 * ([SegmentLens]), so it slides across even though each view draws its own switch. beta64: the view below slides in
 * from its side (the page motion). beta78 (owner chose "change the tab"): a sideways swipe on the page goes to the next
 * tab, like on every other tab; the views change by tapping the switch or dragging its highlight. 2.2.0 (the owner:
 * "Swipe to switch feature doesn't work on settings and transfer section"): with [swipe] the swipe changes the view
 * instead, for a page over the tabs, which has no tab to go to. A page opened inside a view, without the switch, keeps still.
 */
@Composable
fun <T> SubTabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, dots: Set<T> = emptySet(),
    swipe: Boolean = false, content: @Composable (T) -> Unit) {
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    CompositionLocalProvider(LocalPageViews provides pageViews(options, selected, onSelect, dots)) {
        // beta63 (owner): the view opens with QEFTO's page motion, from the switch you tapped; the title and switch,
        // the same on both views, stay still.
        val order = options.map { it.first }
        fun beside(forward: Boolean) = order.getOrNull(index + if (forward) 1 else -1)
        val inner = androidx.compose.runtime.remember { InnerPages() }
        val swiped = if (!swipe) null else dev.nostafobic.qefto.design.PageSwipe(can = { inner.open == 0 && beside(it) != null }, go = { forward -> beside(forward)?.let(onSelect) })
        dev.nostafobic.qefto.design.PageSwitch(selected, label = "Sub tab", pinHeader = true, swipe = swiped,
            forward = { from, to -> order.indexOf(to) >= order.indexOf(from) }) { shown -> CompositionLocalProvider(LocalInnerPages provides inner) { content(shown) } }
    }
}

/** The pages open inside the views of a [SubTabs] now ([InnerPage]). */
private class InnerPages { var open = 0 }
private val LocalInnerPages = compositionLocalOf<InnerPages?> { null }

/** A page of its own opened inside a view of [SubTabs] (a backup folder's, in Settings): no switch by its title, and a swipe stays on it. */
@Composable
fun InnerPage(content: @Composable () -> Unit) {
    val pages = LocalInnerPages.current
    androidx.compose.runtime.DisposableEffect(pages) { pages?.let { it.open++ }; onDispose { pages?.let { it.open-- } } }
    CompositionLocalProvider(LocalPageViews provides null, content = content)
}
