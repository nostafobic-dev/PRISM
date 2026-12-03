package dev.nostafobic.prism

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.format.DateUtils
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
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A file PRISM saved (download, conversion, tool output, received file). */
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

    fun thumbnail(context: Context, item: LibraryItem): ImageBitmap? = runCatching {
        context.contentResolver.loadThumbnail(item.uri, Size(240, 240), null).asImageBitmap()
    }.getOrNull()
}

@Composable
internal fun LibraryScreen(prefs: Preferences, onPlay: (List<LibraryItem>, Int) -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<LibraryItem>?>(null) }
    var kindName by rememberSaveable { mutableStateOf(LibraryKind.All.name) }
    val kind = LibraryKind.valueOf(kindName)
    var query by rememberSaveable { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { refresh++; onPauseOrDispose { } }
    LaunchedEffect(prefs.destination, refresh) {
        items = withContext(Dispatchers.IO) { runCatching { MediaLibrary.scan(context, prefs.destination) }.getOrDefault(emptyList()) }
    }
    val shown = items.orEmpty().filter { (kind == LibraryKind.All || it.kind == kind) && (query.isBlank() || it.name.contains(query, true)) }
    PrismPage {
        LargeTitle("Library", "Everything PRISM saved in ${prefs.destination.label}. Tap to play.")
        GlassSegmented(LibraryKind.entries.map { it to it.label }, kind, { kindName = it.name }, Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
            GlassField(query, { query = it }, Modifier.weight(1f), placeholder = "Search", leading = R.drawable.ic_scan)
            val playable = shown.filter { it.playable }
            if (playable.size > 1) GlassButton("Play all", { onPlay(playable, 0) }, icon = R.drawable.ic_play, kind = ButtonKind.Primary)
        }
        when {
            items == null -> GlassProgress(null)
            shown.isEmpty() -> EmptyState(R.drawable.ic_library, if (items!!.isEmpty()) "Nothing saved yet" else "No matches",
                if (items!!.isEmpty()) "Downloads, conversions and tool results appear here." else "Try another filter or search.")
            else -> shown.forEach { item ->
                LibraryRow(item, onOpen = {
                    if (item.playable) { val list = shown.filter { it.playable }; onPlay(list, list.indexOf(item)) }
                    else runCatching { GrabFiles.open(context, item.uri, item.name) }
                }, onShare = { runCatching { GrabFiles.open(context, item.uri, item.name, true) } })
            }
        }
        if (items != null) Note("${items!!.size} files. Files saved outside PRISM's folder are not listed.")
    }
}

@Composable
private fun LibraryRow(item: LibraryItem, onOpen: () -> Unit, onShare: () -> Unit) {
    val context = LocalContext.current
    var thumb by remember(item.uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.uri) { if (item.kind != LibraryKind.Other) thumb = withContext(Dispatchers.IO) { MediaLibrary.thumbnail(context, item) } }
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
