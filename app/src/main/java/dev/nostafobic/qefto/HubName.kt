package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.security.SecureRandom

/**
 * 2.0.1 part 4 (owner's item 18, N-320): the hub's name on the local network, so a browser or a phone can open
 * `qefto.local:31125` instead of the phone's address. Android has no public way to announce a host name (NsdManager
 * announces services under a name the system picks), so the hub answers multicast DNS itself ([NameResponder]), and
 * a joining QEFTO phone asks for the name itself ([resolve]), which works on every Android version; then it asks the
 * phone's own resolver (Android 12 and later resolve `.local` names). Where neither answers (a router that blocks
 * multicast), the hub's address shown under the name always works.
 */
internal object HubName {
    const val BASE = "qefto"
    const val NAME = "$BASE.local"

    /** The names the hub tries in turn: a second hub on the same network becomes `qefto-2.local`, and so on. */
    val candidates: List<String> = listOf(NAME) + (2..9).map { "$BASE-$it.local" }

    fun isLocal(host: String) = host.endsWith(".local", ignoreCase = true) && !ipLiteral(host)

    /** [link] with a `.local` name replaced by the address behind it, so QEFTO then connects to the address itself. */
    suspend fun reach(link: PhoneLink): PhoneLink = withContext(Dispatchers.IO) {
        val host = link.hostPort.substringBeforeLast(':')
        if (!isLocal(host)) return@withContext link
        val address = resolve(host) ?: throw java.io.IOException(
            msg("Couldn't find {} on this network. Some routers block names like it: type the address shown under it on the other phone.", host))
        link.copy(base = "https://$address:${link.hostPort.substringAfterLast(':')}")
    }

    /** The IPv4 address behind [name]: QEFTO's own question first, then the phone's resolver. */
    fun resolve(name: String, waitMs: Int = 1500): String? =
        runCatching { ask(name, waitMs) }.getOrNull()
            ?: runCatching { InetAddress.getAllByName(name).firstOrNull { it is Inet4Address }?.hostAddress }.getOrNull()

    /**
     * Asks every local network for [name] (a "one-shot" multicast DNS question from an ordinary port, RFC 6762 §5.1); the
     * hub answers straight back to that port, so no multicast lock is needed to hear it.
     */
    internal fun ask(name: String, waitMs: Int, port: Int = Mdns.PORT, to: InetAddress = Mdns.GROUP): String? {
        val id = SecureRandom().nextInt(0x10000)
        val question = Mdns.query(id, name, Mdns.A, unicast = true)
        MulticastSocket(0).use { socket ->
            socket.timeToLive = 255
            val outs = if (to.isMulticastAddress) lanInterfaces().ifEmpty { listOf(null) } else listOf(null)
            for (nif in outs) runCatching {
                if (nif != null) socket.networkInterface = nif
                socket.send(DatagramPacket(question, question.size, to, port))
            }
            val deadline = System.currentTimeMillis() + waitMs
            val buffer = ByteArray(1500)
            while (true) {
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) return null
                socket.soTimeout = left.toInt()
                val packet = DatagramPacket(buffer, buffer.size)
                try { socket.receive(packet) } catch (_: SocketTimeoutException) { return null }
                val message = Mdns.parse(packet.data, packet.length) ?: continue
                if (!message.response) continue
                (message.answers + message.additional).firstOrNull { it.type == Mdns.A && it.name.equals(name, true) && it.data.size == 4 }
                    ?.let { return InetAddress.getByAddress(it.data).hostAddress }
            }
        }
    }

    /** Up interfaces the hub would listen on (Wi-Fi, hotspot, Ethernet…) that can carry multicast. */
    internal fun lanInterfaces(): List<NetworkInterface> = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter {
            hubInterface(it.name, it.isUp, it.isLoopback, it.isPointToPoint) && it.supportsMulticast() &&
                it.inetAddresses.toList().any(::hubAddress)
        }
    }.getOrDefault(emptyList())
}

/** Multicast DNS messages (RFC 1035 and 6762), as much as the hub's name needs: A questions and answers, and NSEC. */
internal object Mdns {
    const val PORT = 5353
    val GROUP: InetAddress by lazy { InetAddress.getByName("224.0.0.251") }
    const val A = 1
    const val AAAA = 28
    const val NSEC = 47
    const val ANY = 255
    /** Seconds other devices may keep the answer (RFC 6762 §10: two minutes for a host's address). */
    const val TTL = 120
    /** "Legacy" one-shot questions get no more than ten seconds (§6.7). */
    const val LEGACY_TTL = 10

