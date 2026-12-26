package dev.nostafobic.qefto

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import dev.nostafobic.qefto.design.agoText
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.partSlide
import dev.nostafobic.qefto.design.qeftoCombinedClickable
import androidx.compose.ui.graphics.Color
import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.format.Formatter
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.lazy.items
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassSegmented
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
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/** A file QEFTO saved (download, cloud file, received file). */
data class LibraryItem(val uri: Uri, val name: String, val mime: String, val size: Long, val modified: Long, val section: String,
    /** beta47: what the media store knows (0 when it doesn't; read from the file when a card needs it). */
    val width: Int = 0, val height: Int = 0, val durationMs: Long = 0) {
    val kind get() = when {
        mime.startsWith("video/") -> LibraryKind.Video
        mime.startsWith("audio/") -> LibraryKind.Audio
        mime.startsWith("image/") -> LibraryKind.Images
        else -> LibraryKind.Other
    }
    val playable get() = kind == LibraryKind.Video || kind == LibraryKind.Audio
}

enum class LibraryKind(val label: String) { Video("Video"), Audio("Audio"), Images("Images"), Other("Other") }

/** Lists what QEFTO saved in its current save location, newest first. */
object MediaLibrary {
    private val sections = listOf("Video", "Audio", "Received", "Images", "Subtitles", "")

    fun scan(context: Context, destination: Destination): List<LibraryItem> = when (destination.kind) {
        "tree" -> {
            val root = DocumentFile.fromTreeUri(context, Uri.parse(destination.path))
            sections.flatMap { section ->
                val folder = if (section.isEmpty()) root else root?.findFile(section)
                folder?.takeIf { it.isDirectory }?.listFiles().orEmpty().filter { it.isFile && !(it.name ?: ".").startsWith(".") }.map {
                    val name = it.name.orEmpty()
                    LibraryItem(it.uri, name, it.type ?: GrabFiles.mimeType(name), it.length(), it.lastModified(), section)
                }
            }
        }
        "direct" -> {
            val root = runCatching { GrabFiles.lookupDirect(context, destination.path) }.getOrNull()
            sections.flatMap { section ->
                val folder = if (section.isEmpty()) root else root?.let { File(it, section) }
                folder?.listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }.map {
                    LibraryItem(GrabFiles.uriFor(context, it), it.name, GrabFiles.mimeType(it.name), it.length(), it.lastModified(), section)
                }
            }
        }
        else -> {
            val folder = GrabFiles.folderOf(destination)
            val base = "${Environment.DIRECTORY_DOWNLOADS}/$folder/"
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val columns = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.MIME_TYPE,
                MediaStore.Downloads.SIZE, MediaStore.Downloads.DATE_MODIFIED, MediaStore.Downloads.RELATIVE_PATH,
                MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT, MediaStore.MediaColumns.DURATION)
            context.contentResolver.query(collection, columns, "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?", arrayOf("$base%"),
                "${MediaStore.Downloads.DATE_MODIFIED} DESC")?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val name = c.getString(1).orEmpty()
                        add(LibraryItem(ContentUris.withAppendedId(collection, c.getLong(0)), name, c.getString(2) ?: GrabFiles.mimeType(name),
                            c.getLong(3), c.getLong(4) * 1000, c.getString(5).orEmpty().let { if (it.startsWith(base, ignoreCase = true)) it.substring(base.length) else it }.trimEnd('/'),
                            c.getInt(6), c.getInt(7), c.getLong(8)))
                    }
                }
            }.orEmpty()
        }
    }.sortedByDescending { it.modified }

    /**
     * beta94 (owner: "there is no video delete option in Media → Library"): deletes [item] from wherever the Library
     * found it. False if Android needs the user's say first (a file QEFTO didn't make, such as one from before a
     * reinstall): [MediaStore.createDeleteRequest] asks then.
     */
    fun delete(context: Context, destination: Destination, item: LibraryItem): Boolean = runCatching {
        when (destination.kind) {
            "tree" -> android.provider.DocumentsContract.deleteDocument(context.contentResolver, item.uri)
            "direct" -> {
                val root = GrabFiles.lookupDirect(context, destination.path)
                val file = if (item.section.isEmpty()) File(root, item.name) else File(File(root, item.section), item.name)
                file.delete().also { gone -> if (gone) android.media.MediaScannerConnection.scanFile(context, arrayOf(file.path), null, null) }
            }
            else -> context.contentResolver.delete(item.uri, null, null) > 0
        }
    }.getOrDefault(false)

    /**
     * A small picture for [item]. Songs try QEFTO's companion cover first, then the cover inside the file itself
     * (read directly, so a stale system thumbnail cache doesn't matter), then Android's thumbnail. Videos use
     * Android's thumbnail and fall back to a frame, which also covers folders picked through Android's file picker.
     */
    fun thumbnail(context: Context, item: LibraryItem, px: Int = THUMB_PX): ImageBitmap? {
        val audio = item.mime.startsWith("audio/")
        if (audio) {
            Artwork.companion(context, item.uri.toString()).takeIf { it.isFile }
                ?.let { runCatching { decode(it.readBytes()) }.getOrNull() }?.let { return it }
            retrieve(context, item.uri) { it.embeddedPicture?.let(::decode) }?.let { return it }
        }
        runCatching { context.contentResolver.loadThumbnail(item.uri, Size(px, px), null).asImageBitmap() }
            .getOrNull()?.let { return it }
        return if (item.mime.startsWith("video/")) retrieve(context, item.uri) {
            it.getScaledFrameAtTime(3_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, px, px)?.asImageBitmap()
        } else null
    }

    private const val THUMB_PX = 240

    /** beta47: a video's length and picture size, read from the file (for folders the media store doesn't index). */
    internal fun info(context: Context, item: LibraryItem): Thumbnails.Info? = retrieve(context, item.uri) { r ->
        Thumbnails.Info(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0,
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0)
    }

    private fun <T> retrieve(context: Context, uri: Uri, read: (MediaMetadataRetriever) -> T?): T? = runCatching {
        MediaMetadataRetriever().use { retriever -> retriever.setDataSource(context, uri); read(retriever) }
    }.getOrNull()

    /** Decodes an image at roughly thumbnail size instead of full resolution. */
    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= THUMB_PX && bounds.outHeight / (sample * 2) >= THUMB_PX) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }
}

