package dev.nostafobic.qefto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassSelect
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.MinTouch
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteFold
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.PairOrOne
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.TickRow
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.languageName
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.qeftoFx
import dev.nostafobic.qefto.design.rememberQeftoFx
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.LocalShellBars
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import dev.nostafobic.qefto.ui.shell.ShellBarPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadScreen(link: String, onLink: (String) -> Unit, prefs: Preferences, requestNotifications: () -> Unit, onQueue: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val page = rememberLazyListState()
    val fx = rememberQeftoFx()
    var tabName by rememberSaveable { mutableStateOf(MediaTab.VIDEO.name) }
    val tab = MediaTab.valueOf(tabName)
    // Analysis lives in a ViewModel: switching tabs neither cancels it nor forgets its result.
    val model: DownloadModel = viewModel()
    var info by model::info
    var list by model::list
    var picked by model::picked
    var more by model::more
    var inspecting by model::inspecting
    var error by model::error
    var audio by rememberSaveable { mutableStateOf(false) }
    var format by rememberSaveable { mutableStateOf("mp4") }
    var height by rememberSaveable { mutableIntStateOf(0) }
    var bitrate by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf("") }
    var whenName by rememberSaveable { mutableStateOf(DownloadScheduler.When.Now.name) }
    var customAt by rememberSaveable { mutableStateOf(0L) }
    var wifiOnly by rememberSaveable { mutableStateOf(false) }
    var selectedCaptions by model::selectedCaptions
    var savingSubs by model::savingSubs
    var choosing by model::choosing
    val normalized = normalizedLink(link)
    val validation = normalized?.let { tabError(it, tab) }

    // beta36: the engine gets ready while this screen is open, so Analyze doesn't wait for it to start.
    LaunchedEffect(Unit) { MediaEngine.warmUp(context) }
    LaunchedEffect(link, tab) {
        if (info?.url != normalized) info = null
        if (list?.url?.let { Playlists.normalize(normalized ?: "") != it } != false) list = null
        error = ""
    }

    fun presets(forAudio: Boolean) {
        audio = forAudio
        format = if (forAudio) prefs.audioFormat else prefs.videoFormat
        height = prefs.videoHeight; bitrate = prefs.audioBitrate; language = ""
    }

    fun inspect() {
        val url = normalized ?: return
        if (validation != null || inspecting) return
        error = ""; inspecting = true; info = null; list = null
        fx.start()
        model.viewModelScope.launch {
            try {
                if (tab == MediaTab.PLAYLIST) {
                    presets(false)
                    model.read(context.applicationContext, url)
                } else {
                    val next = withContext(Dispatchers.IO) { MediaEngine.analyze(context, url) }
                    info = next; presets(tab == MediaTab.AUDIO || !next.hasVideo); selectedCaptions = emptySet()
                }
            } catch (e: Exception) {
                error = userError(e); fx.failure()
            } finally { inspecting = false }
        }
    }

    fun plan(url: String, title: String, image: String, captions: List<String>): DownloadPlan {
        val start = DownloadScheduler.startTime(DownloadScheduler.When.valueOf(whenName), custom = customAt)
        return DownloadPlan(url, title, image, audio, format, height, bitrate, language, if (audio) emptyList() else captions,
            prefs.destination.forMedia(audio), notBefore = start, wifiOnly = wifiOnly)
    }

    fun queue(plans: List<DownloadPlan>): Boolean {
        val store = GrabStore.get(context)
        val jobs = store.enqueue(plans) { p -> if (p.scheduled) DownloadScheduler.waitingText(p) else null }
        try {
            if (plans.any { !it.scheduled }) { DownloadService.start(context); requestNotifications() }
            DownloadScheduler.schedule(context)
            if (plans.all { it.scheduled }) toast.show(tr("{} scheduled · {}", plans.size, DownloadScheduler.waitingShown(plans.first())))
            onQueue()
            return true
        } catch (e: Exception) {
            jobs.forEach { job -> store.update(job.id) { it.copy(state = JobState.FAILED, status = userError(e)) } }
            error = userError(e); fx.failure()
            // A list's bar is there however far down the page is; the error stands at its top.
            if (list != null) toast.show(told(userError(e)), error = true)
            return false
        }
    }

    /** 375: the next of a list that goes on, at its end. */
    fun readOn() {
        if (inspecting) return
        inspecting = true
        model.viewModelScope.launch { try { model.readOn(context.applicationContext) } finally { inspecting = false } }
    }

    // 375 (the owner's pick: Queue "in a bar in the tab bar's place … always in reach, like Share's Send bar"): while
    // anything in a list is chosen. Its words open what the list's last card held.
    val queueList by rememberUpdatedState({
        val chosen = list?.entries.orEmpty().filter { it.url in picked }
        if (chosen.isNotEmpty() && queue(chosen.map { plan(it.url, it.title, it.thumbnail, emptyList()) })) model.queued()
    })
    val bars = LocalShellBars.current
    val barred = list != null && picked.isNotEmpty()
    DisposableEffect(barred) {
        if (barred) bars.bottom = {
            QueueBar(picked.size, inspecting, listChoice(audio, format, height, bitrate, DownloadScheduler.When.valueOf(whenName), customAt, wifiOnly),
                clear = model::pickNone, options = { choosing = true }, queue = { queueList() })
        }
        val leave = bars.leaving(barred)
        onDispose { leave() }
    }
    if (choosing) GlassDialog({ choosing = false }, tr("Format and quality"), actions = { GlassButton(tr("Done"), { choosing = false }, kind = ButtonKind.Primary) }) {
        GlassSegmented(listOf(false to tr("Video"), true to tr("Audio")), audio, { presets(it) }, Modifier.fillMaxWidth())
        QualityRow(audio, format, { format = it }, height, { height = it }, bitrate, { bitrate = it }, emptyList())
        WhenRow(whenName, { whenName = it }, wifiOnly, { wifiOnly = it }, customAt, { customAt = it })
        Note(tr("Downloads run one at a time. Saves to {}", prefs.destination.forMedia(audio).display))
    }

    // What was found comes up under the top bar once, as it arrives; coming back to the page leaves it where it was.
    val found = info?.takeIf { it.url == normalized }?.url ?: list?.url
    LaunchedEffect(found) {
        if (found == null || found == model.arrived) return@LaunchedEffect
        model.arrived = found
        fx.confirm()
        page.animateScrollToItem(FOUND_ITEM)
    }

    // 374 (the owner: "it can't handle all 300 videos from a channel at once"): a list that makes only the rows on screen.
    // It was one column: 300 rows, their glass and their pictures were made, measured and drawn every time, and each tick
    // rebuilt them all.
    QeftoLazyPage(state = page) {
        item(key = "title") { LargeTitle(tr("Download"), intro = PageIntro("download", tr("Paste a link, choose the quality and Qefto saves it on this phone."))) }
        item(key = "link") { GlassPanel(Modifier.qeftoFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.card))) {
            GlassSegmented(MediaTab.entries.map { it to it.label }, tab, { tabName = it.name; info = null; list = null },
                Modifier.fillMaxWidth(), enabled = !inspecting)
            GlassField(
                value = link, onValueChange = onLink, enabled = !inspecting,
                label = if (tab == MediaTab.PLAYLIST) tr("Playlist or channel link") else tr("Media link"), placeholder = tab.example, leading = R.drawable.ic_link,
                trailing = {
                    dev.nostafobic.qefto.design.PlainIconButton(
                        if (link.isEmpty()) R.drawable.ic_paste else R.drawable.ic_close,
                        if (link.isEmpty()) tr("Paste link") else tr("Clear link"),
                        onClick = {
                            if (link.isNotEmpty()) onLink("") else scope.launch {
                                val text = clipboard.getClipEntry()?.clipData?.getItemAt(0)?.coerceToText(context)?.toString()
                                if (!text.isNullOrBlank()) onLink(text)
                            }
                        },
                        enabled = !inspecting,
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { inspect() }),
            )
            NoteUnder(told(error)) {
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    GlassButton(if (inspecting) tr("Analyzing…") else tr("Analyze"), ::inspect, icon = R.drawable.ic_link, kind = ButtonKind.Primary,
                        enabled = normalized != null && validation == null && !inspecting)
                    Note(
                        if (link.isBlank()) (if (tab == MediaTab.PLAYLIST) tr("YouTube playlists and channels, and other sites' lists") else tr("YouTube, Instagram, Facebook and more"))
                        else validation ?: if (normalized == null) tr("Enter a valid link.") else tr("Ready to analyze"),
                        if (link.isNotBlank() && (normalized == null || validation != null)) QeftoColors.Caution else QeftoColors.Muted,
                        Modifier.weight(1f),
                    )
                }
                if (validation != null && tab != MediaTab.PLAYLIST && normalized != null && Playlists.looksLikeList(normalized))
                    GlassButton(tr("Open in Playlist tab"), { tabName = MediaTab.PLAYLIST.name }, icon = dev.nostafobic.qefto.R.drawable.ic_queue, kind = ButtonKind.Link)
            }
        } }

        val media = info?.takeIf { it.url == normalized }
        // 376: what was found fades in where it stands; the card was there in one frame.
        if (media != null) item(key = "media") {
            GlassPanel(Modifier.animateItem(placementSpec = null)) {
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(96.dp, 60.dp).clip(RoundedCornerShape(14.dp)).glass(RoundedCornerShape(14.dp), GlassStyle.Tinted),
                        contentAlignment = Alignment.Center) {
                        QeftoIcon(R.drawable.ic_video, null, tint = QeftoColors.Muted)
                        if (media.thumbnail.startsWith("http")) AsyncImage(media.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        QeftoText(media.title, style = Qefto.type.headline, maxLines = 3)
                        Note(listOf(media.creator, media.duration.takeIf { it > 0 }?.let { num(durationText(it)) }.orEmpty())
                            .filter { it.isNotBlank() }.joinToString(" · "))
                    }
                }
                if (media.hasVideo && tab != MediaTab.AUDIO) GlassSegmented(listOf(false to tr("Video"), true to tr("Audio only")), audio,
                    { presets(it) }, Modifier.fillMaxWidth())
                QualityRow(audio, format, { format = it }, height, { height = it }, bitrate, { bitrate = it }, media.heights)
                if (media.languages.size > 1) GlassSelect(tr("Audio language"), language,
                    listOf("" to tr("Original")) + media.languages.map { it to languageName(it) }, { language = it })
                if (media.captions.isNotEmpty()) {
                    SectionTitle(tr("Subtitles"), if (audio) tr("Save them as files alongside, or switch to Video to embed.") else tr("Embedded into the video. Up to 12."))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                        media.captions.forEach { track ->
                            val selected = track.key in selectedCaptions
                            GlassChoiceChip(languageName(track.code.removeSuffix("-orig"), track.name).let { if (track.generated) tr("{} · Auto", it) else it }, selected, {
                                selectedCaptions = if (selected) selectedCaptions - track.key else selectedCaptions + track.key
                            }, enabled = selected || selectedCaptions.size < 12)
                        }
                    }
                    if (selectedCaptions.isNotEmpty()) GlassButton(if (savingSubs) tr("Saving subtitles…") else tr("Save subtitles only"), {
                        savingSubs = true
                        model.viewModelScope.launch {
                            runCatching { withContext(Dispatchers.IO) { MediaEngine.saveSubtitles(context, media, selectedCaptions, prefs.destination) } }
                                .onSuccess { toast.show(if (it.size == 1) tr("Saved 1 subtitle file in Subtitles") else tr("Saved {} subtitle files in Subtitles", it.size)) }
                                .onFailure { toast.show(told(userError(it)), error = true) }
                            savingSubs = false
                        }
                    }, icon = R.drawable.ic_subtitles, enabled = !savingSubs)
                }
                GlassDivider()
                WhenRow(whenName, { whenName = it }, wifiOnly, { wifiOnly = it }, customAt, { customAt = it })
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    GlassButton(if (whenName == DownloadScheduler.When.Now.name && !wifiOnly) tr("Queue download") else tr("Schedule"),
                        { queue(listOf(plan(media.url, media.title, media.thumbnail, selectedCaptions.toList()))) },
                        icon = R.drawable.ic_download, kind = ButtonKind.Primary)
                    Note(tr("Saves to {}", prefs.destination.forMedia(audio).display), modifier = Modifier.weight(1f))
                }
            }
        }

        val playlist = list
        if (playlist != null) {
            item(key = "found") {
                Box(Modifier.animateItem(placementSpec = null)) { ListHead(playlist, picked.size, inspecting, all = { model.pickAll(playlist) }, none = { model.pickNone() }, stop = model::stop) }
            }
            cardItems(playlist.entries.take(more), key = { it.url }) { entry ->
                val on = entry.url in picked
                PlaylistRow(entry, on) { picked = if (on) picked - entry.url else picked + entry.url }
            }
            if (playlist.entries.size > more) item(key = "more") {
                ShowMore(playlist.entries.size, more, remember(playlist, picked, more) { playlist.entries.drop(more).count { it.url in picked } }) { more += Playlists.STEP }
            }
            if (model.adding || (playlist.next > 0 && !inspecting)) item(key = "next") {
                ReadOn(model.adding, playlist.entries.size - model.before, model.stuck, ::readOn, model::stop)
            }
        }
    }
}

