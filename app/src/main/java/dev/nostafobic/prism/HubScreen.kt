package dev.nostafobic.prism

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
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
enum class HubPage { Home, Connect, Nearby, Files, Clipboard, Devices, Remote }

/** Wi-Fi Direct needs "Nearby devices" on Android 13+, and precise Location before that. */
private val directPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU)
    Manifest.permission.NEARBY_WIFI_DEVICES else Manifest.permission.ACCESS_FINE_LOCATION

/** One label for the destructive library action, easy to rename (decision D-4). */
private const val STOP_SHARING_LABEL = "Stop sharing"

@Composable
internal fun HubScreen(store: GrabStore, prefs: Preferences, tab: Destination, go: (Destination) -> Unit, notifications: () -> Unit) {
    val model: HubViewModel = viewModel()
    val snapshot by model.snapshot.collectAsStateWithLifecycle()
    val message by model.message.collectAsStateWithLifecycle()
    val toast = LocalToast.current
    LaunchedEffect(message) { if (message.isNotBlank()) { toast.show(message); model.say("") } }
    // Grouped views inside a tab (N-39): Share has Files and Clipboard, Devices has paired browsers and remote access.
    var share by rememberSaveable { mutableStateOf(HubPage.Files) }
    var devices by rememberSaveable { mutableStateOf(HubPage.Devices) }
    var connect by rememberSaveable { mutableStateOf(false) }
    val open: (HubPage) -> Unit = { page ->
        when (page) {
            HubPage.Home -> go(Destination.Hub)
            HubPage.Connect -> connect = true
            HubPage.Nearby -> go(Destination.HubNearby)
            HubPage.Files, HubPage.Clipboard -> { share = page; go(Destination.HubShare) }
            HubPage.Devices, HubPage.Remote -> { devices = page; go(Destination.HubDevices) }
        }
    }
    @Composable
    fun needsHub(page: HubPage, content: @Composable () -> Unit) = if (snapshot.running) content() else HubGate(page, null, notifications)

    when (tab) {
        Destination.HubShare -> SubTabs(listOf(HubPage.Files to "Files", HubPage.Clipboard to "Clipboard"), share, { share = it }) { page ->
            needsHub(page) {
                if (page == HubPage.Files) FilesPage(prefs, snapshot, model, null) else ClipboardPage(snapshot, model, null)
            }
        }
        Destination.HubNearby -> needsHub(HubPage.Nearby) { NearbyPage(snapshot, model, prefs.nativeTransfer, null) }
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

/** Hub settings (N-39): the port, phone-to-phone transfer, and what the hub keeps. */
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
                    isError = port.isNotEmpty() && !valid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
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
            SectionTitle("Nearby")
            ToggleRow("Fast phone-to-phone transfer (beta)", "Receive files from another PRISM phone over Wi-Fi Direct through an " +
                "encrypted direct connection, straight into Received, instead of the browser. Turn it on on both phones. " +
                "Not yet tested on real phones.",
                prefs.nativeTransfer, { value -> store.setPreferences { it.copy(nativeTransfer = value) } })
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
    HubPage.Nearby -> "Nearby"
    HubPage.Files -> "Share files"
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
    val nearby by model.nearby.collectAsStateWithLifecycle()
    val fx = rememberPrismFx()
    var qr by remember { mutableStateOf("") }
    PrismPage {
        LargeTitle("Hub", "Your phone as a private local server for nearby devices.")
        GlassPanel(Modifier.prismFx(fx)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                    PrismText(when {
                        !snapshot.running -> "Hub is off"
                        snapshot.ready -> "Hub is running"
                        snapshot.error.isNotBlank() -> "Hub needs attention"
                        else -> "Starting…"
                    }, style = Prism.type.headline)
                    Note(when {
                        !snapshot.running -> "Start it to pair browsers, share files and broadcast."
                        snapshot.urls.isEmpty() -> snapshot.error.ifBlank { "Join Wi-Fi or use Nearby to get a local address." }
                        else -> "${snapshot.peers.size} paired · ${snapshot.files.size} shared"
                    })
                }
                if (snapshot.running) GlassButton("Stop", { HubService.stop(context) }, kind = ButtonKind.Danger)
                else GlassButton("Start", { HubService.start(context); notifications(); fx.start() }, icon = R.drawable.ic_hub, kind = ButtonKind.Primary)
            }
            if (snapshot.urls.isNotEmpty()) FlowRowSpaced {
                snapshot.urls.forEach { url ->
                    GlassButton(url, { qr = url }, icon = R.drawable.ic_scan, kind = ButtonKind.Secondary)
                }
            }
        }
        Tile("Connect", if (snapshot.running) "Pair a browser · trust certificate" else "Pair browsers with a code",
            R.drawable.ic_link, Modifier.fillMaxWidth(), wide = true, status = if (snapshot.peers.isEmpty()) null else "${snapshot.peers.size} paired") { onPage(HubPage.Connect) }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            Tile("Nearby", when (nearby.mode) {
                LinkMode.Hosting -> "Sending"
                LinkMode.Finding, LinkMode.Joining -> "Searching"
                LinkMode.Joined -> "Connected"
                LinkMode.Stopping -> "Stopping"
                LinkMode.Idle -> "Send or receive"
            }, R.drawable.ic_scan, Modifier.weight(1f).fillMaxHeight(), live = nearby.mode != LinkMode.Idle) { onPage(HubPage.Nearby) }
            Tile("Share files", if (snapshot.files.isEmpty()) "Library & codes" else "${snapshot.files.size} shared",
                R.drawable.ic_folder, Modifier.weight(1f).fillMaxHeight()) { onPage(HubPage.Files) }
        }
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
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            Tile("Clipboard", if (snapshot.clips.isEmpty()) "Share text & links" else "${snapshot.clips.size} shared", R.drawable.ic_clipboard,
                Modifier.weight(1f).fillMaxHeight()) { onPage(HubPage.Clipboard) }
            Tile("Devices", if (snapshot.peers.isEmpty()) "No sessions" else "${snapshot.peers.size} connected", R.drawable.ic_shield,
                Modifier.weight(1f).fillMaxHeight()) { onPage(HubPage.Devices) }
        }
        val remote by RemoteAccess.settings.collectAsStateWithLifecycle()
        val tunnel by RemoteAccess.tunnel.collectAsStateWithLifecycle()
        Tile("Remote access", when {
            tunnel is RemoteAccess.Tunnel.Open -> "Tunnel open · ${(tunnel as RemoteAccess.Tunnel.Open).url}"
            remote.vpn && remote.publicAddress.isNotBlank() -> "VPN and your own address"
            remote.vpn -> "On for VPN networks (Tailscale)"
            remote.publicAddress.isNotBlank() -> "Your own address · ${remote.publicAddress}"
            else -> "Off · reach the hub away from home"
        }, R.drawable.ic_link, Modifier.fillMaxWidth(), wide = true,
            live = remote.vpn || remote.publicAddress.isNotBlank() || tunnel is RemoteAccess.Tunnel.Open) { onPage(HubPage.Remote) }
        if (snapshot.notice.isNotBlank()) Note(snapshot.notice)
    }
    if (qr.isNotEmpty()) QrDialog(qr) { qr = "" }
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
        val image = remember(text) {
            val code = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, 512, 512)
            val pixels = IntArray(code.width * code.height) { i -> if (code[i % code.width, i / code.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
            Bitmap.createBitmap(pixels, code.width, code.height, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
        Image(image, "QR code for $text", Modifier.fillMaxWidth().aspectRatio(1f).glass(RoundedCornerShape(22.dp), GlassStyle.Clear).padding(PrismSpace.s))
        SelectionContainer { PrismText(text, style = Prism.type.callout) }
    }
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
            FlowRowSpaced {
                GlassButton("Share certificate", {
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
                }, icon = R.drawable.ic_link, enabled = snapshot.ready)
                GlassButton("Export .cer", {
                    exporting = model.runtime.value?.tls?.ca; exportCa.launch(HubTrust.FILE)
                }, icon = R.drawable.ic_download, enabled = snapshot.ready)
            }
            if (snapshot.fingerprint.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                        PrismText("SHA-256 fingerprint: check it matches on the other device", style = Prism.type.caption, color = PrismColors.Muted)
                        SelectionContainer {
                            Column { HubTrust.fingerprintLines(snapshot.fingerprint).forEach { PrismText(it, style = Prism.type.caption, color = PrismColors.Silver) } }
                        }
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
            if (snapshot.urls.isEmpty()) Note(snapshot.error.ifBlank { "Join Wi-Fi or use Nearby to get a local address." }, PrismColors.Caution)
            snapshot.urls.forEach { url -> SelectionContainer { PrismText(url, style = Prism.type.headline) } }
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
            FlowRowSpaced {
                GlassButton("Send to devices", { if (model.postClip(text)) { text = ""; toast.show("Shared with paired devices") } },
                    icon = R.drawable.ic_link, kind = ButtonKind.Primary, enabled = text.isNotBlank())
                GlassButton("Paste from phone", {
                    context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(context)
                        ?.toString()?.let { text = it.take(HubBoard.MAX_CHARS) }
                }, kind = ButtonKind.Quiet)
            }
        }
        if (snapshot.clips.isEmpty()) EmptyState(R.drawable.ic_clipboard, "Nothing shared yet", "Items sent from here or from a paired browser appear on every device.")
        snapshot.clips.forEach { clip ->
            GlassPanel {
                Note("From ${if (clip.fromId == "host") "this phone" else clip.fromName}")
                SelectionContainer { PrismText(clip.text, style = Prism.type.body, maxLines = 12) }
                FlowRowSpaced {
                    GlassButton("Copy", {
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("PRISM", clip.text))
                        toast.show("Copied")
                    })
                    normalizedLink(clip.text)?.takeIf { clip.text.trim().startsWith("http") }?.let { url ->
                        GlassButton("Open", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }, kind = ButtonKind.Quiet)
                    }
                    GlassButton("Remove", { model.removeClip(clip.id) }, kind = ButtonKind.Quiet)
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
// Nearby (Send / Receive)
// ---------------------------------------------------------------------------------------------

@Composable
private fun NearbyPage(snapshot: HubSnapshot, model: HubViewModel, native: Boolean, back: (() -> Unit)?) {
    val context = LocalContext.current
    val state by model.nearby.collectAsStateWithLifecycle()
    val link by model.link.collectAsStateWithLifecycle()
    val links = HubService.nearby
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) pending?.invoke() else model.say(if (directPermission == Manifest.permission.ACCESS_FINE_LOCATION)
            "Allow Location to use Send and Receive (Android 12 and older need it for Wi-Fi Direct)."
            else "Allow Nearby devices to use Send and Receive.")
        pending = null
    }
    fun withPermission(action: () -> Unit) {
        if (context.checkSelfPermission(directPermission) == PackageManager.PERMISSION_GRANTED) action()
        else { pending = action; permission.launch(directPermission) }
    }
    val sendFx = rememberPrismFx()
    val receiveFx = rememberPrismFx()
    PrismPage {
        LargeTitle("Nearby", "Connect two Android phones directly, without a router: tap Send on one and Receive on the other.", onBack = back)
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            ModeTile("Send", "Host a Direct group", R.drawable.ic_download, state.sending, Modifier.weight(1f).fillMaxHeight().prismFx(sendFx),
                disabledReason = if (state.receiving) "Stop searching to send" else null,
                onStart = { withPermission { links?.startHosting(); sendFx.start() } }, onStop = { links?.stop() })
            ModeTile("Receive", "Find a sending phone", R.drawable.ic_scan, state.receiving, Modifier.weight(1f).fillMaxHeight().prismFx(receiveFx),
                disabledReason = if (state.sending) "Stop sending to receive" else null,
                onStart = { withPermission { links?.startFinding(); receiveFx.start() } }, onStop = { links?.stop() })
        }
        if (links?.supported == false) Note("This phone does not support Wi-Fi Direct.", PrismColors.Caution)
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU)
            Note("On this Android version, keep Location turned on while sending or receiving.")
        if (state.message.isNotBlank() || state.mode == LinkMode.Stopping) GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                StatusDot(if (state.mode == LinkMode.Idle) PrismColors.Faint else PrismColors.Mint)
                Note(state.message, PrismColors.White, Modifier.weight(1f))
            }
            if (state.mode == LinkMode.Stopping) GlassProgress(null)
        }
        if (state.sending && state.groupName.isNotBlank()) GlassPanel {
            SectionTitle("Group", "Other phones can also join this as a normal Wi-Fi network.")
            SelectionContainer {
                Column {
                    PrismText("Wi-Fi  ${state.groupName}", style = Prism.type.headline)
                    PrismText("Password  ${state.passphrase}", style = Prism.type.headline)
                }
            }
            if (state.band.isNotBlank()) Note("Band  ${state.band}" + if (state.band == "2.4 GHz") " · 5 GHz wasn't available, so transfers may be slower." else "")
            Note(if (state.clients == 0) "Waiting for the receiver…" else "${state.clients} connected. Then pair them in Connect.")
            if (native) {
                GlassDivider()
                Note("Fast transfer (beta) is on. The other phone pairs with a code from here. Then send it files from Files › Send " +
                    "to a device; files it sends you appear in Files › Transfers, where you accept them with its code.")
                GlassButton("New pairing code", model::pairingCode, icon = R.drawable.ic_shield, enabled = snapshot.ready)
            }
        }
        if (state.receiving && state.mode != LinkMode.Joined) GlassPanel {
            SectionTitle("Nearby phones")
            if (state.peers.isEmpty()) Note("Looking… Keep Send open on the other phone.")
            state.peers.forEach { peer ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    PrismText(peer.name, Modifier.weight(1f), style = Prism.type.body)
                    GlassButton("Join", { links?.connect(peer) }, enabled = state.mode == LinkMode.Finding)
                }
            }
        }
        if (state.mode == LinkMode.Joined && state.owner.isNotBlank()) {
            if (native) FastTransferPanel(state.owner, link, model.receiver)
            GlassButton("Open sender's hub", {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://${state.owner}:${snapshot.port}"))) }
            }, icon = R.drawable.ic_link, kind = if (native) ButtonKind.Secondary else ButtonKind.Primary)
        }
        GlassPanel {
            Note("To share with an iPhone or PC, turn on your phone's own hotspot in Android settings, then use Connect.")
            GlassButton("Open Wi-Fi settings", { runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } }, kind = ButtonKind.Quiet)
        }
    }
}

