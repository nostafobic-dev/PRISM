package dev.nostafobic.qefto

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudStreams
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NowPlayingBars
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.SkeletonVideoCards
import dev.nostafobic.qefto.design.brightAccent
import dev.nostafobic.qefto.files.Category
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * 2.0.1 part 3 (the owner's item 10, N-319): YouTube's way of watching. A video opens upright with the picture pinned at
 * the top and, under it, what it is (title, length, size, age) and the Audio & subtitles button, then other videos two
 * to a row: its series first when it belongs to one, then the rest of the side it came from (the Cloud's videos from
 * the Cloud, the phone's from Files, a friend's broadcast from the hub). Tapping one plays it here, still upright.
 * 2.1.0 rc3 list, part 2 (owner's items 8 and 9, N-332/N-334): the path line, the quick buttons but Audio & subtitles,
 * the time-left card and Details left the page (speed, repeat, sleep and Details are in the ⋯ menu); opened from the
 * Library, the page lists the Library's videos, then the phone's, and plays them in that order ([PlayerShelf.library]).
 */

/** One video offered under the player. */
internal sealed class ShelfItem {
    abstract val name: String
    abstract val key: String

    /** What the player plays for it. */
    abstract fun uri(context: Context): Uri

    /** A video on this phone (the Files side's list); its address is made only when it's played. */
    data class Phone(val file: PhoneFile) : ShelfItem() {
        override val name get() = file.name
        override val key get() = file.path
        override fun uri(context: Context): Uri = GrabFiles.uriFor(context, file.file)
    }

    /** A video in one cloud account's cloud or Safe. */
    data class Remote(val node: CloudNode, val space: CloudSpace, val account: String) : ShelfItem() {
        override val name get() = node.name
        override val key get() = node.id
        override fun uri(context: Context): Uri = CloudStreams.uri(space, node, account)
    }

    /** Part 2: a video in the Library (QEFTO's save location), at the address the Library plays it from. */
    data class Saved(val item: LibraryItem) : ShelfItem() {
        override val name get() = item.name
        override val key get() = item.uri.toString()
        override fun uri(context: Context): Uri = item.uri
    }

    /** A video only the play queue knows ([index] in it): a friend's broadcast, or a list QEFTO can't read again. */
    data class Queued(val address: Uri, override val name: String, val index: Int) : ShelfItem() {
        override val key get() = "q$index:$address"
        override fun uri(context: Context): Uri = address
    }
}

/** Where the page's videos come from. */
internal enum class ShelfSource(val detail: String) {
    Phone("On this phone"), Cloud("In your cloud"), Safe("In the Safe"), Hub("In this broadcast"), Queue("In this list"),
    /** Part 2: opened from the Library: the Library's videos, then the phone's. */
    Library("In your Library")
}

/** One run of cards: the series the video belongs to ([series]), or the side's other videos. */
@Immutable
internal data class ShelfSection(val key: String, val title: String, val detail: String, val items: List<ShelfItem>, val series: Boolean)

/** What the page lists: the sections, the playing video's own entry when the side has it, everything, and its place. */
@Immutable
internal data class Shelf(val source: ShelfSource, val sections: List<ShelfSection>, val current: ShelfItem?, val all: List<ShelfItem>,
    /** Where the playing video is, as people would say it ("Download › Movies", "Cloud › Films"); shown in Details. */
    val place: String = "",
    /** Part 2: the playing video's series when the page doesn't list it as a section of its own (opened from the Library). */
    val seriesOf: ShelfSection? = null) {
    /** The playing video's series, for "2 of 12 · Dark" above its title. */
    val series: ShelfSection? get() = seriesOf ?: sections.firstOrNull { it.series }

    /** Part 2: opened from the Library: [all] is the play order, the Library's videos and then the phone's. */
    val library: Boolean get() = source == ShelfSource.Library
}

internal object PlayerShelf {
    /**
     * The series the playing video belongs to among [all] (newest first, as [VideoGroups.group] reads them), in watching
     * order, and the other videos with the series and the playing one left out. No series: null and every other video.
     */
    fun <T> split(all: List<T>, name: (T) -> String, isCurrent: (T) -> Boolean): Pair<VideoGroups.Entry.Group<T>?, List<T>> {
        @Suppress("UNCHECKED_CAST")
        val group = VideoGroups.group(all, name).firstOrNull { e -> e is VideoGroups.Entry.Group<*> && (e as VideoGroups.Entry.Group<T>).items.any(isCurrent) }
            as VideoGroups.Entry.Group<T>?
        val inGroup = group?.items?.toHashSet().orEmpty()
        return group to all.filter { it !in inGroup && !isCurrent(it) }
    }

    /** What plays after [item] is tapped: its series in watching order when it has one (so the next episode follows), else the whole list from it. */
    fun <T> queueFor(all: List<T>, name: (T) -> String, item: T): Pair<List<T>, Int> {
        @Suppress("UNCHECKED_CAST")
        val group = VideoGroups.group(all, name).firstOrNull { e -> e is VideoGroups.Entry.Group<*> && item in (e as VideoGroups.Entry.Group<T>).items }
            as VideoGroups.Entry.Group<T>?
        val list = group?.items ?: all
        return list to list.indexOf(item).coerceAtLeast(0)
    }

    /** The page's sections for [all], the playing video being [current]. */
    fun sections(source: ShelfSource, all: List<ShelfItem>, current: ShelfItem?): List<ShelfSection> {
        val (group, others) = split(all, { it.name }) { it == current }
        return listOfNotNull(
            group?.let { ShelfSection("series", it.title, "${it.items.size} videos · watching order", it.items, series = true) },
            others.takeIf { it.isNotEmpty() }?.let { ShelfSection("more", if (group != null) "More videos" else "Other videos", source.detail, it, series = false) },
        )
    }

    /** Part 2: [items] (newest first) with each series' videos together in watching order, where its newest one was. */
    fun <T> grouped(items: List<T>, name: (T) -> String): List<T> = VideoGroups.group(items, name).flatMap { e ->
        when (e) { is VideoGroups.Entry.Single -> listOf(e.item); is VideoGroups.Entry.Group -> e.items }
    }

    /**
     * Part 2 (owner's item 9, N-332): opened from the Library, the Library's videos ([saved], newest first) and then the
     * phone's others ([phone], the same files left out by name and size), each with its series together. This is both
     * what the page lists and the order the player plays them in.
     */
    fun library(saved: List<LibraryItem>, phone: List<PhoneFile>): Pair<List<ShelfItem.Saved>, List<ShelfItem.Phone>> {
        val videos = saved.filter { it.kind == LibraryKind.Video }
        val inLibrary = videos.mapTo(HashSet()) { it.name to it.size }
        return grouped(videos) { it.name }.map { ShelfItem.Saved(it) } to
            grouped(phone.filter { (it.name to it.size) !in inLibrary }) { it.name }.map { ShelfItem.Phone(it) }
    }

    /** Part 2: the page's two groups for [saved] and [phone] (each played in this order), the playing one being [current]. */
    fun librarySections(saved: List<ShelfItem>, phone: List<ShelfItem>): List<ShelfSection> = listOfNotNull(
        saved.takeIf { it.isNotEmpty() }?.let { ShelfSection("library", "Library", "Plays first", it, series = false) },
        phone.takeIf { it.isNotEmpty() }?.let { ShelfSection("phone", "On this phone", "Plays after your Library", it, series = false) },
    )

    /** Part 2: the playing video's series among [all], for the line above its title. */
    fun seriesOf(all: List<ShelfItem>, current: ShelfItem?): ShelfSection? {
        if (current == null) return null
        val (group, _) = split(all, { it.name }) { it == current }
        return group?.let { ShelfSection("series", it.title, "${it.items.size} videos · watching order", it.items, series = true) }
    }

    /**
     * Part 2: the page for a video opened from the Library ([entry]): the Library as the save location lists it, then the
     * phone's other videos. Null (the phone's own page instead) when the Library can't be read or no longer has it.
     */
    private suspend fun fromLibrary(context: Context, entry: QueueEntry, hidden: Boolean): Shelf? {
        val destination = GrabStore.get(context).settings.value.destination
        val saved = runCatching { MediaLibrary.scan(context, destination) }.getOrNull().orEmpty().filter { it.playable }
        val phone = runCatching { PhoneFiles.category(context, Category.Videos, FileSort("date", descending = true), hidden) }.getOrNull().orEmpty()
        val (library, others) = library(saved, phone)
        val all: List<ShelfItem> = library + others
        val current = library.firstOrNull { it.item.uri == entry.uri } ?: all.firstOrNull { it.name == entry.title } ?: return null
        val place = (current as? ShelfItem.Saved)?.item?.let { item -> listOf("Library", item.section).filter { it.isNotBlank() }.joinToString(" › ") }
            ?: (current as? ShelfItem.Phone)?.file?.file?.parent?.let(::phonePlace).orEmpty()
        return Shelf(ShelfSource.Library, librarySections(library, others), current, all, place, seriesOf(all, current))
    }

    /** "Download › Movies" for a phone file in [folder] (its storage's root left out). */
    fun phonePlace(folder: String): String {
        val root = android.os.Environment.getExternalStorageDirectory()?.path ?: "/storage/emulated/0"
        val inside = folder.removePrefix(root).trim('/')
        return if (inside.isBlank()) "Internal storage" else inside.split('/').filter { it.isNotBlank() }.joinToString(" › ")
    }

    /**
     * The page's videos for the one playing ([queue] at [index]): the cloud space's videos for a cloud address, a
     * broadcast's files for a hub address, the phone's videos otherwise. When that side can't be read (no access, the
     * cloud closed), the queue itself.
     */
    suspend fun load(context: Context, queue: List<QueueEntry>, index: Int, hidden: Boolean): Shelf = withContext(Dispatchers.IO) {
        val entry = queue.getOrNull(index) ?: return@withContext Shelf(ShelfSource.Queue, emptyList(), null, emptyList())
        val uri = entry.uri
        if (entry.group.isNotEmpty()) fromLibrary(context, entry, hidden)?.let { return@withContext it }
        fun fromQueue(source: ShelfSource): Shelf {
            val all = queue.mapIndexed { i, e -> ShelfItem.Queued(e.uri, e.title, i) }
            val current = all.getOrNull(index)
            return Shelf(source, sections(source, all, current), current, all)
        }
        when {
            CloudStreams.isCloud(uri) -> {
                val (space, id) = CloudStreams.parse(uri) ?: return@withContext fromQueue(ShelfSource.Queue)
                val account = CloudStreams.account(uri)
                val cloud = Cloud.of(context, account)
                val nodes = runCatching { cloud.engineFor(space)?.index }.getOrNull()?.let { index ->
                    val videos = index.all().filter { !it.folder && it.kind == CloudNode.Kind.Video }.sortedByDescending(::cloudDate)
                    val place = index.get(id)?.let { node -> (listOf(if (space == CloudSpace.Safe) "Safe" else "Cloud") + index.path(node.parent).map { it.name }).joinToString(" › ") }
                    videos to place.orEmpty()
                }
                if (nodes == null || nodes.first.isEmpty()) return@withContext fromQueue(ShelfSource.Queue)
                val source = if (space == CloudSpace.Safe) ShelfSource.Safe else ShelfSource.Cloud
                val all = nodes.first.map { ShelfItem.Remote(it, space, account) }
                val current = all.firstOrNull { it.node.id == id }
                Shelf(source, sections(source, all, current), current, all, nodes.second)
            }
            uri.scheme == "http" || uri.scheme == "https" -> fromQueue(ShelfSource.Hub)
            else -> {
                val files = runCatching { PhoneFiles.category(context, Category.Videos, FileSort("date", descending = true), hidden) }.getOrNull().orEmpty()
                if (files.isEmpty()) return@withContext fromQueue(ShelfSource.Queue)
                val all = files.map { ShelfItem.Phone(it) }
                // The queue knows a phone file by its name (Files, the Library and Open with all pass it).
                val path = if (uri.scheme == "file") uri.path else null
                val current = all.firstOrNull { it.file.path == path } ?: all.firstOrNull { it.file.name == entry.title }
                Shelf(ShelfSource.Phone, sections(ShelfSource.Phone, all, current), current, all, current?.file?.file?.parent?.let(::phonePlace).orEmpty())
            }
        }
    }
}

/** What the player has read of the video itself, for the page's details (beta-style labels people know). */
@Immutable
internal data class VideoDetails(val width: Int = 0, val height: Int = 0, val fps: Float = 0f, val video: String = "", val audio: String = "", val channels: Int = 0) {
    companion object {
        fun codec(mime: String?): String = when (mime) {
            "video/avc" -> "H.264"
            "video/hevc" -> "HEVC"
            "video/av01" -> "AV1"
            "video/x-vnd.on2.vp9" -> "VP9"
            "video/x-vnd.on2.vp8" -> "VP8"
            "video/mp4v-es" -> "MPEG-4"
            "video/mpeg2" -> "MPEG-2"
            "video/dolby-vision" -> "Dolby Vision"
            "audio/mp4a-latm" -> "AAC"
            "audio/ac3" -> "Dolby Digital"
            "audio/eac3", "audio/eac3-joc" -> "Dolby Digital Plus"
            "audio/true-hd" -> "Dolby TrueHD"
            "audio/vnd.dts", "audio/vnd.dts.hd" -> "DTS"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/mpeg" -> "MP3"
            "audio/flac" -> "FLAC"
            "audio/raw" -> "PCM"
            null, "" -> ""
            else -> mime.substringAfter('/').uppercase().take(12)
        }
        fun channels(count: Int): String = when (count) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> if (count > 0) "$count channels" else "" }
    }
}

/**
 * The upright page's top box for a video of [aspect] on a screen [width] wide with [height] under the status bar: as
 * wide as the screen at the video's own shape, never shorter than 16:9 would be nor taller than 58 % of the screen (an
 * upright video sits in it with black at its sides, as YouTube's).
 */
internal fun pageStageHeight(width: Dp, height: Dp, aspect: Float): Dp {
    val own = width / aspect.coerceIn(0.4f, 2.4f)
    return own.coerceIn(width * 9f / 16f, maxOf(width * 9f / 16f, height * 0.58f))
}

/** 2.1.0 part 4 (item 4): how deep the page's soft edges reach, under the picture and above the screen's bottom. */
internal val PAGE_SOFT_EDGE = 40.dp

/** The page under the video. [list] is kept by the player so going full screen and back keeps the place. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PlayerPage(view: PlayerView, clock: PlayerClock, shelf: Shelf?, list: LazyListState,
    openTracks: () -> Unit, onPick: (ShelfSection, ShelfItem) -> Unit,
    thumbnail: suspend (QueueEntry) -> ImageBitmap?, modifier: Modifier = Modifier) {
    val playingUri = view.queue.getOrNull(view.index)?.uri
    // A new video starts at the top of its page, as a tapped one does on YouTube.
    LaunchedEffect(playingUri) { if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) list.scrollToItem(0) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val bottom = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getBottom(density).toDp() }
    // 2.1.0 part 4 (owner's item 4): the page goes soft under the picture and above the screen's bottom while there's
    // more of it there, instead of being cut by the picture's edge.
    LazyColumn(modifier.softEdges(list, PAGE_SOFT_EDGE), state = list,
        contentPadding = PaddingValues(start = QeftoSpace.l, end = QeftoSpace.l, top = QeftoSpace.l, bottom = QeftoSpace.xxl + bottom),
        verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
        item(key = "about", contentType = "about") { About(view, clock, shelf) }
        // Part 2 (owner, N-332): the one button that stays on the page; the rest is in ⋯.
        item(key = "buttons", contentType = "buttons") {
            val on = view.textTracks.any { it.selected }
            PlayerChip(R.drawable.ic_subtitles, "Audio & subtitles", on, openTracks)
        }
        when {
            shelf == null -> {
                item(key = "loading-title", contentType = "title") { SectionTitle("Other videos") }
                items(2, key = { "loading-$it" }, contentType = { "loading" }) { SkeletonVideoCards(it) }
            }
            shelf.sections.isEmpty() -> item(key = "none", contentType = "none") {
                Note(if (shelf.source == ShelfSource.Queue) "This is the only video here." else "No other videos ${shelf.source.detail.replaceFirstChar { it.lowercase() }}.")
            }
            else -> for (section in shelf.sections) {
                item(key = "title:" + section.key, contentType = "title") {
                    SectionTitle(section.title, section.detail, Modifier.padding(top = QeftoSpace.s))
                }
                videoRows(section.items, { section.key + ":" + it.key }) { item, cardModifier, _ ->
                    val playing = item == shelf.current || (item is ShelfItem.Queued && item.index == view.index && item.address == playingUri)
                    ShelfCard(item, playing, view.playing, cardModifier, thumbnail) {
                        if (playing) scope.launch { list.animateScrollToItem(0) } else onPick(section, item)
                    }
                }
            }
        }
    }
}

/** The title, the series place, and length · picture · size · age (part 2: where it lives is in Details). */
@Composable
private fun About(view: PlayerView, clock: PlayerClock, shelf: Shelf?) {
    val context = LocalContext.current
    val series = shelf?.series
    val place = series?.items?.indexOf(shelf.current)?.takeIf { it >= 0 }
    // Only the length is read from the clock here (it changes once per video, not as it plays).
    val length by remember { derivedStateOf { clock.duration } }
    val (size, added) = when (val c = shelf?.current) {
        is ShelfItem.Phone -> c.file.size to c.file.modified
        is ShelfItem.Remote -> c.node.size to cloudDate(c.node)
        else -> 0L to 0L
    }
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
        if (series != null && place != null) QeftoText("${place + 1} of ${series.items.size} · ${series.title}", style = Qefto.type.label, color = brightAccent(), maxLines = 1)
        QeftoText(view.title, Modifier.semantics { heading() }, style = Qefto.type.title, maxLines = 3)
        val meta = listOfNotNull(
            length.takeIf { it > 0 }?.let(::mediaClock),
            resolutionLabel(view.details.width, view.details.height),
            size.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
            added.takeIf { it > 0 }?.let { DateUtils.getRelativeTimeSpanString(it).toString() },
        )
        Note(meta.joinToString(" · "))
    }
}

