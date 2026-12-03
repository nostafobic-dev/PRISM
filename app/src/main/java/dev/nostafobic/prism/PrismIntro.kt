package dev.nostafobic.prism

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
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
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismMark
import dev.nostafobic.prism.design.PrismMarkTile
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismSystemBars
import dev.nostafobic.prism.design.PrismTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PrismLettering = FontFamily(Font(R.font.prism_inlay))

/** The custom PRISM lettering is cut for these five logo characters only. Flat ink, like the mark. */
@Composable
internal fun PrismWordmark(modifier: Modifier = Modifier, fontSize: TextUnit = 26.sp, color: Color = PrismColors.White) {
    BasicText(
        text = stringResource(R.string.app_name),
        modifier = modifier,
        maxLines = 1,
        softWrap = false,
        style = TextStyle(fontFamily = PrismLettering, fontSize = fontSize, letterSpacing = 0.015.em, color = color)
    )
}

/** The app logo inside PRISM: the owner's mark on its rounded tile, inverted on the dark theme (N-38). */
@Composable
internal fun PrismLogo(modifier: Modifier = Modifier) = PrismMarkTile(modifier)

/** Opening timeline in milliseconds (N-38). The app is composed underneath at [PREPARE], shown at [FINISH]. */
internal object IntroTimeline {
    const val PIECE_START = 80L
    const val PIECE_STAGGER = 80L
    const val TILE = 860L
    const val WORD = 1000L
    const val PREPARE = 1200L
    const val FINISH = 1880L
    const val FADE = 240
}

/**
 * The four pieces swirl in from outside and lock together, the tile opens behind them (the glyph turns to the
 * tile's inverse inside it), and the wordmark rises. Drawn, not a film: it follows the theme and has nothing to
 * decode. No tap-to-skip (F-15); reduced motion and TalkBack skip it before it starts (MainActivity).
 */
@Composable
internal fun PrismIntro(dark: Boolean?, onPrepare: () -> Unit, onFinish: () -> Unit) {
    val prepare by rememberUpdatedState(onPrepare)
    val finish by rememberUpdatedState(onFinish)
    val handoff = remember { IntroHandoff({ prepare() }, { finish() }) }
    val pieces = remember { List(PrismMark.paths.size) { Animatable(0f) } }
    val tile = remember { Animatable(0f) }
    val word = remember { Animatable(0f) }
    val opacity = remember { Animatable(1f) }

    DisposableEffect(handoff) { onDispose { handoff.dispose() } }
    LaunchedEffect(handoff) {
        coroutineScope {
            pieces.forEachIndexed { i, piece ->
                launch {
                    delay(IntroTimeline.PIECE_START + i * IntroTimeline.PIECE_STAGGER)
                    piece.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 170f))
                }
            }
            launch {
                delay(IntroTimeline.TILE)
                tile.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
            }
            launch {
                delay(IntroTimeline.WORD)
                word.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            }
            launch {
                delay(IntroTimeline.PREPARE)
                handoff.prepare()
                delay(IntroTimeline.FINISH - IntroTimeline.PREPARE)
                opacity.animateTo(0f, tween(IntroTimeline.FADE))
                handoff.finish()
            }
        }
    }

    PrismTheme(dark = dark) {
        PrismSystemBars()
        val (tileColor, glyphColor) = PrismMark.colors()
        BoxWithConstraints(
            Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }.background(PrismColors.Background)
                .semantics { contentDescription = "PRISM opening animation" },
            contentAlignment = Alignment.Center
        ) {
            val side = minOf(maxWidth * 0.38f, maxHeight * 0.22f, 156.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.xxl)) {
                Canvas(Modifier.size(side).graphicsLayer {
                    // A small settle once the tile is in, so the end feels caught rather than stopped.
                    val grow = 0.94f + 0.06f * tile.value.coerceAtMost(1f)
                    scaleX = grow; scaleY = grow
                }) {
                    drawIntroMark(pieces.map { it.value }, tile.value, tileColor, glyphColor)
                }
                PrismWordmark(
                    Modifier.graphicsLayer {
                        alpha = word.value
                        translationY = (1f - word.value) * 18.dp.toPx()
                    },
                    fontSize = 30.sp, color = PrismColors.White
                )
            }
        }
    }
}

/**
 * One frame of the opening: [pieces] run 0 (outside, turned back, clear) to 1 (in place); [tile] 0 to 1 opens the
 * rounded tile from the centre. Outside the tile the glyph is drawn in the tile colour; inside, in the glyph colour.
 */
private fun DrawScope.drawIntroMark(pieces: List<Float>, tile: Float, tileColor: Color, glyphColor: Color) {
    val box = size.minDimension
    val glyph = box * PrismMark.GLYPH
    val origin = Offset((size.width - glyph) / 2, (size.height - glyph) / 2)
    val unit = glyph / 100f
    val centre = Offset(50f, 50f)
    fun glyphLayer(color: Color) {
        PrismMark.paths.forEachIndexed { i, path ->
            val p = pieces[i]
            val away = (PrismMark.centroids[i] - centre) * ((1f - p) * 1.5f)
            withTransform({
                translate(origin.x + away.x * unit, origin.y + away.y * unit)
                rotate(-80f * (1f - p), pivot = Offset(glyph / 2, glyph / 2))
                scale(unit, unit, pivot = Offset.Zero)
            }) { drawPath(path, color, alpha = (p * 1.8f).coerceIn(0f, 1f)) }
        }
    }
    glyphLayer(tileColor)
    if (tile <= 0f) return
    val open = box * tile.coerceAtLeast(0f)
    val corner = open * PrismMark.CORNER
    val lens = Path().apply {
        addRoundRect(RoundRect((size.width - open) / 2, (size.height - open) / 2, (size.width + open) / 2, (size.height + open) / 2, CornerRadius(corner)))
    }
    clipPath(lens) {
        drawRect(tileColor, Offset.Zero, Size(size.width, size.height))
        glyphLayer(glyphColor)
    }
}
