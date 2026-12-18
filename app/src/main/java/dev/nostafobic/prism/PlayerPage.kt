package dev.nostafobic.prism

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.cloud.CloudStreams
import dev.nostafobic.prism.cloud.engineFor
import dev.nostafobic.prism.design.MediaProgress
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.NowPlayingBars
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.SkeletonVideoCards
import dev.nostafobic.prism.design.brightAccent
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.files.Category
import dev.nostafobic.prism.files.FileSort
import dev.nostafobic.prism.files.PhoneFile
import dev.nostafobic.prism.files.PhoneFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * 2.0.1 part 3 (the owner's item 10, N-319): YouTube's way of watching. A video opens upright with the picture pinned at
 * the top and, under it, what it is (title, length, size, where it lives), quick buttons, how far you are and when it
 * ends, its details one tap away, then other videos two to a row: its series first when it belongs to one, then the
 * rest of the side it came from (the Cloud's videos from the Cloud, the phone's from Files, a friend's broadcast from
 * the hub). Tapping one plays it here, still upright.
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

    /** A video only the play queue knows ([index] in it): a friend's broadcast, or a list PRISM can't read again. */
    data class Queued(val address: Uri, override val name: String, val index: Int) : ShelfItem() {
        override val key get() = "q$index:$address"
        override fun uri(context: Context): Uri = address
    }
}

/** Where the page's videos come from. */
internal enum class ShelfSource(val detail: String) {
    Phone("On this phone"), Cloud("In your cloud"), Safe("In the Safe"), Hub("In this broadcast"), Queue("In this list")
}

/** One run of cards: the series the video belongs to ([series]), or the side's other videos. */
@Immutable
internal data class ShelfSection(val key: String, val title: String, val detail: String, val items: List<ShelfItem>, val series: Boolean)

/** What the page lists: the sections, the playing video's own entry when the side has it, everything, and its place. */
@Immutable
internal data class Shelf(val source: ShelfSource, val sections: List<ShelfSection>, val current: ShelfItem?, val all: List<ShelfItem>,
    /** Where the playing video is, as people would say it ("Download › Movies", "Cloud › Films"). */
    val place: String = "")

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

/** The page under the video. [list] is kept by the player so going full screen and back keeps the place. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PlayerPage(view: PlayerView, clock: PlayerClock, actions: PlayerActions, shelf: Shelf?, list: LazyListState,
    openOptions: () -> Unit, openTracks: () -> Unit, onPick: (ShelfSection, ShelfItem) -> Unit,
    thumbnail: suspend (QueueEntry) -> ImageBitmap?, modifier: Modifier = Modifier) {
    val playingUri = view.queue.getOrNull(view.index)?.uri
    // A new video starts at the top of its page, as a tapped one does on YouTube.
    LaunchedEffect(playingUri) { if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) list.scrollToItem(0) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val bottom = with(density) { WindowInsets.navigationBarsIgnoringVisibility.getBottom(density).toDp() }
    LazyColumn(modifier, state = list,
        contentPadding = PaddingValues(start = PrismSpace.l, end = PrismSpace.l, top = PrismSpace.l, bottom = PrismSpace.xxl + bottom),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.l)) {
        item(key = "about", contentType = "about") { About(view, clock, shelf) }
        item(key = "buttons", contentType = "buttons") { QuickButtons(view, actions, openOptions, openTracks) }
        item(key = "progress", contentType = "progress") { ProgressCard(view, clock) }
        item(key = "details", contentType = "details") { DetailsCard(view, shelf) }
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
                    SectionTitle(section.title, section.detail, Modifier.padding(top = PrismSpace.s))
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

/** The title, the series place, length · picture · size · age, and where the video lives. */
@Composable
private fun About(view: PlayerView, clock: PlayerClock, shelf: Shelf?) {
    val context = LocalContext.current
    val series = shelf?.sections?.firstOrNull { it.series }
    val place = series?.items?.indexOf(shelf.current)?.takeIf { it >= 0 }
    // Only the length is read from the clock here (it changes once per video, not as it plays).
    val length by remember { derivedStateOf { clock.duration } }
    val (size, added) = when (val c = shelf?.current) {
        is ShelfItem.Phone -> c.file.size to c.file.modified
        is ShelfItem.Remote -> c.node.size to cloudDate(c.node)
        else -> 0L to 0L
    }
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
        if (series != null && place != null) PrismText("${place + 1} of ${series.items.size} · ${series.title}", style = Prism.type.label, color = brightAccent(), maxLines = 1)
        PrismText(view.title, Modifier.semantics { heading() }, style = Prism.type.title, maxLines = 3)
        val meta = listOfNotNull(
            length.takeIf { it > 0 }?.let(::mediaClock),
            resolutionLabel(view.details.width, view.details.height),
            size.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
            added.takeIf { it > 0 }?.let { DateUtils.getRelativeTimeSpanString(it).toString() },
        )
        Note(meta.joinToString(" · "))
        val source = shelf?.source
        if (source != null && source != ShelfSource.Queue) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
            PrismIcon(when (source) {
                ShelfSource.Phone -> R.drawable.ic_phone
                ShelfSource.Cloud -> R.drawable.ic_cloud
                ShelfSource.Safe -> R.drawable.ic_lock
                else -> R.drawable.ic_hub
            }, null, size = 16.dp, tint = PrismColors.Muted)
            Note(shelf.place.ifBlank { source.detail })
        }
    }
}