/**
 * The file's details: what it is, where it lives, its picture, sound and subtitles. Part 2 (owner, N-332): in the
 * video's ⋯ menu, the last section (it was a card on the page, folded to one line until tapped).
 */
@Composable
internal fun DetailsSection(view: PlayerView, shelf: Shelf?) {
    val context = LocalContext.current
    val d = view.details
    val picture = listOfNotNull(
        if (d.width > 0) "${d.width} × ${d.height}" else null,
        d.fps.takeIf { it > 0f }?.let { if (it % 1f < 0.01f) "${it.toInt()} fps" else "%.2f fps".format(it) },
        d.video.ifBlank { null },
    ).joinToString(" · ")
    val sound = listOfNotNull(d.audio.ifBlank { null }, VideoDetails.channels(d.channels).ifBlank { null },
        view.audioTracks.size.takeIf { it > 1 }?.let { "$it tracks" }).joinToString(" · ")
    val subtitles = view.textTracks.takeIf { it.isNotEmpty() }?.joinToString(", ") { it.label } ?: "None"
    val (size, added) = when (val c = shelf?.current) {
        is ShelfItem.Phone -> c.file.size to c.file.modified
        is ShelfItem.Remote -> c.node.size to cloudDate(c.node)
        is ShelfItem.Saved -> c.item.size to c.item.modified
        else -> 0L to 0L
    }
    val file = view.queue.getOrNull(view.index)?.title.orEmpty()
    val rows = listOfNotNull(
        file.takeIf { it.isNotBlank() && shelf?.source != ShelfSource.Safe }?.let { "File" to it },
        shelf?.place?.takeIf { it.isNotBlank() }?.let { "Where" to it },
        size.takeIf { it > 0 }?.let { "Size" to Formatter.formatFileSize(context, it) },
        picture.takeIf { it.isNotBlank() }?.let { "Picture" to it },
        sound.takeIf { it.isNotBlank() }?.let { "Sound" to it },
        "Subtitles" to subtitles,
        added.takeIf { it > 0 }?.let { "Added" to DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME) },
    )
    dev.nostafobic.qefto.design.SectionCard("Details", icon = R.drawable.ic_info, spacing = QeftoSpace.s) {
        for ((label, value) in rows) Row(Modifier.fillMaxWidth()) {
            QeftoText(label, Modifier.width(88.dp), style = Qefto.type.callout, color = QeftoColors.Muted)
            QeftoText(value, Modifier.weight(1f), style = Qefto.type.callout)
        }
    }
}

