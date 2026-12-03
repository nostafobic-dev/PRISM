package dev.nostafobic.prism

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChip
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassSlider
import dev.nostafobic.prism.design.GlassSurface
import dev.nostafobic.prism.design.GlassToastHost
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.StatusDot
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.ToggleRow
import dev.nostafobic.prism.design.prismField
import dev.nostafobic.prism.design.prismFx
import dev.nostafobic.prism.design.rememberGlassQuality
import dev.nostafobic.prism.design.rememberPrismFx
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.LocalPagePadding
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Native broadcast studio (audit F-12). Streams media files to viewers on the same network; leaving
 * this screen or locking the phone keeps the broadcast running. Only Stop ends it.
 */
class BroadcastActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            val store = remember { GrabStore.get(this) }
            val prefs by store.settings.collectAsState()
            val toast = remember { ToastState() }
            PrismTheme(spectrum = prefs.rgb, glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur))) {
                val insets = WindowInsets.safeDrawing.asPaddingValues()
                CompositionLocalProvider(LocalToast provides toast, LocalPagePadding provides PaddingValues(
                    start = PrismSpace.l, end = PrismSpace.l, top = insets.calculateTopPadding() + PrismSpace.l,
                    bottom = insets.calculateBottomPadding() + 96.dp)) {
                    Box(Modifier.fillMaxSize().prismField(prefs.rgb)) {
                        BroadcastStudio(onClose = ::finish)
                        GlassToastHost(toast, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(insets))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BroadcastStudio(onClose: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val hub by HubService.current.collectAsState()
    // Poll the small live state while visible; the broadcast itself lives in HubService.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    val broadcast = remember(hub, tick) { hub?.broadcast?.current }
    val viewers = remember(hub, tick) { hub?.broadcast?.viewers().orEmpty() }
    var title by rememberSaveable { mutableStateOf("") }
    var requireCode by rememberSaveable { mutableStateOf(true) }
    var maxViewers by rememberSaveable { mutableStateOf("8") }
    var preparing by remember { mutableStateOf(false) }
    var showCode by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf("") }
    val fx = rememberPrismFx()

    fun start(build: () -> List<BroadcastItem>) {
        val runtime = hub ?: return
        preparing = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val items = build()
                    runtime.broadcast.start(title, items, requireCode, maxViewers.toInt()).also {
                        launch(Dispatchers.IO) { BroadcastMedia.measure(context, items) }
                    }
                }
            }.onSuccess { fx.success(); if (requireCode) showCode = true }
                .onFailure { toast.show(userError(it), error = true); fx.failure() }
            preparing = false
        }
    }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            start { BroadcastMedia.fromFiles(context, uris) }
        }
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            start { BroadcastMedia.fromTree(context, uri) }
        }
    }

    PrismPage {
        LargeTitle("Broadcast", "Stream your video and audio files. Viewers open a link in their browser.", onBack = onClose)
        val runtime = hub
        when {
            runtime == null -> EmptyState(R.drawable.ic_hub, "Start the hub", "Broadcasting runs on the local hub.") {
                GlassButton("Start hub", { HubService.start(context) }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
            }
            broadcast == null -> GlassPanel(Modifier.prismFx(fx)) {
                SectionTitle("New broadcast")
                GlassField(title, { title = it.take(80) }, label = "Title", placeholder = "Movie night")
                ToggleRow("Require a viewer code", "Each viewer enters a 15-second, single-use code.", requireCode, { requireCode = it })
                GlassSelect("Viewers at once", maxViewers, listOf("2", "4", "8", "16", "32").map { it to "Up to $it" }, { maxViewers = it })
                if (preparing) { GlassProgress(null); Note("Reading files…") }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassButton("Choose files", { pickFiles.launch(arrayOf("video/*", "audio/*", "application/x-subrip", "text/vtt")) },
                        icon = R.drawable.ic_play, kind = ButtonKind.Primary, enabled = !preparing && runtime.tls != null)
                    GlassButton("Choose a folder", { pickFolder.launch(null) }, icon = R.drawable.ic_folder, enabled = !preparing && runtime.tls != null)
                }
                Note("Files stream straight from your storage; nothing is copied. Pick a matching .srt file to add subtitles.")
            }
            else -> {
                GlassPanel(Modifier.prismFx(fx)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        StatusDot(PrismColors.Mint)
                        PrismText(broadcast.title, Modifier.weight(1f), style = Prism.type.title, maxLines = 2)
                        GlassChip("${broadcast.items.size} files")
                    }
                    Note(if (broadcast.otpRequired) "Viewers need a code from this phone." else "Anyone on this network with the link can watch.")
                    runtime.urls.forEach { base ->
                        val link = "$base/b/${broadcast.id}"
                        SelectionContainer { PrismText(link, style = Prism.type.callout, color = PrismColors.Silver) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                            GlassButton("QR", { qr = link }, icon = R.drawable.ic_scan)
                            GlassButton("Share link", {
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, link), "Share broadcast link"))
                            }, icon = R.drawable.ic_link)
                        }
                    }
                    if (runtime.urls.isEmpty()) Note("Connect to Wi-Fi or use Nearby so viewers can reach this phone.", PrismColors.Caution)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        if (broadcast.otpRequired) GlassButton("Show viewer code", { showCode = true }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
                        GlassButton("Stop broadcast", { confirmStop = true }, kind = ButtonKind.Danger)
                    }
                }
                GlassPanel {
                    val now = System.currentTimeMillis()
                    SectionTitle("Viewers", "${viewers.count { now - it.lastSeen < BroadcastHub.PRESENCE_MS }} watching · up to ${broadcast.maxViewers}")
                    if (viewers.isEmpty()) Note("Nobody has joined yet.")
                    viewers.forEach { v ->
                        val active = now - v.lastSeen < BroadcastHub.PRESENCE_MS
                        val playing = broadcast.items.firstOrNull { it.id == v.watching }?.name
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                            StatusDot(if (active) PrismColors.Mint else PrismColors.Faint)
                            Column(Modifier.weight(1f)) {
                                PrismText(v.name, style = Prism.type.body)
                                Note(playing?.let { "Playing $it" } ?: if (active) "Browsing" else "Away")
                            }
                            GlassButton("Remove", { runtime.broadcast.remove(v.id); toast.show("${v.name} removed") }, kind = ButtonKind.Quiet)
                        }
                        GlassDivider()
                    }
                }
                PartyPanel(runtime.broadcast, broadcast, tick)
                Note("You can leave this screen or lock the phone; the broadcast keeps running until you stop it.")
            }
        }
    }

    val active = broadcast
    if (showCode && active != null && hub != null) ViewerCodeSheet(hub!!.broadcast, hub!!.access, active) { showCode = false }
    if (confirmStop) GlassDialog(onDismiss = { confirmStop = false }, title = "Stop broadcast?", actions = {
        GlassButton("Keep going", { confirmStop = false }, kind = ButtonKind.Quiet)
        GlassButton("Stop", { hub?.broadcast?.stop(); confirmStop = false; toast.show("Broadcast stopped") }, kind = ButtonKind.Danger)
    }) { Note("Every viewer is disconnected at once.") }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
}

