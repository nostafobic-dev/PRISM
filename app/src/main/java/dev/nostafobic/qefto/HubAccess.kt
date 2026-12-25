package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

internal class HubError(val status: Int, message: String) : RuntimeException(message)
internal fun insist(ok: Boolean, status: Int, message: String) { if (!ok) throw HubError(status, message) }
internal fun obj(vararg entries: Pair<String, Any?>) = JSONObject().also { out -> entries.forEach { out.put(it.first, it.second) } }
internal fun array(items: Collection<*>) = JSONArray(items)
internal fun id() = UUID.randomUUID().toString()
internal fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

/**
 * A device in the room. [app]: a QEFTO phone that joined (beta59), which takes files itself; otherwise a browser.
 * [plain]: a browser that paired over plain HTTP (beta71, N-161), whose session works only from [address].
 */
internal data class HubPeer(val id: String, val name: String, val until: Long, val app: Boolean = false,
    val address: String = "", val plain: Boolean = false,
    /** 2.1.1 (N-410): it came by a VPN's address of this phone; the VPN encrypts what a [plain] browser sends. */
    val vpn: Boolean = false,
    /** 2.1.1 (N-399): when it last answered, once it has stopped answering; 0 while it's here. */
    val away: Long = 0) {
    val here get() = away == 0L
    /** Others on the network could read what goes between it and this phone. */
    val exposed get() = plain && !vpn
    fun json() = obj("id" to id, "name" to name, "host" to (id == "host"), "app" to (app || id == "host"))
}
/** A one-time code. [ttlMs] is relative so browsers never depend on the host's clock (F-02 §2.9). */
internal data class Ticket(val code: String, val until: Long, val ttlMs: Long) {
    fun remaining(now: Long) = (until - now).coerceAtLeast(0)
}

/**
 * What happened to a specific code, read from the server so the phone UI never guesses (F-02 §2.5). [Refused]: a phone's
 * pairing attempt with it failed (2.0.1 part 4), so the hub ended it and shows a new one.
 */
internal enum class CodeStatus { Active, Used, Expired, Cancelled, Replaced, Refused }

/** Why a code was rejected. Recorded per scope for host-side diagnostics; never includes the code itself. */
internal enum class CodeFailure { Wrong, Expired, Used }

internal object CodeLifetime {
    /** Broadcast viewers: short, single-use (decision D-2); 30 s since beta10 (owner: 15 s was too fast). */
    const val VIEWER = 30_000L
    /** Pairing and transfer offers keep two minutes. */
    const val STANDARD = 120_000L
    /** After an automatic rotation the previous code still works this long, so a viewer mid-typing is not cut off. */
    const val ROTATION_GRACE = 3_000L
}

internal class HubAccess(private val now: () -> Long = System::currentTimeMillis) {
    private val rng = SecureRandom()
    private val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val tickets = mutableMapOf<String, Ticket>()
    private val graced = mutableMapOf<String, Ticket>()
    private val ended = mutableMapOf<String, Pair<String, CodeStatus>>()
    private val failures = mutableMapOf<String, CodeFailure>()
    private val attempts = mutableMapOf<String, ArrayDeque<Long>>()
    /** Wrong codes from everyone in the last 10 minutes: a cap that holds even when visitors come through a tunnel or many addresses. */
    private val everyone = ArrayDeque<Long>()
    private val sessions = mutableMapOf<String, HubPeer>()
    private val wires = mutableMapOf<String, MutableSet<Closeable>>()
    /** When each device last asked the hub for something, and until when it counts as here ([saw]). */
    private val seen = mutableMapOf<String, Pair<Long, Long>>()
    val host = HubPeer("host", "Qefto phone", Long.MAX_VALUE)
    var removed: (String) -> Unit = {}
    /** Before [removed], with the connection the device said goodbye on; null when it didn't leave by itself. */
    var cut: (String, Closeable?) -> Unit = { _, _ -> }
    /** 2.1.1 (N-411): a device paired; asked on its own connection's thread, before it has its answer. */
    var joined: (HubPeer) -> Unit = {}
    /** 2.0.1 part 4: phones pair by EC J-PAKE ([HubPake]); the runs in progress. */
    val pake = PakeDesk(object : PakeBook {
        override fun secret(client: String) = pairingSecret(client)
        override fun failed(client: String, secret: String) = HubError(403, msg("The code is incorrect or has expired.")).also { failedPairing(client, secret) }
        override fun passed(name: String, secret: String, client: String) = pair(name, secret, client, app = true)
    }, now)
    /** When a PRISM phone (too old for [HubPake]) last tried to pair (owner: "Update PRISM on the other phone"); 0 if never. */
    @Volatile var oldPhoneAt = 0L

