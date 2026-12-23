package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.qeftoClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassSelect
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.PairOrOne
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoFx
import dev.nostafobic.qefto.design.rememberQeftoFx
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoPage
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
    val configuration = remember { BringIntoViewRequester() }
    val fx = rememberQeftoFx()
    var tabName by rememberSaveable { mutableStateOf(MediaTab.VIDEO.name) }
    val tab = MediaTab.valueOf(tabName)
    // Analysis lives in a ViewModel: switching tabs neither cancels it nor forgets its result.
    val model: DownloadModel = viewModel()
    var info by model::info
    var list by model::list
    var picked by model::picked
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
                    val next = withContext(Dispatchers.IO) { MediaEngine.analyzePlaylist(context, url) }
                    list = next; picked = next.entries.map { it.url }.toSet(); presets(false)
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

    fun queue(plans: List<DownloadPlan>) {
        val store = GrabStore.get(context)
        val jobs = plans.map { p -> store.enqueue(p).also { job ->
            if (p.scheduled) store.update(job.id) { it.copy(status = DownloadScheduler.waitingText(p)) }
        } }
        try {
            if (plans.any { !it.scheduled }) { DownloadService.start(context); requestNotifications() }
            DownloadScheduler.schedule(context)
            if (plans.all { it.scheduled }) toast.show("${plans.size} scheduled · ${DownloadScheduler.waitingText(plans.first())}")
            onQueue()
        } catch (e: Exception) {
            jobs.forEach { job -> store.update(job.id) { it.copy(state = JobState.FAILED, status = userError(e)) } }
            error = userError(e); fx.failure()
        }
    }

    QeftoPage {
        LargeTitle("Download", intro = PageIntro("download", "Paste a link, choose the quality and Qefto saves it on this phone."))
        GlassPanel(Modifier.qeftoFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.card))) {
            GlassSegmented(MediaTab.entries.map { it to it.label }, tab, { tabName = it.name; info = null; list = null },
                Modifier.fillMaxWidth(), enabled = !inspecting)
            GlassField(
                value = link, onValueChange = onLink, enabled = !inspecting,
                label = if (tab == MediaTab.PLAYLIST) "Playlist or channel link" else "Media link", placeholder = tab.example, leading = R.drawable.ic_link,
                trailing = {
                    dev.nostafobic.qefto.design.PlainIconButton(
                        if (link.isEmpty()) R.drawable.ic_paste else R.drawable.ic_close,
                        if (link.isEmpty()) "Paste link" else "Clear link",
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
            NoteUnder(error) {
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    GlassButton(if (inspecting) "Analyzing…" else "Analyze", ::inspect, icon = R.drawable.ic_link, kind = ButtonKind.Primary,
                        enabled = normalized != null && validation == null && !inspecting)
                    Note(
                        if (link.isBlank()) (if (tab == MediaTab.PLAYLIST) "YouTube playlists and channels, and other sites' lists" else "YouTube, Instagram, Facebook and more")
                        else validation ?: if (normalized == null) "Enter a valid link." else "Ready to analyze",
                        if (link.isNotBlank() && (normalized == null || validation != null)) QeftoColors.Caution else QeftoColors.Muted,
                        Modifier.weight(1f),
                    )
                }
                if (validation != null && tab != MediaTab.PLAYLIST && normalized != null && Playlists.looksLikeList(normalized))
                    GlassButton("Open in Playlist tab", { tabName = MediaTab.PLAYLIST.name }, icon = dev.nostafobic.qefto.R.drawable.ic_queue, kind = ButtonKind.Link)
            }
        }

        val media = info?.takeIf { it.url == normalized }
        if (media != null) {
            LaunchedEffect(media.url) { configuration.bringIntoView(); fx.confirm() }
            GlassPanel(Modifier.bringIntoViewRequester(configuration)) {
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(96.dp, 60.dp).clip(RoundedCornerShape(14.dp)).glass(RoundedCornerShape(14.dp), GlassStyle.Tinted),
                        contentAlignment = Alignment.Center) {
                        QeftoIcon(R.drawable.ic_video, null, tint = QeftoColors.Muted)
                        if (media.thumbnail.startsWith("http")) AsyncImage(media.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        QeftoText(media.title, style = Qefto.type.headline, maxLines = 3)
                        Note(listOf(media.creator, media.duration.takeIf { it > 0 }?.let(::durationText).orEmpty())
                            .filter { it.isNotBlank() }.joinToString(" · "))
                    }
                }
                if (media.hasVideo && tab != MediaTab.AUDIO) GlassSegmented(listOf(false to "Video", true to "Audio only"), audio,
                    { presets(it) }, Modifier.fillMaxWidth())
                QualityRow(audio, format, { format = it }, height, { height = it }, bitrate, { bitrate = it }, media.heights)
                if (media.languages.size > 1) GlassSelect("Audio language", language,
                    listOf("" to "Original") + media.languages.map { it to languageLabel(it) }, { language = it })
                if (media.captions.isNotEmpty()) {
                    SectionTitle("Subtitles", if (audio) "Save them as files alongside, or switch to Video to embed." else "Embedded into the video. Up to 12.")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                        media.captions.forEach { track ->
                            val selected = track.key in selectedCaptions
                            GlassChoiceChip(track.name + if (track.generated) " · Auto" else "", selected, {
                                selectedCaptions = if (selected) selectedCaptions - track.key else selectedCaptions + track.key
                            }, enabled = selected || selectedCaptions.size < 12)
                        }
                    }
                    if (selectedCaptions.isNotEmpty()) GlassButton(if (savingSubs) "Saving subtitles…" else "Save subtitles only", {
                        savingSubs = true
                        model.viewModelScope.launch {
                            runCatching { withContext(Dispatchers.IO) { MediaEngine.saveSubtitles(context, media, selectedCaptions, prefs.destination) } }
                                .onSuccess { toast.show("Saved ${it.size} subtitle ${if (it.size == 1) "file" else "files"} in Subtitles") }
                                .onFailure { toast.show(userError(it), error = true) }
                            savingSubs = false
                        }
                    }, icon = R.drawable.ic_subtitles, enabled = !savingSubs)
                }
                GlassDivider()
                WhenRow(whenName, { whenName = it }, wifiOnly, { wifiOnly = it }, customAt, { customAt = it })
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    GlassButton(if (whenName == DownloadScheduler.When.Now.name && !wifiOnly) "Queue download" else "Schedule",
                        { queue(listOf(plan(media.url, media.title, media.thumbnail, selectedCaptions.toList()))) },
                        icon = R.drawable.ic_download, kind = ButtonKind.Primary)
                    Note("Saves to ${prefs.destination.forMedia(audio).display}", modifier = Modifier.weight(1f))
                }
            }
        }

        val playlist = list
        if (playlist != null) {
            LaunchedEffect(playlist.url) { configuration.bringIntoView(); fx.confirm() }
            GlassPanel(Modifier.bringIntoViewRequester(configuration)) {
                SectionTitle(playlist.title, listOf(playlist.owner, "${playlist.entries.size} items" +
                    if (playlist.truncated) " (first ${Playlists.LIMIT})" else "").filter { it.isNotBlank() }.joinToString(" · "))
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    GlassButton("Select all", { picked = playlist.entries.map { it.url }.toSet() }, icon = dev.nostafobic.qefto.R.drawable.ic_check, kind = ButtonKind.Chip)
                    GlassButton("None", { picked = emptySet() }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Chip)
                    Box(Modifier.weight(1f))
                    QeftoText("${picked.size} chosen", style = Qefto.type.caption, color = QeftoColors.Muted)
                }
                playlist.entries.forEach { entry ->
                    val on = entry.url in picked
                    Row(
                        // rc6 (owner's item 10): the row ticks like every other tappable surface (N-350: it tints, no squish).
                        Modifier.fillMaxWidth().qeftoClickable(role = Role.Checkbox,
                            shape = RoundedCornerShape(10.dp)) { picked = if (on) picked - entry.url else picked + entry.url }
                            .padding(vertical = QeftoSpace.xs),
                        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(72.dp, 44.dp).clip(RoundedCornerShape(10.dp)).glass(RoundedCornerShape(10.dp), GlassStyle.Tinted),
                            contentAlignment = Alignment.Center) {
                            if (entry.thumbnail.startsWith("http")) AsyncImage(entry.thumbnail, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Column(Modifier.weight(1f)) {
                            QeftoText(entry.title, style = Qefto.type.callout, maxLines = 2, color = if (on) QeftoColors.White else QeftoColors.Faint)
                            if (entry.durationSec > 0) Note(durationText(entry.durationSec))
                        }
                        GlassChoiceChip(if (on) "✓" else "+", on, { picked = if (on) picked - entry.url else picked + entry.url })
                    }
                }
            }
            GlassPanel {
                GlassSegmented(listOf(false to "Video", true to "Audio"), audio, { presets(it) }, Modifier.fillMaxWidth())
                QualityRow(audio, format, { format = it }, height, { height = it }, bitrate, { bitrate = it }, emptyList())
                WhenRow(whenName, { whenName = it }, wifiOnly, { wifiOnly = it }, customAt, { customAt = it })
                GlassButton("Queue ${picked.size} ${if (picked.size == 1) "item" else "items"}", {
                    queue(playlist.entries.filter { it.url in picked }.map { plan(it.url, it.title, it.thumbnail, emptyList()) })
                }, Modifier.fillMaxWidth(), icon = R.drawable.ic_download, kind = ButtonKind.Primary, enabled = picked.isNotEmpty())
                Note("Downloads run one at a time. Saves to ${prefs.destination.forMedia(audio).display}")
            }
        }
    }
}