/**
 * Watch party: this phone is the remote. Every viewer's player follows the chosen item, play/pause
 * and position; viewers can step out of sync on their side.
 */
@Composable
private fun PartyPanel(hub: BroadcastHub, broadcast: Broadcast, tick: Int) {
    val party = remember(tick, hub.party) { hub.party }
    var choice by remember(broadcast.id) { mutableStateOf(broadcast.items.firstOrNull { !it.audio }?.id ?: broadcast.items.first().id) }
    val fx = rememberPrismFx()
    GlassPanel(Modifier.prismFx(fx)) {
        SectionTitle("Watch party", "Everyone plays the same file at the same moment. You control it from here.")
        if (party == null) {
            GlassSelect("File", choice, broadcast.items.take(500).map { it.id to (if (it.folder.isBlank()) it.name else "${it.folder}/${it.name}") }, { choice = it })
            GlassButton("Start watch party", { hub.startParty(choice); fx.start() }, icon = R.drawable.ic_party, kind = ButtonKind.Primary)
        } else {
            val item = runCatching { broadcast.item(party.itemId) }.getOrNull()
            val now = System.currentTimeMillis()
            val position = party.position(now)
            val duration = item?.durationMs ?: 0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                StatusDot(if (party.playing) PrismColors.Mint else PrismColors.Caution)
                PrismText(item?.name.orEmpty(), Modifier.weight(1f), style = Prism.type.headline, maxLines = 2)
            }
            if (duration > 0) GlassSlider((position.toFloat() / duration).coerceIn(0f, 1f), { hub.controlParty(seekMs = (it * duration).toLong()) }, "Party position")
            Note(clock(position) + if (duration > 0) " / ${clock(duration)}" else "")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                GlassButton("−10", { hub.controlParty(seekMs = (position - 10_000).coerceAtLeast(0)) }, kind = ButtonKind.Quiet)
                GlassButton(if (party.playing) "Pause all" else "Play all", { hub.controlParty(playing = !party.playing) },
                    icon = if (party.playing) null else R.drawable.ic_play, kind = ButtonKind.Primary)
                GlassButton("+10", { hub.controlParty(seekMs = position + 10_000) }, kind = ButtonKind.Quiet)
                GlassButton("End party", { hub.stopParty() }, kind = ButtonKind.Danger)
            }
            GlassSelect("Switch file", party.itemId, broadcast.items.take(500).map { it.id to it.name }, { hub.startParty(it) })
        }
    }
}

