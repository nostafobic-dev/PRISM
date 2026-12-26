package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.namedDayText
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs
import kotlinx.coroutines.launch
import java.util.Calendar

/** A photo or video in a [MediaGrid]: its key, when it was taken or saved, and how to get its picture. */
@Immutable
internal class GridTile(val key: String, val date: Long, val video: Boolean, val label: String, val badge: String = "",
    val cloud: Boolean = false, val picture: suspend () -> Bitmap?)

/** Day headers like Google Photos: Today, Yesterday, "Thu, Dec 4", and the year for older days. */
internal fun dayTitle(time: Long, now: Long = System.currentTimeMillis()): String {
    if (time <= 0) return tr("Undated")
    if (DateUtils.isToday(time)) return tr("Today")
    if (DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS)) return tr("Yesterday")
    val c = Calendar.getInstance().apply { timeInMillis = time }
    val n = Calendar.getInstance().apply { timeInMillis = now }
    return namedDayText(time, year = c.get(Calendar.YEAR) != n.get(Calendar.YEAR))
}

/** Goes to this day's first moment, and gives it. */
private fun Calendar.dayStart(): Long {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    return timeInMillis
}

/**
 * Tiles grouped by day (its first moment; -1 for undated), newest day first, keeping each day's order. N-366: a day is
 * looked up in the calendar once, not for every picture: the next pictures are mostly of the day before's.
 */
internal fun groupByDay(tiles: List<GridTile>): List<Pair<Long, List<GridTile>>> {
    val days = LinkedHashMap<Long, MutableList<GridTile>>()
    val calendar = Calendar.getInstance()
    var from = 0L; var until = 0L
    var day: MutableList<GridTile>? = null
    for (tile in tiles) {
        val time = tile.date
        if (time <= 0) { days.getOrPut(-1L) { ArrayList() } += tile; continue }
        val list = day?.takeIf { time in from until until } ?: run {
            calendar.timeInMillis = time
            from = calendar.dayStart()
            // Its midnight again after the step: where clocks change at midnight, that day starts at one.
            calendar.add(Calendar.DAY_OF_MONTH, 1)
            until = calendar.dayStart()
            days.getOrPut(from) { ArrayList() }.also { day = it }
        }
        list += tile
    }
    return days.toList().sortedByDescending { it.first }
}

/**
 * N-366 (the checkup's C3): a photo grid's pictures as it shows them: by day ([days]; one unnamed group where they
 * aren't) and in one row after another ([tiles]). Made once for a page's pictures and kept until they change
 * ([rememberMediaGroups]); the grid grouped them twice each time it was built again, for every picture picked or bar
 * that came and went.
 */
internal class MediaGroups private constructor(val tiles: List<GridTile>, val grouped: Boolean, val days: List<Pair<Long, List<GridTile>>>) {
    companion object {
        fun of(tiles: List<GridTile>, grouped: Boolean): MediaGroups {
            if (!grouped) return MediaGroups(tiles, false, listOf(-2L to tiles))
            val days = groupByDay(tiles)
            return MediaGroups(days.flatMap { it.second }, true, days)
        }
    }
}

/** The [MediaGroups] of the pictures [make] gives, made again only when one of [keys] changes. */
@Composable
internal fun rememberMediaGroups(vararg keys: Any?, grouped: Boolean, make: () -> List<GridTile>): MediaGroups =
    remember(*keys, grouped) { MediaGroups.of(make(), grouped) }

/**
 * What a [MediaGrid] needs to answer touch (beta25): the grid's state and place on screen, the tiles in order, and
 * the selection it shares with its page.
 */
internal class MediaGridTouch(val state: LazyGridState, val scope: CoroutineScope) {
    var origin by mutableStateOf(Offset.Zero)
    /**
     * The grid's start padding, in px ([rememberMediaGridTouch]). The owner after rc10: a picture closed into its tile
     * landed 16 dp to the left of it, because a tile's sideways offset counts from inside this padding (as its offset
     * down counts from below the top padding), not from the grid's edge as beta26 thought.
     */
    var start = 0f
    var tiles: List<GridTile> = emptyList()
    var pressed by mutableStateOf<String?>(null)
    var opened by mutableStateOf<String?>(null)