    private fun token(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(rng::nextBytes))

    /**
     * Issues a new code for [scope], replacing any previous one. With [graceMs] > 0 the replaced code
     * keeps working for that long (automatic rotation); otherwise it stops at once (explicit "New code").
     */
    @Synchronized fun issue(scope: String, ttlMs: Long = CodeLifetime.STANDARD, graceMs: Long = 0): Ticket {
        val time = now()
        prune(time)
        var code: String
        do { code = CharArray(8) { alphabet[rng.nextInt(alphabet.length)] }.concatToString() }
        while (code.none(Char::isDigit) || code.none(Char::isLetter) || tickets.values.any { it.code == code })
        tickets[scope]?.takeIf { it.until > time }?.let { previous ->
            ended[scope] = previous.code to CodeStatus.Replaced
            if (graceMs > 0) graced[scope] = previous.copy(until = minOf(previous.until, time + graceMs))
            else graced.remove(scope)
        }
        return Ticket(code, time + ttlMs, ttlMs).also { tickets[scope] = it }
    }

    /** The live code for [scope], if any. */
    @Synchronized fun peek(scope: String) = tickets[scope]?.takeIf { it.until > now() }

    @Synchronized fun status(scope: String, code: String): CodeStatus {
        val current = tickets[scope]
        if (current?.code == code) return if (current.until > now()) CodeStatus.Active else CodeStatus.Expired
        return ended[scope]?.takeIf { it.first == code }?.second ?: CodeStatus.Expired
    }

    @Synchronized fun cancel(scope: String) {
        tickets.remove(scope)?.let { ended[scope] = it.code to CodeStatus.Cancelled }
        graced.remove(scope)
    }

    @Synchronized fun lastFailure(scope: String): CodeFailure? = failures[scope]

    /** This client's failed attempts in the last minute; throws 429 once it has used up its six. */
    private fun tries(client: String, time: Long): ArrayDeque<Long> {
        attempts.entries.removeAll { (_, hits) -> (hits.lastOrNull() ?: 0) <= time - 60_000 }
        val tries = attempts.getOrPut(client) { ArrayDeque() }
        while (tries.firstOrNull()?.let { it <= time - 60_000 } == true) tries.removeFirst()
        insist(tries.size < 6 && attempts.size <= 2048, 429, msg("Too many attempts. Try again in a minute."))
        while (everyone.firstOrNull()?.let { it <= time - 600_000 } == true) everyone.removeFirst()
        insist(everyone.size < GLOBAL_FAILURES, 429, msg("Too many wrong codes. Pairing is paused for a few minutes."))
        return tries
    }

    @Synchronized fun consume(scope: String, code: String, client: String) {
        val time = now()
        val tries = tries(client, time)
        val current = tickets[scope]
        val previous = graced[scope]?.takeIf { it.until > time }
        val match = listOfNotNull(current, previous).firstOrNull { same(it.code, code) }
        if (match == null || match.until <= time) {
            tries.add(time)
            everyone.addLast(time)
            failures[scope] = when {
                match != null -> CodeFailure.Expired
                ended[scope]?.let { same(it.first, code) && it.second == CodeStatus.Used } == true -> CodeFailure.Used
                graced[scope]?.let { same(it.code, code) } == true -> CodeFailure.Expired
                else -> CodeFailure.Wrong
            }
            throw HubError(403, msg("The code is incorrect or has expired."))
        }
        if (match === current) tickets.remove(scope) else graced.remove(scope)
        ended[scope] = match.code to CodeStatus.Used
        failures.remove(scope)
        attempts.remove(client)
    }

    private fun same(a: String, b: String) =
        a.length == b.length && MessageDigest.isEqual(a.toByteArray(Charsets.US_ASCII), b.toByteArray(Charsets.US_ASCII))

