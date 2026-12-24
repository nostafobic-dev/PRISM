package dev.nostafobic.qefto

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.LanguageSweep
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.languageSweep
import dev.nostafobic.qefto.design.QeftoMark
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoSystemBars
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.buttonFeedback
import dev.nostafobic.qefto.design.rememberButtonPress
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.tr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

private data class Slide(val title: String, val text: String, val art: @Composable (Float) -> Unit)

/**
 * The one-time tour (N-39): what QEFTO is and its four sides, one slide each with a small moving picture. Swipe or
 * tap Next; Skip ends it. Shown once after the opening, and again from You → Tour.
 */
@Composable
internal fun WelcomeTour(done: () -> Unit) {
    val slides = remember(QeftoLang.current) {
        listOf(
            Slide(tr("Welcome to Qefto"), tr("One app with four sides. Hold the Qefto logo at the top, then slide to the side you want and let go.")) { MarkArt(it) },
            Slide(tr("Media"), tr("Paste a link from YouTube, Instagram, Facebook and more. Pick the quality, follow the queue, and play everything in your library.")) {
                OrbitArt(R.drawable.ic_download, listOf(R.drawable.ic_queue, R.drawable.ic_library, R.drawable.ic_play), it)
            },
            Slide(tr("Hub"), tr("Your phone as a private server: share files and links with browsers nearby, send to another phone, or broadcast your screen.")) {
                PulseArt(R.drawable.ic_hub, listOf(R.drawable.ic_devices, R.drawable.ic_scan, R.drawable.ic_cast), it)
            },
            Slide(tr("Cloud"), tr("Your own Telegram as cloud storage, encrypted on this phone before anything leaves. Back up photos and folders, and keep private files in the Safe.")) {
                OrbitArt(R.drawable.ic_cloud, listOf(R.drawable.ic_lock, R.drawable.ic_photo, R.drawable.ic_folder), it)
            },
            Slide(tr("Files"), tr("See everything on your phone by kind, star what matters, find large files and duplicates, and back up your apps.")) {
                GridArt(it)
            },
        )
    }
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == slides.lastIndex
    BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else done() }
    QeftoSystemBars()
    // It takes every touch, with no click of its own: that made the whole tour one button to TalkBack (after 373).
    Box(Modifier.fillMaxSize().languageSweep().background(QeftoColors.Background).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = QeftoSpace.l, vertical = QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                QeftoLogo(Modifier.size(30.dp))
                // 2.1.1 (the owner's marked photo): the language, small, beside the logo on the first page.
                if (pager.currentPage == 0) TourLanguage(Modifier.padding(start = QeftoSpace.s)
                    .graphicsLayer { alpha = 1f - (abs(pager.currentPageOffsetFraction) * 2f).coerceAtMost(1f) })
                Box(Modifier.weight(1f))
                if (!last) GlassButton(tr("Skip"), done, icon = dev.nostafobic.qefto.R.drawable.ic_chevron, kind = ButtonKind.Quiet)
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                Column(Modifier.fillMaxSize().padding(horizontal = QeftoSpace.xl), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.xl, Alignment.CenterVertically)) {
                    // The picture moves at half the speed of the page, the words fade with it.
                    // 2.1.1: the words take their room first and the picture what's left, up to 240 dp (a narrow phone
                    // with larger text).
                    Box(Modifier.weight(1f, fill = false).layout { art, room ->
                        val full = 240.dp.roundToPx()
                        val side = minOf(full, room.maxHeight, room.maxWidth)
                        val k = side / full.toFloat()
                        val drawn = art.measure(androidx.compose.ui.unit.Constraints.fixed(full, full))
                        layout(side, side) { drawn.placeWithLayer((side - full) / 2, (side - full) / 2) { scaleX = k; scaleY = k } }
                    }.graphicsLayer {
                        translationX = offset * size.width * 0.45f
                        val s = 1f - 0.12f * abs(offset).coerceAtMost(1f); scaleX = s; scaleY = s
                        alpha = 1f - abs(offset).coerceAtMost(1f) * 0.6f
                    }, contentAlignment = Alignment.Center) { slides[page].art(if (page == pager.currentPage) 1f else 0f) }
                    Column(Modifier.graphicsLayer { alpha = 1f - abs(offset).coerceAtMost(1f); translationY = abs(offset) * 30.dp.toPx() },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        QeftoText(slides[page].title, style = Qefto.type.largeTitle, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                        QeftoText(slides[page].text, style = Qefto.type.body, color = QeftoColors.Muted, textAlign = TextAlign.Center)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(QeftoSpace.l), verticalAlignment = Alignment.CenterVertically) {
                // The dots in words, said when the slide changes, since Next itself says nothing about what came.
                Row(Modifier.weight(1f).semantics {
                    contentDescription = tr("{}, page {} of {}", slides[pager.currentPage].title, pager.currentPage + 1, slides.size)
                    liveRegion = LiveRegionMode.Polite
                }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(slides.size) { i ->
                        val width by animateDpAsState(if (i == pager.currentPage) 22.dp else 8.dp, spring(dampingRatio = 1f, stiffness = 500f), label = "Dot")
                        Box(Modifier.height(8.dp).width(width).clip(CircleShape)
                            .background(if (i == pager.currentPage) QeftoColors.Accent else QeftoColors.Faint))
                    }
                }
                GlassButton(if (last) tr("Get started") else tr("Next"), {
                    if (last) done() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }, kind = ButtonKind.Primary)
            }
        }
    }
}

