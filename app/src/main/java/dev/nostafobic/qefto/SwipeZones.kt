package dev.nostafobic.qefto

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
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.tr

/** How many times full screen introduces its swipe zones (beta51; beta52, owner: only the first time). */
internal const val ZONE_INTRO_TIMES = 1

/** Counts the introductions, so they stop once the zones are known. True when this one should show. */
internal fun takeZoneIntro(context: Context): Boolean {
    val prefs = context.getSharedPreferences("qefto.player", Context.MODE_PRIVATE)
    val seen = prefs.getInt("zoneIntro", 0)
    if (seen >= ZONE_INTRO_TIMES) return false
    prefs.edit().putInt("zoneIntro", seen + 1).apply()
    return true
}

/**
 * The video's three swipe zones (beta51, owner): brightness on the left, the middle, volume on the right (2.1.0 rc3
 * list, part 3: a quarter each side, the middle half; 2.1.0, N-352: the middle's swipe down minimized, it seeks sideways
 * now like the rest). The first time full screen opens ([ZONE_INTRO_TIMES]) they show for a moment, and the zone a swipe is in
 * ([active]) lights up while they do. beta52 (owner): after that nothing shows; the zones still work. Draws only;
 * touches pass through. [intro] forces the introduction on or off (screenshot tests).
 */
