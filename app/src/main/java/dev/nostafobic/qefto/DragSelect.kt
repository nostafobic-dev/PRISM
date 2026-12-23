package dev.nostafobic.qefto

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.toSize
import dev.nostafobic.qefto.design.QeftoHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/*
 * rc35 (owner: "Move finger to select. Many apps like my stock gallery, google photos have this feature… with a
 * seamless scrolling animation and with an optimal sensitivity"; N-309). Google Photos' way, in every list or grid that
 * selects (Files, Cloud, Media Library: photos, video cards, series, file and folder rows):
 * - Hold an item: it's picked (or unpicked) and selecting starts, as before. Keep the finger down and move it: every
 *   item between that one and the finger is picked too, in reading order; moving back unpicks what's no longer
 *   between (what was picked before the hold stays as it was).
 * - While selecting, a drag that starts on an item and goes sideways first sweeps at once, without the hold (up or
 *   down still scrolls).
 * - Near the top or bottom of the list the page scrolls by itself, gently at the zone's inner edge, faster the deeper
 *   the finger goes (over the bars fastest) and the longer it stays ([edgeSpeed]), frame by frame.
 * A tick for each change, at most one per [TICK_MS].
 */

/** One item a sweep can pick: its key on screen and the selection keys it stands for (a series card: all its videos). */
internal class SweepEntry(val key: String, val ids: List<String>)

/** How deep into the edge zone a finger at [y] is (px; the list shows content from [top] to [bottom]): − top, + bottom, 0 none. */
internal fun edgeDepth(y: Float, top: Float, bottom: Float, zone: Float): Float = when {
    zone <= 0f || bottom - top < zone * 2f -> 0f
    y < top + zone -> -((top + zone - y) / zone).coerceAtMost(EDGE_DEPTH_MAX)
    y > bottom - zone -> ((y - (bottom - zone)) / zone).coerceAtMost(EDGE_DEPTH_MAX)
    else -> 0f
}

/**
 * How fast the page scrolls by itself (dp a second) with the finger [depth] into the edge zone (0…[EDGE_DEPTH_MAX]:
 * 1 at the list's edge, more over the bars) after [heldMs] there: slow at first for picking a row or two, quicker
 * deeper in (squared, so the first part of the zone is fine control), and up to [EDGE_RAMP] times quicker after
 * [EDGE_RAMP_MS] held.
 */
internal fun edgeSpeed(depth: Float, heldMs: Long): Float {
    if (depth <= 0f) return 0f
    val inZone = depth.coerceAtMost(1f)
    val base = EDGE_SPEED_MIN + (EDGE_SPEED_MAX - EDGE_SPEED_MIN) * inZone * inZone
    val beyond = 1f + EDGE_BEYOND * (depth - 1f).coerceIn(0f, EDGE_DEPTH_MAX - 1f)
    val ramp = 1f + (EDGE_RAMP - 1f) * (heldMs.toFloat() / EDGE_RAMP_MS).coerceIn(0f, 1f)
    return base * beyond * ramp
}

/**
 * 374: this selection to look things up in. A list is searched from one end to the other, so with all of 10,000 files picked,
 * finding the picked ones took a quarter of a second on a desktop, on every change; a set answers at once. Made once per
 * change of the selection (what [SnapshotStateList.toList] hands out is the same list until then).
 */
internal fun SnapshotStateList<String>.asSet(): Set<String> {
    val now = toList()
    PickedSet.last.let { if (it.first === now) return it.second }
    return now.toHashSet().also { PickedSet.last = now to it }
}

private object PickedSet { @Volatile var last: Pair<List<String>, Set<String>> = emptyList<String>() to emptySet() }

/** The selection after sweeping [entries] from [anchor] to [to] (indexes), starting from [before]: picking or unpicking. */
internal fun swept(before: Set<String>, entries: List<SweepEntry>, anchor: Int, to: Int, adding: Boolean): Set<String> {
    if (anchor !in entries.indices || to !in entries.indices) return before
    val range = HashSet<String>()
    for (i in minOf(anchor, to)..maxOf(anchor, to)) range.addAll(entries[i].ids)
    return if (adding) before + range else before - range
}

internal const val EDGE_ZONE_DP = 72f
internal const val EDGE_DEPTH_MAX = 2f
internal const val EDGE_SPEED_MIN = 140f
internal const val EDGE_SPEED_MAX = 1_150f
internal const val EDGE_BEYOND = 0.5f
internal const val EDGE_RAMP = 1.6f
internal const val EDGE_RAMP_MS = 1_600f
internal const val TICK_MS = 45L

/**
 * A page's drag selection (see the top of this file): [selected] and [selecting] are the page's own; [entries] lists
 * what can be picked, in reading order. Items say where they are with [dragSelectable]; the list or grid carries
 * [dragSelect].
 */
