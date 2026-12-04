package dev.nostafobic.prism

import org.bouncycastle.crypto.CryptoException
import org.bouncycastle.crypto.agreement.jpake.JPAKEParticipant
import org.bouncycastle.crypto.agreement.jpake.JPAKEPrimeOrderGroups
import org.bouncycastle.crypto.agreement.jpake.JPAKERound1Payload
import org.bouncycastle.crypto.agreement.jpake.JPAKERound2Payload
import org.bouncycastle.crypto.agreement.jpake.JPAKERound3Payload
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

/*
 * Native phone-to-phone transfer (brief §10), opt-in beta.
 *
 * The phone that joined the Wi-Fi Direct group connects to the hosting phone's hub and moves files over one TLS 1.3
 * stream instead of a browser, in both directions: it pulls what the host shares or sends it ("get"), and it pushes
 * files to the host ("offer", approved on the host with the transfer code, then "put"). Nothing is ever sent over
 * unencrypted TCP except the pairing key exchange, which is designed for an open channel:
 *
 *  1. Pairing ('P'): J-PAKE (RFC 8236, Bouncy Castle) over the hub's 8-character pairing code. Both phones prove
 *     they know the code without revealing it, so an eavesdropper can't test guesses offline, and a wrong code
 *     counts against the same one-minute rate limit as typing it in a browser. Once both sides have confirmed
 *     the key, the host seals {session token, its certificate authority} with AES-256-GCM under a key derived
 *     from the J-PAKE result (HKDF-SHA256), and the joining phone pins that authority.
 *  2. Everything else ('T'): TLS 1.3, verified with the platform's standard trust manager against only the pinned
 *     authority, with the hub's IP address checked against the certificate. No custom trust manager, no
 *     trust-all, no fallback to plain text. The session token then authorises the request with the same rules
 *     the browser has (recipient approval codes, private-file codes, 4-hour sessions, revoke).
 *
 * The first byte of each connection says which of the two it is. File data only ever flows after 'T'.
 */

internal object LinkWire {
    const val PORT = 7744
    const val VERSION = 1
    const val PAIR: Int = 'P'.code
    const val TLS: Int = 'T'.code
    /** Control messages are small JSON frames; anything larger is refused before it is read. */
    const val MAX_FRAME = 64 * 1024
    /** One fixed buffer per transfer on each side; a slow reader blocks the writer through TCP (backpressure). */
    const val BUFFER = 256 * 1024
    const val TIMEOUT_MS = 30_000
    const val CONNECT_MS = 8_000

    fun write(out: DataOutputStream, message: JSONObject) {
        val bytes = message.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_FRAME) { "Message too large." }
        out.writeInt(bytes.size); out.write(bytes); out.flush()
    }

    fun read(input: DataInputStream): JSONObject {
        val size = input.readInt()
        if (size !in 1..MAX_FRAME) throw HubError(400, "The other phone sent an invalid message.")
        val bytes = ByteArray(size).also(input::readFully)
        return try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (_: JSONException) { throw HubError(400, "The other phone sent an invalid message.") }
    }

    /** Reads a reply and turns `{ok:false}` into the error the other side reported. */
    fun reply(input: DataInputStream): JSONObject = read(input).also {
        if (!it.optBoolean("ok")) throw HubError(it.optInt("status", 500), it.optString("error").ifBlank { "The sending phone refused the request." })
    }

    fun error(out: DataOutputStream, e: Throwable) = runCatching {
        val status = (e as? HubError)?.status ?: 500
        val text = (e as? HubError)?.message ?: "The sending phone couldn't finish the request."
        write(out, obj("ok" to false, "status" to status, "error" to text))
    }
}

/** J-PAKE round messages as JSON, and the key derived from the agreed secret. */
internal object LinkPake {
    const val SENDER = "prism-sender"
    const val RECEIVER = "prism-receiver"
    private const val SEAL_INFO = "PRISM link v1 pairing seal"
    private val AAD = "PRISM link v1".toByteArray()
    private val random = SecureRandom()