/**
 * Library state that outlives the screen: the last scan stays on screen while a fresh scan runs in the
 * background, so switching tabs never shows a spinner or an empty list again.
 */
internal class LibraryModel(app: android.app.Application) : androidx.lifecycle.AndroidViewModel(app) {
    var items by mutableStateOf<List<LibraryItem>?>(null)
        private set
    private var scanned: Destination? = null
    private var scan: Job? = null

    /** Scans again now, even if the folder hasn't changed, and returns when it's done. */
    suspend fun rescan(destination: Destination) {
        scan?.cancel()
        scanned = destination
        val found = withContext(Dispatchers.IO) { runCatching { MediaLibrary.scan(getApplication(), destination) }.getOrDefault(emptyList()) }
        if (found != items) items = found
    }

    fun refresh(destination: Destination) {
        if (scan?.isActive == true && scanned == destination) return
        scan?.cancel()
        if (scanned != destination) items = null
        scanned = destination
        scan = viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { MediaLibrary.scan(getApplication(), destination) }.getOrDefault(emptyList()) }
            if (found != items) items = found
        }
    }
}

/**
 * Decoded Library thumbnails, bounded by bytes so a large library can't grow memory without limit.
 *
 * Decoding (especially a video frame) is CPU-heavy, so at most two run at once. A fling therefore can't start dozens
 * of decoders that fight scrolling for the CPU, and rows that scroll away before their turn are skipped. Files
 * with no picture are remembered so they aren't decoded again on every pass.
 */
internal object Thumbnails {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(budget()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }.also { PictureMemory.watch("library", it) }
    private val missing = android.util.LruCache<String, Boolean>(1024)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val decoding = Dispatchers.IO.limitedParallelism(2)
    private fun budget(): Int {
        val heap = Runtime.getRuntime().maxMemory()
        return (heap / 16).coerceIn(4L * 1024 * 1024, 24L * 1024 * 1024).toInt()
    }
    fun key(item: LibraryItem, px: Int = 240) = "${item.uri}@${item.modified}:${item.size}" + if (px == 240) "" else "@$px"
    fun peek(item: LibraryItem, px: Int = 240): ImageBitmap? = cache.get(key(item, px))
    fun known(item: LibraryItem, px: Int = 240) = peek(item, px) != null || missing.get(key(item, px)) != null

