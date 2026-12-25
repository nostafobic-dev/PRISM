package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.design.told
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nostafobic.qefto.design.rememberLast
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.ComingRows
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassChip
import dev.nostafobic.qefto.design.GlowDot
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassSelect
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.GivingWay
import dev.nostafobic.qefto.design.NoteFold
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.StatusDot
import dev.nostafobic.qefto.design.StatusTone
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoFx
import dev.nostafobic.qefto.design.rememberQeftoFx
import dev.nostafobic.qefto.design.resting
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.ui.shell.SubTabs
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.delay
import java.security.cert.X509Certificate
import kotlinx.coroutines.launch

/** Pages inside the Hub tab (beta59): the tab itself, browser setup and remote access. */
private enum class HubInner { Home, Browsers, Remote }

/** Starts this phone's hub. A phone that joined another hub leaves it first: one room at a time (beta59). */
internal fun startHub(context: android.content.Context) {
    if (PhoneSend.state.value is PhoneSend.State.Connected) PhoneSend.disconnect()
    HubService.start(context)
}

/** Start on the pages that need the hub (371): it says Starting from the tap until the hub is there, or why it isn't. */
@Composable
internal fun StartHubButton(then: () -> Unit = {}) {
    val context = LocalContext.current
    val now by HubService.switch.collectAsStateWithLifecycle()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlassButton(if (now.coming) tr("Starting…") else tr("Start hub"), { startHub(context); then() }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary, enabled = !now.coming)
        NoteFold(told(now.error), gap = QeftoSpace.s)
    }
}

@Composable
internal fun HubScreen(store: GrabStore, prefs: Preferences, tab: Destination, go: (Destination) -> Unit, notifications: () -> Unit) {
    val model: HubViewModel = viewModel()
    val snapshot by model.snapshot.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    LaunchedEffect(message) { if (message.isNotBlank()) { toast.show(message); model.say("") } }
    var inner by rememberSaveable { mutableStateOf(HubInner.Home) }
    // beta59 (owner): Broadcast is a tab of its own, with Go live and Watch side by side like Share's Send and Receive.
    var watching by rememberSaveable { mutableStateOf(false) }

    when (tab) {
        // beta94: the clipboard is Share's third view (it was a tab of its own).
        // 373 (the owner: "yes, with the same Send to"): a phone that joined another's hub has it too, over the hub.
        Destination.HubShare -> ShareTab(go) {
            val joined by PhoneSend.state.collectAsStateWithLifecycle()
            if (snapshot.running) ClipboardPage(snapshot.clips.map { RoomClip(it.id, it.fromId, it.fromName, it.text, it.audience("host")) }, "host",
                post = { text, to -> model.postClip(text, to) }, remove = { model.removeClip(it) })
            else if (joined is PhoneSend.State.Connected) JoinedClipboard()
            else HubGate(tr("Share"), notifications)
        }
        // rc8: Watch gets a red dot when the hub this phone joined goes live, until it's opened.
        Destination.HubBroadcast -> SubTabs(listOf(false to tr("Go live"), true to tr("Watch")), watching, { watching = it },
            if (TabDots.dots.collectAsStateWithLifecycle().value.dot(DotSources.BROADCAST_WATCH)) setOf(true) else emptySet()) { watch ->
            Looking(DotSources.BROADCAST_WATCH, watch)
            if (watch) WatchPage(go) else BroadcastStudio(null)
        }
        Destination.HubSettings -> HubSettingsPage(store, prefs, snapshot)
        else -> {
            BackHandler(inner != HubInner.Home) { inner = HubInner.Home }
            // beta64: Browser setup and Remote access come in from the right; back to the Hub tab, from the left.
            dev.nostafobic.qefto.design.PageSwitch(inner, label = "Hub page", forward = { _, to -> to != HubInner.Home }) { page ->
                when (page) {
                    HubInner.Home -> HubHome(snapshot, open = { inner = it }, notifications)
                    // 376: started from the question, the page opens behind it; with the hub stopped it closes, as it last was.
                    HubInner.Browsers -> dev.nostafobic.qefto.design.PageSwitch(snapshot.running, label = "Browsers open",
                        motion = dev.nostafobic.qefto.design.PageMotion.Open, forward = { _, to -> to }) { open ->
                        val kept = rememberLast(snapshot.takeIf { it.running })
                        if (open) BrowserSetupPage(kept ?: snapshot, model) { inner = HubInner.Home }
                        else HubGate(tr("Browsers"), notifications) { inner = HubInner.Home }
                    }
                    HubInner.Remote -> RemotePage(snapshot, back = { inner = HubInner.Home })
                }
            }
        }
    }
}
/** Hub settings (N-39): the port and what the hub keeps. */
@Composable
private fun HubSettingsPage(store: GrabStore, prefs: Preferences, snapshot: HubSnapshot) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var port by rememberSaveable(prefs.hubPort) { mutableStateOf(prefs.hubPort.toString()) }
    val number = port.toIntOrNull()
    val valid = number != null && number in 1024..65535
    QeftoPage {
        LargeTitle(tr("Settings"), intro = PageIntro("hub.settings", tr("How the hub listens and shares.")))
        SectionCard(tr("Port"), detail = if (prefs.encryptedOnly) tr("Browsers open https://this-phone:{}", prefs.hubPort) else tr("Browsers open http://this-phone:{}", prefs.hubPort), icon = R.drawable.ic_wifi) {
            Note(tr("Change it if another app already uses {}, or your network blocks it. Any number from 1024 to 65535.", Preferences.HUB_PORT))
            Unfold(prefs.hubPort != Preferences.HUB_PORT, above = {
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    GlassField(port, { port = it.filter(Char::isDigit).take(5) }, Modifier.weight(1f), placeholder = Preferences.HUB_PORT.toString(),
                        isError = port.length >= 4 && !valid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    GlassButton(tr("Save"), {
                        store.setPreferences { it.copy(hubPort = number!!) }
                        toast.show(if (HubService.restart(context)) tr("Restarting the hub on port {}", number) else tr("The hub will use port {}", number))
                    }, kind = ButtonKind.Primary, enabled = valid && number != prefs.hubPort)
                }
            }) {
                GlassButton(trAs("Back to ${Preferences.HUB_PORT}", tr("Use port {} again", Preferences.HUB_PORT)), {
                    port = Preferences.HUB_PORT.toString()
                    store.setPreferences { it.copy(hubPort = Preferences.HUB_PORT) }
                    HubService.restart(context)
                }, Modifier.fillMaxWidth(), icon = dev.nostafobic.qefto.R.drawable.ic_reset, kind = ButtonKind.Secondary)
            }
            Note(tr("Paired browsers need the new address after a change; scan the QR code on the Hub tab again."))
        }
        SectionCard(tr("Privacy"), icon = R.drawable.ic_shield) {
            // Kept while the button folds away once the hub is off.
            val said = remember { mutableStateOf("") }
            if (snapshot.running) said.value = when (snapshot.turn) { HubTurn.Stopping -> tr("Stopping…"); HubTurn.Starting -> tr("Starting…"); null -> tr("Stop the hub") }
            Unfold(snapshot.running, above = {
                Note(tr("The hub only answers devices that entered this phone's pairing code. Shared files, clipboard items and sessions are kept in memory and cleared when the hub stops."))
            }) {
                GlassButton(said.value, { HubService.stop() }, Modifier.fillMaxWidth(), icon = R.drawable.ic_stop, kind = ButtonKind.Danger, enabled = snapshot.running && snapshot.turn == null)
            }
        }
    }
}

