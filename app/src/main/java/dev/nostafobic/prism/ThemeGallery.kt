package dev.nostafobic.prism

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismLook
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.paintSilk
import dev.nostafobic.prism.design.prismClickable

/*
 * The theme gallery (beta65, owner): a card per theme showing its three colours in their 60 / 30 / 10 share, its name,
 * its mood and a tiny page drawn in it. The top bar's Day / Night / Auto picks between a day theme and a night theme,
 * chosen here.
 */

@Composable
internal fun ThemeGallery(store: GrabStore, prefs: Preferences) {
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    fun pick(look: PrismLook) {
        dev.nostafobic.prism.design.PrismHaptics.select(view)
        store.setPreferences { p ->
            val next = if (look.dark) p.copy(nightLook = look.key) else p.copy(dayLook = look.key)
            // With Day or Night forced at the top, the pick shows at once (the other half switches over to it).
            when (p.theme) { "light", "dark" -> next.copy(theme = if (look.dark) "dark" else "light"); else -> next }
        }
        if (prefs.theme == "system") toast.show("${look.name} is your ${if (look.dark) "night" else "day"} theme. It shows when the phone is in ${if (look.dark) "dark" else "light"} mode.")
    }
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        PrismText("By day", style = Prism.type.label, color = PrismColors.Muted)
        ThemeRow(PrismLooks.light, prefs.dayLook, ::pick)
        PrismText("By night", style = Prism.type.label, color = PrismColors.Muted)
        ThemeRow(PrismLooks.dark, prefs.nightLook, ::pick)
        Note("The switch at the top right picks Day, Night or Auto (follows the phone). Video always plays on black.")
    }
}

@Composable
private fun ThemeRow(looks: List<PrismLook>, chosen: String, pick: (PrismLook) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = PrismSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        looks.forEach { look -> ThemeCard(look, look.key == chosen) { pick(look) } }
    }
}

/** One theme: a tiny page in it, its name and mood, and its three colours in their 60 / 30 / 10 share. */
@Composable
internal fun ThemeCard(look: PrismLook, chosen: Boolean, onClick: () -> Unit) {
    val p = look.palette
    val type = remember(look.type) { look.type.typography() }
    val shape = RoundedCornerShape(20.dp)
    val ring by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "Chosen")
    val edge = PrismColors.White
    Column(
        Modifier.width(132.dp)
            .graphicsLayer { val s = 0.96f + 0.04f * ring; scaleX = s; scaleY = s }
            .prismClickable(label = "Use ${look.name}", shape = shape, onClick = onClick)
            .semantics { selected = chosen; contentDescription = "${look.name}. ${look.mood}" }
            .border((2.5f * ring).dp, edge.copy(alpha = ring), shape)
            .padding(3.dp),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp),
    ) {
        // The tiny page: its backdrop, a card with a title in its own face, a line of text and its accent button.
        Box(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(17.dp)).drawBehind { paintSilk(0f, p.background, look.silk, p.dark) }) {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PrismText(if (look.type.caps) "AA" else "Aa", style = type.largeTitle.copy(fontSize = 26.sp, lineHeight = 28.sp), color = p.title, maxLines = 1)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.surface).padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(CircleShape).background(p.ink.copy(alpha = 0.8f)))
                    Box(Modifier.fillMaxWidth(0.55f).height(5.dp).clip(CircleShape).background(p.muted.copy(alpha = 0.7f)))
                    Box(Modifier.width(38.dp).height(12.dp).clip(CircleShape).background(p.accent))
                }
            }
            if (chosen) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp).graphicsLayer { scaleX = ring; scaleY = ring }
                .clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_check, null, size = 13.dp, tint = p.onAccent)
            }
        }
        // 60 / 30 / 10.
        Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape)) {
            look.swatches.zip(listOf(0.6f, 0.3f, 0.1f)).forEach { (swatch, share) ->
                Box(Modifier.weight(share).fillMaxSize().background(swatch.second))
            }
        }
        Column(Modifier.padding(horizontal = 2.dp)) {
            PrismText(look.name, style = Prism.type.headline)
            PrismText(look.mood, style = Prism.type.caption, color = PrismColors.Muted)
        }
    }
}