    /** Drops codes that ended long ago; keeps recent ones so status and diagnostics stay accurate. */
    private fun prune(time: Long) {
        tickets.entries.removeAll { it.value.until <= time - 600_000 }
        graced.entries.removeAll { it.value.until <= time }
    }

    /**
     * The live pairing code, for a phone's J-PAKE run ([PakeDesk]), which proves both phones know it without sending it.
     * Nothing is consumed: a run that succeeds then calls [pair] with the same code; one that fails calls [failedPairing].
     * Rate limits are the same as typing a code.
     */
    @Synchronized fun pairingSecret(client: String): String {
        val time = now()
        tries(client, time)
        val live = listOfNotNull(tickets["pair"], graced["pair"]?.takeIf { it.until > time }).filter { it.until > time }
        insist(live.isNotEmpty(), 403, msg("The code is incorrect or has expired."))
        return live.first().code
    }

    /**
     * A phone's J-PAKE run failed: a wrong code (or someone in the middle). It counts like a typed wrong code, and the
     * owner's rule (2.0.1): the hub shows a new code, so each code gets one try. [code] is the one the run proved against.
     */
    @Synchronized fun failedPairing(client: String, code: String) {
        val time = now()
        runCatching { tries(client, time) }.getOrNull()?.add(time)
        everyone.addLast(time)
        failures["pair"] = CodeFailure.Wrong
        if (tickets["pair"]?.code == code) { tickets.remove("pair"); ended["pair"] = code to CodeStatus.Refused }
        if (graced["pair"]?.code == code) graced.remove("pair")
    }

    fun pair(name: String, code: String, address: String, app: Boolean = false, plain: Boolean = false, vpn: Boolean = false): String {
        val key = token()
        val peer = synchronized(this) {
            val label = name.filter { !it.isISOControl() }.trim().take(48)
            insist(label.isNotBlank(), 400, msg("Enter a device name."))
            insist(peers().size <= 32, 409, msg("Disconnect a device before pairing another."))
            consume("pair", code, address)
            HubPeer(id(), label, now() + 4 * 3_600_000L, app, address, plain, vpn).also { sessions[key] = it; saw(it.id) }
        }
        joined(peer)
        return key
    }

    /**
     * 2.1.1 (N-404): a device another hub vouched for ([CastTicket]), under the id it has there: a broadcasting phone's
     * viewers. A new ticket takes the place of the device's last session of the same kind.
     */
    @Synchronized fun admit(guest: CastGuest, address: String, plain: Boolean, vpn: Boolean = false): String {
        insist(guest.id.isNotBlank() && guest.name.isNotBlank(), 400, msg("Enter a device name."))
        sessions.entries.removeAll { it.value.id == guest.id && it.value.plain == plain || it.value.until <= now() }
        insist(sessions.size < 128, 429, msg("Too many devices. Try again later."))
        // The hub's own phone is "host" there; here that name is this phone's.
        val id = if (guest.id == "host") HUB_PHONE else guest.id
        return token().also { key -> sessions[key] = HubPeer(id, guest.name.take(48), now() + 4 * 3_600_000L, guest.app, address, plain, vpn).also { saw(it.id) } }
    }

    /** 2.1.1 (N-406): a session for the hub's own phone at its own server, where it watches the browsers' broadcasts. */
    @Synchronized fun own(): String {
        sessions.entries.removeAll { it.value.id == host.id }
        return token().also { sessions[it] = host }
    }

    /**
     * The device a session key belongs to. A session works only on the kind of connection it paired on ([plain] HTTP or
     * encrypted), and a plain one only from the same [address]: its cookie travels in the clear, so a copy of it is
     * useless from another device (N-161).
     */
    @Synchronized fun session(key: String, address: String? = null, plain: Boolean = false): HubPeer {
        val peer = sessions[key] ?: throw HubError(401, msg("Pair this device to continue."))
        insist(peer.until > now(), 401, msg("Session expired. Pair this device again."))
        insist(peer.plain == plain && (!plain || peer.address == address), 401, msg("Pair this device to continue."))
        saw(peer.id)
        return peer
    }

