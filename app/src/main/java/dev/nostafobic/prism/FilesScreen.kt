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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
internal fun AccessGate(title: String) {
    val context = LocalContext.current
    PrismPage {
        LargeTitle(title)
        EmptyState(R.drawable.ic_folder, "Allow access to your files",
            "To show, sort and clean every file on this phone, Android asks you to allow PRISM \"All files access\". Nothing leaves the phone.") {
            GlassButton("Allow in Android settings", {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Browser (also the "Phone" view of the Cloud side's file manager)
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
 * The phone's files. [upload] turns on "Upload to cloud" for picked files (the Cloud side's Phone view sends them to
 * the cloud folder that's open there); without it, files can still go to PRISM Cloud's "From phone" folder.
 */
@Composable
internal fun PhoneBrowser(prefs: Preferences, title: String, summary: String?, upload: ((List<File>) -> Unit)? = null, uploadLabel: String = "Upload to cloud") =
    BackupMarks { PhoneBrowserContent(prefs, title, summary, upload, uploadLabel) }

@Composable
private fun PhoneBrowserContent(prefs: Preferences, title: String, summary: String?, upload: ((List<File>) -> Unit)?, uploadLabel: String) {
    var place by rememberSaveable { mutableStateOf("home") }
    BackHandler(place != "home") { place = parentOf(place) }
    AnimatedContent(
        targetState = place,
        transitionSpec = {
            val deeper = depth(targetState) >= depth(initialState)
            (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 400f)) { if (deeper) it / 4 else -it / 4 } + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(180)) { if (deeper) -it / 6 else it / 6 } + fadeOut(tween(140)))
        },
        label = "Files place",
    ) { current ->
        if (current == "home") BrowseHome(title, summary) { place = it }
        else BrowseList(prefs, current, upload, uploadLabel, open = { place = it }, up = { place = parentOf(current) })
    }
}

@Composable
private fun BrowseHome(title: String, summary: String?, open: (String) -> Unit) {
    val context = LocalContext.current
    val starred by Starred.paths.collectAsState()
    LaunchedEffect(Unit) { Starred.load(context) }
    var reload by remember { mutableIntStateOf(0) }
    val counts by produceState<Map<Category, Pair<Int, Long>>>(emptyMap(), reload) { value = PhoneFiles.summary(context) }
    val space = remember(reload) { PhoneFiles.space() }
    dev.nostafobic.prism.design.PullToRefresh({ reload++ }) {
    PrismPage {
        LargeTitle(title, summary)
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

@DrawableRes private fun icon(kind: FileKind) = when (kind) {
    FileKind.Folder -> R.drawable.ic_folder
    FileKind.Image -> R.drawable.ic_image
    FileKind.Video -> R.drawable.ic_video
    FileKind.Audio -> R.drawable.ic_music
    FileKind.Document -> R.drawable.ic_doc
    FileKind.Archive -> R.drawable.ic_archive
    FileKind.Apk -> R.drawable.ic_apps
    FileKind.Other -> R.drawable.ic_file
}

/** Used and free space, with the bar filling as the page opens. */
@Composable
private fun StorageCard(used: Long, total: Long) {
    val context = LocalContext.current
    val target = if (total > 0) used.toFloat() / total else 0f
    var shown by remember { mutableStateOf(0f) }
    LaunchedEffect(target) { delay(120); shown = target }
    val fill by animateFloatAsState(shown, spring(dampingRatio = 0.9f, stiffness = 120f), label = "Storage")
    val p = dev.nostafobic.prism.design.Prism.palette
    Column(
        Modifier.entrance().fillMaxWidth().clip(RoundedCornerShape(PrismRadius.card)).background(p.hero).padding(PrismSpace.xl),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
    ) {
        PrismText("Phone storage", style = Prism.type.callout, color = p.onHero.copy(alpha = 0.7f))
        PrismText("${Formatter.formatShortFileSize(context, used)} used", style = Prism.type.title, color = p.onHero)
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(p.heroRaised)) {
            Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).height(10.dp).clip(CircleShape).background(p.onHero))
        }
        PrismText("${Formatter.formatShortFileSize(context, (total - used).coerceAtLeast(0))} free of ${Formatter.formatShortFileSize(context, total)}",
            style = Prism.type.caption, color = p.onHero.copy(alpha = 0.7f))
    }
}

@Composable
private fun GroupLabel(text: String) =
    PrismText(text, Modifier.padding(start = PrismSpace.xs, top = PrismSpace.xs), style = Prism.type.label, color = PrismColors.Muted)

@Composable
private fun KindTile(title: String, detail: String, @DrawableRes icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    Column(
        modifier.entrance().heightIn(min = 112.dp).prismClickable(label = "Open $title", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .glass(shape, Prism.glass).padding(PrismSpace.l),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(PrismColors.Well), contentAlignment = Alignment.Center) {
            PrismIcon(icon, null, size = 20.dp, tint = PrismColors.White)
        }
        Column {
            PrismText(title, style = Prism.type.headline)
            Note(detail)
        }
    }
}

@Composable
private fun PlaceRow(@DrawableRes icon: Int, title: String, detail: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile - 6.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).prismClickable(label = "Open $title", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .padding(horizontal = PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(PrismColors.Well), contentAlignment = Alignment.Center) {
            PrismIcon(icon, null, size = 20.dp, tint = PrismColors.White)
        }
        Column(Modifier.weight(1f)) {
            PrismText(title, style = Prism.type.headline)
            Note(detail)
        }
        PrismIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = PrismColors.Muted)
    }
}

/** A folder, a kind of file or the starred files, as a sortable list with selection. */
@Composable
private fun BrowseList(prefs: Preferences, place: String, upload: ((List<File>) -> Unit)?, uploadLabel: String, open: (String) -> Unit, up: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var sortKey by rememberSaveable(place) { mutableStateOf(prefs.fileSort) }
    val sort = FileSort.of(sortKey)
    var reload by remember { mutableIntStateOf(0) }
    val starred by Starred.paths.collectAsState()
    var selecting by rememberSaveable(place) { mutableStateOf(false) }
    val selected = remember(place) { mutableStateListOf<String>() }
    var menu by remember { mutableStateOf<PhoneFile?>(null) }
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var newFolder by remember { mutableStateOf(false) }
    val folder = place.removePrefix("dir:").takeIf { place.startsWith("dir:") }?.let(::File)
    val files by produceState<List<PhoneFile>?>(null, place, sortKey, reload, prefs.showHidden) {
        value = when {
            folder != null -> PhoneFiles.list(folder, prefs.showHidden, sort)
            place == "starred" -> Starred.files(context, sort)
            else -> PhoneFiles.category(context, Category.valueOf(place.removePrefix("cat:")), sort, prefs.showHidden)
        }
    }
    val title = when {
        folder != null -> if (folder.path == PhoneFiles.root.path) "Internal storage" else folder.name
        place == "starred" -> "Starred"
        else -> Category.valueOf(place.removePrefix("cat:")).label
    }
    BackHandler(selecting) { selecting = false; selected.clear() }
    val install = rememberInstaller()
    fun openFile(file: PhoneFile) {
        if (file.folder) { open("dir:${file.path}"); return }
        if (file.kind == FileKind.Apk) { install(file.file, file.name.substringBeforeLast('.')); return }
        runCatching { GrabFiles.open(context, GrabFiles.uriFor(context, file.file), file.name) }
            .onFailure { toast.show("No app here opens ${file.name}.", error = true) }
    }
    dev.nostafobic.prism.design.PullToRefresh({ reload++ }) {
    PrismLazyPage {
        item(key = "title") {
            val list = files
            LargeTitle(title, when {
                list == null -> "Loading…"
                list.isEmpty() -> "Empty"
                else -> "${list.size} item${if (list.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, list.filter { !it.folder }.sumOf { it.size })}"
            }, onBack = up)
        }
        if (folder != null && folder.path != PhoneFiles.root.path) item(key = "path") {
            Note(folder.path.removePrefix(PhoneFiles.root.path).trimStart('/').replace("/", " / "))
        }
        item(key = "tools") {
            SortBar(sort, { sortKey = it.key }, selecting, { selecting = it; if (!it) selected.clear() },
                if (folder != null) ({ newFolder = true }) else null)
        }
        if (selecting) item(key = "selection") {
            SelectionBar(selected.size, upload != null || cloudReady(context), uploadLabel,
                all = { files?.let { list -> selected.clear(); selected.addAll(list.filter { !it.folder }.map { it.path }) } },
                star = { selected.forEach { Starred.toggle(context, it) }; toast.show("Updated stars") },
                share = { shareFiles(context, selected.map(::File)) },
                upload = { sendToCloud(context, selected.map(::File), upload); selected.clear(); selecting = false; toast.show("Uploading to PRISM Cloud") },
                delete = { deleting = selected.toList() })
        }
        val list = files
        when {
            list == null -> item(key = "loading") { GlassProgress(null, Modifier.fillMaxWidth()) }
            list.isEmpty() -> item(key = "empty") {
                EmptyState(if (place == "starred") R.drawable.ic_star else R.drawable.ic_folder,
                    if (place == "starred") "Nothing starred yet" else "Nothing here",
                    if (place == "starred") "Open a file's menu and tap Star to keep it close." else "This place has no files.")
            }
            else -> items(list, key = { it.path }) { file ->
                FileRow(file, file.path in starred, selecting, file.path in selected,
                    onClick = {
                        if (selecting && !file.folder) { if (file.path in selected) selected.remove(file.path) else selected.add(file.path) }
                        else openFile(file)
                    }, onMore = { menu = file })
            }
        }
    }
    }
    menu?.let { file ->
        FileMenu(file, file.path in starred, upload != null || cloudReady(context), uploadLabel, dismiss = { menu = null },
            open = { menu = null; openFile(file) },
            changed = { reload++ },
            upload = { sendToCloud(context, listOf(file.file), upload); toast.show("Uploading ${file.name}") },
            delete = { menu = null; deleting = listOf(file.path) })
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
            selected.clear(); selecting = false; reload++
            toast.show(if (removed == targets.size) "Deleted" else "Deleted $removed of ${targets.size}", error = removed < targets.size)
        }
    }
}

