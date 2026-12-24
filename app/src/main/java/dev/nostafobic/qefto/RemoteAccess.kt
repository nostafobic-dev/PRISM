package dev.nostafobic.qefto

import android.content.Context
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reaching the hub from outside the home network (decision N-35), opt-in: **VPN networks** (Tailscale, ZeroTier,
 * WireGuard). The hub also listens on the phone's VPN address, so only devices in the user's own private network can
 * reach it, and the VPN encrypts the way there. Every device still needs the pairing code, which only this phone's
 * screen shows.
 *
 * beta75 (owner: "remove the others", N-167): your own tunnel address, the bore tunnel and the SSH tunnel were taken
 * out; their code, tests and notes are in removed_features/remote-tunnels/. The hub still accepts extra host names and
 * puts them in its certificate (HubHttp's aliases, HubTls), so a tunnel can be added back without touching the hub.
 */
object RemoteAccess {
    data class Settings(val vpn: Boolean = false)

    private val settingsState = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = settingsState.asStateFlow()
    private var loaded = false

    fun load(context: Context): Settings {
        if (!loaded) {
            loaded = true
            val prefs = context.getSharedPreferences("qefto.remote", Context.MODE_PRIVATE)
            settingsState.value = Settings(prefs.getBoolean("vpn", false))
            forgetRemovedTunnels(context)
        }
        return settingsState.value
    }

    fun save(context: Context, next: Settings) {
        settingsState.value = next
        context.getSharedPreferences("qefto.remote", Context.MODE_PRIVATE).edit().putBoolean("vpn", next.vpn).apply()
    }

    /**
     * beta75: what the removed tunnels kept on this phone goes: their settings (a public address, a bore server and its
     * secret, the SSH server, user, port and fingerprint) and beta74's SSH key in the Keystore.
     */
    internal fun forgetRemovedTunnels(context: Context) {
        val prefs = context.getSharedPreferences("qefto.remote", Context.MODE_PRIVATE)
        val old = listOf("public", "boreServer", "boreSecret", "sshServer", "sshUser", "sshPublicPort", "sshPin")
        if (old.any(prefs::contains)) prefs.edit().apply { old.forEach(::remove) }.apply()
        runCatching {
            val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (store.containsAlias(OLD_SSH_KEY)) store.deleteEntry(OLD_SSH_KEY)
        }
    }

    private const val OLD_SSH_KEY = "qefto.ssh.v1"
}

/** How a line on the Remote access page reads: fine (green), a hint, or something to fix. */
internal enum class NoteTone { Good, Hint, Problem }

/**
 * What Remote access says about VPNs (beta60, owner: it said "No VPN address yet" whenever the hub was off, though
 * Tailscale was connected). [links] are the phone's VPNs now, [listening] the "Listen on VPN networks" switch,
 * [hubOn] whether the hub runs and [hubHasThem] whether it already listens on them. Null: nothing to say (the hub's
 * VPN addresses are shown as buttons instead).
 */
internal fun vpnNote(links: List<VpnLink>, listening: Boolean, hubOn: Boolean, hubHasThem: Boolean): Pair<String, NoteTone>? {
    val first = links.firstOrNull()
    val name = first?.name ?: ""
    val shown = if (name == "A VPN") tr("A VPN") else name
    val addresses = links.joinToString(", ") { it.address }
    return when {
        first == null -> if (listening) tr("Tailscale, ZeroTier or WireGuard isn't connected on this phone. Open one and connect it.") to NoteTone.Problem else null
        !listening -> tr("{} is connected on this phone. Turn this on to reach the hub over it.", shown) to NoteTone.Hint
        !hubOn -> (if (name == "A VPN") tr("{} is connected on this phone ({}). Start the hub so devices on that network can reach it.", shown, addresses)
            else tr("{} is connected on this phone ({}). Start the hub so devices in your {} network can reach it.", name, addresses, name)) to NoteTone.Good
        !hubHasThem -> tr("{} is connected. The hub adds its address there in a moment.", shown) to NoteTone.Good
        else -> null
    }
}

/**
 * beta81 (owner: "show a note for non-private VPNs"): what Remote access says about a VPN for the internet. 1.1.1.1 is
 * known for sure; any other VPN that sends all of the phone's traffic through it only looks like one (a WireGuard
 * server of your own can do that too), so its note says so.
 */
internal fun internetVpnNote(link: VpnLink): String =
    if (link.name == WARP_NAME) tr("1.1.1.1 (WARP) is on. It only protects this phone's traffic on its way to the internet: your other devices can't " +
                "reach this phone through it, so Remote access won't work over it. Use Tailscale, ZeroTier or your own WireGuard server.")
    else tr("This VPN ({}) sends all of this phone's internet traffic through it, like 1.1.1.1, Proton or Nord. VPNs like those only " +
                "protect your traffic on the internet: your other devices can't reach this phone through them. Use Tailscale, ZeroTier or your own " +
                "WireGuard server. (If this is your own WireGuard server, devices in its network can still reach the hub.)", link.address)

