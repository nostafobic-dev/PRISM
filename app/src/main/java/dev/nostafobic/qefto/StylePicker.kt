package dev.nostafobic.qefto

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Shape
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
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.ButtonTone
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.buttonSurface
import dev.nostafobic.qefto.design.meniscus
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * You → Style (beta70, owner: "make options for motion animation, icons, tab bars like themes"): chips like the theme
 * picker's. Motion shows its character on a little track as you pick it; tab bars show a small drawing of each bar.
 * QEFTO's own motion and the Glass bar stay the defaults. 2.1.0 rc3 list, item 7 (owner, N-332): the Icons choice is
 * gone; every icon is Phosphor Light. 2.1.0 (N-341): Effects, Auto by default ([EffectQuality]); the other three lock
 * the level.
 */

@Composable
internal fun StylePicker(store: GrabStore, prefs: Preferences) {
    val view = androidx.compose.ui.platform.LocalView.current
    val motion = MotionStyle.of(prefs.motion)
    val bar = BarStyle.of(prefs.bar)
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
        // Motion
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
            Header(tr("Motion"), motion.label)
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                MotionStyle.entries.forEach { m ->
                    Chip(m.label, m == motion, Modifier.weight(1f).height(40.dp), tr("{} motion. {}", m.label, m.mood)) {
                        QeftoHaptics.select(view); store.setPreferences { it.copy(motion = m.key) }
                    }
                }
            }
            MotionPreview(motion)
            QeftoText(motion.mood, style = Qefto.type.caption, color = QeftoColors.Muted)
        }
        // Tab bar
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
            Header(tr("Tab bar"), bar.label)
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                BarStyle.entries.forEach { style ->
                    BarChip(style, style == bar, Modifier.weight(1f)) { QeftoHaptics.select(view); store.setPreferences { it.copy(bar = style.key) } }
                }
            }
            QeftoText(bar.mood, style = Qefto.type.caption, color = QeftoColors.Muted)
        }
        // Effects (2.1.0, N-341, the owner: "Auto (default), High, Balanced, Basic"): Auto shows the level it's at now.
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
            val effects = EffectsChoice.of(prefs.effects)
            val now by EffectQuality.autoLevel.collectAsState()
            Header(tr("Effects"), if (effects == EffectsChoice.Auto) tr("Auto · {}", now.label) else effects.label)
            ButtonRow(gap = QeftoSpace.xs) {
                EffectsChoice.entries.forEach { e ->
                    Chip(e.label, e == effects, Modifier.weight(1f).height(40.dp), tr("{} effects. {}", e.label, e.mood)) {
                        QeftoHaptics.select(view); store.setPreferences { it.copy(effects = e.key) }
                    }
                }
            }
            QeftoText(effects.mood, style = Qefto.type.caption, color = QeftoColors.Muted)
        }
    }
}

/** rc16: a part's label and its choice, as every section's parts open ([dev.nostafobic.qefto.design.SectionLabel]). */
@Composable
private fun Header(label: String, chosen: String) = dev.nostafobic.qefto.design.SectionLabel(label, chosen)

/**
 * A chip's frame. The owner after rc15 ("why some new option's selection ui are different? There's only white border
 * … it should be filled with theme colour … make them all same"; N-363): the chosen one is filled with the theme's
 * colour and the others are the kit's chip, as every chip in the app ([dev.nostafobic.qefto.design.GlassChoiceChip]);
 * until then a white ring sprang round the chosen one. [content] gets the words' colour.
 */
@Composable
private fun Frame(chosen: Boolean, modifier: Modifier, description: String, onClick: () -> Unit, shape: Shape = ChipShape,
    content: @Composable (Color) -> Unit) {
    val ink by animateColorAsState(if (chosen) QeftoColors.OnAccent else Qefto.palette.ink, label = "Chosen")
    Box(
        modifier
            .qeftoClickable(label = description, shape = shape, onClick = onClick)
            .semantics { selected = chosen; contentDescription = description }
            .padding(3.dp)
            .buttonSurface(if (chosen) ButtonTone.Chosen else ButtonTone.Glass, shape),
        contentAlignment = Alignment.Center,
    ) { content(ink) }
}

/** A text chip's shape: a pill, as the app's chips. */
private val ChipShape = RoundedCornerShape(QeftoRadius.buttonCompact)

@Composable
private fun Chip(label: String, chosen: Boolean, modifier: Modifier, description: String, onClick: () -> Unit) =
    Frame(chosen, modifier, description, onClick) { ink -> QeftoText(label, style = Qefto.type.caption.copy(fontSize = 12.sp), color = ink, maxLines = 1) }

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

/** A small drawing of each tab bar. */
@Composable
private fun BarChip(style: BarStyle, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = Qefto.palette
    Frame(chosen, modifier.height(72.dp), tr("{} tab bar. {}", style.label, style.mood), onClick, RoundedCornerShape(16.dp)) { ink ->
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
                        // N-363: on the chosen tile (the theme's colour) the ball keeps a rim of the bar so it still shows.
                        if (chosen) drawCircle(bar, r + 1.5.dp.toPx(), Offset(bx, top + 1.dp.toPx()))
                        drawCircle(p.accent, r, Offset(bx, top + 1.dp.toPx()))
                        for (i in 0 until 3) drawCircle(Color.White.copy(alpha = 0.6f), 2.5.dp.toPx(), Offset(size.width * (0.58f + i * 0.14f), top + h / 2))
                    }
                }
            }
            QeftoText(style.label, style = Qefto.type.caption.copy(fontSize = 11.sp), color = ink, maxLines = 1)
        }
    }
}
