package dev.nostafobic.qefto.design

import android.app.ActivityManager
import android.os.Build
import android.graphics.RuntimeShader
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.background
import androidx.compose.ui.composed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlin.math.ceil
import kotlin.math.floor
import android.graphics.RenderEffect as PlatformRenderEffect

/**
 * Real Liquid Glass for floating chrome (tab bar, top bar, toasts): the screen content is recorded
 * once into a shared [GraphicsLayer]; each chrome surface draws a blurred, edge-refracted copy of
 * the part behind it. Content cards stay on the cheaper Static tier so at most a few blurred layers
 * exist per screen (docs/DESIGN.md GPU budget).
 */
@Stable
class Backdrop internal constructor(internal val layer: GraphicsLayer, internal val upper: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var size by mutableStateOf(IntSize.Zero)
    /** rc10: whether the shell recorded chrome into [upper] ([backdropUpper]). */
    internal var hasUpper = false
}

val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Hosts screen content and records it as the backdrop that chrome inside [chrome] samples. */
@Composable
fun BackdropHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
    chrome: @Composable BoxScope.() -> Unit,
) {
    val layer = rememberGraphicsLayer()
    val upper = rememberGraphicsLayer()
    val backdrop = remember(layer, upper) { Backdrop(layer, upper) }
    val live = Qefto.glass.quality == GlassQuality.Backdrop && LocalView.current.isHardwareAccelerated
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .onGloballyPositioned { backdrop.origin = it.positionInRoot(); backdrop.size = it.size }
                .then(
                    if (live) Modifier.drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    } else Modifier,
                ),
            content = content,
        )
        androidx.compose.runtime.CompositionLocalProvider(LocalBackdrop provides backdrop.takeIf { live }) { chrome() }
    }
}

/**
 * rc10 (owner's shot: the top bar's icons showed sharp through the notice card): records the chrome drawn under the
 * notice card (the top bar and the strips behind it) as the backdrop's upper part, so a card made with
 * `rememberFrost(spread = true)` blurs it with the page, as ColorOS's heads-up blurs the app's own toolbar. Put it on a
 * box as big as the [BackdropHost], in its chrome.
 */
fun Modifier.backdropUpper(): Modifier = composed {
    val backdrop = LocalBackdrop.current ?: return@composed this
    this.drawWithContent {
        backdrop.upper.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.upper)
        backdrop.hasUpper = true
    }
}

/**
 * Picks the glass tier for this device: real blur on Android 12+ (the first version with render
 * effects) unless the phone is low on RAM or the user turned [live] blur off; the Static tier everywhere else.
 */
@Composable
fun rememberGlassQuality(live: Boolean = true): GlassQuality {
    val context = LocalContext.current
    return remember(context, live) {
        if (live && liveBlurSupported(context)) GlassQuality.Backdrop else GlassQuality.Static
    }
}

