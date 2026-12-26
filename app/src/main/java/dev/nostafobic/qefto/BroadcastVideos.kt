package dev.nostafobic.qefto

import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ChoiceSheet
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.FadeInImage
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassFab
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.LocalPullBottomInset
import dev.nostafobic.qefto.design.MinTouch
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.PlainIconButton
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSheet
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberLast
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.tightScreen
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.LocalShellBars
import dev.nostafobic.qefto.ui.shell.LocalPageVisit
import dev.nostafobic.qefto.ui.shell.QeftoLazyGridPage
import dev.nostafobic.qefto.ui.shell.ShellBarPill
import dev.nostafobic.qefto.ui.shell.rememberPageVisit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * A broadcast's videos (2.1.1, N-402; the owner: "make a separate section for video list on broadcast, showing the list in
 * the same page isn't the right way as so many videos will make the page longer. Also add a search option, so user can
 * search for videos with their names", then "Build it" to the demo):
 *  - [OnAirCard]: what the Broadcast page keeps of them, one card that opens the list;
 *  - [OnAirVideos]: the host's list, where videos are ticked and removed together (as Share › Send picks them) and added;
 *  - [VideoFinder], [OrderButton], [VideoSort] and [found]: the search and the order, the app's Watch page has the same.
 */

/** The orders of a broadcast's videos: [chip] what the button says, [label] the choice in its list. */
internal enum class VideoSort(val label: String) {
    Added(msg("Order added")), Name(msg("Name A–Z")), NameDown(msg("Name Z–A")), Largest(msg("Largest first")), Smallest(msg("Smallest first")),
    Longest(msg("Longest first")), Shortest(msg("Shortest first"));

    val by get() = when (this) {
        Added -> trAs("Added", tr("Order added")); Name, NameDown -> tr("Name"); Largest, Smallest -> tr("Size"); Longest, Shortest -> tr("Length")
    }
    val chip get() = when (this) { Added -> by; Name, Smallest, Shortest -> "$by ↑"; NameDown, Largest, Longest -> "$by ↓" }

    companion object { fun of(name: String) = entries.firstOrNull { it.name == name } ?: Added }
}

/** Names as people count: "Part 2" before "Part 10", as the browser's page has them. */
internal val inNumberOrder: Comparator<String> = Comparator { a, b ->
    val x = PIECES.findAll(a.lowercase()).map { it.value }.toList(); val y = PIECES.findAll(b.lowercase()).map { it.value }.toList()
    for (i in 0 until minOf(x.size, y.size)) {
        val order = if (x[i][0].isDigit() && y[i][0].isDigit()) x[i].toBigInteger().compareTo(y[i].toBigInteger()) else x[i].compareTo(y[i])
        if (order != 0) return@Comparator order
    }
    x.size - y.size
}
private val PIECES = Regex("[0-9]+|[^0-9]+")

/** The name a video is shown and found by. */
internal fun shownName(file: String) = file.substringBeforeLast('.').ifBlank { file }

/** The videos whose name (or folder, as in the browser) has [words] in it, in [sort]'s order; equal ones stay as they were added. */
internal fun <T> List<T>.found(words: String, sort: VideoSort, name: (T) -> String, folder: (T) -> String, size: (T) -> Long, length: (T) -> Long): List<T> {
    val text = words.trim()
    val here = if (text.isEmpty()) this else filter { shownName(name(it)).contains(text, ignoreCase = true) || folder(it).contains(text, ignoreCase = true) }
    return when (sort) {
        VideoSort.Added -> here
        VideoSort.Name -> here.sortedWith(compareBy(inNumberOrder) { shownName(name(it)) })
        VideoSort.NameDown -> here.sortedWith(compareByDescending(inNumberOrder) { shownName(name(it)) })
        VideoSort.Largest -> here.sortedByDescending(size)
        VideoSort.Smallest -> here.sortedBy(size)
        VideoSort.Longest -> here.sortedByDescending(length)
        VideoSort.Shortest -> here.sortedBy(length)
    }
}

/** What to say once [count] videos are out of a broadcast, [watching] viewers having played one of them, or a watch party ([party]). */
internal fun takenWords(count: Int, watching: Int, party: Boolean): String = if (count == 1) when {
    party -> tr("Removed from the broadcast. The watch party on it ended")
    watching == 1 -> tr("Removed from the broadcast. It stopped for 1 viewer")
    watching > 1 -> tr("Removed from the broadcast. It stopped for {} viewers", watching)
    else -> tr("Removed from the broadcast")
} else when {
    party -> tr("{} videos removed. The watch party on one of them ended", count)
    watching == 1 -> tr("{} videos removed. They stopped for 1 viewer", count)
    watching > 1 -> tr("{} videos removed. They stopped for {} viewers", count, watching)
    else -> tr("{} videos removed", count)
}