    /** Loads [item]'s thumbnail on the shared two-decoder pool; cancelled callers that haven't started are dropped. */
    suspend fun load(context: Context, item: LibraryItem, px: Int = 240): ImageBitmap? {
        peek(item, px)?.let { return it }
        if (missing.get(key(item, px)) != null) return null
        return withContext(decoding) {
            ensureActive()
            peek(item, px) ?: MediaLibrary.thumbnail(context, item, px).also {
                if (it != null) cache.put(key(item, px), it) else missing.put(key(item, px), true)
            }
        }
    }

    /** beta47: a video's length and size for its card. */
    data class Info(val durationMs: Long, val width: Int, val height: Int)
    private val infos = android.util.LruCache<String, Info>(1024)
    fun peekInfo(item: LibraryItem): Info? =
        if (item.durationMs > 0 && item.height > 0) Info(item.durationMs, item.width, item.height) else infos.get(key(item))
    suspend fun info(context: Context, item: LibraryItem): Info? {
        peekInfo(item)?.let { return it }
        return withContext(decoding) { ensureActive(); MediaLibrary.info(context, item)?.also { infos.put(key(item), it) } }
    }
}

@Composable
internal fun LibraryScreen(prefs: Preferences, onPlay: (List<LibraryItem>, Int) -> Unit) {
    val context = LocalContext.current
    val model: LibraryModel = viewModel()
    val items = model.items
    // beta21: only videos and songs; every other file is in the Files side's file manager.
    var kindName by rememberSaveable { mutableStateOf(LibraryKind.Video.name) }
    val kind = LibraryKind.entries.firstOrNull { it.name == kindName }?.takeIf { it == LibraryKind.Video || it == LibraryKind.Audio } ?: LibraryKind.Video
    var query by rememberSaveable { mutableStateOf("") }
    // beta47: series and movies grouped by name (on unless turned off), and the group being looked at.
    val libraryPrefs = remember { context.getSharedPreferences("qefto.library", android.content.Context.MODE_PRIVATE) }
    var grouping by remember { mutableStateOf(libraryPrefs.getBoolean("group", true)) }
    var openGroup by rememberSaveable { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(prefs.destination) { model.refresh(prefs.destination); onPauseOrDispose { } }
    val media = remember(items) { items?.filter { it.playable } }
    val shown = remember(media, kind, query) {
        media.orEmpty().filter { it.kind == kind && (query.isBlank() || it.name.contains(query, true)) }
    }
    val playable = remember(shown) { shown.filter { it.playable } }
    val entries = remember(shown, grouping, kind) {
        if (kind != LibraryKind.Video) emptyList()
        else if (grouping) VideoGroups.group(shown) { it.name } else shown.map { VideoGroups.Entry.Single(it) }
    }
    val group = entries.firstNotNullOfOrNull { e -> (e as? VideoGroups.Entry.Group)?.takeIf { it.title == openGroup } }
    androidx.activity.compose.BackHandler(group != null) { openGroup = null }
    // rc6 (owner's item 10, N-251: "a page that changes slides in from its side"): a series comes in from the right and
    // the Library back from the left; the list keeps its place.
    val slide = dev.nostafobic.qefto.design.rememberPartSlide(group?.title?.takeIf { kind == LibraryKind.Video }) { _, to -> to != null }
    val share: (LibraryItem) -> Unit = { item -> runCatching { GrabFiles.open(context, item.uri, item.name, true) } }
    // beta94 (owner: "there is no video delete option in Media → Library, when you tap and hold a video, it asks to
    // share"): hold to select, as on the Files side; the tab bar becomes Share and Delete.
    val view = androidx.compose.ui.platform.LocalView.current
    val toast = dev.nostafobic.qefto.design.LocalToast.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var selecting by rememberSaveable { mutableStateOf(false) }
    val selected = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var deleting by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
    fun keyOf(item: LibraryItem) = item.uri.toString()
    fun stop() { selecting = false; selected.clear() }
    androidx.activity.compose.BackHandler(selecting) { stop() }
    fun toggle(item: LibraryItem) {
        val k = keyOf(item)
        if (k in selected) { selected.remove(k); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) } else { selected.add(k); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }
    fun toggleGroup(list: List<LibraryItem>) {
        val keys = list.map(::keyOf)
        if (keys.all { it in selected.asSet() }) { selected.removeAll(keys.toSet()); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) }
        else { selected.addAll(keys.filter { it !in selected.asSet() }); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }
    fun hold(list: List<LibraryItem>) { if (!selecting) { selecting = true; selected.addAll(list.map(::keyOf).filter { it !in selected.asSet() }) } else toggleGroup(list) }
    // rc35 (N-309): hold a video or row and move to pick everything between (DragSelect.kt).
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val drag = rememberDragSelect(selected, { selecting }) {
        when {
            group != null && kind == LibraryKind.Video -> group.items.map { SweepEntry(keyOf(it), listOf(keyOf(it))) }
            kind == LibraryKind.Video -> entries.map { e ->
                SweepEntry(entryKey(e), when (e) { is VideoGroups.Entry.Single -> listOf(keyOf(e.item)); is VideoGroups.Entry.Group -> e.items.map(::keyOf) })
            }
            else -> shown.map { SweepEntry(keyOf(it), listOf(keyOf(it))) }
        }
    }
    // What Select all covers: what the page shows (inside a series, that series).
    val selectable by androidx.compose.runtime.rememberUpdatedState(if (group != null && kind == LibraryKind.Video) group.items else shown)
    PruneSelection(selected, media?.map(::keyOf))
    val chosen = { media.orEmpty().filter { keyOf(it) in selected.asSet() } }
    val bars = dev.nostafobic.qefto.ui.shell.LocalShellBars.current
    androidx.compose.runtime.DisposableEffect(selecting) {
        if (selecting) {
            bars.top = {
                val all = selectable
                SelectionTop(selected.size, chosen().sumOf { it.size }.takeIf { selected.isNotEmpty() }, all.isNotEmpty() && all.all { keyOf(it) in selected.asSet() },
                    close = { stop() }, toggleAll = {
                        if (all.all { keyOf(it) in selected.asSet() }) selected.clear() else { selected.clear(); selected.addAll(all.map(::keyOf)) }
                        dev.nostafobic.qefto.design.QeftoHaptics.select(view)
                    })
            }
            bars.bottom = {
                SelectionBar(selected.isNotEmpty(), listOf(
                    SelectionKey(R.drawable.ic_share, tr("Share")) {
                        val list = chosen()
                        runCatching {
                            if (list.size == 1) GrabFiles.open(context, list[0].uri, list[0].name, true)
                            else context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE)
                                .putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, ArrayList(list.map { it.uri })).setType("*/*")
                                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), tr("Share")))
                        }.onFailure { toast.show(tr("Couldn't share them. Try fewer at once."), error = true) }
                    },
                    SelectionKey(R.drawable.ic_trash, tr("Delete"), danger = true) { deleting = chosen() },
                ))
            }
        }
        val leave = bars.leaving(selecting)
        onDispose { leave() }
    }
    // A file QEFTO didn't make (from before a reinstall): Android asks the user, then the list is read again.
    val askDelete = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) {
        scope.launch { model.rescan(prefs.destination) }
    }
    if (deleting.isNotEmpty()) ConfirmDelete(deleting.size, { deleting = emptyList() }, note = tr("They're removed from the phone for good.")) {
        val targets = deleting
        deleting = emptyList()
        stop()
        scope.launch {
            val left = withContext(Dispatchers.IO) { targets.filterNot { MediaLibrary.delete(context, prefs.destination, it) } }
            model.rescan(prefs.destination)
            val asked = left.filter { it.uri.authority == MediaStore.AUTHORITY }
            if (asked.isNotEmpty()) runCatching {
                askDelete.launch(androidx.activity.result.IntentSenderRequest.Builder(MediaStore.createDeleteRequest(context.contentResolver, asked.map { it.uri }).intentSender).build())
            }
            if (left.isEmpty()) { dev.nostafobic.qefto.design.QeftoHaptics.confirm(view); toast.show(if (targets.size == 1) tr("Deleted") else tr("Deleted {}", targets.size)) }
            else if (asked.size < left.size) toast.show(tr("Deleted {} of {}", targets.size - left.size, targets.size), error = true)
        }
    }
    val kinds = dev.nostafobic.qefto.design.pageViews(listOf(LibraryKind.Video to tr("Videos"), LibraryKind.Audio to tr("Audio")), kind, { kindName = it.name })
    // Pull down to look for new files (beta11).
    dev.nostafobic.qefto.design.PullToRefresh({ model.rescan(prefs.destination) }) {
    QeftoLazyPage(Modifier.partSlide(slide).dragSelect(drag, listState), state = listState) {
            if (group != null && kind == LibraryKind.Video) {
                // beta47: one series or set of movies, in watching order; playing goes on to the next.
                item(key = "group-title", contentType = "title") {
                    // rc7 (owner: two identical round back buttons "do different jobs"): leaving the series is a small chip above
                    // its title ("‹ All videos"), not the big round button that leaves the Videos page.
                    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        dev.nostafobic.qefto.design.SeriesBack { openGroup = null }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                            Column(Modifier.weight(1f)) {
                                QeftoText(group.title, style = Qefto.type.title, maxLines = 2)
                                Note(tr("{} videos · {}", group.items.size, num(Formatter.formatShortFileSize(context, group.items.sumOf { it.size }))))
                            }
                            GlassButton(tr("Play all"), { onPlay(group.items, 0) }, icon = R.drawable.ic_play, kind = ButtonKind.Primary)
                        }
                    }
                }
                videoGrid(group.items.map { VideoGroups.Entry.Single(it) },
                    onOpen = { item -> if (selecting) toggle(item) else onPlay(group.items, group.items.indexOf(item)) },
                    onGroup = {}, onHold = { hold(listOf(it)) }, numbered = true, selectedOf = { if (selecting) keyOf(it) in selected.asSet() else null }, drag = drag)
                return@QeftoLazyPage
            }
            item(key = "title", contentType = "title") {
                LargeTitle(tr("Library"), intro = PageIntro("media.library", tr("Videos and songs Qefto downloaded to {}. Tap to play.", prefs.destination.label)), views = kinds)
            }
            item(key = "search", contentType = "search") {
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    GlassField(query, { query = it }, Modifier.weight(1f), placeholder = tr("Search"), leading = R.drawable.ic_search)
                    if (playable.size > 1) GlassButton(tr("Play all"), { onPlay(playable, 0) }, icon = R.drawable.ic_play, kind = ButtonKind.Primary)
                }
            }
            // beta89 (owner chose "Continue watching"): the videos you stopped part-way, above the rest.
            if (kind == LibraryKind.Video && media != null && query.isBlank()) item(key = "continue", contentType = "continue") {
                val memory by PlaybackMemory.version.collectAsState()
                val going = remember(media, memory) { continuing(context, media) }
                ContinueWatching(going) { item -> if (item in playable) onPlay(playable, playable.indexOf(item)) else onPlay(listOf(item), 0) }
            }
            if (kind == LibraryKind.Video && media != null && shown.size > 1) item(key = "grouping", contentType = "grouping") {
                dev.nostafobic.qefto.design.GlassChoiceChip(tr("Group series"), grouping, {
                    grouping = !grouping
                    libraryPrefs.edit().putBoolean("group", grouping).apply()
                })
            }
            when {
                // beta89 (owner): cards or rows shaped like the Library's stand in while it loads.
                media == null -> if (kind == LibraryKind.Video) items(3, key = { "loading-$it" }, contentType = { "loading" }) { dev.nostafobic.qefto.design.SkeletonVideoCards(it) }
                    else items(8, key = { "loading-$it" }, contentType = { "loading" }) { dev.nostafobic.qefto.design.SkeletonRow(it, thumb = 56.dp, padding = QeftoSpace.m) }
                shown.isEmpty() -> item(key = "empty", contentType = "empty") {
                    val none = media.none { it.kind == kind }
                    EmptyState(if (kind == LibraryKind.Audio) R.drawable.ic_music else R.drawable.ic_video,
                        if (none) (if (kind == LibraryKind.Audio) tr("No songs yet") else tr("No videos yet")) else tr("No matches"),
                        if (none) tr("Videos and audio you download appear here.") else tr("Try another search."))
                }
                // beta47 (owner, like VLC): videos in two columns, groups as one card.
                kind == LibraryKind.Video -> videoGrid(entries, onOpen = { item -> if (selecting) toggle(item) else onPlay(playable, playable.indexOf(item)) },
                    onGroup = { if (selecting) toggleGroup(it.items) else openGroup = it.title }, onHold = { hold(listOf(it)) },
                    selectedOf = { if (selecting) keyOf(it) in selected.asSet() else null }, onHoldGroup = { hold(it.items) }, drag = drag)
                else -> items(shown, key = { it.uri.toString() }, contentType = { "file" }) { item ->
                    // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
                    Box(Modifier.animateItem().dragSelectable(drag, keyOf(item))) {
                    LibraryRow(item, onOpen = {
                        if (selecting) toggle(item)
                        else if (item.playable) onPlay(playable, playable.indexOf(item))
                        else runCatching { GrabFiles.open(context, item.uri, item.name) }
                    }, onShare = { share(item) }, selected = if (selecting) keyOf(item) in selected.asSet() else null, onHold = { hold(listOf(item)) })
                    }
                }
            }
            // 2.1.0 rc3 list, item 5 (owner): no "0 videos and 0 songs. Other files are in Files." line at the end any more.
        }
    }
}

