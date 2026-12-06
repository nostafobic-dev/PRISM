// Removed from the app in beta75 (owner: "remove the others"; Tailscale stays). As it was in beta74 (commit 951e280); not compiled. See ../README.md.
package dev.nostafobic.prism

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.Identity
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchChangedHostKeyException
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.JSchUnknownHostKeyException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.math.BigInteger
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.util.Base64

/*
 * The built-in SSH tunnel (beta74, owner's plan step 4, decision N-166; design in docs/SSH_TUNNEL.md). PRISM logs in to
 * the user's own server with a key made on this phone and asks the server to listen on a public port; each visitor
 * there is forwarded to the hub's loopback listener, which only speaks HTTPS (N-161), so the server carries encrypted
 * bytes only. JSch (BSD-3-Clause) speaks SSH; the key never leaves Android's Keystore (it signs there), and the server
 * is trusted only by the fingerprint the user confirmed.
 */

/** A key PRISM logs in with: ECDSA P-256. The private half stays wherever it lives (Android's Keystore on a phone). */
internal interface SshKey {
    /** The public key in SSH's form: string "ecdsa-sha2-nistp256", string "nistp256", string point. */
    val blob: ByteArray
    /** An ECDSA signature over SHA-256 of [data], DER-encoded, as java.security.Signature gives it. */
    fun signDer(data: ByteArray): ByteArray
}

/** SSH's encodings PRISM needs: the public key, the authorized_keys line, fingerprints and signatures. */
internal object SshWire {
    const val ALG = "ecdsa-sha2-nistp256"
    private const val CURVE = "nistp256"

    private fun DataOutputStream.string(bytes: ByteArray) { writeInt(bytes.size); write(bytes) }

    /** The SSH form of a P-256 public key. */
    fun blob(key: ECPublicKey): ByteArray {
        fun fixed(n: BigInteger) = n.toByteArray().takeLast(32).toByteArray().let { ByteArray(32 - it.size) + it }
        val point = byteArrayOf(4) + fixed(key.w.affineX) + fixed(key.w.affineY)
        return ByteArrayOutputStream().also { out ->
            DataOutputStream(out).apply { string(ALG.toByteArray()); string(CURVE.toByteArray()); string(point) }
        }.toByteArray()
    }

    /** "ecdsa-sha2-nistp256 AAAA… comment", as ssh-keygen writes a public key. */
    fun publicLine(blob: ByteArray, comment: String) = "$ALG ${Base64.getEncoder().encodeToString(blob)} $comment"

    /**
     * The line for the server's ~/.ssh/authorized_keys: this key may open [publicPort] on the server and nothing else
     * (no shell, no files, no agent; `restrict` and `permitlisten` need OpenSSH 7.8 or newer).
     */
    fun authorizedLine(blob: ByteArray, publicPort: Int, comment: String = "PRISM") =
        "restrict,port-forwarding,permitlisten=\"0.0.0.0:$publicPort\" " + publicLine(blob, comment)

    /** "SHA256:…", the fingerprint OpenSSH prints for a key ([blob] in SSH's form). */
    fun fingerprint(blob: ByteArray): String =
        "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(blob))

    /** The key's type as SSH names it ("ssh-ed25519", "ecdsa-sha2-nistp256", "ssh-rsa"…), from its blob. */
    fun type(blob: ByteArray): String = runCatching {
        val length = BigInteger(1, blob.copyOfRange(0, 4)).toInt()
        String(blob, 4, length, Charsets.US_ASCII)
    }.getOrDefault("")

    /** A DER ECDSA signature (SEQUENCE of r and s) in SSH's form: string alg, string (mpint r, mpint s). */
    fun signature(der: ByteArray): ByteArray {
        var at = 0
        fun length(): Int {
            val first = der[at++].toInt() and 0xFF
            if (first < 0x80) return first
            var n = 0
            repeat(first and 0x7F) { n = (n shl 8) or (der[at++].toInt() and 0xFF) }
            return n
        }
        fun integer(): ByteArray {
            require(der[at++].toInt() == 0x02) { "Not a DER integer." }
            val n = length()
            return der.copyOfRange(at, at + n).also { at += n }
        }
        require(der[at++].toInt() == 0x30) { "Not a DER signature." }
        length()
        // BigInteger's bytes are SSH's mpint: big-endian two's complement, minimal, a 0 first when the top bit is set.
        val r = BigInteger(1, integer()).toByteArray()
        val s = BigInteger(1, integer()).toByteArray()
        val inner = ByteArrayOutputStream().also { DataOutputStream(it).apply { string(r); string(s) } }.toByteArray()
        return ByteArrayOutputStream().also { DataOutputStream(it).apply { string(ALG.toByteArray()); string(inner) } }.toByteArray()
    }
}

/** Where and as whom PRISM logs in, and which port the server opens for the hub. */
internal data class SshTarget(val host: String, val port: Int, val user: String, val publicPort: Int)

/** Hands JSch PRISM's key: JSch asks for signatures; the key itself is never handed over. */
private class KeyIdentity(private val key: SshKey) : Identity {
    override fun setPassphrase(passphrase: ByteArray?) = true
    override fun getPublicKeyBlob(): ByteArray = key.blob
    override fun getSignature(data: ByteArray): ByteArray? = runCatching { SshWire.signature(key.signDer(data)) }.getOrNull()
    override fun getAlgName() = SshWire.ALG
    override fun getName() = "PRISM"
    override fun isEncrypted() = false
    override fun clear() {}
}