private fun cloudReady(context: android.content.Context) = Cloud.get(context).phase.value is CloudPhase.Ready

/** Sends files to the cloud: to [upload]'s folder when given, otherwise to "From phone". */
private fun sendToCloud(context: android.content.Context, files: List<File>, upload: ((List<File>) -> Unit)?) {
    if (upload != null) { upload(files); return }
    val cloud = Cloud.get(context)
    kotlinx.coroutines.MainScope().launch {
        val folder = runCatching { cloud.ensureFolder(listOf("From phone")) }.getOrNull() ?: return@launch
        cloud.uploadFiles(files, folder)
    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SortBar(sort: FileSort, onSort: (FileSort) -> Unit, selecting: Boolean, onSelecting: (Boolean) -> Unit, newFolder: (() -> Unit)?) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
        itemVerticalAlignment = Alignment.CenterVertically) {
        listOf("name" to "Name", "size" to "Size", "date" to "Date", "type" to "Type").forEach { (key, label) ->
            val active = sort.by == key
            GlassChoiceChip(if (active) "$label ${if (sort.descending) "↓" else "↑"}" else label, active,
                { onSort(if (active) sort.copy(descending = !sort.descending) else FileSort(key, key == "size" || key == "date")) })
        }
        GlassChoiceChip(if (selecting) "Done" else "Select", selecting, { onSelecting(!selecting) })
        if (newFolder != null) GlassIconButton(R.drawable.ic_folder_add, "New folder", newFolder, tint = PrismColors.Muted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(count: Int, canUpload: Boolean, uploadLabel: String, all: () -> Unit, star: () -> Unit, share: () -> Unit, upload: () -> Unit, delete: () -> Unit) {
    GlassPanel(spacing = PrismSpace.s) {
        PrismText(if (count == 0) "Tap files to select them" else "$count selected", style = Prism.type.headline)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            GlassButton("All", all, kind = ButtonKind.Quiet)
            if (count > 0) {
                if (canUpload) GlassButton(uploadLabel, upload, icon = R.drawable.ic_cloud_upload, kind = ButtonKind.Primary)
                GlassButton("Share", share, icon = R.drawable.ic_share)
                GlassButton("Star", star, icon = R.drawable.ic_star)
                GlassButton("Delete", delete, icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
            }
        }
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

/** One file or folder: preview or icon, name, size and date, star, cloud mark, and its menu. */
@Composable
internal fun FileRow(file: PhoneFile, starred: Boolean, selecting: Boolean, selected: Boolean, onClick: () -> Unit, onMore: () -> Unit,
    detail: String? = null, backedUp: Boolean = LocalBackedUp.current(file)) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(PrismRadius.tile)
    Row(
        Modifier.entrance().fillMaxWidth().prismClickable(label = if (file.folder) "Open folder ${file.name}" else file.name,
            depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .clip(shape).background(if (selected) PrismColors.Well else PrismColors.Surface, shape).padding(PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        val thumb by produceState<Bitmap?>(null, file.path) {
            if (file.kind == FileKind.Image || file.kind == FileKind.Video || file.kind == FileKind.Apk) value = PhoneFiles.thumbnail(context, file)
        }
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(PrismColors.Well), contentAlignment = Alignment.Center) {
            val image = thumb
            if (image != null) Image(remember(image) { image.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else PrismIcon(icon(file.kind), null, size = 22.dp, tint = PrismColors.Silver)
            if (selecting && selected) Box(Modifier.fillMaxSize().background(PrismColors.Accent.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_check, null, size = 22.dp, tint = PrismColors.OnAccent)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                PrismText(file.name, Modifier.weight(1f, fill = false), style = Prism.type.headline, maxLines = 1)
                if (starred) PrismIcon(R.drawable.ic_star_filled, "Starred", size = 14.dp, tint = PrismColors.Caution)
                if (backedUp) PrismIcon(R.drawable.ic_cloud, "Backed up", size = 14.dp, tint = PrismColors.Success)
            }
            Note(detail ?: describe(context, file), modifier = Modifier.semantics { contentDescription = describe(context, file) })
        }
        if (!selecting) GlassIconButton(R.drawable.ic_more, "More for ${file.name}", onMore, tint = PrismColors.Muted)
    }
}

private fun describe(context: android.content.Context, file: PhoneFile): String {
    val date = if (file.modified > 0) DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(file.modified)) else ""
    val size = if (file.folder) "${file.size} item${if (file.size == 1L) "" else "s"}" else Formatter.formatShortFileSize(context, file.size)
    return listOf(size, date).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun FileMenu(file: PhoneFile, starred: Boolean, canUpload: Boolean, uploadLabel: String, dismiss: () -> Unit, open: () -> Unit,
    changed: () -> Unit, upload: () -> Unit, delete: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var renaming by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    GlassDialog(dismiss, file.name, actions = { GlassButton("Close", dismiss, kind = ButtonKind.Quiet) }) {
        MenuRow(if (file.folder) R.drawable.ic_folder else if (file.kind == FileKind.Apk) R.drawable.ic_apps else R.drawable.ic_eye,
            if (file.folder) "Open folder" else if (file.kind == FileKind.Apk) "Install" else "Open", open)
        if (!file.folder) MenuRow(R.drawable.ic_share, "Share") { dismiss(); shareFiles(context, listOf(file.file)) }
        MenuRow(if (starred) R.drawable.ic_star_filled else R.drawable.ic_star, if (starred) "Remove star" else "Star") {
            Starred.toggle(context, file.path); dismiss(); changed()
        }
        if (!file.folder && canUpload) MenuRow(R.drawable.ic_cloud_upload, uploadLabel) { dismiss(); upload() }
        MenuRow(R.drawable.ic_edit, "Rename") { renaming = true }
        MenuRow(R.drawable.ic_list, "Details") { details = true }
        MenuRow(R.drawable.ic_trash, "Delete", danger = true, onClick = delete)
    }
    if (renaming) NameDialog("Rename", file.name, "Rename", { renaming = false }) { name ->
        renaming = false
        if (PhoneFiles.rename(context, file.file, name) == null) toast.show("Couldn't rename it. The name may already be used.", error = true)
        else { dismiss(); changed() }
    }
    if (details) GlassDialog({ details = false }, "Details", actions = { GlassButton("Done", { details = false }, kind = ButtonKind.Primary) }) {
        Note(file.path)
        PrismText(describe(context, file))
        if (!file.folder) Note(file.mime.ifBlank { PhoneFiles.mimeOf(file.name) }.ifBlank { "Unknown type" })
    }
}

@Composable
private fun MenuRow(@DrawableRes icon: Int, text: String, onClick: () -> Unit) = MenuRow(icon, text, false, onClick)

@Composable
private fun MenuRow(@DrawableRes icon: Int, text: String, danger: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.control)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).prismClickable(label = text, depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
        .padding(horizontal = PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
        PrismIcon(icon, null, size = 20.dp, tint = if (danger) PrismColors.Fault else PrismColors.Silver)
        PrismText(text, style = Prism.type.body, color = if (danger) PrismColors.Fault else PrismColors.White)
    }
}

@Composable
private fun NameDialog(title: String, initial: String, action: String, dismiss: () -> Unit, done: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    GlassDialog(dismiss, title, actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
        GlassButton(action, { done(name) }, kind = ButtonKind.Primary, enabled = name.isNotBlank() && '/' !in name)
    }) { GlassField(name, { name = it.take(200) }, Modifier.fillMaxWidth(), placeholder = "Name") }
}

@Composable
private fun ConfirmDelete(count: Int, dismiss: () -> Unit, confirm: () -> Unit) {
    GlassDialog(dismiss, if (count == 1) "Delete this?" else "Delete $count items?", actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
        GlassButton("Delete", confirm, kind = ButtonKind.Danger)
    }) { Note("They're removed from the phone for good. Folders are deleted with everything in them.") }
}

// -------------------------------------------------------------------------------------------------
// Search
// -------------------------------------------------------------------------------------------------

@Composable
private fun FilesSearchPage(prefs: Preferences) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var text by rememberSaveable { mutableStateOf("") }
    val starred by Starred.paths.collectAsState()
    var menu by remember { mutableStateOf<PhoneFile?>(null) }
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
                    FileRow(file, file.path in starred, false, false, onClick = {
                        if (file.kind == FileKind.Apk) install(file.file, file.name.substringBeforeLast('.'))
                        else runCatching { GrabFiles.open(context, GrabFiles.uriFor(context, file.file), file.name) }
                            .onFailure { toast.show("No app here opens ${file.name}.", error = true) }
                    }, onMore = { menu = file }, detail = file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', "Internal storage"))
                }
            }
        }
    }
    menu?.let { file ->
        FileMenu(file, file.path in starred, cloudReady(context), "Upload to PRISM Cloud", { menu = null },
            open = { menu = null; runCatching { GrabFiles.open(context, GrabFiles.uriFor(context, file.file), file.name) } },
            changed = { reload++ }, upload = { sendToCloud(context, listOf(file.file), null); toast.show("Uploading ${file.name}") },
            delete = { menu = null; if (PhoneFiles.delete(context, file.file)) { reload++; toast.show("Deleted") } })
    }
}