/** The player's settings people reach for while watching, one tap each; the rest stays in ⋯. */
@Composable
private fun QuickButtons(view: PlayerView, actions: PlayerActions, openOptions: () -> Unit, openTracks: () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        PlayerChip(R.drawable.ic_subtitles, if (view.textTracks.any { it.selected }) "Subtitles on" else "Subtitles", view.textTracks.any { it.selected }, openTracks)
        PlayerChip(R.drawable.ic_speed, speedText(view.speed), view.speed != 1f, openOptions)
        PlayerChip(if (view.repeat == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            if (view.repeat == Player.REPEAT_MODE_OFF) "Loop" else repeatLabel(view.repeat), view.repeat != Player.REPEAT_MODE_OFF, actions::cycleRepeat)
        PlayerChip(R.drawable.ic_moon, sleepText(view.sleep), view.sleep.endOfItem || view.sleep.until > 0, openOptions)
        PlayerChip(R.drawable.ic_pip, "Pop out", false, actions::pip)
        actions.openElsewhere?.let { PlayerChip(R.drawable.ic_share, "Open with", false, it) }
    }
}

/**
 * How far you are, how long is left and when it ends at this speed. The words change once a minute (and on a jump),
 * the bar is drawn from the clock: playing never recomposes the page.
 */
@Composable
private fun ProgressCard(view: PlayerView, clock: PlayerClock) {
    val left by remember { derivedStateOf { if (clock.duration <= 0) -1L else ((clock.duration - clock.position).coerceAtLeast(0) + 59_999) / 60_000 } }
    val started by remember { derivedStateOf { clock.position > 5_000 } }
    if (left < 0) return
    val shape = RoundedCornerShape(PrismRadius.tile)
    val ends = remember(left, view.speed) {
        val ms = left * 60_000 / view.speed.coerceAtLeast(0.25f)
        java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(System.currentTimeMillis() + ms.toLong())
    }
    Column(Modifier.fillMaxWidth().glass(shape, Prism.glass, raised = false).padding(PrismSpace.l), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrismIcon(R.drawable.ic_schedule, null, size = 18.dp, tint = PrismColors.Silver)
            Spacer(Modifier.width(PrismSpace.s))
            PrismText(when {
                left == 0L -> "Ending now"
                !started -> "${durationWords(left)} long · ends at $ends if you watch it all"
                else -> "${durationWords(left)} left · ends at $ends"
            }, Modifier.weight(1f), style = Prism.type.label, maxLines = 2)
        }
        MediaProgress({ clock.position }, { clock.duration }, Modifier.fillMaxWidth().semantics { stateDescription = "Progress" }, buffered = { clock.buffered }, color = brightAccent())
    }
}

/** "1 h 12 min", "42 min" for [minutes]. */
internal fun durationWords(minutes: Long): String = when {
    minutes >= 60 -> "${minutes / 60} h" + if (minutes % 60 > 0) " ${minutes % 60} min" else ""
    else -> "$minutes min"
}

/** The file's details, folded to one line until tapped (one deliberate step away, as the owner's standards ask). */
@Composable
private fun DetailsCard(view: PlayerView, shelf: Shelf?) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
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
    val shape = RoundedCornerShape(PrismRadius.tile)
    val turn by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.8f, stiffness = 500f), label = "Details chevron")
    Column(Modifier.fillMaxWidth().clip(shape).semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
        .prismClickable(label = if (open) "Fewer details" else "More details", shape = shape) { open = !open }
        .glass(shape, Prism.glass, raised = false).padding(PrismSpace.l).animateContentSize(spring(dampingRatio = 0.9f, stiffness = 600f)),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrismIcon(R.drawable.ic_info, null, size = 18.dp, tint = PrismColors.Silver)
            Spacer(Modifier.width(PrismSpace.s))
            Column(Modifier.weight(1f)) {
                PrismText("Details", style = Prism.type.label)
                if (!open) Note(listOf(picture, sound).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "File, picture, sound and subtitles" })
            }
            PrismIcon(R.drawable.ic_expand, null, size = 18.dp, tint = PrismColors.Muted, modifier = Modifier.graphicsLayer { rotationZ = turn })
        }
        if (open) for ((label, value) in rows) Row(Modifier.fillMaxWidth()) {
            PrismText(label, Modifier.width(88.dp), style = Prism.type.callout, color = PrismColors.Muted)
            PrismText(value, Modifier.weight(1f), style = Prism.type.callout)
        }
    }
}

/** One card on the page: the side's own card for its kind, with the playing one marked. */
@Composable
private fun ShelfCard(item: ShelfItem, playing: Boolean, moving: Boolean, modifier: Modifier, thumbnail: suspend (QueueEntry) -> ImageBitmap?, onClick: () -> Unit) {
    val context = LocalContext.current
    Box(modifier.then(if (playing) Modifier.semantics { stateDescription = "Playing now" } else Modifier)) {
        when (item) {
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
            val shape = RoundedCornerShape(PrismRadius.media)
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().aspectRatio(16f / 9).border(2.dp, brightAccent(), shape), contentAlignment = Alignment.BottomStart) {
                Row(Modifier.padding(PrismSpace.s).background(Color.Black.copy(alpha = 0.66f), RoundedCornerShape(PrismRadius.chip))
                    .padding(horizontal = PrismSpace.s, vertical = PrismSpace.xs),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                    NowPlayingBars(moving, Modifier.size(14.dp), color = Color.White)
                    PrismText("Playing", style = Prism.type.label, color = Color.White)
                }
            }
        }
    }
}

/** Part 3: the page's system bars: light marks on the black over the picture at the top, the theme's at the bottom. */
@Composable
internal fun PageSystemBars() {
    val dark = Prism.palette.dark
    val activity = LocalContext.current as? androidx.activity.ComponentActivity ?: return
    LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        activity.enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(clear),
            if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear))
    }
}
