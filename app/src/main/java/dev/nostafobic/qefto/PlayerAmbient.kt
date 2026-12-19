package dev.nostafobic.qefto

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
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.scale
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
 * rc23 (owner: "add YouTube's ambient mode"): the video's own colours glow softly into the black around it, as
 * YouTube's player does. A small copy of the frame showing ([PlayerActions.frame], [AMBIENT_FRAME_PX] wide) is taken
 * every [AMBIENT_EVERY_MS] while it plays (and once after a pause or a jump), blurred on the CPU ([softenPixels]),
 * drawn mirrored out from the picture's edges behind it and faded out away from it; each new copy crossfades over the last
 * ([AMBIENT_FADE_MS]), so the light follows the scene without flicker. rc23 kept full screen's bars black, as YouTube
 * does; rc24 (owner: "ambient mode doesn't work") lights them too, since QEFTO turns a wide video sideways by itself and
 * the upright view seldom shows. A switch in the player's options turns it off ([PlayerView.ambient]). Frames that
 * can't be read, or read all black, are noted in the beta log ([AmbientLog]), once each per video.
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

/**
 * rc24: notes in the beta log ([QeftoLog], when on) that ambient mode got no frame from the picture, or only black ones
 * (a phone whose PixelCopy can't read the video's surface returns either), once each per video ([reset]), so a log
 * the owner sends says which.
 */
internal object AmbientLog {
    private var unread = false
    private var black = 0

    fun reset() { unread = false; black = 0 }

    fun unread() {
        if (unread) return
        unread = true
        QeftoLog.w("player", "Ambient mode: the picture's frame couldn't be read")
    }

    /** Logged after a few black frames in a row (a video may well begin dark). */
    fun black() {
        if (++black == 5) QeftoLog.w("player", "Ambient mode: the picture's frames read all black")
    }
}

