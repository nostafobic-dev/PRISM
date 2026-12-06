package dev.nostafobic.prism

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassChip
import dev.nostafobic.prism.design.GlowDot
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassSurface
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
import dev.nostafobic.prism.design.entrance
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismFx
import dev.nostafobic.prism.design.rememberPrismFx
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage
import dev.nostafobic.prism.ui.shell.SubTabs
import dev.nostafobic.prism.ui.shell.Destination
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
        Destination.HubShare -> ShareTab(go)
        Destination.HubBroadcast -> SubTabs(listOf(false to "Go live", true to "Watch"), watching, { watching = it }) { watch ->
            if (watch) WatchPage(go) else BroadcastStudio(null)
        }
        Destination.HubClipboard -> if (snapshot.running) ClipboardPage(snapshot, model, null) else HubGate("Clipboard", notifications)
        Destination.HubSettings -> HubSettingsPage(store, prefs, snapshot)
        else -> {
            BackHandler(inner != HubInner.Home) { inner = HubInner.Home }
            // beta64: Browser setup and Remote access come in from the right; back to the Hub tab, from the left.
            dev.nostafobic.prism.design.PageSwitch(inner, label = "Hub page", forward = { _, to -> to != HubInner.Home }) { page ->
                when (page) {
                    HubInner.Home -> HubHome(snapshot, open = { inner = it }, notifications)
                    HubInner.Browsers -> if (snapshot.running) BrowserSetupPage(snapshot, model) { inner = HubInner.Home }
                        else HubGate("Browsers", notifications) { inner = HubInner.Home }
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
    PrismPage {
        LargeTitle("Settings", "How the hub listens and shares.")
        GlassPanel {
            SectionTitle("Port", "Browsers open http://this-phone:${prefs.hubPort}")
            Note("Change it if another app already uses ${Preferences.HUB_PORT}, or your network blocks it. Any number from 1024 to 65535.")
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                GlassField(port, { port = it.filter(Char::isDigit).take(5) }, Modifier.weight(1f), placeholder = Preferences.HUB_PORT.toString(),
                    isError = port.length >= 4 && !valid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                GlassButton("Save", {
                    store.setPreferences { it.copy(hubPort = number!!) }
                    if (snapshot.running) { HubService.stop(context); HubService.start(context); toast.show("Hub restarted on port $number") }
                    else toast.show("The hub will use port $number")
                }, kind = ButtonKind.Primary, enabled = valid && number != prefs.hubPort)
            }
            if (prefs.hubPort != Preferences.HUB_PORT) GlassButton("Back to ${Preferences.HUB_PORT}", {
                port = Preferences.HUB_PORT.toString()
                store.setPreferences { it.copy(hubPort = Preferences.HUB_PORT) }
                if (snapshot.running) { HubService.stop(context); HubService.start(context) }
            }, kind = ButtonKind.Quiet)
            Note("Paired browsers need the new address after a change; scan the QR code on the Hub tab again.")
        }
        GlassPanel {
            SectionTitle("Privacy")
            Note("The hub only answers devices that entered this phone's pairing code. Shared files, clipboard items and sessions are kept in memory and cleared when the hub stops.")
            if (snapshot.running) GlassButton("Stop the hub", { HubService.stop(context) }, kind = ButtonKind.Danger)
        }
    }
}

/** Shown instead of a blank page when a section needs this phone's hub (audit F-08). */
@Composable
private fun HubGate(title: String, notifications: () -> Unit, back: (() -> Unit)? = null) {
    val context = LocalContext.current
    val joined by PhoneSend.state.collectAsStateWithLifecycle()
    PrismPage {
        LargeTitle(title, onBack = back)
        if (joined is PhoneSend.State.Connected) EmptyState(R.drawable.ic_hub, "This works on the hub phone",
            "For now, the shared clipboard is on the phone that runs the hub, and in browsers paired with it.")
        else EmptyState(R.drawable.ic_hub, "Start the hub", "This section works while this phone's hub is running.") {
            GlassButton("Start hub", { startHub(context); notifications() }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home (beta59, owner): the hub's state and connecting are one panel; the devices and remote access are here too.
// ---------------------------------------------------------------------------------------------

private enum class HubStatus { Off, Starting, Running, Attention, Joined }

@Composable
private fun HubHome(snapshot: HubSnapshot, open: (HubInner) -> Unit, notifications: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val fx = rememberPrismFx()
    val joinState by PhoneSend.state.collectAsStateWithLifecycle()
    val devices by Sharing.devices.collectAsStateWithLifecycle()
    val link = (joinState as? PhoneSend.State.Connected)?.link
    var qr by remember { mutableStateOf("") }
    var pairing by remember { mutableStateOf(false) }
    var ending by remember { mutableStateOf<HubPeer?>(null) }
    val wifi = rememberOnWifi()
    // Pull down to look for the phone's addresses again (Wi-Fi changed, hotspot on, VPN up).
    dev.nostafobic.prism.design.PullToRefresh({ kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { HubService.current.value?.refresh() } } }) {
    PrismPage {
        LargeTitle("Hub", "One phone runs the hub. Nearby phones and browsers connect to it once, then share with each other.")
        GlassPanel(Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.card))) {
            // beta53: the state's dot changes colour and rings once when it changes, the words roll over, and the
            // buttons trade places.
            val status = when {
                link != null -> HubStatus.Joined
                !snapshot.running -> HubStatus.Off
                snapshot.ready -> HubStatus.Running
                snapshot.error.isNotBlank() -> HubStatus.Attention
                else -> HubStatus.Starting
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                dev.nostafobic.prism.design.StateDot(when (status) {
                    HubStatus.Off -> PrismColors.Faint
                    HubStatus.Starting -> PrismColors.Caution
                    HubStatus.Running, HubStatus.Joined -> PrismColors.Mint
                    HubStatus.Attention -> PrismColors.Fault
                }, status)
                AnimatedContent(status, Modifier.weight(1f), transitionSpec = {
                    (slideInVertically(spring(dampingRatio = 0.85f, stiffness = 420f)) { it / 3 } + fadeIn(tween(200, delayMillis = 40))) togetherWith
                        (slideOutVertically(tween(160)) { -it / 4 } + fadeOut(tween(120))) using androidx.compose.animation.SizeTransform(clip = false)
                }, label = "Hub status") { shown ->
                    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                        PrismText(when (shown) {
                            HubStatus.Off -> "Hub is off"
                            HubStatus.Running -> "Hub is running"
                            HubStatus.Attention -> "Hub needs attention"
                            HubStatus.Starting -> "Starting…"
                            HubStatus.Joined -> "Connected to a hub"
                        }, style = Prism.type.headline)
                        Note(when {
                            shown == HubStatus.Joined -> "${link?.hostPort.orEmpty()} · " + when (devices.size) { 0 -> "nobody else yet"; 1 -> "1 device"; else -> "${devices.size} devices" }
                            shown == HubStatus.Off -> "Start it here, or join the hub on another phone below."
                            snapshot.urls.isEmpty() -> snapshot.error.ifBlank { "Join Wi-Fi or turn on this phone's hotspot to get a local address." }
                            else -> when (snapshot.peers.size) { 0 -> "No devices yet"; 1 -> "1 device connected"; else -> "${snapshot.peers.size} devices connected" }
                        })
                    }
                }
                AnimatedContent(status == HubStatus.Off, transitionSpec = {
                    (scaleIn(spring(dampingRatio = 0.6f, stiffness = 520f), initialScale = 0.8f) + fadeIn(tween(160))) togetherWith
                        (scaleOut(tween(140), targetScale = 0.85f) + fadeOut(tween(120))) using androidx.compose.animation.SizeTransform(clip = false)
                }, label = "Hub switch") { off ->
                    when {
                        off -> GlassButton("Start", { startHub(context); notifications(); fx.start() }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
                        link != null -> GlassButton("Disconnect", { PhoneSend.disconnect(); toast.show("Disconnected from the hub") }, kind = ButtonKind.Danger)
                        else -> GlassButton("Stop", { HubService.stop(context) }, kind = ButtonKind.Danger)
                    }
                }
            }
            androidx.compose.animation.AnimatedVisibility(link == null && snapshot.urls.isNotEmpty(),
                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) + fadeIn(tween(220, delayMillis = 80)),
                exit = shrinkVertically(tween(220)) + fadeOut(tween(140))) {
                FlowRowSpaced {
                    snapshot.urls.forEach { url ->
                        GlassButton(url, { qr = url }, Modifier.entrance(), icon = R.drawable.ic_scan, kind = ButtonKind.Secondary)
                    }
                }
            }
            // Connecting: hosting shows the pairing code; otherwise this phone can join the hub on another one.
            if (link == null) {
                GlassDivider()
                AnimatedContent(snapshot.running, transitionSpec = {
                    (fadeIn(tween(220, delayMillis = 60)) + expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f))) togetherWith
                        (fadeOut(tween(120)) + shrinkVertically(tween(200))) using androidx.compose.animation.SizeTransform(clip = false)
                }, label = "Connect") { hosting ->
                    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                        if (hosting) {
                            SectionTitle("Connect a device", "Pairing happens once. On a PRISM phone: Hub › Scan QR code. In a browser: open an address above, then type the code.")
                            dev.nostafobic.prism.design.ButtonRow {
                                GlassButton("Pairing code", { pairing = true }, Modifier.weight(1f), icon = R.drawable.ic_shield, kind = ButtonKind.Primary, enabled = snapshot.ready)
                                GlassButton("Browser setup", { open(HubInner.Browsers) }, Modifier.weight(1f), icon = R.drawable.ic_link)
                            }
                        } else JoinForm()
                    }
                }
            }
        }
        if (snapshot.running && link == null && (!wifi || snapshot.urls.isEmpty())) NoWifiCard(snapshot.urls.isNotEmpty()) { open(HubInner.Remote) }
        // beta59 (owner): the devices moved here from their own tab.
        if (snapshot.running && link == null) GlassPanel {
            SectionTitle("Devices", "Connected with a pairing code. A session ends after four hours, or when you end it.")
            if (snapshot.peers.isEmpty()) Note("Nobody yet. Tap Pairing code and scan it on the other phone, or type it in a browser.")
            snapshot.peers.forEachIndexed { index, peer ->
                if (index > 0) GlassDivider()
                Row(Modifier.entrance(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    dev.nostafobic.prism.design.StateDot(PrismColors.Mint, true)
                    Column(Modifier.weight(1f)) {
                        PrismText(peer.name, style = Prism.type.headline)
                        Note(if (peer.app) "PRISM phone" else "Browser")
                    }
                    GlassButton("End", { ending = peer }, kind = ButtonKind.Quiet)
                }
            }
        }
        if (link != null) GlassPanel {
            SectionTitle("Devices", "Everyone in this hub. Send to any of them in the Share tab.")
            if (devices.isEmpty()) Note("Looking…")
            devices.forEachIndexed { index, device ->
                if (index > 0) GlassDivider()
                Row(Modifier.entrance(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    dev.nostafobic.prism.design.StateDot(PrismColors.Mint, true)
                    Column(Modifier.weight(1f)) {
                        PrismText(senderName(device.id, device.name), style = Prism.type.headline)
                        Note(when { device.host -> "Runs the hub"; device.app -> "PRISM phone"; else -> "Browser" })
                    }
                }
            }
        }
        if (link == null) Tile("Remote access", "Reach this hub away from home with Tailscale or a tunnel", R.drawable.ic_link, Modifier.fillMaxWidth(), wide = true) {
            open(HubInner.Remote)
        }
        if (snapshot.notice.isNotBlank()) Note(snapshot.notice)
    }
    }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
    if (pairing) PairSheet(snapshot) { pairing = false }
    ending?.let { peer ->
        GlassDialog(onDismiss = { ending = null }, title = "Disconnect ${peer.name}?", actions = {
            GlassButton("Keep", { ending = null }, kind = ButtonKind.Quiet)
            GlassButton("Disconnect", { HubService.current.value?.access?.revoke(peer.id); toast.show("${peer.name} disconnected"); ending = null }, kind = ButtonKind.Danger)
        }) { Note("This ends its session, transfers and streams at once. It needs a new pairing code to come back.") }
    }
}

/**
 * The pairing code (beta59, owner: pairing happens once, here). A PRISM phone scans the QR code, which carries this
 * phone's address, its certificate's fingerprint and the code; a browser types the code. While it's open, a fresh code
 * appears when one is used or runs out, so several devices can pair in a row. Done only hides it.
 */
@Composable
internal fun PairSheet(snapshot: HubSnapshot, onClose: () -> Unit) {
    val hub by HubService.current.collectAsStateWithLifecycle()
    var code by remember(hub) { mutableStateOf<Ticket?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var paired by remember { mutableStateOf(0) }
    val fx = rememberPrismFx()
    LaunchedEffect(hub) {
        val access = hub?.access ?: return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            val current = code
            val status = current?.let { access.status("pair", it.code) }
            if (status == CodeStatus.Used) { paired++; fx.success() }
            if (current == null || status != CodeStatus.Active) code = access.issue("pair")
            delay(500)
        }
    }
    var chosen by rememberSaveable { mutableStateOf("") }
    val url = snapshot.urls.firstOrNull { it == chosen } ?: snapshot.urls.firstOrNull().orEmpty()
    GlassDialog(onDismiss = onClose, title = "Pair a device", actions = { GlassButton("Done", onClose, kind = ButtonKind.Primary) }) {
        val ticket = code
        if (url.isEmpty() || ticket == null || snapshot.fingerprint.isBlank()) Note("Join Wi-Fi or turn on this phone's hotspot first, so other devices can reach it.", PrismColors.Caution)
        else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QrImage(PhoneLink.of(url, snapshot.fingerprint, ticket.code), "QR code to connect a phone to this hub", Modifier.fillMaxWidth(0.62f))
            }
            Note("PRISM phone: Hub › Scan QR code. Browser: open $url and type the code.")
            if (snapshot.urls.size > 1) GlassSelect("Network", url, snapshot.urls.map { it to it }, { chosen = it })
            dev.nostafobic.prism.design.CodeBoxes(ticket.code, Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.control)))
            // beta62 (owner): the code can be copied, as on the broadcast's viewer code.
            dev.nostafobic.prism.design.CopyButton(ticket.code, Modifier.fillMaxWidth(), label = "Copy code")
            val left = ((ticket.until - now) / 1000).coerceAtLeast(0)
            Note("Works once · ${left}s · a new code appears when it's used or runs out" + if (paired > 0) " · $paired paired" else "", PrismColors.Mint)
            GlassProgress(((ticket.until - now).toFloat() / ticket.ttlMs).coerceIn(0f, 1f))
        }
    }
}