/** Picks a language for the whole app: it changes along [LanguageSweep]'s line, or at once with Android's animations off. */
@Composable
internal fun rememberLanguagePick(): (Lang) -> Unit {
    val store = GrabStore.get(LocalContext.current)
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    return { lang ->
        fun change() = store.setPreferences { it.copy(language = lang.tag) }
        if (lang == QeftoLang.current) Unit
        else if (reduced) change()
        else scope.launch { LanguageSweep.run(::change) }
    }
}

/** English or Bangla, right away: a small pill of two (EN · বাং), 28 dp high to the eye and 48 to the finger. */
@Composable
private fun TourLanguage(modifier: Modifier = Modifier) {
    val view = LocalView.current
    val well = QeftoColors.Well
    val pick = rememberLanguagePick()
    Row(modifier.height(48.dp).selectableGroup().drawBehind {
        val high = TOUR_LANGUAGE_HEIGHT.toPx()
        drawRoundRect(well, topLeft = Offset(0f, (size.height - high) / 2f), size = Size(size.width, high), cornerRadius = CornerRadius(high / 2f))
    }.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Lang.entries.forEach { lang ->
            val on = lang == QeftoLang.current
            val lit = if (Qefto.palette.dark) QeftoColors.Accent else QeftoColors.Surface
            val press = remember { MutableInteractionSource() }
            Box(Modifier.fillMaxHeight().widthIn(min = 38.dp)
                .buttonFeedback(rememberButtonPress(press), RoundedCornerShape(QeftoRadius.button), QeftoColors.White, touch = false)
                .selectable(on, interactionSource = press, indication = null, role = Role.RadioButton) {
                    if (!on) { QeftoHaptics.select(view); pick(lang) }
                }
                .semantics { contentDescription = lang.own }
                .drawBehind {
                    if (!on) return@drawBehind
                    val high = TOUR_LANGUAGE_HEIGHT.toPx() - 4.dp.toPx()
                    drawRoundRect(lit, topLeft = Offset(0f, (size.height - high) / 2f), size = Size(size.width, high), cornerRadius = CornerRadius(high / 2f))
                }
                .padding(horizontal = QeftoSpace.s), contentAlignment = Alignment.Center) {
                QeftoText(lang.short, Modifier.clearAndSetSemantics { }, style = Qefto.type.label.copy(fontSize = 12.sp),
                    color = if (!on) QeftoColors.Muted else if (Qefto.palette.dark) QeftoColors.OnAccent else QeftoColors.White, maxLines = 1)
            }
        }
    }
}

private val TOUR_LANGUAGE_HEIGHT = 28.dp