/** beta47: [entries] two to a row (beta50: the rows shared with Files and Cloud, [videoRows]). */
internal fun androidx.compose.foundation.lazy.LazyListScope.videoGrid(entries: List<VideoGroups.Entry<LibraryItem>>, onOpen: (LibraryItem) -> Unit,
    onGroup: (VideoGroups.Entry.Group<LibraryItem>) -> Unit, onHold: (LibraryItem) -> Unit, numbered: Boolean = false,
    /** beta94: whether a video is picked (null when not selecting); holding a group picks all of it ([onHoldGroup]). */
    selectedOf: (LibraryItem) -> Boolean? = { null }, onHoldGroup: ((VideoGroups.Entry.Group<LibraryItem>) -> Unit)? = null,
    /** rc35: the page's drag selection (hold and move), if it selects. */
    drag: DragSelect? = null) =
    videoRows(entries, ::entryKey) { e, modifier, index ->
        when (e) {
            is VideoGroups.Entry.Single -> VideoCard(e.item, modifier.dragSelectable(drag, entryKey(e)), onClick = { onOpen(e.item) }, onHold = { onHold(e.item) },
                number = if (numbered) index + 1 else 0, selected = selectedOf(e.item), longLabel = tr("Select"))
            is VideoGroups.Entry.Group -> VideoCard(e.items.first(), modifier.dragSelectable(drag, entryKey(e)), group = e, onClick = { onGroup(e) },
                onHold = onHoldGroup?.let { hold -> { hold(e) } }, longLabel = tr("Select"),
                selected = selectedOf(e.items.first())?.let { e.items.all { item -> selectedOf(item) == true } })
        }
    }

