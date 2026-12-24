package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import org.bouncycastle.crypto.agreement.ecjpake.ECJPAKECurves
import org.bouncycastle.crypto.agreement.ecjpake.ECJPAKEParticipant
import org.bouncycastle.crypto.agreement.ecjpake.ECJPAKERound1Payload
import org.bouncycastle.crypto.agreement.ecjpake.ECJPAKERound2Payload
import org.bouncycastle.crypto.agreement.ecjpake.ECSchnorrZKP
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.math.ec.ECPoint
import org.json.JSONObject
import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.X509Certificate
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 2.0.1 part 4 (the owner's PAKE request, N-320): a phone joins another phone's hub by proving it knows the hub's
 * pairing code, never sending it, and learns that the hub knows it too. So a typed address (or `qefto.local`) is as safe
 * as the QR code, and there's no fingerprint to compare by eye any more.
 *
 * EC J-PAKE (RFC 8236) on P-256 with SHA-256, from Bouncy Castle. Its key confirmation is QEFTO's own: an HMAC over the
 * agreed key that also covers the certificates the hub served on that TLS connection (its own and its authority's), so
 * a device in the middle with a certificate of its own can't finish a pairing even when it passes every message on.
 * Someone guessing gets one try per code: a failed attempt ends the code and the hub shows a new one (owner). The
 * session key comes back sealed with the agreed key (AES-GCM), so only the phone that ran the exchange can read it.
 *
 * Over HTTPS, `POST /api/pake` with a `step`: 1 (both send round 1), 2 (both send round 2; the hub adds its
 * confirmation), 3 (the phone's confirmation; the hub answers the sealed session key). Browsers keep typing the code.
 */
internal object HubPake {
    const val HUB = "qefto-hub"
    const val PHONE = "qefto-phone"
    /** How long a run may take between its steps before the hub forgets it. */
    const val RUN_MS = 60_000L
    /** Runs the hub keeps at once, from every phone together. */
    const val MAX_RUNS = 8

    private val random = SecureRandom()
    private val curve = ECJPAKECurves.NIST_P256
    private val CONFIRM = "Qefto pake v1 confirm".toByteArray()
    private val SEAL = "Qefto pake v1 seal".toByteArray()

    /** Codes may be typed loosely ("abcd 2345"); both sides use the same form. */
    fun normalize(code: String) = code.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }

    fun participant(id: String, code: String) =
        exactly(id, normalize(code))

    /** The same for a [secret] taken letter by letter, as a broadcast's password is ([CastPassword]). */
    fun exactly(id: String, secret: String) = ECJPAKEParticipant(id, secret.toCharArray(), curve, SHA256Digest(), random)

    fun sha256(certificate: Certificate): String = hex(MessageDigest.getInstance("SHA-256").digest(certificate.encoded))

    // Bouncy Castle has no public way to rebuild a received proof; its constructor is package-private (kept in
    // proguard-rules.pro).
    private val zkp by lazy {
        ECSchnorrZKP::class.java.getDeclaredConstructor(ECPoint::class.java, BigInteger::class.java).apply { isAccessible = true }
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    private fun bytes(text: String): ByteArray {
        require(text.length in 2..200 && text.length % 2 == 0 && text.all { it in '0'..'9' || it in 'a'..'f' }) { "Bad value." }
        return ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }
    private fun point(p: ECPoint) = hex(p.getEncoded(true))
    private fun point(json: JSONObject, key: String): ECPoint = curve.curve.decodePoint(bytes(json.getString(key)))
    private fun proof(p: ECSchnorrZKP) = JSONObject().put("v", point(p.v)).put("r", p.getr().toString(16))
    private fun proof(json: JSONObject): ECSchnorrZKP {
        val r = json.getString("r").also { require(it.length in 1..80) { "Bad value." } }
        return zkp.newInstance(point(json, "v"), BigInteger(r, 16))
    }

    fun round1(p: ECJPAKERound1Payload): JSONObject = JSONObject().put("id", p.participantId).put("gx1", point(p.gx1))
        .put("gx2", point(p.gx2)).put("zkp1", proof(p.knowledgeProofForX1)).put("zkp2", proof(p.knowledgeProofForX2))
    fun round1(j: JSONObject) = ECJPAKERound1Payload(j.getString("id").take(32), point(j, "gx1"), point(j, "gx2"),
        proof(j.getJSONObject("zkp1")), proof(j.getJSONObject("zkp2")))
    fun round2(p: ECJPAKERound2Payload): JSONObject = JSONObject().put("id", p.participantId).put("a", point(p.a)).put("zkp", proof(p.knowledgeProofForX2s))
    fun round2(j: JSONObject) = ECJPAKERound2Payload(j.getString("id").take(32), point(j, "a"), proof(j.getJSONObject("zkp")))

    /**
     * What both sides confirm besides the code: the SHA-256 of the hub's certificate and of the authority that signed it,
     * as served on the TLS connection (the hub reads its own side, the phone what it received).
     */
    fun binding(chain: Array<out Certificate>?): ByteArray {
        require(chain != null && chain.size >= 2) { msg("The other phone's connection couldn't be verified.") }
        val sha = { c: Certificate -> MessageDigest.getInstance("SHA-256").digest(c.encoded) }
        return sha(chain.first()) + sha(chain.last())
    }

    /** The served chain really is one certificate signed by its authority (the phone's check before trusting it). */
    fun signed(chain: Array<out Certificate>?): Boolean {
        val leaf = chain?.firstOrNull() as? X509Certificate ?: return false
        val ca = chain.last() as? X509Certificate ?: return false
        return chain.size >= 2 && runCatching { leaf.checkValidity(); leaf.verify(ca.publicKey); true }.getOrDefault(false)
    }

    private fun derive(keying: BigInteger, info: ByteArray) = ByteArray(32).also {
        HKDFBytesGenerator(SHA256Digest()).apply { init(HKDFParameters(keying.toByteArray(), null, info)) }.generateBytes(it, 0, it.size)
    }

    /** One side's confirmation: [role] is [HUB] or [PHONE]. */
    fun confirmation(keying: BigInteger, role: String, binding: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(derive(keying, CONFIRM), "HmacSHA256")) }
        mac.update(role.toByteArray()); mac.update(0)
        return Base64.getEncoder().encodeToString(mac.doFinal(binding))
    }

    fun confirms(keying: BigInteger, role: String, binding: ByteArray, mac: String): Boolean =
        MessageDigest.isEqual(confirmation(keying, role, binding).toByteArray(), mac.toByteArray())

    fun seal(keying: BigInteger, binding: ByteArray, plain: String): JSONObject {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(derive(keying, SEAL), "AES"), GCMParameterSpec(128, iv)); updateAAD(binding)
        }
        val b64 = Base64.getEncoder()
        return JSONObject().put("iv", b64.encodeToString(iv)).put("data", b64.encodeToString(cipher.doFinal(plain.toByteArray())))
    }

    fun open(keying: BigInteger, binding: ByteArray, sealed: JSONObject): String {
        val b64 = Base64.getDecoder()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(derive(keying, SEAL), "AES"), GCMParameterSpec(128, b64.decode(sealed.getString("iv"))))
            updateAAD(binding)
        }
        return String(cipher.doFinal(b64.decode(sealed.getString("data"))))
    }
}