/** Whether every pixel of this (small) bitmap is black or nearly. */
internal fun Bitmap.allBlack(): Boolean {
    val px = IntArray(width * height)
    getPixels(px, 0, width, 0, 0, width, height)
    return px.all { ((it shr 16) and 0xFF) < 8 && ((it shr 8) and 0xFF) < 8 && (it and 0xFF) < 8 }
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

/**
 * The glow's area: the picture grown by [AMBIENT_REACH] of its shorter side on every side (less than a whole picture,
 * so the mirrored copies always cover it).
 */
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

/**
 * rc24: the four edges, in whole px, of the picture's mirrored neighbours along one axis: the copy before it from
 * [from] − size to [from], the picture itself, the copy after it to [to] + size.
 */
internal fun mirrorEdges(from: Float, to: Float): IntArray {
    val size = to - from
    return intArrayOf((from - size).roundToInt(), from.roundToInt(), to.roundToInt(), (to + size).roundToInt())
}

/**
 * rc24: the part of a frame [size] px along one axis that the mirrored copy at [place] shows (0 before the picture,
 * 1 beside it, 2 after it), as start and length: the nearer half before or after, the whole beside.
 */
internal fun mirrorSource(place: Int, size: Int): Pair<Int, Int> {
    val half = (size / 2).coerceAtLeast(1)
    return when (place) {
        0 -> 0 to half
        2 -> (size - half) to half
        else -> 0 to size
    }
}

/** The two softened frames being shown: [shown] fading in ([fade], 0…1) over [under]. */
@Stable
internal class AmbientLight {
    var shown by mutableStateOf<ImageBitmap?>(null)
        private set
    var under by mutableStateOf<ImageBitmap?>(null)
        private set
    val fade = Animatable(1f)
    /** Part 2: the lightest and darkest of the frames' bottom halves showing, for the page's glow ([pageGlowAlpha]). */
    var tone by mutableStateOf<FrameTone?>(null)
        private set

    suspend fun show(frame: ImageBitmap, tone: FrameTone? = null) {
        // The newer one stays underneath once it's mostly in, so a quick next frame never shows an older one.
        if (shown != null && fade.value >= 0.5f) under = shown
        // While the two cross, the glow can show either: both count.
        this.tone = if (tone == null) null else this.tone?.let { it + tone } ?: tone
        shown = frame
        fade.snapTo(0f)
        fade.animateTo(1f, tween(AMBIENT_FADE_MS))
        this.tone = tone
    }
}

/**
 * 2.1.0 rc3 list, part 2 (owner's item 8, Q5 "both, softer by day"; N-332/N-334): YouTube's glow from the picture into
 * the page under it. The frame's bottom half, mirrored as a reflection of the picture, lies across the top of the page
 * and fades into it [PAGE_GLOW_REACH] of the picture box's height down; at most [PAGE_GLOW_NIGHT] strong by night and
 * [PAGE_GLOW_DAY] by day, and never so strong that the title or the grey line under it drops below 4.5:1
 * ([pageGlowAlpha]).
 */
internal const val PAGE_GLOW_NIGHT = 0.34f
internal const val PAGE_GLOW_DAY = 0.2f
internal const val PAGE_GLOW_REACH = 1f

/** The lightest and darkest colours (by luminance) a softened frame can lay on the page. */
internal data class FrameTone(val lightest: Color, val darkest: Color) {
    /** Both frames' extremes, for the moment they cross. */
    operator fun plus(other: FrameTone) = FrameTone(
        if (other.lightest.luminance() > lightest.luminance()) other.lightest else lightest,
        if (other.darkest.luminance() < darkest.luminance()) other.darkest else darkest)
}

/** [frame]'s bottom half (the part the page's glow shows): its lightest and darkest pixels. */
internal fun frameTone(frame: Bitmap): FrameTone {
    val w = frame.width; val h = frame.height
    val top = h / 2
    val px = IntArray(w * (h - top))
    frame.getPixels(px, 0, w, 0, top, w, h - top)
    var light = Color.Black; var dark = Color.White
    var lightL = -1f; var darkL = 2f
    for (p in px) {
        val c = Color(p)
        val l = c.luminance()
        if (l > lightL) { lightL = l; light = c }
        if (l < darkL) { darkL = l; dark = c }
    }
    return FrameTone(light, dark)
}

/** [top] laid over [under] at [alpha], as the screen blends them. */
internal fun over(under: Color, top: Color, alpha: Float): Color = Color(
    under.red + (top.red - under.red) * alpha, under.green + (top.green - under.green) * alpha,
    under.blue + (top.blue - under.blue) * alpha, 1f)

/**
 * How strong the page's glow may be, at most [base]: each of [texts] (a colour and how much of the glow reaches it)
 * keeps 4.5:1 on [background] with the glow's lightest or darkest colour over it (or what it had, if less). No frame yet: none.
 */
internal fun pageGlowAlpha(base: Float, background: Color, texts: List<Pair<Color, Float>>, tone: FrameTone?): Float {
    if (tone == null || base <= 0f) return 0f
    val colours = listOf(tone.lightest, tone.darkest)
    fun ok(alpha: Float) = texts.all { (text, share) ->
        val need = minOf(4.5f, dev.nostafobic.qefto.design.contrastRatio(text, background)) - 0.01f
        colours.all { c -> dev.nostafobic.qefto.design.contrastRatio(text, over(background, c, alpha * share)) >= need }
    }
    if (ok(base)) return base
    var lo = 0f; var hi = base
    repeat(12) { val mid = (lo + hi) / 2f; if (ok(mid)) lo = mid else hi = mid }
    return lo
}

/** How much of the page's glow is left [y] px down a glow [reach] px long (light's soft fall-off). */
internal fun pageGlowShare(y: Float, reach: Float): Float = if (reach <= 0f) 0f else (1f - y / reach).coerceIn(0f, 1f).let { it * it }

/**
 * The page's glow ([PAGE_GLOW_REACH]), drawn on its own so the crossfades redraw only this. [on]: ambient mode is on.
 * [ink] and [muted]: the page's title and grey words, [titleY] and [noteY] px down, which keep their contrast.
 */
@Composable
internal fun PageGlow(light: AmbientLight, on: Boolean, dark: Boolean, background: Color, ink: Color, muted: Color,
    titleY: Float, noteY: Float, modifier: Modifier = Modifier) {
    if (!on) return
    Canvas(modifier) {
        val reach = size.height
        val tone = light.tone
        val texts = listOf(ink to pageGlowShare(titleY, reach), muted to pageGlowShare(noteY, reach))
        val alpha = pageGlowAlpha(if (dark) PAGE_GLOW_NIGHT else PAGE_GLOW_DAY, background, texts, tone)
        if (alpha <= 0.001f) return@Canvas
        val w = size.width.roundToInt(); val h = reach.roundToInt()
        if (w <= 0 || h <= 0) return@Canvas
        fun paint(image: ImageBitmap, a: Float) {
            // The frame's bottom half, turned over: the picture's lower edge meets its own reflection.
            val sh = (image.height / 2).coerceAtLeast(1)
            scale(1f, -1f, pivot = androidx.compose.ui.geometry.Offset(size.width / 2f, reach / 2f)) {
                drawImage(image, IntOffset(0, image.height - sh), IntSize(image.width, sh), IntOffset.Zero, IntSize(w, h),
                    alpha = a, filterQuality = FilterQuality.Low)
            }
        }
        // One layer at the glow's strength, so the two frames crossing never add up to more.
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(0f, 0f, size.width, reach), Paint().apply { this.alpha = alpha })
            light.under?.let { paint(it, 1f) }
            light.shown?.let { paint(it, light.fade.value) }
            canvas.restore()
        }
        // The page's own colour over it, none at the picture and all of it at the glow's end.
        val stops = (0..8).map { k -> val f = k / 8f; f to background.copy(alpha = 1f - pageGlowShare(f, 1f)) }.toTypedArray()
        drawRect(Brush.verticalGradient(*stops, startY = 0f, endY = reach))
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
        AmbientLog.reset()
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = Long.MIN_VALUE
            while (true) {
                val now = at()
                if (isPlaying() || now != last) {
                    val frame = withTimeoutOrNull(600) {
                        suspendCancellableCoroutine<Bitmap?> { c -> actions.frame(AMBIENT_FRAME_PX) { if (c.isActive) c.resume(it) } }
                    }
                    // The crossfade runs beside the wait, so a new frame comes every second, not every second and a fade.
                    if (frame == null) AmbientLog.unread() else if (frame.allBlack()) AmbientLog.black()
                    if (frame != null) withContext(Dispatchers.Default) { ambientSoften(frame).let { it to frameTone(it.asAndroidBitmap()) } }
                        .let { (soft, tone) -> launch { light.show(soft, tone) } }
                    last = now
                }
                delay(AMBIENT_EVERY_MS)
            }
        }
    }
    return light
}

