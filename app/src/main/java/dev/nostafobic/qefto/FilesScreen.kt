package dev.nostafobic.qefto

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.TipKind
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.design.partSlide
import dev.nostafobic.qefto.design.toneCard
import dev.nostafobic.qefto.design.SkeletonRow
import dev.nostafobic.qefto.design.SkeletonVideoCards
import dev.nostafobic.qefto.design.skeleton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.authError
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.ensureFolder
import dev.nostafobic.qefto.cloud.knownIndex
import dev.nostafobic.qefto.cloud.uploadFiles
import dev.nostafobic.qefto.cloud.uploadFolder
import dev.nostafobic.qefto.cloud.uploadFolderInto
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassSelect
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.design.dateTimeText
import dev.nostafobic.qefto.files.AppBackup
import dev.nostafobic.qefto.files.Category
import dev.nostafobic.qefto.files.FileKind
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.InstalledApp
import dev.nostafobic.qefto.files.Installers
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.files.installedApks
import dev.nostafobic.qefto.files.Starred
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.ui.shell.SubTabs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import dev.nostafobic.qefto.design.qeftoCombinedClickable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot

/** The Files side (N-41): this phone's storage, sorted, starred, searched and cleaned, and its apps backed up. */
@Composable
internal fun FilesScreen(store: GrabStore, prefs: Preferences, tab: Destination, go: (Destination) -> Unit) {
    val granted = rememberFilesAccess()
    when (tab) {
        Destination.FilesApps -> AppsPage(prefs)
        Destination.FilesSettings -> FilesSettingsPage(store, prefs, granted)
        // 376: allowed in Android's settings, the files open behind the question.
        else -> dev.nostafobic.qefto.design.PageSwitch(granted, label = "Files open", motion = dev.nostafobic.qefto.design.PageMotion.Open, forward = { _, to -> to }) { open ->
            if (!open) AccessGate(tab.label) else when (tab) {
                Destination.FilesSearch -> FilesSearchPage(prefs)
                Destination.FilesClean -> CleanPage(prefs)
                else -> PhoneBrowser(prefs, tr("Browse"), null, intro = PageIntro("files.browse", tr("Everything on this phone, by kind and by folder.")),
                    homeExtra = { LowSpaceTip { go(Destination.FilesClean) } })
            }
        }
    }
}

/**
 * 2.0.1 part 5b: a warning card on Files' home while this phone has under a tenth of its storage free, with Clean one tap
 * away. Closed, it comes back a week later if space is still short.
 */
@Composable
private fun LowSpaceTip(onClean: () -> Unit) {
    val context = LocalContext.current
    val (used, total) = remember { PhoneFiles.space() }
    if (total <= 0L || total - used > total / 10) return
    InlineTip("lowSpace", TipKind.Warning, tr("Running low on space"),
        tr("Only {} left on this phone. Clean can find big files and duplicates to remove.", num(Formatter.formatShortFileSize(context, total - used))),
        Modifier.padding(bottom = QeftoSpace.m), days = 7, action = tr("Clean"), onAction = onClean)
}

/** Whether QEFTO has "All files access", checked again whenever QEFTO comes back (from Android's settings). */
@Composable
internal fun rememberFilesAccess(): Boolean {
    var granted by remember { mutableStateOf(PhoneFiles.granted) }
    LifecycleResumeEffect(Unit) { granted = PhoneFiles.granted; onPauseOrDispose { } }
    return granted
}

/**
 * Installs an app file (.apk, .apks, .xapk) with QEFTO's own installer (N-43): asks for "Install unknown apps" the
 * first time, then reports how it went. 2.2.1: or hands it to the installer the phone has besides Android's
 * ([Installers]), asking once which. [own]: always the first way (a file from the Safe stays in Qefto).
 */
@Composable
internal fun rememberInstaller(own: Boolean = false): (File, String) -> Unit {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<Pair<File, String>?>(null) }
    val state by dev.nostafobic.qefto.files.ApkInstaller.status.collectAsState()
    LaunchedEffect(state) {
        when (val s = state) {
            is dev.nostafobic.qefto.files.ApkInstaller.State.Done -> { toast.show(tr("{} is installed", s.name)); dev.nostafobic.qefto.files.ApkInstaller.clear() }
            is dev.nostafobic.qefto.files.ApkInstaller.State.Failed -> { toast.show(told(s.message), error = true); dev.nostafobic.qefto.files.ApkInstaller.clear() }
            else -> Unit
        }
    }
    val withAndroid = remember(context) {
        { file: File, name: String ->
            if (!dev.nostafobic.qefto.files.ApkInstaller.allowed(context)) {
                toast.show(tr("Allow Qefto to install apps, then tap the file again"), tr("Allow")) {
                    runCatching { context.startActivity(dev.nostafobic.qefto.files.ApkInstaller.allowIntent(context)) }
                }
                runCatching { context.startActivity(dev.nostafobic.qefto.files.ApkInstaller.allowIntent(context)) }
            } else scope.launch {
                toast.show(tr("Preparing {}…", name))
                runCatching { dev.nostafobic.qefto.files.ApkInstaller.install(context, file, name) }
            }
            Unit
        }
    }
    val store = remember(context) { GrabStore.get(context) }
    fun hand(file: File, name: String, app: Installers.Other) {
        // One that doesn't take a bundle (.apks, .xapk) leaves it to Android's.
        val bundle = !file.extension.equals("apk", ignoreCase = true)
        if (!runCatching { Installers.open(context, GrabFiles.uriFor(context, file), bundle, app.pkg) }.getOrDefault(false)) withAndroid(file, name)
    }
    asking?.let { (file, name) ->
        val others = remember(file) { Installers.others(context) }
        dev.nostafobic.qefto.design.ChoiceSheet(tr("Install apps with"), "", installerChoices(others), { asking = null }) { pick ->
            store.setPreferences { it.copy(installer = pick) }
            val app = others.firstOrNull { it.pkg == pick }
            if (app == null) withAndroid(file, name) else { hand(file, name, app); toast.show(tr("{} installs apps from now on. Change it in You › Settings › Files", app.name)) }
        }
    }
    return remember(context, own) {
        { file, name ->
            when (val way = if (own) Installers.Way.Android else Installers.way(context, store.settings.value.installer)) {
                Installers.Way.Android -> withAndroid(file, name)
                is Installers.Way.App -> hand(file, name, way.other)
                is Installers.Way.Ask -> asking = file to name
            }
        }
    }
}

/** Who can install apps, as a choice: Android's installer first. */
private fun installerChoices(others: List<Installers.Other>) = listOf(Installers.ANDROID to tr("Android's installer")) + others.map { it.pkg to it.name }