    /** Where tile [key] is on screen, if it's showing (for the viewer to grow out of it and back into it). */
    fun boundsOf(key: String): Rect? {
        val top = state.layoutInfo.beforeContentPadding
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return null
        val x = origin.x + start + item.offset.x
        val y = origin.y + item.offset.y + top
        return Rect(x, y, x + item.size.width, y + item.size.height)
    }

    /**
     * 2.0.1 part 5 (item 21): scrolls the grid until tile [key] is fully in view, so a picture swiped to in the viewer
     * has its spot to land in. Tiles out of view are reached through the nearest one showing; the grid's headers can
     * put that a row or two off, so it looks again (three times at most).
     */
    suspend fun reveal(key: String, nudge: Boolean = true) {
        val at = tiles.indexOfFirst { it.key == key }
        if (at < 0) return
        repeat(3) {
            val info = state.layoutInfo
            // Offsets count from below the top padding (the top bar's room), so in view is 0 down to the bottom padding.
            val top = 0
            val bottom = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
            val item = info.visibleItemsInfo.firstOrNull { it.key == key }
            if (item != null) {
                // The picture just opened grows out of its tile: the grid holds still under it unless it's out of view.
                if (!nudge) return
                val shift = when {
                    item.offset.y < top -> item.offset.y - top
                    item.offset.y + item.size.height > bottom -> item.offset.y + item.size.height - bottom
                    else -> 0
                }
                if (shift != 0) state.scrollBy(shift.toFloat())
                return
            }
            val order = tiles.withIndex().associate { it.value.key to it.index }
            val near = info.visibleItemsInfo.mapNotNull { v -> order[v.key]?.let { it to v.index } }.minByOrNull { abs(it.first - at) } ?: return
            state.scrollToItem((near.second + (at - near.first)).coerceAtLeast(0))
            // Into the middle of the screen rather than its top edge.
            state.scrollBy(-(bottom / 3f))
        }
    }

    /** The tile under [at] (grid coordinates), and its bounds on screen. */
    fun tileAt(at: Offset): Pair<GridTile, Rect>? {
        // beta26: item offsets are counted from below the grid's top padding, the finger from its top edge (beta25 picked
        // the tile one row below). After rc10: and from inside the side padding ([start]), so a tap on a tile's left
        // edge no longer takes the one before.
        val top = state.layoutInfo.beforeContentPadding
        val item = state.layoutInfo.visibleItemsInfo.firstOrNull { info ->
            val x = info.offset.x + start
            val y = info.offset.y + top
            at.x >= x && at.x < x + info.size.width && at.y >= y && at.y < y + info.size.height
        } ?: return null
        val tile = tiles.firstOrNull { it.key == item.key } ?: return null
        val x = origin.x + start + item.offset.x
        val y = origin.y + item.offset.y + top
        val bounds = Rect(x, y, x + item.size.width, y + item.size.height)
        return tile to bounds
    }
}

/**
 * A photo grid's [MediaGridTouch], told the grid's [padding]: by default the page's, which `QeftoLazyGridPage` puts
 * round its grid.
 */
@Composable
internal fun rememberMediaGridTouch(state: LazyGridState, scope: CoroutineScope,
    padding: PaddingValues = dev.nostafobic.qefto.ui.shell.LocalPagePadding.current): MediaGridTouch {
    val touch = remember(state) { MediaGridTouch(state, scope) }
    touch.start = with(LocalDensity.current) { padding.calculateStartPadding(LocalLayoutDirection.current).toPx() }
    return touch
}

/**
 * The touch layer for a photo grid, Google Photos style (beta25). A tap opens a tile (or picks it while selecting); a
 * hold starts selecting it, and keeps going: drag across tiles to pick (or unpick) every one between, with a tick per
 * change; near the top or bottom edge the grid scrolls by itself. Scrolling still works as usual.
 */
