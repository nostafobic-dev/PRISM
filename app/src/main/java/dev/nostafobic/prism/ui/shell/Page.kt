package dev.nostafobic.prism.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.R
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText

/** Padding that keeps page content clear of the floating top bar and tab bar. */
val LocalPagePadding = compositionLocalOf { PaddingValues(16.dp) }

/** A scrolling page of grouped glass sections. */
@Composable
fun PrismPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(LocalPagePadding.current),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.l),
        content = content,
    )
}

/**
 * A page for long lists: same padding as [PrismPage], but only visible rows are composed and measured.
 * Give list items stable keys so rows keep their state when the list changes.
 */
@Composable
fun PrismLazyPage(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    spacing: Dp = PrismSpace.l,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier.fillMaxSize().imePadding(),
        state = state,
        contentPadding = LocalPagePadding.current,
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** Large title at the top of a page, with an optional back button for nested pages. */
@Composable
fun LargeTitle(title: String, summary: String? = null, onBack: (() -> Unit)? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) GlassIconButton(R.drawable.ic_chevron_back, "Back", onBack)
            PrismText(title, style = Prism.type.largeTitle, modifier = Modifier.semantics { heading() })
        }
        if (!summary.isNullOrBlank()) PrismText(summary, style = Prism.type.callout, color = PrismColors.Muted)
    }
}
