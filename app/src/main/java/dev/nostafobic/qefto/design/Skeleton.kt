package dev.nostafobic.qefto.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * beta89 (owner, from the bucket list: "loading skeletons shaped like the content"): while a list loads, grey shapes
 * stand where its rows, tiles or cards will be (the same size, so nothing jumps when they arrive), with a soft light
 * sweeping left to right across all of them at once (one light for the screen). With reduced motion they stay still. They replace the thin bar
 * that ran across the top of a loading list.
 */

/** A placeholder block in [shape]: the theme's well colour, with the sweep's light passing over it. */
@Composable
fun Modifier.skeleton(shape: Shape = RoundedCornerShape(8.dp)): Modifier {
    // Every block reads the same frame clock, so the light is in the same place across all of them; only drawing reads it.
    val reduced = rememberReducedMotion()
    val sweep = remember { mutableFloatStateOf(-1f) }
    if (!reduced) androidx.compose.runtime.LaunchedEffect(Unit) {
        // An infinite animation as such, so it pauses where Android (or a test) holds those.
        while (true) androidx.compose.animation.core.withInfiniteAnimationFrameMillis { sweep.floatValue = (it % SWEEP_MS) / SWEEP_MS.toFloat() }
    }
    val base = QeftoColors.Well
    val light = if (Qefto.palette.dark) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.55f)
    val screen = LocalWindowInfo.current.containerSize.width.toFloat()
    val left = remember { mutableFloatStateOf(0f) }
    return this.onGloballyPositioned { left.floatValue = it.positionInRoot().x }.clip(shape).background(base).drawWithContent {
        drawContent()
        val t = sweep.floatValue
        if (t < 0f || screen <= 0f) return@drawWithContent
        // The band moves across the whole screen; each block shows the part of it over itself.
        val band = screen * 0.45f
        val x = -band + (screen + band * 2) * t - left.floatValue
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, light, Color.Transparent), startX = x, endX = x + band),
            topLeft = Offset.Zero, size = size)
    }
}

/** Name bars of different lengths, so a list of placeholders doesn't look like a grid of copies. */
private val NAME_WIDTHS = floatArrayOf(0.62f, 0.44f, 0.71f, 0.53f, 0.38f, 0.66f, 0.49f, 0.57f)
private val DETAIL_WIDTHS = floatArrayOf(0.34f, 0.28f, 0.4f, 0.31f, 0.36f, 0.25f, 0.38f, 0.3f)

/**
 * A row like Files' and the Cloud's (`ExplorerRow`) and Apps': a [thumb]-sized picture, the name and a detail line, on
 * the card [background] with [padding] round it, so it has the same height as the row it stands for. [index] varies
 * the bars' lengths.
 */
@Composable
fun SkeletonRow(index: Int = 0, thumb: Dp = 48.dp, padding: Dp = QeftoSpace.s, modifier: Modifier = Modifier,
    background: Color = QeftoColors.Surface, thumbShape: Shape = RoundedCornerShape(14.dp),
    /** The row's own corners (null: a card of its own). */
    shape: Shape? = null) {
    val shape = shape ?: RoundedCornerShape(QeftoRadius.tile)
    Row(modifier.fillMaxWidth().clip(shape).background(background, shape).padding(padding),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
        // 2.1.0 rc3 list part 7: on the card's colour, the card's wells (a theme with light cards on a dark page).
        val onCard: @Composable (@Composable () -> Unit) -> Unit = { c -> if (background == Qefto.palette.surface) OnCard(c) else c() }
        onCard {
            Box(Modifier.size(thumb).skeleton(thumbShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth(NAME_WIDTHS[index % NAME_WIDTHS.size]).height(13.dp).skeleton(RoundedCornerShape(50)))
                Box(Modifier.fillMaxWidth(DETAIL_WIDTHS[index % DETAIL_WIDTHS.size]).height(10.dp).skeleton(RoundedCornerShape(50)))
            }
        }
    }
}

/** A row of [columns] square tiles, like the photo grid's (4 dp apart, 12 dp corners). */
@Composable
fun SkeletonTiles(columns: Int = 3, spacing: Dp = 4.dp, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing)) {
        repeat(columns) { Box(Modifier.weight(1f).aspectRatio(1f).skeleton(RoundedCornerShape(12.dp))) }
    }
}

/** Two video cards side by side, like the Library's and Files' videos (16:9 picture, title, note). */
@Composable
fun SkeletonVideoCards(index: Int = 0, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        repeat(2) { slot ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).skeleton(RoundedCornerShape(QeftoRadius.media)))
                Box(Modifier.fillMaxWidth(NAME_WIDTHS[(index * 2 + slot) % NAME_WIDTHS.size] + 0.2f).height(12.dp).skeleton(RoundedCornerShape(50)))
                Box(Modifier.fillMaxWidth(DETAIL_WIDTHS[(index * 2 + slot) % DETAIL_WIDTHS.size] + 0.15f).height(10.dp).skeleton(RoundedCornerShape(50)))
            }
        }
    }
}

/** How long the light takes to cross the screen (linear: a shimmer, not a movement). */
private const val SWEEP_MS = 1_300