/** What a [PakeDesk] proves and hands out: the hub's pairing codes ([HubAccess]) or a broadcast's password ([CastDoor], 2.1.1). */
internal interface PakeBook {
    /** The secret [client] is to prove; throws when it may not try now. */
    fun secret(client: String): String
    /** [client] didn't prove [secret]: counts it, and gives the answer. */
    fun failed(client: String, secret: String): HubError
    /** [client] did: what it gets, sealed for it. */
    fun passed(name: String, secret: String, client: String): String
    fun participant(secret: String): ECJPAKEParticipant = HubPake.participant(HubPake.HUB, secret)
}

/**
 * The hub's side of [HubPake]: the runs in progress, at most one per client (an address, or a broadcast's device) and
 * [HubPake.MAX_RUNS] in all. Rate limits, codes and sessions are the [book]'s, exactly as for a typed code.
 */
internal class PakeDesk(private val book: PakeBook, private val now: () -> Long) {
    private class Run(val id: String, val client: String, val name: String, val code: String, val participant: ECJPAKEParticipant,
        val until: Long, var keying: BigInteger? = null)
    private val runs = LinkedHashMap<String, Run>()

    /** What a step answers: the JSON and, after the last one, the new session's key for the cookie. */
    class Answer(val json: JSONObject, val session: String? = null)