/** Shown instead of a blank page when a section needs this phone's hub (audit F-08). */
@Composable
private fun HubGate(title: String, notifications: () -> Unit, back: (() -> Unit)? = null) {
    val joined by PhoneSend.state.collectAsStateWithLifecycle()
    QeftoPage {
        LargeTitle(title, onBack = back)
        if (joined is PhoneSend.State.Connected) EmptyState(R.drawable.ic_hub, tr("This works on the hub phone"), tr("It's on the phone that runs the hub."))
        else EmptyState(R.drawable.ic_hub, tr("Start the hub"), tr("This section works while this phone's hub is running.")) {
            StartHubButton(notifications)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home (beta59, owner): the hub's state and connecting are one panel; the devices and remote access are here too.
// ---------------------------------------------------------------------------------------------

/** " · not answering, last here 5 minutes ago" for a device that stopped answering; nothing while it's here. */
@Composable
private fun awayWords(peer: HubPeer): String {
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis(), peer.away) { while (!peer.here) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(10_000) } }
    return when {
        peer.here -> ""
        now - peer.away < 60_000 -> " · " + tr("not answering")
        else -> " · " + tr("not answering, last here {}", dev.nostafobic.qefto.design.agoText(peer.away, now))
    }
}

private enum class HubStatus { Off, Starting, Running, Stopping, Attention, Joined, Silent }

@Composable
private fun HubHome(snapshot: HubSnapshot, open: (HubInner) -> Unit, notifications: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val joinState by PhoneSend.state.collectAsStateWithLifecycle()
    val devices by Sharing.devices.collectAsStateWithLifecycle()
    val trouble by Sharing.trouble.collectAsStateWithLifecycle()
    val link = (joinState as? PhoneSend.State.Connected)?.link
    var qr by remember { mutableStateOf("") }
    var pairing by remember { mutableStateOf(false) }
    var ending by remember { mutableStateOf<HubPeer?>(null) }
    // Whether the join form has its address and code (2.1.0 part 3, N5: then Connect is the card's filled button).
    var joinReady by remember { mutableStateOf(false) }
    val wifi = rememberOnWifi()
    // 2.1.0 (371; the owner's pick A): Starting and Stopping show at the tap. Meanwhile the page stays as it is, dimmed,
    // and changes once, when the hub is there or gone; [page] keeps what the hub had for the parts that fold away.
    val running = snapshot.running && link == null
    val kept = remember { arrayOf(snapshot) }
    if (snapshot.running) kept[0] = snapshot
    val page = kept[0]
    val status = when {
        link != null -> if (trouble.isEmpty()) HubStatus.Joined else HubStatus.Silent
        snapshot.turn == HubTurn.Stopping -> HubStatus.Stopping
        snapshot.turn == HubTurn.Starting -> HubStatus.Starting
        !snapshot.running -> HubStatus.Off
        snapshot.ready -> HubStatus.Running
        snapshot.error.isNotBlank() -> HubStatus.Attention
        else -> HubStatus.Starting
    }
    val busy = status == HubStatus.Starting || status == HubStatus.Stopping
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(busy, running) {
        if (busy) focus.clearFocus()
        // Nothing of the hub's stays open over a page without it.
        if (busy || !running) { pairing = false; ending = null; qr = "" }
    }
    // Pull down to look for the phone's addresses again (Wi-Fi changed, hotspot on, VPN up).
    dev.nostafobic.qefto.design.PullToRefresh({ kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { HubService.current.value?.refresh() } } }) {
    QeftoPage {
        LargeTitle(tr("Hub"), intro = PageIntro("hub", tr("One phone runs the hub. Nearby phones and browsers connect to it once, then share with each other.")))
        Column {
        GlassPanel {
            // beta53: the words roll over when the state changes, and the buttons trade places. 371: the hub's sign lights up beside them.
            val line = when (status) {
                HubStatus.Joined -> "${link?.hostPort.orEmpty()} · " + when (devices.size) { 0 -> tr("nobody else yet"); 1 -> tr("1 device"); else -> tr("{} devices", devices.size) }
                HubStatus.Silent -> "${link?.hostPort.orEmpty()} · " + tr("it comes back here by itself when it answers")
                HubStatus.Off -> told(snapshot.error).ifBlank { tr("Start it here, or join the hub on another phone below.") }
                HubStatus.Starting -> tr("Getting this phone's address ready")
                HubStatus.Stopping -> when (page.peers.size) { 0 -> tr("Closing the hub"); 1 -> tr("Disconnecting 1 device"); else -> tr("Disconnecting {} devices", page.peers.size) }
                HubStatus.Attention -> told(snapshot.error)
                HubStatus.Running -> if (snapshot.urls.isEmpty()) tr("Join Wi-Fi or turn on this phone's hotspot to get a local address.")
                    else when (snapshot.peers.count { it.here }) { 0 -> if (snapshot.peers.isEmpty()) tr("No devices yet") else tr("No devices connected now"); 1 -> tr("1 device connected"); else -> tr("{} devices connected", snapshot.peers.count { it.here }) }
            }
            Unfold(running && snapshot.urls.isNotEmpty(), above = {
            // 2.1.1: on a narrow phone the button stands under the words.
            dev.nostafobic.qefto.design.WordsAndButton(least = 150.sp, words = {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                HubSign(when (status) {
                    HubStatus.Off -> HubLight.Off
                    HubStatus.Starting -> HubLight.Starting
                    HubStatus.Stopping -> HubLight.Stopping
                    HubStatus.Running, HubStatus.Joined -> HubLight.On
                    HubStatus.Attention, HubStatus.Silent -> HubLight.Problem
                })
                AnimatedContent(status to line, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, contentKey = { it.first }, transitionSpec = {
                    (slideInVertically(spring(dampingRatio = 1f, stiffness = 420f)) { it / 3 } + fadeIn(tween(200, delayMillis = 40))) togetherWith
                        (slideOutVertically(tween(160)) { -it / 4 } + fadeOut(tween(120))) using androidx.compose.animation.SizeTransform(clip = false)
                }, label = "Hub status") { (shown, words) ->
                    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        QeftoText(when (shown) {
                            HubStatus.Off -> tr("Hub is off")
                            HubStatus.Running -> tr("Hub is running")
                            HubStatus.Attention -> tr("Hub needs attention")
                            HubStatus.Starting -> tr("Starting…")
                            HubStatus.Stopping -> tr("Stopping…")
                            HubStatus.Joined -> tr("Connected to a hub")
                            HubStatus.Silent -> tr("The hub isn't answering")
                        }, style = Qefto.type.headline)
                        Note(words)
                    }
                }
            }
            }) {
                // 2.1.0 (371): lined up at the card's edge, where they stand (Stop slid there from Start's place).
                AnimatedContent(status == HubStatus.Off, contentAlignment = Alignment.CenterEnd, transitionSpec = {
                    (scaleIn(dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 520f), initialScale = 0.8f) + fadeIn(tween(160))) togetherWith
                        (scaleOut(tween(140), targetScale = 0.85f) + fadeOut(tween(120))) using androidx.compose.animation.SizeTransform(clip = false)
                }, label = "Hub switch") { off ->
                    when {
                        // 2.1.0 part 3 (N5, N-330): one filled button in the card. Start is it, until the join form below is filled in:
                        // then Connect is.
                        off -> GlassButton(tr("Start"), { startHub(context); notifications() }, icon = R.drawable.ic_hub,
                            kind = if (joinReady) ButtonKind.Secondary else ButtonKind.Primary)
                        link != null -> GlassButton(tr("Disconnect"), { PhoneSend.disconnect(); toast.show(tr("Disconnected from the hub")) }, kind = ButtonKind.Danger)
                        else -> GlassButton(tr("Stop"), { HubService.stop() }, icon = R.drawable.ic_stop, kind = ButtonKind.Danger,
                            enabled = status != HubStatus.Stopping && status != HubStatus.Off)
                    }
                }
            }
            }) {
                // 2.0.1 part 4 (item 18): the hub's name first, while it has one; the addresses always work. 373: a tap away.
                Box(Modifier.resting(busy)) { HubLinks(hubLinks(page, wifi)) { qr = it } }
            }
            // Connecting: hosting shows the pairing code; otherwise this phone can join the hub on another one.
            if (link == null) {
                GlassDivider()
                AnimatedContent(running, Modifier.resting(busy), transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 60)) + expandVertically(spring(dampingRatio = 1f, stiffness = 380f))) togetherWith
                        (fadeOut(tween(120)) + shrinkVertically(tween(200))) using androidx.compose.animation.SizeTransform(clip = false)
                }, label = "Connect") { hosting ->
                    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        if (hosting) {
                            SectionTitle(tr("Connect a device"), tr("Pairing happens once. On a Qefto phone: Hub › Scan QR code. In a browser: open the link above, then type the code."))
                            dev.nostafobic.qefto.design.ButtonRow {
                                GlassButton(tr("Pairing code"), { pairing = true }, Modifier.weight(1f), icon = R.drawable.ic_shield, kind = ButtonKind.Primary, enabled = page.ready)
                                GlassButton(tr("Browser setup"), { open(HubInner.Browsers) }, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Link)
                            }
                        } else JoinForm { joinReady = it }
                    }
                }
            }
        }
        // Only a hub that has looked for its addresses can say it has none; one with a problem says that instead.
        Unfold(running && (!wifi || (snapshot.ready && snapshot.urls.isEmpty())), gap = QeftoSpace.l) {
            Box(Modifier.resting(busy)) { NoWifiCard(page.urls.isNotEmpty()) { open(HubInner.Remote) } }
        }
        // beta59 (owner): the devices moved here from their own tab.
        Unfold(running, gap = QeftoSpace.l) {
            GlassPanel(Modifier.resting(busy)) {
                SectionTitle(tr("Devices"), tr("Connected with a pairing code. A session ends after four hours, or when you end it."))
                ComingRows(page.peers, key = { it.id }, empty = {
                    Note(tr("Nobody yet. Tap Pairing code and scan it on the other phone, or type it in a browser."))
                }) { peer ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        // 2.1.1 (N-399): green only while it answers.
                        dev.nostafobic.qefto.design.StateDot(if (peer.here) QeftoColors.Mint else QeftoColors.Faint, peer.here)
                        Column(Modifier.weight(1f)) {
                            QeftoText(peer.name, style = Qefto.type.headline)
                            Note((if (peer.app) tr("Qefto phone") else tr("Browser")) + awayWords(peer))
                        }
                        GlassButton(tr("End"), { ending = peer }, icon = dev.nostafobic.qefto.R.drawable.ic_stop, kind = ButtonKind.Danger)
                    }
                }
            }
        }
        // 376: they unfold as this phone joins, and each device as it comes; they were there or gone in one frame.
        val others = rememberLast(devices.takeIf { link != null }).orEmpty()
        Unfold(link != null, gap = QeftoSpace.l) { GlassPanel {
            SectionTitle(tr("Devices"), tr("Everyone in this hub. Send to any of them in the Share tab."))
            ComingRows(others, key = { it.id }, empty = { Note(if (status == HubStatus.Silent) tr("The hub isn't answering") else tr("Looking…")) }) { device ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    dev.nostafobic.qefto.design.StateDot(QeftoColors.Mint, true)
                    Column(Modifier.weight(1f)) {
                        QeftoText(senderName(device.id, device.name), style = Qefto.type.headline)
                        Note(when { device.host -> tr("Runs the hub"); device.app -> tr("Qefto phone"); else -> tr("Browser") })
                    }
                }
            }
        } }
        Unfold(link == null, gap = QeftoSpace.l) {
            Tile(tr("Remote access"), tr("Reach this hub away from home with Tailscale"), R.drawable.ic_link, Modifier.fillMaxWidth(), wide = true) { open(HubInner.Remote) }
        }
        }
    }
    }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
    if (pairing) PairSheet(snapshot) { pairing = false }
    ending?.let { peer ->
        GlassDialog(onDismiss = { ending = null }, title = tr("Disconnect {}?", peer.name), actions = {
            GlassButton(tr("Keep"), { ending = null }, icon = dev.nostafobic.qefto.R.drawable.ic_check, kind = ButtonKind.Quiet)
            GlassButton(tr("Disconnect"), { HubService.current.value?.access?.revoke(peer.id); toast.show(tr("{} disconnected", peer.name)); ending = null }, kind = ButtonKind.Danger)
        }) { Note(tr("This ends its session, transfers and streams at once. It needs a new pairing code to come back.")) }
    }
}

