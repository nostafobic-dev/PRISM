package dev.nostafobic.qefto.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * rc16 (owner, with an example picture of a "You" screen: "I like the way it is organised. Each separate section. Can you
 * implement all over the app (where it's suitable, or similar pop up windows)"): a section of a page or pop-up is its
 * own card, opened by a header with an icon, its title and a line saying what it holds, and at its end what's chosen
 * (or a chevron when the header opens something). Inside, parts of the section open with a [SectionLabel] (a small
 * icon, its name, the choice) and are parted by a hairline ([GlassDivider]).
 *
 * The picture's mistakes, left out (N-282): its storage bar out of a made-up 50 GB (QEFTO Cloud has no quota), an online
 * dot beside a "connected" chip that says the same, a check badge cut off by its card's corner, "Current selection"
 * beside a "Selected" chip, a "Restore defaults" that doesn't say what it restores, chevrons on rows that open nothing,
 * a floating "Manage …" caption that looks like a link and isn't one, and its subtitle written for a designer
 * ("miniature theme previews").
 */

/**
 * One section as its own card ([sectionSurface]): the header, then [content] spaced by [spacing]. [icon] leads the
 * header (decorative: the title says it), [value] stands at its end, and [onClick] makes the whole header a row you
 * tap, ending in a chevron, e.g. to open a page. [picture] takes the icon's place with a picture in its own colours
 * (2.1.0 rc3 list, item 1: the owner's logo on About's first card), as tall as the title and its detail together.
 */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    @DrawableRes icon: Int? = null,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    spacing: androidx.compose.ui.unit.Dp = QeftoSpace.m,
    @DrawableRes picture: Int? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = sectionShape()
    Column(
        modifier.then(if (LocalInSheet.current) Modifier else Modifier.entrance()).fillMaxWidth().sectionSurface(shape).padding(QeftoSpace.l),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        SectionHeader(title, detail, icon, value, onClick, picture)
        content()
    }
}

/** [SectionCard]'s header on its own, for a card whose top is laid out by the caller. */
@Composable
fun SectionHeader(title: String, detail: String? = null, @DrawableRes icon: Int? = null, value: String? = null, onClick: (() -> Unit)? = null,
                  @DrawableRes picture: Int? = null) {
    // N-360 (the owner: You › About's icon "left side of its head it cut"): no clip round the row. QeftoRadius.control
    // is 999 dp, so this shape is a pill as tall as the row, and on a row with two lines its round end cut the top left
    // off the icon. The press tint and ripple already stay inside the shape (buttonFeedback), so nothing else changes.
    val tap = if (onClick == null) Modifier else Modifier
        .qeftoClickable(label = title, shape = RoundedCornerShape(QeftoRadius.control / 4), onClick = onClick)
    Row(
        Modifier.fillMaxWidth().then(tap).heightIn(min = if (onClick != null) MinTouch else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The icon stands beside the title, not halfway down a long detail.
        if (icon != null) QeftoIcon(icon, null, Modifier.align(if (detail.isNullOrBlank()) Alignment.CenterVertically else Alignment.Top).padding(top = QeftoSpace.xxs),
            size = SECTION_ICON, tint = QeftoColors.White)
        // Untinted and uncut: drawn whole in its square, beside both lines.
        if (picture != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(picture), null, Modifier.size(SECTION_PICTURE))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(title, style = Qefto.type.headline, modifier = Modifier.semantics { heading() })
            if (!detail.isNullOrBlank()) QeftoText(detail, style = Qefto.type.callout, color = QeftoColors.Muted)
        }
        // rc31 (owner: a long audio track's name turned "Audio" into a column of letters): the value takes at most
        // [VALUE_SHARE] of the row and ends in "…", so the title always keeps its line.
        if (value != null) QeftoText(value, Modifier.atMostShare(VALUE_SHARE), style = Qefto.type.label, color = QeftoColors.Muted, maxLines = 1)
        if (onClick != null) QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
    }
}

/**
 * A part of a section: a small [icon], its [text], and at its end [value] (what's chosen there, crossfading when it
 * changes). Read out as one heading, "Day theme, Linen".
 *
 * 2.1.0 (371; the owner: the value starts in the wrong place, then moves): the old and the new value are lined up at the
 * row's end, where they stand. They were lined up at the start of the wider one, so a shorter one jumped at the end.
 */
@Composable
fun SectionLabel(text: String, value: String? = null, @DrawableRes icon: Int? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) QeftoIcon(icon, null, size = 18.dp, tint = QeftoColors.Muted)
        QeftoText(text, style = Qefto.type.label, color = QeftoColors.Silver, modifier = Modifier.weight(1f))
        if (value != null) AnimatedContent(value, Modifier.atMostShare(VALUE_SHARE), contentAlignment = Alignment.CenterEnd, transitionSpec = {
            fadeIn(tween(220)) togetherWith fadeOut(tween(220)) using SizeTransform(clip = false) { _, _ -> snap() }
        }, label = "$text choice") { QeftoText(it, style = Qefto.type.label, maxLines = 1) }
    }
}