internal class DragSelect(val scope: CoroutineScope, val selected: SnapshotStateList<String>) {
    var selecting: () -> Boolean = { false }
    var entries: () -> List<SweepEntry> = { emptyList() }
    internal var view: android.view.View? = null
    /** Where each item showing is, in root pixels. */
    private val places = HashMap<String, Rect>()
    internal var origin = Offset.Zero
    private var sweep: List<SweepEntry> = emptyList()
    private var index: Map<String, Int> = emptyMap()
    private var before: Set<String> = emptySet()
    private var anchor = -1
    private var last = -1
    private var adding = true
    private var ticked = 0L
    val sweeping get() = anchor >= 0

    fun place(key: String, at: Rect) { places[key] = at }
    fun forget(key: String, at: Rect?) { if (at == null || places[key] == at) places.remove(key) }

    /** The item under [local] (the list's own pixels), if one is showing there. */
    fun keyAt(local: Offset): String? {
        val at = local + origin
        for ((key, rect) in places) if (rect.contains(at)) return key
        return null
    }

    /** Reads the page's items once, as a finger comes down (their order and what each stands for). */
    fun prepare() {
        sweep = entries()
        index = HashMap<String, Int>(sweep.size * 2).also { m -> sweep.forEachIndexed { i, e -> m[e.key] = i } }
    }

    private fun idsOf(key: String): List<String>? = index[key]?.let { sweep[it].ids }
    fun pickable(key: String) = !idsOf(key).isNullOrEmpty()

    /** Whether every selection key of item [key] is picked. */
    fun isPicked(key: String): Boolean = idsOf(key)?.let { ids -> ids.isNotEmpty() && ids.all { it in selected.asSet() } } ?: false

    /** Starts sweeping from item [key] (after [prepare]), picking or unpicking. */
    fun begin(key: String, adding: Boolean) {
        anchor = index[key] ?: -1
        if (anchor < 0) return
        this.adding = adding
        before = selected.toSet()
        last = -1
        reach(anchor)
    }

    /** The finger is over [local]: picks (or unpicks) everything from the held item to the one there. */
    fun sweepTo(local: Offset) {
        if (anchor < 0) return
        val key = keyAt(local) ?: return
        reach(index[key] ?: return)
    }

    private fun reach(to: Int) {
        if (to == last) return
        last = to
        val next = swept(before, sweep, anchor, to, adding)
        val now = selected.toHashSet()
        if (next == now) return
        selected.removeAll { it !in next }
        // Whatever comes back or is new was in the swept range, so it's among the items: added in their order.
        sweep.forEach { e -> e.ids.forEach { id -> if (id in next && now.add(id)) selected.add(id) } }
        val t = android.os.SystemClock.uptimeMillis()
        if (t - ticked >= TICK_MS) { ticked = t; view?.let { QeftoHaptics.tick(it) } }
        // 2.0.1 part 5: the drag-select tip is for those who haven't swept yet.
        if (!swept) { swept = true; view?.context?.let { Tips.used(it, "dragSelect") } }
    }
    private var swept = false

    fun end() { anchor = -1; last = -1; sweep = emptyList(); index = emptyMap(); before = emptySet() }
}

/** A page's [DragSelect] over its [selected] list; [selecting] and [entries] are read fresh at each gesture. */
@Composable
internal fun rememberDragSelect(selected: SnapshotStateList<String>, selecting: () -> Boolean, entries: () -> List<SweepEntry>): DragSelect {
    val scope = rememberCoroutineScope()
    val drag = remember(selected) { DragSelect(scope, selected) }
    val latestSelecting by rememberUpdatedState(selecting)
    val latestEntries by rememberUpdatedState(entries)
    drag.selecting = { latestSelecting() }
    drag.entries = { latestEntries() }
    drag.view = LocalView.current
    return drag
}

/** Item [key] of [drag]'s page: tells it where the item is while it shows (a card, a row). */
internal fun Modifier.dragSelectable(drag: DragSelect?, key: String): Modifier =
    if (drag == null) this else this.then(DragSelectableElement(drag, key))

private data class DragSelectableElement(val drag: DragSelect, val key: String) : ModifierNodeElement<DragSelectableNode>() {
    override fun create() = DragSelectableNode(drag, key)
    override fun update(node: DragSelectableNode) {
        if (node.drag !== drag || node.key != key) { node.drag.forget(node.key, node.at); node.at = null }
        node.drag = drag; node.key = key
    }
}

private class DragSelectableNode(var drag: DragSelect, var key: String) : Modifier.Node(), GlobalPositionAwareModifierNode {
    var at: Rect? = null
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        val rect = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
        at = rect
        drag.place(key, rect)
    }
    override fun onDetach() { drag.forget(key, at); at = null }
}