/** Live blur needs Android 12+ and a phone that isn't flagged as low on RAM. */
fun liveBlurSupported(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context.getSystemService(ActivityManager::class.java)?.isLowRamDevice != true

/** True when Android's animator duration scale is 0 (Remove animations). */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** How much of the theme's colour lies over the blurred app behind frosted glass, and over plain content without blur. */
internal const val FROST_LIVE = 0.72f
internal const val FROST_STATIC = 0.97f

/**
 * rc5: what a floating shape needs to draw the blurred app behind it ([drawFrost]): the shell's recorded backdrop,
 * a layer for the blur, and where the shape is on screen ([frostPlace]). Null where there's no live blur.
 */
@Stable
class FrostSource internal constructor(internal val backdrop: Backdrop, internal val layer: GraphicsLayer, internal val radius: Float,
    internal val saturation: Float = 1f, internal val spread: Float = 0f, internal val tame: Float = 0f) {
    internal var place: LayoutCoordinates? = null
    /** rc10: where the shape is on screen, kept by [frostPin] so the blur is drawn again whenever the shape moves. */
    internal var pinned by mutableStateOf<Offset?>(null)
    /** rc9: the blur with the colours behind it boosted ([saturation]; rc10: and bright parts toned down, [tame]), made once. */
    internal val vivid: RenderEffect by lazy { vividBlur(radius, saturation, tame) }
}

/**
 * [blur] is the blur's radius (Android turns a radius r into a Gaussian of sigma 0.577 r + 0.5 px); [saturation] above 1
 * boosts the colours that show through, as ColorOS's glass does (rc9). rc10: with [spread], the blur also takes in what's
 * just outside the shape (about three sigmas each side) and the chrome under it ([backdropUpper]), so things near its
 * edges melt in as they do on ColorOS instead of the edge pixels being stretched; [tame] (0…1) puts a black film over
 * what's behind as thick as tame × its brightness, so a bright page goes darker while dark parts and every hue stay
 * (the dark card's white words still read over a light page).
 */
@Composable
fun rememberFrost(blur: Dp = 28.dp, saturation: Float = 1f, spread: Boolean = false, tame: Float = 0f): FrostSource? {
    val backdrop = LocalBackdrop.current ?: return null
    val layer = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { blur.toPx() }
    val pad = if (spread) radius * 1.8f else 0f
    return remember(backdrop, layer, radius, saturation, pad, tame) { FrostSource(backdrop, layer, radius, saturation, pad, tame) }
}

/** Tells [frost] where this shape is, so the right part of the app is blurred behind it. */
fun Modifier.frostPlace(frost: FrostSource?): Modifier = if (frost == null) this else this.onPlaced { frost.place = it }

/**
 * rc10: like [frostPlace], for a shape that moves on its own layer (the notice card sliding in or swiped aside): the
 * blur is drawn again at each new place, so what's behind stays still while the card moves over it.
 */
fun Modifier.frostPin(frost: FrostSource?): Modifier = if (frost == null) this else
    this.onPlaced { frost.place = it }.onGloballyPositioned { frost.pinned = it.positionInRoot() }

/** Draws the app behind, blurred, inside [path], under [tint] (rc5). */
fun DrawScope.drawFrost(frost: FrostSource, path: Path, tint: Color, grey: Boolean = false) {
    // rc10: a pinned shape ([frostPin]) is read from state, so it's drawn again whenever it moves.
    val at = frost.pinned ?: frost.place?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
    frost.layer.renderEffect = when {
        grey -> greyBlur(frost.radius)
        frost.saturation != 1f || frost.tame > 0f -> frost.vivid
        else -> BlurEffect(frost.radius, frost.radius, TileMode.Clamp)
    }
    val b = frost.backdrop
    // rc10 (spread): the part of the screen around the shape, kept inside the recorded screen so the blur's Clamp edges
    // are real pixels, never empty ones.
    val area = if (frost.spread <= 0f || b.size == IntSize.Zero) null else
        Rect(at.x - frost.spread, at.y - frost.spread, at.x + size.width + frost.spread, at.y + size.height + frost.spread)
            .intersect(Rect(b.origin, b.size.toSize())).takeIf { it.width >= 1f && it.height >= 1f }
    if (area == null) {
        frost.layer.topLeft = IntOffset.Zero
        frost.layer.record { translate(b.origin.x - at.x, b.origin.y - at.y) { drawLayer(b.layer) } }
    } else {
        val dx = floor(area.left - at.x).toInt()
        val dy = floor(area.top - at.y).toInt()
        frost.layer.topLeft = IntOffset(dx, dy)
        frost.layer.record(IntSize(ceil(area.right - at.x - dx).toInt(), ceil(area.bottom - at.y - dy).toInt())) {
            translate(b.origin.x - at.x - dx, b.origin.y - at.y - dy) {
                drawLayer(b.layer)
                if (b.hasUpper) drawLayer(b.upper)
            }
        }
    }
    clipPath(path) {
        drawLayer(frost.layer)
        drawRect(tint)
    }
}

/**
 * rc4 (owner: a frosted glass look, "while keeping the theme vibe"): frosted theme glass for a floating card. Where the
 * shell records its backdrop (Android 12+, live blur on), the part of the app behind the card shows through blurred,
 * under a wash of [tint] ([FROST_LIVE]); elsewhere, and in tests, it's [tint] nearly solid ([FROST_STATIC]), so its
 * words always read.
 */
fun Modifier.frost(shape: Shape, tint: Color, live: Float = FROST_LIVE, still: Float = FROST_STATIC, grey: Boolean = false): Modifier = composed {
    val frost = rememberFrost() ?: return@composed this.background(tint.copy(alpha = still * tint.alpha), shape)
    this.frostPlace(frost).drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        onDrawBehind { drawFrost(frost, path, tint.copy(alpha = live * tint.alpha), grey) }
    }
}

/**
 * rc11 (owner: "increase this blur effect in tab bar too … where it can be increased for a premium experience"): the
 * glass of QEFTO's floating chrome (the tab bars, the mini player), after the notice card's recipe: the page behind
 * blurred ([CHROME_BLUR]) with its colours a little livelier ([CHROME_VIVID]), under a wash of the theme's [tint] thin
 * enough to see through ([chromeWash]), and a hairline of light round the edge, brighter at the top ([chromeRim]). Where
 * there's no live blur (Android 11, low-RAM phones, live blur off) it's the solid surface it was ([glass]), so the words
 * on it always read. Page cards stay solid (N-262): only floating chrome takes it.
 */
