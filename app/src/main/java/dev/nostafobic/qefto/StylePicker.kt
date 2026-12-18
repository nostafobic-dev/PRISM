package dev.nostafobic.qefto

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.design.BarStyle
import dev.nostafobic.qefto.design.IconStyle
import dev.nostafobic.qefto.design.LocalIconStyle
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.meniscus
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberReducedMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * You → Style (beta70, owner: "make options for motion animation, icons, tab bars like themes"): chips like the theme
 * picker's. Motion shows its character on a little track as you pick it; icons show three of QEFTO's icons in that
 * style; tab bars show a small drawing of each bar. QEFTO's own motion, icons and Glass bar stay the defaults.
 */

@Composable
internal fun StylePicker(store: GrabStore, prefs: Preferences) {
    val view = androidx.compose.ui.platform.LocalView.current
    val motion = MotionStyle.of(prefs.motion)
    val icons = IconStyle.of(prefs.icons)
    val bar = BarStyle.of(prefs.bar)
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
        // Motion
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
            Header("Motion", motion.label)
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                MotionStyle.entries.forEach { m ->
                    Chip(m.label, m == motion, Modifier.weight(1f).height(40.dp), "${m.label} motion. ${m.mood}") {
                        QeftoHaptics.select(view); store.setPreferences { it.copy(motion = m.key) }
                    }
                }
            }
            MotionPreview(motion)
            QeftoText(motion.mood, style = Qefto.type.caption, color = QeftoColors.Muted)
        }
        // Icons
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
            Header("Icons", icons.label)
            IconStyle.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                    row.forEach { style ->
                        IconChip(style, style == icons, Modifier.weight(1f)) { QeftoHaptics.select(view); store.setPreferences { it.copy(icons = style.key) } }
                    }
                }
            }
        }
        // Tab bar
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
            Header("Tab bar", bar.label)
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                BarStyle.entries.forEach { style ->
                    BarChip(style, style == bar, Modifier.weight(1f)) { QeftoHaptics.select(view); store.setPreferences { it.copy(bar = style.key) } }
                }
            }
            QeftoText(bar.mood, style = Qefto.type.caption, color = QeftoColors.Muted)
        }
    }
}

/** rc16: a part's label and its choice, as every section's parts open ([dev.nostafobic.qefto.design.SectionLabel]). */
@Composable
private fun Header(label: String, chosen: String) = dev.nostafobic.qefto.design.SectionLabel(label, chosen)

/** A chip's frame: a ring that springs in when chosen, like the theme chips. */
@Composable
private fun Frame(chosen: Boolean, modifier: Modifier, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val ring by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "Chosen")
    val edge = QeftoColors.White
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .qeftoClickable(label = description, shape = shape, onClick = onClick)
            .semantics { selected = chosen; contentDescription = description }
            .drawBehind {
                if (ring > 0.01f) drawRoundRect(edge.copy(alpha = ring.coerceIn(0f, 1f)), cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx() * ring.coerceIn(0f, 1.2f)))
            }
            .padding(3.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(QeftoColors.Well),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Chip(label: String, chosen: Boolean, modifier: Modifier, description: String, onClick: () -> Unit) =
    Frame(chosen, modifier, description, onClick) { QeftoText(label, style = Qefto.type.caption.copy(fontSize = 12.sp), maxLines = 1) }

/**
 * The chosen motion's character: a dot crosses a track on that style's spring each time a style is picked (and once
 * when this shows), with a press-like squash as it sets off. Still with Android's animations off.
 */
@Composable
private fun MotionPreview(motion: MotionStyle) {
    val reduced = rememberReducedMotion()
    val x = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    val accent = QeftoColors.Accent
    LaunchedEffect(motion) {
        if (reduced) { x.snapTo(1f - x.value.coerceIn(0f, 1f).let { if (it > 0.5f) 1f else 0f }); return@LaunchedEffect }
        val to = if (x.value > 0.5f) 0f else 1f
        squash.animateTo(motion.depth(0.85f), motion.finePress())
        coroutineScope {
            launch { squash.animateTo(1f, motion.fineRelease()) }
            x.animateTo(to, motion.tab())
        }
    }
    Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(18.dp)).background(QeftoColors.Well)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = 11.dp.toPx()
            val cx = r + 8.dp.toPx() + (size.width - (r + 8.dp.toPx()) * 2) * x.value
            val s = squash.value
            drawOval(accent, Offset(cx - r / s, size.height / 2 - r * s), Size(r * 2 / s, r * 2 * s))
        }
    }
}

/** Three of QEFTO's icons in [style], with its name. */
@Composable
private fun IconChip(style: IconStyle, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Frame(chosen, modifier.height(64.dp), "${style.label} icons", onClick) {
        CompositionLocalProvider(LocalIconStyle provides style) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(R.drawable.ic_folder, R.drawable.ic_cloud, R.drawable.ic_settings).forEach { QeftoIcon(it, null, size = 18.dp) }
                }
                QeftoText(style.label, style = Qefto.type.caption.copy(fontSize = 11.sp), maxLines = 1)
            }
        }
    }
}

/** A small drawing of each tab bar. */
@Composable
private fun BarChip(style: BarStyle, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = Qefto.palette
    Frame(chosen, modifier.height(72.dp), "${style.label} tab bar. ${style.mood}", onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Canvas(Modifier.size(width = 120.dp, height = 34.dp)) {
                when (style) {
                    BarStyle.Glass -> {
                        val h = 22.dp.toPx(); val top = size.height - h
                        drawRoundRect(p.surface, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2))
                        drawRoundRect(p.line, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2), style = Stroke(1.dp.toPx()))
                        drawRoundRect(p.accent, Offset(4.dp.toPx(), top + 3.dp.toPx()), Size(size.width * 0.38f, h - 6.dp.toPx()), CornerRadius(h / 2))
                        for (i in 0 until 3) drawCircle(p.muted, 2.5.dp.toPx(), Offset(size.width * (0.58f + i * 0.14f), top + h / 2))
                    }
                    BarStyle.Meniscus -> {
                        val h = 22.dp.toPx(); val top = size.height - h; val r = 8.dp.toPx(); val bx = size.width * 0.35f
                        val bar = if (p.hero.luminance() < 0.3f) p.hero else Color(0xFF141518)
                        drawPath(meniscus(size.width, top, h, bx, r), bar)
                        drawCircle(p.accent, r, Offset(bx, top + 1.dp.toPx()))
                        for (i in 0 until 3) drawCircle(Color.White.copy(alpha = 0.6f), 2.5.dp.toPx(), Offset(size.width * (0.58f + i * 0.14f), top + h / 2))
                    }
                }
            }
            QeftoText(style.label, style = Qefto.type.caption.copy(fontSize = 11.sp), maxLines = 1)
        }
    }
}