// -------------------------------------------------------------------------------------------------
// Clean: large files and duplicates
// -------------------------------------------------------------------------------------------------

@Composable
private fun CleanPage(prefs: Preferences) {
    var view by rememberSaveable { mutableStateOf("large") }
    SubTabs(listOf("large" to "Large files", "duplicates" to "Duplicates"), view, { view = it }) { current ->
        if (current == "large") LargeFiles(prefs) else Duplicates()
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
            FileRow(file, false, true, file.path in selected, onClick = { if (file.path in selected) selected.remove(file.path) else selected.add(file.path) },
                onMore = {}, detail = "${Formatter.formatShortFileSize(context, file.size)} · ${file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', "")}")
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
                    GlassButton("Stop", { job?.cancel(); progress = null }, kind = ButtonKind.Quiet)
                } else Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassButton(if (groups == null) "Find duplicates" else "Look again", ::scan, icon = R.drawable.ic_duplicate, kind = ButtonKind.Primary)
                    if (chosen.isNotEmpty()) GlassButton("Delete ${chosen.size}", { confirm = true }, icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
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
                FileRow(file, false, true, file.path in selected, onClick = { if (file.path in selected) selected.remove(file.path) else selected.add(file.path) },
                    onMore = {}, detail = file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', "Internal storage"))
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
            AppRow(app, app.pkg in selected) { if (app.pkg in selected) selected.remove(app.pkg) else selected.add(app.pkg) }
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
            if (image != null) Image(remember(image) { image.asImageBitmap() }, null, Modifier.fillMaxSize())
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
        GlassPanel {
            SectionTitle("Cleaning")
            GlassSelect("Large file size", prefs.largeMb.toString(), listOf(50, 100, 250, 500, 1024).map { it.toString() to if (it >= 1024) "${it / 1024} GB" else "$it MB" },
                { v -> store.setPreferences { it.copy(largeMb = v.toInt()) } }, Modifier.fillMaxWidth())
            Note("App backups are saved in ${prefs.destination.label} / Apps, or in PRISM Cloud → App backups.")
        }
    }
}