/** What the Download screen has analyzed; kept for the life of the activity. */
internal class DownloadModel : ViewModel() {
    var info by mutableStateOf<MediaDetails?>(null)
    var list by mutableStateOf<PlaylistDetails?>(null)
    var picked by mutableStateOf(emptySet<String>())
    var inspecting by mutableStateOf(false)
    var error by mutableStateOf("")
    var selectedCaptions by mutableStateOf(emptySet<String>())
    var savingSubs by mutableStateOf(false)
}

@Composable
private fun QualityRow(audio: Boolean, format: String, onFormat: (String) -> Unit, height: Int, onHeight: (Int) -> Unit,
    bitrate: String, onBitrate: (String) -> Unit, heights: List<Int>) {
    if (audio) {
        // 373: a format without a bitrate takes the whole row, and Bitrate gives way to it instead of vanishing.
        val lossy = format in lossyAudio
        PairOrOne(lossy, { GlassSelect("Format", format, audioFormats.map { it to it.uppercase() }, onFormat) }) {
            GlassSelect("Bitrate", bitrate, bitrates.map { it to if (it.isBlank()) "Best" else "$it kbps" }, onBitrate, enabled = lossy)
        }
    } else Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        GlassSelect("Format", format, listOf("mp4" to "MP4", "mkv" to "MKV"), onFormat, Modifier.weight(1f))
        val options = (if (heights.isEmpty()) dev.nostafobic.qefto.heights.filter { it > 0 }
            else heights + listOfNotNull(height.takeIf { it > 0 })).distinct().sortedDescending()
        GlassSelect("Resolution", height.toString(), listOf("0" to "Best") + options.map { it.toString() to "${it}p" },
            { onHeight(it.toInt()) }, Modifier.weight(1f))
    }
}