@Composable
internal fun SwipeZones(active: VideoZone?, modifier: Modifier = Modifier, intro: Boolean? = null,
    /** beta95: where the labels sit, top to bottom (0.5 the middle); upright they go above the player's centre buttons. */
    labelsAt: Float = 0.5f,
    /** What the middle's swipe does. */
    middle: String = tr("Jump\nswipe sideways"),
    /** The checkup's E10: told while the introduction shows, so the player keeps its controls out of its way. */
    onIntro: (Boolean) -> Unit = {},
    /** A touch ends the introduction. */
    ended: Boolean = false) {
    val context = LocalContext.current
    var showing by remember { mutableStateOf(intro ?: takeZoneIntro(context)) }
    LaunchedEffect(Unit) { if (showing && intro == null) { kotlinx.coroutines.delay(3_200); showing = false } }
    LaunchedEffect(ended) { if (ended) showing = false }
    LaunchedEffect(showing) { onIntro(showing) }
    // Read in drawing and layer lambdas only, so the fades don't recompose the player.
    val shown = animateFloatAsState(if (showing) 1f else 0f, tween(if (showing) 260 else 520), label = "Zones intro")
    Row(modifier) {
        VideoZone.entries.forEachIndexed { i, zone ->
            val lit = animateFloatAsState(if (active == zone) 1f else 0f, tween(if (active == zone) 140 else 380), label = "Zone lit")
            // 2.1.0 rc3 list, part 3 (owner's item 16): brightness and volume take the outer quarters, the middle half.
            Box(Modifier.weight(if (zone == VideoZone.Middle) 2f else 1f).fillMaxHeight().drawBehind {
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
                Column(Modifier.align(androidx.compose.ui.BiasAlignment(0f, labelsAt * 2f - 1f)).padding(QeftoSpace.m).graphicsLayer {
                    alpha = shown.value
                    val s = 0.9f + 0.1f * shown.value; scaleX = s; scaleY = s
                    translationY = (1f - shown.value) * 12.dp.toPx() * (if (zone == VideoZone.Middle) -1f else 1f)
                }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                    QeftoIcon(when (zone) {
                        VideoZone.Brightness -> R.drawable.ic_brightness
                        VideoZone.Middle -> R.drawable.ic_swap
                        VideoZone.Volume -> R.drawable.ic_volume
                    }, null, size = 28.dp, tint = Color.White)
                    QeftoText(when (zone) {
                        VideoZone.Brightness -> tr("Brightness\nswipe up or down")
                        VideoZone.Middle -> middle
                        VideoZone.Volume -> tr("Volume\nswipe up or down")
                    }, style = Qefto.type.caption, color = Color.White, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/**
 * The sideways swipe's seek (2.0.1 part 5; beta43 had one fixed 90 s per screen width, owner: "I need to swipe edge to
 * edge and get only 1 min seek"). How much video one screen width moves through depends on two things:
 * - **the video's length** ([span]): a share of it that shrinks as videos get longer, 36 s × √minutes (a 1-minute clip
 *   36 s, 10 minutes 1:54, 25 minutes 3:00, 2 hours 6:34), never more than the video;
 * - **the finger's speed** ([gain]): a slow, careful swipe moves at half that, for fine steps; a quick one up to 1.8×.
 *   Faster than [FAST_DP_S] adds nothing more (the speed limit).
 * Whatever the speed, one screen width never moves more than [MAX_SPAN_MS] or the whole video (the sensitivity limit),
 * so one swipe can't race through a film.
 *
 * 2.1.1 (owner: "a small swipe seeks almost 10-15 sec. It should be 3-7 sec"; N-389): a width's worth isn't spread evenly
 * over it any more ([place]). The first [NEAR_DP] go at [START_MS] a dp in any video and at any speed (about 3 s for 7 mm,
 * 7 s for 1.5 cm); from there to [FAR_DP] it picks up, so a whole width still goes as far as it did.
 */
internal object SwipeSeek {
    /** A normal swipe across the whole width moves this much video per √minute of its length. */
    const val BASE_MS = 36_000.0
    /** The most one screen width can move, at any speed (owner: never 15 minutes in one swipe). */
    const val MAX_SPAN_MS = 8 * 60_000L
    /** Finger speeds, in dp per second: at or under [SLOW_DP_S] the finest steps, [NORMAL_DP_S] the length's own span, at or over [FAST_DP_S] the most. */
    const val SLOW_DP_S = 150f
    const val NORMAL_DP_S = 600f
    const val FAST_DP_S = 2000f
    /** The gain at the slowest and fastest speeds. */
    const val FINE = 0.5f
    const val QUICK = 1.8f
    /** A small swipe: how much video a dp moves, and how far it reaches before the swipe picks up, then runs at its full rate. */
    const val START_MS = 72.0
    const val NEAR_DP = 96f
    const val FAR_DP = 224f

    /** Milliseconds of video for one screen width at a normal swipe, for a video [durationMs] long. */
    fun span(durationMs: Long): Double {
        if (durationMs <= 0) return 0.0
        val minutes = durationMs / 60_000.0
        return minOf(BASE_MS * kotlin.math.sqrt(minutes), durationMs.toDouble())
    }

    /** How much more or less than [span] a finger moving at [dpPerSecond] gets (eased on a log scale between the speeds). */
    fun gain(dpPerSecond: Float): Float {
        val v = dpPerSecond.coerceIn(SLOW_DP_S, FAST_DP_S)
        fun along(a: Float, b: Float) = (kotlin.math.ln(v / a) / kotlin.math.ln(b / a)).coerceIn(0f, 1f)
        return if (v <= NORMAL_DP_S) FINE + (1f - FINE) * smooth(along(SLOW_DP_S, NORMAL_DP_S))
        else 1f + (QUICK - 1f) * smooth(along(NORMAL_DP_S, FAST_DP_S))
    }

    /** Milliseconds of video for one screen width at [dpPerSecond]: [span] × [gain], within the limits. */
    fun width(durationMs: Long, dpPerSecond: Float): Double =
        minOf(span(durationMs) * gain(dpPerSecond), MAX_SPAN_MS.toDouble(), durationMs.toDouble().coerceAtLeast(0.0))

    /**
     * Where a finger [dp] from its start (either way) has got to, in milliseconds of video, on a screen [screenDp] wide. Back
     * at its start it's back at 0; a clip so short that a dp moves less than [START_MS] goes evenly all the way.
     */
    fun place(dp: Float, durationMs: Long, dpPerSecond: Float, screenDp: Float): Double {
        val whole = width(durationMs, dpPerSecond)
        if (screenDp <= 0f || whole <= 0.0) return 0.0
        val near = minOf(NEAR_DP, screenDp * 0.25f).toDouble()
        val far = minOf(FAR_DP, screenDp * 0.55f).toDouble()
        /** How much of [x] dp is at the full rate: none up to [near], all of it past [far]. */
        fun picked(x: Double): Double {
            val t = ((x - near) / (far - near)).coerceIn(0.0, 1.0)
            return (far - near) * (t * t * t - t * t * t * t / 2) + (x - far).coerceAtLeast(0.0)
        }
        val start = minOf(START_MS, whole / screenDp)
        val x = kotlin.math.abs(dp).toDouble()
        return kotlin.math.sign(dp) * (start * x + (whole - start * screenDp) / picked(screenDp.toDouble()) * picked(x))
    }

    private fun smooth(t: Float) = t * t * (3f - 2f * t)
}

/**
 * The finger's speed during a swipe, in dp per second, smoothed so one uneven touch event doesn't jump the gain
 * ([SwipeSeek.gain]). [start] at the drag's start, then [step] with each move.
 */
internal class SwipePace {
    private var pace = -1f
    fun start() { pace = -1f }
    /** Takes a move of [dp] over [ms] and returns the smoothed speed. */
    fun step(dp: Float, ms: Long): Float {
        if (ms <= 0) return if (pace < 0f) SwipeSeek.NORMAL_DP_S else pace
        val now = kotlin.math.abs(dp) * 1000f / ms
        pace = if (pace < 0f) now else pace + (now - pace) * 0.35f
        return pace
    }
}