/**
 * Joining the hub on another phone (beta59, owner): scan its QR code (or a screenshot of it), or type its address and
 * pairing code. A typed address shows the other phone's fingerprint to compare first.
 */
@Composable
private fun JoinForm() {
    val context = LocalContext.current
    val toast = LocalToast.current
    val state by PhoneSend.state.collectAsStateWithLifecycle()
    var address by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    // The fingerprint from a scanned QR code, kept while the address it came with stays unchanged.
    var scannedCa by rememberSaveable { mutableStateOf<String?>(null) }
    val link = PhoneLink.parse(address)
    val scanner = rememberQrScanner(onText = { text ->
        val scanned = PhoneLink.parse(text)
        if (scanned == null || scanned.ca == null) toast.show("That QR code isn't a PRISM hub's pairing code.")
        else {
            address = scanned.hostPort; scannedCa = scanned.ca
            scanned.code?.let { code = it; PhoneSend.connect(context, scanned, it) }
        }
    }, onFail = { toast.show(it) })
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
        SectionTitle("Join a hub", "Connect once to the phone that runs the hub: same Wi-Fi, its hotspot, or a VPN.")
        when (val s = state) {
            is PhoneSend.State.Confirm -> {
                Note("A typed address can't prove which phone answers. Check that this matches the fingerprint in Hub › Browser setup on the other phone.")
                Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(PrismRadius.control)).padding(PrismSpace.m)) {
                    dev.nostafobic.prism.watch.WatchTrust.pretty(s.ca).forEach {
                        PrismText(it, style = Prism.type.callout.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                    }
                }
                dev.nostafobic.prism.design.ButtonRow {
                    GlassButton("Cancel", PhoneSend::disconnect, Modifier.weight(1f), kind = ButtonKind.Quiet)
                    GlassButton("They match", { PhoneSend.confirm(context, s) }, Modifier.weight(1f), kind = ButtonKind.Primary)
                }
            }
            else -> {
                val connecting = s is PhoneSend.State.Connecting
                dev.nostafobic.prism.design.ButtonRow {
                    GlassButton("Scan QR code", scanner.camera, Modifier.weight(1f), icon = R.drawable.ic_scan, kind = ButtonKind.Primary, enabled = !connecting)
                    GlassButton("Screenshot", scanner.picture, Modifier.weight(1f), icon = R.drawable.ic_image, enabled = !connecting)
                }
                GlassField(address, { address = it.trim().take(120); scannedCa = null }, Modifier.fillMaxWidth(), label = "Address", placeholder = "192.168.1.5:7743",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), isError = address.length > 6 && link == null)
                GlassField(code, { code = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' }.take(8) }, Modifier.fillMaxWidth(),
                    label = "Pairing code", placeholder = "8 characters",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false))
                if (s is PhoneSend.State.Failed) Note(s.message, PrismColors.Fault)
                GlassButton(if (connecting) "Connecting…" else "Connect", {
                    link?.let { PhoneSend.connect(context, it.copy(ca = it.ca ?: scannedCa), code) }
                }, Modifier.fillMaxWidth(), enabled = link != null && code.length == 8 && !connecting)
            }
        }
    }
}