/**
 * The glow behind a picture of [aspect]: the softened frame mirrored out from the picture's edges, strongest by them
 * and fading to nothing at the edge of [glowRect]. [strength] (0…1) is read while drawing, so fading it in or out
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
        // rc24: the frame mirrored out from each edge (and corner), so the light by an edge is the colour of the picture
        // there, as a reflection; rc23 stretched one copy over the glow, which put the frame's middle beside its edges.
        // Edges are rounded once and shared, so neighbouring copies meet without a seam.
        val xs = mirrorEdges(picture.left, picture.right)
        val ys = mirrorEdges(picture.top, picture.bottom)
        fun paint(image: ImageBitmap, alpha: Float) {
            for (i in 0..2) for (j in 0..2) {
                if (i == 1 && j == 1) continue
                val left = xs[i]; val top = ys[j]; val w = xs[i + 1] - left; val h = ys[j + 1] - top
                if (w <= 0 || h <= 0) continue
                // Each copy takes the frame's nearer half only, so the light never carries its far side's colours.
                val (sx, sw) = mirrorSource(i, image.width)
                val (sy, sh) = mirrorSource(j, image.height)
                scale(if (i == 1) 1f else -1f, if (j == 1) 1f else -1f, pivot = androidx.compose.ui.geometry.Offset(left + w / 2f, top + h / 2f)) {
                    drawImage(image, IntOffset(sx, sy), IntSize(sw, sh), IntOffset(left, top), IntSize(w, h),
                        alpha = alpha, filterQuality = FilterQuality.Low)
                }
            }
        }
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