/** The mark's pieces swirl together when the slide arrives, then breathe slowly. */
@Composable
private fun MarkArt(active: Float) {
    val reduced = rememberReducedMotion()
    val build = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(active) { if (active > 0f && !reduced) { build.snapTo(0f); build.animateTo(1f, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 90f)) } }
    // 374: one whole breath, out and in, over and over. It ran half a sine there and back, so the pieces hit the middle at
    // full speed and turned round in one frame, every 2.6 s.
    val breathe by rememberInfiniteTransition(label = "Mark").animateFloat(0f, 1f,
        infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "Breathe")
    val (tile, glyph) = QeftoMark.colors()
    Canvas(Modifier.size(200.dp)) {
        val side = size.minDimension
        val p = build.value
        drawRoundRect(tile, topLeft = Offset((size.width - side) / 2, (size.height - side) / 2),
            size = androidx.compose.ui.geometry.Size(side, side), cornerRadius = androidx.compose.ui.geometry.CornerRadius(side * QeftoMark.CORNER),
            alpha = p.coerceIn(0f, 1f))
        val glyphSide = side * QeftoMark.GLYPH
        val origin = Offset((size.width - glyphSide) / 2, (size.height - glyphSide) / 2)
        val unit = glyphSide / 100f
        val gap = if (reduced) 0f else breath(breathe) * 2.5f
        QeftoMark.paths.forEachIndexed { i, path ->
            val away = (QeftoMark.centroids[i] - Offset(50f, 50f))
            val out = away * ((1f - p) * 1.6f + gap / 50f)
            withTransform({
                translate(origin.x + out.x * unit, origin.y + out.y * unit)
                rotate(-90f * (1f - p), pivot = Offset(glyphSide / 2, glyphSide / 2))
                scale(unit, unit, pivot = Offset.Zero)
            }) { drawPath(path, if (p > 0.05f) glyph else tile, alpha = p.coerceIn(0f, 1f)) }
        }
    }
}

/** 0 → 1 → 0 as [turn] goes 0…1, at rest at both ends, so a loop of it has no seam. */
internal fun breath(turn: Float): Float = (1f - cos(turn * 2 * PI).toFloat()) / 2f

/** A big icon with three smaller ones circling it. */
@Composable
private fun OrbitArt(@DrawableRes center: Int, @DrawableRes around: List<Int>, active: Float) {
    val reduced = rememberReducedMotion()
    val turn by rememberInfiniteTransition(label = "Orbit").animateFloat(0f, 1f,
        infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "Turn")
    val ring = QeftoColors.Line
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val radius = maxWidth * 0.38f
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(ring, radius = radius.toPx(), style = Stroke(1.5.dp.toPx()))
            drawCircle(ring, radius = radius.toPx() * 0.62f, style = Stroke(1.dp.toPx()))
        }
        // The calmer night (N-362): the centre piece is the main fill.
        Box(Modifier.size(92.dp).clip(RoundedCornerShape(28.dp)).background(QeftoColors.PrimaryFill), contentAlignment = Alignment.Center) {
            QeftoIcon(center, null, size = 42.dp, tint = QeftoColors.OnPrimaryFill)
        }
        around.forEachIndexed { i, icon ->
            Box(Modifier.size(54.dp).graphicsLayer {
                val angle = 2 * PI * (i / around.size.toDouble() + if (reduced) 0.0 else turn.toDouble()) - PI / 2
                translationX = (cos(angle) * radius.toPx()).toFloat()
                translationY = (sin(angle) * radius.toPx()).toFloat()
                val s = 0.6f + 0.4f * active; scaleX = s; scaleY = s
            }.clip(CircleShape).background(QeftoColors.Surface), contentAlignment = Alignment.Center) {
                QeftoIcon(icon, null, size = 24.dp, tint = QeftoColors.White)
            }
        }
    }
}