internal fun Modifier.mediaGridTouch(touch: MediaGridTouch, selected: SnapshotStateList<String>, selecting: () -> Boolean,
    startSelecting: () -> Unit, open: (GridTile, Rect) -> Unit, edge: Float, view: android.view.View): Modifier =
    this.onGloballyPositioned { touch.origin = it.positionInRoot() }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = touch.tileAt(down.position) ?: return@awaitEachGesture
            touch.pressed = start.first.key
            // rc35 (N-309): while selecting, a drag that goes sideways first sweeps at once (up or down still scrolls).
            val wasSelecting = selecting()
            var sideways = false
            // The finger lifted, moved off or was taken before the hold time: not a hold (null: held).
            val notHeld = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var over = false
                while (!over) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (event.changes.size > 1 || change == null || !change.pressed || change.isConsumed) over = true
                    else {
                        val moved = change.position - down.position
                        if (moved.getDistance() > viewConfiguration.touchSlop) {
                            if (wasSelecting && abs(moved.x) > abs(moved.y)) { change.consume(); sideways = true }
                            over = true
                        }
                    }
                }
                true
            }
            val long = notHeld == null
            touch.pressed = null
            if (!long && !sideways) {
                val last = currentEvent.changes.firstOrNull { it.id == down.id }
                val tapped = last != null && !last.pressed && !last.isConsumed && (last.position - down.position).getDistance() < viewConfiguration.touchSlop
                if (tapped) {
                    last!!.consume()
                    val key = start.first.key
                    if (selecting()) {
                        if (key in selected) { selected.remove(key); QeftoHaptics.tick(view) } else { selected.add(key); QeftoHaptics.select(view) }
                    } else { QeftoHaptics.tap(view); touch.opened = key; open(start.first, start.second) }
                }
                return@awaitEachGesture
            }
            // Hold (or a sideways start): start selecting here, then drag to sweep a range.
            if (long) QeftoHaptics.longPress(view)
            if (!selecting()) startSelecting()
            val tiles = touch.tiles
            val first = tiles.indexOfFirst { it.key == start.first.key }
            val adding = start.first.key !in selected.asSet()
            val before = selected.toSet()
            var ticked = 0L
            fun sweep(to: Int) {
                if (first < 0 || to < 0) return
                val range = (minOf(first, to)..maxOf(first, to)).map { tiles[it].key }.toSet()
                val next = if (adding) before + range else before - range
                if (next.size != selected.size || next != selected.toSet()) {
                    selected.clear(); selected.addAll(tiles.map { it.key }.filter { it in next })
                    val t = android.os.SystemClock.uptimeMillis()
                    if (t - ticked >= TICK_MS) { ticked = t; QeftoHaptics.tick(view) }
                }
            }
            sweep(first)
            var pointer = currentEvent.changes.firstOrNull { it.id == down.id }?.position ?: down.position
            touch.tileAt(pointer)?.let { (tile, _) -> sweep(tiles.indexOfFirst { it.key == tile.key }) }
            // rc35: the page scrolls by itself near the list's top and bottom (under the bars), each frame, slow at the
            // zone's inner edge and quicker deeper in ([edgeSpeed]); [edge] is no longer used for it.
            val padding = { touch.state.layoutInfo.beforeContentPadding.toFloat() to touch.state.layoutInfo.afterContentPadding.toFloat() }
            val edges = EdgeScroller(touch.scope, touch.state, padding, size.height.toFloat(), EDGE_ZONE_DP * density, density)
            val follow = { at: Offset -> touch.tileAt(at)?.let { (tile, _) -> sweep(tiles.indexOfFirst { it.key == tile.key }) }; Unit }
            try {
                edges.follow(pointer, follow)
                while (true) {
                    // Taken on the way in, so the grid doesn't scroll under the sweep.
                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    pointer = change.position
                    follow(pointer)
                    edges.follow(pointer, follow)
                }
            } finally { edges.stop() }
        }
    }

/**
 * Photos and videos as rounded tiles in day groups (beta25, like Google Photos' comfortable view). While selecting,
 * every tile shows a circle at its top left; a picked tile shrinks a little inside a soft frame and its circle fills
 * with a tick, on a spring. In each day's header a circle picks the whole day. A tile just opened lands back with a
 * small settle when QEFTO returns.
 */