    /** Codes are typed loosely ("abcd-2345"); both sides use the same canonical form. */
    fun normalize(code: String) = code.uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }

    fun participant(id: String, code: String) =
        JPAKEParticipant(id, normalize(code).toCharArray(), JPAKEPrimeOrderGroups.NIST_3072, SHA256Digest(), random)

    private fun big(value: BigInteger) = value.toString(16)
    private fun big(json: JSONObject, key: String) = BigInteger(json.getString(key).also { require(it.length <= 2048) }, 16)
    private fun bigs(values: Array<BigInteger>) = JSONArray(values.map(::big))
    private fun bigs(json: JSONObject, key: String): Array<BigInteger> {
        val list = json.getJSONArray(key)
        require(list.length() in 1..4)
        return Array(list.length()) { BigInteger(list.getString(it).also { s -> require(s.length <= 2048) }, 16) }
    }

    fun round1(p: JPAKERound1Payload) = obj("id" to p.participantId, "gx1" to big(p.gx1), "gx2" to big(p.gx2),
        "zkp1" to bigs(p.knowledgeProofForX1), "zkp2" to bigs(p.knowledgeProofForX2))
    fun round1(j: JSONObject) = JPAKERound1Payload(j.getString("id"), big(j, "gx1"), big(j, "gx2"), bigs(j, "zkp1"), bigs(j, "zkp2"))
    fun round2(p: JPAKERound2Payload) = obj("id" to p.participantId, "a" to big(p.a), "zkp" to bigs(p.knowledgeProofForX2s))
    fun round2(j: JSONObject) = JPAKERound2Payload(j.getString("id"), big(j, "a"), bigs(j, "zkp"))
    fun round3(p: JPAKERound3Payload) = obj("id" to p.participantId, "mac" to big(p.macTag))
    fun round3(j: JSONObject) = JPAKERound3Payload(j.getString("id"), big(j, "mac"))

    /** HKDF-SHA256 over the J-PAKE keying material; used only to seal the pairing result. */
    fun sealKey(keying: BigInteger): ByteArray = ByteArray(32).also {
        HKDFBytesGenerator(SHA256Digest()).apply { init(HKDFParameters(keying.toByteArray(), null, SEAL_INFO.toByteArray())) }
            .generateBytes(it, 0, it.size)
    }

    fun seal(key: ByteArray, plain: ByteArray): JSONObject {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); updateAAD(AAD)
        }
        val encoder = Base64.getEncoder()
        return obj("iv" to encoder.encodeToString(iv), "data" to encoder.encodeToString(cipher.doFinal(plain)))
    }

    fun open(key: ByteArray, sealed: JSONObject): ByteArray {
        val decoder = Base64.getDecoder()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, decoder.decode(sealed.getString("iv")))); updateAAD(AAD)
        }
        return cipher.doFinal(decoder.decode(sealed.getString("data")))
    }
}

/**
 * The sending phone's side: one listener per hub address. Pairing reuses [HubAccess] (codes, rate limits,
 * sessions); files come from [HubLibrary] with the same visibility, private-code and approval rules as the browser.
 */