/** Where what was found stands in the page: after the title and the link. */
private const val FOUND_ITEM = 2

/** A playlist's or channel's name, how much of it is here, and ticking all or none. While it's still being read it says so and can be stopped. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListHead(list: PlaylistDetails, picked: Int, reading: Boolean, all: () -> Unit, none: () -> Unit, stop: () -> Unit) = GlassPanel {
    val count = list.entries.size
    val size = when {
        reading -> tr("{} so far…", count)
        list.stopped -> tr("{} items (stopped early)", count)
        list.truncated -> tr("first {} items", count)
        count == 1 -> tr("1 item")
        else -> tr("{} items", count)
    }
    SectionTitle(list.title, listOf(list.owner, size).filter { it.isNotBlank() }.joinToString(" · "))
    NoteFold(told(list.trouble), dev.nostafobic.qefto.design.StatusTone.Warning, gap = 0.dp)
    Unfold(reading, above = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs), itemVerticalAlignment = Alignment.CenterVertically) {
            GlassButton(tr("Select all"), all, icon = R.drawable.ic_check, kind = ButtonKind.Chip)
            GlassButton(tr("None"), none, icon = R.drawable.ic_close, kind = ButtonKind.Chip)
            QeftoText(tr("{} chosen", picked), Modifier.weight(1f), style = Qefto.type.caption, color = QeftoColors.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            GlassProgress(null, Modifier.weight(1f))
            GlassButton(tr("Stop here"), stop, kind = ButtonKind.Quiet)
        }
    }
}

/** One video of a list: ticked anywhere on it, with the round tick of Qefto's other lists (374; it was a "✓" typed in a chip). */
@Composable
internal fun PlaylistRow(entry: PlaylistEntry, on: Boolean, toggle: () -> Unit) = Box(Modifier.cardRow(LocalCardSpot.current, from = PLAYLIST_WORDS).padding(horizontal = QeftoSpace.xs)) {
    TickRow(entry.title, if (entry.durationSec > 0) num(durationText(entry.durationSec)) else "", ToggleableState(on), toggle, quiet = true) {
        Box(Modifier.size(72.dp, 44.dp).clip(RoundedCornerShape(10.dp)).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
            if (entry.preview.startsWith("http")) AsyncImage(entry.preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

/** Where a [PlaylistRow]'s words start: after its picture. */
private val PLAYLIST_WORDS = QeftoSpace.xs + QeftoSpace.s + 72.dp + QeftoSpace.m

/** The way to the next rows, and how many of those not shown are ticked ([hidden]): they're queued too. */
@Composable
internal fun ShowMore(all: Int, shown: Int, hidden: Int, more: () -> Unit) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
    val next = minOf(Playlists.STEP, all - shown)
    GlassButton(tr("Show {} more", next), more, Modifier.fillMaxWidth())
    val left = all - shown
    Note(when (hidden) {
        0 -> tr("Showing {} of {}", shown, all)
        left -> tr("Showing {} of {}. The other {} are chosen too.", shown, all, left)
        else -> tr("Showing {} of {}. {} of the other {} are chosen too.", shown, all, hidden, left)
    })
}

/**
 * 375 (the owner's pick: "load the next 300 at the end … the page can take it now"): the way on from the end of what's
 * been read. While it reads ([reading]) it says so, how many are [here], and can be stopped, as the list's head does.
 */
@Composable
internal fun ReadOn(reading: Boolean, here: Int, trouble: String, next: () -> Unit, stop: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    ViewSwitch(reading, label = "Next items") { going ->
        if (going) Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
            Row(Modifier.heightIn(min = MinTouch), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                GlassProgress(null, Modifier.weight(1f))
                GlassButton(tr("Stop here"), stop, kind = ButtonKind.Quiet)
            }
            Note(if (here > 0) tr("{} more so far…", here) else tr("Reading the next {}…", Playlists.LIMIT))
        } else GlassButton(tr("Load the next {}", Playlists.LIMIT), next, Modifier.fillMaxWidth())
    }
    NoteFold(told(trouble), dev.nostafobic.qefto.design.StatusTone.Warning)
}

/** What a list is saved as, for its bar: "MP4, best quality", then when, if not now, and Wi-Fi only. */
internal fun listChoice(audio: Boolean, format: String, height: Int, bitrate: String, whenTo: DownloadScheduler.When, customAt: Long, wifiOnly: Boolean): String {
    val quality = when {
        !audio -> if (height > 0) num("${height}p") else tr("best quality")
        format !in lossyAudio -> ""
        else -> if (bitrate.isBlank()) tr("best quality") else num(tr("{} kbps", bitrate))
    }
    val start = when (whenTo) {
        DownloadScheduler.When.Now -> ""
        DownloadScheduler.When.Custom -> DownloadScheduler.customLabel(customAt)
        else -> whenTo.label
    }
    return listOf(listOf(format.uppercase(), quality).filter { it.isNotEmpty() }.joinToString(", "), start, if (wifiOnly) tr("Wi-Fi only") else "")
        .filter { it.isNotEmpty() }.joinToString(" · ")
}

/**
 * 375: a list's bar in the tab bar's place: how many are chosen over [what] they're saved as, which opens the choices, and
 * Queue. Not before the list is read ([reading]): it would queue only what has come so far.
 */
@Composable
internal fun QueueBar(count: Int, reading: Boolean, what: String, clear: () -> Unit, options: () -> Unit, queue: () -> Unit) = ShellBarPill {
    GlassIconButton(R.drawable.ic_close, tr("Clear the picks"), clear)
    val shape = RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.iconButton)
    Row(Modifier.weight(1f).fillMaxHeight().qeftoClickable(label = tr("Choose format and quality"), shape = shape, onClick = options).padding(horizontal = QeftoSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f, fill = false)) {
            QeftoText(tr("{} chosen", count), style = Qefto.type.headline, maxLines = 1)
            QeftoText(if (reading) tr("Reading the list…") else what, style = Qefto.type.callout, color = QeftoColors.Muted, maxLines = 1)
        }
        QeftoIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
    }
    // 2.1.1: it takes at most half of what's left, without its icon if need be, so the count beside it is never cut.
    GlassButton(trAs("Queue", tr("Download")), queue, Modifier.layout { button, room ->
        val most = maxOf(room.maxWidth * 13 / 25, button.minIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity)).coerceAtMost(room.maxWidth)
        val placed = button.measure(room.copy(maxWidth = most))
        layout(placed.width, placed.height) { placed.place(0, 0) }
    }, icon = R.drawable.ic_download, kind = ButtonKind.Primary, enabled = !reading)
}

