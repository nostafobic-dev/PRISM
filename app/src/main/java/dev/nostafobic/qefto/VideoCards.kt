package dev.nostafobic.qefto

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.qeftoCombinedClickable
import dev.nostafobic.qefto.design.tr

/*
 * beta50 (owner): the Library's two-to-a-row video cards (beta47) wherever videos are listed: the Library,
 * Files → Videos and Cloud → Videos. [VideoTile] only draws; each side loads its own picture and details.
 */

/** [items] two to a row. [card] draws one with the modifier that gives it its half of the row, and its place in [items]. */
internal fun <T> LazyListScope.videoRows(items: List<T>, key: (T) -> String, card: @Composable (item: T, modifier: Modifier, index: Int) -> Unit) {
    val rows = items.chunked(2)
    items(rows.size, key = { i -> "row:" + rows[i].joinToString("|") { key(it) } }, contentType = { "videos" }) { i ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
            for (slot in 0 until 2) {
                val item = rows[i].getOrNull(slot)
                if (item == null) Spacer(Modifier.weight(1f)) else card(item, Modifier.weight(1f), i * 2 + slot)
            }
        }
    }
}

/**
 * A video as a card: the picture at 16:9 with its [resolution] (top left), [corner] text such as its length (bottom
 * right) and a [number] (bottom left), the title and [note] below. [stacked] draws a group's edge behind it.
 * [selected] is null when not selecting; otherwise a ring (top right) shows, filled with a tick when picked. [watching]
 * (2.1.1): how many viewers of a broadcast play it now, with an eye (bottom left).
 */
@Composable
internal fun VideoTile(title: String, note: String, thumb: ImageBitmap?, modifier: Modifier, resolution: String? = null, corner: String? = null,
    number: Int = 0, stacked: Boolean = false, selected: Boolean? = null, label: String = tr("Play {}", title), longLabel: String = tr("Share"),
    watched: Float = 0f, backedUp: Boolean = false, icon: Int = R.drawable.ic_video, watching: Int = 0, onClick: () -> Unit, onHold: (() -> Unit)?) {
    val shape = RoundedCornerShape(QeftoRadius.media)
    // N-350: a picked card still sits smaller, easing there on the buttons' curve instead of bouncing.
    val pick by animateFloatAsState(if (selected == true) 1f else 0f,
        androidx.compose.animation.core.tween(PICK_MS, easing = dev.nostafobic.qefto.design.ButtonEase), label = "Pick")
    val ring by animateFloatAsState(if (selected != null) 1f else 0f, spring(dampingRatio = 1f, stiffness = 500f), label = "Ring")
    Column(modifier.entrance(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
        Box {
            // A group's stacked edge: two slimmer cards behind this one.
            if (stacked) {
                Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(10.dp).clip(shape).background(QeftoColors.Muted.copy(alpha = 0.18f)))
                Box(Modifier.padding(horizontal = 7.dp, vertical = 5.dp).fillMaxWidth().height(10.dp).clip(shape).background(QeftoColors.Muted.copy(alpha = 0.30f)))
            }
            // Every card leaves room for a group's stacked edge, so cards side by side line up.
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(16f / 9)
                .graphicsLayer { val s = 1f - 0.08f * pick; scaleX = s; scaleY = s }
                .clip(shape)
                .then(if (onHold != null) Modifier.qeftoCombinedClickable(label = label, longLabel = longLabel,
                    shape = shape, onLongClick = onHold, onClick = onClick)
                    else Modifier.qeftoClickable(label = label, shape = shape, onClick = onClick))
                .then(if (selected != null) Modifier.semantics { stateDescription = if (selected) tr("Selected") else tr("Not selected") } else Modifier)
                .glass(shape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                QeftoIcon(icon, null, tint = QeftoColors.Muted)
                thumb?.let { dev.nostafobic.qefto.design.FadeInImage(it, Modifier.fillMaxSize()) }
                // beta89 (owner chose "Continue watching"): how far you got, along the picture's bottom edge.
                if (watched > 0.005f) {
                    val bar = dev.nostafobic.qefto.design.brightAccent()
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.32f))
                        .semantics { stateDescription = if (watched >= 1f) tr("Watched") else tr("{}% watched", (watched * 100).toInt()) }) {
                        Box(Modifier.fillMaxWidth(watched.coerceIn(0f, 1f)).fillMaxHeight().background(bar))
                    }
                }
                val badge = Modifier.background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp)
                resolution?.let { QeftoText(it, Modifier.align(Alignment.TopStart).padding(QeftoSpace.xs).then(badge), style = Qefto.type.caption, color = Color.White) }
                corner?.let { QeftoText(it, Modifier.align(Alignment.BottomEnd).padding(QeftoSpace.xs).then(badge), style = Qefto.type.caption, color = Color.White) }
                if (number > 0) QeftoText(num("$number"), Modifier.align(Alignment.BottomStart).padding(QeftoSpace.xs).then(badge), style = Qefto.type.caption, color = Color.White)
                if (watching > 0) Row(Modifier.align(Alignment.BottomStart).padding(QeftoSpace.xs).then(badge)
                    .clearAndSetSemantics { contentDescription = if (watching == 1) tr("1 watching") else tr("{} watching", watching) },
                    horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                    QeftoIcon(R.drawable.ic_eye, null, size = 13.dp, tint = Color.White)
                    QeftoText(num("$watching"), style = Qefto.type.caption, color = Color.White)
                }
                // The circle and tick, as on the photo grid's tiles.
                if (ring > 0.01f) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)
                    .graphicsLayer { alpha = ring; scaleX = 0.6f + 0.4f * ring; scaleY = 0.6f + 0.4f * ring }
                    .border(1.5.dp, Color.White.copy(alpha = 0.95f), CircleShape).background(Color.Black.copy(alpha = 0.18f), CircleShape))
                if (pick > 0.01f) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp).graphicsLayer { scaleX = pick; scaleY = pick }
                    .background(QeftoColors.Accent, CircleShape).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    QeftoIcon(R.drawable.ic_check, null, size = 13.dp, tint = QeftoColors.OnAccent)
                }
            }
        }
        // 2.0.1 part 5 (owner: Documents, APKs and Archives show "a little cloud sign", Videos didn't): the rows' cloud
        // mark beside the title when the video is already in the cloud.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
            QeftoText(title, Modifier.weight(1f, fill = false), style = Qefto.type.label, maxLines = 1)
            if (backedUp) QeftoIcon(R.drawable.ic_cloud, tr("Backed up"), size = 14.dp, tint = QeftoColors.Success)
        }
        Note(note)
    }
}

