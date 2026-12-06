package dev.nostafobic.prism

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.nostafobic.prism.design.toneCard
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import dev.nostafobic.prism.design.liquidPress
import dev.nostafobic.prism.design.tapPop
import dev.nostafobic.prism.design.tapPulse
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudPhase
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChoiceChip
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.ToggleRow
import dev.nostafobic.prism.design.entrance
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.files.AppBackup
import dev.nostafobic.prism.files.Category
import dev.nostafobic.prism.files.FileKind
import dev.nostafobic.prism.files.FileSort
import dev.nostafobic.prism.files.InstalledApp
import dev.nostafobic.prism.files.PhoneFile
import dev.nostafobic.prism.files.PhoneFiles
import dev.nostafobic.prism.files.Starred
import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismLazyPage
import dev.nostafobic.prism.ui.shell.PrismPage
import dev.nostafobic.prism.ui.shell.SubTabs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import dev.nostafobic.prism.design.prismCombinedClickable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import java.text.DateFormat
import java.util.Date

/** The Files side (N-41): this phone's storage, sorted, starred, searched and cleaned, and its apps backed up. */
@Composable
internal fun FilesScreen(store: GrabStore, prefs: Preferences, tab: Destination, go: (Destination) -> Unit) {
    val granted = rememberFilesAccess()
    when (tab) {
        Destination.FilesApps -> AppsPage(prefs)
        Destination.FilesSettings -> FilesSettingsPage(store, prefs, granted)
        else -> if (!granted) AccessGate(tab.label) else when (tab) {
            Destination.FilesSearch -> FilesSearchPage(prefs)
            Destination.FilesClean -> CleanPage(prefs)
            else -> PhoneBrowser(prefs, "Browse", "Everything on this phone, by kind and by folder.")
        }
    }
}

/** Whether PRISM has "All files access", checked again whenever PRISM comes back (from Android's settings). */
@Composable
internal fun rememberFilesAccess(): Boolean {
    var granted by remember { mutableStateOf(PhoneFiles.granted) }
    LifecycleResumeEffect(Unit) { granted = PhoneFiles.granted; onPauseOrDispose { } }
    return granted
}

/**
 * Installs an app file (.apk, .apks, .xapk) with PRISM's own installer (N-43): asks for "Install unknown apps" the
 * first time, then reports how it went.
 */
@Composable
internal fun rememberInstaller(): (File, String) -> Unit {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val state by dev.nostafobic.prism.files.ApkInstaller.status.collectAsState()
    LaunchedEffect(state) {
        when (val s = state) {
            is dev.nostafobic.prism.files.ApkInstaller.State.Done -> { toast.show("${s.name} is installed"); dev.nostafobic.prism.files.ApkInstaller.clear() }
            is dev.nostafobic.prism.files.ApkInstaller.State.Failed -> { toast.show(s.message, error = true); dev.nostafobic.prism.files.ApkInstaller.clear() }
            else -> Unit
        }
    }
    return remember(context) {
        { file, name ->
            if (!dev.nostafobic.prism.files.ApkInstaller.allowed(context)) {
                toast.show("Allow PRISM to install apps, then tap the file again", "Allow") {
                    runCatching { context.startActivity(dev.nostafobic.prism.files.ApkInstaller.allowIntent(context)) }
                }
                runCatching { context.startActivity(dev.nostafobic.prism.files.ApkInstaller.allowIntent(context)) }
            } else scope.launch {
                toast.show("Preparing $name…")
                runCatching { dev.nostafobic.prism.files.ApkInstaller.install(context, file, name) }
            }
        }
    }
}