internal class LinkServer(
    address: String,
    port: Int,
    private val tls: SSLContext,
    private val ca: X509Certificate,
    private val access: HubAccess,
    private val library: HubLibrary,
) : Closeable {
    companion object {
        const val MAX_CONNECTIONS = 8
        /** A transfer that hasn't moved a byte for this long is dropped so it can't hold a slot forever. */
        const val STALL_MS = 60_000L
    }

    private val server = ServerSocket().apply {
        reuseAddress = true
        bind(InetSocketAddress(InetAddress.getByName(address), port), 16)
    }
    val port: Int get() = server.localPort
    private val slots = Semaphore(MAX_CONNECTIONS)
    /** Open connections and when each last made progress. */
    private val open = ConcurrentHashMap<Socket, Long>()
    @Volatile private var closed = false

    fun start(): LinkServer {
        thread(name = "prism-link-accept", isDaemon = true) {
            while (!closed) {
                val socket = try { server.accept() } catch (_: Exception) { if (closed) break else { Thread.sleep(50); continue } }
                if (!slots.tryAcquire()) { runCatching { socket.close() }; continue }
                open[socket] = System.currentTimeMillis()
                thread(name = "prism-link", isDaemon = true) {
                    try { serve(socket) } catch (_: Exception) {
                    } finally { open.remove(socket); runCatching { socket.close() }; slots.release() }
                }
            }
        }
        thread(name = "prism-link-watch", isDaemon = true) {
            while (!closed) {
                try { Thread.sleep(5_000) } catch (_: InterruptedException) { break }
                val now = System.currentTimeMillis()
                open.entries.filter { now - it.value > STALL_MS }.forEach { runCatching { it.key.close() } }
            }
        }
        return this
    }

    private fun touch(socket: Socket) { open.computeIfPresent(socket) { _, _ -> System.currentTimeMillis() } }

    private fun serve(socket: Socket) {
        socket.soTimeout = LinkWire.TIMEOUT_MS
        socket.tcpNoDelay = true
        when (socket.getInputStream().read()) {
            LinkWire.PAIR -> pair(socket)
            LinkWire.TLS -> {
                val secure = (tls.socketFactory.createSocket(socket, socket.inetAddress.hostAddress, socket.port, true) as SSLSocket).apply {
                    useClientMode = false
                    enabledProtocols = supportedProtocols.filter { it == "TLSv1.3" }.toTypedArray()
                    soTimeout = LinkWire.TIMEOUT_MS
                }
                secure.use { request(socket, it) }
            }
        }
    }

    private fun pair(socket: Socket) {
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
        val client = socket.inetAddress.hostAddress.orEmpty()
        try {
            val hello = LinkWire.read(input)
            insist(hello.optString("op") == "pair", 400, "Unknown request.")
            insist(hello.optInt("v") == LinkWire.VERSION, 426, "Update PRISM on both phones.")
            val code = access.pairingSecret(client)
            val me = LinkPake.participant(LinkPake.SENDER, code)
            val first = me.createRound1PayloadToSend()
            // Bouncy Castle creates this side's confirmation before checking the other's; it is only sent once the
            // receiver's confirmation has checked out.
            val (keying, confirmation) = try {
                me.validateRound1PayloadReceived(LinkPake.round1(hello.getJSONObject("r1")))
                LinkWire.write(out, obj("ok" to true, "r1" to LinkPake.round1(first), "r2" to LinkPake.round2(me.createRound2PayloadToSend())))
                val answer = LinkWire.read(input)
                me.validateRound2PayloadReceived(LinkPake.round2(answer.getJSONObject("r2")))
                val keying = me.calculateKeyingMaterial()
                val confirmation = me.createRound3PayloadToSend(keying)
                me.validateRound3PayloadReceived(LinkPake.round3(answer.getJSONObject("r3")), keying)
                keying to confirmation
            } catch (e: Exception) {
                if (e is CryptoException || e is JSONException || e is IllegalArgumentException) {
                    access.failedPairing(client)
                    throw HubError(403, "The code is incorrect or has expired.")
                }
                throw e
            }
            val token = access.pair(hello.optString("name").ifBlank { "Android phone" }, code, client)
            val sealed = LinkPake.seal(LinkPake.sealKey(keying),
                obj("token" to token, "ca" to Base64.getEncoder().encodeToString(ca.encoded)).toString().toByteArray())
            LinkWire.write(out, obj("ok" to true, "r3" to LinkPake.round3(confirmation), "sealed" to sealed))
        } catch (e: Exception) {
            if (e !is EOFException) LinkWire.error(out, e)
        }
    }

    private fun request(raw: Socket, socket: SSLSocket) {
        val input = DataInputStream(BufferedInputStream(socket.inputStream))
        val out = DataOutputStream(BufferedOutputStream(socket.outputStream, 64 * 1024))
        val message = try { LinkWire.read(input) } catch (_: Exception) { return }
        val who = try {
            insist(message.optInt("v") == LinkWire.VERSION, 426, "Update PRISM on both phones.")
            // Revoking the device closes the plain socket under TLS: that unblocks a writer at once, without TLS locks.
            access.session(message.optString("token")).also { access.tie(it.id, raw) }
        } catch (e: Exception) { LinkWire.error(out, e); return }
        try {
            val key = message.optString("id")
            when (message.optString("op")) {
                "list" -> {
                    val offers = library.offered(who.id)
                    LinkWire.write(out, obj("ok" to true,
                        "files" to array(library.list(who.id).map { it.json(who.id) }),
                        "offers" to array(offers.filter { it.to.id == who.id }.map { it.json() }),
                        "sent" to array(offers.filter { it.from.id == who.id && !it.existing }.map { it.json() })))
                }
                // Natively a phone only sends to the hosting phone itself; the host approves with the transfer code.
                "offer" -> {
                    val (offer, code) = library.offer(who, "host", message.optString("name"), message.optString("mime"),
                        message.optLong("size", -1), "", null)
                    LinkWire.write(out, obj("ok" to true, "id" to offer.id, "code" to code.code, "ttlMs" to code.ttlMs))
                }
                "put" -> receive(raw, input, out, who, key)
                "decline" -> { library.decline(key, who.id); LinkWire.write(out, obj("ok" to true)) }
                "accept" -> { library.accept(key, who.id, LinkPake.normalize(message.optString("code"))); LinkWire.write(out, obj("ok" to true)) }
                "unlock" -> { library.unlock(key, who.id, LinkPake.normalize(message.optString("code"))); LinkWire.write(out, obj("ok" to true)) }
                "get" -> send(raw, out, who, message.optString("kind"), key, message.optLong("offset"))
                else -> throw HubError(404, "Unknown request.")
            }
        } catch (e: Exception) {
            // Once file bytes are flowing, an error frame would look like file data: just close, and the receiver
            // keeps its part for Resume.
            if (e !is Streaming) LinkWire.error(out, e)
        } finally { access.untie(who.id, raw) }
    }

    /**
     * Receives the rest of an approved upload: replies with the hub's own byte count (the resume point), reads exactly
     * the remaining bytes in 1 MiB pieces through [HubLibrary.chunk] (same offset and approval checks as the
     * browser), hashes them as they are written (the kept prefix is re-read once), then checks the sender's SHA-256.
     */
    private fun receive(raw: Socket, input: DataInputStream, out: DataOutputStream, who: HubPeer, id: String) {
        val offer = library.sent(id, who.id)
        insist(offer.status != "pending", 409, "Waiting for the other phone to accept.")
        insist(offer.status in setOf("accepted", "transferring", "complete"), 410, "This transfer has ended. Send it again.")
        val complete = offer.status == "complete"
        var offset = if (complete) offer.size else offer.offset
        LinkWire.write(out, obj("ok" to true, "offset" to offset, "complete" to complete))
        val hash = MessageDigest.getInstance("SHA-256")
        if (!complete && offset > 0) FileInputStream(offer.file).use { file ->
            val buffer = ByteArray(LinkWire.BUFFER); var left = offset
            while (left > 0) { val n = file.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt()); if (n < 0) break; hash.update(buffer, 0, n); left -= n }
        }
        val piece = ByteArray(1024 * 1024)
        while (offset < offer.size) {
            val count = minOf(piece.size.toLong(), offer.size - offset).toInt()
            input.readFully(piece, 0, count) // a slow disk here slows the sender through TCP
            val data = if (count == piece.size) piece else piece.copyOf(count)
            hash.update(data)
            offset = library.chunk(id, who.id, offset, data)
            touch(raw)
        }
        val trailer = LinkWire.read(input)
        library.finish(id, who.id, trailer.optString("sha256"), streamed = if (complete) null else hex(hash.digest()))
        LinkWire.write(out, obj("ok" to true))
    }

    /** A failure after the header, while file bytes were already being sent. */
    private class Streaming(cause: Exception) : RuntimeException(cause)

    private fun send(raw: Socket, out: DataOutputStream, who: HubPeer, kind: String, key: String, offset: Long) {
        val source = when (kind) {
            "offer" -> library.received(key, who.id).let { Source(it.file, it.name, it.mime, it.digest) }
            "file" -> library.get(key, who.id).let { Source(it.file, it.name, it.mime, it.digest) }
            else -> throw HubError(400, "Unknown file.")
        }
        val size = source.file.length()
        insist(offset in 0..size, 416, "The saved part is larger than the file. Start again.")
        LinkWire.write(out, obj("ok" to true, "name" to source.name, "mime" to source.mime, "size" to size,
            "sha256" to source.digest, "offset" to offset))
        try {
            FileInputStream(source.file).use { file ->
                file.channel.position(offset)
                val buffer = ByteArray(LinkWire.BUFFER)
                var left = size - offset
                var checked = 0L
                while (left > 0) {
                    val count = file.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
                    if (count < 0) throw HubError(409, "The file changed while it was being sent.")
                    out.write(buffer, 0, count) // blocks while the receiver's window is full
                    left -= count; checked += count
                    touch(raw)
                    if (checked >= 16L * 1024 * 1024) { checked = 0; insist(access.live(who.id), 410, "Session ended.") }
                }
            }
            out.flush()
        } catch (e: Exception) { throw Streaming(e) }
    }

    private data class Source(val file: File, val name: String, val mime: String, val digest: String)

    override fun close() {
        closed = true
        runCatching { server.close() }
        open.keys.snapshot().forEach { runCatching { it.close() } } // beta42: see snapshot()
        open.clear()
    }
}