/** Reads a playlist or channel, as [MediaEngine.analyzePlaylist] does. */
internal typealias ListReader = (context: android.content.Context, url: String, id: String, from: Int, part: (PlaylistDetails) -> Unit) -> PlaylistDetails

/** What the Download screen has analyzed; kept for the life of the activity. */
internal class DownloadModel(private val reader: ListReader = MediaEngine::analyzePlaylist) : ViewModel() {
    var info by mutableStateOf<MediaDetails?>(null)
    var list by mutableStateOf<PlaylistDetails?>(null)
    var picked by mutableStateOf(emptySet<String>())
    /** How many of [list]'s rows the page shows. */
    var more by mutableIntStateOf(Playlists.STEP)
    /** The link whose finds were brought into view. */
    var arrived: String? = null
    /** 375: the next items of [list] are being read: it had [before] of them. [stuck]: why they didn't all come. */
    var adding by mutableStateOf(false)
    var before by mutableIntStateOf(0)
    var stuck by mutableStateOf("")
    var inspecting by mutableStateOf(false)
    var error by mutableStateOf("")
    var selectedCaptions by mutableStateOf(emptySet<String>())
    var savingSubs by mutableStateOf(false)
    /** 375: the list's bar opened its format and quality. */
    var choosing by mutableStateOf(false)

