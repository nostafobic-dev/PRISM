package dev.nostafobic.prism

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.GlassSlider
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.ToggleRow
import dev.nostafobic.prism.design.liveBlurSupported
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(store: GrabStore, prefs: Preferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var chooseFolder by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(false) }
    var privacy by remember { mutableStateOf(false) }
    var intensity by remember(prefs.glassIntensity) { mutableFloatStateOf(prefs.glassIntensity) }
    val cookies = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val staged = File(context.cacheDir, "pending-cookies")
                    try {
                        GrabFiles.fromUri(context, uri, staged)
                        check(staged.length() <= 4L * 1024 * 1024) { "Choose a Netscape cookies text file under 4 MB." }
                        val valid = staged.bufferedReader().use { it.readLine()?.contains("Netscape HTTP Cookie File", true) == true }
                        check(valid) { "Choose a Netscape cookies text file." }
                        staged.copyTo(File(context.filesDir, "cookies.txt"), overwrite = true)
                    } finally { staged.delete() }
                }
            }.onSuccess { store.setPreferences { it.copy(cookiesImported = true) }; toast.show("Cookies imported") }
                .onFailure { toast.show(userError(it), error = true) }
        }
    }

    PrismPage {
        LargeTitle("Settings", "Look, formats, storage and privacy.")
        GlassPanel {
            SectionTitle("Appearance")
            Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrismText("Glass intensity", Modifier.weight(1f), style = Prism.type.body)
                    PrismText(when {
                        intensity < 0.25f -> "Clear"
                        intensity > 0.75f -> "Tinted"
                        else -> "Balanced"
                    } + " · ${(intensity * 100).roundToInt()}%", style = Prism.type.caption, color = PrismColors.Muted)
                }
                GlassSlider(intensity, { intensity = it; store.setPreferences { p -> p.copy(glassIntensity = it) } }, "Glass intensity")
                Note("Clear shows more of what's behind the glass; Tinted is easier to read.")
            }
            GlassDivider()
            if (liveBlurSupported(context)) {
                ToggleRow("Live blur", "The top and tab bars blur and bend what scrolls under them. It costs extra drawing on " +
                    "every frame; turn it off if scrolling or switching tabs feels slow. The bars then use plain glass.",
                    prefs.liveBlur, { value -> store.setPreferences { it.copy(liveBlur = value) } })
                GlassDivider()
            }
            ToggleRow("Spectrum light", "Color in the light field, motion and the intro film.", prefs.rgb, { value ->
                store.setPreferences { it.copy(rgb = value) }
            })
        }
        GlassPanel {
            SectionTitle("Storage", prefs.destination.label)
            Note("Video downloads go in Video, audio in Audio, received files in Received.")
            GlassButton("Change folder", { chooseFolder = true }, icon = R.drawable.ic_folder)
        }
        GlassPanel {
            SectionTitle("Downloads")
            ToggleRow("Offer copied links", "When you open PRISM after copying a link, offer to download it. Android shows a short notice when PRISM reads the clipboard.",
                prefs.offerClipboard, { value -> store.setPreferences { it.copy(offerClipboard = value) } })
        }
        GlassPanel {
            SectionTitle("Nearby")
            ToggleRow("Fast phone-to-phone transfer (beta)", "Receive files from another PRISM phone over Wi-Fi Direct through an " +
                "encrypted direct connection, straight into Received, instead of the browser. Turn it on on both phones. " +
                "Not yet tested on real phones.",
                prefs.nativeTransfer, { value -> store.setPreferences { it.copy(nativeTransfer = value) } })
        }
        GlassPanel {
            SectionTitle("Download presets")
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                GlassSelect("Video format", prefs.videoFormat, videoFormats.map { it to it.uppercase() }, { v ->
                    store.setPreferences { it.copy(videoFormat = v) } }, Modifier.weight(1f))
                GlassSelect("Max resolution", prefs.videoHeight.toString(), heights.map { it.toString() to if (it == 0) "Best" else "${it}p" }, { v ->
                    store.setPreferences { it.copy(videoHeight = v.toInt()) } }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                GlassSelect("Audio format", prefs.audioFormat, audioFormats.map { it to it.uppercase() }, { v ->
                    store.setPreferences { it.copy(audioFormat = v) } }, Modifier.weight(1f))
                if (prefs.audioFormat in lossyAudio) GlassSelect("Audio bitrate", prefs.audioBitrate,
                    bitrates.map { it to if (it.isBlank()) "Best" else "$it kbps" }, { v -> store.setPreferences { it.copy(audioBitrate = v) } },
                    Modifier.weight(1f))
            }
            Note("The converter uses the same bitrate and maximum resolution.")
            GlassDivider()
            SectionTitle("Site cookies", if (prefs.cookiesImported) "Cookies file imported" else "Import a Netscape cookies file for sites that need your sign-in.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                GlassButton(if (prefs.cookiesImported) "Replace" else "Import cookies", { cookies.launch(arrayOf("text/*", "application/octet-stream")) })
                if (prefs.cookiesImported) GlassButton("Remove", {
                    File(context.filesDir, "cookies.txt").delete()
                    store.setPreferences { it.copy(cookiesImported = false) }
                    toast.show("Cookies removed")
                }, kind = ButtonKind.Danger)
            }
        }
        GlassPanel {
            SectionTitle("Storage")
            GlassButton("Diagnostics and cleanup", { diagnostics = true }, icon = R.drawable.ic_shield)
        }
        GlassPanel {
            SectionTitle("Privacy", "Policy ${PrivacyPolicy.VERSION}")
            Note("No servers, accounts, analytics or ads. PRISM only connects when you ask it to.")
            GlassButton("Privacy policy", { privacy = true }, icon = R.drawable.ic_shield)
        }
        SmoothnessPanel()
        GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                PrismLogo(prefs.rgb, Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    PrismWordmark()
                    Note("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                }
            }
            Note("By nostafobic-dev (AKA ISeeBlueZz)")
            Note("Free software under the GNU GPL v3.0. Source and license notices ship with the project.")
        }
    }
    if (privacy) PrivacyDialog { privacy = false }
    if (chooseFolder) DestinationDialog(prefs.destination, { chooseFolder = false }, { choice ->
        store.setPreferences { it.copy(destination = choice) }
        chooseFolder = false
        toast.show("Download folder updated")
    })
    if (diagnostics) GlassDialog(onDismiss = { diagnostics = false }, title = "Diagnostics", actions = {
        GlassButton("Clean old temp files", {
            diagnostics = false
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    val threshold = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                    context.cacheDir.listFiles().orEmpty().count {
                        it.isDirectory && (it.name.startsWith("vault-") || it.name.startsWith("cloud-") || it.name.startsWith("convert-") || it.name.startsWith("download-")) &&
                            it.lastModified() < threshold && it.deleteRecursively()
                    }
                }
                toast.show(if (count == 0) "No old temporary files" else "Removed $count old temporary folders")
            }
        }, kind = ButtonKind.Quiet)
        GlassButton("Done", { diagnostics = false }, kind = ButtonKind.Primary)
    }) {
        PrismText("Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
        Note(Build.SUPPORTED_ABIS.joinToString())
        Note("yt-dlp · FFmpeg · QuickJS")
        Note("Free space ${context.cacheDir.usableSpace / (1024 * 1024)} MB")
        Note(if (GrabFiles.sharedGranted) "All files access granted" else "All files access off")
    }
}

/** Save-location picker: Downloads/PRISM, a picked folder, or a custom shared-storage path. */
@Composable
fun DestinationDialog(current: Destination, onClose: () -> Unit, onChoose: (Destination) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var direct by remember { mutableStateOf(false) }
    var path by remember { mutableStateOf(if (current.kind == "direct") current.path else "") }
    var children by remember { mutableStateOf<List<File>>(emptyList()) }
    var listedPath by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun browse(target: String?) {
        scope.launch {
            problem = ""
            runCatching { withContext(Dispatchers.IO) { GrabFiles.directFolders(context, target) } }
                .onSuccess { children = it; listedPath = target.orEmpty() }
                .onFailure { problem = userError(it) }
        }
    }

    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (GrabFiles.sharedGranted) { direct = true; browse(null) }
        else toast.show("All files access is off. You can still pick a folder.")
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val label = DocumentFile.fromTreeUri(context, uri)?.name ?: "Selected folder"
            val destination = Destination("tree", uri.toString(), label)
            GrabFiles.validate(context, destination)
            onChoose(destination)
        }.onFailure { problem = userError(it) }
    }

    GlassDialog(onDismiss = onClose, title = if (direct) "Custom path" else "Save location", actions = {
        if (direct) {
            GlassButton("Back", { direct = false; problem = "" }, kind = ButtonKind.Quiet)
            GlassButton("Use folder", {
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val folderFile = GrabFiles.lookupDirect(context, path)
                            check(folderFile.isDirectory || folderFile.mkdirs()) { "Couldn't create this folder." }
                            Destination("direct", folderFile.path, folderFile.path).also { GrabFiles.validate(context, it) }
                        }
                    }.onSuccess(onChoose).onFailure { problem = userError(it) }
                }
            }, kind = ButtonKind.Primary, enabled = path.isNotBlank())
        } else GlassButton("Done", onClose, kind = ButtonKind.Primary)
    }) {
        if (!direct) {
            Note("Current · ${current.label}")
            GlassButton("Downloads / PRISM", { onChoose(Destination()) }, icon = R.drawable.ic_download)
            GlassButton("Pick a folder", { folder.launch(null) }, icon = R.drawable.ic_folder)
            GlassButton("Custom path", {
                if (GrabFiles.sharedGranted) { direct = true; browse(null) }
                else {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                    runCatching { settings.launch(intent) }.onFailure {
                        runCatching { settings.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                            .onFailure { problem = "Open Android Settings to grant All files access." }
                    }
                }
            }, icon = R.drawable.ic_settings)
            Note("Custom paths use Android's All files access permission.")
        } else {
            GlassField(path, { path = it }, label = "Shared-storage folder", placeholder = "Movies/PRISM")
            if (listedPath.isNotBlank()) {
                Note(listedPath)
                GlassButton("Storage roots", { browse(null) }, kind = ButtonKind.Quiet)
            }
            children.take(30).forEach { directory ->
                GlassButton(directory.name.ifBlank { directory.path }, { path = directory.path; browse(path) }, icon = R.drawable.ic_folder)
            }
        }
        Note(problem, PrismColors.Fault)
    }
}

/** Frame-time numbers per section since the app opened (see [FrameStats]); for testing smoothness. */
@Composable
private fun SmoothnessPanel() {
    var shown by remember { mutableStateOf(FrameStats.summaries()) }
    GlassPanel {
        SectionTitle("Smoothness", "Frame times per section since PRISM opened, including drawing on the GPU (Android 12+). " +
            "A frame is janky when it misses the screen's deadline.")
        if (shown.isEmpty()) Note("Switch between tabs and scroll, then tap Refresh.")
        shown.forEach { Note(it.text(), if (it.jankPercent > 5f) PrismColors.Caution else PrismColors.Muted) }
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            GlassButton("Refresh", { shown = FrameStats.summaries() }, kind = ButtonKind.Quiet)
            GlassButton("Reset", { FrameStats.reset(); shown = emptyList() }, kind = ButtonKind.Quiet)
        }
    }
}
