package dev.nostafobic.qefto

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ChoiceRow
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassSelect
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassSlider
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.PairOrOne
import dev.nostafobic.qefto.design.PulseRoom
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoStepSheet
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.liveBlurSupported
import dev.nostafobic.qefto.design.rememberLast
import dev.nostafobic.qefto.design.sheetIsShort
import dev.nostafobic.qefto.design.sheetList
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.LocalPageBack
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.SubTabs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * The one Settings page (the checkup's E11, N-367): the four sides' settings behind one switch, opened from You over the
 * tab you were on ([back] returns there). [section] is the side whose settings show; choosing another doesn't turn the
 * app to that side, and neither does a sideways swipe, which goes to the next one (2.2.0). Cloud's still ask to connect first when it isn't, as its tab did.
 */
@Composable
internal fun SettingsPage(store: GrabStore, prefs: Preferences, section: Side, onSection: (Side) -> Unit, go: (dev.nostafobic.qefto.ui.shell.Destination) -> Unit,
    back: () -> Unit, notifications: () -> Unit) {
    CompositionLocalProvider(LocalPageBack provides back) {
        SubTabs(Side.entries.map { it to it.title }, section, onSection, swipe = true) { side ->
            when (side) {
                Side.Media -> MediaSettingsScreen(store, prefs)
                Side.Hub -> HubScreen(store, prefs, side.settings, go, notifications)
                Side.Cloud -> CloudScreen(prefs, side.settings, go)
                Side.Files -> FilesScreen(store, prefs, side.settings, go)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaSettingsScreen(store: GrabStore, prefs: Preferences) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var chooseFolder by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf(false) }
    val cookies = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val staged = File(context.cacheDir, "pending-cookies")
                    try {
                        GrabFiles.fromUri(context, uri, staged)
                        check(staged.length() <= 4L * 1024 * 1024) { msg("Choose a Netscape cookies text file under 4 MB.") }
                        val valid = staged.bufferedReader().use { it.readLine()?.contains("Netscape HTTP Cookie File", true) == true }
                        check(valid) { msg("Choose a Netscape cookies text file.") }
                        staged.copyTo(File(context.filesDir, "cookies.txt"), overwrite = true)
                    } finally { staged.delete() }
                }
            }.onSuccess { store.setPreferences { it.copy(cookiesImported = true) }; toast.show(tr("Cookies imported")) }
                .onFailure { toast.show(told(userError(it)), error = true) }
        }
    }

    QeftoPage {
        LargeTitle(tr("Settings"), intro = PageIntro("download.settings", tr("Where downloads go, formats and sign-ins for sites.")))
        SectionCard(tr("Storage"), detail = prefs.destination.label, icon = R.drawable.ic_storage) {
            Note(tr("Video downloads go in Video, audio in Audio, received files in Received."))
            GlassButton(tr("Change folder"), { chooseFolder = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_folder)
        }
        SectionCard(tr("Downloads"), icon = R.drawable.ic_download) {
            ToggleRow(tr("Offer copied links"), tr("When you open Qefto after copying a link, offer to download it. Android shows a short notice when Qefto reads the clipboard."),
                prefs.offerClipboard, { value -> store.setPreferences { it.copy(offerClipboard = value) } })
        }
        SectionCard(tr("Download presets"), icon = R.drawable.ic_video) {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                GlassSelect(tr("Video format"), prefs.videoFormat, videoFormats.map { it to it.uppercase() }, { v ->
                    store.setPreferences { it.copy(videoFormat = v) } }, Modifier.weight(1f))
                GlassSelect(tr("Max resolution"), prefs.videoHeight.toString(), heights.map { it.toString() to if (it == 0) tr("Best") else num("${it}p") }, { v ->
                    store.setPreferences { it.copy(videoHeight = v.toInt()) } }, Modifier.weight(1f))
            }
            val lossy = prefs.audioFormat in lossyAudio
            PairOrOne(lossy, {
                GlassSelect(tr("Audio format"), prefs.audioFormat, audioFormats.map { it to it.uppercase() }, { v -> store.setPreferences { it.copy(audioFormat = v) } })
            }) {
                GlassSelect(tr("Audio bitrate"), prefs.audioBitrate,
                    bitrates.map { it to if (it.isBlank()) tr("Best") else num(tr("{} kbps", it)) }, { v -> store.setPreferences { it.copy(audioBitrate = v) } }, enabled = lossy)
            }
        }
        // rc16: its own section, as every part of a settings page is.
        SectionCard(tr("Site cookies"), detail = if (prefs.cookiesImported) tr("Cookies file imported") else tr("Import a Netscape cookies file for sites that need your sign-in."),
            icon = R.drawable.ic_key) {
            dev.nostafobic.qefto.design.ButtonRow {
                GlassButton(if (prefs.cookiesImported) tr("Replace") else tr("Import cookies"), { cookies.launch(arrayOf("text/*", "application/octet-stream")) }, Modifier.weight(1f))
                if (prefs.cookiesImported) GlassButton(tr("Remove"), {
                    File(context.filesDir, "cookies.txt").delete()
                    store.setPreferences { it.copy(cookiesImported = false) }
                    toast.show(tr("Cookies removed"))
                }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_trash, kind = ButtonKind.Danger)
            }
        }
        SectionCard(tr("Diagnostics"), icon = R.drawable.ic_info) {
            GlassButton(tr("Diagnostics and cleanup"), { diagnostics = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_shield)
        }
    }
    if (chooseFolder) DestinationDialog(prefs.destination, { chooseFolder = false }, { choice ->
        store.setPreferences { it.copy(destination = choice) }
        chooseFolder = false
        toast.show(tr("Download folder updated"))
    })
    if (diagnostics) GlassDialog(onDismiss = { diagnostics = false }, title = tr("Diagnostics"), actions = {
        GlassButton(tr("Clean old temp files"), {
            diagnostics = false
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    val threshold = System.currentTimeMillis() - 24L * 60 * 60 * 1000
                    context.cacheDir.listFiles().orEmpty().count {
                        it.isDirectory && (it.name.startsWith("vault-") || it.name.startsWith("cloud-") || it.name.startsWith("convert-") || it.name.startsWith("download-")) &&
                            it.lastModified() < threshold && it.deleteRecursively()
                    }
                }
                toast.show(if (count == 0) tr("No old temporary files") else tr("Removed {} old temporary folders", count))
            }
        }, icon = dev.nostafobic.qefto.R.drawable.ic_clean, kind = ButtonKind.Secondary)
        GlassButton(tr("Done"), { diagnostics = false }, kind = ButtonKind.Primary)
    }) {
        QeftoText("Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
        Note(Build.SUPPORTED_ABIS.joinToString())
        Note("yt-dlp · FFmpeg · QuickJS")
        Note(tr("Free space {} MB", context.cacheDir.usableSpace / (1024 * 1024)))
        Note(if (GrabFiles.sharedGranted) tr("All files access granted") else tr("All files access off"))
    }
}