fun Modifier.chromeGlass(shape: Shape, tint: Color? = null): Modifier = composed {
    val p = LocalPalette.current
    val frost = rememberFrost(blur = CHROME_BLUR, saturation = CHROME_VIVID) ?: return@composed this.glass(shape, Qefto.glass, raised = false)
    val wash = (tint ?: p.surface).let { it.copy(alpha = chromeWash(p) * it.alpha) }
    // 2.1.0 rc3 list part 7: a light card's colour over a dark page is lit like a light theme's.
    val (top, bottom) = chromeRim(p.card)
    this.frostPin(frost).drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val rim = Brush.verticalGradient(listOf(top, bottom))
        val line = androidx.compose.ui.graphics.drawscope.Stroke(CHROME_RIM.toPx() * 2f)
        onDrawBehind {
            drawFrost(frost, path, wash)
            clipPath(path) { drawPath(path, rim, style = line) }
        }
    }
}

/** rc11: the chrome's blur radius and colour boost (the notice card's are [NOTICE_BLUR] and [NOTICE_VIVID]). */
internal val CHROME_BLUR = 26.dp
internal const val CHROME_VIVID = 1.5f
internal val CHROME_RIM = 1.dp

/** How much of the theme's colour lies over the blur on floating chrome: thinner than rc5's [FROST_LIVE]. */
internal fun chromeWash(p: QeftoPalette): Float = if (p.cards != null) CHROME_WASH_CARDS else if (p.dark) 0.6f else 0.64f

/**
 * 2.1.0 rc3 list part 7 (N-339): a light-card theme's floating chrome (the tab bar, the mini player): its card colour over
 * the blurred dark page, nearly solid, so it reads as the card colour and its dark words read (thinner, the dark page
 * mixes it to a grey).
 */
internal const val CHROME_WASH_CARDS = 0.9f

/** The chrome's hairline of light: top and bottom colours. */
internal fun chromeRim(p: QeftoPalette): Pair<Color, Color> =
    if (p.dark) Color.White.copy(alpha = 0.22f) to Color.White.copy(alpha = 0.05f)
    else Color.White.copy(alpha = 0.9f) to Color.White.copy(alpha = 0.35f)

/**
 * rc11: the top bar's round buttons and pills (owner's Cloud example: the moon and the profile pill as glass). They sit
 * on the solid strip that keeps pages from showing through the top bar (beta21), so nothing is blurred behind them:
 * the theme's colour, thinned over the page colour, with the chrome's hairline of light.
 */
fun Modifier.chromeTint(shape: Shape): Modifier = composed {
    val p = LocalPalette.current
    val (top, bottom) = chromeRim(p)
    // 2.1.0 rc3 list part 7: in a light-card theme the top bar's buttons are the page's raised dark (its well), so the
    // light icons on them keep reading; the card colour thinned over the dark page would be a grey under them.
    this.clip(shape).background(if (p.cards != null) p.well else p.surface.copy(alpha = CHROME_TINT), shape)
        .border(CHROME_RIM, Brush.verticalGradient(listOf(top, bottom)), shape)
}

/** How much of the theme's surface colour the top bar's buttons show over the page colour. */
internal const val CHROME_TINT = 0.58f

/**
 * rc7: a blur that also takes the colour out of what's behind ([drawFrost] with grey), so the notice card stays the same
 * colour over every theme (owner: "100% identical for every theme"): only light and shade come through, like ColorOS's
 * frosted cards over a wallpaper. Live blur only runs on Android 12+, where render effects can be chained.
 */
private fun greyBlur(radius: Float): RenderEffect {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return BlurEffect(radius, radius, TileMode.Clamp)
    val grey = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
    return PlatformRenderEffect.createChainEffect(PlatformRenderEffect.createColorFilterEffect(grey),
        PlatformRenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP)).asComposeRenderEffect()
}

/**
 * rc9: a blur whose colours are then boosted by [saturation] (ColorOS's glass keeps what's behind it vivid). rc10: then,
 * with [tame], a black film laid over it as opaque as tame × the brightness behind (a colour matrix that turns
 * brightness into opacity, blended over the blur), which darkens light parts most and keeps each colour's hue.
 */
private fun vividBlur(radius: Float, saturation: Float, tame: Float = 0f): RenderEffect {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return BlurEffect(radius, radius, TileMode.Clamp)
    val vivid = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(saturation) })
    val blurred = PlatformRenderEffect.createChainEffect(PlatformRenderEffect.createColorFilterEffect(vivid),
        PlatformRenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP))
    if (tame <= 0f) return blurred.asComposeRenderEffect()
    val film = android.graphics.ColorMatrixColorFilter(floatArrayOf(
        0f, 0f, 0f, 0f, 0f,
        0f, 0f, 0f, 0f, 0f,
        0f, 0f, 0f, 0f, 0f,
        tame * 0.2126f, tame * 0.7152f, tame * 0.0722f, 0f, 0f))
    val over = PlatformRenderEffect.createBlendModeEffect(PlatformRenderEffect.createOffsetEffect(0f, 0f),
        PlatformRenderEffect.createColorFilterEffect(film), android.graphics.BlendMode.SRC_OVER)
    return PlatformRenderEffect.createChainEffect(over, blurred).asComposeRenderEffect()
}