@Composable
internal fun AccessGate(title: String, onBack: (() -> Unit)? = null, extra: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    PrismPage {
        LargeTitle(title, onBack = onBack)
        EmptyState(R.drawable.ic_folder, "Allow access to your files",
            "To show, sort and clean every file on this phone, Android asks you to allow PRISM \"All files access\". Nothing leaves the phone.") {
            GlassButton("Allow in Android settings", {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
            extra()
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Browser (also the picker behind the Cloud side's Upload buttons, beta72)
// -------------------------------------------------------------------------------------------------

/** A place in the browser, saved as text: "home", "starred", "cat:Images" or "dir:/storage/emulated/0/DCIM". */
private fun parentOf(place: String): String {
    if (!place.startsWith("dir:")) return "home"
    val path = place.removePrefix("dir:")
    val parent = File(path).parentFile
    return if (parent == null || path == PhoneFiles.root.path || !parent.path.startsWith(PhoneFiles.root.path)) "home" else "dir:${parent.path}"
}

private fun depth(place: String) = when {
    place == "home" -> 0
    place.startsWith("dir:") -> 1 + place.count { it == '/' }
    else -> 1
}

/**
 * The phone's files. With [upload] it's a picker (beta72, owner: the Cloud side shows only the cloud, and its Upload
 * button opens the Files browser): a tap picks a file, holding a folder picks all of it, and the bar's one action
 * hands (files, folders) to [upload]; [onBack] leaves it from its home and [homeExtra] adds to that home. Without it,
 * picked files can still go to PRISM Cloud's "From phone" folder.
 */
@Composable
internal fun PhoneBrowser(prefs: Preferences, title: String, summary: String?, upload: ((List<File>, List<File>) -> Unit)? = null,
    uploadLabel: String = "Upload to cloud", onBack: (() -> Unit)? = null, homeExtra: @Composable () -> Unit = {}) =
    BackupMarks { PhoneBrowserContent(prefs, title, summary, upload, uploadLabel, onBack, homeExtra) }

@Composable
private fun PhoneBrowserContent(prefs: Preferences, title: String, summary: String?, upload: ((List<File>, List<File>) -> Unit)?, uploadLabel: String,
    onBack: (() -> Unit)?, homeExtra: @Composable () -> Unit) {
    var place by rememberSaveable { mutableStateOf("home") }
    BackHandler(place != "home") { place = parentOf(place) }
    // beta64: into a folder the page comes in from the right; back, from the left (PRISM's page motion).
    dev.nostafobic.prism.design.PageSwitch(place, label = "Files place", forward = { from, to -> depth(to) >= depth(from) }) { current ->
        when {
            current == "home" -> BrowseHome(title, summary, onBack, homeExtra, albums = upload == null, hidden = prefs.showHidden) { place = it }
            // beta77: Edit albums, from the Albums section.
            current == ALBUMS_EDIT -> PhoneAlbumsEdit(prefs) { place = "home" }
            else -> BrowseList(prefs, current, upload, uploadLabel, open = { place = it }, up = { place = parentOf(current) })
        }
    }
}

@Composable
private fun BrowseHome(title: String, summary: String?, onBack: (() -> Unit)? = null, extra: @Composable () -> Unit = {}, albums: Boolean = false,
    hidden: Boolean = false, open: (String) -> Unit) {
    val context = LocalContext.current
    val starred by Starred.paths.collectAsState()
    LaunchedEffect(Unit) { Starred.load(context) }
    var reload by remember { mutableIntStateOf(0) }
    val counts by produceState<Map<Category, Pair<Int, Long>>>(emptyMap(), reload) { value = PhoneFiles.summary(context) }
    val space = remember(reload) { PhoneFiles.space() }
    dev.nostafobic.prism.design.PullToRefresh({ reload++ }) {
    PrismPage {
        LargeTitle(title, summary, onBack = onBack)
        extra()
        StorageCard(space.first, space.second)
        GroupLabel("Kinds")
        Category.entries.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                pair.forEach { category ->
                    val (count, bytes) = counts[category] ?: (-1 to 0L)
                    KindTile(category.label, if (count < 0) "…" else "$count · ${Formatter.formatShortFileSize(context, bytes)}", icon(category),
                        Modifier.weight(1f).fillMaxHeight()) { open("cat:${category.name}") }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        if (albums) PhoneAlbums(hidden, reload, open)
        GroupLabel("Places")
        GlassPanel(spacing = PrismSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(PrismSpace.s)) {
            PlaceRow(R.drawable.ic_star, "Starred", if (starred.isEmpty()) "Star files to find them here" else "${starred.size} starred") { open("starred") }
            PlaceRow(R.drawable.ic_phone, "Internal storage", "All folders") { open("dir:${PhoneFiles.root.path}") }
            PlaceRow(R.drawable.ic_download, "Download", "Downloads from any app") { open("dir:${File(PhoneFiles.root, "Download").path}") }
            PlaceRow(R.drawable.ic_photo, "Camera", "DCIM") { open("dir:${File(PhoneFiles.root, "DCIM").path}") }
        }
    }
    }
}

private fun icon(category: Category) = when (category) {
    Category.Images -> R.drawable.ic_image
    Category.Videos -> R.drawable.ic_video
    Category.Audio -> R.drawable.ic_music
    Category.Documents -> R.drawable.ic_doc
    Category.Archives -> R.drawable.ic_archive
    Category.Apks -> R.drawable.ic_apps
    Category.Downloads -> R.drawable.ic_download
}

@DrawableRes private fun icon(kind: FileKind) = fileKindIcon(kind)

/** Used and free space, with the bar filling as the page opens. */
@Composable
private fun StorageCard(used: Long, total: Long) {
    val context = LocalContext.current
    val target = if (total > 0) used.toFloat() / total else 0f
    var shown by remember { mutableStateOf(0f) }
    LaunchedEffect(target) { delay(120); shown = target }
    val fill by animateFloatAsState(shown, spring(dampingRatio = 0.9f, stiffness = 120f), label = "Storage")
    val p = dev.nostafobic.prism.design.Prism.palette
    // beta79 (owner chose the Cloud card's new look for this one too): the theme's own tones.
    Column(
        Modifier.entrance().fillMaxWidth().then(Modifier.toneCard(RoundedCornerShape(PrismRadius.card))).padding(PrismSpace.xl),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
    ) {
        PrismText("Phone storage", style = Prism.type.callout, color = p.muted)
        dev.nostafobic.prism.design.RollingText("${Formatter.formatShortFileSize(context, used)} used", style = Prism.type.title, color = p.ink)
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(p.well)) {
            Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).height(10.dp).clip(CircleShape).background(p.accent))
        }
        PrismText("${Formatter.formatShortFileSize(context, (total - used).coerceAtLeast(0))} free of ${Formatter.formatShortFileSize(context, total)}",
            style = Prism.type.caption, color = p.muted)
    }
}

/**
 * A folder, a kind of file or the starred files, as a sortable list with selection.
 *
 * beta22: hold a file or folder to start selecting (or tap Select). While selecting, the top bar shows how many are
 * picked and how big they are, with Select all; the tab bar becomes the actions: To cloud, Move, Copy, Delete and More
 * (share, star, ZIP, rename, details, move to the Safe, invert). Back or ✕ stops selecting.
 */
@Composable
private fun BrowseList(prefs: Preferences, place: String, upload: ((List<File>, List<File>) -> Unit)?, uploadLabel: String, open: (String) -> Unit, up: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    var sortKey by rememberSaveable(place) { mutableStateOf(prefs.fileSort) }
    val sort = FileSort.of(sortKey)
    var reload by remember { mutableIntStateOf(0) }
    val starred by Starred.paths.collectAsState()
    var selecting by rememberSaveable(place) { mutableStateOf(false) }
    val selected = remember(place) { mutableStateListOf<String>() }
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var newFolder by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true: move, false: copy
    var zipping by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var details by remember { mutableStateOf(false) }
    val folder = place.removePrefix("dir:").takeIf { place.startsWith("dir:") }?.let(::File)
    // beta77: an album's photos and videos ("album:<key>"), refreshed as sorting fills it.
    val album = place.removePrefix(ALBUM_PLACE).takeIf { place.startsWith(ALBUM_PLACE) }
    val albumsVersion by dev.nostafobic.prism.photos.PhotoAlbums.phone.version.collectAsState()
    val albumSet by dev.nostafobic.prism.photos.PhotoAlbums.albums.collectAsState()
    val albumsWork by dev.nostafobic.prism.photos.PhotoAlbums.phone.work.collectAsState()
    var movingTo by remember { mutableStateOf(false) }
    val files by produceState<List<PhoneFile>?>(null, place, sortKey, reload, prefs.showHidden, if (album != null) albumsVersion else 0) {
        value = when {
            folder != null -> PhoneFiles.list(folder, prefs.showHidden, sort)
            place == "starred" -> Starred.files(context, sort)
            album != null -> PhoneFiles.sorted(PhoneFiles.media(context, prefs.showHidden).filter { dev.nostafobic.prism.photos.PhotoAlbums.phone.albumOf(it.path) == album }, sort)
            else -> PhoneFiles.category(context, Category.valueOf(place.removePrefix("cat:")), sort, prefs.showHidden)
        }
    }
    val title = when {
        folder != null -> if (folder.path == PhoneFiles.root.path) "Internal storage" else folder.name
        place == "starred" -> "Starred"
        album != null -> albumSet.label(album)
        else -> Category.valueOf(place.removePrefix("cat:")).label
    }
    fun stop() { selecting = false; selected.clear() }
    // beta72: as the Cloud's Upload picker, a tap picks a file straight away (folders still open); no picks, no selection.
    val pickerMode = upload != null
    LaunchedEffect(selected.size) { if (pickerMode && selected.isEmpty()) selecting = false }

    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    fun toggle(file: PhoneFile) {
        if (file.path in selected) { selected.remove(file.path); dev.nostafobic.prism.design.PrismHaptics.tick(view) }
        else { selected.add(file.path); dev.nostafobic.prism.design.PrismHaptics.select(view) }
    }
    fun chosen(): List<File> = selected.map(::File)
    BackHandler(selecting) { stop() }
    val install = rememberInstaller()
    val viewer = rememberImageViewer()
    var gridTouch: MediaGridTouch? = null
    fun openFile(file: PhoneFile) {
        if (file.folder) { open("dir:${file.path}"); return }
        if (file.kind == FileKind.Apk) { install(file.file, file.name.substringBeforeLast('.')); return }
        val list = files.orEmpty()
        when (file.kind) {
            // beta26: pictures open in PRISM's own viewer, swiping through the others here.
            FileKind.Image -> {
                val pictures = list.filter { it.kind == FileKind.Image }
                viewer.showPhone(context, pictures.map { it.file }, pictures.indexOfFirst { it.path == file.path },
                    boundsOf = { key -> gridTouch?.boundsOf(key) ?: bounds[key] }, changed = { reload++ })
            }
            // Videos and songs play in PRISM's player (Open in another app is in its menu).
            FileKind.Video, FileKind.Audio -> {
                val media = list.filter { it.kind == file.kind }
                PlayerActivity.open(context, media.map { GrabFiles.uriFor(context, it.file) }, media.map { it.name }, media.indexOfFirst { it.path == file.path }.coerceAtLeast(0))
            }
            else -> runCatching { openGrowing(view, GrabFiles.uriFor(context, file.file), file.name, bounds[file.path]) }
                .onFailure { toast.show("No app here opens ${file.name}.", error = true) }
        }
    }
    fun tap(file: PhoneFile) { if (selecting || (pickerMode && !file.folder)) { selecting = true; toggle(file) } else openFile(file) }
    // How big the selection is, folders with everything in them.
    val picked = selected.toList()
    val bytes by produceState<Long?>(null, picked) { value = if (picked.isEmpty()) null else PhoneFiles.sizeOf(picked.map(::File)) }
    val canUpload = upload != null || cloudReady(context)
    // beta27: what an action did flies to where it shows: cloud uploads into the logo's Cloud piece.
    val fly = dev.nostafobic.prism.design.LocalFlyFx.current

    // The selection takes over the top bar and the tab bar.
    val bars = dev.nostafobic.prism.ui.shell.LocalShellBars.current
    androidx.compose.runtime.DisposableEffect(selecting) {
        if (selecting) {
            bars.top = {
                val all = files.orEmpty()
                SelectionTop(selected.size, bytes, all.isNotEmpty() && selected.size == all.size, close = { stop() }, toggleAll = {
                    if (selected.size == all.size) selected.clear() else { selected.clear(); selected.addAll(all.map { it.path }) }
                    dev.nostafobic.prism.design.PrismHaptics.select(view)
                })
            }
            val send: () -> Unit = {
                // beta56 (owner): folders go up whole too, with what's inside them.
                val list = chosen().filter { it.isFile }
                val folders = chosen().filter { it.isDirectory }
                when {
                    !canUpload -> toast.show("Connect PRISM Cloud first (the Cloud side).", error = true)
                    list.isEmpty() && folders.isEmpty() -> toast.show("Pick files or folders to upload.")
                    else -> {
                        sendToCloud(context, list, upload, folders); stop()
                        fly.fly(R.drawable.ic_cloud_upload, if (upload != null) "tab:cloud-backup" else "logo")
                        toast.show(uploadMessage(list, folders))
                    }
                }
            }
            bars.bottom = {
                // beta72: the Upload picker has one thing to do with a selection.
                if (pickerMode) SelectionBar(selected.isNotEmpty(), listOf(SelectionKey(R.drawable.ic_cloud_upload, uploadLabel, onClick = send)))
                else SelectionActions(selected.isNotEmpty(), uploadLabel = "To cloud", onUpload = send,
                    onMove = { picking = true }, onCopy = { picking = false },
                    onDelete = { deleting = selected.toList() }, onMore = { more = true })
            }
        }
        onDispose { bars.top = null; bars.bottom = null }
    }
    // beta25: photos as a Google Photos-style grid; a picture opens growing out of its tile and lands back.
    // beta50 (owner): videos two to a row, like the Library's.
    val grid = place == "cat:Images" || album != null
    val videos = place == "cat:Videos"
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val touch = remember { MediaGridTouch(gridState, scope) }
    gridTouch = touch
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (touch.opened != null) scope.launch { touch.landing.snapTo(1.08f); touch.landing.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 320f)) }
        onPauseOrDispose { }
    }
    val titleSummary = files.let { list ->
        when {
            list == null -> "Loading…"
            list.isEmpty() -> "Empty"
            else -> "${list.size} item${if (list.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, list.filter { !it.folder }.sumOf { it.size })}"
        }
    }
    dev.nostafobic.prism.design.PullToRefresh({ reload++ }) {
    if (grid) {
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
        dev.nostafobic.prism.ui.shell.PrismLazyGridPage(
            Modifier.mediaGridTouch(touch, selected, { selecting }, { selecting = true },
                open = { tile, _ -> files?.firstOrNull { it.path == tile.key }?.let { openFile(it) } },
                edge = edge, view = view),
            state = gridState,
        ) {
            item(key = "title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { LargeTitle(title, titleSummary, onBack = up) }
            item(key = "tools", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(bottom = PrismSpace.s)) {
                    SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() }, null)
                }
            }
            val list = files
            when {
                list == null -> item(key = "loading", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { GlassProgress(null, Modifier.fillMaxWidth()) }
                list.isEmpty() -> item(key = "empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    if (album != null) EmptyState(albumIcon(album), "Nothing here yet",
                        "Photos and videos sorted into this album appear here. To add one, hold it in another album, then More → Move to album.")
                    else EmptyState(R.drawable.ic_photo, "Nothing here", "Photos on this phone appear here.")
                }
                else -> mediaTiles(
                    list.map { f -> GridTile(f.path, f.modified, f.kind == FileKind.Video, f.name) { PhoneFiles.thumbnail(context, f) } },
                    grouped = sort.by == "date", selecting = selecting, selected = selected, touch = touch,
                    tap = { tile -> list.firstOrNull { it.path == tile.key }?.let { tap(it) } },
                    hold = { tile -> if (!selecting) { selecting = true; selected.add(tile.key) } },
                )
            }
        }
    } else PrismLazyPage {
        item(key = "title") { LargeTitle(title, titleSummary, onBack = up) }
        if (folder != null && folder.path != PhoneFiles.root.path) item(key = "path") {
            Note(folder.path.removePrefix(PhoneFiles.root.path).trimStart('/').replace("/", " / "))
        }
        item(key = "tools") {
            SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() },
                if (folder != null) ({ newFolder = true }) else null)
        }
        val list = files
        when {
            list == null -> item(key = "loading") { GlassProgress(null, Modifier.fillMaxWidth()) }
            list.isEmpty() && videos -> item(key = "empty") { EmptyState(R.drawable.ic_video, "Nothing here", "Videos on this phone appear here.") }
            list.isEmpty() -> item(key = "empty") {
                EmptyState(if (place == "starred") R.drawable.ic_star else R.drawable.ic_folder,
                    if (place == "starred") "Nothing starred yet" else "Nothing here",
                    if (place == "starred") "Hold a file, then More → Star, to keep it close." else "This place has no files.")
            }
            videos -> videoRows(list, { it.path }) { file, modifier, _ ->
                VideoCard(file.asLibraryItem(), modifier, selected = if (selecting) file.path in selected else null, longLabel = "Select",
                    onClick = { tap(file) },
                    onHold = { if (!selecting) { selecting = true; selected.add(file.path) } else toggle(file) })
            }
            else -> items(list, key = { it.path }) { file ->
                // beta27: rows slide into place, and out when they're deleted or moved.
                Box(Modifier.animateItem()) {
                    FileRow(file, file.path in starred, selecting, file.path in selected,
                        onClick = { tap(file) },
                        onLongClick = { if (!selecting) { selecting = true; selected.add(file.path) } else toggle(file) },
                        bounds = { bounds[file.path] = it })
                }
            }
        }
    }
    }
    if (newFolder && folder != null) NameDialog("New folder", "", "Create", { newFolder = false }) { name ->
        newFolder = false
        if (PhoneFiles.makeFolder(folder, name) == null) toast.show("Couldn't create that folder.", error = true) else reload++
    }
    if (deleting.isNotEmpty()) ConfirmDelete(deleting.size, { deleting = emptyList() }) {
        val targets = deleting
        deleting = emptyList()
        scope.launch {
            val removed = withContext(Dispatchers.IO) { targets.count { PhoneFiles.delete(context, File(it)) } }
            stop(); reload++
            if (removed == targets.size) dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            toast.show(if (removed == targets.size) "Deleted" else "Deleted $removed of ${targets.size}", error = removed < targets.size)
        }
    }
    if (more) {
        val single = selected.singleOrNull()?.let(::File)
        val allStarred = selected.isNotEmpty() && selected.all { it in starred }
        dev.nostafobic.prism.design.GlassMenu(listOfNotNull(
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_share, "Share") { shareFiles(context, chosen().filter { it.isFile }) },
            dev.nostafobic.prism.design.MenuItem(if (allStarred) R.drawable.ic_star_filled else R.drawable.ic_star, if (allStarred) "Remove star" else "Star") {
                val on = !selected.all { it in starred }
                selected.forEach { path -> if ((path in starred) != on) Starred.toggle(context, path) }
                toast.show(if (on) "Starred" else "Stars removed"); reload++
            },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_archive, "Compress to ZIP") { zipping = true },
            // beta77: with albums on, photos and videos can be put in another album (or a new one).
            if (albumsWork != dev.nostafobic.prism.photos.PhotoAlbums.Work.Off && chosen().any { PhoneFiles.kind(it.name).let { k -> k == FileKind.Image || k == FileKind.Video } })
                dev.nostafobic.prism.design.MenuItem(R.drawable.ic_albums, "Move to album") { movingTo = true } else null,
            single?.let { dev.nostafobic.prism.design.MenuItem(R.drawable.ic_edit, "Rename") { renaming = it } },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_info, "Details") { details = true },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_lock_folder, "Move to the Safe") {
                val list = chosen().filter { it.isFile }
                val cloud = Cloud.get(context)
                when {
                    list.isEmpty() -> toast.show("Pick files to move to the Safe.")
                    cloud.engineFor(dev.nostafobic.prism.cloud.CloudSpace.Safe) == null -> toast.show("Open the Safe first: Cloud side → Safe.", error = true)
                    else -> {
                        // Each original leaves the phone once it's safely in the Safe (or the Safe already has the same file).
                        cloud.uploadFiles(list, dev.nostafobic.prism.cloud.CloudIndex.ROOT, dev.nostafobic.prism.cloud.CloudSpace.Safe) { file, ok ->
                            if (ok) PhoneFiles.delete(context, file)
                        }
                        stop(); fly.fly(R.drawable.ic_lock, "logo")
                        toast.show(if (list.size == 1) "Moving ${list[0].name} to the Safe" else "Moving ${list.size} files to the Safe")
                    }
                }
            },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_invert, "Invert selection") {
                val all = files.orEmpty().map { it.path }
                val now = all.filter { it !in selected }
                selected.clear(); selected.addAll(now)
                dev.nostafobic.prism.design.PrismHaptics.select(view)
            },
        ), onDismiss = { more = false })
    }
    if (movingTo) MoveToAlbumMenu(album, { movingTo = false }) { key ->
        movingTo = false
        val media = chosen().filter { PhoneFiles.kind(it.name).let { k -> k == FileKind.Image || k == FileKind.Video } }.map { it.path }
        dev.nostafobic.prism.photos.PhotoAlbums.move(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Phone, media, key)
        stop()
        dev.nostafobic.prism.design.PrismHaptics.confirm(view)
        toast.show(if (media.size == 1) "Moved to ${albumSet.label(key)}" else "Moved ${media.size} to ${albumSet.label(key)}")
    }
    picking?.let { moving ->
        FolderPicker(if (moving) "Move to" else "Copy to", if (moving) "Move here" else "Copy here", folder ?: PhoneFiles.root, { picking = null }) { target ->
            picking = null
            val list = chosen()
            stop()
            toast.show(if (moving) "Moving ${list.size} item${if (list.size == 1) "" else "s"}…" else "Copying ${list.size} item${if (list.size == 1) "" else "s"}…")
            scope.launch {
                val done = list.count { (if (moving) PhoneFiles.moveInto(context, it, target) else PhoneFiles.copyInto(context, it, target)) != null }
                reload++
                if (done == list.size) dev.nostafobic.prism.design.PrismHaptics.confirm(view)
                toast.show(if (done == list.size) "${if (moving) "Moved" else "Copied"} to ${target.name.ifBlank { "Internal storage" }}"
                    else "${if (moving) "Moved" else "Copied"} $done of ${list.size}. Some couldn't be ${if (moving) "moved" else "copied"} there.", error = done < list.size)
            }
        }
    }
    if (zipping) {
        val list = chosen()
        NameDialog("Compress to ZIP", list.singleOrNull()?.name?.substringBeforeLast('.') ?: "Archive", "Compress", { zipping = false }) { name ->
            zipping = false
            val into = folder ?: list.firstOrNull()?.parentFile ?: PhoneFiles.root
            stop()
            toast.show("Compressing…")
            scope.launch {
                val zip = PhoneFiles.zip(context, list, into, name.trim())
                reload++
                if (zip != null) { dev.nostafobic.prism.design.PrismHaptics.confirm(view); toast.show("Saved ${zip.name}") }
                else toast.show("Couldn't make the ZIP. There may not be enough space.", error = true)
            }
        }
    }
    renaming?.let { file ->
        NameDialog("Rename", file.name, "Rename", { renaming = null }) { name ->
            renaming = null
            if (PhoneFiles.rename(context, file, name) == null) toast.show("Couldn't rename it. The name may already be used.", error = true)
            else { stop(); reload++ }
        }
    }
    if (details) {
        val list = chosen()
        GlassDialog({ details = false }, if (list.size == 1) "Details" else "${list.size} items", actions = { GlassButton("Done", { details = false }, kind = ButtonKind.Primary) }) {
            val folders = list.count { it.isDirectory }
            PrismText(listOfNotNull(
                (list.size - folders).takeIf { it > 0 }?.let { "$it file${if (it == 1) "" else "s"}" },
                folders.takeIf { it > 0 }?.let { "$it folder${if (it == 1) "" else "s"}" },
                bytes?.let { Formatter.formatFileSize(context, it) },
            ).joinToString(" · "))
            list.singleOrNull()?.let { one ->
                Note(one.path)
                Note("Changed " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(one.lastModified())))
                if (one.isFile) Note(PhoneFiles.mimeOf(one.name).ifBlank { "Unknown type" })
            } ?: list.mapNotNull { it.parent }.distinct().let { places -> Note(if (places.size == 1) "In ${places[0]}" else "In ${places.size} places") }
        }
    }
}