    /** Items that arrive while the list is read are ticked, until None was tapped. */
    private var ticking = true
    private var reading: String? = null

    /** Reads the list at [url], showing it as it comes. */
    suspend fun read(context: android.content.Context, url: String) {
        ticking = true; picked = emptySet(); more = Playlists.STEP; arrived = null; stuck = ""
        arrive(listing(context, url, 1, ::arrive))
    }

    /** 375: reads the next [Playlists.LIMIT] of [list] onto its end. What's there stays, whatever happens. */
    suspend fun readOn(context: android.content.Context) {
        val base = list?.takeIf { it.next > 0 } ?: return
        before = base.entries.size; stuck = ""; adding = true
        // At the end of all of them, the first of the next ones show as they come.
        if (more >= before) more = before + Playlists.STEP
        try {
            val part = listing(context, base.url, base.next) { arrive(base.followedBy(it)) }
            arrive(base.followedBy(part)); stuck = part.trouble
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { stuck = userError(e) } finally { adding = false }
    }

    /** Reads a list [from] a place on; [part] gets it as it comes, on the main thread. */
    private suspend fun listing(context: android.content.Context, url: String, from: Int, part: (PlaylistDetails) -> Unit): PlaylistDetails {
        val id = "list-" + java.util.UUID.randomUUID()
        reading = id
        try {
            return withContext(Dispatchers.IO) {
                reader(context, url, id, from) { so -> viewModelScope.launch { if (reading == id) part(so) } }
            }
        } finally { reading = null }
    }

    /** [next] is the list so far, or whole: what's new in it is ticked. */
    internal fun arrive(next: PlaylistDetails) {
        val before = list?.takeIf { it.url == next.url }?.entries?.size ?: 0
        if (ticking) picked = picked + next.entries.drop(before).map { it.url }
        list = next
    }

    fun pickAll(of: PlaylistDetails) { ticking = true; picked = of.entries.mapTo(LinkedHashSet()) { it.url } }
    fun pickNone() { ticking = false; picked = emptySet() }
    /** 375: what was chosen is in the queue. The tab bar comes back, and what's read later is ticked as before. */
    fun queued() { picked = emptySet() }

    /** Ends the reading with what has come. */
    fun stop() { reading?.let(MediaEngine::stopListing) }

    override fun onCleared() = stop()
}

@Composable
private fun QualityRow(audio: Boolean, format: String, onFormat: (String) -> Unit, height: Int, onHeight: (Int) -> Unit,
    bitrate: String, onBitrate: (String) -> Unit, heights: List<Int>) {
    if (audio) {
        // 373: a format without a bitrate takes the whole row, and Bitrate gives way to it instead of vanishing.
        val lossy = format in lossyAudio
        PairOrOne(lossy, { GlassSelect(tr("Format"), format, audioFormats.map { it to it.uppercase() }, onFormat) }) {
            GlassSelect(tr("Bitrate"), bitrate, bitrates.map { it to if (it.isBlank()) tr("Best") else num(tr("{} kbps", it)) }, onBitrate, enabled = lossy)
        }
    } else Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        GlassSelect(tr("Format"), format, listOf("mp4" to "MP4", "mkv" to "MKV"), onFormat, Modifier.weight(1f))
        val options = (if (heights.isEmpty()) dev.nostafobic.qefto.heights.filter { it > 0 }
            else heights + listOfNotNull(height.takeIf { it > 0 })).distinct().sortedDescending()
        GlassSelect(tr("Resolution"), height.toString(), listOf("0" to tr("Best")) + options.map { it.toString() to num("${it}p") },
            { onHeight(it.toInt()) }, Modifier.weight(1f))
    }
}

