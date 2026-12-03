package dev.nostafobic.prism

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.format.DateUtils
import android.text.format.Formatter
import android.util.LruCache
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismLazyPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** A file PRISM saved (download or received file). */
data class LibraryItem(val uri: Uri, val name: String, val mime: String, val size: Long, val modified: Long, val section: String) {
    val kind get() = when {
        mime.startsWith("video/") -> LibraryKind.Video
        mime.startsWith("audio/") -> LibraryKind.Audio
        mime.startsWith("image/") -> LibraryKind.Images
        else -> LibraryKind.Other
    }
    val playable get() = kind == LibraryKind.Video || kind == LibraryKind.Audio
}

enum class LibraryKind(val label: String) { All("All"), Video("Video"), Audio("Audio"), Images("Images"), Other("Other") }

/** Lists what PRISM saved in its current save location, newest first. */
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
            val folder = if (destination.label == "Downloads / Grab") "Grab" else "PRISM"
            val base = "${Environment.DIRECTORY_DOWNLOADS}/$folder/"
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val columns = arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.MIME_TYPE,
                MediaStore.Downloads.SIZE, MediaStore.Downloads.DATE_MODIFIED, MediaStore.Downloads.RELATIVE_PATH)
            context.contentResolver.query(collection, columns, "${MediaStore.Downloads.RELATIVE_PATH} LIKE ?", arrayOf("$base%"),
                "${MediaStore.Downloads.DATE_MODIFIED} DESC")?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val name = c.getString(1).orEmpty()
                        add(LibraryItem(ContentUris.withAppendedId(collection, c.getLong(0)), name, c.getString(2) ?: GrabFiles.mimeType(name),
                            c.getLong(3), c.getLong(4) * 1000, c.getString(5).orEmpty().removePrefix(base).trimEnd('/')))
                    }
                }
            }.orEmpty()
        }
    }.sortedByDescending { it.modified }

    /** The last scan of each save location, so reopening Library shows the list at once while a fresh scan runs. */
    private val lastScan = ConcurrentHashMap<Destination, List<LibraryItem>>()

    fun cached(destination: Destination): List<LibraryItem>? = lastScan[destination]

    /** Scans [destination] and keeps the result for [cached]. A fresh scan also lets missing thumbnails be tried again. */
    fun scanAndRemember(context: Context, destination: Destination): List<LibraryItem> =
        scan(context, destination).also { lastScan[destination] = it; noThumbnail.clear() }

    /** Decoded thumbnails, bounded by size (1/16 of the app's heap, at most 24 MB) so low-RAM phones stay safe. */
    private val thumbnails = object : LruCache<String, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 16).coerceAtMost(24L * 1024 * 1024).toInt(),
    ) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Items whose thumbnail failed, so scrolling doesn't retry them on every frame they appear. */
    private val noThumbnail = ConcurrentHashMap.newKeySet<String>()

    /** At most two thumbnails decode at once, so opening Library or a fast scroll doesn't flood the CPU. */
    val thumbnailDispatcher = Dispatchers.IO.limitedParallelism(2)

    private fun key(item: LibraryItem) = "${item.uri}|${item.modified}"

    fun cachedThumbnail(item: LibraryItem): ImageBitmap? = thumbnails.get(key(item))

    fun thumbnail(context: Context, item: LibraryItem): ImageBitmap? {
        val key = key(item)
        thumbnails.get(key)?.let { return it }
        if (key in noThumbnail) return null
        val decoded = runCatching { context.contentResolver.loadThumbnail(item.uri, Size(240, 240), null).asImageBitmap() }.getOrNull()
        if (decoded != null) thumbnails.put(key, decoded) else noThumbnail += key
        return decoded
    }
}

