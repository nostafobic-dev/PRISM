package dev.nostafobic.prism

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Random
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import kotlin.concurrent.thread

/** Brief §10: the native link pairs by J-PAKE, pins the hub's authority, and keeps every hub access rule. */
class NativeLinkTest {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private lateinit var library: HubLibrary
    private val hub = Hub.create("127.0.0.1")
    private var server: LinkServer? = null

    /** A hub certificate authority and a leaf for [address], as HubTls makes them on the phone. */
    internal class Hub(val root: KeyPair, val ca: X509Certificate, val leaf: X509Certificate, val ssl: SSLContext) {
        companion object {
            fun keys(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            /** [provider] null means the default TLS provider: Conscrypt under Robolectric, as on a phone. */
            fun create(address: String, root: KeyPair = keys(), provider: String? = "SunJSSE"): Hub {
                val ca = HubTls.certificate(root, root, null, emptySet())
                val leafKey = keys()
                val leaf = HubTls.certificate(leafKey, root, ca, setOf(address))
                val store = KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("hub", leafKey.private, CharArray(0), arrayOf(leaf, ca)) }
                val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
                val context = if (provider == null) SSLContext.getInstance("TLS") else SSLContext.getInstance("TLS", provider)
                return Hub(root, ca, leaf, context.apply { init(managers.keyManagers, null, null) })
            }
        }
    }

    private fun start(): LinkServer {
        library = HubLibrary(temp.newFolder("hub"), access)
        return LinkServer("127.0.0.1", 0, hub.ssl, hub.ca, access, library).start().also { server = it }
    }

    @After fun stop() { server?.close(); access.close() }

    private fun pairPeer(link: LinkServer, name: String = "Pixel test"): LinkPeer =
        LinkClient.pair("127.0.0.1", access.issue("pair").code, name, link.port)

