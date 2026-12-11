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
 * rc4 (owner: a frosted glass look, "while keeping the theme vibe"): frosted theme glass for a floating card. Where the
 * shell records its backdrop (Android 12+, live blur on), the part of the app behind the card shows through blurred,
 * under a wash of [tint] ([FROST_LIVE]); elsewhere, and in tests, it's [tint] nearly solid ([FROST_STATIC]), so its
 * words always read.
 */
fun Modifier.frost(shape: Shape, tint: Color): Modifier = composed {
    val backdrop = LocalBackdrop.current
    if (backdrop == null) return@composed this.background(tint.copy(alpha = FROST_STATIC * tint.alpha), shape)
    val blur = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { 28.dp.toPx() }
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    this.onPlaced { place[0] = it }.drawBehind {
        val at = place[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        blur.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        blur.record { translate(backdrop.origin.x - at.x, backdrop.origin.y - at.y) { drawLayer(backdrop.layer) } }
        val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawBehind)) }
        clipPath(outline) {
            drawLayer(blur)
            drawRect(tint.copy(alpha = FROST_LIVE * tint.alpha))
        }
    }
}
