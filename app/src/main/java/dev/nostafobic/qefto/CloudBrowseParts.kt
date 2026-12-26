// Cloud › the explorer's pieces: rows, video cards, sorting, new folder, the folder picker,
// what a selection holds, Save's note. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.text.format.DateUtils
import android.text.format.Formatter
import dev.nostafobic.qefto.design.agoText
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.PhoneFiles
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.takenNote
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.deleteMany
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.keepSharpPreview
import dev.nostafobic.qefto.cloud.makeFolder
import dev.nostafobic.qefto.cloud.safeImage
import dev.nostafobic.qefto.cloud.thumbnail
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.StatusTone
import dev.nostafobic.qefto.design.ToggleRow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The date a cloud file shows and sorts by: when the file itself last changed, else when it was uploaded. */
internal fun cloudDate(node: CloudNode) = if (node.modified > 0) node.modified else node.at

/** The same kinds as the Files side's (for icons and the Type order). */
internal fun cloudKind(node: CloudNode) = if (node.folder) dev.nostafobic.qefto.files.FileKind.Folder else PhoneFiles.kind(node.name, node.mime)

/** Sorted like the Files side (PhoneFiles.sorted): folders first, then by the chosen order; a folder's size is its item count. */
internal fun sortCloud(nodes: List<CloudNode>, sort: FileSort, counts: Map<String, Int>): List<CloudNode> {
    fun size(n: CloudNode) = if (n.folder) (counts[n.id] ?: 0).toLong() else n.size
    val order = when (sort.by) {
        "size" -> compareBy<CloudNode> { size(it) }
        "date" -> compareBy { cloudDate(it) }
        "type" -> compareBy<CloudNode> { cloudKind(it).ordinal }.thenBy { it.name.substringAfterLast('.', "").lowercase(java.util.Locale.US) }
        else -> compareBy { it.name.lowercase(java.util.Locale.ROOT) }
    }
    return nodes.sortedWith(compareBy<CloudNode> { !it.folder }.then(if (sort.descending) order.reversed() else order))
}

/** How big a selection is, folders with everything in them. */
/**
 * rc2 (owner's item-1 loophole A: Save and Share skipped the folders in a selection): the files of [chosen], each with
 * the folders between the chosen folder and it (the chosen folder's own name first), so a saved folder keeps its
 * shape on the phone. A chosen file has no folders.
 */
/** rc2: the most cloud files Share downloads for one share sheet. */
internal const val SHARE_LIMIT = 100

internal fun cloudFilesOf(index: CloudIndex?, chosen: List<CloudNode>): List<Pair<CloudNode, List<String>>> {
    index ?: return chosen.filter { !it.folder }.map { it to emptyList() }
    val seen = HashSet<String>()
    return chosen.flatMap { pick ->
        if (!pick.folder) listOf(pick to emptyList())
        else index.descendants(pick.id).mapNotNull { index.get(it) }.filter { !it.folder }.map { file ->
            val folders = index.path(file.parent)
            file to folders.drop(folders.indexOfFirst { it.id == pick.id }.coerceAtLeast(0)).map { it.name }
        }
    }.filter { seen.add(it.first.id) }
}

internal fun selectionBytes(index: CloudIndex?, ids: List<String>): Long {
    index ?: return 0
    val chosen = ids.mapNotNull { index.get(it) }
    val folders = chosen.filter { it.folder }.map { it.id }
    val files = chosen.filter { !it.folder }.sumOf { it.size }
    if (folders.isEmpty()) return files
    return files + index.all().filter { n -> !n.folder && folders.any { f -> index.isInside(n.parent, f) } }.sumOf { it.size }
}

/** A cloud file or folder: the explorer kit's row, with the cloud's one mark (not encrypted). */
@Composable
internal fun CloudEntryRow(node: CloudNode, items: Int, space: CloudSpace, selecting: Boolean, selected: Boolean, onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null, thumb: (suspend () -> Bitmap?)? = null, bounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    detail: String? = null, opening: Opening? = null) {
    val context = LocalContext.current
    val described = entryDetail(context, node.folder, if (node.folder) items.toLong() else node.size, cloudDate(node))
    ExplorerRow(node.name, detail ?: described, fileKindIcon(cloudKind(node)), node.folder, selecting, selected, onClick, onLongClick,
        thumbKey = node.id to node.thumb, thumb = thumb, bounds = bounds, description = described, opening = opening) {
        if (space == CloudSpace.Cloud && !node.encrypted) QeftoIcon(R.drawable.ic_lock_open_rot, tr("Not encrypted"), size = 14.dp, tint = QeftoColors.Caution)
    }
}

/**
 * A cloud photo for Qefto's own viewer, the same from the explorer and from Search (2.2.1: Search handed it to another
 * app). It opens on its preview and gets sharp once it's down. [save]: what Save does there; the Safe has none, nor
 * another app.
 */