/**
 * beta42: a copy of a collection other threads change (a live map's keys or values) that can't fail. Kotlin's
 * toList() counts first and then reads, so a connection that ended in between made it throw NoSuchElementException
 * (seen when the link shut down as an upload finished); ArrayList copies through toArray, which allows for that.
 */
internal fun <T> Collection<T>.snapshot(): List<T> = ArrayList(this)

/** A sending phone this phone has paired with: where it is, the session token, and its pinned authority. */
internal class LinkPeer(val address: String, val port: Int, val token: String, val ca: X509Certificate) {
    /** Trusts only the pinned authority, through the platform's standard trust manager. */
    val context: SSLContext by lazy {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null); setCertificateEntry("prism-link", ca) }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
    }
    val fingerprint: String get() = hex(MessageDigest.getInstance("SHA-256").digest(ca.encoded))
}

/** Both directions at once: what the hosting phone offers this phone, and what this phone has sent it. */
internal data class LinkListing(val incoming: List<LinkEntry>, val outgoing: List<LinkSent>)

/** An offer this phone sent: its status on the other phone ("pending", "accepted", "transferring", "complete", …) and bytes received. */
internal data class LinkSent(val id: String, val name: String, val size: Long, val status: String, val offset: Long)

/** A new offer: the other phone's user accepts it with [code]. */
internal data class LinkOffer(val id: String, val code: String, val ttlMs: Long)

