package dev.nostafobic.prism

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLook
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.prismClickable

/*
 * The theme picker. beta65 showed a big card per theme; beta66 (owner: "taking so much space and looks messy... add
 * mini options to select, no need for big full preview and the explanation") makes each theme a small chip: its main
 * colour, "Aa" in its own display face and colour, and its accent as a pill. Both rows sit on one six-column grid so
 * they line up; the chosen theme's name stands beside the row's label. The top bar's Day / Night / Auto picks between
 * the day theme and the night theme chosen here.
 */

@Composable
internal fun ThemeGallery(store: GrabStore, prefs: Preferences) {
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // beta85 (owner): picking a theme offers its app icon too; Keep current leaves the icon as it is.
    var offerIcon by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    offerIcon?.let { key -> AppIconDialog(key) { offerIcon = null } }
    fun pick(look: PrismLook) {
        // beta87: while the icon follows Day and Night by itself, it isn't offered (it follows the theme on screen).
        AppIcons.load(context)
        if (!AppIcons.following && look.key != AppIcons.current(context)) offerIcon = look.key
        dev.nostafobic.prism.design.PrismHaptics.select(view)
        store.setPreferences { p ->
            val next = if (look.dark) p.copy(nightLook = look.key) else p.copy(dayLook = look.key)
            // With Day or Night forced at the top, the pick shows at once (the other half switches over to it).
            when (p.theme) { "light", "dark" -> next.copy(theme = if (look.dark) "dark" else "light"); else -> next }
        }
        if (prefs.theme == "system") toast.show("${look.name} is your ${if (look.dark) "night" else "day"} theme. It shows when the phone is in ${if (look.dark) "dark" else "light"} mode.")
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = maxOf(PrismLooks.light.size, PrismLooks.dark.size)
        val gap = PrismSpace.s
        val slot = minOf((maxWidth - gap * (columns - 1)) / columns, 56.dp)
        Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            ThemeRow("By day", PrismLooks.light, prefs.dayLook, slot, gap, ::pick)
            ThemeRow("By night", PrismLooks.dark, prefs.nightLook, slot, gap, ::pick)
            Note("Day, Night or Auto: the switch at the top right. Video always plays on black.")
        }
    }
}

@Composable
private fun ThemeRow(label: String, looks: List<PrismLook>, chosen: String, slot: Dp, gap: Dp, pick: (PrismLook) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PrismText(label, style = Prism.type.label, color = PrismColors.Muted, modifier = Modifier.weight(1f))
            // The chosen theme's name, crossfading when it changes.
            Crossfade(looks.firstOrNull { it.key == chosen }?.name ?: "", animationSpec = tween(220), label = "Chosen theme") { name ->
                PrismText(name, style = Prism.type.label)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            looks.forEach { look -> ThemeChip(look, look.key == chosen, Modifier.size(slot)) { pick(look) } }
        }
    }
}

/** One theme as a small chip: its page colour, "Aa" in its display face and title colour, and its accent pill. */
@Composable
internal fun ThemeChip(look: PrismLook, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = look.palette
    val type = remember(look.type) { look.type.typography() }
    val ring by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "Chosen")
    val outer = RoundedCornerShape(30)
    val inner = RoundedCornerShape(26)
    val edge = PrismColors.White
    val line = PrismColors.Line
    Box(
        modifier
            .prismClickable(label = "Use ${look.name}", shape = outer, onClick = onClick)
            .semantics { selected = chosen; contentDescription = "${look.name}. ${look.mood}" }
            // The chosen ring sits just outside the chip and springs in.
            .drawBehind {
                if (ring > 0.01f) drawRoundRect(edge.copy(alpha = ring.coerceIn(0f, 1f)), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.minDimension * 0.30f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx() * ring.coerceIn(0f, 1.2f)))
            }
            .padding(4.dp)
            .graphicsLayer { val s = 0.94f + 0.06f * ring; scaleX = s; scaleY = s }
            .clip(inner)
            .background(p.background)
            .border(1.dp, line.copy(alpha = 0.6f), inner),
    ) {
        PrismText(if (look.type.caps) "AA" else "Aa", style = type.largeTitle.copy(fontSize = 15.sp, lineHeight = 16.sp, letterSpacing = 0.sp),
            color = p.title, maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 5.dp))
        Box(Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 7.dp).width(16.dp).height(5.dp).clip(CircleShape).background(p.accent)
            .border(0.5.dp, p.ink.copy(alpha = if (p.accent.luminance() > 0.85f) 0.25f else 0f), CircleShape))
    }
}
