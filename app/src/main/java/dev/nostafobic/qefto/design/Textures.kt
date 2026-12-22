package dev.nostafobic.qefto.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs

/*
 * rc18 (owner, N-284: "textures clear, like the example", N-286): every theme that stays has its own texture behind its
 * pages. Each is an original seamless tile made by tools/textures/textures.py (numpy, no outside images or services):
 * a grey relief where 128 leaves the page colour as it is, lighter is white light and darker is black shade. The app
 * turns it into an overlay at the theme's own strengths below, so one tile serves the app, the pop-ups' faint copy and
 * the hub's pages (HubRuntime serves the same overlay). The strengths are the most each theme's words allow on the
 * page at the texture's darkest and lightest spots: ink and secondary text 4.5:1, muted text and titles 3:1 (Rc18Test).
 * rc19: the seven night themes have theirs (N-287); the five night themes that left never had one. rc22 (owner: "no more
 * different texture. Make every theme's texture like linen", N-290): every theme draws Linen's woven tile, at the same
 * size, with strengths that make it read about as strongly on each theme's page as on Linen's (the same mean change
 * in lightness, a little more on the night themes' dark pages, as Cognac's had). 2.1.0 part 2 (N3, N-326; the owner:
 * "the texture off at night"): the night themes have none, and the day themes' is finer and half as strong. The rc5
 * list, item 2 (Q3, N-345; the owner: "night textures as they were before"): the night themes have theirs again, rc22's
 * coarser tile ([R.raw.texture_linen_night], 112 threads) at rc22's strengths, on the page only.
 */

/** One theme's texture: its tile, the size a tile is drawn at, and how strong its light and shade are (0–1). */
@Stable
data class ThemeTexture(val res: Int, val tileDp: Int, val light: Float, val shade: Float)

/**
 * A theme's texture ready to draw: the overlay tile and the size it's drawn at. rc21: [soft], for themes with see-through
 * cards, is the same tile as frosted glass shows it ([Textures.softBitmap]), drawn under those cards ([FrostedField]).
 */
@Stable
class LoadedTexture(val key: String, val image: ImageBitmap, val tileDp: Int, val soft: ImageBitmap? = null, internal val density: Float = 0f) {
    internal val brush = ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
    internal val softBrush = soft?.let { ShaderBrush(ImageShader(it, TileMode.Repeated, TileMode.Repeated)) }
}

object Textures {
    /**
     * tools/textures/textures.py reads this table for its previews: keep each line in this form. 2.1.0 part 2 (N3,
     * N-326): the day themes' texture is at half rc22's strengths, over a finer tile. The rc5 list, item 2 (Q3, N-345):
     * the night themes have rc22's again, its tile and Dark's strengths; the five sets' strengths are solved by rc22's
     * rule (the tile changes the page by the same mean CIE L* as Dark's, 2.73, light and shade 1 : 3). The calmer night
     * (N-361): Cobalt's again for its near-black page (2.72; it was 0.11 and 0.33 on the cobalt blue).
     */
    val all: Map<String, ThemeTexture> = mapOf(
        "light" to ThemeTexture(R.raw.texture_linen, tileDp = 360, light = 0.355f, shade = 0.055f),
        "linen" to ThemeTexture(R.raw.texture_linen, tileDp = 360, light = 0.35f, shade = 0.055f),
        "matcha" to ThemeTexture(R.raw.texture_linen, tileDp = 360, light = 0.335f, shade = 0.055f),
        "zest" to ThemeTexture(R.raw.texture_linen, tileDp = 360, light = 0.31f, shade = 0.045f),
        "murano" to ThemeTexture(R.raw.texture_linen, tileDp = 360, light = 0.22f, shade = 0.035f),
        "pitlane" to ThemeTexture(R.raw.texture_linen, tileDp = 360, light = 0.25f, shade = 0.035f),
        "dark" to ThemeTexture(R.raw.texture_linen_night, tileDp = 360, light = 0.21f, shade = 0.63f),
        "orchid" to ThemeTexture(R.raw.texture_linen_night, tileDp = 360, light = 0.14f, shade = 0.41f),
        "cobalt" to ThemeTexture(R.raw.texture_linen_night, tileDp = 360, light = 0.15f, shade = 0.45f),
        "espresso" to ThemeTexture(R.raw.texture_linen_night, tileDp = 360, light = 0.13f, shade = 0.38f),
        "radar" to ThemeTexture(R.raw.texture_linen_night, tileDp = 360, light = 0.14f, shade = 0.42f),
        "jade" to ThemeTexture(R.raw.texture_linen_night, tileDp = 360, light = 0.10f, shade = 0.30f),
    )

