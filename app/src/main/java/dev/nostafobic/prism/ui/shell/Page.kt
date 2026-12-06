package dev.nostafobic.prism.ui.shell

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.R
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText

/** Padding that keeps page content clear of the floating top bar and tab bar. */
val LocalPagePadding = compositionLocalOf { PaddingValues(16.dp) }

/** Something a tab shows right under its page title, such as the switch between a tab's two views. */
val LocalPageHeader = compositionLocalOf<(@Composable () -> Unit)?> { null }

/** A scrolling page of grouped sections. Its title hands over to the top bar as it scrolls away. */
@Composable
fun PrismPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    ReportCollapse(scroll)
    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(scroll).padding(LocalPagePadding.current),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.l),
        content = content,
    )
}

/**
 * A page for long lists (Queue, Library): only the rows on screen are composed and measured. The list
 * state is saved, so the scroll position survives switching tabs.
 */
@Composable
fun PrismLazyPage(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) {
    ReportCollapse(state)
    LazyColumn(
        modifier.fillMaxSize().imePadding(),
        state = state,
        contentPadding = LocalPagePadding.current,
        verticalArrangement = Arrangement.spacedBy(PrismSpace.l),
        content = content,
    )
}

/** How far a page scrolls before its title counts as gone (beta21: a little further, so small scrolls don't swap names). */
private val CollapseSpan = 80.dp

/**
 * A page laid out as a grid (beta25: photos and videos, like Google Photos' comfortable view). [content] adds full-width
 * items (title, tools, day headers) with `span = { GridItemSpan(maxLineSpan) }` and tiles between them.
 */
@Composable
fun PrismLazyGridPage(modifier: Modifier = Modifier, state: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(),
    columns: Int = 3, spacing: androidx.compose.ui.unit.Dp = 4.dp, content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit) {
    val collapse = LocalTitleCollapse.current
    val span = with(LocalDensity.current) { CollapseSpan.toPx() }
    LaunchedEffect(state, collapse) {
        snapshotFlow { if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / span).coerceIn(0f, 1f) }
            .collect { collapse.progress = it }
    }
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

/** Large title at the top of a page, with an optional back button for nested pages and the tab's header below it. */
@Composable
fun LargeTitle(title: String, summary: String? = null, onBack: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    // beta64: in a tab with views, the title and the switch stay still while the view moves (the page motion's pin);
    // the line under the title, which differs per view, moves with its view.
    val pin = dev.nostafobic.prism.design.LocalHeaderPin.current
    val pinned = if (pin == null) Modifier else Modifier.graphicsLayer { translationX = -pin.offset() }
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp)) {
        Row(pinned, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) GlassIconButton(R.drawable.ic_chevron_back, "Back", onBack)
            // beta65: the theme's title colour, and capitals where its display face is set that way.
            val look = dev.nostafobic.prism.design.LocalLook.current
            PrismText(if (look.type.caps) title.uppercase() else title, style = Prism.type.largeTitle, color = Prism.palette.title,
                modifier = Modifier.weight(1f).semantics { heading() })
            trailing?.invoke()
        }
        if (!summary.isNullOrBlank()) PrismText(summary, style = Prism.type.callout, color = PrismColors.Muted)
        LocalPageHeader.current?.let { header ->
            Column(Modifier.padding(top = PrismSpace.s).then(pinned)) { header() }
        }
    }
}

/**
 * A tab with two or more views (Share: Send and Receive). The switch sits under the page title of whichever view is
 * showing, so the page keeps one heading and one place to change view. beta60 (owner's recordings): the title and the
 * switch stay where they are, without the whole page fading out and in; the highlight's travel lives here, so it slides
 * across even though each view draws its own switch. beta64: the view below slides in from its side (the page motion).
 */
@Composable
fun <T> SubTabs(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, content: @Composable (T) -> Unit) {
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val lens = androidx.compose.animation.core.animateFloatAsState(index.toFloat(),
        androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow), label = "Sub tab")
    CompositionLocalProvider(LocalPageHeader provides {
        GlassSegmented(options, selected, onSelect, Modifier.fillMaxWidth(), lens = { lens.value })
    }) {
        // beta63 (owner): the view opens with PRISM's page motion, from the switch you tapped; the title and switch,
        // the same on both views, stay still.
        val order = options.map { it.first }
        // beta76 (owner): a sideways swipe moves between the views too; past the first or last one it goes on to the tab
        // beside this one.
        val swipe = dev.nostafobic.prism.design.PageSwipe(
            can = { forward -> (order.indexOf(selected) + if (forward) 1 else -1) in order.indices },
            go = { forward -> order.getOrNull(order.indexOf(selected) + if (forward) 1 else -1)?.let(onSelect) })
        dev.nostafobic.prism.design.PageSwitch(selected, label = "Sub tab", pinHeader = true, swipe = swipe,
            forward = { from, to -> order.indexOf(to) >= order.indexOf(from) }) { shown -> content(shown) }
    }
}