internal fun cloudPhoto(context: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, cloud: Cloud, node: CloudNode, space: CloudSpace,
    toast: dev.nostafobic.qefto.design.ToastState, key: String = node.id, save: () -> Unit): ViewerItem {
    val safe = space == CloudSpace.Safe
    return ViewerItem(key, node.name, cloudDate(node),
        load = { max ->
            if (safe) cloud.safeImage(node)
            else withContext(Dispatchers.IO) {
                val file = cloud.fetchToCache(node, space)
                // beta91: a photo with an old, small preview gets a sharp one kept on this phone. 2.2.1: once the
                // photo is on screen; it was made first, and the photo waited for it.
                decodePicture(file, max).also { cloud.scope.launch { cloud.keepSharpPreview(node, file) } }
            }
        },
        preview = { cloud.thumbnail(node, space) },
        // 2.2.1: it's said when the photo has to come first, and when it can't.
        openElsewhere = if (safe) null else ({
            scope.launch {
                val coming = launch { kotlinx.coroutines.delay(250); toast.show(tr("Getting {} ready…", node.name)) }
                runCatching { cloud.fetchToCache(node, space) }.also { coming.cancel() }
                    .onSuccess { openElsewhere(context, GrabFiles.uriFor(context, it), node.name) }
                    .onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message?.let(::told) ?: tr("Couldn't open {}.", node.name), error = true) }
            }
        }),
        save = save.takeIf { !safe },
        // 2.2.1: the cloud's answer is waited for; the photo left as if deleted, also without internet.
        delete = {
            kotlinx.coroutines.suspendCancellableCoroutine { answer ->
                cloud.deleteMany(listOf(node.id), space) { gone, stopped -> if (answer.isActive) answer.resumeWith(Result.success(if (stopped) null else gone == 1)) }
            }
        },
    )
}

/** Picks a cloud folder to move into (beta34), like the Files side's: open folders, go up, make a new one. */
@Composable
internal fun CloudFolderPicker(cloud: Cloud, space: CloudSpace, moving: List<String>, start: String, dismiss: () -> Unit,
    title: String = tr("Move to"), across: Boolean = false, pick: (String) -> Unit) {
    val index = cloud.engineFor(space)?.index ?: return
    val version by cloud.version.collectAsState()
    val toast = LocalToast.current
    var at by remember { mutableStateOf(start.takeIf { it == CloudIndex.ROOT || index.get(it)?.folder == true } ?: CloudIndex.ROOT) }
    var creating by remember { mutableStateOf(false) }
    val folders = remember(at, version) { index.children(at).filter { it.folder && it.id !in moving }.sortedBy { it.name.lowercase() } }
    val path = remember(at, version) { index.path(at) }
    val root = if (space == CloudSpace.Safe) tr("Safe") else tr("Cloud Explorer")
    // A folder can't go inside itself.
    val blocked = moving.any { id -> index.get(id)?.folder == true && index.isInside(at, id) && at != CloudIndex.ROOT }
    val nodes = remember(moving) { moving.mapNotNull { index.get(it) } }
    GlassDialog(dismiss, title, actions = {
        GlassButton(tr("Cancel"), dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(if (across) tr("Here") else tr("Move here"), { pick(at) }, kind = ButtonKind.Primary, enabled = !blocked)
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            if (at != CloudIndex.ROOT) GlassIconButton(R.drawable.ic_chevron_back, tr("Up"), { at = path.dropLast(1).lastOrNull()?.id ?: CloudIndex.ROOT })
            Column(Modifier.weight(1f)) {
                QeftoText(path.lastOrNull()?.name ?: root, style = Qefto.type.headline, maxLines = 1)
                Note(path.joinToString(" / ") { it.name }.ifBlank { tr("Top") })
            }
            GlassIconButton(R.drawable.ic_folder_add, tr("New folder"), { creating = true }, tint = QeftoColors.Muted)
        }
        // beta88: from the Safe, a folder that keeps files as they are would store them unencrypted.
        val warning = when {
            space != CloudSpace.Cloud -> ""
            across -> if (index.encrypts(at)) "" else tr("Files here are stored as they are, not encrypted.")
            nodes.any { !it.folder && index.encrypts(at) != it.encrypted } -> tr("Files keep how they were uploaded: encrypted ones stay encrypted, others stay as they are. Upload again to change that.")
            else -> ""
        }
        NoteUnder(warning, StatusTone.Warning) {
            Box(Modifier.fillMaxWidth().height(300.dp)) {
                if (folders.isEmpty()) Note(if (across) tr("No folders inside. Tap Here to put them here.") else tr("No folders inside. Tap Move here to put them here."))
                else androidx.compose.foundation.lazy.rememberLazyListState().let { rows ->
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().softEdges(rows), state = rows) {
                        items(folders, key = { it.id }) { f -> MenuRow(R.drawable.ic_folder, f.name) { at = f.id } }
                    }
                }
            }
        }
    }
    if (creating) NameDialog(tr("New folder"), "", tr("Create"), { creating = false }, taken = { cloudNameTaken(index, at, it) }) { name ->
        creating = false
        cloud.makeFolder(at, name.trim(), index.encrypts(at), space) { error -> if (error != null) toast.show(told(error), error = true) }
    }
}