@Composable
internal fun AccessGate(title: String, onBack: (() -> Unit)? = null, extra: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    QeftoPage {
        LargeTitle(title, onBack = onBack)
        EmptyState(R.drawable.ic_folder, tr("Allow access to your files"),
            tr("To show, sort and clean every file on this phone, Android asks you to allow Qefto \"All files access\". Nothing leaves the phone.")) {
            GlassButton(tr("Allow in Android settings"), {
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

/** A place in the browser, saved as text: "home", "cat:Images", "album:<key>" or "dir:/storage/emulated/0/DCIM". */
private fun parentOf(place: String): String {
    // rc37: albums are reached from Images (Albums beside its title), an album and Edit albums from Albums.
    if (place == ALBUMS) return "cat:${Category.Images.name}"
    if (place.startsWith(ALBUM_PLACE) || place == ALBUMS_EDIT) return ALBUMS
    if (!place.startsWith("dir:")) return "home"
    val path = place.removePrefix("dir:")
    val parent = File(path).parentFile
    return if (parent == null || path == PhoneFiles.root.path || !parent.path.startsWith(PhoneFiles.root.path)) "home" else "dir:${parent.path}"
}

private fun depth(place: String) = when {
    place == "home" -> 0
    place.startsWith("dir:") -> 1 + place.count { it == '/' }
    // rc37: Images → Albums → an album or Edit albums, each a page deeper (the page motion's way).
    place == ALBUMS -> 2
    place.startsWith(ALBUM_PLACE) || place == ALBUMS_EDIT -> 3
    else -> 1
}

/**
 * The phone's files. With [upload] it's a picker (beta72, owner: the Cloud side shows only the cloud, and its Upload
 * button opens the Files browser): a tap picks a file, holding a folder picks all of it, and the bar's one action
 * hands (files, folders) to [upload]; [onBack] leaves it from its home and [homeExtra] adds to that home. Without it,
 * picked files can still go to QEFTO Cloud's "From phone" folder.
 */
@Composable
internal fun PhoneBrowser(prefs: Preferences, title: String, summary: String?, upload: ((List<File>, List<File>) -> Unit)? = null,
    uploadLabel: String = tr("Upload to cloud"), onBack: (() -> Unit)? = null, homeExtra: @Composable () -> Unit = {},
    installedApps: (@Composable (back: () -> Unit) -> Unit)? = null, intro: PageIntro? = null) =
    BackupMarks { PhoneBrowserContent(prefs, title, summary, intro, upload, uploadLabel, onBack, homeExtra, installedApps) }

@Composable
private fun PhoneBrowserContent(prefs: Preferences, title: String, summary: String?, intro: PageIntro?, upload: ((List<File>, List<File>) -> Unit)?, uploadLabel: String,
    onBack: (() -> Unit)?, homeExtra: @Composable () -> Unit, installedApps: (@Composable (back: () -> Unit) -> Unit)?) {
    var place by rememberSaveable { mutableStateOf("home") }
    // rc29: Back returns where a page was opened from (Places → Download back to this home, not Internal storage).
    val trail = rememberPlaceTrail()
    fun open(from: String, to: String) {
        if (to == place) return
        if (from == place) trail.opened(from)
        place = to
    }
    fun back() {
        place = trail.back() ?: parentOf(place)
        if (place == "home") trail.clear()
    }
    BackHandler(place != "home") { back() }
    // beta64: into a folder the page comes in from the right; back, from the left (QEFTO's page motion).
    dev.nostafobic.qefto.design.PageSwitch(place, label = "Files place", forward = { from, to -> depth(to) >= depth(from) }) { current ->
        when {
            current == "home" -> BrowseHome(title, summary, intro, onBack, homeExtra, albums = upload == null, hidden = prefs.showHidden) { open(current, it) }
            // beta77: Edit albums, from the Albums section (rc37: the Albums page).
            current == ALBUMS_EDIT -> PhoneAlbumsEdit(prefs) { back() }
            // rc37 (owner: albums inside Photos): the Albums page, from the button beside Images' title.
            current == ALBUMS -> PhoneAlbums(prefs.showHidden, open = { open(current, it) }, onBack = ::back)
            // rc3 (owner: "put installed apk inside apks option and make 2 separate sections, one not installed apk, one
            // installed apk"): as the Cloud's Upload picker, APKs has two views under its title: the APK files on the
            // phone, and the installed apps (their install files go up).
            current == "cat:Apks" && installedApps != null -> {
                var view by rememberSaveable { mutableStateOf(ApkView.Files) }
                SubTabs(ApkView.entries.map { it to tr(it.label) }, view, { view = it }) { shown ->
                    when (shown) {
                        ApkView.Files -> BrowseList(prefs, current, upload, uploadLabel, open = { open(current, it) }, up = ::back)
                        ApkView.Installed -> installedApps(::back)
                    }
                }
            }
            else -> BrowseList(prefs, current, upload, uploadLabel, open = { open(current, it) }, up = ::back)
        }
    }
}

/** rc3: the two views of APKs in the Cloud's Upload picker. */
internal enum class ApkView(val label: String) { Files(msg("Not installed")), Installed(msg("Installed")) }

@Composable
private fun BrowseHome(title: String, summary: String?, intro: PageIntro?, onBack: (() -> Unit)? = null, extra: @Composable () -> Unit = {}, albums: Boolean = false,
    hidden: Boolean = false, open: (String) -> Unit) {
    val context = LocalContext.current
    val starred by Starred.paths.collectAsState()
    LaunchedEffect(Unit) { Starred.load(context) }
    var reload by remember { mutableIntStateOf(0) }
    val counts by produceState<Map<Category, Pair<Int, Long>>>(emptyMap(), reload) { value = PhoneFiles.summary(context) }
    val space = remember(reload) { PhoneFiles.space() }
    dev.nostafobic.qefto.design.PullToRefresh({ reload++ }) {
    QeftoPage {
        LargeTitle(title, summary, onBack = onBack, intro = intro)
        extra()
        StorageCard(space.first, space.second)
        GroupLabel(tr("Kinds"))
        KindGrid(Category.entries.map { category ->
            val (count, bytes) = counts[category] ?: (-1 to 0L)
            KindItem(tr(category.label), if (count < 0) "…" else num("$count · ${Formatter.formatShortFileSize(context, bytes)}"), icon(category)) {
                open("cat:${category.name}")
            }
        })
        // rc37: the albums are a page of Images now (Albums beside its title); new photos are still sorted as this opens.
        if (albums) PhoneAlbumsUpkeep(hidden, reload)
        GroupLabel(tr("Places"))
        GlassPanel(spacing = QeftoSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(QeftoSpace.s)) {
            // beta97 (owner: "star most used folders"): starred folders, a tap away. rc29 (owner: "remove Files → Places →
            // Starred"): the list of everything starred is gone; starred folders stay here, starred files keep their star.
            val folders = remember(starred) { starred.map(::File).filter { it.isDirectory }.sortedBy { it.name.lowercase() } }
            folders.forEach { f ->
                PlaceRow(R.drawable.ic_star_filled, f.name, f.parentFile?.path?.removePrefix(PhoneFiles.root.path)?.trimStart('/')?.ifBlank { null } ?: tr("Internal storage")) { open("dir:${f.path}") }
            }
            PlaceRow(R.drawable.ic_phone, tr("Internal storage"), tr("All folders")) { open("dir:${PhoneFiles.root.path}") }
            PlaceRow(R.drawable.ic_download, tr("Download"), tr("Downloads from any app")) { open("dir:${File(PhoneFiles.root, "Download").path}") }
            PlaceRow(R.drawable.ic_photo, tr("Camera"), "DCIM") { open("dir:${File(PhoneFiles.root, "DCIM").path}") }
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
}

@DrawableRes private fun icon(kind: FileKind) = fileKindIcon(kind)

/**
 * Used and free space, with the bar filling as the page opens. rc30 (owner's recording: the bar stuttered as it ended):
 * it settles to under half a pixel (fineSpring; it jumped its last 1 %, 7 px, in one frame) and is read when drawn, so
 * the card isn't composed again on every frame of the fill.
 */
@Composable
private fun StorageCard(used: Long, total: Long) {
    val context = LocalContext.current
    val target = if (total > 0) used.toFloat() / total else 0f
    val fill = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) { delay(120); fill.animateTo(target, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 120f)) }
    val p = dev.nostafobic.qefto.design.Qefto.palette
    // beta79 (owner chose the Cloud card's new look for this one too): the theme's own tones.
    Column(
        Modifier.entrance().fillMaxWidth().tipAnchor("files.storage", RoundedCornerShape(QeftoRadius.card)).then(Modifier.toneCard(RoundedCornerShape(QeftoRadius.card))).padding(QeftoSpace.xl),
        verticalArrangement = Arrangement.spacedBy(QeftoSpace.s),
    ) {
        QeftoText(tr("Phone storage"), style = Qefto.type.callout, color = p.muted)
        dev.nostafobic.qefto.design.RollingText(tr("{} used", num(Formatter.formatShortFileSize(context, used))), style = Qefto.type.title, color = p.ink)
        val accent = p.accent
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(p.well).drawBehind {
            val w = size.width * fill.value.coerceIn(0f, 1f)
            if (w > 0f) drawRoundRect(accent, size = androidx.compose.ui.geometry.Size(w, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f))
        })
        QeftoText(tr("{} free of {}", num(Formatter.formatShortFileSize(context, (total - used).coerceAtLeast(0))), num(Formatter.formatShortFileSize(context, total))),
            style = Qefto.type.caption, color = p.muted)
    }
}

/**
 * A folder, a kind of file or an album, as a sortable list with selection.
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
    var newFolder by remember { mutableStateOf(false) }
    val folder = place.removePrefix("dir:").takeIf { place.startsWith("dir:") }?.let(::File)
    // beta77: an album's photos and videos ("album:<key>"), refreshed as sorting fills it.
    val album = place.removePrefix(ALBUM_PLACE).takeIf { place.startsWith(ALBUM_PLACE) }
    val albumsVersion by dev.nostafobic.qefto.photos.PhotoAlbums.phone.version.collectAsState()
    val albumSet by dev.nostafobic.qefto.photos.PhotoAlbums.albums.collectAsState()
    val files by produceState<List<PhoneFile>?>(null, place, sortKey, reload, prefs.showHidden, if (album != null) albumsVersion else 0) {
        value = when {
            folder != null -> PhoneFiles.list(folder, prefs.showHidden, sort)
            album != null -> PhoneFiles.sorted(PhoneFiles.media(context, prefs.showHidden).filter { it.kind == FileKind.Image && dev.nostafobic.qefto.photos.PhotoAlbums.phone.albumOf(it.path) == album }, sort)
            else -> PhoneFiles.category(context, Category.valueOf(place.removePrefix("cat:")), sort, prefs.showHidden)
        }
    }
    // rc3 (owner chose "every APK file, each marked Installed when that app is already on the phone"): in the Upload
    // picker's APKs, the files whose app is on this phone say so.
    val appOnPhone by produceState(emptySet<String>(), files, place) {
        value = if (place == "cat:Apks" && upload != null) PhoneFiles.installedApks(context, files.orEmpty()) else emptySet()
    }
    val title = when {
        folder != null -> if (folder.path == PhoneFiles.root.path) tr("Internal storage") else folder.name
        album != null -> albumSet.label(album)
        else -> tr(Category.valueOf(place.removePrefix("cat:")).label)
    }
    fun stop() { selecting = false; selected.clear() }
    // beta72: as the Cloud's Upload picker, a tap picks a file straight away (folders still open); no picks, no selection.
    val pickerMode = upload != null
    LaunchedEffect(selected.size) { if (pickerMode && selected.isEmpty()) selecting = false }

    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    fun toggle(file: PhoneFile) {
        if (file.path in selected) { selected.remove(file.path); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) }
        else { selected.add(file.path); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }
    PruneSelection(selected, files?.map { it.path })
    BackHandler(selecting) { stop() }
    val install = rememberInstaller()
    val viewer = rememberImageViewer()
    val page = dev.nostafobic.qefto.design.LocalPagePlace.current
    var gridTouch: MediaGridTouch? = null
    fun openFile(file: PhoneFile) {
        if (file.folder) { open("dir:${file.path}"); return }
        if (file.kind == FileKind.Apk) { install(file.file, file.name.substringBeforeLast('.')); return }
        val list = files.orEmpty()
        when (file.kind) {
            // beta26: pictures open in QEFTO's own viewer, swiping through the others here.
            FileKind.Image -> {
                val pictures = list.filter { it.kind == FileKind.Image }
                viewer.showPhone(context, pictures.map { it.file }, pictures.indexOfFirst { it.path == file.path },
                    boundsOf = { key -> gridTouch?.boundsOf(key) ?: bounds[key] }, page = page, changed = { reload++ })
            }
            // Videos and songs play in QEFTO's player (Open in another app is in its menu).
            FileKind.Video, FileKind.Audio -> {
                val media = list.filter { it.kind == file.kind }
                PlayerActivity.open(context, media.map { GrabFiles.uriFor(context, it.file) }, media.map { it.name }, media.indexOfFirst { it.path == file.path }.coerceAtLeast(0))
            }
            else -> runCatching { openGrowing(view, GrabFiles.uriFor(context, file.file), file.name, bounds[file.path]) }
                .onFailure { toast.show(tr("No app here opens {}.", file.name), error = true) }
        }
    }
    fun tap(file: PhoneFile) { if (selecting || (pickerMode && !file.folder)) { selecting = true; toggle(file) } else openFile(file) }
    // beta25: photos as a Google Photos-style grid; a picture opens growing out of its tile and lands back.
    // beta50 (owner): videos two to a row, like the Library's.
    val grid = place == "cat:Images" || album != null
    val videos = place == "cat:Videos"
    // 2.0.1 part 5: the cloud mark on photo tiles and video cards too, as on rows.
    val backedUp = LocalBackedUp.current
    // beta91 (owner: "the group series option … should be across the app"; chose the Videos views): series and sets of
    // movies as one card, as in the Library, with the same switch (kept for Files) and a page per group.
    val groupPrefs = remember { context.getSharedPreferences("qefto.files", android.content.Context.MODE_PRIVATE) }
    var grouping by remember { mutableStateOf(groupPrefs.getBoolean("group", true)) }
    var openGroup by rememberSaveable(place) { mutableStateOf<String?>(null) }
    val groupEntries = remember(files, grouping, videos) {
        val all = files.orEmpty()
        if (!videos) emptyList() else if (grouping) VideoGroups.group(all) { it.name } else all.map { VideoGroups.Entry.Single(it) }
    }
    val shownGroup = groupEntries.firstNotNullOfOrNull { e -> (e as? VideoGroups.Entry.Group)?.takeIf { it.title == openGroup } }
    BackHandler(shownGroup != null && !selecting) { openGroup = null }
    // rc35 (N-309): hold a video or row and move to pick everything between (DragSelect.kt); photos have their grid's own.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val drag = rememberDragSelect(selected, { selecting }) {
        when {
            videos && shownGroup != null -> shownGroup.items.map { SweepEntry(it.path, listOf(it.path)) }
            videos -> groupEntries.map { e ->
                when (e) {
                    is VideoGroups.Entry.Single -> SweepEntry(e.item.path, listOf(e.item.path))
                    is VideoGroups.Entry.Group -> SweepEntry("group:" + e.title, e.items.map { it.path })
                }
            }
            else -> files.orEmpty().map { SweepEntry(it.path, listOf(it.path)) }
        }
    }
    // rc6 (owner's item 10, N-251): a series opened comes in from the right, all the videos back from the left; the
    // title and tools stay, and the list keeps its place.
    val slide = dev.nostafobic.qefto.design.rememberPartSlide(shownGroup?.title) { _, to -> to != null }
    /** A group card picks or drops all of its videos at once (beta94, owner: "I can't select a video group"). */
    fun toggleGroup(paths: List<String>) {
        if (paths.all { it in selected.asSet() }) { selected.removeAll(paths.toSet()); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) }
        else { selected.addAll(paths.filter { it !in selected.asSet() }); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }

    // N-366: grouped by day once for these files, not each time the grid is built.
    val pictures = rememberMediaGroups(files, backedUp, grid, grouped = sort.by == "date") {
        if (!grid) emptyList()
        else files.orEmpty().map { f -> GridTile(f.path, f.modified, f.kind == FileKind.Video, f.name, cloud = backedUp(f)) { PhoneFiles.thumbnail(context, f) } }
    }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val touch = rememberMediaGridTouch(gridState, scope)
    gridTouch = touch
    // 2.0.1 part 5 (item 21): the picture on show stays in view behind the viewer.
    ViewerFollow(touch)
    // N-354: the tile a picture closed into no longer swells to 108 % and springs back when the page comes back; it is
    // simply there, in the frame the picture lands.
    val titleSummary = files.let { list ->
        when {
            list == null -> tr("Loading…")
            list.isEmpty() -> tr("Empty")
            else -> num(Formatter.formatShortFileSize(context, list.filter { !it.folder }.sumOf { it.size })).let { size -> if (list.size == 1) tr("1 item · {}", size) else tr("{} items · {}", list.size, size) }
        }
    }
    // rc37 (owner: "put albums inside photos section"): Albums beside Images' title (not in the Upload picker).
    val albumsButton: (@Composable () -> Unit)? = if (place == "cat:${Category.Images.name}" && !pickerMode) ({ AlbumsTitleButton(title, { open(ALBUMS) }) }) else null
    dev.nostafobic.qefto.design.PullToRefresh({ reload++ }) {
    if (grid) {
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
        dev.nostafobic.qefto.ui.shell.QeftoLazyGridPage(
            Modifier.mediaGridTouch(touch, selected, { selecting }, { selecting = true },
                open = { tile, _ -> files?.firstOrNull { it.path == tile.key }?.let { openFile(it) } },
                edge = edge, view = view),
            state = gridState,
        ) {
            item(key = "title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { LargeTitle(title, titleSummary, onBack = up, trailing = albumsButton) }
            item(key = "tools", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                // The checkup's E9: the grid's own gap is 4 dp; the tools stand as far from the title as on every other page.
                Box(Modifier.padding(top = QeftoSpace.m, bottom = QeftoSpace.s)) {
                    SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() }, null)
                }
            }
            val list = files
            when {
                // beta89 (owner): tiles shaped like the photos stand in while they load.
                list == null -> items(18, key = { "loading-$it" }) { Box(Modifier.aspectRatio(1f).skeleton(RoundedCornerShape(12.dp))) }
                list.isEmpty() -> item(key = "empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                    if (album != null) EmptyState(albumIcon(album), tr("Nothing here yet"),
                        tr("Photos and videos sorted into this album appear here. To add one, hold it in another album, then More → Move to album."))
                    else EmptyState(R.drawable.ic_photo, tr("Nothing here"), tr("Photos on this phone appear here."))
                }
                else -> mediaTiles(pictures, selecting = selecting, selected = selected, touch = touch,
                    tap = { tile -> list.firstOrNull { it.path == tile.key }?.let { tap(it) } },
                    hold = { tile -> if (!selecting) { selecting = true; selected.add(tile.key) } },
                )
            }
        }
    } else QeftoLazyPage(Modifier.dragSelect(drag, listState), state = listState) {
        item(key = "title") { LargeTitle(title, titleSummary, onBack = up, trailing = albumsButton) }
        if (folder != null && folder.path != PhoneFiles.root.path) item(key = "path") {
            Note(folder.path.removePrefix(PhoneFiles.root.path).trimStart('/').replace("/", " / "))
        }
        item(key = "tools") {
            // beta97: a folder can be starred where it is.
            val here = folder?.takeIf { it.path != PhoneFiles.root.path }
            SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() },
                if (folder != null) ({ newFolder = true }) else null,
                tools = if (here == null || pickerMode) emptyList() else listOf(
                    if (here.path in starred) ExplorerTool(R.drawable.ic_star_filled, tr("Starred")) { Starred.toggle(context, here.path); toast.show(tr("Star removed")) }
                    else ExplorerTool(R.drawable.ic_star, tr("Star")) { Starred.toggle(context, here.path); toast.show(tr("Starred: it's on Browse")) }))
        }
        val list = files
        // beta89 (owner chose "Continue watching"): the phone's videos you stopped part-way, above the rest.
        if (videos && list != null && list.size > 1 && shownGroup == null) item(key = "grouping") {
            dev.nostafobic.qefto.design.GlassChoiceChip(tr("Group series"), grouping, {
                grouping = !grouping
                groupPrefs.edit().putBoolean("group", grouping).apply()
            }, Modifier.partSlide(slide))
        }
        if (videos && list != null && !selecting && shownGroup == null) item(key = "continue") {
            val memory by PlaybackMemory.version.collectAsState()
            val going = remember(list, memory) { continuing(context, list.map { it.asLibraryItem() }) }
            Box(Modifier.partSlide(slide)) {
                ContinueWatching(going) { item -> list.firstOrNull { it.asLibraryItem().uri == item.uri }?.let { tap(it) } }
            }
        }
        when {
            // beta89 (owner): rows (or video cards) shaped like what's coming stand in while it loads.
            list == null -> if (videos) items(3, key = { "loading-$it" }) { SkeletonVideoCards(it) }
                else cardSkeleton(8)
            list.isEmpty() && videos -> item(key = "empty") { EmptyState(R.drawable.ic_video, tr("Nothing here"), tr("Videos on this phone appear here."), Modifier.animateItem()) }
            list.isEmpty() -> item(key = "empty") {
                EmptyState(R.drawable.ic_folder, tr("Nothing here"), tr("This place has no files."), Modifier.animateItem())
            }
            videos && shownGroup != null -> {
                // One series or set of movies, in watching order; playing goes on to the next.
                val group = shownGroup
                item(key = "group-title") {
                    // rc7 (owner: two identical round back buttons "do different jobs"): leaving the series is a small chip above
                    // its title ("‹ All videos"), not the big round button that leaves the Videos page.
                    Column(Modifier.partSlide(slide), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        dev.nostafobic.qefto.design.SeriesBack { openGroup = null }
                        QeftoText(group.title, style = Qefto.type.title, maxLines = 2)
                        Note(tr("{} videos · {}", group.items.size, num(Formatter.formatShortFileSize(context, group.items.sumOf { it.size }))))
                    }
                }
                videoRows(group.items, { it.path }) { file, modifier, index ->
                    VideoCard(file.asLibraryItem(), modifier.partSlide(slide).dragSelectable(drag, file.path), number = index + 1, selected = if (selecting) file.path in selected.asSet() else null, longLabel = tr("Select"), backedUp = backedUp(file),
                        onClick = {
                            if (selecting) toggle(file)
                            else PlayerActivity.open(context, group.items.map { GrabFiles.uriFor(context, it.file) }, group.items.map { it.name }, index)
                        },
                        onHold = { if (!selecting) { selecting = true; selected.add(file.path) } else toggle(file) })
                }
            }
            videos -> videoRows(groupEntries, { e -> when (e) { is VideoGroups.Entry.Single -> e.item.path; is VideoGroups.Entry.Group -> "group:" + e.title } }) { e, modifier, _ ->
                when (e) {
                    is VideoGroups.Entry.Single -> VideoCard(e.item.asLibraryItem(), modifier.partSlide(slide).dragSelectable(drag, e.item.path), selected = if (selecting) e.item.path in selected.asSet() else null, longLabel = tr("Select"), backedUp = backedUp(e.item),
                        onClick = { tap(e.item) },
                        onHold = { if (!selecting) { selecting = true; selected.add(e.item.path) } else toggle(e.item) })
                    is VideoGroups.Entry.Group -> {
                        val paths = e.items.map { it.path }
                        VideoCard(e.items.first().asLibraryItem(), modifier.partSlide(slide).dragSelectable(drag, "group:" + e.title),
                            group = VideoGroups.Entry.Group(e.title, e.items.map { it.asLibraryItem() }),
                            selected = if (selecting) paths.all { it in selected.asSet() } else null, longLabel = tr("Select"), backedUp = e.items.all(backedUp),
                            onClick = { if (selecting) toggleGroup(paths) else openGroup = e.title },
                            onHold = { if (!selecting) { selecting = true; selected.addAll(paths.filter { it !in selected.asSet() }) } else toggleGroup(paths) })
                    }
                }
            }
            // beta27: rows slide into place, and out when they're deleted or moved.
            else -> cardItems(list, key = { it.path }) { file ->
                Box(Modifier.dragSelectable(drag, file.path)) {
                    FileRow(file, file.path in starred, selecting, file.path in selected.asSet(),
                        onClick = { tap(file) },
                        detail = if (file.path in appOnPhone) tr("Installed · {}", describe(context, file)) else null,
                        onLongClick = { if (!selecting) { selecting = true; selected.add(file.path) } else toggle(file) },
                        bounds = { bounds[file.path] = it })
                }
            }
        }
    }
    }
    if (newFolder && folder != null) NameDialog(tr("New folder"), "", tr("Create"), { newFolder = false }, taken = { phoneNameTaken(folder, it) }) { name ->
        newFolder = false
        if (PhoneFiles.makeFolder(folder, name) == null) toast.show(tr("Couldn't create that folder."), error = true) else reload++
    }
    // rc38 (N-312): the selection's bars and actions, shared with Search (PhoneSelectionTools).
    PhoneSelectionTools(selecting, selected, ::stop, shown = shownGroup?.items ?: files.orEmpty(), folder = folder, album = album,
        upload = upload, uploadLabel = uploadLabel, changed = { reload++ })
}