    private fun content(size: Int, seed: Long = 7) = ByteArray(size).also { Random(seed).nextBytes(it) }
    private fun sha(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    @Test fun pairingProvesTheCodeWithoutSendingItAndPinsTheHubAuthority() {
        val link = start()
        val ticket = access.issue("pair")
        // Typed loosely on the receiving phone: lower case with a dash.
        val typed = ticket.code.lowercase().chunked(4).joinToString("-")
        val peer = LinkClient.pair("127.0.0.1", typed, "Pixel test", link.port)
        assertArrayEquals(hub.ca.encoded, peer.ca.encoded)
        assertEquals(CodeStatus.Used, access.status("pair", ticket.code))
        assertEquals(listOf("PRISM phone", "Pixel test"), access.peers().map { it.name })
        assertEquals("Pixel test", access.session(peer.token).name)
        // A pairing code works once.
        assertEquals(403, assertThrows(HubError::class.java) { LinkClient.pair("127.0.0.1", ticket.code, "Again", link.port) }.status)
    }

    @Test fun wrongCodesFailCountLikeTypedCodesAndThenLockOut() {
        val link = start()
        val ticket = access.issue("pair")
        val wrong = if (ticket.code.startsWith("A")) "B" + ticket.code.drop(1) else "A" + ticket.code.drop(1)
        repeat(6) {
            val error = assertThrows(HubError::class.java) { LinkClient.pair("127.0.0.1", wrong, "Guesser", link.port) }
            assertEquals(403, error.status)
        }
        assertEquals(CodeFailure.Wrong, access.lastFailure("pair"))
        // The real code was never consumed by the failures, but this address is now rate-limited.
        assertEquals(CodeStatus.Active, access.status("pair", ticket.code))
        assertEquals(429, assertThrows(HubError::class.java) { LinkClient.pair("127.0.0.1", ticket.code, "Late", link.port) }.status)
        assertEquals(1, access.peers().size)
    }

    @Test fun noCodeNoPairing() {
        val link = start()
        assertEquals(403, assertThrows(HubError::class.java) { LinkClient.pair("127.0.0.1", "ABCD2345", "Early", link.port) }.status)
    }

    /** A fake sender that doesn't know the code can't get the receiver to accept its key or its authority. */
    @Test fun impostorSenderIsRejectedByTheReceiver() {
        val listener = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val impostor = thread {
            listener.accept().use { socket ->
                val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                val out = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                check(input.read() == LinkWire.PAIR)
                val hello = LinkWire.read(input)
                val me = LinkPake.participant(LinkPake.SENDER, "WRONG234")
                val first = me.createRound1PayloadToSend()
                me.validateRound1PayloadReceived(LinkPake.round1(hello.getJSONObject("r1")))
                LinkWire.write(out, obj("ok" to true, "r1" to LinkPake.round1(first), "r2" to LinkPake.round2(me.createRound2PayloadToSend())))
                val answer = LinkWire.read(input)
                me.validateRound2PayloadReceived(LinkPake.round2(answer.getJSONObject("r2")))
                val keying = me.calculateKeyingMaterial()
                // Skips checking the receiver's confirmation and answers as if pairing worked.
                val forged = Hub.create("127.0.0.1")
                LinkWire.write(out, obj("ok" to true, "r3" to LinkPake.round3(me.createRound3PayloadToSend(keying)),
                    "sealed" to LinkPake.seal(LinkPake.sealKey(keying), obj("token" to "stolen", "ca" to
                        java.util.Base64.getEncoder().encodeToString(forged.ca.encoded)).toString().toByteArray())))
            }
        }
        try {
            val error = assertThrows(HubError::class.java) { LinkClient.pair("127.0.0.1", "REAL2345", "Victim", listener.localPort) }
            assertEquals(502, error.status)
        } finally { impostor.join(5_000); listener.close() }
    }

    @Test fun dataNeedsTlsWithThePinnedAuthorityTheRightAddressAndAValidSession() {
        val link = start()
        val peer = pairPeer(link)
        assertTrue(LinkClient.list(peer).isEmpty())
        assertTrue(LinkClient.names(hub.leaf, "127.0.0.1"))
        assertFalse(LinkClient.names(hub.leaf, "192.168.49.1"))

        // Another phone's authority: the handshake itself fails, before any request is sent.
        val stranger = Hub.create("127.0.0.1")
        assertThrows(SSLException::class.java) { LinkClient.list(LinkPeer("127.0.0.1", link.port, peer.token, stranger.ca)) }
        // A valid certificate from the right authority but for another address is refused too.
        val elsewhere = HubTls.certificate(Hub.keys(), hub.root, hub.ca, setOf("10.9.9.9"))
        assertFalse(LinkClient.names(elsewhere, "127.0.0.1"))

        assertEquals(401, assertThrows(HubError::class.java) { LinkClient.list(LinkPeer("127.0.0.1", link.port, "forged-token", peer.ca)) }.status)
        access.revoke(access.session(peer.token).id)
        assertEquals(401, assertThrows(HubError::class.java) { LinkClient.list(peer) }.status)
    }

    @Test fun offersNeedApprovalThenDownloadsResumeAndCheckEveryByte() {
        val link = start()
        val peer = pairPeer(link)
        val who = access.session(peer.token)
        val bytes = content(3 * 1024 * 1024 + 123)
        val item = library.import("clip.mp4", "video/mp4", ByteArrayInputStream(bytes), bytes.size.toLong(), restricted = true, owner = "host")
        val (offer, code) = library.offer(access.host, who.id, "", "", 0, "", null, item)

        val pending = LinkClient.list(peer).single()
        assertEquals(LinkEntry("offer", offer.id, "clip.mp4", "video/mp4", bytes.size.toLong(), sha(bytes), "pending"), pending)
        val part = File(temp.root, "clip.part")
        // Nothing flows before the recipient approves with the transfer code.
        assertEquals(403, assertThrows(HubError::class.java) { LinkClient.download(peer, pending, part) }.status)
        assertEquals(403, assertThrows(HubError::class.java) { LinkClient.accept(peer, offer.id, "WRONG234") }.status)
        LinkClient.accept(peer, offer.id, code.code.lowercase())
        val ready = LinkClient.list(peer).single()
        assertEquals("ready", ready.state)

        // A part kept from an interrupted transfer: the download continues from its end.
        part.writeBytes(bytes.copyOf(1024 * 1024))
        val seen = mutableListOf<Long>()
        LinkClient.download(peer, ready, part) { seen += it }
        assertEquals(1024L * 1024, seen.first())
        assertEquals(bytes.size.toLong(), seen.last())
        assertArrayEquals(bytes, part.readBytes())

        // A kept part that doesn't match: the whole-file hash catches it and the part is thrown away.
        part.writeBytes(ByteArray(1024 * 1024) { 1 })
        assertEquals(409, assertThrows(HubError::class.java) { LinkClient.download(peer, ready, part) }.status)
        assertFalse(part.exists())
        LinkClient.download(peer, ready, part)
        assertArrayEquals(bytes, part.readBytes())
    }

    @Test fun sharedAndPrivateFilesFollowTheBrowserRules() {
        val link = start()
        val peer = pairPeer(link)
        val shared = content(200_000, 1)
        val secret = content(300_000, 2)
        library.import("photo.jpg", "image/jpeg", ByteArrayInputStream(shared), shared.size.toLong(), restricted = false)
        val hidden = library.import("diary.mp4", "video/mp4", ByteArrayInputStream(secret), secret.size.toLong(), restricted = true)
        val other = access.session(access.pair("Other browser", access.issue("pair").code, "10.0.0.8"))
        library.import("someone-else.txt", "text/plain", ByteArrayInputStream(ByteArray(10)), 10, restricted = true, owner = other.id)

        val entries = LinkClient.list(peer).associateBy { it.name }
        assertEquals(setOf("photo.jpg", "diary.mp4"), entries.keys) // another device's upload is invisible
        assertEquals("ready", entries.getValue("photo.jpg").state)
        assertEquals("locked", entries.getValue("diary.mp4").state)

        val photo = File(temp.root, "photo.part")
        LinkClient.download(peer, entries.getValue("photo.jpg"), photo)
        assertArrayEquals(shared, photo.readBytes())

        val diary = File(temp.root, "diary.part")
        assertEquals(403, assertThrows(HubError::class.java) { LinkClient.download(peer, entries.getValue("diary.mp4"), diary) }.status)
        LinkClient.unlock(peer, hidden.id, library.fileCode(hidden.id).code)
        val unlocked = LinkClient.list(peer).single { it.name == "diary.mp4" }
        assertEquals("ready", unlocked.state)
        LinkClient.download(peer, unlocked, diary)
        assertArrayEquals(secret, diary.readBytes())
    }

    @Test fun revokingTheDeviceCutsARunningTransfer() {
        val link = start()
        val peer = pairPeer(link)
        val big = File(temp.root, "big.bin").apply { outputStream().use { out -> repeat(48) { out.write(content(1024 * 1024, it.toLong())) } } }
        val item = big.inputStream().use { library.import("big.bin", "application/octet-stream", it, big.length(), restricted = false) }
        val entry = LinkClient.list(peer).single { it.id == item.id }
        val part = File(temp.root, "big.part")
        var revoked = false
        assertThrows(Exception::class.java) {
            LinkClient.download(peer, entry, part) { bytes ->
                if (!revoked && bytes > 0) { revoked = true; access.revoke(access.session(peer.token).id) }
            }
        }
        assertTrue(revoked)
        assertTrue("the part stays for a later resume", part.length() in 1 until item.size)
    }

    @Test fun aSessionEndingMidFileLeavesACleanPartThatResumesAfterPairingAgain() {
        var now = 1_000_000L
        val timed = HubAccess { now }
        val files = HubLibrary(temp.newFolder("timed"), timed) { now }
        val link = LinkServer("127.0.0.1", 0, hub.ssl, hub.ca, timed, files).start()
        try {
            val big = File(temp.root, "film.bin").apply { outputStream().use { out -> repeat(40) { out.write(content(1024 * 1024, 100L + it)) } } }
            val item = big.inputStream().use { files.import("film.bin", "video/mp4", it, big.length(), restricted = false) }
            val first = LinkClient.pair("127.0.0.1", timed.issue("pair").code, "Phone", link.port)
            val entry = LinkClient.list(first).single()
            val part = File(temp.root, "film.part")
            // The 4-hour session runs out while the file is on its way; the sender stops at its next check.
            assertThrows(Exception::class.java) {
                LinkClient.download(first, entry, part) { if (it > 0) now += 5 * 3_600_000L }
            }
            val kept = part.readBytes()
            assertTrue(kept.size in 1 until item.size.toInt())
            assertArrayEquals("the part is a clean prefix, not mixed with an error message", big.readBytes().copyOf(kept.size), kept)
            val again = LinkClient.pair("127.0.0.1", timed.issue("pair").code, "Phone", link.port)
            LinkClient.download(again, LinkClient.list(again).single(), part)
            assertArrayEquals(big.readBytes(), part.readBytes())
        } finally { link.close(); timed.close() }
    }

    /** An input stream that fails after [limit] bytes, like a connection dropping mid-upload. */
    private class Cut(bytes: ByteArray, private val limit: Int) : java.io.InputStream() {
        private val source = ByteArrayInputStream(bytes)
        private var read = 0
        override fun read(): Int = if (read >= limit) throw java.io.IOException("connection dropped") else source.read().also { read++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (read >= limit) throw java.io.IOException("connection dropped")
            return source.read(b, off, minOf(len, limit - read)).also { if (it > 0) read += it }
        }
    }

    @Test fun theJoinedPhoneSendsOnlyAfterTheHostAcceptsAndAnUploadResumes() {
        val link = start()
        val peer = pairPeer(link)
        val bytes = content(3 * 1024 * 1024 + 77, 9)
        val offer = LinkClient.offer(peer, "holiday.mp4", "video/mp4", bytes.size.toLong())
        val incoming = library.offered("host").single { it.id == offer.id }
        assertEquals("pending", incoming.status)
        assertEquals("Pixel test", incoming.from.name)
        assertEquals(listOf(LinkSent(offer.id, "holiday.mp4", bytes.size.toLong(), "pending", 0)), LinkClient.listing(peer).outgoing)

        // Nothing moves until the host's user enters the code.
        assertEquals(409, assertThrows(HubError::class.java) { LinkClient.upload(peer, offer.id, bytes.size.toLong(), { ByteArrayInputStream(bytes) }) }.status)
        assertEquals(403, assertThrows(HubError::class.java) { library.accept(offer.id, "host", "WRONG234") }.status)
        library.accept(offer.id, "host", offer.code)

        // The connection drops after 1.5 MiB: the host keeps the whole 1 MiB pieces it wrote.
        assertThrows(Exception::class.java) { LinkClient.upload(peer, offer.id, bytes.size.toLong(), { Cut(bytes, 3 * 512 * 1024) }) }
        val kept = LinkClient.listing(peer).outgoing.single()
        assertEquals("transferring", kept.status)
        assertEquals(1024L * 1024, kept.offset)

        val seen = mutableListOf<Long>()
        val digest = LinkClient.upload(peer, offer.id, bytes.size.toLong(), { ByteArrayInputStream(bytes) }) { seen += it }
        assertEquals(1024L * 1024, seen.first()) // resumed, not restarted
        assertEquals(sha(bytes), digest)
        val received = library.received(offer.id, "host")
        assertEquals("complete", received.status)
        assertEquals(sha(bytes), received.digest)
        assertArrayEquals(bytes, received.file.readBytes())
        assertEquals("complete", LinkClient.listing(peer).outgoing.single().status)
        // Asking again after it finished is harmless.
        assertEquals(sha(bytes), LinkClient.upload(peer, offer.id, bytes.size.toLong(), { ByteArrayInputStream(bytes) }))
    }

    @Test fun aResumeWithDifferentBytesFailsTheIntegrityCheck() {
        val link = start()
        val peer = pairPeer(link)
        val first = content(2 * 1024 * 1024 + 5, 11)
        val other = content(first.size, 12)
        val offer = LinkClient.offer(peer, "a.bin", "application/octet-stream", first.size.toLong())
        library.accept(offer.id, "host", offer.code)
        assertThrows(Exception::class.java) { LinkClient.upload(peer, offer.id, first.size.toLong(), { Cut(first, 1024 * 1024 + 10) }) }
        // The file changed on this phone before the resume: the host's SHA-256 over what it stored doesn't match.
        assertEquals(409, assertThrows(HubError::class.java) { LinkClient.upload(peer, offer.id, other.size.toLong(), { ByteArrayInputStream(other) }) }.status)
        assertEquals("failed", library.offered("host").single { it.id == offer.id }.status)
        assertEquals(403, assertThrows(HubError::class.java) { library.received(offer.id, "host") }.status)
    }

    @Test fun cancellingASendWithdrawsItAndDeletesWhatArrived() {
        val link = start()
        val peer = pairPeer(link)
        val bytes = content(2 * 1024 * 1024 + 1, 13)
        val offer = LinkClient.offer(peer, "b.bin", "application/octet-stream", bytes.size.toLong())
        library.accept(offer.id, "host", offer.code)
        assertThrows(Exception::class.java) { LinkClient.upload(peer, offer.id, bytes.size.toLong(), { Cut(bytes, 1024 * 1024 + 10) }) }
        val staged = library.offered("host").single { it.id == offer.id }.file
        assertTrue(staged.exists())
        LinkClient.decline(peer, offer.id)
        assertEquals("declined", LinkClient.listing(peer).outgoing.single().status)
        assertFalse("the partial copy on the host is gone", staged.exists())
        assertEquals(410, assertThrows(HubError::class.java) { LinkClient.upload(peer, offer.id, bytes.size.toLong(), { ByteArrayInputStream(bytes) }) }.status)
    }

    @Test fun meterShowsSpeedAndTimeLeft() {
        val mib = 1024L * 1024
        val meter = LinkMeter(40 * mib)
        assertEquals(0.0, meter.add(0, 0), 0.0)
        assertEquals(0.0, meter.add(100, mib), 0.0) // too early to tell
        val rate = meter.add(1_000, 10 * mib)
        assertEquals(10.0 * mib, rate, 1.0)
        assertEquals(3L, meter.eta(10 * mib, rate))
        assertEquals("10.0 MB/s · 0:03 left", LinkMeter.detail(rate, meter.eta(10 * mib, rate)))
        assertEquals("", LinkMeter.detail(0.0, -1))
        // Old samples fall out of the window, so a stall shows quickly.
        val later = meter.add(5_000, 10 * mib)
        assertTrue(later < rate)
        assertNotNull(LinkTransfer("k", "n", 40 * mib, done = 10 * mib).fraction)
    }
}
