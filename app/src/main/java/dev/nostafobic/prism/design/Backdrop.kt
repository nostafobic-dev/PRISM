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
 * Draws the blurred, refracted backdrop behind this element, clipped to [shape]. No-op when there
 * is no live backdrop (Static tier, software rendering, low-RAM devices).
 */
@Composable
fun Modifier.backdropBlur(shape: Shape, cornerRadiusDp: Float = 28f): Modifier {
    val backdrop = LocalBackdrop.current ?: return this
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    val blurred = rememberGraphicsLayer()
    val position = remember { mutableStateOf(Offset.Zero) }
    val effect = remember { RefractionEffect() }
    return this
        .onGloballyPositioned { position.value = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val radius = 22.dp.toPx()
            blurred.renderEffect = effect.forSize(size.width, size.height, cornerRadiusDp.dp.toPx(), radius)
            blurred.record {
                val shift = backdrop.origin - position.value
                translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
            }
            drawLayer(blurred)
        }
}

/**
 * Blur followed by an AGSL lens: content bends inward near the edges with a faint RGB split, the
 * "prism" signature. Rebuilt only when the size changes.
 */
private class RefractionEffect {
    private var key = Triple(0f, 0f, 0f)
    private var cached: RenderEffect? = null

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
    fun forSize(width: Float, height: Float, corner: Float, blur: Float): RenderEffect {
        val next = Triple(width, height, corner)
        cached?.takeIf { key == next }?.let { return it }
        key = next
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching {
            val shader = RuntimeShader(LENS).apply {
                setFloatUniform("size", width, height)
                setFloatUniform("corner", corner.coerceAtMost(minOf(width, height) / 2f))
                setFloatUniform("strength", minOf(14f, minOf(width, height) * 0.08f))
            }
            PlatformRenderEffect.createChainEffect(
                PlatformRenderEffect.createRuntimeShaderEffect(shader, "content"),
                PlatformRenderEffect.createBlurEffect(blur, blur, android.graphics.Shader.TileMode.CLAMP),
            ).asComposeRenderEffect()
        }.getOrElse { BlurEffect(blur, blur, TileMode.Clamp) } else BlurEffect(blur, blur, TileMode.Clamp)
        cached = effect
        return effect
    }

    companion object {
        const val LENS = """
            uniform shader content;
            uniform float2 size;
            uniform float corner;
            uniform float strength;
            half4 main(float2 p) {
                float2 c = size * 0.5;
                float2 q = abs(p - c) - (c - corner);
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - corner;
                float edge = clamp(1.0 + d / (corner * 1.4 + 1.0), 0.0, 1.0);
                float2 dir = normalize(p - c + float2(0.0001, 0.0001));
                float k = edge * edge * strength;
                half4 r = content.eval(p - dir * k);
                half4 g = content.eval(p - dir * k * 0.86);
                half4 b = content.eval(p - dir * k * 0.72);
                return half4(r.r, g.g, b.b, g.a);
            }
        """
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