/**
 * A phone selection's tools (beta22; rc38, N-312: shared with Search, so a result held there can do whatever a folder's
 * selection can): while [selecting], the top bar shows how many and how big with Select all, and the tab bar becomes To
 * cloud, Move, Copy, Delete and More (Share, Star, ZIP, albums, Rename, Details, the Safe, Invert selection), with the
 * dialogs they open. [selected] holds paths; [stop] ends selecting; Select all and Invert cover [shown] (what the page
 * shows). Move and Copy's picker starts in [folder] (else Internal storage), where a ZIP goes too (else beside the first
 * pick). On an album's page ([album]) More can take pictures out of it. As the Cloud's Upload picker ([upload]) the bar
 * has one key, [uploadLabel]. [changed] is called when files changed, so the page reads them again.
 */
@Composable
private fun PhoneSelectionTools(selecting: Boolean, selected: SnapshotStateList<String>, stop: () -> Unit, shown: List<PhoneFile>,
    folder: File?, album: String?, upload: ((List<File>, List<File>) -> Unit)?, uploadLabel: String, changed: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val starred by Starred.paths.collectAsState()
    val albumSet by dev.nostafobic.qefto.photos.PhotoAlbums.albums.collectAsState()
    val albumsWork by dev.nostafobic.qefto.photos.PhotoAlbums.phone.work.collectAsState()
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var more by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true: move, false: copy
    var zipping by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<File?>(null) }
    var details by remember { mutableStateOf(false) }
    var movingTo by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf<FolderUpload?>(null) }
    // beta72: as the Cloud's Upload picker, the bar has one key.
    val pickerMode = upload != null
    fun chosen(): List<File> = selected.map(::File)
    // How big the selection is, folders with everything in them.
    val picked = selected.toList()
    val bytes by produceState<Long?>(null, picked) { value = if (picked.isEmpty()) null else PhoneFiles.sizeOf(picked.map(::File)) }
    val canUpload = upload != null || cloudReady(context)
    // beta27: what an action did flies to where it shows: cloud uploads into the logo's Cloud piece.
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    // beta94 (owner: selecting all inside a series deleted the videos outside it too): Select all and Invert cover what
    // the page shows, so inside a group only that group's videos.
    val selectable by androidx.compose.runtime.rememberUpdatedState(shown)

    // The selection takes over the top bar and the tab bar.
    val bars = dev.nostafobic.qefto.ui.shell.LocalShellBars.current
    androidx.compose.runtime.DisposableEffect(selecting) {
        if (selecting) {
            bars.top = {
                val all = selectable
                SelectionTop(selected.size, bytes, all.isNotEmpty() && selected.size == all.size, close = { stop() }, toggleAll = {
                    if (selected.size == all.size) selected.clear() else { selected.clear(); selected.addAll(all.map { it.path }) }
                    dev.nostafobic.qefto.design.QeftoHaptics.select(view)
                })
            }
            val send: () -> Unit = {
                // beta56 (owner): folders go up whole too, with what's inside them.
                val list = chosen().filter { it.isFile }
                val folders = chosen().filter { it.isDirectory }
                when {
                    !canUpload -> toast.show(tr("Connect Qefto Cloud first (the Cloud side)."), error = true)
                    list.isEmpty() && folders.isEmpty() -> toast.show(tr("Pick files or folders to upload."))
                    // beta97: on the Files side, folders' files already in the cloud are asked about first (FolderTwinsGate).
                    folders.isNotEmpty() && upload == null -> {
                        stop()
                        asking = FolderUpload(folders, dev.nostafobic.qefto.cloud.CloudSpace.Cloud, if (folders.size == 1) folders[0].name else tr("these folders")) { moves ->
                            sendToCloud(context, list, null, folders, moves) { toast.show(it, error = true) }
                            fly.fly(R.drawable.ic_cloud_upload, "logo")
                            toast.show(uploadMessage(list, folders))
                        }
                    }
                    else -> {
                        sendToCloud(context, list, upload, folders) { toast.show(it, error = true) }; stop()
                        fly.fly(R.drawable.ic_cloud_upload, if (upload != null) "tab:cloud-backup" else "logo")
                        toast.show(uploadMessage(list, folders))
                    }
                }
            }
            bars.bottom = {
                // beta72: the Upload picker has one thing to do with a selection.
                if (pickerMode) SelectionBar(selected.isNotEmpty(), listOf(SelectionKey(R.drawable.ic_cloud_upload, uploadLabel, onClick = send)))
                else SelectionActions(selected.isNotEmpty(), uploadLabel = tr("To cloud"), onUpload = send,
                    onMove = { picking = true }, onCopy = { picking = false },
                    onDelete = { deleting = selected.toList() }, onMore = { more = true })
            }
        }
        val leave = bars.leaving(selecting)
        onDispose { leave() }
    }
    FolderTwinsGate(asking) { asking = null }
    if (deleting.isNotEmpty()) ConfirmDelete(deleting.size, { deleting = emptyList() },
        note = if (album != null) tr("They're deleted from the phone for good, not only from this album. To keep them, use More → Remove from album.")
            else tr("They're removed from the phone for good. Folders are deleted with everything in them.")) {
        val targets = deleting
        deleting = emptyList()
        stop()
        // 2.0.1 part 2 (owner, item 3): a job of its own, so a big folder shows how far it is and can be cancelled.
        dev.nostafobic.qefto.files.FileJobs.delete(context, targets.map(::File)) { outcome ->
            val removed = outcome.ok
            changed()
            if (removed == targets.size) dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
            toast.show(when {
                outcome.stopped -> tr("Deleting stopped")
                removed == targets.size -> tr("Deleted")
                else -> tr("Deleted {} of {}", removed, targets.size)
            }, error = !outcome.stopped && removed < targets.size)
        }
    }
    if (more) {
        val single = selected.singleOrNull()?.let(::File)
        val allStarred = selected.isNotEmpty() && selected.all { it in starred }
        dev.nostafobic.qefto.design.GlassMenu(listOfNotNull(
            // rc2 (owner's item-1 loophole A: folders in a selection were skipped silently): folders share what's in them.
            dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_share, tr("Share")) {
                val picks = chosen()
                scope.launch {
                    val list = withContext(Dispatchers.IO) { phoneFilesOf(picks) }
                    when {
                        list.isEmpty() -> toast.show(tr("Nothing to share: the folders are empty."))
                        list.size > PHONE_SHARE_LIMIT -> toast.show(tr("That's {} files: share up to {} at once, or make a ZIP.", list.size, PHONE_SHARE_LIMIT), error = true)
                        else -> shareFiles(context, list) { toast.show(tr("Couldn't share them. Try fewer at once."), error = true) }
                    }
                }
            },
            dev.nostafobic.qefto.design.MenuItem(if (allStarred) R.drawable.ic_star_filled else R.drawable.ic_star, if (allStarred) tr("Remove star") else tr("Star")) {
                val on = !selected.all { it in starred }
                selected.forEach { path -> if ((path in starred) != on) Starred.toggle(context, path) }
                toast.show(if (on) tr("Starred") else tr("Stars removed")); changed()
            },
            dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_archive, tr("Compress to ZIP")) { zipping = true },
            // rc2 (owner's item-1 loophole B): in an album, pictures can leave it without being deleted.
            if (album != null) dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_close, tr("Remove from album")) {
                val ids = selected.toList()
                dev.nostafobic.qefto.photos.PhotoAlbums.remove(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone, ids)
                stop(); dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
                toast.show(if (ids.size == 1) tr("Removed from {}; it's still on your phone", albumSet.label(album)) else tr("Removed {} from {}; they're still on your phone", ids.size, albumSet.label(album)))
            } else null,
            // beta77: with albums on, photos and videos can be put in another album (or a new one).
            if (albumsWork != dev.nostafobic.qefto.photos.PhotoAlbums.Work.Off && chosen().any { PhoneFiles.kind(it.name) == FileKind.Image })
                dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_albums, tr("Move to album")) { movingTo = true } else null,
            single?.let { dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_edit, tr("Rename")) { renaming = it } },
            dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_info, tr("Details")) { details = true },
            dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_lock_folder, tr("Move to the Safe")) {
                val list = chosen().filter { it.isFile }
                // rc2 (owner's item-1 loophole A): folders go into the Safe whole, as the Cloud's Upload → Move does.
                val folders = chosen().filter { it.isDirectory }
                val cloud = Cloud.get(context)
                when {
                    list.isEmpty() && folders.isEmpty() -> toast.show(tr("Pick files or folders to move to the Safe."))
                    cloud.engineFor(dev.nostafobic.qefto.cloud.CloudSpace.Safe) == null -> toast.show(tr("Open the Safe first: Cloud side → Safe."), error = true)
                    else -> {
                        // Each original leaves the phone once it's safely in the Safe (or the Safe already has the same file).
                        if (list.isNotEmpty()) cloud.uploadFiles(list, dev.nostafobic.qefto.cloud.CloudIndex.ROOT, dev.nostafobic.qefto.cloud.CloudSpace.Safe) { file, ok ->
                            if (ok) PhoneFiles.delete(context, file)
                        }
                        folders.forEach { cloud.uploadFolderInto(it, dev.nostafobic.qefto.cloud.CloudIndex.ROOT, dev.nostafobic.qefto.cloud.CloudSpace.Safe, removeOriginals = true) }
                        stop(); fly.fly(R.drawable.ic_lock, "logo")
                        val things = listOfNotNull(
                            list.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) it[0].name else tr("{} files", it.size) },
                            folders.takeIf { it.isNotEmpty() }?.let { if (it.size == 1) tr("the folder {}", it[0].name) else tr("{} folders", it.size) })
                        toast.show(tr("Moving {} to the Safe", both(things)))
                    }
                }
            },
            dev.nostafobic.qefto.design.MenuItem(R.drawable.ic_invert, tr("Invert selection")) {
                val all = selectable.map { it.path }
                val now = all.filter { it !in selected.asSet() }
                selected.clear(); selected.addAll(now)
                dev.nostafobic.qefto.design.QeftoHaptics.select(view)
            },
        ), onDismiss = { more = false })
    }
    if (movingTo) MoveToAlbumMenu(album, { movingTo = false }) { key ->
        movingTo = false
        val media = chosen().filter { PhoneFiles.kind(it.name) == FileKind.Image }.map { it.path }
        dev.nostafobic.qefto.photos.PhotoAlbums.move(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone, media, key)
        stop()
        dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
        toast.show(if (media.size == 1) tr("Moved to {}", albumSet.label(key)) else tr("Moved {} to {}", media.size, albumSet.label(key)))
    }
    picking?.let { moving ->
        FolderPicker(if (moving) tr("Move to") else tr("Copy to"), if (moving) tr("Move here") else tr("Copy here"), folder ?: PhoneFiles.root, { picking = null }) { target ->
            picking = null
            val list = chosen()
            stop()
            // rc20: on QEFTO's own scope with its progress in a notification, so leaving this screen doesn't stop it.
            // 2.0.1 part 2: the progress pop-up (JobsMark.kt) says it's going, in place of a "Copying…" toast.
            dev.nostafobic.qefto.files.FileJobs.copy(context, list, target, moving) { outcome ->
                val done = outcome.ok
                changed()
                when {
                    outcome.stopped -> toast.show(if (moving) tr("Moving stopped") else tr("Copying stopped"))
                    done == list.size -> { dev.nostafobic.qefto.design.QeftoHaptics.confirm(view); target.name.ifBlank { tr("Internal storage") }.let { toast.show(if (moving) tr("Moved to {}", it) else tr("Copied to {}", it)) } }
                    else -> toast.show(if (moving) tr("Moved {} of {}. Some couldn't be moved there.", done, list.size) else tr("Copied {} of {}. Some couldn't be copied there.", done, list.size), error = true)
                }
            }
        }
    }
    if (zipping) {
        val list = chosen()
        NameDialog(tr("Compress to ZIP"), list.singleOrNull()?.name?.substringBeforeLast('.') ?: tr("Archive"), tr("Compress"), { zipping = false }) { name ->
            zipping = false
            val into = folder ?: list.firstOrNull()?.parentFile ?: PhoneFiles.root
            stop()
            dev.nostafobic.qefto.files.FileJobs.zip(context, list, into, name.trim()) { outcome ->
                val zip = outcome.zip
                changed()
                when {
                    outcome.stopped -> toast.show(tr("Compressing stopped"))
                    zip != null -> { dev.nostafobic.qefto.design.QeftoHaptics.confirm(view); toast.show(tr("Saved {}", zip.name)) }
                    else -> toast.show(tr("Couldn't make the ZIP. There may not be enough space."), error = true)
                }
            }
        }
    }
    renaming?.let { file ->
        NameDialog(tr("Rename"), file.name, tr("Rename"), { renaming = null }, taken = { name -> file.parentFile?.let { phoneNameTaken(it, name, except = file) } }) { name ->
            renaming = null
            if (PhoneFiles.rename(context, file, name) == null) toast.show(tr("Couldn't rename it. The name may already be used."), error = true)
            else { stop(); changed() }
        }
    }
    if (details) {
        val list = chosen()
        GlassDialog({ details = false }, if (list.size == 1) tr("Details") else trAs("${list.size} items", tr("{} selected", list.size)), actions = { GlassButton(tr("Done"), { details = false }, kind = ButtonKind.Primary) }) {
            val folders = list.count { it.isDirectory }
            QeftoText(listOfNotNull(
                (list.size - folders).takeIf { it > 0 }?.let { if (it == 1) tr("1 file") else tr("{} files", it) },
                folders.takeIf { it > 0 }?.let { if (it == 1) tr("1 folder") else tr("{} folders", it) },
                bytes?.let { num(Formatter.formatFileSize(context, it)) },
            ).joinToString(" · "))
            list.singleOrNull()?.let { one ->
                Note(one.path)
                Note(tr("Changed {}", dateTimeText(context, one.lastModified())))
                if (one.isFile) Note(PhoneFiles.mimeOf(one.name).ifBlank { tr("Unknown type") })
            } ?: list.mapNotNull { it.parent }.distinct().let { places -> Note(if (places.size == 1) trAs("In ${places[0]}", tr("In the folder {}", places[0])) else tr("In {} places", places.size)) }
        }
    }
}

