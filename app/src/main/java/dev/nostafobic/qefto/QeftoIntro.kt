package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLook
import dev.nostafobic.qefto.design.QeftoMarkTile
import dev.nostafobic.qefto.design.QeftoSystemBars
import dev.nostafobic.qefto.design.QeftoTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val QeftoLettering = FontFamily(Font(R.font.qefto_inlay))

/**
 * What the lettering spells. The logo keeps the capitals (N-342 Q1 A): the Inlay face is cut for these five characters
 * only, so it never reads [R.string.app_name], which is the word "Qefto".
 */
internal const val QEFTO_LOGO = "QEFTO"

/** The custom QEFTO lettering is cut for these five logo characters only. Flat ink, like the mark. */
@Composable
internal fun QeftoWordmark(modifier: Modifier = Modifier, fontSize: TextUnit = 26.sp, color: Color = QeftoColors.White) {
    BasicText(
        text = QEFTO_LOGO,
        modifier = modifier,
        maxLines = 1,
        softWrap = false,
        style = TextStyle(fontFamily = QeftoLettering, fontSize = fontSize, letterSpacing = 0.015.em, color = color)
    )
}

/** The app logo inside QEFTO: the owner's mark on its rounded tile, inverted on the dark theme (N-38). */
@Composable
internal fun QeftoLogo(modifier: Modifier = Modifier) = QeftoMarkTile(modifier)

/**
 * Opening timeline in milliseconds (N-38). The app is composed underneath at [PREPARE], shown at [FINISH].
 * rc25 (owner: "the app opening animation lags just before it finishes it (when vibrates) … like a mini stutter";
 * N-296): the app's first composition and first frame are the start's heaviest, and at 1200 ms they fell in the middle
 * of every opening's last move. [PREPARE] is now [STILL], when every opening holds still on its icon, so a long frame
 * there can't be seen; the fade then waits until frames come smoothly again ([SMOOTH] in a row under [SMOOTH_NS]), at
 * most [SETTLE_MAX] past [FINISH].
 */
internal object IntroTimeline {
    /**
     * Every opening holds still: their moves are over and the name's last letters ease in by under a pixel from here
     * (rc25 to 2.1.0: Aurora's sway and stars eased to a stop here too).
     */
    const val STILL = 1720L
    const val PREPARE = STILL
    const val FINISH = 1880L
    const val FADE = 240
    const val SETTLE_MAX = 400L
    const val SMOOTH = 3
    const val SMOOTH_NS = 24_000_000L
}

/**
 * The opening (beta66: one for each theme, see IntroScenes.kt). One clock runs from 0 to [IntroTimeline.FINISH] and
 * every frame is drawn from it, so only the drawing repeats, nothing recomposes. Drawn, not a film: it follows the
 * theme and has nothing to decode. No tap-to-skip (F-15); reduced motion and TalkBack skip it before it starts
 * (QeftoActivity).
 */
@Composable
internal fun QeftoIntro(look: QeftoLook, onPrepare: () -> Unit, onFinish: () -> Unit) {
    val prepare by rememberUpdatedState(onPrepare)
    val finish by rememberUpdatedState(onFinish)
    val handoff = remember { IntroHandoff({ prepare() }, { finish() }) }
    val clock = remember { Animatable(0f) }
    val opacity = remember { Animatable(1f) }

    DisposableEffect(handoff) { onDispose { handoff.dispose() } }
    LaunchedEffect(handoff) {
        coroutineScope {
            launch { clock.animateTo(IntroTimeline.FINISH.toFloat(), tween(IntroTimeline.FINISH.toInt(), easing = LinearEasing)) }
            launch {
                delay(IntroTimeline.PREPARE)
                handoff.prepare()
                // The app behind is composed in the next frame; hold the still icon until frames are smooth again.
                val from = withFrameNanos { it }
                var last = from
                var smooth = 0
                while (true) {
                    val now = withFrameNanos { it }
                    smooth = if (now - last < IntroTimeline.SMOOTH_NS) smooth + 1 else 0
                    last = now
                    val at = IntroTimeline.PREPARE + (now - from) / 1_000_000
                    if (at >= IntroTimeline.FINISH && smooth >= IntroTimeline.SMOOTH) break
                    if (at >= IntroTimeline.FINISH + IntroTimeline.SETTLE_MAX) break
                }
                opacity.animateTo(0f, tween(IntroTimeline.FADE))
                handoff.finish()
            }
        }
    }

    QeftoTheme(look = look) {
        QeftoSystemBars()
        val style = remember(look) { IntroStyle.of(look) }
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val density = LocalDensity.current
        val name = QEFTO_LOGO
        val kit = remember(look, density, name) {
            val classic = style == IntroStyle.Light || style == IntroStyle.Dark
            val face = if (classic) TextStyle(fontFamily = QeftoLettering, fontSize = style.wordSize)
                else TextStyle(fontFamily = look.type.display, fontWeight = look.type.weight, fontSize = style.wordSize)
            IntroKit(style, introPalette(look), name.map { measurer.measure(it.toString(), face, softWrap = false, maxLines = 1) },
                with(density) { style.tracking.toPx() })
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }.semantics { contentDescription = tr("Qefto opening animation") }) {
            drawIntro(kit, clock.value)
        }
    }
}
