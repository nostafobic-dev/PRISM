package dev.nostafobic.prism

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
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
import dev.nostafobic.prism.design.ToggleRow
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismFx
import dev.nostafobic.prism.design.rememberPrismFx
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class VaultStep { Home, Create, Restore, Scan }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultScreen(store: GrabStore, prefs: Preferences, initialCarrier: Uri?, onCarrierUsed: () -> Unit, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val fx = rememberPrismFx()
    val history by store.vaults.collectAsState()
    // Picks, progress and results live in a ViewModel: a running vault job keeps going and its result is
    // still here after switching tabs. Passphrases stay in this screen only and are never saved.
    val model: VaultModel = viewModel()
    var stepName by model::step
    val step = VaultStep.valueOf(stepName)
    var carrier by model::carrier
    var payload by model::payload
    var folder by model::folder
    var source by model::source
    var pass by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var note by model::note
    var status by model::status
    var error by model::error
    var working by model::working
    var recursive by model::recursive
    var results by model::results
    var inspect by remember { mutableStateOf<VaultRecord?>(null) }
    var latest by model::latest
    var scanTarget by model::scanTarget
    val output = model.output ?: prefs.destination
    var chooseOutput by remember { mutableStateOf(false) }
    val work = model.viewModelScope

    fun open(next: VaultStep) { stepName = next.name; pass = ""; confirmation = ""; error = ""; status = ""; latest = null }

    LaunchedEffect(initialCarrier) {
        if (initialCarrier != null) { carrier = initialCarrier; open(VaultStep.Create); onCarrierUsed() }
    }
    BackHandler(step != VaultStep.Home && !working) { open(VaultStep.Home) }

    fun keep(uri: Uri) { runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> keep(u); carrier = u } }
    val payloadPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> keep(u); folder = false; payload = u } }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { u -> keep(u); folder = true; payload = u } }
    val vaultPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> keep(u); source = u } }
    val scannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { u -> keep(u); scanTarget = u; results = null } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val stream = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't write the history.")
                    stream.bufferedWriter().use { it.write(store.exportVaults()) }
                }
            }.onSuccess { toast.show("Vault history exported") }.onFailure { toast.show(userError(it), error = true) }
        }
    }

    fun progress(message: String) { work.launch { status = message } }

    fun create() {
        val pickedVideo = carrier ?: return
        val pickedPayload = payload ?: return
        if (working) return
        if (pass != confirmation) { error = "Passphrases don't match."; fx.failure(); return }
        val secret = pass.toCharArray()
        val chosenNote = note; val useFolder = folder; val destination = output
        pass = ""; confirmation = ""; error = ""; working = true; latest = null
        fx.start()
        work.launch {
            try {
                val (saved, _) = withContext(Dispatchers.IO) {
                    VaultFiles.create(context, pickedVideo, pickedPayload, useFolder, secret, chosenNote, destination, ::progress)
                }
                latest = saved; status = "Vault saved · ${saved.name}"; fx.success()
            } catch (e: Exception) { status = ""; error = userError(e); fx.failure() }
            finally { secret.fill('\u0000'); working = false }
        }
    }

    fun restore(verify: Boolean) {
        val picked = source ?: return
        if (working) return
        val secret = pass.toCharArray(); val destination = output
        pass = ""; error = ""; working = true; latest = null
        fx.start()
        work.launch {
            try {
                val (meta, saved) = withContext(Dispatchers.IO) { VaultFiles.restore(context, picked, secret, destination, verify, ::progress) }
                latest = saved
                status = (if (verify) "Vault verified · ${meta.name}" else "Restored · ${saved?.name ?: meta.name}") +
                    if (meta.note.isNotBlank()) "\nNote: ${meta.note}" else ""
                fx.success()
            } catch (e: Exception) { status = ""; error = userError(e); fx.failure() }
            finally { secret.fill('\u0000'); working = false }
        }
    }

    fun scan() {
        val target = scanTarget ?: return
        error = ""; working = true; status = "Checking videos for vaults…"
        work.launch {
            try { results = withContext(Dispatchers.IO) { VaultFiles.scan(context, target, recursive) }; status = "" }
            catch (e: Exception) { status = ""; error = userError(e) }
            finally { working = false }
        }
    }

    PrismPage {
        when (step) {
            VaultStep.Home -> {
                LargeTitle("Vault", "Hide encrypted files inside a video and restore them with a passphrase.", onBack = onBack)
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    VaultTile("New vault", "Back up into a video", R.drawable.ic_lock, Modifier.weight(1f).fillMaxHeight()) { open(VaultStep.Create) }
                    VaultTile("Restore", "Unlock or verify", R.drawable.ic_shield, Modifier.weight(1f).fillMaxHeight()) { open(VaultStep.Restore) }
                    VaultTile("Scan", "Find vault videos", R.drawable.ic_scan, Modifier.weight(1f).fillMaxHeight()) { open(VaultStep.Scan) }
                }
                SectionTitle("History")
                if (history.isEmpty()) EmptyState(R.drawable.ic_history, "No recent vaults", "Vaults you create or add from a scan appear here.")
                history.forEach { record ->
                    VaultRecordRow(record, onInfo = { inspect = record }, onRestore = { source = Uri.parse(record.uri); open(VaultStep.Restore) },
                        onRemove = { store.removeVault(record.uri); toast.show("Removed from vault history") })
                }
                if (history.isNotEmpty()) GlassButton("Export history", { export.launch("prism-vault-history.json") }, icon = R.drawable.ic_history)
            }
            VaultStep.Create -> {
                LargeTitle("New vault", "Choose a carrier video and what to protect.", onBack = { if (!working) open(VaultStep.Home) })
                GlassPanel(Modifier.prismFx(fx)) {
                    PickerRow("Carrier video", carrier, "Choose video", working) { videoPicker.launch(arrayOf("video/*")) }
                    PickerRow(if (folder) "Backup folder" else "Backup file", payload, "Choose file", working) { payloadPicker.launch(arrayOf("*/*")) }
                    GlassButton("Choose a folder instead", { folderPicker.launch(null) }, icon = R.drawable.ic_folder, kind = ButtonKind.Quiet, enabled = !working)
                    Password("Passphrase", pass, !working) { pass = it }
                    Password("Confirm passphrase", confirmation, !working) { confirmation = it }
                    GlassField(note, { if (it.length <= 2000) note = it }, label = "Encrypted note (optional)", enabled = !working, singleLine = false)
                    OutputRow(output, working) { chooseOutput = true }
                    GlassButton("Create vault", ::create, icon = R.drawable.ic_lock, kind = ButtonKind.Primary,
                        enabled = !working && carrier != null && payload != null && pass.isNotEmpty() && confirmation.isNotEmpty())
                }
            }
            VaultStep.Restore -> {
                LargeTitle("Restore or verify", "Open an intact MP4Vault V2 video.", onBack = { if (!working) open(VaultStep.Home) })
                GlassPanel(Modifier.prismFx(fx)) {
                    PickerRow("Vault video", source, "Choose vault", working) { vaultPicker.launch(arrayOf("video/*", "application/octet-stream")) }
                    Password("Passphrase", pass, !working) { pass = it }
                    OutputRow(output, working) { chooseOutput = true }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        GlassButton("Restore", { restore(false) }, icon = R.drawable.ic_download, kind = ButtonKind.Primary,
                            enabled = !working && source != null && pass.isNotEmpty())
                        GlassButton("Verify only", { restore(true) }, icon = R.drawable.ic_shield, enabled = !working && source != null && pass.isNotEmpty())
                    }
                }
            }
            VaultStep.Scan -> {
                LargeTitle("Scan a folder", "Find MP4Vault videos on this phone.", onBack = { if (!working) open(VaultStep.Home) })
                GlassPanel {
                    PickerRow("Folder", scanTarget, "Choose folder", working) { scannerPicker.launch(null) }
                    ToggleRow("Include subfolders", null, recursive, { recursive = it })
                    GlassButton("Scan", ::scan, icon = R.drawable.ic_scan, kind = ButtonKind.Primary, enabled = !working && scanTarget != null)
                }
                results?.let { items ->
                    if (items.isEmpty()) EmptyState(R.drawable.ic_scan, "No vaults found", "Choose another folder or include subfolders.")
                    items.forEach { record ->
                        VaultRecordRow(record, onInfo = { inspect = record }, onRestore = { source = Uri.parse(record.uri); open(VaultStep.Restore) },
                            onRemember = { store.remember(record); toast.show(if (prefs.vaultHistory) "Added to vault history" else "Vault history is off in Settings") })
                    }
                }
            }
        }
        if (step != VaultStep.Home && (working || status.isNotBlank() || error.isNotBlank())) GlassPanel {
            if (working) GlassProgress(null)
            Note(status, if (!working) PrismColors.Success else PrismColors.Muted)
            Note(error, PrismColors.Fault)
            latest?.let { saved ->
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassButton("Open", { runCatching { GrabFiles.open(context, saved.uri, saved.name) }.onFailure { toast.show("No app can open this file.", error = true) } },
                        icon = R.drawable.ic_play)
                    GlassButton("Share", { runCatching { GrabFiles.open(context, saved.uri, saved.name, true) }.onFailure { toast.show("Couldn't share the file.", error = true) } })
                }
            }
        }
    }

    if (chooseOutput) DestinationDialog(output, { chooseOutput = false }, { model.output = it; chooseOutput = false })
    inspect?.let { record ->
        GlassDialog(onDismiss = { inspect = null }, title = "Vault details", actions = {
            GlassButton("Done", { inspect = null }, kind = ButtonKind.Primary)
        }) {
            PrismText(record.name, style = Prism.type.headline)
            Note("MP4Vault V2 · Backup ID ${record.backupId}")
            Note("Created ${record.date} · ${record.bytes} encrypted bytes")
        }
    }
}

