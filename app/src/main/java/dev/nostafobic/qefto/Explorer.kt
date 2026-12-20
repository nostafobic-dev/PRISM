package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.card
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoMotion
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.glassShadow
import dev.nostafobic.qefto.design.liquidPress
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.qeftoCombinedClickable
import dev.nostafobic.qefto.design.tapPop
import dev.nostafobic.qefto.design.tapPulse
import dev.nostafobic.qefto.files.FileKind
import dev.nostafobic.qefto.files.FileSort
import java.text.DateFormat
import java.util.Date

/*
 * The explorer kit (beta34): the pieces of the Files side's explorer, shared with the Cloud Explorer so the two are
 * the same to look at and to use: kind tiles and places on the home, the order chips, rows, the selection's action
 * bar, menus and dialogs, and the slide between folders. Moved here unchanged from FilesScreen.kt.
 */

/** An extra round button at the end of the order chips (the Cloud Explorer's Upload, the Safe's settings). */
internal class ExplorerTool(@DrawableRes val icon: Int, val label: String, val onClick: () -> Unit)

/** A key in the selection's action bar. */
internal class SelectionKey(@DrawableRes val icon: Int, val label: String, val danger: Boolean = false, val onClick: () -> Unit)

@DrawableRes internal fun fileKindIcon(kind: FileKind) = when (kind) {
    FileKind.Folder -> R.drawable.ic_folder
    FileKind.Image -> R.drawable.ic_image
    FileKind.Video -> R.drawable.ic_video
    FileKind.Audio -> R.drawable.ic_music
    FileKind.Document -> R.drawable.ic_doc
    FileKind.Archive -> R.drawable.ic_archive
    FileKind.Apk -> R.drawable.ic_apps
    FileKind.Other -> R.drawable.ic_file
}

/** A row's second line: "12 items · Dec 4, 2026" for a folder, "29 MB · Dec 4, 2026" for a file. */
internal fun entryDetail(context: android.content.Context, folder: Boolean, sizeOrCount: Long, modified: Long): String {
    val date = if (modified > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(modified)) else ""
    val size = if (folder) "$sizeOrCount item${if (sizeOrCount == 1L) "" else "s"}" else Formatter.formatShortFileSize(context, sizeOrCount)
    return listOf(size, date).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * One file or folder in an explorer: preview or icon, name with its marks, and [detail]. Hold to select; while
 * selecting, a check pops in on the preview and the row sinks a touch. [thumb] loads a preview (keyed by [thumbKey]).
 */
@Composable
internal fun ExplorerRow(name: String, detail: String, @DrawableRes icon: Int, folder: Boolean, selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onLongClick: (() -> Unit)? = null, thumbKey: Any? = null, thumb: (suspend () -> Bitmap?)? = null,
    bounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null, description: String = detail, opening: Opening? = null,
    marks: @Composable RowScope.() -> Unit = {}) {
    val shape = RoundedCornerShape(QeftoRadius.tile)
    // beta22: a picked row sinks a touch and its check pops in on a spring.
    val pick by androidx.compose.animation.core.animateFloatAsState(if (selecting && selected) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 520f), label = "Pick")
    val label = if (selecting) "$name, ${if (selected) "selected" else "not selected"}" else if (folder) "Open folder $name" else name
    Row(
        Modifier.entrance().fillMaxWidth()
            .graphicsLayer { val s = 1f - 0.018f * pick; scaleX = s; scaleY = s }
            .then(if (onLongClick != null) Modifier.qeftoCombinedClickable(label = label, longLabel = "Select", depth = QeftoMotion.PressDepthLarge,
                shape = shape, onLongClick = onLongClick, onClick = onClick)
                else Modifier.qeftoClickable(label = label, depth = QeftoMotion.PressDepthLarge, shape = shape, onClick = onClick))
            .clip(shape).background(Qefto.palette.card.let { if (selected) it.well else it.surface }, shape).padding(QeftoSpace.s),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) { dev.nostafobic.qefto.design.OnCard {
        val preview by produceState<Bitmap?>(null, thumbKey) { if (thumb != null) value = thumb() }
        Box(Modifier.size(48.dp).then(if (bounds != null) Modifier.onGloballyPositioned { bounds(it.boundsInRoot()) } else Modifier)
            .clip(RoundedCornerShape(14.dp)).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
            val image = preview
            if (image != null) dev.nostafobic.qefto.design.FadeInImage(image, Modifier.fillMaxSize())
            else if (opening == null) QeftoIcon(icon, null, size = 22.dp, tint = QeftoColors.Silver)
            // beta51: a file being fetched to open shows it right on its icon.
            if (opening != null) OpeningRing(opening)
            if (selecting) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = pick.coerceIn(0f, 1f) }.background(QeftoColors.Accent.copy(alpha = 0.35f)))
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape)
                    .background(Color.Black.copy(alpha = 0.22f), CircleShape))
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).graphicsLayer { scaleX = pick; scaleY = pick }
                    .background(QeftoColors.Accent, CircleShape).border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape), contentAlignment = Alignment.Center) {
                    QeftoIcon(R.drawable.ic_check, null, size = 12.dp, tint = QeftoColors.OnAccent)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                QeftoText(name, Modifier.weight(1f, fill = false), style = Qefto.type.headline, maxLines = 1)
                marks()
            }
            if (opening != null) {
                Note(opening.label(), QeftoColors.Accent)
                OpeningBar(opening, Modifier.padding(top = 3.dp))
            } else Note(detail, modifier = Modifier.semantics { contentDescription = description })
        }
    }}
}