/**
 * The pairing code (beta59, owner: pairing happens once, here). A QEFTO phone scans the QR code, which carries this
 * phone's address, its certificate's fingerprint and the code; a browser types the code. While it's open, a fresh code
 * appears when one is used or runs out, so several devices can pair in a row. Done only hides it. 2.1.1 (N-411): who
 * joined while it's open stands under the time, each with Remove, as the notice at the top would be behind this window.
 */
@Composable
internal fun PairSheet(snapshot: HubSnapshot, onClose: () -> Unit) {
    val hub by HubService.current.collectAsStateWithLifecycle()
    var code by remember(hub) { mutableStateOf<Ticket?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val before = remember(hub) { hub?.access?.peers().orEmpty().map { it.id }.toSet() }
    var joined by remember(hub) { mutableStateOf(emptyList<HubPeer>()) }
    androidx.compose.runtime.DisposableEffect(Unit) { RoomNotices.pairing.value = true; onDispose { RoomNotices.pairing.value = false } }
    // 2.0.1 part 4: a phone's attempt that didn't prove the code ends it (owner), and a phone on PRISM 2.0.0 or older
    // can't pair any more; both are said here.
    var refused by remember { mutableStateOf(false) }
    var oldPhone by remember { mutableStateOf(false) }
    val opened = remember { System.currentTimeMillis() }
    val fx = rememberQeftoFx()
    LaunchedEffect(hub) {
        val access = hub?.access ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            val current = code
            val status = current?.let { access.status("pair", it.code) }
            if (status == CodeStatus.Used) { refused = false; oldPhone = false; fx.confirm() }
            joined = access.peers().filter { it.id !in before }.reversed()
            joined.forEach { RoomNotices.dismiss(RoomNotices.joinKey(it.id)) }
            if (status == CodeStatus.Refused) refused = true
            if (access.oldPhoneAt >= opened) oldPhone = true
            if (current == null || status != CodeStatus.Active) code = access.issue("pair")
            delay(500)
        }
    }
    var chosen by rememberSaveable { mutableStateOf("") }
    val url = snapshot.urls.firstOrNull { it == chosen } ?: snapshot.urls.firstOrNull().orEmpty()
    GlassDialog(onDismiss = onClose, title = tr("Pair a device"), actions = { GlassButton(tr("Done"), onClose, kind = ButtonKind.Primary) }) {
        val ticket = code
        if (url.isEmpty() || ticket == null || snapshot.fingerprint.isBlank()) WarningNote(tr("Join Wi-Fi or turn on this phone's hotspot first, so other devices can reach it."))
        else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QrImage(PhoneLink.of(url, snapshot.fingerprint, ticket.code), tr("QR code to connect a phone to this hub"), Modifier.fillMaxWidth(0.62f))
            }
            NoteUnder(when {
                oldPhone -> tr("A phone with PRISM, Qefto's old name, tried to connect. Install Qefto on that phone.")
                refused -> tr("A phone tried a code that didn't match, so this is a new one.")
                else -> ""
            }, StatusTone.Warning) {
                Note(snapshot.nameUrl.ifBlank { url }.let { tr("Qefto phone: Hub › Scan QR code, or type {} and the code. Browser: open {} and type the code.", it.substringAfter("://"), it) })
            }
            if (snapshot.urls.size > 1) GlassSelect(tr("Network"), url, snapshot.urls.map { it to it }, { chosen = it })
            dev.nostafobic.qefto.design.CodeBoxes(ticket.code, Modifier.qeftoFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.control)))
            // beta62 (owner): the code can be copied, as on the broadcast's viewer code.
            dev.nostafobic.qefto.design.CopyButton(ticket.code, Modifier.fillMaxWidth(), label = tr("Copy code"))
            val left = ((ticket.until - now) / 1000).coerceAtLeast(0)
            Note(tr("Works once · {}s · a new code appears when it's used or runs out", left), QeftoColors.Mint)
            Unfold(joined.isNotEmpty(), gap = QeftoSpace.m, above = { GlassProgress(((ticket.until - now).toFloat() / ticket.ttlMs).coerceIn(0f, 1f)) }) {
                val rows = rememberLast(joined.takeIf { it.isNotEmpty() }).orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    GlassDivider()
                    ComingRows(rows, key = { it.id }) { peer -> JoinedRow(peer) { HubService.remove(peer.id); joined = joined - peer } }
                }
            }
        }
    }
}

