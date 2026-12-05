package dev.nostafobic.prism

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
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

/** Hub sections, each its own page (audit F-10). */
enum class HubPage { Home, Connect, Files, Receive, Clipboard, Devices, Remote }

/** One label for the destructive library action, easy to rename (decision D-4). */
private const val STOP_SHARING_LABEL = "Stop sharing"

@Composable
internal fun HubScreen(store: GrabStore, prefs: Preferences, tab: Destination, go: (Destination) -> Unit, notifications: () -> Unit) {
    val model: HubViewModel = viewModel()
    val snapshot by model.snapshot.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    LaunchedEffect(message) { if (message.isNotBlank()) { toast.show(message); model.say("") } }
    // Grouped views inside a tab (N-39): Share has Send and Receive (beta11), Devices has paired browsers and remote access.
    var share by rememberSaveable { mutableStateOf(HubPage.Files) }
    var devices by rememberSaveable { mutableStateOf(HubPage.Devices) }
    var connect by rememberSaveable { mutableStateOf(false) }
    val open: (HubPage) -> Unit = { page ->
        when (page) {
            HubPage.Home -> go(Destination.Hub)
            HubPage.Connect -> connect = true
            HubPage.Files, HubPage.Receive -> { share = page; go(Destination.HubShare) }
            HubPage.Clipboard -> go(Destination.HubClipboard)
            HubPage.Devices, HubPage.Remote -> { devices = page; go(Destination.HubDevices) }
        }
    }
    @Composable
    fun needsHub(page: HubPage, content: @Composable () -> Unit) = if (snapshot.running) content() else HubGate(page, null, notifications)

    when (tab) {
        // Sending to another phone works without this phone's hub; receiving needs it (owner, beta11: Share = Send + Receive).
        Destination.HubShare -> SubTabs(listOf(HubPage.Files to "Send", HubPage.Receive to "Receive"),
            if (share == HubPage.Receive) HubPage.Receive else HubPage.Files, { share = it }) { page ->
            if (page == HubPage.Files) SendPage(snapshot, model, notifications)
            else needsHub(page) { ReceivePage(snapshot, model) { open(HubPage.Remote) } }
        }
        Destination.HubClipboard -> needsHub(HubPage.Clipboard) { ClipboardPage(snapshot, model, null) }
        Destination.HubDevices -> SubTabs(listOf(HubPage.Devices to "Paired", HubPage.Remote to "Remote access"), devices, { devices = it }) { page ->
            needsHub(page) { if (page == HubPage.Devices) DevicesPage(snapshot, model, null) else RemotePage(snapshot, null) }
        }
        Destination.HubSettings -> HubSettingsPage(store, prefs, snapshot)
        else -> {
            BackHandler(connect) { connect = false }
            AnimatedContent(
                targetState = connect,
                transitionSpec = {
                    (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 380f)) { if (targetState) it / 4 else -it / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { if (targetState) -it / 6 else it / 6 } + fadeOut(tween(160)))
                },
                label = "Hub connect",
            ) { showing ->
                if (!showing) HubHome(snapshot, model, open, notifications)
                else if (!snapshot.running) HubGate(HubPage.Connect, { connect = false }, notifications)
                else ConnectPage(snapshot, model) { connect = false }
            }
        }
    }
    val ticket by model.ticket.collectAsStateWithLifecycle()
    ticket?.let { TicketSheet(it, model) }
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
            SectionTitle("Port", "Browsers open https://this-phone:${prefs.hubPort}")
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

private fun title(page: HubPage) = when (page) {
    HubPage.Home -> "Hub"
    HubPage.Connect -> "Connect"
    HubPage.Files -> "Send"
    HubPage.Receive -> "Receive"
    HubPage.Clipboard -> "Clipboard"
    HubPage.Devices -> "Devices"
    HubPage.Remote -> "Remote access"
}