/** The selection's top bar (beta22): stop, how many and how big, select all or none. The count rolls as it changes. */
@Composable
internal fun SelectionTop(count: Int, bytes: Long?, all: Boolean, close: () -> Unit, toggleAll: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        GlassIconButton(R.drawable.ic_close, "Stop selecting", close)
        Column(Modifier.weight(1f)) {
            androidx.compose.animation.AnimatedContent(count, transitionSpec = {
                val up = targetState > initialState
                (androidx.compose.animation.slideInVertically { if (up) it else -it } + androidx.compose.animation.fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutVertically { if (up) -it else it } + androidx.compose.animation.fadeOut())
            }, label = "Count") { n ->
                PrismText(if (n == 0) "Select files" else "$n selected", style = Prism.type.headline, maxLines = 1)
            }
            Note(bytes?.let { Formatter.formatShortFileSize(context, it) } ?: "Tap files and folders")
        }
        GlassChoiceChip(if (all) "Select none" else "Select all", all, toggleAll)
    }
}

/** The selection's actions (beta22), in the tab bar's place and look. */
@Composable
internal fun SelectionActions(enabled: Boolean, uploadLabel: String, onUpload: () -> Unit, onMove: () -> Unit, onCopy: () -> Unit,
    onDelete: () -> Unit, onMore: () -> Unit) = SelectionBar(enabled, listOf(
    SelectionKey(R.drawable.ic_cloud_upload, uploadLabel, onClick = onUpload),
    SelectionKey(R.drawable.ic_move, "Move", onClick = onMove),
    SelectionKey(R.drawable.ic_copy, "Copy", onClick = onCopy),
    SelectionKey(R.drawable.ic_trash, "Delete", danger = true, onClick = onDelete),
    SelectionKey(R.drawable.ic_more, "More", onClick = onMore),
))