/** The folders in one place of the Custom path list: [at] is a folder's path, empty for the phone's storages; [names]: what each storage is called. */
internal class FolderList(val at: String, val folders: List<File>, val names: Map<String, String>) {
    /** Where one step up goes: the folder above, the list of storages from a storage's top, null there. */
    val up: String? = if (at.isEmpty()) null else if (at in names) "" else File(at).parent.orEmpty()
    fun name(path: String) = names[path] ?: File(path).name.ifBlank { path }
    /** The way here from a storage's top, "Phone storage › Movies". */
    val trail: String get() {
        val top = names.keys.filter { at == it || at.startsWith("$it/") }.maxByOrNull { it.length } ?: return at
        return (listOf(name(top)) + at.removePrefix(top).split('/').filter { it.isNotEmpty() }).joinToString(" › ")
    }
    val depth get() = if (at.isEmpty()) 0 else 1 + at.count { it == '/' }
}

/**
 * Save-location picker: Downloads/Qefto, a picked folder, or a custom shared-storage path. 2.1.0 (373; the owner: "the
 * change folder option doesn't have any animation"; pick A): Custom path slides in and Back slides it out, and so do the
 * folders as you go into one or back up. Each list is read before the page changes, so it changes once.
 */
@Composable
fun DestinationDialog(current: Destination, onClose: () -> Unit, onChoose: (Destination) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var direct by remember { mutableStateOf(false) }
    var path by remember { mutableStateOf(if (current.kind == "direct") current.path else "") }
    var list by remember { mutableStateOf(FolderList("", emptyList(), emptyMap())) }
    var problem by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    /** Shows the folders in [target], the storages when it's empty; [then] at once with them. */
    fun browse(target: String, then: () -> Unit = {}) {
        reading?.cancel()
        reading = scope.launch {
            problem = ""
            runCatching {
                withContext(Dispatchers.IO) {
                    val names = GrabFiles.storageNames(context)
                    FolderList(target, if (target.isEmpty()) names.keys.map(::File) else GrabFiles.directFolders(context, target), names)
                }
            }
                .onSuccess { list = it }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; problem = userError(it) }
            then()
        }
    }
    fun custom() = browse("") { direct = true }
    // 375: where each folder's list is scrolled, so going back up from one of hundreds comes back to it.
    val spots = remember { HashMap<String, androidx.compose.foundation.lazy.LazyListState>() }

    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (GrabFiles.sharedGranted) custom()
        else toast.show(tr("All files access is off. Downloads / Qefto still works without it."))
    }

    QeftoStepSheet(onClose, direct, title = { if (it) tr("Custom path") else tr("Save location") }, forward = { _, to -> to }, actions = { typing ->
        if (typing) {
            GlassButton(tr("Back"), { direct = false; problem = "" }, icon = dev.nostafobic.qefto.R.drawable.ic_chevron_back, kind = ButtonKind.Quiet)
            GlassButton(tr("Use folder"), {
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            // 2.1.0 (owner after rc13): internal storage or an SD card's top saves into a Qefto folder there.
                            val folderFile = GrabFiles.ownFolderIn(GrabFiles.lookupDirect(context, path), GrabFiles.storageRoots(context))
                            check(folderFile.isDirectory || folderFile.mkdirs()) { msg("Couldn't create this folder.") }
                            Destination("direct", folderFile.path, folderFile.path).also { GrabFiles.validate(context, it) }
                        }
                    }.onSuccess(onChoose).onFailure { problem = userError(it) }
                }
            }, kind = ButtonKind.Primary, enabled = path.isNotBlank())
        } else GlassButton(tr("Done"), onClose, kind = ButtonKind.Primary)
    }, scrolls = { typing -> !typing }) { typing ->
        if (!typing) {
            // rc29 (owner: "a poorly organized button structure"): the three ways are one set of full-width rows, the
            // one in use ticked (it was three buttons of three widths, with "Current · …" above them).
            val kind = current.kind.takeIf { it == "tree" || it == "direct" } ?: "downloads"
            NoteUnder(told(problem)) {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                    ChoiceRow(R.drawable.ic_download, "Downloads / Qefto", tr("Qefto's own folder in Downloads"), kind == "downloads", { onChoose(Destination()) })
                    // 2.1.0 (owner after rc13: "Both does the same thing, so remove pick a folder option"): Android's folder
                    // picker is gone; a folder picked with it before still saves there and shows here, ticked, until another is chosen.
                    if (kind == "tree") ChoiceRow(R.drawable.ic_folder, current.label, tr("Picked in Android's folder picker"), true, { onChoose(current) })
                    ChoiceRow(R.drawable.ic_edit, tr("Custom path"), if (kind == "direct") current.label else tr("A folder you type in shared storage. Uses Android's All files access."),
                        kind == "direct", {
                            if (GrabFiles.sharedGranted) custom()
                            else {
                                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                                runCatching { settings.launch(intent) }.onFailure {
                                    runCatching { settings.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                                        .onFailure { problem = msg("Open Android Settings to grant All files access.") }
                                }
                            }
                        }, opens = true)
                }
            }
        } else {
            // 2.1.0 (owner after rc13): a storage's top gets its own Qefto folder; said before Use folder is tapped.
            val roots = remember { runCatching { GrabFiles.storageRoots(context) }.getOrDefault(emptyList()) }
            val top = path.trim().takeIf { it.startsWith('/') }?.let { typed -> roots.firstOrNull { it.path == File(typed).path } }
            val saves = rememberLast(top?.let { tr("Saves in a new {} folder here: {}", GrabFiles.FOLDER, File(it, GrabFiles.FOLDER).path) })
            val field = @Composable {
                NoteUnder(told(problem)) {
                    Unfold(top != null, above = {
                        GlassField(path, { path = it }, Modifier.fillMaxWidth(), label = tr("Shared-storage folder"), placeholder = "Movies/Qefto")
                    }) { Note(saves.orEmpty()) }
                }
            }
            // rc29: the folders to go into are rows, as in Files, not buttons of every width. 375 (the owner's pick: "list
            // every folder"; it was the first 30): only the rows in view are made. The field stays over them where there's room.
            val short = sheetIsShort()
            if (!short) field()
            ViewSwitch(list, sheetList(), "Folders", key = { it.at }, forward = { from, to -> to.depth >= from.depth }, last = true) { shown ->
                val rows = remember { spots.getOrPut(shown.at) { androidx.compose.foundation.lazy.LazyListState() } }
                LazyColumn(Modifier.fillMaxWidth().softEdges(rows), rows, contentPadding = PaddingValues(vertical = PulseRoom),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                    if (short) item(key = "field") { Box(Modifier.padding(bottom = QeftoSpace.s)) { field() } }
                    shown.up?.let { up ->
                        item(key = "up") { BackRow(if (up.isEmpty()) tr("Back to all storage") else tr("Back to {}", shown.name(up)), tr("In {}", shown.trail)) { path = up; browse(up) } }
                    }
                    items(shown.folders, key = { it.path }) { directory ->
                        val named = directory.path in shown.names
                        PlaceRow(if (named) R.drawable.ic_storage else R.drawable.ic_folder, shown.name(directory.path), directory.path.takeIf { named }) {
                            path = directory.path; spots.remove(path); browse(path)
                        }
                    }
                    if (shown.up != null && shown.folders.isEmpty()) item(key = "none") {
                        Note(tr("No folders in here"), modifier = Modifier.padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs))
                    }
                }
            }
        }
    }
}

/** The way back up by one folder, at the head of the list (373). */
@Composable
private fun BackRow(title: String, detail: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.tile - 6.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).qeftoClickable(label = title, shape = shape, onClick = onClick).padding(horizontal = QeftoSpace.s),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
            QeftoIcon(R.drawable.ic_chevron_back, null, size = 20.dp, tint = QeftoColors.White)
        }
        Column(Modifier.weight(1f)) {
            QeftoText(title, style = Qefto.type.headline)
            Note(detail)
        }
    }
}

