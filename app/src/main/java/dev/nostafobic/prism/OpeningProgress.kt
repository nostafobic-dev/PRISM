package dev.nostafobic.prism

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.cloud.CloudTransfer
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.rememberReducedMotion
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * A cloud file being fetched so it can open (beta51, owner: tapping a document gave no sign anything was happening).
 * [fraction] is null until its size is known; [waiting] while another transfer goes first; [done] once it's here.
 */
@Immutable
internal data class Opening(val fraction: Float? = null, val waiting: Boolean = false, val done: Boolean = false)

/** How far the download of file [key] ([Cloud.transferKey]) is, from the cloud's transfers; to the percent, so a row redraws at most 100 times. */
internal fun openingFrom(transfers: List<CloudTransfer>, key: String): Opening {
    val t = transfers.lastOrNull { it.node == key && it.state != CloudTransfer.State.Done && it.state != CloudTransfer.State.Failed }
    val fraction = t?.fraction?.takeIf { t.state == CloudTransfer.State.Running }?.let { kotlin.math.floor(it * 100f) / 100f }
    return Opening(fraction, waiting = t?.state == CloudTransfer.State.Waiting)
}

/** The row of file [id] while it opens: only that row follows the download, and only when its percent changes. */
@Composable
internal fun openingState(cloud: Cloud, space: CloudSpace, id: String, done: Boolean): Opening {
    val key = Cloud.transferKey(space, id)
    val flow = remember(key) { cloud.transfers.map { openingFrom(it, key) }.distinctUntilChanged() }
    val now by flow.collectAsState(Opening())
    return if (done) Opening(done = true) else now
}

/** What a row says while its file opens. */
internal fun Opening.label(): String = when {
    done -> "Opening…"
    waiting -> "Waiting for the transfer before it…"
    fraction == null -> "Getting it from your cloud…"
    else -> "Downloading to open · ${(fraction * 100).toInt()}%"
}

/**
 * Over a row's icon while its file opens: the icon dims, a ring fills with the download (spinning while the size
 * isn't known) and a tick pops in when it's done. Every moving value is read while drawing.
 */
@Composable
internal fun BoxScope.OpeningRing(opening: Opening) {
    val reduced = rememberReducedMotion()
    val motion = rememberInfiniteTransition(label = "Opening")
    val spin = motion.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "Spin")
    val breathe = motion.animateFloat(0.92f, 1.06f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "Breathe")
    val fill = animateFloatAsState(if (opening.done) 1f else opening.fraction ?: 0f, spring(dampingRatio = 0.9f, stiffness = 300f), label = "Fill")
    val tick = animateFloatAsState(if (opening.done) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 520f), label = "Tick")
    val accent = PrismColors.Accent
    val track = Color.White.copy(alpha = 0.22f)
    val known = opening.fraction != null || opening.done
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)).drawBehind {
        val stroke = 3.dp.toPx()
        val inset = stroke / 2 + 6.dp.toPx()
        val arc = Size(size.width - inset * 2, size.height - inset * 2)
        val at = Offset(inset, inset)
        drawArc(track, 0f, 360f, false, at, arc, style = Stroke(stroke))
        val turn = if (reduced) 0f else spin.value
        if (known) drawArc(accent, -90f, 360f * fill.value, false, at, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        // A short bright comet runs round the ring while it works, so a slow start still shows life.
        if (!opening.done) drawArc(if (known) Color.White.copy(alpha = 0.85f) else accent, turn - 90f, if (known) 28f else 90f, false, at, arc,
            style = Stroke(stroke, cap = StrokeCap.Round))
    })
    // The arrow breathes while it downloads; the tick takes its place when it's done.
    PrismIcon(R.drawable.ic_download, null, size = 18.dp, tint = Color.White,
        modifier = Modifier.align(Alignment.Center).graphicsLayer {
            val s = if (reduced) 1f else breathe.value
            alpha = 1f - tick.value; scaleX = s * (1f - tick.value); scaleY = s * (1f - tick.value)
        })
    Box(Modifier.align(Alignment.Center).size(22.dp).graphicsLayer { scaleX = tick.value; scaleY = tick.value; alpha = tick.value.coerceIn(0f, 1f) }
        .background(accent, CircleShape), contentAlignment = Alignment.Center) {
        PrismIcon(R.drawable.ic_check, null, size = 13.dp, tint = PrismColors.OnAccent)
    }
}

/** A compact bar under a row's details while its file opens, with a shine running along what's done. */
@Composable
internal fun OpeningBar(opening: Opening, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val motion = rememberInfiniteTransition(label = "Opening bar")
    val run = motion.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "Run")
    val fill = animateFloatAsState(if (opening.done) 1f else opening.fraction ?: 0f, spring(dampingRatio = 0.9f, stiffness = 300f), label = "Fill")
    val accent = PrismColors.Accent
    val known = opening.fraction != null || opening.done
    val shape = RoundedCornerShape(50)
    Box(modifier.fillMaxWidth().height(3.dp).clip(shape).background(PrismColors.Well)
        .semantics { if (opening.fraction != null) progressBarRangeInfo = ProgressBarRangeInfo(opening.fraction, 0f..1f) }
        .drawBehind {
            val r = CornerRadius(size.height / 2)
            if (known) {
                val w = size.width * fill.value
                drawRoundRect(accent, size = Size(w, size.height), cornerRadius = r)
                if (!reduced && !opening.done && w > 0f) {
                    val shine = size.width * 0.18f
                    val x = -shine + (w + shine) * run.value
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.7f), Color.Transparent), x, x + shine),
                        topLeft = Offset(x.coerceAtLeast(0f), 0f), size = Size((minOf(x + shine, w) - x.coerceAtLeast(0f)).coerceAtLeast(0f), size.height))
                }
            } else {
                // Not known yet: a piece slides along, the way GlassProgress shows waiting.
                val w = size.width * 0.3f
                val x = -w + (size.width + w) * (if (reduced) 0.5f else run.value)
                drawRoundRect(accent, Offset(x, 0f), Size(w, size.height), r)
            }
        })
}