/** The search by name, always on show since finding is what the page is for. */
@Composable
internal fun VideoFinder(words: String, onWords: (String) -> Unit) =
    GlassField(words, { onWords(it.take(80)) }, Modifier.fillMaxWidth(), placeholder = tr("Search by name"), leading = R.drawable.ic_search,
        trailing = if (words.isNotEmpty()) ({ PlainIconButton(R.drawable.ic_close, tr("Clear"), { onWords("") }) }) else null)

/** The videos' order and what changes it: a pill over the page's bottom left (2.2.1; it stood beside the search), across from +. */
@Composable
internal fun OrderButton(sort: VideoSort, modifier: Modifier = Modifier, onSort: (VideoSort) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(QeftoRadius.button)
    val says = tr("Sorted by {}, {}. Change", sort.by, tr(sort.label))
    Row(modifier.height(MinTouch).qeftoClickable(label = tr("Sort by"), shape = shape, onClick = { choosing = true }).glass(shape, Qefto.glass, button = true)
        .padding(horizontal = QeftoSpace.l).semantics { contentDescription = says },
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
        QeftoIcon(R.drawable.ic_sort, null, size = 18.dp, tint = QeftoColors.Silver)
        QeftoText(sort.chip, style = Qefto.type.label, maxLines = 1)
    }
    if (choosing) ChoiceSheet(tr("Sort by"), sort.name, VideoSort.entries.map { it.name to tr(it.label) }, { choosing = false }) { onSort(VideoSort.of(it)) }
}

/** No video has [words] in its name. */
@Composable
internal fun NoVideoFound(words: String) =
    EmptyState(R.drawable.ic_search, tr("No matches"), tr("Nothing here is called anything like \"{}\".", words.trim()))

/** An item's picture, read once off the main thread; null until then, or when it has none. */
@Composable
private fun picture(item: BroadcastItem): State<ImageBitmap?> = produceState<ImageBitmap?>(null, item.id) {
    value = withContext(Dispatchers.IO) { runCatching { item.thumbnail()?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }.getOrNull() }
}

/** "14 on now · 2 being watched". */
private fun onNow(items: List<BroadcastItem>, viewers: List<BroadcastViewer>): String {
    val watched = items.count { item -> viewers.any { it.watching == item.id } }
    return if (watched > 0) tr("{} on now · {} being watched", items.size, watched) else tr("{} on now", items.size)
}

