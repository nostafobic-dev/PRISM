// Removed from the app in beta75 (owner: "remove the others"; Tailscale stays). As it was in beta74 (commit 951e280); not compiled. See ../README.md.
package dev.nostafobic.prism

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Reaching the hub from outside the home network (decision N-35), always opt-in:
 *
 * - **VPN networks** (Tailscale, ZeroTier, WireGuard): the hub also listens on the phone's VPN address, so only
 *   devices in the user's own private network can reach it. Recommended.
 * - **Your own public address**: a tunnel the user runs (playit.gg, Cloudflare, a VPS with frp or bore, an SSH
 *   reverse tunnel) that forwards raw TCP to the hub's port. PRISM adds the name to its certificate and accepts it
 *   as a host name, so HTTPS stays end to end.
 * - **A bore tunnel from PRISM**: PRISM itself connects out to a bore server (bore.pub or the user's own) and
 *   forwards connections to the hub's port on this phone. TCP only: the bore server sees only TLS bytes.
 * - **Your own server over SSH** (beta74, N-166): PRISM logs in to the user's server with a key kept in the Keystore
 *   and has it listen on a public port for the hub ([SshTunnel]). The server sees only TLS bytes too.
 *
 * In every mode the hub still needs its pairing code, which only this phone's screen shows.
 */
object RemoteAccess {
    data class Settings(val vpn: Boolean = false, val publicAddress: String = "", val boreServer: String = DEFAULT_BORE, val boreSecret: String = "",
        /** beta74: the SSH server ("host" or "host:port"), the user, the public port, and the fingerprint confirmed for it ("host:port SHA256:…"). */
        val sshServer: String = "", val sshUser: String = "", val sshPublicPort: Int = DEFAULT_SSH_PUBLIC_PORT, val sshPin: String = "")

    sealed interface Tunnel {
        data object Off : Tunnel
        data class Connecting(val server: String) : Tunnel
        data class Open(val host: String, val port: Int) : Tunnel { val url get() = "https://$host:$port" }
        data class Failed(val message: String) : Tunnel
    }

    const val DEFAULT_BORE = "bore.pub"
    const val DEFAULT_SSH_PUBLIC_PORT = 8443
    private val settingsState = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = settingsState.asStateFlow()
    private val tunnelState = MutableStateFlow<Tunnel>(Tunnel.Off)
    val tunnel: StateFlow<Tunnel> = tunnelState.asStateFlow()
    private var loaded = false
    private var bore: BoreTunnel? = null
    private val sshState = MutableStateFlow<SshState>(SshState.Off)
    val ssh: StateFlow<SshState> = sshState.asStateFlow()
    private var sshTunnel: SshTunnel? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun load(context: Context): Settings {
        if (!loaded) {
            loaded = true
            val prefs = context.getSharedPreferences("prism.remote", Context.MODE_PRIVATE)
            settingsState.value = Settings(prefs.getBoolean("vpn", false), prefs.getString("public", "") ?: "",
                prefs.getString("boreServer", DEFAULT_BORE) ?: DEFAULT_BORE, prefs.getString("boreSecret", "") ?: "",
                prefs.getString("sshServer", "") ?: "", prefs.getString("sshUser", "") ?: "",
                prefs.getInt("sshPublicPort", DEFAULT_SSH_PUBLIC_PORT), prefs.getString("sshPin", "") ?: "")
        }
        return settingsState.value
    }

    fun save(context: Context, next: Settings) {
        settingsState.value = next.copy(publicAddress = next.publicAddress.trim(), boreServer = next.boreServer.trim().ifBlank { DEFAULT_BORE },
            sshServer = next.sshServer.trim(), sshUser = next.sshUser.trim())
        val saved = settingsState.value
        context.getSharedPreferences("prism.remote", Context.MODE_PRIVATE).edit()
            .putBoolean("vpn", next.vpn).putString("public", saved.publicAddress)
            .putString("boreServer", saved.boreServer).putString("boreSecret", next.boreSecret)
            .putString("sshServer", saved.sshServer).putString("sshUser", saved.sshUser).putInt("sshPublicPort", saved.sshPublicPort)
            .putString("sshPin", saved.sshPin).apply()
    }

    /** host and optional port from what the user typed ("example.com", "x.playit.gg:12345", "https://a.b:8443/"). */
    fun parse(address: String): Pair<String, Int?>? {
        val clean = address.trim().removePrefix("https://").removePrefix("http://").substringBefore('/').trim()
        if (clean.isEmpty()) return null
        val host = clean.substringBeforeLast(':', clean).lowercase()
        val port = if (':' in clean) clean.substringAfterLast(':').toIntOrNull() ?: return null else null
        if (!Regex("[a-z0-9.-]{1,253}").matches(host) || host.startsWith('.') || host.endsWith('.') || ".." in host) return null
        if (port != null && port !in 1..65535) return null
        return host to port
    }

    /** Host names (not IPs) the hub's certificate must also cover. */
    fun certificateNames(): Set<String> = buildSet {
        parse(settingsState.value.publicAddress)?.first?.let(::add)
        (tunnelState.value as? Tunnel.Open)?.host?.let(::add)
        (sshState.value as? SshState.Open)?.host?.let(::add)
    }

    /** Host header values the hub accepts besides its own address (DNS-rebinding protection stays for everything else). */
    fun hostAliases(): Set<String> = buildSet {
        parse(settingsState.value.publicAddress)?.let { (host, port) ->
            if (port == null || port == 443) { add(host); add("$host:443") } else add("$host:$port")
        }
        (tunnelState.value as? Tunnel.Open)?.let { add("${it.host}:${it.port}") }
        (sshState.value as? SshState.Open)?.let { add("${it.host}:${it.port}") }
    }

    /** Extra addresses to show for the hub, after the local ones. */
    fun urls(): List<String> = buildList {
        parse(settingsState.value.publicAddress)?.let { (host, port) -> add(if (port == null || port == 443) "https://$host" else "https://$host:$port") }
        (tunnelState.value as? Tunnel.Open)?.let { add(it.url) }
        (sshState.value as? SshState.Open)?.let { add(it.url) }
    }

    /** Opens a bore tunnel from [server] to the hub on this phone. */
    fun startTunnel(localPort: Int) {
        if (bore != null) return
        val s = settingsState.value
        val (host, port) = parse(s.boreServer) ?: run { tunnelState.value = Tunnel.Failed("That bore server address isn't valid."); return }
        tunnelState.value = Tunnel.Connecting(host)
        bore = BoreTunnel(host, port ?: BoreTunnel.CONTROL_PORT, s.boreSecret.ifBlank { null }, "127.0.0.1", localPort) { tunnelState.value = it }
            .also { it.start(scope) }
    }

    fun stopTunnel() {
        bore?.stop(); bore = null
        tunnelState.value = Tunnel.Off
    }

    /** The SSH server as (host, port, user), or null with what's missing. */
    internal fun sshTarget(s: Settings = settingsState.value): SshTarget? {
        val (host, port) = parse(s.sshServer) ?: return null
        if (s.sshUser.isBlank() || s.sshUser.any { it.isWhitespace() || it.isISOControl() } || s.sshPublicPort !in 1024..65535) return null
        return SshTarget(host, port ?: 22, s.sshUser, s.sshPublicPort)
    }

    /** The fingerprint the user confirmed for [target]'s server, if it's still the same server. */
    private fun pinFor(target: SshTarget, s: Settings): String? =
        s.sshPin.split(' ').takeIf { it.size == 2 && it[0] == "${target.host}:${target.port}" }?.get(1)

    /** Opens the SSH tunnel to the hub on this phone (beta74). Stops by itself when the user has to do something. */
    fun startSsh(context: Context, localPort: Int) {
        if (sshTunnel != null) return
        val s = load(context)
        val target = sshTarget(s) ?: run {
            sshState.value = SshState.Failed("Enter your server, your user name and a public port from 1024 to 65535.", "settings", false); return
        }
        val key = runCatching { SshKeys.key(context) }.getOrNull() ?: run {
            sshState.value = SshState.Failed("This phone couldn't make its SSH key.", "key", false); return
        }
        sshTunnel = SshTunnel(target, localPort, key, pinFor(target, s)) { state ->
            sshState.value = state
            // The beta log gets what happened, never the server, the user or a fingerprint.
            PrismLog.i("remote", "SSH tunnel: " + when (state) {
                is SshState.Failed -> "failed (${state.kind})"
                else -> state.javaClass.simpleName.lowercase()
            })
            if (state is SshState.Confirm || (state is SshState.Failed && !state.retrying)) sshTunnel = null
        }.also { it.start(scope) }
    }

    fun stopSsh() {
        sshTunnel?.stop(); sshTunnel = null
        sshState.value = SshState.Off
    }

    /** The user compared [fingerprint] with their server's: remember it for this server and connect. */
    fun trustSsh(context: Context, fingerprint: String, localPort: Int) {
        val target = sshTarget() ?: return
        save(context, settingsState.value.copy(sshPin = "${target.host}:${target.port} $fingerprint"))
        stopSsh()
        startSsh(context, localPort)
    }

    /** Forgets the server's fingerprint (a reinstalled server): the next connection asks again. */
    fun forgetSshServer(context: Context) {
        stopSsh()
        save(context, settingsState.value.copy(sshPin = ""))
    }
}

/**
 * This phone's SSH key (beta74, N-166): ECDSA P-256 made in Android's Keystore. It signs there and can't be copied off
 * the phone, not even by PRISM. [forget] deletes it; a new one is made the next time it's needed.
 */
internal object SshKeys {
    private const val ALIAS = "prism.ssh.v1"

    fun exists(): Boolean = runCatching { keystore().containsAlias(ALIAS) }.getOrDefault(false)

    fun key(@Suppress("UNUSED_PARAMETER") context: Context): SshKey {
        val store = keystore()
        if (!store.containsAlias(ALIAS)) {
            java.security.KeyPairGenerator.getInstance(android.security.keystore.KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                initialize(android.security.keystore.KeyGenParameterSpec.Builder(ALIAS, android.security.keystore.KeyProperties.PURPOSE_SIGN)
                    .setDigests(android.security.keystore.KeyProperties.DIGEST_SHA256)
                    .setAlgorithmParameterSpec(java.security.spec.ECGenParameterSpec("secp256r1")).build())
            }.generateKeyPair()
        }
        val private = store.getKey(ALIAS, null) as java.security.PrivateKey
        val public = store.getCertificate(ALIAS).publicKey as java.security.interfaces.ECPublicKey
        val blob = SshWire.blob(public)
        return object : SshKey {
            override val blob = blob
            override fun signDer(data: ByteArray): ByteArray =
                java.security.Signature.getInstance("SHA256withECDSA").apply { initSign(private); update(data) }.sign()
        }
    }

    fun forget() { runCatching { keystore().deleteEntry(ALIAS) } }

    private fun keystore() = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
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

/**
 * A client for bore (github.com/ekzhang/bore): a control connection to the server's port 7835 asks for a public port;
 * for every visitor the server sends a connection id, and the client opens a second connection, accepts that id and
 * then copies bytes both ways between it and [localHost]:[localPort]. Messages are JSON, each ended by a zero byte.
 * With a secret, the server first sends a challenge (a UUID) and expects HMAC-SHA256(SHA-256(secret), its 16 bytes)
 * in hex.
 */
class BoreTunnel(
    private val server: String,
    private val controlPort: Int,
    private val secret: String?,
    private val localHost: String,
    private val localPort: Int,
    private val requestedPort: Int = 0,
    private val onState: (RemoteAccess.Tunnel) -> Unit,
) {
    private var job: Job? = null
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()

    fun start(scope: CoroutineScope) {
        job = scope.launch {
            var attempt = 0
            while (isActive) {
                val control = Socket()
                sockets += control
                try {
                    control.connect(InetSocketAddress(server, controlPort), 10_000)
                    control.soTimeout = 0
                    val input = control.getInputStream()
                    val output = control.getOutputStream()
                    authenticate(input, output)
                    send(output, JSONObject().put("Hello", requestedPort))
                    val hello = read(input)
                    val port = when {
                        hello.has("Hello") -> hello.getInt("Hello")
                        hello.has("Error") -> throw IOException(hello.getString("Error"))
                        else -> throw IOException("The bore server answered unexpectedly.")
                    }
                    attempt = 0
                    onState(RemoteAccess.Tunnel.Open(server, port))
                    while (isActive) {
                        val message = read(input)
                        if (message.has("Connection")) {
                            val id = message.getString("Connection")
                            launch { accept(id) }
                        } else if (message.has("Error")) throw IOException(message.getString("Error"))
                        // "Heartbeat" (a bare string) needs nothing.
                    }
                } catch (e: Exception) {
                    if (!isActive) break
                    attempt++
                    onState(RemoteAccess.Tunnel.Failed((e.message ?: "The tunnel dropped.").let { "Tunnel: $it. Retrying…" }))
                } finally {
                    sockets -= control
                    runCatching { control.close() }
                }
                delay(minOf(30_000L, 2_000L * attempt))
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        sockets.forEach { runCatching { it.close() } }
        sockets.clear()
    }

    private fun accept(id: String) {
        val remote = Socket()
        val local = Socket()
        sockets += remote; sockets += local
        try {
            remote.connect(InetSocketAddress(server, controlPort), 10_000)
            authenticate(remote.getInputStream(), remote.getOutputStream())
            send(remote.getOutputStream(), JSONObject().put("Accept", id))
            local.connect(InetSocketAddress(localHost, localPort), 5_000)
            local.tcpNoDelay = true; remote.tcpNoDelay = true
            val up = Thread { pipe(remote.getInputStream(), local.getOutputStream()); runCatching { local.shutdownOutput() } }
            up.isDaemon = true
            up.start()
            pipe(local.getInputStream(), remote.getOutputStream())
            runCatching { remote.shutdownOutput() }
            up.join(60_000)
        } catch (_: Exception) {
        } finally {
            runCatching { remote.close() }; runCatching { local.close() }
            sockets -= remote; sockets -= local
        }
    }

    private fun authenticate(input: InputStream, output: OutputStream) {
        val key = secret ?: return
        val challenge = read(input)
        val uuid = UUID.fromString(challenge.optString("Challenge").ifEmpty { throw IOException("The bore server didn't send a challenge.") })
        send(output, JSONObject().put("Authenticate", answer(key, uuid)))
    }

    companion object {
        const val CONTROL_PORT = 7835
        private const val MAX_FRAME = 256

        /** hex(HMAC-SHA256(key = SHA-256(secret), message = the challenge UUID's 16 bytes)). */
        fun answer(secret: String, challenge: UUID): String {
            val key = MessageDigest.getInstance("SHA-256").digest(secret.toByteArray())
            val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
            val bytes = ByteBuffer.allocate(16).putLong(challenge.mostSignificantBits).putLong(challenge.leastSignificantBits).array()
            return mac.doFinal(bytes).joinToString("") { "%02x".format(it) }
        }

        fun send(output: OutputStream, message: Any) {
            output.write(message.toString().toByteArray()); output.write(0); output.flush()
        }

        /** One zero-terminated JSON message, read byte by byte so nothing after it is consumed. A bare string becomes {"Heartbeat": true}. */
        fun read(input: InputStream): JSONObject {
            val buffer = java.io.ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b < 0) throw IOException("The bore server closed the connection.")
                if (b == 0) break
                buffer.write(b)
                if (buffer.size() > MAX_FRAME) throw IOException("The bore server sent a message that's too long.")
            }
            val text = buffer.toString(Charsets.UTF_8.name()).trim()
            return if (text.startsWith("{")) JSONObject(text) else JSONObject().put(text.trim('"'), true)
        }

        private fun pipe(from: InputStream, to: OutputStream) {
            val buffer = ByteArray(64 * 1024)
            try {
                while (true) {
                    val n = from.read(buffer)
                    if (n < 0) break
                    to.write(buffer, 0, n); to.flush()
                }
            } catch (_: IOException) { }
        }
    }
}
