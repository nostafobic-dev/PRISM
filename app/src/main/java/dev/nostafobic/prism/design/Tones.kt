package dev.nostafobic.prism.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/*
 * beta79 (owner: "in some dark themes, the cloud card is shown in white (close to) colour, which catches the eyes …
 * the safe card doesn't follow themes"; chose "theme's own tones" and "theme gradient"). The big cards on the Cloud and
 * Files homes are made from each theme's own colours instead of the fixed hero colour (near-white in Ember Kiln,
 * Ice, Lilac and Snow) or a fixed violet.
 */

/**
 * A home's main card in the theme's own tones: the same family as the other cards, a step deeper, with a soft glow of
 * the accent behind its big number, and a hairline edge. Text on it uses the theme's ink and muted colours.
 */
fun Modifier.toneCard(shape: Shape): Modifier = composed {
    val p = Prism.palette
    val base = if (p.dark) lerp(p.surface, p.background, 0.35f) else lerp(p.surface, p.well, 0.45f)
    val glow = p.accent.copy(alpha = if (p.dark) 0.26f else 0.2f)
    clip(shape).background(base, shape)
        .drawBehind {
            drawRect(Brush.radialGradient(listOf(glow, Color.Transparent), Offset(size.width * 0.22f, size.height * 0.42f), size.width * 0.75f))
        }
        .border(1.dp, p.line, shape)
}

/** The Safe card's gradient: deep tones of the theme's accent (violet where the accent is near black), dark enough for white text. */
internal fun safeColours(p: PrismPalette): List<Color> {
    val key = if (p.accent.luminance() < 0.08f) p.violet else p.accent
    return listOf(lerp(key, Color.Black, 0.82f), lerp(key, Color.Black, 0.62f), lerp(key, Color.Black, 0.5f))
}

/** What the Safe card's lock sits in: the theme's accent, or its violet where the accent is near black. */
internal fun safeKey(p: PrismPalette): Color = if (p.accent.luminance() < 0.08f) p.violet else p.accent

/**
 * The marker-pen colour of links (beta80): the theme's accent, or its violet where the accent is black, white or grey
 * (Light and Dark), so the stroke always has a colour.
 */
internal fun markerColour(p: PrismPalette): Color {
    val a = p.accent
    val spread = maxOf(a.red, a.green, a.blue) - minOf(a.red, a.green, a.blue)
    return if (spread < 0.2f) p.violet else a
}