/** The videos on the Broadcast page: how many are on, a few of their pictures, and a tap opens them all. */
@Composable
internal fun OnAirCard(items: List<BroadcastItem>, viewers: List<BroadcastViewer>, open: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.card)
    val line = onNow(items, viewers)
    val title = tr("Videos")
    Column(Modifier.entrance().fillMaxWidth().qeftoClickable(label = tr("Open {}", title), shape = shape, onClick = open)
        .glass(shape, Qefto.glass, button = true).padding(QeftoSpace.l).semantics { contentDescription = "$title. $line" },
        verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
            SectionTitle(title, line, Modifier.weight(1f))
            QeftoIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            // The last place counts the ones that don't show.
            val shown = items.take(if (items.size > STRIP) STRIP - 1 else STRIP)
            val cell = Modifier.weight(1f).aspectRatio(16f / 10).clip(RoundedCornerShape(QeftoRadius.card - QeftoSpace.l)).background(QeftoColors.Well)
            shown.forEach { item ->
                Box(cell, contentAlignment = Alignment.Center) {
                    val thumb by picture(item)
                    QeftoIcon(if (item.audio) R.drawable.ic_music else R.drawable.ic_video, null, size = 16.dp, tint = QeftoColors.Muted)
                    thumb?.let { FadeInImage(it, Modifier.fillMaxSize()) }
                }
            }
            if (items.size > shown.size) Box(cell, contentAlignment = Alignment.Center) { QeftoText(num("+${items.size - shown.size}"), style = Qefto.type.label, color = QeftoColors.White) }
            else repeat(STRIP - shown.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private const val STRIP = 4

/**
 * The host's list of what's on: search, order, and a tick on each to take several out at once; the bar that comes with a
 * tick says for how many viewers that stops something. [take] answers whether they went (with all of them ticked it asks
 * to stop the broadcast instead). + adds videos or a folder ([adding] while they're read).
 */
@Composable
internal fun OnAirVideos(items: List<BroadcastItem>, viewers: List<BroadcastViewer>, adding: Boolean, addVideos: () -> Unit, addFolder: () -> Unit,
    take: (Set<String>) -> Boolean, back: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var words by rememberSaveable { mutableStateOf("") }
    var sorted by rememberSaveable { mutableStateOf(VideoSort.Added.name) }
    var choosing by remember { mutableStateOf(false) }
    val ticked = remember { mutableStateListOf<String>() }
    // One that left the broadcast on its own (its file went) isn't ticked any more.
    val picks = items.map { it.id }.filter { it in ticked }
    val picking = picks.isNotEmpty()
    val sort = VideoSort.of(sorted)
    val shown = remember(items, words, sorted) { items.found(words, sort, { it.name }, { it.folder }, { it.size }, { it.durationMs }) }
    BackHandler { if (picking) ticked.clear() else back() }

    val now by rememberUpdatedState(picks)
    val stops by rememberUpdatedState(viewers.count { it.watching in picks })
    val bars = LocalShellBars.current
    DisposableEffect(picking) {
        if (picking) bars.bottom = { TakeBar(now.size, stops, clear = { ticked.clear() }) { if (take(now.toSet())) ticked.clear() } }
        val leave = bars.leaving(picking)
        onDispose { leave() }
    }

    Box(Modifier.fillMaxSize()) {
        QeftoLazyGridPage(Modifier.imePadding(), columns = 2, spacing = QeftoSpace.m) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                    LargeTitle(tr("Videos"), onNow(items, viewers), onBack = back)
                    // The explanation on a line of its own, until the page has been left once.
                    if ((LocalPageVisit.current ?: rememberPageVisit()).shows("hub.videos")) Note(tr("Tick the ones to remove; the others keep playing."))
                }
            }
            item(key = "find", span = { GridItemSpan(maxLineSpan) }) {
                Unfold(adding, above = { VideoFinder(words) { words = it } }) { GlassProgress(null); Note(tr("Adding videos…")) }
            }
            if (shown.isEmpty()) item(key = "none", span = { GridItemSpan(maxLineSpan) }) { NoVideoFound(words) }
            items(shown, key = { it.id }) { item ->
                val thumb by picture(item)
                val name = shownName(item.name)
                VideoTile(name, listOfNotNull(item.folder.takeIf { it.isNotBlank() }, num(Formatter.formatShortFileSize(context, item.size))).joinToString(" · "),
                    thumb, Modifier.animateItem(), corner = if (item.durationMs > 0) mediaClock(item.durationMs) else null, selected = item.id in picks,
                    label = tr("Pick {}", name), watching = viewers.count { it.watching == item.id }, icon = if (item.audio) R.drawable.ic_music else R.drawable.ic_video,
                    onClick = { if (ticked.remove(item.id)) QeftoHaptics.tick(view) else { ticked.add(item.id); QeftoHaptics.select(view) } }, onHold = null)
            }
            // Room under the last row, so + and the order never stand on it.
            item(key = "end", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(56.dp)) }
        }
        val still = rememberReducedMotion()
        AnimatedVisibility(!picking && !adding, Modifier.align(Alignment.BottomEnd).padding(end = QeftoSpace.l, bottom = LocalPullBottomInset.current),
            enter = if (still) EnterTransition.None else fadeIn() + scaleIn(initialScale = 0.8f), exit = if (still) ExitTransition.None else fadeOut() + scaleOut(targetScale = 0.8f)) {
            GlassFab(R.drawable.ic_add, tr("Add videos"), { choosing = true })
        }
        // As high as +, in its middle.
        AnimatedVisibility(!picking && items.size > 1, Modifier.align(Alignment.BottomStart).padding(start = QeftoSpace.l, bottom = LocalPullBottomInset.current + (56.dp - MinTouch) / 2),
            enter = if (still) EnterTransition.None else fadeIn(), exit = if (still) ExitTransition.None else fadeOut()) {
            OrderButton(sort) { sorted = it.name }
        }
    }
    if (choosing) QeftoSheet({ choosing = false }, tr("Add to the broadcast")) {
        Column {
            MenuRow(R.drawable.ic_video, tr("Videos")) { choosing = false; addVideos() }
            MenuRow(R.drawable.ic_folder, tr("Folder")) { choosing = false; addFolder() }
        }
    }
}

/** The bar in the tab bar's place while videos are ticked. */
@Composable
private fun TakeBar(count: Int, stops: Int, clear: () -> Unit, take: () -> Unit) {
    // It slides out as it was, not at 0.
    val shown = rememberLast(count.takeIf { it > 0 }) ?: 0
    ShellBarPill {
        GlassIconButton(R.drawable.ic_close, tr("Clear the picks"), clear)
        Column(Modifier.weight(1f)) {
            QeftoText(tr("{} picked", shown), style = Qefto.type.headline, maxLines = 1)
            Note(when (stops) { 0 -> tr("Nobody is watching"); 1 -> tr("Stops for 1 viewer"); else -> tr("Stops for {} viewers", stops) })
        }
        // On a narrow phone the bin alone, so for how many it stops is never cut.
        if (tightScreen()) GlassIconButton(R.drawable.ic_trash, tr("Remove"), { if (count > 0) take() }, tint = QeftoColors.Fault)
        else GlassButton(tr("Remove"), take, icon = R.drawable.ic_trash, kind = ButtonKind.Danger, enabled = count > 0)
    }
}