/** Shown instead of a blank page when a section needs the hub (audit F-08). */
@Composable
private fun HubGate(page: HubPage, back: (() -> Unit)?, notifications: () -> Unit) {
    val context = LocalContext.current
    PrismPage {
        LargeTitle(title(page), onBack = back)
        EmptyState(R.drawable.ic_hub, "Start the hub", "This section works while the local hub is running.") {
            GlassButton("Start hub", { HubService.start(context); notifications() }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------------------------

@Composable
private fun HubHome(snapshot: HubSnapshot, model: HubViewModel, onPage: (HubPage) -> Unit, notifications: () -> Unit) {
    val context = LocalContext.current
    val fx = rememberPrismFx()
    var qr by remember { mutableStateOf("") }
    // Pull down to look for the phone's addresses again (Wi-Fi changed, hotspot on, VPN up).
    dev.nostafobic.prism.design.PullToRefresh({ kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { HubService.current.value?.refresh() } } }) {
    PrismPage {
        LargeTitle("Hub", "Your phone as a private local server for nearby devices.")
        GlassPanel(Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.card))) {
            // beta53 (owner: the Hub felt static): the state's dot changes colour and rings once when it changes, the words
            // roll over, Start and Stop trade places, and the addresses unfold when the hub has them.
            val status = when {
                !snapshot.running -> HubStatus.Off
                snapshot.ready -> HubStatus.Running
                snapshot.error.isNotBlank() -> HubStatus.Attention
                else -> HubStatus.Starting
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                dev.nostafobic.prism.design.StateDot(when (status) {
                    HubStatus.Off -> PrismColors.Faint
                    HubStatus.Starting -> PrismColors.Caution
                    HubStatus.Running -> PrismColors.Mint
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
                        }, style = Prism.type.headline)
                        Note(when {
                            shown == HubStatus.Off -> "Start it to pair browsers, share files and broadcast."
                            snapshot.urls.isEmpty() -> snapshot.error.ifBlank { "Join Wi-Fi or turn on this phone's hotspot to get a local address." }
                            else -> "${snapshot.peers.size} paired · ${snapshot.files.size} shared"
                        })
                    }
                }
                AnimatedContent(snapshot.running, transitionSpec = {
                    (scaleIn(spring(dampingRatio = 0.6f, stiffness = 520f), initialScale = 0.8f) + fadeIn(tween(160))) togetherWith
                        (scaleOut(tween(140), targetScale = 0.85f) + fadeOut(tween(120))) using androidx.compose.animation.SizeTransform(clip = false)
                }, label = "Hub switch") { running ->
                    if (running) GlassButton("Stop", { HubService.stop(context) }, kind = ButtonKind.Danger)
                    else GlassButton("Start", { HubService.start(context); notifications(); fx.start() }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
                }
            }
            androidx.compose.animation.AnimatedVisibility(snapshot.urls.isNotEmpty(),
                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) + fadeIn(tween(220, delayMillis = 80)),
                exit = shrinkVertically(tween(220)) + fadeOut(tween(140))) {
                FlowRowSpaced {
                    snapshot.urls.forEach { url ->
                        GlassButton(url, { qr = url }, Modifier.entrance(), icon = R.drawable.ic_scan, kind = ButtonKind.Secondary)
                    }
                }
            }
        }
        Tile("Connect", if (snapshot.running) "Pair a browser · trust certificate" else "Pair browsers with a code",
            R.drawable.ic_link, Modifier.fillMaxWidth(), wide = true, status = if (snapshot.peers.isEmpty()) null else "${snapshot.peers.size} paired") { onPage(HubPage.Connect) }
        Tile("Broadcast",
            when {
                snapshot.broadcastScreen -> "Sharing your screen · ${snapshot.viewers} watching"
                snapshot.broadcastFiles > 0 -> "${snapshot.broadcastTitle} · ${snapshot.broadcastFiles} files · ${snapshot.viewers} watching"
                else -> "Stream your files, or share your screen live, to anyone nearby"
            },
            if (snapshot.broadcastScreen) R.drawable.ic_cast else R.drawable.ic_play, Modifier.fillMaxWidth(), wide = true,
            live = snapshot.broadcastFiles > 0 || snapshot.broadcastScreen) {
            context.startActivity(Intent(context, BroadcastActivity::class.java))
        }
        // Send, Receive, Clipboard, Devices and Remote access have their own tabs; the tiles that repeated them are gone
        // (owner, beta10: remove duplicates).
        Tile("Watch a broadcast", "Your friend's files or live screen, here in PRISM", R.drawable.ic_cast, Modifier.fillMaxWidth(), wide = true) {
            dev.nostafobic.prism.watch.WatchActivity.open(context)
        }
        if (snapshot.notice.isNotBlank()) Note(snapshot.notice)
    }
    }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
}