/**
 * 2.1.0 (371; the owner: the page and the pop-up jump as an option brings more with it): [content] unfolds under [above]
 * and folds away again, and what's below it (or a pop-up's top) moves with it. The gap between them comes and goes with
 * it, so nothing jumps by that either. The parts of [content] are [gap] apart too. At once with reduced motion.
 */
@Composable
fun Unfold(open: Boolean, gap: androidx.compose.ui.unit.Dp = QeftoSpace.m, above: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        above?.invoke()
        Unfolding(open, gap, content)
    }
}

/** [Unfold]'s moving part alone, for a column of its own with no gaps in it (373). */
@Composable
internal fun ColumnScope.Unfolding(open: Boolean, gap: androidx.compose.ui.unit.Dp = QeftoSpace.m, content: @Composable ColumnScope.() -> Unit) {
    val reduced = rememberReducedMotion()
    // 374: content longer than the screen unfolds at the same pace as a line does.
    val unfold = heightSpring()
    AnimatedVisibility(open, label = "Unfold",
        enter = if (reduced) EnterTransition.None else expandVertically(unfold, expandFrom = Alignment.Top) + fadeIn(tween(220, delayMillis = 60)),
        exit = if (reduced) ExitTransition.None else shrinkVertically(unfold, shrinkTowards = Alignment.Top) + fadeOut(tween(120))) {
        Column(Modifier.padding(top = gap), verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }
}

/** How stiff [Unfold]'s spring is: about a third of a second, as the hub's own card opens. */
internal const val UNFOLD_STIFFNESS = 380f

/** rc31: the most of a section row's width its [SectionHeader]/[SectionLabel] value may take; the title keeps the rest. */
internal const val VALUE_SHARE = 0.5f

/**
 * rc31: no wider than [share] of the width offered (a row offers its unweighted children what its fixed parts leave), so
 * a long one-line value is cut short with "…" instead of squeezing the weighted title beside it to a letter a line.
 */
internal fun Modifier.atMostShare(share: Float): Modifier = layout { measurable, constraints ->
    val cap = if (constraints.hasBoundedWidth) (constraints.maxWidth * share).roundToInt() else constraints.maxWidth
    val placeable = measurable.measure(constraints.copy(minWidth = minOf(constraints.minWidth, cap), maxWidth = cap))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/**
 * A section card's corners: on a page, a card's; on a pop-up, the pop-up's own less the gap round the cards, so the
 * corners run parallel to its edge.
 */
@Composable
fun sectionShape(): Shape = RoundedCornerShape(if (LocalInSheet.current) SHEET_RADIUS - SHEET_SECTIONED_SIDE else QeftoRadius.card)

/**
 * A section card's surface: on a page, QEFTO's card ([glass]); on a pop-up's glass ([LocalOnGlass]), where a card would
 * be see-through, a step lighter than the glass with a hairline edge, so sections stand apart over any blur.
 */
fun Modifier.sectionSurface(shape: Shape): Modifier = composed {
    if (!LocalOnGlass.current) return@composed this.glass(shape, Qefto.glass)
    val p = Qefto.palette
    this.clip(shape)
        .background(if (p.dark) Color.White.copy(alpha = SECTION_FILM_DARK) else Color.White.copy(alpha = SECTION_FILM_LIGHT), shape)
        .border(1.dp, if (p.dark) Color.White.copy(alpha = 0.1f) else p.ink.copy(alpha = 0.07f), shape)
}

/** rc16: a section header's icon, and how much lighter a section is than a pop-up's glass in dark and light themes. */
internal val SECTION_ICON = 22.dp
/** 2.1.0 rc3 list, item 1: a header's [SectionHeader] picture, about the height of a headline and a callout line. */
internal val SECTION_PICTURE = 44.dp
internal const val SECTION_FILM_DARK = 0.06f
internal const val SECTION_FILM_LIGHT = 0.5f
