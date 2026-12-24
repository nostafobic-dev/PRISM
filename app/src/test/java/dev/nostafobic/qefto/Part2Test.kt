package dev.nostafobic.qefto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.files.FileJobs
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 2.0.1 part 2 (owner's items 3, 4, 11 and the Solana address): one progress system for every job (the top bar's
 * mark, its window, the pop-up for a job you start), the hub mark's activity and window, no red dots for running work,
 * and About's third address. Pictures: app/build/screenshots/p2-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Part2Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After fun tearDown() {
        Jobs.reset()
        HubService.current.value?.close(); HubService.current.value = null
    }

    private val laptop = ShareDevice("pc", "Laptop", host = false, app = false)
    private val phone = ShareDevice("p2", "Pixel", host = false, app = true)

    private fun job(key: String, kind: JobKind, title: String, done: Int, total: Int, progress: Float?, home: Destination? = null,
        announce: Boolean = true, listed: Boolean = true) =
        WorkJob(key, kind, title, "clip.mp4", done, total, progress, home, announce, JobStop.Tracked(key), listed)

    // --- The jobs, from each side -------------------------------------------------------------------------------------

    @Test fun aRunCountsWhatFinishedUntilTheGroupIsIdle() {
        val runs = JobRuns()
        assertEquals(0 to 3, runs.count("g", listOf("a", "b", "c")))
        assertEquals(1 to 3, runs.count("g", listOf("b", "c")))
        assertEquals("one added later counts in the same run", 1 to 4, runs.count("g", listOf("b", "c", "d")))
        assertEquals(0 to 0, runs.count("g", emptyList()))
        assertEquals("a new run starts from nothing", 0 to 1, runs.count("g", listOf("e")))
        // A group no source counted in a look is idle too.
        runs.look { runs.count("other", listOf("x")) }
        assertEquals(0 to 1, runs.count("g", listOf("f")))
    }

    @Test fun filesGoingBetweenDevicesAreTwoJobsAndAnAskingFileIsNone() {
        val runs = JobRuns()
        val sending = listOf(
            Sharing.Outgoing(1, 1, "a.mp4", 1000, laptop, Sharing.Phase.Sending, done = 500),
            Sharing.Outgoing(2, 1, "b.mp4", 1000, laptop, Sharing.Phase.Waiting))
        val asking = Sharing.Incoming("x", "c.jpg", "image/jpeg", 10, "p2", "Pixel", Sharing.InPhase.Asking)
        var jobs = hubJobs(sending, listOf(asking), runs)
        assertEquals(1, jobs.size)
        val send = jobs.single()
        assertEquals("Sending 2 files to Laptop", send.title)
        // 371: the upload is the first half, saving it there the second.
        assertEquals(0.125f, send.progress!!, 0.001f)
        assertTrue(send.announce); assertEquals(JobStop.Sending, send.stop); assertEquals(Destination.HubShare, send.home)
        // The first file arrives; one starts coming in.
        val coming = Sharing.Incoming("y", "d.jpg", "image/jpeg", 1000, "p2", "Pixel", Sharing.InPhase.Receiving, done = 400)
        jobs = hubJobs(listOf(sending[0].copy(phase = Sharing.Phase.Done, done = 1000), sending[1].copy(phase = Sharing.Phase.Sending, done = 0)),
            listOf(asking, coming), runs)
        assertEquals("1 / 2", jobs[0].count)
        val get = jobs[1]
        assertEquals("Receiving 1 file from Pixel", get.title)
        assertFalse("nobody here started it: no pop-up", get.announce)
        assertEquals(JobStop.Receiving(listOf("y")), get.stop)
        assertEquals(0.4f, get.progress!!, 0.001f)
    }

    @Test fun aFileJobSaysItsItemsAndADeleteHasItsOwnTitle() {
        val copy = fileJob(FileJobs.Running(FileJobs.Kind.Copy, 12, "Download", "a.jpg", done = 300, bytes = 1200, waiting = 1, finished = 3))!!
        assertEquals("Copying 12 items to Download", copy.title)
        assertEquals("3 / 12", copy.count)
        assertEquals(25, copy.percent)
        assertEquals("a.jpg · 1 more waiting", copy.detail)
        assertFalse("Browse doesn't list it: the pop-up shows there too", copy.listed)
        val delete = fileJob(FileJobs.Running(FileJobs.Kind.Delete, 1, "Pictures", "Old", done = 0, bytes = 0, waiting = 0))!!
        assertEquals("Deleting an item", delete.title)
        assertEquals(JobKind.Delete, delete.kind)
        assertNull("one item: no count", delete.count)
        assertNull(fileJob(null))
    }

    @Test fun downloadsAreOneJobAcrossAPlaylist() {
        val runs = JobRuns()
        fun dl(id: String, state: JobState, percent: Float) = DownloadJob(id = id, plan = DownloadPlan("https://example.com/$id", "Video $id", "", false,
            "mp4", 720, "", "", emptyList(), dev.nostafobic.qefto.Destination()), state = state, percent = percent)
        var job = downloadJob(listOf(dl("a", JobState.DOWNLOADING, 50f), dl("b", JobState.QUEUED, 0f)), runs)!!
        assertEquals("Downloading 2 items", job.title)
        assertEquals(0.25f, job.progress!!, 0.001f)
        job = downloadJob(listOf(dl("a", JobState.DONE, 100f), dl("b", JobState.DOWNLOADING, 20f)), runs)!!
        assertEquals("1 / 2", job.count)
        assertEquals(0.6f, job.progress!!, 0.001f)
        assertEquals(JobStop.Downloads(listOf("b")), job.stop)
        assertNull(downloadJob(listOf(dl("a", JobState.DONE, 100f)), runs))
    }

    @Test fun cloudTransfersGroupByAccountAndKindAndTheBackupFollowsItsPass() {
        val runs = JobRuns()
        val rows = listOf(
            "1" to CloudTransfer("u1", "a.jpg", upload = true, done = 50, total = 100, state = CloudTransfer.State.Running),
            "1" to CloudTransfer("u2", "b.jpg", upload = true, total = 100),
            "1" to CloudTransfer("d1", "c.mp4", upload = false, total = 100),
            "1" to CloudTransfer("m1", "d.pdf", upload = true, total = 100, moveTo = "the Safe"),
            "2" to CloudTransfer("u3", "e.jpg", upload = true, total = 100),
            "1" to CloudTransfer("old", "f.jpg", upload = true, total = 100, state = CloudTransfer.State.Done),
            "1" to CloudTransfer("bk", "g.jpg", upload = true, done = 100, total = 400, state = CloudTransfer.State.Running, backup = true),
        )
        val pass = CameraBackup.Pass(index = 2, count = 10, name = "g.jpg", size = 400, before = 900, bytes = 2000)
        val jobs = cloudJobs(rows, pass, runs) { id -> "@acc$id" }
        val byTitle = jobs.associateBy { it.title }
        assertEquals(setOf("Backing up 10 files", "Uploading 2 files", "Downloading 1 file from the cloud", "Moving 1 file to the Safe", "Uploading 1 file"),
            byTitle.keys)
        val backup = byTitle.getValue("Backing up 10 files")
        assertEquals("2 / 10", backup.count)
        assertEquals(0.5f, backup.progress!!, 0.001f)
        assertFalse(backup.announce)
        assertEquals(JobStop.Backup, backup.stop)
        val up = byTitle.getValue("Uploading 2 files")
        assertEquals(0.25f, up.progress!!, 0.001f)
        assertEquals(JobStop.CloudRows("1", listOf("u1", "u2")), up.stop)
        assertEquals("a.jpg · @acc1", up.detail)
        assertFalse("opening or saving a cloud file has its own ring", byTitle.getValue("Downloading 1 file from the cloud").announce)
        assertTrue(byTitle.getValue("Moving 1 file to the Safe").announce)
    }

    @Test fun aTrackedJobStepsAndItsCancelRuns() {
        var cancelled = false
        val tracker = Jobs.track(JobKind.Delete, "Deleting 4 items from the cloud", 4) { cancelled = true }
        tracker.step(1, "a.jpg")
        val job = Jobs.trackedNow.value.values.single()
        assertEquals("1 / 4", job.count)
        assertEquals("a.jpg", job.detail)
        Jobs.stop(context, job)
        assertTrue(cancelled)
        tracker.end()
        assertTrue(Jobs.trackedNow.value.isEmpty())
    }

    @Test fun theRingIsAllTheJobsTogether() {
        assertEquals(0f, overallProgress(emptyList()), 0f)
        assertEquals(0.5f, overallProgress(listOf(job("a", JobKind.Copy, "A", 0, 1, 0.2f), job("b", JobKind.Upload, "B", 0, 1, 0.8f))), 0.001f)
        assertEquals("2 jobs running, 50 percent. Show what's running.", jobsLabel(listOf(job("a", JobKind.Copy, "A", 0, 1, 0.2f), job("b", JobKind.Upload, "B", 0, 1, 0.8f))))
    }

    // --- The pop-up's rules ---------------------------------------------------------------------------------------------

    @Test fun onlyANewJobSomeoneStartedGetsThePopupAndNotOnItsOwnPage() {
        val ui = JobsUi()
        val old = job("old", JobKind.Upload, "Uploading", 0, 1, 0f)
        ui.look(listOf(old), Destination.Cloud)
        assertNull("what ran as QEFTO opened isn't new", ui.candidate)
        ui.look(listOf(old, job("in", JobKind.Receive, "Receiving", 0, 1, 0f, announce = false)), Destination.Cloud)
        assertNull("files coming in get no pop-up", ui.candidate)
        ui.look(listOf(old, job("dl", JobKind.Download, "Video", 0, 1, 0f, home = Destination.Queue)), Destination.Queue)
        assertNull("the Queue already shows a download", ui.candidate)
        ui.look(listOf(old, job("files", JobKind.Copy, "Copying", 0, 3, 0f, home = Destination.Files, listed = false)), Destination.Files)
        assertEquals("Browse doesn't list a copy, so it pops up there", "files", ui.candidate)
    }

    // --- On screen -------------------------------------------------------------------------------------------------------

    @Test fun theMarkFillsWithEveryJobAndGrowsIntoItsWindow() {
        val jobs = mutableStateOf(listOf(job("files", JobKind.Copy, "Copying 12 items to Download", 3, 12, 0.3f, Destination.Files, listed = false)))
        val ui = JobsUi()
        var pages = 0
        var opened: Destination? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().qeftoField()) {
                    Row(Modifier.align(Alignment.TopEnd).padding(QeftoSpace.l), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s),
                        verticalAlignment = Alignment.CenterVertically) { JobsMark(jobs.value, ui, transfers = { pages++ }) }
                    JobsLayer(jobs.value, ui, Destination.Download) { opened = it }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        capture("p2-mark-one")
        // (Not started here, so no pop-up covers the mark in this test; the next one is about the pop-up.)
        jobs.value = jobs.value + job("cloud:1|up", JobKind.Upload, "Uploading 40 files", 10, 40, 0.25f, Destination.CloudBackup, announce = false) +
            job("downloads", JobKind.Download, "Downloading 3 items", 1, 3, 0.5f, Destination.Queue, announce = false)
        applied()
        compose.mainClock.advanceTimeBy(1_500)
        capture("p2-mark-several")
        // 2.1.1 (N-407): a tap opens Transfers, holding it the window.
        compose.onNode(hasContentDescription("3 jobs running", substring = true)).performClick()
        assertFalse(ui.open); assertEquals(1, pages)
        compose.onNode(hasContentDescription("3 jobs running", substring = true)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)
        assertTrue(ui.open)
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("Running now").assertExists()
        compose.onNodeWithText("Cancel all").assertExists()
        compose.onNodeWithContentDescription("Cancel Uploading 40 files").assertExists()
        compose.onNodeWithText("10 / 40 · 25%").assertExists()
        capture("p2-window")
        compose.onNodeWithText("Uploading 40 files").performClick()
        assertEquals(Destination.CloudBackup, opened)
        assertFalse(ui.open)
        // Every job ends: a tick for a moment, then the mark goes.
        jobs.value = emptyList()
        applied()
        compose.mainClock.advanceTimeBy(400)
        compose.onNode(hasContentDescription("All done", substring = true)).assertExists()
        compose.mainClock.advanceTimeBy(2_000)
        assertTrue(compose.onAllNodes(hasContentDescription("All done", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test fun aJobYouStartPopsUpWithItsCountAndHidesIntoTheMark() {
        val jobs = mutableStateOf(emptyList<WorkJob>())
        val ui = JobsUi()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().qeftoField()) {
                    Row(Modifier.align(Alignment.TopEnd).padding(QeftoSpace.l)) { JobsMark(jobs.value, ui) }
                    JobsLayer(jobs.value, ui, Destination.Cloud) { }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        // 2.1.0 (371): a move waits; a delete shows at once (Final371JumpsTest).
        jobs.value = listOf(job("track:1", JobKind.Move, "Moving 40 items to Pictures", 12, 40, 0.3f, listed = false))
        applied()
        compose.mainClock.advanceTimeBy(JobPopup.SHOW_AFTER_MS / 2)
        assertNull("not before a moment has passed", ui.popup)
        compose.mainClock.advanceTimeBy(JobPopup.SHOW_AFTER_MS)
        assertEquals("track:1", ui.popup)
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("12 / 40").assertExists()
        compose.onNodeWithText("Hide").assertExists()
        compose.onNodeWithText("Cancel").assertExists()
        capture("p2-popup")
        compose.onNodeWithText("Hide").performClick()
        assertNull(ui.popup)
        assertTrue("it goes into the mark", ui.hidden)
        compose.mainClock.advanceTimeBy(200)
        capture("p2-popup-hiding")
        compose.mainClock.advanceTimeBy(800)
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasText("12 / 40")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun theWindowAndThePopupInALightThemeAndOnItsSide() {
        val jobs = listOf(job("files", JobKind.Move, "Moving 3 items to Pictures", 1, 3, 0.4f, Destination.Files, listed = false),
            job("track:2", JobKind.Delete, "Deleting 40 items from the cloud", 12, 40, 0.3f, listed = false))
        val ui = JobsUi()
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize().qeftoField()) {
                    Row(Modifier.align(Alignment.TopEnd).padding(QeftoSpace.l)) { JobsMark(jobs, ui) }
                    JobsLayer(jobs, ui, Destination.Files) { }
                }
            }
        }
        compose.runOnIdle { ui.open = true }
        capture("p2-window-light")
        compose.runOnIdle { ui.open = false; ui.popup = "track:2" }
        capture("p2-popup-light")
    }

    @Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xxhdpi")
    @Test fun theHubWindowScrollsOnAPhoneOnItsSide() {
        val runtime = HubRuntime(context, port = 0)
        runtime.urls = listOf("https://192.168.1.20:31125", "https://10.0.0.4:31125")
        HubService.current.value = runtime
        val ui = HubMarkUi()
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().qeftoField()) {
                    Row(Modifier.align(Alignment.TopEnd).padding(QeftoSpace.l)) { HubIndicator(ui) { } }
                    HubWindow(ui, emptyList()) { }
                }
            }
        }
        compose.runOnIdle { ui.open = true }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Stop the hub").assertExists()
        capture("p2-hub-window-land")
    }

    // --- The hub mark ----------------------------------------------------------------------------------------------------

    @Test fun theHubMarkSaysWhatTheHubDoes() {
        assertNull(hubActivity(hosting = false, joined = false, live = false, totals = null))
        assertEquals("Hub", hubActivity(true, false, false, null)!!.label)
        assertEquals("Joined", hubActivity(false, true, false, null)!!.label)
        assertEquals(HubActivity("Live", true, null), hubActivity(true, false, true, null))
        val sending = hubActivity(true, false, true, TransferTotals(2, 450, 1000, receiving = false))!!
        assertEquals("Sending 45%", sending.label)
        assertEquals(0.45f, sending.progress!!, 0.001f)
        assertEquals("Receiving 10%", hubActivity(false, true, false, TransferTotals(1, 100, 1000, receiving = true))!!.label)
    }

    @Test fun holdingTheHubMarkGrowsItIntoTheHubsWindow() {
        val runtime = HubRuntime(context, port = 0)
        runtime.urls = listOf("https://192.168.1.20:31125")
        HubService.current.value = runtime
        val ui = HubMarkUi()
        var opened: Destination? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().qeftoField()) {
                    Row(Modifier.align(Alignment.TopEnd).padding(QeftoSpace.l)) { HubIndicator(ui) { opened = Destination.Hub } }
                    HubWindow(ui, emptyList()) { opened = it }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNode(hasContentDescription("The hub is on", substring = true)).performTouchInput { longClick() }
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue(ui.open)
        compose.onNodeWithText("Hub is running").assertExists()
        compose.onNodeWithText("https://192.168.1.20:31125").assertExists()
        compose.onNodeWithText("Nobody else yet").assertExists()
        compose.onNodeWithText("Stop the hub").assertExists()
        compose.onNodeWithText("Copy address").assertExists()
        capture("p2-hub-window")
        compose.onNode(androidx.compose.ui.test.hasText("Broadcast") and androidx.compose.ui.test.hasClickAction()).performClick()
        assertEquals(Destination.HubBroadcast, opened)
        assertFalse(ui.open)
    }

    // --- About ------------------------------------------------------------------------------------------------------------

    @Test fun aboutHasTheSolanaAddressWithItsWarning() {
        compose.setContent { QeftoTheme { Box(Modifier.fillMaxSize().qeftoField()) { QeftoPage { AboutCards() } } } }
        compose.onNodeWithText(About.SOLANA_ADDRESS).assertExists()
        compose.onNodeWithText("Send only on Solana. Coins sent on another network can be lost.").assertExists()
        compose.onNodeWithText(About.BSC_ADDRESS).assertExists()
    }

    /** A state changed outside the composition while the test drives the clock: tell Compose. */
    private fun applied() = androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()

    private fun capture(name: String) {
        compose.mainClock.advanceTimeBy(300)
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