/** A device that joined while the pairing window is open. */
@Composable
internal fun JoinedRow(peer: HubPeer, remove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        dev.nostafobic.qefto.design.StateDot(if (peer.here) QeftoColors.Mint else QeftoColors.Faint, peer.here)
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            QeftoText(tr("{} joined", peer.name), style = Qefto.type.headline)
            Note(joinWords(peer))
        }
        GlassButton(tr("Remove"), remove, icon = R.drawable.ic_close, kind = ButtonKind.Danger)
    }
}

/**
 * Joining the hub on another phone (beta59, owner): scan its QR code (or a screenshot of it), or type its name or address
 * and pairing code. 2.0.1 part 4 (N-320): the code proves the other phone ([HubPake]), so a typed address no longer
 * stops at a fingerprint to compare.
 */
@Composable
private fun JoinForm(onReady: (Boolean) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val state by PhoneSend.state.collectAsStateWithLifecycle()
    var address by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    // The fingerprint from a scanned QR code, kept while the address it came with stays unchanged.
    var scannedCa by rememberSaveable { mutableStateOf<String?>(null) }
    val link = PhoneLink.parse(address)
    // The checkup's E7: scanning is the way in; the address and the code open when they're wanted.
    var typing by rememberSaveable { mutableStateOf(false) }
    val scanner = rememberQrScanner(onText = { text ->
        val scanned = PhoneLink.parse(text)
        if (scanned == null || scanned.ca == null) toast.show(tr("That QR code isn't a Qefto hub's pairing code."))
        else {
            address = scanned.hostPort; scannedCa = scanned.ca
            scanned.code?.let { code = it; PhoneSend.connect(context, scanned, it) }
        }
    }, onFail = { toast.show(it) })
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        SectionTitle(tr("Join a hub"), tr("Connect once to the phone that runs the hub: same Wi-Fi, its hotspot, or a VPN."))
        val s = state
        val connecting = s is PhoneSend.State.Connecting
        val filled = link != null && code.length == 8
        LaunchedEffect(filled) { onReady(filled) }
        val form = typing || address.isNotEmpty() || code.isNotEmpty()
        // 2.1.0 part 3 (N5): not filled; the card's one filled button is Start, or Connect once the form is ready.
        GlassButton(tr("Scan QR code"), scanner.camera, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan, enabled = !connecting)
        // N-367 (the owner: "without a animation, it won't feel seamless"): the form unfolds under the two buttons while
        // Type it instead fades out and Screenshot takes its place, all on one spring. No gap of its own when closed.
        Column {
        val reduced = dev.nostafobic.qefto.design.rememberReducedMotion()
        val opened = animateFloatAsState(if (form) 1f else 0f, if (reduced) snap() else spring(dampingRatio = 1f, stiffness = FORM_STIFFNESS), label = "Join form")
        // Gone once it has faded, for TalkBack too.
        val gone by remember { androidx.compose.runtime.derivedStateOf { opened.value >= 1f } }
        GivingWay({ opened.value }) {
            GlassButton(tr("Screenshot"), scanner.picture, icon = R.drawable.ic_image, kind = ButtonKind.Quiet, enabled = !connecting)
            if (!gone) GlassButton(tr("Type it instead"), { typing = true }, icon = R.drawable.ic_keyboard, kind = ButtonKind.Quiet, enabled = !connecting && !form)
        }
        AnimatedVisibility(form,
            enter = if (reduced) EnterTransition.None else expandVertically(spring(dampingRatio = 1f, stiffness = FORM_STIFFNESS), expandFrom = Alignment.Top) + fadeIn(tween(220, delayMillis = 60)),
            exit = if (reduced) ExitTransition.None else shrinkVertically(spring(dampingRatio = 1f, stiffness = FORM_STIFFNESS), shrinkTowards = Alignment.Top) + fadeOut(tween(120)),
            label = "Join form") {
        Column(Modifier.padding(top = QeftoSpace.m), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        GlassField(address, { address = it.trim().take(120); scannedCa = null }, Modifier.fillMaxWidth(), label = tr("Name or address"), placeholder = if (dev.nostafobic.qefto.design.tightScreen()) HubName.NAME else tr("{} or 192.168.1.5", HubName.NAME),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), isError = address.length > 6 && link == null)
        NoteUnder(told((s as? PhoneSend.State.Failed)?.message.orEmpty())) {
            GlassField(code, { code = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' }.take(8) }, Modifier.fillMaxWidth(),
                label = tr("Pairing code"), placeholder = tr("8 characters"),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false))
        }
        GlassButton(if (connecting) tr("Connecting…") else tr("Connect"), {
            link?.let { PhoneSend.connect(context, it.copy(ca = it.ca ?: scannedCa), code) }
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Primary,
            // beta79 (owner): the main button of a form is greyed out until its fields are filled.
            enabled = link != null && code.length == 8 && !connecting)
        }}
        NoteFold(told((s as? PhoneSend.State.Failed)?.message.orEmpty().takeIf { !form }.orEmpty()))
        }
    }
}