/** One file the sending phone makes available to this phone. */
internal data class LinkEntry(
    /** "file" (shared in the sender's library) or "offer" (sent to this phone). */
    val kind: String,
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val sha256: String,
    /** "ready", "locked" (private: needs its code), "pending" (needs the transfer code) or "waiting" (sender still uploading). */
    val state: String,
) {
    val key get() = "$kind:$id"
}

internal object LinkClient {
    fun pair(address: String, code: String, name: String, port: Int = LinkWire.PORT): LinkPeer =
        Socket().use { socket ->
            socket.connect(InetSocketAddress(address, port), LinkWire.CONNECT_MS)
            socket.soTimeout = LinkWire.TIMEOUT_MS
            socket.tcpNoDelay = true
            val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            out.write(LinkWire.PAIR)
            val me = LinkPake.participant(LinkPake.RECEIVER, code)
            LinkWire.write(out, obj("op" to "pair", "v" to LinkWire.VERSION, "name" to name, "r1" to LinkPake.round1(me.createRound1PayloadToSend())))
            val first = LinkWire.reply(input)
            val keying = try {
                me.validateRound1PayloadReceived(LinkPake.round1(first.getJSONObject("r1")))
                val second = me.createRound2PayloadToSend()
                me.validateRound2PayloadReceived(LinkPake.round2(first.getJSONObject("r2")))
                me.calculateKeyingMaterial().also {
                    LinkWire.write(out, obj("r2" to LinkPake.round2(second), "r3" to LinkPake.round3(me.createRound3PayloadToSend(it))))
                }
            } catch (e: CryptoException) { throw HubError(502, "The other phone didn't answer like PRISM.") }
            val done = LinkWire.reply(input)
            val payload = try {
                me.validateRound3PayloadReceived(LinkPake.round3(done.getJSONObject("r3")), keying)
                JSONObject(String(LinkPake.open(LinkPake.sealKey(keying), done.getJSONObject("sealed")), Charsets.UTF_8))
            } catch (e: Exception) {
                if (e is CryptoException || e is AEADBadTagException || e is JSONException) throw HubError(502, "The other phone couldn't prove it knows the code.")
                throw e
            }
            val ca = CertificateFactory.getInstance("X.509")
                .generateCertificate(Base64.getDecoder().decode(payload.getString("ca")).inputStream()) as X509Certificate
            ca.checkValidity()
            ca.verify(ca.publicKey)
            require(ca.basicConstraints >= 0) { "The sending phone's certificate isn't a certificate authority." }
            LinkPeer(address, port, payload.getString("token"), ca)
        }