/** One card on the page: the side's own card for its kind, with the playing one marked. */
@Composable
private fun ShelfCard(item: ShelfItem, playing: Boolean, moving: Boolean, modifier: Modifier, thumbnail: suspend (QueueEntry) -> ImageBitmap?, onClick: () -> Unit) {
    val context = LocalContext.current
    Box(modifier.then(if (playing) Modifier.semantics { stateDescription = "Playing now" } else Modifier)) {
        when (item) {
            is ShelfItem.Saved -> VideoCard(item.item, Modifier.fillMaxWidth(), onClick = onClick, onHold = null)
            is ShelfItem.Phone -> VideoCard(LibraryItem(Uri.fromFile(File(item.file.path)), item.file.name, item.file.mime.takeIf { it.startsWith("video/") } ?: "video/*",
                item.file.size, item.file.modified, ""), Modifier.fillMaxWidth(), onClick = onClick, onHold = null)
            is ShelfItem.Remote -> {
                val cloud = remember(item.account) { Cloud.of(context, item.account) }
                CloudVideoCard(cloud, item.node, item.space, Modifier.fillMaxWidth(), selected = null, onClick = onClick, onHold = null)
            }
            is ShelfItem.Queued -> {
                val thumb by produceState<ImageBitmap?>(null, item.address) { value = runCatching { thumbnail(QueueEntry(item.address, item.name)) }.getOrNull() }
                VideoTile(item.name.substringBeforeLast('.'), note = "", thumb = thumb, modifier = Modifier.fillMaxWidth(), onClick = onClick, onHold = null)
            }
        }
        // The playing one: its picture ringed in the theme's colour, with the moving bars and "Playing" in its corner
        // (the picture stays seen, and a card without one keeps its mark clear).
        if (playing) {
            val shape = RoundedCornerShape(QeftoRadius.media)
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(16f / 9).border(2.dp, brightAccent(), shape), contentAlignment = Alignment.BottomStart) {
                Row(Modifier.padding(QeftoSpace.s).background(Color.Black.copy(alpha = 0.66f), RoundedCornerShape(QeftoRadius.chip))
                    .padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                    NowPlayingBars(moving, Modifier.size(14.dp), color = Color.White)
                    QeftoText("Playing", style = Qefto.type.label, color = Color.White)
                }
            }
        }
    }
}

/** Part 3: the page's system bars: light marks on the black over the picture at the top, the theme's at the bottom. */
@Composable
internal fun PageSystemBars() {
    val dark = Qefto.palette.dark
    val activity = LocalContext.current as? androidx.activity.ComponentActivity ?: return
    LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        activity.enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(clear),
            if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear))
    }
}