/** What Broadcast › Watch has to show. */
private enum class WatchStage { NoHub, Silent, Quiet, Live }

/** N-367: how stiff the join form's opening is: the spring the hub's own card opens on, about a third of a second. */
private const val FORM_STIFFNESS = 380f

/**
 * Broadcast › Watch: who is live on this hub. beta69 (owner: "remove the broadcast link sharing completely, users now need
 * to connect first and then they can watch"): nothing to scan or type; a phone that isn't connected is sent to connect
 * first. 2.1.1 (N-404, the owner's point 4): every device can be, so it's a list, on the hub's own phone too.
 */
@Composable
private fun WatchPage(go: (Destination) -> Unit) {
    val context = LocalContext.current
    val room by Sharing.room.collectAsStateWithLifecycle()
    val casts by Sharing.casts.collectAsStateWithLifecycle()
    val trouble by Sharing.trouble.collectAsStateWithLifecycle()
    QeftoPage {
        LargeTitle(tr("Broadcast"), intro = PageIntro("hub.watch", tr("Watch what the devices on this hub have on, here in Qefto.")))
        val last = rememberLast(casts.takeIf { it.isNotEmpty() }).orEmpty()
        // 376: a broadcast that starts or ends while this page is open takes the other's place.
        ViewSwitch(when { room == null -> WatchStage.NoHub; trouble.isNotEmpty() -> WatchStage.Silent; casts.isEmpty() -> WatchStage.Quiet; else -> WatchStage.Live }, label = "Watch") { stage ->
            when (stage) {
                WatchStage.NoHub -> EmptyState(R.drawable.ic_hub, tr("Connect to a hub first"),
                    tr("Broadcasts play on the devices connected to the hub. Join it in Hub › Connect, then come back here.")) {
                    GlassButton(tr("Connect to a hub"), { go(Destination.Hub) }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
                }
                WatchStage.Silent -> EmptyState(R.drawable.ic_hub, tr("The hub isn't answering"),
                    tr("Its phone may be off, asleep or on another network. What it broadcasts comes back here by itself."))
                WatchStage.Quiet -> EmptyState(R.drawable.ic_cast, tr("Nobody is live"), tr("When a device on this hub goes live, it shows here."))
                WatchStage.Live -> Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    last.forEach { c -> androidx.compose.runtime.key(c.id) {
                        CastCard(c, CastGuestClient.open(c.id), { room?.castPicture(it) }) { dev.nostafobic.qefto.watch.WatchActivity.open(context, c.id) }
                    } }
                }
            }
        }
        if (room != null) Note(tr("Any device connected to the hub can go live, one broadcast each. A phone's videos come straight from that phone, not through the hub's."))
    }
}

@Composable
internal fun Tile(title: String, detail: String, icon: Int, modifier: Modifier, wide: Boolean = false, live: Boolean = false,
    status: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.tile)
    Box(
        // rc27 (owner: compact box-shaped buttons): a wide tile is as tall as a kind tile, its words beside its icon.
        modifier.entrance().heightIn(min = if (wide) KIND_TILE_HEIGHT else 132.dp)
            .qeftoClickable(label = tr("Open {}", title), shape = shape, onClick = onClick)
            .glass(shape, Qefto.glass, button = true)
            .padding(if (wide) androidx.compose.foundation.layout.PaddingValues(horizontal = KIND_TILE_SIDE, vertical = QeftoSpace.m)
                else androidx.compose.foundation.layout.PaddingValues(QeftoSpace.l))
            .semantics { contentDescription = "$title. $detail" },
    ) {
        if (wide) Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
            verticalAlignment = Alignment.CenterVertically) {
            IconWell(icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText(title, style = Qefto.type.headline)
                Note(detail)
            }
            when {
                live -> GlassChip(tr("Live"), leading = { GlowDot(QeftoColors.Mint) })
                status != null -> GlassChip(status)
                else -> QeftoIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
            }
        } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconWell(icon)
                Box(Modifier.weight(1f))
                if (live) StatusDot(QeftoColors.Mint)
            }
            Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText(title, style = Qefto.type.headline)
                Note(detail)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowSpaced(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) { content() }
}

