// Removed from the app in beta75 (owner: "remove the others"; Tailscale stays). This is HubScreen.kt's Remote access
// page as it was in beta74 (commit 951e280), with the panels for your own tunnel, bore and SSH. It isn't compiled;
// see ../README.md to bring a panel back.
package dev.nostafobic.prism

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

