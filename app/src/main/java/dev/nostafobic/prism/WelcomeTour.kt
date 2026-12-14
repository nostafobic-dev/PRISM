package dev.nostafobic.prism

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMark
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismSystemBars
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.rememberReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class Slide(val title: String, val text: String, val art: @Composable (Float) -> Unit)

/**
 * The one-time tour (N-39): what PRISM is and its four sides, one slide each with a small moving picture. Swipe or
 * tap Next; Skip ends it. Shown once after the opening, and again from You → Tour.
 */
@Composable
internal fun WelcomeTour(done: () -> Unit) {
    val slides = remember {
        listOf(
            Slide("Welcome to PRISM", "One app with four sides. Hold the PRISM logo at the top, then slide to the side you want and let go.") { MarkArt(it) },
            Slide("Media", "Paste a link from YouTube, Instagram, Facebook and more. Pick the quality, follow the queue, and play everything in your library.") {
                OrbitArt(R.drawable.ic_download, listOf(R.drawable.ic_queue, R.drawable.ic_library, R.drawable.ic_play), it)
            },
            Slide("Hub", "Your phone as a private server: share files and links with browsers nearby, send to another phone, or broadcast your screen.") {
                PulseArt(R.drawable.ic_hub, listOf(R.drawable.ic_devices, R.drawable.ic_scan, R.drawable.ic_cast), it)
            },
            Slide("Cloud", "Your own Telegram as cloud storage, encrypted on this phone before anything leaves. Back up photos and folders, and keep private files in the Safe.") {
                OrbitArt(R.drawable.ic_cloud, listOf(R.drawable.ic_lock, R.drawable.ic_photo, R.drawable.ic_folder), it)
            },
            Slide("Files", "See everything on your phone by kind, star what matters, find large files and duplicates, and back up your apps.") {
                GridArt(it)
            },
        )
    }
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == slides.lastIndex
    BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else done() }
    PrismSystemBars()
    Box(Modifier.fillMaxSize().background(PrismColors.Background).clickable(remember { MutableInteractionSource() }, null) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = PrismSpace.l, vertical = PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                PrismLogo(Modifier.size(30.dp))
                Box(Modifier.weight(1f))
                if (!last) GlassButton("Skip", done, icon = dev.nostafobic.prism.R.drawable.ic_chevron, kind = ButtonKind.Quiet)
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                Column(Modifier.fillMaxSize().padding(horizontal = PrismSpace.xl), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(PrismSpace.xl, Alignment.CenterVertically)) {
                    // The picture moves at half the speed of the page, the words fade with it.
                    Box(Modifier.size(240.dp).graphicsLayer {
                        translationX = offset * size.width * 0.45f
                        val s = 1f - 0.12f * abs(offset).coerceAtMost(1f); scaleX = s; scaleY = s
                        alpha = 1f - abs(offset).coerceAtMost(1f) * 0.6f
                    }, contentAlignment = Alignment.Center) { slides[page].art(if (page == pager.currentPage) 1f else 0f) }
                    Column(Modifier.graphicsLayer { alpha = 1f - abs(offset).coerceAtMost(1f); translationY = abs(offset) * 30.dp.toPx() },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                        PrismText(slides[page].title, style = Prism.type.largeTitle, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                        PrismText(slides[page].text, style = Prism.type.body, color = PrismColors.Muted, textAlign = TextAlign.Center)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(PrismSpace.l), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(slides.size) { i ->
                        val width by animateDpAsState(if (i == pager.currentPage) 22.dp else 8.dp, spring(dampingRatio = 0.7f, stiffness = 500f), label = "Dot")
                        Box(Modifier.height(8.dp).width(width).clip(CircleShape)
                            .background(if (i == pager.currentPage) PrismColors.Accent else PrismColors.Faint))
                    }
                }
                GlassButton(if (last) "Get started" else "Next", {
                    if (last) done() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }, kind = ButtonKind.Primary)
            }
        }
    }
}

/** The mark's pieces swirl together when the slide arrives, then breathe slowly. */
@Composable
private fun MarkArt(active: Float) {
    val reduced = rememberReducedMotion()
    val build = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(active) { if (active > 0f && !reduced) { build.snapTo(0f); build.animateTo(1f, dev.nostafobic.prism.design.fineSpring(dampingRatio = 0.7f, stiffness = 90f)) } }
    val breathe by rememberInfiniteTransition(label = "Mark").animateFloat(0f, 1f,
        infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Reverse), label = "Breathe")
    val (tile, glyph) = PrismMark.colors()
    Canvas(Modifier.size(200.dp)) {
        val side = size.minDimension
        val p = build.value
        drawRoundRect(tile, topLeft = Offset((size.width - side) / 2, (size.height - side) / 2),
            size = androidx.compose.ui.geometry.Size(side, side), cornerRadius = androidx.compose.ui.geometry.CornerRadius(side * PrismMark.CORNER),
            alpha = p.coerceIn(0f, 1f))
        val glyphSide = side * PrismMark.GLYPH
        val origin = Offset((size.width - glyphSide) / 2, (size.height - glyphSide) / 2)
        val unit = glyphSide / 100f
        val gap = if (reduced) 0f else (sin(breathe * PI).toFloat() * 2.5f)
        PrismMark.paths.forEachIndexed { i, path ->
            val away = (PrismMark.centroids[i] - Offset(50f, 50f))
            val out = away * ((1f - p) * 1.6f + gap / 50f)
            withTransform({
                translate(origin.x + out.x * unit, origin.y + out.y * unit)
                rotate(-90f * (1f - p), pivot = Offset(glyphSide / 2, glyphSide / 2))
                scale(unit, unit, pivot = Offset.Zero)
            }) { drawPath(path, if (p > 0.05f) glyph else tile, alpha = p.coerceIn(0f, 1f)) }
        }
    }
}

