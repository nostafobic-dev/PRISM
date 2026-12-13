package dev.nostafobic.prism

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

private const val GiB = 1024L * 1024 * 1024
private const val MiB = 1024 * 1024

/** A Received folder in a test: its free space is what the test says, its files are plain files in [dir]. */
private class TestPlace(val dir: File, var space: Long? = 50_000_000_000L, val opens: Boolean = true) : ReceivedPlace {
    val sinks = mutableListOf<TestSink>()
    override fun free() = space
    override fun open(name: String, mime: String, size: Long): ReceivedSink? =
        if (!opens) null else TestSink(File(dir, ".writing-$name")).also { sinks += it }
}

private class TestSink(val file: File, var failing: Boolean = false) : ReceivedSink {
    var abandoned = false
    override fun write(offset: Long, data: ByteArray) {
        if (failing) throw IOException("No space left on device")
        RandomAccessFile(file, "rw").use { it.seek(offset); it.write(data) }
    }
    override fun abandon() { abandoned = true; file.delete() }
}

/**
 * rc17 (owner: an 8 GB file from a browser said "There is insufficient storage for this file."): no fixed largest file
 * (8 GiB before), the space checked where the file goes, a message saying which problem it is with Android's sizes,
 * and a file this phone accepts written straight into Received as it arrives (needing its size once, not twice).
 * The page's side past 8 GiB is checked in Chromium with a sparse 9 GiB file by tools/hub/big-send-check.mjs.
 */