/** The selection's top bar (beta22): stop, how many and how big, select all or none. The count rolls as it changes. */
@Composable
internal fun SelectionTop(count: Int, bytes: Long?, all: Boolean, close: () -> Unit, toggleAll: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        GlassIconButton(R.drawable.ic_close, tr("Stop selecting"), close)
        Column(Modifier.weight(1f)) {
            androidx.compose.animation.AnimatedContent(count, transitionSpec = {
                val up = targetState > initialState
                (androidx.compose.animation.slideInVertically { if (up) it else -it } + androidx.compose.animation.fadeIn()) togetherWith
                    (androidx.compose.animation.slideOutVertically { if (up) -it else it } + androidx.compose.animation.fadeOut())
            }, label = "Count") { n ->
                val said = if (n == 0) tr("Select files") else tr("{} selected", n)
                androidx.compose.foundation.layout.BoxWithConstraints {
                    QeftoText(said, style = dev.nostafobic.qefto.design.fitted(listOf(said), Qefto.type.headline, maxWidth, least = 0.6f), maxLines = 2)
                }
            }
            Note(bytes?.let { num(Formatter.formatShortFileSize(context, it)) } ?: tr("Tap files and folders"))
        }
        GlassChoiceChip(if (all) tr("Select none") else tr("Select all"), all, toggleAll)
    }
}

