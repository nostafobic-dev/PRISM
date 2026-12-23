package dev.nostafobic.qefto.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 2.1.0 (373; the owner: "the change folder option doesn't have any animation … check if anything else is also lacking
 * proper animation"; pick A): one view of a card or a pop-up takes another's place. It slides in from the side it comes
 * from ([forward], from one to the other), as the cloud's sign-in steps do, or fades in place where there's no direction
 * (null); what's below glides along with the height. [key]: what makes a view another one; the same view changes in
 * place. At once with reduced motion.
 */
@Composable
fun <S> ViewSwitch(
    target: S,
    modifier: Modifier = Modifier,
    label: String = "View",
    key: (S) -> Any? = { it },
    alignment: Alignment = Alignment.TopStart,
    forward: ((from: S, to: S) -> Boolean)? = null,
    /**
     * 374: it's the last thing in a pop-up and may be many screens long (Change folder's folders): it takes its new height at
     * once, and the pop-up glides to what it shows of it ([glidingHeight]).
     */
    last: Boolean = false,
    content: @Composable (S) -> Unit,
) {
    val reduced = rememberReducedMotion()
    val fading = heightSpring()
    val sliding = heightSpring(SLIDE_STIFFNESS)
    AnimatedContent(target, modifier, contentKey = key, contentAlignment = alignment, label = label, transitionSpec = {
        when {
            reduced -> EnterTransition.None togetherWith ExitTransition.None using SizeTransform(clip = false) { _, _ -> snap() }
            forward == null -> fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)) using
                SizeTransform(clip = false) { _, _ -> if (last) snap() else fading }
            else -> {
                val on = forward(initialState, targetState)
                (slideInHorizontally(spring(dampingRatio = 1f, stiffness = 380f)) { if (on) it / 3 else -it / 3 } + fadeIn(tween(220, delayMillis = 40))) togetherWith
                    (slideOutHorizontally(tween(200)) { if (on) -it / 4 else it / 4 } + fadeOut(tween(140))) using
                    SizeTransform(clip = false) { _, _ -> if (last) snap() else sliding }
            }
        }
    }) { content(it) }
}

/** How stiff the height's spring is while a view slides in. */
private const val SLIDE_STIFFNESS = 420f

/** Nothing is drawn above or below this; [side] past its sides still is (a view on its way in or out of a pop-up). */
internal fun Modifier.clipHeight(side: Dp): Modifier = drawWithContent {
    clipRect(-side.toPx(), 0f, size.width + side.toPx(), size.height) { this@drawWithContent.drawContent() }
}

/**
 * 373: an error or a warning that comes and goes under [above] ([Unfold]): it unfolds with its gap, so what's below no
 * longer jumps by a line in one frame. One that's there as the page opens just stands there.
 */
@Composable
fun NoteUnder(text: String, tone: StatusTone = StatusTone.Error, gap: Dp = QeftoSpace.m, above: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth()) {
        above()
        NoteFold(text, tone, gap)
    }

/** The line of [NoteUnder] alone, for a column with no gaps of its own. */
@Composable
internal fun ColumnScope.NoteFold(text: String, tone: StatusTone = StatusTone.Error, gap: Dp = QeftoSpace.m) {
    val said = rememberLast(text.takeIf { it.isNotBlank() })
    Unfolding(text.isNotBlank(), gap) { StatusNote(said.orEmpty(), tone) }
}

/** The last [now] that wasn't null: what a part still shows while it folds away (373). */
@Composable
internal fun <T : Any> rememberLast(now: T?): T? {
    val last = remember { arrayOf<Any?>(null) }
    if (now != null) last[0] = now
    @Suppress("UNCHECKED_CAST")
    return now ?: last[0] as T?
}

/**
 * N-367: two controls side by side, the second giving way as [away] goes from 0 to 1: it fades while the first one grows
 * over its place. [stacks]: where their words don't fit side by side (a small phone, larger text) they stand one under
 * the other, so neither loses its icon. [away] is read while laying out and drawing only. 373: from the hub's join form,
 * for Download's Bitrate too.
 */
