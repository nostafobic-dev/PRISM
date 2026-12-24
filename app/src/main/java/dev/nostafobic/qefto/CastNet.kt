package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.X509EncodedKeySpec
import java.text.Normalizer
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/*
 * 2.1.1 part 2 (N-404; the owner's point 4, "Build it"): every phone on a hub can broadcast, with a password if it wants.
 * What the phones and the hub agree on, without anything of Android's, so tests run it over real TLS:
 *
 *  - The phone that broadcasts runs a small server of its own ([CastServer], CastServer.kt) and tells the hub about it
 *    over the connection it already has. The hub keeps the list ([CastDesk]) and shows it to every device.
 *  - Its certificate is signed by the hub (the owner's choice: "Hub vouches for it"), for the address the hub sees it at
 *    and nothing else, so a browser that trusts the hub opens it without a warning. A Qefto phone also holds it to that
 *    very certificate ([WatchTrust.only]).
 *  - Who wants to watch asks the hub for a ticket ([CastTicket]): who they are, good for a minute, once, signed with a key
 *    only the broadcaster and the hub have. The hub can make tickets, so a ticket alone opens no broadcast with a password.
 *  - The password never goes to the hub. A Qefto phone proves it with pairing's EC J-PAKE ([HubPake]), bound to the
 *    certificate it sees, so a hub that put itself in between is found out; what it gets for it ([CastDoor]'s pass) comes
 *    sealed. A browser can only send it, over https unnoticed by others, over http readable (the page says so).
 */

/** A broadcast's password as both sides compare it: letters composed the same way, no spaces round it. */
internal object CastPassword {
    const val MAX = 64
    fun clean(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC).filter { !it.isISOControl() }.trim().take(MAX)
}

/**
 * The door of a broadcast with a [password]: who proved it gets a pass, good until the broadcast ends, for that device
 * only. [TRIES] wrong ones and a device waits a minute; [EVERYONE] from all devices together in ten minutes and everyone
 * does, since the hub could make up devices.
 */
internal class CastDoor(password: String, private val now: () -> Long) : PakeBook {
    private val password = CastPassword.clean(password)
    private val passes = HashMap<String, String>()
    private val wrong = HashMap<String, ArrayDeque<Long>>()
    private val everyone = ArrayDeque<Long>()
    /** The runs in progress; a run's client is the device's id. */
    val pake = PakeDesk(this, now)

    @Synchronized fun opens(pass: String, peerId: String) = pass.isNotEmpty() && passes[pass] == peerId

    /** A browser typed [text]: its pass, or why not. */
    @Synchronized fun type(peerId: String, text: String): String {
        secret(peerId)
        if (!MessageDigest.isEqual(CastPassword.clean(text).toByteArray(), password.toByteArray())) throw failed(peerId, password)
        return passed("", password, peerId)
    }

    @Synchronized override fun secret(client: String): String {
        val time = now()
        while (everyone.firstOrNull()?.let { it <= time - 600_000 } == true) everyone.removeFirst()
        insist(everyone.size < EVERYONE, 429, msg("Too many wrong passwords. Try again in a few minutes."))
        wrong[client]?.let { if (it.size >= TRIES) { insist(it.last() <= time - WAIT_MS, 429, msg("Too many tries. Wait a minute, then try again.")); wrong.remove(client) } }
        return password
    }

    @Synchronized override fun failed(client: String, secret: String): HubError {
        val tries = wrong.getOrPut(client) { ArrayDeque() }
        tries += now(); everyone += now()
        // Below none left: a proof that was already going when the last try was used up.
        return when (val left = (TRIES - tries.size).coerceAtLeast(0)) {
            0 -> HubError(429, msg("Too many tries. Wait a minute, then try again."))
            1 -> HubError(LOCKED, msg("That's not the password. 1 try left."))
            else -> HubError(LOCKED, msg("That's not the password. {} tries left.", left))
        }
    }

    @Synchronized override fun passed(name: String, secret: String, client: String): String {
        wrong.remove(client)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(rng::nextBytes)).also { passes[it] = client }
    }

    override fun participant(secret: String) = HubPake.exactly(HubPake.HUB, secret)

    companion object {
        /** The answer's status while the password is missing or wrong (412), apart from being removed (403) or gone (401). */
        const val LOCKED = 412
        const val TRIES = 5
        const val WAIT_MS = 60_000L
        const val EVERYONE = 40
        private val rng = SecureRandom()
    }
}

/** Who a ticket is for. */
internal data class CastGuest(val id: String, val name: String, val app: Boolean)

/**
 * A ticket to one broadcast: signed by the hub with the key that broadcast's phone gave it, for one device, once, for a
 * minute. It says who's coming; it isn't secret for longer than that and opens nothing by itself but the way to the door.
 */
internal object CastTicket {
    const val LIFE_MS = 60_000L
    private val rng = SecureRandom()
    private val url = Base64.getUrlEncoder().withoutPadding()
    private fun mac(key: ByteArray, body: String) = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
        .doFinal(("Qefto cast ticket v1\n$body").toByteArray())

    fun mint(key: ByteArray, cast: String, guest: CastGuest, now: Long): String {
        val body = url.encodeToString(obj("c" to cast, "i" to guest.id, "n" to guest.name, "a" to guest.app, "u" to now + LIFE_MS,
            "r" to url.encodeToString(ByteArray(12).also(rng::nextBytes))).toString().toByteArray())
        return body + "." + url.encodeToString(mac(key, body))
    }