/** A phone sending out rings to the devices around it. */
@Composable
private fun PulseArt(@DrawableRes center: Int, @DrawableRes around: List<Int>, active: Float) {
    val reduced = rememberReducedMotion()
    val pulse by rememberInfiniteTransition(label = "Pulse").animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "Ring")
    val ink = QeftoColors.White
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val reach = maxWidth * 0.4f
        Canvas(Modifier.fillMaxSize()) {
            repeat(3) { k ->
                val t = if (reduced) k / 3f else (pulse + k / 3f) % 1f
                drawCircle(ink, radius = 46.dp.toPx() + t * (reach.toPx() - 46.dp.toPx()), alpha = (1f - t) * 0.25f, style = Stroke(2.dp.toPx()))
            }
        }
        // The calmer night (N-362): the centre piece is the main fill.
        Box(Modifier.size(92.dp).clip(RoundedCornerShape(28.dp)).background(QeftoColors.PrimaryFill), contentAlignment = Alignment.Center) {
            QeftoIcon(center, null, size = 42.dp, tint = QeftoColors.OnPrimaryFill)
        }
        around.forEachIndexed { i, icon ->
            val angle = 2 * PI * i / around.size + PI / 6
            Box(Modifier.size(52.dp).graphicsLayer {
                translationX = (cos(angle) * reach.toPx()).toFloat(); translationY = (sin(angle) * reach.toPx()).toFloat()
                alpha = 0.4f + 0.6f * active
            }.clip(CircleShape).background(QeftoColors.Surface), contentAlignment = Alignment.Center) {
                QeftoIcon(icon, null, size = 24.dp, tint = QeftoColors.White)
            }
        }
    }
}

/**
 * File tiles that shuffle into order, like sorting. 374: from one jumble into order, from there into another jumble and
 * into order again ([gridSpot]), always on; it played the one shuffle forwards and then backwards.
 */
@Composable
private fun GridArt(active: Float) {
    val reduced = rememberReducedMotion()
    val sort by rememberInfiniteTransition(label = "Sort").animateFloat(0f, 4f,
        infiniteRepeatable(tween(10_400, easing = LinearEasing)), label = "Sort")
    val icons = listOf(R.drawable.ic_image, R.drawable.ic_video, R.drawable.ic_music, R.drawable.ic_doc, R.drawable.ic_archive, R.drawable.ic_apps,
        R.drawable.ic_star, R.drawable.ic_duplicate, R.drawable.ic_folder)
    Box(Modifier.size(228.dp)) {
        icons.forEachIndexed { i, icon ->
            Box(Modifier.size(64.dp).graphicsLayer {
                val cell = 82.dp.toPx()
                // Coming in with its page ([active]) from the first jumble.
                val spot = gridSpot(i, if (reduced) 1f else sort)
                val first = gridSpot(i, 0f)
                val t = if (reduced) 1f else active
                translationX = (first.x + (spot.x - first.x) * t) * cell; translationY = (first.y + (spot.y - first.y) * t) * cell
                rotationZ = first.tilt + (spot.tilt - first.tilt) * t
            }.clip(RoundedCornerShape(20.dp)).background(if (i == 6) QeftoColors.Accent else QeftoColors.Surface), contentAlignment = Alignment.Center) {
                QeftoIcon(icon, null, size = 26.dp, tint = if (i == 6) QeftoColors.OnAccent else QeftoColors.White)
            }
        }
    }
}

/** Where a tile of the sorting grid is: its column and row (between two while it moves) and how far it leans. */
internal class GridSpot(val x: Float, val y: Float, val tilt: Float)

private val JUMBLES = listOf(listOf(4, 0, 7, 2, 8, 5, 1, 6, 3), listOf(2, 6, 1, 8, 0, 3, 7, 4, 5))

/** Tile [i] as [sort] runs 0…4 without end: a jumble, in order, another jumble, in order. It rests a moment at each. */
internal fun gridSpot(i: Int, sort: Float): GridSpot {
    fun cell(stage: Int) = if (stage % 2 == 1) i else JUMBLES[stage / 2 % 2][i]
    fun lean(stage: Int) = if (stage % 2 == 1) 0f else if (i % 2 == 0) 8f else -8f
    val at = sort.mod(4f)
    val stage = at.toInt()
    val along = ((at - stage - 0.25f) / 0.75f).coerceIn(0f, 1f)
    val t = (1f - cos(along * PI).toFloat()) / 2f
    val from = cell(stage); val to = cell(stage + 1)
    return GridSpot((from % 3) * (1 - t) + (to % 3) * t, (from / 3) * (1 - t) + (to / 3) * t, lean(stage) * (1 - t) + lean(stage + 1) * t)
}