/**
 * Broadcast › Watch. beta69 (owner: "remove the broadcast link sharing completely, users now need to connect first and
 * then they can watch"): the broadcast on the hub this phone joined in Hub › Connect, ready to watch; nothing to scan or
 * type. A phone that isn't connected is sent to connect first; the hub's own phone broadcasts from Go live.
 */
@Composable
private fun WatchPage(go: (Destination) -> Unit) {
    val context = LocalContext.current
    val room by Sharing.room.collectAsStateWithLifecycle()
    val live by Sharing.broadcast.collectAsStateWithLifecycle()
    PrismPage {
        LargeTitle("Broadcast", "Watch the hub's videos or live screen, here in PRISM.")
        val shown = live
        when {
            room == null -> EmptyState(R.drawable.ic_hub, "Connect to a hub first",
                "Broadcasts play on the devices connected to the hub. Join it in Hub › Connect, then come back here.") {
                GlassButton("Connect to a hub", { go(Destination.Hub) }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
            }
            room is HostRoom -> EmptyState(R.drawable.ic_cast, "This phone is the hub",
                "The devices connected to it watch what you broadcast. Start one in Go live.")
            shown == null -> EmptyState(R.drawable.ic_cast, "No broadcast right now", "When the hub's phone starts one, it appears here.")
            else -> GlassPanel(Modifier.entrance()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    if (shown.screen || shown.party) dev.nostafobic.prism.design.LiveBadge() else StatusDot(PrismColors.Mint)
                    PrismText(shown.title, Modifier.weight(1f), style = Prism.type.title, maxLines = 2)
                }
                Note(when {
                    shown.screen -> "Live screen from the hub's phone"
                    shown.party -> "Watch party on: everyone watches together, the host picks and plays"
                    else -> "${shown.files} video${if (shown.files == 1) "" else "s"} to watch"
                })
                GlassButton(if (shown.screen || shown.party) "Watch live" else "Watch", { dev.nostafobic.prism.watch.WatchActivity.open(context, shown.id) },
                    Modifier.fillMaxWidth(), icon = R.drawable.ic_play, kind = ButtonKind.Primary)
            }
        }
        Note("Only devices connected to the hub can watch, through the same secure connection they share files on.")
    }
}