/** The selection's actions (beta22), in the tab bar's place and look. */
@Composable
internal fun SelectionActions(enabled: Boolean, uploadLabel: String, onUpload: () -> Unit, onMove: () -> Unit, onCopy: () -> Unit,
    onDelete: () -> Unit, onMore: () -> Unit) = SelectionBar(enabled, listOf(
    SelectionKey(R.drawable.ic_cloud_upload, uploadLabel, onClick = onUpload),
    SelectionKey(R.drawable.ic_move, tr("Move"), onClick = onMove),
    SelectionKey(R.drawable.ic_copy, tr("Copy"), onClick = onCopy),
    SelectionKey(R.drawable.ic_trash, tr("Delete"), danger = true, onClick = onDelete),
    SelectionKey(R.drawable.ic_more, tr("More"), onClick = onMore),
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
        GlassButton(tr("Cancel"), dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(action, { pick(at) }, kind = ButtonKind.Primary)
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            if (at.path != PhoneFiles.root.path) GlassIconButton(R.drawable.ic_chevron_back, tr("Up"), { at = at.parentFile ?: PhoneFiles.root })
            Column(Modifier.weight(1f)) {
                QeftoText(if (at.path == PhoneFiles.root.path) tr("Internal storage") else at.name, style = Qefto.type.headline, maxLines = 1)
                Note(at.path.removePrefix(PhoneFiles.root.path).trimStart('/').replace("/", " / ").ifBlank { tr("Top") })
            }
            GlassIconButton(R.drawable.ic_folder_add, tr("New folder"), { creating = true }, tint = QeftoColors.Muted)
        }
        Box(Modifier.fillMaxWidth().height(300.dp)) {
            val list = folders
            when {
                list == null -> GlassProgress(null, Modifier.fillMaxWidth())
                list.isEmpty() -> Note(tr("No folders inside. Tap {} to put them here.", action))
                else -> androidx.compose.foundation.lazy.rememberLazyListState().let { rows ->
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().softEdges(rows), state = rows) {
                        items(list.size, key = { list[it].path }) { i ->
                            val f = list[i]
                            MenuRow(R.drawable.ic_folder, f.name) { at = f }
                        }
                    }
                }
            }
        }
    }
    if (creating) NameDialog(tr("New folder"), "", tr("Create"), { creating = false }, taken = { phoneNameTaken(at, it) }) { name ->
        creating = false
        val made = PhoneFiles.makeFolder(at, name)
        if (made == null) toast.show(tr("Couldn't create that folder."), error = true) else at = made
    }
}

/** Why [name] can't be used in [folder] ([except]: the file being renamed), as the cloud's dialogs say it; null when it's free. */
private fun phoneNameTaken(folder: File, name: String, except: File? = null): String? =
    PhoneFiles.taken(folder, name, except)?.let { if (it.isDirectory) tr("A folder called “{}” is already here. Choose another name.", it.name) else tr("A file called “{}” is already here. Choose another name.", it.name) }

private fun cloudReady(context: android.content.Context) = Cloud.get(context).phase.value is CloudPhase.Ready

/** Sends files to the cloud: to [upload]'s folder when given, otherwise to "From phone". */
private fun sendToCloud(context: android.content.Context, files: List<File>, upload: ((List<File>, List<File>) -> Unit)?, folders: List<File> = emptyList(),
    moves: Map<String, String> = emptyMap(), failed: (String) -> Unit) {
    if (upload != null) { upload(files, folders); return }
    val cloud = Cloud.get(context)
    // 2.2.1: told to the person; "Uploading…" stood there and nothing came.
    fun tell(e: Throwable) {
        if (e is kotlinx.coroutines.CancellationException) return
        QeftoLog.w("cloud", "An upload couldn't start: ${e.javaClass.simpleName}")
        failed(told(cloud.authError(e)))
    }
    kotlinx.coroutines.MainScope().launch {
        val folder = runCatching { cloud.ensureFolder(listOf(FROM_PHONE)) }.onFailure(::tell).getOrNull() ?: return@launch
        if (files.isNotEmpty()) cloud.uploadFiles(files, folder)
        // beta56: each folder as a folder under From phone, with its sub-folders.
        folders.forEach { runCatching { cloud.uploadFolder(it, listOf(FROM_PHONE), moves = moves) }.onFailure(::tell) }
    }
}

/** Where the Files side's uploads go in the cloud. */
private const val FROM_PHONE = "From phone"

/** [things] in a sentence: "3 files", "3 files and the folder Trip". */
private fun both(things: List<String>) = if (things.size == 2) tr("{} and {}", things[0], things[1]) else things.joinToString()

/** "Uploading clip.mp4", "Uploading 3 files", "Uploading Holiday and 2 files" (beta56). */
internal fun uploadMessage(files: List<File>, folders: List<File>): String {
    val things = buildList {
        when (folders.size) { 0 -> Unit; 1 -> add(folders[0].name); else -> add(tr("{} folders", folders.size)) }
        when (files.size) { 0 -> Unit; 1 -> add(if (folders.isEmpty()) files[0].name else tr("1 file")); else -> add(tr("{} files", files.size)) }
    }
    return tr("Uploading {}", both(things))
}

/** rc2: the most phone files one share sheet gets (Android carries their list in one message). */
internal const val PHONE_SHARE_LIMIT = 500

/**
 * rc2 (owner's item-1 loophole A): the files of [picks], a folder's with everything inside it (hidden ones left out,
 * as uploads do). Runs on the disk, so off the main thread.
 */
internal fun phoneFilesOf(picks: List<File>): List<File> = picks.flatMap { pick ->
    if (pick.isDirectory) pick.walkTopDown().onEnter { it == pick || !it.name.startsWith(".") }
        .filter { it.isFile && !it.name.startsWith(".") }.toList()
    else listOf(pick).filter { it.isFile }
}.distinctBy { it.path }

