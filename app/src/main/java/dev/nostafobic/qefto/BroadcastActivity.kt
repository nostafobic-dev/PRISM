package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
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
import dev.nostafobic.qefto.design.ComingRows
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChip
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.LiveBadge
import dev.nostafobic.qefto.design.GlassSelect
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassSlider
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.StatusDot
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.qeftoFx
import dev.nostafobic.qefto.design.rememberGlassQuality
import dev.nostafobic.qefto.design.rememberQeftoFx
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.LocalPageHeader
import dev.nostafobic.qefto.ui.shell.LocalPagePadding
import dev.nostafobic.qefto.ui.shell.LocalShellBars
import dev.nostafobic.qefto.ui.shell.ShellBars
import dev.nostafobic.qefto.design.LocalPullBottomInset
import dev.nostafobic.qefto.design.rememberLast
import dev.nostafobic.qefto.design.resting
import dev.nostafobic.qefto.ui.shell.QeftoPage
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.StatusTone
import dev.nostafobic.qefto.design.Unfold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Native broadcast studio (audit F-12). Streams media files to viewers on the same network; leaving
 * this screen or locking the phone keeps the broadcast running. Only Stop ends it.
 */
class BroadcastActivity : ComponentActivity() {
    /** beta89: where each touch lands, so a dialog or menu it opens grows from there ([dev.nostafobic.qefto.design.TapOrigin]). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) dev.nostafobic.qefto.design.TapOrigin.down(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 2.1.0 (N-341): opened on its own (a share, a notice), it starts the effect level's engine too.
        EffectQuality.install(this)
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent { dev.nostafobic.qefto.AppLockGate {
            val store = remember { GrabStore.get(this) }
            val prefs by store.settings.collectAsState()
            val toast = remember { ToastState() }
            QeftoTheme(glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur)), look = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                dev.nostafobic.qefto.design.QeftoSystemBars()
                val insets = WindowInsets.safeDrawing.asPaddingValues()
                // N-402: the videos' page puts its bar here; there's no frame around the studio to show it.
                val bars = remember { ShellBars() }
                CompositionLocalProvider(LocalToast provides toast, LocalShellBars provides bars, LocalPullBottomInset provides insets.calculateBottomPadding() + QeftoSpace.l, LocalPagePadding provides PaddingValues(
                    start = QeftoSpace.l, end = QeftoSpace.l, top = insets.calculateTopPadding() + QeftoSpace.l,
                    bottom = insets.calculateBottomPadding() + 96.dp)) {
                    // rc21: the studio's see-through cards get the field's frosted texture under them (FrostedField).
                    val frosted = remember { dev.nostafobic.qefto.design.FrostedField() }
                    Box(Modifier.fillMaxSize().qeftoBackdrop(frosted)) {
                        CompositionLocalProvider(dev.nostafobic.qefto.design.LocalFrostedField provides frosted) { BroadcastStudio(onClose = ::finish) }
                        androidx.compose.animation.AnimatedContent(bars.bottom, Modifier.align(Alignment.BottomCenter).padding(bottom = insets.calculateBottomPadding())
                            .padding(horizontal = QeftoSpace.l, vertical = QeftoSpace.m).fillMaxWidth(), transitionSpec = {
                            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 420f)) { it } togetherWith
                                androidx.compose.animation.slideOutVertically { it } using androidx.compose.animation.SizeTransform(clip = false)
                        }, label = "Studio's bar") { bar -> bar?.invoke() }
                        IncomingFiles()
                        GlassToastHost(toast, Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(insets))
                    }
                }
            }
        } }
    }
}

/** The studio: this activity, and the Hub side's Broadcast › Go live (beta59), where it has no back button. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BroadcastStudio(onClose: (() -> Unit)?) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    // 2.1.1 (N-404): this phone's own hub, or the one it joined: it can broadcast on either.
    val hub = Casting.place()
    val everyone by Sharing.everyone.collectAsState()
    // Poll the small live state while visible; the broadcast itself lives in HubService.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); tick++ } }
    // 2.1.0 (373): the screen share says Starting and Stopping from the tap; so does a broadcast of files that's stopped.
    val castTurn by ScreenCastService.turn.collectAsState()
    var closing by remember { mutableStateOf(false) }
    val turn = castTurn ?: if (closing) CastTurn.Stopping else null
    val broadcast = remember(hub, tick, turn) { hub?.broadcast?.current }
    val viewers = remember(hub, tick, turn) { hub?.broadcast?.viewers().orEmpty() }
    var title by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var maxViewers by rememberSaveable { mutableStateOf("8") }
    var preparing by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    val fx = rememberQeftoFx()
    // Screen cast (N-28)
    var mode by rememberSaveable { mutableStateOf(MODE_FILES) }
    var quality by rememberSaveable { mutableStateOf(CastQuality.Smooth.name) }
    var sound by rememberSaveable { mutableStateOf(false) }
    val cast by ScreenCastService.state.collectAsState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(turn) { if (turn != null) { focus.clearFocus(); confirmStop = false } }
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val place = Casting.now
            scope.launch {
                // A joined phone opens its way to the others first.
                runCatching { place?.prepare(); ScreenCastService.start(context, result.resultCode, data, title, maxViewers.toInt(), CastQuality.of(quality), sound, password) }
                    .onSuccess { fx.start() }.onFailure { toast.show(told(userError(it)), error = true); fx.failure() }
            }
        } else toast.show(tr("Screen sharing was cancelled"))
    }
    fun askScreen() {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        runCatching { consent.launch(manager.createScreenCaptureIntent()) }.onFailure { toast.show(tr("This phone can't share its screen."), error = true) }
    }
    val soundPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) { sound = false; toast.show(tr("Sound stays off. Qefto needs permission to capture what other apps play.")) }
        askScreen()
    }
    fun startCast() {
        if (sound && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            soundPermission.launch(Manifest.permission.RECORD_AUDIO)
        else askScreen()
    }

    // 2.1.1 (N-400, owner: "I need to restart the whole broadcast just to remove a video file"): these go, the rest stay on.
    // N-402: several at once, ticked on their own page. False when they're all of them: then it asks to stop the broadcast.
    fun take(ids: Set<String>): Boolean {
        val runtime = hub ?: return false
        val items = runtime.broadcast.current?.items.orEmpty()
        val out = items.filter { it.id in ids }
        if (out.isEmpty()) return true
        if (out.size == items.size) { confirmStop = true; return false }
        val watching = viewers.count { v -> out.any { it.id == v.watching } }
        val party = out.any { it.id == runtime.broadcast.party?.itemId }
        scope.launch {
            withContext(Dispatchers.IO) { out.forEach { runtime.broadcast.take(it.id) } }
            // Shown at once, not at the next look.
            tick++; runtime.changed()
            toast.show(takenWords(out.size, watching, party))
        }
        return true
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
                tick++
                // N-354: the card-wide success sweep is gone (a send-like button's now); its buzz stays.
                fx.confirm()
                toast.show(when (n) { 0 -> tr("Those videos are already in the broadcast"); 1 -> tr("Added 1 video. Viewers see it in a moment")
                    else -> tr("Added {} videos. Viewers see them in a moment", n) })
            }.onFailure { toast.show(told(userError(it)), error = true); fx.failure() }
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
                    runtime.prepare()
                    runtime.broadcast.start(title, items, maxViewers.toInt(), password).also {
                        launch(Dispatchers.IO) { BroadcastMedia.measure(context, items) }
                    }
                }
            }.onSuccess { runtime.changed(); CastService.start(context); tick++; fx.confirm() }
                .onFailure { toast.show(told(userError(it)), error = true); fx.failure() }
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

    // 2.1.1 (N-402): the videos have a page of their own, one tap in, which goes with the broadcast.
    var listing by rememberSaveable { mutableStateOf(false) }
    val files = rememberLast(broadcast?.takeIf { !it.live })
    LaunchedEffect(broadcast == null) { if (broadcast == null) listing = false }
    dev.nostafobic.qefto.design.PageSwitch(listing && broadcast?.live == false, label = "Broadcast's videos", forward = { _, to -> to }) { list ->
    if (list && files != null) CompositionLocalProvider(LocalPageHeader provides null) {
        OnAirVideos(remember(tick, files) { files.items }, viewers, adding, { pickFiles.launch(arrayOf("video/*")) }, { pickFolder.launch(null) }, ::take) { listing = false }
    } else QeftoPage {
        LargeTitle(tr("Broadcast"), onBack = onClose, intro = PageIntro("hub.broadcast", tr("Stream your videos or screen to the devices connected to this hub.")))
        // beta53 (owner: the Hub felt static): the studio moves between its states (hub off, new broadcast, on air)
        // instead of swapping, and the panel that leaves keeps what it showed while it goes.
        // 373: while it starts or stops the page stays as it is, dimmed under its first line, and changes once when that's done.
        val now = when { hub == null || !everyone -> 0; broadcast == null -> 1; else -> 2 }
        val held = remember { intArrayOf(now) }
        val stage = if (turn != null && now != 0) (if (turn == CastTurn.Starting) 1 else held[0]) else now
        held[0] = stage
        val kept = remember { mutableStateOf<OnAir?>(null) }
        if (broadcast != null && turn == null) kept.value = remember(broadcast, viewers, cast, tick) { OnAir(broadcast, viewers, cast, tick) }
        androidx.compose.animation.AnimatedContent(stage, transitionSpec = {
            val up = targetState > initialState
            (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 360f)) { if (up) it / 6 else -it / 10 } +
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(240, delayMillis = 60)) +
                androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(320), initialScale = 0.97f)) togetherWith
                (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) +
                    androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(180), targetScale = 0.97f)) using
                androidx.compose.animation.SizeTransform(clip = false)
        }, label = "Broadcast studio") { shown ->
        val runtime = hub
        val air = if (shown != 2) null else kept.value ?: broadcast?.let { OnAir(it, viewers, cast, tick) }
        val broadcast = air?.broadcast
        // The panel that leaves keeps its last line while it goes.
        val line = remember { arrayOfNulls<CastTurn>(1) }
        if (shown == stage) line[0] = turn
        val busy = line[0]
        // Its password, shown to tell someone.
        var wordShown by rememberSaveable(broadcast?.id) { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
        when {
            shown == 0 && !everyone -> EmptyState(R.drawable.ic_hub, tr("Update the hub's phone"), told(JoinedCast.OLD_HUB))
            shown == 0 || runtime == null -> EmptyState(R.drawable.ic_hub, tr("Start or join a hub"), tr("Devices on the same hub can watch. Start one on this phone, or join another phone's in the Hub tab.")) {
                StartHubButton()
            }
            broadcast == null -> GlassPanel(Modifier.qeftoFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.card))) {
                TurnLine(busy, { if (busy == CastTurn.Stopping) tr("Closing the screen share") else tr("Getting your screen ready") }) { SectionTitle(tr("New broadcast")) }
                Column(Modifier.resting(busy != null), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                GlassSegmented(listOf(MODE_FILES to tr("Files"), MODE_SCREEN to tr("Screen")), mode, { mode = it }, Modifier.fillMaxWidth())
                GlassField(title, { title = it.take(80) }, label = tr("Title"), placeholder = if (mode == MODE_SCREEN) tr("My screen") else tr("Movie night"))
                // beta69 (owner): no links or viewer codes; only devices connected to this hub can watch. 2.1.1 (N-404; the
                // owner's point 4): with a password, only those who know it.
                PasswordField(password, { password = it }, tr("Password, if you want one"), placeholder = trAs("None", tr("No password")))
                Note(if (password.isBlank()) tr("Without one, every device connected to the hub can watch. You see who does and can remove them.")
                    else tr("Tell it to the people you invite. Between Qefto phones it's never sent, not even to the hub; a browser has to send it."))
                GlassSelect(tr("Viewers at once"), maxViewers, listOf("2", "4", "8", "16", "32").map { it to tr("Up to {}", it.toInt()) }, { maxViewers = it })
                if (mode == MODE_SCREEN) {
                    GlassSelect(tr("Quality"), quality, CastQuality.entries.map { it.name to tr(it.label) }, { quality = it })
                    NoteUnder(told(ScreenCaster.lastError.takeIf { cast == null }.orEmpty())) {
                        ToggleRow(tr("Share sound"), tr("What apps play: videos, music, games. Never your microphone."), sound, { sound = it })
                    }
                    GlassButton(tr("Share my screen"), ::startCast, icon = R.drawable.ic_cast, kind = ButtonKind.Primary,
                        enabled = runtime.ready, modifier = Modifier.fillMaxWidth())
                    Note(tr("Android asks before sharing starts and shows a sharing indicator the whole time. Notifications and passwords may be visible to viewers."))
                } else {
                    // beta55 (owner): buttons share a row equally instead of wrapping at different widths. 373: what it's doing unfolds under them.
                    Unfold(preparing, above = {
                        ButtonRow {
                            GlassButton(tr("Videos"), { pickFiles.launch(arrayOf("video/*")) }, Modifier.weight(1f),
                                icon = R.drawable.ic_play, kind = ButtonKind.Primary, enabled = !preparing && runtime.ready)
                            GlassButton(tr("Folder"), { pickFolder.launch(null) }, Modifier.weight(1f), icon = R.drawable.ic_folder, enabled = !preparing && runtime.ready)
                        }
                    }) { GlassProgress(null); Note(tr("Reading files…")) }
                    Note(tr("Videos stream straight from your storage; nothing is copied. Viewers can pick the audio language and subtitles inside a video, or a matching .srt next to it in a chosen folder."))
                }
                }
            }
            else -> {
                GlassPanel(Modifier.qeftoFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.card))) {
                    TurnLine(busy, { when (val n = air.watching()) { 0 -> if (broadcast.live) tr("Closing the screen share") else tr("Closing the broadcast"); 1 -> tr("Disconnecting 1 viewer"); else -> tr("Disconnecting {} viewers", n) } }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                            if (broadcast.live) LiveBadge() else StatusDot(QeftoColors.Mint)
                            QeftoText(broadcast.title, Modifier.weight(1f), style = Qefto.type.title, maxLines = 2)
                            if (broadcast.locked) PasswordMark(wordShown) { wordShown = !wordShown }
                        }
                    }
                    Column(Modifier.resting(busy != null), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    broadcast.screen?.let { feed -> CastStats(feed, air.cast, air.tick) }
                    NoteUnder(if (!runtime.reachable) tr("Connect to Wi-Fi or turn on this phone's hotspot so connected devices can reach this phone.") else "", StatusTone.Warning) {
                        Unfold(wordShown && broadcast.locked, gap = QeftoSpace.xs, above = {
                            Note(if (broadcast.locked) tr("Devices on this hub see it in Watch and need the password to open it.") else tr("Devices connected to this hub see it in their Broadcast tab and can join from there."))
                        }) { QeftoText(broadcast.password, style = Qefto.type.headline) }
                    }
                    GlassButton(tr("Stop"), { confirmStop = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, icon = R.drawable.ic_stop)
                    }
                }
                if (!broadcast.live) Box(Modifier.resting(busy != null)) { OnAirCard(remember(air.tick, broadcast) { broadcast.items }, air.viewers) { listing = true } }
                GlassPanel(Modifier.resting(busy != null)) {
                    val now = air.at
                    SectionTitle(tr("Viewers"), tr("{} watching · up to {}", air.watching(), broadcast.maxViewers))
                    ComingRows(air.viewers, key = { it.id }, empty = { Note(tr("Nobody has joined yet.")) }) { v ->
                        val active = now - v.lastSeen < BroadcastHub.PRESENCE_MS
                        val screen = v.watching == HubHttp.LIVE_WATCHING
                        val playing = if (screen) "" else broadcast.items.firstOrNull { it.id == v.watching }?.name
                        // beta53: the dot changes colour smoothly when they come and go.
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                            dev.nostafobic.qefto.design.StateDot(if (active) QeftoColors.Mint else QeftoColors.Faint, active)
                            Column(Modifier.weight(1f)) {
                                QeftoText(v.name, style = Qefto.type.body)
                                Note(when {
                                    screen -> tr("Watching your screen")
                                    playing != null -> if (broadcast.live) tr("Watching {}", playing) else tr("Playing {}", playing)
                                    !active -> tr("Away")
                                    broadcast.live -> tr("Joining")
                                    else -> tr("Browsing")
                                })
                            }
                            GlassButton(tr("Remove"), { runtime.broadcast.remove(v.id); toast.show(tr("{} removed", v.name)) }, icon = dev.nostafobic.qefto.R.drawable.ic_trash, kind = ButtonKind.Danger)
                        }
                    }
                }
                if (!broadcast.live) Box(Modifier.resting(busy != null)) { PartyPanel(runtime.broadcast, broadcast, air.tick) }
                Note(if (broadcast.live) tr("You can leave Qefto and use any app: viewers see it live until you stop sharing.")
                    else tr("You can leave this screen or lock the phone; the broadcast keeps running until you stop it."))
            }
        }
        }
        }
    }
    }

    if (confirmStop) GlassDialog(onDismiss = { confirmStop = false }, title = if (broadcast?.live == true) tr("Stop sharing your screen?") else tr("Stop broadcast?"), actions = {
        GlassButton(tr("Keep going"), { confirmStop = false }, icon = dev.nostafobic.qefto.R.drawable.ic_check, kind = ButtonKind.Quiet)
        GlassButton(tr("Stop"), {
            val screen = broadcast?.live == true
            val running = hub?.broadcast
            confirmStop = false
            if (screen) ScreenCastService.stop(context) else closing = true
            // Undispatched: a broadcast that was told to stop stops, even if the page is left at once.
            scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                // 373: said once it has stopped; until then the page says Stopping.
                if (screen) ScreenCastService.turn.first { it == null }
                else { withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { launch { delay(HubService.HOLD_MS) }; running?.stop(); hub?.changed() }; closing = false; password = "" }
                toast.show(if (screen) tr("Screen sharing stopped") else tr("Broadcast stopped"))
            }
        }, icon = dev.nostafobic.qefto.R.drawable.ic_stop, kind = ButtonKind.Danger)
    }) { Note(tr("Every viewer is disconnected at once.")) }
}

/**
 * Watch party: this phone is the remote. Every viewer's player follows the chosen item, play/pause
 * and position; viewers can step out of sync on their side.
 */
@Composable
private fun PartyPanel(hub: BroadcastHub, broadcast: Broadcast, tick: Int) {
    val party = remember(tick, hub.party) { hub.party }
    var choice by remember(broadcast.id) { mutableStateOf(broadcast.items.firstOrNull { !it.audio }?.id ?: broadcast.items.first().id) }
    val fx = rememberQeftoFx()
    GlassPanel(Modifier.qeftoFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.card))) {
        SectionTitle(tr("Watch party"), tr("Everyone plays the same file at the same moment. You control it from here."))
        if (party == null) {
            GlassSelect(tr("File"), choice, broadcast.items.take(500).map { it.id to (if (it.folder.isBlank()) it.name else "${it.folder}/${it.name}") }, { choice = it })
            GlassButton(tr("Start watch party"), { hub.startParty(choice); fx.start() }, icon = R.drawable.ic_party, kind = ButtonKind.Primary)
        } else {
            val item = runCatching { broadcast.item(party.itemId) }.getOrNull()
            val now = System.currentTimeMillis()
            val position = party.position(now)
            val duration = item?.durationMs ?: 0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                StatusDot(if (party.playing) QeftoColors.Mint else QeftoColors.Caution)
                QeftoText(item?.name.orEmpty(), Modifier.weight(1f), style = Qefto.type.headline, maxLines = 2)
            }
            // The thumb follows the finger; everyone jumps once, when it's let go (beta11: it used to seek on every move
            // and snap back to the old position between the hub's updates).
            var dragging by remember { mutableStateOf<Float?>(null) }
            if (duration > 0) GlassSlider(dragging ?: (position.toFloat() / duration).coerceIn(0f, 1f), { dragging = it }, tr("Party position"),
                onRelease = { dragging?.let { hub.controlParty(seekMs = (it * duration).toLong()) }; dragging = null })
            Note(num(clock(position) + if (duration > 0) " / ${clock(duration)}" else ""))
            ButtonRow {
                GlassButton(num("−10"), { hub.controlParty(seekMs = (position - 10_000).coerceAtLeast(0)) }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_back10, kind = ButtonKind.Secondary)
                GlassButton(if (party.playing) tr("Pause") else tr("Play"), { hub.controlParty(playing = !party.playing) }, Modifier.weight(1.4f),
                    icon = if (party.playing) null else R.drawable.ic_play, kind = ButtonKind.Primary)
                GlassButton(num("+10"), { hub.controlParty(seekMs = position + 10_000) }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_fwd10, kind = ButtonKind.Secondary)
                GlassButton(tr("End"), { hub.stopParty() }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_stop, kind = ButtonKind.Danger)
            }
            GlassSelect(tr("Switch file"), party.itemId, broadcast.items.take(500).map { it.id to it.name }, { hub.startParty(it) })
        }
    }
}

