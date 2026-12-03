package dev.nostafobic.prism.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp

/** One entry in a [GlassTabBar]. */
data class GlassTab(val key: String, val label: String, @param:DrawableRes val icon: Int, val badge: Int = 0)

/**
 * Floating pill tab bar. The selection lens slides between tabs with a spring; its position is
 * read in the layout phase so moving it does not recompose the bar.
 */
@Composable
fun GlassTabBar(
    tabs: List<GlassTab>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pill = RoundedCornerShape(50)
    BoxWithConstraints(
        modifier
            .height(66.dp)
            .backdropBlur(pill, 33f)
            .glass(pill, Prism.glass)
            .padding(5.dp),
    ) {
        val slot = maxWidth / tabs.size
        val index = tabs.indexOfFirst { it.key == selected }.coerceAtLeast(0)
        val lensX by animateDpAsState(
            targetValue = slot * index,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "Tab lens",
        )
        val target = slot * index
        Box(
            Modifier
                .offset { IntOffset(lensX.roundToPx(), 0) }
                .width(slot)
                .fillMaxHeight()
                // The lens stretches as it slides between tabs and settles round again (iOS 27 tab bar).
                .graphicsLayer {
                    val travel = kotlin.math.abs((target - lensX) / slot).coerceAtMost(1.5f)
                    scaleX = 1f + 0.22f * travel; scaleY = 1f - 0.07f * travel
                }
                .background(
                    Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x14FFFFFF))),
                    pill,
                )
                .border(1.dp, Brush.verticalGradient(listOf(Color(0x80FFFFFF), Color(0x1AFFFFFF))), pill),
        )
        val view = LocalView.current
        Row(Modifier.fillMaxSize().selectableGroup()) {
            tabs.forEach { tab ->
                val source = remember { MutableInteractionSource() }
                val isSelected = tab.key == selected
                val tint by animateColorAsState(
                    if (isSelected) PrismColors.White else PrismColors.Muted,
                    label = "Tab tint",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { contentDescription = if (tab.badge > 0) "${tab.label}, ${tab.badge} active" else tab.label }
                        .liquidPress(source, 0.88f)
                        .selectable(
                            selected = isSelected,
                            onClick = { if (!isSelected) PrismHaptics.select(view); onSelect(tab.key) },
                            role = Role.Tab,
                            interactionSource = source,
                            indication = null,
                        ),
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        PrismIcon(tab.icon, contentDescription = null, size = 21.dp, tint = tint)
                        if (tab.badge > 0) Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-5).dp).heightIn(min = 16.dp).widthIn(min = 16.dp)
                                .background(PrismColors.Silver, RoundedCornerShape(50)).padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) { PrismText(tab.badge.toString(), style = Prism.type.caption, color = Color(0xFF131317), maxLines = 1) }
                    }
                    PrismText(tab.label, style = Prism.type.caption, color = tint, maxLines = 1)
                }
            }
        }
    }
}