@Composable
private fun Tile(title: String, detail: String, icon: Int, modifier: Modifier, wide: Boolean = false, live: Boolean = false,
    status: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    Box(
        modifier.entrance().heightIn(min = if (wide) 92.dp else 132.dp)
            .prismClickable(label = "Open $title", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .glass(shape, Prism.glass)
            .padding(PrismSpace.l)
            .semantics { contentDescription = "$title. $detail" },
    ) {
        if (wide) Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m),
            verticalAlignment = Alignment.CenterVertically) {
            IconWell(icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                PrismText(title, style = Prism.type.headline)
                Note(detail)
            }
            when {
                live -> GlassChip("Live", leading = { GlowDot(PrismColors.Mint) })
                status != null -> GlassChip(status)
                else -> PrismIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = PrismColors.Muted)
            }
        } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconWell(icon)
                Box(Modifier.weight(1f))
                if (live) StatusDot(PrismColors.Mint)
            }
            Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                PrismText(title, style = Prism.type.headline)
                Note(detail)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowSpaced(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) { content() }
}

@Composable
internal fun QrDialog(text: String, onClose: () -> Unit) {
    GlassDialog(onDismiss = onClose, title = "Scan to open", actions = { GlassButton("Done", onClose, kind = ButtonKind.Primary) }) {
        QrImage(text, "QR code for $text", Modifier.fillMaxWidth())
        PrismText(text, style = Prism.type.callout)
        dev.nostafobic.prism.design.CopyButton(text, label = "Copy address")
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
    Image(image, description, modifier.aspectRatio(1f).glass(RoundedCornerShape(22.dp), GlassStyle.Clear).padding(PrismSpace.s))
}

// ---------------------------------------------------------------------------------------------
// Connect + Trust
// ---------------------------------------------------------------------------------------------

/** Hub › Browser setup: trusting this phone's certificate in a browser, its addresses, and the pairing code. */
@Composable
internal fun BrowserSetupPage(snapshot: HubSnapshot, model: HubViewModel, back: () -> Unit) {
    val context = LocalContext.current
    var exporting by remember { mutableStateOf<X509Certificate?>(null) }
    val exportCa = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pkix-cert")) { uri ->
        val cert = exporting
        if (uri != null && cert != null) model.work {
            requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(cert.encoded) }
            "Certificate saved. Install it as a trusted CA on the other device."
        }
    }
    var platformName by rememberSaveable { mutableStateOf(HubTrust.Platform.Android.name) }
    val platform = HubTrust.Platform.valueOf(platformName)
    val toast = LocalToast.current
    PrismPage {
        LargeTitle("Browser setup", "Connect a computer or any browser on the same network.", onBack = back)
        var pairing by remember { mutableStateOf(false) }
        if (pairing) PairSheet(snapshot) { pairing = false }
        // beta71 (owner, N-161): browsers on Wi-Fi, the hotspot or a VPN use plain http://, so trusting the certificate
        // moved below as the encrypted way (needed for tunnels, optional on Wi-Fi).
        GlassPanel {
            SectionTitle("1 · Open the address", "On the other device, open one of these in a browser.")
            if (snapshot.urls.isEmpty()) Note(snapshot.error.ifBlank { "Join Wi-Fi or turn on this phone's hotspot to get a local address." }, PrismColors.Caution)
            snapshot.urls.forEach { url ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    PrismText(url, Modifier.weight(1f), style = Prism.type.headline)
                    dev.nostafobic.prism.design.CopyButton(url, kind = ButtonKind.Quiet)
                }
            }
            if (snapshot.urls.any { it.startsWith("http://") }) Note(HubTrust.PLAIN, PrismColors.Caution)
            GlassDivider()
            SectionTitle("2 · Enter a pairing code", "Codes work once and last two minutes.")
            GlassButton("Pairing code", { pairing = true }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary, enabled = snapshot.ready)
        }
        GlassPanel {
            SectionTitle("Encrypted in a browser", "Needed for tunnels, optional on Wi-Fi. Once on each device.")
            Note(HubTrust.WHY)
            // beta55 (owner): button rows share the width equally instead of wrapping at different widths.
            dev.nostafobic.prism.design.ButtonRow {
                GlassButton("Share", {
                    model.work { hub ->
                        val cert = requireNotNull(hub.tls).ca.encoded
                        val file = java.io.File(context.cacheDir, "hub-trust/${HubTrust.FILE}")
                        file.parentFile?.mkdirs(); file.writeBytes(cert)
                        val uri = GrabFiles.uriFor(context, file)
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pkix-cert"; putExtra(Intent.EXTRA_STREAM, uri)
                            clipData = ClipData.newRawUri("PRISM public certificate", uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(Intent.createChooser(share, "Share public certificate").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        ""
                    }
                }, Modifier.weight(1f), icon = R.drawable.ic_link, enabled = snapshot.ready)
                GlassButton("Save .cer", {
                    exporting = model.runtime.value?.tls?.ca; exportCa.launch(HubTrust.FILE)
                }, Modifier.weight(1f), icon = R.drawable.ic_download, enabled = snapshot.ready)
            }
            if (snapshot.fingerprint.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                        PrismText("SHA-256 fingerprint: check it matches on the other device", style = Prism.type.caption, color = PrismColors.Muted)
                        Column { HubTrust.fingerprintLines(snapshot.fingerprint).forEach { PrismText(it, style = Prism.type.caption, color = PrismColors.Silver) } }
                    }
                    GlassIconButton(R.drawable.ic_copy, "Copy fingerprint", {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("PRISM certificate fingerprint", snapshot.fingerprint))
                        toast.show("Fingerprint copied")
                    })
                }
            }
            GlassDivider()
            PrismText("Steps for the other device", style = Prism.type.headline)
            GlassSegmented(HubTrust.Platform.entries.map { it to it.label }, platform, { platformName = it.name }, Modifier.fillMaxWidth())
            HubTrust.steps(platform).forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    PrismText("${index + 1}.", style = Prism.type.callout, color = PrismColors.Muted)
                    PrismText(step, Modifier.weight(1f), style = Prism.type.callout)
                }
            }
            HubTrust.secureAddresses(snapshot.urls).takeIf { it.isNotEmpty() }?.let { secure ->
                Note("Then open the https:// address instead: " + secure.joinToString(", ") + ".")
            }
            Note("Never tap through the browser warning on a network you don't trust. If the fingerprint doesn't match, don't install the file.",
                PrismColors.Caution)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Clipboard (shared text and links)
