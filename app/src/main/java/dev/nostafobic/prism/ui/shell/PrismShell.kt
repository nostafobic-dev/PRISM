package dev.nostafobic.prism.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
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
/** Section switch: the incoming section fades from this opacity, so there is never a blank frame. */
private const val SECTION_FADE_FROM = 0.55f
private const val SECTION_FADE_MS = 140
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
    // Each section keeps its saved state (scroll position, filters, search) while another one is shown.
    val sections = rememberSaveableStateHolder()
    val reduced = rememberReducedMotion()
    val opening = remember { booleanArrayOf(true) }
    CompositionLocalProvider(LocalToast provides toast, LocalPagePadding provides padding) {
        BackdropHost(
            Modifier.fillMaxSize(),
            content = {
                Box(Modifier.fillMaxSize().prismField(Prism.spectrum)) {
                    // Switching is immediate: the old section leaves at once (no duplicate work while both are
                    // composed) and the new one settles in with a short fade read in the draw phase only.
                    key(selected) {
                        val fade = remember { Animatable(if (opening[0] || reduced) 1f else SECTION_FADE_FROM) }
                        LaunchedEffect(Unit) {
                            opening[0] = false
                            fade.animateTo(1f, tween(SECTION_FADE_MS, easing = LinearOutSlowInEasing))
                        }
                        // ModulateAlpha fades each draw directly; the default would render the whole screen into an
                        // extra offscreen buffer on every frame of the fade.
                        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value; compositingStrategy = CompositingStrategy.ModulateAlpha }) {
                            CompositionLocalProvider(dev.nostafobic.prism.design.LocalEntrance provides remember { dev.nostafobic.prism.design.Entrance() }) {
                                sections.SaveableStateProvider(selected) { content(selected) }
                            }
                        }
                    }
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
    val background = dev.nostafobic.prism.design.PrismColors.Background
    // Content scrolls under the top bar and tab bar; the page colour fades in behind them so text never clashes.
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().height(TopBarHeight + PrismSpace.l)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(background, background, background.copy(alpha = 0f)))))
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()).background(background))
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(background.copy(alpha = 0f), background.copy(alpha = 0.92f), background))))
    Row(
        Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = PrismSpace.l, vertical = PrismSpace.s)
            .widthIn(max = 640.dp).fillMaxWidth().height(TopBarHeight),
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
            .padding(horizontal = PrismSpace.l, vertical = PrismSpace.m).widthIn(max = 560.dp).fillMaxWidth(),
    )
}