@Composable
private fun ModeTile(title: String, detail: String, icon: Int, active: Boolean, modifier: Modifier, disabledReason: String?,
    onStart: () -> Unit, onStop: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    Column(
        modifier.heightIn(min = 170.dp).glass(shape, if (active) GlassStyle.Clear else Prism.glass)
            .padding(PrismSpace.l),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrismIcon(icon, null, size = 26.dp, tint = if (disabledReason != null) PrismColors.Faint else PrismColors.Silver)
            Box(Modifier.weight(1f))
            if (active) GlassChip("On", leading = { StatusDot(PrismColors.Mint) })
        }
        PrismText(title, style = Prism.type.title, color = if (disabledReason != null) PrismColors.Faint else PrismColors.White)
        Note(disabledReason ?: detail)
        Box(Modifier.weight(1f))
        if (active) GlassButton("Stop", onStop, kind = ButtonKind.Danger)
        else GlassButton(title, onStart, kind = ButtonKind.Primary, enabled = disabledReason == null)
    }
}

// ---------------------------------------------------------------------------------------------
// Files: send, inbox, library
// ---------------------------------------------------------------------------------------------

@Composable
private fun FilesPage(prefs: Preferences, snapshot: HubSnapshot, model: HubViewModel, back: (() -> Unit)?) {
    val context = LocalContext.current
    val busy by model.busy.collectAsStateWithLifecycle()
    var addPrivate by rememberSaveable { mutableStateOf(false) }
    var recipient by rememberSaveable { mutableStateOf("") }
    var accepting by remember { mutableStateOf<OfferRow?>(null) }
    var stopping by remember { mutableStateOf<HubItem?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.picked(uri) else model.picker = null
    }
    PrismPage {
        LargeTitle("Share files", "Send a file to one device, or share a temporary copy with every paired device.", onBack = back)
        GlassPanel {
            SectionTitle("Send to a device")
            if (snapshot.peers.isEmpty()) Note("Pair a browser in Connect first.")
            else {
                val target = snapshot.peers.firstOrNull { it.id == recipient } ?: snapshot.peers.first()
                GlassSelect("Recipient", target.id, snapshot.peers.map { it.id to "${it.name} · ${it.id.take(6)}" }, { recipient = it })
                GlassButton("Choose file to send", {
                    // The request is saved before the picker opens, so it survives activity recreation.
                    model.picker = PickerRequest(send = true, private = true, recipient = target.id)
                    picker.launch(arrayOf("*/*"))
                }, icon = R.drawable.ic_folder, kind = ButtonKind.Primary, enabled = !busy)
            }
        }
        GlassPanel {
            SectionTitle("Transfers")
            if (snapshot.offers.isEmpty()) Note("Incoming and outgoing offers appear here.")
            snapshot.offers.forEach { o ->
                Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                    PrismText(o.name, style = Prism.type.body, maxLines = 2)
                    Note("${o.fromName} → ${o.toName} · ${Formatter.formatFileSize(context, o.size)} · ${o.status}")
                    if (o.status == "transferring" && o.size > 0) {
                        GlassProgress(o.offset.toFloat() / o.size)
                        Note("${Formatter.formatFileSize(context, o.offset)} of ${Formatter.formatFileSize(context, o.size)}")
                    }
                    if (o.toId == "host" && o.status == "pending") FlowRowSpaced {
                        GlassButton("Enter code", { accepting = o }, kind = ButtonKind.Primary)
                        GlassButton("Decline", { model.decline(o) }, kind = ButtonKind.Quiet)
                    }
                    if (o.toId == "host" && o.status == "complete") GlassButton("Save to Received", { model.saveReceived(o, prefs.destination) }, enabled = !busy)
                }
                GlassDivider()
            }
        }
        GlassPanel {
            SectionTitle("Library", "Temporary copies, removed when the hub stops.")
            ToggleRow("Require a private code", "Each viewer needs a 15-second, single-use code.", addPrivate, { addPrivate = it })
            GlassButton("Add temporary copy", {
                model.picker = PickerRequest(send = false, private = addPrivate, recipient = "")
                picker.launch(arrayOf("*/*"))
            }, icon = R.drawable.ic_folder, enabled = !busy)
            if (busy) GlassProgress(null)
            snapshot.files.forEach { f ->
                GlassDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    PrismIcon(if (f.restricted) R.drawable.ic_lock else R.drawable.ic_folder, null, size = 20.dp, tint = PrismColors.Silver)
                    Column(Modifier.weight(1f)) {
                        PrismText(f.name, style = Prism.type.body, maxLines = 2)
                        Note((if (f.restricted) "Private" else "All paired devices") + " · " + Formatter.formatFileSize(context, f.size))
                    }
                }
                FlowRowSpaced {
                    if (f.restricted) {
                        GlassButton("Show code", { model.fileCode(f, replace = false) }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
                        GlassButton("New code", { model.fileCode(f, replace = true) })
                    }
                    GlassButton("Save a copy", { model.saveCopy(f) }, enabled = !busy)
                    GlassButton(STOP_SHARING_LABEL, { stopping = f }, kind = ButtonKind.Danger)
                }
            }
        }
    }
    stopping?.let { item ->
        GlassDialog(onDismiss = { stopping = null }, title = "$STOP_SHARING_LABEL?", actions = {
            GlassButton("Keep sharing", { stopping = null }, kind = ButtonKind.Quiet)
            GlassButton(STOP_SHARING_LABEL, { model.stopSharing(item); stopping = null }, kind = ButtonKind.Danger)
        }) {
            PrismText(item.name, style = Prism.type.headline)
            Note("Viewers lose access at once, any open code stops working, and the temporary copy is deleted. The original file is not touched.")
        }
    }
    accepting?.let { offer ->
        var entered by remember { mutableStateOf("") }
        GlassDialog(onDismiss = { accepting = null }, title = "Accept ${offer.name}?", actions = {
            GlassButton("Cancel", { accepting = null }, kind = ButtonKind.Quiet)
            GlassButton("Accept", { if (model.accept(offer, entered)) accepting = null }, kind = ButtonKind.Primary, enabled = entered.length == 8)
        }) {
            Note("Enter the transfer code from ${offer.fromName}.")
            GlassField(entered, { entered = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' }.take(8) }, label = "Transfer code",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
        }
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
        GlassSurface(Modifier.fillMaxWidth().prismFx(fx), shape = RoundedCornerShape(22.dp)) {
            SelectionContainer(Modifier.align(Alignment.Center)) {
                PrismText(ticket.code.chunked(4).joinToString(" "), style = Prism.type.largeTitle.copy(letterSpacing = 4.sp, fontWeight = FontWeight.SemiBold),
                    color = if (status == CodeStatus.Active) PrismColors.White else PrismColors.Faint)
            }
        }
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
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                GlassButton("Save", { RemoteAccess.save(context, settings.copy(publicAddress = address)); toast.show(if (address.isBlank()) "Public address removed" else "Saved. The hub accepts it in a moment.") },
                    kind = ButtonKind.Primary, enabled = valid && address.trim() != settings.publicAddress)
                RemoteAccess.urls().firstOrNull { settings.publicAddress.isNotBlank() && it.contains(RemoteAccess.parse(settings.publicAddress)?.first ?: "-") }
                    ?.let { url -> GlassButton("Show link", { qr = url }, icon = R.drawable.ic_scan) }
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