    fun of(key: String): ThemeTexture? = all[key]

    /**
     * The overlay's pixels (ARGB, not premultiplied) from the grey tile's: 128 leaves the page as it is, above it white
     * at up to [light] (at 255), below it black at up to [shade] (at 0). The red channel is read; the tiles are grey.
     */
    fun overlay(grey: IntArray, light: Float, shade: Float): IntArray {
        // Worked out once for each of the 256 greys (N-366): a theme's texture is made as the theme comes on screen now.
        val tones = IntArray(256) { g ->
            if (g >= 128) (((g - 128) / 127f * light * 255f).roundToInt().coerceIn(0, 255) shl 24) or 0xFFFFFF
            else ((128 - g) / 128f * shade * 255f).roundToInt().coerceIn(0, 255) shl 24
        }
        return IntArray(grey.size) { tones[(grey[it] shr 16) and 0xFF] }
    }

    /** How many pixels high [t]'s tile is kept on a screen of [density]: as many as it's drawn at, never more than the file has. */
    internal fun tilePx(t: ThemeTexture, density: Float, file: Int): Int = (t.tileDp * density).roundToInt().coerceIn(1, file)

    /**
     * The overlay as a bitmap, for drawing (N-366: at the size it's drawn on a screen of [density]) and for the hub's
     * pages (null: the file's own size). Slow (a decode and a pass over up to 1M pixels): call off the main thread.
     */
    fun overlayBitmap(context: Context, key: String, density: Float? = null): Bitmap? {
        val t = of(key) ?: return null
        val file = context.resources.openRawResource(t.res).use { BitmapFactory.decodeStream(it) } ?: return null
        val px = if (density == null) file.height else tilePx(t, density, file.height)
        val grey = if (px == file.height) file else Bitmap.createScaledBitmap(file, px, px, true).also { file.recycle() }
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
            drawColor(QeftoLooks.of(key).palette.background.toArgb())
            drawBitmap(overlay, 0f, 0f, null)
        }
        overlay.recycle()
        return page
    }

    /**
     * rc21: the texture as frosted glass shows it, for the field under see-through cards ([FrostedField]): the grey tile
     * at half size (it's soft, so half is plenty), blurred as much as the chrome's glass blurs ([CHROME_BLUR]: a radius r
     * is a Gaussian of sigma 0.577 r), the blur wrapping round the tile's edges so it stays seamless, then turned into
     * the overlay at the theme's strengths. Slow-ish (a decode and six passes over 262k pixels): off the main thread.
     */
    fun softBitmap(context: Context, key: String): Bitmap? {
        val t = of(key) ?: return null
        val full = context.resources.openRawResource(t.res).use { BitmapFactory.decodeStream(it) } ?: return null
        val small = Bitmap.createScaledBitmap(full, (full.width / 2).coerceAtLeast(1), (full.height / 2).coerceAtLeast(1), true)
        if (small !== full) full.recycle()
        val w = small.width; val h = small.height
        val pixels = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        small.recycle()
        // The blur's sigma in the tile's own pixels: the tile's height is drawn tileDp tall.
        val sigma = SOFT_SIGMA * CHROME_BLUR.value * h / t.tileDp
        val blurred = blurWrapped(FloatArray(pixels.size) { ((pixels[it] shr 16) and 0xFF).toFloat() }, w, h, sigma.roundToInt())
        val grey = IntArray(pixels.size) { blurred[it].roundToInt().coerceIn(0, 255) shl 16 }
        return Bitmap.createBitmap(overlay(grey, t.light, t.shade), w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * rc21: three box blurs of [radius] across and three down (close to a Gaussian of sigma ≈ [radius]), wrapping round
     * the edges, so a seamless tile stays seamless.
     */
    internal fun blurWrapped(values: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        if (radius <= 0) return values.copyOf()
        var a = values.copyOf()
        var b = FloatArray(values.size)
        val n = 2f * radius + 1f
        fun pass(count: Int, length: Int, at: (Int, Int) -> Int) {
            for (line in 0 until count) {
                var sum = 0f
                for (i in -radius..radius) sum += a[at(line, Math.floorMod(i, length))]
                for (i in 0 until length) {
                    b[at(line, i)] = sum / n
                    sum += a[at(line, Math.floorMod(i + radius + 1, length))] - a[at(line, Math.floorMod(i - radius, length))]
                }
            }
            val swap = a; a = b; b = swap
        }
        repeat(3) { pass(h, w) { y, x -> y * w + x } }
        repeat(3) { pass(w, h) { x, y -> y * w + x } }
        return a
    }

    // The theme on screen's texture stays loaded, so pop-ups and new screens draw at once. N-366 (the checkup's B5): only
    // that one, as big as this screen draws it; the day and the night theme's were both kept, 1024 × 1024 (4 MB each) on
    // every phone. The other half's is made as it comes on.
    @Volatile private var loaded: LoadedTexture? = null
    private val making = Any()

    fun cached(key: String): LoadedTexture? = loaded?.takeIf { it.key == key }

    /** N-367: nothing draws it at Basic effects, so its memory is given back. */
    fun letGo() { synchronized(making) { loaded = null } }

    /** The theme's texture for a screen of [density], made once and kept until another theme's (or another density's) is. */
    fun load(context: Context, key: String, density: Float = context.resources.displayMetrics.density): LoadedTexture? {
        val t = of(key) ?: return null
        // One at a time: the app's start and the first screen both ask for it, and it's made once.
        synchronized(making) {
            cached(key)?.let { if (it.density == density) return it }
            val made = runCatching { overlayBitmap(context, key, density) }.getOrNull() ?: return null
            // rc21: only themes whose cards are see-through need the frosted copy.
            val soft = if (QeftoLooks.of(key).surface == SurfaceKind.Glass) runCatching { softBitmap(context, key) }.getOrNull() else null
            return LoadedTexture(key, made.asImageBitmap(), t.tileDp, soft?.asImageBitmap(), density).also { loaded = it }
        }
    }
}

/**
 * The current theme's texture, or null while it's made (a moment, as the theme comes on) and for themes without one.
 * N-366: a theme never starts with the last one's texture (a day theme's weave showed on a night page until its own was
 * ready). N-367: none at Basic effects ([Effects.weave]).
 */
@Composable
fun rememberTexture(): LoadedTexture? {
    val key = LocalLook.current.key
    if (Textures.of(key) == null || !LocalEffects.current.weave) return null
    val context = LocalContext.current.applicationContext
    val density = LocalDensity.current.density
    var texture by remember(key) { mutableStateOf(Textures.cached(key)) }
    LaunchedEffect(key, density) {
        if (texture?.density != density) withContext(Dispatchers.Default) { Textures.load(context, key, density) }?.let { texture = it }
    }
    return texture
}

/**
 * Draws [texture] over this area, lined up with the window: [top] is where this area starts in the window, [alpha] how
 * much of it shows. rc21 (owner: "remove the texture move when scrolling"): the field holds still; rc18's parallax
 * (`BackdropScroll`, a quarter of the pages' scroll) is gone. rc21: inside [soft] (where see-through cards lie,
 * [FrostedField.area]) it draws the frosted copy ([LoadedTexture.soft]) instead of the sharp one. rc22: as much of it
 * as the cards' pages show ([FrostedField.Page.shown]), the rest sharp, so a page fading in or out while tabs change
 * frosts the field only as much as it shows.
 */
fun DrawScope.drawTexture(texture: LoadedTexture, top: Float = 0f, alpha: Float = 1f, soft: FrostedField.Frost? = null) {
    val frosted = texture.softBrush
    if (soft == null || frosted == null || texture.soft == null) { tiles(texture.brush, texture.image.height, texture.tileDp, top, alpha); return }
    clipPath(soft.all, ClipOp.Difference) { tiles(texture.brush, texture.image.height, texture.tileDp, top, alpha) }
    // rc30: each part of the frosted area by which pages' cards lie over it (a settled page: one part; while pages
    // change, where both pages' cards lie and where only one's), cut out with nested clips rather than path operations.
    // Each page's cards frost what the ones below left, like layered glass.
    val pages = soft.pages
    val canvas = drawContext.canvas
    for (mask in 1 until (1 shl pages.size)) {
        var clear = 1f
        canvas.save()
        pages.forEachIndexed { i, page ->
            val over = mask and (1 shl i) != 0
            if (over) clear *= 1f - page.shown().coerceIn(0f, 1f)
            canvas.clipPath(page.path, if (over) ClipOp.Intersect else ClipOp.Difference)
        }
        val w = 1f - clear
        if (w < 1f) tiles(texture.brush, texture.image.height, texture.tileDp, top, alpha * (1f - w))
        if (w > 0f) tiles(frosted, texture.soft.height, texture.tileDp, top, alpha * w)
        canvas.restore()
    }
}

/** rc30: how many pages' cards the field frosts apart at once (two while a page changes; a third if one is cut short). */
internal const val MAX_FROST_PAGES = 3

private fun DrawScope.tiles(brush: ShaderBrush, height: Int, tileDp: Int, top: Float, alpha: Float) {
    val tile = tileDp.dp.toPx()
    val s = tile / height
    // Where the tile starts above this area: within one tile, so the drawn rectangle stays small.
    val start = -((top % tile + tile) % tile)
    clipRect {
        translate(0f, start) {
            scale(s, s, pivot = Offset.Zero) {
                drawRect(brush, size = Size(size.width / s + 1f, (size.height - start) / s + 1f), alpha = alpha)
            }
        }
    }
}

/**
 * rc21 (owner: "the blur effect isn't properly implemented in the new themes"): a see-through card ([glass] in a
 * [SurfaceKind.Glass] theme) is the theme's colour over what's behind it, with nothing blurred, so since rc18 the field's
 * texture showed through it sharp: clear glass, not frosted. On the night themes (Obsidian, Velvet, Tide, Aurora) it
 * stood out, a light or dark relief on a dark card showing about four times as much as on a light day card. Blurring
 * the screen behind each card live would cost a blur pass per card per frame. What lies behind a page's card is the
 * field, whose silk is soft already, so the field draws its texture frosted ([LoadedTexture.soft]) wherever such a card
 * is: each card says where it is ([frostedSpot]), the field leaves its sharp texture out there. Through the card's tint
 * one sees the silk's glow and a blurred texture, as through frosted glass. Cards turned in the sides' 3D turn are left
 * out until they're square again. rc22 (owner's recording: frosted patches on the page being left while tabs change):
 * each card also says how much of its page shows ([LocalPageShown], a page's fade in [PageFrame] and the sides' turn),
 * and the field frosts its texture only that much there; where cards of two pages overlap, as layered glass would.
 */
@Stable
class FrostedField {
    /**
     * One card: its box in the window ([at], unclipped), the part of it shown ([visible]), its outline, and how much of
     * its page shows ([shown], read while drawing; the same function for every card of a page).
     */
    internal data class Spot(val at: Rect, val visible: Rect, val shape: Shape, val density: Density, val direction: LayoutDirection,
        val shown: () -> Float = FullyShown)

    /**
     * Where the field frosts its texture: [all] of it, and each page's cards ([pages]) with how much that page shows.
     * rc30 (owner: "look for similar lags across the app"): built without boolean path operations. Every card moves on
     * every frame of a page change, so this was built again each frame, and it joined the cards one Path.op at a time
     * and then cut the two pages' outlines against each other: several milliseconds of a 120 Hz frame's 8 on the UI
     * thread. Now a page's cards are just added into one outline (none overlap, all wound alike), a card cut off by what
     * holds it is cut as a rectangle, and where two pages' cards overlap is left to nested clips while drawing.
     */
    class Frost internal constructor(internal val all: Path, internal val pages: List<Page>)

    /** One page's cards and how much of the page shows ([shown], read while drawing). */
    class Page internal constructor(internal val path: Path, internal val shown: () -> Float)

    private val spots = HashMap<Any, Spot>()
    /** Bumped whenever a card comes, moves or goes, so the field draws again. */
    private var version by mutableIntStateOf(0)

    internal fun put(key: Any, spot: Spot?) {
        val before = if (spot == null) spots.remove(key) else spots.put(key, spot)
        if (before != spot) version++
    }

    /** How many cards the field knows of (for tests). */
    internal val count: Int get() { version; return spots.size }

    /** Where the frosted texture goes, in a field whose top left is at [origin] in the window; null without cards. */
    internal fun area(origin: Offset): Frost? {
        version
        if (spots.isEmpty()) return null
        // Each page's cards as one outline (a page settled is the only one).
        val pages = LinkedHashMap<() -> Float, Path>()
        val all = Path()
        for (s in spots.values) {
            val path = pages.getOrPut(s.shown) { Path() }
            addCard(path, s, origin)
        }
        for (path in pages.values) all.addPath(path)
        val list = pages.map { (shown, path) -> Page(path, shown) }
        if (list.size <= MAX_FROST_PAGES) return Frost(all, list)
        // More pages at once than are frosted apart (pages changing quickly): the rest go in with the last one kept.
        val rest = list.drop(MAX_FROST_PAGES - 1)
        val merged = Page(Path().apply { rest.forEach { addPath(it.path) } }) { rest.maxOf { it.shown() } }
        return Frost(all, list.take(MAX_FROST_PAGES - 1) + merged)
    }
}

/**
 * rc30: adds [s]'s outline to [path], moved into the field's own coordinates, and only the part shown ([Spot.visible])
 * when what holds it cuts it off (a list's edge, the screen's while a page slides). A rounded card is cut as a rectangle
 * keeping the rounding of the corners left whole; the corner of a cut side is square, a sliver hidden by that very cut.
 */
private fun addCard(path: Path, s: FrostedField.Spot, origin: Offset) {
    val outline = s.shape.createOutline(s.at.size, s.direction, s.density)
    val at = s.at.translate(-origin)
    val visible = s.visible.translate(-origin)
    val whole = visible.inflate(0.5f).let { it.contains(at.topLeft) && it.contains(at.bottomRight) }
    when (outline) {
        is androidx.compose.ui.graphics.Outline.Rectangle -> {
            val r = outline.rect.translate(at.topLeft)
            val cut = if (whole) r else r.intersect(visible)
            if (cut.width > 0f && cut.height > 0f) path.addRect(cut)
        }
        is androidx.compose.ui.graphics.Outline.Rounded -> {
            val o = outline.roundRect
            val rr = androidx.compose.ui.geometry.RoundRect(o.left + at.left, o.top + at.top, o.right + at.left, o.bottom + at.top,
                o.topLeftCornerRadius, o.topRightCornerRadius, o.bottomRightCornerRadius, o.bottomLeftCornerRadius)
            if (whole) { path.addRoundRect(rr); return }
            val box = Rect(rr.left, rr.top, rr.right, rr.bottom)
            val cut = box.intersect(visible)
            if (cut.width <= 0f || cut.height <= 0f) return
            val left = cut.left <= box.left + 0.5f; val top = cut.top <= box.top + 0.5f
            val right = cut.right >= box.right - 0.5f; val bottom = cut.bottom >= box.bottom - 0.5f
            val none = androidx.compose.ui.geometry.CornerRadius.Zero
            path.addRoundRect(androidx.compose.ui.geometry.RoundRect(cut,
                topLeft = if (left && top) rr.topLeftCornerRadius else none,
                topRight = if (right && top) rr.topRightCornerRadius else none,
                bottomRight = if (right && bottom) rr.bottomRightCornerRadius else none,
                bottomLeft = if (left && bottom) rr.bottomLeftCornerRadius else none))
        }
        is androidx.compose.ui.graphics.Outline.Generic -> {
            val one = Path().apply { addPath(outline.path, at.topLeft) }
            if (whole) path.addPath(one)
            else path.addPath(Path().apply { op(one, Path().apply { addRect(visible) }, PathOperation.Intersect) })
        }
    }
}

/** A page shown whole: the cards outside a page change. */
internal val FullyShown: () -> Float = { 1f }

/**
 * rc22: how much of the page around shows (0 … 1, read while drawing): a page fading in or out while tabs change
 * ([PageFrame]) or sides turn. The cards on it frost the field only that much ([FrostedField]).
 */
val LocalPageShown = staticCompositionLocalOf { FullyShown }

/** rc21: the field behind the pages, which softens its texture under see-through cards; null where there is none. */
val LocalFrostedField = staticCompositionLocalOf<FrostedField?> { null }

/**
 * rc21: tells the field behind ([LocalFrostedField]) where this see-through card is, so it frosts its texture there. A
 * node of its own, so a card that turns see-through on a laid-out page (switching from a theme with solid cards) says
 * where it is as soon as it's attached, not only after it next moves.
 */
internal fun Modifier.frostedSpot(shape: Shape): Modifier = this then FrostedSpotElement(shape)

private class FrostedSpotElement(val shape: Shape) : ModifierNodeElement<FrostedSpotNode>() {
    override fun create() = FrostedSpotNode(shape)
    override fun update(node: FrostedSpotNode) { node.shape = shape; node.report() }
    override fun equals(other: Any?) = other is FrostedSpotElement && other.shape == shape
    override fun hashCode() = shape.hashCode()
}

private class FrostedSpotNode(var shape: Shape) : Modifier.Node(), GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var field: FrostedField? = null
    private var shown: () -> Float = FullyShown

    override fun onAttach() { field = currentValueOf(LocalFrostedField); shown = currentValueOf(LocalPageShown); report() }

    override fun onDetach() { field?.put(this, null); field = null }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) = place(coordinates)

    // Before its first layout there's nothing to report yet; onGloballyPositioned follows it.
    fun report() { if (isAttached) runCatching { requireLayoutCoordinates() }.getOrNull()?.let(::place) }

    private fun place(c: LayoutCoordinates) { field?.put(this, spotOf(c, shape, requireDensity(), requireLayoutDirection())?.copy(shown = shown)) }
}

