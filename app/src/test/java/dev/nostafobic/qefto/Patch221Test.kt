package dev.nostafobic.qefto

import android.net.Uri
import android.media.MediaMetadataRetriever
import android.content.pm.ActivityInfo
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.ToastState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.clearFinished
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.lockSafe
import dev.nostafobic.qefto.cloud.CloudStreams
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.saveAll
import dev.nostafobic.qefto.cloud.stopTransfers
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SwipeToUnlock
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.Installers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** 2.2.1: a round of fixes. Each part says what it was. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi", application = Application::class)
class Patch221Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity
    private val cloud get() = Cloud.get(context)

    @After fun reset() {
        runCatching { cloud.stopTransfers() }
        cloud.clearFinished()
        cloud.openForTest(null, null, null)
        QeftoLang.set(ApplicationProvider.getApplicationContext(), Lang.English)
    }

    // --- The Safe: a file on its way to the phone when it locks ------------------------------------------------------

    /** A Telegram channel in memory; [gate], when set, holds each download until it opens. */
    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, ByteArray>()
        @Volatile var gate: CountDownLatch? = null
        @Volatile var asked = CountDownLatch(1)
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long =
            ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> texts[it] = c } } }
        override suspend fun captionLimit() = 1024
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            gate?.let { asked.countDown(); it.await(20, TimeUnit.SECONDS) }
            val bytes = synchronized(this) { documents[id] } ?: throw CloudTransferException("missing")
            return File.createTempFile("qefto-dl", ".bin").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { texts.toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun source(name: String, bytes: ByteArray) = CloudSource(name, bytes.size.toLong(), "application/octet-stream", 1_700_000_000_000, { ByteArrayInputStream(bytes) })

    private fun until(seconds: Int = 20, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!check()) {
            shadowOf(Looper.getMainLooper()).idle()
            if (System.currentTimeMillis() > end) fail("timed out")
            Thread.sleep(10)
        }
    }

    /** The phone's own storage, open to Qefto. */
    private fun storage(): File {
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("phone")
        val top = android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }.canonicalFile
        shadowOf(context.getSystemService(android.os.storage.StorageManager::class.java)).addStorageVolume(
            org.robolectric.shadows.StorageVolumeBuilder("primary", top, "Internal", android.os.Process.myUserHandle(), "mounted").setIsPrimary(true).build())
        shadowOf(context.getSystemService(android.app.AppOpsManager::class.java))
            .setMode("android:manage_external_storage", android.os.Process.myUid(), context.packageName, android.app.AppOpsManager.MODE_ALLOWED)
        return top
    }

    private val opened get() = File(context.cacheDir, StorageTidy.SAFE_OPENED)

    /** It failed once it was all there: locking deleted the half-written copy, and the next files said that the Safe was locked. */
    @Test fun filesOnTheirWayToThePhoneAreSavedWhenTheSafeLocks() {
        val channel = Channel()
        val key = CloudCrypto.randomKey()
        val safe = CloudEngine(channel, key, temp.newFolder(), safe = true)
        cloud.openForTest(null, safe, key)
        val contents = (1..3).associate { "Paper $it.pdf" to ByteArray(200_000) { b -> (b * it).toByte() } }
        val nodes = runBlocking { contents.map { (name, bytes) -> safe.upload(source(name, bytes), CloudIndex.ROOT) } }
        val folder = File(storage(), "Saved").apply { mkdirs() }
        channel.gate = CountDownLatch(1)
        var report: Cloud.SaveReport? = null
        val before = cloud.transfers.value.map { it.id }.toSet()
        cloud.saveAll(nodes.map { it to emptyList() }, Destination("direct", folder.path), CloudSpace.Safe) { report = it }
        assertTrue("the first one is on its way", channel.asked.await(20, TimeUnit.SECONDS))
        cloud.lockSafe()
        // Locked at once, as always: nothing can be opened, and the Safe's own key is gone from memory.
        assertNull(cloud.engineFor(CloudSpace.Safe))
        assertTrue(key.all { it == 0.toByte() })
        channel.gate!!.countDown()
        until { report != null }
        assertEquals("$report", 3, report!!.saved)
        assertNull(report!!.error)
        val rows = cloud.transfers.value.filter { it.id !in before }
        assertEquals(listOf(CloudTransfer.State.Done), rows.map { it.state }.distinct())
        for ((name, bytes) in contents) assertArrayEquals(name, bytes, folder.walkTopDown().first { it.name == name }.readBytes())
        assertEquals("no readable copy stays behind", emptyList<String>(), opened.walkTopDown().filter { it.isFile }.map { it.name }.toList())
    }

    /** One that was only to be opened isn't wanted any more, and its copy goes. */
    @Test fun aFileOnItsWayToBeOpenedEndsWithTheSafe() {
        val channel = Channel()
        val key = CloudCrypto.randomKey()
        val safe = CloudEngine(channel, key, temp.newFolder(), safe = true)
        cloud.openForTest(null, safe, key)
        val node = runBlocking { safe.upload(source("Will.pdf", ByteArray(50_000) { 7 }), CloudIndex.ROOT) }
        channel.gate = CountDownLatch(1)
        val before = cloud.transfers.value.map { it.id }.toSet()
        val here = cloud
        val asked = CoroutineScope(Dispatchers.IO).async { runCatching { here.fetchToCache(node, CloudSpace.Safe) } }
        assertTrue(channel.asked.await(20, TimeUnit.SECONDS))
        cloud.lockSafe()
        channel.gate!!.countDown()
        assertTrue(runBlocking { asked.await() }.isFailure)
        until { cloud.transfers.value.none { it.id !in before } }
        assertEquals(emptyList<String>(), opened.walkTopDown().filter { it.isFile }.map { it.name }.toList())
    }

    // --- A cloud video, asked for at the tap ---------------------------------------------------------------------------

    /** Its start was asked for only once the player's screen, its service and the player were there. */
    @Test fun aCloudVideosStartIsAskedForAtTheTap() {
        val channel = Channel()
        val engine = CloudEngine(channel, CloudCrypto.randomKey(), temp.newFolder())
        cloud.openForTest(engine, null, null)
        val node = runBlocking { engine.upload(source("Harbour.mp4", ByteArray(3 shl 20) { (it * 7).toByte() }), CloudIndex.ROOT) }
        channel.gate = CountDownLatch(1)
        // Nothing but the tap: here the player's screen is only asked for, never made.
        PlayerActivity.open(context, listOf(CloudStreams.uri(CloudSpace.Cloud, node, CloudAccounts.FIRST)), listOf("Harbour.mp4"))
        assertTrue("asked for", channel.asked.await(5, TimeUnit.SECONDS))
        channel.gate!!.countDown()
    }

    // --- A phone's video, its shape read while the player opens --------------------------------------------------------

    /** The tap stood still for it, up to a quarter of a second. */
    @Test fun aPhoneVideosShapeIsReadWhileItsPlayerOpens() {
        PlayerLink::class.java.getDeclaredField("future").apply { isAccessible = true }.set(null, com.google.common.util.concurrent.SettableFuture.create<Any>())
        fun video(id: Int, width: Int, height: Int, turned: Int = 0) = Uri.parse("content://media/external/video/media/$id").also { uri ->
            val source = org.robolectric.shadows.util.DataSource.toDataSource(context.applicationContext, uri)
            for ((key, value) in listOf(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH to width, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT to height,
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION to turned)) org.robolectric.shadows.ShadowMediaMetadataRetriever.addMetadata(source, key, value.toString())
        }
        fun opened(vararg uris: Uri, start: Int = 0): Int {
            PlayerActivity.open(context, uris.toList(), uris.map { "v.mp4" }, start)
            val intent = shadowOf(context).nextStartedActivity
            assertFalse("not waited for at the tap", intent.hasExtra(PlayerActivity.WIDE))
            return org.robolectric.Robolectric.buildActivity(PlayerActivity::class.java, intent).create().get().requestedOrientation
        }
        val film = video(7, 1920, 1080)
        val upright = video(8, 1920, 1080, 90)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, opened(film))
        assertEquals("filmed upright", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, opened(upright))
        assertEquals("the one tapped, not the first", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, opened(upright, film, start = 1))
        assertNull("once", VideoShape.read(film))
    }

    // --- Photos stay in Qefto -----------------------------------------------------------------------------------------

    private fun photo(color: Int) = java.io.ByteArrayOutputStream().also { out ->
        android.graphics.Bitmap.createBitmap(64, 48, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
    }.toByteArray()

    /** A photo found by Cloud › Search went to another app, once it was down and with nothing to say so. */
    @Test fun aPhotoFoundInTheCloudOpensInQeftosViewer() {
        val engine = CloudEngine(Channel(), CloudCrypto.randomKey(), temp.newFolder())
        cloud.secrets.putPlain(Cloud.CONNECTED, "1")
        cloud.openForTest(engine, null, null)
        val named = listOf("Harbour dawn.jpg" to photo(0xFF2E7D32.toInt()), "Harbour notes.pdf" to ByteArray(500) { 3 }, "Harbour night.jpg" to photo(0xFF1565C0.toInt()), "Market.jpg" to photo(0xFF6A2C70.toInt()))
        val nodes = runBlocking { named.map { (name, bytes) -> engine.upload(CloudSource(name, bytes.size.toLong(), GrabFiles.mimeType(name), 1_700_000_000_000, { ByteArrayInputStream(bytes) }), CloudIndex.ROOT) } }
        val viewer = ImageViewerState()
        compose.setContent {
            CompositionLocalProvider(LocalImageViewer provides viewer, LocalToast provides remember { ToastState() }) {
                QeftoTheme(dark = true) { Box { CloudSearchPage(cloud, Preferences(), openFolder = { _, _ -> }, moveToSafe = { _, _ -> }); ImageViewer(viewer) } }
            }
        }
        val field = compose.onNode(hasSetTextAction())
        field.performTextInput("harbour")
        compose.waitUntil(10_000) { compose.onAllNodesWithText("3 matches").fetchSemanticsNodes().isNotEmpty() }
        field.assertIsFocused()
        compose.onNodeWithText("Harbour night.jpg").performClick()
        compose.waitUntil(10_000) { viewer.open || shadowOf(context).peekNextStartedActivity() != null }
        assertTrue("in Qefto's viewer", viewer.open)
        assertNull("and nowhere else", shadowOf(context).nextStartedActivity)
        assertEquals("the photos it found, not the document", setOf("Harbour dawn.jpg", "Harbour night.jpg"), viewer.items.map { it.name }.toSet())
        assertEquals("the one tapped", "Harbour night.jpg", viewer.items[viewer.start].name)
        assertEquals("the photo itself", 64, runBlocking { viewer.items[viewer.start].load(2_000) }?.width)
        compose.waitForIdle()
        field.assertIsNotFocused()
        // What Cloud's own viewer offers: save it, delete it, and another app when it's asked for.
        val item = viewer.items[viewer.start]
        assertTrue(item.save != null && item.openElsewhere != null)
        // The cloud answers on the main thread, which is this one: it's let run meanwhile.
        val gone = CoroutineScope(Dispatchers.IO).async { item.delete!!() }
        until { gone.isCompleted }
        assertEquals(true, runBlocking { gone.await() })
        until { nodes.count { engine.index.get(it.id) != null } == 3 }
    }

    // --- The lock over a video ---------------------------------------------------------------------------------------

    private var unlocked = 0

    private fun slider() {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoTheme(dark = true) { Box(Modifier.background(Color.Black).padding(40.dp)) { SwipeToUnlock({ unlocked++ }) } } }
        compose.mainClock.advanceTimeBy(500)
    }
    private val bar get() = compose.onNodeWithContentDescription("Swipe to unlock")
    private fun moments(ms: Long = 1_000) { compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }

    /** Only the lock itself could be dragged. */
    @Test fun aSwipeFromAnywhereOnTheBarUnlocks() {
        slider()
        bar.performTouchInput { down(Offset(width * 0.45f, centerY)); repeat(12) { moveBy(Offset(width * 0.05f, 0f)) } }
        moments()
        assertEquals("at the end, without letting go", 1, unlocked)
        bar.performTouchInput { up() }
        moments()
        assertEquals("once", 1, unlocked)
    }

    @Test fun lettingGoBeforeTheEndKeepsItLocked() {
        slider()
        bar.performTouchInput { down(Offset(width * 0.3f, centerY)); repeat(6) { moveBy(Offset(width * 0.04f, 0f)) }; up() }
        moments()
        assertEquals(0, unlocked)
        // And back again: turned round before the end.
        bar.performTouchInput { down(Offset(width * 0.3f, centerY)); repeat(8) { moveBy(Offset(width * 0.05f, 0f)) }; repeat(8) { moveBy(Offset(-width * 0.05f, 0f)) }; up() }
        moments()
        assertEquals(0, unlocked)
    }

    /** A pocket or a palm at the far end isn't a swipe. */
    @Test fun aTouchNearTheEndDoesNotUnlock() {
        slider()
        bar.performTouchInput { down(Offset(width * 0.9f, centerY)); repeat(4) { moveBy(Offset(width * 0.025f, 0f)) }; up() }
        moments()
        bar.performTouchInput { down(Offset(width * 0.9f, centerY)); up() }
        moments()
        assertEquals(0, unlocked)
    }

    @Test fun aFingerALittleBesideTheBarStillTakesIt() {
        slider()
        bar.performTouchInput { down(Offset(width * 0.2f, -8.dp.toPx())); repeat(20) { moveBy(Offset(width * 0.045f, 0f)) } }
        moments()
        assertEquals(1, unlocked)
    }

    // --- Three buttons in a row, in Bangla ---------------------------------------------------------------------------

    /** Wi-Fi's word is long in Bangla, and its button alone lost the icon (a phone 411 dp wide). */
    @Test fun everyButtonOfARowKeepsItsIcon() {
        QeftoLang.set(ApplicationProvider.getApplicationContext(), Lang.Bangla)
        val words = listOf("Wi-Fi" to R.drawable.ic_wifi, "Hotspot" to R.drawable.ic_hotspot, "Remote" to R.drawable.ic_link)
        val texts = listOf(tr("Wi-Fi"), tr("Hotspot"), tr("Remote"))
        compose.setContent { QeftoTheme(dark = true) { Column(Modifier.background(Color.Black)) {
            Box(Modifier.width(347.dp)) { ButtonRow { words.forEachIndexed { i, (key, icon) -> GlassButton(texts[i], {}, Modifier.weight(1f).testTag("row $key"), icon = icon) } } }
            Row { words.forEachIndexed { i, (key, icon) -> GlassButton(texts[i], {}, Modifier.testTag("own $key"), icon = icon) } }
        } } }
        compose.waitForIdle()
        fun wide(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().size.width
        val row = words.map { wide("row ${it.first}") }; val own = words.map { wide("own ${it.first}") }
        assertTrue("in one row", words.map { compose.onNodeWithTag("row ${it.first}").fetchSemanticsNode().positionInRoot.y }.distinct().size == 1)
        assertTrue("each has room for its icon and word: $row of $own", row.zip(own).all { (has, needs) -> has >= needs })
    }

    // --- How far a send is -------------------------------------------------------------------------------------------

    private val laptop = ShareDevice("l", "Laptop", host = false, app = false)
    private fun row(key: Long, phase: Sharing.Phase, done: Long = 0, size: Long = 100, send: Long = 1, message: String = "") =
        Sharing.Outgoing(key, key, "$key.jpg", size, laptop, phase, done, message, send = send, at = key.toInt())

    /** The mark began again with each file, while the card beside it counted all of them. */
    @Test fun theMarkCountsTheWholeSendAsItsCardDoes() {
        val rows = (1L..8).map { row(it, Sharing.Phase.Done, 100) } + row(9, Sharing.Phase.Delivering, 50) + (10L..12).map { row(it, Sharing.Phase.Asking, message = Sharing.READY) }
        val card = sentCards(rows, CardTitles()).single().legs.single()
        val mark = transferTotals(rows, emptyList())!!
        assertEquals(card.percent, (mark.progress * 100).toInt())
        assertEquals(70, card.percent)
        // Between two files it doesn't fall back to "Hub".
        val between = rows.map { if (it.key == 9L) it.copy(phase = Sharing.Phase.Done, done = 100) else it }
        assertEquals(75, (transferTotals(between, emptyList())!!.progress * 100).toInt())
        // The notification says the same, of all twelve.
        val notice = HubTransferNotices.sending(rows, null)!!
        assertEquals("Sending 12 files to Laptop", notice.title); assertEquals(70, notice.percent)
        // Asked and not answered isn't moving; one that said no doesn't count.
        assertNull(transferTotals((1L..3).map { row(it, Sharing.Phase.Asking) }, emptyList()))
        assertEquals(0.5f, transferTotals(listOf(row(1, Sharing.Phase.Done, 100), row(2, Sharing.Phase.Delivering), row(3, Sharing.Phase.Declined)), emptyList())!!.progress, 0.001f)
        // Another send that's over isn't part of this one.
        assertEquals(0.5f, transferTotals(listOf(row(1, Sharing.Phase.Done, 100, send = 7), row(2, Sharing.Phase.Delivering, 50)), emptyList())!!.progress, 0.001f)
    }

    private fun came(n: Int, phase: Sharing.InPhase, done: Long = 0) =
        Sharing.Incoming("f$n", "$n.jpg", "image/jpeg", 100, "host", "Pixel", phase, done, send = SendTag("s", n, 4, 400, ""))

    @Test fun whatComesInCountsWholeToo() {
        val rows = listOf(came(0, Sharing.InPhase.Saved), came(1, Sharing.InPhase.Receiving, 50), came(2, Sharing.InPhase.Receiving), came(3, Sharing.InPhase.Declined))
        assertEquals(0.5f, transferTotals(emptyList(), rows)!!.progress, 0.001f)
        assertEquals("Receiving 3 files from Hub phone", HubTransferNotices.receiving(rows, null)!!.title)
    }

    // --- Stop for the file going now ---------------------------------------------------------------------------------

    @Test fun theFileGoingNowCanBeStoppedAlone() {
        fun can(card: SendCard) = card.legs.single().let { leg -> leg.files.filter { TransferActions.canLeaveOut(card, leg, it) }.map { it.at } }
        val sent = sentCards(listOf(row(1, Sharing.Phase.Done, 100), row(2, Sharing.Phase.Sending, 50), row(3, Sharing.Phase.Asking, message = Sharing.READY)), CardTitles()).single()
        assertEquals(listOf(FileAt.Now, FileAt.Next), can(sent))
        val got = cameCards(listOf(came(0, Sharing.InPhase.Saved), came(1, Sharing.InPhase.Receiving, 50), came(2, Sharing.InPhase.Receiving), came(3, Sharing.InPhase.Saving)), CardTitles()).single()
        assertEquals("not the one that's here and being saved", listOf(FileAt.Now, FileAt.Next), can(got))
        fun up(id: String, state: CloudTransfer.State) = "a" to CloudTransfer(id, "$id.jpg", upload = true, total = 100, done = 40, state = state, batch = "b", backup = true)
        val backup = cloudCards(listOf(up("one", CloudTransfer.State.Done), up("two", CloudTransfer.State.Running), up("three", CloudTransfer.State.Waiting)), emptyList(), CardTitles()).single()
        assertEquals(listOf(FileAt.Now, FileAt.Next), can(backup))
        // A card's only file has the card's own Stop.
        assertEquals(emptyList<FileAt>(), can(cloudCards(listOf(up("two", CloudTransfer.State.Running)), emptyList(), CardTitles()).single()))
        // One left out by itself is out of the count, and the rest goes on.
        val after = cameCards(listOf(came(0, Sharing.InPhase.Saved), came(1, Sharing.InPhase.Declined), came(2, Sharing.InPhase.Receiving, 50)), CardTitles()).single().legs.single()
        assertEquals(LegAt.Going, after.at); assertEquals(2, after.count)
    }

    // --- Who installs an app file ------------------------------------------------------------------------------------

    @Test fun theInstallerIsAskedForOnceThenRemembered() {
        val mine = Installers.Other("com.example.installer", "Installer"); val files = Installers.Other("com.example.files", "Files")
        assertEquals("nothing else on the phone: as before", Installers.Way.Android, Installers.way("", emptyList(), "com.android.packageinstaller"))
        assertEquals(Installers.Way.Ask(listOf(files, mine)), Installers.way("", listOf(files, mine), "com.android.packageinstaller"))
        assertEquals(Installers.Way.App(mine), Installers.way(mine.pkg, listOf(files, mine), null))
        assertEquals("Android's default is respected", Installers.Way.App(mine), Installers.way("", listOf(files, mine), mine.pkg))
        assertEquals("chosen in Qefto, whatever the default", Installers.Way.Android, Installers.way(Installers.ANDROID, listOf(mine), mine.pkg))
        assertEquals("the chosen one was uninstalled: asked again", Installers.Way.Ask(listOf(files)), Installers.way(mine.pkg, listOf(files), null))
    }

    // --- The hub without a network -----------------------------------------------------------------------------------

    @Test fun aHubNobodyCanReachEndsOnlyOnceQeftoWasClosed() {
        val here = listOf("http://192.168.1.5:31125")
        assertFalse("open, whatever the Wi-Fi does", HubService.lost(emptyList(), closed = false, unreached = 3_600_000))
        assertFalse("a short gap", HubService.lost(emptyList(), closed = true, unreached = 5_000))
        assertFalse(HubService.lost(here, closed = true, unreached = HubService.GONE_MS))
        assertTrue(HubService.lost(emptyList(), closed = true, unreached = HubService.GONE_MS))
    }

    @Test fun whatAnEarlierHubLeftInTheShadeGoesAsQeftoStarts() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(android.app.NotificationChannel("x", "x", NotificationManager.IMPORTANCE_LOW))
        fun note() = android.app.Notification.Builder(context, "x").setSmallIcon(R.drawable.ic_hub).build()
        manager.notify(773, note()); manager.notify("join:1", RoomNotices.JOIN_ID, note()); manager.notify(4, note())
        HubService.clearLeftovers(context)
        assertEquals(listOf(4), manager.activeNotifications.map { it.id })
    }
}
