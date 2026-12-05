package dev.nostafobic.prism

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.togetherWith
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
import dev.nostafobic.prism.design.CodeBoxes
import dev.nostafobic.prism.design.CopyButton
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChip
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.LiveBadge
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
import dev.nostafobic.prism.design.entrance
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
        setContent { dev.nostafobic.prism.AppLockGate {
            val store = remember { GrabStore.get(this) }
            val prefs by store.settings.collectAsState()
            val toast = remember { ToastState() }
            PrismTheme(glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur)), dark = prefs.dark) {
                dev.nostafobic.prism.design.PrismSystemBars()
                val insets = WindowInsets.safeDrawing.asPaddingValues()
                CompositionLocalProvider(LocalToast provides toast, LocalPagePadding provides PaddingValues(
                    start = PrismSpace.l, end = PrismSpace.l, top = insets.calculateTopPadding() + PrismSpace.l,
                    bottom = insets.calculateBottomPadding() + 96.dp)) {
                    Box(Modifier.fillMaxSize().prismField(true)) {
                        BroadcastStudio(onClose = ::finish)
                        GlassToastHost(toast, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(insets))
                    }
                }
            }
        } }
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
    // Screen cast (N-28)
    var mode by rememberSaveable { mutableStateOf(MODE_FILES) }
    var quality by rememberSaveable { mutableStateOf(CastQuality.Smooth.name) }
    var sound by rememberSaveable { mutableStateOf(false) }
    var codeWhenLive by remember { mutableStateOf(false) }
    val cast by ScreenCastService.state.collectAsState()
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenCastService.start(context, result.resultCode, data, title, requireCode, maxViewers.toInt(), CastQuality.of(quality), sound)
            fx.start()
            codeWhenLive = requireCode
        } else toast.show("Screen sharing was cancelled")
    }
    fun askScreen() {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        runCatching { consent.launch(manager.createScreenCaptureIntent()) }.onFailure { toast.show("This phone can't share its screen.", error = true) }
    }
    val soundPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) { sound = false; toast.show("Sound stays off. PRISM needs permission to capture what other apps play.") }
        askScreen()
    }
    fun startCast() {
        if (sound && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            soundPermission.launch(Manifest.permission.RECORD_AUDIO)
        else askScreen()
    }
    LaunchedEffect(broadcast?.id, codeWhenLive) {
        if (codeWhenLive && broadcast?.live == true) { codeWhenLive = false; if (broadcast.otpRequired) showCode = true }
    }

    // beta53 (owner): files can be added while the broadcast is on.
    var adding by remember { mutableStateOf(false) }
    fun add(build: () -> List<BroadcastItem>) {
        val runtime = hub ?: return
        adding = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val items = build()
                    runtime.broadcast.add(items).also { launch(Dispatchers.IO) { BroadcastMedia.measure(context, items) } }
                }
            }.onSuccess { n ->
                fx.success()
                toast.show(when (n) { 0 -> "Those videos are already in the broadcast"; 1 -> "Added 1 video. Viewers see it in a moment"
                    else -> "Added $n videos. Viewers see them in a moment" })
            }.onFailure { toast.show(userError(it), error = true); fx.failure() }
            adding = false
        }
    }
    fun start(build: () -> List<BroadcastItem>) {
        if (hub?.broadcast?.current?.live == false) return add(build)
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
    // beta53 (owner): the picker shows videos only (some phones' pickers ignore a list of types, so it's the one type).
    val pickFiles = rememberLauncherForActivityResult(PickVideos()) { uris ->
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
        LargeTitle("Broadcast", "Stream your videos. Viewers open a link in their browser.", onBack = onClose)
        // beta53 (owner: the Hub felt static): the studio moves between its states (hub off, new broadcast, on air)
        // instead of swapping, and the panel that leaves keeps what it showed while it goes.
        val stage = when { hub == null -> 0; broadcast == null -> 1; else -> 2 }
        val kept = remember { mutableStateOf<Broadcast?>(null) }
        if (broadcast != null) kept.value = broadcast
        androidx.compose.animation.AnimatedContent(stage, transitionSpec = {
            val up = targetState > initialState
            (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 360f)) { if (up) it / 6 else -it / 10 } +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(240, delayMillis = 60)) +
                androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(320), initialScale = 0.97f)) togetherWith
                (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) +
                    androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(180), targetScale = 0.97f)) using
                androidx.compose.animation.SizeTransform(clip = false)
        }, label = "Broadcast studio") { shown ->
        val runtime = hub
        val broadcast = if (shown == 2) broadcast ?: kept.value else null
        Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.l)) {
        when {
            shown == 0 || runtime == null -> EmptyState(R.drawable.ic_hub, "Start the hub", "Broadcasting runs on the local hub.") {
                GlassButton("Start hub", { HubService.start(context) }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
            }
            broadcast == null -> GlassPanel(Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.card))) {
                SectionTitle("New broadcast")
                GlassSegmented(listOf(MODE_FILES to "Files", MODE_SCREEN to "Screen"), mode, { mode = it }, Modifier.fillMaxWidth())
                GlassField(title, { title = it.take(80) }, label = "Title", placeholder = if (mode == MODE_SCREEN) "My screen" else "Movie night")
                PrismText("Who can watch", style = Prism.type.caption, color = PrismColors.Muted)
                GlassSegmented(listOf(true to "With a code", false to "Everyone on Wi-Fi"), requireCode, { requireCode = it }, Modifier.fillMaxWidth())
                Note(if (requireCode) "Each viewer enters a 15-second, single-use code from this phone."
                    else "Anyone on this network who opens the link can watch, with no code. You see everyone and can remove them.",
                    if (requireCode) PrismColors.Muted else PrismColors.Caution)
                GlassSelect("Viewers at once", maxViewers, listOf("2", "4", "8", "16", "32").map { it to "Up to $it" }, { maxViewers = it })
                if (mode == MODE_SCREEN) {
                    GlassSelect("Quality", quality, CastQuality.entries.map { it.name to it.label }, { quality = it })
                    ToggleRow("Share sound", "What apps play: videos, music, games. Never your microphone.", sound, { sound = it })
                    ScreenCaster.lastError.takeIf { it.isNotBlank() && cast == null }?.let { Note(it, PrismColors.Fault) }
                    GlassButton("Share my screen", ::startCast, icon = R.drawable.ic_cast, kind = ButtonKind.Primary,
                        enabled = runtime.tls != null, modifier = Modifier.fillMaxWidth())
                    Note("Android asks before sharing starts and shows a sharing indicator the whole time. Notifications and passwords may be visible to viewers.")
                } else {
                    if (preparing) { GlassProgress(null); Note("Reading files…") }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        GlassButton("Choose videos", { pickFiles.launch(arrayOf("video/*")) },
                            icon = R.drawable.ic_play, kind = ButtonKind.Primary, enabled = !preparing && runtime.tls != null)
                        GlassButton("Choose a folder", { pickFolder.launch(null) }, icon = R.drawable.ic_folder, enabled = !preparing && runtime.tls != null)
                    }
                    Note("Videos stream straight from your storage; nothing is copied. Viewers can pick the audio language and subtitles inside a video, or a matching .srt next to it in a chosen folder.")
                }
            }
            else -> {
                GlassPanel(Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.card))) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        if (broadcast.live) LiveBadge() else StatusDot(PrismColors.Mint)
                        PrismText(broadcast.title, Modifier.weight(1f), style = Prism.type.title, maxLines = 2)
                        if (!broadcast.live) GlassChip("${broadcast.items.size} files")
                    }
                    broadcast.screen?.let { feed -> CastStats(feed, cast, tick) }
                    Note(if (broadcast.otpRequired) "Viewers need a code from this phone." else "Anyone on this network with the link can watch.")
                    runtime.urls.forEach { base ->
                        // The hub's certificate fingerprint rides in the link's #fragment (never sent to the server), so the
                        // PRISM app on a friend's phone can check it is this phone without asking (N-44); browsers ignore it.
                        val link = "$base/b/${broadcast.id}" + (runtime.tls?.fingerprint?.let { "#ca=" + HubTrust.plainHex(it) } ?: "")
                        PrismText(link, style = Prism.type.callout, color = PrismColors.Silver)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                            GlassButton("QR", { qr = link }, icon = R.drawable.ic_scan)
                            CopyButton(link, label = "Copy link")
                            GlassButton("Share link", {
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, link), "Share broadcast link"))
                            }, icon = R.drawable.ic_link)
                        }
                    }
                    if (runtime.urls.isEmpty()) Note("Connect to Wi-Fi or turn on this phone's hotspot so viewers can reach this phone.", PrismColors.Caution)
                    // beta53 (owner): more videos while it's on.
                    if (!broadcast.live) {
                        if (adding) { GlassProgress(null); Note("Adding videos…") }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                            GlassButton("Add videos", { pickFiles.launch(arrayOf("video/*")) }, icon = R.drawable.ic_play, enabled = !adding)
                            GlassButton("Add folder", { pickFolder.launch(null) }, icon = R.drawable.ic_folder, enabled = !adding)
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                        if (broadcast.otpRequired) GlassButton("Show viewer code", { showCode = true }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
                        GlassButton(if (broadcast.live) "Stop sharing" else "Stop broadcast", { confirmStop = true }, kind = ButtonKind.Danger,
                            icon = if (broadcast.live) R.drawable.ic_stop else null)
                    }
                }
                GlassPanel {
                    val now = System.currentTimeMillis()
                    SectionTitle("Viewers", "${viewers.count { now - it.lastSeen < BroadcastHub.PRESENCE_MS }} watching · up to ${broadcast.maxViewers}")
                    if (viewers.isEmpty()) Note("Nobody has joined yet.")
                    viewers.forEach { v ->
                        val active = now - v.lastSeen < BroadcastHub.PRESENCE_MS
                        val playing = if (v.watching == HubHttp.LIVE_WATCHING) "your screen" else broadcast.items.firstOrNull { it.id == v.watching }?.name
                        // beta53: a viewer who joins slides in; the dot changes colour smoothly when they come and go.
                        Row(Modifier.entrance(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                            dev.nostafobic.prism.design.StateDot(if (active) PrismColors.Mint else PrismColors.Faint, active)
                            Column(Modifier.weight(1f)) {
                                PrismText(v.name, style = Prism.type.body)
                                Note(when {
                                    playing != null -> if (broadcast.live) "Watching $playing" else "Playing $playing"
                                    !active -> "Away"
                                    broadcast.live -> "Joining"
                                    else -> "Browsing"
                                })
                            }
                            GlassButton("Remove", { runtime.broadcast.remove(v.id); toast.show("${v.name} removed") }, kind = ButtonKind.Quiet)
                        }
                        GlassDivider()
                    }
                }
                if (!broadcast.live) PartyPanel(runtime.broadcast, broadcast, tick)
                Note(if (broadcast.live) "You can leave PRISM and use any app: viewers see it live until you stop sharing."
                    else "You can leave this screen or lock the phone; the broadcast keeps running until you stop it.")
            }
        }
        }
        }
    }

    val active = broadcast
    if (showCode && active != null && hub != null) ViewerCodeSheet(hub!!.broadcast, hub!!.access, active) { showCode = false }
    if (confirmStop) GlassDialog(onDismiss = { confirmStop = false }, title = if (broadcast?.live == true) "Stop sharing your screen?" else "Stop broadcast?", actions = {
        GlassButton("Keep going", { confirmStop = false }, kind = ButtonKind.Quiet)
        GlassButton("Stop", {
            if (broadcast?.live == true) ScreenCastService.stop(context)
            hub?.broadcast?.stop(); confirmStop = false; toast.show(if (broadcast?.live == true) "Screen sharing stopped" else "Broadcast stopped")
        }, kind = ButtonKind.Danger)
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
    GlassPanel(Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.card))) {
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
            // The thumb follows the finger; everyone jumps once, when it's let go (beta11: it used to seek on every move
            // and snap back to the old position between the hub's updates).
            var dragging by remember { mutableStateOf<Float?>(null) }
            if (duration > 0) GlassSlider(dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f), { dragging = it }, "Party position",
                onRelease = { dragging?.let { hub.controlParty(seekMs = (it * duration).toLong()) }; dragging = null })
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
        Note("Read this to one viewer. It works once and lasts 30 seconds; a new one appears automatically.")
        if (current == null) Note("Code cancelled. Close and reopen to make a new one.", PrismColors.Caution)
        else {
            val left = kotlin.math.ceil(current.remaining(now) / 1000.0).toLong()
            CodeBoxes(current.code, Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.control)))
            CopyButton(current.code, Modifier.fillMaxWidth(), label = "Copy code")
            GlassProgress((current.remaining(now).toFloat() / current.ttlMs).coerceIn(0f, 1f))
            Note("${left}s left" + if (joined > 0) " · $joined joined while open" else "", PrismColors.Mint)
        }
    }
}

