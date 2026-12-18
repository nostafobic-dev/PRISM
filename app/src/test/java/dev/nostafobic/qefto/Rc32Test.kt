package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.AccountPlace
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudStreams
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.CloudTransferException
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.busyNow
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.sleep
import dev.nostafobic.qefto.design.IconStyle
import dev.nostafobic.qefto.design.LocalIconStyle
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.TransportButton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * rc32 (owner, 2026-12-14, with a screenshot of the paused player: "the pause button of qefto's video player doesn't
 * look centralized"): the play triangle sits in its ring by its own measure in every icon style; the multi-account
 * engine (N-305 Part A). Pictures: rc32-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc32Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity.applicationContext

    /** Fresh clouds for each test (one made in an earlier test keeps that test's storage), and one account. */
    private fun fresh() {
        Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
        CloudAccounts.resetForTest(context)
    }

    @Before fun oneAccount() = fresh()

    @After fun dropAccounts() = fresh()

    /** A Telegram channel in memory: texts and files. */
    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        private val ids = java.util.concurrent.atomic.AtomicLong(100)
        private val texts = sortedMapOf<Long, String>()
        private val documents = sortedMapOf<Long, ByteArray>()
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
            progress(file.length())
            return ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> texts[it] = c } } }
        }
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
            val bytes = synchronized(this) { documents[id] } ?: throw CloudTransferException("missing")
            return File.createTempFile("qefto-dl", ".bin").apply { writeBytes(bytes); deleteOnExit() }
        }
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { synchronized(this) { ids.forEach { texts.remove(it); documents.remove(it) } } }
        override suspend fun texts(after: Long) = synchronized(this) { texts.filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun thePlayTriangleSitsInTheMiddleOfItsRingInEveryIconStyle() {
        // The player's own button over video (glass, 60 dp in full screen), one per icon style, on black.
        compose.setContent {
            QeftoTheme(dark = true) {
                Row(Modifier.background(Color.Black).padding(4.dp)) {
                    for (style in IconStyle.entries) {
                        CompositionLocalProvider(LocalIconStyle provides style) {
                            Box(Modifier.padding(2.dp)) { TransportButton(playing = false, onClick = {}, size = 60.dp, glass = true) }
                        }
                    }
                }
            }
        }
        val picture = frame()
        save(picture, "rc32-play-centred")
        val buttons = compose.onAllNodesWithContentDescription("Play").fetchSemanticsNodes()
        assertEquals(IconStyle.entries.size, buttons.size)
        for ((style, node) in IconStyle.entries.zip(buttons)) {
            val b = node.boundsInRoot
            // The triangle: the white pixels inside the ring (the ring's 1 dp border is a dim grey, left out).
            var left = Int.MAX_VALUE; var right = -1
            for (y in b.top.toInt() + 6 until b.bottom.toInt() - 6) for (x in b.left.toInt() + 6 until b.right.toInt() - 6) {
                val c = picture.getPixel(x, y)
                if ((c shr 16 and 0xFF) > 160 && (c shr 8 and 0xFF) > 160 && (c and 0xFF) > 160) { left = minOf(left, x); right = maxOf(right, x) }
            }
            assertTrue("$style: a triangle is drawn", right > left)
            val width = right - left + 1
            val offset = (left + right + 1) / 2f - b.center.x
            // A twelfth of the triangle's width right of the ring's centre (between box and centroid centred): about
            // 4 px here. rc31 put Phosphor's 11 px right.
            assertEquals("$style: the triangle's box is a twelfth of its width right of centre (offset $offset px, width $width px)", width / 12f, offset, 1.6f)
        }
    }

    // --- Multi-account, Part A: the engine (N-305) -------------------------------------------------------------------

    @Test fun twoAccountsKeepTheirOwnCloudSafeKeysAndStars() = runBlocking {
        val second = CloudAccounts.add(context)
        assertEquals("1", second)
        val one = Cloud.of(context, CloudAccounts.FIRST)
        val two = Cloud.of(context, second!!)
        assertEquals("1", two.accountId)
        // Each its own cloud (index), and only the second's Safe is open.
        val firstEngine = CloudEngine(Channel(), CloudCrypto.randomKey(), temp.newFolder())
        val secondEngine = CloudEngine(Channel(), CloudCrypto.randomKey(), temp.newFolder())
        val safeKey = CloudCrypto.randomKey()
        one.openForTest(firstEngine, null, null)
        two.openForTest(secondEngine, CloudEngine(Channel(), safeKey, temp.newFolder(), safe = true), safeKey)
        firstEngine.makeFolder(CloudIndex.ROOT, "Trips")
        secondEngine.makeFolder(CloudIndex.ROOT, "Work")
        assertEquals(listOf("Trips"), one.engine!!.index.children(CloudIndex.ROOT).map { it.name })
        assertEquals(listOf("Work"), two.engine!!.index.children(CloudIndex.ROOT).map { it.name })
        assertEquals(SafePhase.Open, two.safe.value)
        assertNull("the first account's Safe isn't opened by the second's", one.safeEngine)
        // Secrets (keys, the cached index) under each account's own name.
        two.secrets.putPlain("probe", "second")
        assertNull(one.secrets.plain("probe"))
        assertEquals("second", context.getSharedPreferences("qefto.cloud-1", android.content.Context.MODE_PRIVATE).getString("probe", null))
        // Stars too.
        one.stars.clear(); two.stars.clear()
        two.stars.set("work-folder", true)
        assertTrue(one.stars.ids.value.isEmpty())
        assertEquals(setOf("work-folder"), context.getSharedPreferences("qefto.cloud.stars-1", android.content.Context.MODE_PRIVATE).getStringSet("ids", null))
        // And their folders: TDLib, opened copies, covers.
        assertEquals(File(context.filesDir, "tdlib-1"), two.place.files(context, "tdlib"))
        assertEquals("opened copies under the FileProvider's root", File(context.cacheDir, "cloud-open-accounts/1"), two.place.cache(context, "cloud-open"))
        assertEquals("qefto.cloud.covers-1", two.place.name("qefto.cloud.covers"))
        two.secrets.clear("probe")
        two.stars.clear()
    }

    @Test fun theFirstAccountStillReadsWhatQeftoKeptBeforeAccounts() {
        // A phone updated from rc31: everything is under today's names, and nothing moves.
        context.getSharedPreferences("qefto.cloud", android.content.Context.MODE_PRIVATE).edit().putString("probe", "kept").commit()
        val first = Cloud.of(context, CloudAccounts.FIRST)
        assertEquals("kept", first.secrets.plain("probe"))
        val place = AccountPlace(CloudAccounts.FIRST)
        assertEquals(File(context.filesDir, "tdlib"), place.files(context, "tdlib"))
        assertEquals(File(context.cacheDir, "tdlib"), place.cache(context, "tdlib"))
        assertEquals("profile-photo.jpg", place.file(AccountPlace.PHOTO, ".jpg"))
        assertEquals("cloud-freed.json", place.file(AccountPlace.FREED, ".json"))
        assertEquals("qefto.safe.biometric.v1", place.name("qefto.safe.biometric.v1"))
        // One account, on screen, with no list saved yet; Cloud.get is still its cloud.
        assertEquals(listOf(CloudAccounts.FIRST), CloudAccounts.all(context))
        assertEquals(CloudAccounts.FIRST, CloudAccounts.shownId(context))
        assertTrue(Cloud.get(context) === first)
        first.secrets.clear("probe")
    }

    @Test fun aStreamAddressFindsItsAccount() {
        val node = CloudNode("n1", CloudIndex.ROOT, "Episode 2.mkv", folder = false, encrypted = false, size = 10)
        // The first account's addresses are exactly as before, so Continue watching keeps playing them.
        val old = CloudStreams.uri(CloudSpace.Cloud, node, CloudAccounts.FIRST)
        assertEquals("qefto-cloud://cloud/n1/Episode%202.mkv", old.toString())
        assertEquals(CloudAccounts.FIRST, CloudStreams.account(android.net.Uri.parse("qefto-cloud://cloud/n1/Episode%202.mkv")))
        val second = CloudAccounts.add(context)!!
        val other = CloudStreams.uri(CloudSpace.Safe, node, second)
        assertEquals(second, CloudStreams.account(other))
        assertEquals(CloudSpace.Safe to "n1", CloudStreams.parse(other))
        assertEquals("file.mkv", other.lastPathSegment)
        assertEquals(second, CloudStreams.cloudFor(context, other).accountId)
        assertEquals(CloudAccounts.FIRST, CloudStreams.cloudFor(context, old).accountId)
    }

    @Test fun accountsAreAddedUpToFiveAndRemovedWithTheirOwnFilesOnly() = runBlocking {
        val added = (1..4).map { CloudAccounts.add(context) }
        assertEquals(listOf("1", "2", "3", "4"), added)
        assertNull("five at most", CloudAccounts.add(context))
        // Account 2 leaves: its files and settings go, the first account's stay.
        val two = AccountPlace("2")
        two.files(context, "tdlib").apply { mkdirs(); File(this, "td.binlog").writeText("x") }
        two.cache(context, "cloud-open").mkdirs()
        context.getSharedPreferences("qefto.cloud-2", android.content.Context.MODE_PRIVATE).edit().putString("probe", "x").commit()
        val firstTdlib = File(context.filesDir, "tdlib").apply { mkdirs(); File(this, "td.binlog").writeText("mine") }
        context.getSharedPreferences("qefto.cloud", android.content.Context.MODE_PRIVATE).edit().putString("probe", "mine").commit()
        CloudAccounts.show(context, "2")
        assertEquals("2", CloudAccounts.shownId(context))
        assertTrue(CloudAccounts.remove(context, "2"))
        assertFalse(two.files(context, "tdlib").exists())
        assertFalse(two.cache(context, "cloud-open").exists())
        assertNull(context.getSharedPreferences("qefto.cloud-2", android.content.Context.MODE_PRIVATE).getString("probe", null))
        assertEquals("mine", File(firstTdlib, "td.binlog").readText())
        assertEquals("mine", context.getSharedPreferences("qefto.cloud", android.content.Context.MODE_PRIVATE).getString("probe", null))
        assertEquals("the one on screen left: the first in the list is shown", CloudAccounts.FIRST, CloudAccounts.shownId(context))
        // A number is never given twice: an old address can't open someone else's file.
        assertEquals("5", CloudAccounts.add(context))
        // The first account can go too, but the phone's app ID stays for the others.
        context.getSharedPreferences("qefto.cloud", android.content.Context.MODE_PRIVATE).edit().putString(Cloud.API_ID, "1234567").commit()
        assertTrue(CloudAccounts.remove(context, CloudAccounts.FIRST))
        assertEquals("1234567", context.getSharedPreferences("qefto.cloud", android.content.Context.MODE_PRIVATE).getString(Cloud.API_ID, null))
        assertNull(context.getSharedPreferences("qefto.cloud", android.content.Context.MODE_PRIVATE).getString("probe", null))
        assertEquals("folder backup goes to the first in the list", "1", CloudAccounts.backupAccount(context))
        // The last one can't be removed, only signed out.
        listOf("3", "4", "5").forEach { assertTrue(CloudAccounts.remove(context, it)) }
        assertFalse(CloudAccounts.remove(context, "1"))
        firstTdlib.deleteRecursively()
        context.getSharedPreferences("qefto.cloud", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        Unit
    }

    @Test fun anAccountNotOnScreenSleepsOnlyWhenItHasHadNothingToDo() {
        val five = CloudAccounts.SLEEP_AFTER_MS
        assertTrue(CloudAccounts.shouldSleep(onScreen = false, awake = true, busy = false, quietMs = five))
        assertFalse("never the one on screen", CloudAccounts.shouldSleep(onScreen = true, awake = true, busy = false, quietMs = five * 10))
        assertFalse("not while it works", CloudAccounts.shouldSleep(onScreen = false, awake = true, busy = true, quietMs = five * 10))
        assertFalse("not before it's been quiet long enough", CloudAccounts.shouldSleep(onScreen = false, awake = true, busy = false, quietMs = five - 1))
        assertFalse("already asleep", CloudAccounts.shouldSleep(onScreen = false, awake = false, busy = false, quietMs = five))
        // A transfer waiting or running keeps it awake; sleeping without a client changes nothing.
        val second = Cloud.of(context, CloudAccounts.add(context)!!)
        assertFalse(second.busyNow())
        second.transferState.value = listOf(CloudTransfer("t1", "a.jpg", upload = true, state = CloudTransfer.State.Running))
        assertTrue(second.busyNow())
        second.transferState.value = emptyList()
        second.sleep()
        assertNull(second.telegram)
    }

    @Test fun theCloudNoticeSeesEveryAccountsTransfers() = runBlocking {
        val one = Cloud.of(context, CloudAccounts.FIRST)
        val two = Cloud.of(context, CloudAccounts.add(context)!!)
        one.transferState.value = listOf(CloudTransfer("a", "a.jpg", upload = true, state = CloudTransfer.State.Running))
        two.transferState.value = listOf(CloudTransfer("b", "b.mp4", upload = true, state = CloudTransfer.State.Waiting))
        val all = Cloud.allTransfers().first { it.size >= 2 }
        assertEquals(setOf("a", "b"), all.map { it.id }.toSet())
        one.transferState.value = emptyList(); two.transferState.value = emptyList()
    }
}
