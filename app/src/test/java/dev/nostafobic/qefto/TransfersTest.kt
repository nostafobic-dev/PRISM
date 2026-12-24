package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.files.FileJobs
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.1.1 part 3 (N-407; the owner: "One card per send is right"): one card for each send, however many files it has, its bar
 * with a piece for each file, on every side; and a send's files go, are answered and are taken back together.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TransfersTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 3_000_000L
    private val access = HubAccess { time }

    @After fun forget() { Sharing.reset(); Transfers.reset() }

    // ---- The bar -------------------------------------------------------------------------------------------------------

    private fun file(n: Int, size: Long, at: FileAt = FileAt.Next, done: Long = if (at == FileAt.Done) size else 0) = CardFile("$n", "$n.jpg", size, done, at, why = if (at == FileAt.Failed) "Gone" else "")

    @Test fun aPieceForEachFileAsWideAsItIsBig() {
        val bar = pieces(listOf(file(1, 100, FileAt.Done), file(2, 300, FileAt.Now, 150), file(3, 50, FileAt.Failed), file(4, 50), file(5, 900, FileAt.Out)), 44)
        assertEquals(listOf(100f, 300f, 50f, 50f), bar.map { it.weight })
        assertEquals(listOf(1f, 0.5f, 0f, 0f), bar.map { it.fill })
        assertEquals("red where it didn't go", listOf(false, false, true, false), bar.map { it.failed })
    }

    @Test fun withManyFilesSmallNeighboursShareAPieceAndAFailedOneKeepsItsOwn() {
        val files = (1..400).map { file(it, 10, if (it == 200) FileAt.Failed else if (it < 200) FileAt.Done else FileAt.Next) }
        val bar = pieces(files, 44)
        assertTrue("${bar.size}", bar.size in 20..47)
        assertEquals(1, bar.count { it.failed })
        assertEquals("nothing is lost of the rest", 3990f, bar.filter { !it.failed }.sumOf { it.weight.toDouble() }.toFloat(), 0.5f)
        // The one that didn't go is as wide as the others, or it would be a hair.
        assertTrue(bar.first { it.failed }.weight >= 4000f / 44)
        // None went: one red bar, not four hundred.
        assertTrue(pieces((1..400).map { file(it, 10, FileAt.Failed) }, 44).size <= 45)
        // No sizes known: by count.
        assertEquals(listOf(1f, 1f), pieces(listOf(file(1, 0), file(2, 0)), 44).map { it.weight })
    }

    @Test fun thePiecesFillTheBarWhateverTheirSizes() {
        val wide = pieceWidths(floatArrayOf(1f, 1f, 1_000_000f), floatArrayOf(3f, 3f, 3f), 300f)
        assertEquals(300f, wide.sum(), 0.5f)
        assertTrue(wide.all { it >= 2.99f })
    }

    // ---- The cards -----------------------------------------------------------------------------------------------------

    private val tablet = ShareDevice("t", "Tablet", host = false, app = true)
    private val laptop = ShareDevice("l", "Laptop", host = false, app = false)
    private fun out(key: Long, name: String, phase: Sharing.Phase, to: ShareDevice = tablet, send: Long = 1, size: Long = 100, done: Long = 0, message: String = "") =
        Sharing.Outgoing(key, key, name, size, to, phase, done, message, send = send, at = key.toInt())

    @Test fun oneCardForASendAndABarForEachDevice() {
        val cards = sentCards(listOf(out(1, "a.jpg", Sharing.Phase.Done), out(2, "b.mp4", Sharing.Phase.Sending, done = 50), out(3, "a.jpg", Sharing.Phase.Asking, laptop),
            out(4, "b.mp4", Sharing.Phase.Asking, laptop), out(9, "cv.pdf", Sharing.Phase.Done, send = 2)), CardTitles())
        assertEquals(listOf("2 photos and videos", "cv.pdf"), cards.map { it.title })
        assertEquals("To Tablet and Laptop", cards[0].whom)
        assertEquals(listOf(LegAt.Going, LegAt.Asks), cards[0].legs.map { it.at })
        // Up to the hub is half of it: 100 whole and a quarter of 100.
        assertEquals(125L, cards[0].legs[0].done)
        assertTrue(cards[0].active); assertFalse(cards[1].active); assertTrue(cards[1].quiet)
    }

    @Test fun whatACardSays() {
        fun words(card: SendCard) = legWords(card, card.legs.single(), null) { "$it B" }.text
        fun one(vararg rows: Sharing.Outgoing) = sentCards(rows.toList(), CardTitles()).single()
        assertEquals("Waiting for Tablet to accept", words(one(out(1, "a.jpg", Sharing.Phase.Asking))))
        assertEquals("Waiting for Laptop to save it", words(one(out(1, "a.jpg", Sharing.Phase.Ready, laptop))))
        assertEquals("Tablet declined", words(one(out(1, "a.jpg", Sharing.Phase.Declined), out(2, "b.jpg", Sharing.Phase.Declined))))
        // Some said yes to: the others are left out, and the send is whole without them.
        val some = one(out(1, "a.jpg", Sharing.Phase.Done), out(2, "b.jpg", Sharing.Phase.Declined))
        assertEquals("Sent, 100 B", words(some)); assertTrue(some.quiet); assertFalse(some.trouble)
        val failed = one(out(1, "a.jpg", Sharing.Phase.Done), out(2, "b.jpg", Sharing.Phase.Failed, message = "Stopped by Tablet"))
        assertEquals("1 of 2 sent", words(failed)); assertEquals("1 file didn't go. Stopped by Tablet", failWords(failed.legs.single()))
        assertTrue(failed.trouble); assertFalse(failed.quiet)
        assertEquals("Stopped, 1 of 2 sent", words(one(out(1, "a.jpg", Sharing.Phase.Done), out(2, "b.jpg", Sharing.Phase.Stopped))))
        val silent = sentCards(listOf(out(1, "a.jpg", Sharing.Phase.Sending)), CardTitles(), out = true).single()
        assertEquals("The hub isn't answering. It goes on by itself when it's back", words(silent))
    }

    @Test fun titlesSayWhatTheFilesAre() {
        assertEquals("3 photos", filesTitle(listOf("a.jpg", "b.png", "c.webp")))
        assertEquals("2 videos", filesTitle(listOf("a.mp4", "b.mkv")))
        assertEquals("2 documents", filesTitle(listOf("a.pdf", "b.docx")))
        assertEquals("2 files", filesTitle(listOf("a.pdf", "b.jpg")))
        assertEquals("a.pdf", filesTitle(listOf("a.pdf")))
        assertEquals("a folder by its name", "Trip", filesTitle(listOf("a.jpg", "b.jpg"), "Trip"))
    }

    @Test fun whatAsksComesFirstAndWhatIsOverLast() {
        val tag = SendTag("s", 0, 2)
        val asks = cameCards(listOf(Sharing.Incoming("1", "a.jpg", "image/jpeg", 10, "t", "Tablet", Sharing.InPhase.Asking, send = tag),
            Sharing.Incoming("2", "b.jpg", "image/jpeg", 10, "t", "Tablet", Sharing.InPhase.Asking, send = tag.copy(at = 1))), CardTitles())
        assertEquals("two files, one question", 1, asks.size)
        assertTrue(asks.single().asks)
        val sent = sentCards(listOf(out(1, "a.jpg", Sharing.Phase.Done), out(2, "b.jpg", Sharing.Phase.Failed, send = 2), out(3, "c.jpg", Sharing.Phase.Sending, send = 3)), CardTitles())
        assertEquals(listOf(0, 1, 2, 3), ordered(sent + asks).map { it.rank })
    }

    @Test fun aBackupIsOneCardWithTheFilesStillToStart() {
        val rows = listOf(CloudTransfer("a", "1.jpg", upload = true, total = 10, done = 10, state = CloudTransfer.State.Done, backup = true, batch = "b", title = "Camera"),
            CloudTransfer("b", "2.jpg", upload = true, total = 10, done = 5, state = CloudTransfer.State.Running, backup = true, batch = "b", title = "Camera"),
            CloudTransfer("c", "film.mkv", upload = false, total = 10, state = CloudTransfer.State.Failed, error = "No room"))
        val queue = listOf(CameraBackup.Queued("k", "3.jpg", 20, "1", batch = "b", title = "Camera"))
        val cards = cloudCards(rows.map { "1" to it }, queue, CardTitles(), offline = setOf("1"), canRetry = { _, _ -> true })
        assertEquals(listOf("Camera", "film.mkv"), cards.map { it.title })
        val camera = cards[0].legs.single()
        assertEquals(3, camera.count); assertEquals(40L, camera.bytes); assertEquals(15L, camera.done)
        assertTrue("no connection", camera.out)
        assertTrue(cards[1].trouble && cards[1].retry); assertEquals("From Qefto Cloud", cards[1].whom)
    }

    @Test fun theMarkStaysUntilWhatDidntGoIsLookedAt() {
        val sent = sentCards(listOf(out(1, "a.jpg", Sharing.Phase.Failed).copy(over = 5)), CardTitles())
        assertEquals(Missed(hub = true), Transfers.missed(sent, emptySet()))
        assertEquals("looked at", Missed(), Transfers.missed(sent, setOf(sent.single().id + "@5")))
        val again = sentCards(listOf(out(1, "a.jpg", Sharing.Phase.Failed).copy(over = 9)), CardTitles())
        assertEquals("it failed again", Missed(hub = true), Transfers.missed(again, setOf(sent.single().id + "@5")))
        val cloud = cloudCards(listOf("1" to CloudTransfer("c", "film.mkv", upload = true, state = CloudTransfer.State.Failed)), emptyList(), CardTitles())
        assertEquals(Missed(other = true), Transfers.missed(cloud, emptySet()))
        // What someone else sent and stopped isn't this phone's trouble.
        val came = cameCards(listOf(Sharing.Incoming("1", "a.jpg", "", 10, "t", "Tablet", Sharing.InPhase.Failed)), CardTitles())
        assertEquals(Missed(), Transfers.missed(came, emptySet()))
    }

    // ---- Phone files ---------------------------------------------------------------------------------------------------

    @Test fun aJobOnPhoneFilesIsACardGoingAndOver() {
        val job = FileJobs.Running(FileJobs.Kind.Move, 3, "Movies", "1.mp4", 150, 300, 0, finished = 1, id = 7, items = List(3) { FileJobs.Item("$it.mp4", 100, false) })
        val going = fileCards(job, emptyList()).single()
        assertEquals("Moving 3 items", going.title); assertEquals("To Movies", going.whom)
        assertEquals(listOf(FileAt.Done, FileAt.Now, FileAt.Next), going.legs.single().files.map { it.at })
        assertEquals(50, going.legs.single().percent)
        val over = fileCards(null, listOf(FileJobs.Past(job, FileJobs.Outcome(FileJobs.Kind.Move, 3, 3, "Movies"), 9))).single()
        assertTrue(over.quiet); assertEquals("Moved to Movies", over.whom)
        val part = fileCards(null, listOf(FileJobs.Past(job, FileJobs.Outcome(FileJobs.Kind.Move, 3, 2, "Movies"), 9))).single()
        assertTrue(part.trouble); assertEquals("1 file didn't go.", failWords(part.legs.single()))
    }
}