// ---------------------------------------------------------------------------------------------

@Composable
private fun ClipboardPage(snapshot: HubSnapshot, model: HubViewModel, back: (() -> Unit)?) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var text by rememberSaveable { mutableStateOf("") }
    PrismPage {
        LargeTitle("Clipboard", "Send text and links between this phone and paired browsers. Cleared when the hub stops.", onBack = back)
        GlassPanel {
            GlassField(text, { text = it.take(HubBoard.MAX_CHARS) }, label = "Text or link", placeholder = "Type or paste here", singleLine = false)
            dev.nostafobic.prism.design.ButtonRow {
                GlassButton("Send", { if (model.postClip(text)) { text = ""; toast.show("Shared with paired devices") } }, Modifier.weight(1f),
                    icon = R.drawable.ic_link, kind = ButtonKind.Primary, enabled = text.isNotBlank())
                GlassButton("Paste", {
                    context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(context)
                        ?.toString()?.let { text = it.take(HubBoard.MAX_CHARS) }
                }, Modifier.weight(1f), icon = R.drawable.ic_clipboard, kind = ButtonKind.Secondary)
            }
        }
        if (snapshot.clips.isEmpty()) EmptyState(R.drawable.ic_clipboard, "Nothing shared yet", "Items sent from here or from a paired browser appear on every device.")
        snapshot.clips.forEach { clip ->
            GlassPanel {
                Note("From ${if (clip.fromId == "host") "this phone" else clip.fromName}")
                PrismText(clip.text, style = Prism.type.body, maxLines = 12)
                dev.nostafobic.prism.design.ButtonRow {
                    GlassButton("Copy", {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("PRISM", clip.text))
                        toast.show("Copied")
                    }, Modifier.weight(1f), icon = R.drawable.ic_copy)
                    normalizedLink(clip.text)?.takeIf { clip.text.trim().startsWith("http") }?.let { url ->
                        GlassButton("Open", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }, Modifier.weight(1f), kind = ButtonKind.Quiet)
                    }
                    GlassButton("Remove", { model.removeClip(clip.id) }, Modifier.weight(1f), kind = ButtonKind.Quiet)
                }
            }
        }
    }
}