/** Picks a folder on the phone to move or copy into (beta22): open folders, go up, make a new one. */
@Composable
private fun FolderPicker(title: String, action: String, start: File, dismiss: () -> Unit, pick: (File) -> Unit) {
    var at by remember { mutableStateOf(start.takeIf { it.isDirectory } ?: PhoneFiles.root) }
    var reload by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val toast = LocalToast.current
    val folders by produceState<List<File>?>(null, at, reload) {
        value = withContext(Dispatchers.IO) { at.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }.orEmpty() }
    }
    GlassDialog(dismiss, title, actions = {
        GlassButton("Cancel", dismiss, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(action, { pick(at) }, kind = ButtonKind.Primary)
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            if (at.path != PhoneFiles.root.path) GlassIconButton(R.drawable.ic_chevron_back, "Up", { at = at.parentFile ?: PhoneFiles.root })
            Column(Modifier.weight(1f)) {
                PrismText(if (at.path == PhoneFiles.root.path) "Internal storage" else at.name, style = Prism.type.headline, maxLines = 1)
                Note(at.path.removePrefix(PhoneFiles.root.path).trimStart('/').replace("/", " / ").ifBlank { "Top" })
            }
            GlassIconButton(R.drawable.ic_folder_add, "New folder", { creating = true }, tint = PrismColors.Muted)
        }
        Box(Modifier.fillMaxWidth().height(300.dp)) {
            val list = folders
            when {
                list == null -> GlassProgress(null, Modifier.fillMaxWidth())
                list.isEmpty() -> Note("No folders inside. Tap $action to put them here.")
                else -> androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
                    items(list.size, key = { list[it].path }) { i ->
                        val f = list[i]
                        MenuRow(R.drawable.ic_folder, f.name) { at = f }
                    }
                }
            }
        }
    }
    if (creating) NameDialog("New folder", "", "Create", { creating = false }) { name ->
        creating = false
        val made = PhoneFiles.makeFolder(at, name)
        if (made == null) toast.show("Couldn't create that folder.", error = true) else at = made
    }
}

