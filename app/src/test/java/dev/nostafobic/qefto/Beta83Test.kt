package dev.nostafobic.qefto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

/**
 * beta83 (owner: sending from a browser "first checks the integrity, and then sends … it takes twice"): offers no longer
 * need the digest up front, the hub hashes what arrives so finishing doesn't read the file again, and pieces may be
 * 8 MiB. The page's side (hashing beside the upload, the sender's live progress) is checked in Chromium by
 * tools/hub/send-check.mjs.
 */
class Beta83Test {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private val library by lazy { HubLibrary(temp.newFolder(), access) }
    private val laptop by lazy { access.session(access.pair("Laptop", access.issue("pair").code, "a")) }

    private fun sha(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    /** Offers [data] without a digest (as the page does now), accepted by this phone, and sends it in [piece]-byte chunks. */
    private fun upload(data: ByteArray, piece: Int): FileOffer {
        val offer = library.offer(laptop, "host", "film.mkv", "video/x-matroska", data.size.toLong(), "", null)
        library.accept(offer.id, "host")
        var at = 0
        while (at < data.size) {
            val end = minOf(at + piece, data.size)
            assertEquals(end.toLong(), library.chunk(offer.id, laptop.id, at.toLong(), data.copyOfRange(at, end)))
            at = end
        }
        return offer
    }

    @Test fun theHubHashesWhatArrivesSoFinishingIsInstant() {
        val data = Random(83).nextBytes(20 * 1024 * 1024 + 123)
        val offer = upload(data, HubLibrary.MAX_CHUNK)
        // Hashed as it arrived: the digest is ready the moment the last piece is in.
        assertEquals(sha(data), offer.received)
        // Proof that finishing doesn't read the file again: the file on disk is changed, and finishing still compares
        // the sender's digest with what arrived.
        File(offer.file.path).writeBytes(ByteArray(data.size))
        library.finish(offer.id, laptop.id, sha(data))
        assertEquals("complete", offer.status)
        assertEquals(sha(data), offer.digest)
    }

    @Test fun aWrongDigestStillFailsTheCheck() {
        val data = Random(1).nextBytes(3 * 1024 * 1024)
        val offer = upload(data, 1024 * 1024)
        try { library.finish(offer.id, laptop.id, sha(data + 1)); fail("a different file passed") }
        catch (e: HubError) { assertEquals(409, e.status); assertTrue(e.message!!.contains("Integrity check failed")) }
        assertEquals("failed", offer.status)
    }

    @Test fun piecesMayBeEightMiBButNoMore() {
        val offer = library.offer(laptop, "host", "big.bin", "application/octet-stream", 20L * 1024 * 1024, "", null)
        library.accept(offer.id, "host")
        assertEquals(HubLibrary.MAX_CHUNK.toLong(), library.chunk(offer.id, laptop.id, 0, ByteArray(HubLibrary.MAX_CHUNK)))
        try { library.chunk(offer.id, laptop.id, HubLibrary.MAX_CHUNK.toLong(), ByteArray(HubLibrary.MAX_CHUNK + 1)); fail("too big a piece") }
        catch (e: HubError) { assertEquals(409, e.status) }
    }

    @Test fun aRefusedPieceDoesntSpoilTheRunningHash() {
        val data = Random(2).nextBytes(4 * 1024 * 1024)
        val offer = library.offer(laptop, "host", "a.bin", "application/octet-stream", data.size.toLong(), "", null)
        library.accept(offer.id, "host")
        library.chunk(offer.id, laptop.id, 0, data.copyOfRange(0, 1024 * 1024))
        // The same piece again, or one from the wrong place, is refused and not hashed.
        runCatching { library.chunk(offer.id, laptop.id, 0, data.copyOfRange(0, 1024 * 1024)) }
        runCatching { library.chunk(offer.id, laptop.id, 3L * 1024 * 1024, data.copyOfRange(3 * 1024 * 1024, data.size)) }
        library.chunk(offer.id, laptop.id, 1024L * 1024, data.copyOfRange(1024 * 1024, data.size))
        assertEquals(sha(data), offer.received)
        library.finish(offer.id, laptop.id, sha(data))
        assertEquals("complete", offer.status)
    }

    @Test fun withoutTheRunningHashTheFileIsReadAgainAsBefore() {
        val data = Random(3).nextBytes(2 * 1024 * 1024 + 5)
        val offer = upload(data, 1024 * 1024)
        offer.received = null; offer.hashedTo = 0
        library.finish(offer.id, laptop.id, sha(data))
        assertEquals("complete", offer.status)
    }

    @Test fun anOfferWithItsDigestUpFrontStillHasToMatchIt() {
        // Pages from before beta83 still send the digest with the offer; the bytes must match it.
        val data = Random(4).nextBytes(1024 * 1024)
        val offer = library.offer(laptop, "host", "a.bin", "application/octet-stream", data.size.toLong(), sha(data), null)
        library.accept(offer.id, "host")
        library.chunk(offer.id, laptop.id, 0, data)
        library.finish(offer.id, laptop.id, sha(data))
        assertEquals("complete", offer.status)
    }
}
