package dev.nostafobic.qefto

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.CameraBackupStopReceiver
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.backupNotice
import dev.nostafobic.qefto.cloud.noticeRows
import dev.nostafobic.qefto.files.FileJobs
import dev.nostafobic.qefto.files.fileJobNotice
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * rc20 (owner: "add a progress notification for automatic folder backup. Now, it doesn't show a live progress bar for
 * folder backup. Look out if it lacks somewhere else, and fix it."): folder backup's notification follows the whole
 * pass with a bar, the bytes, speed and Stop; copying, moving and compressing phone files have one too, and go on when
 * the Files screen is left.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Rc20Test {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun work() {
        runCatching { WorkManager.getInstance(context) }.onFailure { WorkManager.initialize(context, Configuration.Builder().build()) }
    }

    @After fun reset() {
        CameraBackup.save(context, CameraBackup.Settings())
        Cloud.get(context).transferState.value = emptyList()
    }

    @Test fun theBackupNoticeFollowsTheWholePass() {
        val looking = backupNotice(null, 0, null)
        assertEquals("Folder backup", looking.title)
        assertEquals("Looking for new files in your folders", looking.text)
        assertNull("no bar until files go up", looking.percent)

        // The third of 40 files: 1 GB of the 4 GB before it, 50 MB of its own 100 MB sent.
        val pass = CameraBackup.Pass(index = 2, count = 40, name = "IMG_2041.jpg", size = 100_000_000, before = 1_000_000_000, bytes = 4_000_000_000)
        val notice = backupNotice(pass, 50_000_000, 10_000_000f)
        assertEquals("Backing up 3 of 40 files", notice.title)
        assertEquals("IMG_2041.jpg · 1.05 GB / 4.00 GB", notice.text)
        assertEquals("the speed and the whole pass's time left", "10 MB/s · 5 min left", notice.sub)
        assertEquals(26, notice.percent)
        // A file whose row says more than its size (its size changed) doesn't run past it.
        assertEquals(27, backupNotice(pass, 900_000_000, null).percent)
        assertEquals("Backing up a file", backupNotice(pass.copy(index = 0, count = 1), 0, null).title)
        // Sizes not known: the bar goes by files.
        assertEquals(50, backupNotice(pass.copy(index = 20, bytes = 0, before = 0, size = 0), 0, null).percent)
    }

    @Test fun aPassCountsPhotosThenFolderFiles() {
        val seen = mutableListOf<CameraBackup.Pass>()
        val counter = CameraBackup.PassCounter(3, 600, seen::add)
        counter.start("a.jpg", 100); counter.done(100)
        counter.done(200) // a folder taken off the list meanwhile: skipped, but counted as past
        counter.start("c.pdf", 300)
        assertEquals(listOf(0, 2), seen.map { it.index })
        assertEquals(listOf(0L, 300L), seen.map { it.before })
        assertTrue(seen.all { it.count == 3 && it.bytes == 600L })
    }

    @Test fun theBackupNotificationHasABarStopAndNothingPrivateOnTheLockScreen() {
        val pass = CameraBackup.Pass(2, 40, "IMG_2041.jpg", 100_000_000, 1_000_000_000, 4_000_000_000)
        val n = CameraBackup.notification(context, backupNotice(pass, 50_000_000, 10_000_000f))
        assertEquals(100, n.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(26, n.extras.getInt(Notification.EXTRA_PROGRESS))
        assertFalse(n.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
        assertEquals("Backing up 3 of 40 files", n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("10 MB/s · 5 min left", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertEquals(listOf("Stop"), n.actions.map { it.title.toString() })
        assertNotNull("tapping it opens QEFTO", n.contentIntent)
        assertTrue("a Live Update while files go up", n.extras.getBoolean(LiveUpdate.REQUEST))
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility)
        assertEquals("Backing up to QEFTO Cloud", n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertTrue((n.flags and Notification.FLAG_ONGOING_EVENT) != 0)

        val looking = CameraBackup.notification(context, backupNotice(null, 0, null))
        assertTrue("looking: a moving bar", looking.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
        assertFalse("looking: no chip in the status bar", looking.extras.getBoolean(LiveUpdate.REQUEST))
    }

    @Test fun theCloudNoticeLeavesTheBackupsFilesToItsOwn() {
        val mine = CloudTransfer("u", "Report.pdf", upload = true, total = 10, state = CloudTransfer.State.Waiting)
        val backup = CloudTransfer("b", "IMG_1.jpg", upload = true, total = 10, state = CloudTransfer.State.Running, backup = true)
        assertEquals(listOf(mine), noticeRows(listOf(mine, backup)))
        assertTrue(noticeRows(listOf(backup)).isEmpty())
    }

    @Test fun stopOnTheBackupNotificationStopsThisPassAndKeepsBackupOn() {
        CameraBackup.save(context, CameraBackup.Settings(folders = listOf("/storage/emulated/0/Documents")))
        val cloud = Cloud.get(context)
        val mine = CloudTransfer("u", "Report.pdf", upload = true, total = 10, state = CloudTransfer.State.Waiting)
        val backup = CloudTransfer("b", "IMG_1.jpg", upload = true, total = 10, state = CloudTransfer.State.Running, backup = true)
        cloud.transferState.value = listOf(mine, backup)
        CameraBackupStopReceiver().onReceive(context, Intent())
        assertEquals("the backup's file leaves Backup's list (a stop isn't a failure); the user's own upload stays",
            listOf(mine), cloud.transfers.value)
        fun waiting(name: String) = WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get(10, TimeUnit.SECONDS)
            .filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
        assertEquals("the automatic check stays", 1, waiting("qefto-camera-periodic").size)
        assertEquals("the wake-up for new files stays", 1, waiting("qefto-camera-trigger").size)
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains(".cloud.CameraBackupStopReceiver"))
        assertTrue(manifest.contains(".files.FileJobService"))
    }

    @Test fun fileJobsReadLikeTheOtherTransfers() {
        val copying = FileJobs.Running(FileJobs.Kind.Copy, 3, "Download", "Holiday.mp4", 1_200_000_000, 3_400_000_000, 1)
        val notice = fileJobNotice(copying, 20_000_000f)
        assertEquals("Copying 3 items to Download", notice.title)
        assertEquals("Holiday.mp4 · 1.20 GB / 3.40 GB · 1 more waiting", notice.text)
        assertEquals("20 MB/s · 2 min left", notice.sub)
        assertEquals(35, notice.percent)
        assertEquals("Moving an item to Pictures", fileJobNotice(copying.copy(kind = FileJobs.Kind.Move, count = 1, into = "Pictures"), null).title)
        assertEquals("Compressing 2 items into Trip.zip", fileJobNotice(copying.copy(kind = FileJobs.Kind.Zip, count = 2, into = "Trip.zip"), null).title)
        assertNull(fileJobNotice(copying.copy(bytes = 0), null).percent)
    }

    private fun <T> await(result: () -> T?): T {
        val until = System.currentTimeMillis() + 20_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            result()?.let { return it }
            assertTrue("finished in time", System.currentTimeMillis() < until)
            Thread.sleep(20)
        }
    }

    @Test fun copyingMovingAndCompressingRunOnQeftosOwnScopeWithTheirBytes() {
        val root = File(context.cacheDir, "rc20").apply { deleteRecursively(); mkdirs() }
        val from = File(root, "from").apply { mkdirs() }
        val to = File(root, "to").apply { mkdirs() }
        val big = File(from, "big.bin").apply { writeBytes(ByteArray(24_000_000) { (it % 251).toByte() }) }
        val folder = File(from, "album").apply { mkdirs(); File(this, "a.txt").writeText("a"); File(this, "b.txt").writeText("bb") }

        // Its bytes are counted as they go: the notification's bar.
        var most = 0L
        val watch = Thread { while (!Thread.currentThread().isInterrupted) { FileJobs.running.value?.let { most = maxOf(most, it.done) }; try { Thread.sleep(1) } catch (e: InterruptedException) { break } } }
        watch.start()
        var copied: FileJobs.Outcome? = null
        FileJobs.copy(context, listOf(big, folder), to, moving = false) { copied = it }
        val copy = await { copied }
        watch.interrupt()
        assertEquals(2, copy.ok)
        assertFalse(copy.stopped)
        assertArrayEquals(big.readBytes(), File(to, "big.bin").readBytes())
        assertEquals("bb", File(to, "album/b.txt").readText())
        assertTrue("its bytes were counted: $most", most > 0)
        assertNull("nothing running once it's done", FileJobs.running.value)

        var moved: FileJobs.Outcome? = null
        val into = File(root, "into").apply { mkdirs() }
        FileJobs.copy(context, listOf(big), into, moving = true) { moved = it }
        assertEquals(1, await { moved }.ok)
        assertFalse("moved: gone from where it was", big.exists())
        assertTrue(File(into, "big.bin").isFile)

        var zipped: FileJobs.Outcome? = null
        FileJobs.zip(context, listOf(folder), root, "Album") { zipped = it }
        val zip = await { zipped }.zip
        assertNotNull(zip)
        assertEquals("Album.zip", zip!!.name)
        val names = java.util.zip.ZipFile(zip).use { z -> z.entries().toList().map { it.name } }
        assertTrue(names.toString(), names.containsAll(listOf("album/a.txt", "album/b.txt")))
    }

    @Test fun theFileServiceStartedAfterItsJobEndedStillEntersTheForegroundAndGoes() {
        // Started 0.7 s into a job that ended just then: Android closes an app whose service started for the
        // foreground stops without entering it.
        assertNull(FileJobs.running.value)
        val controller = org.robolectric.Robolectric.buildService(dev.nostafobic.qefto.files.FileJobService::class.java).create()
        controller.startCommand(0, 1)
        val service = shadowOf(controller.get())
        assertTrue("it entered the foreground and left it (id ${service.lastForegroundNotificationId}, removed ${service.isLastForegroundNotificationAttached})", service.isForegroundStopped)
        assertEquals(797, service.lastForegroundNotificationId)
        assertTrue("and stopped", service.isStoppedBySelf)
    }

    @Test fun cancelStopsTheJobAndSaysSo() {
        val root = File(context.cacheDir, "rc20-cancel").apply { deleteRecursively(); mkdirs() }
        val files = (1..40).map { File(root, "f$it.bin").apply { writeBytes(ByteArray(1_000_000)) } }
        val to = File(root, "to").apply { mkdirs() }
        var outcome: FileJobs.Outcome? = null
        FileJobs.copy(context, files, to, moving = false) { outcome = it }
        FileJobs.cancelAll()
        val stopped = await { outcome }
        assertTrue("Cancel: it says it stopped", stopped.stopped)
        assertTrue("not all of it went: ${to.list()?.size}", (to.list()?.size ?: 0) < files.size)
        assertTrue("no half-written file is left", to.listFiles().orEmpty().all { it.length() == 1_000_000L })
        await { if (FileJobs.running.value == null) true else null }
    }
}
