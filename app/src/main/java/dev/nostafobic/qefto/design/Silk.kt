package dev.nostafobic.qefto.design

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/*
 * The themes' backdrop. beta65 (owner: "slowly moving") gave the named themes a moving silk: two soft glows of their
 * colours drifting on long loops and a faint sheen sliding across. 2.1.0 part 2 (N2, N-326; the owner: "remove the
 * glows and the sheen"): every theme's page is its own colour, still, with nothing drawn over it but the texture (none
 * at night, N3), as Light and Dark's always was ([qeftoField]). Nothing redraws it on a timer any more.
 */

/**
 * The page backdrop for the current theme. rc18 (N-286): the theme's texture lies over it; rc21 (owner: "remove the
 * texture move when scrolling"): still, lined up with the window. rc21: with [frosted] (provide it to the pages as
 * [LocalFrostedField]), the texture is drawn frosted under the pages' see-through cards.
 */
fun Modifier.qeftoBackdrop(frosted: FrostedField? = null): Modifier = composed {
    val texture = rememberTexture()
    val field = Modifier.qeftoField(LocalSpectrum.current)
    if (texture == null) return@composed field
    val origin = remember { arrayOf(Offset.Zero) }
    field.onGloballyPositioned { origin[0] = it.positionInRoot() }.drawWithCache {
        // Read here, so the field draws again only when a card comes, moves or goes.
        val soft = if (texture.soft != null) frosted?.area(origin[0]) else null
        onDrawBehind { drawTexture(texture, origin[0].y, soft = soft) }
    }
}
