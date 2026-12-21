package dev.nostafobic.qefto.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/*
 * beta79 (owner: "in some dark themes, the cloud card is shown in white (close to) colour, which catches the eyes …
 * the safe card doesn't follow themes"; chose "theme's own tones" and "theme gradient"). The big cards on the Cloud and
 * Files homes are made from each theme's own colours instead of the fixed hero colour (near-white in Ember Kiln,
 * Ice, Lilac and Snow) or a fixed violet.
 */

/**
 * A home's main card in the theme's own tones: the same family as the other cards, a step deeper, and a hairline edge.
 * Text on it uses the theme's ink and muted colours. rc27: made like the other cards ([glass]'s raised card): in Light
 * the page's weave shows through it, and its edge is lit from above ([litEdge]) with a soft shadow outside it, where a
 * hairline of one grey went all round. 2.1.0 part 2 (N2, N-326): the soft glow of the accent behind its big number is
 * gone, as the page's glows are; the card is one tone and the number carries it.
 */
fun Modifier.toneCard(shape: Shape): Modifier = composed {
    val p = Qefto.palette
    // 2.1.0 rc3 list part 7 (N-339): a light card on a dark page: a step deeper than the other cards, solid, lit like a
    // light theme's; what's on it takes the cards' colours ([OnCard], [card]).
    p.cards?.let { c ->
        return@composed glassShadow(shape, CARD_SHADOW_BLUR, CARD_SHADOW_DROP, CARD_SHADOW_DARK)
            .clip(shape).background(lerp(c.surface, c.well, 0.45f), shape).border(1.dp, litEdge(c), shape)
    }
    val base = if (p.dark) lerp(p.surface, p.background, 0.35f) else lerp(p.surface, p.well, 0.45f)
    // The calmer night (N-361): solid, with the night cards' hairline, no shadow ([nightBlock]).
    if (p.dark) return@composed Modifier.nightBlock(shape, p, base)
    val fill = when (LocalLook.current.surface) {
        SurfaceKind.Classic -> if (p.dark) CARD_FILL_DARK else CARD_FILL_LIGHT
        SurfaceKind.Flat -> CARD_FILL_FLAT
        SurfaceKind.Glass -> 1f
    }
    glassShadow(shape, CARD_SHADOW_BLUR, CARD_SHADOW_DROP, if (p.dark) CARD_SHADOW_DARK else CARD_SHADOW_LIGHT)
        .clip(shape).background(base.copy(alpha = fill), shape)
        .border(1.dp, litEdge(p), shape)
}

/**
 * The Safe card's lock: the theme's accent, or its violet where the accent is black, white or grey (Light and Dark), as
 * links take it ([markerColour]); 2.1.0 rc3 list part 7: on a light card whose bold colour doesn't read there, the
 * shade of it that does ([mark]). rc27 (owner's shot: Dark's Safe was a dull grey slab) gave the card a gradient of
 * this colour; 2.1.0 part 1 (N6, N-327) made the card plain, so the colour is on the lock only.
 */
internal fun safeKey(p: QeftoPalette): Color = if (p.accentEdge != null) p.mark else markerColour(p)

/**
 * The marker-pen colour of links (beta80): the theme's accent, or its violet where the accent is black, white or grey
 * (Light and Dark), so the stroke always has a colour.
 */
internal fun markerColour(p: QeftoPalette): Color {
    val a = p.accent
    val spread = maxOf(a.red, a.green, a.blue) - minOf(a.red, a.green, a.blue)
    return if (spread < 0.2f) p.violet else a
}

