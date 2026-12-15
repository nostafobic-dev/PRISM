// Cloud › the explorer (CloudBrowse): a folder's rows, selection, menus, open and play.
// Its smaller pieces are in CloudBrowseParts.kt. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.prism

import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import dev.nostafobic.prism.files.FileSort
import dev.nostafobic.prism.files.PhoneFiles
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import dev.nostafobic.prism.design.partSlide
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
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.cloud.SafePhase
import dev.nostafobic.prism.cloud.cover
import dev.nostafobic.prism.cloud.delete
import dev.nostafobic.prism.cloud.engineFor
import dev.nostafobic.prism.cloud.fetchToCache
import dev.nostafobic.prism.cloud.keepSharpPreview
import dev.nostafobic.prism.cloud.location
import dev.nostafobic.prism.cloud.makeFolder
import dev.nostafobic.prism.cloud.move
import dev.nostafobic.prism.cloud.refresh
import dev.nostafobic.prism.cloud.rename
import dev.nostafobic.prism.cloud.safeImage
import dev.nostafobic.prism.cloud.save
import dev.nostafobic.prism.cloud.saveAll
import dev.nostafobic.prism.cloud.thumbnail
import dev.nostafobic.prism.cloud.warmConnection
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.WarningNote
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismLazyPage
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
    val albumsVersion by dev.nostafobic.prism.photos.PhotoAlbums.cloud.version.collectAsState()
    val albumSet by dev.nostafobic.prism.photos.PhotoAlbums.albums.collectAsState()
    val albumsWork by dev.nostafobic.prism.photos.PhotoAlbums.cloud.work.collectAsState()
    var movingTo by remember { mutableStateOf(false) }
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
            album != null -> index.all().filter { !it.folder && it.kind == CloudNode.Kind.Image && dev.nostafobic.prism.photos.PhotoAlbums.cloud.albumOf(it.id) == album }
            else -> emptyList()
        }
        sortCloud(raw, sort, counts)
    }
    val path = remember(version, folderId, space) { folderId?.let { index?.path(it) }.orEmpty() }
    val title = when {
        kind != null -> CLOUD_KINDS.firstOrNull { it.first == kind }?.second ?: "Files"
        album != null -> albumSet.label(album)
        folderId == CloudIndex.ROOT -> if (safe) "Safe" else "Cloud Explorer"
        else -> path.lastOrNull()?.name ?: if (safe) "Safe" else "Cloud Explorer"
    }
    val summary = if (entries.isEmpty()) "Empty"
        else "${entries.size} item${if (entries.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, entries.filter { !it.folder }.sumOf { it.size })}"
    val encrypted = safe || folderId == null || (index?.encrypts(folderId) ?: true)
    // beta35: a list with songs or videos opens the connection to Telegram's file servers, so the first one starts sooner.
    val firstMedia = entries.firstOrNull { it.kind == CloudNode.Kind.Audio || it.kind == CloudNode.Kind.Video }
    LaunchedEffect(firstMedia?.id) { firstMedia?.let { cloud.warmConnection(space, it) } }

    var selecting by rememberSaveable(place) { mutableStateOf(false) }
    val selected = remember(place) { androidx.compose.runtime.mutableStateListOf<String>() }
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var newFolder by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CloudNode?>(null) }
    var details by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<List<CloudNode>>(emptyList()) }
    var external by remember { mutableStateOf<CloudNode?>(null) }
    // beta96: a file PRISM can't show, waiting for a yes before it's downloaded; and whether it's on the phone already.
    var asking by remember { mutableStateOf<CloudNode?>(null) }
    var onPhone by remember { mutableStateOf<dev.nostafobic.prism.SavedFile?>(null) }
    var across by remember { mutableStateOf<List<String>>(emptyList()) }
    // rc34 (N-308, suggestion 2): Move or Copy to another account.
    var sending by remember { mutableStateOf<SendRequest?>(null) }
    val accountIds = rememberAccounts()
    var safeSettings by remember { mutableStateOf(false) }
    fun stop() { selecting = false; selected.clear() }
    fun toggle(id: String) {
        if (id in selected) { selected.remove(id); dev.nostafobic.prism.design.PrismHaptics.tick(view) }
        else { selected.add(id); dev.nostafobic.prism.design.PrismHaptics.select(view) }
    }
    fun nodes(): List<CloudNode> = selected.mapNotNull { index?.get(it) }
    PruneSelection(selected, if (index == null) null else entries.map { it.id })
    BackHandler(selecting) { stop() }
    // beta25: photos as the Google Photos-style grid; a picture opens growing out of its tile and lands back.
    // beta50 (owner): videos are their own kind, two to a row like the Library's.
    val grid = kind == "photos" || album != null
    val videos = kind == "videos"
    // beta91 (owner: "the group series option … should be across the app"; chose the Videos views): series and sets of
    // movies as one card, as in the Library, with the same switch (kept for the cloud) and a page per group.
    val groupPrefs = remember { context.getSharedPreferences("prism.cloud.view", android.content.Context.MODE_PRIVATE) }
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
    val slide = dev.nostafobic.prism.design.rememberPartSlide(shownGroup?.title) { _, to -> to != null }
    /** A group card picks or drops all of its videos at once (beta94, owner: "I can't select a video group"). */
    fun toggleGroup(ids: List<String>) {
        if (ids.all { it in selected }) { selected.removeAll(ids.toSet()); dev.nostafobic.prism.design.PrismHaptics.tick(view) }
        else { selected.addAll(ids.filter { it !in selected }); dev.nostafobic.prism.design.PrismHaptics.select(view) }
    }
    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    val picks = selected.toList()
    val bytes = remember(picks, version) { if (picks.isEmpty()) null else selectionBytes(index, picks) }
    // The bars below are set once when selecting starts; these keep what they show current.
    val shownBytes by androidx.compose.runtime.rememberUpdatedState(bytes)
    // beta94 (owner: selecting all inside a series deleted the videos outside it too): Select all and Invert cover what
    // the page shows, so inside a group only that group's videos.
    val shownEntries by androidx.compose.runtime.rememberUpdatedState(shownGroup?.items ?: entries)
    // beta27: what an action did flies to where it shows: transfers to the Backup tab.
    val fly = dev.nostafobic.prism.design.LocalFlyFx.current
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
                if (e !is kotlinx.coroutines.CancellationException) toast.show(e.message ?: "Couldn't open ${node.name}.", error = true)
            } finally { opening.remove(node.id) }
        }
    }
    fun openExternally(node: CloudNode) = fetching(node) { file -> openGrowing(view, GrabFiles.uriFor(context, file), node.name, bounds[node.id]) }
    fun save(picks: List<CloudNode>) {
        // rc2: chosen folders are saved with everything in them, as folders under Cloud.
        val files = cloudFilesOf(index, picks)
        if (files.isEmpty()) { toast.show("Nothing to save: the folders are empty."); return }
        stop()
        fly.fly(R.drawable.ic_download, "tab:cloud-backup")
        toast.show(if (files.size == 1) "Saving ${files[0].first.name}" else "Saving ${files.size} files")
        // rc7: the cloud runs the saves (leaving this screen doesn't end them as "Saved 0 of 1"); a stop isn't an error.
        val where = prefs.destination.label
        cloud.saveAll(files, prefs.destination, space) { r -> savedNote(r, where)?.let { (text, error) ->
            if (!error && r.stopped == 0) dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            toast.show(text, error = error)
        } }
    }
    /** Share needs the files on the phone: they're downloaded first (to PRISM's cache), then handed to the share sheet. */
    fun share(picks: List<CloudNode>) {
        // rc2: chosen folders share what's in them; each file is downloaded first, so not too many at once.
        val files = cloudFilesOf(index, picks).map { it.first }
        if (files.isEmpty()) { toast.show("Nothing to share: the folders are empty."); return }
        if (files.size > SHARE_LIMIT) { toast.show("That's ${files.size} files: share up to $SHARE_LIMIT at once, or Save them.", error = true); return }
        stop()
        toast.show(if (files.size == 1) "Getting ${files[0].name} ready…" else "Getting ${files.size} files ready…")
        scope.launch {
            val ready = files.mapNotNull { node -> runCatching { cloud.fetchToCache(node, space) }.getOrNull()?.let { it to node.name } }
            if (ready.isEmpty()) { toast.show("Couldn't download them to share.", error = true); return@launch }
            val uris = ArrayList(ready.map { GrabFiles.uriFor(context, it.first) })
            val intent = if (uris.size == 1) android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_STREAM, uris[0]).setType(GrabFiles.mimeType(ready[0].second))
                else android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris).setType("*/*")
            runCatching {
                context.startActivity(android.content.Intent.createChooser(intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    val install = rememberInstaller()
    val viewer = rememberImageViewer()
    var gridTouch: MediaGridTouch? = null
    /** beta26: pictures open in PRISM's own viewer, swiping through the others in this view. */
    fun showPictures(node: CloudNode) {
        val pictures = entries.filter { it.kind == CloudNode.Kind.Image }
        viewer.show(pictures.map { n ->
            ViewerItem(n.id, n.name, cloudDate(n),
                load = { max ->
                    if (safe) cloud.safeImage(n)
                    else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val file = cloud.fetchToCache(n, space)
                        // beta91: a photo with an old, small preview gets a sharp one kept on this phone.
                        cloud.keepSharpPreview(n, file)
                        decodePicture(file, max)
                    }
                },
                openElsewhere = if (safe) null else ({ scope.launch { runCatching { openElsewhere(context, GrabFiles.uriFor(context, cloud.fetchToCache(n, space)), n.name) } } }),
                save = if (safe) null else ({
                    fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                    val where = prefs.destination.label
                    cloud.saveAll(listOf(n to emptyList()), prefs.destination, space) { r -> savedNote(r, where)?.let { (text, error) -> toast.show(text, error = error) } }
                }),
                delete = { cloud.delete(n.id, space); true },
            )
        }, pictures.indexOfFirst { it.id == node.id }.coerceAtLeast(0), boundsOf = { key -> gridTouch?.boundsOf(key) ?: bounds[key] })
    }
    fun openNode(node: CloudNode) {
        if (node.folder) { open(dirPlace(node.id)); return }
        when {
            node.kind == CloudNode.Kind.Image -> showPictures(node)
            // Apps restored from the cloud install right here (N-43).
            dev.nostafobic.prism.files.ApkInstaller.installable(node.name) -> fetching(node) { file -> install(file, node.name.substringBeforeLast('.')) }
            // beta32/33: songs and videos stream straight from the cloud, with the others in this list as the queue.
            node.kind == CloudNode.Kind.Audio || node.kind == CloudNode.Kind.Video -> {
                val queue = entries.filter { !it.folder && it.kind == node.kind }.ifEmpty { listOf(node) }
                val start = queue.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                PlayerActivity.open(context, queue.map { dev.nostafobic.prism.cloud.CloudStreams.uri(space, it, cloud.accountId) }, queue.map { it.name }, start, secure = safe)
            }
            safe -> external = node
            // beta96 (owner: "when I click on a document/file … it starts downloading the file silently. Make it ask to
            // download the file and show downloading progress in backup section"): asked first, saved in Downloads /
            // PRISM / Cloud (where Save puts it), then opened; one already there opens at once.
            else -> scope.launch {
                onPhone = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    dev.nostafobic.prism.GrabFiles.existing(context, prefs.destination.copy(section = "Cloud"), node.name, node.size)
                }
                asking = node
            }
        }
    }

    // The selection takes over the top bar and the tab bar, as on the Files side.
    val bars = dev.nostafobic.prism.ui.shell.LocalShellBars.current
    androidx.compose.runtime.DisposableEffect(selecting) {
        if (selecting) {
            bars.top = {
                val list = shownEntries
                SelectionTop(selected.size, shownBytes, list.isNotEmpty() && selected.size == list.size, close = { stop() }, toggleAll = {
                    if (selected.size == list.size) selected.clear() else { selected.clear(); selected.addAll(list.map { it.id }) }
                    dev.nostafobic.prism.design.PrismHaptics.select(view)
                })
            }
            bars.bottom = {
                SelectionBar(selected.isNotEmpty(), listOfNotNull(
                    SelectionKey(R.drawable.ic_download, if (safe) "Save copy" else "Save") {
                        val list = nodes()
                        when {
                            list.isEmpty() -> toast.show("Pick files or folders to save.")
                            safe -> exporting = list
                            else -> save(list)
                        }
                    },
                    SelectionKey(R.drawable.ic_move, "Move") { moving = true },
                    if (safe) null else SelectionKey(R.drawable.ic_share, "Share") {
                        val list = nodes()
                        if (list.isEmpty()) toast.show("Pick files or folders to share.") else share(list)
                    },
                    SelectionKey(R.drawable.ic_trash, "Delete", danger = true) { deleting = selected.toList() },
                    SelectionKey(R.drawable.ic_more, "More") { more = true },
                ))
            }
        }
        onDispose { bars.top = null; bars.bottom = null }
    }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val touch = remember { MediaGridTouch(gridState, scope) }
    gridTouch = touch
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (touch.opened != null) scope.launch { touch.landing.snapTo(1.08f); touch.landing.animateTo(1f, dev.nostafobic.prism.design.fineSpring(dampingRatio = 0.5f, stiffness = 320f)) }
        onPauseOrDispose { }
    }
    val cloudStars by cloud.stars.ids.collectAsState()
    LaunchedEffect(cloud) { cloud.stars.load() }
    val tools = when {
        folderId == null -> emptyList()
        safe -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, "Add here") { open(UPLOAD + folderId) },
            ExplorerTool(R.drawable.ic_settings, "Safe settings") { safeSettings = true })
        // beta97: a folder can be starred where it is.
        folderId == CloudIndex.ROOT -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, "Upload here") { open(UPLOAD + folderId) })
        else -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, "Upload here") { open(UPLOAD + folderId) },
            if (folderId in cloudStars) ExplorerTool(R.drawable.ic_star_filled, "Starred") { cloud.stars.set(folderId, false); toast.show("Star removed") }
            else ExplorerTool(R.drawable.ic_star, "Star") { cloud.stars.set(folderId, true); toast.show("Starred: it's on the Cloud's home") })
    }
    // rc37 (owner: "put albums inside photos section"): Albums beside Photos' title (the Safe has no albums).
    val titleEnd: (@Composable () -> Unit)? = if (kind == "photos" && !safe) ({ AlbumsTitleButton(title, { open(ALBUMS) }, chip) }) else chip
    dev.nostafobic.prism.design.PullToRefresh({ cloud.refresh(); kotlinx.coroutines.delay(900) }) {
    if (grid) {
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
        dev.nostafobic.prism.ui.shell.PrismLazyGridPage(
            Modifier.mediaGridTouch(touch, selected, { selecting }, { selecting = true },
                open = { tile, from -> index?.get(tile.key)?.let { node -> bounds[node.id] = from; openNode(node) } }, edge = edge, view = view),
            state = gridState,
        ) {
            item(key = "title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { LargeTitle(title, summary, onBack = up, trailing = titleEnd) }
            item(key = "tools", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(bottom = PrismSpace.s)) {
                    SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() }, null)
                }
            }
            if (entries.isEmpty()) item(key = "empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                if (album != null) EmptyState(albumIcon(album), "Nothing here yet",
                    "Photos and videos sorted into this album appear here. To add one, hold it in another album, then More → Move to album.")
                else EmptyState(R.drawable.ic_photo, "Nothing here", "Photos in your cloud appear here.")
            }
            else mediaTiles(
                entries.map { n ->
                    GridTile(n.id, cloudDate(n), n.kind == CloudNode.Kind.Video, n.name,
                        if (n.durationMs > 0) mediaClock(n.durationMs) else "") { if (n.thumb != null) cloud.thumbnail(n, space) else null }
                },
                grouped = sort.by == "date", selecting = selecting, selected = selected, touch = touch,
                tap = { tile -> if (selecting) toggle(tile.key) else index?.get(tile.key)?.let(::openNode) },
                hold = { tile -> if (!selecting) { selecting = true; selected.add(tile.key) } },
            )
        }
    } else PrismLazyPage(Modifier.dragSelect(drag, listState), state = listState) {
        item(key = "title") { LargeTitle(title, summary, onBack = up, trailing = titleEnd) }
        if (path.isNotEmpty()) item(key = "path") { Note(path.joinToString(" / ") { it.name }) }
        // The cloud's own note: a folder whose files go up as they are, not encrypted.
        if (!encrypted) item(key = "plain") {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                PrismIcon(R.drawable.ic_lock_open_rot, null, size = 16.dp, tint = PrismColors.Caution)
                WarningNote("Files here are uploaded as they are, not encrypted.")
            }
        }
        item(key = "tools") {
            SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() },
                if (folderId != null) ({ newFolder = true }) else null, tools)
        }
        // beta95 (owner: "add continue watching feature in cloud videos too… last watched videos don't show up like file
        // side videos section"): the cloud's videos you stopped part-way, as on Files → Videos (never the Safe's).
        if (videos && !safe && !selecting && shownGroup == null && entries.isNotEmpty()) item(key = "continue") {
            val memory by dev.nostafobic.prism.PlaybackMemory.version.collectAsState()
            val asItems = remember(entries) { entries.associateBy { cloudLibraryItem(space, it, cloud.accountId) } }
            val going = remember(asItems, memory) { continuing(context, asItems.keys.toList()) }
            Box(Modifier.partSlide(slide)) {
                ContinueWatching(going, thumb = { item -> asItems[item]?.let { n -> if (n.thumb != null) cloud.thumbnail(n, space)?.asImageBitmap() else null } }) { item ->
                    asItems[item]?.let(::openNode)
                }
            }
        }
        if (videos && entries.size > 1 && shownGroup == null) item(key = "grouping") {
            dev.nostafobic.prism.design.GlassChoiceChip("Group series", grouping, {
                grouping = !grouping
                groupPrefs.edit().putBoolean("group", grouping).apply()
            }, Modifier.partSlide(slide))
        }
        when {
            entries.isEmpty() -> item(key = "empty") {
                when {
                    kind != null -> EmptyState(R.drawable.ic_cloud, "Nothing here yet", "Files of this kind appear here once they're in your cloud.")
                    folderId != CloudIndex.ROOT -> EmptyState(R.drawable.ic_folder, "Nothing here", "This folder has no files.")
                    safe -> EmptyState(R.drawable.ic_lock, "The Safe is empty", "Tap the upload button above to move private files in.")
                    else -> EmptyState(R.drawable.ic_folder, "Your cloud is empty", "Tap the upload button above to add files, or make a folder.")
                }
            }
            videos && shownGroup != null -> {
                val group = shownGroup
                item(key = "group-title") {
                    // rc7 (owner: two identical round back buttons "do different jobs"): leaving the series is a small chip above
                    // its title ("‹ All videos"), not the big round button that leaves the Videos page.
                    Column(Modifier.partSlide(slide), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                        dev.nostafobic.prism.design.SeriesBack { openGroup = null }
                        PrismText(group.title, style = Prism.type.title, maxLines = 2)
                        Note("${group.items.size} videos · ${Formatter.formatShortFileSize(context, group.items.sumOf { it.size })}")
                    }
                }
                videoRows(group.items, { it.id }) { node, modifier, index ->
                    CloudVideoCard(cloud, node, space, modifier.partSlide(slide).dragSelectable(drag, node.id), if (selecting) node.id in selected else null,
                        onClick = {
                            if (selecting) toggle(node.id)
                            else PlayerActivity.open(context, group.items.map { dev.nostafobic.prism.cloud.CloudStreams.uri(space, it, cloud.accountId) }, group.items.map { it.name }, index, secure = safe)
                        },
                        onHold = { if (!selecting) { selecting = true; selected.add(node.id) } else toggle(node.id) })
                }
            }
            videos -> videoRows(groupEntries, { e -> when (e) { is VideoGroups.Entry.Single -> e.item.id; is VideoGroups.Entry.Group -> "group:" + e.title } }) { e, modifier, _ ->
                when (e) {
                    is VideoGroups.Entry.Single -> CloudVideoCard(cloud, e.item, space, modifier.partSlide(slide).dragSelectable(drag, e.item.id), if (selecting) e.item.id in selected else null,
                        onClick = { if (selecting) toggle(e.item.id) else openNode(e.item) },
                        onHold = { if (!selecting) { selecting = true; selected.add(e.item.id) } else toggle(e.item.id) })
                    is VideoGroups.Entry.Group -> {
                        val ids = e.items.map { it.id }
                        CloudVideoCard(cloud, e.items.first(), space, modifier.partSlide(slide).dragSelectable(drag, "group:" + e.title), if (selecting) ids.all { it in selected } else null,
                            onClick = { if (selecting) toggleGroup(ids) else openGroup = e.title },
                            onHold = { if (!selecting) { selecting = true; selected.addAll(ids.filter { it !in selected }) } else toggleGroup(ids) }, group = e)
                    }
                }
            }
            else -> items(entries, key = { it.id }) { node ->
                // beta27: rows slide into place, and out when they're deleted or moved.
                Box(Modifier.animateItem().dragSelectable(drag, node.id)) {
                    CloudEntryRow(node, counts[node.id] ?: 0, space, selecting, node.id in selected,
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
        cloud.makeFolder(folderId, name, enc, space) { error -> if (error != null) toast.show(error, error = true) }
    }
    if (deleting.isNotEmpty()) {
        val list = deleting.mapNotNull { index?.get(it) }
        ConfirmDelete(list.size, { deleting = emptyList() },
            note = when {
                safe -> "They're removed from the Safe for good. Folders are deleted with everything in them."
                album != null -> "They're deleted from your Telegram for good, not only from this album. To keep them, use More → Remove from album."
                else -> "They're deleted from your Telegram for good. Folders are deleted with everything in them."
            }) {
            list.forEach { cloud.delete(it.id, space) }
            deleting = emptyList(); stop()
            dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            toast.show("Deleted")
        }
    }
    if (more) {
        val one = selected.singleOrNull()?.let { index?.get(it) }
        dev.nostafobic.prism.design.GlassMenu(listOfNotNull(
            one?.takeIf { !it.folder }?.let { node -> dev.nostafobic.prism.design.MenuItem(R.drawable.ic_eye, "Open in another app") { stop(); if (safe) external = node else openExternally(node) } },
            one?.let { node -> dev.nostafobic.prism.design.MenuItem(R.drawable.ic_edit, "Rename") { renaming = node } },
            // rc2 (owner's item-1 loophole B): in an album, pictures can leave it without being deleted.
            if (album != null) dev.nostafobic.prism.design.MenuItem(R.drawable.ic_close, "Remove from album") {
                val ids = selected.toList()
                dev.nostafobic.prism.photos.PhotoAlbums.remove(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud, ids)
                stop(); dev.nostafobic.prism.design.PrismHaptics.confirm(view)
                toast.show(if (ids.size == 1) "Removed from ${albumSet.label(album)}; it's still in your cloud" else "Removed ${ids.size} from ${albumSet.label(album)}; they're still in your cloud")
            } else null,
            // beta77: with the cloud's albums on, photos and videos can be put in another album (or a new one).
            if (!safe && albumsWork != dev.nostafobic.prism.photos.PhotoAlbums.Work.Off && nodes().any { it.kind == CloudNode.Kind.Image })
                dev.nostafobic.prism.design.MenuItem(R.drawable.ic_albums, "Move to album") { movingTo = true } else null,
            // beta88 (owner): files and folders move between the cloud and the Safe (down to this phone, up with the other key).
            dev.nostafobic.prism.design.MenuItem(if (safe) R.drawable.ic_cloud_upload else R.drawable.ic_lock_folder, if (safe) "Move to the cloud" else "Move to the Safe") {
                val ids = selected.toList()
                when {
                    safe || cloud.engineFor(CloudSpace.Safe) != null -> across = ids
                    else -> {
                        stop()
                        toast.show(if (cloud.safe.value == SafePhase.NotSetUp) "Set up the Safe first; then pick where they go." else "Unlock the Safe; then pick where they go.")
                        moveToSafe(ids)
                    }
                }
            },
            // rc34 (N-308, suggestion 2): with two or more accounts, the cloud's files and folders go to another one
            // (not the Safe's: they stay behind its own lock).
            if (!safe && accountIds.size > 1) dev.nostafobic.prism.design.MenuItem(R.drawable.ic_swap, otherAccountLabel("Move to", cloud, accountIds)) {
                sending = SendRequest(selected.toList(), copy = false)
            } else null,
            if (!safe && accountIds.size > 1) dev.nostafobic.prism.design.MenuItem(R.drawable.ic_copy, otherAccountLabel("Copy to", cloud, accountIds)) {
                sending = SendRequest(selected.toList(), copy = true)
            } else null,
            // beta97: star the folders picked (not in the Safe).
            nodes().filter { it.folder }.takeIf { it.isNotEmpty() && !safe }?.let { folders ->
                val all = folders.all { it.id in cloudStars }
                dev.nostafobic.prism.design.MenuItem(if (all) R.drawable.ic_star_filled else R.drawable.ic_star, if (all) "Remove star" else "Star") {
                    folders.forEach { cloud.stars.set(it.id, !all) }
                    stop(); toast.show(if (all) "Stars removed" else "Starred: on the Cloud's home")
                }
            },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_info, "Details") { details = true },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_invert, "Invert selection") {
                val now = shownEntries.map { it.id }.filter { it !in selected }
                selected.clear(); selected.addAll(now); dev.nostafobic.prism.design.PrismHaptics.select(view)
            },
        ), onDismiss = { more = false })
    }
    sending?.let { request -> SendToAccount(cloud, request, close = { sending = null }, started = { stop() }) }
    if (across.isNotEmpty()) MoveAcross(cloud, across, space, if (safe) CloudSpace.Cloud else CloudSpace.Safe, close = { across = emptyList() }, started = { stop() })
    if (movingTo) MoveToAlbumMenu(album, { movingTo = false }) { key ->
        movingTo = false
        val media = nodes().filter { it.kind == CloudNode.Kind.Image }.map { it.id }
        dev.nostafobic.prism.photos.PhotoAlbums.move(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud, media, key)
        stop()
        dev.nostafobic.prism.design.PrismHaptics.confirm(view)
        toast.show(if (media.size == 1) "Moved to ${albumSet.label(key)}" else "Moved ${media.size} to ${albumSet.label(key)}")
    }
    if (moving) {
        val ids = selected.toList()
        CloudFolderPicker(cloud, space, ids, here, { moving = false }) { target ->
            moving = false
            val list = ids.mapNotNull { index?.get(it) }.filter { it.parent != target }
            stop()
            list.forEach { cloud.move(it.id, target, space) }
            dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            val name = if (target == CloudIndex.ROOT) (if (safe) "Safe" else "Cloud Explorer") else index?.get(target)?.name.orEmpty()
            toast.show(if (list.isEmpty()) "Already there" else "Moved to $name")
        }
    }
    renaming?.let { node ->
        NameDialog("Rename", node.name, "Rename", { renaming = null }, taken = { cloudNameTaken(index, node.parent, it, except = node.id) }) { name ->
            renaming = null
            cloud.rename(node.id, name.trim(), space) { error -> if (error != null) toast.show(error, error = true) }; stop()
        }
    }
    if (details) {
        val list = nodes()
        GlassDialog({ details = false }, if (list.size == 1) "Details" else "${list.size} items", actions = { GlassButton("Done", { details = false }, kind = ButtonKind.Primary) }) {
            val folders = list.count { it.folder }
            PrismText(listOfNotNull(
                (list.size - folders).takeIf { it > 0 }?.let { "$it file${if (it == 1) "" else "s"}" },
                folders.takeIf { it > 0 }?.let { "$it folder${if (it == 1) "" else "s"}" },
                bytes?.let { Formatter.formatFileSize(context, it) },
            ).joinToString(" · "))
            val stamp = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            list.singleOrNull()?.let { one ->
                Note("In " + cloud.location(space, one))
                if (one.modified > 0) Note("Changed " + stamp.format(java.util.Date(one.modified)))
                if (one.at > 0) Note("Uploaded " + stamp.format(java.util.Date(one.at)))
                if (!one.folder) Note(one.mime.ifBlank { PhoneFiles.mimeOf(one.name) }.ifBlank { "Unknown type" })
                if (!safe) Note(if (one.encrypted) "Encrypted on this phone before upload" else "Not encrypted: stored as it is", if (one.encrypted) PrismColors.Muted else PrismColors.Caution)
            } ?: list.map { it.parent }.distinct().let { places -> Note(if (places.size == 1) "In " + cloud.location(space, list[0]) else "In ${places.size} places") }
        }
    }
    if (exporting.isNotEmpty()) GlassDialog({ exporting = emptyList() }, "Save copies to the phone?", actions = {
        GlassButton("Cancel", { exporting = emptyList() }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Save copies", { val files = exporting; exporting = emptyList(); save(files) }, kind = ButtonKind.Primary)
    }) { Note("The copies are decrypted and saved in ${prefs.destination.label} / Cloud, where other apps can see them. The files stay in the Safe too.") }
    if (safeSettings) SafeSettingsDialog(cloud) { safeSettings = false }
    asking?.let { node ->
        val here = onPhone
        GlassDialog({ asking = null }, if (here != null) "It's on this phone" else "Download this file?", actions = {
            GlassButton("Cancel", { asking = null }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
            if (here != null) GlassButton("Open", {
                asking = null
                runCatching { openGrowing(view, here.uri, node.name, bounds[node.id]) }.onFailure { toast.show("No app here opens ${node.name}.", error = true) }
            }, kind = ButtonKind.Primary)
            else GlassButton("Download", {
                asking = null
                fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                toast.show("Downloading ${node.name}")
                scope.launch {
                    runCatching { cloud.save(node, prefs.destination, space) }
                        .onSuccess { saved -> runCatching { openGrowing(view, saved.uri, node.name, bounds[node.id]) } }
                        .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) toast.show(e.message ?: "Couldn't download ${node.name}.", error = true) }
                }
            }, kind = ButtonKind.Primary)
        }) {
            PrismText(node.name, style = Prism.type.headline, maxLines = 2)
            if (here != null) Note("${Formatter.formatShortFileSize(context, node.size)} · already in ${prefs.destination.label} / Cloud, so it opens from there.")
            else Note("${Formatter.formatShortFileSize(context, node.size)}. PRISM can't show this kind of file itself, so it's saved in ${prefs.destination.label} / Cloud and opens in another app when it's here. Its progress shows on Backup.")
        }
    }
    external?.let { node ->
        GlassDialog({ external = null }, "Open in another app?", actions = {
            GlassButton("Cancel", { external = null }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Open", { external = null; openExternally(node) }, kind = ButtonKind.Primary)
        }) { Note("PRISM can't show this kind of file itself. Opening it gives the other app a decrypted copy, which stays on this phone until the Safe locks.") }
    }
}

// -------------------------------------------------------------------------------------------------
// Photo albums (beta77, N-170): the cloud's photos, sorted on this phone from their previews
// -------------------------------------------------------------------------------------------------