/** The drag selection over a lazy list ([state] scrolls it by itself near the edges). */
internal fun Modifier.dragSelect(drag: DragSelect, state: LazyListState): Modifier =
    dragSelectLayer(drag, state) { state.layoutInfo.beforeContentPadding.toFloat() to state.layoutInfo.afterContentPadding.toFloat() }

/** The drag selection over a lazy grid. */
internal fun Modifier.dragSelect(drag: DragSelect, state: LazyGridState): Modifier =
    dragSelectLayer(drag, state) { state.layoutInfo.beforeContentPadding.toFloat() to state.layoutInfo.afterContentPadding.toFloat() }

private fun Modifier.dragSelectLayer(drag: DragSelect, scroll: ScrollableState, padding: () -> Pair<Float, Float>): Modifier =
    this.onGloballyPositioned { drag.origin = it.positionInRoot() }.pointerInput(drag, scroll) {
        awaitEachGesture {
            // Everything is watched on the way in (Initial), before the items and the list itself see it, so a sweep can
            // keep the list from scrolling and the item from clicking; nothing is taken until a sweep starts.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val key = drag.keyAt(down.position) ?: return@awaitEachGesture
            drag.prepare()
            if (!drag.pickable(key)) { drag.end(); return@awaitEachGesture }
            val wasSelecting = drag.selecting()
            val wasPicked = drag.isPicked(key)
            var at = down.position
            // Waiting for the hold (the item's own long press, which picks it and starts selecting: seen as that change)
            // or, while selecting, a sideways move.
            var adding: Boolean? = null
            while (adding == null) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (event.changes.size > 1 || change == null || !change.pressed) { drag.end(); return@awaitEachGesture }
                at = change.position
                if (drag.selecting() && (!wasSelecting || drag.isPicked(key) != wasPicked)) { adding = drag.isPicked(key); break }
                val moved = change.position - down.position
                if (moved.getDistance() > viewConfiguration.touchSlop) {
                    if (wasSelecting && abs(moved.x) > abs(moved.y)) { change.consume(); adding = !wasPicked }
                    else { drag.end(); return@awaitEachGesture }
                }
            }
            drag.begin(key, adding ?: return@awaitEachGesture)
            if (!drag.sweeping) { drag.end(); return@awaitEachGesture }
            drag.sweepTo(at)
            sweepWithFinger(drag, down.id, scroll, padding, at) { at = it }
        }
    }

/**
 * Follows the finger [id] until it lifts, sweeping to each item it passes, while the page scrolls by itself near the
 * top and bottom of the list ([padding]: the list's own top and bottom room, under the bars).
 */
internal suspend fun AwaitPointerEventScope.sweepWithFinger(drag: DragSelect, id: PointerId, scroll: ScrollableState,
    padding: () -> Pair<Float, Float>, start: Offset, moved: (Offset) -> Unit) {
    val edges = EdgeScroller(drag.scope, scroll, padding, size.height.toFloat(), EDGE_ZONE_DP * density, density)
    try {
        edges.follow(start) { drag.sweepTo(it) }
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == id } ?: break
            change.consume()
            if (!change.pressed) break
            moved(change.position)
            drag.sweepTo(change.position)
            edges.follow(change.position) { drag.sweepTo(it) }
        }
    } finally {
        edges.stop()
        drag.end()
    }
}

/**
 * Scrolls [scroll] by itself, frame by frame, while the finger is in the top or bottom edge zone ([edgeDepth],
 * [edgeSpeed]) and the list can still move that way; it asks for no frames otherwise. [follow] with each finger move.
 */
internal class EdgeScroller(private val scope: CoroutineScope, private val scroll: ScrollableState, private val padding: () -> Pair<Float, Float>,
    private val height: Float, private val zone: Float, private val density: Float) {
    private var pointer = Offset.Zero
    private var job: Job? = null

    private fun depth(): Float { val (top, bottom) = padding(); return edgeDepth(pointer.y, top, height - bottom, zone) }

    /** The finger is at [at]; [passed] is called after each step with the finger's place, for the sweep. */
    fun follow(at: Offset, passed: (Offset) -> Unit) {
        pointer = at
        if (job?.isActive == true || depth() == 0f) return
        job = scope.launch {
            var last = 0L
            var since = 0L
            val direction = sign(depth())
            scroll.scroll(MutatePriority.UserInput) {
                while (true) {
                    val d = depth()
                    if (d == 0f || sign(d) != direction) break
                    val now = withFrameNanos { it }
                    if (since == 0L) since = now
                    val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                    last = now
                    val want = direction * edgeSpeed(abs(d), (now - since) / 1_000_000L) * density * dt
                    val went = scrollBy(want)
                    if (want != 0f && went == 0f) break
                    if (went != 0f) passed(pointer)
                }
            }
        }
    }

    fun stop() { job?.cancel(); job = null }
}