@Composable
internal fun NewFolderDialog(parentEncrypted: Boolean, safe: Boolean, dismiss: () -> Unit, taken: (String) -> String? = { null }, create: (String, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var encrypted by rememberSaveable { mutableStateOf(parentEncrypted) }
    // rc26 (owner: "it allows the user to create multiple folders with the same name"): said as it's typed.
    val clash = name.trim().takeIf { it.isNotEmpty() }?.let(taken)
    GlassDialog(dismiss, tr("New folder"), actions = {
        GlassButton(tr("Cancel"), dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Create"), { create(name, safe || encrypted) }, kind = ButtonKind.Primary, enabled = name.isNotBlank() && clash == null)
    }) {
        NoteUnder(clash.orEmpty()) { GlassField(name, { name = it.take(120) }, Modifier.fillMaxWidth(), placeholder = tr("Folder name")) }
        if (!safe) NoteUnder(if (encrypted) "" else tr("Files in this folder are uploaded as they are. Anyone who gets into your Telegram account, and Telegram itself, can see them, and you can open them in Telegram's own apps. The folder's name stays private."), StatusTone.Warning) {
            ToggleRow(tr("Encrypt files in this folder"), tr("Recommended. Can't be changed later."), encrypted, { encrypted = it })
        }
    }
}

/** rc26: what the naming dialogs say when [name] is already used in [parent] of [index] (null: it's free). */
internal fun cloudNameTaken(index: CloudIndex?, parent: String, name: String, except: String? = null): String? =
    index?.taken(parent, CloudOp.cleanName(name), except)?.let(::takenNote)?.let(::told)

/** beta50: a cloud video as the Library's card: its preview, resolution and length from what was saved with it. */
@Composable
internal fun CloudVideoCard(cloud: Cloud, node: CloudNode, space: CloudSpace, modifier: Modifier, selected: Boolean?, onClick: () -> Unit, onHold: (() -> Unit)?,
    group: VideoGroups.Entry.Group<CloudNode>? = null) {
    val context = LocalContext.current
    val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, node.id, node.thumb) {
        value = if (node.thumb == null) null else runCatching { cloud.thumbnail(node, space, PreviewSize.Half) }.getOrNull()?.asImageBitmap()
    }
    val title = group?.title ?: node.name.substringBeforeLast('.')
    // beta89: how far you got in it (never for the Safe's videos, which aren't remembered).
    val memory by dev.nostafobic.qefto.PlaybackMemory.version.collectAsState()
    val watched = remember(node.name, node.durationMs, memory, space) {
        if (space == CloudSpace.Safe || group != null) 0f
        else dev.nostafobic.qefto.PlaybackMemory.forFile(context, node.name, node.durationMs)?.let { if (it.finished) 1f else it.progress } ?: 0f
    }
    // beta91: a series or set of movies: its count, and the stacked edge behind.
    if (group != null) {
        VideoTile(title, note = num(Formatter.formatShortFileSize(context, group.items.sumOf { it.size })), thumb = thumb, modifier = modifier,
            corner = tr("{} videos", group.items.size), stacked = true, selected = selected, label = tr("Open {}", title), longLabel = tr("Select"), onClick = onClick, onHold = onHold)
        return
    }
    VideoTile(title, watched = watched, note = listOf(num(Formatter.formatShortFileSize(context, node.size)), agoText(cloudDate(node))).joinToString(" · "),
        thumb = thumb, modifier = modifier, resolution = resolutionLabel(node.width, node.height), corner = if (node.durationMs > 0) mediaClock(node.durationMs) else null,
        selected = selected, longLabel = tr("Select"), onClick = onClick, onHold = onHold)
}


/** beta95: a cloud video as the Library's item (its address streams from the cloud), for Continue watching. */
internal fun cloudLibraryItem(space: CloudSpace, node: CloudNode, account: String) = LibraryItem(
    dev.nostafobic.qefto.cloud.CloudStreams.uri(space, node, account), node.name,
    node.mime.takeIf { it.startsWith("video/") } ?: "video/*", node.size, cloudDate(node), "Cloud",
    node.width, node.height, node.durationMs)

/**
 * rc7: what a finished [Cloud.saveAll] says, and whether it's an error; null says nothing (every file was stopped by
 * the user, which is no failure). Only a real failure is an error.
 */
internal fun savedNote(r: Cloud.SaveReport, where: String): Pair<String, Boolean>? = when {
    r.saved + r.stopped < r.total -> (if (r.total == 1) r.error?.let(::told) ?: tr("Couldn't save it.") else tr("Saved {} of {}", r.saved, r.total)) to true
    r.saved == 0 -> null
    r.stopped > 0 -> tr("Saved {} to {} / Cloud; you stopped {}", r.saved, where, r.stopped) to false
    r.already == r.total -> tr("Already on your phone, in {} / Cloud", where) to false
    r.already > 0 -> tr("Saved to {} / Cloud ({} were already there)", where, r.already) to false
    else -> tr("Saved to {} / Cloud", where) to false
}