/** The selection's actions (beta22), in the tab bar's place and look. */
@Composable
internal fun SelectionBar(enabled: Boolean, keys: List<SelectionKey>) {
    val pill = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().height(68.dp)
            // rc11.1: in glass themes the bar is see-through, so its shadow is drawn outside it only.
            .glassShadow(pill, 18.dp, 6.dp, Color(0x2E000000))
            .glass(pill, Qefto.glass, raised = false).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { dev.nostafobic.qefto.design.OnCard {
        keys.forEach { ActionKey(it.icon, it.label, enabled, it.danger, it.onClick) }
    }}
}

@Composable
internal fun GroupLabel(text: String) =
    QeftoText(text, Modifier.padding(start = QeftoSpace.xs, top = QeftoSpace.xs), style = Qefto.type.label, color = QeftoColors.Muted)

/** One kind in a [KindGrid]: its title, the line under it, its icon and what a tap opens. */
internal class KindItem(val title: String, val detail: String, @DrawableRes val icon: Int, val onClick: () -> Unit)

/**
 * rc27 (owner: "compact every button that looks like a box … place the texts beside the icon"): the kinds (Cloud's and
 * Files' homes, Share's Send) two to a row as compact tiles, each icon beside its words. A title too long for its half
 * goes on to a second line between its words ("Installed apps"), the row's tiles growing together; where a single word
 * or a tile's line wouldn't fit beside the icon in half the width (a narrow phone, ColorOS's larger text, a theme's
 * wider face), one to a row, so no word is ever cut short.
 */