/** "Now / later" and "Wi-Fi only" for downloads. */
@Composable
private fun WhenRow(whenName: String, onWhen: (String) -> Unit, wifiOnly: Boolean, onWifi: (Boolean) -> Unit, customAt: Long = 0, onCustom: (Long) -> Unit = {}) {
    // beta97: Pick a time… opens the clock (PickTimeDialog); the time set shows in its place.
    var picking by remember { mutableStateOf(false) }
    val custom = DownloadScheduler.When.Custom
    GlassSelect(tr("When"), whenName, DownloadScheduler.When.entries.map {
        it.name to if (it == custom && customAt > System.currentTimeMillis()) DownloadScheduler.customLabel(customAt) else it.label
    }, { if (it == custom.name) picking = true else onWhen(it) })
    ToggleRow(tr("Wi-Fi only"), tr("Wait for an unmetered Wi-Fi connection."), wifiOnly, onWifi)
    if (picking) PickTimeDialog(customAt, { at -> picking = false; onCustom(at); onWhen(custom.name) }) { picking = false }
}

/**
 * beta97 (owner: "a custom scheduler option … in between 72 hours … let them select visually, like a graphical clock";
 * chose day chips and a clock dial): the day (today and the next three, as far as 72 hours reach), AM or PM, and the
 * time on a clock face in 5-minute steps. The time reads out large with how far off it is; one past or beyond 72
 * hours can't be set.
 */