    data class Question(val name: String, val type: Int, val unicast: Boolean)
    data class Record(val name: String, val type: Int, val ttl: Int, val data: ByteArray)
    data class Message(val id: Int, val response: Boolean, val questions: List<Question>, val answers: List<Record>,
        val additional: List<Record> = emptyList())

    fun query(id: Int, name: String, type: Int, unicast: Boolean): ByteArray = ByteArrayOutputStream().apply {
        short(id); short(0); short(1); short(0); short(0); short(0)
        writeName(name); short(type); short(if (unicast) 0x8001 else 0x0001)
    }.toByteArray()

    /**
     * An answer for [name] with [addresses]: A records in the answer section when A (or any) was asked, and an NSEC
     * record saying there's nothing else (no IPv6), so devices stop waiting for it (§6.1). [echo]: a one-shot question
     * to repeat, with its [id] (§6.7).
     */
    fun answer(name: String, addresses: List<Inet4Address>, ttl: Int, inAnswer: Boolean = true, id: Int = 0, echo: Question? = null): ByteArray =
        ByteArrayOutputStream().apply {
            val records = addresses.size
            short(id); short(0x8400); short(if (echo != null) 1 else 0)
            short(if (inAnswer) records else 0); short(0); short(1 + if (inAnswer) 0 else records)
            echo?.let { writeName(it.name); short(it.type); short(1) }
            // Our name is ours alone: the cache-flush bit (0x8000) tells caches to drop older addresses for it, except in
            // one-shot answers (§10.2).
            val klass = if (echo != null) 1 else 0x8001
            repeat(records) { i ->
                writeName(name); short(A); short(klass); int(ttl); short(4); write(addresses[i].address)
            }
            writeName(name); short(NSEC); short(klass); int(ttl)
            val nsec = ByteArrayOutputStream().apply { writeName(name); write(0); write(1); write(0x40) }.toByteArray()
            short(nsec.size); write(nsec)
        }.toByteArray()

    fun parse(bytes: ByteArray, length: Int): Message? = runCatching {
        val reader = Reader(bytes, length)
        val id = reader.short()
        val flags = reader.short()
        val counts = IntArray(4) { reader.short() }
        require(counts.sum() <= 64)
        val questions = List(counts[0]) {
            val name = reader.name(); val type = reader.short(); val klass = reader.short()
            Question(name, type, klass and 0x8000 != 0)
        }
        fun record(): Record {
            val name = reader.name(); val type = reader.short(); reader.short(); val ttl = reader.int(); val size = reader.short()
            return Record(name, type, ttl, reader.bytes(size))
        }
        val answers = List(counts[1]) { record() }
        repeat(counts[2]) { record() }
        val additional = List(counts[3]) { record() }
        Message(id, flags and 0x8000 != 0, questions, answers, additional)
    }.getOrNull()

    private fun ByteArrayOutputStream.short(value: Int) { write(value shr 8 and 0xFF); write(value and 0xFF) }
    private fun ByteArrayOutputStream.int(value: Int) { short(value ushr 16); short(value and 0xFFFF) }
    private fun ByteArrayOutputStream.writeName(name: String) {
        name.trimEnd('.').split('.').forEach { label ->
            val bytes = label.toByteArray(Charsets.UTF_8)
            require(bytes.size in 1..63)
            write(bytes.size); write(bytes)
        }
        write(0)
    }

    private class Reader(val data: ByteArray, val length: Int) {
        var at = 0
        fun byte(): Int { require(at < length); return data[at++].toInt() and 0xFF }
        fun short() = (byte() shl 8) or byte()
        fun int() = (short() shl 16) or short()
        fun bytes(n: Int): ByteArray { require(n >= 0 && at + n <= length); return data.copyOfRange(at, at + n).also { at += n } }
        /** A name, following compression pointers (at most 16, so a loop can't trap it). */
        fun name(): String {
            val labels = mutableListOf<String>()
            var position = at
            var jumped = false
            var jumps = 0
            while (true) {
                require(position < length)
                val size = data[position].toInt() and 0xFF
                when {
                    size == 0 -> { if (!jumped) at = position + 1; break }
                    size and 0xC0 == 0xC0 -> {
                        require(position + 1 < length && ++jumps <= 16)
                        val target = ((size and 0x3F) shl 8) or (data[position + 1].toInt() and 0xFF)
                        if (!jumped) at = position + 2
                        jumped = true
                        position = target
                    }
                    else -> {
                        require(size <= 63 && position + 1 + size <= length && labels.size < 32)
                        labels += String(data, position + 1, size, Charsets.UTF_8)
                        position += 1 + size
                    }
                }
            }
            return labels.joinToString(".")
        }
    }
}