private fun shareFiles(context: android.content.Context, files: List<File>, failed: () -> Unit) {
    val uris = ArrayList(files.filter { it.isFile }.map { GrabFiles.uriFor(context, it) })
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]).setType(GrabFiles.mimeType(files[0].name))
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris).setType("*/*")
    runCatching {
        context.startActivity(Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), tr("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { failed() }
}

/** Whether a phone file is already in QEFTO Cloud (same name and size), for the cloud mark on rows (beta11). */
internal val LocalBackedUp = androidx.compose.runtime.staticCompositionLocalOf<(PhoneFile) -> Boolean> { { false } }

/**
 * Provides [LocalBackedUp] from the cloud's folder list, kept current as the cloud changes. rc34 (N-308, "treated as
 * one"): every account's, so a file in any account on this phone is marked (an account that sleeps or waits for its
 * passphrase by the list saved on this phone, read off the main thread).
 */
@Composable
internal fun BackupMarks(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val accounts = rememberAccounts()
    val clouds = remember(accounts) { accounts.map { Cloud.of(context, it) } }
    val changes = remember(clouds) {
        kotlinx.coroutines.flow.combine(clouds.map { c -> kotlinx.coroutines.flow.combine(c.version, c.phase) { v, p -> "$v:${p::class.simpleName}" } }) { it.joinToString() }
    }.collectAsState(initial = "")
    fun names(index: dev.nostafobic.qefto.cloud.CloudIndex?) = index?.all()?.filter { !it.folder }?.map { it.name to it.size }.orEmpty()
    val open = remember(changes.value) { clouds.flatMapTo(HashSet()) { names(it.engine?.index) } }
    val saved by androidx.compose.runtime.produceState(emptySet<Pair<String, Long>>(), changes.value) {
        value = withContext(Dispatchers.Default) { clouds.filter { it.engine == null }.flatMapTo(HashSet()) { names(it.knownIndex()) } }
    }
    val known = remember(open, saved) { if (saved.isEmpty()) open else open + saved }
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
        thumb = if (file.kind == FileKind.Image || file.kind == FileKind.Video || file.kind == FileKind.Apk) ({ PhoneFiles.thumbnail(context, file, PreviewSize.Row) }) else null,
        bounds = bounds, description = described) {
        if (starred) QeftoIcon(R.drawable.ic_star_filled, tr("Starred"), size = 14.dp, tint = QeftoColors.Caution)
        if (backedUp) QeftoIcon(R.drawable.ic_cloud, tr("Backed up"), size = 14.dp, tint = QeftoColors.Success)
    }
}

private fun describe(context: android.content.Context, file: PhoneFile) = entryDetail(context, file.folder, file.size, file.modified)

// -------------------------------------------------------------------------------------------------
// Search
// -------------------------------------------------------------------------------------------------

/**
 * Finds files on this phone by name. rc38 (owner: "add hold to select feature in search section too … do whatever I
 * want (download, move, share, everything that a normal select option allows)"; N-312): hold a result to pick it (keep
 * the finger down and move to pick a run), tap to pick more; the bars are Browse's ([PhoneSelectionTools]).
 */
@Composable
private fun FilesSearchPage(prefs: Preferences) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    val searchViewer = rememberImageViewer()
    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    val page = dev.nostafobic.qefto.design.LocalPagePlace.current
    var text by rememberSaveable { mutableStateOf("") }
    val starred by Starred.paths.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    val install = rememberInstaller()
    // rc38: the same words searched again after a change (a delete, a move) keep the list on screen, as Browse does, so
    // rows slide out instead of the page turning to skeletons; new words still wait for typing to pause.
    val searchedFor = remember { arrayOf("") }
    val results by produceState<List<PhoneFile>?>(emptyList(), text, reload) {
        if (text.trim().length < 2) { value = emptyList(); searchedFor[0] = ""; return@produceState }
        if (text != searchedFor[0] || value.isNullOrEmpty()) { value = null; delay(220) }
        value = PhoneFiles.search(context, text, prefs.showHidden)
        searchedFor[0] = text
    }
    var selecting by rememberSaveable { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    fun stop() { selecting = false; selected.clear() }
    fun toggle(file: PhoneFile) {
        if (file.path in selected) { selected.remove(file.path); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) }
        else { selected.add(file.path); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }
    PruneSelection(selected, results?.map { it.path })
    BackHandler(selecting) { stop() }
    // The keyboard goes, so the selection's bar shows.
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(selecting) { if (selecting) { focus.clearFocus(); keyboard?.hide() } }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val drag = rememberDragSelect(selected, { selecting }) { results.orEmpty().map { SweepEntry(it.path, listOf(it.path)) } }
    QeftoLazyPage(Modifier.dragSelect(drag, listState), state = listState) {
        item(key = "title") { LargeTitle(tr("Search"), intro = PageIntro("files.search", tr("Find any file on this phone by its name."))) }
        item(key = "field") {
            GlassField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), placeholder = tr("File name"), leading = R.drawable.ic_search,
                trailing = if (text.isNotEmpty()) ({ dev.nostafobic.qefto.design.PlainIconButton(R.drawable.ic_close, tr("Clear"), { text = "" }) }) else null)
        }
        val list = results
        when {
            list == null -> cardSkeleton(6)
            text.trim().length < 2 -> item(key = "hint") { EmptyState(R.drawable.ic_search, tr("Search your phone"), tr("Type at least two letters of a file's name."), Modifier.animateItem()) }
            list.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_search, tr("No matches"), tr("Nothing on this phone is called anything like \"{}\".", text), Modifier.animateItem()) }
            else -> {
                item(key = "count") { Note(if (list.size == 1) tr("1 match") else tr("{} matches", list.size)) }
                // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
                cardItems(list, key = { it.path }) { file ->
                    Box(Modifier.dragSelectable(drag, file.path)) {
                    FileRow(file, file.path in starred, selecting, file.path in selected.asSet(), onClick = {
                        when {
                            selecting -> toggle(file)
                            file.kind == FileKind.Apk -> install(file.file, file.name.substringBeforeLast('.'))
                            file.kind == FileKind.Image -> {
                                val pictures = list.filter { it.kind == FileKind.Image }
                                // 2.2.1: it grows from its row, and one deleted there leaves the list.
                                searchViewer.showPhone(context, pictures.map { it.file }, pictures.indexOfFirst { it.path == file.path }, { bounds[it] }, page) { reload++ }
                            }
                            // 2.2.1: with the others found after it, as in a folder; it played alone, so Next did nothing.
                            file.kind == FileKind.Video || file.kind == FileKind.Audio -> {
                                val media = list.filter { it.kind == file.kind }
                                PlayerActivity.open(context, media.map { GrabFiles.uriFor(context, it.file) }, media.map { it.name }, media.indexOfFirst { it.path == file.path }.coerceAtLeast(0))
                            }
                            else -> runCatching { openGrowing(view, GrabFiles.uriFor(context, file.file), file.name, bounds[file.path]) }
                                .onFailure { toast.show(tr("No app here opens {}.", file.name), error = true) }
                        }
                    }, detail = file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', tr("Internal storage")),
                        // rc38: holding a result picks it.
                        onLongClick = { if (!selecting) { selecting = true; selected.add(file.path) } else toggle(file) }, bounds = { bounds[file.path] = it })
                    }
                }
            }
        }
    }
    // Move and Copy start in the picks' folder when they share one; a ZIP goes beside the first pick.
    val common = selected.map { File(it).parentFile?.path }.distinct().singleOrNull()?.let(::File)
    PhoneSelectionTools(selecting, selected, ::stop, shown = results.orEmpty(), folder = common, album = null,
        upload = null, uploadLabel = tr("To cloud"), changed = { reload++ })
}

// -------------------------------------------------------------------------------------------------
// Clean: large files and duplicates
// -------------------------------------------------------------------------------------------------