/**
 * The viewer code sheet. While open, codes rotate: a fresh code appears when one expires (the old
 * one still works for 3 s) and right after a viewer uses one. Closing the sheet never cancels a code.
 */
@Composable
private fun ViewerCodeSheet(hub: BroadcastHub, access: HubAccess, broadcast: Broadcast, onClose: () -> Unit) {
    var ticket by remember { mutableStateOf(runCatching { hub.code() }.getOrNull()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var joined by remember { mutableIntStateOf(0) }
    val fx = rememberPrismFx()
    LaunchedEffect(broadcast.id) {
        while (true) {
            now = System.currentTimeMillis()
            val current = ticket
            if (current != null) when (access.status(hub.scope(broadcast.id), current.code)) {
                CodeStatus.Used -> { joined++; fx.success(); ticket = runCatching { hub.code() }.getOrNull() }
                CodeStatus.Expired -> ticket = runCatching { hub.code(rotate = true) }.getOrNull()
                else -> Unit
            }
            delay(250)
        }
    }
    val current = ticket
    GlassDialog(onDismiss = onClose, title = "Viewer code", actions = {
        GlassButton("Cancel code", { hub.cancelCode(); ticket = null }, kind = ButtonKind.Danger)
        GlassButton("Done", onClose, kind = ButtonKind.Primary)
    }) {
        Note("Read this to one viewer. It works once and lasts 15 seconds; a new one appears automatically.")
        if (current == null) Note("Code cancelled. Close and reopen to make a new one.", PrismColors.Caution)
        else {
            val left = kotlin.math.ceil(current.remaining(now) / 1000.0).toLong()
            GlassSurface(Modifier.fillMaxWidth().prismFx(fx), shape = RoundedCornerShape(22.dp)) {
                PrismText(current.code.chunked(4).joinToString(" "), Modifier.align(Alignment.Center),
                    style = Prism.type.largeTitle.copy(letterSpacing = 4.sp, fontWeight = FontWeight.SemiBold))
            }
            GlassProgress((current.remaining(now).toFloat() / current.ttlMs).coerceIn(0f, 1f))
            Note("${left}s left" + if (joined > 0) " · $joined joined while open" else "", PrismColors.Mint)
        }
    }
}