/** A big icon with three smaller ones circling it. */
@Composable
private fun OrbitArt(@DrawableRes center: Int, @DrawableRes around: List<Int>, active: Float) {
    val reduced = rememberReducedMotion()
    val turn by rememberInfiniteTransition(label = "Orbit").animateFloat(0f, 1f,
        infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "Turn")
    val ring = PrismColors.Line
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val radius = maxWidth * 0.38f
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(ring, radius = radius.toPx(), style = Stroke(1.5.dp.toPx()))
            drawCircle(ring, radius = radius.toPx() * 0.62f, style = Stroke(1.dp.toPx()))
        }
        Box(Modifier.size(92.dp).clip(RoundedCornerShape(28.dp)).background(PrismColors.Accent), contentAlignment = Alignment.Center) {
            PrismIcon(center, null, size = 42.dp, tint = PrismColors.OnAccent)
        }
        around.forEachIndexed { i, icon ->
            Box(Modifier.size(54.dp).graphicsLayer {
                val angle = 2 * PI * (i / around.size.toDouble() + if (reduced) 0.0 else turn.toDouble()) - PI / 2
                translationX = (cos(angle) * radius.toPx()).toFloat()
                translationY = (sin(angle) * radius.toPx()).toFloat()
                val s = 0.6f + 0.4f * active; scaleX = s; scaleY = s
            }.clip(CircleShape).background(PrismColors.Surface), contentAlignment = Alignment.Center) {
                PrismIcon(icon, null, size = 24.dp, tint = PrismColors.White)
            }
        }
    }
}

/** A phone sending out rings to the devices around it. */
@Composable
private fun PulseArt(@DrawableRes center: Int, @DrawableRes around: List<Int>, active: Float) {
    val reduced = rememberReducedMotion()
    val pulse by rememberInfiniteTransition(label = "Pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "Ring")
    val ink = PrismColors.White
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val reach = maxWidth * 0.4f
        Canvas(Modifier.fillMaxSize()) {
            repeat(3) { k ->
                val t = if (reduced) k / 3f else (pulse + k / 3f) % 1f
                drawCircle(ink, radius = 46.dp.toPx() + t * (reach.toPx() - 46.dp.toPx()), alpha = (1f - t) * 0.25f, style = Stroke(2.dp.toPx()))
            }
        }
        Box(Modifier.size(92.dp).clip(RoundedCornerShape(28.dp)).background(PrismColors.Accent), contentAlignment = Alignment.Center) {
            PrismIcon(center, null, size = 42.dp, tint = PrismColors.OnAccent)
        }
        around.forEachIndexed { i, icon ->
            val angle = 2 * PI * i / around.size + PI / 6
            Box(Modifier.size(52.dp).graphicsLayer {
                translationX = (cos(angle) * reach.toPx()).toFloat(); translationY = (sin(angle) * reach.toPx()).toFloat()
                alpha = 0.4f + 0.6f * active
            }.clip(CircleShape).background(PrismColors.Surface), contentAlignment = Alignment.Center) {
                PrismIcon(icon, null, size = 24.dp, tint = PrismColors.White)
            }
        }
    }
}

/** File tiles that shuffle into order, like sorting. */
@Composable
private fun GridArt(active: Float) {
    val reduced = rememberReducedMotion()
    val sort by rememberInfiniteTransition(label = "Sort").animateFloat(0f, 1f,
        infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "Sort")
    val icons = listOf(R.drawable.ic_image, R.drawable.ic_video, R.drawable.ic_music, R.drawable.ic_doc, R.drawable.ic_archive, R.drawable.ic_apps,
        R.drawable.ic_star, R.drawable.ic_duplicate, R.drawable.ic_folder)
    val order = listOf(4, 0, 7, 2, 8, 5, 1, 6, 3)
    Box(Modifier.size(228.dp)) {
        icons.forEachIndexed { i, icon ->
            val t = if (reduced) 1f else sort * active
            val from = order[i]
            Box(Modifier.size(64.dp).graphicsLayer {
                val cell = 82.dp.toPx()
                val x = (from % 3) * (1 - t) + (i % 3) * t
                val y = (from / 3) * (1 - t) + (i / 3) * t
                translationX = x * cell; translationY = y * cell
                rotationZ = (1 - t) * (if (i % 2 == 0) 8f else -8f)
            }.clip(RoundedCornerShape(20.dp)).background(if (i == 6) PrismColors.Accent else PrismColors.Surface), contentAlignment = Alignment.Center) {
                PrismIcon(icon, null, size = 26.dp, tint = if (i == 6) PrismColors.OnAccent else PrismColors.White)
            }
        }
    }
}