class Rc17Test {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private val laptop by lazy { access.session(access.pair("Laptop", access.issue("pair").code, "a")) }
    private val tablet by lazy { access.session(access.pair("Tablet", access.issue("pair").code, "b")) }
    private fun sha(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    @Test fun theMessageSaysWhichProblemWithAndroidsSizes() {
        assertEquals("The host phone doesn't have enough free space for this file: it needs 9.12 GB and has 6.10 GB free.",
            noRoomMessage(9_120_000_000, 6_100_000_000, passing = false))
        assertEquals("The host phone doesn't have enough free space to pass this file on: it needs 840 MB and has 12 MB free.",
            noRoomMessage(840_000_000, 12_000_000, passing = true))
        // Two sizes that would read the same get more digits.
        assertEquals("The host phone doesn't have enough free space for this file: it needs 12.34 GB and has 12.31 GB free.",
            noRoomMessage(12_340_000_000, 12_310_000_000, passing = false))
        // Never a negative amount free.
        assertTrue(noRoomMessage(5_000_000_000, -40_000_000, passing = false).endsWith("has 0 B free."))
    }

    @Test fun aFileOver8GiBIsOfferedWhenThereIsRoom() {
        val place = TestPlace(temp.newFolder(), space = 20_000_000_000)
        val library = HubLibrary(temp.newFolder(), access, received = place, spaceOf = { 1_000_000_000L })
        // The Received folder's space counts for a file this phone keeps, not the hub's own (only 1 GB here).
        val offer = library.offer(laptop, "host", "ColorOS.zip", "application/zip", 9 * GiB, "", null)
        assertEquals(9 * GiB, offer.size)
        assertEquals("pending", offer.status)
    }

    @Test fun notEnoughSpaceSaysHowMuchItNeedsAndHas() {
        val place = TestPlace(temp.newFolder(), space = 6_000_000_000)
        val library = HubLibrary(temp.newFolder(), access, received = place)
        try {
            library.offer(laptop, "host", "ColorOS.zip", "application/zip", 9 * GiB, "", null); fail("offered with too little space")
        } catch (e: HubError) {
            assertEquals(413, e.status)
            // 9 GiB = 9.66 GB; 6 GB less the 32 MiB kept for the phone = 5.97 GB.
            assertEquals("The host phone doesn't have enough free space for this file: it needs 9.66 GB and has 5.97 GB free.", e.message)
        }
    }

    @Test fun aFilePassingOnCountsTheHubsOwnSpace() {
        val place = TestPlace(temp.newFolder(), space = 50_000_000_000)
        val library = HubLibrary(temp.newFolder(), access, received = place, spaceOf = { 2_000_000_000L })
        tablet
        try {
            library.offer(laptop, tablet.id, "film.mkv", "video/x-matroska", 3_000_000_000, "", null); fail("staged without room")
        } catch (e: HubError) {
            assertEquals(413, e.status)
            assertTrue(e.message!!, e.message!!.startsWith("The host phone doesn't have enough free space to pass this file on: it needs 3.00 GB"))
        }
        // Without a known space where it's saved, a file this phone keeps counts the hub's own space too.
        place.space = null
        try { library.offer(laptop, "host", "film.mkv", "video/x-matroska", 3_000_000_000, "", null); fail("no room") }
        catch (e: HubError) { assertTrue(e.message!!.contains("for this file")) }
    }

    @Test fun transfersStillGoingKeepTheirRoom() {
        val place = TestPlace(temp.newFolder(), space = 10_000_000_000)
        val library = HubLibrary(temp.newFolder(), access, received = place)
        library.offer(laptop, "host", "a.zip", "application/zip", 6_000_000_000, "", null)
        try { library.offer(laptop, "host", "b.zip", "application/zip", 6_000_000_000, "", null); fail("both fitted") }
        catch (e: HubError) { assertTrue(e.message!!, e.message!!.contains("has 3.97 GB free")) }
        assertEquals("The file's size is unknown. Choose the file again.",
            runCatching { library.offer(laptop, "host", "c.zip", "application/zip", -1, "", null) }.exceptionOrNull()?.message)
    }

    @Test fun aFileThisPhoneAcceptsIsWrittenStraightIntoReceived() {
        val place = TestPlace(temp.newFolder())
        val staging = temp.newFolder()
        val library = HubLibrary(staging, access, received = place)
        val data = kotlin.random.Random(17).nextBytes(3 * MiB + 77)
        val offer = library.offer(laptop, "host", "clip.mp4", "video/mp4", data.size.toLong(), "", null)
        assertNull(offer.sink)
        library.accept(offer.id, "host")
        val sink = place.sinks.single()
        assertEquals(sink, offer.sink)
        var at = 0
        while (at < data.size) {
            val end = minOf(at + MiB, data.size)
            library.chunk(offer.id, laptop.id, at.toLong(), data.copyOfRange(at, end)); at = end
        }
        // Nothing in the hub's staging area: the bytes are where they're saved.
        assertTrue(staging.walkTopDown().none { it.isFile })
        assertTrue(sink.file.readBytes().contentEquals(data))
        library.finish(offer.id, laptop.id, sha(data))
        assertEquals("complete", offer.status)
        assertEquals(offer, library.takeAutoSave(offer.id))
        // The browser leaving after it's all in doesn't remove it (it's being made visible in Received).
        access.revoke(laptop.id)
        assertFalse(sink.abandoned)
        assertTrue(sink.file.exists())
    }

    @Test fun anEmptyFileFinishesWithoutReadingItBack() {
        val place = TestPlace(temp.newFolder())
        val library = HubLibrary(temp.newFolder(), access, received = place)
        val offer = library.offer(laptop, "host", "empty.txt", "text/plain", 0, "", null)
        library.accept(offer.id, "host")
        library.finish(offer.id, laptop.id, sha(ByteArray(0)))
        assertEquals("complete", offer.status)
    }

    @Test fun stoppedOrFailedTransfersRemoveWhatWasWritten() {
        val place = TestPlace(temp.newFolder())
        val library = HubLibrary(temp.newFolder(), access, received = place)
        // Declined after it started.
        val first = library.offer(laptop, "host", "one.bin", "application/octet-stream", 2L * MiB, "", null)
        library.accept(first.id, "host")
        library.chunk(first.id, laptop.id, 0, ByteArray(MiB))
        library.decline(first.id, "host")
        assertTrue(place.sinks[0].abandoned)
        assertNull(first.sink)
        // A wrong digest.
        val second = library.offer(laptop, "host", "two.bin", "application/octet-stream", 4, "", null)
        library.accept(second.id, "host")
        library.chunk(second.id, laptop.id, 0, byteArrayOf(1, 2, 3, 4))
        runCatching { library.finish(second.id, laptop.id, sha(byteArrayOf(9))) }
        assertEquals("failed", second.status)
        assertTrue(place.sinks[1].abandoned)
        // The hub stopping mid-way.
        val third = library.offer(laptop, "host", "three.bin", "application/octet-stream", 4, "", null)
        library.accept(third.id, "host")
        library.close()
        assertTrue(place.sinks[2].abandoned)
    }

    @Test fun aPlaceThatCantWritePieceByPieceStagesAsBefore() {
        val staging = temp.newFolder()
        val library = HubLibrary(staging, access, received = TestPlace(temp.newFolder(), opens = false))
        val offer = library.offer(laptop, "host", "clip.mp4", "video/mp4", 4, "", null)
        library.accept(offer.id, "host")
        assertNull(offer.sink)
        library.chunk(offer.id, laptop.id, 0, byteArrayOf(1, 2, 3, 4))
        assertEquals(4, offer.file.length())
        assertTrue(offer.file.path.startsWith(staging.path))
    }

    @Test fun onlyThisPhonesYesWritesIntoReceived() {
        val place = TestPlace(temp.newFolder())
        val library = HubLibrary(temp.newFolder(), access, received = place)
        tablet
        val offer = library.offer(laptop, tablet.id, "clip.mp4", "video/mp4", 4, "", null)
        library.accept(offer.id, tablet.id)
        assertTrue(place.sinks.isEmpty())
        assertNull(offer.sink)
    }

    @Test fun runningOutOfSpaceMidWaySaysSo() {
        val place = TestPlace(temp.newFolder())
        val library = HubLibrary(temp.newFolder(), access, received = place)
        val offer = library.offer(laptop, "host", "big.zip", "application/zip", 9 * GiB, "", null)
        library.accept(offer.id, "host")
        place.sinks.single().failing = true
        place.space = 1_000_000
        try { library.chunk(offer.id, laptop.id, 0, ByteArray(MiB)); fail("wrote with no space") }
        catch (e: HubError) {
            assertEquals(413, e.status)
            assertEquals("The host phone doesn't have enough free space for this file: it needs 9.66 GB and has 1.0 MB free.", e.message)
        }
        // With room left, a write error is reported as it is.
        place.space = 40_000_000_000
        try { library.chunk(offer.id, laptop.id, 0, ByteArray(MiB)); fail("wrote") } catch (e: IOException) { assertEquals("No space left on device", e.message) }
    }
}

/** rc17: the real writer ([GrabFiles.beginIn], [PendingSave]) and the clean-up of files PRISM left half-written. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Rc17SaveTest {
    @get:Rule val temp = TemporaryFolder()
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun piecesPast8GiBLandAtTheirOffsetsAndTheFileGetsAFreeName() {
        val dir = temp.newFolder()
        File(dir, "ColorOS.zip").writeText("an older one")
        val place = object : ReceivedPlace {
            override fun free() = 40_000_000_000L
            override fun open(name: String, mime: String, size: Long) = GrabFiles.beginIn(app, dir, name, mime) { Uri.fromFile(it) }
        }
        val access = HubAccess()
        val laptop = access.session(access.pair("Laptop", access.issue("pair").code, "a"))
        val library = HubLibrary(temp.newFolder(), access, received = place)
        val size = 9 * GiB + 5
        val offer = library.offer(laptop, "host", "ColorOS.zip", "application/zip", size, "", null)
        library.accept(offer.id, "host")
        val part = dir.listFiles()!!.single { it.name.startsWith(".grab-") && it.name.endsWith(".part") }
        // Straight to the last 3 MiB (a sparse file: only these bytes take space).
        val tail = kotlin.random.Random(9).nextBytes(3 * MiB + 5)
        offer.offset = size - tail.size; offer.hashedTo = offer.offset
        library.chunk(offer.id, laptop.id, offer.offset, tail.copyOfRange(0, MiB))
        library.chunk(offer.id, laptop.id, offer.offset, tail.copyOfRange(MiB, tail.size))
        assertEquals(size, part.length())
        RandomAccessFile(part, "r").use { file ->
            val back = ByteArray(tail.size); file.seek(size - tail.size); file.readFully(back)
            assertTrue(back.contentEquals(tail))
        }
        val digest = offer.received!!
        library.finish(offer.id, laptop.id, digest)
        val saved = (library.takeAutoSave(offer.id)!!.sink as PendingSave).finish()
        assertEquals("ColorOS (1).zip", saved.name)
        assertEquals(size, File(dir, "ColorOS (1).zip").length())
        assertFalse(part.exists())
        assertEquals("an older one", File(dir, "ColorOS.zip").readText())
        // Finished means kept: a late stop doesn't remove it.
        (offer.sink as PendingSave).abandon()
        assertTrue(File(dir, "ColorOS (1).zip").exists())
    }

    @Test fun abandoningRemovesThePartFileAndFinishingAfterIsRefused() {
        val dir = temp.newFolder()
        val save = GrabFiles.beginIn(app, dir, "clip.mp4", "video/mp4") { Uri.fromFile(it) }
        save.write(0, byteArrayOf(1, 2, 3))
        save.abandon()
        assertTrue(dir.listFiles()!!.isEmpty())
        assertTrue(runCatching { save.finish() }.isFailure)
        assertTrue(runCatching { save.write(3, byteArrayOf(4)) }.isFailure)
    }

    @Test fun aFileLeftHalfWrittenIsRemovedAtTheNextStart() {
        val dir = temp.newFolder()
        // Being written when PRISM "closed": listed, never finished.
        val left = HubReceived.Saving(app, GrabFiles.beginIn(app, dir, "half.zip", "application/zip") { Uri.fromFile(it) })
        left.write(0, ByteArray(1024))
        // Finished: no longer listed, so it stays.
        val done = HubReceived.Saving(app, GrabFiles.beginIn(app, dir, "whole.zip", "application/zip") { Uri.fromFile(it) })
        done.write(0, ByteArray(10))
        assertEquals("whole.zip", done.finish().name)
        val part = dir.listFiles()!!.single { it.name.endsWith(".part") }
        HubReceived.clearLeftovers(app)
        val deadline = System.currentTimeMillis() + 5_000
        while (part.exists() && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertFalse(part.exists())
        assertTrue(File(dir, "whole.zip").exists())
        // The list was emptied: a second start removes nothing more.
        assertNotNull(app.getSharedPreferences("hub_receiving", 0))
        assertTrue(app.getSharedPreferences("hub_receiving", 0).getStringSet("writing", emptySet()).isNullOrEmpty())
    }
}