/**
 * beta89 (owner chose "Continue watching"): the videos you stopped part-way, newest first, as a row of cards that
 * scrolls sideways; a tap carries on where you were. Nothing shows when there are none.
 * beta91 (owner: the cards were cut before the screen's edge, "see how YouTube handles it"): the row runs to the
 * screen's edges, the first card lined up with the page and the rest scrolling past the edge.
 * beta92 (owner didn't like beta91's tinted band; chose "Just bigger cards"): no background; the section stands out by
 * its cards, bigger than the page's others ([ContinueCard]).
 */
@Composable
internal fun ContinueWatching(items: List<LibraryItem>, thumb: (suspend (LibraryItem) -> ImageBitmap?)? = null, onOpen: (LibraryItem) -> Unit) {
    if (items.isEmpty()) return
    val pad = dev.nostafobic.qefto.ui.shell.LocalPagePadding.current
    val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
    val start = pad.calculateStartPadding(direction)
    val end = pad.calculateEndPadding(direction)
    Column(Modifier.bleedSides(start, end).padding(top = QeftoSpace.xs, bottom = QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        Row(Modifier.padding(start = start, end = end), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            QeftoText(tr("Continue watching"), style = Qefto.type.headline)
            QeftoText(num("${items.size}"), style = Qefto.type.label, color = QeftoColors.Muted)
        }
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = start, end = end),
            horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
        ) {
            rowItems(items, key = { it.uri.toString() }) { item -> ContinueCard(item, Modifier.width(CONTINUE_WIDTH), thumb) { onOpen(item) } }
        }
    }
}

/** How wide a Continue watching card is: about two thirds of a phone's width, so the next one peeks past the edge. */
internal val CONTINUE_WIDTH = 280.dp

/**
 * A Continue watching card (beta92): the picture at 16:9 with a play button in its middle and a thicker bar along its
 * bottom for how far you got, then the title and how much is left ("23 min left").
 */
