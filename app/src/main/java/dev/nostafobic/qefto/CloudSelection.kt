// Cloud › a selection's bars and actions (Save, Move, Share, Delete, More), shared by the explorer and Search.
// Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.deleteMany
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.location
import dev.nostafobic.qefto.cloud.moveMany
import dev.nostafobic.qefto.cloud.rename
import dev.nostafobic.qefto.cloud.saveAll
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.MenuItem
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.dateTimeText
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.launch

/**
 * A cloud selection's tools (beta22/beta34; rc38, N-312: shared with Search, so a result held there can do whatever a
 * folder's selection can): while [selecting], the top bar shows how many and how big with Select all, and the tab bar
 * becomes Save, Move, Share, Delete and More (Open in another app, Rename, albums, the Safe, another account, Star,
 * Details, Invert selection), with the dialogs they open.
 *
 * [selected] holds node ids of [cloud]'s [space]; [stop] ends selecting. Select all and Invert cover [shown] (what the
 * page shows). Move's folder picker starts at [here]. On an album's page ([album]) More can take pictures out of it.
 * [moveToSafe] is called when the Safe is locked or not set up (the page then opens it with the picks waiting);
 * [openElsewhere] opens one file in another app. [extra] adds the page's own items to More, before Details.
 */
@Composable
internal fun CloudSelectionTools(
    cloud: Cloud, prefs: Preferences, space: CloudSpace,
    selecting: Boolean, selected: SnapshotStateList<String>, stop: () -> Unit,
    shown: List<CloudNode>, here: String,
    moveToSafe: (List<String>) -> Unit, openElsewhere: (CloudNode) -> Unit,
    album: String? = null, extra: List<MenuItem> = emptyList(),
) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val safe = space == CloudSpace.Safe
    val version by cloud.version.collectAsState()
    val index = cloud.engineFor(space)?.index
    val albumSet by dev.nostafobic.qefto.photos.PhotoAlbums.albums.collectAsState()
    val albumsWork by dev.nostafobic.qefto.photos.PhotoAlbums.cloud.work.collectAsState()
    val cloudStars by cloud.stars.ids.collectAsState()
    val accountIds = rememberAccounts()
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var more by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CloudNode?>(null) }
    var details by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<List<CloudNode>>(emptyList()) }
    var across by remember { mutableStateOf<List<String>>(emptyList()) }
    var movingTo by remember { mutableStateOf(false) }
    // rc34 (N-308, suggestion 2): Move or Copy to another account.
    var sending by remember { mutableStateOf<SendRequest?>(null) }
    fun nodes(): List<CloudNode> = selected.mapNotNull { index?.get(it) }
    val picks = selected.toList()
    val bytes = remember(picks, version) { if (picks.isEmpty()) null else selectionBytes(index, picks) }
    // The bars below are set once when selecting starts; these keep what they show current.
    val shownBytes by rememberUpdatedState(bytes)
    // beta94 (owner: selecting all inside a series deleted the videos outside it too): Select all and Invert cover what
    // the page shows, so inside a group only that group's videos.
    val shownEntries by rememberUpdatedState(shown)
    // beta27: what an action did flies to where it shows: transfers to the Backup tab.
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current

    fun save(picks: List<CloudNode>) {
        // rc2: chosen folders are saved with everything in them, as folders under Cloud.
        val files = cloudFilesOf(index, picks)
        if (files.isEmpty()) { toast.show(tr("Nothing to save: the folders are empty.")); return }
        stop()
        fly.fly(R.drawable.ic_download, "tab:cloud-backup")
        toast.show(if (files.size == 1) tr("Saving {}", files[0].first.name) else tr("Saving {} files", files.size))
        // rc7: the cloud runs the saves (leaving this screen doesn't end them as "Saved 0 of 1"); a stop isn't an error.
        val where = prefs.destination.label
        cloud.saveAll(files, prefs.destination, space) { r -> savedNote(r, where)?.let { (text, error) ->
            if (!error && r.stopped == 0) dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
            toast.show(text, error = error)
        } }
    }
    /** Share needs the files on the phone: they're downloaded first (to QEFTO's cache), then handed to the share sheet. */
    fun share(picks: List<CloudNode>) {
        // rc2: chosen folders share what's in them; each file is downloaded first, so not too many at once.
        val files = cloudFilesOf(index, picks).map { it.first }
        if (files.isEmpty()) { toast.show(tr("Nothing to share: the folders are empty.")); return }
        if (files.size > SHARE_LIMIT) { toast.show(tr("That's {} files: share up to {} at once, or Save them.", files.size, SHARE_LIMIT), error = true); return }
        stop()
        toast.show(if (files.size == 1) tr("Getting {} ready…", files[0].name) else tr("Getting {} files ready…", files.size))
        scope.launch {
            val ready = files.mapNotNull { node -> runCatching { cloud.fetchToCache(node, space) }.getOrNull()?.let { it to node.name } }
            if (ready.isEmpty()) { toast.show(tr("Couldn't download them to share."), error = true); return@launch }
            val uris = ArrayList(ready.map { GrabFiles.uriFor(context, it.first) })
            val intent = if (uris.size == 1) android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_STREAM, uris[0]).setType(GrabFiles.mimeType(ready[0].second))
                else android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris).setType("*/*")
            // 2.2.1: some that couldn't be had were left out, and a sheet that didn't open was no news either.
            if (ready.size < files.size) toast.show(tr("{} of {} files couldn't be downloaded, so they're left out.", files.size - ready.size, files.size), error = true)
            runCatching {
                context.startActivity(android.content.Intent.createChooser(intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), tr("Share"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { toast.show(tr("Couldn't share them. Try fewer at once."), error = true) }
        }
    }

    // The selection takes over the top bar and the tab bar, as on the Files side.
    val bars = dev.nostafobic.qefto.ui.shell.LocalShellBars.current
    DisposableEffect(selecting) {
        if (selecting) {
            bars.top = {
                val list = shownEntries
                SelectionTop(selected.size, shownBytes, list.isNotEmpty() && selected.size == list.size, close = { stop() }, toggleAll = {
                    if (selected.size == list.size) selected.clear() else { selected.clear(); selected.addAll(list.map { it.id }) }
                    dev.nostafobic.qefto.design.QeftoHaptics.select(view)
                })
            }
            bars.bottom = {
                SelectionBar(selected.isNotEmpty(), listOfNotNull(
                    SelectionKey(R.drawable.ic_download, if (safe) tr("Save copy") else tr("Save")) {
                        val list = nodes()
                        when {
                            list.isEmpty() -> toast.show(tr("Pick files or folders to save."))
                            safe -> exporting = list
                            else -> save(list)
                        }
                    },
                    SelectionKey(R.drawable.ic_move, tr("Move")) { moving = true },
                    if (safe) null else SelectionKey(R.drawable.ic_share, tr("Share")) {
                        val list = nodes()
                        if (list.isEmpty()) toast.show(tr("Pick files or folders to share.")) else share(list)
                    },
                    SelectionKey(R.drawable.ic_trash, tr("Delete"), danger = true) { deleting = selected.toList() },
                    SelectionKey(R.drawable.ic_more, tr("More")) { more = true },
                ))
            }
        }
        val leave = bars.leaving(selecting)
        onDispose { leave() }
    }

    if (deleting.isNotEmpty()) {
        val list = deleting.mapNotNull { index?.get(it) }
        ConfirmDelete(list.size, { deleting = emptyList() },
            note = when {
                safe -> tr("They're removed from the Safe for good. Folders are deleted with everything in them.")
                album != null -> tr("They're deleted from your Telegram for good, not only from this album. To keep them, use More → Remove from album.")
                else -> tr("They're deleted from your Telegram for good. Folders are deleted with everything in them.")
            }) {
            // 2.0.1 part 2 (owner, item 3): one job, shown with its progress and Cancel (deleting many is slow on purpose).
            val ids = list.map { it.id }
            cloud.deleteMany(ids, space) { gone, stopped ->
                if (!stopped && gone == ids.size) dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
                toast.show(when {
                    stopped -> if (gone == 0) tr("Deleting stopped") else tr("Deleting stopped · {} deleted", gone)
                    gone == ids.size -> tr("Deleted")
                    else -> tr("Deleted {} of {}", gone, ids.size)
                }, error = !stopped && gone < ids.size)
            }
            deleting = emptyList(); stop()
        }
    }
    if (more) {
        val one = selected.singleOrNull()?.let { index?.get(it) }
        dev.nostafobic.qefto.design.GlassMenu(listOfNotNull(
            one?.takeIf { !it.folder }?.let { node -> MenuItem(R.drawable.ic_eye, tr("Open in another app")) { stop(); openElsewhere(node) } },
            one?.let { node -> MenuItem(R.drawable.ic_edit, tr("Rename")) { renaming = node } },
            // rc2 (owner's item-1 loophole B): in an album, pictures can leave it without being deleted.
            if (album != null) MenuItem(R.drawable.ic_close, tr("Remove from album")) {
                val ids = selected.toList()
                dev.nostafobic.qefto.photos.PhotoAlbums.remove(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud, ids)
                stop(); dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
                toast.show(if (ids.size == 1) tr("Removed from {}; it's still in your cloud", albumSet.label(album)) else tr("Removed {} from {}; they're still in your cloud", ids.size, albumSet.label(album)))
            } else null,
            // beta77: with the cloud's albums on, photos and videos can be put in another album (or a new one).
            if (!safe && albumsWork != dev.nostafobic.qefto.photos.PhotoAlbums.Work.Off && nodes().any { it.kind == CloudNode.Kind.Image })
                MenuItem(R.drawable.ic_albums, tr("Move to album")) { movingTo = true } else null,
            // beta88 (owner): files and folders move between the cloud and the Safe (down to this phone, up with the other key).
            MenuItem(if (safe) R.drawable.ic_cloud_upload else R.drawable.ic_lock_folder, if (safe) tr("Move to the cloud") else tr("Move to the Safe")) {
                val ids = selected.toList()
                when {
                    safe || cloud.engineFor(CloudSpace.Safe) != null -> across = ids
                    else -> {
                        stop()
                        toast.show(if (cloud.safe.value == SafePhase.NotSetUp) tr("Set up the Safe first; then pick where they go.") else tr("Unlock the Safe; then pick where they go."))
                        moveToSafe(ids)
                    }
                }
            },
            // rc34 (N-308, suggestion 2): with two or more accounts, the cloud's files and folders go to another one
            // (not the Safe's: they stay behind its own lock).
            if (!safe && accountIds.size > 1) MenuItem(R.drawable.ic_swap, otherAccountLabel(copy = false, cloud, accountIds)) {
                sending = SendRequest(selected.toList(), copy = false)
            } else null,
            if (!safe && accountIds.size > 1) MenuItem(R.drawable.ic_copy, otherAccountLabel(copy = true, cloud, accountIds)) {
                sending = SendRequest(selected.toList(), copy = true)
            } else null,
            // beta97: star the folders picked (not in the Safe).
            nodes().filter { it.folder }.takeIf { it.isNotEmpty() && !safe }?.let { folders ->
                val all = folders.all { it.id in cloudStars }
                MenuItem(if (all) R.drawable.ic_star_filled else R.drawable.ic_star, if (all) tr("Remove star") else tr("Star")) {
                    folders.forEach { cloud.stars.set(it.id, !all) }
                    stop(); toast.show(if (all) tr("Stars removed") else tr("Starred: on the Cloud's home"))
                }
            },
        ) + extra + listOf(
            MenuItem(R.drawable.ic_info, tr("Details")) { details = true },
            MenuItem(R.drawable.ic_invert, tr("Invert selection")) {
                val now = shownEntries.map { it.id }.filter { it !in selected.asSet() }
                selected.clear(); selected.addAll(now); dev.nostafobic.qefto.design.QeftoHaptics.select(view)
            },
        ), onDismiss = { more = false })
    }
    sending?.let { request -> SendToAccount(cloud, request, close = { sending = null }, started = { stop() }) }
    if (across.isNotEmpty()) MoveAcross(cloud, across, space, if (safe) CloudSpace.Cloud else CloudSpace.Safe, close = { across = emptyList() }, started = { stop() })
    if (movingTo) MoveToAlbumMenu(album, { movingTo = false }) { key ->
        movingTo = false
        val media = nodes().filter { it.kind == CloudNode.Kind.Image }.map { it.id }
        dev.nostafobic.qefto.photos.PhotoAlbums.move(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud, media, key)
        stop()
        dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
        toast.show(if (media.size == 1) tr("Moved to {}", albumSet.label(key)) else tr("Moved {} to {}", media.size, albumSet.label(key)))
    }
    if (moving) {
        val ids = selected.toList()
        CloudFolderPicker(cloud, space, ids, here, { moving = false }) { target ->
            moving = false
            val list = ids.mapNotNull { index?.get(it) }.filter { it.parent != target }
            stop()
            val name = if (target == CloudIndex.ROOT) (if (safe) tr("Safe") else tr("Cloud Explorer")) else index?.get(target)?.name.orEmpty()
            if (list.isEmpty()) toast.show(tr("Already there"))
            else cloud.moveMany(list.map { it.id }, target, name, space) { moved, stopped ->
                if (!stopped && moved == list.size) dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
                toast.show(when {
                    stopped -> tr("Moving stopped")
                    moved == list.size -> tr("Moved to {}", name)
                    list.size == 1 -> tr("Couldn't move {}.", list[0].name)
                    else -> tr("Moved {} of {}. Some couldn't be moved there.", moved, list.size)
                }, error = !stopped && moved < list.size)
            }
        }
    }
    renaming?.let { node ->
        NameDialog(tr("Rename"), node.name, tr("Rename"), { renaming = null }, taken = { cloudNameTaken(index, node.parent, it, except = node.id) }) { name ->
            renaming = null
            cloud.rename(node.id, name.trim(), space) { error -> if (error != null) toast.show(told(error), error = true) }; stop()
        }
    }
    if (details) {
        val list = nodes()
        GlassDialog({ details = false }, if (list.size == 1) tr("Details") else tr("{} items", list.size), actions = { GlassButton(tr("Done"), { details = false }, kind = ButtonKind.Primary) }) {
            val folders = list.count { it.folder }
            QeftoText(listOfNotNull(
                (list.size - folders).takeIf { it > 0 }?.let { if (it == 1) tr("1 file") else tr("{} files", it) },
                folders.takeIf { it > 0 }?.let { if (it == 1) tr("1 folder") else tr("{} folders", it) },
                bytes?.let { num(Formatter.formatFileSize(context, it)) },
            ).joinToString(" · "))
            list.singleOrNull()?.let { one ->
                Note(cloud.location(space, one).let { trAs("In $it", tr("Now in {}", it)) })
                if (one.modified > 0) Note(tr("Changed {}", dateTimeText(context, one.modified)))
                if (one.at > 0) Note(tr("Uploaded {}", dateTimeText(context, one.at)))
                if (!one.folder) Note(one.mime.ifBlank { PhoneFiles.mimeOf(one.name) }.ifBlank { tr("Unknown type") })
                if (!safe) Note(if (one.encrypted) tr("Encrypted on this phone before upload") else tr("Not encrypted: stored as it is"), if (one.encrypted) QeftoColors.Muted else QeftoColors.Caution)
            } ?: list.map { it.parent }.distinct().let { places -> Note(if (places.size == 1) cloud.location(space, list[0]).let { trAs("In $it", tr("Now in {}", it)) } else tr("In {} places", places.size)) }
        }
    }
    if (exporting.isNotEmpty()) GlassDialog({ exporting = emptyList() }, tr("Save copies to the phone?"), actions = {
        GlassButton(tr("Cancel"), { exporting = emptyList() }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Save copies"), { val files = exporting; exporting = emptyList(); save(files) }, kind = ButtonKind.Primary)
    }) { Note(tr("The copies are decrypted and saved in {} / Cloud, where other apps can see them. The files stay in the Safe too.", prefs.destination.label)) }
}