private fun entryKey(e: VideoGroups.Entry<LibraryItem>) = when (e) {
    is VideoGroups.Entry.Single -> e.item.uri.toString()
    is VideoGroups.Entry.Group -> "group:" + e.title
}

/** beta47: "1080p", "4K"… from the picture's long side, so cropped (wide) and upright videos read right. */
internal fun resolutionLabel(width: Int, height: Int): String? {
    val long = maxOf(width, height)
    val short = minOf(width, height)
    return when {
        long <= 0 -> null
        long >= 3200 -> "4K"
        long >= 2400 -> num("1440p")
        long >= 1800 -> num("1080p")
        long >= 1200 -> num("720p")
        long >= 800 -> num("480p")
        else -> num("${short}p")
    }
}

/**
 * beta47: a video (or a group) as a card: the picture at 16:9 with its resolution and length on it, the name below.
 * A group's card shows its first video, a stacked edge and how many videos it holds. beta50: drawn by [VideoTile];
 * Files → Videos uses it too (with [selected] while selecting, and [longLabel] for what holding does).
 */
@Composable
internal fun VideoCard(item: LibraryItem, modifier: Modifier, group: VideoGroups.Entry.Group<LibraryItem>? = null, onClick: () -> Unit,
    onHold: (() -> Unit)?, number: Int = 0, selected: Boolean? = null, longLabel: String = tr("Share"), backedUp: Boolean = false) {
    val context = LocalContext.current
    var thumb by remember(item.uri, item.modified) { mutableStateOf(Thumbnails.peek(item, CARD_PX)) }
    if (thumb == null && !Thumbnails.known(item, CARD_PX)) LaunchedEffect(item.uri, item.modified) { thumb = Thumbnails.load(context, item, CARD_PX) }
    var info by remember(item.uri, item.modified) { mutableStateOf(Thumbnails.peekInfo(item)) }
    if (info == null) LaunchedEffect(item.uri, item.modified) { info = Thumbnails.info(context, item) }
    val title = group?.title ?: item.name.substringBeforeLast('.')
    // beta89: how far you got in it (a single video; a group card shows none).
    val memory by PlaybackMemory.version.collectAsState()
    val watched = remember(item.name, item.durationMs, memory, group) {
        if (group != null) 0f else PlaybackMemory.forFile(context, item.name, item.durationMs)?.let { if (it.finished) 1f else it.progress } ?: 0f
    }
    VideoTile(title, watched = watched,
        note = if (group != null) num(Formatter.formatShortFileSize(context, group.items.sumOf { it.size }))
            else listOf(num(Formatter.formatShortFileSize(context, item.size)), agoText(item.modified)).joinToString(" · "),
        thumb = thumb, modifier = modifier,
        resolution = info?.let { resolutionLabel(it.width, it.height) },
        corner = when {
            group != null -> tr("{} videos", group.items.size)
            (info?.durationMs ?: 0) > 0 -> mediaClock(info!!.durationMs)
            else -> null
        },
        number = number, stacked = group != null, selected = selected, backedUp = backedUp,
        label = if (onHold != null && group == null) tr("Play {}", title) else tr("Open {}", title), longLabel = longLabel, onClick = onClick, onHold = onHold)
}

