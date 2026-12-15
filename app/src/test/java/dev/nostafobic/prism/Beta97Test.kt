package dev.nostafobic.prism

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.cloud.ChannelMessage
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudBackend
import dev.nostafobic.prism.cloud.CloudCrypto
import dev.nostafobic.prism.cloud.CloudEngine
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudSource
import dev.nostafobic.prism.cloud.CloudTransfer
import dev.nostafobic.prism.cloud.CloudTransferException
import dev.nostafobic.prism.cloud.folderTwins
import dev.nostafobic.prism.cloud.openForTest
import dev.nostafobic.prism.cloud.uploadFolder
import dev.nostafobic.prism.design.ClockDial
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Calendar
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * beta97 (the owner's list, batch 4: new features): Open with PRISM and Upload to PRISM Cloud from other apps, a folder's
 * files already in the cloud moved in instead of sent twice, starred cloud folders, a download time on a clock.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta97Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity

    @After fun reset() { Cloud.get(context).openForTest(null, null, null) }

    private class Memory : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, ByteArray>()
        val captioned = sortedMapOf<Long, String>()
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long =
            ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> captioned[it] = c } } }
        override suspend fun captionLimit() = 1024
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it] ?: captioned[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File =
            File.createTempFile("prism-dl", ".part").apply { writeBytes(documents[id] ?: throw CloudTransferException("missing")); deleteOnExit() }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it); captioned.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun until(seconds: Int = 20, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!check()) { shadowOf(Looper.getMainLooper()).idle(); if (System.currentTimeMillis() > end) fail("timed out"); Thread.sleep(10) }
    }

    // --- Open with PRISM, Upload to PRISM Cloud ---------------------------------------------------------------------

    @Test fun otherAppsCanOpenVideosSongsAndPicturesInPrismAndUploadAnyFile() {
        val pm = context.packageManager
        for (type in listOf("video/mp4", "audio/mpeg", "image/jpeg")) {
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://media.example/1"), type)
            assertTrue("Open with PRISM offers $type", pm.queryIntentActivities(view, 0).any { it.activityInfo.name.endsWith(".OpenWithActivity") })
        }
        val pdf = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://media.example/2"), "application/pdf")
        assertFalse("not a PDF", pm.queryIntentActivities(pdf, 0).any { it.activityInfo.name.endsWith(".OpenWithActivity") })
        val send = Intent(Intent.ACTION_SEND).setType("application/zip")
        assertTrue("Upload to PRISM Cloud in the share sheet", pm.queryIntentActivities(send, 0).any { it.activityInfo.name.endsWith(".CloudShareActivity") })
        // Only what another app lends: never a raw path, nor PRISM's own files.
        val shared = Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(
            Uri.parse("content://com.example.files/doc/1/Report.pdf"), Uri.parse("file:///sdcard/secret.txt"),
            Uri.parse("content://${context.packageName}.files/private/key")))
        assertEquals(listOf("Report.pdf"), OpenWith.shared(context, shared).map { it.name })
    }

    // --- A folder's files already in the cloud move in ----------------------------------------------------------------

    @Test fun aFoldersFilesAlreadyInTheCloudMoveInInsteadOfGoingUpTwice() {
        val channel = Memory()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        val photo = Random(1).nextBytes(30_000)
        val old = runBlocking {
            val archive = engine.makeFolder(CloudIndex.ROOT, "Archive", true).id
            engine.upload(CloudSource("beach.jpg", photo.size.toLong(), "image/jpeg", 0, { ByteArrayInputStream(photo) }), archive)
        }
        val folder = temp.newFolder("Holiday")
        File(folder, "IMG_1.jpg").writeBytes(photo)                       // already in the cloud, as Archive/beach.jpg
        File(folder, "IMG_2.jpg").writeBytes(Random(2).nextBytes(30_000)) // new
        val cloud = Cloud.get(context)
        cloud.openForTest(engine, null, null)
        val twins = runBlocking { cloud.folderTwins(listOf(folder)) }
        assertEquals(listOf("IMG_1.jpg"), twins.map { it.file.name })
        assertEquals(old.id, twins.single().node.id)
        assertTrue("says where it is", twins.single().where.contains("Archive"))
        val sentBefore = channel.documents.size
        runBlocking { cloud.uploadFolder(folder, emptyList(), moves = twins.associate { it.file.path to it.node.id }) }
        until { cloud.transfers.value.isNotEmpty() && cloud.transfers.value.all { it.state == CloudTransfer.State.Done } }
        val holiday = engine.index.children(CloudIndex.ROOT).first { it.name == "Holiday" }
        val inside = engine.index.children(holiday.id).map { it.name }.toSet()
        assertEquals("the old copy moved in, the new one went up", setOf("beach.jpg", "IMG_2.jpg"), inside)
        assertEquals("only the new file was sent", sentBefore + 1, channel.documents.size)
        assertTrue("it left Archive", engine.index.children(engine.index.children(CloudIndex.ROOT).first { it.name == "Archive" }.id).isEmpty())
    }

    // --- Starred cloud folders --------------------------------------------------------------------------------------

    @Test fun starredCloudFoldersAreRemembered() {
        // rc32: the stars are the account's (Cloud.stars), the first account's kept where they always were.
        val stars = dev.nostafobic.prism.cloud.Cloud.get(context).stars
        stars.clear()
        stars.set("a", true); stars.set("b", true); stars.set("a", false)
        assertEquals(setOf("b"), stars.ids.value)
        stars.toggle("c")
        assertEquals(setOf("b", "c"), stars.ids.value)
        stars.clear()
        assertTrue(stars.ids.value.isEmpty())
    }

    // --- A download time on a clock ---------------------------------------------------------------------------------

    @Test fun aDownloadTimeIsWithinTheNext72Hours() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 11, 15, 10, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val tomorrow = DownloadScheduler.at(1, 2, 35, now)
        assertEquals(1, DownloadScheduler.dayOf(tomorrow, now))
        assertEquals("Tomorrow", DownloadScheduler.dayName(1, now))
        assertEquals("Today", DownloadScheduler.dayName(0, now))
        assertTrue(DownloadScheduler.customAllowed(tomorrow, now))
        assertFalse("passed", DownloadScheduler.customAllowed(DownloadScheduler.at(0, 9, 0, now), now))
        assertFalse("beyond 72 h", DownloadScheduler.customAllowed(DownloadScheduler.at(3, 16, 0, now), now))
        assertTrue("just inside 72 h", DownloadScheduler.customAllowed(DownloadScheduler.at(3, 15, 5, now), now))
        assertEquals("in 11 h 25 min", DownloadScheduler.fromNow(tomorrow, now))
        assertEquals(tomorrow, DownloadScheduler.startTime(DownloadScheduler.When.Custom, now, custom = tomorrow))
        assertEquals("a time that passed starts now", 0, DownloadScheduler.startTime(DownloadScheduler.When.Custom, now, custom = now - 1))
    }

    @Test fun theClocksHandFollowsAFingerInFiveMinuteSteps() {
        var minutes by androidx.compose.runtime.mutableIntStateOf(0)
        compose.setContent {
            PrismTheme {
                Box(Modifier.fillMaxSize().background(PrismColors.Background).padding(24.dp)) {
                    ClockDial(minutes, { minutes = it }, Modifier.size(300.dp).testTag("dial"))
                }
            }
        }
        // A tap at three o'clock: 3:00; at the bottom: 6:00; a little past nine: 9:05.
        compose.onNodeWithTag("dial").performTouchInput { click(Offset(right - 20f, centerY)) }
        compose.waitForIdle()
        assertEquals(180, minutes)
        compose.onNodeWithTag("dial").performTouchInput { click(Offset(centerX, bottom - 20f)) }
        compose.waitForIdle()
        assertEquals(360, minutes)
        compose.onNodeWithTag("dial").performTouchInput {
            val r = width / 2f - 30f
            val a = Math.toRadians(180.0 + 2.5) // on screen: 3 o'clock is 0°, 6 is 90°, 9 is 180°
            click(Offset(centerX + (Math.cos(a) * r).toFloat(), centerY + (Math.sin(a) * r).toFloat()))
        }
        compose.waitForIdle()
        assertEquals(545, minutes)
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "beta97-clock.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
