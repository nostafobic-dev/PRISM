package dev.nostafobic.prism

import android.content.Context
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
            val prefs = context.getSharedPreferences("prism.remote", Context.MODE_PRIVATE)
            settingsState.value = Settings(prefs.getBoolean("vpn", false))
            forgetRemovedTunnels(context)
        }
        return settingsState.value
    }

    fun save(context: Context, next: Settings) {
        settingsState.value = next
        context.getSharedPreferences("prism.remote", Context.MODE_PRIVATE).edit().putBoolean("vpn", next.vpn).apply()
    }

    /**
     * beta75: what the removed tunnels kept on this phone goes: their settings (a public address, a bore server and its
     * secret, the SSH server, user, port and fingerprint) and beta74's SSH key in the Keystore.
     */
    internal fun forgetRemovedTunnels(context: Context) {
        val prefs = context.getSharedPreferences("prism.remote", Context.MODE_PRIVATE)
        val old = listOf("public", "boreServer", "boreSecret", "sshServer", "sshUser", "sshPublicPort", "sshPin")
        if (old.any(prefs::contains)) prefs.edit().apply { old.forEach(::remove) }.apply()
        runCatching {
            val store = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (store.containsAlias(OLD_SSH_KEY)) store.deleteEntry(OLD_SSH_KEY)
        }
    }

    private const val OLD_SSH_KEY = "prism.ssh.v1"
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
    val where = if (name == "A VPN") "on that network" else "in your $name network"
    val addresses = links.joinToString(", ") { it.address }
    return when {
        first == null -> if (listening) "No VPN is connected on this phone. Open Tailscale (or ZeroTier or WireGuard) and connect it." to NoteTone.Problem else null
        !listening -> "$name is connected on this phone. Turn this on to reach the hub over it." to NoteTone.Hint
        !hubOn -> "$name is connected on this phone ($addresses). Start the hub so devices $where can reach it." to NoteTone.Good
        !hubHasThem -> "$name is connected. The hub adds its address there in a moment." to NoteTone.Good
        else -> null
    }
}