    /**
     * A verified TLS 1.3 connection to [peer]: chain to the pinned authority and the exact IP address in the
     * certificate. [raw] gets the plain socket underneath, which another thread can close to cancel at once.
     */
    fun connect(peer: LinkPeer, timeout: Int = LinkWire.TIMEOUT_MS, raw: (Socket) -> Unit = {}): SSLSocket {
        val plain = Socket()
        try {
            raw(plain)
            plain.connect(InetSocketAddress(peer.address, peer.port), LinkWire.CONNECT_MS)
            plain.soTimeout = timeout
            plain.tcpNoDelay = true
            plain.getOutputStream().apply { write(LinkWire.TLS); flush() }
            val secure = peer.context.socketFactory.createSocket(plain, peer.address, peer.port, true) as SSLSocket
            secure.enabledProtocols = secure.supportedProtocols.filter { it == "TLSv1.3" }.toTypedArray()
            secure.sslParameters = secure.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            secure.soTimeout = timeout
            secure.startHandshake()
            val leaf = secure.session.peerCertificates.first() as X509Certificate
            if (!names(leaf, peer.address)) { secure.close(); throw HubError(495, "The sending phone's certificate doesn't match its address.") }
            return secure
        } catch (e: Exception) { runCatching { plain.close() }; throw e }
    }

    /** True when [leaf] lists [address] as an IP subject alternative name. */
    fun names(leaf: X509Certificate, address: String): Boolean {
        val wanted = runCatching { InetAddress.getByName(address) }.getOrNull() ?: return false
        return leaf.subjectAlternativeNames.orEmpty().any { san ->
            san.size >= 2 && san[0] == 7 && runCatching { InetAddress.getByName(san[1] as String) == wanted }.getOrDefault(false)
        }
    }

    private fun call(peer: LinkPeer, message: JSONObject): JSONObject = connect(peer).use { socket ->
        val out = DataOutputStream(BufferedOutputStream(socket.outputStream))
        LinkWire.write(out, message.put("v", LinkWire.VERSION).put("token", peer.token))
        LinkWire.reply(DataInputStream(BufferedInputStream(socket.inputStream)))
    }

