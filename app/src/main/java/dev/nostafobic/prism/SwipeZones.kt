package dev.nostafobic.prism

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText

/** How many times full screen introduces its swipe zones (beta51; beta52, owner: only the first time). */
internal const val ZONE_INTRO_TIMES = 1

/** Counts the introductions, so they stop once the zones are known. True when this one should show. */
internal fun takeZoneIntro(context: Context): Boolean {
    val prefs = context.getSharedPreferences("prism.player", Context.MODE_PRIVATE)
    val seen = prefs.getInt("zoneIntro", 0)
    if (seen >= ZONE_INTRO_TIMES) return false
    prefs.edit().putInt("zoneIntro", seen + 1).apply()
    return true
}

/**
 * The full-screen video's three swipe zones (beta51, owner): brightness on the left, minimize in the middle, volume on
 * the right. The first time full screen opens ([ZONE_INTRO_TIMES]) they show for a moment, and the zone a swipe is in
 * ([active]) lights up while they do. beta52 (owner): after that nothing shows; the zones still work. Draws only;
 * touches pass through. [intro] forces the introduction on or off (screenshot tests).
 */
@Composable
internal fun SwipeZones(active: VideoZone?, modifier: Modifier = Modifier, intro: Boolean? = null,
    /** beta95: where the labels sit, top to bottom (0.5 the middle); upright they go above the player's centre buttons. */
    labelsAt: Float = 0.5f,
    /** 2.0.1 part 3: what the middle's swipe down does (full screen leads back to the upright page now). */
    middle: String = "Minimize\nswipe down") {
    val context = LocalContext.current
    var showing by remember { mutableStateOf(intro ?: takeZoneIntro(context)) }
    LaunchedEffect(Unit) { if (showing && intro == null) { kotlinx.coroutines.delay(3_200); showing = false } }
    // Read in drawing and layer lambdas only, so the fades don't recompose the player.
    val shown = animateFloatAsState(if (showing) 1f else 0f, tween(if (showing) 260 else 520), label = "Zones intro")
    Row(modifier) {
        VideoZone.entries.forEachIndexed { i, zone ->
            val lit = animateFloatAsState(if (active == zone) 1f else 0f, tween(if (active == zone) 140 else 380), label = "Zone lit")
            Box(Modifier.weight(1f).fillMaxHeight().drawBehind {
                // beta52: a zone only lights while the introduction shows.
                val glow = (lit.value * 0.16f + 0.07f) * shown.value
                if (glow > 0.001f) drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = glow * 0.4f), Color.White.copy(alpha = glow), Color.White.copy(alpha = glow * 0.4f))))
                // The edges between zones, while they're introduced.
                if (i > 0 && shown.value > 0.001f) {
                    val dash = 10.dp.toPx(); val gap = 8.dp.toPx(); var y = size.height * 0.18f
                    while (y < size.height * 0.82f) {
                        drawLine(Color.White.copy(alpha = 0.45f * shown.value), Offset(0f, y), Offset(0f, minOf(y + dash, size.height * 0.82f)), strokeWidth = 1.5.dp.toPx())
                        y += dash + gap
                    }
                }
            }) {
                Column(Modifier.align(androidx.compose.ui.BiasAlignment(0f, labelsAt * 2f - 1f)).padding(PrismSpace.m).graphicsLayer {
                    alpha = shown.value
                    val s = 0.9f + 0.1f * shown.value; scaleX = s; scaleY = s
                    translationY = (1f - shown.value) * 12.dp.toPx() * (if (zone == VideoZone.Minimize) -1f else 1f)
                }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                    PrismIcon(when (zone) {
                        VideoZone.Brightness -> R.drawable.ic_brightness
                        VideoZone.Minimize -> R.drawable.ic_expand
                        VideoZone.Volume -> R.drawable.ic_volume
                    }, null, size = 28.dp, tint = Color.White)
                    PrismText(when (zone) {
                        VideoZone.Brightness -> "Brightness\nswipe up or down"
                        VideoZone.Minimize -> middle
                        VideoZone.Volume -> "Volume\nswipe up or down"
                    }, style = Prism.type.caption, color = Color.White, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
