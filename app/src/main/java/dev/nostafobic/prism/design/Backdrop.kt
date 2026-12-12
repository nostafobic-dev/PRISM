package dev.nostafobic.prism.design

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
import android.graphics.RenderEffect as PlatformRenderEffect

/**
 * Real Liquid Glass for floating chrome (tab bar, top bar, toasts): the screen content is recorded
 * once into a shared [GraphicsLayer]; each chrome surface draws a blurred, edge-refracted copy of
 * the part behind it. Content cards stay on the cheaper Static tier so at most a few blurred layers
 * exist per screen (docs/DESIGN.md GPU budget).
 */
@Stable
class Backdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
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
    val backdrop = remember(layer) { Backdrop(layer) }
    val live = Prism.glass.quality == GlassQuality.Backdrop && LocalView.current.isHardwareAccelerated
    Box(modifier) {
        Box(
            Modifier
                .matchParentSize()
                .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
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
    internal val saturation: Float = 1f) {
    internal var place: LayoutCoordinates? = null
    /** rc9: the blur with the colours behind it boosted ([saturation]), made once rather than on every frame. */
    internal val vivid: RenderEffect by lazy { vividBlur(radius, saturation) }
}

/**
 * [blur] is the blur's radius (Android turns a radius r into a Gaussian of sigma 0.577 r + 0.5 px); [saturation] above 1
 * boosts the colours that show through, as ColorOS's glass does (rc9).
 */
@Composable
fun rememberFrost(blur: Dp = 28.dp, saturation: Float = 1f): FrostSource? {
    val backdrop = LocalBackdrop.current ?: return null
    val layer = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { blur.toPx() }
    return remember(backdrop, layer, radius, saturation) { FrostSource(backdrop, layer, radius, saturation) }
}

/** Tells [frost] where this shape is, so the right part of the app is blurred behind it. */
fun Modifier.frostPlace(frost: FrostSource?): Modifier = if (frost == null) this else this.onPlaced { frost.place = it }

/** Draws the app behind, blurred, inside [path], under [tint] (rc5). */
fun DrawScope.drawFrost(frost: FrostSource, path: Path, tint: Color, grey: Boolean = false) {
    val at = frost.place?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
    frost.layer.renderEffect = when {
        grey -> greyBlur(frost.radius)
        frost.saturation != 1f -> frost.vivid
        else -> BlurEffect(frost.radius, frost.radius, TileMode.Clamp)
    }
    frost.layer.record { translate(frost.backdrop.origin.x - at.x, frost.backdrop.origin.y - at.y) { drawLayer(frost.backdrop.layer) } }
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

/** rc9: a blur whose colours are then boosted by [saturation] (ColorOS's glass keeps what's behind it vivid). */
private fun vividBlur(radius: Float, saturation: Float): RenderEffect {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return BlurEffect(radius, radius, TileMode.Clamp)
    val vivid = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(saturation) })
    return PlatformRenderEffect.createChainEffect(PlatformRenderEffect.createColorFilterEffect(vivid),
        PlatformRenderEffect.createBlurEffect(radius, radius, android.graphics.Shader.TileMode.CLAMP)).asComposeRenderEffect()
}