    /** [binding] is [HubPake.binding] of the chain this TLS connection served. */
    fun step(data: JSONObject, client: String, binding: ByteArray): Answer = when (data.optInt("step")) {
        1 -> first(data, client)
        2 -> second(data, client, binding)
        3 -> third(data, client, binding)
        else -> throw HubError(400, "Unknown pairing step.")
    }

    private fun first(data: JSONObject, client: String): Answer {
        val label = data.optString("name").filter { !it.isISOControl() }.trim().take(48)
        insist(label.isNotBlank(), 400, msg("Enter a device name."))
        val code = book.secret(client)
        val participant = book.participant(code)
        // Bouncy Castle's order: our own round 1 first, then theirs checked.
        val mine = HubPake.round1(participant.createRound1PayloadToSend())
        try { participant.validateRound1PayloadReceived(HubPake.round1(data.getJSONObject("round1"))) }
        catch (e: Exception) { throw HubError(400, msg("The other phone's pairing message isn't valid.")) }
        val run = Run(id(), client, label, code, participant, now() + HubPake.RUN_MS)
        synchronized(this) {
            val time = now()
            runs.values.removeAll { it.until <= time || it.client == client }
            insist(runs.size < HubPake.MAX_RUNS, 429, msg("The hub is busy pairing. Try again in a minute."))
            runs[run.id] = run
        }
        return Answer(JSONObject().put("id", run.id).put("round1", mine))
    }

    private fun run(data: JSONObject, client: String): Run = synchronized(this) {
        val run = runs[data.optString("id")]?.takeIf { it.client == client && it.until > now() }
        insist(run != null, 403, msg("Pairing took too long. Connect again."))
        run!!
    }

    private fun second(data: JSONObject, client: String, binding: ByteArray): Answer {
        val run = run(data, client)
        synchronized(run) {
            insist(run.keying == null, 409, msg("Pairing step repeated. Connect again."))
            val mine = try {
                // Bouncy Castle's order again: our round 2 made before theirs is checked.
                HubPake.round2(run.participant.createRound2PayloadToSend())
                    .also { run.participant.validateRound2PayloadReceived(HubPake.round2(data.getJSONObject("round2"))) }
            } catch (e: Exception) { throw fail(run) }
            run.keying = run.participant.calculateKeyingMaterial()
            // No proof from the hub yet: the phone proves the code first (step 3), so a guess learns nothing until
            // it has been counted, and a wrong one ends the code (owner).
            return Answer(JSONObject().put("round2", mine))
        }
    }

    private fun third(data: JSONObject, client: String, binding: ByteArray): Answer {
        val run = run(data, client)
        synchronized(this) { runs.remove(run.id) }
        val keying = synchronized(run) { run.keying } ?: throw HubError(409, msg("Pairing steps out of order. Connect again."))
        if (!HubPake.confirms(keying, HubPake.PHONE, binding, data.optString("confirm"))) {
            throw fail(run)
        }
        val key = book.passed(run.name, run.code, client)
        return Answer(JSONObject().put("ok", true).put("confirm", HubPake.confirmation(keying, HubPake.HUB, binding))
            .put("session", HubPake.seal(keying, binding, key)), key)
    }

    private fun fail(run: Run): HubError {
        synchronized(this) { runs.remove(run.id) }
        return book.failed(run.client, run.code)
    }

    fun clear() = synchronized(this) { runs.clear() }
}