private const val MODE_FILES = "files"

/**
 * Picks videos (beta53). The stock contract always asks for any type plus a list of wanted types, which some phones'
 * pickers (HyperOS, the owner's) ignore and show every file; this asks for the one type, video, as the intent's own type.
 */
private class PickVideos : ActivityResultContracts.OpenMultipleDocuments() {
    override fun createIntent(context: android.content.Context, input: Array<String>): Intent =
        super.createIntent(context, input).setType("video/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/*"))
}
private const val MODE_SCREEN = "screen"

/** Live numbers for a screen cast: picture size, frames per second, bit rate and sound. */
@Composable
private fun CastStats(feed: ScreenFeed, cast: ScreenCastService.Live?, tick: Int) {
    var last by remember { mutableStateOf(Triple(feed.framesOut.get(), feed.bytesOut.get(), System.currentTimeMillis())) }
    var rate by remember { mutableStateOf(0f to 0f) }
    LaunchedEffect(tick) {
        val now = System.currentTimeMillis()
        val (frames, bytes, at) = last
        val seconds = ((now - at) / 1000f).coerceAtLeast(0.25f)
        rate = (feed.framesOut.get() - frames) / seconds to (feed.bytesOut.get() - bytes) * 8 / seconds / 1_000_000f
        last = Triple(feed.framesOut.get(), feed.bytesOut.get(), now)
    }
    val info = feed.videoInfo
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        GlassChip(if (info == null) "Starting…" else "${info.width}×${info.height}")
        GlassChip("%.0f fps".format(rate.first))
        GlassChip("%.1f Mbps".format(rate.second))
        GlassChip(if (feed.audio) "Sound on" else "No sound")
        cast?.let { GlassChip(it.quality.label) }
    }
}