@Composable
internal fun QrDialog(text: String, onClose: () -> Unit) {
    GlassDialog(onDismiss = onClose, title = tr("Scan to open"), actions = { GlassButton(tr("Done"), onClose, kind = ButtonKind.Primary) }) {
        QrImage(text, tr("QR code for {}", text), Modifier.fillMaxWidth())
        QeftoText(text, style = Qefto.type.callout)
        dev.nostafobic.qefto.design.CopyButton(text, label = tr("Copy address"))
    }
}

/** A QR code, dark on white in both themes so every camera reads it. */
@Composable
internal fun QrImage(text: String, description: String, modifier: Modifier = Modifier) {
    val image = remember(text) {
        val code = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, 512, 512)
        val pixels = IntArray(code.width * code.height) { i -> if (code[i % code.width, i / code.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
        Bitmap.createBitmap(pixels, code.width, code.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(image, description, modifier.aspectRatio(1f).glass(RoundedCornerShape(22.dp), GlassStyle.Clear, raised = false).padding(QeftoSpace.s))
}

// ---------------------------------------------------------------------------------------------
// Connect + Trust
// ---------------------------------------------------------------------------------------------

/** Who "Encrypted browsers only" disconnects, by [names]. */
internal fun leavingWords(names: List<String>): String = when (names.size) {
    1 -> tr("{} is connected over http://. It can come back over https:// with a new pairing code.", names[0])
    2 -> tr("{} are connected over http://. They can come back over https:// with a new pairing code.", tr("{} and {}", names[0], names[1]))
    else -> tr("{} are connected over http://. They can come back over https:// with a new pairing code.", tr("{} and {} more", names.take(2).joinToString(", "), names.size - 2))
}

/** Hub › Browser setup: trusting this phone's certificate in a browser, its addresses, and the pairing code. */
@Composable
internal fun BrowserSetupPage(snapshot: HubSnapshot, model: HubViewModel, back: () -> Unit) {
    val context = LocalContext.current
    var exporting by remember { mutableStateOf<X509Certificate?>(null) }
    val exportCa = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pkix-cert")) { uri ->
        val cert = exporting
        if (uri != null && cert != null) model.work {
            requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(cert.encoded) }
            tr("Certificate saved. Install it as a trusted CA on the other device.")
        }
    }
    var platformName by rememberSaveable { mutableStateOf(HubTrust.Platform.Android.name) }
    val platform = HubTrust.Platform.valueOf(platformName)
    val toast = LocalToast.current
    QeftoPage {
        LargeTitle(tr("Browser setup"), onBack = back, intro = PageIntro("hub.browsers", tr("Connect a computer or any browser on the same network.")))
        var pairing by remember { mutableStateOf(false) }
        if (pairing) PairSheet(snapshot) { pairing = false }
        // beta71 (owner, N-161): browsers on Wi-Fi, the hotspot or a VPN use plain http://, so trusting the certificate
        // moved below as the encrypted way (optional).
        GlassPanel {
            SectionTitle(tr("1 · Open the address"), tr("On the other device, open one of these in a browser."))
            if (snapshot.urls.isEmpty()) WarningNote(told(snapshot.error).ifBlank { tr("Join Wi-Fi or turn on this phone's hotspot to get a local address.") })
            (listOfNotNull(snapshot.nameUrl.ifBlank { null }) + snapshot.urls).forEach { url ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    QeftoText(url, Modifier.weight(1f), style = Qefto.type.headline)
                    dev.nostafobic.qefto.design.CopyButton(url, kind = ButtonKind.Quiet)
                }
            }
            if (snapshot.nameUrl.isNotBlank()) Note(HubTrust.NAME)
            // 2.1.1 (N-410): the warning is about http://; with the switch below on, what's left of it is on a VPN, which encrypts it.
            if (snapshot.urls.any { it.startsWith(if (snapshot.encryptedOnly) "https://" else "http://") })
                ViewSwitch(snapshot.encryptedOnly, label = "What browsers get") { only -> if (only) Note(HubTrust.ONLY) else WarningNote(HubTrust.PLAIN) }
            GlassDivider()
            SectionTitle(tr("2 · Enter a pairing code"), tr("Codes work once and last two minutes."))
            GlassButton(tr("Pairing code"), { pairing = true }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary, enabled = snapshot.ready)
        }
        GlassPanel {
            val store = remember { GrabStore.get(context) }
            val prefs by store.settings.collectAsStateWithLifecycle()
            SectionTitle(tr("Encrypted in a browser"), if (prefs.encryptedOnly) tr("Once on each device.") else tr("Optional. Once on each device."))
            // beta82 (owner, N-189): off by default, so a browser that tries https:// first (Brave, Chrome when the address
            // is typed without http://) is turned away and opens the http:// page with no warning.
            ToggleRow(tr("Let browsers use https://"),
                if (prefs.browserTls) tr("On: browsers that trust this phone's certificate can use https://. Others may show a warning when they try https:// first.")
                else tr("Off: browsers always get http://, even when the address is typed without it, so there's no warning. Qefto apps always encrypt."),
                prefs.browserTls, { on -> store.setPreferences { it.copy(browserTls = on) } })
            // 2.1.1 (N-410, the owner: "yes to all four"): turning it on needs the one above, and turning that off ends it.
            var leaving by remember { mutableStateOf(emptyList<HubPeer>()) }
            fun only(on: Boolean) = store.setPreferences { it.copy(encryptedOnly = on, browserTls = it.browserTls || on) }
            ToggleRow(tr("Encrypted browsers only"),
                if (prefs.encryptedOnly) tr("On: browsers can only use https://, which is encrypted. Qefto phones connect as before.")
                else tr("Off: browsers can connect without encryption, over http://."),
                prefs.encryptedOnly, { on ->
                    val exposed = if (on) snapshot.peers.filter { it.exposed } else emptyList()
                    if (exposed.isEmpty()) only(on) else leaving = exposed
                })
            if (leaving.isNotEmpty()) GlassDialog(onDismiss = { leaving = emptyList() },
                title = if (leaving.size == 1) tr("Disconnect 1 browser?") else tr("Disconnect {} browsers?", leaving.size), actions = {
                    GlassButton(tr("Keep"), { leaving = emptyList() }, icon = R.drawable.ic_check, kind = ButtonKind.Quiet)
                    GlassButton(tr("Turn on"), { only(true); leaving = emptyList() }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
                }) { Note(leavingWords(leaving.map { it.name })) }
            Note(HubTrust.WHY)
            Note(HubTrust.PHONES)
            // beta55 (owner): button rows share the width equally instead of wrapping at different widths.
            dev.nostafobic.qefto.design.ButtonRow {
                GlassButton(tr("Share"), {
                    model.work { hub ->
                        val cert = requireNotNull(hub.tls).ca.encoded
                        val file = java.io.File(context.cacheDir, "hub-trust/${HubTrust.FILE}")
                        file.parentFile?.mkdirs(); file.writeBytes(cert)
                        val uri = GrabFiles.uriFor(context, file)
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pkix-cert"; putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newRawUri("Qefto public certificate", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(Intent.createChooser(share, tr("Share public certificate")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        ""
                    }
                }, Modifier.weight(1f), icon = R.drawable.ic_link, enabled = snapshot.ready)
                GlassButton(tr("Save .cer"), {
                    exporting = model.runtime.value?.tls?.ca; exportCa.launch(HubTrust.FILE)
                }, Modifier.weight(1f), icon = R.drawable.ic_download, enabled = snapshot.ready)
            }
            if (snapshot.fingerprint.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        QeftoText(tr("SHA-256 fingerprint: check it matches on the other device"), style = Qefto.type.caption, color = QeftoColors.Muted)
                        Column { HubTrust.fingerprintLines(snapshot.fingerprint).forEach { QeftoText(it, style = Qefto.type.caption, color = QeftoColors.Silver) } }
                    }
                    GlassIconButton(R.drawable.ic_copy, tr("Copy fingerprint"), {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Qefto certificate fingerprint", snapshot.fingerprint))
                        toast.show(tr("Fingerprint copied"))
                    })
                }
            }
            GlassDivider()
            QeftoText(tr("Steps for the other device"), style = Qefto.type.headline)
            GlassSegmented(HubTrust.Platform.entries.map { it to it.label }, platform, { platformName = it.name }, Modifier.fillMaxWidth())
            HubTrust.steps(platform).forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    QeftoText(num("${index + 1}."), style = Qefto.type.callout, color = QeftoColors.Muted)
                    QeftoText(step, Modifier.weight(1f), style = Qefto.type.callout)
                }
            }
            HubTrust.secureAddresses(snapshot.urls).takeIf { it.isNotEmpty() && !snapshot.encryptedOnly }?.let { secure ->
                Note(tr("Then open the https:// address instead: {}.", secure.joinToString(", ")))
            }
            WarningNote(tr("Never tap through the browser warning on a network you don't trust. If the fingerprint doesn't match, don't install the file."))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Clipboard (shared text and links)
// ---------------------------------------------------------------------------------------------

/** The clipboard on a phone that joined another phone's hub (373): what the hub shows this phone, and what it sends goes there. */
@Composable
private fun JoinedClipboard() {
    val clips by Sharing.clips.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    ClipboardPage(clips, Sharing.me,
        post = { text, to -> runCatching { Sharing.postText(text, to) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; toast.show(told(userError(it)), error = true) }.isSuccess },
        remove = { id -> runCatching { Sharing.removeText(id) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; toast.show(told(userError(it)), error = true) } })
}

/** The hub's shared clipboard as phone [me] of the hub sees it. [post] says whether the hub has the text. */
@Composable
internal fun ClipboardPage(clips: List<RoomClip>, me: String, post: suspend (String, SendTo) -> Boolean, remove: suspend (String) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val sent = dev.nostafobic.qefto.design.rememberSentFx(tr("Sent"))
    // 373 (the owner: "there's no device selection menu in the clipboard section, implement one like the send section").
    val devices by Sharing.devices.collectAsStateWithLifecycle()
    var to by rememberSaveable(stateSaver = SendTo.Saver) { mutableStateOf(SendTo()) }
    var choosing by remember { mutableStateOf(false) }
    fun send() {
        if (sending) return
        val now = text; val who = to
        sending = true
        scope.launch {
            try {
                if (post(now, who)) {
                    if (text == now) text = ""
                    sent.sent(); toast.show(if (who.everyone) tr("Shared with everyone in the hub") else tr("Sent to {}", who.words(devices)))
                }
            } finally { sending = false }
        }
    }
    QeftoPage {
        LargeTitle(tr("Share"), intro = PageIntro("hub.clipboard", tr("Send text and links between this phone and the devices in the hub. Cleared when the hub stops.")))
        // A text can wait for a device that joins later, so Everyone can be sent to with nobody here yet.
        Tile(tr("Send to"), if (devices.isEmpty() && to.everyone) tr("Everyone · nobody here yet") else to.words(devices), R.drawable.ic_people, Modifier.fillMaxWidth(), wide = true) { choosing = true }
        GlassPanel {
            GlassField(text, { text = it.take(HubBoard.MAX_CHARS) }, label = tr("Text or link"), placeholder = tr("Type or paste here"), singleLine = false)
            dev.nostafobic.qefto.design.ButtonRow {
                // N-354: once the hub has it, the sweep and "Sent" on the button.
                GlassButton(tr("Send"), ::send, Modifier.weight(1f),
                    icon = R.drawable.ic_link, kind = ButtonKind.Primary, enabled = !sending && text.isNotBlank() && (to.everyone || to.devices(devices).isNotEmpty()), sent = sent)
                GlassButton(tr("Paste"), {
                    context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(context)
                        ?.toString()?.let { text = it.take(HubBoard.MAX_CHARS) }
                }, Modifier.weight(1f), icon = R.drawable.ic_clipboard, kind = ButtonKind.Secondary)
            }
        }
        // 376: a text unfolds as it comes and folds away as it's removed.
        ComingRows(clips, key = { it.id }, gap = QeftoSpace.l, divided = false, empty = {
            EmptyState(R.drawable.ic_clipboard, tr("Nothing shared yet"), tr("What you send, and what others send to this phone, appears here."))
        }) { clip ->
            GlassPanel {
                Note(listOf(if (clip.from == me) tr("From this phone") else tr("From {}", clip.fromName), told(clip.audience)).filter { it.isNotEmpty() }.joinToString(" · "))
                QeftoText(clip.text, style = Qefto.type.body, maxLines = 12)
                dev.nostafobic.qefto.design.ButtonRow {
                    GlassButton(tr("Copy"), {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Qefto", clip.text))
                        toast.show(tr("Copied"))
                    }, Modifier.weight(1f), icon = R.drawable.ic_copy)
                    normalizedLink(clip.text)?.takeIf { clip.text.trim().startsWith("http") }?.let { url ->
                        GlassButton(tr("Open"), { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_chevron, kind = ButtonKind.Secondary)
                    }
                    // A joined phone can take back its own; the hub phone, any.
                    if (me == "host" || clip.from == me) GlassButton(tr("Remove"), { scope.launch { remove(clip.id) } }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_trash, kind = ButtonKind.Danger)
                }
            }
        }
    }
    if (choosing) SendToSheet(to, devices, close = { choosing = false }) { to = it }
}

/** Not on Wi-Fi (owner, beta11): join one, turn on the hotspot, or use remote access. */
@Composable
private fun NoWifiCard(hasAddress: Boolean, remote: () -> Unit) {
    val context = LocalContext.current
    GlassPanel {
        SectionTitle(tr("Not on Wi-Fi"), if (hasAddress) tr("If this phone's hotspot is on, the other phone can join it and connect with a pairing code.")
            else tr("Both phones need to be on the same network."))
        Note(tr("Join the same Wi-Fi as the other phone, or turn on this phone's hotspot and connect the other phone to it. Far apart? Use remote access."))
        dev.nostafobic.qefto.design.ButtonRow {
            GlassButton(tr("Wi-Fi"), { openWifiSettings(context) }, Modifier.weight(1f), icon = R.drawable.ic_wifi)
            GlassButton(tr("Hotspot"), { openHotspotSettings(context) }, Modifier.weight(1f), icon = R.drawable.ic_hotspot)
            GlassButton(tr("Remote"), remote, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
        }
    }
}

internal fun openWifiSettings(context: android.content.Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Android has no public hotspot screen; these open it on most phones, then fall back to network settings. */
internal fun openHotspotSettings(context: android.content.Context) {
    val tries = listOf(
        Intent("android.settings.TETHER_SETTINGS"),
        Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
        Intent(Settings.ACTION_WIRELESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (intent in tries) if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
}

/** Whether the phone's current network is Wi-Fi (or Ethernet), kept up to date while shown. */
@Composable
private fun rememberOnWifi(): Boolean {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(ConnectivityManager::class.java) }
    fun look() = runCatching {
        manager?.getNetworkCapabilities(manager.activeNetwork)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } ?: false
    }.getOrDefault(true)
    // Looked at before the page is drawn, so the advice is there from the start instead of coming in later.
    var on by remember { mutableStateOf(look()) }
    DisposableEffect(Unit) {
        fun check() { on = look() }
        check()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = check()
            override fun onLost(network: Network) = check()
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = check()
        }
        val registered = runCatching { manager?.registerDefaultNetworkCallback(callback) }.isSuccess
        onDispose { if (registered) runCatching { manager?.unregisterNetworkCallback(callback) } }
    }
    return on
}

// ---------------------------------------------------------------------------------------------
// Remote access (N-35)
// ---------------------------------------------------------------------------------------------

@Composable
internal fun RemotePage(snapshot: HubSnapshot, back: (() -> Unit)?, findVpns: (() -> List<VpnLink>)? = null) {
    val context = LocalContext.current
    val settings by RemoteAccess.settings.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { RemoteAccess.load(context) }
    var qr by remember { mutableStateOf("") }
    // beta60: with the hub off, the port it will use (Hub › Settings), not always the default.
    val port = HubService.current.value?.port ?: remember { GrabStore.get(context).settings.value.hubPort }
    // beta60 (owner): the phone's VPNs are read on their own, every two seconds while this page is open, so a
    // connected Tailscale shows even with the hub off (it used to be looked for only among the hub's addresses).
    var links by remember { mutableStateOf(emptyList<VpnLink>()) }
    LaunchedEffect(Unit) {
        while (true) {
            links = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { findVpns?.invoke() ?: vpnLinks(vpnsCarryingEverything(context)) }.getOrDefault(emptyList())
            }
            delay(2_000)
        }
    }
    // beta81: 1.1.1.1 can't be a way in at all, so it counts as no VPN here and its address isn't offered.
    val usable = links.filter { it.name != WARP_NAME }
    val vpnUrls = usable.map { "http://${it.address}:$port" }.filter { it in snapshot.urls }
    QeftoPage {
        LargeTitle(tr("Remote access"), onBack = back, intro = PageIntro("hub.remote", tr("Reach this hub away from home. Every device still needs the pairing code from this phone.")))
        GlassPanel {
            SectionTitle("Tailscale", tr("Your own devices, anywhere"))
            Note(tr("Install Tailscale on this phone and on the device you'll use, sign in to both with the same account, then turn this on. Only devices in your own Tailscale network can reach the hub, and Tailscale encrypts everything between them, so browsers use its plain http:// address. ZeroTier and WireGuard work the same way."))
            ToggleRow(tr("Listen on VPN networks"), tr("Tailscale, ZeroTier or WireGuard on this phone"), settings.vpn, { RemoteAccess.save(context, settings.copy(vpn = it)) })
            val internet = links.filter { it.internet }
            internet.forEach { WarningNote(internetVpnNote(it)) }
            // The status line counts private networks only: a VPN for the internet gets the note above instead of
            // "connected", and the note already says which VPNs work, so "isn't connected" isn't repeated under it.
            vpnNote(links.filterNot { it.internet }, settings.vpn, snapshot.running, vpnUrls.isNotEmpty())
                ?.takeUnless { (_, tone) -> tone == NoteTone.Problem && internet.isNotEmpty() }?.let { (text, tone) ->
                if (tone == NoteTone.Problem) WarningNote(text)
                else Note(text, if (tone == NoteTone.Good) QeftoColors.Success else QeftoColors.Muted)
                if (tone == NoteTone.Good && !snapshot.running) StartHubButton()
            }
            if (settings.vpn && vpnUrls.isNotEmpty()) FlowRowSpaced { vpnUrls.forEach { url -> GlassButton(url, { qr = url }, icon = R.drawable.ic_scan) } }
            GlassButton(tr("Get Tailscale"), {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tailscale.com/download")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, icon = R.drawable.ic_link, kind = ButtonKind.Link)
        }
        // beta75 (owner: "remove the others", N-167): your own tunnel, bore and SSH are in removed_features/remote-tunnels/.
    }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
}

/** An icon in a soft round well, as in the owner's reference designs. */
@Composable
private fun IconWell(icon: Int) {
    Box(Modifier.size(46.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
        QeftoIcon(icon, null, size = 22.dp, tint = QeftoColors.White)
    }
}