/** Vault screen state that must survive switching tabs (see [VaultScreen]). */
internal class VaultModel : ViewModel() {
    var step by mutableStateOf(VaultStep.Home.name)
    var carrier by mutableStateOf<Uri?>(null)
    var payload by mutableStateOf<Uri?>(null)
    var folder by mutableStateOf(false)
    var source by mutableStateOf<Uri?>(null)
    var note by mutableStateOf("")
    var status by mutableStateOf("")
    var error by mutableStateOf("")
    var working by mutableStateOf(false)
    var recursive by mutableStateOf(true)
    var results by mutableStateOf<List<VaultRecord>?>(null)
    var latest by mutableStateOf<SavedFile?>(null)
    var scanTarget by mutableStateOf<Uri?>(null)
    /** Null means the save location from Settings. */
    var output by mutableStateOf<Destination?>(null)
}

@Composable
private fun VaultTile(title: String, detail: String, icon: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    Column(
        modifier.heightIn(min = 120.dp).prismClickable(depth = PrismMotion.PressDepthLarge, onClick = onClick).glass(shape, Prism.glass).padding(PrismSpace.l),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        PrismIcon(icon, null, size = 24.dp, tint = PrismColors.Silver)
        Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(title, style = Prism.type.headline)
            Note(detail)
        }
    }
}