private enum class HubStatus { Off, Starting, Running, Attention }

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

@Composable
internal fun ConnectPage(snapshot: HubSnapshot, model: HubViewModel, back: () -> Unit) {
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
        LargeTitle("Connect", "Pair a browser on the same network.", onBack = back)
        GlassPanel {
            SectionTitle("1 · Trust this phone", "Once on each device. Skip it if the address already opens without a warning.")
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
            Note("Never tap through the browser warning on a network you don't trust. If the fingerprint doesn't match, don't install the file.",
                PrismColors.Caution)
        }
        GlassPanel {
            SectionTitle("2 · Open the address", "On the other device, open one of these in a browser.")
            if (snapshot.urls.isEmpty()) Note(snapshot.error.ifBlank { "Join Wi-Fi or turn on this phone's hotspot to get a local address." }, PrismColors.Caution)
            snapshot.urls.forEach { url ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    PrismText(url, Modifier.weight(1f), style = Prism.type.headline)
                    dev.nostafobic.prism.design.CopyButton(url, kind = ButtonKind.Quiet)
                }
            }
            GlassDivider()
            SectionTitle("3 · Enter a pairing code", "Codes work once and last two minutes.")
            GlassButton("New pairing code", model::pairingCode, icon = R.drawable.ic_shield, kind = ButtonKind.Primary, enabled = snapshot.ready)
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

// ---------------------------------------------------------------------------------------------
// Devices
// ---------------------------------------------------------------------------------------------

@Composable
private fun DevicesPage(snapshot: HubSnapshot, model: HubViewModel, back: (() -> Unit)?) {
    var confirm by remember { mutableStateOf<HubPeer?>(null) }
    PrismPage {
        LargeTitle("Devices", "Paired browsers. Sessions end after four hours.", onBack = back)
        if (snapshot.peers.isEmpty()) EmptyState(R.drawable.ic_shield, "No paired devices", "Devices appear here after they enter a pairing code.")
        snapshot.peers.forEach { peer ->
            GlassPanel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    StatusDot(PrismColors.Mint)
                    Column(Modifier.weight(1f)) {
                        PrismText(peer.name, style = Prism.type.headline)
                        Note("Session ${peer.id.take(8).uppercase()}")
                    }
                    GlassButton("End session", { confirm = peer }, kind = ButtonKind.Danger)
                }
            }
        }
    }
    confirm?.let { peer ->
        GlassDialog(onDismiss = { confirm = null }, title = "Disconnect ${peer.name}?", actions = {
            GlassButton("Keep", { confirm = null }, kind = ButtonKind.Quiet)
            GlassButton("Disconnect", { model.revoke(peer); confirm = null }, kind = ButtonKind.Danger)
        }) { Note("This ends its session, transfers and streams at once.") }
    }
}

// ---------------------------------------------------------------------------------------------
// Receive (beta11): files from another phone or a paired browser, taken and saved without a code
// ---------------------------------------------------------------------------------------------