@Composable
internal fun KindGrid(items: List<KindItem>) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val title = Qefto.type.headline
    val line = Qefto.type.callout
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = QeftoSpace.m
        val widest = items.maxOfOrNull { item ->
            maxOf(item.title.split(' ').maxOf { measurer.measure(it, title, maxLines = 1).size.width },
                measurer.measure(item.detail, line, maxLines = 1).size.width)
        } ?: 0
        val room = with(androidx.compose.ui.platform.LocalDensity.current) { ((maxWidth - gap) / 2 - KIND_TILE_CHROME).roundToPx() }
        val perRow = if (widest <= room) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            items.chunked(perRow).forEach { row ->
                Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { KindTile(it.title, it.detail, it.icon, Modifier.weight(1f).fillMaxHeight(), it.onClick) }
                    repeat(perRow - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * A kind to open: rc27, a compact tile, its icon beside its title and line (it was a 112 dp box with the icon above the
 * words), as tall as a list row.
 */
@Composable
internal fun KindTile(title: String, detail: String, @DrawableRes icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.tile)
    Row(
        modifier.entrance().heightIn(min = KIND_TILE_HEIGHT).qeftoClickable(label = "Open $title", shape = shape, lift = true, onClick = onClick)
            .glass(shape, Qefto.glass, button = true).padding(horizontal = KIND_TILE_SIDE, vertical = QeftoSpace.m),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) { dev.nostafobic.qefto.design.OnCard {
        Box(Modifier.size(KIND_WELL).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
            QeftoIcon(icon, null, size = 20.dp, tint = QeftoColors.White)
        }
        Column(Modifier.weight(1f)) {
            QeftoText(title, style = Qefto.type.headline, maxLines = 2)
            dev.nostafobic.qefto.design.RollingText(detail)
        }
    }}
}

/**
 * rc29 (owner: "if I navigate to Files → Places → Download and press back, it goes back to internal storage, where it
 * should be in the files home page. Fix this type of loophole"): the pages an explorer was opened from, so Back returns
 * where you came from (a place, a starred folder, a search result back to the page that opened it; a folder opened from
 * its parent back to that parent) instead of climbing to the folder's parent. Saved with the place it goes with.
 */
@androidx.compose.runtime.Stable
internal class PlaceTrail(private val pages: androidx.compose.runtime.MutableState<List<String>>) {
    val isEmpty: Boolean get() = pages.value.isEmpty()
    /** Back from the page opened next comes to [from]. */
    fun opened(from: String) { pages.value = (pages.value + from).takeLast(TRAIL_MAX) }
    /** Where Back goes, taken off the trail; null when nothing was kept (the caller climbs to the parent instead). */
    fun back(): String? = pages.value.lastOrNull()?.also { pages.value = pages.value.dropLast(1) }
    fun clear() { if (pages.value.isNotEmpty()) pages.value = emptyList() }
}

/** How many pages back a trail keeps; past that, Back climbs to the parent as before. */
internal const val TRAIL_MAX = 64

private val TrailSaver = androidx.compose.runtime.saveable.listSaver<List<String>, String>(save = { it }, restore = { it })

@Composable
internal fun rememberPlaceTrail(): PlaceTrail {
    val pages = rememberSaveable(stateSaver = TrailSaver) { mutableStateOf(emptyList<String>()) }
    return remember(pages) { PlaceTrail(pages) }
}

/** rc27: a kind tile's height, its sides, its icon's well, and all a tile takes beside its words. */
internal val KIND_TILE_HEIGHT = 64.dp
internal val KIND_TILE_SIDE = 12.dp
internal val KIND_WELL = 40.dp
internal val KIND_TILE_CHROME = KIND_TILE_SIDE * 2 + KIND_WELL + QeftoSpace.m

@Composable
internal fun PlaceRow(@DrawableRes icon: Int, title: String, detail: String?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.tile - 6.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).qeftoClickable(label = "Open $title", depth = QeftoMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .padding(horizontal = QeftoSpace.s),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
            QeftoIcon(icon, null, size = 20.dp, tint = QeftoColors.White)
        }
        Column(Modifier.weight(1f)) {
            QeftoText(title, style = Qefto.type.headline)
            if (detail != null) Note(detail)
        }
        QeftoIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
    }
}


