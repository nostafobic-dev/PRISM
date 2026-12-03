package dev.nostafobic.prism.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.BackdropHost
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.GlassTabBar
import dev.nostafobic.prism.design.GlassToastHost
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.backdropBlur
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismField
import dev.nostafobic.prism.design.rememberReducedMotion

private val TopBarHeight = 56.dp

/** Section switch cross-fade. Short so a tab change feels immediate. */
internal const val SectionFadeMs = 150
private val TabBarClearance = 66.dp + PrismSpace.l + PrismSpace.s

/**
 * The app frame: content on the prism light field, with floating Liquid Glass chrome (top bar,
 * tab bar, toasts) that blurs and refracts whatever scrolls beneath it.
 */
@Composable
fun PrismScaffold(
    tabs: List<GlassTab>,
    selected: String,
    onSelect: (String) -> Unit,
    toast: ToastState,
    brand: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    content: @Composable (String) -> Unit,
) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val padding = PaddingValues(start = PrismSpace.l, end = PrismSpace.l, top = top + TopBarHeight + PrismSpace.l + PrismSpace.s,
        bottom = bottom + TabBarClearance + PrismSpace.l)
    // Each section keeps its saved UI state (scroll position, filters, search) while another section is shown.
    val sections = rememberSaveableStateHolder()
    val reduced = rememberReducedMotion()
    CompositionLocalProvider(LocalToast provides toast, LocalPagePadding provides padding) {
        BackdropHost(
            Modifier.fillMaxSize(),
            content = {
                Box(Modifier.fillMaxSize().prismField(Prism.spectrum)) {
                    // A short cross-fade only: no scaling, so neither screen is redrawn into a transformed layer.
                    AnimatedContent(
                        targetState = selected,
                        transitionSpec = {
                            if (reduced) EnterTransition.None togetherWith ExitTransition.None
                            else fadeIn(tween(SectionFadeMs)) togetherWith fadeOut(tween(SectionFadeMs / 2))
                        },
                        label = "Section",
                    ) { route -> sections.SaveableStateProvider(route) { content(route) } }
                }
            },
            chrome = { Chrome(tabs, selected, onSelect, toast, brand, actions) },
        )
    }
}

@Composable
private fun BoxScope.Chrome(
    tabs: List<GlassTab>, selected: String, onSelect: (String) -> Unit, toast: ToastState,
    brand: @Composable () -> Unit, actions: @Composable () -> Unit,
) {
    val pill = RoundedCornerShape(50)
    Row(
        Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = PrismSpace.m, vertical = PrismSpace.s)
            .widthIn(max = 640.dp).fillMaxWidth().height(TopBarHeight)
            .backdropBlur(pill, 28f).glass(pill, Prism.glass)
            .padding(start = PrismSpace.m, end = PrismSpace.xs + 2.dp),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        brand()
        Box(Modifier.weight(1f))
        actions()
    }
    GlassToastHost(
        toast,
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(start = PrismSpace.l, end = PrismSpace.l, bottom = TabBarClearance + PrismSpace.s),
    )
    GlassTabBar(
        tabs = tabs,
        selected = selected,
        onSelect = onSelect,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(horizontal = PrismSpace.l, vertical = PrismSpace.s).widthIn(max = 560.dp).fillMaxWidth(),
    )
}