/**
 * Trusts exactly one server key: the fingerprint the user confirmed ([pin]). Nothing is ever added silently; what the
 * server showed is kept in [seen] so PRISM can ask about it.
 */
internal class PinnedHostKey(private val pin: String?) : HostKeyRepository {
    @Volatile var seen: Pair<String, String>? = null
        private set

    override fun check(host: String?, key: ByteArray): Int {
        val print = SshWire.fingerprint(key)
        seen = print to SshWire.type(key)
        return when (pin) {
            null -> HostKeyRepository.NOT_INCLUDED
            print -> HostKeyRepository.OK
            else -> HostKeyRepository.CHANGED
        }
    }
    override fun add(hostkey: HostKey?, ui: UserInfo?) {}
    override fun remove(host: String?, type: String?) {}
    override fun remove(host: String?, type: String?, key: ByteArray?) {}
    override fun getKnownHostsRepositoryID() = "PRISM"
    override fun getHostKey(): Array<HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
}

/** What the SSH tunnel is doing. */
sealed interface SshState {
    data object Off : SshState
    data class Connecting(val server: String) : SshState
    data class Open(val host: String, val port: Int) : SshState { val url get() = "https://$host:$port" }
    /** The server isn't known yet: the user compares [fingerprint] (a [type] key) with the server's and confirms. */
    data class Confirm(val host: String, val fingerprint: String, val type: String) : SshState
    /** [retrying]: a network problem the tunnel retries by itself; otherwise it stopped until the user changes something. */
    data class Failed(val message: String, val kind: String, val retrying: Boolean) : SshState
}

/**
 * Keeps the tunnel open: logs in, asks for the public port, and reconnects after drops with a growing pause (up to a
 * minute). Stops for good, without hammering the server, when the server's key is unknown or changed, when it refuses
 * the key, or when it won't open the port. [bind] is the address the server listens on (all of them by default).
 */
internal class SshTunnel(
    private val target: SshTarget,
    private val localPort: Int,
    private val key: SshKey,
    private val pin: String?,
    private val bind: String = "0.0.0.0",
    private val onState: (SshState) -> Unit,
) {
    private var job: Job? = null
    @Volatile private var session: Session? = null

    fun start(scope: CoroutineScope) {
        job = scope.launch {
            var attempt = 0
            while (isActive) {
                onState(SshState.Connecting(target.host))
                val hosts = PinnedHostKey(pin)
                val stop: Boolean = try {
                    val jsch = JSch().apply { hostKeyRepository = hosts; addIdentity(KeyIdentity(key), null) }
                    val s = jsch.getSession(target.user, target.host, target.port).apply {
                        setConfig("StrictHostKeyChecking", "yes")
                        setConfig("PreferredAuthentications", "publickey")
                        setServerAliveInterval(20_000)
                        setServerAliveCountMax(3)
                    }
                    session = s
                    s.connect(CONNECT_MS)
                    try { s.setPortForwardingR(bind, target.publicPort, "127.0.0.1", localPort) }
                    catch (e: JSchException) { throw Refused(e) }
                    attempt = 0
                    onState(SshState.Open(target.host, target.publicPort))
                    while (isActive && s.isConnected) delay(1_000)
                    if (!isActive) true
                    else { onState(SshState.Failed("The connection to your server dropped. Reconnecting…", "dropped", true)); false }
                } catch (e: JSchUnknownHostKeyException) {
                    val (print, type) = hosts.seen ?: ("" to "")
                    onState(SshState.Confirm(target.host, print, type)); true
                } catch (e: JSchChangedHostKeyException) {
                    onState(SshState.Failed("Your server's fingerprint changed since you confirmed it. PRISM won't connect: if you reinstalled " +
                        "the server or changed its keys, tap Forget the server's fingerprint and confirm the new one.", "hostkey", false)); true
                } catch (e: Refused) {
                    onState(SshState.Failed("Your server didn't open port ${target.publicPort}. Check GatewayPorts clientspecified in its " +
                        "sshd_config, that the setup line names this port, and that nothing else uses it.", "forward", false)); true
                } catch (e: Exception) {
                    if (!isActive) true
                    else if (e is JSchException && (e.message.orEmpty().startsWith("Auth") || e.javaClass.simpleName == "JSchAuthCancelException")) {
                        onState(SshState.Failed("Your server refused this phone's key. Add the setup line to ~/.ssh/authorized_keys " +
                            "of ${target.user} on the server.", "auth", false)); true
                    } else {
                        attempt++
                        val why = if (e.cause is UnknownHostException || e is UnknownHostException) "PRISM can't find ${target.host}."
                            else "PRISM can't reach your server."
                        onState(SshState.Failed("$why Retrying…", "network", true)); false
                    }
                } finally {
                    session?.disconnect(); session = null
                }
                if (stop) break
                delay(minOf(60_000L, 3_000L * attempt.coerceAtLeast(1)))
            }
        }
    }

    fun stop() {
        job?.cancel(); job = null
        session?.disconnect(); session = null
    }

    private class Refused(cause: Exception) : Exception(cause)

    companion object { const val CONNECT_MS = 15_000 }
}
