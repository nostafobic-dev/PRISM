package dev.nostafobic.prism

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * rc23 (owner: "add YouTube's ambient mode"): upright, the video's own colours glow softly into the black around it,
 * as YouTube's player does. A small copy of the frame showing ([PlayerActions.frame], [AMBIENT_FRAME_PX] wide) is taken
 * every [AMBIENT_EVERY_MS] while it plays (and once after a pause or a jump), blurred on the CPU ([softenPixels]),
 * drawn stretched behind the picture and faded out away from it; each new copy crossfades over the last
 * ([AMBIENT_FADE_MS]), so the light follows the scene without flicker. Full screen keeps its black bars, as YouTube
 * does. A switch in the player's options turns it off ([PlayerView.ambient]).
 */
internal const val AMBIENT_FRAME_PX = 64
internal const val AMBIENT_EVERY_MS = 1_000L
internal const val AMBIENT_FADE_MS = 900

/** How strongly the glow shows at the picture's edge (it fades to nothing further out). */
internal const val AMBIENT_STRENGTH = 0.6f

/** How far the glow reaches past the picture's edges, as a share of the picture's shorter side. */
internal const val AMBIENT_REACH = 0.9f

/**
 * A soft copy of [px] (ARGB, [w]×[h]): [passes] box blurs of [radius] pixels across, then down, which together come
 * close to a Gaussian. Edges repeat their last pixel. Opaque out.
 */
internal fun softenPixels(px: IntArray, w: Int, h: Int, radius: Int, passes: Int = 3): IntArray {
    if (w <= 0 || h <= 0 || radius <= 0) return px.copyOf()
    val r = IntArray(w * h) { (px[it] shr 16) and 0xFF }
    val g = IntArray(w * h) { (px[it] shr 8) and 0xFF }
    val b = IntArray(w * h) { px[it] and 0xFF }
    val tmp = IntArray(maxOf(w, h))
    fun blur(ch: IntArray) {
        // Across each row, then down each column, with a running sum.
        for (y in 0 until h) line(ch, tmp, y * w, 1, w, radius)
        for (x in 0 until w) line(ch, tmp, x, w, h, radius)
    }
    repeat(passes) { blur(r); blur(g); blur(b) }
    return IntArray(w * h) { (0xFF shl 24) or (r[it] shl 16) or (g[it] shl 8) or b[it] }
}

/** One box blur along a line of [n] values in [ch], from [start] in steps of [step]. */
private fun line(ch: IntArray, tmp: IntArray, start: Int, step: Int, n: Int, radius: Int) {
    for (i in 0 until n) tmp[i] = ch[start + i * step]
    val span = radius * 2 + 1
    var sum = 0
    for (k in -radius..radius) sum += tmp[k.coerceIn(0, n - 1)]
    for (i in 0 until n) {
        ch[start + i * step] = (sum + span / 2) / span
        sum += tmp[(i + radius + 1).coerceAtMost(n - 1)] - tmp[(i - radius).coerceAtLeast(0)]
    }
}

