package dev.nostafobic.prism

import android.content.Context
import android.graphics.RenderEffect
import android.os.Build
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.util.Log
import android.view.Surface
import android.view.TextureView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

private val PrismLettering = FontFamily(Font(R.font.prism_inlay))

/** The custom PRISM lettering is cut for these five logo characters only. */
@Composable
internal fun PrismWordmark(modifier: Modifier = Modifier, fontSize: TextUnit = 26.sp, solid: Color? = null) {
    BasicText(
        text = stringResource(R.string.app_name),
        modifier = modifier,
        maxLines = 1,
        softWrap = false,
        // Chrome lettering on dark backgrounds (the intro, the dark theme); solid ink on the light theme.
        style = if (solid != null) TextStyle(fontFamily = PrismLettering, fontSize = fontSize, letterSpacing = 0.015.em, color = solid)
        else TextStyle(
            fontFamily = PrismLettering, fontSize = fontSize, letterSpacing = 0.015.em,
            brush = Brush.verticalGradient(
                0f to Color(0xFFF1F5FF), .30f to Color.White, .49f to Color(0xFFD8E0EB),
                .55f to Color(0xFF93A1B2), .74f to Color(0xFFC6CDD8), 1f to Color(0xFFF4F8FF)
            )
        )
    )
}

@Composable
internal fun PrismLogo(rgb: Boolean, modifier: Modifier = Modifier, glow: Boolean = false) {
    val grayscale = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        if (glow) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension * .50f
                if (radius > 0) drawCircle(
                    Brush.radialGradient(
                        listOf(if (rgb) Color(0x409AADC8) else Color(0x408B9197), Color.Transparent),
                        center = center, radius = radius
                    ), radius, center
                )
            }
        }
        val artwork = if (maxWidth <= 42.dp) R.drawable.prism_glass_small else R.drawable.prism_glass
        Image(
            painter = painterResource(artwork), contentDescription = null,
            colorFilter = if (rgb) null else grayscale, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** Owns a silent local decoder for this one surface. The TextureView participates in
 * normal view composition, including the grayscale effect and the final handoff. */
private class IntroFilmView(
    context: Context,
    private val firstFrame: () -> Unit,
    private val completed: () -> Unit,
    private val failed: () -> Unit
) : FrameLayout(context), TextureView.SurfaceTextureListener {
    private val texture = TextureView(context)
    private var player: MediaPlayer? = null
    private var output: Surface? = null
    private var reportedFrame = false
    private val grayscale = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })

    init {
        texture.surfaceTextureListener = this
        addView(texture, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    /** Silver (grayscale) film when RGB is off: a render effect on Android 12+, a layer paint before that. */
    fun setRgb(rgb: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(if (rgb) null else RenderEffect.createColorFilterEffect(grayscale))
        } else {
            texture.setLayerPaint(if (rgb) null else android.graphics.Paint().apply { colorFilter = grayscale })
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        try {
            val decoder = MediaPlayer()
            player = decoder
            val screen = Surface(surface)
            output = screen
            decoder.setSurface(screen)
            decoder.setVolume(0f, 0f)
            resources.openRawResourceFd(R.raw.prism_intro).use { asset ->
                decoder.setDataSource(asset.fileDescriptor, asset.startOffset, asset.length)
            }
            decoder.setOnErrorListener { current, _, _ ->
                if (current === player) {
                    releaseDecoder()
                    failed()
                }
                true
            }
            decoder.setOnCompletionListener { current -> if (current === player) completed() }
            decoder.setOnPreparedListener { current ->
                if (current === player) {
                    try {
                        current.start()
                    } catch (error: IllegalStateException) {
                        releaseDecoder()
                        failed()
                    }
                }
            }
            decoder.prepareAsync()
        } catch (error: Exception) {
            Log.w("PrismIntro", "Opening film unavailable", error)
            releaseDecoder()
            failed()
        }
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
        if (!reportedFrame && player != null) {
            reportedFrame = true
            firstFrame()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        releaseDecoder()
        failed()
        return true
    }

    private fun releaseDecoder() {
        val current = player
        player = null
        current?.setOnPreparedListener(null)
        current?.setOnCompletionListener(null)
        current?.setOnErrorListener(null)
        current?.release()
        output?.release()
        output = null
    }

    fun dispose() {
        texture.surfaceTextureListener = null
        releaseDecoder()
    }
}

@Composable
internal fun PrismIntro(rgb: Boolean, onPrepare: () -> Unit, onFinish: () -> Unit) {
    val prepare by rememberUpdatedState(onPrepare)
    val finish by rememberUpdatedState(onFinish)
    val handoff = remember { IntroHandoff({ prepare() }, { finish() }) }
    var firstFrame by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    val opacity = remember { Animatable(1f) }

    DisposableEffect(handoff) { onDispose { handoff.dispose() } }
    LaunchedEffect(firstFrame) {
        if (firstFrame) {
            delay(1450)
            handoff.prepare()
            delay(2100)
        } else {
            // An unavailable or stalled decoder should never hold the launcher open.
            delay(1500)
        }
        handoff.finish()
    }
    LaunchedEffect(completed) {
        if (completed) {
            handoff.prepare()
            opacity.animateTo(0f, tween(125))
            handoff.finish()
        }
    }

    BoxWithConstraints(
        // No tap-to-skip: the film always plays. Reduced motion and TalkBack bypass it before it starts.
        Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }.background(Color.Black)
            .semantics { contentDescription = "PRISM opening animation" },
        contentAlignment = Alignment.Center
    ) {
        val width = minOf(maxWidth, maxHeight * 1.5f, 520.dp)
        AndroidView(
            modifier = Modifier.size(width, width / 1.5f),
            factory = { context ->
                IntroFilmView(context, { firstFrame = true }, { completed = true }, handoff::finish)
            },
            update = { it.setRgb(rgb) },
            onRelease = { it.dispose() }
        )
    }
}