    /**
     * Device [peerId] just asked for something. 2.1.1 (owner: "it doesn't check if a device got disconnected; once
     * connected, shows live forever", N-399): phones and open pages ask every second or two, so one that's quiet for
     * [HERE_MS] is gone: closed, off the Wi-Fi or asleep. A page in a hidden tab ([hidden]) may ask only once a minute.
     */
    @Synchronized fun saw(peerId: String, hidden: Boolean = false) {
        if (peerId != "host") now().let { seen[peerId] = it to it + if (hidden) HIDDEN_MS else HERE_MS }
    }
    /** Its page is closing: it's away at once, and back with its next question (a reload). */
    @Synchronized fun closing(peerId: String) { seen[peerId]?.let { seen[peerId] = it.first to now() } }
    private fun HubPeer.present(): HubPeer {
        val (last, until) = seen[id] ?: return this
        return if (id == "host" || until > now()) this else copy(away = last)
    }
    @Synchronized fun live(peerId: String) = peerId == "host" || sessions.values.any { it.id == peerId && it.until > now() }
    /** Every device with a session, here or away. */
    @Synchronized fun peers() = (listOf(host) + sessions.values.filter { it.id != "host" && it.until > now() }.map { it.present() })
    /** The devices that answer now: the ones to send to, and to count. */
    fun here() = peers().filter { it.here }
    @Synchronized fun tie(peerId: String, connection: Closeable) {
        insist(live(peerId), 401, msg("Session ended."))
        wires.getOrPut(peerId) { mutableSetOf() }.add(connection)
    }
    @Synchronized fun untie(peerId: String, connection: Closeable) { wires[peerId]?.remove(connection) }
    fun expire() {
        val expired = synchronized(this) { sessions.values.filter { it.until <= now() }.map { it.id } }
        expired.forEach(::revoke)
    }
    /** 2.1.1 (N-410): ends the sessions of the browsers that came over http://, where others on the network could read along. */
    fun letGoExposed() = peers().filter { it.exposed }.forEach { revoke(it.id) }
    /** Ends [peerId]'s session and cuts what it has open, but not [over]: the connection it said goodbye on, kept for the answer. */
    fun revoke(peerId: String, over: Closeable? = null) {
        if (peerId == "host") return
        val connections = synchronized(this) {
            sessions.entries.removeAll { it.value.id == peerId }
            seen.remove(peerId)
            wires.remove(peerId)?.toList().orEmpty()
        }
        connections.forEach { if (it !== over) runCatching { it.close() } }
        cut(peerId, over)
        removed(peerId)
    }
    @Synchronized fun close() {
        sessions.clear(); seen.clear(); tickets.clear(); graced.clear(); ended.clear(); failures.clear(); attempts.clear(); everyone.clear(); pake.clear()
        wires.values.flatten().forEach { runCatching { it.close() } }; wires.clear()
    }

    companion object {
        const val HERE_MS = 12_000L
        /** The hub's phone, as a viewer of another phone's broadcast (N-404). */
        const val HUB_PHONE = "the-hub"
        /** Browsers let a hidden tab ask only once a minute. */
        const val HIDDEN_MS = 75_000L
    }
}

internal data class Span(val start: Long, val length: Long)
internal fun rangeOf(header: String?, bytes: Long): Span {
    if (header == null) return Span(0, bytes)
    val parts = Regex("""bytes=(\d*)-(\d*)""").matchEntire(header.trim())?.groupValues
        ?: throw HubError(416, "Unsupported byte range.")
    val first = parts[1]; val last = parts[2]
    val start: Long
    val end: Long
    if (first.isEmpty()) {
        val suffix = last.toLongOrNull() ?: throw HubError(416, "Invalid byte range.")
        start = (bytes - suffix).coerceAtLeast(0); end = bytes - 1
    } else {
        start = first.toLongOrNull() ?: throw HubError(416, "Invalid byte range.")
        end = if (last.isEmpty()) bytes - 1 else (last.toLongOrNull() ?: throw HubError(416, "Invalid byte range.")).coerceAtMost(bytes - 1)
    }
    insist(start in 0 until bytes && end >= start, 416, "Byte range is outside the file.")
    return Span(start, end - start + 1)
}

/** Wrong codes allowed from all clients together per 10 minutes (N-35). */
internal const val GLOBAL_FAILURES = 30