    /** What the hosting phone offers this phone ([incoming]) and what this phone has sent it ([outgoing]). */
    fun listing(peer: LinkPeer): LinkListing {
        val reply = call(peer, obj("op" to "list"))
        fun rows(key: String) = reply.optJSONArray(key)?.let { list -> (0 until list.length()).map { list.getJSONObject(it) } }.orEmpty()
        val files = rows("files").map {
            LinkEntry("file", it.getString("id"), it.getString("name"), it.optString("mime"), it.getLong("size"), it.optString("sha256"),
                if (it.optBoolean("allowed", true)) "ready" else "locked")
        }
        val offers = rows("offers").mapNotNull {
            val state = when (it.getString("status")) {
                "pending" -> "pending"
                "complete" -> "ready"
                "accepted", "transferring" -> "waiting"
                else -> return@mapNotNull null
            }
            LinkEntry("offer", it.getString("id"), it.getString("name"), it.optString("mime"), it.getLong("size"), it.optString("sha256"), state)
        }
        val sent = rows("sent").map { LinkSent(it.getString("id"), it.getString("name"), it.getLong("size"), it.getString("status"), it.optLong("offset")) }
        return LinkListing(offers + files, sent)
    }

    fun list(peer: LinkPeer): List<LinkEntry> = listing(peer).incoming

    /** Offers a file to the hosting phone. Its user accepts it in Hub → Files with the returned code. */
    fun offer(peer: LinkPeer, name: String, mime: String, size: Long): LinkOffer {
        val reply = call(peer, obj("op" to "offer", "name" to name, "mime" to mime, "size" to size))
        return LinkOffer(reply.getString("id"), reply.getString("code"), reply.optLong("ttlMs"))
    }

    /** Withdraws an offer this phone sent (or declines one sent to it); the other phone deletes what arrived. */
    fun decline(peer: LinkPeer, offer: String) { call(peer, obj("op" to "decline", "id" to offer)) }

    /**
     * Uploads an accepted offer of [size] bytes from [open], resuming at the byte count the other phone reports. The
     * file is hashed as it is read (the part the other phone already has is re-read once) and the other phone checks
     * that SHA-256 before marking the transfer complete. Returns the digest.
     */
    fun upload(peer: LinkPeer, offer: String, size: Long, open: () -> InputStream, opened: (Closeable) -> Unit = {},
        progress: (Long) -> Unit = {}): String {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(LinkWire.BUFFER)
        connect(peer, raw = opened).use { socket ->
            val out = DataOutputStream(BufferedOutputStream(socket.outputStream, LinkWire.BUFFER))
            val input = DataInputStream(BufferedInputStream(socket.inputStream))
            LinkWire.write(out, obj("op" to "put", "v" to LinkWire.VERSION, "token" to peer.token, "id" to offer))
            var sent = LinkWire.reply(input).getLong("offset")
            if (sent !in 0..size) throw HubError(409, "The other phone has more of this file than it should. Send it again.")
            open().use { source ->
                digest(source, hash, buffer, sent)
                progress(sent)
                while (sent < size) {
                    // A failure reading this phone's own file just stops; only a broken connection asks the other phone why.
                    val count = source.read(buffer, 0, minOf(buffer.size.toLong(), size - sent).toInt())
                    if (count < 0) throw HubError(409, "The file got shorter while it was being sent.")
                    try { out.write(buffer, 0, count) } catch (e: java.io.IOException) { throw reason(socket, input, e) } // blocks while the other phone's window is full
                    hash.update(buffer, 0, count)
                    sent += count
                    progress(sent)
                }
                val digest = hex(hash.digest())
                try { LinkWire.write(out, obj("sha256" to digest)) } catch (e: java.io.IOException) { throw reason(socket, input, e) }
                LinkWire.reply(input)
                return digest
            }
        }
    }

