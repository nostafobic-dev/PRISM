package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale

/**
 * beta89 (owner's recordings: "the screen flashes between switches"): moving a video between the full player and the
 * floating box hands the picture from one surface to another, and the new one is black until the player draws a frame
 * on it. The last frame is carried across ([keep]) and shown on the new side until the player has drawn there
 * ([drawn]), then fades away, so the picture never blinks. It's dropped after [MAX_MS] in any case.
 */
internal object VideoHandoff {
    var still by mutableStateOf<ImageBitmap?>(null)
        private set
    /** Bumped with each new still, so the one showing knows when to time out. */
    var serial by mutableStateOf(0)
        private set

    fun keep(bitmap: Bitmap?) {
        still = bitmap?.asImageBitmap()
        serial++
    }

    /** The player drew a frame on the new surface: the still can go. */
    fun drawn() { still = null }

    const val MAX_MS = 1_200L

    /** The SurfaceView or TextureView inside [root] (the player's picture), or null. */
    fun findPicture(root: View): View? {
        if (root is SurfaceView || root is TextureView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findPicture(root.getChildAt(i))?.let { return it }
        return null
    }

    /**
     * The frame showing in [view], scaled to at most [maxWidth] wide, to [done] on the main thread (null when it can't
     * be read, such as a protected video). A SurfaceView is copied by Android's PixelCopy; a TextureView reads itself.
     */
    /** The last time a failed copy was noted ([failed]), so the beta log gets one line a minute at most. */
    private var failedAt = 0L

    private fun failed(why: String) {
        val now = android.os.SystemClock.uptimeMillis()
        if (failedAt != 0L && now - failedAt < 60_000) return
        failedAt = now
        QeftoLog.w("player", "Reading the picture's frame failed: $why")
    }

    fun capture(view: View, maxWidth: Int, done: (Bitmap?) -> Unit) {
        val w = view.width; val h = view.height
        if (w <= 0 || h <= 0) { done(null); return }
        val scale = (maxWidth.toFloat() / w).coerceAtMost(1f)
        val bw = (w * scale).toInt().coerceAtLeast(1); val bh = (h * scale).toInt().coerceAtLeast(1)
        when (view) {
            is TextureView -> done(runCatching { view.getBitmap(bw, bh) }.getOrNull())
            is SurfaceView -> {
                val bitmap = runCatching { Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return done(null)
                val main = Handler(Looper.getMainLooper())
                runCatching {
                    PixelCopy.request(view, bitmap, { result ->
                        // rc24: why a copy failed, in the beta log (ambient mode, the carried frame).
                        if (result != PixelCopy.SUCCESS) failed("PixelCopy result $result")
                        done(if (result == PixelCopy.SUCCESS) bitmap else null)
                    }, main)
                }.onFailure { failed(it.toString()); done(null) }
            }
            else -> done(null)
        }
    }
}

/** The carried frame over a picture that's just been handed the video ([VideoHandoff]); fades once the player draws. */
@Composable
internal fun HandoffStill(modifier: Modifier = Modifier) {
    val still = VideoHandoff.still
    val serial = VideoHandoff.serial
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    if (still != null) shown = still
    LaunchedEffect(serial) {
        if (VideoHandoff.still != null) { kotlinx.coroutines.delay(VideoHandoff.MAX_MS); if (VideoHandoff.serial == serial) VideoHandoff.drawn() }
    }
    val alpha by animateFloatAsState(if (still != null) 1f else 0f, tween(if (still != null) 0 else 180), label = "Handoff still")
    val image = shown ?: return
    if (alpha > 0f) Image(image, null, modifier.graphicsLayer { this.alpha = alpha }, contentScale = ContentScale.FillBounds)
}

