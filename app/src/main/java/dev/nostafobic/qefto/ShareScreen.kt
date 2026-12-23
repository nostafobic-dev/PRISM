package dev.nostafobic.qefto

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import dev.nostafobic.qefto.design.SENT_HOLD_MS
import dev.nostafobic.qefto.design.qeftoFx
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassFab
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.StatusTone
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.glassShadow
import dev.nostafobic.qefto.design.rememberLast
import dev.nostafobic.qefto.files.AppBackup
import dev.nostafobic.qefto.files.Category
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.InstalledApp
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.LocalPageHeader
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.ui.shell.SubTabs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Hub › Share (beta59, owner): connect first (Hub tab), then Send and Receive. Send is a simple file explorer (kinds:
 * images, videos, documents, installed apps, APK files, and the phone's folders) with who to send to and each file's
 * progress; Receive lists what came in, with + to send files back while receiving.
 */

/** Share's views (beta94: the clipboard joined Send and Receive). */
private enum class ShareView { Send, Receive, Clipboard }

@Composable
internal fun ShareTab(go: (Destination) -> Unit, clipboard: @Composable () -> Unit = {}) {
    val room by Sharing.room.collectAsStateWithLifecycle()
    var shown by rememberSaveable { mutableStateOf(if (ShareNav.receive.value == true) ShareView.Receive else ShareView.Send) }
    // beta91: the top bar's transfer ring opens Share on the view that has the files moving.
    val asked by ShareNav.receive.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(asked) { asked?.let { shown = if (it) ShareView.Receive else ShareView.Send; ShareNav.receive.value = null } }
    // 2.0.1 part 5: the clipboard tip's Guide opens that view; seeing it retires the tip.
    val toClipboard by ShareNav.clipboard.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(toClipboard) { if (toClipboard) { shown = ShareView.Clipboard; ShareNav.clipboard.value = false } }
    val tipContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(shown) { if (shown == ShareView.Clipboard) Tips.used(tipContext, "clipboard") }
    if (room == null) { ConnectFirst(go); return }
    // rc8 (owner: "mark receive button too"): Receive gets a red dot while new files ask to come in (2.0.1 part 2: files
    // on their way show in the top bar's progress mark, not as dots).
    val book by TabDots.dots.collectAsStateWithLifecycle()
    Looking(DotSources.SHARE_RECEIVE, shown == ShareView.Receive)
    val dots = if (book.dot(DotSources.SHARE_RECEIVE)) setOf(ShareView.Receive) else emptySet()
    SubTabs(listOf(ShareView.Send to "Send", ShareView.Receive to "Receive", ShareView.Clipboard to "Clipboard"), shown, { shown = it }, dots) { view ->
        when (view) {
            ShareView.Send -> SendPage(null)
            ShareView.Receive -> ReceivePage()
            ShareView.Clipboard -> clipboard()
        }
    }
}

/** Shown in Share until this phone is in a hub's room: its own, or one it joined. */
@Composable
private fun ConnectFirst(go: (Destination) -> Unit) {
    QeftoPage {
        LargeTitle("Share", intro = PageIntro("share", "Send files to anyone connected to the hub, and get theirs."))
        EmptyState(R.drawable.ic_link, "Connect first",
            "Start this phone's hub, or join the hub on another phone, in the Hub tab. You pair once; after that, sending needs no code.") {
            GlassButton("Go to Hub", { go(Destination.Hub) }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Send
// ---------------------------------------------------------------------------------------------------------------------

/** Something picked in the explorer: a file or folder, or an installed app. */
private sealed interface Pick {
    val key: String
    data class OnPhone(val file: PhoneFile) : Pick { override val key get() = "f:" + file.path }
    data class App(val app: InstalledApp) : Pick { override val key get() = "a:" + app.pkg }
}

/** Where the explorer is: its kinds ("home"), a kind ("cat:Images", "apps") or a folder ("dir:/storage/…"). */
private const val HOME = "home"
private const val APPS = "apps"

private fun placeTitle(place: String) = when {
    place == APPS -> "Installed apps"
    place == "cat:Apks" -> "APK files"
    place.startsWith("cat:") -> Category.valueOf(place.removePrefix("cat:")).label
    place.startsWith("dir:") -> File(place.removePrefix("dir:")).let { if (it.path == PhoneFiles.root.path) "Phone storage" else it.name }
    else -> "Pick files"
}

private fun parentPlace(place: String): String {
    if (!place.startsWith("dir:")) return HOME
    val folder = File(place.removePrefix("dir:"))
    return if (folder.path == PhoneFiles.root.path) HOME else "dir:" + (folder.parentFile?.path ?: return HOME)
}

/** How deep a place is (the kinds 0, a kind or the phone's storage 1, each folder below one more): sets the slide's side. */
private fun placeDepth(place: String): Int = when {
    place == HOME -> 0
    place.startsWith("dir:") -> 1 + place.removePrefix("dir:").removePrefix(PhoneFiles.root.path).count { it == '/' }
    else -> 1
}

/**
 * The Send page: who to send to, what's being sent (live), and the explorer. Also opened from Receive's + ([onBack]
 * then leads back there).
 */
@Composable
private fun SendPage(onBack: (() -> Unit)?) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val devices by Sharing.devices.collectAsStateWithLifecycle()
    val outgoing by Sharing.outgoing.collectAsStateWithLifecycle()
    val trouble by Sharing.trouble.collectAsStateWithLifecycle()
    var to by rememberSaveable(stateSaver = SendTo.Saver) { mutableStateOf(SendTo()) }
    var choosing by remember { mutableStateOf(false) }
    val targets = to.devices(devices)
    var place by rememberSaveable { mutableStateOf(HOME) }
    val picks = remember { mutableStateMapOf<String, Pick>() }
    var granted by remember { mutableStateOf(PhoneFiles.granted) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { granted = PhoneFiles.granted; onPauseOrDispose { } }
    BackHandler(place != HOME) { place = parentPlace(place) }
    // N-356 (the owner: "Keep Share's Send bar until delivered"): the batches the last Send made, and whether the bar
    // still follows them. × hides it ([following] false) and keeps [sent], so the bar slides out as it was.
    var sent by rememberSaveable { mutableStateOf<List<Long>?>(null) }
    var following by rememberSaveable { mutableStateOf(false) }
    fun toggle(pick: Pick) {
        if (picks.remove(pick.key) != null) dev.nostafobic.qefto.design.QeftoHaptics.tick(view)
        else {
            // Picking something new while it's sending puts the plain Send bar back; the sending carries on in the list.
            sent = null; following = false
            picks[pick.key] = pick; dev.nostafobic.qefto.design.QeftoHaptics.select(view)
        }
    }
    val currentTargets by rememberUpdatedState(targets)
    fun send() {
        val list = picks.values.toList()
        val who = currentTargets
        if (who.isEmpty()) { toast.show("Choose who to send to", error = true); return }
        scope.launch {
            val shares = withContext(Dispatchers.IO) { list.flatMap { shareFiles(context, it) } }
            if (shares.isEmpty()) { toast.show("Those folders are empty", error = true); return@launch }
            // N-356: the bar says what happens now, and buzzes when it's delivered (not on the tap).
            val batches = Sharing.send(shares, who)
            if (batches.isNotEmpty()) { sent = batches; following = true }
            picks.clear()
        }
    }
    // While something is picked, the Send bar takes the tab bar's place; after Send it stays until the files are
    // delivered (N-356). One bar for both, so the shell doesn't slide one out and another in at the tap.
    val bars = dev.nostafobic.qefto.ui.shell.LocalShellBars.current
    val picking = picks.isNotEmpty()
    DisposableEffect(picking || following) {
        if (picking || following) bars.bottom = {
            val batches = sent
            if (batches == null || picks.isNotEmpty()) SendBar(picks.size, picks.values.toList(), currentTargets, clear = { picks.clear() }, send = ::send)
            else FollowingBar(batches, hide = { following = false })
        }
        onDispose { bars.bottom = null }
    }

    // rc6 (owner's item 10, N-251: "a page that changes slides in from its side", Send's kinds first): a kind or a folder
    // comes in from the right and going back comes in from the left, QEFTO's page motion as in Files. The title, the
    // switch, Send to and what's being sent stay still above it: the switch's view keeps its band ([outer], told by the
    // title) and each place pins its own band down to the end of Send to ([still]).
    val outer = dev.nostafobic.qefto.design.LocalHeaderPin.current
    dev.nostafobic.qefto.design.PageSwitch(place, label = "Send place", pinHeader = true,
        forward = { from, to -> placeDepth(to) >= placeDepth(from) }) { shown ->
        val still = dev.nostafobic.qefto.design.LocalHeaderPin.current
        val files by produceState<List<PhoneFile>?>(null, shown, granted) {
            value = null
            value = when {
                shown == HOME || shown == APPS -> emptyList()
                !granted -> emptyList()
                shown.startsWith("dir:") -> PhoneFiles.list(File(shown.removePrefix("dir:")), false, FileSort())
                else -> PhoneFiles.category(context, Category.valueOf(shown.removePrefix("cat:")), FileSort("date", true), false)
            }
        }
        val apps by produceState<List<InstalledApp>?>(null, shown == APPS) { if (shown == APPS) value = AppBackup.apps(context, false) }
        CompositionLocalProvider(dev.nostafobic.qefto.design.LocalHeaderPin provides outer) {
            QeftoLazyPage {
                item(key = "title") {
                    LargeTitle(if (onBack != null) "Send files" else "Share", onBack = onBack,
                        intro = if (onBack != null) PageIntro("share.sendBack", "Pick files to send back while you receive.")
                        else PageIntro("share.send", "Pick files, folders or apps, choose who gets them, and send."))
                }
                item(key = "to") {
                    // 373: what's being sent unfolds above the files and folds away again, as it last was.
                    val shownSends = rememberLast(outgoing.takeIf { it.isNotEmpty() }).orEmpty()
                    Column(Modifier.onGloballyPositioned { still?.header = it }) {
                        Unfold(outgoing.isNotEmpty(), gap = QeftoSpace.l, above = {
                            NoteUnder(trouble, StatusTone.Warning, QeftoSpace.l) {
                                if (devices.isEmpty()) GlassPanel {
                                    SectionTitle("Send to")
                                    Note("Nobody else is in the hub yet. Pair a device in the Hub tab; it shows here once it's connected.")
                                }
                                // 371: one line that opens the list ([SendToSheet]); it was a cloud of buttons in the hub's order.
                                else Tile("Send to", to.words(devices), R.drawable.ic_people, Modifier.fillMaxWidth(), wide = true) { choosing = true }
                            }
                        }) { SendingPanel(shownSends) }
                    }
                }
                item(key = "where") {
                    if (shown == HOME) PickerHome(granted, open = { place = it })
                    else Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                            GlassIconButton(R.drawable.ic_chevron_back, "Back", { place = parentPlace(shown) })
                            Column(Modifier.weight(1f)) {
                                QeftoText(placeTitle(shown), style = Qefto.type.title)
                                val count = if (shown == APPS) apps?.size else files?.size
                                Note(when {
                                    count == null -> "Loading…"
                                    shown.startsWith("dir:") -> "Tap a file to pick it. Hold a folder to send all of it."
                                    else -> "$count · tap to pick"
                                })
                            }
                        }
                        if (shown != APPS && !granted) WarningNote("Allow Qefto to see your files first (on the previous screen).")
                    }
                }
                // 374: rows stand in while the list is read, as in Files (it was a bar across the top that came and went, moving the rest).
                if (shown != HOME && (if (shown == APPS) apps == null else files == null)) cardSkeleton(8)
                else if (shown == APPS) cardItems(apps.orEmpty(), key = { "a:" + it.pkg }) { app ->
                    val pick = Pick.App(app)
                    ExplorerRow(app.label, listOf(app.version.takeIf { it.isNotBlank() }?.let { "v$it" }, Formatter.formatShortFileSize(context, app.size),
                        if (app.split) "in parts" else null).filterNotNull().joinToString(" · "), R.drawable.ic_apps, folder = false, selecting = true,
                        selected = pick.key in picks, onClick = { toggle(pick) }, thumbKey = app.pkg, thumb = { AppBackup.icon(context, app) })
                }
                else if (shown != HOME) cardItems(files.orEmpty(), key = { "f:" + it.path }) { file ->
                    val pick = Pick.OnPhone(file)
                    FileRow(file, starred = false, selecting = true, selected = pick.key in picks,
                        onClick = { if (file.folder) place = "dir:" + file.path else toggle(pick) }, backedUp = false,
                        onLongClick = if (file.folder) ({ toggle(pick) }) else null)
                }
            }
        }
    }
    if (choosing) SendToSheet(to, devices, close = { choosing = false }) { to = it }
}

/** The explorer's start: the kinds of things to send, and the phone's folders. */
@Composable
private fun PickerHome(granted: Boolean, open: (String) -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        GroupLabel("Pick files")
        if (!granted) GlassPanel {
            Note("To pick photos, videos, documents and folders, Android asks you to allow Qefto \"All files access\". Apps need nothing. Nothing leaves the phone until you send it.")
            GlassButton("Allow in Android settings", {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
        }
        val kinds = listOf(
            Triple("cat:Images", "Images", R.drawable.ic_image),
            Triple("cat:Videos", "Videos", R.drawable.ic_video),
            Triple("cat:Documents", "Documents", R.drawable.ic_doc),
            Triple(APPS, "Installed apps", R.drawable.ic_apps),
            Triple("cat:Apks", "APK files", R.drawable.ic_archive),
            Triple("dir:" + PhoneFiles.root.path, "Folders", R.drawable.ic_folder),
        )
        KindGrid(kinds.map { (key, title, icon) ->
            KindItem(title, when (key) { APPS -> "On this phone"; "cat:Apks" -> "Not installed"; else -> if (key.startsWith("dir:")) "Phone storage" else "Newest first" },
                icon) { open(key) }
        })
    }
}

/** The bar that takes the tab bar's place while files are picked: how many, how big, to whom, and Send. */
@Composable
private fun SendBar(count: Int, picks: List<Pick>, to: List<ShareDevice>, clear: () -> Unit, send: () -> Unit) {
    val context = LocalContext.current
    val bytes by produceState<Long?>(null, picks) {
        value = withContext(Dispatchers.IO) {
            picks.sumOf { p -> when (p) { is Pick.App -> p.app.size; is Pick.OnPhone -> if (p.file.folder) PhoneFiles.sizeOf(listOf(p.file.file)) else p.file.size } }
        }
    }
    SendBarPill {
        GlassIconButton(R.drawable.ic_close, "Clear the picks", clear)
        Column(Modifier.weight(1f)) {
            QeftoText("$count picked", style = Qefto.type.headline, maxLines = 1)
            Note(listOfNotNull(bytes?.let { Formatter.formatShortFileSize(context, it) },
                when (to.size) { 0 -> "nobody ticked"; 1 -> "to ${senderName(to.first().id, to.first().name)}"; else -> "to ${to.size} devices" }).joinToString(" · "))
        }
        GlassButton("Send", send, icon = R.drawable.ic_share, kind = ButtonKind.Primary, enabled = to.isNotEmpty())
    }
}

/** The Send bar's pill, 68 dp tall in the tab bar's place; [modifier] draws over its glass, under what's on it. */
@Composable
private fun SendBarPill(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(68.dp)
            // rc11.1: in glass themes the bar is see-through, so its shadow is drawn outside it only.
            .glassShadow(SendPill, 18.dp, 6.dp, Color(0x2E000000))
            .glass(SendPill, Qefto.glass, solid = dev.nostafobic.qefto.design.floatsSolid(), raised = false).then(modifier).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

private val SendPill = RoundedCornerShape(50)

/** N-356: the bar after Send, following [batches] in the Sending list until they're delivered. */
@Composable
private fun FollowingBar(batches: List<Long>, hide: () -> Unit) {
    val outgoing by Sharing.outgoing.collectAsStateWithLifecycle()
    val rows = outgoing.filter { it.batch in batches }
    val state = sendState(rows)
    val again = if (state.kind == SendKind.Partial || state.kind == SendKind.Failed)
        batches.filter { b -> Sharing.canRetry(rows.filter { it.batch == b }) } else emptyList()
    SendFollowBar(state, retry = if (again.isEmpty()) null else ({ again.forEach { Sharing.retry(it) } }), hide = hide)
}

/**
 * N-356 (the owner, 2026-12-21: "Keep Share's Send bar until delivered"): the Send bar once the files are on their way.
 * Sending: what's happening, a thin progress line along its bottom, Send not tappable. Sent (every device has them):
 * the sweep and the check with "Sent" on Send, then [hide] after [SENT_HOLD_MS]. Partial or Failed: the red shimmer
 * once, the reason, and Retry in Send's place ([retry], when anything can go again) until Retry or ×. Stopped from the
 * list: [hide] at once. × hides it in every state; sending carries on in the list.
 */
@Composable
internal fun SendFollowBar(state: SendState, retry: (() -> Unit)?, hide: () -> Unit) {
    val context = LocalContext.current
    val fx = dev.nostafobic.qefto.design.rememberQeftoFx()
    val sentFx = dev.nostafobic.qefto.design.rememberSentFx("Sent")
    val hideNow by rememberUpdatedState(hide)
    // Once per change of state, not on every progress step.
    LaunchedEffect(state.kind) {
        when (state.kind) {
            SendKind.Sent -> { sentFx.sent(keep = true); delay(SENT_HOLD_MS); hideNow() }
            SendKind.Partial, SendKind.Failed -> fx.failure()
            SendKind.Stopped -> hideNow()
            SendKind.Sending -> Unit
        }
    }
    val moving = state.kind == SendKind.Sending || state.kind == SendKind.Sent
    val target = if (state.kind == SendKind.Sent) 1f else state.progress
    val shown = animateFloatAsState(target, dev.nostafobic.qefto.design.progressSpring(target), label = "Sending")
    val track = QeftoColors.Well
    val mark = Qefto.palette.accent
    SendBarPill(
        Modifier
            // The progress line, read in draw: a step forward redraws it, nothing recomposes for it.
            .drawBehind {
                if (!moving) return@drawBehind
                val stroke = 3.dp.toPx()
                val y = size.height - 5.dp.toPx()
                val inset = size.height / 2
                val length = (size.width - inset * 2).coerceAtLeast(0f)
                val rtl = layoutDirection == LayoutDirection.Rtl
                fun at(f: Float) = Offset(if (rtl) size.width - inset - length * f else inset + length * f, y)
                drawLine(track, at(0f), at(1f), stroke, StrokeCap.Round)
                val p = minOf(shown.value, target)
                if (p > 0f) drawLine(mark, at(0f), at(p), stroke, StrokeCap.Round)
            }
            .qeftoFx(fx, SendPill),
    ) {
        GlassIconButton(R.drawable.ic_close, if (state.kind == SendKind.Sending) "Hide; sending carries on in the list" else "Hide", hide)
        Column(Modifier.weight(1f).semantics { if (state.kind == SendKind.Sending) progressBarRangeInfo = ProgressBarRangeInfo(state.progress, 0f..1f) }) {
            // On a narrow screen or with larger text the state line takes two lines (the device's name is what matters)
            // and the note gives way: the progress line still shows how far, the Sending list has the rest.
            var twoLines by remember(state.line) { mutableStateOf(false) }
            // TalkBack hears Waiting → Sending → Sent, or that it was declined.
            QeftoText(state.line, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Qefto.type.headline, maxLines = 2,
                onTextLayout = { twoLines = it.lineCount > 1 })
            val size = state.bytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }
            val what = listOfNotNull(filesWord(state.files), size).joinToString(" · ")
            if (!twoLines) when (state.kind) {
                // How far once bytes move; until then (waiting for a yes) what's going.
                SendKind.Sending -> Note(if (state.progress > 0f) listOfNotNull(size, "${(state.progress * 100).toInt()}%").joinToString(" · ") else what)
                SendKind.Partial, SendKind.Failed -> QeftoText(state.reason.ifBlank { what }, style = Qefto.type.callout,
                    color = if (state.reason.isBlank()) QeftoColors.Muted else QeftoColors.Fault, maxLines = 1)
                else -> Note(what)
            }
        }
        if (retry != null) GlassButton("Retry", retry, icon = R.drawable.ic_share, kind = ButtonKind.Primary)
        else if (moving) GlassButton("Send", {}, icon = R.drawable.ic_share, kind = ButtonKind.Primary, enabled = false, sent = sentFx)
    }
}

/** N-356: where the files the Send bar follows are. */
internal enum class SendKind { Sending, Sent, Partial, Failed, Stopped }

/**
 * N-356: what the Send bar says about the files it follows: [line] the state ("Sending 3 files to Pixel"), [reason] why
 * some didn't go (Partial and Failed; blank when the line says it all), [progress] 0–1 over the files still going and
 * done, [files] and [bytes] in all.
 */
internal data class SendState(val kind: SendKind, val line: String, val reason: String = "", val progress: Float = 0f,
    val files: Int = 0, val bytes: Long = 0)

private fun filesWord(n: Int) = if (n == 1) "1 file" else "$n files"

/**
 * N-356: the Send bar's state from the Sending list's [rows] for the files it follows (one per file and device), as a
 * pure function. Any still going: Sending ("Waiting for X to accept" while a device hasn't accepted any yet). None going: Sent
 * when every row is delivered; Partial when some are and some were declined or failed ("Sent to 1 of 2", the first
 * reason); Failed when none are ("Pixel declined", "Didn't reach Pixel" and the hub's reason); Stopped when the rest were
 * stopped from the list (or the rows were cleared): the bar just goes.
 */
internal fun sendState(rows: List<Sharing.Outgoing>): SendState {
    val files = rows.map { it.batch }.distinct().size
    val bytes = rows.distinctBy { it.batch }.sumOf { it.size.coerceAtLeast(0) }
    val devices = rows.map { it.to }.distinctBy { it.id }
    fun who(of: List<ShareDevice>) = of.singleOrNull()?.let { senderName(it.id, it.name) } ?: "${of.size} devices"
    if (rows.isEmpty()) return SendState(SendKind.Stopped, "Stopped")
    if (rows.any { it.phase.active }) {
        // As the hub mark counts it ([Sharing.Outgoing.share]), weighed by size when every size is known.
        val counted = rows.filter { it.phase.active || it.phase == Sharing.Phase.Done }
        val bySize = counted.all { it.size > 0 }
        val total = counted.sumOf { if (bySize) it.size.toDouble() else 1.0 }
        val progress = if (total > 0) (counted.sumOf { (if (bySize) it.size.toDouble() else 1.0) * it.share } / total).toFloat().coerceIn(0f, 1f) else 0f
        // A device waits for a yes until it has accepted anything (at first the offers aren't even made yet).
        fun started(row: Sharing.Outgoing) = row.phase == Sharing.Phase.Sending || row.phase == Sharing.Phase.Ready || row.phase == Sharing.Phase.Delivering ||
            row.phase == Sharing.Phase.Done || (row.phase == Sharing.Phase.Asking && !row.asking)
        val asking = devices.filter { d -> rows.filter { it.to.id == d.id }.let { mine -> mine.none(::started) && mine.any { it.phase.active } } }
        // 371: all that's left is a browser's owner tapping Save file.
        val left = rows.filter { it.phase.active }
        val line = when {
            asking.isNotEmpty() -> "Waiting for ${who(asking)} to accept"
            left.all { it.phase == Sharing.Phase.Ready } -> "Waiting for ${who(left.map { it.to }.distinctBy { it.id })} to save ${if (left.map { it.batch }.distinct().size == 1) "it" else "them"}"
            else -> "Sending ${filesWord(files)} to ${who(devices)}"
        }
        return SendState(SendKind.Sending, line, progress = progress, files = files, bytes = bytes)
    }
    val done = rows.filter { it.phase == Sharing.Phase.Done }
    if (done.size == rows.size) return SendState(SendKind.Sent, "Sent to ${who(devices)}", progress = 1f, files = files, bytes = bytes)
    val problem = rows.firstOrNull { it.phase == Sharing.Phase.Declined || it.phase == Sharing.Phase.Failed }
        ?: return SendState(SendKind.Stopped, "Stopped", files = files, bytes = bytes)
    val name = senderName(problem.to.id, problem.to.name)
    val who = if (problem.phase == Sharing.Phase.Declined) "$name declined" else "Didn't reach $name"
    // The hub's words, without their closing full stop on the one-line note.
    val why = if (problem.phase == Sharing.Phase.Failed) problem.message.trim().trimEnd('.') else ""
    if (done.isEmpty()) return SendState(SendKind.Failed, who, why, files = files, bytes = bytes)
    val reason = who + (why.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
    val whole = devices.filter { d -> rows.filter { it.to.id == d.id }.all { it.phase == Sharing.Phase.Done } }
    val line = when {
        devices.size == 1 -> "Sent ${done.size} of ${filesWord(rows.size)}"
        whole.isNotEmpty() -> "Sent to ${whole.size} of ${devices.size}"
        else -> "Partly sent"
    }
    return SendState(SendKind.Partial, line, reason, progress = 1f, files = files, bytes = bytes)
}

/** What's being sent: one row per file, with each recipient's progress, or that they declined. */
@Composable
private fun SendingPanel(outgoing: List<Sharing.Outgoing>) {
    val context = LocalContext.current
    val toast = dev.nostafobic.qefto.design.LocalToast.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0))
    GlassPanel {
        val active = outgoing.count { it.phase.active }
        // 374: a folder's files count one by one, up to [MOST_FILES]: the first [SENDING_FIRST], what's moving on top, then
        // more at a time (they were all made at once, as the playlist's rows were).
        val batches = outgoing.groupBy { it.batch }.entries.reversed()
        var most by rememberSaveable { mutableIntStateOf(SENDING_FIRST) }
        val shown = if (batches.size <= most) batches else batches.sortedBy { (_, rows) -> rows.none { it.phase.active && it.phase != Sharing.Phase.Waiting } }.take(most)
        SectionTitle("Sending", if (active > 0) "${batches.size} files · live" else "All done")
        shown.forEachIndexed { index, (batch, rows) -> androidx.compose.runtime.key(batch) {
            if (index > 0) GlassDivider()
            Column(Modifier.entrance(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    QeftoText(rows.first().name, Modifier.weight(1f), style = Qefto.type.body, maxLines = 2)
                    if (rows.all { it.phase == Sharing.Phase.Done }) dev.nostafobic.qefto.design.DrawnCheck(true, Modifier.size(22.dp), color = QeftoColors.Mint,
                        ink = QeftoColors.Background, label = "Delivered")
                    else if (rows.any { it.phase.active }) GlassButton("Stop", { Sharing.stop(batch) }, icon = dev.nostafobic.qefto.R.drawable.ic_stop, kind = ButtonKind.Danger)
                    // beta91 (owner: "Retry a failed transfer"): failed or stopped, it can go again from the start.
                    else if (Sharing.canRetry(rows)) GlassButton("Retry", {
                        if (!Sharing.retry(batch)) toast.show("That file was cleared. Pick it again to send it.")
                    }, icon = R.drawable.ic_share, kind = ButtonKind.Secondary)
                }
                rows.forEach { row ->
                    val who = senderName(row.to.id, row.to.name)
                    val (text, color) = when (row.phase) {
                        Sharing.Phase.Waiting -> "$who · waiting" to QeftoColors.Muted
                        Sharing.Phase.Asking -> "Waiting for $who to accept" to QeftoColors.Caution
                        Sharing.Phase.Sending -> "Sending to $who · ${size(row.done)} of ${size(row.size)}" to QeftoColors.Muted
                        // 371: a browser's yes isn't enough: its owner taps Save file on the page.
                        Sharing.Phase.Ready -> "Waiting for $who to tap Save file" to QeftoColors.Caution
                        Sharing.Phase.Delivering -> "$who is ${if (row.to.app) "receiving" else "saving"} it · ${size(row.done)} of ${size(row.size)}" to QeftoColors.Muted
                        Sharing.Phase.Done -> "Delivered to $who" to QeftoColors.Mint
                        Sharing.Phase.Declined -> "$who declined it" to QeftoColors.Fault
                        Sharing.Phase.Failed -> "$who · ${row.message}" to QeftoColors.Fault
                        Sharing.Phase.Stopped -> "$who · stopped" to QeftoColors.Muted
                    }
                    Note(text, color)
                    if (row.phase == Sharing.Phase.Sending || row.phase == Sharing.Phase.Delivering) {
                        GlassProgress(row.progress)
                        // beta84: speed and time left, as on the web page.
                        dev.nostafobic.qefto.design.TransferRateNote("out:${row.key}:${row.phase}", row.done, row.size)
                    }
                }
            }
        } }
        if (batches.size > most) GlassButton("Show ${minOf(SENDING_MORE, batches.size - most)} more · ${filesWord(batches.size - most)} below", { most += SENDING_MORE }, Modifier.fillMaxWidth())
        ButtonRow {
            if (outgoing.any { it.phase.active }) GlassButton("Stop all", { Sharing.stop() }, Modifier.weight(1f), icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
            if (outgoing.any { !it.phase.active }) GlassButton("Clear finished", Sharing::clearFinished, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_clean, kind = ButtonKind.Secondary)
        }
    }
}

/** 374: how many files [SendingPanel] lists at first, and adds at a time. */
private const val SENDING_FIRST = 20
private const val SENDING_MORE = 50

/** At most this many files go in one send (a folder's files count one by one). */
private const val MOST_FILES = 1000

/**
 * The files a pick sends: a file itself, a folder's files (its subfolders' too, not hidden ones), or an installed
 * app's APK (its split parts together as an .apks file), made once when it's first needed and deleted after.
 */
private fun shareFiles(context: android.content.Context, pick: Pick): List<ShareFile> = when (pick) {
    is Pick.OnPhone -> if (!pick.file.folder) listOf(ShareFile(pick.file.name, pick.file.size, PhoneFiles.mimeOf(pick.file.name)) { pick.file.file })
        else pick.file.file.walkTopDown().onEnter { !it.name.startsWith('.') }.filter { it.isFile && !it.name.startsWith('.') }.take(MOST_FILES)
            .map { f -> ShareFile(f.name, f.length(), PhoneFiles.mimeOf(f.name)) { f } }.toList()
    is Pick.App -> {
        val lock = Mutex()
        val folder = SendCopies.folder(context.cacheDir, SendCopies.APPS)
        var made: File? = null
        listOf(ShareFile(AppBackup.fileName(pick.app), -1, "application/vnd.android.package-archive", temp = true,
            discard = { lock.withLock { made = null; SendCopies.drop(folder) } }) {
            lock.withLock { made?.takeIf { it.exists() } ?: AppBackup.export(context, pick.app, folder).also { made = it } }
        })
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Receive
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun ReceivePage() {
    var adding by rememberSaveable { mutableStateOf(false) }
    BackHandler(adding) { adding = false }
    // beta64: the explorer comes in from the right; back, the received list comes back from the left.
    dev.nostafobic.qefto.design.PageSwitch(adding, label = "Send back", forward = { _, to -> to }) { picking ->
        // The + opens the same explorer as Send, over the received list, without Send and Receive's switch.
        if (picking) CompositionLocalProvider(LocalPageHeader provides null) { SendPage(onBack = { adding = false }) }
        else ReceivedList(onAdd = { adding = true })
    }
}

@Composable
private fun ReceivedList(onAdd: () -> Unit) {
    val incoming by Sharing.incoming.collectAsStateWithLifecycle()
    // rc10 (owner: the incoming card "occupies too much horizontal space"): narrower than the page, centred.
    val inset = incomingInset()
    Box(Modifier.fillMaxSize()) {
        // 374: only the rows on screen are made, however many files came in.
        QeftoLazyPage {
            item(key = "title") { LargeTitle("Share", intro = PageIntro("share.receive", "Files sent to this phone. You're asked first; accepted files are saved in Received.")) }
            if (incoming.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_download, "Nothing received yet", "Files sent to this phone show here. Tap + to send files back.") }
            else {
                cardItems(incoming.asReversed(), key = { it.id }) { o ->
                    Box(Modifier.padding(horizontal = inset).cardRow(LocalCardSpot.current, from = QeftoSpace.l)) { IncomingRow(o) }
                }
                if (incoming.any { !it.phase.active }) item(key = "clear") {
                    GlassButton("Clear finished", Sharing::clearReceived, Modifier.fillMaxWidth().padding(horizontal = inset), icon = dev.nostafobic.qefto.R.drawable.ic_clean, kind = ButtonKind.Secondary)
                }
            }
            item(key = "texts") { ReceivedTexts() }
        }
        GlassFab(R.drawable.ic_add, "Send files", onAdd, Modifier.align(Alignment.BottomEnd)
            .padding(end = QeftoSpace.l, bottom = dev.nostafobic.qefto.design.LocalPullBottomInset.current))
    }
}

/** One file sent to this phone: its name, where it is, and Accept or Stop. */
@Composable
private fun IncomingRow(o: Sharing.Incoming) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0))
    Column(Modifier.fillMaxWidth().padding(QeftoSpace.l), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
        // beta53: a file that's saved gets a check drawn beside it.
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
            QeftoText(o.name, Modifier.weight(1f), style = Qefto.type.body, maxLines = 3)
            dev.nostafobic.qefto.design.DrawnCheck(o.phase == Sharing.InPhase.Saved, Modifier.size(22.dp), color = QeftoColors.Mint,
                ink = QeftoColors.Background, label = "Saved")
        }
        val (text, color) = when (o.phase) {
            Sharing.InPhase.Asking -> "wants to send you this" to QeftoColors.Caution
            Sharing.InPhase.Receiving -> "${size(o.done)} of ${size(o.size)}" to QeftoColors.Muted
            Sharing.InPhase.Saving -> "saving…" to QeftoColors.Muted
            Sharing.InPhase.Saved -> (if (o.savedAs.isNotBlank() && o.savedAs != o.name) "saved in Received as ${o.savedAs}" else "saved in Received") to QeftoColors.Mint
            Sharing.InPhase.Declined -> (o.message.ifBlank { "declined" }).lowercase() to QeftoColors.Muted
            Sharing.InPhase.Failed -> o.message.ifBlank { "didn't arrive" } to QeftoColors.Fault
        }
        Note("From ${senderName(o.fromId, o.fromName)} · ${size(o.size)} · $text", color)
        if (o.phase == Sharing.InPhase.Receiving) {
            GlassProgress(o.progress)
            dev.nostafobic.qefto.design.TransferRateNote("in:${o.id}", o.done, o.size)
        }
        if (o.phase == Sharing.InPhase.Asking) ButtonRow {
            GlassButton("Decline", { Sharing.answer(listOf(o.id), false) }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Accept", { Sharing.answer(listOf(o.id), true) }, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Primary)
        } else if (o.phase == Sharing.InPhase.Receiving) GlassButton("Stop", { Sharing.stopReceiving(o.id) }, Modifier.fillMaxWidth(), icon = dev.nostafobic.qefto.R.drawable.ic_stop, kind = ButtonKind.Danger)
    }
}

/**
 * rc10: how far the incoming card sits in from the page's own edges on each side: a phone's width (16 dp), half that on
 * a narrow screen so Decline and Accept still fit side by side.
 */
@Composable
private fun incomingInset(): androidx.compose.ui.unit.Dp =
    if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 380) QeftoSpace.l else QeftoSpace.s

/**
 * beta91 (owner: texts sent from the hub are announced like files): what other devices put on the hub's clipboard, under
 * the files, newest first, with Copy (and Open for a link). Kept while the hub runs, as on the web page.
 */
@Composable
private fun ReceivedTexts() {
    val context = LocalContext.current
    val toast = dev.nostafobic.qefto.design.LocalToast.current
    val clips by Sharing.clips.collectAsStateWithLifecycle()
    val theirs = clips.filter { it.from != Sharing.me }
    if (theirs.isEmpty()) return
    GlassPanel {
        SectionTitle("Texts", "${theirs.size} from your devices")
        theirs.take(10).forEachIndexed { index, clip ->
            if (index > 0) GlassDivider()
            Column(Modifier.entrance(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                Note("From ${senderName(clip.from, clip.fromName)}")
                QeftoText(clip.text, style = Qefto.type.body, maxLines = 6)
                ButtonRow {
                    GlassButton("Copy", {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText("Qefto", clip.text))
                        toast.show("Copied")
                    }, Modifier.weight(1f), icon = R.drawable.ic_copy, kind = ButtonKind.Secondary)
                    RoomNotices.link(clip.text)?.let { url ->
                        GlassButton("Open", { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, url)) } },
                            Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Quiet)
                    }
                }
            }
        }
    }
}