/** "Now / later" and "Wi-Fi only" for downloads. */
@Composable
private fun WhenRow(whenName: String, onWhen: (String) -> Unit, wifiOnly: Boolean, onWifi: (Boolean) -> Unit, customAt: Long = 0, onCustom: (Long) -> Unit = {}) {
    // beta97: Pick a time… opens the clock (PickTimeDialog); the time set shows in its place.
    var picking by remember { mutableStateOf(false) }
    val custom = DownloadScheduler.When.Custom
    GlassSelect("When", whenName, DownloadScheduler.When.entries.map {
        it.name to if (it == custom && customAt > System.currentTimeMillis()) DownloadScheduler.customLabel(customAt) else it.label
    }, { if (it == custom.name) picking = true else onWhen(it) })
    ToggleRow("Wi-Fi only", "Wait for an unmetered Wi-Fi connection.", wifiOnly, onWifi)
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
    dev.nostafobic.qefto.design.GlassDialog(onDismiss, "Download at", actions = {
        GlassButton("Cancel", onDismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Set", { onDone(at) }, kind = ButtonKind.Primary, enabled = ok)
    }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            days.forEach { d -> dev.nostafobic.qefto.design.GlassChoiceChip(DownloadScheduler.dayName(d, now), day == d, { day = d }) }
        }
        QeftoText(DownloadScheduler.customLabel(at, now), style = Qefto.type.title)
        // 373: the two lines are as tall as each other, or the pop-up glides by the difference.
        ViewSwitch(if (ok) "" else if (at <= now) "That time has passed. Pick a later one." else "Pick a time in the next 72 hours.", label = "Time") { wrong ->
            if (wrong.isEmpty()) Note(DownloadScheduler.fromNow(at, now)) else dev.nostafobic.qefto.design.WarningNote(wrong)
        }
        GlassSegmented(listOf(false to "AM", true to "PM"), pm, { pm = it }, Modifier.fillMaxWidth())
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            dev.nostafobic.qefto.design.ClockDial(minutes, { minutes = it }, Modifier.fillMaxWidth(0.82f), label = "Download time")
        }
    }
}

private fun languageLabel(code: String) = java.util.Locale.forLanguageTag(code).displayName.ifBlank { code }

private fun tabError(link: String, tab: MediaTab): String? {
    val uri = URI(link)
    val host = uri.host.lowercase().removePrefix("www.").removePrefix("m.").removePrefix("music.")
    val path = uri.path.orEmpty()
    if (tab == MediaTab.PLAYLIST) return null
    if (Playlists.looksLikeList(link)) return "This is a playlist or channel. Use the Playlist tab."
    if (tab == MediaTab.SHORTS && !(host == "youtube.com" && path.startsWith("/shorts/"))) return "Use a YouTube Shorts link or select Video."
    if (tab == MediaTab.REELS && host !in listOf("instagram.com", "facebook.com", "fb.watch", "fb.com")) return "Use an Instagram or Facebook reel link."
    return null
}