@Composable
internal fun androidx.compose.foundation.layout.RowScope.ActionKey(@DrawableRes icon: Int, label: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val pill = RoundedCornerShape(50)
    val shown by androidx.compose.animation.core.animateFloatAsState(if (enabled) 1f else 0.35f, label = "Action")
    // beta27: a tap ripples and pops the icon, so it's clear it landed. beta53: a smaller ring, which stays inside the
    // bar's 6 dp edge instead of being cut by it.
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val view = androidx.compose.ui.platform.LocalView.current
    Column(
        Modifier.weight(1f).fillMaxHeight().tapPulse(source, pill, outset = 4.dp).liquidPress(source, 0.88f)
            .clickable(source, null, enabled = enabled, onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button) { dev.nostafobic.qefto.design.QeftoHaptics.tick(view); onClick() }
            .graphicsLayer { alpha = shown },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        QeftoIcon(icon, null, size = 22.dp, tint = if (danger) QeftoColors.Fault else QeftoColors.White, modifier = Modifier.tapPop(source))
        QeftoText(label, style = Qefto.type.caption, color = if (danger) QeftoColors.Fault else QeftoColors.Silver, maxLines = 1)
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SortBar(sort: FileSort, onSort: (FileSort) -> Unit, selecting: Boolean, onSelecting: (Boolean) -> Unit, newFolder: (() -> Unit)?,
    tools: List<ExplorerTool> = emptyList()) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s),
        itemVerticalAlignment = Alignment.CenterVertically) {
        listOf("name" to "Name", "size" to "Size", "date" to "Date", "type" to "Type").forEach { (key, label) ->
            val active = sort.by == key
            GlassChoiceChip(if (active) "$label ${if (sort.descending) "↓" else "↑"}" else label, active,
                { onSort(if (active) sort.copy(descending = !sort.descending) else FileSort(key, key == "size" || key == "date")) })
        }
        GlassChoiceChip(if (selecting) "Done" else "Select", selecting, { onSelecting(!selecting) })
        if (newFolder != null) GlassIconButton(R.drawable.ic_folder_add, "New folder", newFolder, tint = QeftoColors.Muted)
        tools.forEach { GlassIconButton(it.icon, it.label, it.onClick, tint = QeftoColors.Muted) }
    }
}


@Composable
internal fun MenuRow(@DrawableRes icon: Int, text: String, onClick: () -> Unit) = MenuRow(icon, text, false, onClick)

@Composable
internal fun MenuRow(@DrawableRes icon: Int, text: String, danger: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.control)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).qeftoClickable(label = text, depth = QeftoMotion.PressDepthLarge, shape = shape, onClick = onClick)
        .padding(horizontal = QeftoSpace.s),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
        QeftoIcon(icon, null, size = 20.dp, tint = if (danger) QeftoColors.Fault else QeftoColors.Silver)
        QeftoText(text, style = Qefto.type.body, color = if (danger) QeftoColors.Fault else QeftoColors.White)
    }
}

@Composable
internal fun NameDialog(title: String, initial: String, action: String, dismiss: () -> Unit, taken: (String) -> String? = { null }, done: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    // rc26: a name already used next to it says so as it's typed, and can't be chosen.
    val clash = name.trim().takeIf { it.isNotEmpty() && it != initial.trim() }?.let(taken)
    GlassDialog(dismiss, title, actions = {
        GlassButton("Cancel", dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(action, { done(name) }, kind = ButtonKind.Primary, enabled = name.isNotBlank() && '/' !in name && clash == null)
    }) {
        GlassField(name, { name = it.take(200) }, Modifier.fillMaxWidth(), placeholder = "Name")
        clash?.let { dev.nostafobic.qefto.design.ErrorNote(it) }
    }
}

/**
 * rc2 (owner's item-1 loophole C: after a refresh, or a change from another phone, a selection kept things that were
 * gone, so its count and Select all were off): whenever the list behind a selection changes, picks no longer in
 * [present] are dropped. Nothing happens while the list is still loading (null).
 */
@Composable
internal fun <T> PruneSelection(selected: androidx.compose.runtime.snapshots.SnapshotStateList<T>, present: Collection<T>?) {
    androidx.compose.runtime.LaunchedEffect(present) {
        if (present != null && selected.isNotEmpty()) { val keep = present.toHashSet(); selected.retainAll { it in keep } }
    }
}

@Composable
internal fun ConfirmDelete(count: Int, dismiss: () -> Unit,
    note: String = "They're removed from the phone for good. Folders are deleted with everything in them.", confirm: () -> Unit) {
    GlassDialog(dismiss, if (count == 1) "Delete this?" else "Delete $count items?", actions = {
        GlassButton("Cancel", dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Delete", confirm, kind = ButtonKind.Danger)
    }) { Note(note) }
}

