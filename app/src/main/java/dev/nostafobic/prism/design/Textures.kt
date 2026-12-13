package dev.nostafobic.prism.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/*
 * rc18 (owner, N-284: "textures clear, like the example", N-286): every theme that stays has its own texture behind its
 * pages. Each is an original seamless tile made by tools/textures/textures.py (numpy, no outside images or services):
 * a grey relief where 128 leaves the page colour as it is, lighter is white light and darker is black shade. The app
 * turns it into an overlay at the theme's own strengths below, so one tile serves the app, the pop-ups' faint copy and
 * the hub's pages (HubRuntime serves the same overlay). The strengths are the most each theme's words allow on the
 * page at the texture's darkest and lightest spots: ink and secondary text 4.5:1, muted text and titles 3:1 (Rc18Test).
 * rc19: the seven night themes have theirs (N-287); the five night themes that left never had one.
 */

/** One theme's texture: its tile, the size a tile is drawn at, and how strong its light and shade are (0–1). */
@Stable
data class ThemeTexture(val res: Int, val tileDp: Int, val light: Float, val shade: Float)

/** A theme's texture ready to draw: the overlay tile and the size it's drawn at. */
@Stable
class LoadedTexture(val key: String, val image: ImageBitmap, val tileDp: Int) {
    internal val brush = ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
}

object Textures {
    /** tools/textures/textures.py reads this table for its previews: keep each line in this form. */
    val all: Map<String, ThemeTexture> = mapOf(
        "light" to ThemeTexture(R.raw.texture_light, tileDp = 380, light = 0.90f, shade = 0.10f),
        "crema" to ThemeTexture(R.raw.texture_crema, tileDp = 560, light = 0.55f, shade = 0.12f),
        "linen" to ThemeTexture(R.raw.texture_linen, tileDp = 360, light = 0.70f, shade = 0.11f),
        "matcha" to ThemeTexture(R.raw.texture_matcha, tileDp = 420, light = 0.70f, shade = 0.10f),
        "zest" to ThemeTexture(R.raw.texture_zest, tileDp = 380, light = 0.50f, shade = 0.08f),
        "murano" to ThemeTexture(R.raw.texture_murano, tileDp = 520, light = 0.50f, shade = 0.09f),
        "pitlane" to ThemeTexture(R.raw.texture_pitlane, tileDp = 300, light = 0.35f, shade = 0.07f),
        "gallery" to ThemeTexture(R.raw.texture_gallery, tileDp = 380, light = 0.50f, shade = 0.11f),
        "dark" to ThemeTexture(R.raw.texture_dark, tileDp = 600, light = 0.18f, shade = 0.60f),
        // rc19 (N-287): the seven night themes.
        "obsidian" to ThemeTexture(R.raw.texture_obsidian, tileDp = 640, light = 0.22f, shade = 0.60f),
        "velvet" to ThemeTexture(R.raw.texture_velvet, tileDp = 600, light = 0.20f, shade = 0.65f),
        "tide" to ThemeTexture(R.raw.texture_tide, tileDp = 540, light = 0.24f, shade = 0.45f),
        "aurora" to ThemeTexture(R.raw.texture_aurora, tileDp = 600, light = 0.24f, shade = 0.40f),
        "indigo" to ThemeTexture(R.raw.texture_indigo, tileDp = 480, light = 0.22f, shade = 0.45f),
        "cognac" to ThemeTexture(R.raw.texture_cognac, tileDp = 340, light = 0.18f, shade = 0.60f),
        "slate" to ThemeTexture(R.raw.texture_slate, tileDp = 520, light = 0.20f, shade = 0.60f),
    )

    fun of(key: String): ThemeTexture? = all[key]