private fun cloudReady(context: android.content.Context) = Cloud.get(context).phase.value is CloudPhase.Ready

/** Sends files to the cloud: to [upload]'s folder when given, otherwise to "From phone". */
private fun sendToCloud(context: android.content.Context, files: List<File>, upload: ((List<File>, List<File>) -> Unit)?, folders: List<File> = emptyList()) {
    if (upload != null) { upload(files, folders); return }
    val cloud = Cloud.get(context)
    kotlinx.coroutines.MainScope().launch {
        val folder = runCatching { cloud.ensureFolder(listOf(FROM_PHONE)) }.getOrNull() ?: return@launch
        if (files.isNotEmpty()) cloud.uploadFiles(files, folder)
        // beta56: each folder as a folder under From phone, with its sub-folders.
        folders.forEach { runCatching { cloud.uploadFolder(it, listOf(FROM_PHONE)) }.onFailure { e -> PrismLog.w("cloud", "Folder upload: ${e.javaClass.simpleName}") } }
    }
}

/** Where the Files side's uploads go in the cloud. */
private const val FROM_PHONE = "From phone"

/** "Uploading clip.mp4", "Uploading 3 files", "Uploading Holiday and 2 files" (beta56). */
internal fun uploadMessage(files: List<File>, folders: List<File>): String {
    val things = buildList {
        when (folders.size) { 0 -> Unit; 1 -> add(folders[0].name); else -> add("${folders.size} folders") }
        when (files.size) { 0 -> Unit; 1 -> add(if (folders.isEmpty()) files[0].name else "1 file"); else -> add("${files.size} files") }
    }
    return "Uploading " + things.joinToString(" and ")
}

