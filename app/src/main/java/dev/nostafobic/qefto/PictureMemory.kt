package dev.nostafobic.qefto

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.util.LruCache
import java.nio.ByteBuffer

/*
 * The checkup's part 1 (N-365): how much memory pictures may take, in one place. Before, every phone kept up to 64 MB of
 * Files previews and 64 MB for each cloud account until Qefto closed, and every preview was decoded far bigger than the
 * tile it was drawn in on a phone with a smaller screen.
 *
 * - [PictureBudget]: how much each kind of preview may keep, from the phone's memory. A phone with 8 GB keeps what it did.
 * - [PictureMemory]: gives it back when Android asks, and most of it when Qefto leaves the screen.
 * - [PreviewSize]: how big a preview is needed for where it's drawn, on this screen.
 */

/** The most each kind of preview keeps decoded, in bytes. */
internal data class PictureBudget(val files: Int, val cloud: Int, val safe: Int) {
    companion object {
        private const val MB = 1024 * 1024

        /** For a phone with [totalMemMb] of memory (what it reports, a little under what it's sold with). */
        fun of(totalMemMb: Long, lowRam: Boolean): PictureBudget {
            val files = if (lowRam || totalMemMb <= 0) 16 else (totalMemMb / 120).toInt().coerceIn(16, 64)
            return PictureBudget(files * MB, files * 3 / 4 * MB, (files / 4).coerceAtLeast(6) * MB)
        }
    }
}

/** Where a preview is drawn, for how big it has to be ([px]: its shorter side). */
internal enum class PreviewSize {
    /** The small square at the start of a file's row. */
    Row,
    /** A tile of the photo grid, three across. */
    Tile,
    /** An album's cover or a video's card, two across. */
    Half,
    /** Anything bigger: as big as previews are kept. */
    Full;

    fun px(context: Context): Int = context.resources.displayMetrics.let { px(it.widthPixels, it.density) }

    /** On a screen [width] px wide, at [density]. In steps of 16, so a split screen's odd width isn't a size of its own. */
    fun px(width: Int, density: Float): Int {
        val need = when (this) {
            Row -> 56 * density
            Tile -> width / 3f
            Half -> width / 2f
            Full -> return Int.MAX_VALUE
        }
        return ((need.toInt() + 15) / 16 * 16).coerceAtLeast(96)
    }
}

/** Previews kept decoded, by file, each with the size it was made for: a bigger one serves a smaller place, never the other way. */
internal class PreviewCache(maxBytes: Int) {
    private class Kept(val bitmap: Bitmap, val px: Int)
    private val cache = object : LruCache<String, Kept>(maxBytes.coerceAtLeast(1)) {
        override fun sizeOf(key: String, value: Kept) = value.bitmap.byteCount.coerceAtLeast(1)
    }

    fun get(key: String, px: Int): Bitmap? = cache.get(key)?.takeIf { it.px >= px }?.bitmap
    fun put(key: String, bitmap: Bitmap, px: Int) { synchronized(cache) { if ((cache.get(key)?.px ?: 0) < px) cache.put(key, Kept(bitmap, px)) } }
    fun remove(key: String) { cache.remove(key) }
    fun clear() = cache.evictAll()
    fun keep(share: Float) = cache.trimToSize((cache.maxSize() * share).toInt())
    val bytes get() = cache.size()
    val maxBytes get() = cache.maxSize()
}

internal object PictureMemory {
    /** What's kept, by name, and how to keep only a share of it. Accounts come and go, so they're held weakly. */
    private class Shelf(val name: String, val owner: java.lang.ref.WeakReference<Any>, val keep: (Any, Float) -> Unit, val bytes: (Any) -> Int)
    private val shelves = java.util.concurrent.CopyOnWriteArrayList<Shelf>()
    @Volatile private var known: PictureBudget? = null

    fun budget(context: Context): PictureBudget = known ?: DeviceSignals.read(context).let { PictureBudget.of(it.totalMemMb, it.lowRam) }.also { known = it }

    fun previews(name: String, maxBytes: Int) = PreviewCache(maxBytes).also { cache ->
        add(Shelf(name, java.lang.ref.WeakReference(cache), { c, share -> (c as PreviewCache).keep(share) }, { (it as PreviewCache).bytes }))
    }

    /** Has [cache] (counted in bytes) let go with the rest. */
    fun watch(name: String, cache: LruCache<*, *>) =
        add(Shelf(name, java.lang.ref.WeakReference(cache), { c, share -> (c as LruCache<*, *>).run { trimToSize((maxSize() * share).toInt()) } }, { (it as LruCache<*, *>).size() }))

    private fun add(shelf: Shelf) { shelves.removeAll { it.owner.get() == null }; shelves += shelf }

    /** Keeps [share] of what each may hold, the last used; what's on screen stays drawn either way. */
    fun keep(share: Float) = shelves.forEach { shelf -> shelf.owner.get()?.let { shelf.keep(it, share) } }

    /** "files 12 MB, cloud 4 MB": for the log. */
    fun describe(): String = shelves.mapNotNull { s -> s.owner.get()?.let { s.name to s.bytes(it) } }.groupBy({ it.first }, { it.second })
        .map { (name, sizes) -> "$name ${sizes.sum() / (1024 * 1024)}" }.joinToString().ifEmpty { "none" }

    /**
     * How much stays when Android says [level] ([ComponentCallbacks2.onTrimMemory]), or null for all of it. Leaving Qefto
     * keeps about a screenful, so coming back shows the pictures at once; in the background with memory short, nothing.
     */
    @Suppress("DEPRECATION")
    fun shareFor(level: Int): Float? = when {
        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> 0f
        level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> 0.25f
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> 0f
        level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> 0.5f
        else -> null
    }

    /** From [QeftoApplication]: follows Android's memory warnings for as long as Qefto runs. */
    fun install(context: Context) = context.applicationContext.registerComponentCallbacks(object : ComponentCallbacks2 {
        @Suppress("OVERRIDE_DEPRECATION")
        override fun onTrimMemory(level: Int) {
            shareFor(level)?.let { share ->
                MemoryLog.note(context, "Android's memory note $level: pictures keep ${(share * 100).toInt()}%")
                keep(share)
            }
        }
        @Suppress("OVERRIDE_DEPRECATION")
        override fun onLowMemory() = keep(0f)
        override fun onConfigurationChanged(newConfig: Configuration) = Unit
    })

    /** Several previews are decoded at once, never so many that scrolling waits for them. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val decoding = kotlinx.coroutines.Dispatchers.IO.limitedParallelism((Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4))

    /** What [bitmap], decoded for [px], can stand in for: one smaller than asked is all there is of its picture. */
    fun serves(bitmap: Bitmap, px: Int) = if (minOf(bitmap.width, bitmap.height) < px) Int.MAX_VALUE else px

    /** The preview in [bytes], its shorter side about [px] (never bigger than it is), or null when it isn't a picture. */
    fun decode(bytes: ByteArray, px: Int): Bitmap? = runCatching { decode(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), px) }.getOrNull()
        ?: runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()

    fun decode(source: ImageDecoder.Source, px: Int): Bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val w = info.size.width; val h = info.size.height
        val scale = px.toFloat() / minOf(w, h)
        if (scale < 1f) decoder.setTargetSize(maxOf(1, Math.round(w * scale)), maxOf(1, Math.round(h * scale)))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}