    /** What [ticket] says, once its signature holds and it's for [cast] and not over by the hub's clock; null otherwise. */
    fun read(key: ByteArray, cast: String, ticket: String, now: Long): Pair<CastGuest, String>? = runCatching {
        if (ticket.length > 1_000) return null
        val (body, sign) = ticket.split('.').also { if (it.size != 2) return null }
        if (!MessageDigest.isEqual(mac(key, body), Base64.getUrlDecoder().decode(sign))) return null
        val data = JSONObject(String(Base64.getUrlDecoder().decode(body)))
        if (data.getString("c") != cast || data.getLong("u") !in now - CLOCKS_MS..now + LIFE_MS + CLOCKS_MS) return null
        CastGuest(data.getString("i"), data.getString("n"), data.optBoolean("a")) to data.getString("r")
    }.getOrNull()

    /** How exactly a broadcaster knows the hub's clock ([CastDesk.put] tells it). A ticket is good only once either way. */
    const val CLOCKS_MS = 30_000L
}

/**
 * The hub's side: the broadcasts on its devices, their certificates and the tickets to them. [sign] signs a certificate
 * for a phone's key and one address, with the hub's authority after it; null while the hub has none.
 */
internal class CastDesk(private val access: HubAccess, private val now: () -> Long = System::currentTimeMillis,
    private val sign: () -> ((PublicKey, String) -> List<X509Certificate>)?) {
    class Entry(val peer: HubPeer, val id: String, val title: String, val files: Int, val screen: Boolean, val party: Boolean, val locked: Boolean,
        val watching: Int, val address: String, val leaf: String, internal val key: ByteArray, val picture: ByteArray?) {
        fun json() = obj("id" to id, "by" to peer.id, "byName" to peer.name, "title" to title, "files" to files, "screen" to screen, "party" to party,
            "locked" to locked, "watching" to watching, "address" to address, "leaf" to leaf, "picture" to (picture != null))
    }

    private val casts = LinkedHashMap<String, Entry>()
    /** The certificate each device has now: its SHA-256 and the address it's for. */
    private val leaves = HashMap<String, Pair<String, String>>()

    /** Signs a certificate for the public key in [data], for the [address] the request came from. */
    fun certify(peer: HubPeer, data: JSONObject, address: String): JSONObject {
        insist(peer.app, 403, msg("Only a phone with Qefto can do this."))
        val key = runCatching { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(data.getString("key")))) }.getOrNull()
            ?: throw HubError(400, "Bad key.")
        val chain = (sign() ?: throw HubError(503, msg("The hub isn't ready yet. Try again in a moment.")))(key, address)
        synchronized(this) { leaves[peer.id] = HubPake.sha256(chain.first()) to address }
        return obj("address" to address, "chain" to array(chain.map { Base64.getEncoder().encodeToString(it.encoded) }))
    }

    /** Puts [peer]'s broadcast on the list, or changes what's told about it. */
    @Synchronized fun put(peer: HubPeer, data: JSONObject, address: String): JSONObject {
        val (leaf, at) = leaves[peer.id] ?: throw HubError(409, CERTIFY)
        // It moved to another network: its certificate names the old address.
        insist(at == address, 409, CERTIFY)
        val id = data.getString("id"); val port = data.getInt("port")
        insist(ID.matches(id) && port in 1..65535, 400, "Bad broadcast.")
        val key = Base64.getDecoder().decode(data.getString("ticket"))
        insist(key.size == 32, 400, "Bad key.")
        val before = casts[peer.id]?.takeIf { it.id == id }
        val picture = data.optString("picture").takeIf { it.isNotEmpty() && it.length <= PICTURE * 4 / 3 + 4 }
            ?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }?.takeIf { it.size > 3 && it[0] == 0xFF.toByte() && it[1] == 0xD8.toByte() } ?: before?.picture
        val locked = data.optBoolean("locked")
        casts[peer.id] = Entry(peer, id, data.optString("title").filter { !it.isISOControl() }.trim().take(80), data.optInt("files").coerceIn(0, BroadcastHub.MAX_ITEMS),
            data.optBoolean("screen"), data.optBoolean("party"), locked, data.optInt("watching").coerceIn(0, BroadcastHub.MAX_VIEWERS), "$address:$port", leaf, key,
            // With a password nothing of what's in it shows before.
            picture.takeIf { !locked })
        return obj("ok" to true, "now" to now())
    }

    @Synchronized fun end(peerId: String) { casts.remove(peerId) }
    /** The hub let this device go. */
    @Synchronized fun gone(peerId: String) { casts.remove(peerId); leaves.remove(peerId) }
    @Synchronized fun clear() { casts.clear(); leaves.clear() }

    /** The broadcasts of the devices that answer now: one that went away comes back by itself (N-399). */
    fun list(): List<Entry> { val here = access.here().map { it.id }.toSet(); return synchronized(this) { casts.values.filter { it.peer.id in here } } }
    fun has(peerId: String) = synchronized(this) { peerId in casts }

    /** A ticket for [viewer] to broadcast [id], and where it is. */
    fun ticket(viewer: HubPeer, id: String): JSONObject {
        val cast = list().firstOrNull { it.id == id } ?: throw HubError(404, msg("This broadcast has ended."))
        return obj("address" to cast.address, "leaf" to cast.leaf, "ticket" to CastTicket.mint(cast.key, id, CastGuest(viewer.id, viewer.name, viewer.app || viewer.id == "host"), now()))
    }

    companion object {
        const val CERTIFY = "Ask for a certificate first."
        /** The largest picture of a broadcast the hub keeps. */
        const val PICTURE = 48 * 1024
        val ID = Regex("[A-Za-z0-9_-]{8,40}")
    }
}