/** One of the hub's addresses and the network it's on, to answer each device with the address it can reach. */
internal data class HubLan(val address: Inet4Address, val prefix: Int, val nif: NetworkInterface?) {
    fun contains(other: InetAddress): Boolean {
        if (other !is Inet4Address) return false
        val mask = if (prefix <= 0) 0 else -1 shl (32 - prefix.coerceAtMost(32))
        return (bits(address) and mask) == (bits(other) and mask)
    }
    private fun bits(a: Inet4Address) = a.address.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
}

/** What the responder should send for one packet: [to] a device directly, or multicast on [lan]'s network. */
internal class MdnsReply(val bytes: ByteArray, val to: InetSocketAddress?, val lan: HubLan?)

/**
 * The hub's side of [HubName]: answers questions for its name with the address on the asking device's network. It first
 * makes sure nobody else on the network has the name (three questions a quarter second apart, §8.1), taking the next of
 * [HubName.candidates] if someone does; announces it; and says goodbye when the hub stops (§10.1).
 *
 * It holds a Wi-Fi multicast lock while it runs (CHANGE_WIFI_MULTICAST_STATE, owner, 2026-12-18): without one, many
 * phones' Wi-Fi drops the questions, above all with the screen off.
 */
internal class NameResponder(private val context: Context?, private val port: Int = Mdns.PORT,
    private val lans: () -> List<HubLan> = ::hubLans) : Closeable {
    @Volatile var name: String? = null
        private set
    /** True once it's known whether the hub has its name: it has, or it won't get one (2.1.0, 373: the page waits for it). */
    val settled = kotlinx.coroutines.flow.MutableStateFlow(false)
    @Volatile private var closed = false
    private var socket: MulticastSocket? = null
    private var lock: WifiManager.MulticastLock? = null
    private var joined = emptySet<NetworkInterface>()

    fun start() {
        Thread({
            runCatching { run() }.onFailure { e -> if (!closed) QeftoLog.w("hub", "Hub name stopped: ${e.message}") }
            settled.value = true
        }, "hub-name")
            .apply { isDaemon = true }.start()
    }

    private fun run() {
        lock = context?.applicationContext?.getSystemService(WifiManager::class.java)?.createMulticastLock("Qefto:hub-name")
            ?.apply { setReferenceCounted(false); runCatching { acquire() } }
        val at = InetSocketAddress(port) // before apply: inside it, `port` would be the socket's own (-1)
        val s = MulticastSocket(null).apply { reuseAddress = true; timeToLive = 255; bind(at) }
        synchronized(this) { if (closed) { s.close(); return }; socket = s }
        join(s)
        val claimed = HubName.candidates.firstOrNull { candidate -> !closed && !taken(s, candidate) } ?: run {
            QeftoLog.w("hub", "Hub name: every name is taken on this network"); return
        }
        name = claimed
        settled.value = true
        QeftoLog.i("hub", "Hub name: $claimed")
        // Said twice, a second apart (§8.3). 373: it answers from the first time on, since the page shows the name by now.
        announce(s, Mdns.TTL)
        var again = System.currentTimeMillis() + 1000
        val buffer = ByteArray(9000)
        while (!closed) {
            val left = again - System.currentTimeMillis()
            if (again > 0 && left <= 0) { announce(s, Mdns.TTL); again = 0; continue }
            val packet = DatagramPacket(buffer, buffer.size)
            s.soTimeout = if (again > 0) left.toInt().coerceIn(1, 3000) else 3000
            try { s.receive(packet) } catch (_: SocketTimeoutException) { join(s); continue }
            val message = Mdns.parse(packet.data, packet.length) ?: continue
            replies(message, packet.address, packet.port, claimed, lans()).forEach { send(s, it) }
        }
    }

    /** Joins the multicast group on networks that came up since; called while it waits. */
    private fun join(s: MulticastSocket) {
        val now = lans().mapNotNull { it.nif }.toSet()
        (now - joined).forEach { nif -> runCatching { s.joinGroup(InetSocketAddress(Mdns.GROUP, port), nif) } }
        joined = now
    }

    /** Asks for [candidate] three times; true if another device answers for it. */
    private fun taken(s: MulticastSocket, candidate: String): Boolean {
        val ours = lans().map { it.address }.toSet()
        // Asked for a multicast answer: a direct answer to port 5353 could reach Android's own mDNS socket instead of this one.
        val probe = Mdns.query(0, candidate, Mdns.ANY, unicast = false)
        val buffer = ByteArray(9000)
        repeat(3) {
            lans().forEach { lan -> send(s, MdnsReply(probe, null, lan)) }
            val until = System.currentTimeMillis() + 250
            while (true) {
                val left = until - System.currentTimeMillis()
                if (left <= 0) break
                s.soTimeout = left.toInt()
                val packet = DatagramPacket(buffer, buffer.size)
                try { s.receive(packet) } catch (_: SocketTimeoutException) { break }
                if (packet.address in ours) continue
                val message = Mdns.parse(packet.data, packet.length) ?: continue
                if (message.response && (message.answers + message.additional).any { it.name.equals(candidate, true) }) return true
            }
        }
        return false
    }

    private fun announce(s: MulticastSocket, ttl: Int) {
        val claimed = name ?: return
        lans().forEach { lan -> send(s, MdnsReply(Mdns.answer(claimed, listOf(lan.address), ttl), null, lan)) }
    }

    private fun send(s: MulticastSocket, reply: MdnsReply) = runCatching {
        synchronized(s) {
            if (reply.to != null) s.send(DatagramPacket(reply.bytes, reply.bytes.size, reply.to))
            else {
                reply.lan?.nif?.let { s.networkInterface = it }
                s.send(DatagramPacket(reply.bytes, reply.bytes.size, Mdns.GROUP, port))
            }
        }
    }

    override fun close() {
        val s = synchronized(this) { closed = true; socket }
        if (s != null) {
            // Goodbye: the same records with no time left, so caches forget the name now (§10.1).
            runCatching { announce(s, 0) }
            runCatching { s.close() }
        }
        name = null
        runCatching { lock?.takeIf { it.isHeld }?.release() }
    }

    companion object {
        /**
         * The answers for one [message] from [from]:[fromPort]. Questions for [name] (any letter case) asking for its
         * address (A), IPv6 (AAAA) or anything get the address on the asker's network (or every address if none
         * matches). One-shot questions (from a port other than 5353) and ones asking for a direct answer get it
         * straight back; the rest multicast on that network, as other devices then learn it too.
         */
        fun replies(message: Mdns.Message, from: InetAddress, fromPort: Int, name: String, lans: List<HubLan>): List<MdnsReply> {
            if (message.response) return emptyList()
            val asked = message.questions.filter { it.name.equals(name, true) && it.type in setOf(Mdns.A, Mdns.AAAA, Mdns.ANY) }
            if (asked.isEmpty() || lans.isEmpty()) return emptyList()
            val near = lans.filter { it.contains(from) }.ifEmpty { lans }
            val addresses = near.map { it.address }.distinct()
            val wantsAddress = asked.any { it.type != Mdns.AAAA }
            return when {
                fromPort != Mdns.PORT -> listOf(MdnsReply(Mdns.answer(name, addresses, Mdns.LEGACY_TTL, wantsAddress, message.id,
                    asked.first()), InetSocketAddress(from, fromPort), null))
                asked.all { it.unicast } -> listOf(MdnsReply(Mdns.answer(name, addresses, Mdns.TTL, wantsAddress),
                    InetSocketAddress(from, fromPort), null))
                else -> near.distinctBy { it.nif }.map { lan ->
                    MdnsReply(Mdns.answer(name, near.filter { it.nif == lan.nif }.map { it.address }, Mdns.TTL, wantsAddress), null, lan)
                }
            }
        }

        /** The hub's own networks right now (Wi-Fi, hotspot, Ethernet…), as [lanAddresses] picks them. */
        fun hubLans(): List<HubLan> = HubName.lanInterfaces().flatMap { nif ->
            nif.interfaceAddresses.mapNotNull { ia ->
                (ia.address as? Inet4Address)?.takeIf(::hubAddress)?.let { HubLan(it, ia.networkPrefixLength.toInt(), nif) }
            }
        }
    }
}