/** Not on Wi-Fi (owner, beta11): join one, turn on the hotspot, or use remote access. */
@Composable
private fun NoWifiCard(hasAddress: Boolean, remote: () -> Unit) {
    val context = LocalContext.current
    GlassPanel {
        SectionTitle("Not on Wi-Fi", if (hasAddress) "If this phone's hotspot is on, the other phone can join it and connect with a pairing code."
            else "Both phones need to be on the same network.")
        Note("Join the same Wi-Fi as the other phone, or turn on this phone's hotspot and connect the other phone to it. Far apart? Use remote access.")
        dev.nostafobic.prism.design.ButtonRow {
            GlassButton("Wi-Fi", { openWifiSettings(context) }, Modifier.weight(1f), icon = R.drawable.ic_wifi)
            GlassButton("Hotspot", { openHotspotSettings(context) }, Modifier.weight(1f), icon = R.drawable.ic_hotspot)
            GlassButton("Remote", remote, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Quiet)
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
    var on by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        fun check() {
            on = runCatching {
                manager?.getNetworkCapabilities(manager.activeNetwork)?.let {
                    it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                } ?: false
            }.getOrDefault(true)
        }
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
internal fun RemotePage(snapshot: HubSnapshot, back: (() -> Unit)?, findVpns: () -> List<VpnLink> = ::vpnLinks) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val settings by RemoteAccess.settings.collectAsStateWithLifecycle()
    val tunnel by RemoteAccess.tunnel.collectAsStateWithLifecycle()
    val ssh by RemoteAccess.ssh.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { RemoteAccess.load(context) }
    var address by rememberSaveable(settings.publicAddress) { mutableStateOf(settings.publicAddress) }
    var server by rememberSaveable(settings.boreServer) { mutableStateOf(settings.boreServer) }
    var secret by remember(settings.boreSecret) { mutableStateOf(settings.boreSecret) }
    var qr by remember { mutableStateOf("") }
    // beta60: with the hub off, the port it will use (Hub › Settings), not always the default.
    val port = HubService.current.value?.port ?: remember { GrabStore.get(context).settings.value.hubPort }
    // beta60 (owner): the phone's VPNs are read on their own, every two seconds while this page is open, so a
    // connected Tailscale shows even with the hub off (it used to be looked for only among the hub's addresses).
    var links by remember { mutableStateOf(emptyList<VpnLink>()) }
    LaunchedEffect(Unit) {
        while (true) {
            links = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { findVpns() }.getOrDefault(emptyList()) }
            delay(2_000)
        }
    }
    val vpnUrls = links.map { "http://${it.address}:$port" }.filter { it in snapshot.urls }
    PrismPage {
        LargeTitle("Remote access", "Reach this hub away from home. Every device still needs the pairing code from this phone.", onBack = back)
        GlassPanel {
            SectionTitle("Tailscale", "Recommended")
            Note("Install Tailscale on this phone and on the device you'll use, sign in to both with the same account, then turn this on. Only devices in your own Tailscale network can reach the hub, and Tailscale encrypts everything between them, so browsers use its plain http:// address. ZeroTier and WireGuard work the same way.")
            ToggleRow("Listen on VPN networks", "Tailscale, ZeroTier or WireGuard on this phone", settings.vpn, { RemoteAccess.save(context, settings.copy(vpn = it)) })
            vpnNote(links, settings.vpn, snapshot.running, vpnUrls.isNotEmpty())?.let { (text, tone) ->
                Note(text, when (tone) { NoteTone.Good -> PrismColors.Success; NoteTone.Hint -> PrismColors.Muted; NoteTone.Problem -> PrismColors.Caution })
                if (tone == NoteTone.Good && !snapshot.running) GlassButton("Start hub", { startHub(context) }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
            }
            if (settings.vpn && vpnUrls.isNotEmpty()) FlowRowSpaced { vpnUrls.forEach { url -> GlassButton(url, { qr = url }, icon = R.drawable.ic_scan) } }
            GlassButton("Get Tailscale", {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://tailscale.com/download")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, icon = R.drawable.ic_link, kind = ButtonKind.Quiet)
        }
        GlassPanel {
            SectionTitle("Your own tunnel", "Advanced")
            Note("Forward raw TCP (not HTTP) to this phone's port $port with a tunnel you run: playit.gg, Cloudflare TCP, frp or bore on your own server, or ssh -R. Enter the public address it gives you. PRISM adds it to its certificate, so the connection stays encrypted end to end.")
            GlassField(address, { address = it.take(200) }, Modifier.fillMaxWidth(), label = "Public address", placeholder = "example.playit.gg:12345",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
            val valid = address.isBlank() || RemoteAccess.parse(address) != null
            if (!valid) Note("Enter a host name and an optional port, like example.com or x.playit.gg:12345.", PrismColors.Fault)
            dev.nostafobic.prism.design.ButtonRow {
                GlassButton("Save", { RemoteAccess.save(context, settings.copy(publicAddress = address)); toast.show(when {
                    address.isBlank() -> "Public address removed"
                    snapshot.running -> "Saved. The hub accepts it in a moment."
                    else -> "Saved. The hub accepts it once it's on."
                }) }, Modifier.weight(1f), kind = ButtonKind.Primary, enabled = valid && address.trim() != settings.publicAddress)
                RemoteAccess.urls().firstOrNull { settings.publicAddress.isNotBlank() && it.contains(RemoteAccess.parse(settings.publicAddress)?.first ?: "-") }
                    ?.let { url -> GlassButton("Show link", { qr = url }, Modifier.weight(1f), icon = R.drawable.ic_scan) }
            }
            // beta60: the tunnel forwards to the hub, so say when there's nothing to reach yet.
            if (settings.publicAddress.isNotBlank() && !snapshot.running) Note("The hub is off, so your tunnel has nothing to reach yet. Start the hub (top of the Hub tab).", PrismColors.Caution)
        }
        SshPanel(settings, ssh, port, snapshot.running) { qr = it }
        GlassPanel {
            SectionTitle("Quick tunnel with bore", "Advanced")
            Note("PRISM opens a tunnel itself through a bore server, with nothing else to install. bore.pub is a free public server run by a volunteer: fine for trying, not guaranteed. For everyday use, run your own bore server and enter it here.")
            GlassField(server, { server = it.take(200) }, Modifier.fillMaxWidth(), label = "bore server", placeholder = RemoteAccess.DEFAULT_BORE,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), enabled = tunnel is RemoteAccess.Tunnel.Off || tunnel is RemoteAccess.Tunnel.Failed)
            GlassField(secret, { secret = it.take(200) }, Modifier.fillMaxWidth(), label = "Secret (only for your own server)", visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), enabled = tunnel is RemoteAccess.Tunnel.Off || tunnel is RemoteAccess.Tunnel.Failed)
            when (val t = tunnel) {
                RemoteAccess.Tunnel.Off -> Unit
                is RemoteAccess.Tunnel.Connecting -> Note("Connecting to ${t.server}…", PrismColors.Muted)
                is RemoteAccess.Tunnel.Open -> {
                    GlassButton(t.url, { qr = t.url }, icon = R.drawable.ic_scan)
                    if (!snapshot.running) Note("The tunnel is open, but the hub is off: start it so visitors reach it.", PrismColors.Caution)
                }
                is RemoteAccess.Tunnel.Failed -> Note(t.message, PrismColors.Fault)
            }
            if (tunnel is RemoteAccess.Tunnel.Off) GlassButton("Open tunnel", {
                RemoteAccess.save(context, settings.copy(boreServer = server, boreSecret = secret))
                RemoteAccess.startTunnel(port)
            }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = RemoteAccess.parse(server) != null)
            else GlassButton("Close tunnel", RemoteAccess::stopTunnel, Modifier.fillMaxWidth(), kind = ButtonKind.Danger)
            Note("While a tunnel or public address is on, anyone on the internet who finds it can reach the hub's pairing page. They still need the 8-character code from this phone, and PRISM pauses pairing for everyone after 30 wrong codes in 10 minutes.", PrismColors.Caution)
        }
        Note("Browsers on a tunnel or public address use https://, so they must trust the hub's certificate first: Hub › Browser setup › Encrypted in a browser.")
    }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
}

/**
 * Your own server over SSH (beta74, owner's plan step 4, N-166; docs/SSH_TUNNEL.md). The server, user and public port;
 * the setup line for the server (made with this phone's key, which is created then and stays in the Keystore); the line
 * for sshd_config; Connect, with the server's fingerprint to confirm the first time; and the state.
 */
@Composable
private fun SshPanel(settings: RemoteAccess.Settings, ssh: SshState, port: Int, hubOn: Boolean, showQr: (String) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var server by rememberSaveable(settings.sshServer) { mutableStateOf(settings.sshServer) }
    var user by rememberSaveable(settings.sshUser) { mutableStateOf(settings.sshUser) }
    var public by rememberSaveable(settings.sshPublicPort) { mutableStateOf(settings.sshPublicPort.toString()) }
    var forgetting by remember { mutableStateOf(false) }
    val next = settings.copy(sshServer = server, sshUser = user, sshPublicPort = public.toIntOrNull() ?: 0)
    val target = RemoteAccess.sshTarget(next)
    val idle = ssh is SshState.Off || ssh is SshState.Failed && !ssh.retrying || ssh is SshState.Confirm
    fun copy(label: String, text: String) {
        context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
    GlassPanel {
        SectionTitle("Your own server (SSH)", "Advanced")
        Note("PRISM logs in to a server you run and opens a public port there for the hub. Nothing to install on the server: it only needs this phone's key. The connection stays encrypted end to end.")
        GlassField(server, { server = it.take(200) }, Modifier.fillMaxWidth(), label = "Server", placeholder = "example.com or example.com:2222",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), enabled = idle)
        GlassField(user, { user = it.take(64) }, Modifier.fillMaxWidth(), label = "User name", placeholder = "you",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false), enabled = idle)
        GlassField(public, { public = it.filter(Char::isDigit).take(5) }, Modifier.fillMaxWidth(), label = "Public port", placeholder = RemoteAccess.DEFAULT_SSH_PUBLIC_PORT.toString(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), enabled = idle)
        if ((server.isNotBlank() || user.isNotBlank()) && target == null) Note("Enter the server (a host name, and :port if SSH isn't on 22), your user name and a public port from 1024 to 65535.", PrismColors.Fault)
        PrismText("On the server, once", style = Prism.type.headline)
        Note("1. Add the setup line to ~/.ssh/authorized_keys of that user. It lets this phone open the public port and nothing else.\n2. Add GatewayPorts clientspecified to /etc/ssh/sshd_config and restart SSH.\n3. Open the public port in the server's firewall.")
        dev.nostafobic.prism.design.ButtonRow {
            GlassButton("Copy setup line", {
                val chosen = public.toIntOrNull()?.takeIf { it in 1024..65535 }
                if (chosen == null) toast.show("Enter a public port from 1024 to 65535 first.", error = true)
                else scope.launch {
                    val line = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { SshWire.authorizedLine(SshKeys.key(context).blob, chosen) }.getOrNull()
                    }
                    if (line == null) toast.show("This phone couldn't make its SSH key.", error = true)
                    else { copy("PRISM SSH setup line", line); toast.show("Setup line copied") }
                }
            }, Modifier.weight(1f), icon = R.drawable.ic_key)
            GlassButton("Copy sshd line", { copy("sshd_config line", "GatewayPorts clientspecified"); toast.show("Copied: GatewayPorts clientspecified") },
                Modifier.weight(1f), icon = R.drawable.ic_copy)
        }
        when (ssh) {
            SshState.Off, is SshState.Confirm -> Unit
            is SshState.Connecting -> Note("Connecting to ${ssh.server}…", PrismColors.Muted)
            is SshState.Open -> {
                GlassButton(ssh.url, { showQr(ssh.url) }, icon = R.drawable.ic_scan)
                if (!hubOn) Note("The tunnel is open, but the hub is off: start it so visitors reach it.", PrismColors.Caution)
            }
            is SshState.Failed -> Note(ssh.message, if (ssh.retrying) PrismColors.Caution else PrismColors.Fault)
        }
        if (idle) GlassButton("Connect", {
            RemoteAccess.save(context, next)
            RemoteAccess.startSsh(context, port)
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Primary, enabled = target != null)
        else GlassButton("Disconnect", RemoteAccess::stopSsh, Modifier.fillMaxWidth(), kind = ButtonKind.Danger)
        if (settings.sshPin.isNotBlank()) GlassButton("Forget the server's fingerprint", { RemoteAccess.forgetSshServer(context); toast.show("PRISM asks to confirm the server next time") },
            Modifier.fillMaxWidth(), kind = ButtonKind.Quiet)
        GlassButton("Forget this phone's key", { forgetting = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Quiet)
    }
    (ssh as? SshState.Confirm)?.let { ask ->
        GlassDialog(onDismiss = RemoteAccess::stopSsh, title = "Is this your server?", actions = {
            GlassButton("Cancel", RemoteAccess::stopSsh, kind = ButtonKind.Quiet)
            GlassButton("Trust and connect", { RemoteAccess.trustSsh(context, ask.fingerprint, port) }, kind = ButtonKind.Primary)
        }) {
            Note("PRISM hasn't connected to ${ask.host} before. On the server, run this and check it prints the same fingerprint:")
            PrismText("ssh-keygen -lf /etc/ssh/ssh_host_${sshKeyFile(ask.type)}_key.pub", style = Prism.type.callout.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(PrismRadius.control)).padding(PrismSpace.m)) {
                PrismText(ask.fingerprint, style = Prism.type.callout.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
            }
            Note("If it doesn't match, tap Cancel: something else is answering in your server's place.", PrismColors.Caution)
        }
    }
    if (forgetting) GlassDialog(onDismiss = { forgetting = false }, title = "Forget this phone's key?", actions = {
        GlassButton("Keep", { forgetting = false }, kind = ButtonKind.Quiet)
        GlassButton("Forget", {
            forgetting = false; RemoteAccess.stopSsh(); SshKeys.forget()
            toast.show("Key deleted. Copy a new setup line before connecting again.")
        }, kind = ButtonKind.Danger)
    }) { Note("The tunnel closes and this phone's key is deleted. Your server keeps the old line; remove it there too. A new key is made when you copy the setup line again.") }
}

/** The file name part ssh-keygen needs for a server key of [type]: ed25519, ecdsa or rsa. */
internal fun sshKeyFile(type: String) = when {
    type.contains("ed25519") -> "ed25519"
    type.startsWith("ecdsa") -> "ecdsa"
    else -> "rsa"
}

/** An icon in a soft round well, as in the owner's reference designs. */
@Composable
private fun IconWell(icon: Int) {
    Box(Modifier.size(46.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
        PrismIcon(icon, null, size = 22.dp, tint = PrismColors.White)
    }
}
