package dev.nostafobic.prism

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChoiceChip
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassRangeSlider
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.StatusDot
import dev.nostafobic.prism.design.ToggleRow
import dev.nostafobic.prism.design.ValueSlider
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismFx
import dev.nostafobic.prism.design.rememberPrismFx
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Pages of the Tools tab. */
enum class ToolPage { Home, Edit, Extract, Compress, Audio, Tags, Subtitles, Convert, Vault }

@Composable
internal fun ToolsScreen(prefs: Preferences, store: GrabStore, page: ToolPage, onPage: (ToolPage) -> Unit,
    carrier: Uri?, onCarrierUsed: () -> Unit, onPlay: (Uri, String) -> Unit) {
    BackHandler(page != ToolPage.Home) { onPage(ToolPage.Home) }
    LaunchedEffect(carrier) { if (carrier != null) onPage(ToolPage.Vault) }
    AnimatedContent(page, transitionSpec = {
        (slideInHorizontally(tween(260)) { if (targetState != ToolPage.Home) it / 4 else -it / 4 } + fadeIn(tween(220))) togetherWith fadeOut(tween(160))
    }, label = "Tool page") { current ->
        val back = { onPage(ToolPage.Home) }
        when (current) {
            ToolPage.Home -> ToolsHome(onPage)
            ToolPage.Edit -> EditPage(back, onPlay)
            ToolPage.Extract -> ExtractPage(back, onPlay)
            ToolPage.Compress -> CompressPage(back, onPlay)
            ToolPage.Audio -> AudioPage(back, onPlay)
            ToolPage.Tags -> TagsPage(back, onPlay)
            ToolPage.Subtitles -> SubtitlesPage(back, onPlay)
            ToolPage.Convert -> ConvertPage(prefs, back)
            ToolPage.Vault -> VaultScreen(store, prefs, carrier, onCarrierUsed, onBack = back)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------------

private data class ToolEntry(val page: ToolPage, val title: String, val detail: String, val icon: Int)

private val entries = listOf(
    ToolEntry(ToolPage.Edit, "Trim & cut", "Keep or remove a part", R.drawable.ic_scissors),
    ToolEntry(ToolPage.Extract, "Extract", "Audio, a frame or a GIF", R.drawable.ic_image),
    ToolEntry(ToolPage.Compress, "Compress", "Fit a size for sharing", R.drawable.ic_compress),
    ToolEntry(ToolPage.Audio, "Audio tools", "Loudness, speed, pitch", R.drawable.ic_sliders),
    ToolEntry(ToolPage.Tags, "Tags & cover", "Title, artist, art", R.drawable.ic_tag),
    ToolEntry(ToolPage.Subtitles, "Subtitles", "Add, burn in, shift", R.drawable.ic_subtitles),
    ToolEntry(ToolPage.Convert, "Convert", "Change format", R.drawable.ic_video),
    ToolEntry(ToolPage.Vault, "Vault", "Hide files in a video", R.drawable.ic_lock),
)

@Composable
private fun ToolsHome(onPage: (ToolPage) -> Unit) {
    val state by ToolService.status.collectAsStateWithLifecycle()
    PrismPage {
        LargeTitle("Tools", "Edit, shrink, tag and protect your media. Everything runs on this phone, offline.")
        if (state.running) GlassPanel {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                StatusDot(PrismColors.Cyan)
                PrismText("${state.label} · ${state.input}", Modifier.weight(1f), style = Prism.type.callout, maxLines = 1)
                PrismText("${(state.percent * 100).toInt()}%", style = Prism.type.caption, color = PrismColors.Muted)
            }
            GlassProgress(state.percent.takeIf { it > 0f })
        }
        entries.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                pair.forEach { entry -> ToolTile(entry, Modifier.weight(1f).fillMaxHeight()) { onPage(entry.page) } }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ToolTile(entry: ToolEntry, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    Column(
        modifier.heightIn(min = 120.dp).glass(shape, Prism.glass).clickable(role = Role.Button, onClickLabel = "Open ${entry.title}", onClick = onClick)
            .padding(PrismSpace.l).semantics { contentDescription = "${entry.title}. ${entry.detail}" },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        PrismIcon(entry.icon, null, size = 24.dp, tint = PrismColors.Silver)
        Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(entry.title, style = Prism.type.headline)
            Note(entry.detail)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------------------------

/** What PRISM needs to know about a picked file before choosing a tool's options. */
internal data class QuickInfo(
    val uri: Uri, val name: String, val size: Long, val durationMs: Long, val hasVideo: Boolean, val hasAudio: Boolean,
    val width: Int = 0, val height: Int = 0, val title: String = "", val artist: String = "", val album: String = "",
    val year: String = "", val genre: String = "", val art: ImageBitmap? = null,
) {
    val probe get() = MediaProbe(hasVideo, hasAudio, durationMs, width = width, height = height)
}

internal suspend fun quickInfo(context: Context, uri: Uri): QuickInfo = withContext(Dispatchers.IO) {
    val name = GrabFiles.fileName(context, uri)
    val size = GrabFiles.size(context, uri) ?: 0L
    runCatching {
        MediaMetadataRetriever().use { r ->
            r.setDataSource(context, uri)
            fun m(key: Int) = r.extractMetadata(key).orEmpty()
            QuickInfo(uri, name, size, m(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull() ?: 0,
                m(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes", m(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes",
                m(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toIntOrNull() ?: 0,
                m(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toIntOrNull() ?: 0,
                m(MediaMetadataRetriever.METADATA_KEY_TITLE), m(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                m(MediaMetadataRetriever.METADATA_KEY_ALBUM), m(MediaMetadataRetriever.METADATA_KEY_YEAR),
                m(MediaMetadataRetriever.METADATA_KEY_GENRE),
                r.embeddedPicture?.let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() })
        }
    }.getOrElse {
        val audio = GrabFiles.mimeType(name).startsWith("audio/")
        QuickInfo(uri, name, size, 0, !audio, true)
    }
}

/** Frames spread over the clip, for the trim strip, or one frame at [atMs]. */
internal suspend fun frames(context: Context, uri: Uri, durationMs: Long, count: Int, height: Int = 90): List<ImageBitmap> =
    withContext(Dispatchers.IO) {
        runCatching {
            MediaMetadataRetriever().use { r ->
                r.setDataSource(context, uri)
                (0 until count).mapNotNull { i ->
                    val at = if (count == 1) durationMs.toDouble() else durationMs * (i + 0.5) / count
                    r.getScaledFrameAtTime((at * 1000).toLong(), if (count == 1) MediaMetadataRetriever.OPTION_CLOSEST else
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC, height * 16 / 9, height)?.asImageBitmap()
                }
            }
        }.getOrDefault(emptyList())
    }

internal fun clock(ms: Long): String {
    val tenths = (ms / 100) % 10
    return durationText(ms / 1000) + ".$tenths"
}

/** A "Choose file" button that remembers the picked file across rotation and loads its info. */
@Composable
private fun rememberPicked(types: Array<String>, onPicked: (QuickInfo) -> Unit = {}): Pair<QuickInfo?, () -> Unit> {
    val context = LocalContext.current
    var uri by rememberSaveable { mutableStateOf<String?>(null) }
    var announced by rememberSaveable { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<QuickInfo?>(null) }
    // onPicked runs once per newly picked file, not again after rotation, so edits made since are kept.
    LaunchedEffect(uri) {
        info = uri?.let { quickInfo(context, Uri.parse(it)) }?.also { if (announced != uri) { announced = uri; onPicked(it) } }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            ToolService.clear()
            uri = picked.toString()
        }
    }
    return info to { launcher.launch(types) }
}

@Composable
private fun SourceCard(info: QuickInfo?, pick: () -> Unit, what: String = "video or audio file") {
    val context = LocalContext.current
    val running by ToolService.status.collectAsStateWithLifecycle()
    GlassPanel {
        if (info == null) {
            SectionTitle("Choose ${if (what.first().lowercaseChar() in "aeiou") "an" else "a"} $what")
            GlassButton("Choose file", pick, icon = R.drawable.ic_folder, kind = ButtonKind.Primary, enabled = !running.running)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                PrismIcon(if (info.hasVideo) R.drawable.ic_video else R.drawable.ic_music, null, size = 22.dp, tint = PrismColors.Silver)
                Column(Modifier.weight(1f)) {
                    PrismText(info.name, style = Prism.type.headline, maxLines = 2)
                    Note(listOfNotNull(
                        info.durationMs.takeIf { it > 0 }?.let { durationText(it / 1000) },
                        if (info.width > 0) "${info.width}×${info.height}" else null,
                        Formatter.formatFileSize(context, info.size),
                    ).joinToString(" · "))
                }
                GlassButton("Change", pick, kind = ButtonKind.Quiet, enabled = !running.running)
            }
        }
    }
}

/** Run button, live progress and the result with Open / Share / Play. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunPanel(label: String, enabled: Boolean, onPlay: (Uri, String) -> Unit, run: () -> Unit) {
    val context = LocalContext.current
    val state by ToolService.status.collectAsStateWithLifecycle()
    val fx = rememberPrismFx()
    LaunchedEffect(state.result) {
        if (state.result == ConvertResult.Done) fx.success()
        if (state.result == ConvertResult.Failed) fx.failure()
    }
    GlassPanel(Modifier.prismFx(fx)) {
        if (state.running) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrismText("${state.label}…", Modifier.weight(1f), style = Prism.type.headline)
                PrismText("${(state.percent * 100).toInt()}%", style = Prism.type.caption, color = PrismColors.Muted)
            }
            GlassProgress(state.percent.takeIf { it > 0f })
            GlassButton("Cancel", { ToolService.cancel(context) }, kind = ButtonKind.Danger)
        } else {
            GlassButton(label, { run(); fx.start() }, kind = ButtonKind.Primary, enabled = enabled)
            when (state.result) {
                ConvertResult.Done -> {
                    Note("Saved ${state.outputName} · ${state.message}", PrismColors.Success)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        val uri = Uri.parse(state.output)
                        if (GrabFiles.mimeType(state.outputName).let { it.startsWith("video/") || it.startsWith("audio/") })
                            GlassButton("Play", { onPlay(uri, state.outputName) }, icon = R.drawable.ic_play)
                        GlassButton("Open", { runCatching { GrabFiles.open(context, uri, state.outputName) } })
                        GlassButton("Share", { runCatching { GrabFiles.open(context, uri, state.outputName, true) } })
                    }
                }
                ConvertResult.Failed -> Note(state.message, PrismColors.Fault)
                ConvertResult.Cancelled -> Note("Cancelled.", PrismColors.Muted)
                else -> Unit
            }
        }
    }
}

private fun start(context: Context, info: QuickInfo, spec: ToolSpec, label: String, extra: Uri? = null) =
    runCatching { ToolService.start(context, info.uri, spec, label, extra) }

// ---------------------------------------------------------------------------------------------
// Trim & cut
// ---------------------------------------------------------------------------------------------

@Composable
private fun EditPage(back: () -> Unit, onPlay: (Uri, String) -> Unit) {
    val context = LocalContext.current
    var startF by rememberSaveable { mutableFloatStateOf(0f) }
    var endF by rememberSaveable { mutableFloatStateOf(1f) }
    var remove by rememberSaveable { mutableStateOf(false) }
    var exact by rememberSaveable { mutableStateOf(false) }
    var strip by remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    val (info, pick) = rememberPicked(arrayOf("video/*", "audio/*")) { startF = 0f; endF = 1f }
    LaunchedEffect(info?.uri) { strip = info?.takeIf { it.hasVideo && it.durationMs > 0 }?.let { frames(context, it.uri, it.durationMs, 8) }.orEmpty() }
    val duration = info?.durationMs ?: 0
    val startMs = (startF * duration).toLong(); val endMs = (endF * duration).toLong()
    PrismPage {
        LargeTitle("Trim & cut", "Keep the part you choose, or remove it and join the rest.", onBack = back)
        SourceCard(info, pick)
        if (info != null && duration > 0) GlassPanel {
            GlassSegmented(listOf(false to "Keep selection", true to "Remove selection"), remove, { remove = it }, Modifier.fillMaxWidth())
            GlassRangeSlider(startF, endF, { s, e -> startF = s; endF = e }, "Selection", invert = remove) {
                if (strip.isNotEmpty()) Row(Modifier.fillMaxSize()) {
                    strip.forEach { Image(it, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Nudge("Start ${clock(startMs)}", { startF = (startF - 100f / duration).coerceAtLeast(0f) },
                    { startF = (startF + 100f / duration).coerceAtMost(endF - 0.002f) }, Modifier.weight(1f))
                Nudge("End ${clock(endMs)}", { endF = (endF - 100f / duration).coerceAtLeast(startF + 0.002f) },
                    { endF = (endF + 100f / duration).coerceAtMost(1f) }, Modifier.weight(1f))
            }
            Note(if (remove) "Removes ${clock(endMs - startMs)}; the result is ${clock(duration - (endMs - startMs))} long."
                else "Keeps ${clock(endMs - startMs)}.")
            if (!remove && info.hasVideo) ToggleRow("Exact cut", "Re-encodes so the cut lands on the exact frame. Without it, cuts snap to the nearest keyframe but are instant and lossless.",
                exact, { exact = it })
        }
        RunPanel(if (remove) "Remove part" else "Save clip", info != null && duration > 0 && endMs > startMs, onPlay) {
            info?.let { start(context, it, if (remove) ToolSpec.Cut(startMs, endMs) else ToolSpec.Trim(startMs, endMs, exact),
                if (remove) "Cutting" else "Trimming") }
        }
    }
}

/** A label with −/+ 0.1 s buttons. */
@Composable
private fun Nudge(label: String, minus: () -> Unit, plus: () -> Unit, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
        GlassButton("−", minus, kind = ButtonKind.Quiet)
        PrismText(label, style = Prism.type.caption, color = PrismColors.Silver, maxLines = 1)
        GlassButton("+", plus, kind = ButtonKind.Quiet)
    }
}

// ---------------------------------------------------------------------------------------------
// Extract: audio, frame, GIF
// ---------------------------------------------------------------------------------------------

private enum class ExtractMode(val label: String) { Audio("Audio"), Frame("Frame"), Gif("GIF") }

@Composable
private fun ExtractPage(back: () -> Unit, onPlay: (Uri, String) -> Unit) {
    val context = LocalContext.current
    var modeName by rememberSaveable { mutableStateOf(ExtractMode.Audio.name) }
    val mode = ExtractMode.valueOf(modeName)
    var format by rememberSaveable { mutableStateOf("copy") }
    var at by rememberSaveable { mutableFloatStateOf(0.1f) }
    var png by rememberSaveable { mutableStateOf(false) }
    var gifSeconds by rememberSaveable { mutableFloatStateOf(5f) }
    var gifWidth by rememberSaveable { mutableStateOf("480") }
    var fps by rememberSaveable { mutableStateOf("12") }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    val (info, pick) = rememberPicked(arrayOf("video/*", "audio/*"))
    val duration = info?.durationMs ?: 0
    val atMs = (at * duration).toLong()
    LaunchedEffect(info?.uri, atMs, mode) {
        preview = if (info?.hasVideo == true && mode != ExtractMode.Audio && duration > 0) frames(context, info.uri, atMs, 1, 360).firstOrNull() else null
    }
    PrismPage {
        LargeTitle("Extract", "Save the audio track, one frame as a picture, or a short GIF.", onBack = back)
        SourceCard(info, pick)
        if (info != null) GlassPanel {
            GlassSegmented(ExtractMode.entries.map { it to it.label }, mode, { modeName = it.name }, Modifier.fillMaxWidth())
            when (mode) {
                ExtractMode.Audio -> {
                    GlassSelect("Format", format, listOf("copy" to "Original (no quality loss)", "mp3" to "MP3", "m4a" to "M4A",
                        "opus" to "Opus", "flac" to "FLAC", "wav" to "WAV"), { format = it })
                    if (!info.hasAudio) Note("This file has no audio track.", PrismColors.Caution)
                }
                ExtractMode.Frame, ExtractMode.Gif -> {
                    if (!info.hasVideo) Note("Choose a video for frames and GIFs.", PrismColors.Caution)
                    else {
                        preview?.let { Image(it, "Preview at ${clock(atMs)}", Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Fit) }
                        ValueSlider(if (mode == ExtractMode.Frame) "Position" else "Start", at, 0f..1f, { clock((it * duration).toLong()) }, { at = it })
                        if (mode == ExtractMode.Frame) GlassSegmented(listOf(false to "JPG", true to "PNG"), png, { png = it }, Modifier.fillMaxWidth())
                        else {
                            ValueSlider("Length", gifSeconds, 1f..20f, { "${it.roundToInt()} s" }, { gifSeconds = it }, step = 1f)
                            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                                GlassSelect("Width", gifWidth, listOf("320" to "320 px", "480" to "480 px", "640" to "640 px", "800" to "800 px"), { gifWidth = it }, Modifier.weight(1f))
                                GlassSelect("Smoothness", fps, listOf("10" to "10 fps", "12" to "12 fps", "15" to "15 fps", "20" to "20 fps"), { fps = it }, Modifier.weight(1f))
                            }
                            Note("Larger and smoother GIFs make bigger files.")
                        }
                    }
                }
            }
        }
        val ok = info != null && when (mode) { ExtractMode.Audio -> info.hasAudio; else -> info.hasVideo }
        RunPanel(when (mode) { ExtractMode.Audio -> "Save audio"; ExtractMode.Frame -> "Save frame"; ExtractMode.Gif -> "Make GIF" }, ok, onPlay) {
            info?.let {
                start(context, it, when (mode) {
                    ExtractMode.Audio -> ToolSpec.ExtractAudio(format)
                    ExtractMode.Frame -> ToolSpec.Frame(atMs, png)
                    ExtractMode.Gif -> ToolSpec.Gif(atMs, (gifSeconds * 1000).toLong(), gifWidth.toInt(), fps.toInt())
                }, "Extracting")
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Compress
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompressPage(back: () -> Unit, onPlay: (Uri, String) -> Unit) {
    val context = LocalContext.current
    var target by rememberSaveable { mutableIntStateOf(25) }
    var custom by rememberSaveable { mutableStateOf("") }
    val (info, pick) = rememberPicked(arrayOf("video/*", "audio/*"))
    val mb = custom.toIntOrNull()?.takeIf { it in 1..4000 } ?: target
    val plan = info?.let { runCatching { MediaTools.compressPlan(mb, it.probe) } }
    PrismPage {
        LargeTitle("Compress", "Shrink a file to fit a size limit, for messaging apps and email.", onBack = back)
        SourceCard(info, pick)
        if (info != null) GlassPanel {
            SectionTitle("Target size")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                listOf(8, 10, 16, 25, 50, 100).forEach { size ->
                    GlassChoiceChip("$size MB", custom.isBlank() && target == size, { target = size; custom = "" })
                }
            }
            GlassField(custom, { custom = it.filter(Char::isDigit).take(4) }, label = "Or type a size in MB", placeholder = "e.g. 40")
            val result = plan?.getOrNull()
            when {
                info.size in 1..(mb * 1024L * 1024) -> Note("This file is already smaller than $mb MB.", PrismColors.Caution)
                result != null -> Note(buildString {
                    if (info.hasVideo) append("Video ${result.videoKbps} kbps")
                    if (result.maxHeight > 0) append(" at up to ${result.maxHeight}p")
                    append(if (info.hasVideo) " · audio ${result.audioKbps} kbps" else "Audio ${result.audioKbps} kbps")
                })
                plan?.exceptionOrNull() != null -> Note(userError(plan.exceptionOrNull()!!), PrismColors.Fault)
            }
        }
        RunPanel("Compress to $mb MB", info != null && plan?.isSuccess == true, onPlay) {
            info?.let { start(context, it, ToolSpec.Compress(mb), "Compressing") }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Audio tools
// ---------------------------------------------------------------------------------------------

@Composable
private fun AudioPage(back: () -> Unit, onPlay: (Uri, String) -> Unit) {
    val context = LocalContext.current
    var normalize by rememberSaveable { mutableStateOf(true) }
    var silence by rememberSaveable { mutableStateOf(false) }
    var speed by rememberSaveable { mutableFloatStateOf(1f) }
    var pitch by rememberSaveable { mutableFloatStateOf(0f) }
    var gain by rememberSaveable { mutableFloatStateOf(0f) }
    val (info, pick) = rememberPicked(arrayOf("audio/*", "video/*"))
    val changed = normalize || silence || speed != 1f || pitch.roundToInt() != 0 || gain != 0f
    PrismPage {
        LargeTitle("Audio tools", "Even out loudness, change speed or pitch, boost volume, cut silences.", onBack = back)
        SourceCard(info, pick, "audio or video file")
        if (info != null) GlassPanel {
            ToggleRow("Normalize loudness", "Brings quiet and loud files to the same level.", normalize, { normalize = it })
            ToggleRow("Cut silence", "Removes pauses longer than 1.5 s.", silence, { silence = it })
            GlassDivider()
            ValueSlider("Speed", speed, 0.5f..2f, { "×${"%.2f".format(it)}" }, { speed = it }, step = 0.05f)
            ValueSlider("Pitch", pitch, -12f..12f, { v -> v.roundToInt().let { if (it > 0) "+$it semitones" else "$it semitones" } }, { pitch = it }, step = 1f)
            ValueSlider("Volume", gain, -10f..10f, { v -> "${if (v > 0) "+" else ""}${"%.0f".format(v)} dB" }, { gain = it }, step = 1f)
            if (speed != 1f && info.hasVideo) Note("Changing speed re-encodes the video too, so it stays in sync.")
            GlassButton("Reset", { normalize = false; silence = false; speed = 1f; pitch = 0f; gain = 0f }, kind = ButtonKind.Quiet)
        }
        RunPanel("Apply", info != null && info.hasAudio && changed, onPlay) {
            info?.let { start(context, it, ToolSpec.AudioFx(normalize, (speed * 20).roundToInt() / 20f, pitch.roundToInt(), gain.roundToInt().toFloat(), silence), "Processing audio") }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Tags & cover
// ---------------------------------------------------------------------------------------------

@Composable
private fun TagsPage(back: () -> Unit, onPlay: (Uri, String) -> Unit) {
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf("") }
    var artist by rememberSaveable { mutableStateOf("") }
    var album by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    var cover by rememberSaveable { mutableStateOf<String?>(null) }
    var removeCover by rememberSaveable { mutableStateOf(false) }
    var coverPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    val (info, pick) = rememberPicked(arrayOf("audio/*", "video/*")) {
        title = it.title; artist = it.artist; album = it.album; year = it.year; genre = it.genre; cover = null; removeCover = false
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) { cover = picked.toString(); removeCover = false }
    }
    LaunchedEffect(cover) {
        coverPreview = cover?.let { c -> withContext(Dispatchers.IO) { runCatching {
            context.contentResolver.openInputStream(Uri.parse(c))?.use { android.graphics.BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }.getOrNull() } }
    }
    PrismPage {
        LargeTitle("Tags & cover", "Fix the title, artist and album art that players show.", onBack = back)
        SourceCard(info, pick, "music or video file")
        if (info != null) GlassPanel {
            if (!info.hasVideo) Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                val art = if (removeCover) null else coverPreview ?: info.art
                Box(Modifier.size(84.dp).clip(RoundedCornerShape(18.dp)).glass(RoundedCornerShape(18.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                    if (art != null) Image(art, "Cover art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else PrismIcon(R.drawable.ic_music, null, tint = PrismColors.Muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassButton("Choose cover", { coverPicker.launch(arrayOf("image/jpeg", "image/png", "image/webp")) }, icon = R.drawable.ic_image)
                    if (info.art != null || cover != null) GlassButton("Remove cover", { removeCover = true; cover = null }, kind = ButtonKind.Quiet)
                }
            }
            GlassField(title, { title = it.take(200) }, label = "Title")
            GlassField(artist, { artist = it.take(200) }, label = "Artist")
            GlassField(album, { album = it.take(200) }, label = "Album")
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                GlassField(year, { year = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = "Year")
                GlassField(genre, { genre = it.take(60) }, Modifier.weight(2f), label = "Genre")
            }
            if (info.hasVideo) Note("Video files get tags only; cover art is for music files.")
        }
        RunPanel("Save tags", info != null, onPlay) {
            info?.let {
                start(context, it, ToolSpec.Metadata(title, artist, album, year, genre, replaceCover = cover != null, removeCover = removeCover),
                    "Saving tags", cover?.let(Uri::parse))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Subtitles
// ---------------------------------------------------------------------------------------------

private enum class SubMode(val label: String) { Add("Add to video"), Shift("Fix timing") }

@Composable
private fun SubtitlesPage(back: () -> Unit, onPlay: (Uri, String) -> Unit) {
    val context = LocalContext.current
    var modeName by rememberSaveable { mutableStateOf(SubMode.Add.name) }
    val mode = SubMode.valueOf(modeName)
    var burn by rememberSaveable { mutableStateOf(false) }
    var language by rememberSaveable { mutableStateOf("eng") }
    var offset by rememberSaveable { mutableFloatStateOf(0f) }
    var subtitle by rememberSaveable { mutableStateOf<String?>(null) }
    val subtitleName = remember(subtitle) { subtitle?.let { runCatching { GrabFiles.fileName(context, Uri.parse(it)) }.getOrNull() } }
    val (video, pickVideo) = rememberPicked(arrayOf("video/*"))
    val subtitleTypes = arrayOf("application/x-subrip", "text/vtt", "text/plain", "application/octet-stream", "text/x-ssa")
    val (subFile, pickSub) = rememberPicked(subtitleTypes)
    val subPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            subtitle = picked.toString()
        }
    }
    PrismPage {
        LargeTitle("Subtitles", "Add a subtitle file to a video, burn it into the picture, or fix its timing.", onBack = back)
        GlassSegmented(SubMode.entries.map { it to it.label }, mode, { modeName = it.name }, Modifier.fillMaxWidth())
        when (mode) {
            SubMode.Add -> {
                SourceCard(video, pickVideo, "video")
                GlassPanel {
                    SectionTitle("Subtitle file", subtitleName ?: "SRT, ASS or VTT")
                    GlassButton(if (subtitle == null) "Choose subtitles" else "Change", { subPicker.launch(subtitleTypes) }, icon = R.drawable.ic_subtitles)
                    GlassSegmented(listOf(false to "Soft track", true to "Burn in"), burn, { burn = it }, Modifier.fillMaxWidth())
                    Note(if (burn) "Draws the text into the picture so every player shows it. Re-encodes the video."
                        else "Adds a track viewers can switch on or off. Fast, no quality loss.")
                    if (!burn) GlassField(language, { language = it.filter(Char::isLetter).take(3).lowercase() }, label = "Language code", placeholder = "eng")
                }
                RunPanel(if (burn) "Burn subtitles" else "Add subtitles", video != null && subtitle != null, onPlay) {
                    video?.let { start(context, it, ToolSpec.AddSubtitles(burn, language), "Adding subtitles", subtitle?.let(Uri::parse)) }
                }
            }
            SubMode.Shift -> {
                SourceCard(subFile, pickSub, "subtitle file (SRT or VTT)")
                if (subFile != null) GlassPanel {
                    ValueSlider("Shift", offset, -10f..10f, { v -> "${if (v > 0) "+" else ""}${"%.1f".format(v)} s ${if (v < 0) "earlier" else if (v > 0) "later" else ""}" },
                        { offset = it }, step = 0.1f)
                    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        listOf(-1f, -0.1f, 0.1f, 1f).forEach { d -> GlassButton("${if (d > 0) "+" else ""}${d} s", { offset = (offset + d).coerceIn(-10f, 10f) }, kind = ButtonKind.Quiet) }
                    }
                    Note("Use a negative shift if the words appear after people speak.")
                }
                RunPanel("Save shifted subtitles", subFile != null && offset != 0f, onPlay) {
                    subFile?.let { start(context, it, ToolSpec.ShiftSubtitles((offset * 1000).roundToInt().toLong()), "Shifting subtitles") }
                }
            }
        }
    }
}