@Composable
internal fun GivingWay(away: () -> Float, gap: Dp = QeftoSpace.s, stacks: Boolean = true, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { ways, c ->
        val first = ways[0]
        val second = ways.getOrNull(1)
        val t = if (second == null) 1f else away().coerceIn(0f, 1f)
        val between = gap.roundToPx()
        val width = c.maxWidth
        val half = (width - between) / 2
        val stacked = stacks && second != null && maxOf(first.maxIntrinsicWidth(c.maxHeight), second.maxIntrinsicWidth(c.maxHeight)) > half
        fun wide(w: Int) = Constraints(minWidth = w, maxWidth = w)
        val a = first.measure(wide(if (stacked) width else (half + (width - half) * t).toInt()))
        // Always measured while it's here: its width was asked for above, and one asked but never measured keeps asking the
        // row to measure again, for ever.
        val b = second?.measure(wide(if (stacked) width else half))
        val under = if (stacked && b != null) (b.height * (1f - t)).toInt() else 0
        layout(width, a.height + under) {
            // The first one last, so it takes the taps where it has grown over the other.
            b?.placeWithLayer(if (stacked) 0 else width - half, if (stacked) a.height else 0) { alpha = (1f - away() * 2f).coerceIn(0f, 1f) }
            a.place(0, 0)
        }
    }
}

/** 373: [first] with [second] beside it while [both]; without, [second] gives way and [first] takes the whole row ([GivingWay]). */
@Composable
fun PairOrOne(both: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    val away = animateFloatAsState(if (both) 0f else 1f, if (rememberReducedMotion()) snap() else spring(dampingRatio = 1f, stiffness = UNFOLD_STIFFNESS), label = "Pair")
    // Gone once it has faded, for TalkBack too.
    val gone by remember { derivedStateOf { away.value >= 1f } }
    GivingWay({ away.value }, gap = QeftoSpace.m, stacks = false) { first(); if (!gone) second() }
}

/** One of [ComingRows]' rows: what it shows (as it last was once it's gone) and whether it's here. */
private class ComingRow<T>(val key: Any, value: T, there: Boolean) {
    var value by mutableStateOf(value)
    val here = MutableTransitionState(there)
}

/** [shown] with [rows] as they are now: new ones in their place, and those gone still after the row they stood under. */
private fun <T> merged(shown: List<ComingRow<T>>, rows: List<T>, key: (T) -> Any, there: Boolean): List<ComingRow<T>> {
    val old = shown.associateBy { it.key }
    val next = rows.mapTo(ArrayList(rows.size)) { row -> old[key(row)]?.also { if (it.value != row) it.value = row } ?: ComingRow(key(row), row, there) }
    val now = next.mapTo(HashSet(next.size)) { it.key }
    var after = 0
    for (row in shown) {
        if (row.key in now) { after = next.indexOf(row) + 1; continue }
        // Folded away: nothing of it is left to show.
        if (row.here.isIdle && !row.here.currentState) continue
        next.add(after++, row)
    }
    next.forEach { it.here.targetState = it.key in now }
    return next
}

/**
 * 376: a few rows that come and go while they're looked at (the hub's devices, a broadcast's viewers, shared texts). A new
 * one unfolds in its place and one that leaves folds away, with the line between them; they used to pop in and out, since
 * [entrance] is for a page that has just opened. Those there from the start stand there. [gap] is between two rows, on
 * both sides of the line when they're [divided]; [empty] stands in while there are none.
 */
@Composable
fun <T> ComingRows(rows: List<T>, key: (T) -> Any, gap: Dp = QeftoSpace.m, divided: Boolean = true, empty: (@Composable () -> Unit)? = null,
    row: @Composable (T) -> Unit) {
    val shown = remember { arrayOf<List<ComingRow<T>>?>(null) }
    val all = merged(shown[0].orEmpty(), rows, key, there = shown[0] == null)
    shown[0] = all
    val now = rows.mapTo(HashSet(rows.size)) { key(it) }
    val first = all.firstOrNull { it.key in now }
    val reduced = rememberReducedMotion()
    val unfold = heightSpring()
    Column(Modifier.fillMaxWidth()) {
        if (empty != null) Unfolding(rows.isEmpty(), gap = 0.dp) { empty() }
        var under = false
        all.forEach { one ->
            // The first row has no gap above it, and gets none while the ones before it leave.
            val apart = under && one !== first
            if (one.key in now) under = true
            key(one.key) {
                AnimatedVisibility(one.here, label = "Row",
                    enter = if (reduced) EnterTransition.None else expandVertically(unfold, expandFrom = Alignment.Top) + fadeIn(tween(220, delayMillis = 40)),
                    exit = if (reduced) ExitTransition.None else shrinkVertically(unfold, shrinkTowards = Alignment.Top) + fadeOut(tween(120))) {
                    Column(Modifier.fillMaxWidth()) {
                        Unfolding(apart, gap = 0.dp) {
                            if (divided) Box(Modifier.padding(vertical = gap)) { GlassDivider() } else Spacer(Modifier.height(gap))
                        }
                        row(one.value)
                    }
                }
            }
        }
    }
}