private fun shareFiles(context: android.content.Context, files: List<File>) {
    val uris = ArrayList(files.filter { it.isFile }.map { GrabFiles.uriFor(context, it) })
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(GrabFiles.mimeType(files[0].name))
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
    runCatching {
        context.startActivity(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Whether a phone file is already in PRISM Cloud (same name and size), for the cloud mark on rows (beta11). */
internal val LocalBackedUp = androidx.compose.runtime.staticCompositionLocalOf<(PhoneFile) -> Boolean> { { false } }

/** Provides [LocalBackedUp] from the cloud's folder list, kept current as the cloud changes. */
@Composable
internal fun BackupMarks(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val cloud = remember { Cloud.get(context) }
    val version by cloud.version.collectAsState()
    val phase by cloud.phase.collectAsState()
    val known = remember(version, phase) {
        cloud.engine?.index?.all()?.filter { !it.folder }?.mapTo(HashSet()) { it.name to it.size } ?: emptySet<Pair<String, Long>>()
    }
    val check: (PhoneFile) -> Boolean = remember(known) { { f -> !f.folder && (f.name to f.size) in known } }
    androidx.compose.runtime.CompositionLocalProvider(LocalBackedUp provides check, content = content)
}

/** One file or folder: preview or icon, name, size and date, star and cloud mark (the explorer kit's row, beta34). */
@Composable
internal fun FileRow(file: PhoneFile, starred: Boolean, selecting: Boolean, selected: Boolean, onClick: () -> Unit,
    detail: String? = null, backedUp: Boolean = LocalBackedUp.current(file), onLongClick: (() -> Unit)? = null,
    bounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null) {
    val context = LocalContext.current
    val described = describe(context, file)
    ExplorerRow(file.name, detail ?: described, icon(file.kind), file.folder, selecting, selected, onClick, onLongClick,
        thumbKey = file.path,
        thumb = if (file.kind == FileKind.Image || file.kind == FileKind.Video || file.kind == FileKind.Apk) ({ PhoneFiles.thumbnail(context, file) }) else null,
        bounds = bounds, description = described) {
        if (starred) PrismIcon(R.drawable.ic_star_filled, "Starred", size = 14.dp, tint = PrismColors.Caution)
        if (backedUp) PrismIcon(R.drawable.ic_cloud, "Backed up", size = 14.dp, tint = PrismColors.Success)
    }
}

private fun describe(context: android.content.Context, file: PhoneFile) = entryDetail(context, file.folder, file.size, file.modified)

// -------------------------------------------------------------------------------------------------
// Search
// -------------------------------------------------------------------------------------------------

@Composable
private fun FilesSearchPage(prefs: Preferences) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val searchViewer = rememberImageViewer()
    var text by rememberSaveable { mutableStateOf("") }
    val starred by Starred.paths.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    val install = rememberInstaller()
    val results by produceState<List<PhoneFile>?>(emptyList(), text, reload) {
        if (text.trim().length < 2) { value = emptyList(); return@produceState }
        value = null
        delay(220)
        value = PhoneFiles.search(context, text, prefs.showHidden)
    }
    PrismLazyPage {
        item(key = "title") { LargeTitle("Search", "Find any file on this phone by its name.") }
        item(key = "field") {
            GlassField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), placeholder = "File name", leading = R.drawable.ic_search,
                trailing = if (text.isNotEmpty()) ({ dev.nostafobic.prism.design.PlainIconButton(R.drawable.ic_close, "Clear", { text = "" }) }) else null)
        }
        val list = results
        when {
            list == null -> item(key = "busy") { GlassProgress(null, Modifier.fillMaxWidth()) }
            text.trim().length < 2 -> item(key = "hint") { EmptyState(R.drawable.ic_search, "Search your phone", "Type at least two letters of a file's name.") }
            list.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_search, "No matches", "Nothing on this phone is called anything like \"$text\".") }
            else -> {
                item(key = "count") { Note("${list.size} match${if (list.size == 1) "" else "es"}") }
                items(list, key = { it.path }) { file ->
                    // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
                    Box(Modifier.animateItem()) {
                    FileRow(file, file.path in starred, false, false, onClick = {
                        when {
                            file.kind == FileKind.Apk -> install(file.file, file.name.substringBeforeLast('.'))
                            file.kind == FileKind.Image -> {
                                val pictures = list.filter { it.kind == FileKind.Image }
                                searchViewer.showPhone(context, pictures.map { it.file }, pictures.indexOfFirst { it.path == file.path }, { null }) {}
                            }
                            file.kind == FileKind.Video || file.kind == FileKind.Audio ->
                                PlayerActivity.open(context, listOf(GrabFiles.uriFor(context, file.file)), listOf(file.name))
                            else -> runCatching { GrabFiles.open(context, GrabFiles.uriFor(context, file.file), file.name) }
                                .onFailure { toast.show("No app here opens ${file.name}.", error = true) }
                        }
                    }, detail = file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', "Internal storage"))
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Clean: large files and duplicates
// -------------------------------------------------------------------------------------------------

@Composable
private fun CleanPage(prefs: Preferences) {
    var view by rememberSaveable { mutableStateOf("large") }
    // beta77: Look-alikes, from the photo albums' prints.
    SubTabs(listOf("large" to "Large files", "duplicates" to "Duplicates", "look" to "Look-alikes"), view, { view = it }) { current ->
        when (current) {
            "large" -> LargeFiles(prefs)
            "duplicates" -> Duplicates()
            else -> PhoneLookAlikes(prefs)
        }
    }
}

@Composable
private fun LargeFiles(prefs: Preferences) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    val selected = remember { mutableStateListOf<String>() }
    var confirm by remember { mutableStateOf(false) }
    val files by produceState<List<PhoneFile>?>(null, reload, prefs.largeMb) { value = PhoneFiles.large(context, prefs.largeMb * 1024L * 1024L) }
    val chosen = files.orEmpty().filter { it.path in selected }
    PrismLazyPage {
        item(key = "title") { LargeTitle("Clean", "Free space: the biggest files, and copies of the same file.") }
        item(key = "summary") {
            val list = files
            GlassPanel {
                SectionTitle("Over ${prefs.largeMb} MB", list?.let { "${it.size} file${if (it.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, it.sumOf { f -> f.size })}" } ?: "Looking…")
                Note("Tap files to pick them. Change the size in Files → Settings.")
                if (chosen.isNotEmpty()) GlassButton("Delete ${chosen.size} · ${Formatter.formatShortFileSize(context, chosen.sumOf { it.size })}",
                    { confirm = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
            }
        }
        val list = files
        if (list == null) item(key = "busy") { GlassProgress(null, Modifier.fillMaxWidth()) }
        else if (list.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_weight, "No large files", "Nothing on this phone is over ${prefs.largeMb} MB.") }
        else items(list, key = { it.path }) { file ->
            // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
            Box(Modifier.animateItem()) {
            FileRow(file, false, true, file.path in selected, onClick = { if (file.path in selected) selected.remove(file.path) else selected.add(file.path) },
                detail = "${Formatter.formatShortFileSize(context, file.size)} · ${file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', "")}")
            }
        }
    }
    if (confirm) ConfirmDelete(chosen.size, { confirm = false }) {
        confirm = false
        val targets = chosen.map { it.file }
        scope.launch {
            val removed = withContext(Dispatchers.IO) { targets.count { PhoneFiles.delete(context, it) } }
            selected.clear(); reload++
            toast.show("Freed ${Formatter.formatShortFileSize(context, chosen.filter { !it.file.exists() }.sumOf { it.size })}", error = removed < targets.size)
        }
    }
}

@Composable
private fun Duplicates() {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<List<PhoneFile>>?>(null) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val selected = remember { mutableStateListOf<String>() }
    var confirm by remember { mutableStateOf(false) }
    fun scan() {
        job?.cancel()
        selected.clear(); groups = null; progress = 0 to 0
        job = scope.launch {
            val found = runCatching { PhoneFiles.duplicates(context) { done, total -> progress = done to total } }.getOrNull()
            progress = null
            if (found != null) {
                groups = found
                // Keep the oldest copy of each file (usually the original) and pick the rest.
                found.forEach { group -> selected.addAll(group.sortedBy { it.modified }.drop(1).map { it.path }) }
            }
        }
    }
    val chosen = groups.orEmpty().flatten().filter { it.path in selected }
    PrismLazyPage {
        item(key = "title") { LargeTitle("Clean", "Free space: the biggest files, and copies of the same file.") }
        item(key = "panel") {
            GlassPanel {
                SectionTitle("Duplicate files", groups?.let { list ->
                    "${list.size} group${if (list.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, list.sumOf { it.first().size * (it.size - 1) })} in extra copies"
                } ?: "Files with exactly the same content, wherever they are.")
                val p = progress
                if (p != null) {
                    GlassProgress(if (p.second > 0) p.first.toFloat() / p.second else null, Modifier.fillMaxWidth())
                    Note(if (p.second > 0) "Comparing ${p.first} of ${p.second} files of the same size…" else "Listing files…")
                    GlassButton("Stop", { job?.cancel(); progress = null }, icon = dev.nostafobic.prism.R.drawable.ic_stop, kind = ButtonKind.Danger)
                } else dev.nostafobic.prism.design.ButtonRow {
                    GlassButton(if (groups == null) "Find duplicates" else "Look again", ::scan, Modifier.weight(1f), icon = R.drawable.ic_duplicate, kind = ButtonKind.Primary)
                    if (chosen.isNotEmpty()) GlassButton("Delete ${chosen.size}", { confirm = true }, Modifier.weight(1f), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
                }
                Note("PRISM compares the files' contents, not just their names. The oldest copy of each is kept unless you change the selection.")
            }
        }
        val list = groups
        if (list != null && list.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_duplicate, "No duplicates", "Every file on this phone is one of a kind.") }
        list?.forEachIndexed { i, group ->
            item(key = "group-$i") {
                PrismText("${group.size} copies · ${Formatter.formatShortFileSize(context, group.first().size)} each", Modifier.padding(top = PrismSpace.s),
                    style = Prism.type.label, color = PrismColors.Muted)
            }
            items(group, key = { "dup-$i-${it.path}" }) { file ->
                // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
                Box(Modifier.animateItem()) {
                FileRow(file, false, true, file.path in selected, onClick = { if (file.path in selected) selected.remove(file.path) else selected.add(file.path) },
                    detail = file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', "Internal storage"))
                }
            }
        }
    }
    if (confirm) ConfirmDelete(chosen.size, { confirm = false }) {
        confirm = false
        val targets = chosen
        scope.launch {
            val removed = withContext(Dispatchers.IO) { targets.count { PhoneFiles.delete(context, it.file) } }
            groups = groups?.map { g -> g.filter { it.file.exists() } }?.filter { it.size > 1 }
            selected.clear()
            toast.show("Removed $removed extra cop${if (removed == 1) "y" else "ies"}", error = removed < targets.size)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Photo albums (beta77, N-170): sorted on this phone, shown on the Files home
// -------------------------------------------------------------------------------------------------

/** This phone's photos and videos, newest first, grouped by the album each shows in. */
private fun phoneAlbumMembers(media: List<PhoneFile>): Map<String, List<PhoneFile>> {
    val shelf = dev.nostafobic.prism.photos.PhotoAlbums.phone
    val out = LinkedHashMap<String, MutableList<PhoneFile>>()
    media.forEach { f -> shelf.albumOf(f.path)?.let { out.getOrPut(it) { ArrayList() }.add(f) } }
    return out
}

/** The Files home's Albums section: sorting starts with Sort photos, then new photos are sorted as the home opens. */
@Composable
private fun PhoneAlbums(hidden: Boolean, reload: Int, open: (String) -> Unit) {
    val context = LocalContext.current
    val albums = dev.nostafobic.prism.photos.PhotoAlbums
    LaunchedEffect(Unit) { albums.load(context) }
    val work by albums.phone.work.collectAsState()
    val version by albums.phone.version.collectAsState()
    val set by albums.albums.collectAsState()
    val items: suspend () -> List<dev.nostafobic.prism.photos.PhotoAlbums.Item> = { albums.phoneItems(context, hidden) }
    LaunchedEffect(reload, hidden) { albums.refresh(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Phone, items) }
    val media by produceState<List<PhoneFile>>(emptyList(), reload, hidden, work is dev.nostafobic.prism.photos.PhotoAlbums.Work.Ready) {
        value = if (work == dev.nostafobic.prism.photos.PhotoAlbums.Work.Off) emptyList() else PhoneFiles.media(context, hidden)
    }
    val members = remember(media, version) { phoneAlbumMembers(media) }
    val cards = remember(members, set) {
        albumCards(set, members.mapValues { it.value.size }) { key ->
            val newest = members[key]?.firstOrNull()
            newest?.path to newest?.let { f -> suspend { PhoneFiles.thumbnail(context, f) } }
        }
    }
    AlbumsSection(work, cards, "on this phone, on the phone itself", onSort = { albums.sort(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Phone, items) },
        onStop = { albums.stop(dev.nostafobic.prism.photos.PhotoAlbums.Side.Phone) }, onEdit = { open(ALBUMS_EDIT) }, open = open)
}

@Composable
private fun PhoneAlbumsEdit(prefs: Preferences, onBack: () -> Unit) {
    val context = LocalContext.current
    val version by dev.nostafobic.prism.photos.PhotoAlbums.phone.version.collectAsState()
    val media by produceState<List<PhoneFile>>(emptyList(), prefs.showHidden) { value = PhoneFiles.media(context, prefs.showHidden) }
    val counts = remember(media, version) { phoneAlbumMembers(media).mapValues { it.value.size } }
    AlbumsEditPage(counts, onBack)
}

/** Clean › Look-alikes: groups of photos that look the same (bursts, edits, re-saved copies), from the albums' prints. */
@Composable
private fun PhoneLookAlikes(prefs: Preferences) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val albums = dev.nostafobic.prism.photos.PhotoAlbums
    val side = dev.nostafobic.prism.photos.PhotoAlbums.Side.Phone
    LaunchedEffect(Unit) { albums.load(context) }
    val work by albums.phone.work.collectAsState()
    var groups by remember { mutableStateOf<List<List<LookItem>>?>(null) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val selected = remember { mutableStateListOf<String>() }
    var confirm by remember { mutableStateOf(false) }
    val viewer = rememberImageViewer()
    fun find() {
        job?.cancel()
        selected.clear()
        job = scope.launch {
            val media = PhoneFiles.media(context, prefs.showHidden)
            val byPath = media.associateBy { it.path }
            val found = runCatching { albums.lookAlikes(side, byPath.keys) { id -> byPath[id]?.let(albums::phonePicture) } }.getOrNull()
            if (found != null) {
                val list = found.map { g -> g.mapNotNull { byPath[it] }.map { f -> LookItem(f.path, f.name, f.size) { PhoneFiles.thumbnail(context, f) } } }.filter { it.size > 1 }
                groups = list
                selected.addAll(pickExtras(list))
            }
            job = null
        }
    }
    val all = groups.orEmpty().flatten()
    val picked = all.filter { it.id in selected }
    PrismLazyPage {
        item(key = "title") { LargeTitle("Clean", "Free space: the biggest files, copies of the same file, and photos that look alike.") }
        item(key = "panel") {
            LookAlikesPanel(work != dev.nostafobic.prism.photos.PhotoAlbums.Work.Off, groups, job != null, picked,
                find = ::find, stop = { job?.cancel(); job = null },
                sort = { albums.sort(context, side) { albums.phoneItems(context, prefs.showHidden) } }, delete = { confirm = true })
        }
        if (work is dev.nostafobic.prism.photos.PhotoAlbums.Work.Sorting) item(key = "sorting") {
            Note("Photos are still being sorted; look again when it's done to find them all.", modifier = Modifier.padding(horizontal = PrismSpace.xs))
        }
        val list = groups
        if (list != null && list.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_duplicate, "No look-alikes", "No two photos here look the same.") }
        list?.forEachIndexed { i, group ->
            item(key = "look-$i") {
                LookAlikeGroup(i, group, selected) { item ->
                    val file = File(item.id)
                    if (PhoneFiles.kind(file.name) == FileKind.Video) PlayerActivity.open(context, listOf(GrabFiles.uriFor(context, file)), listOf(file.name))
                    else {
                        val pictures = group.map { File(it.id) }.filter { PhoneFiles.kind(it.name) == FileKind.Image }
                        viewer.showPhone(context, pictures, pictures.indexOfFirst { it.path == item.id }.coerceAtLeast(0), { null }) {}
                    }
                }
            }
        }
    }
    if (confirm) ConfirmDelete(picked.size, { confirm = false }, note = "They're removed from the phone for good. The kept photo of each group stays.") {
        confirm = false
        val targets = picked
        scope.launch {
            val removed = withContext(Dispatchers.IO) { targets.count { PhoneFiles.delete(context, File(it.id)) } }
            groups = groups?.map { g -> g.filter { File(it.id).exists() } }?.filter { it.size > 1 }
            selected.removeAll { !File(it).exists() }
            toast.show("Removed $removed look-alike${if (removed == 1) "" else "s"}, freed ${Formatter.formatShortFileSize(context, targets.filter { !File(it.id).exists() }.sumOf { it.size })}",
                error = removed < targets.size)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Apps
// -------------------------------------------------------------------------------------------------

@Composable
private fun AppsPage(prefs: Preferences) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var system by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    var working by remember { mutableStateOf<String?>(null) }
    val apps by produceState<List<InstalledApp>?>(null, system) { value = AppBackup.apps(context, system) }
    val shown = apps.orEmpty().filter { text.isBlank() || text.trim().lowercase() in it.label.lowercase() || text.trim().lowercase() in it.pkg }
    val cloudOn = cloudReady(context)

    fun backup(targets: List<InstalledApp>, toCloud: Boolean) {
        if (targets.isEmpty() || working != null) return
        scope.launch {
            var saved = 0
            val cloud = Cloud.get(context)
            val folder = if (toCloud) runCatching { cloud.ensureFolder(listOf("App backups")) }.getOrNull() else null
            for ((i, app) in targets.withIndex()) {
                working = "Backing up ${app.label} (${i + 1} of ${targets.size})…"
                val file = runCatching { AppBackup.export(context, app) }.getOrNull() ?: continue
                if (toCloud && folder != null) { cloud.uploadFiles(listOf(file), folder) { f, _ -> f.delete() }; saved++ }
                else runCatching {
                    withContext(Dispatchers.IO) { GrabFiles.publish(context, file, prefs.destination.copy(section = "Apps"), file.name) }
                }.onSuccess { saved++ }.also { file.delete() }
            }
            working = null
            selected.clear()
            toast.show(when {
                saved == 0 -> "Couldn't back up ${if (targets.size == 1) targets[0].label else "those apps"}."
                toCloud -> "Uploading $saved app${if (saved == 1) "" else "s"} to PRISM Cloud → App backups"
                else -> "Saved $saved app${if (saved == 1) "" else "s"} to ${prefs.destination.label} / Apps"
            }, error = saved == 0)
        }
    }

    PrismLazyPage {
        item(key = "title") { LargeTitle("Apps", "Back up your apps' install files to the phone or to PRISM Cloud.") }
        item(key = "tools") {
            GlassPanel {
                GlassField(text, { text = it.take(60) }, Modifier.fillMaxWidth(), placeholder = "Find an app", leading = R.drawable.ic_search)
                ToggleRow("Show system apps", "Apps that came with the phone.", system, { system = it; selected.clear() })
                val w = working
                if (w != null) { Note(w); GlassProgress(null, Modifier.fillMaxWidth()) }
                else if (selected.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    val targets = apps.orEmpty().filter { it.pkg in selected }
                    GlassButton("Save ${targets.size} to phone", { backup(targets, false) }, icon = R.drawable.ic_download, kind = ButtonKind.Primary)
                    if (cloudOn) GlassButton("To cloud", { backup(targets, true) }, icon = R.drawable.ic_cloud_upload)
                } else Note("Tap apps to pick them. Apps from the Play Store that come in parts are saved as one .apks file.")
            }
        }
        val list = apps
        if (list == null) item(key = "busy") { GlassProgress(null, Modifier.fillMaxWidth()) }
        else if (shown.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_apps, "No apps", if (text.isBlank()) "No apps to show." else "No app matches \"$text\".") }
        else items(shown, key = { it.pkg }) { app ->
            // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
            Box(Modifier.animateItem()) {
            AppRow(app, app.pkg in selected) { if (app.pkg in selected) selected.remove(app.pkg) else selected.add(app.pkg) }
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(PrismRadius.tile)
    val icon by produceState<Bitmap?>(null, app.pkg) { value = AppBackup.icon(context, app) }
    Row(
        Modifier.entrance().fillMaxWidth().prismClickable(label = "${app.label}, ${if (selected) "picked" else "not picked"}",
            depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .clip(shape).background(if (selected) PrismColors.Well else PrismColors.Surface, shape).padding(PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            val image = icon
            if (image != null) dev.nostafobic.prism.design.FadeInImage(image, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else PrismIcon(R.drawable.ic_apps, null, size = 24.dp, tint = PrismColors.Silver)
        }
        Column(Modifier.weight(1f)) {
            PrismText(app.label, style = Prism.type.headline, maxLines = 1)
            Note(listOf(app.version.takeIf { it.isNotBlank() }?.let { "v$it" }, Formatter.formatShortFileSize(context, app.size),
                if (app.split) "in parts" else null, if (app.system) "system" else null).filterNotNull().joinToString(" · "))
        }
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (selected) PrismColors.Accent else PrismColors.Well), contentAlignment = Alignment.Center) {
            if (selected) PrismIcon(R.drawable.ic_check, null, size = 16.dp, tint = PrismColors.OnAccent)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Settings
// -------------------------------------------------------------------------------------------------

@Composable
private fun FilesSettingsPage(store: GrabStore, prefs: Preferences, granted: Boolean) {
    val context = LocalContext.current
    PrismPage {
        LargeTitle("Settings", "How the Files side shows and cleans your phone.")
        GlassPanel {
            SectionTitle("Access", if (granted) "All files access is on" else "All files access is off")
            Note("Files needs Android's \"All files access\" to see every file. It's the same permission PRISM uses for custom download folders. Nothing leaves the phone unless you upload it.")
            GlassButton(if (granted) "Review in Android settings" else "Allow in Android settings", {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, icon = R.drawable.ic_shield, kind = if (granted) ButtonKind.Secondary else ButtonKind.Primary)
        }
        GlassPanel {
            SectionTitle("Showing files")
            ToggleRow("Hidden files", "Files and folders whose names start with a dot.", prefs.showHidden, { v -> store.setPreferences { it.copy(showHidden = v) } })
            GlassSelect("Sort by", prefs.fileSort, listOf("name" to "Name A–Z", "-name" to "Name Z–A", "-date" to "Newest first", "date" to "Oldest first",
                "-size" to "Largest first", "size" to "Smallest first", "type" to "Type"), { v -> store.setPreferences { it.copy(fileSort = v) } }, Modifier.fillMaxWidth())
        }
        PhotoAlbumsSettings(dev.nostafobic.prism.photos.PhotoAlbums.Side.Phone)
        GlassPanel {
            SectionTitle("Cleaning")
            GlassSelect("Large file size", prefs.largeMb.toString(), listOf(50, 100, 250, 500, 1024).map { it.toString() to if (it >= 1024) "${it / 1024} GB" else "$it MB" },
                { v -> store.setPreferences { it.copy(largeMb = v.toInt()) } }, Modifier.fillMaxWidth())
            Note("App backups are saved in ${prefs.destination.label} / Apps, or in PRISM Cloud → App backups.")
        }
    }
}

/** beta50: a phone video as a Library item, so its card shares the Library's thumbnails, details and their caches. */
private fun PhoneFile.asLibraryItem() =
    LibraryItem(android.net.Uri.fromFile(file), name, mime.takeIf { it.startsWith("video/") } ?: "video/*", size, modified, "")
