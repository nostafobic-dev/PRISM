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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.animateContentSize

/** One entry in a [GlassTabBar]. */
data class GlassTab(val key: String, val label: String, @param:DrawableRes val icon: Int, val badge: Int = 0)

/**
 * Floating tab bar (beta08, N-37): a white pill on the page; the active tab grows into a solid pill with its icon and
 * label on a spring, the others are quiet icons. Selection ticks the phone.
 */
@Composable
fun GlassTabBar(
    tabs: List<GlassTab>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pill = RoundedCornerShape(50)
    val view = LocalView.current
    val fly = LocalFlyFx.current
    Row(
        modifier
            .height(68.dp)
            .shadow(18.dp, pill, clip = false, ambientColor = Color(0x22000000), spotColor = Color(0x33000000))
            .glass(pill, Prism.glass)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val source = remember { MutableInteractionSource() }
            val active = tab.key == selected
            val fill by animateColorAsState(if (active) PrismColors.Accent else Color.Transparent, spring(stiffness = Spring.StiffnessMediumLow), label = "Tab fill")
            val tint by animateColorAsState(if (active) PrismColors.OnAccent else PrismColors.Muted, label = "Tab tint")
            Row(
                Modifier
                    .fillMaxHeight()
                    .semantics { contentDescription = if (tab.badge > 0) "${tab.label}, ${tab.badge} active" else tab.label }
                    .flyTarget(fly, "tab:${tab.key}")
                    .liquidPress(source, 0.9f)
                    .clip(pill)
                    .background(fill, pill)
                    .selectable(
                        selected = active,
                        onClick = { if (!active) PrismHaptics.select(view); onSelect(tab.key) },
                        role = Role.Tab,
                        interactionSource = source,
                        indication = null,
                    )
                    .animateContentSize(spring(dampingRatio = 0.78f, stiffness = 420f))
                    .padding(horizontal = if (active) 18.dp else 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // beta22: the chosen tab's icon dips and springs back as its pill grows.
                val bounce = remember { androidx.compose.animation.core.Animatable(1f) }
                val seen = remember { booleanArrayOf(false) }
                androidx.compose.runtime.LaunchedEffect(active) {
                    if (active && seen[0]) { bounce.snapTo(0.78f); bounce.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 460f)) }
                    seen[0] = true
                }
                Box(Modifier.landingBounce(fly, "tab:${tab.key}").graphicsLayer { scaleX = bounce.value; scaleY = bounce.value; rotationZ = (1f - bounce.value) * -40f }) {
                    PrismIcon(tab.icon, contentDescription = null, size = 22.dp, tint = tint)
                    if (tab.badge > 0) Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp).heightIn(min = 16.dp).widthIn(min = 16.dp)
                            .background(PrismColors.Cyan, RoundedCornerShape(50)).padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) { PrismText(tab.badge.toString(), style = Prism.type.caption, color = Color.White, maxLines = 1) }
                }
                if (active) PrismText(tab.label, style = Prism.type.label.copy(fontSize = 15.sp), color = tint, maxLines = 1)
            }
        }
    }
}