internal fun LazyGridScope.mediaTiles(pictures: MediaGroups, selecting: Boolean, selected: SnapshotStateList<String>, touch: MediaGridTouch,
    tap: (GridTile) -> Unit, hold: (GridTile) -> Unit) {
    touch.tiles = pictures.tiles
    pictures.days.forEach { (day, list) ->
        if (pictures.grouped) item(key = "day:$day", span = { GridItemSpan(maxLineSpan) }) {
            DayHeader(day, list, selecting, selected)
        }
        items(list, key = { it.key }) { tile ->
            // beta27: tiles slide into place, and out when they're deleted or moved.
            Box(Modifier.animateItem()) { MediaTile(tile, selecting, tile.key in selected.asSet(), touch, { tap(tile) }, { hold(tile) }) }
        }
    }
}

@Composable
private fun DayHeader(day: Long, list: List<GridTile>, selecting: Boolean, selected: SnapshotStateList<String>) {
    val view = LocalView.current
    val all = list.all { it.key in selected.asSet() }
    Row(Modifier.fillMaxWidth().padding(top = QeftoSpace.m, bottom = QeftoSpace.xs, start = QeftoSpace.xxs), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        if (selecting) Box(Modifier.size(22.dp).clip(CircleShape).background(if (all) QeftoColors.Accent else Color.Transparent)
            .border(1.5.dp, if (all) QeftoColors.Accent else QeftoColors.Muted, CircleShape)
            .semantics { contentDescription = if (all) tr("Unselect this day") else tr("Select this day") }
            .pointerInput(all) {
                awaitEachGesture {
                    awaitFirstDown()
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    up.consume()
                    if (all) selected.removeAll(list.map { it.key }.toSet()) else selected.addAll(list.map { it.key }.filter { it !in selected.asSet() })
                    QeftoHaptics.select(view)
                }
            }, contentAlignment = Alignment.Center) {
            if (all) QeftoIcon(R.drawable.ic_check, null, size = 13.dp, tint = QeftoColors.OnAccent)
        }
        QeftoText(if (day == -1L) tr("Undated") else dayTitle(day), style = Qefto.type.label, color = QeftoColors.White)
    }
}

/** N-350: how dark a pressed tile's picture goes (it shrank instead). */
private const val TILE_PRESS_SCRIM = 0.16f

/**
 * 2.2.1: the circle and tick of a tile being picked, moved while drawing. Only their coming and going is composed, so a
 * grid full of tiles isn't composed anew in every frame of it.
 */
@Composable
internal fun PickMark(ring: State<Float>, pick: State<Float>, modifier: Modifier) {
    val circle by remember(ring) { derivedStateOf { ring.value > 0.01f } }
    val ticked by remember(pick) { derivedStateOf { pick.value > 0.01f } }
    if (circle) Box(modifier.padding(6.dp).size(22.dp).graphicsLayer { val r = ring.value; alpha = r; scaleX = 0.6f + 0.4f * r; scaleY = 0.6f + 0.4f * r }
        .border(1.5.dp, Color.White.copy(alpha = 0.95f), CircleShape).background(Color.Black.copy(alpha = 0.18f), CircleShape))
    if (ticked) Box(modifier.padding(6.dp).size(22.dp).graphicsLayer { scaleX = pick.value; scaleY = pick.value }
        .background(QeftoColors.Accent, CircleShape).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        QeftoIcon(R.drawable.ic_check, null, size = 13.dp, tint = QeftoColors.OnAccent)
    }
}