private fun spotOf(c: LayoutCoordinates, shape: Shape, density: Density, direction: LayoutDirection): FrostedField.Spot? {
    if (!c.isAttached) return null
    val w = c.size.width.toFloat(); val h = c.size.height.toFloat()
    if (w <= 0f || h <= 0f) return null
    val a = c.localToRoot(Offset.Zero)
    val b = c.localToRoot(Offset(w, 0f))
    val d = c.localToRoot(Offset(0f, h))
    // Turned or tilted (the sides' 3D turn): no frost there until it's square again. A turn about the upright axis
    // without perspective keeps the edges level but narrows the card, so its shape is checked too (a page's glide
    // scales both ways alike).
    if (abs(a.y - b.y) > 1f || abs(a.x - d.x) > 1f || abs((b.x - a.x) / w - (d.y - a.y) / h) > 0.01f) return null
    val visible = c.boundsInRoot()
    if (visible.width < 1f || visible.height < 1f) return null
    return FrostedField.Spot(Rect(a, c.localToRoot(Offset(w, h))), visible, shape, density, direction)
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
 * the field behind, so the texture runs on under the bars instead of stopping at a flat band.
 * [fade], if given, is the strip's gradient of the page colour: its alpha shapes the strip.
 */
fun Modifier.pageSurface(background: Color, fade: Brush? = null): Modifier = composed {
    val texture = rememberTexture()
        ?: return@composed if (fade != null) Modifier.background(fade) else Modifier.background(background)
    val top = remember { floatArrayOf(0f) }
    Modifier.onGloballyPositioned { top[0] = it.positionInRoot().y }
        .then(if (fade != null) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier)
        .drawBehind {
            drawRect(background)
            drawTexture(texture, top[0])
            if (fade != null) drawRect(fade, blendMode = BlendMode.DstIn)
        }
}

/** How much of the texture shows on a pop-up's glass. */
const val FAINT_TEXTURE = 0.15f

/** rc21: Android's blur radius → Gaussian sigma (sigma = 0.577 r), for [Textures.softBitmap]. */
private const val SOFT_SIGMA = 0.57735f