private const val CARD_PX = 480

@Composable
private fun LibraryRow(item: LibraryItem, onOpen: () -> Unit, onShare: () -> Unit, selected: Boolean? = null, onHold: (() -> Unit)? = null) {
    val context = LocalContext.current
    // A cached thumbnail shows on the first frame; others decode off the main thread once.
    var thumb by remember(item.uri, item.modified) { mutableStateOf(Thumbnails.peek(item)) }
    if (thumb == null && item.kind != LibraryKind.Other && !Thumbnails.known(item)) LaunchedEffect(item.uri, item.modified) {
        thumb = Thumbnails.load(context, item)
    }
    val shape = RoundedCornerShape(QeftoRadius.tile)
    Row(
        Modifier.entrance().fillMaxWidth()
            .then(if (onHold != null) Modifier.qeftoCombinedClickable(label = if (selected != null) (if (selected) tr("{}, selected", item.name) else tr("{}, not selected", item.name)) else if (item.playable) tr("Play") else tr("Open"),
                longLabel = tr("Select"), shape = shape, onLongClick = onHold, onClick = onOpen)
                else Modifier.qeftoClickable(label = if (item.playable) tr("Play") else tr("Open"), shape = shape, onClick = onOpen))
            .glass(shape, Qefto.glass)
            .padding(QeftoSpace.m),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).glass(RoundedCornerShape(14.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            QeftoIcon(when (item.kind) {
                LibraryKind.Video -> R.drawable.ic_video
                LibraryKind.Audio -> R.drawable.ic_music
                LibraryKind.Images -> R.drawable.ic_image
                else -> R.drawable.ic_folder
            }, null, tint = QeftoColors.Muted)
            thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            // beta94: picked while selecting.
            if (selected == true) Box(Modifier.fillMaxSize().background(QeftoColors.Accent.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                QeftoIcon(R.drawable.ic_check, null, size = 22.dp, tint = QeftoColors.OnAccent)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(item.name, style = Qefto.type.body, maxLines = 2)
            Note(listOf(item.section.ifBlank { GrabFiles.FOLDER }, num(Formatter.formatFileSize(context, item.size)),
                agoText(item.modified)).joinToString(" · "))
        }
        if (selected == null) GlassIconButton(R.drawable.ic_link, tr("Share {}", item.name), onShare, tint = QeftoColors.Muted)
    }
}