/** What the studio shows of a running broadcast, as it was last looked at; it stays so while the broadcast stops. */
private class OnAir(val broadcast: Broadcast, val viewers: List<BroadcastViewer>, val cast: ScreenCastService.Live?, val tick: Int) {
    val at = System.currentTimeMillis()
    fun watching() = viewers.count { at - it.lastSeen < BroadcastHub.PRESENCE_MS }
}

/**
 * 2.1.0 (373): the first line of the studio's panel. While the broadcast starts or stops ([turn]) the sign and the words
 * take [calm]'s place, as on the Hub page: they roll in, and [calm] comes back the same way. [line]: what's being done.
 */
@Composable
private fun TurnLine(turn: CastTurn?, line: () -> String, calm: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedContent(turn, Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.CenterStart, transitionSpec = {
        (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 420f)) { it / 3 } +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, delayMillis = 40))) togetherWith
            (androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(160)) { -it / 4 } +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))) using androidx.compose.animation.SizeTransform(clip = false)
    }, label = "Broadcast turn") { now ->
        if (now == null) calm()
        else Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            CastSign(if (now == CastTurn.Starting) HubLight.Starting else HubLight.Stopping)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText(if (now == CastTurn.Starting) tr("Starting…") else tr("Stopping…"), style = Qefto.type.headline)
                Note(line())
            }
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
    FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        GlassChip(if (info == null) tr("Starting…") else num("${info.width}×${info.height}"))
        GlassChip(num("%.0f fps".format(rate.first)))
        GlassChip(num("%.1f Mbps".format(rate.second)))
        GlassChip(if (feed.audio) tr("Sound on") else tr("No sound"))
        cast?.let { GlassChip(it.quality.label) }
    }
}