@Composable
private fun CleanPage(prefs: Preferences) {
    val context = LocalContext.current
    var view by rememberSaveable { mutableStateOf("large") }
    // beta79 (owner: look-alikes "detects similar ones, but not the exact duplicate one"): Large files and Duplicates.
    SubTabs(listOf("large" to tr("Large files"), "duplicates" to tr("Duplicates")), view, { view = it }) { current ->
        if (current == "large") LargeFiles(prefs) else Duplicates()
        // 2.0.1 part 5: a panel seen retires its tip.
        LaunchedEffect(current) { Tips.used(context, if (current == "large") "largeFiles" else "duplicates") }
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
    PruneSelection(selected, files?.map { it.path })
    val chosen = files.orEmpty().filter { it.path in selected.asSet() }
    QeftoLazyPage {
        item(key = "title") { LargeTitle(tr("Clean"), intro = PageIntro("files.clean", tr("Free space: the biggest files, and copies of the same file."))) }
        // 2.0.1 part 5b: an inline tip until it's closed (in either panel).
        item(key = "tip") {
            InlineTip("clean", TipKind.Info, tr("Nothing goes without asking"), tr("Clean only lists files. Nothing is deleted until you pick it and confirm."))
        }
        item(key = "summary") {
            val list = files
            GlassPanel {
                SectionTitle(tr("Over {} MB", prefs.largeMb), list?.let { val size = num(Formatter.formatShortFileSize(context, it.sumOf { f -> f.size })); if (it.size == 1) tr("1 file · {}", size) else tr("{} files · {}", it.size, size) } ?: tr("Looking…"))
                Note(tr("Tap files to pick them. Change the size in You › Settings › Files."))
                if (chosen.isNotEmpty()) GlassButton(tr("Delete {} · {}", chosen.size, num(Formatter.formatShortFileSize(context, chosen.sumOf { it.size }))),
                    { confirm = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
            }
        }
        val list = files
        if (list == null) cardSkeleton(8)
        else if (list.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_weight, tr("No large files"), tr("Nothing on this phone is over {} MB.", prefs.largeMb), Modifier.animateItem()) }
        // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
        else cardItems(list, key = { it.path }) { file ->
            Box {
            FileRow(file, false, true, file.path in selected.asSet(), onClick = { if (file.path in selected) selected.remove(file.path) else selected.add(file.path) },
                detail = "${num(Formatter.formatShortFileSize(context, file.size))} · ${file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', "")}")
            }
        }
    }
    if (confirm) ConfirmDelete(chosen.size, { confirm = false }) {
        confirm = false
        val targets = chosen.map { it.file }
        val picked = chosen
        dev.nostafobic.qefto.files.FileJobs.delete(context, targets) { outcome ->
            selected.clear(); reload++
            toast.show(tr("Freed {}", num(Formatter.formatShortFileSize(context, picked.filter { !it.file.exists() }.sumOf { it.size }))),
                error = !outcome.stopped && outcome.ok < targets.size)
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
    // beta79 (owner's recording: "when I click look again in duplicates section, it flickers … at least a toast should
    // appear if no duplicate files are found"): the last result stays while QEFTO looks again; the progress only shows
    // if the look takes a moment; the result changes in place, and a toast says what was found.
    // The checkup's E8: "no duplicates" was said three times at once (the toast, "0 groups · 0 B", the page). The page says it;
    // the toast only answers Look again, where nothing else would change (what beta79 asked for).
    fun scan() {
        val again = groups != null
        job?.cancel()
        job = scope.launch {
            val shown = launch { delay(250); progress = 0 to 0 }
            val found = runCatching { PhoneFiles.duplicates(context) { done, total -> if (progress != null) progress = done to total } }
                .onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(tr("Couldn't check the files. Try again."), error = true) }.getOrNull()
            shown.cancel()
            progress = null
            if (found != null) {
                groups = found
                selected.clear()
                // Keep the oldest copy of each file (usually the original) and pick the rest.
                found.forEach { group -> selected.addAll(group.sortedBy { it.modified }.drop(1).map { it.path }) }
                if (found.isNotEmpty() || again) toast.show(if (found.isEmpty()) tr("No duplicates found") else
                    num(Formatter.formatShortFileSize(context, found.sumOf { it.first().size * (it.size - 1) })).let { size -> if (found.size == 1) tr("Found 1 file with copies · {} to free", size) else tr("Found {} files with copies · {} to free", found.size, size) })
            }
            job = null
        }
    }
    PruneSelection(selected, groups?.flatten()?.map { it.path })
    val chosen = groups.orEmpty().flatten().filter { it.path in selected.asSet() }
    QeftoLazyPage {
        item(key = "title") { LargeTitle(tr("Clean"), intro = PageIntro("files.clean", tr("Free space: the biggest files, and copies of the same file."))) }
        // 2.0.1 part 5b: an inline tip until it's closed (in either panel).
        item(key = "tip") {
            InlineTip("clean", TipKind.Info, tr("Nothing goes without asking"), tr("Clean only lists files. Nothing is deleted until you pick it and confirm."))
        }
        item(key = "panel") {
            GlassPanel(Modifier.animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 420f))) {
                SectionTitle(tr("Duplicate files"), groups?.takeIf { it.isNotEmpty() }?.let { list ->
                    num(Formatter.formatShortFileSize(context, list.sumOf { it.first().size * (it.size - 1) })).let { size -> if (list.size == 1) tr("1 group · {} in extra copies", size) else tr("{} groups · {} in extra copies", list.size, size) }
                } ?: tr("Files with exactly the same content, wherever they are."))
                val p = progress
                androidx.compose.animation.AnimatedContent(p != null, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "Duplicates panel") { looking ->
                    if (looking) Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                        val now = progress
                        GlassProgress(if (now != null && now.second > 0) now.first.toFloat() / now.second else null, Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                            Note(if (now != null && now.second > 0) tr("Comparing {} of {} files of the same size…", now.first, now.second) else tr("Listing files…"), modifier = Modifier.weight(1f))
                            GlassButton(tr("Stop"), { job?.cancel(); job = null; progress = null }, icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
                        }
                    } else dev.nostafobic.qefto.design.ButtonRow {
                        GlassButton(if (groups == null) tr("Find duplicates") else tr("Look again"), ::scan, Modifier.weight(1f), icon = R.drawable.ic_duplicate,
                            kind = ButtonKind.Primary, enabled = job == null)
                        if (chosen.isNotEmpty()) GlassButton(trAs("Delete ${chosen.size}", tr("Delete {} files", chosen.size)), { confirm = true }, Modifier.weight(1f), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
                    }
                }
                Note(tr("Qefto compares the files' contents, not just their names. The oldest copy of each is kept unless you change the selection."))
            }
        }
        val list = groups
        if (list != null && list.isEmpty()) item(key = "none") {
            Box(Modifier.animateItem()) { EmptyState(R.drawable.ic_duplicate, tr("No duplicates"), tr("Every file on this phone is one of a kind.")) }
        }
        list?.forEachIndexed { i, group ->
            val key = group.first().path
            item(key = "group-$key") {
                QeftoText(tr("{} copies · {} each", group.size, num(Formatter.formatShortFileSize(context, group.first().size))), Modifier.animateItem().padding(top = QeftoSpace.s),
                    style = Qefto.type.label, color = QeftoColors.Muted)
            }
            // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
            cardItems(group, key = { "dup-$key-${it.path}" }) { file ->
                Box {
                    FileRow(file, false, true, file.path in selected.asSet(), onClick = { if (file.path in selected) selected.remove(file.path) else selected.add(file.path) },
                        detail = file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', tr("Internal storage")))
                }
            }
        }
    }
    if (confirm) ConfirmDelete(chosen.size, { confirm = false }) {
        confirm = false
        val targets = chosen
        dev.nostafobic.qefto.files.FileJobs.delete(context, targets.map { it.file }) { outcome ->
            val removed = outcome.ok
            groups = groups?.map { g -> g.filter { it.file.exists() } }?.filter { it.size > 1 }
            selected.clear()
            toast.show(if (removed == 1) tr("Removed 1 extra copy") else tr("Removed {} extra copies", removed), error = !outcome.stopped && removed < targets.size)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Photo albums (beta77, N-170): sorted on this phone, shown on the Files home
// -------------------------------------------------------------------------------------------------

/** This phone's photos and videos, newest first, grouped by the album each shows in. */
private fun phoneAlbumMembers(media: List<PhoneFile>): Map<String, List<PhoneFile>> {
    val shelf = dev.nostafobic.qefto.photos.PhotoAlbums.phone
    val out = LinkedHashMap<String, MutableList<PhoneFile>>()
    media.forEach { f -> if (f.kind == FileKind.Image) shelf.albumOf(f.path)?.let { out.getOrPut(it) { ArrayList() }.add(f) } }
    return out
}

/** rc37: the Files home still sorts new photos as it opens (its Albums section did; the albums are a page of Images now). */
@Composable
private fun PhoneAlbumsUpkeep(hidden: Boolean, reload: Int) {
    val context = LocalContext.current
    val albums = dev.nostafobic.qefto.photos.PhotoAlbums
    LaunchedEffect(Unit) { albums.load(context) }
    LaunchedEffect(reload, hidden) { albums.refresh(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone) { albums.phoneItems(context, hidden) } }
}

/** The Files side's Albums page (rc37; the home's Albums section before): sorting starts with Sort photos, then new photos are sorted as it opens. */
@Composable
private fun PhoneAlbums(hidden: Boolean, open: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val albums = dev.nostafobic.qefto.photos.PhotoAlbums
    LaunchedEffect(Unit) { albums.load(context) }
    val work by albums.phone.work.collectAsState()
    val version by albums.phone.version.collectAsState()
    val set by albums.albums.collectAsState()
    val items: suspend () -> List<dev.nostafobic.qefto.photos.PhotoAlbums.Item> = { albums.phoneItems(context, hidden) }
    LaunchedEffect(hidden) { albums.refresh(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone, items) }
    val media by produceState<List<PhoneFile>>(emptyList(), hidden, work is dev.nostafobic.qefto.photos.PhotoAlbums.Work.Ready) {
        value = if (work == dev.nostafobic.qefto.photos.PhotoAlbums.Work.Off) emptyList() else PhoneFiles.media(context, hidden)
    }
    val members = remember(media, version) { phoneAlbumMembers(media) }
    val cards = remember(members, set) {
        albumCards(set, members.mapValues { it.value.size }) { key ->
            val newest = members[key]?.firstOrNull()
            newest?.path to newest?.let { f -> suspend { PhoneFiles.thumbnail(context, f, PreviewSize.Half) } }
        }
    }
    AlbumsPage(work, cards, tr("Qefto looks at each photo on this phone, on the phone itself."), onSort = { albums.sort(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone, items) },
        onStop = { albums.stop(dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone) }, onEdit = { open(ALBUMS_EDIT) }, open = open, onBack = onBack)
}

@Composable
private fun PhoneAlbumsEdit(prefs: Preferences, onBack: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val albums = dev.nostafobic.qefto.photos.PhotoAlbums
    val version by albums.phone.version.collectAsState()
    val set by albums.albums.collectAsState()
    val media by produceState<List<PhoneFile>>(emptyList(), prefs.showHidden) { value = PhoneFiles.media(context, prefs.showHidden) }
    val counts = remember(media, version, set) { phoneAlbumMembers(media).mapValues { it.value.size } }
    // beta79: an album of your own can be filled from phone folders, chosen on a page of its own.
    var folderFor by rememberSaveable { mutableStateOf<String?>(null) }
    dev.nostafobic.qefto.design.PageSwitch(folderFor, label = "Album folders", forward = { _, to -> to != null }) { key ->
        if (key == null) AlbumsEditPage(counts, onBack, side = "phone", onFolders = { folderFor = it },
            onSortAgain = {
                albums.sortAgain(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone) { albums.phoneItems(context, prefs.showHidden) }
                toast.show(tr("Sorting your photos again"))
            })
        else PhoneFolderPage(tr("Fill {}", set.label(key)), PageIntro("albums.fill", tr("Photos in the folders you choose, now and later, go into this album.")),
            set.folders[key].orEmpty().filter { it.startsWith("phone:") }.map { it.removePrefix("phone:") }.toSet(), tr("Fills this album"),
            tr("This folder fills the album."), { folder, top -> if (top) tr("Use all of Internal storage") else tr("Use {}", folder.name) }, R.drawable.ic_albums,
            close = { folderFor = null }, toggles = true, pick = { folder ->
                albums.edit(context) { it.toggleFolder(key, "phone:" + folder.path) }
                folderFor = null
            })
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
    var text by rememberSaveable { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    var working by remember { mutableStateOf<String?>(null) }
    // beta91 (owner): only the apps you installed; the "Show system apps" switch showed nothing and is gone.
    val apps by produceState<List<InstalledApp>?>(null) { value = AppBackup.apps(context, false) }
    val shown = apps.orEmpty().filter { text.isBlank() || text.trim().lowercase() in it.label.lowercase() || text.trim().lowercase() in it.pkg }
    val cloudOn = cloudReady(context)

    fun backup(targets: List<InstalledApp>, toCloud: Boolean) {
        if (targets.isEmpty() || working != null) return
        scope.launch {
            var saved = 0
            val cloud = Cloud.get(context)
            // 2.2.1: without that folder they were saved on the phone and called uploaded.
            val folder = if (!toCloud) null else runCatching { cloud.ensureFolder(listOf("App backups")) }.getOrElse { e ->
                if (e !is kotlinx.coroutines.CancellationException) toast.show(told(cloud.authError(e)), error = true)
                return@launch
            }
            for ((i, app) in targets.withIndex()) {
                working = tr("Backing up {} ({} of {})…", app.label, i + 1, targets.size)
                val file = runCatching { AppBackup.export(context, app) }.getOrNull() ?: continue
                if (folder != null) { cloud.uploadFiles(listOf(file), folder) { f, _ -> f.delete() }; saved++ }
                else runCatching {
                    withContext(Dispatchers.IO) { GrabFiles.publish(context, file, prefs.destination.copy(section = "Apps"), file.name) }
                }.onSuccess { saved++ }.also { file.delete() }
            }
            working = null
            selected.clear()
            toast.show(when {
                saved == 0 -> if (targets.size == 1) tr("Couldn't back up {}.", targets[0].label) else tr("Couldn't back up those apps.")
                toCloud -> if (saved == 1) tr("Uploading 1 app to Qefto Cloud → App backups") else tr("Uploading {} apps to Qefto Cloud → App backups", saved)
                else -> if (saved == 1) tr("Saved 1 app to {} / Apps", prefs.destination.label) else tr("Saved {} apps to {} / Apps", saved, prefs.destination.label)
            }, error = saved == 0)
        }
    }

    QeftoLazyPage {
        item(key = "title") { LargeTitle(tr("Apps"), intro = PageIntro("files.apps", tr("Back up your apps' install files to the phone or to Qefto Cloud."))) }
        item(key = "tools") {
            GlassPanel {
                GlassField(text, { text = it.take(60) }, Modifier.fillMaxWidth(), placeholder = tr("Find an app"), leading = R.drawable.ic_search)
                val w = working
                if (w != null) { Note(w); GlassProgress(null, Modifier.fillMaxWidth()) }
                else if (selected.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    val targets = apps.orEmpty().filter { it.pkg in selected.asSet() }
                    GlassButton(tr("Save {} to phone", targets.size), { backup(targets, false) }, icon = R.drawable.ic_download, kind = ButtonKind.Primary)
                    if (cloudOn) GlassButton(tr("To cloud"), { backup(targets, true) }, icon = R.drawable.ic_cloud_upload)
                } else Note(tr("Tap apps to pick them. Apps from the Play Store that come in parts are saved as one .apks file."))
            }
        }
        val list = apps
        if (list == null) items(8, key = { "busy-$it" }) { SkeletonRow(it) }
        else if (shown.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_apps, tr("No apps"), if (text.isBlank()) tr("No apps to show.") else tr("No app matches \"{}\".", text), Modifier.animateItem()) }
        else items(shown, key = { it.pkg }) { app ->
            // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
            Box(Modifier.animateItem()) {
            AppRow(app, app.pkg in selected) { if (app.pkg in selected) selected.remove(app.pkg) else selected.add(app.pkg) }
            }
        }
    }
}

/**
 * beta96 (owner: "there's no installed app upload tab if you navigate through cloud → upload … for now you need to go to
 * files → apps"): the Cloud's Upload picker's Installed apps: pick apps, and their install files go into the folder the
 * picker is for ([target] in [space]). The same list as Files → Apps.
 */
@Composable
internal fun CloudAppsPicker(target: String, space: dev.nostafobic.qefto.cloud.CloudSpace, where: String, title: String = tr("Installed apps"), close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    var text by rememberSaveable { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    var working by remember { mutableStateOf<String?>(null) }
    BackHandler { close() }
    val apps by produceState<List<InstalledApp>?>(null) { value = AppBackup.apps(context, false) }
    val shown = apps.orEmpty().filter { text.isBlank() || text.trim().lowercase() in it.label.lowercase() || text.trim().lowercase() in it.pkg }
    fun upload(targets: List<InstalledApp>) {
        if (targets.isEmpty() || working != null) return
        scope.launch {
            val cloud = Cloud.get(context)
            var sent = 0
            for ((i, app) in targets.withIndex()) {
                working = tr("Preparing {} ({} of {})…", app.label, i + 1, targets.size)
                val file = runCatching { AppBackup.export(context, app) }.getOrNull() ?: continue
                cloud.uploadFiles(listOf(file), target, space) { f, _ -> f.delete() }
                sent++
            }
            working = null
            if (sent == 0) { toast.show(if (targets.size == 1) tr("Couldn't read {}.", targets[0].label) else tr("Couldn't read those apps."), error = true); return@launch }
            fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup")
            toast.show(if (sent == 1) tr("Uploading 1 app to {}", where) else tr("Uploading {} apps to {}", sent, where))
            close()
        }
    }
    QeftoLazyPage {
        item(key = "title") { LargeTitle(title, tr("Their install files go to {}.", where), onBack = close, intro = PageIntro("files.apps.pick", tr("Tap apps to pick them."))) }
        item(key = "tools") {
            GlassPanel {
                GlassField(text, { text = it.take(60) }, Modifier.fillMaxWidth(), placeholder = tr("Find an app"), leading = R.drawable.ic_search)
                val w = working
                if (w != null) { Note(w); GlassProgress(null, Modifier.fillMaxWidth()) }
                else if (selected.isNotEmpty()) {
                    val targets = apps.orEmpty().filter { it.pkg in selected.asSet() }
                    GlassButton(tr("Upload {}", targets.size), { upload(targets) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud_upload, kind = ButtonKind.Primary)
                } else Note(tr("Apps from the Play Store that come in parts go up as one .apks file."))
            }
        }
        val list = apps
        if (list == null) items(8, key = { "busy-$it" }) { SkeletonRow(it) }
        else if (shown.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_apps, tr("No apps"), if (text.isBlank()) tr("No apps to show.") else tr("No app matches \"{}\".", text), Modifier.animateItem()) }
        else items(shown, key = { it.pkg }) { app ->
            Box(Modifier.animateItem()) {
                AppRow(app, app.pkg in selected) { if (app.pkg in selected) selected.remove(app.pkg) else selected.add(app.pkg) }
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(QeftoRadius.tile)
    val icon by produceState<Bitmap?>(null, app.pkg) { value = AppBackup.icon(context, app) }
    Row(
        Modifier.entrance().fillMaxWidth().qeftoClickable(label = if (selected) tr("{}, picked", app.label) else tr("{}, not picked", app.label), shape = shape, onClick = onClick)
            .clip(shape).background(Qefto.palette.let { if (selected) it.well else it.surface }, shape).padding(QeftoSpace.s),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            val image = icon
            if (image != null) dev.nostafobic.qefto.design.FadeInImage(image, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            else QeftoIcon(R.drawable.ic_apps, null, size = 24.dp, tint = QeftoColors.Silver)
        }
        Column(Modifier.weight(1f)) {
            QeftoText(app.label, style = Qefto.type.headline, maxLines = 1)
            Note(listOf(app.version.takeIf { it.isNotBlank() }?.let { "v$it" }, num(Formatter.formatShortFileSize(context, app.size)),
                if (app.split) tr("in parts") else null, if (app.system) tr("system") else null).filterNotNull().joinToString(" · "))
        }
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (selected) QeftoColors.Accent else QeftoColors.Well), contentAlignment = Alignment.Center) {
            if (selected) QeftoIcon(R.drawable.ic_check, null, size = 16.dp, tint = QeftoColors.OnAccent)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Settings
// -------------------------------------------------------------------------------------------------

@Composable
private fun FilesSettingsPage(store: GrabStore, prefs: Preferences, granted: Boolean) {
    val context = LocalContext.current
    val toast = LocalToast.current
    QeftoPage {
        LargeTitle(tr("Settings"), intro = PageIntro("files.settings", tr("How the Files side shows and cleans your phone.")))
        SectionCard(tr("Access"), detail = if (granted) tr("All files access is on") else tr("All files access is off"), icon = R.drawable.ic_shield) {
            Note(tr("Files needs Android's \"All files access\" to see every file. It's the same permission Qefto uses for custom download folders. Nothing leaves the phone unless you upload it."))
            GlassButton(if (granted) tr("Review in Android settings") else tr("Allow in Android settings"), {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_shield, kind = if (granted) ButtonKind.Secondary else ButtonKind.Primary)
        }
        SectionCard(tr("Showing files"), icon = R.drawable.ic_eye) {
            ToggleRow(tr("Hidden files"), tr("Files and folders whose names start with a dot."), prefs.showHidden, { v -> store.setPreferences { it.copy(showHidden = v) } })
            GlassSelect(tr("Sort by"), prefs.fileSort, SORTS, { v -> store.setPreferences { it.copy(fileSort = v) } }, Modifier.fillMaxWidth())
        }
        PhotoAlbumsSettings(dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone, sortAgain = {
            dev.nostafobic.qefto.photos.PhotoAlbums.sortAgain(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Phone) {
                dev.nostafobic.qefto.photos.PhotoAlbums.phoneItems(context, prefs.showHidden)
            }
        })
        // beta89: what the player remembers (where you stopped, speeds, audio tracks), and a way to forget it. beta91 (owner):
        // here in Settings › Files, not Media's.
        val memory by PlaybackMemory.version.collectAsState()
        val going = remember(memory) { PlaybackMemory.unfinished(context).size }
        SectionCard(tr("Player memory"), detail = if (going == 0) tr("Nothing part-watched") else tr("{} part-watched", going), icon = R.drawable.ic_history) {
            Note(tr("The player remembers where you stopped in each video (and long audio), the speed and audio track you picked for it, and your speed, repeat and shuffle. Only on this phone; never for the Safe."))
            GlassButton(tr("Forget what you watched"), {
                PlaybackMemory.forgetAll(context)
                toast.show(tr("The player forgot what you watched"))
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_clean, kind = ButtonKind.Secondary)
        }
        // 2.2.1: only where there's another installer to choose.
        val installers = remember { Installers.others(context) }
        if (installers.isNotEmpty()) SectionCard(tr("Installing apps"), icon = R.drawable.ic_apps) {
            GlassSelect(tr("Install apps with"), prefs.installer.takeIf { it == Installers.ANDROID || installers.any { app -> app.pkg == it } }.orEmpty(),
                listOf("" to tr("Ask")) + installerChoices(installers), { v -> store.setPreferences { it.copy(installer = v) } }, Modifier.fillMaxWidth())
            Note(tr("For app files you tap in Files and in your Cloud. App files in the Safe always use Android's installer."))
        }
        SectionCard(tr("Cleaning"), icon = R.drawable.ic_clean) {
            GlassSelect(tr("Large file size"), prefs.largeMb.toString(), listOf(50, 100, 250, 500, 1024).map { it.toString() to num(if (it >= 1024) "${it / 1024} GB" else "$it MB") },
                { v -> store.setPreferences { it.copy(largeMb = v.toInt()) } }, Modifier.fillMaxWidth())
            Note(tr("App backups are saved in {} / Apps, or in Qefto Cloud → App backups.", prefs.destination.label))
        }
    }
}

/** beta50: a phone video as a Library item, so its card shares the Library's thumbnails, details and their caches. */
internal fun PhoneFile.asLibraryItem() =
    LibraryItem(android.net.Uri.fromFile(file), name, mime.takeIf { it.startsWith("video/") } ?: "video/*", size, modified, "")
