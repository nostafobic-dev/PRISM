package dev.nostafobic.qefto.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 2.1.1 (the owner: "The language transition has no animation. So, it feels like something changed suddenly, out of
 * nowhere"; N-396): the language changes along a soft line that runs down the screen, the old words under it, the new ones
 * above, on the page and on the pop-up over it at once.
 *
 * Each window's content is a part ([languageSweep]). [run] takes a picture of every part in the old language, changes the
 * language under the pictures (so what that costs isn't seen), and moves the line. The line is read while drawing; nothing
 * recomposes for it. With Android's animations off the language simply changes.
 */
object LanguageSweep {
    internal class Part {
        /** Drawn through this while its picture is wanted. */
        var layer: GraphicsLayer? = null
        /** The part in the old language, until the line has passed it. */
        var old by mutableStateOf<ImageBitmap?>(null)
        var top = 0f
        var bottom = 0f
    }

    internal val parts = mutableListOf<Part>()
    internal var taking by mutableStateOf(false)
    /** Where the line is: 0 above every part, 1 below them all. */
    internal var line by mutableFloatStateOf(1f)
    internal var from = 0f
    internal var to = 0f
    var running = false
        private set

    /** Changes the language with [change], along the line. Left half-way (its page closed), the language is still changed. */
    suspend fun run(change: () -> Unit) {
        if (running) { change(); return }
        running = true
        var changed = false
        try {
            taking = true
            withFrameNanos {}; withFrameNanos {}
            val shown = parts.toList()
            withTimeoutOrNull(PICTURES_MS) { shown.forEach { part -> part.old = runCatching { part.layer?.toImageBitmap() }.getOrNull() } }
            line = 0f
            from = shown.minOfOrNull { it.top } ?: 0f
            to = shown.maxOfOrNull { it.bottom } ?: 0f
            taking = false
            withFrameNanos {}
            changed = true
            change()
            // The new language is laid out under the pictures first.
            withFrameNanos {}; withFrameNanos {}
            animate(0f, 1f, animationSpec = tween(SWEEP_MS, easing = Easing)) { v, _ -> line = v }
        } finally {
            if (!changed) change()
            taking = false; line = 1f; running = false
            parts.forEach { it.old = null }
        }
    }

    /** The longest the pictures may take (a frame or two on a phone); a part without one changes at once. */
    private const val PICTURES_MS = 400L
    internal const val SWEEP_MS = 520
    private val Easing = CubicBezierEasing(0.45f, 0f, 0.2f, 1f)
}

/** How soft the line is, from only new words to only old ones. */
private val SWEEP_EDGE = 140.dp

/** A part of the screen the language changes on along the line ([LanguageSweep]): the page, or a pop-up's content. */
internal fun Modifier.languageSweep(): Modifier = composed {
    val layer = rememberGraphicsLayer()
    val part = remember { LanguageSweep.Part() }
    part.layer = layer
    DisposableEffect(part) { LanguageSweep.parts += part; onDispose { LanguageSweep.parts -= part } }
    onGloballyPositioned { part.top = it.positionInWindow().y; part.bottom = part.top + it.size.height }
        .drawWithContent {
            val old = part.old
            when {
                old != null -> swept(old, part.top)
                LanguageSweep.taking -> { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                else -> drawContent()
            }
        }
}

/** The content above the line and the picture of the [old] words below it, mixed across [SWEEP_EDGE]. */
private fun ContentDrawScope.swept(old: ImageBitmap, top: Float) {
    val edge = SWEEP_EDGE.toPx()
    val at = LanguageSweep.from - top - edge + (LanguageSweep.to - LanguageSweep.from + edge) * LanguageSweep.line
    // The picture as tall as it was taken, where the part has changed its height since.
    val all = Rect(0f, 0f, size.width, maxOf(size.height, old.height.toFloat()))
    val room = all.size
    fun mask(first: Color, then: Color) = drawRect(Brush.verticalGradient(listOf(first, then), at, at + edge), size = room, blendMode = BlendMode.DstIn)
    drawIntoCanvas { canvas ->
        canvas.saveLayer(all, Paint())
        drawContent()
        mask(Color.Black, Color.Transparent)
        // Added, not laid over: the two halves of a mixed pixel make a whole one again.
        canvas.saveLayer(all, Paint().apply { blendMode = BlendMode.Plus })
        drawImage(old)
        mask(Color.Transparent, Color.Black)
        canvas.restore()
        canvas.restore()
    }
}