    /** After a failed write: the other phone may have said why it stopped (declined, out of space) before closing. */
    private fun reason(socket: SSLSocket, input: DataInputStream, error: java.io.IOException): Exception {
        runCatching { socket.soTimeout = 2_000 }
        return (runCatching { LinkWire.reply(input) }.exceptionOrNull() as? HubError) ?: error
    }

    fun accept(peer: LinkPeer, offer: String, code: String) { call(peer, obj("op" to "accept", "id" to offer, "code" to code)) }
    fun unlock(peer: LinkPeer, item: String, code: String) { call(peer, obj("op" to "unlock", "id" to item, "code" to code)) }

    /**
     * Downloads [entry] into [part], resuming from whatever [part] already holds. The whole file is hashed as it
     * arrives (the kept part is re-hashed first) and must match the sender's SHA-256, or the part is deleted.
     * [opened] receives the connection so another thread can close it to cancel; [progress] gets the byte count.
     */
    fun download(peer: LinkPeer, entry: LinkEntry, part: File, opened: (Closeable) -> Unit = {}, progress: (Long) -> Unit = {}) {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(LinkWire.BUFFER)
        var have = if (part.isFile && part.length() <= entry.size) part.length() else { part.delete(); 0L }
        if (have > 0) FileInputStream(part).use { input -> digest(input, hash, buffer, have) }
        connect(peer, raw = opened).use { socket ->
            val out = DataOutputStream(BufferedOutputStream(socket.outputStream))
            LinkWire.write(out, obj("op" to "get", "v" to LinkWire.VERSION, "token" to peer.token, "kind" to entry.kind, "id" to entry.id, "offset" to have))
            val input = DataInputStream(BufferedInputStream(socket.inputStream, LinkWire.BUFFER))
            val header = LinkWire.reply(input)
            val size = header.getLong("size")
            val expected = header.getString("sha256").lowercase(Locale.ROOT)
            if (size != entry.size || (entry.sha256.isNotBlank() && !expected.equals(entry.sha256, true)) || header.getLong("offset") != have)
                throw HubError(409, "The file changed on the sending phone. Refresh and try again.")
            progress(have)
            FileOutputStream(part, true).use { file ->
                while (have < size) {
                    val count = input.read(buffer, 0, minOf(buffer.size.toLong(), size - have).toInt())
                    if (count < 0) throw EOFException("The connection closed before the file finished.")
                    file.write(buffer, 0, count)
                    hash.update(buffer, 0, count)
                    have += count
                    progress(have)
                }
                file.fd.sync()
            }
            if (hex(hash.digest()) != expected) {
                part.delete()
                throw HubError(409, "Integrity check failed: the received file doesn't match. Try again.")
            }
        }
    }

    private fun digest(input: InputStream, hash: MessageDigest, buffer: ByteArray, length: Long) {
        var left = length
        while (left > 0) {
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
            if (count < 0) throw EOFException()
            hash.update(buffer, 0, count); left -= count
        }
    }
}

/** Transfer speed over the last few seconds and the time left, for "12.4 MB/s · 0:48 left". */
internal class LinkMeter(private val size: Long, private val windowMs: Long = 3_000) {
    private val samples = ArrayDeque<Pair<Long, Long>>()

    /** Records that [bytes] have arrived by [now]; returns bytes per second, or 0 until there is enough to tell. */
    fun add(now: Long, bytes: Long): Double {
        samples.addLast(now to bytes)
        while (samples.size > 2 && now - samples.first().first > windowMs) samples.removeFirst()
        val (start, from) = samples.first()
        val elapsed = now - start
        return if (elapsed < 250) 0.0 else (bytes - from) * 1000.0 / elapsed
    }

    fun eta(bytes: Long, rate: Double): Long = if (rate <= 0) -1 else ((size - bytes) / rate).toLong().coerceAtLeast(0)

    companion object {
        fun detail(rate: Double, eta: Long) = listOfNotNull(rate.takeIf { it > 0 }?.let(DownloadTracker::speedText),
            eta.takeIf { it >= 0 && rate > 0 }?.let { "${durationText(it)} left" }).joinToString(" · ")
    }
}
