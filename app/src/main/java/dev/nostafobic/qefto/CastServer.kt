package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import org.json.JSONObject
import java.io.InputStream
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** The pages a phone serves and how they look: the hub's ([HubPages]), shared by a phone that only broadcasts. */
internal interface Pages {
    val version: String
    fun asset(name: String): InputStream?
    fun theme(): String = ""
    fun font(name: String): InputStream? = null
    fun texture(key: String): ByteArray? = null
}

/**
 * The server of a phone that broadcasts on another phone's hub (2.1.1, N-404; the whole plan is in CastNet.kt). It serves
 * this one broadcast and nothing else, with the routes, viewers and Watch page the hub's own broadcast has ([HubHttp]).
 * A viewer comes in with the hub's ticket ([admit]) and is known here under its id on the hub, so the host sees who's
 * watching and can remove them, and [keep] lets go of the ones the hub let go of.
 */
internal class CastServer(private val pages: Pages, override val tracks: BroadcastTracks? = null, private val clock: () -> Long = System::currentTimeMillis,
    private val tls: (KeyPair, List<X509Certificate>) -> SSLContext = ::serverTls) : HubRoutes {
    override val access = HubAccess(clock)
    override val broadcast = BroadcastHub(access, clock)
    override val library: HubLibrary get() = throw HubError(404, "No files here.")
    override fun state(peer: HubPeer): JSONObject = throw HubError(404, "Action unavailable.")
    override fun action(peer: HubPeer, data: JSONObject): JSONObject = throw HubError(404, "Action unavailable.")
    override val assetVersion get() = pages.version
    override fun asset(name: String) = pages.asset(name)
    override fun theme() = pages.theme()
    override fun font(name: String) = pages.font(name)
    override fun texture(key: String) = pages.texture(key)

    /** What the hub signs this broadcast's tickets with; a new one each time the server is made. */
    val ticketKey = ByteArray(32).also(SecureRandom()::nextBytes)
    /** How far the hub's clock is ahead of this phone's ([CastDesk.put] tells it). */
    @Volatile var ahead = 0L
    /** Tickets that were used, until they'd be over anyway. */
    private val used = HashMap<String, Long>()

    override val admit: (String, String, Boolean) -> String = { ticket, address, plain ->
        val cast = broadcast.current ?: throw HubError(404, msg("This broadcast has ended."))
        val now = clock()
        val (guest, once) = CastTicket.read(ticketKey, cast.id, ticket, now + ahead) ?: throw HubError(403, OVER)
        synchronized(used) {
            used.entries.removeAll { it.value <= now }
            insist(used.put(once, now + CastTicket.LIFE_MS + 2 * CastTicket.CLOCKS_MS) == null, 403, OVER)
        }
        access.admit(guest, address, plain, vpn)
    }

    init { access.cut = broadcast::gone }

    @Volatile private var encryptedOnly = false
    /** 2.1.1 (N-410): the hub's "Encrypted browsers only" counts here too; who watches over http:// is let go. */
    fun encrypt(on: Boolean) { encryptedOnly = on; if (on) access.letGoExposed() }

    private var http: HubHttp? = null
    /** [address] is on a VPN. */
    @Volatile private var vpn = false
    /** "192.168.1.40:41234" while it's open. */
    @Volatile var address = ""
        private set
    val port get() = address.substringAfterLast(':').toIntOrNull() ?: 0

    /** Opens on [host], this phone's address as the hub sees it ([vpn]: on a VPN), with the certificate the hub signed for [key]. */
    @Synchronized fun open(host: String, key: KeyPair, chain: List<X509Certificate>, vpn: Boolean = false) {
        shut()
        this.vpn = vpn
        // Any free port: this phone's own hub may have the usual one. The hub tells everyone which.
        http = HubHttp(host, 0, tls(key, chain), this, plainHttp = true, encryptedOnly = { encryptedOnly }, vpn = vpn).also { it.start(20_000, true); address = "$host:${it.listeningPort}" }
    }

    @Synchronized private fun shut() { http?.stop(); http = null; address = "" }

    /** Only the devices still on the hub ([ids]) may go on watching. */
    fun keep(ids: Set<String>) {
        val known = ids.map { if (it == "host") HubAccess.HUB_PHONE else it }.toSet()
        access.peers().filter { it.id != "host" && it.id !in known }.forEach { access.revoke(it.id) }
    }

    fun close() { broadcast.stop(); tracks?.close(); shut(); access.close() }

    /** What the hub shows everyone about the broadcast ([CastDesk.put]); null when there's none or it isn't open. */
    fun told(picture: ByteArray? = null): JSONObject? = broadcast.current?.takeIf { address.isNotEmpty() }?.let { b ->
        obj("op" to "cast", "id" to b.id, "title" to b.title, "files" to b.items.size, "screen" to b.live, "party" to (broadcast.party != null),
            "locked" to b.locked, "watching" to broadcast.activeViewers(), "port" to port, "ticket" to Base64.getEncoder().encodeToString(ticketKey))
            .also { if (picture != null && !b.locked && picture.size <= CastDesk.PICTURE) it.put("picture", Base64.getEncoder().encodeToString(picture)) }
    }

    companion object {
        val OVER = msg("That way in is over. Open the broadcast again.")

        fun newKey(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        /** Asks for a certificate for [key]. */
        fun certRequest(key: KeyPair) = obj("op" to "castCert", "key" to Base64.getEncoder().encodeToString(key.public.encoded))

        /**
         * The hub's answer to [certRequest]: this phone's address there and the chain, once it really is for [key] and
         * from the hub this phone paired with ([ca], the SHA-256 of its authority).
         */
        fun certificate(answer: JSONObject, key: KeyPair, ca: String?): Pair<String, List<X509Certificate>> {
            val list = answer.getJSONArray("chain"); val factory = CertificateFactory.getInstance("X.509")
            val chain = (0 until list.length()).map { factory.generateCertificate(Base64.getDecoder().decode(list.getString(it)).inputStream()) as X509Certificate }
            insist(HubPake.signed(chain.toTypedArray()) && chain[0].publicKey == key.public && (ca == null || HubPake.sha256(chain.last()) == ca), 403,
                msg("The hub's answer couldn't be verified. Connect to it again."))
            return answer.getString("address") to chain
        }

        fun serverTls(key: KeyPair, chain: List<X509Certificate>): SSLContext {
            val store = KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("cast", key.private, CharArray(0), chain.toTypedArray()) }
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
            return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, SecureRandom()) }
        }
    }
}