/** The frame, softened for the glow: blurred by about a sixth of its width. */
internal fun ambientSoften(frame: Bitmap): ImageBitmap {
    val w = frame.width; val h = frame.height
    val px = IntArray(w * h)
    frame.getPixels(px, 0, w, 0, 0, w, h)
    val soft = softenPixels(px, w, h, radius = (w / 12).coerceAtLeast(2))
    return Bitmap.createBitmap(soft, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Where a picture of [aspect] (width / height) sits, fitted and centred, in a stage of [stage]. */
internal fun fitRect(stage: Size, aspect: Float): Rect {
    if (stage.width <= 0f || stage.height <= 0f || aspect <= 0f) return Rect.Zero
    val w: Float; val h: Float
    if (stage.width / stage.height > aspect) { h = stage.height; w = h * aspect } else { w = stage.width; h = w / aspect }
    val left = (stage.width - w) / 2f; val top = (stage.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

/** The glow's area: the picture grown by [AMBIENT_REACH] of its shorter side on every side. */
internal fun glowRect(picture: Rect): Rect {
    val reach = minOf(picture.width, picture.height) * AMBIENT_REACH
    return Rect(picture.left - reach, picture.top - reach, picture.right + reach, picture.bottom + reach)
}

/**
 * The glow's mask along one axis of a glow [length] long, with the picture from [near] to [far] in it: nothing at the
 * glow's ends, rising as the square of the way in (light's soft fall-off) to full at the picture's edges.
 */
internal fun falloff(near: Float, far: Float, length: Float, steps: Int = 8): Array<Pair<Float, Color>> {
    if (length <= 0f) return arrayOf(0f to Color.Black, 1f to Color.Black)
    val a = (near / length).coerceIn(0f, 1f); val b = (far / length).coerceIn(a, 1f)
    val rise = (0..steps).map { k -> val f = k / steps.toFloat(); a * f to Color.Black.copy(alpha = f * f) }
    val drop = (0..steps).map { k -> val f = k / steps.toFloat(); b + (1f - b) * f to Color.Black.copy(alpha = (1f - f) * (1f - f)) }
    return (rise + drop).toTypedArray()
}

/** The two softened frames being shown: [shown] fading in ([fade], 0…1) over [under]. */
@Stable
internal class AmbientLight {
    var shown by mutableStateOf<ImageBitmap?>(null)
        private set
    var under by mutableStateOf<ImageBitmap?>(null)
        private set
    val fade = Animatable(1f)

    suspend fun show(frame: ImageBitmap) {
        // The newer one stays underneath once it's mostly in, so a quick next frame never shows an older one.
        if (shown != null && fade.value >= 0.5f) under = shown
        shown = frame
        fade.snapTo(0f)
        fade.animateTo(1f, tween(AMBIENT_FADE_MS))
    }
}

/**
 * Keeps [AmbientLight] fed while [on]: a frame every [AMBIENT_EVERY_MS] while [playing], and one more whenever the
 * position moves while paused (a jump). Only while the screen is started; [key] (the item) starts it over.
 */
@Composable
internal fun rememberAmbientLight(on: Boolean, key: Any?, actions: PlayerActions, playing: () -> Boolean, position: () -> Long): AmbientLight {
    val light = remember { AmbientLight() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isPlaying by rememberUpdatedState(playing)
    val at by rememberUpdatedState(position)
    LaunchedEffect(on, key, lifecycle) {
        if (!on) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = Long.MIN_VALUE
            while (true) {
                val now = at()
                if (isPlaying() || now != last) {
                    val frame = withTimeoutOrNull(600) {
                        suspendCancellableCoroutine<Bitmap?> { c -> actions.frame(AMBIENT_FRAME_PX) { if (c.isActive) c.resume(it) } }
                    }
                    // The crossfade runs beside the wait, so a new frame comes every second, not every second and a fade.
                    if (frame != null) withContext(Dispatchers.Default) { ambientSoften(frame) }.let { soft -> launch { light.show(soft) } }
                    last = now
                }
                delay(AMBIENT_EVERY_MS)
            }
        }
    }
    return light
}

/**
 * The glow behind a picture of [aspect]: the softened frame stretched over [glowRect], strongest at the picture's
 * edge and fading to nothing at the glow's own edge. [strength] (0…1) is read while drawing, so fading it in or out
 * only redraws this.
 */
@Composable
internal fun AmbientGlow(light: AmbientLight, aspect: Float, strength: () -> Float, modifier: Modifier = Modifier) {
    Canvas(modifier.graphicsLayer {
        alpha = (strength() * AMBIENT_STRENGTH).coerceIn(0f, 1f)
        // Its own layer: the fade below cuts into the glow only, never the black behind it.
        compositingStrategy = CompositingStrategy.Offscreen
    }) {
        if (strength() <= 0.001f) return@Canvas
        val picture = fitRect(size, aspect)
        if (picture.isEmpty) return@Canvas
        val glow = glowRect(picture)
        val at = IntOffset(glow.left.roundToInt(), glow.top.roundToInt())
        val to = IntSize(glow.width.roundToInt(), glow.height.roundToInt())
        fun paint(image: ImageBitmap, alpha: Float) = drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), at, to,
            alpha = alpha, filterQuality = FilterQuality.Low)
        light.under?.let { paint(it, 1f) }
        light.shown?.let { paint(it, light.fade.value) }
        // Strongest by the picture, gone at the glow's edge, on each side (the gradients span the glow, which may reach
        // off screen).
        drawRect(Brush.verticalGradient(*falloff(picture.top - glow.top, picture.bottom - glow.top, glow.height), startY = glow.top, endY = glow.bottom),
            blendMode = BlendMode.DstIn)
        drawRect(Brush.horizontalGradient(*falloff(picture.left - glow.left, picture.right - glow.left, glow.width), startX = glow.left, endX = glow.right),
            blendMode = BlendMode.DstIn)
    }
}