@Composable
private fun ReceivePage(snapshot: HubSnapshot, model: HubViewModel, remote: () -> Unit) {
    val context = LocalContext.current
    val hub by model.runtime.collectAsStateWithLifecycle()
    // beta55 (owner): nothing is taken on its own any more; every file waits for a yes (the pop-up, or Accept below).
    // A pairing code that renews itself when it's used or runs out, so the QR code always works, until it's stopped
    // (beta55, owner: while sending from a browser that's already paired, no code is needed).
    var showing by rememberSaveable { mutableStateOf(true) }
    var code by remember(hub) { mutableStateOf<Ticket?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(hub, showing) {
        val access = hub?.access ?: return@LaunchedEffect
        if (!showing) { code?.let { access.cancel("pair") }; code = null; return@LaunchedEffect }
        while (true) {
            now = System.currentTimeMillis()
            val current = code
            if (current == null || access.status("pair", current.code) != CodeStatus.Active) code = access.issue("pair")
            delay(500)
        }
    }
    var chosen by rememberSaveable { mutableStateOf("") }
    val url = snapshot.urls.firstOrNull { it == chosen } ?: snapshot.urls.firstOrNull().orEmpty()
    val wifi = rememberOnWifi()
    val incoming = snapshot.offers.filter { it.toId == "host" }
    PrismPage {
        LargeTitle("Receive", "Get files from another phone on the same Wi-Fi. Keep this screen open; files are saved in Received.")
        if (!wifi || snapshot.urls.isEmpty()) NoWifiCard(snapshot.urls.isNotEmpty(), remote)
        val ticket = code
        if (!showing && url.isNotEmpty()) GlassPanel {
            SectionTitle("Pairing code stopped", "Devices already paired can still send you files; you'll be asked before each one.")
            GlassButton("Show a code again", { showing = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan, kind = ButtonKind.Primary)
        }
        if (showing && url.isNotEmpty() && ticket != null && snapshot.fingerprint.isNotBlank()) GlassPanel {
            SectionTitle("On the other phone", "PRISM › Hub › Share › Send › Scan QR code")
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QrImage(PhoneLink.of(url, snapshot.fingerprint, ticket.code), "QR code to send files to this phone", Modifier.fillMaxWidth(0.72f))
            }
            Note("Or type this address and code there. A browser can scan the code too.")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                PrismText(url.removePrefix("https://"), Modifier.weight(1f), style = Prism.type.headline)
                dev.nostafobic.prism.design.CopyButton(url.removePrefix("https://"), kind = ButtonKind.Quiet)
            }
            if (snapshot.urls.size > 1) GlassSelect("Network", url, snapshot.urls.map { it to it.removePrefix("https://") }, { chosen = it })
            dev.nostafobic.prism.design.CodeBoxes(ticket.code)
            val left = ((ticket.until - now) / 1000).coerceAtLeast(0)
            Note("Pairing code · ${left}s · a new one appears when it's used or runs out", PrismColors.Mint)
            GlassProgress(((ticket.until - now).toFloat() / ticket.ttlMs).coerceIn(0f, 1f))
            GlassButton("Stop the code", { showing = false }, Modifier.fillMaxWidth(), icon = R.drawable.ic_stop, kind = ButtonKind.Quiet)
        }
        GlassPanel {
            SectionTitle("Received", "Files you accept are saved in Received as soon as each arrives and checks out.")
            if (incoming.isEmpty()) Note("Files sent to this phone appear here.")
            incoming.forEachIndexed { index, o ->
                if (index > 0) GlassDivider()
                Column(Modifier.entrance(), verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                    // beta53: a file that's saved gets a check drawn beside it.
                    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                        PrismText(o.name, Modifier.weight(1f), style = Prism.type.body, maxLines = 2)
                        dev.nostafobic.prism.design.DrawnCheck(o.saved.isNotBlank(), Modifier.size(22.dp), color = PrismColors.Mint,
                            ink = PrismColors.Background, label = "Saved")
                    }
                    Note("From ${o.fromName} · ${Formatter.formatFileSize(context, o.size)} · " + when {
                        o.saved.isNotBlank() -> "saved as ${o.saved}"
                        o.saveError.isNotBlank() -> "couldn't save it: ${o.saveError}"
                        o.status == "complete" && o.auto -> "saving…"
                        o.status == "complete" -> "received"
                        o.status == "transferring" || o.status == "accepted" -> "receiving"
                        o.status == "pending" -> "wants to send you this"
                        else -> o.status
                    }, if (o.saved.isNotBlank()) PrismColors.Mint else if (o.saveError.isNotBlank() || o.status == "failed") PrismColors.Fault else PrismColors.Muted)
                    if (o.status == "transferring" && o.size > 0) GlassProgress(o.offset.toFloat() / o.size)
                    // beta55: a file still waiting can be answered here too (the pop-up may have been put off).
                    if (o.status == "pending") dev.nostafobic.prism.design.ButtonRow {
                        GlassButton("Decline", { model.decline(o) }, Modifier.weight(1f), kind = ButtonKind.Quiet)
                        GlassButton("Accept", { model.accept(o) }, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Primary)
                    } else dev.nostafobic.prism.design.ButtonRow {
                        if (o.status in setOf("accepted", "transferring")) GlassButton("Stop", { model.decline(o) }, Modifier.weight(1f), kind = ButtonKind.Quiet)
                        if (o.status == "complete" && o.saved.isBlank() && (!o.auto || o.saveError.isNotBlank()))
                            GlassButton("Save to Received", { model.saveReceived(o, GrabStore.get(context).settings.value.destination) }, Modifier.weight(1f))
                    }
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
        SectionTitle("Not on Wi-Fi", if (hasAddress) "If this phone's hotspot is on, the other phone can join it and use the code below."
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
// Send: to another phone (beta11) or to a paired browser
// ---------------------------------------------------------------------------------------------

@Composable
private fun SendPage(snapshot: HubSnapshot, model: HubViewModel, notifications: () -> Unit) {
    val context = LocalContext.current
    val busy by model.busy.collectAsStateWithLifecycle()
    var recipient by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.picked(uri) else model.picker = null
    }
    val outgoing = snapshot.offers.filter { it.fromId == "host" }
    PrismPage {
        LargeTitle("Send", "Send files to another phone, or to a paired browser.")
        PhoneSendPanel()
        GlassPanel {
            SectionTitle("To a paired browser", "It accepts with the code shown here.")
            when {
                !snapshot.running -> {
                    Note("Start the hub, then pair the browser in Hub › Connect.")
                    GlassButton("Start hub", { HubService.start(context); notifications() }, icon = R.drawable.ic_hub)
                }
                snapshot.peers.isEmpty() -> Note("Pair a browser in Hub › Connect first.")
                else -> {
                    val target = snapshot.peers.firstOrNull { it.id == recipient } ?: snapshot.peers.first()
                    GlassSelect("Recipient", target.id, snapshot.peers.map { it.id to "${it.name} · ${it.id.take(6)}" }, { recipient = it })
                    GlassButton("Choose file to send", {
                        // The request is saved before the picker opens, so it survives activity recreation.
                        model.picker = PickerRequest(send = true, private = true, recipient = target.id)
                        picker.launch(arrayOf("*/*"))
                    }, icon = R.drawable.ic_folder, enabled = !busy)
                }
            }
            outgoing.forEach { o ->
                GlassDivider()
                Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                    PrismText(o.name, style = Prism.type.body, maxLines = 2)
                    Note("To ${o.toName} · ${Formatter.formatFileSize(context, o.size)} · ${o.status}")
                    if (o.status == "transferring" && o.size > 0) GlassProgress(o.offset.toFloat() / o.size)
                }
            }
        }
    }
}

/** Sending to another PRISM phone's Receive screen: scan its QR code (or type its address and code), then pick files. */
@Composable
private fun PhoneSendPanel() {
    val context = LocalContext.current
    val toast = LocalToast.current
    val state by PhoneSend.state.collectAsStateWithLifecycle()
    val items by PhoneSend.items.collectAsStateWithLifecycle()
    var address by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    // The fingerprint from a scanned QR code, kept while the address it came with stays unchanged.
    var scannedCa by rememberSaveable { mutableStateOf<String?>(null) }
    val link = PhoneLink.parse(address)
    val scanner = rememberQrScanner(onText = { text ->
        val scanned = PhoneLink.parse(text)
        if (scanned == null || scanned.ca == null) toast.show("That QR code isn't from PRISM's Receive screen.")
        else {
            address = scanned.hostPort; scannedCa = scanned.ca
            scanned.code?.let { code = it; PhoneSend.connect(context, scanned, it) }
        }
    }, onFail = { toast.show(it) })
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) PhoneSend.send(context, uris)
    }
    GlassPanel {
        SectionTitle("To another phone", "Same Wi-Fi or hotspot. On the other phone: Hub › Share › Receive.")
        when (val s = state) {
            is PhoneSend.State.Connected -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    StatusDot(PrismColors.Mint)
                    PrismText("Connected to ${s.link.hostPort}", Modifier.weight(1f), style = Prism.type.headline)
                    GlassButton("Disconnect", PhoneSend::disconnect, kind = ButtonKind.Quiet)
                }
                GlassButton("Choose files to send", { files.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_folder, kind = ButtonKind.Primary)
            }
            is PhoneSend.State.Confirm -> {
                Note("Typed addresses can't prove which phone answers. Check that this matches the fingerprint in Hub › Connect on the other phone.")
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
                GlassButton("Scan QR code", scanner.camera, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan, kind = ButtonKind.Primary, enabled = !connecting)
                GlassButton("Scan a screenshot", scanner.picture, Modifier.fillMaxWidth(), icon = R.drawable.ic_image, kind = ButtonKind.Quiet, enabled = !connecting)
                GlassDivider()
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
        if (items.isNotEmpty()) {
            GlassDivider()
            items.forEach { item -> PhoneSendRow(item) }
            dev.nostafobic.prism.design.ButtonRow {
                if (items.any { it.status in setOf(PhoneSend.Status.Waiting, PhoneSend.Status.Asking, PhoneSend.Status.Sending, PhoneSend.Status.Checking) })
                    GlassButton("Stop", PhoneSend::cancel, Modifier.weight(1f), icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
                if (items.any { it.status in setOf(PhoneSend.Status.Done, PhoneSend.Status.Failed, PhoneSend.Status.Cancelled) })
                    GlassButton("Clear finished", PhoneSend::clearFinished, Modifier.weight(1f), kind = ButtonKind.Quiet)
            }
        }
    }
}

@Composable
private fun PhoneSendRow(item: PhoneSend.Item) {
    val context = LocalContext.current
    fun size(bytes: Long) = Formatter.formatFileSize(context, bytes.coerceAtLeast(0))
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
        PrismText(item.name, style = Prism.type.body, maxLines = 2)
        val (text, color) = when (item.status) {
            PhoneSend.Status.Waiting -> "Waiting" to PrismColors.Muted
            PhoneSend.Status.Asking -> "Waiting for the other phone to accept it." to PrismColors.Caution
            PhoneSend.Status.Sending -> "${size(item.sent)} of ${size(item.size)}" to PrismColors.Muted
            PhoneSend.Status.Checking -> "Checking on the other phone…" to PrismColors.Muted
            PhoneSend.Status.Done -> "Sent · ${size(item.size)}" to PrismColors.Mint
            PhoneSend.Status.Failed -> item.message to PrismColors.Fault
            PhoneSend.Status.Cancelled -> "Stopped" to PrismColors.Muted
        }
        Note(text, color)
        if (item.status == PhoneSend.Status.Sending) GlassProgress(item.progress)
    }
}

// ---------------------------------------------------------------------------------------------
// Code sheet
// ---------------------------------------------------------------------------------------------

/**
 * Shows a code with a live countdown and server status. Done/back/outside tap only hide the sheet;
 * the code keeps working until it expires. "Cancel code" is the only revoke (audit F-02).
 */
@Composable
private fun TicketSheet(ticket: TicketUi, model: HubViewModel) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var status by remember(ticket) { mutableStateOf(CodeStatus.Active) }
    LaunchedEffect(ticket) {
        while (true) {
            now = System.currentTimeMillis()
            status = model.status(ticket)
            if (status == CodeStatus.Expired && ticket.rotate) model.rotate(ticket)
            delay(250)
        }
    }
    val left = ((ticket.ttlMs - (now - ticket.issuedAt)) / 1000.0).let { kotlin.math.ceil(it).toLong() }.coerceAtLeast(0)
    val fx = rememberPrismFx()
    LaunchedEffect(status) { if (status == CodeStatus.Used) fx.success() }
    GlassDialog(onDismiss = model::hideTicket, title = if (ticket.scope.startsWith("file:")) "Viewer code" else ticket.label, actions = {
        if (status == CodeStatus.Active) GlassButton("Cancel code", { model.cancelCode(ticket) }, kind = ButtonKind.Danger)
        GlassButton("Done", model::hideTicket, kind = ButtonKind.Primary)
    }) {
        if (ticket.scope.startsWith("file:")) PrismText(ticket.label, style = Prism.type.callout, color = PrismColors.Muted)
        dev.nostafobic.prism.design.CodeBoxes(ticket.code, Modifier.prismFx(fx, androidx.compose.foundation.shape.RoundedCornerShape(dev.nostafobic.prism.design.PrismRadius.control)), dim = status != CodeStatus.Active)
        if (status == CodeStatus.Active) dev.nostafobic.prism.design.CopyButton(ticket.code, Modifier.fillMaxWidth(), label = "Copy code")
        val text = when (status) {
            CodeStatus.Active -> "One use · ${left}s left" + if (ticket.rotate) " · a fresh code appears when it runs out" else ""
            CodeStatus.Used -> "Used by a viewer. Tap New code for someone else."
            CodeStatus.Expired -> "Expired."
            CodeStatus.Cancelled -> "Cancelled. It no longer works."
            CodeStatus.Replaced -> "Replaced by a newer code."
        }
        Note(text, if (status == CodeStatus.Active) PrismColors.Mint else PrismColors.Caution)
        if (status == CodeStatus.Active) GlassProgress((left * 1000f / ticket.ttlMs).coerceIn(0f, 1f))
        model.failure(ticket)?.let { reason ->
            Note("Last failed attempt: " + when (reason) {
                CodeFailure.Wrong -> "wrong code"
                CodeFailure.Expired -> "code had expired"
                CodeFailure.Used -> "code was already used"
            }, PrismColors.Muted)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Remote access (N-35)
// ---------------------------------------------------------------------------------------------

@Composable
private fun RemotePage(snapshot: HubSnapshot, back: (() -> Unit)?) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val settings by RemoteAccess.settings.collectAsStateWithLifecycle()
    val tunnel by RemoteAccess.tunnel.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { RemoteAccess.load(context) }
    var address by rememberSaveable(settings.publicAddress) { mutableStateOf(settings.publicAddress) }
    var server by rememberSaveable(settings.boreServer) { mutableStateOf(settings.boreServer) }
    var secret by remember(settings.boreSecret) { mutableStateOf(settings.boreSecret) }
    var qr by remember { mutableStateOf("") }
    val port = HubService.current.value?.port ?: 7743
    val vpnUrls = remember(snapshot.urls, settings.vpn) { runCatching { vpnAddresses() }.getOrDefault(emptySet()).map { "https://$it:$port" }.filter { it in snapshot.urls } }
    PrismPage {
        LargeTitle("Remote access", "Reach this hub away from home. Every device still needs the pairing code from this phone.", onBack = back)
        GlassPanel {
            SectionTitle("Tailscale", "Recommended")
            Note("Install Tailscale on this phone and on the device you'll use, sign in to both with the same account, then turn this on. Only devices in your own Tailscale network can reach the hub. ZeroTier and WireGuard work the same way.")
            ToggleRow("Listen on VPN networks", "Tailscale, ZeroTier or WireGuard on this phone", settings.vpn, { RemoteAccess.save(context, settings.copy(vpn = it)) })
            if (settings.vpn) {
                if (vpnUrls.isEmpty()) Note("No VPN address yet. Check that Tailscale is connected on this phone.", PrismColors.Caution)
                else FlowRowSpaced { vpnUrls.forEach { url -> GlassButton(url, { qr = url }, icon = R.drawable.ic_scan) } }
            }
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
                GlassButton("Save", { RemoteAccess.save(context, settings.copy(publicAddress = address)); toast.show(if (address.isBlank()) "Public address removed" else "Saved. The hub accepts it in a moment.") },
                    Modifier.weight(1f), kind = ButtonKind.Primary, enabled = valid && address.trim() != settings.publicAddress)
                RemoteAccess.urls().firstOrNull { settings.publicAddress.isNotBlank() && it.contains(RemoteAccess.parse(settings.publicAddress)?.first ?: "-") }
                    ?.let { url -> GlassButton("Show link", { qr = url }, Modifier.weight(1f), icon = R.drawable.ic_scan) }
            }
        }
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
                is RemoteAccess.Tunnel.Open -> GlassButton(t.url, { qr = t.url }, icon = R.drawable.ic_scan)
                is RemoteAccess.Tunnel.Failed -> Note(t.message, PrismColors.Fault)
            }
            if (tunnel is RemoteAccess.Tunnel.Off) GlassButton("Open tunnel", {
                RemoteAccess.save(context, settings.copy(boreServer = server, boreSecret = secret))
                RemoteAccess.startTunnel(port)
            }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = RemoteAccess.parse(server) != null)
            else GlassButton("Close tunnel", RemoteAccess::stopTunnel, Modifier.fillMaxWidth(), kind = ButtonKind.Danger)
            Note("While a tunnel or public address is on, anyone on the internet who finds it can reach the hub's pairing page. They still need the 8-character code from this phone, and PRISM pauses pairing for everyone after 30 wrong codes in 10 minutes.", PrismColors.Caution)
        }
        Note("Browsers away from home must trust the hub's certificate too: Connect → Trust this phone.")
    }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
}

/** An icon in a soft round well, as in the owner's reference designs. */
@Composable
private fun IconWell(icon: Int) {
    Box(Modifier.size(46.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
        PrismIcon(icon, null, size = 22.dp, tint = PrismColors.White)
    }
}