@Composable
private fun MediaTile(tile: GridTile, selecting: Boolean, selected: Boolean, touch: MediaGridTouch, tap: () -> Unit, hold: () -> Unit) {
    val picture by produceState<Bitmap?>(null, tile.key) { value = runCatching { tile.picture() }.getOrNull() }
    // N-350 (the owner: no squish on cards and rows): a picked tile still sits smaller (the selection reads as in a photo
    // gallery) but eases there on the buttons' curve instead of bouncing; a press darkens the picture, nothing shrinks.
    val pick = animateFloatAsState(if (selecting && selected) 1f else 0f,
        androidx.compose.animation.core.tween(PICK_MS, easing = dev.nostafobic.qefto.design.ButtonEase), label = "Pick")
    val press by animateFloatAsState(if (touch.pressed == tile.key) 1f else 0f, spring(dampingRatio = 1f, stiffness = 900f), label = "Press")
    val ring = animateFloatAsState(if (selecting) 1f else 0f, spring(dampingRatio = 1f, stiffness = 500f), label = "Ring")
    // 2.0.1 part 5 (item 21): while the viewer shows this picture, its tile is an empty block in the page's background,
    // the spot the picture shrinks back into (read in the layer, so only this tile redraws).
    val viewer = LocalImageViewer.current
    val accent = QeftoColors.Accent
    Box(Modifier.aspectRatio(1f)
        .graphicsLayer { alpha = if (viewer != null && viewer.showing == tile.key) 0f else 1f }
        .semantics {
            contentDescription = tile.label + (if (tile.cloud) ", " + tr("backed up") else "") + if (selecting) ", " + (if (selected) tr("selected") else tr("not selected")) else ""
            // TalkBack: the grid's own touch layer handles fingers; these are its double-tap and hold.
            onClick { tap(); true }
            onLongClick { hold(); true }
        }
        .clip(RoundedCornerShape(12.dp)).drawBehind { if (pick.value > 0f) drawRect(accent.copy(alpha = 0.14f * pick.value)) }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val s = 1f - 0.14f * pick.value
            scaleX = s; scaleY = s
            shape = RoundedCornerShape((12 + 6 * pick.value).dp); clip = true
        }.background(QeftoColors.Well)
            // N-350: the press darkens the picture (it shrank 4 %), read while drawing.
            .drawWithContent { drawContent(); if (press > 0.005f) drawRect(Color.Black.copy(alpha = TILE_PRESS_SCRIM * press)) }) {
            val image = picture
            if (image != null) dev.nostafobic.qefto.design.FadeInImage(image, Modifier.fillMaxSize())
            else QeftoIcon(if (tile.video) R.drawable.ic_video else R.drawable.ic_photo, null, size = 22.dp, tint = QeftoColors.Faint,
                modifier = Modifier.align(Alignment.Center))
            if (tile.video) Row(Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                .padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                QeftoIcon(R.drawable.ic_play, null, size = 10.dp, tint = Color.White)
                if (tile.badge.isNotBlank()) QeftoText(tile.badge, style = Qefto.type.caption, color = Color.White, maxLines = 1)
            }
            // 2.0.1 part 5 (owner: Documents, APKs and Archives show "a little cloud sign", Images didn't): the rows'
            // cloud mark on a phone photo or video already in the cloud, bottom left on the badges' dark pill.
            if (tile.cloud) Box(Modifier.align(Alignment.BottomStart).padding(5.dp).size(20.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center) {
                QeftoIcon(R.drawable.ic_cloud, null, size = 12.dp, tint = QeftoColors.Success)
            }
        }
        // The circle and tick, top left.
        PickMark(ring, pick, Modifier.align(Alignment.TopStart))
    }
}

/**
 * 2.0.1 part 5 (item 21): keeps the picture the viewer shows in view in this grid ([MediaGridTouch.reveal]), as a
 * gallery does, so swiping to another picture and pulling it down still lands it in its tile.
 */
@Composable
internal fun ViewerFollow(touch: MediaGridTouch) {
    val viewer = LocalImageViewer.current ?: return
    androidx.compose.runtime.LaunchedEffect(viewer, touch) {
        androidx.compose.runtime.snapshotFlow { viewer.showing.takeIf { viewer.open } }.collect { key ->
            if (key != null) touch.reveal(key, nudge = key != viewer.items.getOrNull(viewer.start)?.key)
        }
    }
}

/** Opens [uri] in the phone's own viewer, growing out of [from] (a tile's bounds on screen) as it opens (beta25). */
internal fun openGrowing(view: android.view.View, uri: android.net.Uri, name: String, from: Rect?) {
    val options = from?.let {
        runCatching {
            android.app.ActivityOptions.makeScaleUpAnimation(view, it.left.toInt(), it.top.toInt(), it.width.toInt().coerceAtLeast(1), it.height.toInt().coerceAtLeast(1)).toBundle()
        }.getOrNull()
    }
    GrabFiles.open(view.context, uri, name, options = options)
}