@Composable
internal fun ContinueCard(item: LibraryItem, modifier: Modifier, load: (suspend (LibraryItem) -> ImageBitmap?)? = null, onClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var thumb by androidx.compose.runtime.remember(item.uri, item.modified) { androidx.compose.runtime.mutableStateOf(if (load == null) Thumbnails.peek(item, CONTINUE_PX) else null) }
    // beta95: a cloud video's picture comes from the cloud ([load]); a file's from the phone.
    if (load != null) androidx.compose.runtime.LaunchedEffect(item.uri) { thumb = runCatching { load(item) }.getOrNull() }
    else if (thumb == null && !Thumbnails.known(item, CONTINUE_PX)) androidx.compose.runtime.LaunchedEffect(item.uri, item.modified) {
        thumb = Thumbnails.load(context, item, CONTINUE_PX)
    }
    val memory by PlaybackMemory.version.collectAsState()
    val entry = androidx.compose.runtime.remember(item.name, item.durationMs, memory) { PlaybackMemory.forFile(context, item.name, item.durationMs) }
    val watched = entry?.progress ?: 0f
    val title = item.name.substringBeforeLast('.')
    val left = entry?.let { (it.duration - it.position).coerceAtLeast(0) }
    val shape = RoundedCornerShape(QeftoRadius.media)
    Column(modifier.entrance(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(shape)
            .qeftoClickable(label = tr("Continue {}", title), shape = shape, onClick = onClick)
            .semantics { contentDescription = tr("Continue {}", title) }
            .glass(shape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            thumb?.let { dev.nostafobic.qefto.design.FadeInImage(it, Modifier.fillMaxSize()) }
            // The play button (no placeholder icon under it): a dark glass disc with a white mark, readable over any picture.
            Box(Modifier.size(52.dp).background(Color.Black.copy(alpha = 0.46f), CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape), contentAlignment = Alignment.Center) {
                // rc37: centred by the triangle's own measure, as the player's button (it was nudged a fixed 3 dp right).
                dev.nostafobic.qefto.design.PlayGlyph(22.dp, Color.White)
            }
            if (watched > 0.005f) {
                val bar = dev.nostafobic.qefto.design.brightAccent()
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color.White.copy(alpha = 0.3f))
                    .semantics { stateDescription = tr("{}% watched", (watched * 100).toInt()) }) {
                    Box(Modifier.fillMaxWidth(watched.coerceIn(0f, 1f)).fillMaxHeight().background(bar))
                }
            }
        }
        QeftoText(title, style = Qefto.type.headline, maxLines = 1)
        Note(when {
            left == null -> tr("Part-watched")
            left < 60_000 -> tr("Less than a minute left")
            left < 3_600_000 -> tr("{} min left", left / 60_000)
            else -> tr("{} h {} min left", left / 3_600_000, left / 60_000 % 60)
        })
    }
}

/** The picture size for [ContinueCard] (bigger than the page's cards). */
private const val CONTINUE_PX = 640

/** Lets this reach [start] and [end] further out to the sides (past the page's padding) while its place stays the same. */
private fun Modifier.bleedSides(start: androidx.compose.ui.unit.Dp, end: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val left = start.roundToPx(); val right = end.roundToPx()
    val wider = if (constraints.hasBoundedWidth) constraints.copy(minWidth = constraints.maxWidth + left + right, maxWidth = constraints.maxWidth + left + right) else constraints
    val p = measurable.measure(wider)
    layout((p.width - left - right).coerceAtLeast(0), p.height) { p.place(-left, 0) }
}

/** The videos among [all] that were stopped part-way (PlaybackMemory), newest first. */
internal fun continuing(context: android.content.Context, all: List<LibraryItem>): List<LibraryItem> {
    val byName = all.filter { it.kind == LibraryKind.Video }.groupBy { PlaybackMemory.key(it.name) }
    return PlaybackMemory.unfinished(context).mapNotNull { e ->
        byName[PlaybackMemory.key(e.name)]?.firstOrNull { it.durationMs <= 0 || e.duration <= 0 || kotlin.math.abs(it.durationMs - e.duration) < 3_000 }
    }.distinctBy { it.uri }.take(12)
}