@Composable
private fun PickerRow(title: String, value: Uri?, button: String, busy: Boolean, pick: () -> Unit) {
    val context = LocalContext.current
    val label = remember(value) { value?.let { runCatching { GrabFiles.fileName(context, it) }.getOrNull() } }
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp)) {
        PrismText(title, style = Prism.type.caption, color = PrismColors.Muted)
        GlassButton(label ?: button, pick, icon = R.drawable.ic_folder, enabled = !busy)
    }
}

@Composable
private fun OutputRow(output: Destination, working: Boolean, change: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
        Note("Saves to ${output.label}", modifier = Modifier.weight(1f))
        GlassButton("Change", change, kind = ButtonKind.Quiet, enabled = !working)
    }
}

@Composable
private fun Password(label: String, value: String, enabled: Boolean, onValue: (String) -> Unit) {
    GlassField(value, onValue, label = label, enabled = enabled, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultRecordRow(record: VaultRecord, onInfo: () -> Unit, onRestore: () -> Unit, onRemove: (() -> Unit)? = null,
    onRemember: (() -> Unit)? = null) {
    GlassPanel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            Box(Modifier.size(40.dp).glass(RoundedCornerShape(12.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_lock, null, size = 20.dp, tint = PrismColors.Silver)
            }
            PrismText(record.name, Modifier.weight(1f), style = Prism.type.headline, maxLines = 2)
            onRemove?.let { GlassIconButton(R.drawable.ic_close, "Remove from history", it, tint = PrismColors.Muted) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            GlassButton("Restore", onRestore)
            GlassButton("Details", onInfo, kind = ButtonKind.Quiet)
            onRemember?.let { GlassButton("Add to history", it) }
        }
    }
}