@Composable
internal fun LibraryScreen(prefs: Preferences, onPlay: (List<LibraryItem>, Int) -> Unit) {
    val context = LocalContext.current
    // Start from the last scan (if any) so returning to Library doesn't flash a spinner and rebuild the list.
    var items by remember(prefs.destination) { mutableStateOf(MediaLibrary.cached(prefs.destination)) }
    var kindName by rememberSaveable { mutableStateOf(LibraryKind.All.name) }
    val kind = LibraryKind.valueOf(kindName)
    var query by rememberSaveable { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { refresh++; onPauseOrDispose { } }
    LaunchedEffect(prefs.destination, refresh) {
        val fresh = withContext(Dispatchers.IO) { runCatching { MediaLibrary.scanAndRemember(context, prefs.destination) }.getOrNull() }
        // Keep the shown list (and every row) untouched when nothing changed; a failed scan keeps the last result.
        if (fresh != null && fresh != items) items = fresh else if (items == null) items = emptyList()
    }
    val shown = items.orEmpty().filter { (kind == LibraryKind.All || it.kind == kind) && (query.isBlank() || it.name.contains(query, true)) }
    PrismLazyPage {
        item(key = "header", contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.l)) {
                LargeTitle("Library", "Everything PRISM saved in ${prefs.destination.label}. Tap to play.")
                GlassSegmented(LibraryKind.entries.map { it to it.label }, kind, { kindName = it.name }, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    GlassField(query, { query = it }, Modifier.weight(1f), placeholder = "Search", leading = R.drawable.ic_scan)
                    val playable = shown.filter { it.playable }
                    if (playable.size > 1) GlassButton("Play all", { onPlay(playable, 0) }, icon = R.drawable.ic_play, kind = ButtonKind.Primary)
                }
            }
        }
        when {
            items == null -> item(key = "loading", contentType = "loading") { GlassProgress(null) }
            shown.isEmpty() -> item(key = "empty", contentType = "empty") {
                EmptyState(R.drawable.ic_library, if (items!!.isEmpty()) "Nothing saved yet" else "No matches",
                    if (items!!.isEmpty()) "Downloads and received files appear here." else "Try another filter or search.")
            }
            else -> items(shown, key = { it.uri.toString() }, contentType = { "file" }) { item ->
                LibraryRow(item, onOpen = {
                    if (item.playable) { val list = shown.filter { it.playable }; onPlay(list, list.indexOf(item)) }
                    else runCatching { GrabFiles.open(context, item.uri, item.name) }
                }, onShare = { runCatching { GrabFiles.open(context, item.uri, item.name, true) } })
            }
        }
        if (items != null) item(key = "footer", contentType = "footer") {
            Note("${items!!.size} files. Files saved outside PRISM's folder are not listed.")
        }
    }
}

@Composable
private fun LibraryRow(item: LibraryItem, onOpen: () -> Unit, onShare: () -> Unit) {
    val context = LocalContext.current
    // A cached thumbnail shows on the first frame; otherwise it decodes in the background, two at a time.
    var thumb by remember(item.uri, item.modified) { mutableStateOf(MediaLibrary.cachedThumbnail(item)) }
    LaunchedEffect(item.uri, item.modified) {
        if (thumb == null && item.kind != LibraryKind.Other) thumb = withContext(MediaLibrary.thumbnailDispatcher) { MediaLibrary.thumbnail(context, item) }
    }
    val shape = RoundedCornerShape(PrismRadius.tile)
    Row(
        Modifier.fillMaxWidth().glass(shape, Prism.glass).clickable(role = Role.Button, onClickLabel = if (item.playable) "Play" else "Open", onClick = onOpen)
            .padding(PrismSpace.m),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).glass(RoundedCornerShape(14.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            PrismIcon(when (item.kind) {
                LibraryKind.Video -> R.drawable.ic_video
                LibraryKind.Audio -> R.drawable.ic_music
                LibraryKind.Images -> R.drawable.ic_image
                else -> R.drawable.ic_folder
            }, null, tint = PrismColors.Muted)
            thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(item.name, style = Prism.type.body, maxLines = 2)
            Note(listOf(item.section.ifBlank { "PRISM" }, Formatter.formatFileSize(context, item.size),
                DateUtils.getRelativeTimeSpanString(item.modified).toString()).joinToString(" · "))
        }
        GlassIconButton(R.drawable.ic_link, "Share ${item.name}", onShare, tint = PrismColors.Muted)
    }
}
