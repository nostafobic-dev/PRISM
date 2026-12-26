// Cloud › the explorer (CloudBrowse): a folder's rows, selection, menus, open and play.
// Its smaller pieces are in CloudBrowseParts.kt. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.FileSort
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import dev.nostafobic.qefto.design.partSlide
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.cover
import dev.nostafobic.qefto.cloud.delete
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.keepSharpPreview
import dev.nostafobic.qefto.cloud.makeFolder
import dev.nostafobic.qefto.cloud.refresh
import dev.nostafobic.qefto.cloud.safeImage
import dev.nostafobic.qefto.cloud.save
import dev.nostafobic.qefto.cloud.saveAll
import dev.nostafobic.qefto.cloud.thumbnail
import dev.nostafobic.qefto.cloud.warmConnection
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/**
 * A cloud folder, a kind of file, or the Safe, as the Files side's sortable list with selection (beta34). Hold a row
 * (or tap Select) to pick; the top bar shows how many and how big, the tab bar becomes Save, Move, Share, Delete and
 * More (Open in another app, Rename, Details, Invert selection). Photos & videos is the photo grid.
 */
@Composable
internal fun CloudBrowse(cloud: Cloud, prefs: Preferences, space: CloudSpace, place: String, open: (String) -> Unit, up: () -> Unit,
    moveToSafe: (List<String>) -> Unit = {}) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val safe = space == CloudSpace.Safe
    val version by cloud.version.collectAsState()
    val index = cloud.engineFor(space)?.index
    // rc33 (N-305 Part B): the account chip in the title, in the cloud (the Safe is behind its own lock).
    val chip = if (space == CloudSpace.Cloud) accountChip() else null
    val folderId = place.removePrefix("dir:").takeIf { place.startsWith("dir:") }
    val kind = place.removePrefix("kind:").takeIf { place.startsWith("kind:") }
    // beta77: an album's photos and videos ("album:<key>"; never in the Safe).
    val album = place.removePrefix(ALBUM_PLACE).takeIf { place.startsWith(ALBUM_PLACE) && !safe }
    val albumsVersion by dev.nostafobic.qefto.photos.PhotoAlbums.cloud.version.collectAsState()
    val albumSet by dev.nostafobic.qefto.photos.PhotoAlbums.albums.collectAsState()
    // A folder deleted on another phone: go back up.
    val gone = folderId != null && folderId != CloudIndex.ROOT && index != null && index.get(folderId) == null
    LaunchedEffect(gone) { if (gone) up() }
    var sortKey by rememberSaveable(place) { mutableStateOf(prefs.fileSort) }
    val sort = FileSort.of(sortKey)
    val counts = remember(version, space) { index?.all()?.groupingBy { it.parent }?.eachCount().orEmpty() }
    val entries = remember(version, place, sortKey, space, if (album != null) albumsVersion else 0) {
        val raw = when {
            index == null -> emptyList()
            folderId != null -> index.children(folderId)
            kind != null -> index.all().filter { !it.folder && kindOf(it) == kind }
            album != null -> index.all().filter { !it.folder && it.kind == CloudNode.Kind.Image && dev.nostafobic.qefto.photos.PhotoAlbums.cloud.albumOf(it.id) == album }
            else -> emptyList()
        }
        sortCloud(raw, sort, counts)
    }
    val path = remember(version, folderId, space) { folderId?.let { index?.path(it) }.orEmpty() }
    val title = when {
        kind != null -> tr(CLOUD_KINDS.firstOrNull { it.first == kind }?.second ?: "Files")
        album != null -> albumSet.label(album)
        folderId == CloudIndex.ROOT -> if (safe) tr("Safe") else tr("Cloud Explorer")
        else -> path.lastOrNull()?.name ?: if (safe) tr("Safe") else tr("Cloud Explorer")
    }
    val summary = if (entries.isEmpty()) tr("Empty")
        else num(Formatter.formatShortFileSize(context, entries.filter { !it.folder }.sumOf { it.size })).let { size -> if (entries.size == 1) tr("1 item · {}", size) else tr("{} items · {}", entries.size, size) }
    val encrypted = safe || folderId == null || (index?.encrypts(folderId) ?: true)
    // beta35: a list with songs or videos opens the connection to Telegram's file servers, so the first one starts sooner.
    val firstMedia = entries.firstOrNull { it.kind == CloudNode.Kind.Audio || it.kind == CloudNode.Kind.Video }
    LaunchedEffect(firstMedia?.id) { firstMedia?.let { cloud.warmConnection(space, it) } }

    var selecting by rememberSaveable(place) { mutableStateOf(false) }
    val selected = remember(place) { androidx.compose.runtime.mutableStateListOf<String>() }
    var newFolder by remember { mutableStateOf(false) }
    var external by remember { mutableStateOf<CloudNode?>(null) }
    // beta96: a file QEFTO can't show, waiting for a yes before it's downloaded; and whether it's on the phone already.
    var asking by remember { mutableStateOf<CloudNode?>(null) }
    var onPhone by remember { mutableStateOf<dev.nostafobic.qefto.SavedFile?>(null) }
    var safeSettings by remember { mutableStateOf(false) }
    fun stop() { selecting = false; selected.clear() }
    fun toggle(id: String) {
        if (id in selected) { selected.remove(id); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) }
        else { selected.add(id); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }
    PruneSelection(selected, if (index == null) null else entries.map { it.id })
    BackHandler(selecting) { stop() }
    // beta25: photos as the Google Photos-style grid; a picture opens growing out of its tile and lands back.
    // beta50 (owner): videos are their own kind, two to a row like the Library's.
    val grid = kind == "photos" || album != null
    val videos = kind == "videos"
    // beta91 (owner: "the group series option … should be across the app"; chose the Videos views): series and sets of
    // movies as one card, as in the Library, with the same switch (kept for the cloud) and a page per group.
    val groupPrefs = remember { context.getSharedPreferences("qefto.cloud.view", android.content.Context.MODE_PRIVATE) }
    var grouping by remember { mutableStateOf(groupPrefs.getBoolean("group", true)) }
    var openGroup by rememberSaveable(place) { mutableStateOf<String?>(null) }
    val groupEntries = remember(entries, grouping, videos) {
        if (!videos) emptyList() else if (grouping) VideoGroups.group(entries) { it.name } else entries.map { VideoGroups.Entry.Single(it) }
    }
    val shownGroup = groupEntries.firstNotNullOfOrNull { e -> (e as? VideoGroups.Entry.Group)?.takeIf { it.title == openGroup } }
    BackHandler(shownGroup != null && !selecting) { openGroup = null }
    // rc35 (N-309): hold a video or row and move to pick everything between (DragSelect.kt); photos have their grid's own.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val drag = rememberDragSelect(selected, { selecting }) {
        when {
            videos && shownGroup != null -> shownGroup.items.map { SweepEntry(it.id, listOf(it.id)) }
            videos -> groupEntries.map { e ->
                when (e) {
                    is VideoGroups.Entry.Single -> SweepEntry(e.item.id, listOf(e.item.id))
                    is VideoGroups.Entry.Group -> SweepEntry("group:" + e.title, e.items.map { it.id })
                }
            }
            else -> entries.map { SweepEntry(it.id, listOf(it.id)) }
        }
    }
    // rc6 (owner's item 10, N-251): a series opened comes in from the right, all the videos back from the left; the
    // title and tools stay, and the list keeps its place.
    val slide = dev.nostafobic.qefto.design.rememberPartSlide(shownGroup?.title) { _, to -> to != null }
    /** A group card picks or drops all of its videos at once (beta94, owner: "I can't select a video group"). */
    fun toggleGroup(ids: List<String>) {
        if (ids.all { it in selected.asSet() }) { selected.removeAll(ids.toSet()); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) }
        else { selected.addAll(ids.filter { it !in selected.asSet() }); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }
    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    // beta27: what an action did flies to where it shows: transfers to the Backup tab.
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    val here = folderId ?: CloudIndex.ROOT

    // beta51 (owner): files being fetched to open (true once they're here), so their rows show it.
    val opening = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    /** Fetches [node] (the row shows how far), then hands the file to [use]. A tap on a file already coming does nothing. */
    fun fetching(node: CloudNode, use: suspend (java.io.File) -> Unit) {
        if (node.id in opening) return
        opening[node.id] = false
        scope.launch {
            try {
                val started = android.os.SystemClock.uptimeMillis()
                val file = cloud.fetchToCache(node, space)
                // A file that had to come from the cloud shows its tick for a moment; one already here opens at once.
                if (android.os.SystemClock.uptimeMillis() - started > 250) { opening[node.id] = true; kotlinx.coroutines.delay(420) }
                use(file)
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) toast.show(e.message?.let(::told) ?: tr("Couldn't open {}.", node.name), error = true)
            } finally { opening.remove(node.id) }
        }
    }
    fun openExternally(node: CloudNode) = fetching(node) { file -> openGrowing(view, GrabFiles.uriFor(context, file), node.name, bounds[node.id]) }

    val install = rememberInstaller(own = safe)
    val viewer = rememberImageViewer()
    val page = dev.nostafobic.qefto.design.LocalPagePlace.current
    var gridTouch: MediaGridTouch? = null
    /** beta26: pictures open in QEFTO's own viewer, swiping through the others in this view. */
    fun showPictures(node: CloudNode) {
        val pictures = entries.filter { it.kind == CloudNode.Kind.Image }
        viewer.show(pictures.map { n ->
            ViewerItem(n.id, n.name, cloudDate(n),
                load = { max ->
                    if (safe) cloud.safeImage(n)
                    else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val file = cloud.fetchToCache(n, space)
                        // beta91: a photo with an old, small preview gets a sharp one kept on this phone. 2.2.1: once the
                        // photo is on screen; it was made first, and the photo waited for it.
                        decodePicture(file, max).also { cloud.scope.launch { cloud.keepSharpPreview(n, file) } }
                    }
                },
                preview = { cloud.thumbnail(n, space) },
                openElsewhere = if (safe) null else ({ scope.launch { runCatching { openElsewhere(context, GrabFiles.uriFor(context, cloud.fetchToCache(n, space)), n.name) } } }),
                save = if (safe) null else ({
                    fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                    val where = prefs.destination.label
                    cloud.saveAll(listOf(n to emptyList()), prefs.destination, space) { r -> savedNote(r, where)?.let { (text, error) -> toast.show(text, error = error) } }
                }),
                delete = { cloud.delete(n.id, space); true },
            )
        }, pictures.indexOfFirst { it.id == node.id }.coerceAtLeast(0), boundsOf = { key -> gridTouch?.boundsOf(key) ?: bounds[key] }, page = page)
    }
    fun openNode(node: CloudNode) {
        if (node.folder) { open(dirPlace(node.id)); return }
        when {
            node.kind == CloudNode.Kind.Image -> showPictures(node)
            // Apps restored from the cloud install right here (N-43).
            dev.nostafobic.qefto.files.ApkInstaller.installable(node.name) -> fetching(node) { file -> install(file, node.name.substringBeforeLast('.')) }
            // beta32/33: songs and videos stream straight from the cloud, with the others in this list as the queue.
            node.kind == CloudNode.Kind.Audio || node.kind == CloudNode.Kind.Video -> {
                val queue = entries.filter { !it.folder && it.kind == node.kind }.ifEmpty { listOf(node) }
                val start = queue.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                // 2.0.1 part 5: streaming from the cloud retires its tip.
                Tips.used(context, "stream")
                PlayerActivity.open(context, queue.map { dev.nostafobic.qefto.cloud.CloudStreams.uri(space, it, cloud.accountId) }, queue.map { it.name }, start, secure = safe)
            }
            safe -> external = node
            // beta96 (owner: "when I click on a document/file … it starts downloading the file silently. Make it ask to
            // download the file and show downloading progress in backup section"): asked first, saved in Downloads /
            // QEFTO / Cloud (where Save puts it), then opened; one already there opens at once.
            else -> scope.launch {
                onPhone = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    dev.nostafobic.qefto.GrabFiles.existing(context, prefs.destination.copy(section = "Cloud"), node.name, node.size)
                }
                asking = node
            }
        }
    }

    // N-366: grouped by day once for these files, not each time the grid is built.
    val pictures = rememberMediaGroups(cloud, space, entries, grid, grouped = sort.by == "date") {
        if (!grid) emptyList()
        else entries.map { n ->
            GridTile(n.id, cloudDate(n), n.kind == CloudNode.Kind.Video, n.name,
                if (n.durationMs > 0) mediaClock(n.durationMs) else "") { if (n.thumb != null) cloud.thumbnail(n, space) else null }
        }
    }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val touch = rememberMediaGridTouch(gridState, scope)
    gridTouch = touch
    // 2.0.1 part 5 (item 21): the picture on show stays in view behind the viewer.
    ViewerFollow(touch)
    // N-354: the tile a picture closed into no longer swells to 108 % and springs back when the page comes back; it is
    // simply there, in the frame the picture lands.
    val cloudStars by cloud.stars.ids.collectAsState()
    LaunchedEffect(cloud) { cloud.stars.load() }
    val tools = when {
        folderId == null -> emptyList()
        safe -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, tr("Add here")) { open(UPLOAD + folderId) },
            ExplorerTool(R.drawable.ic_settings, tr("Safe settings")) { safeSettings = true })
        // beta97: a folder can be starred where it is.
        folderId == CloudIndex.ROOT -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, tr("Upload here")) { open(UPLOAD + folderId) })
        else -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, tr("Upload here")) { open(UPLOAD + folderId) },
            if (folderId in cloudStars) ExplorerTool(R.drawable.ic_star_filled, tr("Starred")) { cloud.stars.set(folderId, false); toast.show(tr("Star removed")) }
            else ExplorerTool(R.drawable.ic_star, tr("Star")) { cloud.stars.set(folderId, true); toast.show(tr("Starred: it's on the Cloud's home")) })
    }
    // rc37 (owner: "put albums inside photos section"): Albums beside Photos' title (the Safe has no albums).
    val titleEnd: (@Composable () -> Unit)? = if (kind == "photos" && !safe) ({ AlbumsTitleButton(title, { open(ALBUMS) }, chip) }) else chip
    dev.nostafobic.qefto.design.PullToRefresh({ cloud.refresh(); kotlinx.coroutines.delay(900) }) {
    if (grid) {
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
        dev.nostafobic.qefto.ui.shell.QeftoLazyGridPage(
            Modifier.mediaGridTouch(touch, selected, { selecting }, { selecting = true },
                open = { tile, from -> index?.get(tile.key)?.let { node -> bounds[node.id] = from; openNode(node) } }, edge = edge, view = view),
            state = gridState,
        ) {
            item(key = "title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { LargeTitle(title, summary, onBack = up, trailing = titleEnd) }
            item(key = "tools", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                // The checkup's E9: the grid's own gap is 4 dp; the tools stand as far from the title as on every other page.
                Box(Modifier.padding(top = QeftoSpace.m, bottom = QeftoSpace.s)) {
                    SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() }, null)
                }
            }
            if (entries.isEmpty()) item(key = "empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                if (album != null) EmptyState(albumIcon(album), tr("Nothing here yet"),
                    tr("Photos and videos sorted into this album appear here. To add one, hold it in another album, then More → Move to album."))
                else EmptyState(R.drawable.ic_photo, tr("Nothing here"), tr("Photos in your cloud appear here."), Modifier.animateItem())
            }
            else mediaTiles(pictures, selecting = selecting, selected = selected, touch = touch,
                tap = { tile -> if (selecting) toggle(tile.key) else index?.get(tile.key)?.let(::openNode) },
                hold = { tile -> if (!selecting) { selecting = true; selected.add(tile.key) } },
            )
        }
    } else QeftoLazyPage(Modifier.dragSelect(drag, listState), state = listState) {
        item(key = "title") { LargeTitle(title, summary, onBack = up, trailing = titleEnd) }
        if (path.isNotEmpty()) item(key = "path") { Note(path.joinToString(" / ") { it.name }) }
        // The cloud's own note: a folder whose files go up as they are, not encrypted.
        if (!encrypted) item(key = "plain") {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                QeftoIcon(R.drawable.ic_lock_open_rot, null, size = 16.dp, tint = QeftoColors.Caution)
                WarningNote(tr("Files here are uploaded as they are, not encrypted."))
            }
        }
        item(key = "tools") {
            SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() },
                if (folderId != null) ({ newFolder = true }) else null, tools)
        }
        // beta95 (owner: "add continue watching feature in cloud videos too… last watched videos don't show up like file
        // side videos section"): the cloud's videos you stopped part-way, as on Files → Videos (never the Safe's).
        if (videos && !safe && !selecting && shownGroup == null && entries.isNotEmpty()) item(key = "continue") {
            val memory by dev.nostafobic.qefto.PlaybackMemory.version.collectAsState()
            val asItems = remember(entries) { entries.associateBy { cloudLibraryItem(space, it, cloud.accountId) } }
            val going = remember(asItems, memory) { continuing(context, asItems.keys.toList()) }
            Box(Modifier.partSlide(slide)) {
                ContinueWatching(going, thumb = { item -> asItems[item]?.let { n -> if (n.thumb != null) cloud.thumbnail(n, space, PreviewSize.Full)?.asImageBitmap() else null } }) { item ->
                    asItems[item]?.let(::openNode)
                }
            }
        }
        if (videos && entries.size > 1 && shownGroup == null) item(key = "grouping") {
            dev.nostafobic.qefto.design.GlassChoiceChip(tr("Group series"), grouping, {
                grouping = !grouping
                groupPrefs.edit().putBoolean("group", grouping).apply()
            }, Modifier.partSlide(slide))
        }
        when {
            entries.isEmpty() -> item(key = "empty") {
                when {
                    kind != null -> EmptyState(R.drawable.ic_cloud, tr("Nothing here yet"), tr("Files of this kind appear here once they're in your cloud."), Modifier.animateItem())
                    folderId != CloudIndex.ROOT -> EmptyState(R.drawable.ic_folder, tr("Nothing here"), tr("This folder has no files."), Modifier.animateItem())
                    safe -> EmptyState(R.drawable.ic_lock, tr("The Safe is empty"), tr("Tap the upload button above to move private files in."), Modifier.animateItem())
                    else -> EmptyState(R.drawable.ic_folder, tr("Your cloud is empty"), tr("Tap the upload button above to add files, or make a folder."), Modifier.animateItem())
                }
            }
            videos && shownGroup != null -> {
                val group = shownGroup
                item(key = "group-title") {
                    // rc7 (owner: two identical round back buttons "do different jobs"): leaving the series is a small chip above
                    // its title ("‹ All videos"), not the big round button that leaves the Videos page.
                    Column(Modifier.partSlide(slide), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        dev.nostafobic.qefto.design.SeriesBack { openGroup = null }
                        QeftoText(group.title, style = Qefto.type.title, maxLines = 2)
                        Note(tr("{} videos", group.items.size) + " · " + num(Formatter.formatShortFileSize(context, group.items.sumOf { it.size })))
                    }
                }
                videoRows(group.items, { it.id }) { node, modifier, index ->
                    CloudVideoCard(cloud, node, space, modifier.partSlide(slide).dragSelectable(drag, node.id), if (selecting) node.id in selected.asSet() else null,
                        onClick = {
                            if (selecting) toggle(node.id)
                            else PlayerActivity.open(context, group.items.map { dev.nostafobic.qefto.cloud.CloudStreams.uri(space, it, cloud.accountId) }, group.items.map { it.name }, index, secure = safe)
                        },
                        onHold = { if (!selecting) { selecting = true; selected.add(node.id) } else toggle(node.id) })
                }
            }
            videos -> videoRows(groupEntries, { e -> when (e) { is VideoGroups.Entry.Single -> e.item.id; is VideoGroups.Entry.Group -> "group:" + e.title } }) { e, modifier, _ ->
                when (e) {
                    is VideoGroups.Entry.Single -> CloudVideoCard(cloud, e.item, space, modifier.partSlide(slide).dragSelectable(drag, e.item.id), if (selecting) e.item.id in selected.asSet() else null,
                        onClick = { if (selecting) toggle(e.item.id) else openNode(e.item) },
                        onHold = { if (!selecting) { selecting = true; selected.add(e.item.id) } else toggle(e.item.id) })
                    is VideoGroups.Entry.Group -> {
                        val ids = e.items.map { it.id }
                        CloudVideoCard(cloud, e.items.first(), space, modifier.partSlide(slide).dragSelectable(drag, "group:" + e.title), if (selecting) ids.all { it in selected.asSet() } else null,
                            onClick = { if (selecting) toggleGroup(ids) else openGroup = e.title },
                            onHold = { if (!selecting) { selecting = true; selected.addAll(ids.filter { it !in selected.asSet() }) } else toggleGroup(ids) }, group = e)
                    }
                }
            }
            // beta27: rows slide into place, and out when they're deleted or moved.
            else -> cardItems(entries, key = { it.id }) { node ->
                Box(Modifier.dragSelectable(drag, node.id)) {
                    CloudEntryRow(node, counts[node.id] ?: 0, space, selecting, node.id in selected.asSet(),
                        onClick = { if (selecting) toggle(node.id) else openNode(node) },
                        onLongClick = { if (!selecting) { selecting = true; selected.add(node.id) } else toggle(node.id) },
                        // beta43: songs show their cover too (read once from the song when it has no preview yet).
                        thumb = if (node.thumb != null || node.kind == CloudNode.Kind.Audio) ({ cloud.cover(node, space) }) else null,
                        bounds = { bounds[node.id] = it }, opening = opening[node.id]?.let { done -> openingState(cloud, space, node.id, done) })
                }
            }
        }
    }
    }

    if (newFolder && folderId != null) NewFolderDialog(encrypted, safe, { newFolder = false }, taken = { cloudNameTaken(index, folderId, it) }) { name, enc ->
        newFolder = false
        cloud.makeFolder(folderId, name, enc, space) { error -> if (error != null) toast.show(told(error), error = true) }
    }
    // rc38 (N-312): the selection's bars and actions, shared with Search (CloudSelection.kt).
    CloudSelectionTools(cloud, prefs, space, selecting, selected, ::stop, shown = shownGroup?.items ?: entries, here = here,
        moveToSafe = moveToSafe, openElsewhere = { node -> if (safe) external = node else openExternally(node) }, album = album)
    if (safeSettings) SafeSettingsDialog(cloud) { safeSettings = false }
    asking?.let { node ->
        val here = onPhone
        GlassDialog({ asking = null }, if (here != null) tr("It's on this phone") else tr("Download this file?"), actions = {
            GlassButton(tr("Cancel"), { asking = null }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
            if (here != null) GlassButton(tr("Open"), {
                asking = null
                runCatching { openGrowing(view, here.uri, node.name, bounds[node.id]) }.onFailure { toast.show(tr("No app here opens {}.", node.name), error = true) }
            }, kind = ButtonKind.Primary)
            else GlassButton(tr("Download"), {
                asking = null
                fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                toast.show(tr("Downloading {}", node.name))
                scope.launch {
                    runCatching { cloud.save(node, prefs.destination, space) }
                        .onSuccess { saved -> runCatching { openGrowing(view, saved.uri, node.name, bounds[node.id]) } }
                        .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) toast.show(e.message?.let(::told) ?: tr("Couldn't download {}.", node.name), error = true) }
                }
            }, kind = ButtonKind.Primary)
        }) {
            QeftoText(node.name, style = Qefto.type.headline, maxLines = 2)
            if (here != null) Note(tr("{} · already in {} / Cloud, so it opens from there.", num(Formatter.formatShortFileSize(context, node.size)), prefs.destination.label))
            else Note(tr("{}. Qefto can't show this kind of file itself, so it's saved in {} / Cloud and opens in another app when it's here. Its progress shows on Backup.", num(Formatter.formatShortFileSize(context, node.size)), prefs.destination.label))
        }
    }
    external?.let { node ->
        GlassDialog({ external = null }, tr("Open in another app?"), actions = {
            GlassButton(tr("Cancel"), { external = null }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton(tr("Open"), { external = null; openExternally(node) }, kind = ButtonKind.Primary)
        }) { Note(tr("Qefto can't show this kind of file itself. Opening it gives the other app a decrypted copy, which stays on this phone until the Safe locks.")) }
    }
}

// -------------------------------------------------------------------------------------------------
// Photo albums (beta77, N-170): the cloud's photos, sorted on this phone from their previews
// -------------------------------------------------------------------------------------------------
