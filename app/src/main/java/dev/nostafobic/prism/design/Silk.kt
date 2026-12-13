package dev.nostafobic.prism.design

import android.os.PowerManager
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The themes' backdrop (beta65, owner: "slowly moving", like the glossy silk in the palette video). The page is the
 * theme's main colour; three soft glows of its colours drift on long loops that never line up (53, 67 and 83 s), and a
 * faint sheen slides across like light on silk. It redraws at most 20 times a second (the motion is slow enough that
 * nobody sees steps) and only itself: pages sit on their own layers above it. It holds still with Android's
 * animations off or in battery saver. Light and Dark keep their own still field ([prismField]).
 */

/**
 * The page backdrop for the current theme. rc18 (N-286): the theme's texture lies over it, moved by the pages' scroll
 * ([LocalBackdropScroll]) when the shell gives one; read only while drawing.
 */
fun Modifier.prismBackdrop(): Modifier = composed {
    val texture = rememberTexture()
    val scroll = LocalBackdropScroll.current
    val field = backdropField()
    if (texture == null) return@composed field
    val top = remember { floatArrayOf(0f) }
    field.onGloballyPositioned { top[0] = it.positionInRoot().y }.drawBehind { drawTexture(texture, scroll?.shift ?: 0f, top[0]) }
}

/** The theme's page under its texture: Light and Dark's still field, the themes' moving silk. */
private fun Modifier.backdropField(): Modifier = composed {
    val look = LocalLook.current
    if (!look.themed) return@composed Modifier.prismField(LocalSpectrum.current)
    val reduced = rememberReducedMotion()
    val context = LocalContext.current
    val still = reduced || remember { context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true }
    val seconds = remember { mutableFloatStateOf(0f) }
    if (!still) LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        var last = 0L
        // Frame callbacks stop when PRISM isn't on screen, so this rests with it.
        while (true) withFrameMillis { now -> if (now - last >= 50) { last = now; seconds.floatValue = (now - start) / 1000f } }
    }
    val palette = look.palette
    val silk = look.silk
    Modifier.drawBehind { paintSilk(seconds.floatValue, palette.background, silk, palette.dark) }
}

/**
 * One frame of the silk at [t] seconds: the page colour, two drifting glows and a sliding sheen. rc7 (owner: "remove
 * the blurry colour effect near the profile pic … for every theme"): the first colour's glow, which drifted around the
 * top right corner behind the profile picture, is gone; the glows at the left and lower right stay.
 */
internal fun DrawScope.paintSilk(t: Float, background: Color, silk: List<Color>, dark: Boolean) {
    drawRect(background)
    if (silk.size < 3) return
    val w = size.width
    val h = size.height
    fun glow(color: Color, alpha: Float, x: Float, y: Float, radius: Float) =
        drawRect(Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)), Offset(x, y), radius))
    val b = (t / 67f * 2 * PI).toFloat()
    val c = (t / 83f * 2 * PI).toFloat()
    glow(silk[1], if (dark) 0.18f else 0.14f, w * (0.08f + 0.16f * cos(b)), h * (0.46f + 0.10f * sin(b * 0.8f)), w * 0.85f)
    glow(silk[2], if (dark) 0.55f else 0.45f, w * (0.92f + 0.10f * sin(c)), h * (0.86f + 0.06f * cos(c * 1.2f)), w * 0.80f)
    // The sheen: a soft diagonal band of light crossing every 41 s.
    val s = (t / 41f) % 1f
    val x = w * (s * 2.4f - 1.2f)
    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = if (dark) 0.035f else 0.08f), Color.White.copy(alpha = 0f)),
        start = Offset(x, 0f), end = Offset(x + w * 0.7f, h)))
}