@Composable
private fun PickTimeDialog(initial: Long, onDone: (Long) -> Unit, onDismiss: () -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val start = remember {
        if (DownloadScheduler.customAllowed(initial, now)) initial
        else (now + 3_600_000).let { t -> t - t % 300_000 + 300_000 }
    }
    val cal = remember { java.util.Calendar.getInstance().apply { timeInMillis = start } }
    var day by remember { mutableIntStateOf(DownloadScheduler.dayOf(start, now)) }
    var pm by remember { mutableStateOf(cal.get(java.util.Calendar.HOUR_OF_DAY) >= 12) }
    var minutes by remember { mutableIntStateOf((cal.get(java.util.Calendar.HOUR_OF_DAY) % 12) * 60 + cal.get(java.util.Calendar.MINUTE)) }
    val at = DownloadScheduler.at(day, (if (pm) 12 else 0) + minutes / 60, minutes % 60, now)
    val ok = DownloadScheduler.customAllowed(at, now)
    val days = (0..3).filter { d -> DownloadScheduler.at(d, 0, 0, now) <= now + DownloadScheduler.CUSTOM_MAX_MS }
    dev.nostafobic.qefto.design.GlassDialog(onDismiss, tr("Download at"), actions = {
        GlassButton(tr("Cancel"), onDismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Set"), { onDone(at) }, kind = ButtonKind.Primary, enabled = ok)
    }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            days.forEach { d -> dev.nostafobic.qefto.design.GlassChoiceChip(DownloadScheduler.dayName(d, now), day == d, { day = d }) }
        }
        QeftoText(DownloadScheduler.customLabel(at, now), style = Qefto.type.title)
        // 373: the two lines are as tall as each other, or the pop-up glides by the difference.
        ViewSwitch(if (ok) "" else if (at <= now) tr("That time has passed. Pick a later one.") else tr("Pick a time in the next 72 hours."), label = "Time") { wrong ->
            if (wrong.isEmpty()) Note(DownloadScheduler.fromNow(at, now)) else dev.nostafobic.qefto.design.WarningNote(wrong)
        }
        GlassSegmented(listOf(false to "AM", true to "PM"), pm, { pm = it }, Modifier.fillMaxWidth())
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            dev.nostafobic.qefto.design.ClockDial(minutes, { minutes = it }, Modifier.fillMaxWidth(0.82f), label = tr("Download time"))
        }
    }
}

private fun tabError(link: String, tab: MediaTab): String? {
    val uri = URI(link)
    val host = uri.host.lowercase().removePrefix("www.").removePrefix("m.").removePrefix("music.")
    val path = uri.path.orEmpty()
    if (tab == MediaTab.PLAYLIST) return null
    if (Playlists.looksLikeList(link)) return tr("This is a playlist or channel. Use the Playlist tab.")
    if (tab == MediaTab.SHORTS && !(host == "youtube.com" && path.startsWith("/shorts/"))) return tr("Use a YouTube Shorts link or select Video.")
    if (tab == MediaTab.REELS && host !in listOf("instagram.com", "facebook.com", "fb.watch", "fb.com")) return tr("Use an Instagram or Facebook reel link.")
    return null
}