    /**
     * The overlay's pixels (ARGB, not premultiplied) from the grey tile's: 128 leaves the page as it is, above it white
     * at up to [light] (at 255), below it black at up to [shade] (at 0). The red channel is read; the tiles are grey.
     */
    fun overlay(grey: IntArray, light: Float, shade: Float): IntArray = IntArray(grey.size) { i ->
        val g = (grey[i] shr 16) and 0xFF
        if (g >= 128) (((g - 128) / 127f * light * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
        else ((128 - g) / 128f * shade * 255f).roundToInt().coerceIn(0, 255) shl 24
    }

    /** The overlay as a bitmap, for drawing and for the hub's pages. Slow (a decode and a pass over 1M pixels): call off the main thread. */
    fun overlayBitmap(context: Context, key: String): Bitmap? {
        val t = of(key) ?: return null
        val grey = context.resources.openRawResource(t.res).use { BitmapFactory.decodeStream(it) } ?: return null
        val w = grey.width; val h = grey.height
        val pixels = IntArray(w * h).also { grey.getPixels(it, 0, w, 0, 0, w, h) }
        grey.recycle()
        return Bitmap.createBitmap(overlay(pixels, t.light, t.shade), w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * The page as the app shows it: the theme's page colour with the texture over it, opaque. The hub's pages get this
     * (as WebP it's a few hundred KB; the see-through overlay would be three times that) and lay it under their glows.
     */
    fun pageBitmap(context: Context, key: String): Bitmap? {
        val overlay = overlayBitmap(context, key) ?: return null
        val page = Bitmap.createBitmap(overlay.width, overlay.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(page).apply {
            drawColor(PrismLooks.of(key).palette.background.toArgb())
            drawBitmap(overlay, 0f, 0f, null)
        }
        overlay.recycle()
        return page
    }

    // The day and night themes' textures stay loaded, so switching between them, pop-ups and new screens draw at once.
    private val loaded = LinkedHashMap<String, LoadedTexture>()

    @Synchronized fun cached(key: String): LoadedTexture? = loaded[key]

    /** The theme's texture, made once and kept with the last other one. */
    fun load(context: Context, key: String): LoadedTexture? {
        cached(key)?.let { return it }
        val t = of(key) ?: return null
        val made = runCatching { overlayBitmap(context, key) }.getOrNull() ?: return null
        val texture = LoadedTexture(key, made.asImageBitmap(), t.tileDp)
        synchronized(this) {
            loaded[key] = texture
            while (loaded.size > 2) loaded.remove(loaded.keys.first())
        }
        return texture
    }
}

/** The current theme's texture, or null while it loads (a moment, the first time) and for themes without one. */
@Composable
fun rememberTexture(): LoadedTexture? {
    val key = LocalLook.current.key
    if (Textures.of(key) == null) return null
    val context = LocalContext.current.applicationContext
    return produceState(Textures.cached(key), key) {
        if (value?.key != key) value = withContext(Dispatchers.Default) { Textures.load(context, key) }
    }.value
}

/**
 * How far the pages have scrolled, for the texture's parallax: the field moves at a quarter of the pages' speed, like
 * a surface further back. The shell puts it round its pages ([nestedScroll][androidx.compose.ui.input.nestedscroll.nestedScroll]),
 * so every page's list feeds it without knowing; it's read only while drawing, so scrolling redraws the field and
 * recomposes nothing. Still when Remove animations is on ([moving] false).
 */
@Stable
class BackdropScroll : NestedScrollConnection {
    /** Pixels scrolled towards the end of the pages, all pages together. */
    var scrolled by mutableFloatStateOf(0f)
        private set
    var moving = true

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Kept within a whole number of the largest tile's travel, so the float stays precise however far one scrolls.
        if (moving && consumed.y != 0f) scrolled = (scrolled - consumed.y) % SCROLL_WRAP
        return Offset.Zero
    }

    /** How far the field has moved up, in pixels. */
    val shift: Float get() = scrolled * PARALLAX
}

/** A quarter: the field behind moves at a quarter of the pages' speed. */
internal const val PARALLAX = 0.25f
// 4 × 2^16 px: the field's shift wraps at 2^16 px, which every tile's drawn size divides only roughly, so a wrap moves
// the field by a fraction of a tile once every ~200 screens of scrolling. Nobody sees that.
private const val SCROLL_WRAP = 4f * 65536f

val LocalBackdropScroll = staticCompositionLocalOf<BackdropScroll?> { null }

/**
 * Draws [texture] over this area, lined up with the window: [top] is where this area starts in the window, [shift]
 * how far the field has moved up (parallax), [alpha] how much of it shows.
 */
fun DrawScope.drawTexture(texture: LoadedTexture, shift: Float = 0f, top: Float = 0f, alpha: Float = 1f) {
    val tile = texture.tileDp.dp.toPx()
    val s = tile / texture.image.height
    // Where the tile starts above this area: within one tile, so the drawn rectangle stays small.
    val start = -(((top + shift) % tile + tile) % tile)
    clipRect {
        translate(0f, start) {
            scale(s, s, pivot = Offset.Zero) {
                drawRect(texture.brush, size = Size(size.width / s + 1f, (size.height - start) / s + 1f), alpha = alpha)
            }
        }
    }
}

/**
 * rc18: a faint copy of the theme's texture over a surface (the pop-up's glass, N-286: about 15 %), still and lined up
 * with the surface itself. Drawn behind the surface's content and inside [shape].
 */
fun Modifier.faintTexture(shape: Shape, alpha: Float = FAINT_TEXTURE): Modifier = composed {
    val texture = rememberTexture() ?: return@composed Modifier
    Modifier.drawBehind {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        clipPath(path) { drawTexture(texture, alpha = alpha) }
    }
}

/**
 * rc18: the page's colour and texture over this area (the strips behind the top bar and the tab bar), lined up with
 * the field behind and moving with it, so the texture runs on under the bars instead of stopping at a flat band.
 * [fade], if given, is the strip's gradient of the page colour: its alpha shapes the strip.
 */
fun Modifier.pageSurface(background: Color, fade: Brush? = null): Modifier = composed {
    val texture = rememberTexture()
        ?: return@composed if (fade != null) Modifier.background(fade) else Modifier.background(background)
    val scroll = LocalBackdropScroll.current
    val top = remember { floatArrayOf(0f) }
    Modifier.onGloballyPositioned { top[0] = it.positionInRoot().y }
        .then(if (fade != null) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier)
        .drawBehind {
            drawRect(background)
            drawTexture(texture, scroll?.shift ?: 0f, top[0])
            if (fade != null) drawRect(fade, blendMode = BlendMode.DstIn)
        }
}

/** How much of the texture shows on a pop-up's glass. */
const val FAINT_TEXTURE = 0.15f
