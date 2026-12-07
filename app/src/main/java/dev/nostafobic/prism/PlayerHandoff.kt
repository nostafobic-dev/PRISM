package dev.nostafobic.prism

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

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
                    PixelCopy.request(view, bitmap, { result -> done(if (result == PixelCopy.SUCCESS) bitmap else null) }, main)
                }.onFailure { done(null) }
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

/**
 * beta90 (owner: "add those optional ideas"): small pictures of the video while you drag the seek bar or swipe to seek,
 * read from the file itself at the nearest keyframe (fast), every 2 s of the video, a few dozen kept. Only files on
 * the phone: a cloud video streams, so it shows the time alone, and the Safe's files are never read here.
 */
internal class SeekPreviews(private val context: android.content.Context) {
    private var uri: android.net.Uri? = null
    private var retriever: android.media.MediaMetadataRetriever? = null
    private val cache = android.util.LruCache<Long, ImageBitmap>(48)
    private val lock = kotlinx.coroutines.sync.Mutex()

    fun usable(uri: android.net.Uri?) = uri != null && (uri.scheme == "content" || uri.scheme == "file")

    suspend fun frame(uri: android.net.Uri, ms: Long): ImageBitmap? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        lock.lock()
        try {
            if (uri != this@SeekPreviews.uri) { runCatching { retriever?.release() }; retriever = null; cache.evictAll(); this@SeekPreviews.uri = uri }
            val at = ms.coerceAtLeast(0) / BUCKET_MS * BUCKET_MS
            cache.get(at)?.let { return@withContext it }
            val r = retriever ?: runCatching { android.media.MediaMetadataRetriever().also { it.setDataSource(context, uri) } }.getOrNull()?.also { retriever = it }
                ?: return@withContext null
            runCatching { r.getScaledFrameAtTime(at * 1000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 180) }.getOrNull()
                ?.asImageBitmap()?.also { cache.put(at, it) }
        } finally { lock.unlock() }
    }

    fun release() { runCatching { retriever?.release() }; retriever = null; cache.evictAll() }

    companion object { const val BUCKET_MS = 2_000L }
}

/** The picture at [ms] from [preview] (the last one stays while the next is read), for the seek bubble and the swipe. */
@Composable
internal fun SeekPreview(preview: suspend (Long) -> ImageBitmap?, ms: () -> Long, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    val bucket = ms() / SeekPreviews.BUCKET_MS
    LaunchedEffect(bucket) { preview(bucket * SeekPreviews.BUCKET_MS)?.let { shown = it } }
    val image = shown ?: return
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Image(image, null, modifier
        .width(168.dp)
        .aspectRatio(image.width.toFloat() / image.height.coerceAtLeast(1))
        .clip(shape)
        .border(1.5.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f), shape), contentScale = ContentScale.Crop)
}
